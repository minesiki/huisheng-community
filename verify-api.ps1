# =============================================================================
#  回声社区 · 后端接口端到端验证脚本
#
#  用途：在应用启动后运行，真实调用接口验证主要业务流程与关键业务规则。
#  前置：MySQL 与 Redis 已启动；后端已启动（端口自动从 application.yml 读取）。
#
#  运行（推荐这样绕开 PowerShell 执行策略）：
#    & ([scriptblock]::Create((Get-Content .\verify-api.ps1 -Raw -Encoding UTF8)))
#
#  说明：脚本会真实写入数据库（注册用户、建吧、发帖等），
#        反复运行会因"用户名已存在"等唯一约束失败——需要干净环境时先重跑 01-schema.sql。
# =============================================================================

[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

# ---------------------------------------------------------------------------
# 端口从 application.yml 自动读取，避免脚本里的地址与配置漂移。
# 优先级：环境变量 SERVER_PORT > application.yml 的 ${SERVER_PORT:默认值} > 兜底 8081
# ---------------------------------------------------------------------------
$port = 8081
$yml = Join-Path (Get-Location) 'src\main\resources\application.yml'
if (Test-Path -LiteralPath $yml) {
    $cfg = Get-Content -LiteralPath $yml -Raw -Encoding UTF8
    if ($cfg -match 'SERVER_PORT:(\d+)') { $port = [int]$Matches[1] }
}
if ($env:SERVER_PORT) { $port = [int]$env:SERVER_PORT }
$BASE = "http://127.0.0.1:$port"
Write-Output "后端地址（自动识别）：$BASE"
$TMP  = Join-Path $PWD '.verify-tmp'
New-Item -ItemType Directory -Force -Path $TMP | Out-Null

$script:pass = 0
$script:fail = 0

function Check($name, $condition, $detail) {
    if ($condition) {
        $script:pass++
        Write-Output ("  [PASS] {0}" -f $name)
    } else {
        $script:fail++
        Write-Output ("  [FAIL] {0}  -> {1}" -f $name, $detail)
    }
}

function Call($method, $path, $bodyObj, $token) {
    $out = Join-Path $TMP 'resp.json'
    $a = @('-s', '-o', $out, '-w', '%{http_code}', '-X', $method, '--max-time', '20')
    if ($token) { $a += @('-H', "Authorization: Bearer $token") }
    if ($null -ne $bodyObj) {
        $bf = Join-Path $TMP 'body.json'
        [IO.File]::WriteAllText($bf, ($bodyObj | ConvertTo-Json -Compress -Depth 6),
            [Text.UTF8Encoding]::new($false))
        $a += @('-H', 'Content-Type: application/json; charset=utf-8', '--data-binary', "@$bf")
    }
    $code = & curl.exe @a "$BASE$path" 2>&1
    $text = if (Test-Path $out) { [IO.File]::ReadAllText($out, [Text.UTF8Encoding]::new($false)) } else { '' }
    $json = $null
    try { $json = $text | ConvertFrom-Json } catch { }
    return [pscustomobject]@{ Http = [int]($code -join ''); Text = $text; J = $json }
}

function Section($title) { Write-Output ""; Write-Output ("=== " + $title + " ===") }

# ---------------------------------------------------------------- 0. 健康检查
Section "0. 服务健康检查"
$r = Call 'GET' '/api/v1/boards?page=1&size=2' $null $null
Check "GET /boards 返回 200 且 code=0" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
Check "分页结构含 total/pages/current/size/records" `
    ($null -ne $r.J.data.total -and $null -ne $r.J.data.pages -and $null -ne $r.J.data.records) $r.Text
Check "ID 以字符串返回" ($r.J.data.records[0].id -is [string]) "id 类型: $($r.J.data.records[0].id.GetType().Name)"

# ------------------------------------------------------- 1. 注册 / 登录 / 鉴权
Section "1. 注册、登录与鉴权（UC07 / UC08 / UC09）"
$u1 = "zhangsan$(Get-Random -Maximum 99999)"
$u2 = "lisi$(Get-Random -Maximum 99999)"

$r = Call 'POST' '/api/v1/auth/register' @{ username=$u1; password='123456'; confirmPassword='123456'; nickname='张三' } $null
Check "注册用户1成功（UC07）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

$r = Call 'POST' '/api/v1/auth/register' @{ username=$u1; password='123456'; confirmPassword='123456'; nickname='张三' } $null
Check "重复用户名被拒 409/10300" ($r.Http -eq 409 -and $r.J.code -eq 10300) $r.Text

$r = Call 'POST' '/api/v1/auth/register' @{ username="x$(Get-Random -Maximum 9999)"; password='123456'; confirmPassword='999999'; nickname='测试' } $null
Check "两次密码不一致被拒 400" ($r.Http -eq 400) $r.Text

$r = Call 'POST' '/api/v1/auth/register' @{ username=$u2; password='123456'; confirmPassword='123456'; nickname='李四' } $null
Check "注册用户2成功（UC07）" ($r.Http -eq 200) $r.Text

$r1 = Call 'POST' '/api/v1/auth/login' @{ username=$u1; password='123456' } $null
$tok1 = $r1.J.data.token
Check "用户1登录成功并拿到 token（UC08）" ($r1.Http -eq 200 -and $tok1) $r1.Text
Check "LoginVO.role = user（不含 owner）" ($r1.J.data.role -eq 'user') $r1.Text

$r = Call 'POST' '/api/v1/auth/login' @{ username=$u1; password='wrong' } $null
Check "密码错误被拒 409/10302" ($r.Http -eq 409 -and $r.J.code -eq 10302) $r.Text

$r2 = Call 'POST' '/api/v1/auth/login' @{ username=$u2; password='123456' } $null
$tok2 = $r2.J.data.token
$uid2 = $r2.J.data.userId        # 第 17 节「人物关注」要用它作为被关注对象
Check "用户2登录成功" ($r2.Http -eq 200 -and $tok2) $r2.Text

$r = Call 'GET' '/api/v1/users/me' $null $tok1
Check "带 token 获取自己信息（UC09）" ($r.Http -eq 200 -and $r.J.data.username -eq $u1) $r.Text
$uid1 = $r.J.data.id

$r = Call 'GET' '/api/v1/users/me' $null $null
Check "无 token 访问返回 401/10100" ($r.Http -eq 401 -and $r.J.code -eq 10100) $r.Text

$r = Call 'GET' '/api/v1/users/me' $null 'invalid.token.value'
Check "非法 token 返回 401" ($r.Http -eq 401) $r.Text

# ------------------------------------------------- 2. 个人中心 / 签到（并发点）
Section "2. 个人中心与签到（UC10 / UC17）"
$r = Call 'PUT' '/api/v1/users/me' @{ nickname='张三改名'; signature='我的签名'; gender=1 } $tok1
Check "修改个人资料（UC10）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

$r = Call 'POST' '/api/v1/users/me/sign-in' $null $tok1
Check "首次签到成功（UC17）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
Check "签到返回获得经验" ($r.J.data.gainExperience -gt 0) $r.Text

$r = Call 'POST' '/api/v1/users/me/sign-in' $null $tok1
Check "重复签到被唯一键拦住 409/10304" ($r.Http -eq 409 -and $r.J.code -eq 10304) $r.Text

# ------------------------------------------------------ 3. 建吧申请（UC20/UC21）
Section "3. 建吧申请（UC20 / UC21）"
$boardName = "算法竞赛$(Get-Random -Maximum 9999)"
$r = Call 'POST' '/api/v1/board-applies' @{ boardName=$boardName; boardDesc='ACM 与刷题交流'; reason='校内缺少算法竞赛交流板块，希望创建该吧组织训练与题解分享。' } $tok1
Check "提交建吧申请（UC20）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
$applyId = $r.J.data

$r = Call 'POST' '/api/v1/board-applies' @{ boardName=$boardName; boardDesc='x'; reason='重复提交测试重复提交测试' } $tok1
Check "重复申请被拒 409/10306" ($r.Http -eq 409 -and $r.J.code -eq 10306) $r.Text

$r = Call 'GET' '/api/v1/board-applies/mine' $null $tok1
Check "查看我的申请（UC21）" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text
Check "申请状态为待审核 0" ($r.J.data.records[0].status -eq 0) $r.Text

# ------------------------------- 4. 提升管理员 + 验证"角色实时查库"（无需重登）
Section "4. 管理员权限：提升后无需重新登录即生效"
$mysql = 'F:\Environment\mysql-9.7.2-winx64\bin\mysql.exe'
& $mysql -u root --password=a1qazA2wsx -e "UPDATE tieba.tb_user SET role='admin' WHERE username='$u1';" 2>$null
Check "已通过 SQL 把用户1 提升为 admin" ($LASTEXITCODE -eq 0) "mysql exit=$LASTEXITCODE"

$r = Call 'GET' '/api/v1/admin/users?page=1&size=5' $null $tok1
Check "同一 token 立即获得管理员权限（拦截器实时查库）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

$r = Call 'GET' '/api/v1/admin/users?page=1&size=5' $null $tok2
Check "普通用户访问后台返回 403/10101" ($r.Http -eq 403 -and $r.J.code -eq 10101) $r.Text

# ------------------------------------------- 5. 审核通过建吧（跨 4 表事务 UC65）
Section "5. 审核通过建吧申请（UC64 / UC65）"
$r = Call 'GET' '/api/v1/admin/board-applies?status=0' $null $tok1
Check "查看待审核申请列表（UC64）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

$r = Call 'PUT' "/api/v1/admin/board-applies/$applyId/approve" $null $tok1
Check "审核通过（UC65）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
$newBoardId = $r.J.data.boardId
$ownerId    = $r.J.data.ownerId
Check "响应中 boardId 已生成" (-not [string]::IsNullOrEmpty($newBoardId)) $r.Text
Check "ownerId 恒等于申请人（谁申请谁当吧主）" ($ownerId -eq $uid1) "ownerId=$ownerId uid1=$uid1"

$r = Call 'PUT' "/api/v1/admin/board-applies/$applyId/approve" $null $tok1
Check "重复审核被拒 409/10308" ($r.Http -eq 409 -and $r.J.code -eq 10308) $r.Text

$r = Call 'GET' "/api/v1/boards/$newBoardId" $null $tok1
Check "新吧已创建且申请人成为吧主" ($r.J.data.name -eq $boardName -and $r.J.data.currentUserRole -eq 'owner') $r.Text
Check "吧详情返回 ownerName" (-not [string]::IsNullOrEmpty($r.J.data.ownerName)) $r.Text

$r = Call 'GET' "/api/v1/boards/$newBoardId" $null $tok2
Check "游客/他人视角 currentUserRole=null、followed=0" `
    ($null -eq $r.J.data.currentUserRole -and $r.J.data.followed -eq 0) $r.Text

# ------------------------------------------------------------- 6. 发帖与敏感词
Section "6. 发帖、敏感词过滤、频率限制（UC22 / UC03 / UC06）"
$r = Call 'POST' '/api/v1/posts' @{ boardId=$newBoardId; title='测试广告帖'; content='这里有广告内容，快来加微信' } $tok2
Check "命中敏感词被拒 409/10309" ($r.Http -eq 409 -and $r.J.code -eq 10309) $r.Text

$r = Call 'POST' '/api/v1/posts' @{ boardId=$newBoardId; title='第一帖：算法入门路线'; content='大家好，这是本吧第一帖，欢迎讨论算法学习路线。' } $tok2
Check "正常发帖成功（UC22）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
$postId = $r.J.data

$r = Call 'GET' "/api/v1/boards/$newBoardId/posts?sort=latest&page=1&size=10" $null $null
Check "帖子出现在列表中（UC03）" ($r.J.data.total -ge 1) $r.Text
Check "列表返回摘要 summary 而非全文" ($null -ne $r.J.data.records[0].summary) $r.Text
# ★ 回归：authorId 曾经恒为 null（PostMapper 漏选作者 id），导致前端 /user/null/profile 报"用户ID不合法"
Check "★ 列表里的 authorId 不为 null（前端靠它跳作者主页）" `
    (-not [string]::IsNullOrEmpty($r.J.data.records[0].authorId)) `
    "authorId=[$($r.J.data.records[0].authorId)] 字段=[$($r.J.data.records[0].PSObject.Properties.Name -join ',')]"
Check "authorId 与发帖人一致" ($r.J.data.records[0].authorId -eq $uid2) `
    "authorId=$($r.J.data.records[0].authorId) 发帖人=$uid2"

$r = Call 'GET' "/api/v1/posts/$postId" $null $null
Check "查看帖子详情（UC06）" ($r.Http -eq 200 -and $r.J.data.id -eq $postId) $r.Text
Check "游客 liked/disliked/collected 均为 0（不是 null）" `
    ($r.J.data.liked -eq 0 -and $r.J.data.disliked -eq 0 -and $r.J.data.collected -eq 0) $r.Text
Check "★ 详情里的 authorId 不为 null（PostDetailVO 继承 PostListVO）" `
    (-not [string]::IsNullOrEmpty($r.J.data.authorId)) "authorId=[$($r.J.data.authorId)]"

# ------------------------------------------------------------- 7. 回复与楼层号
Section "7. 回复、楼中楼、@提及（UC26 / UC27 / UC28）"
$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='一楼，支持一下！' } $tok1
Check "发表一级回复（UC26）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
$reply1 = $r.J.data.id
Check "一级回复楼层号为 1" ($r.J.data.floorNo -eq 1) $r.Text

$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='二楼，同问' } $tok1
Check "第二个一级回复楼层号为 2（行锁保证递增）" ($r.J.data.floorNo -eq 2) $r.Text

$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='楼中楼回复 @李四 你看看'; parentId=$reply1 } $tok1
Check "楼中楼回复（UC27）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
Check "楼中楼 parentId 指向一级回复" ($r.J.data.parentId -eq $reply1) $r.Text
Check "楼中楼 floorNo 为 null（不占楼层）" ($null -eq $r.J.data.floorNo) $r.Text
$childReply = $r.J.data.id

$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='传入二级回复ID应自动上溯'; parentId=$childReply } $tok1
Check "传二级回复ID自动上溯到一级父级" ($r.J.data.parentId -eq $reply1) $r.Text

$r = Call 'GET' "/api/v1/replies/$reply1/children" $null $null
Check "查看楼中楼列表" ($r.Http -eq 200 -and $r.J.data.Count -ge 2) $r.Text

# ---- 回复排序：floor（默认，按楼层）/ hot（按点赞数倒序）----
# 让 $tok2 给"二楼"点赞，这样 hot 与 floor 的顺序会不同，才能真正验证排序生效
$reply2 = (Call 'GET' "/api/v1/posts/$postId/replies?page=1&size=10" $null $null).J.data.records |
          Where-Object { $_.floorNo -eq 2 } | Select-Object -First 1
Check "取到二楼回复（用于排序对比）" ($null -ne $reply2) "floorNo=2 的回复不存在"
if ($reply2) {
    Call 'POST' "/api/v1/replies/$($reply2.id)/like" $null $tok2 | Out-Null

    $rf = Call 'GET' "/api/v1/posts/$postId/replies?sort=floor&page=1&size=10" $null $null
    Check "sort=floor 时第一条是 1 楼（默认顺序不变）" ($rf.J.data.records[0].floorNo -eq 1) `
        "第一条 floorNo=$($rf.J.data.records[0].floorNo)"

    $rh = Call 'GET' "/api/v1/posts/$postId/replies?sort=hot&page=1&size=3" $null $null
    Check "sort=hot 时第一条是点赞最多的那条（2 楼）" ($rh.J.data.records[0].floorNo -eq 2) `
        "第一条 floorNo=$($rh.J.data.records[0].floorNo) likeCount=$($rh.J.data.records[0].likeCount)"
    Check "sort=hot&size=3 只返回 3 条（帖子页默认展示）" ($rh.J.data.records.Count -le 3) `
        "返回 $($rh.J.data.records.Count) 条"
    $likes = @($rh.J.data.records | ForEach-Object { $_.likeCount })
    $sorted = @($likes | Sort-Object -Descending)
    Check "sort=hot 结果确实按 likeCount 倒序" ($likes -join ',' -eq $sorted -join ',') "likeCount=[$($likes -join ',')]"

    # 注意：未知值要用 ASCII —— 中文查询参数不编码会被 Tomcat 直接以 400 拒绝（不是业务错误）
    $rx = Call 'GET' "/api/v1/posts/$postId/replies?sort=whatever&page=1&size=10" $null $null
    Check "sort 传未知值不报错、回落到楼层序" `
        ($rx.Http -eq 200 -and $rx.J.data.records[0].floorNo -eq 1) "http=$($rx.Http) 首条 floorNo=$($rx.J.data.records[0].floorNo)"
}

# ------------------------------------------------------------- 8. 互动与幂等
Section "8. 互动：点赞/踩/收藏与幂等（UC30–UC35）"
$r = Call 'POST' "/api/v1/posts/$postId/like" $null $tok1
Check "点赞帖子（UC30）" ($r.Http -eq 200) $r.Text

$r = Call 'POST' "/api/v1/posts/$postId/like" $null $tok1
Check "重复点赞幂等返回成功（不报错）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

$r = Call 'GET' "/api/v1/posts/$postId" $null $tok1
Check "详情显示 liked=1" ($r.J.data.liked -eq 1) $r.Text

$r = Call 'POST' "/api/v1/posts/$postId/dislike" $null $tok2
Check "踩帖子与点赞互斥（UC32）" ($r.Http -eq 200) $r.Text

$r = Call 'POST' "/api/v1/posts/$postId/collect" $null $tok1
Check "收藏帖子（UC33）" ($r.Http -eq 200) $r.Text

$r = Call 'GET' '/api/v1/users/me/collections' $null $tok1
Check "我的收藏能看到（UC15）" ($r.J.data.total -ge 1) $r.Text

$r = Call 'POST' "/api/v1/replies/$reply1/like" $null $tok2
Check "点赞回复（UC35）" ($r.Http -eq 200) $r.Text

$r = Call 'DELETE' "/api/v1/posts/$postId/like" $null $tok1
Check "取消点赞（UC31）" ($r.Http -eq 200) $r.Text

$r = Call 'DELETE' "/api/v1/posts/$postId/like" $null $tok1
Check "重复取消点赞幂等" ($r.Http -eq 200) $r.Text

# ------------------------------------------------------- 9. 关注 / 取消关注
Section "9. 关注与取消关注（UC18 / UC19）"
$r = Call 'POST' "/api/v1/boards/$newBoardId/follow" $null $tok2
Check "关注吧（UC18）" ($r.Http -eq 200) $r.Text

$r = Call 'POST' "/api/v1/boards/$newBoardId/follow" $null $tok2
Check "重复关注幂等" ($r.Http -eq 200) $r.Text

$r = Call 'GET' "/api/v1/boards/$newBoardId" $null $tok2
Check "关注后 followed=1" ($r.J.data.followed -eq 1) $r.Text

$r = Call 'DELETE' "/api/v1/boards/$newBoardId/follow" $null $tok1
Check "吧主不能取消关注自己的吧" ($r.Http -eq 400) $r.Text

$r = Call 'DELETE' "/api/v1/boards/$newBoardId/follow" $null $tok2
Check "普通用户取消关注（UC19）" ($r.Http -eq 200) $r.Text

# --------------------------------------------------- 10. 通知与 @提及（WebSocket 数据源）
Section "10. 通知（UC36 / UC37 / UC38 / UC39）"
# 通知接收者规则：回复通知发给「帖子作者」，@提及 发给「被@的人」，自己操作自己不发。
# 第 7 节里是 user1 回复了 user2 的帖子，因此通知应落在 user2 身上。
$r = Call 'GET' '/api/v1/notifications/unread-count' $null $tok1
Check "用户1 查询未读数（UC37）" ($r.Http -eq 200) $r.Text
$unread1 = $r.J.data.count
Check "用户1 收到建吧审核通过的通知" ($unread1 -ge 1) "未读数=$unread1"

$r = Call 'GET' '/api/v1/notifications?page=1&size=5' $null $tok1
Check "系统通知的 senderId/senderName 为 null" `
    ($null -eq $r.J.data.records[0].senderId -and $null -eq $r.J.data.records[0].senderName) $r.Text
Check "系统通知 type=7（建吧申请结果）" ($r.J.data.records[0].type -eq 7) $r.Text

$r = Call 'GET' '/api/v1/notifications/unread-count' $null $tok2
$unread2 = $r.J.data.count
Check "用户2（帖子作者）收到被回复与被@通知" ($unread2 -ge 2) "未读数=$unread2"

$r = Call 'GET' '/api/v1/notifications?page=1&size=10' $null $tok2
Check "通知列表（UC36）" ($r.Http -eq 200 -and $r.J.data.total -ge 2) $r.Text
Check "非系统通知的 senderName 不为 null" ($null -ne $r.J.data.records[0].senderName) $r.Text
$firstNotif = $r.J.data.records[0]

$r = Call 'PUT' "/api/v1/notifications/$($firstNotif.id)/read" $null $tok2
Check "标记单条已读（UC38）" ($r.Http -eq 200) $r.Text

$r = Call 'GET' '/api/v1/notifications/unread-count' $null $tok2
Check "已读后未读数减 1" ($r.J.data.count -eq ($unread2 - 1)) $r.Text

$r = Call 'PUT' '/api/v1/notifications/read-all' $null $tok2
Check "全部标记已读（UC39）" ($r.Http -eq 200) $r.Text

# ------------------------------------------------- 11. 吧主操作 + 越权校验
Section "11. 吧主权限与越权防护（UC41 / UC43 / UC45）"
# ★ 请求体格式按 docs/03 §2.3 的规定，也与前端 api.moderate() 实际发送的一致
$r = Call 'PUT' "/api/v1/posts/$postId/essence" @{ essence=$true } $tok1
Check "吧主加精（UC41，文档格式 {essence:true}）" ($r.Http -eq 200) $r.Text

$r = Call 'PUT' "/api/v1/posts/$postId/top" @{ top=$true } $tok1
Check "吧主置顶（UC43，文档格式 {top:true}）" ($r.Http -eq 200) $r.Text

# 向后兼容：早期实现用的通用写法 {value:...} 必须仍然可用，否则会破坏已有调用方
$r = Call 'PUT' "/api/v1/posts/$postId/essence" @{ value=$true } $tok1
Check "兼容旧版写法 {value:true} 仍然可用" ($r.Http -eq 200) $r.Text

# 三个字段都不传要报参数错误，而不是悄悄当成 false 去"取消加精"
$r = Call 'PUT' "/api/v1/posts/$postId/essence" @{} $tok1
Check "开关字段全缺时返回 400 而不是静默取消" ($r.Http -eq 400) "http=$($r.Http) $($r.Text)"

$r = Call 'PUT' "/api/v1/posts/$postId/essence" @{ essence=$true } $tok2
Check "非吧主加精被拒 403/10103" ($r.Http -eq 403 -and $r.J.code -eq 10103) $r.Text

# 为 UC45 单独建一个"待删除"的帖子，避免删掉 $postId 影响后续第 12/13 节
$r = Call 'POST' '/api/v1/posts' @{ boardId=$newBoardId; title='待吧主删除的帖子'; content='这篇帖子专门用于验证 UC45 与跨吧越权防护。' } $tok2
$postToDelete = $r.J.data
Check "准备一篇待删除的帖子" (-not [string]::IsNullOrEmpty($postToDelete)) $r.Text

# 建第二个吧，用它的吧主身份去操作第一个吧的帖子（跨吧越权测试）
$b2 = "跨吧测试$(Get-Random -Maximum 9999)"
$r = Call 'POST' '/api/v1/board-applies' @{ boardName=$b2; boardDesc='x'; reason='用于验证跨吧越权防护的测试吧申请' } $tok2
$apply2 = $r.J.data
$r = Call 'PUT' "/api/v1/admin/board-applies/$apply2/approve" $null $tok1
$board2 = $r.J.data.boardId
$r = Call 'DELETE' "/api/v1/boards/$board2/posts/$postToDelete" $null $tok2
Check "B吧吧主删除A吧帖子被拒（跨吧越权防护）" ($r.Http -eq 403) $r.Text

$r = Call 'DELETE' "/api/v1/boards/$newBoardId/posts/$postToDelete" $null $tok1
Check "本吧吧主删除本吧帖子（UC45）" ($r.Http -eq 200) $r.Text

# ------------------------------------------------------------- 12. 举报流程
Section "12. 举报与处理（UC40 / UC48 / UC74 / UC75）"
$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='这是待举报的违规内容' } $tok2
$replyToReport = $r.J.data.id

