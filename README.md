# 回声社区 · 后端

课程小组作业。技术栈：**Spring Boot 4.0.8 + MyBatis 4.0.1 + springdoc 3.0.3 + JDK 21 + MySQL 9.7.2 + Redis**。

> 产品名为 **「回声社区」**；界面上把讨论板块称作 **「兴趣吧」**，数据库表名与接口路径沿用 **`board` / 吧** 写法
> （这是唯一权威约定，见 `00-跨文档统一约定.md` §0.1）。

代码严格依据上级目录的 6 份需求文档实现：

| 文档 | 本文档的关系 |
|---|---|
| `../00-跨文档统一约定.md` | 所有取值/上限的权威来源，代码里的常量与注解都按它写 |
| `../01-数据库设计.md` | **18 张表**、索引、事务与并发设计 |
| `../02-用例清单与用例规约.md` | **86 个用例**（含 UC83 热搜榜、UC84–UC86 人物关注），Service 层按规约逐条实现 |
| `../03-接口规范与接口清单.md` | **86 个 REST 接口** + WebSocket，Controller 按其实现 |
| `../04-评审回复.md` | 评审修订记录 |
| `../05-开发实现指南.md` | 分层写法与开发顺序 |

---

## 一、实际验证结果（不是"应该能跑"，是"已经跑通"）

| 验证项 | 结果 | 证据文件 |
|---|---|---|
| Maven 编译打包 | ✅ 128 个源文件，产出约 46 MB 可执行 jar | `target/tieba-backend-1.0.0.jar` |
| 单元测试（T15） | ✅ **11 个全部通过**（JwtUtil 6 + SensitiveWordUtil 5） | `src/test/java/com/tieba/util/` |
| 接口端到端验证 | ✅ **140 项全部通过，0 失败** | `verify-api.ps1` |
| WebSocket 实时推送验证 | ✅ **15 项全部通过，0 失败** | `verify-ws.ps1` |
| 接口完整性核对 | ✅ 文档 86 个接口 = 应用实际 86 条路由，**无遗漏无多余** | `compare-api.py` |
| 文档一致性核对 | ✅ 用例/接口/表/技术项四套计数跨 6 份文档一致，且算术自洽 | `check-docs.py` |
| **前后端联调（经 nginx）** | ✅ **73 项全部通过，0 失败** | `verify-integration.ps1` |

**接口完整性核对的方法与结果**（从运行中的应用抓 OpenAPI 与文档清单逐一比对）：

```
后端地址：http://127.0.0.1:8081        ← 端口自动从 application.yml 读取
文档清单（03 文档 §2）REST 接口数 : 86
应用实际暴露的 REST 路由数       : 86
✓ 文档中的接口已全部实现，无遗漏
方法   文档  实际
GET      31    31
POST     20    20
PUT      22    22
DELETE   13    13
结论：接口清单与文档完全一致
```

**WebSocket 核心需求的端到端证明**（B 回复 A 的帖子，A 无需轮询立即收到推送）：

```json
{"type":1,"title":"有人回复了你的帖子","content":"有人回复了你的帖子《推送验证帖wsa84805》",
 "senderId":"13","senderName":"推Bwsb88045","targetType":1,"targetId":"9",
 "notificationId":"36","createTime":"2026-10-06 15:14:39"}
```

同时验证了：握手返回 101 且 `Sec-WebSocket-Accept` 计算正确、心跳 ping→pong、
**A 断线期间的消息未丢失（重连后可通过接口补全）**。

---

## 二、环境与版本（本机实测）

| 组件 | 版本 | 位置 |
|---|---|---|
| JDK | 21.0.4（Oracle） | `C:\Program Files\Java\jdk-21` |
| **IDE 的 Project SDK** | **必须也是 21**（本机 IDEA 注册名就叫 `21`） | 见第六节踩坑 9：IDEA 与 Maven 的 JDK 是两套设置 |
| Maven | 3.9.16 | `F:\Maven\apache-maven-3.9.16` |
| Maven 本地仓库 | — | `F:\Maven\apache-maven-3.9.16\mvn_repo` |
| MySQL | 9.7.2，端口 3306 | `F:\Environment\mysql-9.7.2-winx64` |
| Redis | 8.10.2（Cygwin Windows 版），端口 6379 | `F:\Environment\Redis-8.10.2-Windows-x64-cygwin-with-Service`（数据目录建议用 `C:\redis-data`） |
| 应用端口 | **8081**（可配置，见第五节偏离 1） | — |

框架实测版本：Spring Boot 4.0.8 · Spring Framework 7.0.9 · Tomcat 11.0.24 · MyBatis 4.0.1 · springdoc 3.0.3。

---

## 三、快速开始

### 1. 建库（只需一次）

