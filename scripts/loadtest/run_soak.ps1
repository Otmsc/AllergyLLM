# DEC-067 T4 小时级浸泡运行器：60 分钟低负载 + 每 15s 资源/连接池采样 + 结束后自动判读。
# 前置：scripts/teststack/teststack.ps1 start -ManagementEndpoints health,metrics（后端 8082）。
# 用法：.\scripts\loadtest\run_soak.ps1 [-SoakDuration 60m]
# 判据（BUG005_BUG021_FIX_PLAN T4）：
#   1) 后 30min RSS 无持续单调上升（斜率>0.5MB/min 且 均值差>30MB 才判疑似泄漏，区分 JVM 平台期）；
#   2) Hikari pending 无持续增长，停机后 active/pending 回基线；
#   3) SSE 0 错误（k6 客户端计数为权威）；
#   4) 失败率后半程不恶化（h2 <= h1 + 1pp 且均 <2%）。
param(
    [string]$BaseUrl = "http://127.0.0.1:8082",
    [string]$K6 = "backend/.run/k6/k6-v2.4.0-windows-amd64/k6.exe",
    [string]$OutDir = "docs/ai-assistant/test-data/loadtest",
    [int]$BackendPort = 8082,
    [string]$SoakDuration = '60m'
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
if (-not (Test-Path $K6)) { throw "k6 不存在：$K6" }
New-Item -ItemType Directory -Force $OutDir | Out-Null
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$summaryJson = Join-Path $OutDir "k6-soak-summary-$stamp.json"
$resourceCsv = Join-Path $OutDir "soak-resource-$stamp.csv"
$analysisJson = Join-Path $OutDir "soak-analysis-$stamp.json"
$stopFile = Join-Path $OutDir "soak-stop-$stamp.flag"
if (Test-Path $stopFile) { Remove-Item $stopFile }

$login = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType 'application/json' `
    -Body (@{ username = 'admin'; password = '123456' } | ConvertTo-Json)
if ($login.code -ne 0) { throw "admin 登录失败：$($login.message)" }
$token = $login.data.token
$authHeader = @{ Authorization = "Bearer $token" }
try {
    Invoke-RestMethod "$BaseUrl/actuator/metrics/hikaricp.connections.active" -Headers $authHeader -TimeoutSec 5 | Out-Null
} catch {
    throw "metrics 端点不可用：请用 teststack.ps1 stop 后 start -ManagementEndpoints health,metrics 重启测试后端"
}

$conn = Get-NetTCPConnection -LocalPort $BackendPort -State Listen -ErrorAction SilentlyContinue
$backendPid = if ($conn) { ($conn | Select-Object -First 1).OwningProcess } else { 0 }
$backendLog = Join-Path (Get-Location) 'backend\.run\teststack\backend.out.log'

# 预热 RAG 查询向量缓存与 BM25（与压测同口径）
$warmQueries = @(
    '阿莫西林胶囊的禁忌是什么', '常见的过敏原有哪些种类', '布洛芬缓释胶囊成人一次吃多少',
    '牛奶过敏和乳糖不耐受是一回事吗', '青霉素过敏的人能吃阿莫仙吗', '严重过敏反应怎么急救')
foreach ($q in $warmQueries) {
    Invoke-RestMethod "$BaseUrl/api/rag/search" -Method Post -Headers $authHeader -ContentType 'application/json' `
        -Body (@{ query = $q; topK = 5 } | ConvertTo-Json) -TimeoutSec 30 | Out-Null
}
Write-Output "预热完成（6 条查询）"