$r = Call 'POST' '/api/v1/reports' @{ targetType=2; targetId=$replyToReport; reason='测试举报：内容违规' } $tok1
Check "提交举报（UC40）" ($r.Http -eq 200) $r.Text

$r = Call 'POST' '/api/v1/reports' @{ targetType=2; targetId=$replyToReport; reason='重复举报' } $tok1
Check "重复举报同一内容被拒" ($r.Http -eq 400) $r.Text

$r = Call 'GET' "/api/v1/boards/$newBoardId/reports?status=0" $null $tok1
Check "吧主查看本吧举报（UC48）" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text
$reportId = $r.J.data.records[0].id

$r = Call 'PUT' "/api/v1/boards/$newBoardId/reports/$reportId/handle" @{ accept=$true; remark='确认违规，已删除' } $tok1
Check "吧主处理举报-成立（UC48）" ($r.Http -eq 200) $r.Text

$r = Call 'PUT' "/api/v1/boards/$newBoardId/reports/$reportId/handle" @{ accept=$true } $tok1
Check "重复处理同一举报被拒 409/10313" ($r.Http -eq 409 -and $r.J.code -eq 10313) $r.Text

$r = Call 'GET' "/api/v1/replies/$replyToReport/children" $null $null
Check "举报成立后被举报内容已不可见" ($r.Http -ne 200 -or $r.J.code -ne 0 -or $r.J.data.Count -eq 0) $r.Text