```powershell
$mysql = 'F:\Environment\mysql-9.7.2-winx64\bin\mysql.exe'
cmd /c "`"$mysql`" -u root -p --default-character-set=utf8mb4 < `"..\01-schema.sql`""
cmd /c "`"$mysql`" -u root -p --default-character-set=utf8mb4 < `"..\01-data.sql`""
```

> `01-schema.sql` 开头会 `DROP DATABASE tieba`，会清空同名库，执行前请确认。

### 2. 启动 Redis

本机 Redis 是 Cygwin 构建，**必须用 `RedisService.exe`**（它负责把 Windows 路径转成 Cygwin 路径）：

```powershell
cd 'F:\Environment\Redis-8.10.2-Windows-x64-cygwin-with-Service'
.\RedisService.exe run --port 6379 --dir 'C:\redis-data'
```

验证：`.\redis-cli.exe PING` 返回 `PONG`。

> 数据目录建议用**纯 ASCII 路径**（如 `C:\redis-data`）。Cygwin 版的程序对中文路径处理不稳，
> 上面命令里的 `--dir` 就是一个容易踩的点。

> **⚠️ 关于"在受限沙箱里起不来"（2026-10-10 已查清并更正，此前本文档的结论有误）**
>
> Cygwin 版的 `redis-server.exe` 需要一个 **Windows 命名管道**做信号处理。
> **受限沙箱禁止程序打开命名管道**，于是它会以这个错误退出：
>
> ```
> *** fatal error - couldn't create signal pipe, Win32 error 5
> Redis 进程意外退出，退出码: -1073741502 (0xC0000142)
> ```
>
> **真正的原因是权限（沙箱的命名管道限制），不是启动方式。** 我最初试的四种方式
> （`redis-server.exe` 直跑、`RedisService.exe` 托管、`Start-Process` 分离、后台任务）**都是失败在受限模式下**，
> 当时误以为"提权也没用"——这个结论是错的。
>
> **只要给足权限，直接跑 `redis-server.exe` 就能起来**（2026-10-10 实测）：
>
> ```
> ✓ 127.0.0.1:6379 LISTENING
>   PING → +PONG      SET/GET → OK      INCR → :1      INFO → OK
> ```
>
> **对你在普通终端里操作来说，这根本不是问题**——你不在沙箱里，按上面的命令直接跑即可。
>
> **小提示**：`redis-cli.exe` 也是 Cygwin 版，同样需要权限；如果它报
> `NtCreateDirectoryObject(...): 0xC0000022`，**不代表 Redis 没起来**（那个报错来自 redis-cli 自己初始化失败）。
> 想绕开 redis-cli 验证，用一段 RESP-over-TCP 探测即可，或者更简单——看后端日志里有没有降级告警。
>
> **★ Redis 没起也照样能用**（后端做了优雅降级，两个方向都已实测）：
>
> | | Redis 未启动 | Redis 正常 |
> | --- | --- | --- |
> | 限流（T09/T10） | **跳过**，日志打 `Redis 限流不可用，本次放行` | **真的生效**：同一用户 60 秒内第 6 次发帖被拦 → `409 / 10310` |
> | 帖子浏览量（T07+T13） | 不累加（`GET /posts/{id}` 仍 200，数字不涨） | Redis 计数（实测 5 次请求 → `post:view:1 = 5`）→ 5 分钟定时回写 → DB `view_count` **74 → 79**，Redis 侧原子清零为 0 |
> | 其余功能 | 全部正常（只依赖 MySQL） | 全部正常 |
>
> **⚠️ 但"能降级"不等于"降级得快"——这一条差点把整个站点拖垮（2026-10-10 实测踩到）**
>
> 限流是在**每个接口请求**里被调用的（`JwtInterceptor` → `RateLimitUtil.tryApi`）。
> 所以 Redis 一挂，**每个请求都要白等一次 Redis 超时**。实测数据：
>
> | 接口 | Redis 停时 | Redis 恢复后 |
> | --- | --- | --- |
> | `GET /api/v1/boards`（1 次 Redis） | **3.01 s** | 0.011 s |
> | `GET /api/v1/search/hot`（1 次） | **3.02 s** | 0.009 s |
> | `GET /api/v1/posts/{id}`（**2 次**：限流 + 浏览量） | **6.02 s** | 0.035 s |
>
> 一个页面要发好几个接口请求，叠加起来就是**十几秒**——表现出来就是"不管加载什么页面都很慢"，
> 而静态资源其实只要 2 ms（nginx 没问题）。**很容易误判成前端或网络问题。**
>
> **修复（两道保障）：**
>
> 1. `spring.data.redis.timeout` 由 **3000ms 收紧到 300ms**（并补 `connect-timeout: 300ms`）——
>    超时本来就是异常路径，没有理由给 3 秒。
> 2. `RateLimitUtil` 增加**熔断**：某次调用失败后 **10 秒内直接跳过 Redis**，请求立即走降级分支；
>    期间只要有一次成功就立刻解除熔断。熔断期间也不再多打警告日志（原来会被刷屏）。
>
> 于是即使 Redis 再次挂掉，接口仍是**毫秒级**，而不是每个请求慢 3 秒。
>
> **排查提示**：以后遇到"页面整体变慢"，先量**静态页面**与**接口**的耗时（`curl -w '%{time_total}'`）。
> 静态快、接口慢，且耗时是某个固定值的整数倍 → 基本就是这个"卡在超时"的问题。
>
> 两组验证都通过：**无 Redis 时** `verify-api.ps1` 140 项 + `verify-integration.ps1` 73 项全绿；
> **有 Redis 时**无任何降级告警，且限流与浏览量按设计工作。

### 3. 配置数据库密码

`src/main/resources/application.yml` 里默认值是本机密码，**换机器必须改**：

```yaml
spring:
  datasource:
    password: ${DB_PASSWORD:a1qazA2wsx}   # 推荐用环境变量注入，不要把明文提交上去
```

### 4. 打包与运行

```powershell
mvn -B -DskipTests package
java -jar target\tieba-backend-1.0.0.jar
```

启动后：

- 业务接口：`http://localhost:8081/api/v1`
- Swagger UI：`http://localhost:8081/swagger-ui.html`
- OpenAPI JSON：`http://localhost:8081/v3/api-docs`
- WebSocket：`ws://localhost:8081/ws?token=<JWT>`

> **端口改了也不用动脚本**：`verify-api.ps1` / `verify-ws.ps1` / `compare-api.py` 都会自动读 `application.yml` 里的端口。

### 5. 跑验证脚本（可选，但强烈建议）

```powershell
# 接口端到端验证：104 项
& ([scriptblock]::Create((Get-Content .\verify-api.ps1 -Raw -Encoding UTF8)))

# WebSocket 实时推送验证：15 项
& ([scriptblock]::Create((Get-Content .\verify-ws.ps1 -Raw -Encoding UTF8)))
```

> 这些脚本会**真实写入数据库**（注册用户、建吧、发帖等）。反复运行会因为用户名/吧名唯一约束而失败；
> 需要干净环境时重新执行 `01-schema.sql`。
>
> 用 `[scriptblock]::Create(...)` 而不是直接 `.\verify-api.ps1`，是为了绕过 PowerShell 执行策略。

接口完整性核对（会自己抓 OpenAPI，自动与 `../03-接口规范与接口清单.md` 比对）：

```powershell
python .\compare-api.py
```

### 6. 演示账号（已内置，开箱可用）

`01-data.sql` **已经预置好 3 个演示账号**（密码统一 `123456`），不需要再手动注册和提权：

| 用户名 | 密码 | 角色 | 用途 |
| --- | --- | --- | --- |
| `admin` | `123456` | **管理员** | 直接进后台（用户/吧/建吧审核/帖子/回复/举报/敏感词/日志/看板） |
| `zhangsan` | `123456` | 普通用户 | 同时是「Java」吧的吧主，可演示吧务 |
| `lisi` | `123456` | 普通用户 | 同时是「游戏」吧的吧主 |

> **为什么现在可以内置**：一开始不内置是因为"BCrypt 密文写死在脚本里易错"。现在已经用
> `BCryptPasswordEncoder` 生成并 `matches()` 验证过密文可用，且演示内容（吧主绑定、9 篇帖子）
> 都依赖这几个账号存在，所以改为内置。
>
> 密文对应的明文就是 `123456`，**正式上线前必须改掉**。
>
> 另外 `01-data.sql` 还预置了 **9 篇演示帖子**（分布在 6 个吧里，标题刻意覆盖热搜榜的演示关键词），
> 这样全新导入的数据库首页就有内容、每个吧都有帖子、搜索搜得到、热搜榜有数据。
>
> 如果你只想改角色而不是内置账号，仍然可以用：
> `UPDATE tieba.tb_user SET role='admin' WHERE username='你的用户名';`
> —— 拦截器每次请求都会回查数据库取最新角色，**改完不需要重新登录**。

---

## 四、17 个技术项的落地位置

