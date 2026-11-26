# =============================================================================
#  回声社区 · WebSocket 实时推送验证脚本（技术项 T16 / T17）
#
#  为什么单独写一个：.NET 的 ClientWebSocket 对响应头 Connection 校验过严，
#  会误报握手失败；这里用原始 TCP 自己实现 RFC 6455 客户端，能精确验证：
#    1) 握手返回 101 且 Sec-WebSocket-Accept 正确
#    2) 心跳 ping → pong
#    3) ★ A 的帖子被 B 回复后，A 的 WebSocket 连接能"立刻"收到推送（核心需求）
#    4) 推送消息体字段与文档一致（type/title/targetType/targetId 等）
#
#  运行：先启动后端，然后 & ([scriptblock]::Create((Get-Content .\verify-ws.ps1 -Raw -Encoding UTF8)))
# =============================================================================

[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)

# ---------------------------------------------------------------------------
# 端口从 application.yml 自动读取，避免脚本里的地址与配置漂移
# ---------------------------------------------------------------------------
$port = 8081
$yml = Join-Path (Get-Location) 'src\main\resources\application.yml'
if (Test-Path -LiteralPath $yml) {
    $cfg = Get-Content -LiteralPath $yml -Raw -Encoding UTF8
    if ($cfg -match 'SERVER_PORT:(\d+)') { $port = [int]$Matches[1] }
}
if ($env:SERVER_PORT) { $port = [int]$env:SERVER_PORT }
$BASE = "http://127.0.0.1:$port"
# 注意：不要用 $HOST —— 它是 PowerShell 的只读自动变量，赋值会直接报错
$WsHost = '127.0.0.1'
$WsPort = $port
Write-Output "后端地址（自动识别）：$BASE"
$TMP  = Join-Path $PWD '.verify-tmp'
New-Item -ItemType Directory -Force -Path $TMP | Out-Null

# 随机字节工具（RandomNumberGenerator.Fill 在部分运行时不支持，改用 Create().GetBytes）
$script:rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
function New-RandomBytes([int]$n) {
    $b = New-Object byte[] $n
    $script:rng.GetBytes($b)
    return ,$b
}

$script:pass = 0
$script:fail = 0
function Check($name, $condition, $detail) {
    if ($condition) { $script:pass++; Write-Output ("  [PASS] {0}" -f $name) }
    else { $script:fail++; Write-Output ("  [FAIL] {0}  -> {1}" -f $name, $detail) }
}

function Api($method, $path, $bodyObj, $token) {
    $out = Join-Path $TMP 'ws-resp.json'
    $a = @('-s','-o',$out,'-w','%{http_code}','-X',$method,'--max-time','20')
    if ($token) { $a += @('-H', "Authorization: Bearer $token") }
    if ($null -ne $bodyObj) {
        $bf = Join-Path $TMP 'ws-body.json'
        [IO.File]::WriteAllText($bf, ($bodyObj | ConvertTo-Json -Compress -Depth 6), [Text.UTF8Encoding]::new($false))
        $a += @('-H','Content-Type: application/json; charset=utf-8','--data-binary',"@$bf")
    }
    $code = & curl.exe @a "$BASE$path" 2>&1
    $text = if (Test-Path $out) { [IO.File]::ReadAllText($out, [Text.UTF8Encoding]::new($false)) } else { '' }
    $json = $null; try { $json = $text | ConvertFrom-Json } catch { }
    return [pscustomobject]@{ Http = [int]($code -join ''); Text = $text; J = $json }
}

# ---------------------------------------------------------------- 1. 准备两个用户
Write-Output "=== 1. 准备两个用户 ==="
$ua = "wsa$(Get-Random -Maximum 99999)"
$ub = "wsb$(Get-Random -Maximum 99999)"
Api 'POST' '/api/v1/auth/register' @{ username=$ua; password='123456'; confirmPassword='123456'; nickname="推A$ua" } $null | Out-Null
Api 'POST' '/api/v1/auth/register' @{ username=$ub; password='123456'; confirmPassword='123456'; nickname="推B$ub" } $null | Out-Null
$ta = (Api 'POST' '/api/v1/auth/login' @{ username=$ua; password='123456' } $null).J.data.token
$tb = (Api 'POST' '/api/v1/auth/login' @{ username=$ub; password='123456' } $null).J.data.token
Check "两个用户注册并登录成功" ($ta -and $tb) "ta=$([bool]$ta) tb=$([bool]$tb)"

