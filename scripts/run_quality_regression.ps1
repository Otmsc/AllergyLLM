# 一键质量回归编排（DEC-069）
# 顺序：后端全量单测 → 前端 vitest → RAG 金标 v1/v2/v3（当前通道配置）→ 忠实度评测
#       → 多轮上下文验证 → Agent 集成验证（动态解析档案）→ 管理端统计冒烟 → 故障注入（最后，含重启）。
# 产物：docs/ai-assistant/test-data/quality_regression_summary.json + 各步骤日志（backend/.run/teststack）。
# 前置：隔离栈已启动（teststack start），jar 0.11.1，V010 已执行。
# 用法：pwsh -File scripts/run_quality_regression.ps1 [-SkipUnitTests] [-SkipFrontend] [-SkipRag]
#       [-SkipFaithfulness] [-SkipMultiturn] [-SkipAgent] [-SkipStats] [-SkipFaults]
param(
    [string]$BaseUrl = "http://127.0.0.1:8082",
    [switch]$SkipUnitTests,
    [switch]$SkipFrontend,
    [switch]$SkipRag,
    [switch]$SkipFaithfulness,
    [switch]$SkipMultiturn,
    [switch]$SkipAgent,
    [switch]$SkipStats,
    [switch]$SkipFaults,
    [string]$Output = "docs/ai-assistant/test-data/quality_regression_summary.json"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
if ($BaseUrl -notmatch ':8082(/|$)') { throw "质量回归仅允许对隔离栈 8082 执行，拒绝目标 $BaseUrl" }

$root = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $root 'backend\.run\teststack'
New-Item -ItemType Directory -Force $runDir | Out-Null
$mysqlExe = 'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysql.exe'
$env:MYSQL_PWD = ''
$env:DB_PASSWORD = ''   # 隔离实例 root 空密码；evaluate_rag 清理守卫据此放行
$steps = @()
$skipped = @()

function Invoke-Step([string]$name, [scriptblock]$action, [string]$logName) {
    $log = Join-Path $runDir $logName
    Write-Output "[regression] START $name（日志 $logName）"
    $watch = [Diagnostics.Stopwatch]::StartNew()
    $global:LASTEXITCODE = 0
    $code = 0
    try {
        & $action $log
        $code = $LASTEXITCODE
        if ($null -eq $code) { $code = 0 }
    } catch {
        $code = 1
        Add-Content -Path $log -Value "[regression] 步骤异常：$($_.Exception.Message)"
    }
    $watch.Stop()
    $status = if ($code -eq 0) { 'PASS' } else { 'FAIL' }
    Write-Output ("[regression] {0} {1} exit={2} {3}s" -f $status, $name, $code,
        [Math]::Round($watch.Elapsed.TotalSeconds, 1))
    if ($code -ne 0) {
        Write-Output "[regression] 失败日志尾部："
        Get-Content $log -Tail 25 | ForEach-Object { Write-Output "    $_" }
    }
    $script:steps += [ordered]@{
        name = $name; exitCode = $code; status = $status
        durationSeconds = [Math]::Round($watch.Elapsed.TotalSeconds, 1); log = $log
    }
}

# ------------------------------------------------------------------ 1 后端全量单测
if ($SkipUnitTests) { $skipped += 'backend-unit-tests' } else {
    Invoke-Step 'backend-unit-tests' {
        param($log)
        $env:JAVA_HOME = 'C:\Users\tom\.jdks\ms-17.0.19'
        $env:Path = "C:\Users\tom\.m2\wrapper\dists\apache-maven-3.9.16\56ba1f9f\bin;$env:JAVA_HOME\bin;$env:Path"
        Push-Location (Join-Path $root 'backend')
        try { & mvn test *> $log } finally { Pop-Location }
    } 'regression-mvn.log'
}

# ------------------------------------------------------------------ 2 前端 vitest
if ($SkipFrontend) { $skipped += 'frontend-vitest' } else {
    Invoke-Step 'frontend-vitest' {
        param($log)
        Push-Location (Join-Path $root 'frontend')
        try { & npx vitest run *> $log } finally { Pop-Location }
    } 'regression-vitest.log'
}

# ------------------------------------------------------------------ 3 RAG 金标 v1/v2/v3
if ($SkipRag) { $skipped += @('rag-v1', 'rag-v2', 'rag-v3') } else {
    $ragSets = @(
        @{ name = 'rag-v1'; testset = 'docs/ai-assistant/test-data/rag_testset.json'; output = 'docs/ai-assistant/test-data/rag_eval_v1_both.json' },
        @{ name = 'rag-v2'; testset = 'docs/ai-assistant/test-data/rag_testset_v2.json'; output = 'docs/ai-assistant/test-data/rag_eval_v2_both.json' },
        @{ name = 'rag-v3'; testset = 'docs/ai-assistant/test-data/rag_testset_v3.json'; output = 'docs/ai-assistant/test-data/rag_eval_v3_both.json' }
    )
    foreach ($s in $ragSets) {
        $ts = Join-Path $root $s.testset
        $out = Join-Path $root $s.output
        Invoke-Step $s.name {
            param($log)
            & pwsh -File (Join-Path $root 'scripts\evaluate_rag.ps1') -BaseUrl $BaseUrl `
                -TestSet $ts -Output $out -MySqlExe $mysqlExe -MySqlPort 3307 -MySqlPassword '' *> $log
        } "regression-$($s.name).log"
    }
}

# ------------------------------------------------------------------ 4 忠实度评测
if ($SkipFaithfulness) { $skipped += 'faithfulness' } else {
    Invoke-Step 'faithfulness' {
        param($log)
        & pwsh -File (Join-Path $root 'scripts\evaluate_faithfulness.ps1') -BaseUrl $BaseUrl *> $log
    } 'regression-faithfulness.log'
}

# ------------------------------------------------------------------ 5 多轮上下文验证
if ($SkipMultiturn) { $skipped += 'agent-multiturn' } else {
    Invoke-Step 'agent-multiturn' {
        param($log)
        & pwsh -File (Join-Path $root 'scripts\verify_agent_multiturn.ps1') -BaseUrl $BaseUrl *> $log
    } 'regression-multiturn.log'
}

# ------------------------------------------------------------------ 6 Agent 集成验证（动态档案）
if ($SkipAgent) { $skipped += 'agent-integration' } else {
    Invoke-Step 'agent-integration' {
        param($log)
        $body = @{ username = 'user'; password = '123456' } | ConvertTo-Json
        $login = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType 'application/json' -Body $body
        if ($login.code -ne 0) { throw "user 登录失败：$($login.message)" }
        $h = @{ Authorization = "Bearer $($login.data.token)" }
        $profiles = Invoke-RestMethod "$BaseUrl/api/profiles" -Headers $h
        $list = if ($profiles.data.items) { @($profiles.data.items) } else { @($profiles.data) }
        $profileId = ($list | Where-Object { $_.isDefault -eq 1 } | Select-Object -First 1).profileId
        if (-not $profileId) { $profileId = ($list | Select-Object -First 1).profileId }
        if (-not $profileId) { throw 'user 无档案，请先 teststack start' }
        & pwsh -File (Join-Path $root 'scripts\verify_agent.ps1') -BaseUrl $BaseUrl -ProfileId $profileId *> $log
    } 'regression-agent.log'
}

# ------------------------------------------------------------------ 7 管理端统计冒烟
if ($SkipStats) { $skipped += 'admin-stats-smoke' } else {
    Invoke-Step 'admin-stats-smoke' {
        param($log)
        $body = @{ username = 'admin'; password = '123456' } | ConvertTo-Json
        $login = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType 'application/json' -Body $body
        if ($login.code -ne 0) { throw "admin 登录失败：$($login.message)" }
        $h = @{ Authorization = "Bearer $($login.data.token)" }
        $stats = Invoke-RestMethod "$BaseUrl/api/admin/ai/stats?days=7" -Headers $h
        if ($stats.code -ne 0 -or $null -eq $stats.data) { throw "统计接口失败：$($stats.message)" }
        $stats.data | ConvertTo-Json -Depth 8 | Add-Content -Path $log
        $count = & $mysqlExe --host=127.0.0.1 --port=3307 -uroot --default-character-set=utf8mb4 -N `
            -e 'SELECT COUNT(*) FROM allergy_llm.ai_llm_usage'
        if ($LASTEXITCODE -ne 0) { throw 'ai_llm_usage 计数查询失败' }
        $n = [int]([string]$count).Trim()
        Add-Content -Path $log -Value "ai_llm_usage rows=$n"
        Write-Output "ai_llm_usage rows=$n"
        if ($n -le 0) { throw 'ai_llm_usage 无记录，用量落库未生效' }
    } 'regression-stats.log'
}

# ------------------------------------------------------------------ 8 故障注入（最后执行，含多次重启）
if ($SkipFaults) { $skipped += 'agent-faults' } else {
    Invoke-Step 'agent-faults' {
        param($log)
        & pwsh -File (Join-Path $root 'scripts\verify_agent_faults.ps1') -BaseUrl $BaseUrl *> $log
    } 'regression-faults.log'
}

# ------------------------------------------------------------------ 汇总
$failed = @($steps | Where-Object { $_.exitCode -ne 0 })
$summary = [ordered]@{
    generatedAt = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
    baseUrl = $BaseUrl
    totalSteps = $steps.Count
    failedSteps = $failed.Count
    skipped = $skipped
    steps = $steps
}
$outAbs = Join-Path $root $Output
$summary | ConvertTo-Json -Depth 6 | Set-Content -Path $outAbs -Encoding utf8
Write-Output ""
Write-Output ("RESULT steps={0} failed={1} skipped={2} 汇总：{3}" -f `
    $steps.Count, $failed.Count, $skipped.Count, $Output)
if ($failed.Count -gt 0) { exit 1 }
