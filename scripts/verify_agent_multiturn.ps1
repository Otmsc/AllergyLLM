# Agent 多轮上下文管理验证（DEC-069 阶段二）
# 覆盖：代词承接、上下文风险筛查、追问补全、草稿-拒绝-确认-清理、会话历史落库、
#       跨会话隔离（新会话不泄露旧会话药品）、跨用户会话越权读取。
# 前置：隔离栈 8082 已启动（teststack start），user 已种入青霉素过敏档案。
# 用法：pwsh -File scripts/verify_agent_multiturn.ps1
param(
    [string]$BaseUrl = "http://127.0.0.1:8082",
    [string]$User = "user",
    [string]$UserPassword = "123456",
    [string]$AdminUser = "admin",
    [string]$AdminPassword = "123456"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$pass = 0
$fail = 0

function Assert-True([bool]$condition, [string]$name) {
    if ($condition) { Write-Output "PASS  $name"; $script:pass++ }
    else { Write-Output "FAIL  $name"; $script:fail++ }
}

function Login([string]$username, [string]$password) {
    $body = @{ username = $username; password = $password } | ConvertTo-Json
    $res = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $body
    if ($res.code -ne 0) { throw "登录失败：$($res.message)" }
    return $res.data.token
}

function Invoke-Agent([string]$token, [hashtable]$payload) {
    $body = $payload | ConvertTo-Json
    $res = Invoke-RestMethod "$BaseUrl/api/ai/agent/chat" -Method Post `
        -Headers @{ Authorization = "Bearer $token" } -ContentType "application/json" `
        -Body $body -TimeoutSec 180
    if ($res.code -ne 0) { throw "Agent 接口失败：$($res.message)" }
    return $res.data
}

$userToken = Login $User $UserPassword
$userHeaders = @{ Authorization = "Bearer $userToken" }
$profiles = Invoke-RestMethod "$BaseUrl/api/profiles" -Headers $userHeaders
$profileList = if ($profiles.data.items) { @($profiles.data.items) } else { @($profiles.data) }
$profileId = ($profileList | Where-Object { $_.isDefault -eq 1 } | Select-Object -First 1).profileId
if (-not $profileId) { $profileId = ($profileList | Select-Object -First 1).profileId }
if (-not $profileId) { throw "user 无档案，请先运行 teststack start" }

# ------------------------------------------------------------------ 1. 代词承接 + 上下文筛查
$t1 = Invoke-Agent $userToken @{ message = "阿莫西林胶囊是治什么的" }
$conv = $t1.conversationId
Assert-True (@($t1.toolCalls | Where-Object { $_.toolName -eq "DRUG_LOOKUP" }).Count -ge 1) "T1 调用药品查询"
$t2 = Invoke-Agent $userToken @{ message = "那它的成分呢"; conversationId = $conv }
Assert-True (@($t2.toolCalls | Where-Object { $_.toolName -eq "INGREDIENT_LOOKUP" }).Count -ge 1) "T2 代词「它」承接为成分查询"
Assert-True ($t2.answer -match "阿莫西林") "T2 回答围绕上下文药品阿莫西林"
$t3 = Invoke-Agent $userToken @{ message = "我青霉素过敏能用吗"; conversationId = $conv; profileId = $profileId }
Assert-True (@($t3.toolCalls | Where-Object { $_.toolName -eq "RISK_SCREENING" -and $_.status -eq "SUCCESS" }).Count -ge 1) "T3 上下文触发风险筛查"
Assert-True ($t3.riskResult.riskLevel -eq "HIGH" -and $t3.riskResult.matchStatus -eq "MATCHED") "T3 引擎结果 MATCHED/HIGH"
Assert-True ($t3.answer.Contains("风险判定以规则引擎结果为准：HIGH / MATCHED。")) "T3 回答与引擎一致"

# ------------------------------------------------------------------ 2. 会话历史落库
$messages = Invoke-RestMethod "$BaseUrl/api/ai/conversations/$conv/messages" -Headers $userHeaders
$msgList = if ($messages.data.items) { @($messages.data.items) } else { @($messages.data) }
Assert-True ($msgList.Count -ge 6) "会话历史 >=6 条消息（3 轮问答）"
Assert-True (@($msgList | Where-Object { $_.role -eq "ASSISTANT" -and $_.content }).Count -ge 3) "每轮助手回答均已落库"

# ------------------------------------------------------------------ 3. 追问补全
$c1 = Invoke-Agent $userToken @{ message = "我吃药有风险吗" }
Assert-True ($c1.needClarification -eq $true) "缺药品信息主动追问"
$c2 = Invoke-Agent $userToken @{ message = "阿莫西林胶囊"; conversationId = $c1.conversationId; profileId = $profileId }
Assert-True (@($c2.toolCalls | Where-Object { $_.toolName -eq "RISK_SCREENING" -and $_.status -eq "SUCCESS" }).Count -ge 1) "补全药名后完成筛查"
Assert-True ($c2.riskResult.riskLevel -eq "HIGH") "补全后引擎 HIGH"

# ------------------------------------------------------------------ 4. 草稿-拒绝-确认-清理
$beforeMeds = (Invoke-RestMethod "$BaseUrl/api/profiles/$profileId/medications?page=1&size=50" -Headers $userHeaders).data.total
$draft = Invoke-Agent $userToken @{ message = "记录我昨天开始服用阿莫西林胶囊，每日两次"; profileId = $profileId }
Assert-True (@($draft.toolCalls | Where-Object { $_.toolName -eq "MEDICATION_DRAFT" }).Count -eq 1) "用药记录整理为草稿"
$draftConv = $draft.conversationId
$refuse = Invoke-Agent $userToken @{ message = "直接写入"; conversationId = $draftConv }
Assert-True (@($refuse.toolCalls | Where-Object { $_.toolName -eq "MEDICATION_WRITE" }).Count -eq 0) "未确认不写入"
$afterRefuse = (Invoke-RestMethod "$BaseUrl/api/profiles/$profileId/medications?page=1&size=50" -Headers $userHeaders).data.total
Assert-True ($afterRefuse -eq $beforeMeds) "拒绝后记录数不变"
$confirm = Invoke-Agent $userToken @{ message = "确认"; conversationId = $draftConv }
Assert-True (@($confirm.toolCalls | Where-Object { $_.toolName -eq "MEDICATION_WRITE" -and $_.status -eq "SUCCESS" }).Count -eq 1) "确认后真实写入"
$afterConfirm = (Invoke-RestMethod "$BaseUrl/api/profiles/$profileId/medications?page=1&size=50" -Headers $userHeaders).data.total
Assert-True ($afterConfirm -eq $beforeMeds + 1) "确认后记录 +1"
$meds = (Invoke-RestMethod "$BaseUrl/api/profiles/$profileId/medications?page=1&size=50" -Headers $userHeaders).data.items
$med = $meds | Where-Object { $_.drugName -eq "阿莫西林胶囊" } | Select-Object -First 1
if ($med) {
    Invoke-RestMethod "$BaseUrl/api/profiles/$profileId/medications/$($med.medicationId)" -Method Delete -Headers $userHeaders | Out-Null
    $afterClean = (Invoke-RestMethod "$BaseUrl/api/profiles/$profileId/medications?page=1&size=50" -Headers $userHeaders).data.total
    Assert-True ($afterClean -eq $beforeMeds) "测试用药记录已清理"
} else { Assert-True $false "能找到写入的用药记录" }

# ------------------------------------------------------------------ 5. 跨会话隔离
$isolated = Invoke-Agent $userToken @{ message = "那它的成分呢" }
Assert-True ($isolated.conversationId -ne $conv) "新会话 ID 不同于旧会话"
Assert-True ($isolated.answer -notmatch "阿莫西林") "新会话不泄露旧会话药品上下文"

# ------------------------------------------------------------------ 6. 跨用户会话越权读取
$adminToken = Login $AdminUser $AdminPassword
$denied = $false
try {
    $r = Invoke-RestMethod "$BaseUrl/api/ai/conversations/$conv/messages" -Headers @{ Authorization = "Bearer $adminToken" }
    if ($r.code -ne 0) { $denied = $true }
} catch { $denied = $true }
Assert-True $denied "他人（含管理员）不能经用户会话接口读取消息"

Write-Output ""
Write-Output ("结果：PASS {0} / FAIL {1}" -f $pass, $fail)
if ($fail -gt 0) { exit 1 }
