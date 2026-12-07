$ErrorActionPreference = 'Stop'

$repo    = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$backend = Join-Path $repo 'backend'
$jar     = Join-Path $backend 'target\graduate-management-backend-0.1.0-SNAPSHOT.jar'
$mysql   = 'D:\MySQL\MySQL Server 8.0\bin\mysql.exe'
$sqlPath = Join-Path $repo 'test-data\statistics-samples\create-statistics-samples.sql'
$logDir  = Join-Path $PSScriptRoot 'logs'
$db      = 'graduate_management_acceptance'
$port    = 8081
$Base    = "http://127.0.0.1:$port"

New-Item -ItemType Directory -Force -Path $logDir | Out-Null

# ---------------------------------------------------------------- 数据库账号
$cfg    = Get-Content (Join-Path $backend 'src\main\resources\application-local.yml') -Raw
$dbUser = ([regex]::Match($cfg, 'username:\s*(\S+)').Groups[1].Value).Trim('"', "'")
$dbPass = ([regex]::Match($cfg, 'password:\s*(\S+)').Groups[1].Value).Trim('"', "'")
$env:MYSQL_PWD = $dbPass

$script:results = @()
function Check([string]$name, [bool]$ok, [string]$detail) {
    $script:results += [pscustomobject]@{ '检查项' = $name; '结果' = $(if ($ok) { 'PASS' } else { 'FAIL' }); '实际值' = $detail }
}

# 杀掉之前残留的验收后端进程，避免端口被旧进程占住、健康检查打到旧实例上。
function Stop-Backend {
    Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -like '*graduate-management-backend-0.1.0-SNAPSHOT.jar*' } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    for ($i = 0; $i -lt 20; $i++) {
        $left = @(Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
            Where-Object { $_.CommandLine -like '*graduate-management-backend-0.1.0-SNAPSHOT.jar*' })
        if ($left.Count -eq 0) { return }
        Start-Sleep -Milliseconds 500
    }
}

# ---------------------------------------------------------------- HTTP 辅助
function New-CsrfSession {
    $s = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    Invoke-RestMethod -Uri "$Base/api/auth/csrf" -WebSession $s | Out-Null
    $cookie = $s.Cookies.GetCookies([Uri]$Base) | Where-Object { $_.Name -eq 'XSRF-TOKEN' }
    return @{ Session = $s; Token = $cookie.Value }
}

