# Agent 故障注入与降级验证（DEC-069 阶段二/四）
# 覆盖：T1 工具超时重试与双份审计、T2 LLM Key 错误（非流式降级 + SSE error→done）、
#       T3 数据库断连干净报错与恢复自愈（Hikari 连接池无需重启后端）。
# 安全守卫：仅允许隔离栈 8082/3307；停库前校验端口持有者与记录 PID 及 datadir 一致；
#           阶段间恢复默认环境。不触碰共享 3306 / IDE 8080 / 生产服务器。
# 前置：teststack start 已启动隔离栈（jar 0.11.1，V010 已执行）。
# 用法：pwsh -File scripts/verify_agent_faults.ps1
param(
    [string]$BaseUrl = "http://127.0.0.1:8082",
    [string]$User = "user",
    [string]$UserPassword = "123456"
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
if ($BaseUrl -notmatch ':8082(/|$)') { throw "故障注入仅允许对隔离栈 8082 执行，拒绝目标 $BaseUrl" }

$root = Split-Path -Parent $PSScriptRoot
$teststack = Join-Path $root 'scripts\teststack\teststack.ps1'
$runDir = Join-Path $root 'backend\.run\teststack'
$mysqladmin = 'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysqladmin.exe'
$env:MYSQL_PWD = ''   # 隔离实例 root 空密码，防止继承外部 MYSQL_PWD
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

function Invoke-Agent([string]$token, [string]$message, [int]$timeoutSec = 120) {
    $body = @{ message = $message } | ConvertTo-Json
    return Invoke-RestMethod "$BaseUrl/api/ai/agent/chat" -Method Post `
        -Headers @{ Authorization = "Bearer $token" } -ContentType "application/json" `
        -Body $body -TimeoutSec $timeoutSec
}

function Restart-Backend([hashtable]$overrides) {
    if ($overrides -and $overrides.Count -gt 0) {
        $f = Join-Path $runDir 'fault-env.json'
        $overrides | ConvertTo-Json | Set-Content -Path $f -Encoding utf8
        & pwsh -File $teststack restart-backend -ExtraEnvJson $f
    } else {
        & pwsh -File $teststack restart-backend
    }
    if ($LASTEXITCODE -ne 0) { throw "restart-backend 失败 exit=$LASTEXITCODE" }
}

# ------------------------------------------------------------------ T1 工具超时
Write-Output "== T1 工具超时（AGENT_TOOL_TIMEOUT_MS=1， KNOWLEDGE_SEARCH 重试一次） =="
try {
    Restart-Backend @{ AGENT_TOOL_TIMEOUT_MS = '1' }
    $token = Login $User $UserPassword
    $res = Invoke-Agent $token '青霉素类过敏用药有哪些注意事项'
    Assert-True ($res.code -eq 0) "T1 接口正常返回（降级而非报错）"
    $ksFailed = @($res.data.toolCalls | Where-Object {
        $_.toolName -eq 'KNOWLEDGE_SEARCH' -and $_.status -eq 'FAILED' })
    Assert-True ($ksFailed.Count -ge 1) "T1 工具视图 KNOWLEDGE_SEARCH=FAILED"
    Assert-True ($res.data.answer -match '知识库检索暂时未能完成') "T1 回答明示检索未完成（不误报未收录）"
    Assert-True ($res.data.answer -notmatch '未查询到与问题相关的信息') "T1 不把执行失败表述成证据不足"
    $audit = Invoke-RestMethod "$BaseUrl/api/ai/agent/audit?conversationId=$($res.data.conversationId)&page=1&size=50" `
        -Headers @{ Authorization = "Bearer $token" }
    $failedAudit = @($audit.data.items | Where-Object {
        $_.toolName -eq 'KNOWLEDGE_SEARCH' -and $_.callStatus -eq 'FAILED' })
    Assert-True ($failedAudit.Count -ge 2) "T1 审计记录两次尝试均 FAILED（超时重试留痕）"
} catch {
    Assert-True $false "T1 异常：$($_.Exception.Message)"
}

# ------------------------------------------------------------------ T2 LLM Key 错误
Write-Output "== T2 LLM Key 错误（非流式降级 + SSE error→done） =="
try {
    Restart-Backend @{ LLM_API_KEY = 'sk-invalid-dec069-fault-test' }
    $token = Login $User $UserPassword
    $res = Invoke-Agent $token '阿司匹林肠溶片的成分是什么'
    Assert-True ($res.code -eq 0) "T2 非流式接口正常返回"
    Assert-True ($res.data.fallback -eq $true) "T2 fallback=true"
    Assert-True ($res.data.provider -eq 'AGENT_RULE_ROUTER') "T2 provider=AGENT_RULE_ROUTER"
    Assert-True ($res.data.model -eq 'deterministic-v1') "T2 model=deterministic-v1"
    Assert-True ($res.data.warning -match '模型服务不可用') "T2 warning 明示模型服务不可用"
    Assert-True ([string]$res.data.answer.Length -gt 0) "T2 本地模板回答非空"
    # SSE：中文请求体写入 ASCII 临时路径文件，避免命令行编码问题
    $sseBody = Join-Path $env:TEMP 'dec069-fault-sse-body.json'
    [IO.File]::WriteAllText($sseBody, (@{ message = '阿司匹林肠溶片的成分是什么' } | ConvertTo-Json),
        (New-Object Text.UTF8Encoding $false))
    $sseOut = & curl.exe -N -s --max-time 90 -X POST "$BaseUrl/api/ai/agent/chat/stream" `
        -H "Authorization: Bearer $token" -H "Content-Type: application/json" `
        -H "Accept: text/event-stream" --data-binary "@$sseBody" 2>$null
    $sseText = ($sseOut | Out-String)
    Assert-True ($sseText -match 'event:\s*error') "T2 SSE 发出 error 事件"
    Assert-True ($sseText -match 'event:\s*done') "T2 SSE error 后仍完成 done（本地降级流）"
    Remove-Item $sseBody -ErrorAction SilentlyContinue
} catch {
    Assert-True $false "T2 异常：$($_.Exception.Message)"
}

# 恢复默认环境（T3 需要真实 Key 与默认超时）
Write-Output "== 恢复默认环境 =="
try {
    Restart-Backend @{}
    Remove-Item (Join-Path $runDir 'fault-env.json') -ErrorAction SilentlyContinue
    Write-Output "默认环境已恢复"
} catch {
    Assert-True $false "恢复默认环境失败：$($_.Exception.Message)"
}

# ------------------------------------------------------------------ T3 数据库断连与自愈
Write-Output "== T3 数据库断连（停 3307）与恢复自愈 =="
try {
    $token = Login $User $UserPassword   # 断库前取好 token（JWT 无状态）
    # 守卫：端口持有者必须等于记录 PID 且 datadir 指向隔离实例
    $pidFile = Join-Path $runDir 'mysql.pid'
    $recorded = [int](Get-Content $pidFile -Raw).Trim()
    $conn = Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue
    if (-not $conn) { throw "3307 未监听，无法执行断连测试" }
    $owner = ($conn | Select-Object -First 1).OwningProcess
    $cmd = [string](Get-CimInstance Win32_Process -Filter "ProcessId=$owner").CommandLine
    if ($owner -ne $recorded -or $cmd -notlike '*--datadir=D:\mysql\allergy-teststack*') {
        throw "3307 持有者(pid=$owner)与隔离栈记录(pid=$recorded)不一致，拒绝停机"
    }
    & $mysqladmin --host=127.0.0.1 --port=3307 -uroot shutdown 2>$null
    $down = $false
    for ($i = 0; $i -lt 20; $i++) {
        Start-Sleep -Seconds 1
        if (-not (Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue)) {
            $down = $true; break
        }
    }
    Assert-True $down "T3 隔离 MySQL 3307 已停机"

    $health = Invoke-WebRequest "$BaseUrl/actuator/health" -SkipHttpErrorCheck -TimeoutSec 15
    Assert-True ($health.StatusCode -eq 503) "T3 断连期间 health 返回 503/DOWN"

    $watch = [Diagnostics.Stopwatch]::StartNew()
    $cleanError = $false
    $detail = ''
    try {
        $res = Invoke-Agent $token '阿莫西林胶囊是治什么的' 45
        if ($res.code -ne 0) { $cleanError = $true; $detail = "code=$($res.code) $($res.message)" }
        else { $detail = '断库期间竟然返回成功' }
    } catch {
        $msg = $_.Exception.Message
        if ($msg -match 'canceled|timed out|timeout') { $detail = "超时无响应：$msg" }
        else { $cleanError = $true; $detail = "HTTP 错误响应：$msg" }
    }
    $watch.Stop()
    Assert-True ($cleanError -and $watch.Elapsed.TotalSeconds -lt 45) `
        ("T3 断连时 45s 内干净报错（{0}s，{1}）" -f [Math]::Round($watch.Elapsed.TotalSeconds, 1), $detail)

    # 恢复：teststack start 幂等拉起 MySQL；后端不重启，验证连接池自愈
    & pwsh -File $teststack start
    if ($LASTEXITCODE -ne 0) { throw "teststack start 恢复失败 exit=$LASTEXITCODE" }
    $up = $false
    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Seconds 2
        try {
            if ((Invoke-RestMethod "$BaseUrl/actuator/health" -TimeoutSec 3).status -eq 'UP') { $up = $true; break }
        } catch { }
    }
    Assert-True $up "T3 恢复后 health 回到 UP（后端未重启）"
    $res = Invoke-Agent $token '阿莫西林胶囊是治什么的'
    Assert-True ($res.code -eq 0 -and [string]$res.data.answer.Length -gt 0) "T3 恢复后对话成功（连接池自愈）"
} catch {
    Assert-True $false "T3 异常：$($_.Exception.Message)"
}

# ------------------------------------------------------------------ 兜底与汇总
if (-not (Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue)) {
    Write-Output "兜底：3307 未监听，执行 teststack start"
    & pwsh -File $teststack start
}
Write-Output ""
Write-Output ("RESULT pass={0} fail={1}" -f $pass, $fail)
if ($fail -gt 0) { exit 1 }