# ------------------------------------------------------- 13. 搜索与个人列表
Section "13. 搜索与我的内容（UC05 / UC13 / UC14 / UC16）"
# 注意：中文查询参数必须 URL 编码，否则 Tomcat 会直接以 400 拒绝请求（不是业务错误）
$kw = [uri]::EscapeDataString('算法')
$r = Call 'GET' "/api/v1/search/posts?keyword=$kw" $null $null
Check "搜索帖子（UC05）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
Check "搜索空列表返回 [] 而不是 null" ($null -ne $r.J.data.records) $r.Text

$r = Call 'GET' '/api/v1/users/me/posts' $null $tok2
Check "我的发帖（UC13）" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text

# 注意：user2 那条用于举报的回复已在第 12 节被逻辑删除，
# 因此"我的回复"要用 user1（他在第 7 节发的 4 条回复仍在）来验证，
# 这也顺带验证了"已删除回复不出现在我的回复里"。
$r = Call 'GET' '/api/v1/users/me/replies' $null $tok1
Check "我的回复（UC14）" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text

$r = Call 'GET' '/api/v1/users/me/boards' $null $tok1
Check "我关注的吧（UC16，吧主也在其中）" ($r.Http -eq 200) $r.Text

# ------------------------------------------------------------- 14. 后台功能
Section "14. 后台管理（UC50–UC82）"
$r = Call 'GET' '/api/v1/admin/dashboard' $null $tok1
Check "数据看板（UC82）" ($r.Http -eq 200 -and $r.J.data.userCount -ge 2) $r.Text
Check "看板趋势字段为数组" ($null -ne $r.J.data.trend) $r.Text

