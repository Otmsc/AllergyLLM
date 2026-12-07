# 药安鉴 v0.10.4 身份净化 + 管理端对话审计 + 定时清理 真实接口验证
# 前置：后端 0.10.4 已启动（LLM_API_KEY 已配置；无表结构变更）
# 用法：.\scripts\verify_admin_ai_audit.ps1 -BaseUrl http://127.0.0.1:8081
param(
    [string]$BaseUrl = "http://127.0.0.1:8081",
    [string]$User = "user",
    [string]$UserPassword = "123456",
    [string]$Admin = "admin",
    [string]$AdminPassword = "123456"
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

# PS 5.1 Invoke-RestMethod 对无 charset 的 JSON 响应中文解码错误，统一走 curl + UTF-8 文件
function Invoke-Json([string]$method, [string]$url, [string]$token, [hashtable]$payload) {
    $tmpOut = Join-Path $env:TEMP ("audit-out-" + [Guid]::NewGuid().ToString("N") + ".json")
    $curlArgs = @("-s", "-X", $method, $url, "-o", $tmpOut, "--max-time", "180",
        "-w", "%{http_code}")
    if ($token) { $curlArgs += @("-H", "Authorization: Bearer $token") }
    $tmpBody = $null
    if ($payload) {
        $tmpBody = Join-Path $env:TEMP ("audit-body-" + [Guid]::NewGuid().ToString("N") + ".json")
        [System.IO.File]::WriteAllText($tmpBody, ($payload | ConvertTo-Json),
            (New-Object System.Text.UTF8Encoding($false)))
        $curlArgs += @("-H", "Content-Type: application/json", "-d", "@$tmpBody")
    }
    $httpCode = & curl.exe @curlArgs
    if ($LASTEXITCODE -ne 0) { throw "curl 调用失败：exit=$LASTEXITCODE" }
    $json = [System.IO.File]::ReadAllText($tmpOut, [System.Text.Encoding]::UTF8)
    Remove-Item $tmpOut -Force -ErrorAction SilentlyContinue
    if ($tmpBody) { Remove-Item $tmpBody -Force -ErrorAction SilentlyContinue }
    $data = $null
    if ($json) { try { $data = $json | ConvertFrom-Json } catch { $data = $null } }
    return @{ status = [int]$httpCode; data = $data }
}

$adminToken = Login $Admin $AdminPassword
$userToken = Login $User $UserPassword
Assert-True ([bool]$adminToken) "管理员登录成功"
Assert-True ([bool]$userToken) "普通用户登录成功"

# ------------------------------------------------------------------ 1. 审计保留策略
$policy = Invoke-Json GET "$BaseUrl/api/admin/ai/audit-policy" $adminToken $null
Assert-True ($policy.status -eq 200 -and $policy.data.code -eq 0) "audit-policy 返回成功"
Assert-True ($policy.data.data.retentionDays -eq 90) "默认保留天数 90"
Assert-True ($policy.data.data.cleanupEnabled -eq $true) "自动清理默认开启"

# ------------------------------------------------------------------ 2. 权限边界
$anon = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations" $null $null
Assert-True ($anon.status -eq 401) "未登录访问对话审计返回 401"
$asUser = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations" $userToken $null
Assert-True ($asUser.status -eq 403) "普通用户访问对话审计返回 403"
$cleanupAsUser = Invoke-Json POST "$BaseUrl/api/admin/ai/cleanup" $userToken $null
Assert-True ($cleanupAsUser.status -eq 403) "普通用户调用清理接口返回 403"

# ------------------------------------------------------------------ 3. 用户科普提问：warning 身份净化（v0.10.4）
$mango = Invoke-Json POST "$BaseUrl/api/ai/agent/chat" $userToken @{ message = "芒果有哪些过敏原" }
Assert-True ($mango.status -eq 200 -and $mango.data.code -eq 0) "芒果过敏原问题返回成功"
$answer = $mango.data.data.answer
$warning = $mango.data.data.warning
$src = $mango.data.data.answerSource
$convId = $mango.data.data.conversationId
Write-Output ("INFO  answerSource={0} conversationId={1}" -f $src, $convId)
Assert-True ([bool]$src) "answerSource 非空"
Assert-True ($warning -notmatch "未经平台知识库审核|外部网页检索|额度|外部检索暂不可用|过于频繁") "warning 不含未审核/外部检索/限额话术"
Assert-True ($warning -match "不构成诊断") "warning 保留基础免责"
Assert-True ($warning -match "未命中不等于安全") "知识库证据不足时保留红线提示"
Assert-True ($answer -notmatch "外部网页检索|未经平台|工具调用|本次工具") "回答正文不含内部话术"
Assert-True ($answer -match "过敏") "回答内容切题"

# ------------------------------------------------------------------ 4. 管理端会话列表（含用户名）
$list = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations?username=$User&page=1&size=50" $adminToken $null
Assert-True ($list.status -eq 200 -and $list.data.code -eq 0) "会话审计分页返回成功"
$rows = @($list.data.data.items)
Assert-True ($rows.Count -ge 1 -and @($rows | Where-Object { $_.username -eq $User }).Count -eq $rows.Count) "用户名过滤生效且携带 username"
$mine = @($rows | Where-Object { $_.conversationId -eq $convId })
Assert-True ($mine.Count -eq 1) "新会话出现在审计列表"
$totalBefore = $list.data.data.total

# ------------------------------------------------------------------ 5. 管理端消息回读（证据/工具/来源/warning 完整）
$msgs = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations/$convId/messages" $adminToken $null
Assert-True ($msgs.status -eq 200 -and $msgs.data.code -eq 0) "消息回读返回成功"
$assistant = @($msgs.data.data.items | Where-Object { $_.role -eq "ASSISTANT" }) | Select-Object -Last 1
Assert-True ($assistant.answerSource -eq $src) "审计消息 answerSource 与实时回答一致"
Assert-True ($assistant.warning -eq $warning) "审计消息 warning 与实时回答一致"
$chatEvidence = @($mango.data.data.evidence)
$auditEvidence = @($assistant.evidence)
Assert-True ($auditEvidence.Count -eq $chatEvidence.Count) "审计消息证据条数与实时回答一致（检索了哪些知识）"
$chatTools = @($mango.data.data.toolCalls)
$auditTools = @($assistant.toolCalls)
Assert-True ($auditTools.Count -eq $chatTools.Count) "审计消息工具调用摘要与实时回答一致"
Assert-True ($null -ne $assistant.recordStatus) "审计消息携带 recordStatus"

# ------------------------------------------------------------------ 6. 管理端工具调用审计
$tools = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations/$convId/tools" $adminToken $null
Assert-True ($tools.status -eq 200 -and $tools.data.code -eq 0) "工具审计返回成功"
$toolRows = @($tools.data.data.items)
if ($chatTools.Count -gt 0) {
    Assert-True ($toolRows.Count -ge 1 -and [bool]$toolRows[0].toolName) "工具审计含调用记录与工具名"
    $ks = @($toolRows | Where-Object { $_.toolName -eq "KNOWLEDGE_SEARCH" })
    if ($ks.Count -gt 0) {
        $params = $ks[0].toolParamsJson | ConvertFrom-Json
        Write-Output ("INFO  KNOWLEDGE_SEARCH 检索词：{0}" -f $params.question)
        Assert-True ([bool]$params.question) "知识检索工具留有检索词"
    }
} else {
    Write-Output "INFO  本次回答零工具调用，跳过工具记录断言"
}

# ------------------------------------------------------------------ 7. 手动清理（保留 90 天，不得删除近期真实数据）
$cleanup = Invoke-Json POST "$BaseUrl/api/admin/ai/cleanup" $adminToken $null
Assert-True ($cleanup.status -eq 200 -and $cleanup.data.code -eq 0) "手动清理返回成功"
$result = $cleanup.data.data
Write-Output ("INFO  清理结果 retentionDays={0} cutoff={1} conversations={2} messages={3} toolLogs={4}" -f `
    $result.retentionDays, $result.cutoff, $result.conversations, $result.messages, $result.toolLogs)
Assert-True ($result.retentionDays -eq 90) "清理按配置保留 90 天"
$cutoff = [datetime]$result.cutoff
Assert-True ($cutoff -lt (Get-Date).AddDays(-89)) "清理截止时间早于 89 天前（只删超期数据）"
$msgsAfter = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations/$convId/messages" $adminToken $null
Assert-True ($msgsAfter.data.data.total -eq $msgs.data.data.total) "清理后近期消息完好"
$listAfter = Invoke-Json GET "$BaseUrl/api/admin/ai/conversations?username=$User&page=1&size=50" $adminToken $null
Assert-True ($listAfter.data.data.total -eq $totalBefore) "清理后近期会话完好"

# ------------------------------------------------------------------ 8. 测试数据清理（软删除本次测试会话）
$del = Invoke-Json DELETE "$BaseUrl/api/ai/conversations/$convId" $userToken $null
Assert-True ($del.status -eq 200 -and $del.data.code -eq 0) "测试会话已软删除"

Write-Output ""
Write-Output ("RESULT  PASS={0} FAIL={1}" -f $pass, $fail)
if ($fail -gt 0) { exit 1 } else { exit 0 }
