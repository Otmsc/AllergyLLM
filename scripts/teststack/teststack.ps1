# DEC-067 T1 隔离测试栈：第二 MySQL 实例(3307) + 独立后端(8082) + 可选独立 vite(5174)。
# 环境偏差（DEC-067 踩坑）：本机 ANSI 代码页无法处理中文路径，mysqld 服务器模式会因
# 默认 <主机名>.err/.pid（主机名为中文）或中文 datadir 直接中止，故 MySQL 数据与日志
# 放纯 ASCII 路径 D:\mysql\allergy-teststack（仓库外、不入 Git）；后端/前端 PID 与
# embedding 配置仍在 backend/.run/teststack（Java/Node 支持 Unicode 路径）。
# 与共享 3306 / IDE 8080 / vite 5173 完全隔离；stop 只终止本脚本记录的 PID。
# 用法：
#   pwsh -File scripts/teststack/teststack.ps1 start [-WithFrontend] [-Jar <jar>] [-ManagementEndpoints health,metrics]
#   pwsh -File scripts/teststack/teststack.ps1 stop | status | seed
#   pwsh -File scripts/teststack/teststack.ps1 restart-backend [-Jar <jar>] [-ExtraEnvJson <file>]
#     restart-backend 仅重启本栈记录的后端 PID（DEC-069）；-ExtraEnvJson 指向 JSON 文件
#     （env 名→值），在 run.xml/embedding 配置之后应用，用于故障注入与 RAG 通道消融。
# 密钥来源：backend/.run/AllergyApplication.run.xml（DB/JWT/LLM/WEB_SEARCH）+
#           backend/.run/teststack/embedding.json（语义 Embedding，可选；缺省走本地哈希）。
param(
    [Parameter(Position = 0)][ValidateSet('start', 'stop', 'status', 'seed', 'restart-backend')][string]$Command = 'status',
    [switch]$WithFrontend,
    [switch]$SkipReindex,
    [string]$Jar = 'backend/target/allergy-platform-0.11.1.jar',
    [string]$ManagementEndpoints = 'health',
    [string]$ExtraEnvJson = ''
)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$runDir = Join-Path $root 'backend\.run\teststack'
$mysqlHome = 'D:\mysql\allergy-teststack'
$dataDir = Join-Path $mysqlHome 'data'
$mysqlBin = 'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin'
$mysqld = Join-Path $mysqlBin 'mysqld.exe'
$mysql = Join-Path $mysqlBin 'mysql.exe'
$mysqladmin = Join-Path $mysqlBin 'mysqladmin.exe'
$java = 'C:\Users\tom\.jdks\ms-17.0.19\bin\java.exe'
$base = 'http://127.0.0.1:8082'
$env:MYSQL_PWD = ''   # 隔离实例 root 空密码，防止继承外部 MYSQL_PWD

# 公开测试密码 123456 的 BCrypt 哈希（scripts/HashPwd.java 生成，非机密）
$testHash = '$2a$10$qkDo12gNujjEfNyb1.r3GOd8gAADVw4h3vPohWTslkq10Vqnk6rTG'

function Write-Step([string]$msg) { Write-Output "[teststack] $msg" }

