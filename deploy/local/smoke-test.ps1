# 用药安全平台生产上线冒烟测试（本地 Windows -> 公网入口，pwsh 7）
# 用法：pwsh -File deploy/local/smoke-test.ps1 -DemoPw <口令> -AdminPw <口令>
# 输出：控制台 PASS/FAIL + docs/deployment/stage8_smoke_results.json（真实测量，禁止手工改写）
param(
    [Parameter(Mandatory)][string]$DemoPw,
    [Parameter(Mandatory)][string]$AdminPw,
    [string]$BaseUrl = "https://101.37.241.65/yaoanjian"
)
$ErrorActionPreference = "Stop"
$results = [System.Collections.ArrayList]::new()
$tmp = Join-Path $env:TEMP ("yaj_smoke_" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Force $tmp | Out-Null

function Record($name, $pass, $detail, $ms) {
    $r = [pscustomobject]@{ test = $name; pass = [bool]$pass; detail = $detail; elapsedMs = [int]$ms }
    [void]$results.Add($r)
    $tag = if ($pass) { "PASS" } else { "FAIL" }
    Write-Host ("[{0}] {1} ({2} ms) {3}" -f $tag, $name, [int]$ms, $detail)
}

function CurlJson($method, $url, $bodyObj, $token) {
    $args = @("-s", "-k", "-X", $method, "-w", "`n%{http_code}", "--max-time", "120", $url)
    if ($token) { $args += @("-H", "Authorization: Bearer $token") }
    if ($null -ne $bodyObj) {
        $f = Join-Path $tmp ([guid]::NewGuid().ToString("N") + ".json")
        [System.IO.File]::WriteAllText($f, ($bodyObj | ConvertTo-Json -Depth 8 -Compress), [System.Text.UTF8Encoding]::new($false))
        $args += @("-H", "Content-Type: application/json", "--data-binary", "@$f")
    }
    $raw = (& curl.exe @args) -join "`n"
    $idx = $raw.LastIndexOf("`n")
    $code = [int]$raw.Substring($idx + 1)
    $body = $raw.Substring(0, $idx)
    $json = $null
    try { $json = $body | ConvertFrom-Json } catch {}
    return @{ http = $code; json = $json; raw = $body }
}

$sw = [System.Diagnostics.Stopwatch]::StartNew()

# 1 前端访问
$sw.Restart()
$r = & curl.exe -s -k -o "$tmp\index.html" -w "%{http_code}" "$BaseUrl/"
$ok = ($r -eq "200") -and (Select-String -Path "$tmp\index.html" -Pattern "/yaoanjian/assets/" -Quiet)
Record "01_frontend" $ok "http=$r assetBase=/yaoanjian/" $sw.ElapsedMilliseconds

# 2 登录认证
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/auth/login" @{ username = "demo"; password = $DemoPw } $null
$demoToken = $r.json.data.token
$ok = ($r.http -eq 200) -and $demoToken
Record "02_login_demo" $ok "http=$($r.http) tokenLen=$($demoToken.Length)" $sw.ElapsedMilliseconds
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/auth/login" @{ username = "demo"; password = "wrong-password-x" } $null
Record "02_login_wrong_pw" ($r.json.code -ne 0) "code=$($r.json.code) msg=$($r.json.message)" $sw.ElapsedMilliseconds
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/auth/login" @{ username = "admin"; password = $AdminPw } $null
$adminToken = $r.json.data.token
Record "02_login_admin" ([bool]$adminToken) "role=$($r.json.data.user.roleCode)" $sw.ElapsedMilliseconds

# 3 后端健康
$sw.Restart()
$r = CurlJson GET "$BaseUrl/actuator/health" $null $null
Record "03_health" ($r.json.status -eq "UP") "status=$($r.json.status)" $sw.ElapsedMilliseconds

# 4 数据库/药品查询
$sw.Restart()
$kw = [uri]::EscapeDataString("阿莫西林")
$r = CurlJson GET "$BaseUrl/api/drugs?keyword=$kw&page=1&size=5" $null $demoToken
$ok = ($r.json.code -eq 0) -and ($r.json.data.total -ge 1)
Record "04_drug_query" $ok "total=$($r.json.data.total)" $sw.ElapsedMilliseconds

# 5 DeepSeek 真实调用
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/ai/chat" @{ message = "阿莫西林胶囊的用法用量是什么？" } $demoToken
$ok = ($r.json.code -eq 0) -and ($r.json.data.fallback -eq $false) -and $r.json.data.answer
Record "05_deepseek_chat" $ok "provider=$($r.json.data.provider) model=$($r.json.data.model) fallback=$($r.json.data.fallback) answerLen=$($r.json.data.answer.Length)" $sw.ElapsedMilliseconds

# 6 RAG 检索
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/rag/search" @{ query = "青霉素过敏能不能用阿莫西林"; topK = 5 } $demoToken
$hits = $r.json.data.documents
$ok = ($r.json.code -eq 0) -and ($hits.Count -ge 1)
$firstTitle = if ($hits.Count -ge 1) { $hits[0].documentTitle } else { "(none)" }
Record "06_rag_search" $ok "hits=$($hits.Count) evidence=$($r.json.data.evidence.Count) firstTitle=$firstTitle" $sw.ElapsedMilliseconds

# 7 Agent 工具调用
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/ai/conversations?title=stage8-smoke" @{} $demoToken
$convId = $r.json.data.conversationId
$r = CurlJson POST "$BaseUrl/api/ai/agent/chat" @{ conversationId = $convId; message = "帮我查询阿莫西林的成分信息" } $demoToken
$tools = $r.json.data.toolCalls
$ok = ($r.json.code -eq 0) -and ($tools.Count -ge 1)
Record "07_agent_tool" $ok "conv=$convId tools=$($tools.Count) names=$(($tools | ForEach-Object { $_.toolName }) -join ',')" $sw.ElapsedMilliseconds
$sw.Restart()
$r = CurlJson GET "$BaseUrl/api/ai/agent/audit?conversationId=$convId&page=1&size=5" $null $demoToken
$auditOk = ($r.json.code -eq 0) -and ($r.json.data.total -ge 1)
Record "07_agent_audit" $auditOk "auditTotal=$($r.json.data.total)" $sw.ElapsedMilliseconds

# 8 权限与隐私
$sw.Restart()
$r = CurlJson GET "$BaseUrl/api/profiles" $null $null
Record "08_profile_unauth" ($r.http -eq 401) "http=$($r.http)" $sw.ElapsedMilliseconds
$sw.Restart()
$r = CurlJson GET "$BaseUrl/api/ai/conversations/$convId/messages" $null $adminToken
Record "08_cross_user_conv" (($r.http -ne 200) -or ($r.json.code -ne 0)) "http=$($r.http) code=$($r.json.code) msg=$($r.json.message)" $sw.ElapsedMilliseconds
$sw.Restart()
$r = CurlJson GET "$BaseUrl/api/profiles/1/allergies" $null $adminToken
Record "08_cross_user_profile" (($r.http -ne 200) -or ($r.json.code -ne 0)) "http=$($r.http) code=$($r.json.code) msg=$($r.json.message)" $sw.ElapsedMilliseconds

# 9 风险筛查（demo 青霉素过敏 x 药品1 阿莫西林）
$sw.Restart()
$r = CurlJson POST "$BaseUrl/api/screenings" @{ profileId = 1; drugId = 1 } $demoToken
$d = $r.json.data
$ok = ($r.json.code -eq 0) -and ($d.riskLevel -eq "HIGH") -and ($d.matchStatus -eq "MATCHED")
$dJson = ($d | ConvertTo-Json -Depth 3 -Compress)
Record "09_screening" $ok ("result=" + $dJson.Substring(0, [Math]::Min(300, $dJson.Length))) $sw.ElapsedMilliseconds

# 10 SSE 流式
$sw.Restart()
$f = Join-Path $tmp "sse.json"
[System.IO.File]::WriteAllText($f, (@{ conversationId = $convId; message = "青霉素过敏者使用阿莫西林有什么风险？" } | ConvertTo-Json -Compress), [System.Text.UTF8Encoding]::new($false))
$sse = (& curl.exe -s -N -X POST "$BaseUrl/api/ai/agent/chat/stream" -H "Authorization: Bearer $demoToken" -H "Content-Type: application/json" -H "Accept: text/event-stream" --data-binary "@$f" --max-time 120) -join "`n"
$ok = ($sse -match "event:") -and ($sse -match "event:done")
Record "10_sse_stream" $ok "bytes=$($sse.Length) done=$($sse -match 'event:done')" $sw.ElapsedMilliseconds

# 11 HTTPS（自签名 IP 证书）
$sw.Restart()
$httpsBase = $BaseUrl -replace "^http://", "https://"
$r = & curl.exe -sk -o "$tmp\https.html" -w "%{http_code}" "$httpsBase/"
Record "11_https" ($r -eq "200") "http=$r (self-signed IP cert, -k)" $sw.ElapsedMilliseconds

# 汇总
$passCount = ($results | Where-Object pass).Count
Write-Host ("SUMMARY: {0}/{1} PASS" -f $passCount, $results.Count)
$out = Join-Path (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)) "docs\deployment\stage8_smoke_results.json"
$results | ConvertTo-Json -Depth 5 | Set-Content -Path $out -Encoding UTF8
Remove-Item -Recurse -Force $tmp
if ($passCount -lt $results.Count) { exit 1 } else { exit 0 }