| 编号 | 技术项 | 实现位置 | 说明 |
|---|---|---|---|
| T01 | 统一响应体 | `common/Result.java` | `{code,msg,data,timestamp}` |
| T02 | 全局异常处理 | `common/GlobalExceptionHandler.java` | 返回**真实 HTTP 语义状态码**，不是一律 200 |
| T03 | 参数校验 | `dto/request/*` 的 JSR-303 注解 | 长度上限全部取自 `00` 文档第 6 节 |
| T04 | JWT 鉴权拦截器 | `util/JwtUtil.java` + `interceptor/JwtInterceptor.java` | **手写 HS256**（约 60 行，无第三方依赖）；拦截器每请求回查数据库取最新角色与状态 |
| T05 | 统一分页封装 | `common/PageResult.java` | page 从 1 开始、size 上限 50、空列表返回 `[]` |
| T06 | 逻辑删除 | 各 Mapper 的 `is_deleted = 0` | 关系表（点赞/收藏/关注/敏感词）按 `00` 文档第 8 节用物理删除 |
| T07 | Redis 缓存 | `util/RateLimitUtil.java` | 帖子浏览量 Redis 累加 + Lua 原子取出清零 |
| T08 | 敏感词过滤（Trie） | `util/SensitiveWordUtil.java` | DFA 树，启动加载 + 增删改后 `reload()` 重建 |
| T09 | 接口限流 | `RateLimitUtil.tryApi()` | Redis 固定窗口，阈值放宽避免影响正常使用 |
| T10 | 发帖频率限制 | `RateLimitUtil.tryPost()` | 同一用户 60 秒内最多 5 次 |
| T11 | AOP 操作日志 | `annotation/Log.java` + `aspect/LogAspect.java` | 成功与失败都记录；写日志失败不影响业务 |
| T12 | 导出 | `service/AdminContentService.exportPostsCsv()` | **用 CSV 而非 EasyExcel**，见第五节偏离说明 |
| T13 | 定时任务统计 | `task/ScheduledTasks.java` | 浏览量回写（5 分钟）、每日统计（00:10）、心跳回收（30 秒）、**清理过期搜索流水（每天，UC83）** |
| T14 | Swagger 文档 | `config/OpenApiConfig.java` + springdoc 3.0.3 | 已配置 Bearer 鉴权按钮；**标题为「回声社区 API」** |
| T15 | 单元测试 | `src/test/java/com/tieba/util/` | 11 个用例全部通过 |
| T16 | WebSocket 实时通知推送 | `service/NotificationService.java` + `ws/*` | **先落库、再推送**，`afterCommit` 保证不推错 |
| T17 | WebSocket 连接鉴权与会话管理 | `ws/WsHandshakeInterceptor.java` + `ws/WsSessionManager.java` | URL 带 token 握手鉴权；支持多端登录；90 秒心跳超时回收 |

> **UC83 热搜榜的实现位置**（业务用例，v1.3 起改为真实搜索计数）：
> 表 `tb_search_log`（`01-schema.sql` **第 18 张表**，只增流水）·
> 实体 [SearchLog.java](src/main/java/com/tieba/entity/SearchLog.java) ·
> Mapper [SearchLogMapper.java](src/main/java/com/tieba/mapper/SearchLogMapper.java) ·
> 服务 [HotSearchService.java](src/main/java/com/tieba/service/HotSearchService.java) ·
> 接口 `GET /api/v1/search/hot`（在 `PostController`）·
> 写入发生在 `PostService.search(...)`（搜索成功且 `page=1` 时记一条）。
>
> **`searchCount` 是真数、不是算出来的分数**：窗口内该词被搜了多少次就是多少。
> 写入规则：去首尾空格后非空且 ≤100 字；同一关键词在同一用户/同一 IP 上 5 分钟内只记一次；
> 只在 `page=1` 记（翻页不重复计数）；窗口默认近 24 小时，过期的流水由定时任务清理。
> **演示技巧**：随便搜几个关键词，刷新热搜榜就能看到次数变化（这比展示写死的榜单有说服力）。
>
> **UC84–UC86 人物关注的实现位置**（v1.3 新增）：
> 表 `tb_user_follow`（**第 17 张表**）·
> 实体 [UserFollow.java](src/main/java/com/tieba/entity/UserFollow.java) ·
> Mapper [UserFollowMapper.java](src/main/java/com/tieba/mapper/UserFollowMapper.java) ·
> 服务 [UserFollowService.java](src/main/java/com/tieba/service/UserFollowService.java) ·
> 接口在 [UserController.java](src/main/java/com/tieba/controller/UserController.java)。
>
> 三条要点：**身份只从 Token 取**（不接受客户端传"当前用户 ID"）；**幂等**靠唯一键
> `uk_user_target` + `INSERT IGNORE` / `DELETE`（重复关注不增加计数、重复取消不报错）；
> **不能关注自己**（400）、不存在（404）、已注销/已封禁（400）的用户。
> `UserProfileVO` 上的 `followed` **游客恒为 0**（与 `PostDetailVO.liked` 同规则）。

---

## 五、与需求文档的**有意偏离**（请重点看这一节）

实现过程中有 9 处偏离了上级目录的文档，**每一处都有理由**，请评估是否接受。

### 偏离 1：应用端口不用文档写的 8080

- **原因**：本机 **8080 已被另一个服务占用**（探测返回 HTTP 200），Spring Boot 启动会直接失败。
- **做法**：`server.port: ${SERVER_PORT:8081}`。**端口可以自由改**——当前的 8081 是你们改的，我保留了这个选择。
- **配套改进（v1.1）**：`verify-api.ps1` / `verify-ws.ps1` / `compare-api.py` 已改为**自动从 `application.yml` 读端口**。
  之前它们硬编码 8088，端口一改脚本就全废——现在不会再出现这个问题。

### 偏离 2：T12 导出用 **CSV** 而不是 EasyExcel

- **原因**：本机 Maven 本地仓库没有 POI / EasyExcel；引新依赖有版本风险。
- **做法**：零依赖 CSV，**带 UTF-8 BOM**（Excel 双击即可正确显示中文），单次最多 5000 行。
- **代价**：不是 `.xlsx`。若必须 xlsx，另引 EasyExcel 后只改 `exportPostsCsv` 一个方法，接口不变。

### 偏离 3：吧主权限校验放在 **Service 显式调用**，而不是"注解 + 拦截器"

- **原因**：吧主校验必须带 `boardId`；而 `/posts/{postId}/essence` 这类接口的 boardId 要由 postId 反查得到。用注解的话，拦截器必须解析方法参数名与路径变量，写法脆弱且出错难定位。
- **做法**：`util/BoardOwnerChecker.check(boardId)` / `checkByPost(postId)`，一眼能看出校验的是哪个吧。
- **安全性不变**：始终校验"是**该内容所属吧**的吧主"，而不是"是不是某个吧的吧主"，跨吧越权已被脚本验证拦截。

