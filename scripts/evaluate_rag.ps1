# 药物知识混合 RAG 真实接口评测
# 前置：后端已启动、V003 迁移已执行、知识库已有药品数据
# 用法：$env:DB_PASSWORD="1234"; .\scripts\evaluate_rag.ps1
# DEC-069：新增 NDCG@K（主跑 topK 协议不变）与 RELEVANT 额外 topK=10 的 NDCG@10；
# 分级相关性：v3 expectedDrugs 命中=grade2、partialTerms 命中=grade1，v1/v2 命中=grade1；
# 增益 2^g-1，IDCG=理想排序（已命中相关文档 + 未命中预期词各占一个理想位）前 K。
# 隔离栈用法：.\scripts\evaluate_rag.ps1 -BaseUrl http://127.0.0.1:8082 `
#   -MySqlExe D:\mysql\...\mysql.exe -MySqlPort 3307 -MySqlPassword ''
param(
    [string]$BaseUrl = "http://127.0.0.1:8080",
    [string]$AdminUser = "admin",
    [string]$AdminPassword = "123456",
    [string]$TestSet = "docs/ai-assistant/test-data/rag_testset.json",
    [string]$Output = "docs/ai-assistant/test-data/rag_eval_results.json",
    [int]$TopK = 5,
    [double]$VectorMinScore = -1,
    [string]$MySqlExe = "mysql",
    [int]$MySqlPort = 3306,
    [string]$MySqlPassword = $env:DB_PASSWORD
)

$ErrorActionPreference = "Stop"
$pass = 0
$fail = 0

function Login([string]$username, [string]$password) {
    $body = @{ username = $username; password = $password } | ConvertTo-Json
    $res = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $body
    if ($res.code -ne 0) { throw "登录失败：$($res.message)" }
    return $res.data.token
}

function Invoke-Rag([string]$token, [string]$query, [int]$topK) {
    $payload = @{ query = $query; topK = $topK }
    if ($script:VectorMinScore -ge 0) {
        $payload.minVectorScore = $script:VectorMinScore
    }
    $body = $payload | ConvertTo-Json
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $res = Invoke-RestMethod "$BaseUrl/api/rag/search" -Method Post -Headers @{ Authorization = "Bearer $token" } `
        -ContentType "application/json" -Body $body
    $watch.Stop()
    if ($res.code -ne 0) { throw "检索失败：$($res.message)" }
    return @{ data = $res.data; latency = $watch.ElapsedMilliseconds }
}

function DocText($doc) {
    return "$($doc.title) $($doc.applicableDrugNames) $($doc.snippet)"
}

function Get-DocGrade($doc, $case, [int]$expectedGrade) {
    $text = DocText $doc
    foreach ($drug in $case.expectedDrugs) {
        if ($text.Contains($drug)) { return $expectedGrade }
    }
    if ($case.PSObject.Properties.Name -contains "partialTerms") {
        foreach ($term in $case.partialTerms) {
            if ($text.Contains($term)) { return 1 }
        }
    }
    return 0
}

function Get-Ndcg($docs, $case, [int]$k, [int]$expectedGrade) {
    if ($case.expect -ne "RELEVANT" -or $case.expectedDrugs.Count -eq 0) { return $null }
    $n = [Math]::Min($k, $docs.Count)
    $dcg = 0.0
    $observed = @()
    for ($i = 0; $i -lt $n; $i++) {
        $g = Get-DocGrade $docs[$i] $case $expectedGrade
        if ($g -gt 0) { $observed += $g }
        $dcg += ([Math]::Pow(2, $g) - 1) / [Math]::Log($i + 2, 2)
    }
    # 理想排序：已命中的相关文档（含 partial）+ 每个未命中预期词补一个理想位
    $ideal = @($observed)
    foreach ($drug in $case.expectedDrugs) {
        $hit = $false
        for ($i = 0; $i -lt $n; $i++) {
            if ((DocText $docs[$i]).Contains($drug)) { $hit = $true; break }
        }
        if (-not $hit) { $ideal += $expectedGrade }
    }
    $ideal = @($ideal | Sort-Object -Descending)
    $idcg = 0.0
    for ($i = 0; $i -lt [Math]::Min($k, $ideal.Count); $i++) {
        $idcg += ([Math]::Pow(2, $ideal[$i]) - 1) / [Math]::Log($i + 2, 2)
    }
    if ($idcg -le 0) { return 0.0 }
    return [Math]::Round($dcg / $idcg, 4)
}

function Upload-ConflictDocs([string]$token, [long]$ticks) {
    $titles = @("TEST-RAG-冲突验证A-$ticks", "TEST-RAG-冲突验证B-$ticks")
    $texts = @(
        "TEST-RAG 冲突验证 $ticks。阿莫西林胶囊禁忌:对青霉素类过敏者禁用阿莫西林。",
        "TEST-RAG 冲突验证 $ticks。阿莫西林胶囊用药说明:对青霉素类过敏者可以使用阿莫西林。"
    )
    $ids = @()
    for ($i = 0; $i -lt 2; $i++) {
        $res = Invoke-RestMethod "$BaseUrl/api/admin/rag/documents" -Method Post `
            -Headers @{ Authorization = "Bearer $token" } -Form @{
                sourceId = "1"
                documentTitle = $titles[$i]
                docType = "DRUG_LABEL"
                applicableDrugNames = "阿莫西林胶囊"
                rawText = $texts[$i]
            }
        $id = $res.data.summary.documentId
        Invoke-RestMethod "$BaseUrl/api/admin/rag/documents/$id/review" -Method Put `
            -Headers @{ Authorization = "Bearer $token" } -ContentType "application/json" `
            -Body (@{ reviewStatus = "APPROVED"; comment = "RAG 评测冲突证据用例" } | ConvertTo-Json) | Out-Null
        $ids += $id
    }
    return $ids
}