function Get-OurPid([string]$name) {
    $f = Join-Path $runDir "$name.pid"
    if (Test-Path $f) { return [int](Get-Content $f -Raw).Trim() }
    return 0
}
function Save-OurPid([string]$name, [int]$procId) { Set-Content -Path (Join-Path $runDir "$name.pid") -Value $procId -Encoding ascii }
function Test-OurProcess([string]$name, [string]$expectName) {
    $procId = Get-OurPid $name
    if ($procId -le 0) { return $false }
    $p = Get-Process -Id $procId -ErrorAction SilentlyContinue
    return ($p -and $p.ProcessName -match $expectName)
}
function Get-PortOwner([int]$port) {
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if (-not $conn) { return 0 }
    return ($conn | Select-Object -First 1).OwningProcess
}
function Get-ProcessCommandLine([int]$procId) {
    $p = Get-CimInstance Win32_Process -Filter "ProcessId=$procId" -ErrorAction SilentlyContinue
    if ($p) { return [string]$p.CommandLine }
    return ''
}
function Sync-MySqlPid {
    # 端口持有者是唯一权威：PID 文件可能因手工重启或旧实例优雅停机残留而滞后（DEC-067 T2 首跑踩坑）
    $owner = Get-PortOwner 3307
    if ($owner -le 0) { return 0 }
    $cmd = Get-ProcessCommandLine $owner
    if ($cmd -notlike "*--datadir=$dataDir*") {
        throw "端口 3307 被非本栈进程占用（pid=$owner），请先手工确认，脚本不会终止未知进程"
    }
    if ((Get-OurPid 'mysql') -ne $owner) {
        Save-OurPid 'mysql' $owner
        Write-Host "[teststack] MySQL PID 文件校正为 3307 端口持有者 $owner"
    }
    return $owner
}
function Assert-PortFree([int]$port, [string]$name, [string]$expectName) {
    $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    if (-not $conn) { return }
    $owner = ($conn | Select-Object -First 1).OwningProcess
    if ((Test-OurProcess $name $expectName) -and $owner -eq (Get-OurPid $name)) { return }
    throw "端口 $port 被非本栈进程占用（pid=$owner），请先手工确认，脚本不会终止未知进程"
}

function Invoke-MySqlQuery([string]$sql) {
    $out = & $mysql --host=127.0.0.1 --port=3307 -uroot --default-character-set=utf8mb4 -N -e $sql 2>$null
    if ($LASTEXITCODE -ne 0) { return $null }
    return (($out | Out-String).Trim())
}
function Invoke-SqlFile([string]$file, [string]$db = '') {
    $argList = @('--host=127.0.0.1', '--port=3307', '-uroot', '--default-character-set=utf8mb4')
    if ($db) { $argList += $db }
    $p = Start-Process -FilePath $mysql -ArgumentList $argList -RedirectStandardInput $file `
        -RedirectStandardError (Join-Path $runDir 'sql-last-err.log') -NoNewWindow -Wait -PassThru
    if ($p.ExitCode -ne 0) { throw "SQL 执行失败：$file（详见 $runDir\sql-last-err.log）" }
}

function Start-StackMySql {
    if ((Sync-MySqlPid) -gt 0) { Write-Step 'MySQL 3307 已在运行'; return }
    if (Test-OurProcess 'mysql' 'mysqld') {
        # 记录进程存活但未监听 3307：可能是旧实例正在优雅停机，等待其退出避免双实例
        Write-Step '记录的 mysqld 存活但未监听 3307（可能正在停机），等待最多 30 秒'
        for ($i = 0; $i -lt 30; $i++) {
            Start-Sleep -Seconds 1
            if (-not (Test-OurProcess 'mysql' 'mysqld')) { break }
        }
        if (Test-OurProcess 'mysql' 'mysqld') { throw '旧 mysqld 未监听 3307 且 30 秒内未退出，请手工确认' }
    }
    New-Item -ItemType Directory -Force $mysqlHome | Out-Null
    if (-not (Test-Path (Join-Path $dataDir 'mysql'))) {
        Write-Step '初始化隔离 MySQL datadir（initialize-insecure，仅 127.0.0.1）'
        New-Item -ItemType Directory -Force $dataDir | Out-Null
        $p = Start-Process -FilePath $mysqld -ArgumentList '--initialize-insecure', "--datadir=$dataDir", `
            "--log-error=$(Join-Path $mysqlHome 'mysql-init.log')" -NoNewWindow -Wait -PassThru
        if ($p.ExitCode -ne 0) { throw "MySQL 初始化失败，见 $mysqlHome\mysql-init.log" }
    }
    Write-Step '启动隔离 MySQL：127.0.0.1:3307（mysqlx 关闭，避免与共享实例 33060 冲突）'
    $p = Start-Process -FilePath $mysqld -ArgumentList '--port=3307', '--bind-address=127.0.0.1', '--mysqlx=0', `
        "--datadir=$dataDir", "--log-error=$(Join-Path $mysqlHome 'mysql.err.log')", `
        "--pid-file=$(Join-Path $mysqlHome 'mysqld.pid')" -WindowStyle Hidden -PassThru
    Save-OurPid 'mysql' $p.Id
    $ok = $false
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 1
        $ping = & $mysqladmin --host=127.0.0.1 --port=3307 -uroot ping 2>$null
        if ($ping -match 'alive') { $ok = $true; break }
    }
    if (-not $ok) { throw "MySQL 3307 60 秒内未就绪，见 $mysqlHome\mysql.err.log" }
    [void](Sync-MySqlPid)
    Write-Step "MySQL 就绪 pid=$(Get-OurPid 'mysql')"
}