$r = Call 'GET' "/api/v1/admin/users/search?keyword=$u1" $null $tok1
Check "搜索用户（UC51）" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text
$targetUserId = $r.J.data.records[0].id

$r = Call 'PUT' "/api/v1/admin/users/$targetUserId/ban" $null $tok1
Check "封禁自己应被拒 409/10311" ($r.Http -eq 409 -and $r.J.code -eq 10311) $r.Text

$r = Call 'POST' '/api/v1/admin/sensitive-words' @{ word='测试敏感词xyz' } $tok1
Check "新增敏感词（UC78）" ($r.Http -eq 200) $r.Text
$swId = $r.J.data

$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='包含测试敏感词xyz的内容' } $tok2
Check "新敏感词立即生效（Trie 已重建）" ($r.Http -eq 409 -and $r.J.code -eq 10309) $r.Text

$r = Call 'DELETE' "/api/v1/admin/sensitive-words/$swId" $null $tok1
Check "删除敏感词（UC80）" ($r.Http -eq 200) $r.Text

$r = Call 'GET' '/api/v1/admin/logs?page=1&size=5' $null $tok1
Check "操作日志已由 AOP 记录（UC81/T11）" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text

$r = Call 'GET' '/api/v1/admin/posts?page=1&size=5' $null $tok1
Check "后台帖子列表（UC67）" ($r.Http -eq 200) $r.Text