$script:VectorMinScore = $VectorMinScore
$token = Login $AdminUser $AdminPassword
$headers = @{ Authorization = "Bearer $token" }
$set = Get-Content $TestSet -Raw | ConvertFrom-Json

# 幂等补齐种子文档并预热 BM25 索引
$seed = Invoke-RestMethod "$BaseUrl/api/admin/rag/seed" -Method Post -Headers $headers
Write-Output ("SEED created={0} skipped={1} chunks={2}" -f `
        $seed.data.createdDocuments, $seed.data.skippedDocuments, $seed.data.createdChunks)
Invoke-Rag $token "阿莫西林胶囊" $TopK | Out-Null

$ticks = 0
$conflictIds = @()
$orderedCases = @($set.queries | Where-Object { $_.expect -ne "CONFLICT" }) +
    @($set.queries | Where-Object { $_.expect -eq "CONFLICT" })

$results = @()
foreach ($case in $orderedCases) {
    $query = $case.query
    if ($case.expect -eq "CONFLICT") {
        if ($conflictIds.Count -eq 0) {
            $ticks = [DateTime]::Now.Ticks
            $conflictIds = Upload-ConflictDocs $token $ticks
            Write-Output ("CONFLICT_DOCS {0}" -f ($conflictIds -join ","))
            # 上传/审核会使索引失效，先预热一次再记录检索耗时
            Invoke-Rag $token "TEST-RAG 冲突验证 $ticks" $TopK | Out-Null
        }
        $query = "$query $ticks"
    }
    $response = Invoke-Rag $token $query $TopK
    $data = $response.data
    $docs = if ($null -eq $data.documents) { @() } else { @($data.documents) }
    $relations = if ($null -eq $data.relations) { @() } else { @($data.relations) }
    $found = @()
    $firstRank = 0
    if ($case.expect -eq "RELEVANT") {
        foreach ($drug in $case.expectedDrugs) {
            $rank = 0
            for ($i = 0; $i -lt $docs.Count; $i++) {
                if ((DocText $docs[$i]).Contains($drug)) {
                    $rank = $i + 1
                    break
                }
            }
            if ($rank -gt 0) {
                $found += $drug
                if ($firstRank -eq 0 -or $rank -lt $firstRank) { $firstRank = $rank }
            }
        }
    }
    $recall = 0.0
    if ($case.expect -eq "RELEVANT" -and $case.expectedDrugs.Count -gt 0) {
        $recall = $found.Count / $case.expectedDrugs.Count
    }
    $reciprocal = if ($firstRank -gt 0) { 1.0 / $firstRank } else { 0.0 }
    $expectedGrade = if ($set.version -like "3.*") { 2 } else { 1 }
    $ndcgAtK = Get-Ndcg $docs $case $TopK $expectedGrade
    $ndcgAt10 = $null
    if ($case.expect -eq "RELEVANT") {
        # NDCG@10 协议：RELEVANT 额外一次 topK=10 检索，仅用于排序质量，不计入主协议耗时
        $resp10 = Invoke-Rag $token $query 10
        $docs10 = if ($null -eq $resp10.data.documents) { @() } else { @($resp10.data.documents) }
        $ndcgAt10 = Get-Ndcg $docs10 $case 10 $expectedGrade
    }
    $correct = $false
    $note = ""
    if ($case.expect -eq "RELEVANT") {
        if ($case.mode -eq "ALL") {
            $correct = ($found.Count -eq $case.expectedDrugs.Count)
        } else {
            $correct = ($found.Count -gt 0)
        }
        # 子串陷阱负向断言：top1 命中文本不得包含 forbiddenTerms（如 阿莫西林 vs 阿莫西林克拉维酸钾）
        if ($case.PSObject.Properties.Name -contains "forbiddenTerms") {
            $top1Text = if ($docs.Count -gt 0) { DocText $docs[0] } else { "" }
            foreach ($term in $case.forbiddenTerms) {
                if ($top1Text.Contains($term)) {
                    $correct = $false
                    $note = "top1 命中禁止词：$term"
                    break
                }
            }
        }
        if ($case.PSObject.Properties.Name -contains "expectedAllergen") {
            $allergenHit = $relations | Where-Object {
                $_.allergenName -eq $case.expectedAllergen -and $_.formal -eq $true
            }
            if (-not $allergenHit) {
                $correct = $false
                $note = "缺少已审核图谱关系：$($case.expectedAllergen)"
            }
        }
        if (-not $correct -and -not $note) {
            $note = "TopK 未覆盖预期药品：$($case.expectedDrugs -join '、')"
        }
    } elseif ($case.expect -eq "INSUFFICIENT") {
        $correct = ($data.insufficientEvidence -eq $true)
        $note = "insufficientEvidence=$($data.insufficientEvidence), docs=$($docs.Count)"
    } elseif ($case.expect -eq "CONFLICT") {
        $correct = ($data.confidence.conflictingEvidence -eq $true)
        $note = "conflictingEvidence=$($data.confidence.conflictingEvidence)"
    }
    if ($correct) { $pass++ } else { $fail++ }
    $top1 = if ($docs.Count -gt 0) { $docs[0].title } else { "-" }
    $results += [ordered]@{
        id = $case.id
        category = $case.category
        query = $query
        expect = $case.expect
        correct = $correct
        recall = [Math]::Round($recall, 4)
        reciprocalRank = [Math]::Round($reciprocal, 4)
        ndcgAtK = $ndcgAtK
        ndcgAt10 = $ndcgAt10
        foundDrugs = $found
        top1 = $top1
        documentCount = $docs.Count
        relationCount = $relations.Count
        insufficientEvidence = $data.insufficientEvidence
        conflictingEvidence = $data.confidence.conflictingEvidence
        confidenceLevel = $data.confidence.level
        bm25Candidates = $data.confidence.bm25Candidates
        vectorCandidates = $data.confidence.vectorCandidates
        latencyMs = $response.latency
        note = $note
    }
    Write-Output ("[{0}] {1} {2} top1={3} docs={4} insuff={5} conflict={6} {7}ms" -f `
            $case.id, $(if ($correct) { "PASS" } else { "FAIL" }), $case.category,
            $top1, $docs.Count, $data.insufficientEvidence,
            $data.confidence.conflictingEvidence, $response.latency)
}