# A 在已存在的吧（id=1）发一帖，供 B 回复
$postResp = Api 'POST' '/api/v1/posts' @{ boardId='1'; title="推送验证帖$ua"; content='这个帖子用于验证 WebSocket 实时推送是否真的立刻到达。' } $ta
$postId = $postResp.J.data
Check "A 发帖成功，拿到 postId" (-not [string]::IsNullOrEmpty($postId)) $postResp.Text

# ---------------------------------------------------------------- 2. 建 WebSocket 连接
Write-Output ""
Write-Output "=== 2. 建立 WebSocket 连接（原始 RFC6455）==="
$client = New-Object System.Net.Sockets.TcpClient
$client.Connect($WsHost, $WsPort)
$stream = $client.GetStream()
$stream.ReadTimeout = 12000

# 生成随机 Sec-WebSocket-Key
$keyBytes = New-RandomBytes 16
$wsKey = [Convert]::ToBase64String($keyBytes)

$handshake = "GET /ws?token=$ta HTTP/1.1`r`n" +
             "Host: ${WsHost}:${WsPort}`r`n" +
             "Upgrade: websocket`r`n" +
             "Connection: Upgrade`r`n" +
             "Sec-WebSocket-Key: $wsKey`r`n" +
             "Sec-WebSocket-Version: 13`r`n" +
             "Origin: http://${WsHost}:${WsPort}`r`n" +
             "`r`n"
$send = [Text.Encoding]::ASCII.GetBytes($handshake)
$stream.Write($send, 0, $send.Length)
$stream.Flush()

# 逐字节读响应头，直到 \r\n\r\n
$header = ''
while (-not $header.EndsWith("`r`n`r`n")) {
    $b = $stream.ReadByte()
    if ($b -lt 0) { break }
    $header += [char]$b
}
Check "握手返回 101 Switching Protocols" ($header -match 'HTTP/1\.1 101') ($header -replace "`r`n", ' | ')

# 校验 Sec-WebSocket-Accept（RFC6455: base64(sha1(key + GUID))）
$guid = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11'
$sha1 = [System.Security.Cryptography.SHA1]::Create()
$expected = [Convert]::ToBase64String($sha1.ComputeHash([Text.Encoding]::ASCII.GetBytes($wsKey + $guid)))
Check "Sec-WebSocket-Accept 计算正确" ($header -match [regex]::Escape($expected)) "期望 $expected"

# ---------------------------------------------------------------- 3. 心跳 ping/pong
Write-Output ""
Write-Output "=== 3. 心跳 ping → pong ==="

function Read-Exact([System.IO.Stream]$s, [int]$count) {
    $buf = New-Object byte[] $count
    $got = 0
    while ($got -lt $count) {
        $n = $s.Read($buf, $got, $count - $got)
        if ($n -le 0) { throw "连接已关闭" }
        $got += $n
    }
    return ,$buf
}

function Read-Frame([System.IO.Stream]$s) {
    $h = Read-Exact $s 2
    $opcode = $h[0] -band 0x0F
    $len = $h[1] -band 0x7F
    if ($len -eq 126) {
        $e = Read-Exact $s 2
        $len = ([int]$e[0] -shl 8) -bor [int]$e[1]
    } elseif ($len -eq 127) {
        $e = Read-Exact $s 8
        $len = 0
        for ($i = 0; $i -lt 8; $i++) { $len = ($len -shl 8) -bor [int]$e[$i] }
    }
    $payload = ''
    if ($len -gt 0) {
        $pb = Read-Exact $s $len
        $payload = [Text.Encoding]::UTF8.GetString($pb)
    }
    return [pscustomobject]@{ Opcode = $opcode; Payload = $payload }
}