# 采样后台任务：每 15s 一行；收到 stop 标志后再采 4 行（60s 冷却段，验证连接池回基线）
$sampler = Start-Job -ScriptBlock {
    param($pid2, $csv, $base, $tok, $mysqlExe, $stop, $logFile)
    $env:MYSQL_PWD = ''
    $hh = @{ Authorization = "Bearer $tok" }
    $t0 = Get-Date
    "timestamp,elapsedMin,rssMb,mysqlThreadsConnected,hikariActive,hikariIdle,hikariPending,hikariTimeout,backendErrorLines" |
        Set-Content -Path $csv -Encoding utf8
    function Get-Metric([string]$name) {
        try {
            $r = Invoke-RestMethod "$base/actuator/metrics/$name" -Headers $hh -TimeoutSec 4
            return [double]($r.measurements | Where-Object statistic -eq 'VALUE' | Select-Object -First 1).value
        } catch { return -1 }
    }
    $cooldown = 0
    for ($i = 0; $i -lt 300; $i++) {
        $rss = 0
        if ($pid2 -gt 0) {
            $p = Get-Process -Id $pid2 -ErrorAction SilentlyContinue
            if ($p) { $rss = [Math]::Round($p.WorkingSet64 / 1MB, 1) }
        }
        $threads = -1
        try {
            $out = & $mysqlExe --host=127.0.0.1 --port=3307 -uroot -N -e "SHOW STATUS LIKE 'Threads_connected';" 2>$null
            if ($out) { $threads = [int](($out -split "`t")[-1]) }
        } catch { }
        $errLines = -1
        if (Test-Path $logFile) {
            $errLines = @(Select-String -Path $logFile -Pattern ' ERROR ' -SimpleMatch).Count
        }
        $act = Get-Metric 'hikaricp.connections.active'
        $idle = Get-Metric 'hikaricp.connections.idle'
        $pend = Get-Metric 'hikaricp.connections.pending'
        $tout = Get-Metric 'hikaricp.connections.timeout'
        $elapsed = [Math]::Round(((Get-Date) - $t0).TotalMinutes, 2)
        "{0},{1},{2},{3},{4},{5},{6},{7},{8}" -f (Get-Date -Format "HH:mm:ss"), $elapsed, $rss, $threads, $act, $idle, $pend, $tout, $errLines |
            Add-Content -Path $csv -Encoding utf8
        if (Test-Path $stop) { $cooldown++; if ($cooldown -ge 4) { break } }
        Start-Sleep -Seconds 15
    }
} -ArgumentList $backendPid, ((Resolve-Path $OutDir).Path + "\soak-resource-$stamp.csv"), $BaseUrl, $token,
    'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysql.exe',
    ((Resolve-Path $OutDir).Path + "\soak-stop-$stamp.flag"), $backendLog