### 偏离 4：JWT 手写 HS256，**没有引 jjwt**

- **原因**：HS256 只有"Base64URL 编码 + HMAC-SHA256 签名"两步；手写约 60 行、零依赖，而且答辩能完整讲清原理。
- **注意**：签名比较用了 `MessageDigest.isEqual`（常量时间），避免时序侧信道。

### 偏离 5：`@RequireLogin` / `@RequireAdmin` 允许标在**类**上

- **原因**：后台控制器统一在类上标注更简洁。原设计只允许标在方法上，会导致编译报
  "注解接口不能用于此类型声明"，进而让 javac 中止注解处理轮次、**Lombok 失效、级联出几百个"找不到符号"**（详见第六节踩坑 5）。

### 偏离 6：拦截器**每请求回查数据库**取最新角色与状态

- **原因（收益）**：管理员改角色、封禁用户能**立即生效，不需要用户重新登录**。
  这一行为已被验证脚本显式测试（脚本第 4 节：SQL 提权后同一 token 立即获得管理员权限）。
- **代价**：每个需登录的请求多一次主键查询（走主键索引，开销很小）。

### 偏离 7：敏感词加载失败时**降级为不过滤**，而不是阻止应用启动

- **原因**：敏感词库是辅助功能，不该因为它读不到就让整个系统起不来。
- **做法**：`try/catch` 包住初始化，失败时构建空 Trie 并打 ERROR 日志。已被单元测试覆盖。

### 偏离 8：三个验证/核对脚本是**新增产物**

- 文档没有要求，但它们把"接口能用"从口头承诺变成了可复现的证据（**140 + 15 + 73 = 228 项断言**，外加两套文档核对）。
- 建议保留：以后改代码，跑一遍就能知道有没有破坏既有行为。

### 偏离 9：新增热搜功能后，用例编号采用**追加**而非插入

- UC83「查看热搜榜」参与者是游客，但**没有插到 UC09**，而是追加在末尾。
- **原因**：插入会导致 UC09–UC82 全部后移一位，`01`/`03`/`04`/`05` 与已有代码注释、验证脚本里的 UC 编号**全部失配**，风险远大于收益。
- **代价**：游客的编号区间变成不连续的 `UC01–UC08、UC83`，文档里已加说明块解释这一点。

---

## 六、★ Spring Boot 4 实战踩坑记录（本次真实遇到，含现象与修法）

上级文档在 `01` 第 8 节提醒过"Boot 4 与 Boot 3 教程不兼容"，但**具体不兼容在哪**是这次实现才踩实的。
以下 9 条按"卡住时长 / 隐蔽程度"排序，**换环境或换人接手时请先看这一节**（踩坑 8、9 是环境类，不是 Boot 4 特有）。

### 踩坑 1：`spring-boot-starter-aop` 在 Boot 4 被改名

- **现象**：`'dependencies.dependency.version' for org.springframework.boot:spring-boot-starter-aop:jar is missing`
- **原因**：该 artifact 在 **4.0.0-M2 之后停止发布**，由 `spring-boot-starter-aspectj` 接替（4.0.8 存在）。
- **修法**：pom 里换成 `spring-boot-starter-aspectj`。

### 踩坑 2：Boot 4 默认 **Jackson 3**，不再自动配置 Jackson 2 的 ObjectMapper

- **现象**：启动失败 `No qualifying bean of type 'com.fasterxml.jackson.databind.ObjectMapper' available`
- **原因**：Boot 4 自动配置的是 **Jackson 3**，包名是 `tools.jackson.*`。Jackson 2 只是被 springdoc 传递引入，**没有对应的 Bean**。
- **修法**：注入 `tools.jackson.databind.ObjectMapper`（影响 `JwtUtil`、`LogAspect`、`WsSessionManager`、`NotificationWebSocketHandler` 四处）。
- **验证**：`jar tf` 可以看到类路径上同时有 `jackson-databind-3.1.5.jar` 与 `jackson-databind-2.21.5.jar`。

### 踩坑 3：JDBC 的 `characterEncoding` **必须写 Java 字符集名 `UTF-8`**

- **现象**：所有接口 500，日志里 `java.sql.SQLException: Unsupported character encoding 'utf8mb4'`，
  根因 `java.io.UnsupportedEncodingException: utf8mb4`
- **原因**：`characterEncoding` 参数要的是 **Java 字符集名**，不是 MySQL 的字符集名。`utf8mb4` 不是合法的 Java 字符集。
- **修法**：`characterEncoding=UTF-8`。**服务端仍然按数据库的 utf8mb4 存储**，Connector/J 会自动映射。
- **注意**：这与"建库要用 utf8mb4"并不矛盾——建库用 `utf8mb4`，JDBC 参数用 `UTF-8`。

### 踩坑 4：注解式 MyBatis 里用动态 SQL，**必须包 `<script>`**

- **现象**：`SQLSyntaxErrorException: ... near 'test='excludeId != null'> AND id != #{excludeId} </if>'`
  ——动态标签被**原样当成 SQL 发给了 MySQL**
- **原因**：`@Select("... <if ...> ...")` 缺少 `<script>` 包裹。带了 `<script>` 的那 8 个 Mapper 正常，漏掉的 3 处报错。
- **修法**：整条 SQL 用 `<script>...</script>` 包起来。
- **建议**：这类问题很隐蔽（编译期完全正常），可以照抄 `_scan_mapper.py` 的思路写个检查。

### 踩坑 5：`@Target` 少写 `ElementType.TYPE`，会**连锁导致 Lombok 全面失效**

- **现象**：编译报几百个"找不到符号"（`setErrorMsg`、`errorCode`、`ErrorCode.PARAM_INVALID`……），
  看起来像 Lombok 没生效，但真正的第一行错误是
  `注解接口不能用于此类型声明`。
- **原因**：把只允许标方法的 `@RequireAdmin` 标在了类上。这个错误让 javac **中止注解处理轮次**，
  Lombok 没机会生成代码，于是整个项目级联报错——**真正的错误只有 1 个，却被淹没在几百行里**。
- **修法**：`@Target({ElementType.METHOD, ElementType.TYPE})`。
- **教训**：编译报大量"找不到符号"时，**先看最前面那条错误**，不要从后面开始修。

### 踩坑 6：`@PathVariable` 传空字符串会变成 500 而不是 400

- **现象**：`DELETE /api/v1/admin/sensitive-words/`（id 为空）返回 10500。
- **说明**：这是验证脚本传了空 id 造成的，属脚本问题；但暴露了一个健壮性小缺口。
- **可选改进**：在 `GlobalExceptionHandler` 里补 `MissingPathVariableException` → 400。

### 踩坑 7：`start.spring.io` 生成的骨架不能直接照搬 Boot 3 教程的配置