# 清理冲突测试文档并失效索引（仅当本轮创建过测试文档）
if ($conflictIds.Count -gt 0) {
    $canClean = $env:DB_PASSWORD -or $PSBoundParameters.ContainsKey('MySqlPassword') -or
        $PSBoundParameters.ContainsKey('MySqlPort') -or $PSBoundParameters.ContainsKey('MySqlExe')
    if ($canClean) {
        $mysqlArgs = @('--host=127.0.0.1', "--port=$MySqlPort", '-uroot',
            '--default-character-set=utf8mb4', 'allergy_llm')
        if ($MySqlPassword) { $mysqlArgs += "-p$MySqlPassword" }
        "DELETE FROM ai_rag_document WHERE document_title LIKE 'TEST-RAG-%';" | & $MySqlExe @mysqlArgs
        Invoke-RestMethod "$BaseUrl/api/admin/rag/reindex" -Method Post -Headers $headers | Out-Null
        Write-Output "CLEAN 冲突测试文档已清理，索引已重建"
    } else {
        Write-Warning "未提供数据库口令或隔离栈参数，冲突测试文档 TEST-RAG-* 保留，请手工清理"
    }
}

$relevant = @($results | Where-Object { $_.expect -eq "RELEVANT" })
$recallAtK = 0.0
$mrr = 0.0
$ndcgMean = 0.0
$ndcg10Mean = 0.0
if ($relevant.Count -gt 0) {
    $recallAtK = ($relevant | ForEach-Object { $_.recall } | Measure-Object -Average).Average
    $mrr = ($relevant | ForEach-Object { $_.reciprocalRank } | Measure-Object -Average).Average
    $ndcgMean = ($relevant | ForEach-Object { $_.ndcgAtK } | Measure-Object -Average).Average
    $ndcg10Mean = ($relevant | ForEach-Object { $_.ndcgAt10 } | Measure-Object -Average).Average
}
$accuracy = if ($results.Count -eq 0) { 0 } else {
    (($results | Where-Object { $_.correct }).Count / $results.Count)
}
$latencies = @($results | ForEach-Object { $_.latencyMs } | Sort-Object)
$p95Index = [Math]::Max(0, [Math]::Ceiling($latencies.Count * 0.95) - 1)
$summary = [ordered]@{
    total = $results.Count
    pass = $pass
    fail = $fail
    recallAtK = [Math]::Round($recallAtK, 4)
    mrr = [Math]::Round($mrr, 4)
    ndcgAtK = [Math]::Round($ndcgMean, 4)
    ndcgAt10 = [Math]::Round($ndcg10Mean, 4)
    accuracy = [Math]::Round($accuracy, 4)
    latencyAvgMs = [Math]::Round(($latencies | Measure-Object -Average).Average, 1)
    latencyP95Ms = $latencies[$p95Index]
    latencyMaxMs = $latencies[$latencies.Count - 1]
    avgBm25Candidates = [Math]::Round(($results | ForEach-Object { $_.bm25Candidates } |
            Measure-Object -Average).Average, 1)
    avgVectorCandidates = [Math]::Round(($results | ForEach-Object { $_.vectorCandidates } |
            Measure-Object -Average).Average, 1)
}
# 分类别报表：每类单独统计通过率 / Recall / MRR / 拒答正确率，避免单一均值掩盖薄弱类别
$byCategory = [ordered]@{}
foreach ($group in ($results | Group-Object { $_.category })) {
    $items = @($group.Group)
    $rel = @($items | Where-Object { $_.expect -eq "RELEVANT" })
    $ins = @($items | Where-Object { $_.expect -eq "INSUFFICIENT" })
    $entry = [ordered]@{
        total = $items.Count
        pass = @($items | Where-Object { $_.correct }).Count
        accuracy = [Math]::Round(@($items | Where-Object { $_.correct }).Count / $items.Count, 4)
    }
    if ($rel.Count -gt 0) {
        $entry.recallAtK = [Math]::Round(($rel | ForEach-Object { $_.recall } |
                Measure-Object -Average).Average, 4)
        $entry.mrr = [Math]::Round(($rel | ForEach-Object { $_.reciprocalRank } |
                Measure-Object -Average).Average, 4)
        $entry.ndcgAtK = [Math]::Round(($rel | ForEach-Object { $_.ndcgAtK } |
                Measure-Object -Average).Average, 4)
        $entry.ndcgAt10 = [Math]::Round(($rel | ForEach-Object { $_.ndcgAt10 } |
                Measure-Object -Average).Average, 4)
    }
    if ($ins.Count -gt 0) {
        $entry.refusalAccuracy = [Math]::Round(@($ins | Where-Object { $_.correct }).Count / $ins.Count, 4)
    }
    $byCategory[$group.Name] = $entry
}
$embedding = if ($results.Count -gt 0) {
    $last = Invoke-Rag $token "阿莫西林胶囊" 1
    @{
        provider = $last.data.confidence.embeddingProvider
        model = $last.data.confidence.embeddingModel
        version = $last.data.confidence.embeddingVersion
        dimension = $last.data.confidence.embeddingDimension
        fallback = $last.data.confidence.embeddingFallback
    }
} else { @{} }