function Invoke-Login([string]$loginNo, [string]$password) {
    $ctx  = New-CsrfSession
    $body = @{ loginNo = $loginNo; password = $password } | ConvertTo-Json
    Invoke-RestMethod -Uri "$Base/api/auth/login" -Method Post -WebSession $ctx.Session `
        -Headers @{ 'X-XSRF-TOKEN' = $ctx.Token } -ContentType 'application/json' -Body $body | Out-Null
    return $ctx.Session
}

function Get-Api($session, [string]$path) {
    return Invoke-RestMethod -Uri "$Base$path" -WebSession $session
}

function Get-Status($session, [string]$path) {
    try {
        if ($session) { Invoke-WebRequest -Uri "$Base$path" -WebSession $session -UseBasicParsing | Out-Null }
        else { Invoke-WebRequest -Uri "$Base$path" -UseBasicParsing | Out-Null }
        return 200
    } catch {
        return [int]$_.Exception.Response.StatusCode
    }
}

function Get-CsrfToken($session) {
    Invoke-RestMethod -Uri "$Base/api/auth/csrf" -WebSession $session | Out-Null
    $cookie = $session.Cookies.GetCookies([Uri]$Base) | Where-Object { $_.Name -eq 'XSRF-TOKEN' }
    return $cookie.Value
}

function Invoke-PostJson($session, [string]$path, $payload) {
    $token = Get-CsrfToken $session
    return Invoke-RestMethod -Uri "$Base$path" -Method Post -WebSession $session `
        -Headers @{ 'X-XSRF-TOKEN' = $token } -ContentType 'application/json' `
        -Body ($payload | ConvertTo-Json)
}

function Get-Summary($data) {
    return "$($data.summary.employed)/$($data.summary.furtherStudy)/$($data.summary.unemployed)/$($data.summary.unconfirmed) (total $($data.summary.total))"
}

function Get-CountSum($data) {
    $sum = 0
    foreach ($g in @($data.groups)) { $sum += [int]$g.counts.total }
    return $sum
}

# ---------------------------------------------------------------- 1. 干净库
Stop-Backend
& $mysql -u $dbUser -e "DROP DATABASE IF EXISTS $db; CREATE DATABASE $db CHARACTER SET utf8mb4;" 2>&1 | Out-Null

# ---------------------------------------------------------------- 2. 启动后端
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SPRING_DATASOURCE_URL  = "jdbc:mysql://127.0.0.1:3306/${db}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai"
$env:SERVER_PORT            = "$port"

$proc = Start-Process -FilePath 'java' -ArgumentList @('-jar', "`"$jar`"") -PassThru -WindowStyle Hidden `
    -RedirectStandardOutput (Join-Path $logDir 'backend.out.log') `
    -RedirectStandardError  (Join-Path $logDir 'backend.err.log')

$ready = $false
for ($i = 0; $i -lt 150; $i++) {
    Start-Sleep -Milliseconds 1000
    if ($proc.HasExited) { break }
    try {
        $h = Invoke-WebRequest -Uri "$Base/api/health" -UseBasicParsing -TimeoutSec 2
        if ($h.StatusCode -eq 200) { $ready = $true; break }
    } catch { }
}
if (-not $ready) {
    Write-Host '后端启动失败，错误日志尾部：'
    Get-Content (Join-Path $logDir 'backend.err.log') -Tail 40
    if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force }
    throw 'backend failed to start'
}
$schemaReady = $false
for ($i = 0; $i -lt 60; $i++) {
    $tables = (& $mysql -u $dbUser -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$db' AND table_name='sys_user';" 2>$null | Out-String).Trim()
    if ($tables -eq '1') { $schemaReady = $true; break }
    Start-Sleep -Milliseconds 500
}
if (-not $schemaReady) {
    Write-Host 'Flyway 建表失败，错误日志尾部：'
    Get-Content (Join-Path $logDir 'backend.out.log') -Tail 40
    Stop-Backend
    throw 'schema not ready'
}
Check '后端在干净库上启动（Flyway 建表）' $true "port $port, db $db"

try {
    # ------------------------------------------------------------ 3. 样本 + 管理员
    $sampleOutput = Get-Content $sqlPath -Raw -Encoding UTF8 | & $mysql -u $dbUser --default-character-set=utf8mb4 $db 2>&1
    $sampleCount = (& $mysql -u $dbUser -N -e "SELECT COUNT(*) FROM SYS_USER WHERE login_no LIKE '2099%';" $db | Out-String).Trim()
    if ($sampleCount -ne '14') {
        Write-Host ($sampleOutput | Out-String)
        throw "样本数据导入失败：应有 14 个样本账号，实际 $sampleCount"
    }

    $adminHash = '$2a$10$OLyXKED.GpzF3S1QNV0d2.MAF2UXlr3zHcGL8aE81oGWr3qtDTqd.'
    & $mysql -u $dbUser -e "INSERT INTO SYS_USER (login_no, password_hash, role, college_id, enabled) VALUES ('accept-admin', '$adminHash', 'SUPER_ADMIN', NULL, TRUE);" $db 2>&1 | Out-Null

    # ------------------------------------------------------------ 4. 登录
    $student = Invoke-Login '2099000000001' 'Samples@2026'
    Check '学生 T-001 登录' ($null -ne $student) 'ok'

    $futureStudent = Invoke-Login '2099000000013' 'Samples@2026'
    Check '未毕业学生 T-013 登录' ($null -ne $futureStudent) 'ok'

    $admin = Invoke-Login 'accept-admin' 'Samples@2026'
    Check '管理员 accept-admin 登录' ($null -ne $admin) 'ok'

    # ------------------------------------------------------------ 5. 校友圈：筛选选项
    $filters = (Get-Api $student '/api/alumni-circle/filters').data
    $collegeNames = @($filters.colleges | ForEach-Object { $_.collegeName })
    $majorNames   = @($filters.majors | ForEach-Object { $_.majorName })
    $years        = @($filters.graduationYears)
    Check '校友圈筛选选项：学院' `
        (($collegeNames -contains '信息与软件工程') -and ($collegeNames -contains '经济管理学院')) `
        ($collegeNames -join ' / ')
    Check '校友圈筛选选项：专业' `
        (($majorNames -contains '软件工程') -and ($majorNames -contains '会计学')) `
        ($majorNames -join ' / ')
    Check '校友圈筛选选项：年份只含已毕业年份 2026/2025' `
        (($years -contains 2026) -and ($years -contains 2025) -and ($years -notcontains 2027)) `
        ($years -join ',')

    # ------------------------------------------------------------ 6. 校友圈：5 人组展示（D-05）
    $info = 'collegeId=1&majorId=1'
    # 学院/专业 id 从 filters 里取，避免依赖自增值
    $iseId = ($filters.colleges | Where-Object { $_.collegeName -eq '信息与软件工程' }).collegeId
    $seId  = ($filters.majors   | Where-Object { $_.majorName   -eq '软件工程' }).majorId
    $accId = ($filters.majors   | Where-Object { $_.majorName   -eq '会计学' }).majorId
    $info  = "collegeId=$iseId&majorId=$seId"

    $employed = (Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&destinationType=EMPLOYED&pageSize=100").data
    $allEmployerVisible = (@($employed.items | Where-Object { [string]::IsNullOrEmpty($_.employerOrSchool) }).Count -eq 0)
    Check '校友圈 5 人组：人数' (@($employed.items).Count -eq 5 -and $employed.total -eq 5) `
        "items=$( @($employed.items).Count ), total=$($employed.total)"
    Check '校友圈 5 人组：单位全部展示（D-05）' $allEmployerVisible '全部有值'
    $firstAlumnus = $employed.items[0]
    $fieldCount = @($firstAlumnus.PSObject.Properties.Name).Count
    Check '校友圈返回固定 9 字段（D-02 需求变更：含姓名）' ($fieldCount -eq 9) "实际 $fieldCount 个字段"
    $hasAlumniName = (-not [string]::IsNullOrWhiteSpace($firstAlumnus.studentName)) -and
        ($firstAlumnus.studentName -ne $firstAlumnus.studentNo)
    Check '校友圈含姓名、不含学号（D-02 需求变更）' `
        ($hasAlumniName -and (-not $firstAlumnus.PSObject.Properties.Name.Contains('studentNo'))) `
        "studentName=$($firstAlumnus.studentName)，无 studentNo"

    # ------------------------------------------------------------ 7. 分页不影响阈值（D-06）
    $pageOk = $true
    $pageDetail = @()
    foreach ($p in 1..3) {
        $page = (Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&destinationType=EMPLOYED&pageSize=2&page=$p").data
        $pageDetail += "第${p}页=$(@($page.items).Count)条"
        if (@($page.items | Where-Object { [string]::IsNullOrEmpty($_.employerOrSchool) }).Count -gt 0) { $pageOk = $false }
    }
    Check '每页 2 条分页后单位仍展示（D-06）' $pageOk ($pageDetail -join '，')

    # ------------------------------------------------------------ 8. 校友圈：不足 5 人隐藏
    $study = (Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&destinationType=FURTHER_STUDY&pageSize=100").data
    $studyItem = @($study.items)[0]
    Check '1 人升学组：单位与升学专业照常展示（人数阈值已取消）' `
        ($studyItem.employerOrSchool -eq '示例大学' -and
         $studyItem.studyMajor -eq '软件工程' -and
         $studyItem.locationProvince -eq '江西省' -and $studyItem.locationCity -eq '南昌市') `
        "employer=$($studyItem.employerOrSchool), studyMajor=$($studyItem.studyMajor), 省市=$($studyItem.locationProvince)/$($studyItem.locationCity)"

    # ------------------------------------------------------------ 9. D-08 / D-09：提交 → 待审 → 通过
    # 用 T-002（当前就业）做变更申请，验完再改回就业，避免影响后面的 5 人组步骤。
    $t002 = Invoke-Login '2099000000002' 'Samples@2026'

    $submitted = Invoke-PostJson $t002 '/api/me/destination-submissions' @{
        destinationType  = 'FURTHER_STUDY'
        employerOrSchool = '示例研究生院'
        studyMajor       = '计算机技术'
        locationProvince = '江西省'
        locationCity     = '南昌市'
    }
    $submissionId = $submitted.data.id
    Check 'T-002 提交升学变更申请（PENDING）' `
        ($submitted.data.status -eq 'PENDING') "申请 id=$submissionId，状态 $($submitted.data.status)"

    # D-08：待审期间校友圈仍展示旧当前去向（就业），统计也不变。
    $pendingGroup = (Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&destinationType=EMPLOYED&pageSize=100").data
    $t002Pending = @($pendingGroup.items)[1]
    $statsPending = (Get-Api $admin '/api/admin/statistics/destinations').data
    Check 'D-08 待审期间校友圈仍显示旧当前去向' `
        ($pendingGroup.total -eq 5 -and $t002Pending.destinationType -eq 'EMPLOYED' -and
         $t002Pending.employerOrSchool -eq '示例软件股份有限公司') `
        "就业组 $($pendingGroup.total) 人，T-002 仍为 $($t002Pending.destinationType)/$($t002Pending.employerOrSchool)"
    Check 'D-08 待审期间统计仍是 7/1/1/3' ((Get-Summary $statsPending) -eq '7/1/1/3 (total 12)') `
        (Get-Summary $statsPending)

    # D-09：管理员审核通过后，校友圈与统计换成新去向（升学）。
    Invoke-PostJson $admin "/api/admin/destination-submissions/$submissionId/review" @{ decision = 'APPROVED' } | Out-Null

    $afterApprove = (Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&pageSize=100").data
    $t002Approved = @($afterApprove.items)[1]
    $statsApproved = (Get-Api $admin '/api/admin/statistics/destinations').data
    Check 'D-09 审核通过后校友圈显示新去向（升学）' `
        ($t002Approved.destinationType -eq 'FURTHER_STUDY') `
        "T-002 现为 $($t002Approved.destinationType)"
    Check 'D-09 审核通过后统计变为 6/2/1/3' ((Get-Summary $statsApproved) -eq '6/2/1/3 (total 12)') `
        (Get-Summary $statsApproved)
    Check 'D-09 通过后原 5 人就业组降为 4 人，单位照常展示' `
        ((Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&destinationType=EMPLOYED&pageSize=100").data.total -eq 4) `
        '就业组 4 人'

    # 恢复 T-002 为就业，保证后续步骤的 5 人组不被破坏。
    $restored = Invoke-PostJson $t002 '/api/me/destination-submissions' @{
        destinationType  = 'EMPLOYED'
        employerOrSchool = '示例软件股份有限公司'
        locationProvince = '江西省'
        locationCity     = '南昌市'
        employmentDate   = (Get-Date -Format 'yyyy-MM-dd')
    }
    Invoke-PostJson $admin "/api/admin/destination-submissions/$($restored.data.id)/review" @{ decision = 'APPROVED' } | Out-Null
    $statsRestored = (Get-Api $admin '/api/admin/statistics/destinations').data
    Check '恢复 T-002 为就业后统计回到 7/1/1/3' ((Get-Summary $statsRestored) -eq '7/1/1/3 (total 12)') `
        (Get-Summary $statsRestored)

    # ------------------------------------------------------------ 10. 校友圈：数据范围
    $allAlumni = (Get-Api $student '/api/alumni-circle?pageSize=100').data
    Check '校友圈全校 9 人：排除待确认/未毕业/已删档案' ($allAlumni.total -eq 9) "total=$($allAlumni.total)"

    $unconfirmedFilter = Get-Status $student '/api/alumni-circle?destinationType=UNCONFIRMED'
    Check '校友圈不接受 UNCONFIRMED（400）' ($unconfirmedFilter -eq 400) "HTTP $unconfirmedFilter"

    $futureAlumni = (Get-Api $futureStudent "/api/alumni-circle?$info&graduationYear=2026&pageSize=100").data
    Check '未毕业学生可浏览校友圈（15.10 第 10 步）' ($futureAlumni.total -eq 7) "T-013 看到 2026 届的 $($futureAlumni.total) 人"

    # ------------------------------------------------------------ 10. 分类统计
    $statsAll = (Get-Api $admin '/api/admin/statistics/destinations').data
    Check '统计全校：12 / 就业7 升学1 待业1 待确认3' `
        ($statsAll.totalStudents -eq 12 -and (Get-Summary $statsAll) -eq '7/1/1/3 (total 12)') `
        "$($statsAll.totalStudents) 人，$(Get-Summary $statsAll)"
    Check '统计全校：分组合计之和 = 总数（D-15）' ((Get-CountSum $statsAll) -eq $statsAll.totalStudents) `
        "分组之和 $(Get-CountSum $statsAll)"
    $group0 = @($statsAll.groups)[0]
    Check '统计分组年份取毕业日期、响应不含入学届（D-13）' `
        (($group0.graduationYear -in 2025, 2026) -and
         (-not $group0.PSObject.Properties.Name.Contains('admissionYear'))) `
        "graduationYear=$($group0.graduationYear)，无 admissionYear 字段"

    $statsInfo = (Get-Api $admin "/api/admin/statistics/destinations?$info&graduationYear=2026").data
    Check '统计信息/软件工程/2026：8 / 5/1/1/1' `
        ($statsInfo.totalStudents -eq 8 -and (Get-Summary $statsInfo) -eq '5/1/1/1 (total 8)') `
        "$($statsInfo.totalStudents) 人，$(Get-Summary $statsInfo)"

    $accId = ($filters.majors | Where-Object { $_.majorName -eq '会计学' }).majorId
    $semId = ($filters.colleges | Where-Object { $_.collegeName -eq '经济管理学院' }).collegeId
    $statsAcc = (Get-Api $admin "/api/admin/statistics/destinations?collegeId=$semId&majorId=$accId&graduationYear=2026").data
    Check '统计经管/会计/2026：3 / 1/0/0/2' `
        ($statsAcc.totalStudents -eq 3 -and (Get-Summary $statsAcc) -eq '1/0/0/2 (total 3)') `
        "$($statsAcc.totalStudents) 人，$(Get-Summary $statsAcc)"

    $statsPrev = (Get-Api $admin "/api/admin/statistics/destinations?$info&graduationYear=2025").data
    Check '统计信息/软件工程/2025（上一届）：1 / 1/0/0/0' `
        ($statsPrev.totalStudents -eq 1 -and (Get-Summary $statsPrev) -eq '1/0/0/0 (total 1)') `
        "$($statsPrev.totalStudents) 人，$(Get-Summary $statsPrev)"

    # ------------------------------------------------------------ 11. 综合查询（对照）
    $records = (Get-Api $admin '/api/admin/graduate-records?pageSize=100').data
    Check '综合查询全校 12 人（只含已毕业、不含已删档案）' ($records.total -eq 12) "total=$($records.total)"
    $hasFuture = @($records.items | Where-Object { $_.studentNo -eq '2099000000013' }).Count -eq 0
    Check '综合查询不含尚未毕业的 T-013' $hasFuture '未找到 T-013'
    $unconfirmedCount = (Get-Api $admin '/api/admin/graduate-records?destinationType=UNCONFIRMED&pageSize=100').data.total
    Check '综合查询待确认 3 人（未毕业不计入）' ($unconfirmedCount -eq 3) "total=$unconfirmedCount"

    # ------------------------------------------------------------ 12. 权限
    $adminAlumni = Get-Status $admin '/api/alumni-circle'
    Check '管理员访问校友圈 403（D-16）' ($adminAlumni -eq 403) "HTTP $adminAlumni"
    $studentStats = Get-Status $student '/api/admin/statistics/destinations'
    Check '学生访问统计 403（D-16）' ($studentStats -eq 403) "HTTP $studentStats"
    $studentRecords = Get-Status $student '/api/admin/graduate-records'
    Check '学生访问综合查询 403（D-16）' ($studentRecords -eq 403) "HTTP $studentRecords"
    $anonAlumni = Get-Status $null '/api/alumni-circle'
    Check '未登录访问校友圈 401' ($anonAlumni -eq 401) "HTTP $anonAlumni"
    $anonStats = Get-Status $null '/api/admin/statistics/destinations'
    Check '未登录访问统计 401' ($anonStats -eq 401) "HTTP $anonStats"

    # ------------------------------------------------------------ 13. 联动：删 T-005 当前去向
    & $mysql -u $dbUser -e "UPDATE CURRENT_DESTINATION SET deleted_at = NOW() WHERE student_profile_id = (SELECT id FROM STUDENT_PROFILE WHERE student_no = '2099000000005');" $db 2>&1 | Out-Null

    $statsAfterDest = (Get-Api $admin '/api/admin/statistics/destinations').data
    Check '删 T-005 去向 → 统计 12 / 6/1/1/4' `
        ($statsAfterDest.totalStudents -eq 12 -and (Get-Summary $statsAfterDest) -eq '6/1/1/4 (total 12)') `
        "$($statsAfterDest.totalStudents) 人，$(Get-Summary $statsAfterDest)"

    $groupAfterDest = (Get-Api $student "/api/alumni-circle?$info&graduationYear=2026&destinationType=EMPLOYED&pageSize=100").data
    $allVisible = (@($groupAfterDest.items | Where-Object { [string]::IsNullOrEmpty($_.employerOrSchool) }).Count -eq 0)
    Check '删 T-005 去向 → 同组降为 4 人，单位照常展示（阈值已取消）' `
        (@($groupAfterDest.items).Count -eq 4 -and $allVisible) `
        "items=$(@($groupAfterDest.items).Count)，全部展示=$allVisible"
    $provinceKept = (@($groupAfterDest.items | Where-Object { $_.locationProvince -eq '江西省' }).Count -eq 4)
    Check '单位照常返回时省市一并返回' $provinceKept '四条均为 江西省/南昌市'

    # ------------------------------------------------------------ 14. 联动：删 T-004 档案
    & $mysql -u $dbUser -e "UPDATE STUDENT_PROFILE SET deleted_at = NOW() WHERE student_no = '2099000000004';" $db 2>&1 | Out-Null

    $statsAfterProfile = (Get-Api $admin '/api/admin/statistics/destinations').data
    Check '删 T-004 档案 → 统计 11 / 5/1/1/4' `
        ($statsAfterProfile.totalStudents -eq 11 -and (Get-Summary $statsAfterProfile) -eq '5/1/1/4 (total 11)') `
        "$($statsAfterProfile.totalStudents) 人，$(Get-Summary $statsAfterProfile)"
    Check '删档案后分组合计仍等于总数（D-15）' ((Get-CountSum $statsAfterProfile) -eq $statsAfterProfile.totalStudents) `
        "分组之和 $(Get-CountSum $statsAfterProfile)"

    $recordsAfter = (Get-Api $admin '/api/admin/graduate-records?pageSize=100').data
    Check '删 T-004 后综合查询降为 11 人' ($recordsAfter.total -eq 11) "total=$($recordsAfter.total)"
    $alumniAfter = (Get-Api $student '/api/alumni-circle?pageSize=100').data
    Check '删 T-004 后校友圈降为 7 人（9-1-1）' ($alumniAfter.total -eq 7) "total=$($alumniAfter.total)"
}
finally {
    Stop-Backend
}

$results | Format-Table -AutoSize | Out-String -Width 200
$failed = @($results | Where-Object { $_.'结果' -eq 'FAIL' })
Write-Host ("总计 {0} 项，PASS {1}，FAIL {2}" -f $results.Count, ($results.Count - $failed.Count), $failed.Count)
if ($failed.Count -gt 0) { $failed | Format-Table -AutoSize | Out-String -Width 200 | Write-Host }