$r = Call 'GET' '/api/v1/admin/posts/export' $null $tok1
Check "导出帖子 CSV（T12）" ($r.Http -eq 200 -and $r.Text -match 'ID,所属吧') $r.Text.Substring(0, [Math]::Min(60, $r.Text.Length))

# ------------------------------------------------------------- 15. WebSocket
Section "15. WebSocket 握手（T16 / T17）"
# 用原始 RFC6455 握手验证服务端行为（.NET 的 ClientWebSocket 对 Connection 头校验过严，会误报）。
# 期望：合法 token → 101 Switching Protocols，且 Sec-WebSocket-Accept 等于标准示例值；
#       非法 token → 不返回 101（握手拦截器拒绝）。
$wsArgs = @('-s', '-i', '-N', '--max-time', '6',
            '-H', 'Connection: Upgrade', '-H', 'Upgrade: websocket',
            '-H', 'Sec-WebSocket-Version: 13',
            '-H', 'Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==')

$wsOk = (& curl.exe @wsArgs "$BASE/ws?token=$tok1" 2>&1) -join "`n"
Check "合法 token 握手返回 101 Switching Protocols" ($wsOk -match 'HTTP/1\.1 101') $wsOk
Check "Sec-WebSocket-Accept 计算正确（RFC6455 标准示例值）" `
    ($wsOk -match 's3pPLMBiTxaQ9kYGzzhZRbK\+xOo=') $wsOk
Check "响应含 Upgrade: websocket" ($wsOk -match 'Upgrade:\s*websocket') $wsOk

$wsBad = (& curl.exe @wsArgs "$BASE/ws?token=badtoken" 2>&1) -join "`n"
Check "非法 token 握手被拒（不返回 101）" ($wsBad -notmatch 'HTTP/1\.1 101') $wsBad