function Send-Text([System.IO.Stream]$s, [string]$text) {
    $payload = [Text.Encoding]::UTF8.GetBytes($text)
    $mask = New-RandomBytes 4
    $frame = New-Object System.Collections.Generic.List[byte]
    $frame.Add([byte]0x81)
    if ($payload.Length -lt 126) {
        $frame.Add([byte](0x80 -bor $payload.Length))
    } else {
        $frame.Add([byte](0x80 -bor 126))
        $frame.Add([byte](($payload.Length -shr 8) -band 0xFF))
        $frame.Add([byte]($payload.Length -band 0xFF))
    }
    foreach ($m in $mask) { $frame.Add($m) }
    for ($i = 0; $i -lt $payload.Length; $i++) { $frame.Add([byte]($payload[$i] -bxor $mask[$i % 4])) }
    $arr = $frame.ToArray()
    $s.Write($arr, 0, $arr.Length)
    $s.Flush()
}

Send-Text $stream '{"type":"ping"}'
$pong = Read-Frame $stream
Check "收到 pong 心跳响应" ($pong.Opcode -eq 1 -and $pong.Payload -match 'pong') "opcode=$($pong.Opcode) payload=$($pong.Payload)"

# ---------------------------------------------------------------- 4. 核心：B 回复 → A 实时收到
Write-Output ""
Write-Output "=== 4. 核心验证：B 回复 A 的帖子，A 应立即收到推送 ==="
$reply = Api 'POST' "/api/v1/posts/$postId/replies" @{ content='来自 B 的回复，用于触发实时推送' } $tb
Check "B 回复成功" ($reply.Http -eq 200 -and $reply.J.code -eq 0) $reply.Text

$pushed = $null
$deadline = (Get-Date).AddSeconds(12)
while ((Get-Date) -lt $deadline) {
    try {
        $f = Read-Frame $stream
        if ($f.Opcode -eq 1 -and $f.Payload -match '"type"') { $pushed = $f.Payload; break }
        if ($f.Opcode -eq 8) { break }   # close
    } catch {
        break
    }
}

Check "A 的 WebSocket 连接收到了推送（无需轮询）" ($null -ne $pushed) "未收到任何消息帧"
if ($pushed) {
    Write-Output ("       收到消息体：" + $pushed)
    $msg = $pushed | ConvertFrom-Json
    Check "推送 type = 1（被回复）" ($msg.type -eq 1) "type=$($msg.type)"
    Check "推送 targetType = 1（帖子）" ($msg.targetType -eq 1) "targetType=$($msg.targetType)"
    Check "推送 targetId = 被回复的帖子 ID" ($msg.targetId -eq $postId) "targetId=$($msg.targetId) postId=$postId"
    Check "推送含 notificationId（供前端标记已读）" (-not [string]::IsNullOrEmpty($msg.notificationId)) $msg.notificationId
    Check "推送含 senderName（B 的昵称）" (-not [string]::IsNullOrEmpty($msg.senderName)) $msg.senderName
    Check "推送 createTime 为 yyyy-MM-dd HH:mm:ss 格式" ($msg.createTime -match '^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$') $msg.createTime
}

# ---------------------------------------------------------------- 5. 离线不丢消息
Write-Output ""
Write-Output "=== 5. 兜底验证：断线期间的通知可通过接口补全 ==="
try { $client.Close() } catch { }
Start-Sleep -Seconds 1

# A 已断线，B 再回复一次；这条消息推不出去，但必须已落库
Api 'POST' "/api/v1/posts/$postId/replies" @{ content='A 断线后的第二条回复' } $tb | Out-Null

$unread = Api 'GET' '/api/v1/notifications/unread-count' $null $ta
Check "A 重新查询未读数（断线期间的消息未丢失）" ($unread.J.data.count -ge 2) "未读数=$($unread.J.data.count)"

$list = Api 'GET' '/api/v1/notifications?page=1&size=10' $null $ta
Check "通知列表能查到断线期间的消息" ($list.J.data.total -ge 2) $list.Text

Write-Output ""
Write-Output "================================================================"
Write-Output ("  WebSocket 验证结果：PASS = {0}   FAIL = {1}" -f $script:pass, $script:fail)
Write-Output "================================================================"
if ($script:fail -gt 0) { exit 1 } else { exit 0 }