function Invoke-SeedSql {
    Write-Step '执行种子链：01-schema → V002–V009 → 知识全量 → 测试账号'
    Invoke-SqlFile (Join-Path $root 'deploy\init\01-schema.sql')
    Get-ChildItem (Join-Path $root 'deploy\migrations') -Filter 'V*.sql' | Sort-Object Name | ForEach-Object {
        Invoke-SqlFile $_.FullName 'allergy_llm'
    }
    $gz = Join-Path $root 'deploy\seed\knowledge_data.sql.gz'
    $sqlOut = Join-Path $runDir 'knowledge_data.sql'
    $inStream = [IO.File]::OpenRead($gz)
    $outStream = [IO.File]::Create($sqlOut)
    $gzip = New-Object IO.Compression.GzipStream($inStream, [IO.Compression.CompressionMode]::Decompress)
    $gzip.CopyTo($outStream); $gzip.Dispose(); $outStream.Dispose(); $inStream.Dispose()
    Invoke-SqlFile $sqlOut 'allergy_llm'
    $accounts = Join-Path $runDir 'accounts.sql'
    @"
USE allergy_llm;
INSERT IGNORE INTO sys_user (username,password_hash,email,role_code) VALUES
 ('user','$testHash','user@teststack.local','USER'),
 ('admin','$testHash','admin@teststack.local','ADMIN');
"@ | Set-Content -Path $accounts -Encoding utf8
    Invoke-SqlFile $accounts
    Write-Step ("种子完成：表数={0} 药品文档={1} 分段={2}" -f `
        (Invoke-MySqlQuery "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='allergy_llm'"), `
        (Invoke-MySqlQuery 'SELECT COUNT(*) FROM allergy_llm.ai_rag_document'), `
        (Invoke-MySqlQuery 'SELECT COUNT(*) FROM allergy_llm.ai_rag_chunk'))
}

function Get-EmbeddingConfig {
    $f = Join-Path $runDir 'embedding.json'
    if (Test-Path $f) { return (Get-Content $f -Raw | ConvertFrom-Json) }
    return $null
}

function Stop-StackBackend {
    # 仅终止本栈记录的后端 PID；端口被非记录进程占用时由 Start-StackBackend 的守卫拒绝
    if (Test-OurProcess 'backend' 'java') {
        $procId = Get-OurPid 'backend'
        Stop-Process -Id $procId -Force
        Write-Step "已停止 backend pid=$procId"
    }
    Remove-Item (Join-Path $runDir 'backend.pid') -ErrorAction SilentlyContinue
}

# DEC-069：长驻服务必须经中间 pwsh（ShellExecute，无句柄继承）拉起。
# 直接 Start-Process 重定向会让 java/node 继承调用方的重定向管道句柄，
# 使 `pwsh -File ... *> log` 这类编排脚本在子进程退出后仍等待管道闭合而挂起。
# 环境变量经 ShellExecute 默认环境继承链传递，ExtraEnvJson 覆盖仍然生效。
function Start-ServerDetached([string]$FilePath, [string[]]$ArgumentList, [string]$WorkingDirectory,
                              [string]$OutLog, [string]$ErrLog) {
    $pidFile = Join-Path $runDir ('launch-' + [IO.Path]::GetFileName($OutLog) + '.pid')
    Remove-Item -LiteralPath $pidFile -ErrorAction SilentlyContinue
    $quote = { param($s) "'" + ([string]$s).Replace("'", "''") + "'" }
    $argExpr = ($ArgumentList | ForEach-Object { & $quote $_ }) -join ','
    $inner = "`$p = Start-Process -FilePath $(& $quote $FilePath) -ArgumentList $argExpr " +
        "-WorkingDirectory $(& $quote $WorkingDirectory) -WindowStyle Hidden -PassThru " +
        "-RedirectStandardOutput $(& $quote $OutLog) -RedirectStandardError $(& $quote $ErrLog); " +
        "Set-Content -LiteralPath $(& $quote $pidFile) -Value `$p.Id"
    Start-Process -FilePath 'pwsh' -ArgumentList '-NoProfile', '-Command', $inner -WindowStyle Hidden | Out-Null
    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Milliseconds 500
        if (Test-Path -LiteralPath $pidFile) {
            $launchPid = (Get-Content -LiteralPath $pidFile -Raw).Trim()
            return [int]$launchPid
        }
    }
    throw "脱离式启动未在 15 秒内返回 PID：$FilePath（见 $ErrLog）"
}

