# 一键启用远程语义 Embedding（BGE-M3，OpenAI 兼容接口）并全量重评测（DEC-047）
# 用法示例（Key 只进当前进程环境变量，不落盘、不入仓库）：
#   .\scripts\enable_semantic_embedding.ps1 -ApiKey "sk-xxx"
#   .\scripts\enable_semantic_embedding.ps1 -ApiKey "sk-xxx" -BaseUrl "https://api.siliconflow.cn/v1" -Model "BAAI/bge-m3"
# 前置：backend/.run/AllergyApplication.run.xml 提供 DB/JWT/LLM 等基础环境变量；MySQL 已启动。
param(
    [Parameter(Mandatory = $true)][string]$ApiKey,
    [string]$BaseUrl = "https://api.siliconflow.cn/v1",
    [string]$Model = "BAAI/bge-m3",
    [int]$Dimension = 1024,
    [string]$Jar = "target/allergy-platform-0.10.10.jar",
    [int]$Port = 8081,
    [string]$AdminUser = "admin",
    [string]$AdminPassword = "123456"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$runDir = Join-Path $root "backend\.run"

# 1. 基础环境变量（与 start-8081.ps1 同源）+ Embedding 配置（仅当前会话）
[xml]$x = Get-Content (Join-Path $runDir "AllergyApplication.run.xml")
foreach ($e in $x.SelectNodes("//env")) {
    Set-Item -Path ("Env:" + $e.name) -Value $e.value
}
$env:AI_EMBEDDING_BASE_URL = $BaseUrl
$env:AI_EMBEDDING_API_KEY = $ApiKey
$env:AI_EMBEDDING_MODEL = $Model
$env:AI_EMBEDDING_DIM = "$Dimension"

# 2. 停掉旧的本地验证进程（仅限本机指定端口的 java 进程）
$conn = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if ($conn) {
    $oldPid = ($conn | Select-Object -First 1).OwningProcess
    $proc = Get-Process -Id $oldPid -ErrorAction SilentlyContinue
    if ($proc -and $proc.ProcessName -match "java") {
        Stop-Process -Id $oldPid -Force
        Start-Sleep -Seconds 2
        Write-Output "已停止旧的 $Port 端口 java 进程 pid=$oldPid"
    } else {
        throw "$Port 端口被非 java 进程占用（pid=$oldPid），请先手工确认"
    }
}

# 3. 启动后端并等待就绪
$java = "C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe"
Start-Process -FilePath $java -ArgumentList "-jar", $Jar, "--server.port=$Port" `
    -WorkingDirectory (Join-Path $root "backend") -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $runDir "semantic-8081.out.log") `
    -RedirectStandardError (Join-Path $runDir "semantic-8081.err.log")
$base = "http://127.0.0.1:$Port"
$ready = $false
for ($i = 0; $i -lt 60; $i++) {
    Start-Sleep -Seconds 2
    try {
        $probe = Invoke-RestMethod "$base/api/auth/login" -Method Post -TimeoutSec 3 `
            -ContentType "application/json" `
            -Body (@{ username = $AdminUser; password = $AdminPassword } | ConvertTo-Json)
        if ($probe.code -eq 0) { $ready = $true; break }
    } catch { }
}
if (-not $ready) { throw "后端 120 秒内未就绪，请检查日志" }
Write-Output "后端已就绪：$base"

# 4. 登录并全量重嵌入（哈希向量与语义向量不可混检，reindex 会统一模型/版本）
$login = Invoke-RestMethod "$base/api/auth/login" -Method Post -ContentType "application/json" `
    -Body (@{ username = $AdminUser; password = $AdminPassword } | ConvertTo-Json)
if ($login.code -ne 0) { throw "登录失败：$($login.message)" }
$headers = @{ Authorization = "Bearer $($login.data.token)" }
$reindex = Invoke-RestMethod "$base/api/admin/rag/reindex" -Method Post -Headers $headers -TimeoutSec 1800
Write-Output ("REINDEX documents={0} chunks={1} model={2}" -f `
        $reindex.data.documents, $reindex.data.chunks, $reindex.data.embeddingModel)

# 5. 双测试集评测（v1 回归基线 + v2 独立金标），远程阈值默认 0.30 自动生效
$env:DB_PASSWORD = if ($env:DB_PASSWORD) { $env:DB_PASSWORD } else { "1234" }
& (Join-Path $PSScriptRoot "evaluate_rag.ps1") -BaseUrl $base `
    -Output "docs/ai-assistant/test-data/rag_eval_semantic_v1.json"
& (Join-Path $PSScriptRoot "evaluate_rag.ps1") -BaseUrl $base `
    -TestSet "docs/ai-assistant/test-data/rag_testset_v2.json" `
    -Output "docs/ai-assistant/test-data/rag_eval_semantic_v2.json"
Write-Output "完成：对比本地哈希基线报告 rag_eval_results*.json 与语义报告 rag_eval_semantic_*.json"
