# 知识图谱真实接口集成验证
# 前置：后端已启动、V002 迁移已执行、docs/ai-assistant/test-data 存在
# 用法：$env:DB_PASSWORD="1234"; .\scripts\verify_knowledge_graph.ps1
param(
    [string]$BaseUrl = "http://127.0.0.1:8080",
    [string]$AdminUser = "admin",
    [string]$AdminPassword = "123456"
)

$ErrorActionPreference = "Stop"
$pass = 0
$fail = 0

function Assert-True([bool]$condition, [string]$name) {
    if ($condition) {
        Write-Output "PASS  $name"
        $script:pass++
    } else {
        Write-Output "FAIL  $name"
        $script:fail++
    }
}

function Login([string]$username, [string]$password) {
    $body = @{ username = $username; password = $password } | ConvertTo-Json
    $res = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -ContentType "application/json" -Body $body
    if ($res.code -ne 0) { throw "登录失败：$($res.message)" }
    return $res.data.token
}

$adminToken = Login $AdminUser $AdminPassword
$adminHeaders = @{ Authorization = "Bearer $adminToken" }
$userToken = Login "user" "123456"
$userHeaders = @{ Authorization = "Bearer $userToken" }

$csv = Get-Item "docs/ai-assistant/test-data/knowledge-graph-test.csv"
$import = Invoke-RestMethod "$BaseUrl/api/admin/knowledge/import" -Method Post -Headers $adminHeaders `
    -Form @{ type = "GRAPH"; file = $csv }
Assert-True ($import.data.status -eq "SUCCESS") "CSV 导入成功"
Assert-True ($import.data.successRows -eq 3) "导入 3 行"

$drugs = Invoke-RestMethod "$BaseUrl/api/knowledge/drugs?keyword=TEST-KG-复方测试药&page=1&size=10" -Headers $userHeaders
$drug = $drugs.data.items[0]
Assert-True ($null -ne $drug) "按名称查询药品"
Assert-True ($drug.ingredientCount -eq 2) "多成分药品返回 2 个成分"

$detail = Invoke-RestMethod "$BaseUrl/api/knowledge/drugs/$($drug.drugId)" -Headers $userHeaders
Assert-True ($detail.data.ingredients.Count -eq 2) "药品详情包含成分"
$ingredientA = $detail.data.ingredients | Where-Object { $_.standardName -eq "TEST-KG-成分A" }
Assert-True ($ingredientA.categories.Count -ge 1) "成分返回类别"

$relations = Invoke-RestMethod "$BaseUrl/api/knowledge/ingredients/$($ingredientA.ingredientId)/allergens?page=1&size=20" -Headers $userHeaders
$approved = $relations.data.items | Where-Object { $_.allergenName -eq "TEST-KG-过敏原" }
$pending = $relations.data.items | Where-Object { $_.allergenName -eq "TEST-KG-未审过敏原" }
Assert-True ($approved.reviewStatus -eq "APPROVED" -and $approved.formal -eq $true) "已审核关系 formal=true"
Assert-True ($pending.reviewStatus -eq "PENDING" -and $pending.formal -eq $false) "未审核关系 formal=false"

$path = Invoke-RestMethod "$BaseUrl/api/knowledge/drugs/$($drug.drugId)/allergens/$($approved.allergenId)/path" -Headers $userHeaders
Assert-True ($path.data.found -eq $true -and $path.data.paths.Count -ge 1) "已审核路径可查询"
Assert-True ($null -ne $path.data.paths[0].source.documentTitle) "路径包含证据来源"

$evidence = Invoke-RestMethod "$BaseUrl/api/knowledge/allergens/$($approved.allergenId)/evidence?page=1&size=20" -Headers $userHeaders
Assert-True ($evidence.data.total -ge 1) "过敏原可查询证据"

$pendingPath = Invoke-RestMethod "$BaseUrl/api/knowledge/drugs/$($drug.drugId)/allergens/$($pending.allergenId)/path" -Headers $userHeaders
Assert-True ($pendingPath.data.found -eq $false -and $pendingPath.data.status -eq "NOT_APPROVED") "未审核关系不进入正式路径"

$missingPath = Invoke-RestMethod "$BaseUrl/api/knowledge/drugs/4/allergens/$($approved.allergenId)/path" -Headers $userHeaders
Assert-True ($missingPath.data.status -eq "INGREDIENT_MISSING") "成分缺失返回 INGREDIENT_MISSING"

try {
    Invoke-RestMethod "$BaseUrl/api/knowledge/drugs/$($drug.drugId)/allergens/$($approved.allergenId)/path?includeUnreviewed=true" -Headers $userHeaders | Out-Null
    Assert-True $false "普通用户不得查看未审核关系"
} catch {
    Assert-True ($_.Exception.Response.StatusCode.value__ -eq 403) "普通用户查看未审核关系返回 403"
}

$badCsv = Join-Path $env:TEMP "kg-bad-$([DateTime]::Now.Ticks).csv"
@"
drug_generic_name,ingredient_name,allergen_name,match_basis,review_status
TEST-KG-错误药,TEST-KG-成分A,TEST-KG-过敏原,测试依据,APPROVED
"@ | Set-Content -Path $badCsv -Encoding utf8
$bad = Invoke-RestMethod "$BaseUrl/api/admin/knowledge/import" -Method Post -Headers $adminHeaders `
    -Form @{ type = "GRAPH"; file = (Get-Item $badCsv) }