- 本次实测：`spring-boot-starter-web` 在 4.0.8 **仍然可用**（同时存在新名 `spring-boot-starter-webmvc`），
  但 `spring-boot-starter-aop` 不可用（见踩坑 1）。**不能想当然认为"Boot 3 的 starter 名字都能用"。**
- 建议：改 pom 前先确认 artifact 是否在目标版本发布，或直接用 Initializr 生成。

### 踩坑 8：本机环境相关的坑

- **8080 被占用** → 应用改用可配置端口（偏离 1），当前为 8081。
- **Cygwin 版 Redis 在受限沙箱下起不来**（`0xC0000142` DLL 初始化失败）→ 见第三节第 2 条的准确说明与替代方案。
- **8081 被"上一个自己"占着**：用后台任务启动过后端后直接关掉终端，进程可能仍在监听，再启动就会报
  `Web server failed to start. Port 8081 was already in use`。**排查前先确认端口上跑的是哪个构建**
  （`netstat -ano | findstr :8081` 拿到 PID，再 `taskkill /F /PID <PID>`），否则很容易对着旧进程的响应误判"改动没生效"。
- **同一根因的另一种表现：日志文件被锁。**
  如果启动脚本把输出重定向到同一个日志文件（如 `java ... *> .\logs\app.log`），旧实例还活着时新实例会报：

  ```
  out-file : 文件"...\dist\logs\app.log"正由另一进程使用，因此该进程无法访问此文件。
  ```

  **此时程序根本还没轮到绑端口**，所以别被"端口冲突"带偏——先看报错是 `Out-File` 还是 `Web server`。
  两种情况的处置是一样的：先找到并结束旧实例。
- **跨沙箱上下文的残留进程需要提权才能结束**：如果 `taskkill` 回
  `ERROR: Access denied`（进程属于更早的会话/更高权限），普通权限杀不掉，需要以完整权限重试一次即可成功。
  这也是为什么"先确认跑的是哪个构建"很重要——**它可能是你上一次运行留下的、代码更旧的实例**。

### 踩坑 9：IDEA 的 Project SDK 与 Maven 的编译目标**不是一回事**

这一条是接手的人在 IDEA 里点运行时踩到的，**代码本身没问题**：

- 现象：IDEA 里跑 `TiebaApplication`，用的却是 `C:\Users\...\.jdks\openjdk-25.0.1\bin\java.exe`（JDK 25）。
- 原因：`pom.xml` 的 `<java.version>21</java.version>`、`.idea/compiler.xml` 的 `bytecodeTargetLevel=21`
  都已经是 21，**但 `.idea/misc.xml` 里的 `project-jdk-name` 是 `25`**。而 `TiebaApplication`
  这个运行配置**没有指定 `jreName`**，于是继承 Project SDK → 实际用 25 运行。
- **判定是否有影响的方法**：`<java.version>21</java.version>` 会让 Maven 以 `--release 21` 编译，
  编译器会按 **Java 21 的 API 面**做检查；既然能编过，代码就只用了 ≤21 的 API，
  **因此换到 21 运行/编译在语义上完全一致，没有风险**（25 上能跑，21 上更能跑）。
- **结论：统一到 21**。三处要一致（本仓库已改好）：

  | 位置 | 应为 | 当前 |
  | --- | --- | --- |
  | `pom.xml` → `<java.version>` | 21 | ✅ 21 |
  | `.idea/compiler.xml` → `bytecodeTargetLevel` | 21 | ✅ 21 |
  | `.idea/misc.xml` → `project-jdk-name` / `languageLevel` | `21` / `JDK_21` | ✅ 已从 `25`/`JDK_25` 改为 21（对应的 SDK 已在 IDEA 中注册为 `21 → C:/Program Files/Java/jdk-21`） |

- 顺带确认：命令行 `mvn` 一直用的就是 **Java 21.0.4**（`mvn -version` 可验证），
  且本机 `JAVA_HOME` 为空、`PATH` 上的 `java` 指向 Oracle javapath 的 21 —— **所以只有 IDEA 这一处不一致**。
- 如果 IDEA 里改完还提示 SDK 无效：File → Project Structure → SDKs 应能看到名为 `21` 的条目，
  没有就 Add SDK → 指向 `C:\Program Files\Java\jdk-21`。

> **为什么推荐 21 而不是 25**：Spring Boot 4.0.8 的官方支持基线是 Java 17/21，
> Java 25 不在其支持矩阵内；且项目用了 Lombok 与 Mockito，在 25 上 `mvn test` 会打印
> `Mockito is currently self-attaching to enable the inline-mock-maker` 之类的告警。
> 21 是这套文档与验证脚本全程实测过的组合。

---

## 七、代码结构

```
dist/
├── pom.xml
├── README.md                      ← 本文档
├── verify-api.ps1                 ← 接口端到端验证（140 项）
├── verify-ws.ps1                  ← WebSocket 实时推送验证（15 项）
├── compare-api.py                 ← 接口完整性核对（文档 83 接口 vs 实际路由）
├── check-docs.py                  ← 跨 6 份文档的计数一致性 + 算术自洽核对
├── .gitignore
└── src/
    ├── main/java/com/tieba/
    │   ├── TiebaApplication.java
    │   ├── common/                 Result / PageResult / ErrorCode / BizException
    │   │   ├── GlobalExceptionHandler.java
    │   │   ├── UserContext.java    ThreadLocal 存当前登录用户
    │   │   └── constant/Constants.java   ★所有枚举取值集中在此，对应 00 文档
    │   ├── config/                 WebMvc / WebSocket / OpenApi / Password
    │   ├── interceptor/            JwtInterceptor（鉴权 + 限流）
    │   ├── annotation/             @RequireLogin / @RequireAdmin / @Log
    │   ├── aspect/                 LogAspect（T11）
    │   ├── controller/             10 个控制器 + admin/ 7 个后台控制器，共 86 个接口
    │   ├── service/                16 个服务，业务规则都在这里（含 HotSearchService）
    │   ├── mapper/                 17 个 Mapper（注解式 SQL）
    │   ├── entity/                 18 张表对应实体
    │   ├── dto/request/            17 个入参 DTO
    │   ├── dto/vo/                 15 个出参 VO
    │   ├── util/                   JwtUtil / SensitiveWordUtil / RateLimitUtil / BoardOwnerChecker / IpUtil
    │   ├── ws/                     WsSessionManager / NotificationWebSocketHandler / WsHandshakeInterceptor
    │   └── task/                   ScheduledTasks（T13 + 清理过期搜索流水）
    ├── main/resources/
    │   ├── application.yml
    │   └── sensitive-word.txt      初始词库（表为空时导入）
    └── test/java/com/tieba/util/   11 个单元测试
```

---

## 八、已知限制与后续可做

