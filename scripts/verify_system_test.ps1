param([string]$Base = 'http://127.0.0.1:8080')

# 阶段九 系统测试：真实接口回归（后端 8080 / MySQL allergy_llm）
# 用法：pwsh -File scripts/verify_system_test.ps1
# 说明：以 user/123456 与 admin/123456 为主账号；测试产生的临时用户、用药、反应与筛查会在结束时清理。

$ErrorActionPreference = 'Stop'
$Base = 'http://127.0.0.1:8080'
$script:pass = 0
$script:fail = 0
$script:state = @{
    userToken = $null; adminToken = $null; tempToken = $null
    medicationId = $null; reactionId = $null; screeningId = $null
    tempUsername = $null; accessId = $null
}

function Req {
    param([string]$Method, [string]$Path, [string]$Token, $Body)
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $reqArgs = @{ Method = $Method; Uri = ($Base + $Path); Headers = $headers; SkipHttpErrorCheck = $true }
    if ($null -ne $Body) {
        $reqArgs['Body'] = ($Body | ConvertTo-Json -Depth 8 -Compress)
        $reqArgs['ContentType'] = 'application/json'
    }
    $resp = Invoke-WebRequest @reqArgs
    $json = $null
    try { $json = $resp.Content | ConvertFrom-Json } catch { }
    return [pscustomobject]@{ Status = [int]$resp.StatusCode; Json = $json; Raw = $resp.Content }
}

function Check {
    param([string]$Name, [bool]$Condition, [string]$Detail = '')
    if ($Condition) {
        $script:pass++
        Write-Host ("PASS  " + $Name) -ForegroundColor Green
    } else {
        $script:fail++
        Write-Host ("FAIL  " + $Name + " :: " + $Detail) -ForegroundColor Red
    }
}

function Cleanup {
    try {
        if ($script:state.reactionId -and $script:state.userToken) {
            Req DELETE "/api/profiles/7/reactions/$($script:state.reactionId)" $script:state.userToken | Out-Null
        }
        if ($script:state.medicationId -and $script:state.userToken) {
            Req DELETE "/api/profiles/7/medications/$($script:state.medicationId)" $script:state.userToken | Out-Null
        }
    } catch { }
    $sql = @()
    if ($script:state.tempUsername) {
        $sql += "UPDATE user_profile SET linked_user_id=NULL WHERE linked_user_id IN (SELECT user_id FROM sys_user WHERE username='$($script:state.tempUsername)');"
        $sql += "DELETE FROM profile_access WHERE user_id IN (SELECT user_id FROM sys_user WHERE username='$($script:state.tempUsername)');"
        $sql += "DELETE FROM sys_user WHERE username='$($script:state.tempUsername)';"
    }
    if ($script:state.screeningId) {
        $sql += "DELETE FROM ai_advice_record WHERE screening_id=$($script:state.screeningId);"
        $sql += "DELETE FROM screening_detail WHERE screening_id=$($script:state.screeningId);"
        $sql += "DELETE FROM screening_record WHERE screening_id=$($script:state.screeningId);"
    }
    if ($sql.Count -gt 0) {
        if ($env:DB_PASSWORD) {
            & mysql -uroot "-p$env:DB_PASSWORD" -D allergy_llm -e ($sql -join ' ') 2>$null | Out-Null
        } else {
            Write-Host 'WARN 未设置 DB_PASSWORD，跳过临时数据清理' -ForegroundColor Yellow
        }
    }
}

