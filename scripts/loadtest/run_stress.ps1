# DEC-067 T3 更高并发压测运行器：k6 阶梯 20→50→100 VU + Hikari 连接池指标采样。
# 前置：scripts/teststack/teststack.ps1 start -ManagementEndpoints health,metrics（后端 8082）。
# 用法：.\scripts\loadtest\run_stress.ps1 [-BaseUrl http://127.0.0.1:8082]
# 与 DEC-047 的 run_loadtest.ps1/k6_rag.js 相互独立（基线冻结，可比）。
param(
    [string]$BaseUrl = "http://127.0.0.1:8082",
    [string]$K6 = "backend/.run/k6/k6-v2.4.0-windows-amd64/k6.exe",
    [string]$OutDir = "docs/ai-assistant/test-data/loadtest",
    [int]$BackendPort = 8082
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [Text.Encoding]::UTF8
if (-not (Test-Path $K6)) { throw "k6 不存在：$K6（先下载解压到 backend/.run/k6，不入 Git）" }
New-Item -ItemType Directory -Force $OutDir | Out-Null
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$summaryJson = Join-Path $OutDir "k6-stress-summary-$stamp.json"
$resourceCsv = Join-Path $OutDir "stress-resource-$stamp.csv"

# admin token：/actuator/metrics 需要认证（JWT 过滤器覆盖全路径，anyRequest().authenticated()）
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

# 预热：6 条 RAG 查询各跑一次（填充 T3 查询向量缓存 + BM25 索引），稳态压测走 DB/缓存路径
$warmQueries = @(
    '阿莫西林胶囊的禁忌是什么', '常见的过敏原有哪些种类', '布洛芬缓释胶囊成人一次吃多少',
    '牛奶过敏和乳糖不耐受是一回事吗', '青霉素过敏的人能吃阿莫仙吗', '严重过敏反应怎么急救')
foreach ($q in $warmQueries) {
    Invoke-RestMethod "$BaseUrl/api/rag/search" -Method Post -Headers $authHeader -ContentType 'application/json' `
        -Body (@{ query = $q; topK = 5 } | ConvertTo-Json) -TimeoutSec 30 | Out-Null
}
Write-Output "预热完成（6 条查询，查询向量缓存已填充）"

# 资源采样后台任务：每 5 秒记录 RSS / 隔离库 Threads_connected / Hikari active/idle/pending/timeout
$sampler = Start-Job -ScriptBlock {
    param($pid2, $csv, $base, $tok, $mysqlExe)
    $env:MYSQL_PWD = ''   # 隔离实例 root 空密码，防止继承外部 MYSQL_PWD
    $hh = @{ Authorization = "Bearer $tok" }
    "timestamp,rssMb,mysqlThreadsConnected,hikariActive,hikariIdle,hikariPending,hikariTimeout" |
        Set-Content -Path $csv -Encoding utf8
    function Get-Metric([string]$name) {
        try {
            $r = Invoke-RestMethod "$base/actuator/metrics/$name" -Headers $hh -TimeoutSec 4
            return [double]($r.measurements | Where-Object statistic -eq 'VALUE' | Select-Object -First 1).value
        } catch { return -1 }
    }
    for ($i = 0; $i -lt 80; $i++) {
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
        $act = Get-Metric 'hikaricp.connections.active'
        $idle = Get-Metric 'hikaricp.connections.idle'
        $pend = Get-Metric 'hikaricp.connections.pending'
        $tout = Get-Metric 'hikaricp.connections.timeout'
        "{0},{1},{2},{3},{4},{5},{6}" -f (Get-Date -Format "HH:mm:ss"), $rss, $threads, $act, $idle, $pend, $tout |
            Add-Content -Path $csv -Encoding utf8
        Start-Sleep -Seconds 5
    }
} -ArgumentList $backendPid, ((Resolve-Path $OutDir).Path + "\stress-resource-$stamp.csv"), $BaseUrl, $token,
    'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin\mysql.exe'

Write-Output "k6 压测开始：$BaseUrl（约 330 秒；drug/rag 20→50→100 VU，SSE 5→10 VU 真实调用 DeepSeek）"
$startedAt = Get-Date -Format "yyyy-MM-ddTHH:mm:sszzz"
$runStartMs = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
& $K6 run -e BASE_URL=$BaseUrl -e RUN_START_MS=$runStartMs --summary-export $summaryJson scripts/loadtest/k6_stress.js
$k6Exit = $LASTEXITCODE
$endedAt = Get-Date -Format "yyyy-MM-ddTHH:mm:sszzz"

Stop-Job $sampler; Receive-Job $sampler | Out-Null; Remove-Job $sampler -Force
$info = @{
    script = 'k6_stress.js'; baseUrl = $BaseUrl; backendPid = $backendPid
    startedAt = $startedAt; endedAt = $endedAt; k6Exit = $k6Exit
    managementEndpoints = 'health,metrics'
    note = '开发机口径；RAG 查询向量命中 T3 LRU 缓存；SSE 真实调用 DeepSeek；隔离栈 8082/3307'
}
$info | ConvertTo-Json | Set-Content -Path (Join-Path $OutDir "stress-run-$stamp.json") -Encoding utf8
Write-Output "k6 exit=$k6Exit（0=阈值全过，99=有阈值未达标，详见报告）"
Write-Output "汇总：$summaryJson"
Write-Output "资源采样：$OutDir\stress-resource-$stamp.csv"