Assert-True ($bad.data.status -eq "FAILED") "无来源 APPROVED 导入被拒绝"
$errorCsv = Invoke-WebRequest "$BaseUrl/api/admin/knowledge/import/batches/$($bad.data.batchId)/errors.csv" -Headers $adminHeaders
Assert-True ($errorCsv.StatusCode -eq 200 -and $errorCsv.Content -match "SOURCE_REQUIRED") "错误文件可导出"

if ($env:DB_PASSWORD) {
    $cleanup = @"
DELETE FROM knowledge_import_error WHERE batch_id IN (SELECT batch_id FROM knowledge_import_batch WHERE file_name LIKE 'knowledge-graph-test%' OR file_name LIKE 'kg-bad%');
DELETE FROM knowledge_import_batch WHERE file_name LIKE 'knowledge-graph-test%' OR file_name LIKE 'kg-bad%';
DELETE FROM knowledge_audit_log WHERE after_data LIKE '%TEST-KG-%';
DELETE FROM ingredient_allergen WHERE ingredient_id IN (SELECT ingredient_id FROM ingredient WHERE standard_name LIKE 'TEST-KG-%') OR allergen_id IN (SELECT allergen_id FROM allergen WHERE standard_name LIKE 'TEST-KG-%');
DELETE FROM allergen_reaction WHERE allergen_id IN (SELECT allergen_id FROM allergen WHERE standard_name LIKE 'TEST-KG-%');
DELETE FROM ingredient_category WHERE ingredient_id IN (SELECT ingredient_id FROM ingredient WHERE standard_name LIKE 'TEST-KG-%') OR category_id IN (SELECT category_id FROM drug_category WHERE category_code LIKE 'TEST-KG-%');
DELETE FROM drug_instruction WHERE drug_id IN (SELECT drug_id FROM drug WHERE generic_name LIKE 'TEST-KG-%');
DELETE FROM drug_source WHERE drug_id IN (SELECT drug_id FROM drug WHERE generic_name LIKE 'TEST-KG-%');
DELETE FROM ingredient_source WHERE ingredient_id IN (SELECT ingredient_id FROM ingredient WHERE standard_name LIKE 'TEST-KG-%');
DELETE FROM drug_ingredient WHERE drug_id IN (SELECT drug_id FROM drug WHERE generic_name LIKE 'TEST-KG-%') OR ingredient_id IN (SELECT ingredient_id FROM ingredient WHERE standard_name LIKE 'TEST-KG-%');
DELETE FROM drug WHERE generic_name LIKE 'TEST-KG-%';
DELETE FROM ingredient WHERE standard_name LIKE 'TEST-KG-%';
DELETE FROM allergen WHERE standard_name LIKE 'TEST-KG-%';
DELETE FROM drug_category WHERE category_code LIKE 'TEST-KG-%';
DELETE FROM knowledge_reaction WHERE reaction_code LIKE 'TEST-KG-%';
DELETE FROM knowledge_source WHERE source_name = 'TEST-KG-来源';
"@
    $cleanup | mysql -uroot -p"$env:DB_PASSWORD" allergy_llm
    Write-Output "PASS  测试数据已清理"
} else {
    Write-Warning "未设置 DB_PASSWORD，测试数据（TEST-KG-*）保留，请手工清理"
}

Remove-Item $badCsv -Force -ErrorAction SilentlyContinue
Write-Output ""
Write-Output "结果：PASS=$pass FAIL=$fail"
if ($fail -gt 0) { exit 1 }