Write-Host '=== 阶段九 系统测试：真实接口回归 ===' -ForegroundColor Cyan
Write-Host ("环境：" + $Base + " / MySQL allergy_llm / " + (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'))

try {
    # ---------- 1. 认证 ----------
    $userLogin = Req POST '/api/auth/login' $null @{ username = 'user'; password = '123456' }
    $script:state.userToken = $userLogin.Json.data.token
    Check 'A01 普通用户登录成功' ($userLogin.Status -eq 200 -and $script:state.userToken.Length -gt 20) ("status=" + $userLogin.Status)

    $adminLogin = Req POST '/api/auth/login' $null @{ username = 'admin'; password = '123456' }
    $script:state.adminToken = $adminLogin.Json.data.token
    Check 'A02 管理员登录成功' ($adminLogin.Status -eq 200 -and $script:state.adminToken.Length -gt 20) ("status=" + $adminLogin.Status)

    $wrongLogin = Req POST '/api/auth/login' $null @{ username = 'user'; password = 'wrong-password' }
    Check 'A03 错误密码返回 401' ($wrongLogin.Status -eq 401) ("status=" + $wrongLogin.Status)

    $forged = Req GET '/api/profiles' 'not-a-valid-token'
    Check 'A04 伪造令牌返回 401' ($forged.Status -eq 401) ("status=" + $forged.Status)

    $anonProfiles = Req GET '/api/profiles' $null
    Check 'A05 匿名访问档案返回 401' ($anonProfiles.Status -eq 401) ("status=" + $anonProfiles.Status)

    $userAdmin = Req GET '/api/admin/stats' $script:state.userToken
    Check 'A06 普通用户访问管理端返回 403' ($userAdmin.Status -eq 403) ("status=" + $userAdmin.Status)

    # ---------- 2. 核心链路 ----------
    $profiles = Req GET '/api/profiles' $script:state.userToken
    Check 'B01 档案列表返回 200 且包含档案 7' ($profiles.Status -eq 200 -and ($profiles.Json.data | Where-Object { $_.profileId -eq 7 })) ("status=" + $profiles.Status)

    $profile7 = Req GET '/api/profiles/7' $script:state.userToken
    Check 'B02 档案 7 详情可读' ($profile7.Status -eq 200) ("status=" + $profile7.Status)

    $allergies = Req GET '/api/profiles/7/allergies' $script:state.userToken
    Check 'B03 档案 7 过敏记录可读且非空' ($allergies.Status -eq 200 -and $allergies.Json.data.Count -gt 0) ("status=" + $allergies.Status)

    $allergenSearch = Req GET ('/api/allergens?keyword=' + [uri]::EscapeDataString('青霉素') + '&page=1&size=20') $script:state.userToken
    Check 'B04 过敏原关键词搜索有结果' ($allergenSearch.Status -eq 200 -and $allergenSearch.Json.data.Count -gt 0) ("status=" + $allergenSearch.Status + " count=" + $allergenSearch.Json.data.Count)

    $drugSearch = Req GET ('/api/drugs?keyword=' + [uri]::EscapeDataString('阿莫西林') + '&page=1&size=10') $script:state.userToken
    Check 'B05 药品关键词搜索有结果' ($drugSearch.Status -eq 200 -and $drugSearch.Json.data.items.Count -gt 0) ("status=" + $drugSearch.Status)

    $screening = Req POST '/api/screenings' $script:state.userToken @{ profileId = 7; drugId = 1 }
    $script:state.screeningId = $screening.Json.data.screeningId
    Check 'B06 阿莫西林筛查命中（MATCHED）' ($screening.Status -eq 200 -and $screening.Json.data.matchStatus -eq 'MATCHED') ("status=" + $screening.Status + " match=" + $screening.Json.data.matchStatus)
    Check 'B07 命中风险等级为 HIGH' ($screening.Json.data.riskLevel -eq 'HIGH') ("risk=" + $screening.Json.data.riskLevel)

    $screeningDetail = Req GET ("/api/screenings/" + $script:state.screeningId) $script:state.userToken
    Check 'B08 筛查详情含命中明细' ($screeningDetail.Status -eq 200 -and $screeningDetail.Json.data.details.Count -gt 0) ("status=" + $screeningDetail.Status)

    $screeningList = Req GET '/api/screenings?profileId=7&page=1&size=5' $script:state.userToken
    Check 'B09 筛查历史分页可读' ($screeningList.Status -eq 200 -and $screeningList.Json.data.total -ge 1) ("status=" + $screeningList.Status)

    $advice = Req POST ("/api/screenings/" + $script:state.screeningId + '/advice') $script:state.userToken
    $adviceOk = $advice.Status -eq 200 -and $advice.Json.data.explanation -and $advice.Json.data.alternatives -and $advice.Json.data.seeDoctor -and $advice.Json.data.emergency -and $advice.Json.data.disclaimer
    Check 'B10 AI 建议四段内容与非诊断声明齐全' $adviceOk ("status=" + $advice.Status)

    $adviceRead = Req GET ("/api/screenings/" + $script:state.screeningId + '/advice') $script:state.userToken
    Check 'B11 AI 建议可再次读取' ($adviceRead.Status -eq 200 -and $adviceRead.Json.data.adviceId) ("status=" + $adviceRead.Status)

    # ---------- 3. 用药与反应记录 ----------
    $med = Req POST '/api/profiles/7/medications' $script:state.userToken @{
        drugId = 1; drugName = '系统测试用药'; doseDesc = '1 片'; frequencyDesc = '每日 1 次'
        startDate = '2026-12-01'; medicationStatus = 'CURRENT'; note = '阶段九系统测试数据'
    }
    $script:state.medicationId = $med.Json.data.medicationId
    Check 'C01 新增用药记录成功' ($med.Status -eq 200 -and $script:state.medicationId) ("status=" + $med.Status)

    $medList = Req GET '/api/profiles/7/medications?page=1&size=10' $script:state.userToken
    Check 'C02 用药记录分页包含新增项' ($medList.Status -eq 200 -and ($medList.Json.data.items | Where-Object { $_.medicationId -eq $script:state.medicationId })) ("status=" + $medList.Status)

    $medUpdate = Req PUT ("/api/profiles/7/medications/" + $script:state.medicationId) $script:state.userToken @{
        drugId = 1; drugName = '系统测试用药'; doseDesc = '1 片'; frequencyDesc = '每日 1 次'
        startDate = '2026-12-01'; endDate = '2026-12-02'; medicationStatus = 'COMPLETED'; note = '阶段九系统测试数据'
    }
    Check 'C03 更新用药状态为 COMPLETED' ($medUpdate.Status -eq 200 -and $medUpdate.Json.data.medicationStatus -eq 'COMPLETED') ("status=" + $medUpdate.Status)

    $reaction = Req POST '/api/profiles/7/reactions' $script:state.userToken @{
        medicationId = $script:state.medicationId; symptomDesc = '系统测试：轻微皮疹'
        severityCode = 'LOW'; occurredAt = '2026-12-02T10:00:00'; reportSource = 'USER'
    }
    $script:state.reactionId = $reaction.Json.data.reactionId
    Check 'C04 新增反应日志成功并带出药名' ($reaction.Status -eq 200 -and $reaction.Json.data.drugName -eq '系统测试用药') ("status=" + $reaction.Status)

    $badSeverity = Req POST '/api/profiles/7/reactions' $script:state.userToken @{
        medicationId = $script:state.medicationId; symptomDesc = '非法严重程度'; severityCode = 'SEVERE'
    }
    Check 'C05 非法严重程度返回 400' ($badSeverity.Status -eq 400) ("status=" + $badSeverity.Status)

    $reactionList = Req GET ("/api/profiles/7/reactions?medicationId=" + $script:state.medicationId + '&page=1&size=10') $script:state.userToken
    Check 'C06 反应日志可按用药记录过滤' ($reactionList.Status -eq 200 -and $reactionList.Json.data.total -ge 1) ("status=" + $reactionList.Status)

    $medDelete = Req DELETE ("/api/profiles/7/medications/" + $script:state.medicationId) $script:state.userToken
    Check 'C07 删除用药记录成功' ($medDelete.Status -eq 200) ("status=" + $medDelete.Status)

    $reactionAfter = Req GET '/api/profiles/7/reactions?page=1&size=50' $script:state.userToken
    $kept = $reactionAfter.Json.data.items | Where-Object { $_.reactionId -eq $script:state.reactionId }
    Check 'C08 删除用药后反应日志保留且关联置空' ($reactionAfter.Status -eq 200 -and $kept -and -not $kept.medicationId) ("status=" + $reactionAfter.Status)

    # ---------- 4. 越权与家属绑定 ----------
    $script:state.tempUsername = 'stverify_' + (Get-Date -Format 'yyyyMMddHHmmss')
    $register = Req POST '/api/auth/register' $null @{ username = $script:state.tempUsername; password = '12345678' }
    Check 'D01 注册临时验证账号成功' ($register.Status -eq 200) ("status=" + $register.Status)

    $tempLogin = Req POST '/api/auth/login' $null @{ username = $script:state.tempUsername; password = '12345678' }
    $script:state.tempToken = $tempLogin.Json.data.token
    Check 'D02 临时账号登录成功' ($tempLogin.Status -eq 200 -and $script:state.tempToken) ("status=" + $tempLogin.Status)

    $crossProfile = Req GET '/api/profiles/7' $script:state.tempToken
    Check 'D03 未授权账号读取他人档案被拒绝' ($crossProfile.Status -in 403, 404) ("status=" + $crossProfile.Status)

    $crossScreening = Req GET ("/api/screenings/" + $script:state.screeningId) $script:state.tempToken
    Check 'D04 未授权账号读取他人筛查被拒绝' ($crossScreening.Status -in 403, 404) ("status=" + $crossScreening.Status)

    $crossAdvice = Req POST ("/api/screenings/" + $script:state.screeningId + '/advice') $script:state.tempToken
    Check 'D05 未授权账号生成他人 AI 建议被拒绝' ($crossAdvice.Status -in 403, 404) ("status=" + $crossAdvice.Status)

    $tempAdmin = Req GET '/api/admin/users' $script:state.tempToken
    Check 'D06 临时账号访问管理端返回 403' ($tempAdmin.Status -eq 403) ("status=" + $tempAdmin.Status)

    $invite = Req POST '/api/family/invite?profileId=7' $script:state.userToken @{ permissionCode = 'VIEW'; note = '系统测试邀请'; expireHours = 1 }
    $inviteCode = $invite.Json.data.inviteCode
    Check 'D07 档案所有者生成邀请码' ($invite.Status -eq 200 -and $inviteCode) ("status=" + $invite.Status)

    $accept = Req POST '/api/family/accept' $script:state.tempToken @{ inviteCode = $inviteCode }
    $script:state.accessId = $accept.Json.data.accessId
    Check 'D08 家属接受邀请成功' ($accept.Status -eq 200 -and $script:state.accessId) ("status=" + $accept.Status)

    $members = Req GET '/api/family/members?profileId=7' $script:state.userToken
    Check 'D09 所有者成员列表包含新成员' ($members.Status -eq 200 -and ($members.Json.data | Where-Object { $_.accessId -eq $script:state.accessId })) ("status=" + $members.Status)

    $tempProfiles = Req GET '/api/profiles' $script:state.tempToken
    Check 'D10 被授权账号可见共享档案 7' ($tempProfiles.Status -eq 200 -and ($tempProfiles.Json.data | Where-Object { $_.profileId -eq 7 })) ("status=" + $tempProfiles.Status)

    $upgrade = Req PUT ("/api/family/members/" + $script:state.accessId + '/permission?profileId=7') $script:state.userToken @{ permissionCode = 'EDIT' }
    Check 'D11 所有者可将权限升级为 EDIT' ($upgrade.Status -eq 200 -and $upgrade.Json.data.permissionCode -eq 'EDIT') ("status=" + $upgrade.Status)

    $badInvite = Req POST '/api/family/accept' $script:state.tempToken @{ inviteCode = 'invalid.invite.code' }
    Check 'D12 无效邀请码返回 400' ($badInvite.Status -eq 400) ("status=" + $badInvite.Status)

    $exit = Req DELETE ("/api/family/members/" + $script:state.accessId) $script:state.tempToken
    Check 'D13 家属主动退出共享成功' ($exit.Status -eq 200) ("status=" + $exit.Status)

    # ---------- 5. 管理端 ----------
    $stats = Req GET '/api/admin/stats' $script:state.adminToken
    Check 'E01 概览统计可读且成分/过敏原/待审核规则计数一致' ($stats.Status -eq 200 -and $stats.Json.data.ingredientCount -eq 203 -and $stats.Json.data.allergenCount -eq 122 -and $stats.Json.data.pendingRuleCount -eq 67) ("status=" + $stats.Status + " ing=" + $stats.Json.data.ingredientCount + " allergen=" + $stats.Json.data.allergenCount + " pending=" + $stats.Json.data.pendingRuleCount)

    $ingList = Req GET '/api/admin/ingredients?page=1&size=20' $script:state.adminToken
    Check 'E02 成分分页总数 203' ($ingList.Status -eq 200 -and $ingList.Json.data.total -eq 203) ("status=" + $ingList.Status + " total=" + $ingList.Json.data.total)

    $allergenList = Req GET '/api/admin/allergens?page=1&size=20' $script:state.adminToken
    Check 'E03 过敏原分页总数 122' ($allergenList.Status -eq 200 -and $allergenList.Json.data.total -eq 122) ("status=" + $allergenList.Status + " total=" + $allergenList.Json.data.total)

    $pendingRules = Req GET '/api/admin/rules?reviewStatus=PENDING&page=1&size=20' $script:state.adminToken
    Check 'E04 待审核规则总数 67' ($pendingRules.Status -eq 200 -and $pendingRules.Json.data.total -eq 67) ("status=" + $pendingRules.Status + " total=" + $pendingRules.Json.data.total)

    $adminDrugs = Req GET '/api/admin/drugs?page=1&size=20' $script:state.adminToken
    Check 'E05 管理端药品分页可读' ($adminDrugs.Status -eq 200 -and $adminDrugs.Json.data.total -gt 0) ("status=" + $adminDrugs.Status)

    $adminUsers = Req GET '/api/admin/users?page=1&size=20' $script:state.adminToken
    Check 'E06 管理端用户分页可读' ($adminUsers.Status -eq 200 -and $adminUsers.Json.data.total -gt 0) ("status=" + $adminUsers.Status)

    $adminMeds = Req GET '/api/admin/medications?page=1&size=10' $script:state.adminToken
    Check 'E07 管理端跨档案用药记录可读' ($adminMeds.Status -eq 200) ("status=" + $adminMeds.Status)

    $adminMedFilter = Req GET '/api/admin/medications?fromDate=2026-01-01&toDate=2026-12-31&drugName=%E9%98%BF%E8%8E%AB&reactionType=HIGH&page=1&size=10' $script:state.adminToken
    Check 'E08 管理端用药记录组合筛选可读' ($adminMedFilter.Status -eq 200) ("status=" + $adminMedFilter.Status)

    $badDate = Req GET '/api/admin/medications?fromDate=not-a-date' $script:state.adminToken
    Check 'E09 管理端非法日期返回 400' ($badDate.Status -eq 400) ("status=" + $badDate.Status)

    # ---------- 6. 边界与异常 ----------
    $missingDrug = Req GET '/api/drugs/999999' $script:state.userToken
    Check 'F01 不存在药品返回 404' ($missingDrug.Status -eq 404) ("status=" + $missingDrug.Status)

    $badScreening = Req POST '/api/screenings' $script:state.userToken @{ profileId = 7; drugId = 999999 }
    Check 'F02 不存在药品发起筛查返回 404' ($badScreening.Status -eq 404) ("status=" + $badScreening.Status)

    $missingProfileId = Req POST '/api/screenings' $script:state.userToken @{ drugId = 1 }
    Check 'F03 筛查缺少 profileId 返回 400' ($missingProfileId.Status -eq 400) ("status=" + $missingProfileId.Status)

    $missingDrugName = Req POST '/api/profiles/7/medications' $script:state.userToken @{ drugName = '' }
    Check 'F04 用药缺少药名返回 400' ($missingDrugName.Status -eq 400) ("status=" + $missingDrugName.Status)

    $missingProfile = Req GET '/api/profiles/999999' $script:state.userToken
    Check 'F05 不存在档案返回 404' ($missingProfile.Status -eq 404) ("status=" + $missingProfile.Status)

    $injection = Req GET ('/api/drugs?keyword=' + [uri]::EscapeDataString("' OR '1'='1") + '&page=1&size=10') $script:state.userToken
    Check 'F06 关键词注入串不报错且不越权返回' ($injection.Status -eq 200 -and $injection.Json.data.total -eq 0) ("status=" + $injection.Status + " total=" + $injection.Json.data.total)
}
finally {
    Cleanup
    Write-Host ''
    Write-Host ("=== 结果：PASS=" + $script:pass + " FAIL=" + $script:fail + " ===") -ForegroundColor Cyan
    if ($script:fail -gt 0) { exit 1 } else { exit 0 }
}