function Start-StackBackend {
    if (Test-OurProcess 'backend' 'java') { Write-Step '后端 8082 已在运行'; return }
    Assert-PortFree 8082 'backend' 'java'
    $jarAbs = Join-Path $root $Jar
    if (-not (Test-Path $jarAbs)) { throw "jar 不存在：$jarAbs" }
    # 基础环境变量与 IDE 运行配置同源，再覆盖为隔离栈参数
    [xml]$x = Get-Content (Join-Path $root 'backend\.run\AllergyApplication.run.xml')
    foreach ($e in $x.SelectNodes('//env')) { Set-Item -Path ('Env:' + $e.name) -Value $e.value }
    $env:DB_URL = 'jdbc:mysql://127.0.0.1:3307/allergy_llm?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai'
    $env:DB_USERNAME = 'root'
    $env:DB_PASSWORD = ''
    $env:SERVER_PORT = '8082'
    $env:RAG_UPLOAD_DIR = (Join-Path $runDir 'uploads')
    $env:MANAGEMENT_ENDPOINTS = $ManagementEndpoints
    $emb = Get-EmbeddingConfig
    if ($emb) {
        $env:AI_EMBEDDING_BASE_URL = $emb.baseUrl
        $env:AI_EMBEDDING_API_KEY = $emb.apiKey
        $env:AI_EMBEDDING_MODEL = $emb.model
        $env:AI_EMBEDDING_DIM = "$($emb.dimension)"
        $env:RAG_VECTOR_MIN_SCORE = "$($emb.minScore)"
    } else {
        Remove-Item Env:AI_EMBEDDING_API_KEY -ErrorAction SilentlyContinue
        Remove-Item Env:AI_EMBEDDING_BASE_URL -ErrorAction SilentlyContinue
    }
    if ($ExtraEnvJson) {
        if (-not (Test-Path $ExtraEnvJson)) { throw "ExtraEnvJson 文件不存在：$ExtraEnvJson" }
        $overrides = Get-Content $ExtraEnvJson -Raw | ConvertFrom-Json
        foreach ($prop in $overrides.PSObject.Properties) {
            Set-Item -Path ('Env:' + $prop.Name) -Value ([string]$prop.Value)
            Write-Step "env 覆盖：$($prop.Name)（值不打印）"
        }
    }
    Write-Step "启动隔离后端 8082：$Jar（embedding=$(if($emb){$emb.model}else{'local-hash'})，management=$ManagementEndpoints）"
    $backendPid = Start-ServerDetached -FilePath $java -ArgumentList @('-jar', $jarAbs, '--server.port=8082') `
        -WorkingDirectory (Join-Path $root 'backend') `
        -OutLog (Join-Path $runDir 'backend.out.log') -ErrLog (Join-Path $runDir 'backend.err.log')
    Save-OurPid 'backend' $backendPid
    $ok = $false
    for ($i = 0; $i -lt 90; $i++) {
        Start-Sleep -Seconds 2
        try {
            $h = Invoke-RestMethod "$base/actuator/health" -TimeoutSec 3
            if ($h.status -eq 'UP') { $ok = $true; break }
        } catch { }
    }
    if (-not $ok) { throw '后端 180 秒内未就绪，见 backend.out.log / backend.err.log' }
    Write-Step "后端就绪 pid=$(Get-OurPid 'backend') health=UP"
}