# ------------------------------------------------------------- 16. 热搜榜
Section "16. 热搜榜（UC83，真实搜索计数）"
$r = Call 'GET' '/api/v1/search/hot' $null $null
Check "热搜榜公开可访问（未登录也能看）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
Check "默认返回 10 条" ($r.J.data.Count -eq 10) "实际 $($r.J.data.Count) 条"
Check "rank 从 1 开始且连续递增" `
    ($r.J.data[0].rank -eq 1 -and $r.J.data[1].rank -eq 2 -and $r.J.data[9].rank -eq 10) `
    ($r.J.data | ForEach-Object { $_.rank }) -join ','
# 字段名是 searchCount（前端 Home.vue 直接渲染它，写死 heat 会让界面显示空白）
Check "字段名为 searchCount（不是 heat）" `
    ($r.J.data[0].PSObject.Properties.Name -contains 'searchCount') `
    "实际字段: $($r.J.data[0].PSObject.Properties.Name -join ',')"
Check "按 searchCount 倒序排列" `
    (@(1..9 | Where-Object { $r.J.data[$_].searchCount -gt $r.J.data[$_ - 1].searchCount }).Count -eq 0) `
    (($r.J.data | ForEach-Object { $_.searchCount }) -join ',')
Check "每条都有 keyword 与 searchCount" `
    (@($r.J.data | Where-Object { [string]::IsNullOrEmpty($_.keyword) -or $null -eq $_.searchCount }).Count -eq 0) $r.Text

$r = Call 'GET' '/api/v1/search/hot?limit=3' $null $null
Check "limit=3 生效" ($r.J.data.Count -eq 3) "实际 $($r.J.data.Count) 条"

$r = Call 'GET' '/api/v1/search/hot?limit=999' $null $null
Check "limit 超上限被夹到 50 以内（不报错）" ($r.Http -eq 200 -and $r.J.data.Count -le 50) "实际 $($r.J.data.Count) 条"

# 热搜词必须能直接拿去搜索（前端点击热搜词就是这个动作）
$hotWord = $r.J.data[0].keyword
$kwEnc = [uri]::EscapeDataString($hotWord)
$r = Call 'GET' "/api/v1/search/posts?keyword=$kwEnc" $null $null
Check "榜单第一个词能直接用于搜索（接口闭环）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

# ★ 真实搜索计数的核心：搜一次之后，该词的 searchCount 必须真的从无到有
$probe = "计数验证词$(Get-Random -Maximum 99999)"
$pEnc = [uri]::EscapeDataString($probe)
$r = Call 'GET' "/api/v1/search/posts?keyword=$pEnc&page=1&size=5" $null $null
Check "搜索一个全新词" ($r.Http -eq 200) $r.Text

$r = Call 'GET' '/api/v1/search/hot?limit=50' $null $null
$hit = @($r.J.data | Where-Object { $_.keyword -eq $probe })
Check "★ 搜索后该词进入热搜榜且 searchCount=1（证明榜单来自真实搜索行为）" `
    ($hit.Count -ge 1 -and $hit[0].searchCount -eq 1) `
    "命中 $($hit.Count) 条；榜单前几个词: $(($r.J.data | Select-Object -First 3 | ForEach-Object { $_.keyword + '=' + $_.searchCount }) -join ',')"

# 去重：同一来源短时间（默认 5 分钟）内再搜同一个词，不应变成 2
$r = Call 'GET' "/api/v1/search/posts?keyword=$pEnc&page=1&size=5" $null $null
Check "重复搜索同一词请求成功" ($r.Http -eq 200) $r.Text
$r = Call 'GET' '/api/v1/search/hot?limit=50' $null $null
$hit2 = @($r.J.data | Where-Object { $_.keyword -eq $probe })
Check "★ 短时间内重复搜索不重复计数（去重后仍为 1）" `
    ($hit2.Count -ge 1 -and $hit2[0].searchCount -eq 1) `
    "searchCount=$(if ($hit2.Count -ge 1) { $hit2[0].searchCount } else { '未上榜' })"

# 翻页不应计数：只统计 page=1
$r = Call 'GET' "/api/v1/search/posts?keyword=$pEnc&page=2&size=5" $null $null
Check "翻页请求成功（第 2 页）" ($r.Http -eq 200) $r.Text
$r = Call 'GET' '/api/v1/search/hot?limit=50' $null $null
$hit3 = @($r.J.data | Where-Object { $_.keyword -eq $probe })
Check "★ 翻页不计数（仍为 1，因为只统计 page=1）" `
    ($hit3.Count -ge 1 -and $hit3[0].searchCount -eq 1) `
    "searchCount=$(if ($hit3.Count -ge 1) { $hit3[0].searchCount } else { '未上榜' })"

# ------------------------------------------------------------- 17. 人物关注
Section "17. 人物关注（UC84 / UC85 / UC86）"
# 用前面注册好的 $tok1（普通用户）与 $uid2（另一个人）来验证
$r = Call 'GET' "/api/v1/users/$uid2/profile" $null $tok1
Check "资料页返回 followed / followerCount / followingCount" `
    (($r.J.data.PSObject.Properties.Name -contains 'followed') -and `
     ($r.J.data.PSObject.Properties.Name -contains 'followerCount') -and `
     ($r.J.data.PSObject.Properties.Name -contains 'followingCount')) `
    "实际字段: $($r.J.data.PSObject.Properties.Name -join ',')"
Check "未关注时 followed = 0" ($r.J.data.followed -eq 0) "followed=$($r.J.data.followed)"

$r = Call 'GET' "/api/v1/users/$uid2/profile" $null $null
Check "游客访问他人主页 followed 恒为 0（不是 null）" ($r.J.data.followed -eq 0) "followed=$($r.J.data.followed)"

$r = Call 'POST' "/api/v1/users/$uid2/follow" $null $tok1
Check "关注用户（UC84）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

$r = Call 'GET' "/api/v1/users/$uid2/profile" $null $tok1
Check "关注后 followed = 1" ($r.J.data.followed -eq 1) "followed=$($r.J.data.followed)"
$fansAfterFollow = $r.J.data.followerCount

$r = Call 'POST' "/api/v1/users/$uid2/follow" $null $tok1
Check "重复关注幂等（返回成功且不重复计数）" ($r.Http -eq 200) $r.Text
$r = Call 'GET' "/api/v1/users/$uid2/profile" $null $tok1
Check "重复关注后粉丝数没有增加" ($r.J.data.followerCount -eq $fansAfterFollow) `
    "关注前 $fansAfterFollow，重复后 $($r.J.data.followerCount)"

