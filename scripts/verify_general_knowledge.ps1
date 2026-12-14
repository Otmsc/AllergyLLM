# 药安鉴 v0.10.2 通用知识兜底 + CRAG 外部增强 + 输出纪律/话题门禁/检索相关性 真实接口验证
# 前置：后端 0.10.2 已启动（V008 迁移已执行；LLM_API_KEY 已配置；WEB_SEARCH_API_KEY 可选）
# 用法：.\scripts\verify_general_knowledge.ps1 -BaseUrl http://127.0.0.1:8081
param(
    [string]$BaseUrl = "http://127.0.0.1:8081",
    [string]$User = "user",
    [string]$UserPassword = "123456",
    [long]$ProfileId = 7
)

$ErrorActionPreference = "Stop"
$pass = 0
$fail = 0

function Assert-True([bool]$condition, [string]$name) {
    if ($condition) {
        Write-Output "PASS  $name"
        $script:pass++
    } else {
        Write-Output "FAIL  $name"
        $script:fail++
    }
}

function Login([string]$username, [string]$password) {
    $body = [System.Text.Encoding]::UTF8.GetBytes(
        (@{ username = $username; password = $password } | ConvertTo-Json))
    $res = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post `
        -ContentType "application/json; charset=utf-8" -Body $body
    if ($res.code -ne 0) { throw "登录失败：$($res.message)" }
    return $res.data.token
}

function Invoke-Agent([string]$token, [hashtable]$payload) {
    # PS 5.1 Invoke-RestMethod 对无 charset 的 JSON 响应中文解码错误，统一走 curl + UTF-8 文件
    $tmpBody = Join-Path $env:TEMP ("agent-body-" + [Guid]::NewGuid().ToString("N") + ".json")
    $tmpOut = Join-Path $env:TEMP ("agent-out-" + [Guid]::NewGuid().ToString("N") + ".json")
    [System.IO.File]::WriteAllText($tmpBody, ($payload | ConvertTo-Json),
        (New-Object System.Text.UTF8Encoding($false)))
    curl.exe -s -X POST "$BaseUrl/api/ai/agent/chat" `
        -H "Authorization: Bearer $token" -H "Content-Type: application/json" `
        -d "@$tmpBody" -o $tmpOut --max-time 180
    if ($LASTEXITCODE -ne 0) { throw "curl 调用失败：exit=$LASTEXITCODE" }
    $json = [System.IO.File]::ReadAllText($tmpOut, [System.Text.Encoding]::UTF8)
    Remove-Item $tmpBody, $tmpOut -Force -ErrorAction SilentlyContinue
    return ($json | ConvertFrom-Json)
}

function Invoke-Stream([string]$token, [hashtable]$payload) {
    $tmpBody = Join-Path $env:TEMP ("sse-body-" + [Guid]::NewGuid().ToString("N") + ".json")
    $tmpOut = Join-Path $env:TEMP ("sse-out-" + [Guid]::NewGuid().ToString("N") + ".txt")
    [System.IO.File]::WriteAllText($tmpBody, ($payload | ConvertTo-Json),
        (New-Object System.Text.UTF8Encoding($false)))
    curl.exe -s -N -X POST "$BaseUrl/api/ai/agent/chat/stream" `
        -H "Authorization: Bearer $token" -H "Content-Type: application/json" `
        -d "@$tmpBody" -o $tmpOut --max-time 120
    $exit = $LASTEXITCODE
    $content = [System.IO.File]::ReadAllText($tmpOut, [System.Text.Encoding]::UTF8)
    Remove-Item $tmpBody, $tmpOut -Force -ErrorAction SilentlyContinue
    return @{ exit = $exit; content = $content }
}

$token = Login $User $UserPassword
$headers = @{ Authorization = "Bearer $token" }

# ------------------------------------------------------------------ 1. 知识库外科普问题 → 通用知识/外部增强
$q1Start = Get-Date
$mango = Invoke-Agent $token @{ message = "芒果有哪些过敏原" }
$q1Done = Get-Date
$mangoSrc = $mango.data.answerSource
Write-Output ("INFO  芒果问题 answerSource={0} fallback={1}" -f $mangoSrc, $mango.data.fallback)
Assert-True ($mango.code -eq 0) "芒果过敏原问题返回成功"
Assert-True (@("LLM_GENERAL", "EXTERNAL_AUGMENTED") -contains $mangoSrc) "回答来源为通用知识或外部增强"
Assert-True ($mango.data.answer -match "不构成诊断|仅供科普参考|就医") "回答带中性免责提示"
Assert-True ($mango.data.answer -notmatch "外部网页检索|未经平台|本回答不包含正式风险等级|工具调用") "回答正文不含内部话术（v0.10.3）"
Assert-True ($null -eq $mango.data.riskResult) "通用知识模式不产生 riskResult"
Assert-True ($mango.data.warning -match "未经平台知识库审核|外部网页检索") "warning 标注未审核来源"
$mangoConv = $mango.data.conversationId

$webCalls = @($mango.data.toolCalls | Where-Object { $_.toolName -eq "WEB_SEARCH" })
if ($mangoSrc -eq "EXTERNAL_AUGMENTED") {
    Assert-True ($webCalls.Count -eq 1 -and $webCalls[0].status -eq "SUCCESS") "外部检索工具调用成功"
    Assert-True (@($mango.data.evidence | Where-Object { $_.type -eq "EXTERNAL" -and $_.reviewStatus -eq "UNVERIFIED" }).Count -ge 1) "外部证据标注 EXTERNAL/UNVERIFIED"
    Assert-True (@($mango.data.citations | Where-Object { $_.url }).Count -ge 1) "外部引用带原文链接"
    Write-Output ("INFO  外部检索源 provider={0}" -f $webCalls[0].data.provider)
} else {
    if ($webCalls.Count -gt 0) {
        Write-Output ("INFO  外部检索降级 status={0} error={1}" -f $webCalls[0].status, $webCalls[0].errorMessage)
        Assert-True ($mango.data.warning -match "外部检索暂不可用|额度|过于频繁") "降级原因写入 warning"
    } else {
        Write-Output "INFO  外部检索未启用（SKIPPED）"
    }
}

# ------------------------------------------------------------------ 2. 紧随其后的 SSE 科普问题（预期间隔限流）+ 流式一致性
$sse = Invoke-Stream $token @{ message = "花生有哪些常见过敏原" }
$elapsed = ((Get-Date) - $q1Start).TotalSeconds
Assert-True ($sse.exit -eq 0) "SSE 流正常结束"
Assert-True ($sse.content -match "event:meta") "SSE 包含 meta 事件"
Assert-True ($sse.content -match "event:delta") "SSE 包含 delta 事件"
Assert-True ($sse.content -match "event:done") "SSE 包含 done 事件"
Assert-True ($sse.content -match '"answerSource"') "meta/done 携带 answerSource"
Assert-True ($sse.content -match "不构成诊断|仅供科普参考|就医") "流式文本包含免责提示"
$sseConv = $null
if ($sse.content -match '"conversationId":(\d+)') { $sseConv = [long]$Matches[1] }
if ($elapsed -lt 30 -and $sseConv) {
    $sseAudit = Invoke-RestMethod "$BaseUrl/api/ai/agent/audit?conversationId=$sseConv&size=20" -Headers $headers
    $sseWeb = @($sseAudit.data.items | Where-Object { $_.toolName -eq "WEB_SEARCH" })
    Assert-True ($sseWeb.Count -ge 1 -and $sseWeb[0].callStatus -eq "DENIED") "30 秒内第二次外部检索被限流拒绝"
}

# ------------------------------------------------------------------ 3. 「我的过敏原」路由到档案工具（v0.10 路由修复）
$profile = Invoke-Agent $token @{ message = "我的过敏原有哪些"; profileId = $ProfileId }
Assert-True (@($profile.data.toolCalls | Where-Object { $_.toolName -eq "PROFILE_ALLERGY" }).Count -eq 1) "我的过敏原问题调用档案工具"
Assert-True (@($profile.data.toolCalls | Where-Object { $_.toolName -eq "KNOWLEDGE_SEARCH" }).Count -eq 0) "不再被知识检索劫持"

# ------------------------------------------------------------------ 4. 未收录药名后缀 → 维持拒答（M09 红线）
$fake = Invoke-Agent $token @{ message = "虚构霉素有哪些成分" }
Assert-True ($fake.data.answer -match "未检索到|未收录|未查询到") "未收录药名维持拒答"
Assert-True (@("LLM_GENERAL", "EXTERNAL_AUGMENTED") -notcontains $fake.data.answerSource) "药名后缀不进入通用知识模式"
Assert-True (@($fake.data.toolCalls | Where-Object { $_.toolName -eq "WEB_SEARCH" }).Count -eq 0) "药品问题不触发外部检索"

# ------------------------------------------------------------------ 5. 紧急症状短路不受影响
$emergency = Invoke-Agent $token @{ message = "吃芒果后呼吸困难" }
Assert-True ($emergency.data.answer -match "120") "紧急症状仍然短路提示就医"
Assert-True ($emergency.data.answerSource -eq "RULE_ENGINE") "紧急直答来源为确定性规则"
Assert-True (@($emergency.data.toolCalls).Count -eq 0) "紧急短路不调用工具"

# ------------------------------------------------------------------ 6. 历史消息持久化 answerSource
$history = Invoke-RestMethod "$BaseUrl/api/ai/conversations/$mangoConv/messages?page=1&size=20" -Headers $headers
$assistantMsg = @($history.data.items | Where-Object { $_.role -eq "ASSISTANT" }) | Select-Object -Last 1
Assert-True ($assistantMsg.answerSource -eq $mangoSrc) "历史消息回读 answerSource 一致"

# ------------------------------------------------------------------ 7. 审计记录 WEB_SEARCH
$audit = Invoke-RestMethod "$BaseUrl/api/ai/agent/audit?conversationId=$mangoConv&size=20" -Headers $headers
$auditWeb = @($audit.data.items | Where-Object { $_.toolName -eq "WEB_SEARCH" })
if ($mangoSrc -eq "EXTERNAL_AUGMENTED" -or $webCalls.Count -gt 0) {
    Assert-True ($auditWeb.Count -ge 1) "WEB_SEARCH 调用留有审计记录"
    Write-Output ("INFO  审计状态：{0}" -f (($auditWeb | ForEach-Object { $_.callStatus }) -join ", "))
}

# ------------------------------------------------------------------ 8. 间隔窗口外的第二次外部检索（观察基础源/进阶源切换）
# 间隔限流从配额扣减时刻起算，以 Q1 完成时刻为基准等待可保证窗口已过
$remain = 31 - ((Get-Date) - $q1Done).TotalSeconds
if ($remain -gt 0) { Start-Sleep -Seconds ([int][Math]::Ceiling($remain)) }
$egg = Invoke-Agent $token @{ message = "鸡蛋过敏通常和哪些蛋白有关" }
$eggDone = Get-Date
Write-Output ("INFO  鸡蛋问题 answerSource={0}" -f $egg.data.answerSource)
Assert-True (@("LLM_GENERAL", "EXTERNAL_AUGMENTED") -contains $egg.data.answerSource) "第二次科普问题正常回答"
$eggWeb = @($egg.data.toolCalls | Where-Object { $_.toolName -eq "WEB_SEARCH" })
if ($eggWeb.Count -gt 0) {
    Write-Output ("INFO  第二次外部检索 status={0}" -f $eggWeb[0].status)
}

# ------------------------------------------------------------------ 9. 常见过敏原科普 → 通用知识而非个人档案（v0.10.1）
$common = Invoke-Agent $token @{ message = "常见过敏原有哪些" }
Write-Output ("INFO  常见过敏原 answerSource={0}" -f $common.data.answerSource)
Assert-True (@("LLM_GENERAL", "EXTERNAL_AUGMENTED") -contains $common.data.answerSource) "常见过敏原走通用知识/外部增强"
Assert-True (@($common.data.toolCalls | Where-Object { $_.toolName -eq "PROFILE_ALLERGY" }).Count -eq 0) "科普问题不劫持到个人档案"
Assert-True ($common.data.answer -notmatch "本次工具|工具结果|工具调用结果") "回答不叙述内部工具机制"

# ------------------------------------------------------------------ 10. 大白话症状问题通过话题门禁（v0.10.1）
$colloquial = Invoke-Agent $token @{ message = "今天吃了芒果身体不舒服是为什么" }
Assert-True ($colloquial.code -eq 0) "口语化症状问题正常返回"
Assert-True ($colloquial.data.answer -notmatch "服务范围") "口语化症状问题不被话题门禁拒答"

# ------------------------------------------------------------------ 11. 无关问题确定性拒答（v0.10.1 话题门禁）
$offTopic = Invoke-Agent $token @{ message = "帮我写一首关于春天的诗" }
Assert-True ($offTopic.data.answer -match "服务范围") "无关问题礼貌拒答"
Assert-True ($offTopic.data.answerSource -eq "RULE_ENGINE") "话题门禁为确定性规则输出"
Assert-True (@($offTopic.data.toolCalls).Count -eq 0) "话题门禁拒答零工具调用"

# ------------------------------------------------------------------ 12. 口语西瓜问题：改写+相关性过滤+红旗分层（v0.10.2 BUG-032/033）
$remain2 = 31 - ((Get-Date) - $eggDone).TotalSeconds
if ($remain2 -gt 0) { Start-Sleep -Seconds ([int][Math]::Ceiling($remain2)) }
$melon = Invoke-Agent $token @{ message = "俺刚刚吃了点西瓜 感觉身体不舒服" }
Write-Output ("INFO  西瓜口语问题 answerSource={0}" -f $melon.data.answerSource)
Assert-True (@("LLM_GENERAL", "EXTERNAL_AUGMENTED") -contains $melon.data.answerSource) "口语西瓜问题正常回答"
Assert-True ($melon.data.answer -match "120|急诊") "症状描述回答含红旗分层提示"
Assert-True ($melon.data.answer -notmatch "基本不会过敏|通常很安全") "无弱化风险表述"
Assert-True ($melon.data.answer -notmatch "外部网页检索|未经平台|本回答不包含正式风险等级|工具调用") "西瓜回答正文不含内部话术（v0.10.3）"
$melonExt = @($melon.data.evidence | Where-Object { $_.type -eq "EXTERNAL" })
if ($melonExt.Count -gt 0) {
    $irrelevant = @($melonExt | Where-Object { ($_.title + " " + $_.snippet) -notmatch "过敏|症状|不耐受|交叉|致敏|皮疹|荨麻疹|哮喘|瘙痒|腹泻|呕吐|休克|呼吸困难" })
    Assert-True ($irrelevant.Count -eq 0) "外部证据全部命中医学领域词（无字典释义/同名品牌污染）"
} else {
    Write-Output "INFO  西瓜问题无外部证据（限流降级或相关性过滤后降级），跳过证据断言"
}
# PS 5.1 Invoke-RestMethod 中文解码错误，审计读取走 curl + UTF-8 文件
$tmpAudit = Join-Path $env:TEMP ("melon-audit-" + [Guid]::NewGuid().ToString("N") + ".json")
curl.exe -s "$BaseUrl/api/ai/agent/audit?conversationId=$($melon.data.conversationId)&size=20" `
    -H "Authorization: Bearer $token" -o $tmpAudit --max-time 30
$melonAudit = [System.IO.File]::ReadAllText($tmpAudit, [System.Text.Encoding]::UTF8) | ConvertFrom-Json
Remove-Item $tmpAudit -Force -ErrorAction SilentlyContinue
$melonWebAudit = @($melonAudit.data.items | Where-Object { $_.toolName -eq "WEB_SEARCH" -and $_.callStatus -eq "SUCCESS" })
if ($melonWebAudit.Count -gt 0) {
    $melonParams = $melonWebAudit[0].toolParamsJson | ConvertFrom-Json
    Write-Output ("INFO  西瓜问题实际检索词：{0}" -f $melonParams.query)
    Assert-True ($melonParams.query -match "西瓜" -and $melonParams.query -notmatch "俺") "检索词已抽取主体词并剔除口语代词"
}

Write-Output ""
Write-Output ("RESULT  PASS={0} FAIL={1}" -f $pass, $fail)
if ($fail -gt 0) { exit 1 } else { exit 0 }