function Invoke-ReindexIfNeeded {
    if ($SkipReindex) { Write-Step '跳过 reindex（-SkipReindex）'; return }
    $emb = Get-EmbeddingConfig
    $model = Invoke-MySqlQuery 'SELECT COALESCE(MAX(embedding_model),''NONE'') FROM allergy_llm.ai_rag_chunk'
    $need = if ($emb) { $model -notlike '*bge-m3*' } else { $model -like '*bge*' }
    if (-not $need) { Write-Step "向量模型已一致（$model），跳过 reindex"; return }
    Write-Step "向量模型不一致（当前=$model），admin 登录后全量 reindex（约 1 分钟）"
    $login = Invoke-RestMethod "$base/api/auth/login" -Method Post -ContentType 'application/json' `
        -Body (@{ username = 'admin'; password = '123456' } | ConvertTo-Json)
    if ($login.code -ne 0) { throw "admin 登录失败：$($login.message)" }
    $h = @{ Authorization = "Bearer $($login.data.token)" }
    $r = Invoke-RestMethod "$base/api/admin/rag/reindex" -Method Post -Headers $h -TimeoutSec 1800
    if ($r.code -ne 0) { throw "reindex 失败：$($r.message)" }
    Write-Step ("REINDEX documents={0} chunks={1} model={2}" -f $r.data.documents, $r.data.chunks, $r.data.embeddingModel)
}

function Invoke-SeedProfile {
    $login = Invoke-RestMethod "$base/api/auth/login" -Method Post -ContentType 'application/json' `
        -Body (@{ username = 'user'; password = '123456' } | ConvertTo-Json)
    if ($login.code -ne 0) { throw "user 登录失败：$($login.message)" }
    $h = @{ Authorization = "Bearer $($login.data.token)" }
    $profiles = Invoke-RestMethod "$base/api/profiles" -Headers $h
    if ($profiles.data -and $profiles.data.Count -gt 0) { Write-Step 'user 本人档案已存在，跳过'; return }
    $p = Invoke-RestMethod "$base/api/profiles" -Method Post -Headers $h -ContentType 'application/json' `
        -Body (@{ profileName = '测试本人'; relationToOwner = 'SELF'; isDefault = 1 } | ConvertTo-Json)
    if ($p.code -ne 0) { throw "创建档案失败：$($p.message)" }
    $profileId = $p.data.profileId
    $a = Invoke-RestMethod "$base/api/profiles/$profileId/allergies" -Method Post -Headers $h -ContentType 'application/json' `
        -Body (@{ allergenId = 1; reactionDesc = '既往注射青霉素后出现皮疹与瘙痒'; severityCode = 'HIGH';
                  recordStatus = 'CONFIRMED'; sourceType = 'SELF_REPORTED'; confirmedDate = '2024-05-10' } | ConvertTo-Json)
    if ($a.code -ne 0) { throw "创建过敏记录失败：$($a.message)" }
    Write-Step "user 档案已种入 profileId=$profileId（青霉素 HIGH CONFIRMED）"
}

