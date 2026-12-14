# 阶段七异常测试 E01/E02：LLM 不可用 / Key 错误 / 无 Key 时的降级行为
# 在 8085 端口启动独立后端实例（不影响 8084 主实例），逐场景验证后关闭。
# 用法：pwsh -File scripts/verify_stage7_exceptions.ps1
param(
    [string]$JarPath = "backend/target/allergy-platform-0.7.0.jar",
    [string]$JavaPath = "C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe",
    [int]$Port = 8085
)

$ErrorActionPreference = "Continue"
$BaseUrl = "http://127.0.0.1:$Port"
$pass = 0; $fail = 0; $results = @()

function Assert-True([bool]$condition, [string]$name) {
    if ($condition) { Write-Output "PASS  $name"; $script:pass++ ; $script:results += @{ name=$name; status="PASS" } }
    else { Write-Output "FAIL  $name"; $script:fail++; $script:results += @{ name=$name; status="FAIL" } }
}

function Start-Backend([string]$llmBaseUrl, [string]$llmKey, [hashtable]$ExtraEnv = @{}) {
    $env:DB_PASSWORD = "1234"
    $env:JWT_SECRET = "yaoanjian-dev-secret-key-at-least-32-chars-long"
    $env:LLM_BASE_URL = $llmBaseUrl
    $env:LLM_API_KEY = $llmKey
    foreach ($k in $ExtraEnv.Keys) { Set-Item -Path "Env:$k" -Value $ExtraEnv[$k] }
    $psi = [Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = $JavaPath
    $psi.Arguments = "-jar `"$JarPath`" --server.port=$Port"
    $psi.WorkingDirectory = (Get-Location).Path
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    # 不重定向管道：无人读取时缓冲区满会阻塞 JVM，让子进程继承控制台输出
    $psi.RedirectStandardOutput = $false
    $psi.RedirectStandardError = $false
    foreach ($k in (@("DB_PASSWORD","JWT_SECRET","LLM_BASE_URL","LLM_API_KEY") + @($ExtraEnv.Keys))) {
        $psi.EnvironmentVariables[$k] = [Environment]::GetEnvironmentVariable($k)
    }
    $proc = [Diagnostics.Process]::Start($psi)
    # 等待登录接口可用（最长 120 秒）
    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 2
        if ($proc.HasExited) { break }
        try {
            $body = '{"username":"user","password":"123456"}'
            $r = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $body -TimeoutSec 3
            if ($r.code -eq 0) { $ready = $true; break }
        } catch {}
    }
    return @{ proc = $proc; ready = $ready }
}

function Stop-Backend($proc) {
    if ($proc -and -not $proc.HasExited) {
        $proc.Kill($true)
        $proc.WaitForExit(10000) | Out-Null
    }
}

function Run-Scenario([string]$tag, [string]$llmBaseUrl, [string]$llmKey, [hashtable]$ExtraEnv = @{}) {
    Write-Output ""
    Write-Output "=== $tag (LLM_BASE_URL=$llmBaseUrl) ==="
    $backend = Start-Backend $llmBaseUrl $llmKey $ExtraEnv
    if (-not $backend.ready) {
        Assert-True $false "$tag 后端启动"
        Stop-Backend $backend.proc
        return
    }
    try {
        $body = '{"username":"user","password":"123456"}'
        $token = (Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $body).data.token
        $headers = @{ Authorization = "Bearer $token" }

        # 1) 基础问答降级：code=0 且 fallback=true，回答非空
        $chatBody = @{ message = "阿莫西林的适应症是什么" } | ConvertTo-Json
        $chat = Invoke-RestMethod "$BaseUrl/api/ai/chat" -Method Post -Headers $headers -ContentType "application/json" -Body $chatBody -TimeoutSec 90
        Assert-True ($chat.code -eq 0 -and $chat.data.fallback -eq $true -and $chat.data.answer.Length -gt 10) "$tag 问答降级 fallback=true 且回答非空"

        # 2) 规则引擎不受 LLM 故障影响：风险筛查仍 MATCHED/HIGH
        $agentBody = @{ message = "我青霉素过敏能吃阿莫西林吗" } | ConvertTo-Json
        $agent = Invoke-RestMethod "$BaseUrl/api/ai/agent/chat" -Method Post -Headers $headers -ContentType "application/json" -Body $agentBody -TimeoutSec 90
        $risk = $agent.data.riskResult
        Assert-True ($agent.code -eq 0 -and $risk -and $risk.matchStatus -eq "MATCHED" -and $risk.riskLevel -eq "HIGH") "$tag 规则引擎不受影响 MATCHED/HIGH"

        # 3) SSE 优雅结束（done 或 error 事件，连接不悬挂）
        $tmp = Join-Path $env:TEMP ("sse-ex-" + [Guid]::NewGuid().ToString("N") + ".txt")
        curl.exe -s -N -X POST "$BaseUrl/api/ai/chat/stream" -H "Authorization: Bearer $token" `
            -H "Content-Type: application/json" -d $chatBody -o $tmp --max-time 90
        $content = Get-Content $tmp -Raw -ErrorAction SilentlyContinue
        Remove-Item $tmp -Force -ErrorAction SilentlyContinue
        Assert-True ($content -match "event:\s*(done|error)") "$tag SSE 优雅结束(done/error)"

        # 4) RAG 检索仍可用（BM25 不依赖外部服务；Embedding 故障走本地兜底）
        $ragBody = @{ query = "阿莫西林胶囊的禁忌"; topK = 5 } | ConvertTo-Json
        $rag = Invoke-RestMethod "$BaseUrl/api/rag/search" -Method Post -Headers $headers -ContentType "application/json" -Body $ragBody -TimeoutSec 30
        Assert-True ($rag.code -eq 0 -and $rag.data.documents.Count -ge 1) "$tag RAG 检索可用(BM25/本地向量兜底)"
    } catch {
        Assert-True $false "$tag 场景执行异常: $($_.Exception.Message)"
    } finally {
        Stop-Backend $backend.proc
    }
}

# E01: API 地址不可达（本机 9 端口丢弃连接）
Run-Scenario "E01 API不可达" "http://127.0.0.1:9/v1" "sk-placeholder-unreachable"
# E02: 真实地址 + 错误 Key（DeepSeek 返回 401）
Run-Scenario "E02 Key错误" "https://api.deepseek.com/v1" "sk-invalid-key-stage7-test"
# E01b: 未配置 Key（设计内降级路径）
Run-Scenario "E01b 无Key" "https://api.deepseek.com/v1" ""
# E04: 向量 Embedding 服务不可达 → 本地 hash 兜底，检索不中断
Run-Scenario "E04 Embedding不可达" "https://api.deepseek.com/v1" "" @{
    AI_EMBEDDING_BASE_URL = "http://127.0.0.1:9/v1"
    AI_EMBEDDING_API_KEY = "sk-placeholder-unreachable"
}

Write-Output ""
Write-Output "========================================="
Write-Output "EXCEPTION RESULT: PASS=$pass FAIL=$fail TOTAL=$($pass+$fail)"
Write-Output "========================================="
$results | ConvertTo-Json -Depth 3 | Set-Content -Path "docs/testing/stage7_exception_results.json" -Encoding UTF8