Write-Output "k6 浸泡开始：$BaseUrl 时长=$SoakDuration（drug 2 + rag 2 + SSE 1 VU；SSE 真实调用 DeepSeek）"
$startedAt = Get-Date -Format "yyyy-MM-ddTHH:mm:sszzz"
$runStartMs = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
& $K6 run -e BASE_URL=$BaseUrl -e RUN_START_MS=$runStartMs -e SOAK_DURATION=$SoakDuration `
    --summary-export $summaryJson scripts/loadtest/k6_soak.js
$k6Exit = $LASTEXITCODE
$endedAt = Get-Date -Format "yyyy-MM-ddTHH:mm:sszzz"
Write-Output "k6 exit=$k6Exit；进入 60s 冷却采样（验证连接池回基线）"
Set-Content -Path $stopFile -Value 'stop' -Encoding ascii
Wait-Job $sampler -Timeout 180 | Out-Null
Stop-Job $sampler -ErrorAction SilentlyContinue; Receive-Job $sampler | Out-Null; Remove-Job $sampler -Force
Remove-Item $stopFile -ErrorAction SilentlyContinue

# ---- 自动判读 ----
$rows = Import-Csv $resourceCsv | ForEach-Object {
    [pscustomobject]@{
        elapsed = [double]$_.elapsedMin; rss = [double]$_.rssMb
        active = [double]$_.hikariActive; pending = [double]$_.hikariPending
        timeout = [double]$_.hikariTimeout; threads = [double]$_.mysqlThreadsConnected
    }
}
$first30 = @($rows | Where-Object { $_.elapsed -lt 30 })
$last30 = @($rows | Where-Object { $_.elapsed -ge 30 -and $_.elapsed -lt 61 })
$cooldownRows = @($rows | Select-Object -Last 4)

function Avg($vals) { if ($vals.Count -eq 0) { return -1 }; [Math]::Round(($vals | Measure-Object -Average).Average, 2) }
function Slope($pts) {
    # 最小二乘斜率（MB/min）
    if ($pts.Count -lt 3) { return 0 }
    $n = $pts.Count
    $sx = ($pts | ForEach-Object { $_.elapsed } | Measure-Object -Sum).Sum
    $sy = ($pts | ForEach-Object { $_.rss } | Measure-Object -Sum).Sum
    $sxy = ($pts | ForEach-Object { $_.elapsed * $_.rss } | Measure-Object -Sum).Sum
    $sxx = ($pts | ForEach-Object { $_.elapsed * $_.elapsed } | Measure-Object -Sum).Sum
    $den = $n * $sxx - $sx * $sx
    if ([Math]::Abs($den) -lt 1e-9) { return 0 }
    return [Math]::Round(($n * $sxy - $sx * $sy) / $den, 3)
}

$rssFirstAvg = Avg @($first30 | ForEach-Object rss)
$rssLastAvg = Avg @($last30 | ForEach-Object rss)
$rssLastSlope = Slope $last30
$rssMax = if ($rows.Count) { [Math]::Round(($rows | ForEach-Object rss | Measure-Object -Maximum).Maximum, 1) } else { -1 }
$leakSuspect = ($rssLastSlope -gt 0.5) -and (($rssLastAvg - $rssFirstAvg) -gt 30)

$pendFirstMax = if ($first30.Count) { ($first30 | ForEach-Object pending | Measure-Object -Maximum).Maximum } else { -1 }
$pendLastMax = if ($last30.Count) { ($last30 | ForEach-Object pending | Measure-Object -Maximum).Maximum } else { -1 }
$coolActiveAvg = Avg @($cooldownRows | ForEach-Object active)
$coolPendingAvg = Avg @($cooldownRows | ForEach-Object pending)
$poolPass = ($pendLastMax -le $pendFirstMax + 1) -and ($coolPendingAvg -le 0.5) -and ($coolActiveAvg -le 1)

$summary = Get-Content $summaryJson -Raw | ConvertFrom-Json
function MetricValue($name, $field) {
    $m = $summary.metrics.$name
    if ($null -eq $m) { return -1 }
    # k6 v2.4 summary-export：数值直接挂在 metric 对象下（无 .values 包装层，T3 实测确认）
    if ($null -ne $m.PSObject.Properties[$field]) { return [double]$m.$field }
    if ($null -ne $m.values) { return [double]$m.values.$field }
    return -1
}
# k6 v2.4 rate 型指标：summary-export 中率值挂在 value 字段（count 型才有 count/rate 双字段，冒烟实测确认）
$failH1 = MetricValue 'http_req_failed{half:h1}' 'value'
$failH2 = MetricValue 'http_req_failed{half:h2}' 'value'
$sseErr = MetricValue 'sse_errors_total' 'count'
$sseCount = MetricValue 'sse_events_total' 'count'
$failPass = ($failH1 -ge 0) -and ($failH2 -ge 0) -and ($failH1 -lt 0.02) -and ($failH2 -lt 0.02) -and ($failH2 -le $failH1 + 0.01)
$ssePass = ($sseErr -eq 0)
$durationMinutes = if ($rows.Count) { ($rows | ForEach-Object elapsed | Measure-Object -Maximum).Maximum } else { 0 }
$fullRun = $durationMinutes -ge 59
$overall = $fullRun -and (-not $leakSuspect) -and $poolPass -and $failPass -and $ssePass

$analysis = [ordered]@{
    stamp = $stamp; baseUrl = $BaseUrl; backendPid = $backendPid; soakDuration = $SoakDuration
    startedAt = $startedAt; endedAt = $endedAt; k6Exit = $k6Exit; sampledMinutes = $durationMinutes
    rss = @{ first30AvgMb = $rssFirstAvg; last30AvgMb = $rssLastAvg; last30SlopeMbPerMin = $rssLastSlope; maxMb = $rssMax; leakSuspect = $leakSuspect }
    hikari = @{ pendingFirst30Max = $pendFirstMax; pendingLast30Max = $pendLastMax; cooldownActiveAvg = $coolActiveAvg; cooldownPendingAvg = $coolPendingAvg; timeoutTotal = $(if ($rows.Count) { $rows[-1].timeout } else { -1 }); pass = $poolPass }
    failures = @{ h1Rate = $failH1; h2Rate = $failH2; pass = $failPass }
    sse = @{ errors = $sseErr; eventsTotal = $sseCount; pass = $ssePass }
    criteria = 'RSS: 后30min斜率>0.5MB/min 且均值差>30MB 判疑似泄漏；池: pending 无增长+冷却回基线；SSE 0 错；失败率 h2<=h1+1pp 且均<2%'
    overallPass = $overall
    note = '开发机口径；隔离栈 8082/3307；SSE 错误以 k6 客户端计数为权威，backendErrorLines 为后端日志 ERROR 行累计（辅助信号）'
}
$analysis | ConvertTo-Json -Depth 5 | Set-Content -Path $analysisJson -Encoding utf8
Write-Output ("浸泡判读：overallPass={0} leakSuspect={1} poolPass={2} failPass={3} ssePass={4}（RSS {5}→{6}MB，斜率 {7}MB/min）" -f `
    $overall, $leakSuspect, $poolPass, $failPass, $ssePass, $rssFirstAvg, $rssLastAvg, $rssLastSlope)
Write-Output "汇总：$summaryJson"
Write-Output "采样：$resourceCsv"
Write-Output "判读：$analysisJson"