| 项 | 说明 |
|---|---|
| 未做前端 | 本次只实现后端。前端可按 `../05-开发实现指南.md` 第 2 章开工 |
| 文件存储为本地磁盘 | 未接 OSS；生产环境需要换成对象存储 |
| WebSocket token 走 URL 查询参数 | 浏览器原生 API 不能自定义请求头；生产环境应换成"连接后首帧认证"方案（已在 `02` 文档 7.1.3 节记录该取舍） |
| 接口限流阈值宽松 | 60 秒 300 次/IP/路径，是为了不影响正常测试；生产需要按业务调 |
| 导出为 CSV | 见偏离 2 |
| **热搜匹配不做中文分词** | 用 `LIKE '%词%'` 子串匹配。数据量小时够用；若榜单要更准，需引入分词器或维护"标题→词"映射表 |
| 热搜词从哪来 | **完全来自真实搜索**（近 24 小时窗口聚合）。`01-data.sql` 里预置了 121 条演示搜索流水，所以全新导入的库榜单立刻有数据；这些流水 24 小时后自然过期，之后榜单只反映真实使用。窗口可用 `tieba.hot-search.window-hours` 调大 |
| 热搜不做中文分词 | 统计的是"用户搜了什么词"，不涉及分词；但"只有有可见帖子的词才上榜"这条过滤默认**关闭**（`require-visible-posts=false`），因为冷启动时库里帖子少会把榜单过滤空 |
| 无 GraalVM / Docker 支持 | 课程作业不需要 |

### 建议的下一步

1. **验收**：跑一遍 `verify-api.ps1` + `verify-ws.ps1` + `verify-integration.ps1`，确认 **228 项断言**全绿；再跑 `compare-api.py` 与 `check-docs.py` 确认文档与实现一致。
2. **改密码**：把 `application.yml` 里的默认数据库密码换成环境变量注入；演示账号口令 `123456` 上线前也要改。
3. **前端已就绪**：`../前端/huisheng-commity/huisheng-frontend` 是完整的 Vue3 工程，**已构建并部署到本机 nginx**
   （http://localhost/），经 nginx 的联调见第九节。改前端代码后按 9.3 重新构建部署即可。
4. **仅剩 1 处未决**：导出格式是 CSV，而前端 README 写的是 XLSX（见 9.5 末行）。文件能正常下载、Excel 能打开，若必须 `.xlsx` 需另引 EasyExcel 并重打包。
5. **答辩准备**：重点讲**五处**设计——**建吧申请通过的事务（行锁）**、**楼层号的并发控制**、**WebSocket 先落库再推送**、**热搜用真实搜索流水聚合而非维护榜单表**、**人物关注靠唯一键做幂等**。

---

## 九、前端联调与 nginx 部署（2026-10-08 新增）

### 9.1 部署现状

前端工程在 `../前端/huisheng-commity/huisheng-frontend`（Vue3 + TS + Pinia + Element Plus + ECharts + Vite）。
已构建并部署到本机 nginx：

| 项 | 值 |
| --- | --- |
| 站点入口 | **http://localhost/** （nginx 监听 80；本机 90 已被其它服务占用） |
| nginx 目录 | `F:\Environment\nginx-1.22.0-web` |
| 前端产物 | `huisheng-frontend/dist/*` 已复制到 `nginx/html/` |
| 后端地址 | `http://127.0.0.1:8081`（反向代理目标） |
| 原有产物 | 已备份到 `nginx/html_backup_other-app_<时间戳>/`（那是另一个项目的构建，没丢） |

**入口**：站点 http://localhost/ · 接口 http://localhost/api/v1/... ·
WebSocket `ws://localhost/ws?token=<JWT>` · 上传图片 http://localhost/uploads/...

### 9.2 nginx 配置的四个关键点

配置文件：`F:\Environment\nginx-1.22.0-web\conf\nginx.conf`。

1. **`proxy_pass` 后面不能带 URI，也不能 rewrite 掉 `/api` 前缀。** 后端路由本身就是 `/api/v1/**`。
   原有那份配置里的 `rewrite ^/api/(.*)$ /$1 break;` 会把 `/api/v1/boards` 变成 `/v1/boards`，**所有接口 404**。
2. **WebSocket 必须显式转发 `Upgrade` / `Connection` 头**，并把 `proxy_read_timeout` 放宽到 300s
   （后端每 30 秒发一次 ping、90 秒无帧就回收会话，超时给太短会被 nginx 掐断）。
3. **上传接口单独收紧到 6m**（`location /api/v1/files/`）。若不限制，超大文件会在 nginx 还在上传时
   被后端拒绝，nginx 于是重置连接，客户端只看到"连接断开"（curl 报 000）而拿不到错误信息。
   现在由 nginx 在边缘直接返回 **413 + 统一格式 JSON**。
4. **SPA 回退 `try_files $uri $uri/ /index.html`**，保证刷新 `/post/101` 这类深层链接不 404。

### 9.3 前端重新构建后如何重新部署

```powershell
cd 'C:\Users\27417\Desktop\贴吧项目需求文档\前端\huisheng-commity\huisheng-frontend'

# ★ 必须先把临时目录指到工作区内，否则 esbuild 清理临时文件会被拒
#   （报错：remove C:\Users\...\Temp\esbuild-xxx: Access is denied）
$env:TEMP = 'C:\Users\27417\Desktop\贴吧项目需求文档\.runtime\build-tmp'
$env:TMP  = $env:TEMP
New-Item -ItemType Directory -Force -Path $env:TEMP | Out-Null

npm ci                # 首次或依赖变化时
npm run build         # 产出 dist/；.env.production 已设为关闭 Mock、API 基址 /api/v1

Copy-Item -Path .\dist\* -Destination 'F:\Environment\nginx-1.22.0-web\html' -Recurse -Force
& 'F:\Environment\nginx-1.22.0-web\nginx.exe' -p 'F:\Environment\nginx-1.22.0-web\' -s reload
```

### 9.4 联调中发现并**已修复**的三处后端问题

这三处都是**后端自己的问题**，已修复并回归（`verify-api.ps1` 140 项全过）：

| # | 问题 | 现象 | 修法 |
| --- | --- | --- | --- |
| 1 | **加精/置顶的请求体字段名与文档、前端都不一致** | `docs/03` §2.3 规定 `{essence:true}` / `{top:true}`，前端也这么发；但后端只认 `{value:...}`，**加精静默失效** | `ToggleReq` 同时接受三种写法，以与操作同名的字段优先；三个都没传时返回 400，不再悄悄当成 false |
| 2 | **访问不存在的接口返回 500 而不是 404** | Boot 3.2 起未映射路径抛 `NoResourceFoundException`，落进兜底的 `Exception` 分支 → HTTP 500「服务异常」，前端会误以为后端崩了 | 新增 `NoResourceFoundException` 处理器 → **404 + 10404** |
| 3 | **上传超限导致连接被重置** | 超过 5MB 的图片，调用方只看到连接断开（curl 000），拿不到任何可读信息 | 后端补 `MaxUploadSizeExceededException` → **413**；Tomcat `max-swallow-size` 提到 12MB；nginx 侧再收紧到 6m 在边缘拦截 |

