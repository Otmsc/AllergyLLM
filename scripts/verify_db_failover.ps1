# DEC-067 T2（E03）运行时数据库断连注入：崩溃 / 恢复 / 优雅停机三段，全部断言真实接口。
# 前置：scripts/teststack/teststack.ps1 start 已启动隔离栈（MySQL 3307 / 后端 8082）。
# 只终止 teststack 记录的 mysqld PID；共享 3306 与 IDE 8080 全程零接触。
# 用法：pwsh -NoProfile -File scripts/verify_db_failover.ps1
param(
    [string]$BaseUrl = 'http://127.0.0.1:8082',
    [string]$OutDir = 'docs/ai-assistant/test-data'
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$root = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $root 'backend\.run\teststack'
$mysqladmin = 'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysqladmin.exe'
$mysql = 'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysql.exe'
$env:MYSQL_PWD = ''
$results = [System.Collections.ArrayList]::new()

function Assert-True([string]$name, [bool]$cond, [string]$detail = '') {
    $tag = if ($cond) { 'PASS' } else { 'FAIL' }
    Write-Output "[$tag] $name $(if($detail){"-- $detail"})"
    [void]$results.Add(@{ name = $name; pass = $cond; detail = $detail; at = (Get-Date -Format 'HH:mm:ss') })
}

function Get-StackPid([string]$name) {
    $f = Join-Path $runDir "$name.pid"
    if (-not (Test-Path $f)) { throw "缺少 $name.pid，请先运行 teststack.ps1 start" }
    return [int](Get-Content $f -Raw).Trim()
}

function Probe([string]$method, [string]$url, $body = $null, $headers = @{}, [int]$timeoutSec = 45) {
    $sw = [Diagnostics.Stopwatch]::StartNew()
    try {
        $params = @{ Uri = $url; Method = $method; TimeoutSec = $timeoutSec; SkipHttpErrorCheck = $true; Headers = $headers }
        if ($null -ne $body) { $params.ContentType = 'application/json'; $params.Body = ($body | ConvertTo-Json -Depth 6) }
        $r = Invoke-WebRequest @params -UseBasicParsing
        $sw.Stop()
        # actuator 的 Content-Type 是 application/vnd.spring-boot.actuator.v3+json，
        # Invoke-WebRequest 会按二进制返回 byte[]，必须先解码再解析（DEC-067 T2 踩坑）
        $content = $r.Content
        if ($content -is [byte[]]) { $content = [Text.Encoding]::UTF8.GetString($content) }
        $json = $null; try { $json = $content | ConvertFrom-Json } catch { }
        return @{ status = [int]$r.StatusCode; body = $content; json = $json; elapsedMs = [int]$sw.ElapsedMilliseconds; timedOut = $false }
    } catch {
        $sw.Stop()
        return @{ status = 0; body = "$_"; json = $null; elapsedMs = [int]$sw.ElapsedMilliseconds; timedOut = $true }
    }
}

function Test-ControlledError($probe, [string]$name) {
    $noStack = $probe.body -notmatch 'Exception|at com\.hnucm|java\.sql|StackTrace'
    $isJson = $null -ne $probe.json -and $probe.json.code -ne 0
    $bounded = -not $probe.timedOut -and $probe.elapsedMs -lt 45000
    Assert-True $name ($isJson -and $noStack -and $bounded) `
        ("status={0} elapsed={1}ms code={2} msg={3}" -f $probe.status, $probe.elapsedMs, $probe.json.code, $probe.json.message)
}

function Wait-Health([string]$expect, [int]$maxSec) {
    $sw = [Diagnostics.Stopwatch]::StartNew()
    while ($sw.Elapsed.TotalSeconds -lt $maxSec) {
        $p = Probe 'GET' "$BaseUrl/actuator/health" -timeoutSec 40
        if ($p.json -and $p.json.status -eq $expect) { return @{ ok = $true; elapsedSec = [int]$sw.Elapsed.TotalSeconds } }
        Start-Sleep -Seconds 2
    }
    return @{ ok = $false; elapsedSec = [int]$sw.Elapsed.TotalSeconds }
}

function Restart-StackMySql {
    # teststack start 幂等：mysqld 已死 → 同 datadir 重启；后端存活 → 不重启
    & pwsh -NoProfile -File (Join-Path $root 'scripts\teststack\teststack.ps1') start | ForEach-Object { Write-Output "  $_" }
    if ($LASTEXITCODE -ne 0) { throw 'teststack start 恢复失败' }
}

# ---------- 0. 前置 ----------
$backendPid = Get-StackPid 'backend'
$mysqlPid = Get-StackPid 'mysql'
Assert-True '前置:隔离栈进程存活' ($null -ne (Get-Process -Id $backendPid -ErrorAction SilentlyContinue) -and $null -ne (Get-Process -Id $mysqlPid -ErrorAction SilentlyContinue))
$listener = Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
Assert-True '前置:记录 mysqld PID 即 3307 端口持有者' ($listener -and $listener.OwningProcess -eq $mysqlPid) `
    ("listener={0} recorded={1}" -f $(if ($listener) { $listener.OwningProcess } else { 0 }), $mysqlPid)
if (-not $listener -or $listener.OwningProcess -ne $mysqlPid) {
    throw 'PID 与端口持有者不一致，先运行 teststack.ps1 start 校正后再注入（防止杀错进程）'
}
$h = Wait-Health 'UP' 30
Assert-True '前置:health UP' $h.ok ("{0}s" -f $h.elapsedSec)
$login = Probe 'POST' "$BaseUrl/api/auth/login" @{ username = 'user'; password = '123456' }
Assert-True '前置:user 登录 200' ($login.json.code -eq 0)
$userHeaders = @{ Authorization = "Bearer $($login.json.data.token)" }
$drug = Probe 'GET' "$BaseUrl/api/drugs?keyword=%E9%98%BF%E8%8E%AB%E8%A5%BF%E6%9E%97&page=1&size=10" -headers $userHeaders
Assert-True '前置:药品查询 code=0' ($drug.json.code -eq 0)

# ---------- 1. 崩溃注入 ----------
Write-Output '== 段1 崩溃注入：taskkill /F 隔离 mysqld =='
$crashAt = Get-Date
taskkill /F /PID $mysqlPid | Out-Null
Start-Sleep -Seconds 2
$down = Wait-Health 'DOWN' 90
Assert-True '段1:health 变 DOWN' $down.ok ("{0}s" -f $down.elapsedSec)
$loginCrash = Probe 'POST' "$BaseUrl/api/auth/login" @{ username = 'user'; password = '123456' }
Test-ControlledError $loginCrash '段1:登录返回受控 JSON 错误(无堆栈/45s 内)'
$drugCrash = Probe 'GET' "$BaseUrl/api/drugs?keyword=%E9%98%BF%E8%8E%AB%E8%A5%BF%E6%9E%97&page=1&size=10" -headers $userHeaders
Test-ControlledError $drugCrash '段1:药品查询返回受控 JSON 错误'
$sseCrash = Probe 'POST' "$BaseUrl/api/ai/agent/chat/stream" @{ message = '阿莫西林胶囊的禁忌是什么'; topK = 5 } -headers $userHeaders -timeoutSec 120
# DB 全断时 JwtAuthFilter 查库失败会先行返回受控 401/500 JSON（fail-closed），请求根本进不了 Agent；
# 因此「诚实失败」接受两种形态：SSE 错误事件/诚实文案，或无堆栈的受控 JSON 错误。两者都不伪造安全结论。
$sseHonestEvent = $sseCrash.body -match '暂时未能完成|稍后重试|暂时不可用|服务暂时|event: error|event:error'
$sseControlledJson = $null -ne $sseCrash.json -and $sseCrash.json.code -ne 0 -and $sseCrash.body -notmatch 'Exception|at com\.hnucm|java\.sql|StackTrace'
$sseNoFake = $sseCrash.body -notmatch '绝对安全|可以放心使用'
$sseBounded = -not $sseCrash.timedOut -and $sseCrash.elapsedMs -lt 120000
Assert-True '段1:AI 问答诚实失败且不伪造安全结论' (($sseHonestEvent -or $sseControlledJson) -and $sseNoFake -and $sseBounded) `
    ("elapsed={0}ms honestEvent={1} controlledJson={2} noFake={3}" -f $sseCrash.elapsedMs, $sseHonestEvent, $sseControlledJson, $sseNoFake)

# ---------- 2. 恢复注入 ----------
Write-Output '== 段2 恢复注入：同 datadir 重启 mysqld，后端不重启 =='
$recoverStart = Get-Date
Restart-StackMySql
$recovered = $false; $recoverSec = 0
for ($i = 0; $i -lt 60; $i++) {
    $p = Probe 'POST' "$BaseUrl/api/auth/login" @{ username = 'user'; password = '123456' } -timeoutSec 10
    if ($p.json.code -eq 0) { $recovered = $true; $recoverSec = [int]((Get-Date) - $recoverStart).TotalSeconds; break }
    Start-Sleep -Seconds 1
}
Assert-True '段2:60s 内登录恢复 200' $recovered ("{0}s" -f $recoverSec)
Assert-True '段2:后端 PID 未变(无需重启后端)' ((Get-StackPid 'backend') -eq $backendPid)
$h2 = Wait-Health 'UP' 30
Assert-True '段2:health 恢复 UP' $h2.ok ("{0}s" -f $h2.elapsedSec)
$login2 = Probe 'POST' "$BaseUrl/api/auth/login" @{ username = 'user'; password = '123456' }
$userHeaders2 = @{ Authorization = "Bearer $($login2.json.data.token)" }
$drug2 = Probe 'GET' "$BaseUrl/api/drugs?keyword=%E9%98%BF%E8%8E%AB%E8%A5%BF%E6%9E%97&page=1&size=10" -headers $userHeaders2
Assert-True '段2:药品查询恢复 code=0' ($drug2.json.code -eq 0)
$rag2 = Probe 'POST' "$BaseUrl/api/rag/search" @{ query = '阿莫西林胶囊的禁忌是什么'; topK = 5 } -headers $userHeaders2
Assert-True '段2:RAG 检索恢复且有证据' ($rag2.json.code -eq 0 -and $rag2.json.data.evidence.Count -gt 0)
# E05 部分证据：断连窗口内工具失败是否落审计
$audit = & $mysql --host=127.0.0.1 --port=3307 -uroot --default-character-set=utf8mb4 -N -e `
    "SELECT tool_name, call_status, LEFT(COALESCE(error_message,''),100), duration_ms FROM allergy_llm.ai_tool_call_log WHERE created_at >= '$($crashAt.ToString('yyyy-MM-dd HH:mm:ss'))' ORDER BY log_id DESC LIMIT 10" 2>$null
Write-Output "断连窗口工具审计（E05 部分证据）：`n$($audit -join "`n")"

# ---------- 3. 优雅停机 ----------
Write-Output '== 段3 优雅停机：mysqladmin shutdown =='
$mysqlPid3 = Get-StackPid 'mysql'
& $mysqladmin --host=127.0.0.1 --port=3307 -uroot shutdown 2>$null
for ($i = 0; $i -lt 20; $i++) {
    if (-not (Get-Process -Id $mysqlPid3 -ErrorAction SilentlyContinue)) { break }
    Start-Sleep -Seconds 1
}
$down3 = Wait-Health 'DOWN' 90
Assert-True '段3:优雅停机后 health DOWN' $down3.ok ("{0}s" -f $down3.elapsedSec)
$loginDown3 = Probe 'POST' "$BaseUrl/api/auth/login" @{ username = 'user'; password = '123456' }
Test-ControlledError $loginDown3 '段3:停机期间登录受控 JSON 错误'
Restart-StackMySql
$recovered3 = $false
for ($i = 0; $i -lt 60; $i++) {
    $p = Probe 'POST' "$BaseUrl/api/auth/login" @{ username = 'user'; password = '123456' } -timeoutSec 10
    if ($p.json.code -eq 0) { $recovered3 = $true; break }
    Start-Sleep -Seconds 1
}
Assert-True '段3:再次恢复登录 200' $recovered3
Assert-True '段3:后端 PID 仍未变' ((Get-StackPid 'backend') -eq $backendPid)

# ---------- 证据落盘 ----------
$fail = @($results | Where-Object { -not $_.pass }).Count
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
New-Item -ItemType Directory -Force $OutDir | Out-Null
$evidence = @{
    script = 'verify_db_failover.ps1'; date = (Get-Date -Format 'yyyy-MM-dd HH:mm:ss')
    baseUrl = $BaseUrl; backendPid = $backendPid; mysqlPidInjected = $mysqlPid
    total = $results.Count; failed = $fail
    sseCrashExcerpt = $sseCrash.body.Substring(0, [Math]::Min(2000, $sseCrash.body.Length))
    toolAuditDuringOutage = ($audit -join "`n")
    results = $results
}
$outFile = Join-Path $OutDir "db_failover_$stamp.json"
$evidence | ConvertTo-Json -Depth 6 | Set-Content -Path $outFile -Encoding utf8
Write-Output "== 结果：$($results.Count - $fail)/$($results.Count) PASS，证据 $outFile =="
if ($fail -gt 0) { exit 1 } else { exit 0 }
