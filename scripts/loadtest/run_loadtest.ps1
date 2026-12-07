# DEC-047 压测运行器：k6 三场景压测 + 后端进程内存 / MySQL 连接数采样。
# 用法：$env:MYSQL_PWD='1234'; .\scripts\loadtest\run_loadtest.ps1
param(
    [string]$BaseUrl = "http://127.0.0.1:8081",
    [string]$K6 = "backend/.run/k6/k6-v2.4.0-windows-amd64/k6.exe",
    [string]$OutDir = "docs/ai-assistant/test-data/loadtest",
    [int]$BackendPort = 8081
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $K6)) { throw "k6 不存在：$K6（先下载解压到 backend/.run/k6，不入 Git）" }
New-Item -ItemType Directory -Force $OutDir | Out-Null
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$summaryJson = Join-Path $OutDir "k6-summary-$stamp.json"
$resourceCsv = Join-Path $OutDir "resource-$stamp.csv"

# 后端进程 PID（仅限本机验证端口的 java 进程）
$conn = Get-NetTCPConnection -LocalPort $BackendPort -State Listen -ErrorAction SilentlyContinue
$backendPid = if ($conn) { ($conn | Select-Object -First 1).OwningProcess } else { 0 }

# 资源采样后台任务：每 5 秒记录 RSS 与 MySQL Threads_connected
$sampler = Start-Job -ScriptBlock {
    param($pid2, $csv, $mysqlPwd)
    $env:MYSQL_PWD = $mysqlPwd
    "timestamp,rssMb,mysqlThreadsConnected" | Set-Content -Path $csv -Encoding utf8
    for ($i = 0; $i -lt 90; $i++) {
        $rss = 0
        if ($pid2 -gt 0) {
            $p = Get-Process -Id $pid2 -ErrorAction SilentlyContinue
            if ($p) { $rss = [Math]::Round($p.WorkingSet64 / 1MB, 1) }
        }
        $threads = -1
        try {
            $out = mysql -uroot --default-character-set=utf8mb4 -N -e "SHOW STATUS LIKE 'Threads_connected';" 2>$null
            if ($out) { $threads = [int](($out -split "`t")[-1]) }
        } catch { }
        "{0},{1},{2}" -f (Get-Date -Format "HH:mm:ss"), $rss, $threads | Add-Content -Path $csv -Encoding utf8
        Start-Sleep -Seconds 5
    }
} -ArgumentList $backendPid, ((Resolve-Path $OutDir).Path + "\resource-$stamp.csv"), $env:MYSQL_PWD

Write-Output "k6 压测开始：$BaseUrl（约 200 秒，SSE 场景真实调用 DeepSeek）"
& $K6 run -e BASE_URL=$BaseUrl --summary-export $summaryJson scripts/loadtest/k6_rag.js
$k6Exit = $LASTEXITCODE

Stop-Job $sampler; Receive-Job $sampler | Out-Null; Remove-Job $sampler -Force
Write-Output "k6 exit=$k6Exit（0=阈值全过，99=有阈值未达标，详见报告）"
Write-Output "汇总：$summaryJson"
Write-Output "资源采样：$OutDir\resource-$stamp.csv"