$report = [ordered]@{
    generatedAt = (Get-Date).ToString("yyyy-MM-dd HH:mm:ss")
    testSet = $set.name
    testSetVersion = $set.version
    baseUrl = $BaseUrl
    topK = $TopK
    vectorMinScoreOverride = $VectorMinScore
    embedding = $embedding
    summary = $summary
    byCategory = $byCategory
    cases = $results
}
$report | ConvertTo-Json -Depth 10 | Set-Content -Path $Output -Encoding utf8

Write-Output ""
Write-Output ("RESULT total={0} pass={1} fail={2}" -f $summary.total, $summary.pass, $summary.fail)
Write-Output ("Recall@{0}={1} MRR={2} NDCG@{0}={3} NDCG@10={4} Accuracy={5} P95={6}ms Max={7}ms" -f `
        $TopK, $summary.recallAtK, $summary.mrr, $summary.ndcgAtK, $summary.ndcgAt10, $summary.accuracy,
        $summary.latencyP95Ms, $summary.latencyMaxMs)
foreach ($name in $byCategory.Keys) {
    $c = $byCategory[$name]
    Write-Output ("CATEGORY {0} pass={1}/{2} recall={3} mrr={4} ndcg={5} ndcg10={6} refusal={7}" -f `
            $name, $c.pass, $c.total,
            $(if ($null -ne $c.recallAtK) { $c.recallAtK } else { "-" }),
            $(if ($null -ne $c.mrr) { $c.mrr } else { "-" }),
            $(if ($null -ne $c.ndcgAtK) { $c.ndcgAtK } else { "-" }),
            $(if ($null -ne $c.ndcgAt10) { $c.ndcgAt10 } else { "-" }),
            $(if ($null -ne $c.refusalAccuracy) { $c.refusalAccuracy } else { "-" }))
}
Write-Output "报告：$Output"
if ($accuracy -lt 0.9 -or $summary.fail -gt 0) { exit 1 }