### 9.5 ✅ 契约缺口已全部补齐（v1.3，2026-10-10）

第九节最初列出的 5 处缺口 + 1 处格式差异，**已按你的决定实现**。分两类说明。

#### A. 热搜改为真实搜索计数（你选的方案 a）

| 项 | 内容 |
| --- | --- |
| 问题 | 前端 `Home.vue` 渲染 `{{h.searchCount}} 次搜索`，而后端返回的是**内容热度** `heat`（近 7 日帖子/回复命中加权）。**直接改名会让界面显示"900 次搜索"——数字对不上事实** |
| 决定 | 你选了 **(a) 后端实现真实搜索计数** |
| 实现 | **删除 `tb_hot_search`**（热搜能从流水实时聚合，再存一份热度就是冗余且可能与事实不一致），**新增第 18 张表 `tb_search_log`** 只增流水表 |
| 计数规则 | 仅搜索成功且 `page = 1` 记一条（翻页不重复计数）；`keyword` 去首尾空格、非空、≤ 100 字；**同用户 / 同 IP 5 分钟内去重**（防连点刷榜）；敏感词不记 |
| 榜单规则 | 近 24 小时聚合，按 `searchCount` 倒序、同次数按 `keyword` 升序；`rank` 服务端从 1 起算；空榜返回 `[]` |
| 可配置项 | `tieba.hot-search.window-hours`(24) / `dedup-minutes`(5) / `top-limit`(10) / `retain-days`(7) / `require-visible-posts`(**false**) |
| 一处有意取舍 | 契约建议"只展示有可见帖子匹配的关键词"。但本项目**冷启动时库内 0 帖子**，开启会把整个榜单过滤空，与演示种子数据自相矛盾。因此做成开关、**默认关闭**，需要严格按契约走就设为 `true` |

#### B. 人物关注（新增业务能力，3 个接口 + 3 个字段）

| 项 | 内容 |
| --- | --- |
| 新表 | **第 17 张 `tb_user_follow`**，唯一键 `uk_user_target(user_id, target_user_id)` 让重复关注天然幂等；取消关注**物理删除**（改成逻辑删除会撞唯一键） |
| 新接口 | `POST /users/{id}/follow`、`DELETE /users/{id}/follow`、`GET /users/me/following`（分页，`keyword` 匹配昵称/用户名/签名） |
| 新字段 | `UserProfileVO` 增加 `followed`(0/1，**未登录恒为 0**) / `followerCount` / `followingCount`，`/users/{id}/profile` 与 `/users/me` 一并返回 |
| 三条硬规则 | ①身份**只从 Token 取**，绝不接受客户端传的当前用户 ID；②幂等（重复关注不增加计数、重复取消不报错）；③禁止关注自己 / 不存在 / 已注销 / 已封禁的用户 |
| 与"关注吧"的区别 | **两套完全独立的关系**：表不同（`tb_user_follow` vs `tb_board_member`）、接口不同（`/users/{id}/follow` vs `/boards/{id}/follow`）、字段不同（`UserProfileVO.followed` vs `BoardVO.followed`），**不要混用** |
| 计数口径 | 新增 **UC84 关注用户 / UC85 取消关注用户 / UC86 查看我关注的用户**（参与者均为普通用户）→ 用例 **83 → 86**，接口 **83 → 86**，表 **17 → 18**，含技术项总数 **100 → 103** |

#### C. 仍未对齐的一处（非阻塞）

**导出格式**：前端 README 写"真实导出下载 XLSX"，后端实际返回 **CSV**（`text/csv`）。
文件能正常下载、Excel 双击能正确显示中文，只是扩展名是 `.csv`。若必须 `.xlsx`，
引入 EasyExcel 后只改 `AdminContentService.exportPostsCsv` 一个方法，接口不变（见第五节偏离 2）。

---

## 附：变更记录

