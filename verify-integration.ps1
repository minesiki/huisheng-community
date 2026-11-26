# =============================================================================
#  回声社区 · 前后端联调契约测试（走 nginx，不是直连后端）
#
#  目的：前端 huisheng-frontend 调用的每一个接口，都按它实际的请求格式发一遍，
#        并检查响应里它真正读取的字段是否存在、类型是否正确。
#
#  与 verify-api.ps1 的区别：
#    - verify-api.ps1 验证「后端自己」是否自洽（走 8081 直连）
#    - 本脚本验证「前端与后端是否对得上」：请求格式按 src/api/index.ts 来，
#      断言按前端模板真正读取的字段来（走 nginx，默认 80）
#
#  运行：& ([scriptblock]::Create((Get-Content .\verify-integration.ps1 -Raw -Encoding UTF8)))
# =============================================================================

[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

# nginx 入口端口（如改了 nginx 的 listen，改这里）
$SITE_PORT = 80
$BASE = "http://127.0.0.1:$SITE_PORT"
$MYSQL = 'F:\Environment\mysql-9.7.2-winx64\bin\mysql.exe'
$TMP = Join-Path $PWD '.verify-tmp'
New-Item -ItemType Directory -Force -Path $TMP | Out-Null

$script:pass = 0
$script:fail = 0
$script:warn = @()

function Check($name, $cond, $detail) {
    if ($cond) { $script:pass++; Write-Output ("  [PASS] {0}" -f $name) }
    else { $script:fail++; Write-Output ("  [FAIL] {0}  -> {1}" -f $name, $detail) }
}
function Warn($msg) { $script:warn += $msg; Write-Output ("  [WARN] " + $msg) }
function Section($t) { Write-Output ""; Write-Output ("=== " + $t + " ===") }

function Call($method, $path, $bodyObj, $token) {
    $out = Join-Path $TMP 'r.json'
    $a = @('-s','-o',$out,'-w','%{http_code}','-X',$method,'--max-time','20')
    if ($token) { $a += @('-H', "Authorization: Bearer $token") }
    if ($null -ne $bodyObj) {
        $bf = Join-Path $TMP 'b.json'
        [IO.File]::WriteAllText($bf, ($bodyObj | ConvertTo-Json -Compress -Depth 6), [Text.UTF8Encoding]::new($false))
        $a += @('-H','Content-Type: application/json; charset=utf-8','--data-binary',"@$bf")
    }
    $code = & curl.exe @a "$BASE$path" 2>&1
    $text = if (Test-Path $out) { [IO.File]::ReadAllText($out, [Text.UTF8Encoding]::new($false)) } else { '' }
    $json = $null; try { $json = $text | ConvertFrom-Json } catch { }
    return [pscustomobject]@{ Http = [int]($code -join ''); Text = $text; J = $json }
}

Write-Output "站点入口：$BASE （走 nginx）"

# ---------------------------------------------------------------- 0. 静态站
Section "0. nginx 静态站与 SPA 路由"
$r = Call 'GET' '/' $null $null
Check "首页返回 200 且是前端应用（title 回声）" ($r.Http -eq 200 -and $r.Text -match '<title>回声</title>') $r.Text.Substring(0, [Math]::Min(90, $r.Text.Length))
$r = Call 'GET' '/post/101' $null $null
Check "深层路由 /post/101 刷新回退到 index.html" ($r.Http -eq 200 -and $r.Text -match '<div id="app">') "http=$($r.Http)"
$r = Call 'GET' '/api/v1/boards?page=1&size=1' $null $null
Check "API 经 nginx 代理正常（/api 前缀未被剥离）" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text

# ---------------------------------------------------------------- 1. 登录
Section "1. 注册与登录（前端 Auth.vue）"
$u1 = "it$(Get-Random -Maximum 99999)"
$u2 = "it$(Get-Random -Maximum 99999)"
$r = Call 'POST' '/api/v1/auth/register' @{ username=$u1; password='123456'; confirmPassword='123456'; nickname="联调甲$u1" } $null
Check "注册成功" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
$r = Call 'POST' '/api/v1/auth/register' @{ username=$u2; password='123456'; confirmPassword='123456'; nickname="联调乙$u2" } $null
Check "注册第二个用户" ($r.Http -eq 200) $r.Text

$r = Call 'POST' '/api/v1/auth/login' @{ username=$u1; password='123456' } $null
$t1 = $r.J.data.token
Check "登录拿到 token" ($r.Http -eq 200 -and $t1) $r.Text
# 前端 Login 类型读取的字段
Check "Login 返回前端要的 userId/username/nickname/role/token/avatar" `
    ($null -ne $r.J.data.userId -and $null -ne $r.J.data.username -and $null -ne $r.J.data.nickname -and $null -ne $r.J.data.role -and $null -ne $r.J.data.token) $r.Text
$r2 = Call 'POST' '/api/v1/auth/login' @{ username=$u2; password='123456' } $null
$t2 = $r2.J.data.token
$uid2 = $r2.J.data.userId

# 把 u1 提升为管理员（前端后台页需要）
& $MYSQL -u root --password=a1qazA2wsx -e "UPDATE tieba.tb_user SET role='admin' WHERE username='$u1';" 2>$null

$r = Call 'GET' '/api/v1/users/me' $null $t1
Check "GET /users/me 可用（前端 me()）" ($r.Http -eq 200 -and $r.J.data.username -eq $u1) $r.Text
Check "User 含前端读取的 avatar/nickname/signature" `
    ($r.J.data.PSObject.Properties.Name -contains 'avatar' -and $r.J.data.PSObject.Properties.Name -contains 'signature') $r.Text

# ---------------------------------------------------- 2. 热搜（★ 契约重点）
Section "2. 热搜榜 hotSearches()（★ 前端读取 searchCount）"
$r = Call 'GET' '/api/v1/search/hot' $null $null
Check "GET /search/hot 可用" ($r.Http -eq 200 -and $r.J.code -eq 0) $r.Text
$item = $r.J.data[0]
$fields = $item.PSObject.Properties.Name
Check "条目含 rank 与 keyword" (($fields -contains 'rank') -and ($fields -contains 'keyword')) ($fields -join ',')
if ($fields -contains 'searchCount') {
    Check "条目含 searchCount（前端 Home.vue 直接渲染此字段）" $true ""
    Check "searchCount 是数字" ($item.searchCount -is [int] -or $item.searchCount -is [long]) "$($item.searchCount) 类型 $($item.searchCount.GetType().Name)"
} else {
    Check "条目含 searchCount（前端 Home.vue 直接渲染此字段）" $false `
        "后端返回的字段是 [$($fields -join ',')]（注意是 heat）——前端会显示空白"
}
Check "空榜/有数据都返回数组而非 null" ($null -ne $r.J.data) $r.Text

# ------------------------------------------- 3. 人物关注（★ 契约重点）
Section "3. 人物关注 following() / followUser()（★ 前端 EXTENSIONS 新增）"
$r = Call 'GET' '/api/v1/users/me/following' $null $t1
Check "GET /users/me/following 可用" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
if ($r.Http -eq 200) {
    Check "返回分页结构（前端按 Page<User> 读）" ($null -ne $r.J.data.records -and $null -ne $r.J.data.total) $r.Text
}
$r = Call 'POST' "/api/v1/users/$uid2/follow" $null $t1
Check "POST /users/{id}/follow 可用" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
$r = Call 'DELETE' "/api/v1/users/$uid2/follow" $null $t1
Check "DELETE /users/{id}/follow 可用" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
$r = Call 'GET' "/api/v1/users/$uid2/profile" $null $t1
Check "profile 含 followed / followerCount / followingCount（Profile.vue 读取）" `
    (($r.J.data.PSObject.Properties.Name -contains 'followerCount') -and ($r.J.data.PSObject.Properties.Name -contains 'followingCount')) `
    "实际字段: $($r.J.data.PSObject.Properties.Name -join ',')"

# ------------------------------------------------- 4. 吧 / 帖子 / 回复
Section "4. 吧、帖子、回复（前端 Board.vue / Post.vue / Editor.vue）"
$r = Call 'GET' '/api/v1/boards?page=1&size=10' $null $null
Check "吧列表分页结构" ($r.Http -eq 200 -and $null -ne $r.J.data.records) $r.Text
$boardId = $r.J.data.records[0].id
$r = Call 'GET' "/api/v1/boards/$boardId" $null $null
Check "吧详情含前端读取的 currentUserRole/followed/ownerName" `
    (($r.J.data.PSObject.Properties.Name -contains 'currentUserRole') -and ($r.J.data.PSObject.Properties.Name -contains 'followed')) $r.Text

$r = Call 'POST' "/api/v1/boards/$boardId/follow" $null $t1
Check "关注吧（Board.vue follow()）" ($r.Http -eq 200) $r.Text

$r = Call 'POST' '/api/v1/posts' @{ boardId=$boardId; title="联调帖$u2"; content='这篇帖子由联调脚本创建，用于验证发帖与后续互动。' } $t2
Check "发帖成功并返回 id" ($r.Http -eq 200 -and $r.J.data) $r.Text
$postId = $r.J.data

$r = Call 'GET' "/api/v1/posts/$postId" $null $t1
Check "帖子详情含 liked/disliked/collected（Post.vue 读取）" `
    (($r.J.data.PSObject.Properties.Name -contains 'liked') -and ($r.J.data.PSObject.Properties.Name -contains 'collected')) $r.Text
Check "帖子详情含 imageUrls 数组" ($r.J.data.imageUrls -is [array] -or $null -eq $r.J.data.imageUrls) "imageUrls=$($r.J.data.imageUrls)"

$r = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='联调回复' } $t1
Check "发表回复" ($r.Http -eq 200) $r.Text
$replyId = $r.J.data.id
$r = Call 'GET' "/api/v1/posts/$postId/replies?page=1&size=10" $null $null
Check "一级回复列表为分页结构" ($null -ne $r.J.data.records) $r.Text
$r = Call 'GET' "/api/v1/replies/$replyId/children" $null $null
Check "楼中楼接口可用（数组或分页均兼容）" ($r.Http -eq 200) $r.Text

# --------------------------------------------------- 5. 互动 / 通知 / 举报
Section "5. 互动、通知、举报"
foreach ($kind in 'like','dislike','collect') {
    $r = Call 'POST' "/api/v1/posts/$postId/$kind" $null $t1
    Check "POST /posts/{id}/$kind" ($r.Http -eq 200) $r.Text
}
$r = Call 'DELETE' "/api/v1/posts/$postId/like" $null $t1
Check "DELETE /posts/{id}/like" ($r.Http -eq 200) $r.Text

$r = Call 'GET' '/api/v1/notifications?page=1&size=10' $null $t2
Check "通知列表（Notifications.vue）" ($r.Http -eq 200 -and $null -ne $r.J.data.records) $r.Text
$r = Call 'GET' '/api/v1/notifications/unread-count' $null $t2
Check "未读数返回 { count }" ($null -ne $r.J.data.count) $r.Text

$r = Call 'POST' '/api/v1/reports' @{ targetType=1; targetId=$postId; reason='联调测试举报原因' } $t1
Check "提交举报" ($r.Http -eq 200) $r.Text

# ------------------------------------- 6. 建吧申请 → 审核（前端 Apply.vue）
Section "6. 建吧申请与审核（Apply.vue / Admin.vue）"
$bn = "联调吧$(Get-Random -Maximum 9999)"
$r = Call 'POST' '/api/v1/board-applies' @{ boardName=$bn; boardDesc='联调用吧'; reason='这是联调脚本提交的建吧申请，用于走通全流程。' } $t2
Check "提交建吧申请" ($r.Http -eq 200 -and $r.J.data) $r.Text
$applyId = $r.J.data
$r = Call 'GET' '/api/v1/board-applies/mine' $null $t2
Check "我的申请列表" ($r.Http -eq 200 -and $null -ne $r.J.data.records) $r.Text
$r = Call 'GET' '/api/v1/admin/board-applies?status=0' $null $t1
Check "管理员看待审申请" ($r.Http -eq 200) $r.Text
$r = Call 'PUT' "/api/v1/admin/board-applies/$applyId/approve" $null $t1
Check "审核通过并返回 boardId/ownerId" ($null -ne $r.J.data.boardId -and $null -ne $r.J.data.ownerId) $r.Text
$newBoard = $r.J.data.boardId

# ------------------------------------------- 7. 吧务（Manage.vue）★ 请求体格式
Section "7. 吧务操作（Manage.vue）★ 加精/置顶的请求体格式"
$r = Call 'POST' '/api/v1/posts' @{ boardId=$newBoard; title='吧务联调帖'; content='用于验证吧主加精、置顶、公告、统计等操作。' } $t2
$mPost = $r.J.data
# 前端 api.moderate() 发送的是 { essence: 1 } / { top: 1 }（不是 { value: ... }）
$r = Call 'PUT' "/api/v1/posts/$mPost/essence" @{ essence=1 } $t2
Check "加精：前端格式 { essence: 1 } 被接受" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
$r = Call 'PUT' "/api/v1/posts/$mPost/top" @{ top=1 } $t2
Check "置顶：前端格式 { top: 1 } 被接受" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
$r = Call 'GET' "/api/v1/boards/$newBoard/statistics" $null $t2
Check "吧统计（Manage.vue boardStats）" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
$r = Call 'PUT' "/api/v1/boards/$newBoard/notice" @{ notice='联调公告' } $t2
Check "发布吧公告（前端发 { notice }）" ($r.Http -eq 200) "http=$($r.Http) $($r.Text)"
$r = Call 'GET' "/api/v1/boards/$newBoard/reports?status=0" $null $t2
Check "吧内举报列表" ($r.Http -eq 200) $r.Text

# ------------------------------------------- 8. 后台（Admin.vue）★ 导出格式
Section "8. 后台接口（Admin.vue）"
foreach ($kind in 'users','boards','posts','replies','reports','sensitive-words') {
    # ★ 必须用 ${kind} 而不是 $kind —— 直接写 "$kind?page" 时 PowerShell 会把
    #   "?page" 也当成变量名的一部分，插值结果变成 /api/v1/admin/=1&size=10，必然 404。
    $r = Call 'GET' "/api/v1/admin/${kind}?page=1&size=10" $null $t1
    Check "GET /admin/$kind" ($r.Http -eq 200 -and $null -ne $r.J.data.records) $r.Text
}
$r = Call 'GET' '/api/v1/admin/logs?page=1&size=5' $null $t1
Check "GET /admin/logs" ($r.Http -eq 200 -and $null -ne $r.J.data.records) $r.Text
$r = Call 'GET' '/api/v1/admin/dashboard' $null $t1
Check "GET /admin/dashboard" ($r.Http -eq 200) $r.Text
$r = Call 'GET' "/api/v1/admin/users/search?keyword=$u2" $null $t1
Check "GET /admin/users/search" ($r.Http -eq 200 -and $r.J.data.total -ge 1) $r.Text

# 导出：前端按 XLSX 下载（responseType blob）
$hdr = & curl.exe -s -D - -o NUL --max-time 20 -H "Authorization: Bearer $t1" "$BASE/api/v1/admin/posts/export" 2>&1
$h = $hdr -join "`n"
Check "导出接口可访问" ($h -match 'HTTP/1\.1 200') ($h -split "`n")[0]
if ($h -match 'Content-Type:\s*text/csv') {
    Warn "导出格式是 CSV（Content-Type: text/csv），而前端 README 写的是『真实导出下载 XLSX』——文件仍能下载，但扩展名是 .csv，Excel 能打开"
    Check "导出返回 CSV（与后端实现一致，但与前端预期不同）" $true ""
} elseif ($h -match 'spreadsheetml') {
    Check "导出返回 XLSX" $true ""
} else {
    $ct = ($h -split "`n" | Select-String 'Content-Type' | Select-Object -First 1).Line
    Warn "导出 Content-Type 未识别：$ct"
    Check "导出 Content-Type 可识别" $false $h
}

# ------------------------------------------------------------- 9. 分页上限
Section "9. 分页上限（前端实际用到的最大 size）"
# 前端各页实际使用的 size：Admin.vue=50、Editor.vue=50、Home.vue=6/10 —— 从不超过 50，
# 所以后端 size 上限 50 与前端是匹配的（EXTENSIONS.md 里"建议最大 100"只是建议，前端并未使用）。
$r = Call 'GET' '/api/v1/boards?page=1&size=50' $null $null
Check "size=50（前端后台/选择器实际使用的值）被接受" ($r.Http -eq 200 -and $r.J.data.size -eq 50) `
    "http=$($r.Http) size=$($r.J.data.size)"
$r = Call 'GET' '/api/v1/boards?page=1&size=100' $null $null
Check "size 超上限被夹到 50 而不是报错" ($r.Http -eq 200 -and $r.J.data.size -eq 50) `
    "http=$($r.Http) size=$($r.J.data.size)"
Write-Output "       说明：后端上限是 50，前端实际最大也只用 50，二者一致（不发 100 就没影响）"

# ------------------------------------------------------------- 10. 错误语义
Section "10. 错误状态码语义（前端拦截器依赖）"
$r = Call 'GET' '/api/v1/users/me' $null $null
Check "未登录 401（前端据此清登录并跳转）" ($r.Http -eq 401) "http=$($r.Http)"
$r = Call 'GET' '/api/v1/no-such-endpoint' $null $null
Check "不存在的接口返回 404 而不是 500" ($r.Http -eq 404) "http=$($r.Http) $($r.Text)"
$r = Call 'GET' '/api/v1/admin/users?page=1&size=5' $null $t2
Check "普通用户访问后台 403" ($r.Http -eq 403) "http=$($r.Http)"

# ------------------------------------------------------------- 11. WebSocket
Section "11. WebSocket 经 nginx 代理（T16 / T17）"
$wsKeyBytes = New-Object byte[] 16
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($wsKeyBytes)
$wsKey = [Convert]::ToBase64String($wsKeyBytes)
try {
    $tcp = New-Object System.Net.Sockets.TcpClient
    $tcp.Connect('127.0.0.1', $SITE_PORT)
    $st = $tcp.GetStream()
    $st.ReadTimeout = 12000
    $req = "GET /ws?token=$t1 HTTP/1.1`r`nHost: 127.0.0.1:$SITE_PORT`r`nUpgrade: websocket`r`nConnection: Upgrade`r`nSec-WebSocket-Key: $wsKey`r`nSec-WebSocket-Version: 13`r`n`r`n"
    $b = [Text.Encoding]::ASCII.GetBytes($req)
    $st.Write($b, 0, $b.Length); $st.Flush()
    $head = ''
    while (-not $head.EndsWith("`r`n`r`n")) { $x = $st.ReadByte(); if ($x -lt 0) { break }; $head += [char]$x }
    Check "合法 token 经 nginx 握手返回 101" ($head -match 'HTTP/1\.1 101') ($head -replace "`r`n", ' | ')
    $guid = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11'
    $sha1 = [System.Security.Cryptography.SHA1]::Create()
    $expect = [Convert]::ToBase64String($sha1.ComputeHash([Text.Encoding]::ASCII.GetBytes($wsKey + $guid)))
    Check "经代理后 Sec-WebSocket-Accept 仍然正确" ($head -match [regex]::Escape($expect)) "期望 $expect"
    $tcp.Close()
} catch {
    Check "WebSocket 经 nginx 握手" $false $_.Exception.Message
}
# 非法 token 必须被拒
try {
    $tcp2 = New-Object System.Net.Sockets.TcpClient
    $tcp2.Connect('127.0.0.1', $SITE_PORT)
    $st2 = $tcp2.GetStream(); $st2.ReadTimeout = 8000
    $req2 = "GET /ws?token=bad HTTP/1.1`r`nHost: 127.0.0.1:$SITE_PORT`r`nUpgrade: websocket`r`nConnection: Upgrade`r`nSec-WebSocket-Key: $wsKey`r`nSec-WebSocket-Version: 13`r`n`r`n"
    $b2 = [Text.Encoding]::ASCII.GetBytes($req2)
    $st2.Write($b2, 0, $b2.Length); $st2.Flush()
    $head2 = ''
    while (-not $head2.EndsWith("`r`n`r`n")) { $x = $st2.ReadByte(); if ($x -lt 0) { break }; $head2 += [char]$x }
    Check "非法 token 经 nginx 被拒绝（不返回 101）" ($head2 -notmatch 'HTTP/1\.1 101') ($head2 -split "`r`n")[0]
    $tcp2.Close()
} catch {
    Check "非法 token 被拒绝" $true $_.Exception.Message
}

# --- 真实推送：经 nginx 的长连接能否"立刻"收到消息 ---
function Read-Exact([System.IO.Stream]$s, [int]$n) {
    $buf = New-Object byte[] $n; $got = 0
    while ($got -lt $n) { $k = $s.Read($buf, $got, $n - $got); if ($k -le 0) { throw '连接已关闭' }; $got += $k }
    return ,$buf
}
function Read-Frame([System.IO.Stream]$s) {
    $h = Read-Exact $s 2
    $op = $h[0] -band 0x0F
    $len = $h[1] -band 0x7F
    if ($len -eq 126) { $e = Read-Exact $s 2; $len = ([int]$e[0] -shl 8) -bor [int]$e[1] }
    elseif ($len -eq 127) { $e = Read-Exact $s 8; $len = 0; for ($i = 0; $i -lt 8; $i++) { $len = ($len -shl 8) -bor [int]$e[$i] } }
    $pl = ''
    if ($len -gt 0) { $pl = [Text.Encoding]::UTF8.GetString((Read-Exact $s $len)) }
    return [pscustomobject]@{ Opcode = $op; Payload = $pl }
}

try {
    # 用帖子作者（$t2）连 WS，再由 $t1 回复他的帖子，验证推送经 nginx 也能立刻到达
    $kb = New-Object byte[] 16; $rng.GetBytes($kb)
    $k2 = [Convert]::ToBase64String($kb)
    $push = New-Object System.Net.Sockets.TcpClient
    $push.Connect('127.0.0.1', $SITE_PORT)
    $ps = $push.GetStream(); $ps.ReadTimeout = 12000
    $preq = "GET /ws?token=$t2 HTTP/1.1`r`nHost: 127.0.0.1:$SITE_PORT`r`nUpgrade: websocket`r`nConnection: Upgrade`r`nSec-WebSocket-Key: $k2`r`nSec-WebSocket-Version: 13`r`n`r`n"
    $pb = [Text.Encoding]::ASCII.GetBytes($preq)
    $ps.Write($pb, 0, $pb.Length); $ps.Flush()
    $ph = ''
    while (-not $ph.EndsWith("`r`n`r`n")) { $x = $ps.ReadByte(); if ($x -lt 0) { break }; $ph += [char]$x }
    Check "推送用长连接已建立（101）" ($ph -match 'HTTP/1\.1 101') ($ph -split "`r`n")[0]

    # 触发：$t1 回复 $t2 的帖子
    $rr = Call 'POST' "/api/v1/posts/$postId/replies" @{ content='经 nginx 触发推送的回复' } $t1
    Check "触发回复已提交" ($rr.Http -eq 200) $rr.Text

    $got = $null
    $deadline = (Get-Date).AddSeconds(12)
    while ((Get-Date) -lt $deadline) {
        try {
            $fr = Read-Frame $ps
            if ($fr.Opcode -eq 1 -and $fr.Payload -match '"type"') { $got = $fr.Payload; break }
            if ($fr.Opcode -eq 8) { break }
        } catch { break }
    }
    Check "经 nginx 的 WebSocket 收到了实时推送（无需轮询）" ($null -ne $got) '未收到任何消息帧'
    if ($got) {
        Write-Output ("       消息体：" + $got.Substring(0, [Math]::Min(150, $got.Length)))
        $mj = $got | ConvertFrom-Json
        Check "推送 type=1（被回复）" ($mj.type -eq 1) "type=$($mj.type)"
        Check "推送 targetId = 被回复的帖子" ($mj.targetId -eq $postId) "targetId=$($mj.targetId) postId=$postId"
        Check "推送含 notificationId 与 senderName" `
            ((-not [string]::IsNullOrEmpty($mj.notificationId)) -and (-not [string]::IsNullOrEmpty($mj.senderName))) $got
    }
    $push.Close()
} catch {
    Check "WebSocket 经 nginx 的真实推送" $false $_.Exception.Message
}

# ------------------------------------------------------------- 12. 上传
Section "12. 图片上传与 /uploads 静态访问（Editor.vue / Avatar）"
$img = 'C:\Users\27417\Desktop\贴吧项目需求文档\前端\huisheng-commity\huisheng-frontend\public\huisheng-mark.png'
if (Test-Path -LiteralPath $img) {
    # 前端 upload() 用 multipart/form-data 的 file 字段，POST 到 /files/post-image
    $up = & curl.exe -s --max-time 30 -X POST -H "Authorization: Bearer $t2" -F "file=@$img" "$BASE/api/v1/files/post-image" 2>&1
    Write-Output ("       上传响应：" + $up)
    # 后端返回 {"url": "..."}；前端 upload() 里是 `typeof data === 'string' ? data : data.url`
    $data = $null
    try { $data = ($up | ConvertFrom-Json).data } catch { }
    $urlStr = $null
    if ($data -is [string]) { $urlStr = $data }
    elseif ($null -ne $data) { $urlStr = $data.url }
    Check "multipart 上传经 nginx 成功并返回图片 URL" (-not [string]::IsNullOrEmpty($urlStr)) $up
    Check "返回结构兼容前端的 data.url 取值方式" ($null -ne $data) $up
    if ($urlStr) {
        $hs = & curl.exe -s -o NUL -w '%{http_code}' --max-time 15 "$BASE$urlStr"
        Check "上传的图片可经 /uploads 访问（HTTP 200）" ($hs -eq '200') "http=$hs url=$urlStr"
    }
} else {
    Warn "找不到测试图片 $img，跳过上传测试"
}

# 超大文件应被拒（前端先检查 5MB，后端仍需再校验）
$big = Join-Path $TMP 'big.bin'
$fs = [IO.File]::Create($big); $fs.SetLength(7MB); $fs.Close()
# 加 -H 'Expect:' 关掉 100-continue，否则 curl 的 %{http_code} 会停在 100
$bu = & curl.exe -s -o NUL -w '%{http_code}' --max-time 60 -H 'Expect:' -X POST -H "Authorization: Bearer $t2" -F "file=@$big" "$BASE/api/v1/files/post-image" 2>&1
Check "超过 5MB 的图片被拒绝（返回 4xx）" ($bu -match '^4') "http=$bu"
Remove-Item -LiteralPath $big -Force -ErrorAction SilentlyContinue

# ------------------------------------------------------------- 汇总
Write-Output ""
Write-Output "================================================================"
Write-Output ("  联调契约测试：PASS = {0}   FAIL = {1}   提示 = {2}" -f $script:pass, $script:fail, $script:warn.Count)
Write-Output "================================================================"
if ($script:warn.Count -gt 0) {
    Write-Output "需要你决策的契约差异："
    $i = 1
    foreach ($w in $script:warn) { Write-Output ("  {0}. {1}" -f $i, $w); $i++ }
}
if ($script:fail -gt 0) { exit 1 } else { exit 0 }