function Start-StackVite {
    if (Test-OurProcess 'vite' 'node') { Write-Step 'vite 5174 已在运行'; return }
    Assert-PortFree 5174 'vite' 'node'
    $env:VITE_API_TARGET = $base
    $node = (Get-Command node).Source
    $vitePid = Start-ServerDetached -FilePath $node `
        -ArgumentList @('node_modules/vite/bin/vite.js', '--port', '5174', '--strictPort') `
        -WorkingDirectory (Join-Path $root 'frontend') `
        -OutLog (Join-Path $runDir 'vite.out.log') -ErrLog (Join-Path $runDir 'vite.err.log')
    Save-OurPid 'vite' $vitePid
    $ok = $false
    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Seconds 1
        try {
            $r = Invoke-WebRequest 'http://127.0.0.1:5174/' -UseBasicParsing -TimeoutSec 3
            if ($r.StatusCode -eq 200) { $ok = $true; break }
        } catch { }
    }
    if (-not $ok) { throw 'vite 5174 30 秒内未就绪，见 vite.out.log' }
    Write-Step "vite 就绪 pid=$(Get-OurPid 'vite') http://127.0.0.1:5174/"
}

function Stop-Stack {
    foreach ($name in @('vite', 'backend')) {
        if (Test-OurProcess $name $(if ($name -eq 'vite') { 'node' } else { 'java' })) {
            $procId = Get-OurPid $name
            Stop-Process -Id $procId -Force
            Write-Step "已停止 $name pid=$procId"
        }
        Remove-Item (Join-Path $runDir "$name.pid") -ErrorAction SilentlyContinue
    }
    [void](Sync-MySqlPid)
    $mysqlPid = Get-OurPid 'mysql'
    if ($mysqlPid -gt 0 -and (Get-Process -Id $mysqlPid -ErrorAction SilentlyContinue)) {
        Write-Step 'mysqladmin 优雅停机隔离 MySQL'
        & $mysqladmin --host=127.0.0.1 --port=3307 -uroot shutdown 2>$null
        $gone = $false
        for ($i = 0; $i -lt 20; $i++) {
            Start-Sleep -Seconds 1
            if (-not (Get-Process -Id $mysqlPid -ErrorAction SilentlyContinue)) { $gone = $true; break }
        }
        if (-not $gone) {
            Write-Step '优雅停机超时，强制终止本栈 mysqld（仅限记录的 PID）'
            Stop-Process -Id $mysqlPid -Force
        }
        Write-Step "已停止 mysql pid=$mysqlPid"
    }
    Remove-Item (Join-Path $runDir 'mysql.pid') -ErrorAction SilentlyContinue
    foreach ($port in @(5174, 8082, 3307)) {
        $conn = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
        if ($conn) { Write-Step "警告：端口 $port 仍有监听（pid=$(($conn|Select-Object -First 1).OwningProcess)），非本栈记录进程则不动" }
    }
    Write-Step 'stop 完成'
}

function Show-Status {
    $mysqlAlive = (Get-PortOwner 3307) -gt 0
    $backendAlive = Test-OurProcess 'backend' 'java'
    $viteAlive = Test-OurProcess 'vite' 'node'
    Write-Output ("mysql(3307)={0} backend(8082)={1} vite(5174)={2}" -f $mysqlAlive, $backendAlive, $viteAlive)
    if ($mysqlAlive) {
        Write-Output ("tables={0} users={1} documents={2} chunks={3} embeddingModel={4}" -f `
            (Invoke-MySqlQuery "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='allergy_llm'"), `
            (Invoke-MySqlQuery 'SELECT COUNT(*) FROM allergy_llm.sys_user'), `
            (Invoke-MySqlQuery 'SELECT COUNT(*) FROM allergy_llm.ai_rag_document'), `
            (Invoke-MySqlQuery 'SELECT COUNT(*) FROM allergy_llm.ai_rag_chunk'), `
            (Invoke-MySqlQuery 'SELECT COALESCE(MAX(embedding_model),''NONE'') FROM allergy_llm.ai_rag_chunk'))
    }
    if ($backendAlive) {
        try { Write-Output ("health={0}" -f (Invoke-RestMethod "$base/actuator/health" -TimeoutSec 5).status) }
        catch { Write-Output 'health=不可达' }
    }
}

New-Item -ItemType Directory -Force $runDir | Out-Null
switch ($Command) {
    'start' {
        Start-StackMySql
        $tables = Invoke-MySqlQuery "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='allergy_llm'"
        if (-not $tables -or [int]$tables -lt 37) { Invoke-SeedSql }
        Start-StackBackend
        Invoke-ReindexIfNeeded
        Invoke-SeedProfile
        if ($WithFrontend) { Start-StackVite }
        Write-Step 'start 完成：MySQL 3307 / 后端 8082 / 账号 user|admin 密码 123456'
    }
    'seed' {
        Start-StackMySql
        Invoke-SeedSql
        if (Test-OurProcess 'backend' 'java') {
            Invoke-ReindexIfNeeded
            Invoke-SeedProfile
        } else { Write-Step '后端未运行，reindex/档案种入留待 start' }
    }
    'stop' { Stop-Stack }
    'status' { Show-Status }
    'restart-backend' {
        Stop-StackBackend
        Start-StackBackend
    }
}
