# DEC-067 T1 补充：把共享开发库 3306 的知识基线（120 文档/1245 分段/78 APPROVED 规则）
# 只读同步到隔离库 3307。deploy/seed/knowledge_data.sql.gz 是 101 文档的旧快照，
# 本脚本用 mysqldump --single-transaction 只读导出 23 张知识表，不复制任何用户数据表。
# 用法：pwsh -NoProfile -File scripts/teststack/sync_knowledge_from_dev.ps1 [-SkipReindex]
param([switch]$SkipReindex)

$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$runDir = Join-Path $root 'backend\.run\teststack'
$mysqlBin = 'D:\mysql\mysql-8.0.34-winx64\mysql-8.0.34-winx64\bin'
$base = 'http://127.0.0.1:8082'

$knowledgeTables = @(
    'drug', 'drug_alias', 'drug_category', 'drug_ingredient', 'drug_instruction', 'drug_source',
    'ingredient', 'ingredient_alias', 'ingredient_category', 'ingredient_source', 'ingredient_allergen',
    'allergen', 'allergen_alias', 'allergen_reaction',
    'knowledge_reaction', 'knowledge_source', 'knowledge_audit_log', 'knowledge_import_batch',
    'knowledge_import_error', 'knowledge_schema_version',
    'ai_rag_document', 'ai_rag_chunk', 'rag_schema_version'
)

# 1. 只读导出开发库知识表（密码来自 IDE 运行配置，仅进程内环境变量）
[xml]$x = Get-Content (Join-Path $root 'backend\.run\AllergyApplication.run.xml')
$dbPwd = ($x.SelectNodes('//env') | Where-Object { $_.name -eq 'DB_PASSWORD' }).value
$env:MYSQL_PWD = $dbPwd
$dumpFile = Join-Path $runDir 'knowledge_sync_dump.sql'
$argList = @('--host=127.0.0.1', '--port=3306', '-uroot', '--single-transaction', '--no-create-info',
    '--complete-insert', '--skip-triggers', '--default-character-set=utf8mb4', 'allergy_llm') + $knowledgeTables
$p = Start-Process -FilePath (Join-Path $mysqlBin 'mysqldump.exe') -ArgumentList $argList `
    -RedirectStandardOutput $dumpFile -RedirectStandardError (Join-Path $runDir 'dump-err.log') `
    -NoNewWindow -Wait -PassThru
$env:MYSQL_PWD = ''
if ($p.ExitCode -ne 0) { throw "mysqldump 失败，见 $runDir\dump-err.log" }
Write-Output "[sync] 导出完成：$([Math]::Round((Get-Item $dumpFile).Length/1MB,2)) MB"

# 2. 组装单会话导入文件：关外键 → 清空知识表 → 导入 → 开外键（用户数据表不受影响）
$combined = Join-Path $runDir 'knowledge_sync_combined.sql'
$header = "USE allergy_llm;`nSET FOREIGN_KEY_CHECKS=0;`n" + (($knowledgeTables | ForEach-Object { "DELETE FROM ``$_``;" }) -join "`n") + "`n"
$footer = "`nSET FOREIGN_KEY_CHECKS=1;`n"
$out = [IO.File]::Create($combined)
$hb = [Text.Encoding]::UTF8.GetBytes($header); $out.Write($hb, 0, $hb.Length)
$ds = [IO.File]::OpenRead($dumpFile); $ds.CopyTo($out); $ds.Dispose()
$fb = [Text.Encoding]::UTF8.GetBytes($footer); $out.Write($fb, 0, $fb.Length)
$out.Dispose()
$env:MYSQL_PWD = ''
$imp = Start-Process -FilePath (Join-Path $mysqlBin 'mysql.exe') `
    -ArgumentList @('--host=127.0.0.1', '--port=3307', '-uroot', '--default-character-set=utf8mb4') `
    -RedirectStandardInput $combined -RedirectStandardError (Join-Path $runDir 'sync-err.log') `
    -NoNewWindow -Wait -PassThru
if ($imp.ExitCode -ne 0) { throw "导入失败，见 $runDir\sync-err.log" }

# 3. 核对计数
$countSql = "SELECT (SELECT COUNT(*) FROM drug), (SELECT COUNT(*) FROM ai_rag_document), (SELECT COUNT(*) FROM ai_rag_chunk), (SELECT COUNT(*) FROM ingredient_allergen WHERE review_status='APPROVED')"
$counts = & (Join-Path $mysqlBin 'mysql.exe') --host=127.0.0.1 --port=3307 -uroot -N -e $countSql 2>$null
Write-Output "[sync] 隔离库计数（药/文档/分段/APPROVED 规则）：$counts"

# 4. reindex 刷新常驻向量快照（导入的向量虽为 bge-m3，快照仍需重建）
if (-not $SkipReindex) {
    $login = Invoke-RestMethod "$base/api/auth/login" -Method Post -ContentType 'application/json' `
        -Body (@{ username = 'admin'; password = '123456' } | ConvertTo-Json)
    if ($login.code -ne 0) { throw "admin 登录失败：$($login.message)" }
    $h = @{ Authorization = "Bearer $($login.data.token)" }
    $r = Invoke-RestMethod "$base/api/admin/rag/reindex" -Method Post -Headers $h -TimeoutSec 1800
    if ($r.code -ne 0) { throw "reindex 失败：$($r.message)" }
    Write-Output ("[sync] REINDEX documents={0} chunks={1} model={2}" -f $r.data.documents, $r.data.chunks, $r.data.embeddingModel)
}
Write-Output '[sync] 完成'