$r = Call 'GET' '/api/v1/users/me/following?page=1&size=10' $null $tok1
Check "我关注的人列表（UC86）" ($r.Http -eq 200 -and $null -ne $r.J.data.records) $r.Text
Check "列表里能看到刚关注的人" `
    (@($r.J.data.records | Where-Object { $_.id -eq $uid2 }).Count -ge 1) $r.Text

# 关键字检索：昵称/用户名/签名
$kw2 = [uri]::EscapeDataString("联调乙")
$r = Call 'GET' "/api/v1/users/me/following?keyword=$kw2" $null $tok1
Check "我关注的人支持关键字检索" ($r.Http -eq 200) $r.Text

$r = Call 'POST' "/api/v1/users/$uid1/follow" $null $tok1
Check "不能关注自己（400）" ($r.Http -eq 400) "http=$($r.Http) $($r.Text)"

$r = Call 'POST' '/api/v1/users/99999999/follow' $null $tok1
Check "关注不存在的用户返回 404" ($r.Http -eq 404) "http=$($r.Http) $($r.Text)"

$r = Call 'POST' "/api/v1/users/$uid2/follow" $null $null
Check "未登录不能关注（401）" ($r.Http -eq 401) "http=$($r.Http)"

$r = Call 'DELETE' "/api/v1/users/$uid2/follow" $null $tok1
Check "取消关注（UC85）" ($r.Http -eq 200) $r.Text
$r = Call 'DELETE' "/api/v1/users/$uid2/follow" $null $tok1
Check "重复取消关注幂等" ($r.Http -eq 200) $r.Text
$r = Call 'GET' "/api/v1/users/$uid2/profile" $null $tok1
Check "取消关注后 followed 回到 0" ($r.J.data.followed -eq 0) "followed=$($r.J.data.followed)"

# 关注人与关注吧是两套独立关系：关注了人不应影响"我关注的吧"
$r = Call 'GET' '/api/v1/users/me/boards' $null $tok1
Check "关注关系与关注吧互相独立（我关注的吧仍可查）" ($r.Http -eq 200) $r.Text

# ------------------------------------------------------------- 18. 接口文档
Section "18. 接口文档（T14）"
$r = Call 'GET' '/v3/api-docs' $null $null
Check "OpenAPI 文档可访问" ($r.Http -eq 200) "http=$($r.Http)"
Check "文档标题已改为「回声社区 API」" ($r.Text -match '回声社区 API') `
    (($r.Text | Select-String -Pattern '"title":"[^"]{0,30}' -AllMatches).Matches.Value -join ' ')
$r = Call 'GET' '/swagger-ui/index.html' $null $null
Check "Swagger UI 可访问" ($r.Http -eq 200) "http=$($r.Http)"

# 未映射路径必须是 404 而不是 500：前端要靠状态码区分"接口没有"和"后端挂了"
$r = Call 'GET' '/api/v1/no-such-endpoint' $null $null
Check "访问不存在的接口返回 404 而不是 500" ($r.Http -eq 404) "http=$($r.Http) $($r.Text)"

# ---------------------------------------------------------------- 汇总
Write-Output ""
Write-Output "================================================================"
Write-Output ("  验证结果：PASS = {0}   FAIL = {1}" -f $script:pass, $script:fail)
Write-Output "================================================================"
if ($script:fail -gt 0) { exit 1 } else { exit 0 }