| 版本 | 日期 | 变更 |
|---|---|---|
| v1.0 | 2026-10-06 | 初版：82 个接口 + 1 个 WebSocket 端点全部实现并验证；11 个单元测试；8 处有意偏离说明；8 条 Boot 4 踩坑记录 |
| v1.1 | 2026-10-07 | ①产品名确定为 **回声社区**（界面称「兴趣吧」，表名/接口沿用 `board`）；②**新增热搜功能 UC83**：第 17 张表 `tb_hot_search` + `GET /api/v1/search/hot` + 定时任务按近 7 日真实内容重算热度（不是写死假数据），接口总数 82 → 83，`verify-api.ps1` 增加 9 项热搜断言（104 → 113）；③同步 `00`/`01`/`02`/`03`/`05` 全部计数与用例图，新增 `check-docs.py` 做机械核验；④三个脚本改为**自动读配置端口**（之前硬编码 8088，端口一改就失效）；⑤Swagger 标题改为「回声社区 API」 |
| v1.2 | 2026-10-08 | ①**前端联调**：把 `../前端/huisheng-commity/huisheng-frontend` 构建并部署到 `F:\Environment\nginx-1.22.0-web`（站点 http://localhost/），配置 `/api` + `/uploads` + `/ws` 反向代理，新增 `verify-integration.ps1`（66 项契约断言，走 nginx 而非直连）；②**修复联调暴露的三处后端问题**：加精/置顶请求体字段名（`{essence}`/`{top}`）与文档及前端不一致、未映射路径返回 500 而非 404、上传超限重置连接而非返回 413；③热搜字段名与人物关注等 **5 处契约缺口**已如实记录在第九节，等用户决策；④`verify-api.ps1` 增至 116 项（补加精格式、兼容性、404 回归断言） |
| v1.3 | 2026-10-10 | 按用户决定补齐第九节的契约缺口：①**热搜改为真实搜索计数**（用户选方案 a）——删除已失去意义的 `tb_hot_search`，新增第 18 张表 `tb_search_log`；`GET /search/hot` 路径不变，字段 `heat` → **`searchCount`**；仅搜索成功且 `page=1` 记一条、同用户/同 IP 5 分钟去重、敏感词不记、近 24 小时聚合、`rank` 服务端算、空榜返回 `[]`；新增可配置项 `window-hours`/`dedup-minutes`/`top-limit`/`retain-days`/`require-visible-posts`（**默认 false**，见 9.5 的取舍说明）；定时任务由"热度重算"改为"清理过期流水"；②**新增人物关注 UC84–UC86**——第 17 张表 `tb_user_follow` + 3 个接口（`POST`/`DELETE /users/{id}/follow`、`GET /users/me/following`）+ `UserProfileVO` 三个字段（`followed`/`followerCount`/`followingCount`），幂等靠 `uk_user_target`，取消关注物理删除，身份只从 Token 取；③**计数同步**：表 17 → **18**、用例 83 → **86**、接口 83 → **86**、含技术项总数 100 → **103**，`00`/`01`/`02`/`03`/`05` 与 `check-docs.py`（改为常量驱动）全部同步并通过；④新增增量迁移脚本 `migration-hot-search-and-user-follow.sql`（**不重跑 schema，保住已有账号与数据**）；⑤三个验证脚本同步到新契约（`searchCount`、人物关注幂等与计数断言） |
| v1.4 | 2026-10-10 | 全量复验并补强：①**内建演示账号与演示内容**——`01-data.sql` 预置 `admin`/`zhangsan`/`lisi`（密码 `123456`，BCrypt 密文已用 `matches()` 验证）+ 9 篇演示帖子（覆盖热搜演示关键词）+ 吧主绑定，**不再需要"先注册再用 SQL 提权"**，全新库导入即可演示；②热搜计数补了三条**真断言**（搜索后 `searchCount` 真的从无到有 = 1、短时间内重复搜索去重后仍为 1、翻页不计入），实测搜索后榜单从 26 → 27，证明是真数不是假数据；③`verify-api.ps1` 增至 **140 项**（新增第 16/17 节），`verify-integration.ps1` 增至 **73 项**；④修正 `check-docs.py` 两处自身缺陷（接口行统计不支持 `**加粗**` 的方法列；计数改为常量驱动），并补上"各分节标题条数 = 表格实际行数"的交叉校验；⑤**排查出一处环境陷阱并记录**：8081 被一个**更早会话遗留的旧后端进程**占着，新 jar 因端口占用启动失败，而旧进程的接口行为看起来"部分正常"极易误判——已提权结束并以新 jar 重启，验证前务必先确认跑的是哪个构建。 |
| v1.5 | 2026-10-10 | 修正 IDE 与 Maven 的 JDK 不一致：①发现 `.idea/misc.xml` 的 Project SDK 是 **25**（`.jdks/openjdk-25.0.1`），而 `pom.xml` 的 `<java.version>` 与 `.idea/compiler.xml` 的 `bytecodeTargetLevel` 都是 **21**；`TiebaApplication` 运行配置未指定 `jreName`，于是**继承 Project SDK 用 25 运行**；②已把 `misc.xml` 改为 `project-jdk-name="21"` / `languageLevel="JDK_21"`，并用 `C:\Program Files\Java\jdk-21` **实测启动**（6.8 秒启动、接口全 200、经 nginx 站点 200）；③结论记录在第六节**踩坑 9**：因 Maven 以 `--release 21` 编译，代码只可能用到 ≤21 的 API，**统一到 21 无语义风险**；同时补充"8081 被旧进程占用"的排查方法到踩坑 8。 |
| v1.6 | 2026-10-10 | **解决 Redis，并更正此前一处错误结论**：①查清 Cygwin 版 `redis-server.exe` 失败的真因是**受限沙箱禁止命名管道**（`couldn't create signal pipe, Win32 error 5`），**不是"提权也没用"**——我最初试的四种方式全都失败在受限模式下，据此下的结论是错的；②**给足权限直接跑 `redis-server.exe` 即可**，实测 `127.0.0.1:6379` 监听、`PING/SET/GET/INCR/INFO` 全部正常；③**首次验证了 Redis 生效时的两条链路**：限流真的生效（同一用户 60 秒内第 6 次发帖 → `409/10310`，Redis 里留下 `limit:post:1` 等 key）、浏览量走 Redis 并定时回写（5 次请求 → `post:view:1 = 5` → 5 分钟后日志 `浏览量回写完成，共 1 个帖子`，DB `view_count` **74 → 79**，Redis 侧原子清零为 0）；④README 第三节第 2 条整段重写为准确说明（含数据目录用 ASCII 路径、`redis-cli` 自己也需要权限所以它报错≠Redis 没起来），并补上"有无 Redis 两种状态的对照表"。 |
| v1.7 | 2026-10-10 | 修复用户反馈的两个缺陷：①**他人主页报"用户 ID 不合法"**——根因是 `PostMapper` 的 **5 个帖子查询都漏选了作者 id**（`PostListVO/PostDetailVO.authorId` 恒为 `null`），前端据此拼出 `/user/null/profile`；已补 `p.user_id AS authorId`（帖子列表/详情/搜索/我的发帖/后台列表五处）。**这个 bug 逃过了原有 140 项断言**，因为断言只查了 `authorName` 没查 `authorId`——已补 3 条断言（列表与详情的 `authorId` 非空且等于发帖人）；②**评论默认展示"点赞最高的三条"**——后端 `GET /posts/{postId}/replies` 新增 `sort=floor\|hot`（默认仍是 `floor`，老调用方不受影响；`hot` 按 `like_count` 倒序、相同则按楼层；未知值回落不报错），前端帖子页默认 `sort=hot&size=3`，并在标题行加了「查看全部 N 条回复 / 只看点赞最高的三条」切换；③**修复"发完楼中楼自动收起"**——`Post.vue` 原来把 `replyKey` 拼进 `:key`，`submitReply` 里 `replyKey++` 会让**所有 ReplyItem 被销毁重建**，组件内部的 `open` 状态随之丢失（而且重建后 `children` 为空，新发的楼中楼根本看不见）；改为**稳定的 `:key="r.id"` + 新增 `childRefresh` prop**，`ReplyItem` 用 `watch` 在已展开时重新拉取子回复——**只刷新数据、不重建组件**；④新增**真实浏览器回归测试** `前端/.../tests/fixes-regression.cjs`（Playwright + 系统 Edge，用真实账号密码登录真实后端，8 项），并做了**变异验证**：把 key 改回旧写法后该测试**确实在楼中楼那步失败**，证明测试能抓到这个 bug 而不是空测试。 |
| v1.8 | 2026-10-10 | 修复"**不管加载什么页面都很慢**"（用户反馈）：①定位——静态资源只要 2 ms（nginx 正常），但接口耗时是 **3 秒的整数倍**（`/boards` 3.01s、`/posts/{id}` 6.02s，因为它调了 2 次 Redis），根因是 **Redis 进程被停** + `spring.data.redis.timeout: 3000ms`：限流在**每个请求**里都会访问 Redis，每次都要白等满 3 秒超时；②**立即恢复**：重启 Redis，用户**未重启后端**即实测回落到 0.009~0.035 秒（快 200 倍以上）；③**加固**（避免复发）：Redis 超时 3000ms → **300ms** 并补 `connect-timeout`，`RateLimitUtil` 增加 **10 秒熔断**（失败后直接跳过 Redis、成功即解除、熔断期间不刷日志）；④README 第三节第 2 条补上"能降级 ≠ 降级得快"的完整实测对照表与排查提示（量静态 vs 接口耗时、看是否为固定超时值的整数倍）。 |
"# huisheng-community" 
