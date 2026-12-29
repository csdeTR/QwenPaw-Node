# 服务端协议与已知坑

本文记录 QwenPaw Android 客户端与服务端之间所有已实测的接口形状、字段语义与失败模式。记录基准为 **2.2.2.post1** 与 **2.3.0b2** 两个版本（LXC 容器 `qp-test` / `qp-test-prerelease`），两版差异单独列在第 17 节。文中每一条都来自实际抓包、源码阅读或设备联调，不存在仅凭官方文档推断的内容。

阅读约定：客户端实现**以本文为准**；服务端升级后应逐条回归本文，再决定是否需要改代码。分层结构与状态流转见 [architecture.md](architecture.md)。

---

## 1、鉴权

服务端的鉴权是可选的，由环境变量 `QWENPAW_AUTH_ENABLED` 控制。

### 状态查询

`GET /api/auth/status` 返回：

```json
{"enabled": false, "has_users": false}
```

`enabled` 为 `false` 时，所有业务接口直接可用，请求不需要携带任何凭据。这是本机开发的默认状态，也是客户端首次连接时最简单的路径。

### 登录

开启鉴权后，客户端调用 `POST /api/auth/login` 换取 token，之后每个请求都要带上请求头 `Authorization: Bearer <token>`。token 失效时服务端返回 401，客户端需要清除凭据并回到连接页。

### 401 的四种成因

服务端的 401 只有一句话是不够用的：登录密码打错、token 过期、反向代理拦下这三种情况的处置完全不同。实测三种 `detail` 与一种响应头：

| 来源 | 响应 | 判据 |
| --- | --- | --- |
| 反代 `auth_basic` | 401 + `WWW-Authenticate: Basic realm="…"` | 响应头含 `Basic`（不区分大小写） |
| 登录接口 | 401 + `{"detail":"Invalid username or password"}` | detail 含 `Invalid username or password` |
| 鉴权中间件 | 401 + `{"detail":"Invalid or expired token"}` | detail 含 `Invalid or expired token` |
| 鉴权中间件（未带凭据） | 401 + `{"detail":"Not authenticated"}` | detail 含 `Not authenticated` |

**`WWW-Authenticate` 必须优先于 detail。** 这个头只有反代会加，服务端自身从不发（`AuthMiddleware` 的两处 401 都是裸 `Response`，不带该头）。反代拦下时 detail可能是反代自己的 HTML 或空串，按 detail 猜必然猜错。

「未带凭据」与「凭据过期」在客户端要分开：前者是「还没登录」，后者是「登录失效」。判据是这次请求有没有带过 token。

### 反向代理的 Basic 与 Bearer 争用同一个头

nginx / openresty 的 `auth_basic` 从 `Authorization: Basic …` 取值，QwenPaw 自身读 `Authorization: Bearer …`。**一个请求只能带一个 `Authorization`。**核对 `AuthMiddleware._extract_token`（`qwenpaw/app/auth.py`）后确认，服务端支持的提取顺序是：

1. `Authorization: Bearer <token>`；
2. 请求头 `connection` 含 `upgrade` 时读 `?token=`；
3. 其余情况读 `?token=`。

因此两层同时开启时，客户端把 `Authorization` 让给 Basic，QwenPaw 的 token 走查询参数`?token=<token>`。**没有** `X-` 形式的独立 token 头可用。

| 层 | 凭据 | 位置 |
| --- | --- | --- |
| 反向代理 | Basic 账号密码 | `Authorization: Basic <base64(user:password)>` |
| QwenPaw | 登录 token | `?token=<token>` |

**代价：token 会出现在反代的 access log 里。** 不开反代时不走这条路，token 仍只在 `Authorization` 头里，不进 URL。客户端自身的 `RunLog` 不记录 query，不受影响。

四处请求必须一起改，漏一处的表现各不相同：

| 位置 | 漏改的表现 |
| --- | --- |
| `QwenPawApi.baseBuilder`（REST + 两种 SSE） | 发消息 401，版本探测正常 |
| `ChatImageLoader.load`（自己拼 Header） | 文字能出来、图片一直转圈 |
| 验证阶段的 `versionWith` / `authStatus` | 验证看不到真实的登录状态 |
| `QwenPawApi.login`（登录换 token） | 登录页报「用户名或密码不正确」，反代 access log 里用户字段是 `-` |

**`/api/auth/status` 与 `/api/auth/login` 也在反代之后。** 这两条是鉴权中间件的公开路径，但 `auth_basic` 拦在更前面，公开与否不影响反代先要凭据。2026-11-06 的判定`POST /api/auth/login` 实测就是 401（反代），客户端却把它翻译成密码错——区分方法见下一段。

**`Not authenticated` 是三句合一。** 服务端对「没带 token」「token 过期」「token 被吊销」返回同一个 detail，客户端只能靠这次请求是否带过 token 来分：没带就是「还没登录」，带了才是「登录已失效」。把两者合并成一句「登录已失效」会让从没登录过的用户去找一个不存在的失效状态。

反代拦下时**不是「地址不可达」**：换下一个地址同样会被拦，做地址回退没有意义。客户端的 `verify` 因此把它单独判成 `proxyAuthRequired`，就地展开凭据输入。

### 客户端存储

token 与实例凭据存放在 `EncryptedSharedPreferences` 中，密钥由 Android Keystore 托管。部分设备在 Keystore 初始化时会抛出异常（常见于系统刚恢复出厂或生物识别凭据被重置），此时实例存储降级为普通 `SharedPreferences`：只保留地址与账号名等非敏感字段，`token` 与 `basicPassword` 一律剥离不落盘，界面提示用户重新输入凭据。

**加密存储读取或写入失败不使应用崩溃。** 实例存储创建、读取或写入异常时进入降级态并保留原文件，启动时弹窗提示，只有用户显式重置后才删除并重建空库，期间不自动写回默认实例。SSH 私钥库、SSH 直连配置与地址级隧道凭据的读取失败按「未配置 / 需重新填写」处理并提示，读取与写入异常不抛出，原内容在显式保存前不删除；用户重新填写并保存后可恢复，写入失败由界面提示。除上述 Keystore 初始化失败后的实例普通存储降级外，SSH 凭据不降级到明文。

反向代理的 Basic 账号与密码同样存在这份加密偏好里（`basicUser` / `basicPassword`），与 QwenPaw 的 `username` / `token` 是两套独立字段。**两个都非空才生效**：只填一项视为未配置，让请求直接打到服务端，而不是拿半组凭据反复撞 401。

**登录接口的 404 多半不是「没有这个端点」。** 服务端部署在 openresty 之后时，`http://<域名>` 会被 301 跳到 https。OkHttp 跟随 301 会把 POST 改写成 GET并丢弃请求体，`POST /api/auth/login` 于是变成 `GET /api/auth/login`，服务端对这个方法没有路由，返回 404。客户端因此把登录 404 单独归为「请求未落到登录端点」，文案指向地址与协议，而不是复用 `GET /api/chats/{id}`的 404 文案。

同一现象也解释了验证地址时为什么要按主机判协议：公网域名默认走 https，内网地址默认走 http，写错时表现为 404 或连接失败，而不是明确的协议错误。

---

## 2、会话

### 端点一览

| 方法与路径 | 作用 | 返回或参数要点 |
| --- | --- | --- |
| `GET /api/version` | 探测服务端版本 | `{"version":"2.2.2.post1"}`；2.3.0 起为 `{"version":"2.3.0b2"}` |
| `GET /api/agents` | 列出智能体 | 连接时用来校验 `agent_id` 是否存在 |
| `GET /api/chats` | 列出会话 | 每项含 `status`（`idle` / `running`）与 `updated_at` |
| `POST /api/chats` | 新建会话 | 需 `name`、`session_id`、`user_id` |
| `GET /api/chats/{id}` | 拉取完整历史 | `{"messages":[...],"status":"..."}` |
| `GET /api/chats/{id}/status` | 只查运行状态 | `{"status":"idle"}`，比拉整个历史轻得多 |
| `PATCH /api/chats/{id}` | 重命名 | 与置顶共用同一路径，见第 7 节 |
| `DELETE /api/chats/{id}` | 删除会话 | — |

> 同一路径 `/api/chats/{id}` 上，重命名记录为 `PATCH`，置顶与分组记录为 `PUT`。两者都作用于同一个资源，实现上以实测可用的动词为准；改动这一处前应重新抓包确认。

### 两个必须注意的语义

**第一，列表顺序不可依赖。** 服务端返回的会话列表没有稳定的排序保证，运行中的会话有可能排在很靠后的位置。客户端因此不能直接采用服务端顺序，而应自行排序：先按 `status == "running"` 置顶，再按 `updated_at` 倒序。若省掉这一步，用户会看到正在生成回复的会话沉在列表底部，误以为任务丢失。

**第二，`session_id` 与 chat id 可能不是同一个值。**客户端在新建会话时传入形如 `mobile-xxxxxxxx` 的 `session_id`，它才是发起 SSE 对话时真正要使用的标识；而 `GET/DELETE` 等管理类端点用的是 chat id。把两者混用会得到 404，或把消息发进一个不存在的会话。

**第三，发消息必须沿用所选会话自己的 `user_id`。** 服务端 `POST /api/console/chat` 用 `session_id + user_id + channel` 调 `get_or_create_chat`；console 建立的会话记录的是 console 侧身份（实测有 `default` / `tester` / `mobile-user`），不是登录账号。客户端若统一用实例用户名发送，服务端找不到会话就会新建一个 chat，表现为“消息发进了新对话”。正确做法是从 `ChatSpecDto` 取 `session_id`、`user_id` 与 `channel`，仅在字段缺失时回退；`session_id` 为空时回退到 chat id。同一 `session_id` 可能对应多个 console 会话，这也是必须带上原 `user_id` 才能命中正确会话的原因。

---

## 3、SSE 流

### 请求

对话通过 `POST /api/console/chat` 建立，请求体形如：

```json
{
  "session_id": "mobile-xxxxxxxx",
  "user_id": "mobile-user",
  "input": [{"role": "user", "content": [{"type": "text", "text": "你好"}]}],
  "reconnect": false
}
```

`reconnect` 的用法见第 4 节。`input` 为数组，可以同时携带文本与附件块，附件的字段形状见第 8 节。

### 帧类型

帧按 `object` 字段分流。实测共六类：

| 帧 | 含义与处理 |
| --- | --- |
| `object=response` | 整轮的生命周期，`status` 取 `created` / `in_progress` / `completed` / `failed` |
| `object=message` | 声明一条消息及其类型，`type` 取 `message` / `reasoning` / `plugin_call` / `plugin_call_output` |
| `object=content` 且 `delta=true` | 增量文本，带 `msg_id`、`index`、`text` |
| `type=turn_usage` | 本轮的 token 用量；`completed` 之后还会额外补一帧 |
| `type=rate_limited` | 触发限流 |
| `type=heartbeat` | 保活帧，直接忽略 |

### 三个容易写错的点

**增量帧不携带类型。** `object=content` 的增量帧只有 `msg_id`、`index` 与 `text`，无法从帧本身判断这段文字属于正文、思考还是工具输出。类型必须由先前到达的 `object=message` 帧声明，客户端据此维护 `msg_id → Kind` 映射，后续增量再按 `msg_id` 查表。若忽略这一步，所有内容都会被当成正文，思考过程会混进回复里显示。

**`rate_limited` 自带 `error` 字段。** 这一帧本身含有 `error`，如果解析器的通用 `error` 分支写在类型判断之前，限流帧会被误判为整轮失败，界面上直接显示错误气泡，而实际服务端仍在正常排队。因此类型判断必须优先于通用错误判断。

**历史里的 `msg_id` 会重复。** 同一个 `msg_id` 在 `GET /api/chats/{id}` 的返回中可能出现多次，成因是 reasoning 与正文共用同一 id，或一条 assistant 消息被拆成多条记录。直接把 `msg_id` 用作 `LazyColumn` 的 key，会抛出`IllegalArgumentException: Key ... was already used` 并导致崩溃。客户端的处理是在 `HistoryMapper.uniqueIds` 中为重复 id 追加序号，保证映射后的渲染单元 id 唯一。

### 工具调用的数据结构

工具相关数据放在 `content[].data`：

- `plugin_call` → `{call_id, name, arguments}`
- `plugin_call_output` → `{call_id, name, output}`

两者按 `call_id` 配对，渲染为一张卡片。配对失败（例如只收到 `plugin_call`而输出帧尚未到达）时应显示「执行中」而不是空白卡片。

---

## 4、断线与停止

### 客户端断开不影响服务端

SSE 连接断开后，服务端仍会继续把这一轮跑完。这一点决定了重连的实现方式：重新进入会话时，用 `reconnect: true` 再发一次 `input` 为空的请求，即可挂回正在运行的流，已生成的内容会继续推过来。若误以为断开等于任务中止而在客户端本地标记完成，用户会看到一条被截断的回复。

### 停止之后必须重拉历史

`POST /api/console/chat/stop?chat_id=<chat id>` 返回 `{"stopped": true}`。

停止后服务端保留了用户消息与已经生成的部分内容。因此客户端在停止后**必须重新拉取一次历史**再渲染；如果只把本地状态改成「已停止」，那些已经落库的部分内容在界面上就会消失，用户下次进入会话时又会突然出现，造成内容不一致的错觉。

### 取消协程时的收尾位置

取消承载流的 `Job` 会抛出 `CancellationException`。协程取消后，写在取消点之后的常规收尾逻辑不会继续执行，`running = false` 这一步就永远不生效，发送按钮会一直停留在「停止」状态。

正确的做法是把收尾逻辑放进一个新启动的协程（例如 `CoroutineScope(Dispatchers.Main).launch`或注入的独立作用域），由它负责复位状态。

### 「无法连接服务器，显示本地缓存」的三种成因

这条提示只在 `GET /api/chats/{id}` 抛出异常时出现，可能来自三类完全不同的原因：

| 原因 | 表现 | 判别 |
| --- | --- | --- |
| 网络或地址不可达、超时 | 任何对话都失败 | 用 `/api/version` 探测，失败即网络问题 |
| 响应解析失败 | 特定对话失败，其它正常 | 服务端日志正常，curl 能拿到 200 |
| 对话 id 不匹配（404） | 打开后落到空对话并提示断线 | 请求的 id 不是 `/api/chats` 的 `id` |

实测「杂谈」（`ba703f01-646e-4e3c-a565-e3892b367b52`，231 条消息、928 KB、响应约 1.7 s）在 2.2.2.post1 上正常返回并能在客户端完整渲染，说明大响应本身不是诱因；该对话的 221 个 usage 对象里 `cache_hit_rate` 都是数值而非 `null`。排查同类问题应先区分上表三类，再看 `GET /api/chats/{id}` 的实际状态码。

---

## 5、并发与错误

### 并发发送

同一个 chat 并发发送会返回 409，响应体为：

```json
{"detail": "A task is already running for this chat. Wait for it to finish or use a different session_id."}
```

客户端在 `running == true` 时直接拦截，不依赖服务端返回 409。这样既少一次无效请求，也能在离线状态下给出即时反馈。

### 连接失败的文案不统一

OkHttp 在连接失败时抛出的异常与文案并不一致，实测至少两种形态：

- 端口拒绝：`Failed to connect to /10.0.2.2:8088`
- 丢包超时：`failed to connect to /10.0.2.2 (port 8088) from /10.0.2.15 (port x) after 20000ms`

第二种情况**不会**抛出 `ConnectException`。只按异常类型分支判断会漏掉这一整类失败，用户只会看到一句毫无意义的技术异常。因此实现上必须同时匹配文案，并把两类失败统一映射为中文提示。

---

## 6、审批

### 端点

- `GET /api/approval/list` → `{"pending_approvals":[...], "count":n}`列表项包含 `requestId`、`sessionId`、工具名与摘要。
- `POST /api/approval/approve`
- `POST /api/approval/deny`

### 没有推送通道，只能轮询

QwenPaw 不提供推送能力，官方 Console 自身也是每 2.5 秒轮询一次`GET /api/console/push-messages`。客户端采用同样的节奏轮询审批列表。

轮询实现有一个必要的细节：若本轮返回的审批集合与上一轮完全一致，就不应更新 state。否则每 2.5 秒都会产生一个新的 UI 状态对象，导致整个界面周期性重组，表现为界面在空闲时也持续掉帧。

### 联调时的注意事项

审批级别写在 `~/.qwenpaw/workspaces/default/agent.json` 的 `approval_level` 字段。合法取值为 `STRICT`、`SMART`、`JEV`、`AUTO`、`OFF`，服务端默认 `AUTO`，其中 `AUTO` 下只有 `guarded_tools` 名单里的工具才触发审批，`JEV` 在智能模式之上增加决策模型的预执行评估（未配置决策模型时服务端回退到 `STRICT`）。

**不存在 `ASK` 这个档位。** `qwenpaw/security/tool_guard/execution_level.py` 的`ToolExecutionLevel.from_config` 对无法解析的值一律回退成 `AUTO`，既不报错也不打日志，因此写错档位只能靠现场表现察觉。需要每条工具调用都审批时改 `STRICT`。

修改前应先备份该文件，测完用 `diff` 核对后还原；忘记还原会让后续所有真实使用都带审批弹窗。

---

## 7、置顶、归档与分组

### 置顶

`PUT /api/chats/{id}`，请求体 `{"pinned": true|false}`。该端点与重命名共用，因此只传 `pinned` 时不会影响名称。

客户端排序因此变为三段：置顶、运行中、最近活跃。

### 归档

- `POST /api/chats/{id}/archive`：归档。**运行中的会话会被拒绝**，必须先停止生成。
- `POST /api/chats/{id}/unarchive`：取消归档，幂等。
- `GET /api/chats?archived=false`：只列未归档。
- `GET /api/chats?archived=true`：只列已归档。
- 不传 `archived` 参数：返回全部。

### 分组

`GET /api/chats/groups` 返回三个内置分组：`default`、`cron`、`subagents`。实测响应字段为 `id` / `name` / `order` / `kind` / `source` / `pinned`；`kind=default` 表示未分类，`cron` 为定时任务，`subagents` 为子代理，用户自建的为 `custom`。

排序按 `pinned` 优先、其次 `order` 升序，与服务端内部 `_ordered_groups()` 一致。

移动分组用 `PUT /api/chats/{id}`，请求体 `{"group_id": "..."}`，传 `null` 表示清空分组。

客户端支持新建、改名与删除自建分组：

| 操作 | 请求 | 响应 |
| --- | --- | --- |
| 新建 | `POST /api/chats/groups`，体 `{"name": "..."}` | 完整 `ChatGroupDto`，`kind=custom` |
| 改名 / 置顶 | `PUT /api/chats/groups/{id}`，体 `{"name": ...}` 和/或 `{"pinned": ...}` | 完整 `ChatGroupDto` |
| 删除 | `DELETE /api/chats/groups/{id}` | `{"success": true, "group_id": "..."}` |

三处实测约束：

1. **内置分组（`kind` 为 `default` / `cron` / `subagents`）不可改名或置顶。**服务端不会给出可读的报错，客户端必须先自行判断 `kind`。
2. **`PUT` 至少要带一个字段**，否则返回 400。
3. **新建后必得 `custom` 且 `source` 为 `null`。** 删除只会移除分组本身，组内会话回到 `default`，不会被一并删除。

**空的自建分组必须显示。** 用户刚建完必然还没有会话，列表里藏起来看起来像建失败。客户端的分组渲染因此对内置分组过滤空桶，对 `custom` 保留。

QwenPaw 网页版的分组三态（按时间 / 按来源 / 不分组）来自其打包产物`assets/zh-*.js` 中的 `groupByTime`、`groupBySource`、`groupByNone` 三个键，单击按钮循环切换，顺序为 时间 → 来源 → 不分组。客户端与之一致。时间分档同样是三档：今天、近 7 天、更早。

---

## 8、附件与图片

### 上传

`POST /api/console/upload`（multipart）返回：

```json
{"url": "/home/<user>/.qwenpaw/workspaces/default/media/..."}
```

注意这是一个**服务器本地绝对路径**，不是可访问的 HTTP 地址。客户端不能直接拿它当 URL 加载。

### 请求侧字段形状（最容易踩的坑）

服务端在 `runtime/message_convert.py` 的 `_request_input_to_msgs` 中读取的是**扁平字段**：

- `image_url`
- `video_url`
- `file_url`（文件另带 `filename`）

而**不是**老协议里那种嵌套结构 `{"type":"image","source":{"url":...}}`。

早期版本按嵌套结构发送，服务端会**静默丢弃**该内容块：没有任何错误返回，图片进不了模型上下文，历史里也只剩一段文字。排查过程完全是靠读服务端源码才定位到。

正确的请求形状：

```json
{"type": "image", "image_url": "/home/u/.qwenpaw/workspaces/default/media/xxx.png"}
```

回归用例见 `QwenPawApiTest`。

### 历史侧的图片形状

`GET /api/chats/{id}` 中，用户消息的图片块形如：

```json
{"type": "image", "image_url": "data:image/png;base64,..."}
```

服务端通过 `_resolve_content_url` 与其 base64 分支，把本地文件内联成 data URI。如果是外链，则原样返回 `http(s)://` 地址。

### 渲染

聊天图片没有引入 Coil。理由是只需要支持三种地址形态（data URI、HTTP、服务端本地路径），引入图片库带来的依赖体积与配置成本不成正比，而 `BitmapFactory` 已足够。**头像另走 Coil**：`AvatarStore` 用 `coil-compose` 与 `coil-gif` 逐帧解码 GIF（见第 12.1 节），两套加载路径互不替代。

`ChatImageLoader` 的行为：

- `data:` 前缀 → 本地解码
- `http(s)://` → 直接下载
- 其余 → 当作服务端本地绝对路径，走 `GET /api/files/preview/{绝对路径}`

该预览端点实测返回 200。它带有 FileGuard 敏感路径检查，只允许读取 `WORKING_DIR` 内的文件，因此传入任意绝对路径并不会变成任意文件读取。

大图先读取尺寸，再用 `inSampleSize` 采样，避免整张原图解码导致 OOM。

`ImageViewerDialog` 支持双指缩放与拖动，单击关闭。

### 实测记录

上传一张 64×64 的纯蓝 PNG，模型调用 `view_image` 后正确答出 RGB(74,107,181)，说明扁平字段的图片确实进入了模型上下文。

### 工具交付的文件（`send_file_to_user`）

服务端**没有「已交付文件」列表接口**。智能体调用 `send_file_to_user` 时，文件字节以 base64 内联在该次工具调用的输出里，历史消息中形如：

```json
{"type":"plugin_call","role":"assistant","content":[{"type":"data","data":{
  "call_id":"call_38d30734739842a996f508da","name":"send_file_to_user",
  "arguments":"{\"file_path\": \"/home/.../chatgpt_2022-12-05_esperanto.png\"}"}}]}

{"type":"plugin_call_output","role":"tool","content":[{"type":"data","data":{
  "call_id":"call_38d30734739842a996f508da","name":"send_file_to_user",
  "output":"[{\"type\":\"data\",\"id\":\"744e...\",\"source\":{\"type\":\"base64\",\"data\":\"iVBORw0KGgo...\"}}]"}}]}
```

三个要点：

1. **`output` 里没有文件名。** 文件名只能取 `arguments.file_path` 的 basename，调用与输出必须按 `call_id` 配对。SSE 的 `plugin_call_output` 事件同样带`name` 与 `output`，两条路径可以共用一个解析器（`DeliveredFiles.parse`）。
2. **`output` 是 JSON 字符串里再套一段 JSON。** 第一次解析得到的是字符串，还需要再解一层：`source.type=base64` 时取 `[0].source.data`；`source.type=url` 时取 `[0].source.url`（通常是 `file://` 路径），交给预览端点；其余类型忽略。整段输出没有任何可识别条目时仍保留一张无预览的卡片。
3. **`arguments.file_path` 由服务端写入，可能是绝对路径**，且不同工作区前缀不同。客户端只用它取文件名与展示路径，不据此拼接任何下载地址。

非图片类型不解码字节：客户端只显示文件名、路径与「已发送」，把几 MB 到几十 MB 的 base64 解进内存没有用途。图片拼成 `data:<mime>;base64,<data>`，交给 `ChatImageLoader` 的 data URI 分支解码。

解析完成后工具卡上的原始 `output` 会被置空，避免整份 base64 留在界面状态里。

---

## 9、上下文用量、思考模式与模型切换

### 上下文用量与单轮 token 账目

SSE 的 `turn_usage` 帧里，`context_usage` 与 `usage` **平级**：

```json
{
  "type": "turn_usage",
  "usage": {
    "provider_id": "dashscope", "model_name": "qwen3.8-flash",
    "prompt_tokens": 13654, "completion_tokens": 229,
    "cache_read_tokens": 10240, "cache_hit_rate": 74.99633806943021,
    "context_size": 131073
  },
  "context_usage": {
    "estimated_tokens": 264, "max_input_length": 131073,
    "context_usage_ratio": 0.20141447895447576
  }
}
```

三个必须记住的点：

1. **`context_usage_ratio` 是百分数**（实测 `10.54` 表示 10.54%，`0.2014` 表示 0.2%）。客户端统一用 `estimated_tokens / max_input_length` 折算，比字段本身更稳。
2. **`cache_hit_rate` 也是百分数**（实测 `74.99633806943021` 表示 75%）。解析时除以 100，避免界面与日志两处各折一次、结果不一致。
3. **服务端没有首字耗时字段。** 源码中不存在 `first_token`、`ttft`、`latency` 一类字段，客户端不显示该指标。

`GET /api/chats/{id}` 的历史消息把同一组数据放在`metadata.metadata.qwenpaw_turn_usage.usage`，结构完全相同。

**但挂载范围与直觉不同：整轮的 `qwenpaw_turn_usage` 会重复出现在该轮的每一条assistant 消息上**——reasoning、plugin_call、plugin_call_output 全都带，而不只是收尾那条。实测一个 9 条消息的回合里，前 8 条与最后一条的 `prompt_tokens`/`completion_tokens`完全一致。原样渲染会让多步回合的每段正文下面都重复同一组数字，因此客户端在`HistoryMapper.markTurnEnd()` 里按回合去重，只让该轮最后一条正文保留统计。

服务端**只提供整轮粒度**，没有按消息拆分的用量数据。客户端的「用量明细」面板因此展示总量与进度条，并按字符数估算各消息的占比，界面上明确标注为估算，不伪装成精确值。

### 思考模式

`GET /api/chats/{id}/thinking` 与 `PUT` 同一路径。

响应中的 `control.kind` 描述模型是否可调，取值有四种：`effort`、`budget`、`unsupported`、`unknown`。`control.efforts` 列出可选项。`level = inherit` 表示跟随模型默认值。模型不支持时 `PUT` 返回 422。

客户端只在 `efforts` 非空或 `supports_off` 为真时才显示入口，否则会给用户一个点了没有反应的开关。

### 模型切换

`PUT /api/chats/{id}/model`，请求体 `{"provider_id": ..., "model": ...}`。

**`null` 不是有效入参。** 实测四种写法全部失败：

| 请求体 | 结果 |
| --- | --- |
| `{"provider_id": null}` | 400，`Input should be a valid string` |
| `{"provider_id": ""}` | 400，`Model provider is unavailable` |
| `{"provider_id": "", "model": ""}` | 同上 |
| `{}` | 同上 |

因此「恢复默认」不能靠传空值，正确做法是先读 `GET /api/models/active`拿到全局默认，再把它显式 `PUT` 到会话上：

```json
{"active_llm": {"provider_id": "a2a", "model": "CodeArts/deepseek-v4.1-flash-1017"},
 "effective_max_input_length": 1000000}
```

`DELETE /api/chats/{id}/model` 返回 `Method Not Allowed`，不存在清除端点。

查询侧：`GET /api/models` 列出提供商。

**不要用 `GET /api/models/{provider_id}/pool` 取会话可切换的模型列表。**本机部署下该端点返回空数组，依赖它会得到「没有可用模型」的错误结论。可选模型分散在 `GET /api/models` 每个提供商的三个数组里：`models`（配置里写明的）、`extra_models`（额外添加的）、`discovered_models`（探测到的）。客户端按此顺序合并、按 id 去重，并跳过 `enabled = false` 的提供商。

### 智能体审批模式

`GET /api/agents/{id}` 返回的 `approval_level` 是该智能体的审批模式，取值 `STRICT` / `SMART` / `JEV` / `AUTO` / `OFF`。这是**智能体级**配置，改动影响该智能体的全部会话，不存在会话级覆盖端点。

`PUT /api/agents/{id}` **要求提交完整的 `AgentProfileConfig`**。本机实测该对象有 30 个字段（含 `channels`、`backend`、`workspace_dir`、`project_dirs` 等），只提交 `{"approval_level": "..."}` 会把其余字段抹掉。客户端因此先 `GET` 原对象，用原始 JSON 替换掉 `approval_level` 后整体 `PUT` 回去。

### 工作区目录

`GET /api/workspace/project-directory` 返回当前目录：

```json
{"path": "/home/u/proj", "name": "proj", "is_workspace_default": false,
 "workspace_dir": "/home/u/.qwenpaw/workspaces/default", "exists": true}
```

`PUT` 同一路径，body 为 `{"path": "/abs/path"}`；`path` 传 JSON `null` 恢复工作区默认目录。路径不存在或不是目录时返回 400。这里的路径是**服务端**上的绝对路径，与手机本地文件系统无关。

`path` 与 `workspace_dir` 的区别：处于默认目录时 `path` 可能为空，此时客户端应回退显示 `workspace_dir`，否则输入框空白让人不知道该填什么。

---

## 10、Token 用量统计

路径是 `GET /api/token-usage`——**中间是连字符**，不是 `/api/token/usage`。

查询参数：`start_date`、`end_date`、`model`、`provider`。

返回字段：

- `total_prompt_tokens`
- `total_completion_tokens`
- `total_cache_read_tokens`
- `cache_hit_rate`
- `total_calls`
- `by_model{...}`
- `by_date{...}`

客户端的「用量统计」页做只读展示。

### `cache_hit_rate` 是百分数，且可以是 `null`

`cache_hit_rate` 在 OpenAPI 里声明为 `number | null`：无缓存命中时返回 `null`，有命中时返回 **0–100 的百分数**（实测对话里有 `1.709`、`45.54`），不是 0–1 的比例。客户端按比例渲染会把 45.54 显示成 4554%，按百分比渲染才对。

`null` 这一形状只在干净实例上出现。客户端 DTO 若把它声明为非空 `Double`，kotlinx.serialization 会抛 `SerializationException`；该异常若与「连不上」共用一条`runCatching` 分支，就会被误报成「无法连接服务器」。解析失败与请求失败必须分开处理：前者说明服务端在线但响应形状超出预期，后者才是网络或地址问题。

---

## 11、会话摘要与预览

服务端的 `ChatSpec` **没有 summary 字段**，也不存在现成的预览文本接口。因此列表页的摘要完全是客户端行为：

1. 列表刷新后，对最近 20 个会话各拉一次 `GET /api/chats/{id}`；
2. 从映射后的消息中取最后一条有内容的消息，截取前 60 字作为预览；
3. 结果放进内存 map，只在 `updated_at` 变化时刷新。

若每轮刷新都为全部会话打详情请求，首屏请求量会随会话数线性增长，因此只取前 20 个并做变化判断。

另有一个需要跳过的干扰项：带附件的消息，服务端会注入一行「用户上传文件，已经下载到 &lt;路径&gt;」，这一行既不是用户原话也不是助手回复。预览时按该前缀跳过，否则列表里每条带附件的会话都显示同一句模板文字。

### 会话标题的自动生成

服务端会在首轮对话结束后向模型要一个 ≤ 6 个词的标题，但触发条件很窄。`console.py` 的两处判断缺一不可：

```python
# 1) 把占位名换成首条消息
if first_text and not chat.last_finished_at and chat.meta.get("console_placeholder_name") == chat.name:
    chat = await patch_chat_if_name_matches(chat.id, chat.name, ChatUpdate(name=name))
# 2) 只有名字等于首条消息时才派发标题生成
if first_text and chat.name == name:
    asyncio.create_task(generate_and_update_title(..., placeholder_name=name))
```

`name` 来自 `_extract_placeholder_name(content_parts)`：首块文本非空时返回`(first_text, first_text)`，否则返回 `("Media Message", "")`。

**结论：客户端新建会话时必须写 `meta.console_placeholder_name`，且值与 `name` 相同。**否则两处判断同时落空，标题永远不会生成，会话长期停在截断后的名称上（客户端此前传的是 `trimmed.take(20)`）。

实测（2026-11-01，`10.10.0.211:8088`）：带该字段建会话、跑完一轮对话后，`GET /api/chats` 里的名字从「帮我检查网络是否通」变成「一句话说明助手能力」。不带该字段时名字不变。

生成是 `asyncio.create_task` 起的后台任务，不走推送、没有回调，因此客户端只能刷新列表来发现。它还要先做一次模型调用，超时由 `auto_title_config.timeout_seconds` 控制（默认 30 秒），`finishRun` 里那一次立即刷新通常赶不上，需要按「列表里的名字是否仍等于占位名」再补一次。这个判据由`needsTitleRefresh` 实现，只补一轮，不轮询。

---

## 12、通知

QwenPaw 没有推送通道，客户端只实现**本地**通知。

对话输出提醒由本机监控进入过的对话完成：进入过的对话正在运行时，通知栏常驻低重要性通知，标题为 `对话「<对话名>」正在回复`（名称为空时为 `对话正在回复`），提供「停止监听」动作。后台按状态接口轮询，连续确认结束后先移除常驻通知与旧完成 id，再在「回复完成」开关开启时通过高重要性完成渠道发送 `对话「<对话名>」已完成` 横幅（名称为空时为 `对话已完成`），正文为「点击查看对话」；完成通知锁屏只显示通用公开版本。点击运行中或完成通知都会打开对应对话。

由此产生一个必然的边界：应用进程被系统杀掉后不会再有任何提醒。草稿与历史仍可从服务端补齐，但「后台完成提醒」这个能力在进程存活之外无法提供。这是放弃实时推送的代价，属于有意识的取舍而非缺陷。

---

## 12.1、服务端不提供的两类数据

有两类数据看起来应当由服务端提供，实际没有接口，客户端已按本地实现处理。

### 头像

服务端**没有消息级或用户级头像接口**。`MessageMetadataDto` 只有`timestamp` / `finished_at` / `original_id` / `original_name` / `metadata`，没有任何图片引用。

因此头像完全存在客户端：`filesDir/avatars/` 下 `user.png|gif` 与 `agent.png|gif`。静态图裁剪成正方形并压到 500×500；GIF 原样保存，由 Coil 的逐帧解码器播放。头像不会上传，也不会随实例同步。

### 运行日志

客户端另有「运行日志」，记录**本机客户端**的事件（网络请求、流建立与中断、轮询失败、存储操作、语音），与 QwenPaw 服务端日志分开记录。服务端后端日志可通过「控制台 → 全局设置 → 调试」读取。

日志只存在进程内的环形缓冲（上限 2000 条），默认关闭，关闭时所有写入是空操作。导出格式固定为 `HH:mm:ss.SSS [类别] tag · 内容`，导入按同样格式解析，无法识别的行原样保留为界面条目。敏感信息在写入前脱敏：`Authorization: Bearer <token>` 与 URL 中的 `token=` / `access_token=` 一律替换为 `***`。

---

## 13、已知取舍

以下四项为项目范围内明确不做或仅有限支持的能力：

- **离线自动补发仅处理明确未离开设备的纯文本。** 断网或连接建立前失败（无网络、DNS 失败、连接被拒绝等）的纯文本消息会保存为待发记录并显示「等待网络」气泡；网络恢复或回到在线前台后提示发送或丢弃。带附件、超时、HTTP 非 2xx、响应后断流等不确定是否送达的失败仍显示失败气泡，由用户点「重试」并先与服务端历史对账，避免重复消息。
- **聊天不做实时推送与常驻后台长连接。** 终端会话另有前台服务保活；聊天只在进程存活时维持流，进程被杀即失联。
- **Mermaid 渲染依赖 WebView。** 回复结束后 Mermaid 代码块内联渲染为图表，生成过程中仍显示源码；点按图表可全屏查看，全屏页顶部可在「图表」与「源码」之间切换。关闭「使用 WebView 渲染聊天内容」或渲染失败时保留源码并提示。
- **L3 深度管理面只提供部分能力。** 智能体配置、技能管理、本机运行日志与服务端后端日志已在手机端提供；安全规则 JSON 等其余能力仍留在 Web 控制台。

---

## 14、语音输入（本地识别或服务端转写）

0.4.0 起每版出**两个安装包**，差别只在 `full` 带端上识别引擎、`-no-sherpa` 不带：

| 安装包 | 转写来源 | 体积（arm64 release） |
| --- | --- | --- |
| 标准包（`full`） | 本地识别与服务端转写二选一，**默认本地识别** | 41.1MB |
| `-no-sherpa` 包 | 只能服务端转写 | 18.6MB |

两个包的 `applicationId` 相同，可以互相覆盖升级；后缀只出现在文件名与`versionName`（`0.4.0-no-sherpa`）上，不改变数据目录。

服务端转写的端点、四种失败形状与可用性判定见第 28 节。

### 两个变体怎样隔离

隔离靠 Gradle 源码集，不是运行时开关：

- `app/src/main/.../voice/LocalAsr.kt` 定义 `LocalAsr`、`LocalEngine`、`LocalModelState`，`main` 里的界面与 ViewModel 只依赖这三个类型。
- `app/src/full/.../voice/` 提供 `SherpaAsr`（模型下载与安装）、`SherpaEngine`（`OnlineRecognizer` 的包装）与返回它们的 `LocalAsrProvider`。
- `app/src/nosherpa/.../voice/LocalAsrProvider.kt` 只有一个返回 `LocalAsr.Disabled`的同名对象。

`sherpa-onnx` 的 AAR 与解压模型用的 `commons-compress` 都声明为`fullImplementation`。`nosherpa` 既不编译上述类，也不合并那两份依赖。实测 arm64 的 `-no-sherpa` 包仍含 `libandroidx.graphics.path.so`、`libbarhopper_v3.so`、`libimage_processing_util_jni.so`、`libjni_cb_term.so`、`libsurface_util_jni.so` 五个原生库（来自 Compose、ML Kit 扫码与终端等常规依赖）；标准包只多一个 `libsherpa-onnx-jni.so`，x86 标准包还多一个 `libonnxruntime.so`。「在同一个类里加一个布尔开关」做不到这一点：`.so` 仍会被打进包，体积不会降。

### 本地识别

端上引擎是 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 的流式识别，模型为 `sherpa-onnx-streaming-zipformer-zh-int8-2025-06-30`（tar.bz2，约 150MB），由用户按需下载到应用私有目录后解压。识别全程在手机上，不需要网络。

它支持边说边出字（浮层实时显示已识别片段），也支持「说完自动停止」：靠 `OnlineRecognizer` 的 `isEndpoint` 判定，静音一段时间后自动收尾，只在「转写来源＝本地识别」且「触发方式＝点击开始」时可用。

### 采集与封装

两种来源共用一条采集循环：`AudioRecord` 以 16kHz 单声道 16 位读取，每次 100ms 一块。差别在块交出去之后去哪：

- **本地识别**：直接 `acceptWaveform` 交给 `OnlineRecognizer`，不落盘，实时片段推给浮层。
- **服务端转写**：原样写入缓存目录下的裸 PCM，结束时由 `WavWriter`在文件开头补 44 字节 RIFF/WAVE 头。

**先写裸数据、收尾补头**是刻意的：边录边写头要在开头预留位置并在收尾回填长度，而内存里攒满 90 秒约 2.9MB。`RandomAccessFile` 一次读取后重写即可，峰值内存是文件大小。

若设备实际采样率与 16kHz 不同，先用 `LinearResampler` 折回再交给引擎或写盘。

**头字段写错时服务端不会报错**（它只看文件名后缀），错误要到播放或识别阶段才暴露，因此 `WavWriterTest` 逐字段断言，而不是只验「文件能打开」。

### 收尾

用户松手或再点一次时，只调用 `AudioRecord.stop()` 并置停止标志，让采集协程自己走到收尾这一步：本地识别调 `inputFinished` 取最后一段文本，服务端转写补头并交文件出来。**服务端路径上不能直接取消采集协程**——取消会跳过补头，产出没有头的文件，服务端仍会接受上传，但识别结果为空。

### 入口开关与可用性

设置项为「显示语音按钮」只决定按钮是否渲染，与来源和可用性无关。`full` 包的来源可在「本地识别」与「服务端转写」之间切换，默认本地识别；`-no-sherpa` 包没有这一组选项，恒为服务端转写。

点麦克风时的判定按来源分开：本地识别要求模型已下载，否则弹「需要先下载识别模型」；服务端转写要求 `TranscriptionProbe`（第 28 节）判定为 `Ready`，否则弹窗说明原因，两者都不会开始录音。

---

## 15、包体体积与 ABI 取舍

早期的 debug APK 达到 **133MB**。构成如下：

| 组成 | 体积 | 处理方式 |
| --- | --- | --- |
| sherpa-onnx `.so` × 4 ABI | 约 98MB | 只保留 `arm64-v8a`（`ndk.abiFilters`） |
| dex（debug 未优化） | 44MB | release 开 R8 后大幅缩小 |
| MiSans 字体 × 2 | 15.8MB | 改为运行时可选取下载 |
| 其它 | 约 10MB | — |

只保留 `arm64-v8a` 后，`.so` 从 98MB 降到 21.4MB，单是 native 一项就减少约 76MB。

这一轮调整后 debug APK 为 **40.6MB**（原 133.65MB，降幅约 70%）。

> **后续变化**：现在改为 `splits.abi` 按架构拆包，四个架构各出一个 APK，都不再是单包。体积与实测状态见 发版记录 7.1、7.2 节。`splits.abi` 与 `ndk.abiFilters` 二选一，同时存在时后者被忽略。

> **当前实测值**（2026-12-24，1.1.0 加入端内插件与 Mermaid 之后）：标准包按架构是 31.3–55.4MB，其中 arm64 为 41.1MB、`x86` 为 55.4MB（多一份 `libonnxruntime.so`）；`-no-sherpa` 的四个包是 16.0–19.3MB，arm64 为 18.6MB。同一架构两个变体的差额就是 `libsherpa-onnx-jni.so`（arm64 上约 22.4MB）。数字会随功能增长而变化，引用时以实测为准。

---

## 16、MiSans 字体：下载包与系统来源

字体本体约 20MB，且只有部分用户需要，因此不随 APK 打包。

### 行为

- 默认使用系统字体。设置页「强制使用 MiSans 字体」开关默认关闭，开启后选择来源：
  - **字体包**：点击下载约 20MB 的单文件可变字体 `MiSansVF.ttf`（2026-12-08 实测 20,093,424 字节）后落到 `files/fonts/`。界面的常规与中等字重由可变轴生成：同一文件按 400 / 500 两档 `FontVariation.Settings` 接入，不再下载两个静态文件。
  - **系统自带**：直接读取设备已有字体文件，优先 `/system/fonts/MiSansVF.ttf` 及其 `/product/fonts/` 实际路径。HyperOS 没有名为 `MiSans` 的 font family，因此按文件加载，不按 family 名探测。
- 系统来源不依赖下载，也不因探测失败禁用；文件不存在或无法解析时保持系统默认字体并给出提示。
- 下载策略：先写入 `.tmp`，校验响应声明的长度与落盘长度一致、且文件不小于 8MB 后**原子改名**；失败则清空临时文件并回到未安装状态。升级后首次下载成功时会删除旧版的 `misans_regular.ttf` 与 `misans_medium.ttf`。
- MiSans 设置区始终使用系统默认字体，避免系统缺字时开关与说明也变成方框。

### 字体如何接入 Compose

Theme 侧不再引用 `R.font.*`，而是把运行时的 `File` 包成 Compose 字体：同一个可变字体文件注册为常规与中等两个 `Font`，分别用 `FontVariation.Settings(FontVariation.weight(400/500))` 选取字重，对应 `AndroidFontKt.Font-Ej4NQ78` 重载。系统来源同样走 `Font(file, weight)`；设置区通过 `SystemFontScope` 使用未套 MiSans 的基础排版。

### 来源与许可

字体从项目的分发地址 `https://dist.csdetr.dpdns.org/MiSansVF.ttf` 下载，版权归小米科技有限责任公司所有。

MiSans 许可协议允许免费商用，但**明确禁止再分发字体本体**。因此本仓库不提交字体文件，应用也不随包分发，只在用户主动点击时运行时下载；系统来源直接读取设备已有文件，不复制、不分发。仓库的 `.gitignore` 已排除 `res/font/*.ttf`，避免误提交。

---

## 17、跨版本适配：2.2.2.post1 与 2.3.0

服务端没有能力发现端口。`/api/capabilities`、`/api/features`、`/healthz` 一类路径在两个版本上都不存在，`/api/status` 与 `/api/health` 返回 404。唯一的版本信息来自 `GET /api/version`：

```json
{"version": "2.2.2.post1"}
{"version": "2.3.0b2"}
{"version": "2.3.0"}
{"version": "2.3.0.post1"}
```

本节先保留 2026-11-01 对预发布 `2.3.0b2` 的比对，再记录 2026-11-19 对正式版 `2.3.0.post1` 的复测。

因此适配只有两条可用路径：**按版本号分支**，或**按状态码兜底**。本节记录两个版本的实际差异，以及客户端据此定下的规则。

### 版本差了多少（2026-11-01，2.3.0b2）

以 `QWENPAW_OPENAPI_DOCS=1` 在临时 HOME 下起独立进程导出 `app.openapi()` 得到两份完整规格：

| 项目 | 2.2.2.post1 | 2.3.0b2 |
| --- | --- | --- |
| 路径数 | 517 | 545 |
| 新增路径 | — | 33 |
| 移除路径 | — | 5 |

2026-11-01 比对时客户端实际使用 **33 条路径**，逐条比对两份规格：

- 33 条的路径与 HTTP 方法在两版**完全一致**；
- 8 个关键端点的 `200` 响应 schema 完全相同；
- 只有两条端点的**参数**有差异，且都是新增可选参数，不影响既有调用：`POST /api/console/chat/stop` 多出 `initiator`（默认空串），`GET /api/models/{provider_id}/pool` 多出 `model_type`（可空）。
- 移除的 5 条里没有一条被客户端调用。

新增的 33 条集中在四块：插件管理（`config` / `enabled` / `unload` /`repair-dependencies` / `dependency-upgrades`）、技能池下载任务、ChatGPT 提供商 OAuth、`/api/runtime/*`，另有 `/api/advisor-mode`、`/api/chats/resolve`、`/api/chats/{id}/decision-settings`。这些能力在 2.2.2 上不存在，不需要为旧版本做降级，说明「当前服务端不支持」即可。

### 被移除的 5 条

| 路径 | 2.2.2.post1 | 2.3.0b2 |
| --- | --- | --- |
| `GET /api/workspace/download` | 200，流式 zip | 404 `Not Found` |
| `POST /api/workspace/upload` | 422（缺 `file` 字段） | 405 `Method Not Allowed` |
| `GET /api/agents/{agentId}/workspace/download` | 200 | 404 |
| `POST /api/agents/{agentId}/workspace/upload` | 422 | 405 |
| `POST /api/desktop/shutdown` | 404 | 404 |

注意后两条的**表现不同**：删掉的路由在 2.3.0b2 上返回 404，而方法不匹配返回 405。`POST /api/workspace/upload` 之所以是 405 而不是 404，是因为同一路径下`file-upload` 系的路由仍以其它方法存在，FastAPI 的路由表对这种情况回 405。由此得出第一条判据：**405 不能当作「端点不存在」**，而 404 也不能反推「端点被删」——路径拼错同样返回 404。

### 客户端据此定的规则

**不依赖任何可被移除的整包端点。** 需要整包能力时改走逐文件路径：

- 目录下载：`GET /api/workspace/tree` 按游标翻完，再对每个文件调`GET /api/workspace/file-download?path=&root=`。两个版本都支持，代价是多几次请求。`tree` 要翻到 `has_more` 为假为止，否则大目录会被静默截断（实测 `digest` 目录返回 `entries` 为空而 `has_more` 为假）。
- 整包上传：改用 `POST /api/workspace/file-upload`（多文件表单）或`POST /api/workspace/project-directory/upload-zip`（整目录 zip）。两者在两版都存在，字段形状也一致。

**不做运行时版本分支。** 理由有三条：

1. 客户端当前**没有**任何调用落在被删的 12 条上，分支没有作用对象。Harness 的 7 条静态路由虽被移除，但 `2.3.0.post1` 会在插件注册后重新挂载同名路径；差异在 provider 形状，用同一 DTO 归一化即可。
2. 版本号不是稳定的能力标识：`2.3.0b2`、`2.3.0`、`2.3.0.post1` 是同一系列的三种写法，能力边界并不按版本号整齐划分；服务端也不提供「这个版本有哪些端点」的接口。
3. 分支一旦引入就必须为每条分支维护一条回归路径，而两版共用的 156 组核心调用目前没有方法或必填字段差异，分支只会增加未被覆盖的代码。

**遇到 404 时按上下文给出说明，而不是按版本猜测。** 现有做法已经符合这一条：登录接口的 404 单独映射成「请求未落到登录端点」（见第 1 节），其余 404 统一为「会话不存在或已被删除」。若将来接入某个只在 2.3.0 系列存在的能力，调用方应就近给出「当前服务端版本不支持该功能」的文案，而不是让用户看到 404 原文。

### 字段层面的两处实际差异

路径一致不等于报文一致。实测两份容器返回的 JSON 有两处差别，都已按可空处理：

| 位置 | 2.2.2.post1 | 2.3.0b2 | 处理 |
| --- | --- | --- | --- |
| `GET /api/token-usage` 的 `cache_hit_rate` | 有调用时为数字 | 无调用时为 `null` | 声明为 `Double?`，界面显示「暂无数据」 |
| `GET /api/models/active` | 只有 `active_llm` | 多出 `default_models` | 忽略未知字段即可，无需建模 |

`cache_hit_rate` 一项要紧：OpenAPI 把它声明为 `number | null`，两版一致，但 2.2.2 在有调用时恰好总是有值，此前把 DTO 写成非空 `Double` 一直没暴露。在干净实例（2.3.0b2 容器首次启动）上拿到 `null` 后，整个响应解析失败，界面报「加载用量失败」。这类「同一字段在空数据时才为 null」的形状只能靠干净实例覆盖，用有数据的实例回归是测不出来的。

同理，`GET /api/agents/{agentId}` 的响应在 2.3.0b2 上多出 `advisor_mode` 整块、少了 `tools.builtin_tools.ast_search` 条目；客户端只读 `approval_level`，多余字段由 `ignoreUnknownKeys` 吸收，不需要处理。

### 2.3.0.post1 复测（2026-11-19）

`2.3.0` 与 `2.3.0.post1` 并不等价：前者仍保留静态 harness 路由，后者把第三方 agent 抽成插件（PR #8426），接口变化集中在这一点。

**路径总量。** 2.2.2.post1 为 517 条，2.3.0.post1 为 562 条，新增 57、移除 12。移除项除 4 条 workspace 整包上传/下载与 `/api/desktop/shutdown` 外，还有 7 条静态 harness 路由；新增项按组为 community 23、agents 13、plugins 6、ChatGPT OAuth 6、runtime 3、advisor-mode 2、skills 2、chats 1、workspace 1。

**客户端调用。** `QwenPawApi.kt` 中 156 组 `/api` 方法+路径调用，除 harness 系列外全部在 2.3.0.post1 上存在。逐条比对参数与 schema：

- 参数只有一处新增：`POST /api/console/chat/stop` 多出可选 `initiator`。
- 客户端用到的组件 schema 无删除字段、无新增必填；新增项均为可选，包括 `default_models`、`advisor_mode`、`decision_model`、`model_type`、`MarkInboxReadRequest.agent_id/source_types`、`InstallPluginRequest.interrupt_tasks` 与技能池 `installation_origin`。
- `ModelConfigRequest.thinking_budget` 新增最小值 1。客户端不发送该字段（会话侧键名为 `budget_tokens`），不受影响。

**Harness 改为插件提供。** `2.3.0.post1` 移除静态 `/api/harnesses` 路由，由 `plugins/_harness_http.py` 的动态网关在插件注册后挂载：

- 未安装 harness 插件时 `GET /api/harnesses` 仍返回 200 与空 `providers`；对未注册后端调用 status/login 等返回 404 `{"detail":{"code":"backend_unavailable","backend_id":"codex"}}`。
- provider 形状改为 `{id, label, plugin_id, status, capabilities, config_fields}`，`status` 为 `available` / `disabled` / `failed`；旧字段 `name/available/installed/authenticated` 不再出现在列表里。
- 探测与登录的请求体仍是 `{settings, device_code}`；status 响应仍带 `installed/authenticated/account`，并补 `available/id/name/capabilities`。详情接口的返回键仍是 `models/servers/skills`。
- 插件目录上架 `qwenpaw-harness-codex` 与 `qwenpaw-harness-qoder`（kind 为 `harness`），可用现有 `POST /api/plugins/install` 按 install_url 安装。
- 新增 `GET /api/agents/backends` 与 `PATCH /api/agents/{agentId}/backend-settings`（`model`、`reasoning_effort`）。智能体的 `backend` 字段并未新增，2.2.2 已存在，客户端从未提供修改入口。

**客户端影响。** 现有页面除 Runtime 页外无需改动。Runtime 页当前只解旧 provider 字段；在 2.3.0.post1 上，未装插件时列表为空，装了插件后每行因缺 `available/name` 被显示为不可用，探测按钮也被禁用。修复不引入版本分支：同一 DTO 同时接受新旧字段，`status` 存在时用它映射可用状态；未安装的后端从插件目录的 `kind=harness` 条目补齐。

**实测边界。** `/api/providers/chatgpt/session` 在远程访问时返回 403「ChatGPT sign-in is only available locally」，移动端不可用；`/api/runtime/clients|connect|shutdown` 在 `qwenpaw app` 服务模式返回 404，属于桌面共享运行时；`/api/community/posts` 未登录即可读取，发帖与同步需要 `/api/community/connection` 的账号连接；`/api/workspace/transcription-model` 返回 `{"transcription_model":"whisper-1"}`，为 2.3.0.post1 新增；`qwenpaw-node-bridge` 0.4.0 在 2.3.0.post1 上正常加载，`/info` 的 capabilities 未变。

---

## 18、服务端头像

四条路径在两个版本上都存在，形状一致，实测自 2.2.2.post1 与 2.3.0b2 两个容器：

| 方法与路径 | 作用 |
| --- | --- |
| `GET /api/profile/avatars` | 清单：`{"selected": id \| null, "history": [{id, mime, created_at}]}` |
| `GET /api/profile/avatars/{identifier}` | 图片字节，响应头 `Cache-Control: private, no-store` |
| `PUT /api/profile/avatars/selection` | 切换当前头像 |
| `POST /api/profile/avatars` | 上传新头像（multipart） |

**只有一个 owner，固定为 `"console"`。** `qwenpaw/user_assets/avatar_routes.py` 里`avatar_owner()` 不读取任何请求参数，一律返回 `"console"`；服务端也没有按智能体或按渠道区分的头像端点。因此客户端只能把这张图用于用户侧，智能体头像继续走本地存储。

服务端上限（`qwenpaw/user_assets/avatars.py`）：单张 2 MB，支持 PNG / JPEG / WEBP / GIF，最长边 16384，历史保留 12 张。客户端不展示历史，只在 `selected` 变化时重新取图。

两个容器初次查询都返回 `{"selected":null,"history":[]}`，即默认未设置头像。这条空数据形状是必须覆盖的：功能在「服务端没有头像」时不能改变任何现有表现。

**图片端点不能走字符串通道。** `QwenPawApi` 的常规请求把响应体读成 `String`，二进制图会按字符集转换而损坏；为此单独开了 `requestBytes`，与 `execute` 同构，只把 `body.string()` 换成 `body.bytes()`。

**不判定 `Cache-Control`，自己按 id 缓存。** 服务端对图片响应写了`private, no-store`，意味着每次请求都会真的走网络；而客户端要在冷启动与断网时都能显示上次的头像，因此把图片落到 `filesDir/server-avatar/{selectedId}.img`，用 id 做文件名，`index.txt` 记当前选中项。id 未变时不重复下载（单张上限 2 MB）。

### 回归方法

```bash
# 清单：未设置头像时应为 {"selected":null,"history":[]}
curl -s http://10.10.0.211:8088/api/profile/avatars
curl -s http://10.10.0.220:8088/api/profile/avatars

# 稳定版
curl -s http://10.10.0.211:8088/api/version
# 预发布版
curl -s http://10.10.0.220:8088/api/version
```

动手改头像缓存逻辑时，注意「换 id 后旧文件必须被清掉」这条——服务端单张上限 2 MB，攒几张就很可观，而旧 id 的图片在客户端没有任何用处。

### 通用回归方法

改协议相关代码后，对两个容器各跑一遍版本探测，再按需切设备侧场景：

设备侧用 `QWENPAW_HOST=10.10.0.220:8088` 跑本地验收脚本的单个场景（`--only A4`）时切到预发布版。**不要在干净实例上跳过用量、列表这类「空数据」页面**，上面那处 `null` 就只在干净实例上出现。

### 若将来必须放弃某项功能

判断标准是「在最新版本上是否仍有等价路径」：

1. 有等价端点（如整包下载 → 逐文件下载）：**改造，不放弃**。
2. 只有旧版本有、且无等价路径：**放弃该功能**，在本文对应条目里写明「2.3.0 起服务端已移除」，并注明最后一次可用版本，避免下一轮重新设计。
3. 只有新版本有、旧版本没有（如插件管理）：**接入，旧版本上按 404 说明不支持**，不做功能降级。「说明不支持」时给安装指引而不是「去启用」——插件被禁用后与未安装不可区分，见第 19 节。

---

## 19、插件探测

客户端需要判断服务端有没有装配套插件（id `qwenpaw-node-bridge`），并据此决定功能入口是禁用还是走替代路径。本节记录 2026-11-03 在两个容器上的实测。

**id 与 HTTP 前缀是两段不同的字符串。** 插件 id 为 `qwenpaw-node-bridge`，但插件路由的 prefix 取 `qwenpaw-node-bridge` 会得到`/api/plugins/qwenpaw-node-bridge/...`，与核心 `plugins.py` 的`/{plugin_id}/status`、`/{plugin_id}/files/{path}` 同层，容易撞车（见下文同名规则）。两端约定插件统一用 prefix `/plugins/qwenpaw-node-bridge`，端点路径因此是`GET /api/plugins/qwenpaw-node-bridge/info`，与 id 保持一致，不再出现缩写形式。

### 端点与两版差异

| 方法与路径 | 2.2.2.post1 | 2.3.0b2 |
| --- | --- | --- |
| `GET /api/plugins` | 200，数组 | 200，数组，多 `status` 与 `diagnostics` |
| `GET /api/plugins/{id}/status` | 200 `{id, loaded, enabled, version}` | 200，同上并多 `status` |
| `GET /api/plugins/{id}` | **404，该路由不存在** | 200 |
| `POST /api/plugins/{id}/enabled` | **不存在** | 存在，body `{enabled, interrupt_tasks}` |
| `GET /api/plugins/{id}/config` | 404（只有 PUT） | 404（只有 PUT） |
| `GET /api/plugins/{id}/enabled` | 404（只有 POST） | 404（只有 POST） |

列表元素形状（2.2 实测）：

```json
{"id":"qwenpaw-hub","name":"QwenPaw Hub","version":"1.0.0","description":"...",
 "author":"QwenPaw Team","enabled":true,"loaded":true,"plugin_type":"hub",
 "frontend_entry":null}
```

2.3.0b2 在同一形状上多出 `status: "active"` 与 `diagnostics: []`。源码见 `qwenpaw/app/routers/plugins.py` 的 `list_plugins` 与 `get_plugin_status`。

### 判定规则

**以插件自己的 `GET /api/plugins/qwenpaw-node-bridge/info` 为准：200 即可用，404 即未检测到。**不查核心的 `GET /api/plugins` 列表，理由如下。

1. **列表判定的两种麻烦，`/info` 都没有。** 查列表要区分 `enabled` 与 `loaded`：loader 尚未初始化时走磁盘扫描（`_list_plugins_from_disk`），返回`enabled: true, loaded: false`，把它当「已启用」会在启动竞态时误判；2.3 上还要再加 `status == "active"`。`/info` 返回 200 本身就说明该插件的router 已注册成功，比列表里的 `loaded: true` 证明力更强。
2. **不要用 `GET /api/plugins/{id}` 查单插件。** 该路由在 2.2.2.post1 不存在（404），2.3.0b2 才有（200）。用它做判定会让稳定版上所有插件都显示为未安装，而 2.2 恰恰是当前基线版本。
3. **不能比 `qwenpaw_version`。** 列表与 `/status` 响应都不含该字段，`plugin.json` 里的`qwenpaw_version.min` 只在安装校验时由服务端读取（`plugins/loader.py` 载入 manifest 后交给 `PluginApi`），不回传到列表。

**未注册的插件路径返回 404，不是 SPA 页面。** 本机 2.2.2.post1 实测`GET /api/plugins/qwenpaw-node-bridge/info` → 404 `{"detail":"Not Found"}`；`GET /api/plugins/qwenpaw-node-bridge/status` → 404 `Plugin 'qwenpaw-node-bridge' not found.`。`_app.py` 的 SPA catch-all 里有 `if full_path.startswith("api/")` 直接抛 404 的分支，因此客户端不必再判断响应体是不是 HTML。

**插件路由不在鉴权白名单里。** `auth.py` 的 `_PUBLIC_PATHS` 与 `_PUBLIC_PREFIXES`都不含 `/api/plugins`，服务端开启登录后访问插件路由需要 token。探测因此只能排在登录之后；验证阶段拿到 401 应记为「待重探」，不能当成未安装。

**插件路由与核心路由同名时命中核心的那条，已实测。** 插件 prefix 被 `registry.py`拼成 `/api` + prefix，核心 `plugins.py` 在模块级先注册，插件路由随后插入。在未安装插件的实例上请求同一前缀下的四个子路径，结果分成两类：

```
GET /api/plugins/qwenpaw-node-bridge/status    → 404 Plugin 'qwenpaw-node-bridge' not found.
GET /api/plugins/qwenpaw-node-bridge/files/x   → 404 Plugin 'qwenpaw-node-bridge' not found
GET /api/plugins/qwenpaw-node-bridge/info      → 404 {"detail":"Not Found"}
GET /api/plugins/qwenpaw-node-bridge/search    → 404 {"detail":"Not Found"}
```

前两条的参数化 detail 说明请求已进入核心 router；后两条连核心路由都没匹配上，落到通用 404。因此 `/status` 与 `/files/**` 是核心为每个插件保留的子路径，**不能给插件自定义**，插件定义同名路由也收不到请求；其余子路径不受此限制。Bridge 实际使用的子路径包括 `/info`、`/search`、`/events`、`/portability/*`、`/ssh`、`/pairing/*`、`/update/*`、`/agent-data/*`、`/plugin-data/*`、`/data`、`/relay/*`、`/plugin-config/*`、`/trusted-addresses`、`/language` 与 `/openapi.json`。

### 禁用与未安装不可区分

禁用插件的方式是把目录改名加 `.disabled` 后缀，发现阶段直接跳过（`plugins/loader.py` 的 `_is_disabled_plugin_dir`）。实测：把 `clawhub-hub` 改名为`clawhub-hub.disabled` 后，运行中的实例仍报告 `loaded: true`——已加载的实例在内存里，要重启才生效；重启后列表只剩 3 个插件，`GET /api/plugins/clawhub-hub/status`返回 404 `Plugin 'clawhub-hub' not found.`，与从未安装的表现完全相同。

因此客户端只设「已检测到」与「未检测到」两态。对未检测到的情况给安装指引，**不要给「去启用」**——对 2.2 而言禁用的插件没有可用的启用开关，把用户引过去只会看到一个不存在的入口。

### 插件能力自述

因为客户端拿不到版本约束，插件自己暴露能力清单：

```
GET /api/plugins/qwenpaw-node-bridge/info
{"plugin_version":"1.1.0","protocol_version":1,
 "server_version":"2.3.1",
 "capabilities":["info","search","sse","portability","ssh","pairing","update","pairing_v2","agent_data","plugin_data","plugin_config","relay"]}
```

客户端按 capability 名开关功能，不按插件版本推断。端点挂在插件自己的 router 上（`api.register_http_router(prefix="/plugins/qwenpaw-node-bridge")`），返回 404 即视为不可用。`protocol_version` 用于将来契约变更时拒绝不兼容的旧插件，客户端只接受 `1`。

`plugin_version` 由插件读 `api.manifest["version"]`，即 `plugin.json` 的 `version`，不另存常量。`server_version` 由插件读 `qwenpaw.__version__`（该模块只有一行版本常量），只用于排查两端配错版本，客户端不据此分支。两个版本号**都只用于展示与排查**。

### 回归方法

```bash
# 探测判定的标准对照：未装应 404，装好后应 200
curl -s -w " | %{http_code}\n" http://10.10.0.211:8088/api/plugins/qwenpaw-node-bridge/info
curl -s -w " | %{http_code}\n" http://10.10.0.220:8088/api/plugins/qwenpaw-node-bridge/info

# 核心列表与单插件状态仍可用于排查，两版都应返回 200
curl -s http://10.10.0.211:8088/api/plugins | head -c 200
curl -s -w " | %{http_code}\n" http://10.10.0.211:8088/api/plugins/qwenpaw-hub/status
```

测禁用态时改完目录必须重启服务端（`screen -S qwenpaw -X quit` 后重开），否则内存里的实例仍报告已加载。测完把目录名改回去再重启一次。
---

## 20、分页的三种形态

服务端的列表类端点有三种分页写法，客户端的 `data/remote/Paging.kt` 把三者归一成「取下一页 / 是否还有更多 / 追加到已有列表」，界面只看条目与 `hasMore`。

| 形态 | 代表端点 | 请求参数 | 响应字段 | 结束判据 |
| --- | --- | --- | --- | --- |
| `limit`/`offset` | `GET /api/console/inbox/events` | `limit`、`offset` | `{items, total}` | **无 `has_more`**；已取条数 ≥ `total` 即结束，`total` 缺失时以「取满一页」为准 |
| `cursor` | `GET /api/workspace/tree` | `cursor`、`limit` | `{entries, has_more, next_cursor}` | `has_more` 为布尔时以它为准；`has_more=false` 时即便带着 `next_cursor` 也一律结束 |
| 仅 `limit` | 备份、日志类 | `limit` | 裸数组或 `{items}` | 短页即结束（返回条数 < limit） |

三条公共护栏，写在 `settle()` 一处：

1. **空页且无游标视为结束。** 服务端已经给不出内容。
2. **游标与上一页相同视为结束。** 服务端没推进游标，继续请求只会死循环；本页已取到的条目保留，不因为游标缺陷丢数据。
3. **空白响应归为结束。** `QwenPawApi.decode` 对空 body 抛 `ApiException(204)`，真正的 HTTP 204 与「200 空 body」在这一层无法区分。干净实例上的「0 条事件」不该弹「服务端返回了空响应」，因此 204 按空页处理；其余异常照原样上抛。

`limit`/`offset` 端点**没有 `has_more`**，这一点容易按 cursor 形态写错：按「有没有下一页字段」实现会永远判成结束，列表只显示第一页。

---

## 21、收件箱

服务端把 cron 执行、自动记忆写入一类的系统消息写进 `WORKING_DIR/inbox_events.json`（上限 5000 条），由 console router 对外提供。以下形状在 2.2.2.post1 实测。

### 端点

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| GET | `/api/console/inbox/events` | 事件列表，支持 `limit`/`offset`/`source_type`/`source_types`/`status`/`agent_id`/`unread_only` |
| POST | `/api/console/inbox/read` | 标记已读，body `{event_ids: [String], all: Boolean}` |
| DELETE | `/api/console/inbox/events/{event_id}` | 删除单条，不存在时 404 |
| GET | `/api/console/inbox/traces/{run_id}` | 该次运行的完整轨迹，不存在时 404 |

`limit` 默认 50、上限 500；`offset` 最小 0。

### 来源类型与筛选语义

`source_type` 只有五个取值，与 web 控制台「推送消息」页的选项一致：

| source_type | 写入位置 | 说明 |
| --- | --- | --- |
| `cron` | `app/crons/manager.py` | 定时任务结果、超时、投递失败 |
| `heartbeat` | `app/crons/heartbeat.py` | 心跳任务结果与超时 |
| `memory` | `agents/memory/reme_inbox.py` | 自动记忆写入 |
| `skill_autoupdate` | `app/routers/skills.py` | 技能自动更新，`agent_id` 固定为 `default` |
| `mail` | `app/mail/monitor.py` | 邮件自动处理 |

审批事件走 `/api/console/push-messages`，不写这五个来源。

**筛选后的计数。** `total` 与 `unread_count` 都是应用 `agent_id`、`status`、`source_type(s)` 之后的数字；`unread_only=true` 只影响 `events`，`unread_count` 不变。因此筛选生效时，顶栏的未读数是「筛选范围内的未读」，不是全局未读；插件 SSE 推来的全局计数此时不能直接覆盖它。

**标记已读不分范围。** `POST /api/console/inbox/read` 带 `all: true` 会清除整库未读，不接受来源或智能体条件。客户端因此在筛选生效时隐藏「全部已读」。

**定时任务不是自动全量写入。** `append_event(source_type="cron", event_type="cron_result")`只在 `job.save_result_to_inbox` 为 true 时执行；该字段为 `null` 时按`not (task_type == "text" and schedule.type == "cron")` 解析，即消息内容类周期任务默认不存。普通执行失败不写事件，只有超时（`cron_timeout`）与投递失败（`cron_delivery_failed_fallback`）会写。

2026-11-08 在 `qp-test`（2.2.2.post1）实测：`source_type=memory` 得 3 条、`source_type=cron` 得 1 条、`agent_id` 指向不存在的智能体得 0 条，`total` 与 `unread_count` 随筛选同步变化。2.3.0b2 的参数一致性尚未回归。

### 响应形状

```json
{"events": [...], "total": 0, "unread_count": 0}
```

**没有 `has_more`。** `total` 与 `unread_count` 都是**过滤之后**的计数：`unread_count` 在 `unread_only=true` 时与 `total` 相等，因此客户端不应在本地推算未读。

### 事件结构

```json
{"id": "uuid", "agent_id": "default", "source_type": "cron", "source_id": "",
 "event_type": "cron_result", "status": "success", "severity": "info",
 "title": "...", "body": "...", "payload": {}, "read": false,
 "created_at": 1793679546.0410624}
```

**`created_at` 是浮点秒**（服务端 `time.time()`），不是 ISO 字符串，也不是毫秒。按 1000 乘后交 `Instant.ofEpochMilli` 格式化；时区必须显式传入，否则本地通过、CI 失败。

轨迹形状：`{run_id, created_at, completed_at, status, meta, events[{at, event}], error?}`，`events[].at` 同样是浮点秒，`event` 是服务端原样的任意结构。

### 删除的连带效果

删除事件时若该 `run_id` 不再被其它事件引用，服务端会同时删掉轨迹，响应返回 `{deleted, trace_deleted, run_id}`。客户端不需要自己判断引用关系。

---

## 22、工具、环境变量与后台策略

三张配置表单的端点。以下形状在 2.2.2.post1 实测与源码确认。

### 工具

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/tools` | 返回**数组**，不是 `{tools: [...]}` |
| PATCH | `/api/tools/{name}/toggle` | **没有请求体**，服务端取反 |
| PATCH | `/api/tools/{name}/async-execution` | body `{async_execution: Boolean}` |
| GET | `/api/tools/{name}/config` | 返回裸配置字典 |
| POST | `/api/tools/{name}/config` | body `{"config": {...}}`，不是扁平字典 |

全部走 `X-Agent-Id` 归属。

工具字段：`name`、`enabled`、`source_plugin_id`、`source_plugin_name`、`category`、`description`、`async_execution`、`icon`、`requires_config`、`config_fields`、`config_values`。

**两处 `null` 会让整份响应解析失败**（实测）：

```json
{"name": "read_file", ..., "category": null, "config_fields": null, "config_values": null}
```

无配置项的工具返回 `config_fields: null` 与 `config_values: null`，不是空数组/空对象；非 select 类型的字段返回 `"options": null`。把任一字段声明成非空集合，整份 `/api/tools` 反序列化失败，页面上表现为「没有可用的工具」——从响应看不出异常。

`config_values` 里的密码类字段已被服务端替换成 `***`。那是占位符不是真值，原样提交会把密钥写成三个星号，客户端必须当作空处理。

**`toggle` 是取反，不是设置目标值。** 批量还原状态时若按「设为启用」的思路调用，会把本就启用的工具逐个关掉；正确做法是先读当前状态，只对与目标不一致的项取反。设置异步走 `/async-execution`，body 必须是 `{"async_execution": bool}`，写成 `{"enabled": bool}` 会得到 422。

**`category` 只在插件工具上有意义。** 内置工具的 `category` 为 `null`，`icon` 服务端下发的是 emoji（如 `🔧`）。官方 Console 的界面分组与图标都不依赖这两个字段：它有一张 `TOOL_PRESENTATION` 静态表（`console/assets/toolPresentation-*.js`），按 `name` 给出分组与一个 lucide 组件；只有 `source_plugin_id` 非空的工具才用 `category`，且 `category` 不在 `files / web / media / agents / runtime / migration` 之列时归入 `other`。客户端照此表实现，见 `docs/ui-guidelines.md` 9.16。

### 环境变量

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/envs` | 返回 `[{key, value}]`，**value 是明文** |
| GET | `/api/envs/catalog` | 规格元数据 |
| PATCH | `/api/envs` | 集合级，body 是扁平 `{"KEY": "value"}`，合并保存 |
| PUT | `/api/envs` | 整体替换 |
| DELETE | `/api/envs/{key}` | 只删自定义变量 |
| POST | `/api/envs/{key}/reset` | 内置变量恢复继承值 |

**`GET /api/envs` 在局域网内直接返回明文密钥。** 服务端只在落盘时加密、读取时透明解密，当前实例 `auth.status.enabled=false` 时任何能连上的人都看得到。客户端默认遮罩，点击才显示，离开页面恢复遮罩；遮罩长度固定，不跟随原值长度。

**`PATCH /api/envs` 是集合级，不是 `/{key}`。** body 是扁平字典，不是 `[{key, value}]` 数组。

**内置变量不能删除，只能重置。** 对 `catalog` 里出现过的 key 调 DELETE 返回400 `Known variable must be reset`；客户端因此只给内置变量提供「恢复默认」。`catalog` 里 `editable=false` 的项连编辑都不允许。实测对`QWENPAW_LLM_MAX_RETRIES` 发 `PATCH` 返回 400 `Environment variable is read-only: …`。

**`catalog` 的元素形状**（`app/routers/envs.py:31-43`，2.2.2.post1 实测 17 项）：

| 字段 | 取值 | 说明 |
| --- | --- | --- |
| `effective_value` | 字符串 | 当前生效值：已配置取落盘值，否则取进程环境变量，再否则取默认值 |
| `source` | `user` / `system` / `default` | 与上一列的选择顺序一一对应 |
| `default` | 字符串 | 代码默认值 |
| `editable` | 布尔 | 等价于 `mutability == "hot_runtime"` |
| `mutability` | `hot_runtime` / `startup_only` | 17 项中只有 `QWENPAW_LLM_STREAM_FIRST_CONTENT_TIMEOUT` 与 `QWENPAW_LLM_STREAM_IDLE_TIMEOUT` 是 `hot_runtime` |
| `readonly_reason_code` | `startup` / `initial_default` / `agent_owned` / `null` | 来源 `envs/registry.py:112-136`；可热改项为 `null` |
| `configured` | 布尔 | 该 key 是否已落盘 |
| `description_key` | 字符串 | i18n 键名，服务端不提供译文正文 |

`startup_only` 的 15 项里，`QWENPAW_WORKING_DIR` 与 `QWENPAW_SECRET_DIR` 属于`_PROTECTED_BOOTSTRAP_KEYS`（`envs/registry.py:181`）：`store.py:362` 在把落盘值注入环境时会跳过它们，因此 `PATCH` 虽然能写进文件，重启后也不会覆盖启动时的值。这两个目录必须先于配置加载确定，只能由启动命令的进程环境变量给出。

#### 新增环境变量

**没有 `POST /api/envs`。** 新增走 `PATCH /api/envs`：`store.py` 的 `update_env_vars`是 `{**old, **updates}`，提交一个此前不存在的 key 即等于创建，未提交的已有项不受影响，响应返回合并后的全量列表。用 `PUT` 会整体替换，省略的 key 会被删掉，不能用于新增。

`envs.py` 的 `_validate_updates` 与 `registry.py` 的校验依次为：

| 规则 | 实现位置 | 违反时 |
| --- | --- | --- |
| key 只含 `[A-Za-z0-9_]`，首字符不能是数字 | `registry.py:16` | 400 `Invalid environment variable name: {key}` |
| `QWENPAW_` 前缀必须全大写 | `registry.py:199-212` | 400 `QwenPaw environment variable must be uppercase: {key}` |
| `editable=false` 的内置项 | `registry.py:199-212` | 400 `Environment variable is read-only: {key}` |
| 与已有项大小写不敏感重名 | `envs.py:52-71` | 400 `Environment variable names conflict: {a}, {b}` |
| 内置 number / float 项的值格式 | `registry.py:215-230` | 400 `Invalid float value for {key}` 等 |

未知 key 与 `value_type == "string"` 的项**不校验内容**，key 与 value 都没有长度上限。提交前服务端只对 key 做 `strip()`，value 原样保存。

客户端在本地做前四条校验，措辞按中文给出；本地拦不住的（例如新增的 key 恰好是内置数值型变量、值格式不符）仍然提交，由服务端的 `detail` 显示回页面。只读判定排在重名判定之前：`catalog` 列出全部 17 个内置项（含未配置的），先查重会让只读项得到「已存在」这句无用提示。

**未配置的内置可写项允许新增**，这是覆盖其默认值的唯一入口；已配置的内置项仍按重名拦下，应去编辑原值。

### 后台策略

| 方法 | 路径 | body |
| --- | --- | --- |
| GET | `/api/settings/offload-policy` | 返回 `{"default_action": "keep_foreground"}` |
| PUT | `/api/settings/offload-policy` | `{"default_action": "keep_foreground" | "offload"}` |

只有这一个字段，取值经正则限定为两个。写入后服务端会热更`coordinator.offload_on_deadline`，不需要重启。

---

## 23、定时任务与工具调用控制

v0.2.0 接入的两组端点。以下形状在 2.2.2.post1 上实测与源码确认。

### 定时任务

路由在 `qwenpaw/app/crons/api.py`（前缀 `/cron`），同时以 `/api/cron/*` 与`/api/agents/{agentId}/cron/*` 两种方式挂载。客户端统一走全局路径加 `X-Agent-Id` 头（`QwenPawApi.baseBuilder` 已注入），不拼 agent 段。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/cron/jobs` | 返回 `list[CronJobSpec]`，**不含运行状态** |
| GET | `/api/cron/jobs/{id}` | `CronJobView`（`spec` + `state`） |
| POST | `/api/cron/jobs` | 新建，body 为 `CronJobSpec` |
| PUT | `/api/cron/jobs/{id}` | **整体替换** |
| DELETE | `/api/cron/jobs/{id}` | 返回 `{"deleted":true}` |
| POST | `/api/cron/jobs/{id}/pause` \| `/resume` \| `/run` | 返回 `{"paused"|"resumed"|"started":true}` |
| POST | `/api/cron/jobs/{id}/promote` | 返回 `CronJobSpec` |
| GET | `/api/cron/jobs/{id}/state` | `CronJobState` |
| GET | `/api/cron/jobs/{id}/history` | `list[CronExecutionRecord]`，按时间倒序 |
| GET | `/api/cron/dispatch-targets` | `{channels, items}`，支持 `channel` / `keyword` / `limit` |

**新建时 `id` 由服务端生成**，客户端传了也会被忽略；`PUT` 时 `spec.id` 与路径不符返回 400。`GET /cron/jobs` 不含状态，状态只在 `/state` 与详情里，因此列表需要二次逐条拉取。

**`meta` 与 `request` 必须原样带回。** `request` 是 `extra="allow"` 模型，`meta` 里带迁移审阅标记。`PUT` 是整体替换，客户端若只序列化自己认识的字段，编辑一次就会抹掉审阅锁与模型覆盖。客户端因此两者都用 `JsonObject` 持有，编辑时只改已知键。实测：给任务写入 `meta.model_override` 与 `request.model` / `request.provider_id` 后，从客户端编辑并保存一次，四个未知键全部保留。

**`save_result_to_inbox` 为 null 时由服务端计算**（`not (text && cron)`），客户端不发这个键。Kotlin 侧用 `explicitNulls = false` 保证序列化结果里没有该键。

**`timezone` 服务端默认 UTC**，客户端必须显式传。客户端不做国际化，一律按`Asia/Shanghai`（UTC+8）创建与展示，不读设备时区，也不跟随服务端：跟随设备会让同一份任务在不同设备上得到不同表达式，而服务端的 UTC 默认会让任务在凌晨触发。

**`silent` 只对 agent 任务有效**，text 任务带 silent 会被 422 拒绝。

**服务端会把 `dow` 归一化成三字母缩写。** 客户端发 `0 9 * * 1,3`，`POST` 的响应里是 `0 9 * * mon,wed`（`app/crons/models.py::_crontab_dow_to_name`）。读取自己创建的任务时必须两种写法都认，否则每次编辑都会退化成「直接编辑」。`cron` 支持 5 段与可归一化的 4 段、3 段写法，6 段（带秒）返回 422。

**409 有两种含义**：导入任务未审核（`PermissionError: Imported cron job requires explicit promotion`）与状态冲突。前者要展示「需先确认」并给「审核通过」入口，不能统一报「操作失败」。

**`promote` 之后任务仍是禁用状态。** 实测 `promote` 的响应 `enabled=false`，`meta.portability.requires_review` 变成 false，但顶层 `meta.safety` 仍保留`disabled_until_explicit_promotion`。判定是否待审核只能看 `portability.requires_review`。

| `CronJobSpec` 字段 | 说明 |
| --- | --- |
| `id`、`name`、`enabled` | `id` 由服务端生成 |
| `schedule` | `type` 取 `cron` / `once`；`timezone` 客户端恒为 `Asia/Shanghai` |
| `task_type` | `text` / `agent` |
| `text` | `task_type=text` 时必填 |
| `request` | `task_type=agent` 时必填，`extra="allow"` |
| `dispatch` | `{type: "channel", channel, target: {user_id, session_id}, mode, silent}` |
| `save_result_to_inbox` | 为 null 时服务端计算 |
| `runtime` | `max_concurrency=1`、`timeout_seconds=120`、`misfire_grace_seconds=600`、`share_session=false`、`tool_safety=false` |
| `meta` | 任意字典 |

**服务端时区对照用 `GET /api/config/user-timezone`。** 返回 `{"timezone": "<IANA 名>"}`，只读不改。不一致时客户端把同一触发时刻在两个时区下并排列出。已保存任务的时间取服务端返回的 `next_run_at`（含偏移，如 `2026-11-04T09:00:00+08:00`），不在本地重算；表单里未保存的草稿才在本地按 `Asia/Shanghai` 推算。

### 工具调用控制

路由 `qwenpaw/app/routers/tool_calls.py`（前缀 `/tool-calls`），按 `session_id` 定位，不按 agent。

| 方法 | 路径 | 状态码 |
| --- | --- | --- |
| GET | `/api/tool-calls/{session_id}` | 返回 `{items, total}` |
| GET | `/api/tool-calls/{session_id}/{id}` | `ToolCallInfo` |
| POST | `/api/tool-calls/{session_id}/{id}/cancel` | 202，body `{force: Boolean}` |
| POST | `/api/tool-calls/{session_id}/{id}/offload` | 202，**没有请求体** |
| POST | `/api/tool-calls/{session_id}/{id}/extend-deadline` | 202 |
| GET | `/api/tool-calls/{session_id}/{id}/output` | `{tool_call_id, is_closed, final_state, content}` |
| GET | `/api/tool-calls/{session_id}/{id}/stream` | SSE |

**`extend-deadline` 的 body 是 `{seconds?, no_deadline, target}`。**`target=offload` 只能用于 running；`target=kill` 对 running 与 offloaded 都可用，但超过 `max_internal_timeout_secs` 会被拒绝。成功响应带回最新的`offload_remaining` / `kill_remaining` 快照。

**失败分三档**：404 表示条目不存在或已过缓存期，409 表示状态已变化（实测对已结束条目取消返回 409 `Cannot cancel`）。

**`started_at` 是 monotonic 秒，不是 epoch**，只能用于对照 `elapsed`，不能当时间戳显示。`offload_remaining` / `kill_remaining` 是取回时的快照，界面倒计时需要自己按已过时间递减。

**`/stream` 没有 `event:` 行、没有重放。** 只发`data: {"type":"chunk","data":{...}}` 与结尾的 `data: {"type":"done"}`；晚订阅只能拿到 `done`。因此实时输出只是加分项，`/output` 才是权威值。

**完成后的条目只在缓存里保留约 60 秒**，之后一律 404。

**`tool_call_id` 就是聊天 SSE 里 `plugin_call` 的 `call_id`**，客户端 `ToolCard.callId`已经持有，不需要另加字段。

---

## 24、配套插件端点

配套插件（`QwenPaw-Node-Bridge` 仓库，id `qwenpaw-node-bridge`）只补核心没有的能力。两端之间只有「路径 + 响应形状」这一层契约，版本号各自编号。

### 自述端点

```
GET /api/plugins/qwenpaw-node-bridge/info
```

```json
{"plugin_version":"1.1.0","protocol_version":1,
 "server_version":"2.3.1","capabilities":["info","search","sse","portability","ssh","pairing","update","pairing_v2","agent_data","plugin_data","plugin_config","relay"]}
```

未安装返回 **404**；服务端开启登录而请求没带 token 返回 **401**。两者含义完全不同：前者是「没装」，后者是「现在问不了」。

### 会话全文检索端点

```
GET /api/plugins/qwenpaw-node-bridge/search?q=<关键词>&limit=20&cursor=<偏移量>
```

```json
{"items":[{"session_id":"mobile-70d0c538","msg_id":"0b1f485e…","role":"assistant",
  "created_at":"2026-11-01T01:21:49","snippet":"…[sleep]…","score":-3.42}],
 "next_cursor":20,"total":31}
```

`q` 为空白时返回 **400**；`limit` 默认 20、上限 50；`cursor` 是**偏移量**而不是记录 id，因为 `seq` 只在单个 `history.db` 内唯一。

两条取值规则都由实测确定，都与直觉相反：

1. **`session_id` 是 `history.db` 的 `session_id` 列，不是 `/api/chats` 的对话 `id`。**两者在 `mobile-*` 形态下恰好一一对应，但 Web 端的历史会话会出现一个`session_id` 挂多个对话（实测 `1793496108871-ciozfnb` 对应三个对话）。拿它直接请求 `/api/chats/{id}` 会返回 404 并让客户端误判为断线，必须先到对话列表换出 `id`。
2. **`msg_id` 取 `dedup_key`（即消息对象的 `metadata.original_id`），不能用消息 `id`。**`GET /api/chats/{id}` 每次请求都会重新生成消息 `id`，同一段内容两次请求拿到的值不同，只有 `original_id` 稳定。滚动定位按它匹配。

检索走两路：含 CJK 的查询用 `LIKE` 并在插件侧截取片段，其余用 FTS5 的 `snippet()` 与`bm25()`（`bm25` 返回负值，插件取负后作为 `score`）。`conversation_history_fts` 的 `tokenize='porter unicode61'` 不支持中文分词，连续汉字会被当作单个 token，FTS 对中文查询无效。

消息范围限定 `kind in ('context_msg','model_turn')`。`history.db` 的 `kind` 只有`context_msg`（用户消息）、`model_turn`（助手正文）、`tool_result`（工具输出）三种，**没有 `kind='message'`**——那是 API 响应里的 `type` 字段值，照它写条件一条也查不到。`tool_result` 体积大且检索价值低，排除。

命中片段用 `[` `]` 包裹，客户端把方括号渲染成高亮色，不原样显示。

### 事件流端点

```
GET /api/plugins/qwenpaw-node-bridge/events
Accept: text/event-stream
```

```
event: ready
data: {"protocol_version":1}

event: inbox
data: {"unread_count":3}

event: approval
data: {"pending":1}
```

连接建立后先发 `ready`，随后各发一次 `inbox` 与 `approval` 的当前值，此后只在数值变化时推送。插件每 2.5 秒在连接内部轮询一次 `inbox_store.query_events(limit=1)` 的未读数与`approvals.get_approval_service()._pending` 的条数，客户端断开即退出生成器。

**只推这两类，不含 `cron`。** 定时任务的 `CronManager` 按 workspace 隔离，取摘要需要请求上下文里的智能体标识，而插件的事件生成器里没有 `Request`，拿不到当前 workspace。客户端因此保留原有的定时任务轮询，事件流只覆盖收件箱与审批。

### 客户端判定的三态

| 判定 | 条件 | 界面 |
| --- | --- | --- |
| 已检测到 | 200 且 `protocol_version == 1` | 已检测到 QwenPaw Node Bridge v{plugin_version} |
| 未检测到 | 404，或 200 但 `protocol_version != 1` | 未检测到配套插件 |
| 尚未检测 | 401 / 403，或连不上且此前无结论 | 尚未检测 |

**`protocol_version` 更大时按「未检测到」处理**：契约已变更，旧客户端不该继续使用该插件的端点。功能开关一律看 `capabilities` 里的名字，不比对 `plugin_version`——靠版本号推断能力会让两端各维护一张对照表，迟早对不上。

**没有「已禁用」这一态。** 禁用插件是把目录改名为 `.disabled`，发现阶段直接跳过，重启后列表里消失、端点返回 404，与从未安装完全一致。因此界面不提供「去启用」。

### 插件侧的路径约束

核心 `plugins.py` 已经注册了同前缀下的 `/status` 与 `/files` 下任意子路径，且**先于插件 router 匹配**：请求 `/api/plugins/qwenpaw-node-bridge/status` 时核心会返回 `{"detail":"Plugin 'qwenpaw-node-bridge' not found."}` 的 404，请求根本到不了插件。核心保留的只有 `/status` 与 `/files/**` 这两类；`/info`、`/search`、`/events` 以及后续新增的 `/portability`、`/ssh`、`/pairing`、`/update`、`/agent-data`、`/plugin-data`、`/data`、`/relay`、`/plugin-config`、`/trusted-addresses`、`/language`、`/openapi.json` 等子路径都可以安全使用。

三条加载器约束（`qwenpaw/plugins/loader.py` 与 `architecture.py` 核对）：

1. 后端入口必须导出名为 `plugin` 的对象并实现 `register(api)`；
2. `register_http_router(router, prefix=…)` 的 prefix 不能是 `/`，也不能与其他插件重复；
3. 只用核心没有的子路径。

### 安装与校验

`qwenpaw plugin validate` 的参数是**目录**而不是 zip：源码里按`plugin_path / "plugin.json"` 读取清单，对 zip 执行会报 `plugin.json not found`。打包后的 zip 只能在 `plugin install` 时使用。

---

## 25、运行中历史、分组默认值与交付文件形状

本节记录 2026-11-07 一轮修复中实测到的服务端行为，几条都会直接影响客户端取值。

### 25.1 运行中的 `GET /api/chats/{id}` 不完整

生成过程中请求会话详情，返回的 `messages` **只包含已落库的轮次**：本轮用户消息与正在生成的正文都不在里面，`status` 为 `running`。

实测（2.2.2.post1）：发出消息后立即取详情，`messages` 条数与刷新前一致，最新一条仍是上一轮的回答；生成结束后再取，本轮的问与答才出现。

因此客户端不能把 `/api/chats/{id}` 当作「当前界面应该显示的全部内容」：刷新、切走再返回、进程重开后，若直接用服务端历史覆盖界面，本轮用户消息会消失。正确做法是**以服务端历史为底，再拼本地仍在生成的那一段**，并把本地尾部截到最近一条用户消息（见 [ui-guidelines](ui-guidelines.md) 3 节）。

### 25.2 分组的默认值

`GET /api/chats/groups` 里，内置分组之一满足 `kind == "default"`，其 `id` 为 `default`，`name` 为 `Uncategorized`（客户端显示「未分组」）。另外两个内置分组的 `kind` 是 `scheduled` 与 `subagent`。

把一个会话移回默认分组时，请求必须写默认分组的 `id`：

```json
PUT /api/chats/{id}
{"group_id": "default"}
```

写成 `{"group_id": null}` 会被拒绝，返回 **400 `Unknown chat group: None`**。客户端原先在「未分组」选项里发 `null`，界面没有报错（错误被 `runCatching` 吞掉），表现是「点了没反应」。默认分组的 id 应从 `GET /api/chats/groups` 取，取不到时才退回字面量`default`。

**客户端不再合成前置的「未分组」选项。** 服务端已经返回 `kind == "default"` 的条目，再合成一个会让对话框出现两个「未分组」。移动对话框显式过滤 `kind == "default"`，用自己的前置项表示「未分组」。

### 25.3 `send_file_to_user` 的两种输出形状

同一个工具，按文件格式给出两种不同的 `output`：

| 格式 | `source` | 内容 |
| --- | --- | --- |
| png | `{"type":"base64","media_type":"image/png","data":"…"}` | 字节内联在 JSON 里 |
| webp | `{"type":"url","url":"file:///tmp/bridgetest.webp"}` | 只有服务端本地路径 |

webp 这种没有内联字节，客户端要自己把 `file://` 绝对路径换成预览端点`GET /api/files/preview/{path}` 才能显示缩略图。**不能按 `media_type` 判断是不是图片**：webp 这一条会把 `media_type` 标成 `application/octet-stream`，只能按文件名扩展名判断。

实测：卡片正常出现，缩略图由预览端点渲染，点击可全屏预览。

### 25.4 服务端 keep-alive 是 5 秒

用同一个 TCP 连接连续发两次 `GET /api/version`，中间空闲：

| 空闲 | 结果 |
| --- | --- |
| 2 秒 | 复用成功，200 |
| 4 秒 | 复用成功，200 |
| 8 秒 | `RemoteDisconnected`，对端已关闭连接 |

这对应 uvicorn 的默认 `--timeout-keep-alive 5`。

**因此「验证连接」这类低频探测不能复用连接池。** 两次验证的间隔通常远超 5 秒，池里的连接早已被服务端关闭；复用它只会读到 EOF，把「地址是通的」误报成「网络中断」。探测客户端改为不保留连接（`ConnectionPool(0, 1, NANOSECONDS)`），每次重新握手。实测：同一实例间隔 60 秒连续验证两次，均返回「连接正常，服务端 2.2.2.post1，QwenPaw Node Bridge v0.1.0」。

### 25.5 验证连接时的插件探测需要 token

`GET /api/plugins/qwenpaw-node-bridge/info` 在服务端开启登录且请求没带 token 时返回 401。因此：

- **编辑已有实例**时，验证连接带上已保存的 `token`，能读到 `plugin_version`（实测 `v0.1.0`）；
- **新增实例**（填表添加、引导式第 1 步）此时还没有 token，401 只能显示「配套插件状态未能确认」；安装情况在保存后由设置页「配套插件」行给出。

---

## 26、工作区文件

四个读端点、一个目录浏览端点、一个下载端点，以及保存、上传与上传上限三个写侧端点。2026-11-10 在 2.2.2.post1 与 2.3.0b2 上逐条实测，两版形状一致，客户端因此不做运行时版本分支（`browse-dirs` 只在 2.2.2.post1 上验过）。

### 26.1 目录

`GET /api/workspace/tree`

| 参数 | 必填 | 说明 |
| --- | --- | --- |
| `root` | 是 | `workspace` / `project` / `project:<digest>` / `memory`；`.` 返回 400 |
| `path` | 否 | 相对根的目录路径；空表示根 |
| `limit` | 否 | 默认 200 |
| `cursor` | 否 | 上一页的 `next_cursor` |

响应 `{directory, entries[], has_more, next_cursor}`，条目字段：

- `kind`：`directory` / `file`
- `preview_kind`：`directory` / `text` / `binary` / `image`
- `size`、`modified_at`、`name`、`path`

三条要点：

1. `preview_kind` 是「能否按文本渲染」的唯一依据，不要按扩展名猜。二进制文件被当作文本读取会得到一段乱码，而不是报错。
2. `path` 是相对根的路径，可直接回传给 `file-content` 与 `file-download`。
3. 未绑定项目目录时 `root=project` **不报错**，会回落为默认工作区；只有 `root=project:<digest>` 才返回 403 `Not a bound project directory`。客户端因此无法区分「已绑定」与「回落」，界面上不显示「未配置项目目录」的错误态。

### 26.2 文本片段

`GET /api/workspace/file-content?root=...&path=...&offset=...&limit=...`

响应 `{content, encoding, eof, etag, limit, next_offset, offset, path, truncated}`。

- `limit` 是**字节**上限，不是字符数。
- 服务端会把 `next_offset` 对齐到 UTF-8 字符边界，可能略大于请求的 `limit`；按 `next_offset` 继续取并直接拼接是无损的。
- 读到 `eof == true` 才算结束，不能按「本页短于 limit」判断。

### 26.3 记忆

- `GET /api/workspace/memory`：响应是**裸数组**，没有外层对象。元素字段为 `filename`（相对记忆根，可含子目录）、`path`（绝对路径）、`size`、`created_time`、`modified_time`。这一版没有分页参数。
- `GET /api/workspace/memory/{md_path}`：响应 `{content}`，一次给出全文。`md_path` 需要逐段 URL 编码。

记忆根没有可逐级浏览的目录结构，客户端把它呈现为平铺列表，也不提供下载：下载端点没有对应的记忆根依据。

### 26.4 目录浏览

`GET /api/workspace/project-directory/browse-dirs?path=...&show_hidden=true`

给「智能体工作区」弹窗用：按**服务端绝对路径**列出下一级目录，与 26.1 的相对根浏览是两套接口。

响应：

```json
{"current": "/home/user", "parent": "/home", "dirs": [{"name": "work", "path": "/home/user/work"}]}
```

- `current` 是本次实际读取的目录（`~` 会被展开成家目录）；`parent` 到达根时为 `null`。
- `dirs` 只含子目录，不含文件；`path` 是绝对路径，可直接回传给本端点。
- **`show_hidden=true` 必须固定传。** 不带这一项时服务端会过滤掉以点开头的目录，而某些工作区目录本身就在隐藏路径下，结果是 `dirs` 为空，界面上看起来像「这个目录下没有子目录」。带上之后两种情况的返回才与用户预期一致。
- 路径不存在或没有权限时返回非 200，客户端按失败处理，不改写输入框里的路径。
- 不能复用 26.1 的 `tree`：`root=project:/tmp` 这种把绝对路径塞进 `root` 的写法返回 403。

### 26.5 下载

`GET /api/workspace/file-download?root=...&path=...`

- 成功时 200 + `application/octet-stream`，长度由 `content-length` 给出。
- 失败时返回 JSON `{detail}`，路径不存在是 404。
- **不要依赖 `Range`。** 响应头带 `accept-ranges: bytes`，但请求带 `Range` 仍返回200 + 完整内容，不会返回 206。因此客户端不做续传，中断后整文件重下。
- 目录整包下载由客户端逐文件调用本端点完成，不使用整包接口。

### 26.6 保存

`PUT /api/workspace/file-content?root=...&path=...`

请求体 `{"content": "..."}`，`content` 是整篇文本，不支持按区间写回。

| 头 | 说明 |
| --- | --- |
| `If-Match: <etag>` | 与 26.2 取到的 `etag` 做**字符串全等**比较，`W/` 前缀与引号都要原样回传 |
| 不带 `If-Match` | 跳过并发校验，直接覆盖，用于「强制覆盖」 |

响应：

- 200：`{etag, path, size}`，`etag` 是写入后的新版本，下一次保存要用它。
- 409：`{"detail":"File changed on disk"}`，文件已被外部改写。
- 422：`content` 不是字符串。

两条限制来自端点形状而非客户端取舍：写入是整篇覆盖，所以只能在 `eof == true`之后编辑，否则写回会把未加载的部分截断；记忆根没有本端点，固定只读。

### 26.7 上传

`POST /api/workspace/file-upload?root=...&path=...&conflict=overwrite|skip`

- 请求是 `multipart/form-data`，字段名 `files`。服务端声明为 `list[UploadFile]`，客户端每个请求只放一个文件，按文件逐个上报进度。
- 落到服务端的文件名取 multipart 的 `filename`，与本地暂存文件的名字无关；暂存文件在 `cacheDir` 里是随机名，不能拿它的名字直接上传。
- `conflict` 不传时同名文件返回 409，`detail` 是**对象**而非字符串：`{"code":"upload_conflict","files":["a.txt"]}`。
- 200：`{"files":[{name,path,size,status}]}`，`status` 为 `uploaded` 或 `skipped`；`conflict=skip` 时同名文件计入 `skipped`。
- 目录不存在：404 `Upload directory not found`。

### 26.8 会话工作区与请求作用域

聊天入口的文件页会按当前对话的项目目录解析 `root=project`。服务端通过请求头区分作用域，二者互斥：

- `X-Chat-Id: <chatId>`：使用该对话的项目目录；没有会话覆盖时回落到智能体默认。
- `X-Session-Project-Dir: <绝对路径>`：尚未创建对话时的暂存目录。

`tree`、`file-content`、`file-download`、`file-upload`、`file-metadata` 与 `watch` 都接受这两个头；客户端在聊天入口统一附带，智能体配置入口不带。

会话目录端点：

- `GET /api/chats/{id}/project-dirs` → `{project_dirs:[{path,label}], source, agent_project_dir}`；`source` 为 `session` 时表示当前对话有独立目录，否则回落智能体/工作区。
- `PUT /api/chats/{id}/project-dirs`，body `{project_dirs:[{path,label?}]}`，第一项为主目录。
- `DELETE /api/chats/{id}/project-dirs`，删除会话覆盖，恢复跟随智能体默认。

智能体默认目录仍用 `/api/workspace/project-directory/dirs`。控制台的同步语义是：勾选「以后新任务默认使用此工作区配置」时先写智能体默认，再写会话；第二步失败不回滚第一步。

客户端「远端选择」页的能力边界：目录可用 `browse-dirs` 沿服务端任意绝对路径浏览；文件只能用 `workspace/tree` 在 `root=project`/`root=workspace` 内枚举，输出「工作区绝对根 + 相对路径」。服务端没有任意绝对目录的文件列表接口，界面会明确说明文件选择限定在当前工作区内。

### 26.9 上传上限

`GET /api/settings/upload-limit` → `{"upload_max_size_mb": null|number}`。

`null` 表示不限制。服务端**不据此拦截**上传，这个值只供客户端提前提示与跳过，因此取值失败时不阻断上传。

---

## 27、备份与检查点

备份归档与工作区检查点两块，2026-11-11 核对。两个版本的源码逐文件比对无差异：`app/routers/backup.py`、`app/routers/checkpoints.py`、`backup/models.py`、`checkpoints/models.py`、`backup/_backup_helpers.py`、`backup/_utils/signing/trust.py`在 2.2.2.post1 与 2.3.0b2 上完全一致，客户端因此同样不做运行时版本分支。

运行期实测：`GET /api/backups` 在两版都返回**裸数组**，元素含 `accepted_via_trust`；`/status` 在 `qp-test-prerelease` 容器里返回 500，原因是容器内服务进程的 `PATH` 找不到 `git`，属于测试环境问题，不改契约结论。

### 27.1 备份端点

前缀 `/api/backups`，与当前选中的智能体无关，`X-Agent-Id` 照常注入但不参与路由。

| 方法 | 路径 | 返回 |
| --- | --- | --- |
| GET | `/api/backups` | **裸数组** `[BackupMeta]`，`signature` 被置空 |
| GET | `/api/backups/{id}` | `BackupDetail` = `BackupMeta` + `workspace_stats: {agent_id: {files, size}}` |
| POST | `/api/backups/jobs` | 202 `BackupJobSnapshot`；已有任务或恢复进行中返回 409 |
| GET | `/api/backups/jobs/active` | `BackupJobSnapshot` 或 JSON `null` |
| GET | `/api/backups/jobs/{job_id}` | `BackupJobSnapshot`；不存在 404 |
| GET | `/api/backups/jobs/{job_id}/events` | SSE，帧是**完整快照** |
| POST | `/api/backups/jobs/{job_id}/cancel` | `BackupJobSnapshot` |
| POST | `/api/backups/{id}/restore` | `{"ok": true, "preserved_local_keys": [...]}` |
| GET | `/api/backups/{id}/export` | zip 流，带 `Content-Length` |
| POST | `/api/backups/import` | multipart，字段 `file`、`pending_token`、`trust_mode` |
| POST | `/api/backups/delete` | `{"ids": [...]}` → `{"deleted": [...], "failed": [{id, error}]}` |

`BackupMeta` 字段：`id`、`name`、`description`、`created_at`（ISO 8601 带偏移）、`version`、`scope`、`agent_count`、`qwenpaw_version`、`system_info`、`accepted_via_trust`。

`BackupScope`：`include_agents`、`include_global_config`、`include_skill_pool` 默认 `true`，`include_secrets` 默认 `false`。

`CreateBackupRequest`：`name`、`description`、`scope`、`agents`。**`agents` 必须是显式列表**，即便是「全部智能体」也不能省略；`scope.include_agents=false` 时才可为空。

`BackupJobSnapshot`：`job_id`、`backup_id`、`status`（`pending|running|cancel_requested|completed|failed|cancelled`）、`phase`（`preparing|agents|finalizing`）、`percent`（整数）、`current_agent`、`agent_index`、`total_agents`、`result`、`error`。

`RestoreBackupRequest`：`mode`（`full|custom`，默认 `custom`）、`include_agents`、`agent_ids`、`include_global_config`、`include_secrets`、`include_skill_pool`、`default_workspace_dir`、`preserve_local_protected_config`、`trust_mode`。

### 27.2 备份的两类错误体

导入与恢复都要按 `detail` 的类型分流，不能一律取字符串：

- **重名**：409，`{"detail": "backup_conflict", "existing": BackupMeta, "pending_token": "..."}`。用 `pending_token` 重发（**不再上传文件**）即覆盖，服务端删除临时文件。
- **签名不可信**：400，`detail` 是**对象** `{"code": ..., "message": ...}`。`code` 为 `backup_legacy_unsigned` 或 `backup_signature_mismatch` 时，可分别用 `trust_mode="legacy"` / `"foreign"` 显式信任；`backup_unknown_signature_scheme` 没有信任通路，只能拒绝。
- **忙**：409，`detail` 是字符串（任务与恢复互斥）。

信任会以本机密钥重新签名，之后该备份不再有「未签名」状态，界面必须提前写明。

### 27.3 任务进度 SSE

`GET /api/backups/jobs/{job_id}/events`：

- 每个 `data:` 帧是一份完整快照，直接替换状态，不需要合并字段。
- 每 15 秒一行 `: heartbeat`，是注释行，不产生状态。读取器按空行切帧、只收集 `data:` 行，被忽略的注释行不会打断帧。
- 终态（`completed` / `failed` / `cancelled`）之后服务端结束流；客户端也应在收到终态后主动停止。
- 任务状态只在服务端内存里。断流后重新订阅可能 404，此时应以 `GET /jobs/{id}` 的最后一次成功结果为准，并刷新列表，而不是持续报错。
- 鉴权与其他端点一致走 `Authorization` 头，`Accept: text/event-stream` 固定传。

### 27.4 检查点端点

前缀 `/api/workspace/checkpoints`，**按智能体隔离**：服务端用 `get_agent_for_request`取工作区，客户端靠 `baseBuilder` 注入的 `X-Agent-Id` 命中当前智能体。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/status` | `{auto_enabled, has_checkpoints, workspace_dir}` |
| PATCH | `/auto` | body `{enabled}` → `{auto_enabled}` |
| GET | `/graph?limit=500` | `{nodes, sessions, summary, truncated}`，`limit` 取 1–1000 |
| POST | `/snapshot` | `{session_id, user_id, channel, name}` → `{ref, commit, tree, parent_commit, timestamp_ms}` |
| POST | `/restore/preview` | 与 `/restore` 同 body，返回 `dry_run: true` 的结果 |
| POST | `/restore` | 执行回滚 |
| GET / PATCH | `/gc/settings` | `{gc_keep_count, gc_keep_days, pre_restore_retention_days}` |
| POST | `/gc/preview` | `{compact, keep_count, keep_days, pre_restore_days}` → `{deleted_refs, kept_refs, dry_run}` |
| POST | `/gc` | 同上，`dry_run=false` |
| DELETE | 前缀本身 | `{reset: true, auto_enabled}` |

节点字段：`ref`、`kind`（`auto|snap|pre-restore|sha`）、`session_key`、`name`、`commit`、`sha`（`commit[:12]`）、`timestamp_ms`（epoch 毫秒）、`subject`、`query`、`channel`、`restore_index`、`parent_commit`、`is_head`、`user_id`、`session_id`、`session_title`。

`sessions[]`：`session_key`、`session_id`、`user_id`、`channel`、`title`、`archived`。`summary`：`total`、`auto`、`snapshots`、`safety`、`heads`。

三条约束：

1. 回滚目标是 `commit`，不是 `target`；服务端接受完整 commit、≥7 位前缀、`ref` 与 `#序号`，客户端统一传节点上的完整 `commit`。
2. `RestoreResult` 是 dataclass 的 `asdict`，其中元组序列化为 **JSON 数组**（`restored_paths`、`deleted_paths`、`file_paths`）。
3. `include_files=true` 且 `files` 为空时 `/restore` 返回 400`Select at least one file before restoring files.`；预览的 `file_paths` 是候选文件，界面据此做多选。

`/status` 返回 400 表示该工作区不是 git 仓库。界面应降级为只读并显示服务端原文，不猜测原因，也不补自动初始化。

### 27.5 清理与重置

- `PATCH /gc/settings` 三项范围：`gc_keep_count` 0–1000000、`gc_keep_days` 0–36500、`pre_restore_retention_days` 0–36500。客户端先做整数与范围校验，非法时不发请求。
- `/gc/preview` 与 `/gc` 的 `compact` 对应「压缩仓库对象」，会改变仓库对象数量，执行前要按破坏性操作确认。
- `DELETE /api/workspace/checkpoints` 删除当前工作区的全部检查点（自动、手动与恢复前快照），返回 `{reset, auto_enabled}`。`auto_enabled` 保持原值，重置后仍按开关继续产生检查点。

---

## 28、语音转写

六个路径、八个方法，2026-11-14 在 2.2.2.post1 与 2.3.0b2 上逐条实测，形状一致。两版唯一差异：`/transcription-providers` 在 2.3.0b2 上多一项 `opencode`，属新增可选条目。

| 方法 | 路径 | 作用 |
| --- | --- | --- |
| POST | `/api/workspace/transcribe` | multipart，字段 `file`；成功返回 `{"text":"..."}` |
| GET/PUT | `/api/workspace/transcription-provider-type` | `{"transcription_provider_type":"disabled"\|"whisper_api"\|"local_whisper"}` |
| PUT | `/api/workspace/transcription-provider` | `{"provider_id":""}`，空串表示未选定 |
| GET | `/api/workspace/transcription-providers` | `{"providers":[{id,name,available}],"configured_provider_id":""}` |
| GET | `/api/workspace/local-whisper-status` | `{"available":false,"ffmpeg_installed":false,"whisper_installed":false}`；2.3.1 起另含插件字段，见第 41 节 |
| GET/PUT | `/api/workspace/audio-mode` | `{"audio_mode":"auto"\|"native"}` |

客户端只用前四组；`audio-mode` 是「收到的语音消息如何交给模型」的服务端策略，`local-whisper-status` 只用于判定 `local_whisper` 档位是否装齐依赖。2.3.1 起本地 Whisper 改为插件提供，安装走 `POST /api/workspace/local-whisper-install`（202），启用走 `POST /api/plugins/local-whisper/enabled`，详见第 41 节。

### 28.1 `transcribe` 的四套失败形状

`detail` 在不同原因下的 **JSON 类型都不一样**，按字符串统一处理的写法必然出错：

| 场景 | 状态码 | `detail` |
| --- | --- | --- |
| `transcription_provider_type=disabled` | 400 | 对象 `{"code":"TRANSCRIPTION_DISABLED","message":"…"}` |
| 扩展名不在白名单 | 400 | 对象 `{"code":"UNSUPPORTED_FILE_TYPE","message":"…"}` |
| 已启用但 provider 不可用 / 调用失败 | 500 | 字符串 `"Transcription failed. Check provider configuration."` |
| 缺 `file` 字段 | 422 | FastAPI 校验数组 `[{"type":"missing",…}]` |

客户端按状态码 + `detail` 里的 `code` 分流，映射表在 `voice/ServerTranscriber`。**500 不能报成网络问题**：它明确指向服务端的 provider 配置，两种处置完全不同。

允许的扩展名：`.webm .mp4 .m4a .wav .mp3 .ogg .flac`，服务端对文件名 `lower()` 后比较。**文件名没有后缀时会回落成 `.webm`**（`os.path.splitext` 取空 + `or ".webm"`），因此客户端必须显式带 `.wav`，否则日志里看不出真实格式。

### 28.2 检查顺序

服务端先看 `disabled`，再看扩展名。因此在 `disabled` 的实例上，连 `.xyz` 也只会得到`TRANSCRIPTION_DISABLED`——探测阶段看到的永远是第一个原因，不能据此判断格式是否合法。

`transcribe` **不接受任何 query 参数**（`root`、`path` 传了也被忽略），`X-Agent-Id` 带上不影响结果：同一个 handler，不按智能体区分。

### 28.3 开关不等于可用

`transcription_provider_type=whisper_api` 只表示「用远端 Whisper」，真正生效还要求 `transcription_provider_id` 指向一个有凭据的 provider。实测空 `configured_provider_id` 时 `transcribe` 返回 500，而 `/transcription-providers`仍会列出 6–7 项 `available:true` 的候选——**只看开关或候选数量都会误判为可用**。

客户端因此分五态（`TranscriptionProbe`）：

| 结论 | 条件 |
| --- | --- |
| `Ready` | `whisper_api` 且有 `configured_provider_id`；或 `local_whisper` 且 `available:true` |
| `Disabled` | 开关为 `disabled` |
| `Misconfigured` | `whisper_api` 无 `configured_provider_id`；或 `local_whisper` 依赖不全 |
| `Unsupported` | 端点 404（服务端版本没有该路由） |
| `Unknown` | 401/403（没权限问），或尚未探测 |

401 记 `Unknown` 而不是未配置，理由与第 19 节的插件探测相同：转写路由不在鉴权的公开路径里，验证阶段还没有 token 时必然 401。连不上（`IOException`）保留上一次结论。

### 28.4 成功路径的验证方式

两个测试容器默认都是 `disabled`，`config.json` 的 `providers` 为空。为了让成功路径可验，在 `qp-test` 内起了一个假 ASR（`127.0.0.1:9099`，固定返回一句文本），再把 `qwenpaw-local` 指过去：

```
PUT /api/models/qwenpaw-local/config            {"enabled":true,"api_key":"sk-test","base_url":"http://127.0.0.1:9099/v1",…}
PUT /api/workspace/transcription-provider       {"provider_id":"qwenpaw-local"}
PUT /api/workspace/transcription-provider-type  {"transcription_provider_type":"whisper_api"}
```

随后 `POST transcribe` 即返回 `{"text":"你好，这是一次转写验证"}` 200，两版都验过。注意 **providers 路由的前缀是 `/api/models`**，`/api/providers/...` 返回 405。这是测试环境手段，客户端不接这两个配置端点。

设备端完整链路（录音 → 补 WAV 头 → 上传 → 填入草稿）已在 redroid 上验通，细节见 开发日志 第 67 节。

---

## 29、用量统计与模型管理

三组统计端点与四个模型端点，2026-11-14 在 2.2.2.post1 与 2.3.0b2 上逐条实测，路径与字段在两版一致；差异只在 `GET /api/models/active` 的响应多一个`default_models` 对象（见第 17 节），客户端忽略未知字段即可。

### 29.1 三组统计的口径不同

| 方法 | 路径 | 口径 | 默认窗口 |
| --- | --- | --- | --- |
| GET | `/api/agent-stats` | **按 `X-Agent-Id` 过滤**，只有当前智能体 | 今天往前 30 天 |
| GET | `/api/agent-stats/llm-tool-trend` | **跨智能体汇总**（全局） | 同上 |
| GET | `/api/token-usage/details` | **全局**，一行是「日期 × 智能体 × 提供商 × 模型」 | 同上 |
| GET | `/api/token-usage` | 全局聚合（第 10 节） | 同上 |

查询参数都是 `start_date` / `end_date`（`YYYY-MM-DD`，**两端都含**）。**传反的区间会被服务端自动交换**：`start_date=2026-11-14&end_date=2026-11-12`返回的 `start_date` 是 `2026-11-12`。客户端因此不需要自己纠正顺序。

界面上同页并列这几块时必须分别标注范围。实测同一天：`agent-stats` 的 `total_tool_calls` 是 32（当前智能体），而 `token-usage` 的 `total_calls` 是 87（全局），两个数字放一起不加说明会互相矛盾。

`agent-stats` 带一个不存在的智能体 id 回 **404** `Agent 'NoSuchAgent' not found`。

### 29.2 `AgentStatsSummary` 的字段

`total_active_sessions`、`total_messages`、`total_user_messages`、`total_assistant_messages`、`total_prompt_tokens`、`total_completion_tokens`、`total_llm_calls`、`total_tool_calls`、`start_date`、`end_date`，外加 `agent_*` 六个：`agent_prompt_tokens`、`agent_completion_tokens`、`agent_llm_calls`、`agent_cache_read_tokens`、`agent_cache_eligible_input_tokens`、`agent_cache_hit_rate`。

`by_date` 的元素 `DailyStats` 有 14 个字段：`date`、`chats`、`active_sessions`、`user_messages`、`assistant_messages`、`total_messages`、`prompt_tokens`、`completion_tokens`、`llm_calls`、`tool_calls`，以及 `agent_prompt_tokens`、`agent_completion_tokens`、`agent_llm_calls`、`agent_cache_read_tokens`。`by_date` 的长度等于区间天数，**无数据的那天也返回一条零值**。

`channel_stats` 的元素是 `channel`、`session_count`、`user_messages`、`assistant_messages`、`total_messages`。无数据时是 `[]`。

**`agent_cache_hit_rate` 可以是 `null`**，与第 10 节的 `cache_hit_rate` 同形。实测空区间（`2020-01-01..2020-01-03`）返回 `"agent_cache_hit_rate": null`，其余计数全为 0。声明成非空 `Double` 会让整个响应解析失败，用户看到的是「加载失败」而不是一组零值。

### 29.3 趋势端点已自行补零

`GET /api/agent-stats/llm-tool-trend` 返回**裸数组**，元素是`{date, agent_llm_calls, tool_calls}`。

实测 `2026-08-14..2026-11-14`（93 天）返回 **93 条**，其中只有 4 天非零，其余都是零值条目——服务端已经把区间补齐。客户端仍做一次幂等补齐：补了不变，缺日才填，防止将来版本改回「只返回有数据的日期」时折线跨空档连成直线。

### 29.4 明细端点

`GET /api/token-usage/details` 返回裸数组，元素字段：

```json
{"date":"2026-11-01","provider_id":"a2a","model":"CodeArts/deepseek-v4.1-flash-1017",
 "agent_id":"default","prompt_tokens":142091,"completion_tokens":3278,
 "cache_read_tokens":77568,"cache_write_tokens":0,"cache_eligible_input_tokens":141919,
 "cache_observed_calls":9,"call_count":11}
```

**行数等于「有调用的日期 × 智能体 × 模型」，不是区间天数**：90 天区间实测只有 4 行。因此不存在「行数过大需要分页」的问题。`agent_id` 可以是 `null`（早于服务端智能体归属机制的历史行），客户端不能丢这些行，否则明细合计与概览对不上。

### 29.5 默认模型的三个作用域

`GET /api/models/active?scope=`

| scope | 含义 | 缺 `agent_id` |
| --- | --- | --- |
| `effective`（默认） | agent 优先、否则回落全局，即实际生效的 | 可省略 |
| `global` | 服务端全局默认 | 可省略 |
| `agent` | 该智能体**配置里显式写下**的模型 | **400** `agent_id is required when scope is 'agent'` |

**`scope=agent` 读的是「写过的值」，不是「生效值」。** 实测 `default` 智能体在未写入过时返回 `{"active_llm": null, "effective_max_input_length": null}`，而同一时刻 `effective` 返回全局模型。因此界面「当前智能体默认」一行读 `agent`，为空时显示「跟随全局」，不能把全局值抄过来当成该智能体的选择。

`PUT /api/models/active` 的 body 必填三字段：`{provider_id, model, scope}`，`scope` 只接受 `global` / `agent`，`scope=agent` 时还要带 `agent_id`。

| 场景 | 状态码 | `detail` |
| --- | --- | --- |
| 成功 | 200 | 新的 `ActiveModelsInfo` |
| `scope=agent` 缺 `agent_id` | 400 | `agent_id is required when scope is 'agent'` |
| 提供商不存在 | 404 | `Provider 'nope' not found.`（**句末有句号**） |

### 29.6 提供商连通性测试

`POST /api/models/{provider_id}/test`，body 可省略（服务端声明为`Optional[TestProviderRequest]`）。返回：

```json
{"success":true,"message":"Connection successful","status":null,
 "http_status":null,"retryable":null,"checked_at":null,"verification":null}
```

**测试失败也是 HTTP 200**，靠 `success` 区分：

```json
{"success":false,
 "message":"Connection failed: API error when connecting to `http://localhost:1234/v1` (status=unknown): Connection error."}
```

按状态码判断会把「提供商连不上」显示成「测试成功」。失败时直接把 `message` 透给用户。

未知提供商回 **404** `Provider 'nope' not found`（**句末没有句号**，与 29.5 的 404 文案不一致，两处都是服务端原文，客户端不做字符串加工）。

### 29.7 模型级测试单独一条路径

服务端没有 `POST /api/models/{id}/test` 这个「模型级」端点：`/{provider_id}/test` 测的是**提供商**连通性。模型级是`POST /api/models/{provider_id}/models/test`，body `{model_id}`，返回同一个 `TestConnectionResponse`。客户端当前只提供模型级测试入口（body 必填 `{"model_id": …}`）；提供商级端点仍存在，但不再提供界面入口。

### 29.8 模型池端点不能当列表数据源

`GET /api/models/{provider_id}/pool` 的 `limit` 上限是 **100**（`ge=1, le=100`），传 200 回 422：

```json
{"detail":[{"type":"less_than_equal","loc":["query","limit"],
  "msg":"Input should be less than or equal to 100","input":"200","ctx":{"le":100}}]}
```

返回 `ModelPoolPage`：`models`、`total`、`selected_count`、`candidate_count`、`families`、`offset`、`limit`。

**客户端不接这个端点。** 本地部署下它的 `models` 常常是空数组（第 9 节已记），模型清单统一取 `GET /api/models` 的三个数组（配置 / 额外 / 探测）。0.4.1 顺带删掉了客户端里无调用方、且 `limit` 默认写 200 的 `modelPool` 方法——那个默认值一旦被调用必然 422。

### 29.9 提供商列表的可用性形状

`GET /api/models` 实测 2.2.2.post1 有 36 个提供商（32 个 enabled），但**只有 2 个带模型**（`dashscope` 1 个、`a2a` 1 个）；2.3.0b2 有 38 个，同样 2 个模型。大多数 enabled 提供商的模型数组为空（未配凭据或未发现），界面必须能表达「已启用但没有模型」，不能把它当成「没有提供商」。

单个 `ModelInfo` 有 50 余个字段，客户端只用 `id` / `name` / `is_free` /`is_recommended` / `max_input_length`。

---

## 30、技能、MCP 与市场

三组端点，2026-11-15 在 2.2.2.post1 上逐条实测。三条路由都同时挂在全局与`/api/agents/{agentId}/` 下，客户端一律走全局 + `X-Agent-Id`（第 1 节）。

### 30.1 技能

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/skills` | 数组 `SkillSpec`，**已启用的技能也在内** |
| GET | `/api/skills/{name}` | `SkillDetail`，比列表多 `content` / `config` / `installed_from` / `requirements` |
| POST | `/api/skills/{name}/enable` \| `/disable` | 无请求体，无目标状态，服务端按当前值取反 |
| PUT | `/api/skills/save` | body `{name, content}`；原地保存，不做改名 |
| POST | `/api/skills` | body `{name, content, enable}`；返回服务端最终采用的名字 |
| DELETE | `/api/skills/{name}` | 服务端先停用再删，**客户端不必先调 disable** |
| GET | `/api/skills/pool` | 技能池数组，**没有 `enabled`** |
| GET | `/api/skills/pool/{name}` | 池内详情，多 `builtin_language` 等 |

`SkillSpec` 字段：`name`、`description`、`version_text`、`source`（`customized` / `builtin`）、`emoji`、`enabled`、`channels`（默认 `["all"]`）、`preload`、`tags`、`last_updated`。

实测四条：

- `last_updated` 是带 `Z` 的 ISO：`"2026-11-01T01:08:08.599528Z"`。展示前按 UTC 折算本地；**没有时区后缀的值不折算**，否则等于替服务端编造精度。
- `PUT /api/skills/save` 内容未变时回 `{"success":true,"mode":"noop","name":"…"}`，不是错误。客户端据此显示「内容与服务端一致，未写入」。
- 重名新建回 **409**，且 `detail` 是**对象**不是字符串：`{"detail":{"reason":"conflict","suggested_name":"qpnode_test-20261115044817"}}`。`suggested_name` 带时间戳后缀，可以直接给用户作改名建议。
- `DELETE` 对已启用的技能直接成功（服务端内部先 disable），回 `{"deleted":true}`。

**422 是安全扫描拦截，不是校验错误。** `enable` 与 `save` 都会重新扫描技能目录，命中策略时回 422，body 为`{type:"security_scan_failed", detail, skill_name, max_severity, findings[]}`。`max_severity` 与 `findings` 在 body 顶层，客户端只取 `detail` 与（能解析出的）等级，剩下的指向「在 Web 控制台确认扫描规则」。

**`SKILL.md` 必须有 frontmatter。** 缺 `name` 或 `description` 回 400：`{"detail":"SKILL.md must include non-empty frontmatter name and description"}`。判据在 `validate_skill_content`，与界面上的提交前提示同源（第 30.4 节）。

**技能文件没有列举端点。** 只有 `GET /api/skills/{name}/files/{path}` 按路径单取，`SkillDetail` 也不带文件清单。因此客户端无法浏览 `references/` 与 `scripts/`——没有列举就只能让用户手输路径。客户端只做 `SKILL.md` 正文的编辑。

### 30.2 MCP

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/mcp` | 数组 `MCPClientInfo` |
| PATCH | `/api/mcp/toggle/{key}` | **无请求体**，取反，回整份客户端 |
| GET | `/api/mcp/tools/{key}` | 数组 `MCPToolInfo`；**会实时连 MCP 服务端** |
| PUT | `/api/mcp/tools/{key}` | body `{tools: [String] \| null}` |
| GET | `/api/mcp/policy/{key}` | `MCPAccessPolicy`，**不连 MCP 服务端** |
| PUT | `/api/mcp/policy/{key}` | 整份 `MCPAccessPolicy` |

`MCPClientInfo` 字段：`key`、`name`、`description`、`enabled`、`transport`（`stdio` / `streamable_http` / `sse`）、`url`、`command`、`args`、`headers`、`env`、`cwd`、`http_timeout`、`tools`、`oauth_status`、`access_summary`。

三条与直觉相反的行为：

1. **`tools` 为 `null` 是语义，不是缺值。** 它表示「未设白名单，全部启用」。声明成非空集合会让整份 `/api/mcp` 解析失败（与第 22 节 `config_fields: null` 同类）。客户端勾选草稿的起点按它决定：`null` 时先勾满，否则一保存就把全部工具关掉。
2. **客户端被禁用时 `/tools` 回空数组 + 200，不是 502。** 因此「空列表」有两种含义，必须结合 `MCPClientInfo.enabled` 区分：已停用（提示先启用）与服务端确实没有工具。502 只留给「卡片写得对但连不上那个 MCP 服务端」，文案不能说成「无法连接服务器」。
3. **`{client_key:path}` 是 path 转换器**，key 里允许 `/`（如 `some/nested/key`）。客户端直接拼原值，不要再编码一层。

`MCPAccessPolicy` 五个字段：`default_effect`（`allow` / `ask` / `deny`，默认 `deny`）、`client_overrides`（规则数组）、`tool_defaults`（`[{tool_name, effect}]`）、`tool_overrides`（规则 + `tool_name`）、`unmanaged_rules_count`（只读计数）。规则是 `source_type`（实测只有 `channel`）× `source_value` × `subject_type`（`all` / `user`）× `subject_value` × `effect` 五维。

**策略是整读整写。** 服务端按提交的 payload 重建全部「控制台托管」规则，少的字段就等于删掉一批规则，而界面上完全看不出来。客户端可编辑面只有`default_effect` 与 `tool_defaults`，`client_overrides` / `tool_overrides` 原样带回。

**MCP 增删改与 OAuth（2.3.0.post1 源码确认）**

| 方法 | 路径 | 请求与响应 |
| --- | --- | --- |
| POST | `/api/mcp` | body 是**双层**结构 `{client_key, client}`；`client` 为 `MCPClientCreateRequest`，`name` 必填，其余字段可选；回 `MCPClientInfo` |
| GET | `/api/mcp/{client_key:path}` | 单个客户端；key 允许 `/` |
| PUT | `/api/mcp/{client_key:path}` | **部分更新**，字段全部可选；省略=不改，显式 `tools:null`=取消白名单；`http_timeout` 设过之后无法改回 `null` |
| DELETE | `/api/mcp/{client_key:path}` | 同时删除客户端凭据与 OAuth 凭据 |
| POST | `/api/mcp/oauth/start/{client_key:path}` | body 必须含 `url`，可带 `scope` / `client_id` / `auth_endpoint` / `token_endpoint`；回 `{auth_url, session_id}` |
| GET | `/api/mcp/oauth/status/{client_key:path}` | `{authorized, expires_at, scope}`，`expires_at` 是 epoch 秒 |
| DELETE | `/api/mcp/oauth/{client_key:path}` | 撤销授权并清本地令牌 |

- `POST /api/mcp` 的 key 不能以 `access-principals/`、`tools/`、`toggle/`、`oauth/`、`policy/` 开头，否则会被静态路由抢先匹配。
- `GET /api/mcp/access-principals` 返回最近会话里的主体候选，只服务于五维规则编辑；规则表仍留 Web，客户端不接此端点。

### 30.3 市场与插件目录

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/market/providers` | `{key,label,available,reason,supports_browse}` |
| GET | `/api/market/categories?lang=zh` | `{id,label}`，按 `lang` 返回中文标签 |
| POST | `/api/market/search` | body `{query, provider_pages, limit, lang, category}` |
| GET | `/api/plugins/catalog` | `{updated_at, plugins[], error}` |
| GET | `/api/plugins/market/search` | 代理 `platform.agentscope.io`，原样透传上游 JSON |

**插件配置、启停、卸载与依赖升级（2.3.0.post1 源码确认）**

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/plugins` | 已安装插件数组；元素含 `id/name/version/enabled/loaded/status/diagnostics/plugin_type/market_id/installation_origin` |
| GET | `/api/plugins/{id}` | 单插件状态；2.2.2.post1 没有此路由 |
| PUT | `/api/plugins/{id}/config` | body `{config, confirm_legacy, interrupt_tasks}`；**整段替换** `config.plugins.<id>`；**没有 GET 读取端点** |
| POST | `/api/plugins/{id}/enabled` | body `{enabled, interrupt_tasks}`；停用只卸载当前进程，不删文件 |
| POST | `/api/plugins/{id}/unload` | `interrupt_tasks` 在 **query** |
| DELETE | `/api/plugins/{id}` | `interrupt_tasks` 在 **query**；删除文件 |
| POST | `/api/plugins/{id}/repair-dependencies` | 需要升级时回 409，detail 里带 `operation` |
| GET | `/api/plugins/dependency-upgrades/{operation_id}` | 依赖升级状态 |
| POST | `/api/plugins/dependency-upgrades/{operation_id}/apply` | 应用 |
| DELETE | `/api/plugins/dependency-upgrades/{operation_id}` | 取消 |

- 配置未变化时 PUT 回 **404** 且 detail 含 `{unchanged: true}`；这不是「插件不存在」。
- legacy 卸载钩子回 409 `{code:"legacy_uninstall_hook", legacy_hooks}`，确认后带 `confirm_legacy=true` 重试。
- 启停/卸载有运行中任务时回 409，detail 含 `{id, loaded, clean, quiescent, needs_restart, errors, message}`；确认中断后带 `interrupt_tasks=true` 重试。
- 依赖升级**没有列表端点**，operation 只能从 install/repair/enable 的 409 `DEPENDENCY_UPGRADE_REQUIRED` 中取得；状态可能停在 `waiting_restart`，需要服务端执行维护命令，手机端只展示命令与「重新检查」。

实测：

- 四个来源 `qwenpaw` / `clawhub` / `modelscope` / `aliyun`；`aliyun` 的`available: false`，`reason` 为「missing env vars: …」。**`provider_pages` 里出现不可用或未注册的 key 直接回 400**，客户端只填可用来源。
- **`qwenpaw` 来源的 `source_url` 不是可浏览地址。** 服务端`market/providers/qwenpaw.py` 用稳定 id 拼 `/skills/@owner/name`，注释写明是为了让安装解析器能从 URL 里拆出 owner/name。但平台前端详情路由 `/skills/:skillId` 只认**UUID**（页面内取详情是 `GET /api/v1/skills/{uuid}`）。实测三条：

  | 地址 | 详情接口 |
  | --- | --- |
  | `/skills/@user/qwenpaw-docs-zh` | 404 |
  | `/skills/qwenpaw-docs-zh` | 404 |
  | `/skills/01a152e1-49ae-7f82-9cba-41aa77f1fd67` | 200 |

  上游列表响应本来就带 `details_url`（UUID），但服务端映射成 `MarketResult` 时丢掉了。客户端只能自己再查一次：`GET https://platform.agentscope.io/openapi/v1/skills?search=<技能 code>&page_size=20&page_number=1`，按 `id` 与 slug **全等**匹配取`details_url`。**不能用末段比对**：`id` 形如 `@owner/name`，只比 name 会把别人的同名技能也算命中，把人带到错误页面。查不到时退回平台技能列表并说明原因。其余三个来源的 `source_url` 是真实页面，不做这一步。
- `limit` 上限 50。三个来源并行搜索实测约 20 秒（`modelscope` 有 967 条），界面必须有「搜索中」状态，不能只显示空列表。
- 搜索结果的 `stats` 实测为 `null`，只有部分来源会填，界面不能假设它有键。`by_provider[key].has_more` 为真只说明「还有更多」，客户端不做翻页。
- `GET /api/plugins/catalog` 回 34 条、`error: null`。**CDN 拉不到时仍回 200**，此时 `plugins: []` 且 `error` 非空——界面必须先看 `error`，否则会把「取不到」显示成「没有插件」。条目字段含 `installed`、`installed_version`、`upgrade_available`，`description_i18n` 可能是 `null`。
- `GET /api/plugins/market/search` 外层是 `{success, message, data:{total, plugins}}`，条目字段与插件目录完全不同：`id` / `developer` / `owner` / `version` / `downloads` /`locales{en,zh}` / `display_name` / `view_count` / `details_url` / `is_featured` /`qwenpaw_compat_labels`。失败回 502。

`/api/market/*` 前有 `await market_ready`，冷启动可能等几秒。

### 30.4 客户端据此定的四条规则

1. **技能只编辑 `SKILL.md`**：没有列举端点，无法浏览附件文件。
2. **启停对象是工作区技能**：池内没有 `enabled`，启停的对象是「某工作区里的某个技能」；技能池本身支持新建、编辑、删除、批量删除与分发（见第 40.3 节）。
3. **MCP 规则表留 Web**：五维规则在手机上无法审阅；只改默认效果与逐工具默认效果。
4. **白名单的三种提交语义**：全勾 → `null`（取消白名单、全部启用）；部分 → 按服务端工具顺序筛出的列表；一个都不勾 → 空列表（不是 `null`）。三者只允许有一处出口（`McpPolicyEdit.whitelistSelection`），混起来的后果是「取消全部勾选后把所有工具都打开」。

### 30.5 安装、导入与广播

以下均为 2026-11-15在 qp-test（2.2.2.post1）上的实测。

**插件安装**

| 方法 | 路径 | 请求体 | 返回 |
| --- | --- | --- | --- |
| POST | `/api/plugins/upload` | multipart `file`，query `force` | `{id,name,version,description,author,loaded,message}` |
| POST | `/api/plugins/install` | `{source, force}` | 同上 |

- `source` 只接受 http(s) 的 ZIP 地址或本地目录绝对路径，**不支持 git 仓库地址**。
- **上传完立即热加载**，返回 `loaded: true`，无需重启；服务端会后台重载所有 agent。
- `plugin.json` 的契约：`entry` 必须是对象（`entry.backend` / `entry.frontend`），且模块必须导出名为 `plugin` 的对象。实测三种错误各有明确 detail：`has no entry points declared (entry.backend or entry.frontend)`、`cannot import name 'PluginAPI'`（正确类名是 `PluginApi`）、`must export a 'plugin' object (or a PawApp 'app' instance)`。
- 同名目录已存在回 **409** `Plugin installation target already exists`，`force=true` 才有覆盖能力。客户端要做覆盖选项，否则重装必失败。
- URL 下载上限 500 MB。**没有按市场条目 id 安装的端点**，必须先搜出 `install_url` 再调 `/install`。

**技能导入**

| 方法 | 路径 | 形态 |
| --- | --- | --- |
| POST | `/api/skills/upload` | multipart，导入到当前智能体 |
| POST | `/api/skills/pool/upload-zip` | multipart，导入到技能池 |
| POST | `/api/skills/hub/install/start` | JSON `{bundle_url,provider_key,version,enable,target_name}`，**异步** |
| GET | `/api/skills/hub/install/status/{task_id}` | 轮询任务 |
| POST | `/api/skills/hub/install/cancel/{task_id}` | 取消任务 |
| POST | `/api/skills/pool/import` | JSON `{bundle_url}`，同步进池 |

- 上传成功回 `{imported:["name"], count:1, enabled:true, conflicts:[]}`。
- **重复上传同名技能静默覆盖，`conflicts` 恒为空数组。** 实测连传两次同一个 zip 都回 200，第二次把第一次的覆盖掉。客户端若要防误覆盖，只能自己先比对现有列表。
- 无 frontmatter 回 **400**，detail 为字符串`SKILL.md must include non-empty frontmatter name and description`。
- **`pool/import` 失败是裸 500**：`content-type: text/plain`，body 只有`Internal Server Error`，没有 JSON。同组的 `hub/install/start` 相反，把错误包进任务的 `error` 字段（实测失败样例：`Skill hub import failed: Error -3 while decompressing data: incorrect header check`）。
- `bundle_url` 支持的来源：github / skills-sh / lobehub / qwenpaw / modelscope /aliyun / skillsmp / clawhub 及市场 provider。

**技能广播**

服务端没有名为 broadcast 的端点。实际形态是 `POST /api/skills/pool/download`：

```json
{"skill_name":"x","targets":[{"workspace_id":"agent-id"}],
 "all_workspaces":false,"overwrite":false,"preview_only":false}
```

- 成功回 `{downloaded:[{workspace_id,workspace_name,name}]}`。
- **全有或全无**：任一目标冲突就 409 并全部回滚，`downloaded` 为空数组。服务端注释写明 `All-or-nothing: if any target conflicts, reject everything`，实测一个成功一个冲突时返回两条 conflicts、什么都没下载。
- `overwrite: true` 可覆盖。`preview_only` 仍以 **409 + conflicts** 报冲突，不是 200 的预览结构——不要照名字假设它是「预演」。
- 冲突项带 `suggested_name`（服务端算好的带时间戳名字），但 **`rename_map` 不在这个端点上**，它只出现在 `/skills/upload` 的表单字段里。
- 语义本质是「从技能池复制到多个工作区」，实现是复制而非软链。技能物理位置为 `workspace_dir/skills/<name>`，多 agent 之间不自动共享。

**方法不匹配时返回 404 而不是 405。** 因为 `/api/skills/{name}` 这条路径参数路由会抢先匹配 `GET /api/skills/upload` 之类的请求。排查时不要据此判断端点不存在，应直接查 `app/routers/skills.py` 的装饰器，或改用 POST 试请求体校验。

---

## 31、终端、Git、访问控制与外部智能体

2026-11-16 在 qp-test（2.2.2.post1）上实测。这一节记的是「原先被判为不做、实测后确认可行」的四组能力，以及各自的反直觉之处。

### 31.1 终端

**硬前置：`QWENPAW_AUTH_ENABLED=true`。** 未开启时 `POST /terminals/{group}` 回 403`Terminal requires QWENPAW_AUTH_ENABLED=true`。这是刻意设计，不是缺陷：终端等于服务器上的任意命令执行。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/terminals/status` | `{enabled, reason?}` |
| GET | `/api/terminals/{group}` | 列出该会话的终端 |
| POST | `/api/terminals/{group}` | 新建，返回 `{id,title,cwd,exited,exit_code}` |
| GET | `/api/terminals/{group}/{id}/output?after=<cursor>` | 长轮询 |
| POST | `/api/terminals/{group}/{id}/input` | `{data}`，1–16384 字符 |
| POST | `/api/terminals/{group}/{id}/resize` | `{rows,cols}`，各 2–500 |
| PATCH | `/api/terminals/{group}/{id}` | `{title}`，1–64 字符 |
| DELETE | `/api/terminals/{group}/{id}` | 关闭 |

`output` 返回 `{data, cursor, reset, exited, exit_code}`：

- **`cursor` 是字符游标，不是字节偏移。** 下次带 `after=cursor` 续读，不要自己算长度。
- 服务端阻塞最多 **20 秒**。客户端读超时必须大于它，否则每次都空转。
- `reset: true` 表示游标已失效（输出缓冲区上限 256 KB），须按返回的 `cursor` 重来。
- 单次最多返回 `MAX_CHUNK = 32768` 字符。
- `{group}` 是 UUID，由客户端按「实例 + 智能体」生成并持久化；换了它就看不到原来的终端。
- 上限：每组 8 个、全局 32 个，超出回 409；空闲 1 小时回收（`DETACHED_TTL`）。

**输出是带 ANSI 转义序列的原始流**，实测提示符形如`\x1b[?2004h\x1b]0;csdetr@qp-test: ~\x07\x1b[01;32m…\x1b[00m$ `。必须自行解析 VT 子集，不能直接放进文本控件。

**两个会把人锁在门外的坑：**

1. **鉴权开关不在进程环境里。** 用 `QWENPAW_AUTH_ENABLED=true` 启动进程无效：包初始化时 `load_envs_into_environ()` 把 `envs.json` 里的持久化值写进 `os.environ`，**覆盖**进程环境。正确路径是 `PUT /api/envs`，body 是**字典**：`{"QWENPAW_AUTH_ENABLED":"true"}`（传数组会 422 `dict_type`）。
2. **改它立刻生效，且会锁死后续请求。** 实测写入成功后，连 `GET /api/envs`都返回 401。客户端不得提供「一键开启鉴权」的入口。

### 31.2 Git

11 个端点，前缀 `/api/workspace/git`，局域网直连 200（该 router 不做 localhost 限制）。

| 方法 | 路径 | 返回 |
| --- | --- | --- |
| GET | `/status` | `{branch, changes, ahead, behind}` |
| GET | `/diff?path=&staged=&untracked=` | `{diff}`，统一 diff 纯文本 |
| GET | `/log?limit=` | `[{hash, author, date, message}]`，`hash` 是 8 位短哈希 |
| GET | `/branches` | `[{name, current, remote}]` |
| GET | `/commit-diff` | 某次提交的 diff |
| POST | `/stage` \| `/unstage` \| `/commit` \| `/checkout` \| `/discard` \| `/revert` | 各类写操作 |

- **`diff` 是字符串，不是结构化模型。** 客户端按行首字符着色即可（`+` 新增、`-` 删除、`@@` 段落头）。
- 未跟踪文件服务端用 `git diff --no-index` 现算，**无差异时返回 `{"diff": ""}`**，不要当成失败。
- `/status` 在非 git 目录返回 400，`detail` 是 git 自己的报错文本。

### 31.3 访问控制与邮件访问控制

聊天渠道前缀 `/api/access-control`（13 个端点），邮件前缀 `/api/mail-access-control`（15 个），结构基本同形。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/access-control` | `{channel: {whitelist, blacklist, pending}}` |
| GET | `/access-control/pending/all` | 全部待审批 |
| POST | `/pending/approve` \| `/pending/deny` \| `/pending/dismiss` \| `/pending/remark` | 四个动作 |
| POST | `/whitelist/add` \| `/whitelist/remove` \| `/blacklist/add` \| `/blacklist/remove` | 名单增删 |
| GET | `/mail-access-control/pending/count` | `{count}`，可做角标 |

`PendingEntry`：`{user_id, channel, timestamp, first_message, remark, username}`。三个动作的 body 统一为 `{entries: [...]}`，支持批量。

**实测请求体（2026-11-19，qp-test 2.3.0.post1 源码确认）**：

- 聊天动作：`{entries:[{channel, user_id, remark, username}]}`；备注 `{channel, user_id, remark}`。
- 邮件动作：`{entries:[{agent_id, address, remark?, display_name?}]}`；备注 `{agent_id, address, remark}`。`agent_id` 为空表示广播到全部已开启邮件访问控制的智能体。
- 总览外层键：聊天是 `channel`，邮件是 `agent_id`；白名单/黑名单是对象映射（键为 user_id 或邮件地址），不是数组。

**四个动作语义不同，不能合并成一个「关闭」：** 通过进白名单、拒绝进黑名单、忽略（dismiss）两边都不改、备注只改 `remark`。

**邮件侧审批后会把该发件人的历史邮件重新投递。** 服务端先把 pending 行移走，再把这些消息 UID 放进可重放的 outbox（`mail_access_control.py` 的 approve 分支），因此界面上要说明这一点，否则用户会以为「通过」只是放行新邮件。

**实测空库形状**：`GET /access-control` 与 `/mail-access-control` 都返回 `{}`，不是空数组；`pending/all` 返回 `[]`；`pending/count` 返回 `{"count":0}`。

### 31.4 ACP 与 Harness

**ACP 不是自由 JSON，是七字段表单。** `ACPAgentConfig`：

```python
enabled: bool
command: str
args: list[str]
env: Dict[str, str]
trusted: bool
tool_parse_mode: str            # 受限于固定枚举
stdio_buffer_limit_bytes: int   # 默认 50 MB
```

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET / PUT | `/api/config/acp` | 当前 agent 的完整配置，含 `node_path` 与 `agents` |
| GET / PUT | `/api/config/acp/node-runtime` | 全局 Node 运行时路径与探测结果 |
| GET / PUT | `/api/config/acp/{agent_name}` | 单个 agent 的配置 |

- `GET /api/config/acp` 实测返回四个内置 agent：`opencode`、`qwen_code`、`claude_code`、`codex`，`ACPConfig` 的校验器会把缺失的默认项补回来。
- `tool_parse_mode` 传非法值时回 **400**，`detail` 里直接列出允许值，客户端可据此构造选项而不必硬编码。
- `PUT /api/config/acp/node-runtime` 传不可用的路径也回 400，`detail` 是 `{reason_code, reason}` 对象——**这一处 detail 是对象**，与上面那条不同。

**Harness 的登录支持设备码，不需要浏览器回跳。**

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/harnesses` | `{providers: [...]}`，含 `available` / `installed` / `authenticated` / `error` |
| GET | `/api/harnesses/{id}/models` \| `/mcp` \| `/skills` | 能力清单 |
| POST | `/api/harnesses/{id}/status` | 用未保存的设置探测 |
| POST | `/api/harnesses/{id}/login` | body 可带 `device_code` |
| POST | `/api/harnesses/{id}/logout` | 登出 |

实测 `codex`：`available: true, installed: false`，`error` 为`Codex runtime not found. Install qwenpaw[codex] or provide a standalone Codex CLI.`。**「未安装」与「未登录」是两种状态，界面必须分开**，否则用户会去登录一个根本不存在的运行时。

### 31.5 客户端据此定的五条规则

1. **终端入口看 `GET /api/terminals/status`**，`enabled:false` 时置灰并说明需在服务端开鉴权；不提供一键开启。
2. **终端的读超时大于 20 秒**，且 `after` 用服务端返回的 `cursor` 原样回传。
3. **Git 写操作保留影响预览与二次确认**：提交、换分支、丢弃改动与反向提交均如此，详见第 40 节。
4. **访问控制的通过 / 拒绝 / 忽略 / 备注四态分开**，不共用「关闭」。
5. **ACP 的 `command`、`args` 属于在服务端执行任意命令**，改动要有明确说明，不按普通开关处理。

### 31.6 插件提供的 SSH 通道（v0.4.0 / v0.4.1 / v0.5.1）

客户端终端页有三个来源：默认（服务端本地 PTY）、Bridge 中继（配套插件）与 SSH 直连。渲染仍在客户端，三种来源共用同一套 VT 模拟。

**认证要求按来源区分。** 默认 PTY 需要服务端已开启 Web 登录认证；**Bridge 中继从插件 v0.4.1 起不再要求**，只要求 Console 里配置了 SSH 目标与凭据。插件开了 Web 认证时，所有 `/ssh/*` 敏感端点仍要求有效 token；未开时放行来源命中私有/回环/链路本地/CGNAT/ULA 或 `QWENPAW_BRIDGE_TRUSTED_CIDRS` 的客户端，或请求 Host 命中 Bridge 受信任的连接的客户端（只按 Host，旧来源网段字段不再参与匹配）。v0.5.1 起不再接受 `X-QwenPaw-Trusted-Host` 头。WS 不走 `AuthMiddleware`，插件在 `accept()` 前自行校验。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| WS | `/api/plugins/qwenpaw-node-bridge/ssh` | 二进制帧中继到设置里的 host:port；并发上限 4；按上一段的访问策略校验 |
| GET | `/ssh/config` | 脱敏目标 `{host,port,user,auth,key_configured,key_source}`；v0.5.1 起按访问策略校验 |
| GET | `/ssh/credential` | 按需下发凭据；按访问策略校验，`Cache-Control: no-store`，不写日志 |
| GET / PUT | `/ssh/settings` | 控制台读写；v0.5.1 起 GET 也按访问策略校验，PUT 空白密钥字段保留原值 |

**只连设置里的目标。** 客户端不能指定主机；默认 `127.0.0.1:22`。主机密钥 TOFU 在客户端做（JSch），首次弹指纹，变化时拒绝并提供清除入口。

**HTTP 敏感端点也自己校验访问策略。** 实测在服务端热切换鉴权开关后，带空 `Authorization: Bearer` 的请求仍能到达插件路由；因此 `GET/PUT /ssh/settings`、`GET /ssh/config`、`GET /ssh/credential` 与 `WS /ssh` 在 handler 内按「token 或受信任来源」再判一次，失败回 401，不依赖核心中间件。公网未认证来源返回 `detail.code = trusted_address_required`，App 据此提示去 Bridge 设置页配置受信任的连接。

**客户端安全闸门。** 经插件下发凭据的 SSH 终端受地址校验约束：`assessSshCredentialGate(url, loginRequired, trustedHosts)` 在私有/无风险地址、或该主机已确认进 `trustedHosts` 时放行；公网未受信任地址（包括未开 Web 认证时）仍拒绝。`securityHintsEnabled=false` 只关闭提示，不能绕过闸门。两个旧集合合并：受信任的连接视同私网，提示豁免与 SSH 凭据豁免共用同一个集合；旧 `ssh_trusted_hosts` 在读取时并入。

**两侧受信任的连接（Bridge 0.5.2）。** 域名与非内网私有访问来源在 Bridge 下发敏感内容时，必须 App 与 Bridge 两侧都配置同一地址：App 侧命中后不再提示或阻断；Bridge 侧再按请求 Host 与其受信任的连接条目比对。Bridge 只保存地址或域名，旧条目中的 `source_cidr` 仍可读取但不参与匹配。受信任的连接表示用户确认该地址是私有的，不是密码学认证。Bridge 侧列表存于 `trusted_addresses.json`，由 Console 面板「受信任的连接」维护，端点为 `GET/PUT /api/plugins/qwenpaw-node-bridge/trusted-addresses`。

**SSH 直连是纯客户端能力。** 手机直接 `Socket` 到用户配置的 host:port，JSch 完成握手与认证，不经过插件；因此不需要 `QWENPAW_AUTH_ENABLED`，也不受 `trustedHosts` 闸门约束。主机密钥 TOFU 与中继共用 `SshHostKeys`。连接后若目标与 QwenPaw 实例同机，客户端用 `GET /api/workspace/project-directory` 的 `path` 进入智能体工作区；不同机时跳过。配置存在 `qwenpaw_ssh_profiles` 的 EncryptedSharedPreferences，私钥/口令不写日志。

**设置目录**：`~/.qwenpaw/plugin_data/qwenpaw-node-bridge/`，目录 `0700`；`ssh_settings.json`、内联 `ssh_key`、`pairing_tokens.json` 与 `trusted_addresses.json` 都是创建即 `0600` 并原子替换。私钥优先用服务端已有路径；粘贴方式才落盘。

**控制台设置面板**：`ui/index.js` 通过 `window.QwenPaw.registerRoutes("qwenpaw-node-bridge", …)` 挂到 Settings →「扩展设置」→「QwenPaw Node Bridge」（「扩展设置」是宿主固定分组）；使用宿主注入的 `React` / `antd` / `getApiUrl` / `getApiToken`。**传给 `getApiUrl` 的路径不要带 `/api` 前缀**：宿主会自行补上，带前缀会变成 `/api/api/plugins/...` 并返回 404（v0.4.1 修过这个缺陷）。**菜单图标要传 React 元素**：宿主对 `icon` 先做 `isValidElement` 判断，是元素就原样渲染，否则包成 `<span style="font-size:16px">` 只显示文字（v0.4.2 起传 SVG）。**页面按功能分块**（v0.4.2）：菜单项只有一个，页内是可折叠卡片，Bridge 1.1.0 起包含「设备配对」「数据存储」「SSH 中继」「TCP 中继」「受信任的连接」「插件日志」「语言」「关于」八块，新增设置只改 `BLOCKS`、不新增路由。「受信任的连接」面板只维护地址或域名，并说明必须与 App 侧同时配置及受限条件。语言存于 `bridge_settings.json`（0600），端点为 `GET/PUT /api/plugins/qwenpaw-node-bridge/language`，与 Console 语言分开；当前支持 `zh` 与 `en`。页面使用 HTTP 时显示明文传输警告。

**四条硬约束**：

1. 这是代理，只允许设置里的目标，且限制并发。
2. 反向代理要支持 WebSocket 升级；握手失败时客户端提示并降级为只有本地终端。
3. 主机密钥不得自动接受；首次 TOFU，变化时告警。
4. 新增 SSH 库走依赖门禁：JSch 已补 keep 规则，8 包体积见 release.md。

**边界**：闸门是客户端策略，插件负责访问策略。开了 Web 认证时，持有 token 的自定义客户端仍可直接请求 `/ssh/credential`；未开时，来源命中私有/组网网段的客户端，或 Host 命中 Bridge 受信任的连接的客户端也可读取。两侧受信任的连接是策略校验，不是密码学认证；公网部署仍应开启认证与 HTTPS。反向代理场景必须设置 `QWENPAW_BRIDGE_TRUST_PROXY=1` 且反代覆盖转发头，否则敏感端点按未认证处理；非标准组网网段用 `QWENPAW_BRIDGE_TRUSTED_CIDRS` 声明。

---

## 32、运行配置与安全

2026-11-16 在 2.2.2.post1 源码与 qp-test 上核对。**运行配置与 tool-guard / skill-scanner 都必须整份回写**：服务端 Pydantic 模型会把缺失字段补成默认值，只提交改动项等于把其余字段重置。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET / PUT | `/api/workspace/running-config` | 22 字段完整对象；GET 的记忆后端密钥为 `***`，PUT 原样回写时服务端会还原旧值 |
| GET / PUT | `/api/config/security/tool-guard` | 完整配置；客户端只改 `enabled` |
| GET | `/api/config/security/tool-guard/builtin-rules` | 只读规则表 |
| GET / PUT | `/api/config/security/file-guard` | PUT 允许只提交 `enabled`，响应含 `paths` 与 `allow_preview_outside_workspace` |
| GET / PUT | `/api/config/security/sandbox` | PUT body `{"enabled":...}`；响应含 `effective` / `reason` |
| GET / PUT | `/api/config/security/skill-scanner` | 完整配置；`mode` 取 `block` / `warn` / `off`，`timeout` 5–300 秒，`whitelist` 为白名单数组 |
| GET | `/api/config/security/skill-scanner/blocked-history` | 扫描告警数组；条目含 `skill_name` / `action`（`blocked` / `warned`）/ `blocked_at` / `max_severity` / `content_hash` / `findings[]` |
| DELETE | `/api/config/security/skill-scanner/blocked-history` | 清空全部告警 |
| DELETE | `/api/config/security/skill-scanner/blocked-history/{index}` | 按服务端数组下标删除单条，越界 404 |
| POST | `/api/config/security/skill-scanner/whitelist` | body `{skill_name, content_hash?}`；技能已存在时 409 |
| DELETE | `/api/config/security/skill-scanner/whitelist/{skill_name}` | 移除白名单；不存在时 404 |
| GET / PUT | `/api/config/security/allow-no-auth-hosts` | body 与响应都是 `{hosts:[...]}`；服务端只接受 IPv4/IPv6 字面量并规范化、去重，非法回 400；默认 `["127.0.0.1","::1"]` |
| GET / PUT | `/api/settings/language` | 7 个合法值：`en` / `zh` / `ja` / `ru` / `pt-BR` / `id` / `vi` |
| GET | `/api/settings/upload-limit` | `null` 表示不限制 |

`blocked-history` 的 `findings[]` 元素为 `{severity, title, description, file_path, line_number, rule_id}`；`line_number` 可能缺失。白名单条目为 `{skill_name, content_hash, added_at}`。**加入白名单不会自动删除告警历史**，需要移除时另调 `DELETE .../blocked-history/{index}`。

**免鉴权地址是安全敏感项。** 加入名单的地址可以跳过登录鉴权；保存前必须逐条列出名单并二次确认。服务端未开启登录时该名单不生效，界面要说明这一点。客户端只做 trim、去重与空值过滤，IPv4/IPv6 规范化交给服务端。

运行配置页按上游控制台分成五个页签。客户端可编辑的字段：`max_iters`、`max_input_length`、`history_max_length`、`shell_command_timeout`、`shell_command_executable`、`auto_title_config.enabled`、`memory_manager_backend`、`llm_retry_enabled`、`llm_max_retries`、`llm_backoff_base`、`llm_backoff_cap`、`llm_max_concurrent`、`llm_max_qpm`、`llm_rate_limit_pause`、`llm_rate_limit_jitter`、`llm_acquire_timeout`、`approval_level`（STRICT / SMART / JEV / AUTO / OFF）、`light_context_config.context_compact_config.compact_threshold_ratio`。Loop 明细在运行时页的 Loop 管理中编辑；工具执行级别属于治理策略（`execution_level`：off / auto / smart / jev / strict），本页只做说明。

**沙箱的 `enabled` 与 `effective` 是两件事**：前者是配置值，后者是当前机器上真正生效的结果；宿主机缺少所需能力时 `reason` 会给出原因，界面必须分开显示。

**服务端界面语言不是客户端语言。** 客户端界面语言由应用内语言设置与语言包控制，与服务端界面语言无关；这一项只改 Web 控制台。

---

## 33、智能体、ACP 与 Harness

**智能体列表** `GET /api/agents` 返回 `{agents:[...]}`，每项含 `id` / `name` / `description` / `workspace_dir` / `enabled` / `pinned` / `startup_status` / `backend` / `available_in_chat`。

| 方法 | 路径 | 要点 |
| --- | --- | --- |
| POST | `/api/agents` | 完整体见下方；id 2–64、字母数字下划线连字符、不可 `default` |
| PUT | `/api/agents/{id}` | 完整配置；改名/改描述也要整读整写 |
| DELETE | `/api/agents/{id}` | `default` 不可删；删除会连工作区一起删 |
| PATCH | `/api/agents/{id}/toggle` | body `{enabled}`；`default` 不可禁用 |
| PATCH | `/api/agents/{id}/pin` | body `{pinned}`；`default` 不可取消置顶 |
| PUT | `/api/agents/order` | `{agent_ids}`；必须包含全部 id，且 default 第一、置顶在前 |
| POST | `/api/agents/{id}/copy` | `{name?, copy_md_files, copy_skills, copy_jobs}` |
| GET | `/api/agents/{id}/agent-status` | `{status, running_task_count, last_run_at, last_finish_at}` |

**删除当前实例正在使用的智能体后必须回退到 `default`**，否则实例会指向一个不存在的 id，直到下次重连才以「智能体不存在」暴露。

**`POST /api/agents` 完整载荷**（2.3.0.post1 实测/console 同源）：

```json
{
  "id": "optional-id",
  "name": "名称",
  "description": "可选",
  "workspace_dir": "可选绝对路径",
  "backend": "qwenpaw | codex | qoder",
  "backend_settings": {"binary": "可选"},
  "language": null,
  "skill_names": ["可选"],
  "mail": {
    "is_new_account": false,
    "credential": {"name": "邮箱名", "domain": "163.com", "auth_code": "16 位", "provider": ""},
    "push": {"mode": "off", "poll_interval_seconds": 60, "access_control_enabled": false}
  }
}
```

- `backend` 总是提交，原生为 `qwenpaw`；第三方隐藏 `mail`/`skill_names`，`backend_settings` 只保留非空项。
- 邮箱只在原生后端允许。`domain` 由 9 个固定后缀组成（163.com、126.com、yeah.net、qq.com、foxmail.com、sina.com、sina.cn、aliyun.com、gmail.com），已知域名 `provider` 必须为空。
- `auth_code` 按域名：除 aliyun.com 外为 16 位授权码；aliyun.com 为登录密码且不校验长度。专用邮箱 `is_new_account=true` 时 name/auth_code 可在注册前留空；个人邮箱二者必填。gmail 仍按 16 位校验，但提示使用应用专用密码。
- 原生 `skill_names` 总是提交，空选为 `[]`；`GET /api/skills/pool` 是唯一来源，`source=builtin` 为内置。

**ACP `tool_parse_mode` 只有三个值**：`call_title`、`update_detail`、`call_detail`。传非法值时 400 的 `detail` 直接列出允许值。`PUT /api/config/acp/node-runtime` 的 400 `detail` 是对象 `{reason_code, reason}`，与上一条不同。

**Harness 登录形态按 provider 不同**：

- codex 支持 `device_code=true`，返回里带用户码与验证地址；
- qoder 忽略 `device_code`，返回 `{type:"external", command:"... login"}`，只能在服务端执行命令完成登录。

**「未安装」与「未登录」是两种状态**。实测 codex 返回 `available:true, installed:false`，界面必须分开呈现，否则用户会去登录一个不存在的运行时。

---

## 34、App 中心与市场安装

**PawApp** `GET /api/pawapps` 返回 `{apps, total}`，条目含 `id` / `name` / `version` / `description` / `description_i18n` / `author` / `category` / `icon` / `icon_url` / `entry_page` / `launch_scope` / `status`。客户端在端内 WebView 打开应用：

| 方法 | 路径 | 要点 |
| --- | --- | --- |
| GET | `/api/pawapps` | 已安装应用列表 |
| GET | `/api/pawapps/{id}/iframe` | `{app_id, iframe_url, error}`；404 时回退 `http://<host>/apps/{id}` |
| DELETE | `/api/pawapps/{id}?interrupt_tasks=` | 卸载应用；409 且未中断任务时带 `interrupt_tasks=true` 重试 |

**插件市场筛选** `GET /api/plugins/market/search` 除 `search/page_number/page_size` 外支持 `category`、`sort_by`、`is_featured`、`is_trending`。应用使用 `category=app`，官方应用再加 `is_featured=true`。

**插件安装**

| 方法 | 路径 | 要点 |
| --- | --- | --- |
| POST | `/api/plugins/upload` | multipart `file` + query `force`；同名 409 `Plugin installation target already exists` |
| POST | `/api/plugins/install` | `{source, force}`；source 只接受 http(s) zip 或服务端目录 |

上传后服务端会热加载，返回 `loaded` 表示是否已加载；安装失败时 `message` 带服务端原因。

**技能导入**

| 方法 | 路径 | 要点 |
| --- | --- | --- |
| POST | `/api/skills/upload` | multipart `file`；query `enable` / `target_name` / `rename_map` |
| POST | `/api/skills/pool/upload-zip` | 同上，目标为技能池 |
| POST | `/api/skills/hub/install/start` | `{bundle_url, provider_key, version, enable, target_name}`，异步 |
| GET | `/api/skills/hub/install/status/{task_id}` | `pending` / `importing` / `completed` / `failed` / `cancelled` |
| POST | `/api/skills/hub/install/cancel/{task_id}` | 取消 |

**同名冲突以 409 的 `detail` 为准**：`{imported:[], count:0, conflicts:[{reason, skill_name, suggested_name}]}`。`suggested_name` 可用于改名重试；`rename_map` 只在 zip 上传端点存在。

**技能广播** `POST /api/skills/pool/download`：body `{skill_name, targets:[{workspace_id}], all_workspaces, overwrite, preview_only}`。全有或全无；409 的 `detail` 带 `{downloaded:[], conflicts:[{workspace_id, workspace_name, name, suggested_name}]}`。`preview_only` 仍以 409 报冲突，不是成功预览。

**Bridge 插件数据（1.1.0）** `qwenpaw-node-bridge` 的 `/api/plugins/qwenpaw-node-bridge/plugin-data`：

| 方法 | 路径 | 要点 |
| --- | --- | --- |
| GET | `/plugin-data` | `{version:1, items:[{plugin_id,scope,size,etag,updated_at}]}`；global 与当前 X-Agent-Id 的 agent 数据合并 |
| GET | `/plugin-data/{plugin_id}?scope=agent` | 原始字节；响应头带 `ETag`；不存在 404 `plugin_data_not_found` |
| PUT | `/plugin-data/{plugin_id}?scope=agent` | 已有数据必须带 `If-Match`；缺失或不匹配 412 `plugin_data_etag_mismatch` |
| DELETE | `/plugin-data/{plugin_id}?scope=agent` | 删除数据 |

`scope` 取 `agent`（默认）或 `global`；`agent` 必须带 `X-Agent-Id`。单次上传 16 MB，单作用域配额 64 MB、最多 200 个插件条目。插件 id 允许字母、数字、`.`、`_`、`-`，长度 1–80，拒绝 `.` 与 `..`。

---

## 35、portability 导入与事件流（插件 v0.3.0）

**portability 只有导入，没有导出。** 2.2.2.post1 与 2.3.0b2 都只有 `/portability/imports/*`；客户端「导出智能体」走 0.3.2 的备份，导出成功后删除临时备份条目。

核心导入端点在 `/api/agents/{id}/portability/imports/*`，由 `_local_only` 限制为回环地址；插件在服务端进程内运行，直接调用任务管理器，不经过该判定。插件对外路径：

```
GET  /api/plugins/qwenpaw-node-bridge/portability/sources
POST /api/plugins/qwenpaw-node-bridge/portability/jobs
GET  /api/plugins/qwenpaw-node-bridge/portability/jobs/current
GET  /api/plugins/qwenpaw-node-bridge/portability/jobs/{job_id}
POST /api/plugins/qwenpaw-node-bridge/portability/jobs/{job_id}/start
POST /api/plugins/qwenpaw-node-bridge/portability/jobs/{job_id}/retry
POST /api/plugins/qwenpaw-node-bridge/portability/jobs/{job_id}/cancel
```

**`asset_type` 是单数，选择字段是复数。** 实测 Codex 资产返回 `skill`、`plugin`、`scheduled_task`（`memory` 与 `mcp` 本身一致）；`ImportSelection` 对应字段是 `skills`、`plugins`、`cron`。客户端必须先映射再提交，否则勾选后的资产不会进入导入。

`ImportRun` 形状：`{job_id, agent_id, state, seq, providers:[{source,state,plan_id,sessions_total,sessions_processed,sessions_imported,selection,assets[],error}], logs[]}`；`state` 含 `scanning` / `ready` / `running` / `completed` / `completed_with_issues` / `failed` / `interrupted`。`ImportSelection` 字段：`sessions`、`memory`、`cron`、`skills`、`mcp`、`plugins`。含插件资产的导入必须显式传 `allow_plugin_execution=true`。

**离线推送已在 Bridge 1.1.0 移除。** 早期插件注册过 `qwenpaw_node_push` channel，把收件箱与待审批数的上升推到 ntfy / Bark / Telegram；该能力的职责不在配套插件范围内，`push` capability 与 channel 一并删除。客户端只有本地通知，事件源仍是 `/events` 的 SSE。

**协议版本保持 1**：新增能力只追加 `capabilities`；旧客户端只按能力名开关功能。只有既有端点形状发生不兼容变化时才递增。

---

## 36、浏览器控制链路诊断（Bridge 侧已于 1.1.0 移除）

**核心端点**（2.3.0.post1，2026-11-19 从局域网实测 200，非 localhost-only，受核心鉴权保护）：

| 方法 | 路径 | 返回 |
|---|---|---|
| GET | `/api/browser/chrome/status` | `connected`、`extension_version`、`bridge_lifecycle`、`contract_health`、`last_self_test`、`readiness_state` |
| POST | `/api/browser/chrome/self-test` | `status`、`checked_at`、`duration_ms`、`checks[]`（`passed` / `status` / `code` / `message` / `repair_action` / `metadata`） |
| GET | `/api/browser/chrome/traces` | 目前是空壳：`events: []`、`status: pending`、`code: semantic_control_not_integrated` |

`self-test` 的检查项包括 `extension_bridge`、`nm_host`、`extension_assets`、`bridge_lifecycle`、
`contract_drift`。qp-test 上实测为 NM host 缺失、桥未连接、`readiness_state: blocked`；
这是无头容器的预期结果，不是客户端缺陷。`traces` 尚未实现采集，客户端不要显示假数据。

**硬限制**：Chrome 扩展依赖 Native Messaging，官方文档要求 QwenPaw 与 Chrome 在同一台机器、
服务监听本机地址（`127.0.0.1`、`localhost`、`::1`）。远程服务器、Docker、云端不能用；
这类部署诊断会一直 blocked，修复也会失败。

**安装与修复由官方 Chrome 插件负责。** 官方目录里的 `chrome` bundle（0.1.1）提供
`GET /api/chrome/install-status`、`POST /api/chrome/setup`、
`POST /api/chrome/open-chrome-extensions`、`POST /api/chrome/open-extension-folder`，
负责扩展资产与 NM host 的安装。`setup` 同样受同机、本机监听限制。
这些插件路由由源码确认（qp-test 未安装该插件，最终前缀以安装后为准）。
Bridge 不应重写安装逻辑。

**Bridge v0.5.0 的 `browser` capability**：只补核心没有的能力。
`GET /browser/logs?lines=200` 读取 NM host 日志并按行数上限脱敏；
`POST /browser/repair` 转发官方 Chrome 插件的 `setup`，Chrome 插件未安装时返回安装提示。
状态与自测仍走核心端点；修复端点要求插件侧校验 token、客户端二次确认，
日志不得包含 token、密钥或完整请求头。

**实测补充（qp-test 2.3.0.post1）**

- `status` 里的 `bridge_lifecycle`、`contract_health`、`last_self_test`、`last_extension_disconnect`、`backend` 都是**对象**，不是字符串；`readiness_state` 实测为 `ready` / `blocked`。客户端按对象解析，缺字段时按空值处理。
- `self-test` 的 `status` 实测为 `pending`；检查项用 `passed` / `pending` / `failed`，`repair_action` 可能是 `none` 或 `reload_extension`；`contract_drift` 另可能带 `severity` 与 `detail`。
- `traces` 固定为 `{events: [], status: "pending", code: "semantic_control_not_integrated"}`，客户端不应把它当成错误，也不展示假事件。
- Bridge 0.5.0 曾提供 `/browser/logs` 与 `/browser/repair`；客户端「浏览器诊断」页删除后，Bridge 1.1.0 同步移除 `browser` capability 与这两个端点。核心的 `/api/browser/chrome/*` 仍存在，但当前没有客户端消费者。
- **核心对未匹配的 POST 回 405 而不是 404**（实测 `POST /api/chrome/setup` 与任意不存在的 POST 都是 405）。Bridge 判断「Chrome 插件未安装」时同时接受 404/405，再用 `/api/plugins` 列表确认插件是否存在；客户端不要把 405 直接显示成「方法不允许」。

---

## 37、设备配对与访问令牌登录（插件 v0.4.3，配对码扩展 Bridge 1.0.0；Bridge 1.1.0 起移除隧道）

客户端除了账号密码，还可以直接用一枚访问令牌登录。令牌由**已登录的网页控制台**签发：
插件在设置页提供「设备配对」，签一枚专用令牌并画成二维码，手机扫码或粘贴后即可建立实例。
核心服务端没有签发设备令牌的端点，因此这一步只能落在插件上。

### 端点

前缀 `/api/plugins/qwenpaw-node-bridge`，基础能力名 `pairing`；Bridge 1.0.0 追加 `pairing_v2`。
客户端只用 `pairing` 判断插件能否生成配对码，不按 `pairing_v2` 判断完整配对码；`pairing_v2` 只作为
`capabilities` 里的能力标记，`protocol_version` 仍为 1。

**隧道能力已移除（Bridge 1.1.0）：** 1.0.1 曾追加 `pairing_v3`，让配对码混排直连与 SSH 隧道。
隧道条目会让二维码携带隧道登录密码，而手机端仍需逐条选择本地私钥，因此 1.1.0 起移除该能力：
配对码只输出直连 `addr`/`alias`，旧码里的 `ai`/`tun`/`tpass` 被新客户端按未知键忽略，
自动降级为直连地址。SSH 隧道请在 QwenPaw Node 的实例地址中单独添加。

| 方法 | 路径 | 请求 | 响应 |
| --- | --- | --- | --- |
| POST | `/pairing/tokens` | `{expires_in_days: 7/30/90/0, label?, addresses?: [str], token_only?: bool}` | `{token, jti, username, issued_at, expires_at, payload, qrcode_img}` |
| GET | `/pairing/tokens` | — | `{items: [{jti, label, username, issued_at, expires_at, revoked}]}` |
| POST | `/pairing/tokens/{jti}/revoke` | — | `{revoked: true, immediate: bool}` |
| PATCH | `/pairing/tokens/{jti}` | `{label: str}` | `{renamed: true, label}`；已吊销的条目回 409 |
| DELETE | `/pairing/tokens/{jti}` | — | `{deleted: true}`；未吊销的条目回 409 |

- `expires_in_days` 只接受 `7`、`30`、`90`、`0`；`0` 表示长期：正常由插件按固定到期日签发，核心私有签名接口不可用时回退核心默认的一百年。其余取值回 400。
- `addresses` 完整模式至少一条、至多 8 条，必须以 `http://` 或 `https://` 开头，尾斜杠会被去掉。
  `token_only=true` 时地址、名称、别名与反代凭据全部忽略，转为「仅令牌」模式，配对码只剩 `v` 与 `token`。
- 签发与列表都带 `Cache-Control: no-store`。**`token` 只在签发响应里出现一次**，列表与登记文件都不含令牌原文。
- 服务端未启用 Web 登录（`auth_status.enabled=false` 或无用户）时，签发回 **409**，列表返回空数组——
  这时令牌不会被执行链校验，签了也没有意义。
- 五个方法都自行校验访问策略（与第 31 节的 SSH 端点同一套）：开了鉴权只认有效 token，
  没开只放行私有/回环来源、组网网段，或两侧都命中受信任的连接的来源。不能只靠核心中间件，原因见第 31.6 节的热切换记录。

### 按 jti 吊销

核心只公开 `revoke_token(token)`，它需要令牌原文；把原文存进插件数据目录等于多一处凭据存储。
插件改用核心吊销表内部使用的 `_add_to_revocation_list(jti, exp)`，`verify_token` 用同一个
`_is_token_revoked` 检查。这是私有符号：核心升级后若改名，插件把 `immediate` 置为 `false`，
本地记录仍标记吊销，但核心侧要到到期时间才失效；界面只显示「已吊销」，不代表立即失效。插件依赖核心 ≥ 2.2.2。

### 登记文件

`~/.qwenpaw/plugin_data/qwenpaw-node-bridge/pairing_tokens.json`，目录 0700、文件 0600，
原子替换写入。结构 `{"version":1,"items":{jti:{label,username,issued_at,expires_at,revoked}}}`，
读取时清掉已过期条目。

### 配对码格式

```
qwenpaw-node://pair?v=1&name=<pct>&addr=<pct>&addr=<pct>&alias=<pct>&alias=<pct>&buser=<pct>&bpass=<pct>&token=<pct>
```

- `v` 必填；大于 1 时客户端提示「二维码由更新版本的客户端生成」。
- `addr` 一条以上（最多 8 条），顺序即回退优先级；`token` 必填；其余键可选。未知参数忽略。
- 键序固定：`v` → `name` → 全部 `addr` → 全部 `alias` → `buser`/`bpass` → `token`。
- `name` 是实例显示名，最多 64 字符；`alias` 与 `addr` 同数量、同序按位置配对，没有别名也输出空值 `alias=`，最多 64 字符。
- `buser`/`bpass` 是实例级反向代理 Basic 凭据，必须成对，各最多 128 字符；只来一半时客户端当作未配置。
- 插件拼装后总长超过 1800 字符时在登记令牌之前返回 400：二维码容量约 2331 字符（error=M），超出后无法可靠编码。
- 百分号编码按 RFC3986 只保留 unreserved（`A-Z a-z 0-9 - . _ ~`）；`+` **不**当作空格。
- 客户端解析前去掉首尾空白与成对引号（聊天软件复制常见）；长度上限 4096 字符。
- 仅令牌模式：`qwenpaw-node://pair?v=1&token=<pct>`，没有 `addr`；客户端返回空地址列表并预填令牌，
  由用户补填服务器地址（编辑实例时复用当前地址）。
- 兼容：新键只追加，`v` 仍为 1；旧客户端忽略未知键，旧码（无新键）新客户端照常解析。
  仅令牌码只依赖 0.4.3 起的 `pairing`；完整配对码从 Bridge 1.0.0 起可用（`pairing_v2` 只是能力标记）。
  旧版含 `ai`/`tun`/`tpass` 的隧道码会被按未知键忽略，只保留其中的直连地址。
- 样例（与插件 `test_pairing.py`、客户端 `PairPayloadTest` 共用）：

```
qwenpaw-node://pair?v=1&name=%E5%AE%B6%E5%BA%AD%E6%9C%8D%E5%8A%A1%E5%99%A8&addr=http%3A%2F%2F10.10.0.211%3A8088&addr=https%3A%2F%2Fa.example.com%3A8443&alias=%E5%B1%80%E5%9F%9F%E7%BD%91&alias=&buser=proxy&bpass=s3cret&token=eyJzdWIiOiJkZW1vIn0.c2ln
```

插件侧拼装见 `_pair_payload`，客户端见 `PairQr`；二维码 PNG 由插件用 `segno` 生成（`qrcode_img`，
base64），网页优先用宿主注入的 `antd.QRCode` 直接画 `payload`。

#### v2：未开启 Web 登录认证（`auth=none`）

```
qwenpaw-node://pair?v=2&auth=none&name=<pct>&addr=<pct>&alias=<pct>&buser=<pct>&bpass=<pct>
```

- 键序固定：`v` → `auth` → `name` → 全部 `addr` → 全部 `alias` → `buser`/`bpass`；不含 `token`。
- `v=2` 必须与 `auth=none` 同时出现；缺少 `auth` 或值不是 `none` 时按损坏的配对码处理。
- 不含 QwenPaw 账号密码；`buser`/`bpass` 仍是反向代理 Basic 凭据，必须成对。Pair 表单用 `maxlength`
  把账号与密码各限制在 128 字符，生成实现不校验该上限；客户端解析时仍按 128 字符拒绝超长值。
- `addr` 由 QwenPaw Node Pair 生成时一条以上、最多 5 条（表单上限）；客户端解析上限仍是 8 条，
  `alias` 与 `addr` 同数量、同序按位置配对。
- **客户端尚未支持该版本**：当前客户端把 `v` 大于 1 判为「二维码由更新版本的客户端生成」，提示升级应用，
  不会误报缺少令牌。Bridge 不生成无认证码，生成端见 QwenPaw Node Pair（[pair.md](pair.md)）。

### 客户端校验与反代

令牌是否有效由服务端回答：`GET /api/auth/verify` 返回 `{"valid":true,"username":"…"}`，401 即无效。
**这条端点只从 `Authorization` 头取 token**（第 1 节），反向代理开启 `auth_basic` 时令牌走 `?token=`，
该端点读不到，因此反代实例改用一个业务端点（`GET /api/agents`）校验。
旧实现把反代实例上的有效令牌一律判成「已失效」，现已修复。

令牌载荷是 `base64url(payload).signature`，客户端可以读出 `sub` / `iat` / `exp` / `jti`，
但**只用于显示**（「有效期至…」），不验签，身份一律以 verify 响应体为准。

### 客户端提示

- 验证连接时若没检测到插件，或插件版本低于 0.4.3（`Ready` 但缺 `pairing` capability），
  弹窗说明配对码也可由 QwenPaw Node Pair 生成（纯网页，无需插件），并给出另一种取得令牌的途径
  （在服务器上对登录接口发起请求）。**不阻断保存**。
- 插件有 `pairing`（0.4.3 起）即可使用配对码；完整配对码从 Bridge 1.0.0 起支持，客户端不按 `pairing_v2` 判断或拒绝。
  0.4.3 至 0.5.x 只能生成仅令牌二维码，需要完整配对码时提示升级插件或改用 QwenPaw Node Pair。
- 令牌过期后普通请求 401，提示指向网页控制台重新生成，而不是「重新输入账号密码」。
- 开启反向代理时令牌会出现在 `?token=`，可能落进访问日志；配对页已写明，客户端 `RunLog` 已脱敏。

---

## 38、频道二维码授权与本地模型（2.3.0 起频道插件化）

### 频道列表与能力

`GET /api/config/channels` 返回**以频道名为键的对象**。未保存过配置的频道给
`{"enabled":false,"bot_prefix":"","isBuiltin":true}`；这是**配置**，不含能力信息。

`GET /api/config/channels/schemas` 才是能力来源。2.3.0.post1 实测每行包含：

| 字段 | 含义 |
| --- | --- |
| `label` | 界面显示名，插件频道同样有 |
| `plugin_id` | 提供该频道的插件 |
| `qrcode_available` | 是否可扫码授权（由插件声明的管理能力决定） |
| `availability` | `missing_code` / `failed` / `validated` / `running` |
| `repair` | 修复建议；未安装时为 `{"action":"install","plugin_id":"…","source":"bundled:dingtalk"}` |
| `defaults` | 该频道的默认配置 |
| `config_fields` | 配置表单元数据（配置表单使用） |
| `update` | 2.3.1 起：`{installed_version, version, source}`，有新版本时出现，见第 41 节 |
| `diagnostic` | 2.3.1 起：插件诊断信息 |

**`schemas` 的元数据边界（2.3.1.post1 实测）：** 每行只提供字段级 9 个键
`name/label/type/options/json_type/help/placeholder/required/default`（后三键主要出现在插件频道；
`label/help/placeholder` 可为 `{zh-CN,en-US,…}` 多语言对象），以及频道级
`form_kind/config_schema/doc_url`。**不提供**分组（消息呈现、高级设置）、提示条文案、
逐频道文档锚点与枚举选项——Web 控制台自身按频道硬编码这些内容，`doc_url` 是所有频道
共用的无锚点地址。客户端因此保留一层声明式目录用于对齐控制台；未登记目录的插件频道按
`config_fields` 兜底渲染，公共分组仍会显示。`availability` 另有 `validation_pending` 与
`disabled`；`repair.action` 取值 `install/enable/repair`，只有 `repair` 表示需要修复。

**2.3.0 起内置频道也是插件**：qp-test 初始所有频道 `availability=missing_code`、
`qrcode_available=false`。硬编码「微信/企业微信/钉钉/飞书/QQ 可扫码」在 2.3.0 上会全部失效。
客户端的判定顺序是：`schemas` 里有 `qrcode_available` 就按它；没有（2.2.2）才回落到上述五频道名单。

### 二维码

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/config/channels/{channel}/qrcode` | `{qrcode_img, poll_token}`；图片是不带 `data:` 前缀的 base64 PNG |
| GET | `/api/config/channels/{channel}/qrcode/status?token=` | `{status, credentials}`；`token` 必填，缺失 422 |
| DELETE | `/api/config/channels/{channel}/qrcode?token=` | 回收会话，204；2.2.2 无此路由 |

- 2.3.0 起按会话托管，**TTL 300 秒**；关闭页面应主动 `DELETE`，否则上游 worker 要等到期。
- 未安装插件时取码回 **404** `{"detail":"PLUGIN_NOT_INSTALLED"}`；界面应在插件未装时不发起请求。
- 成功值：微信 `confirmed`，企业微信 / 钉钉 / 飞书 / QQ `success`；终态失败 `fail` 或 `expired`。
  `fail` 时 `credentials.fail_reason` 带原因。未知状态按未完成处理，界面显示原始值。
- 凭据键随频道不同：微信 `bot_token` / `base_url`；企业微信 `bot_id` / `secret`；
  钉钉 `client_id` / `client_secret`；飞书 `app_id` / `app_secret` / `open_id` / `tenant_brand`；
  QQ `app_id` / `client_secret` / `user_openid`。
- 写回走 `PUT /api/config/channels/{channel}`，**整段替换**：服务端用频道配置模型重建对象，
  缺省字段回落默认值。必须先 `GET` 当前配置、合并凭据并置 `enabled=true` 再 `PUT`，
  否则 `bot_prefix`、`dm_policy` 等会被冲掉。写入成功即触发热加载。
- 这些路由不在鉴权公开路径里，开启 Web 登录后必须带 token。

频道插件安装复用既有插件接口：`POST /api/plugins/install` body `{"source":"bundled:dingtalk","force":false}`。
实测安装会下载官方频道代码并探测 worker，耗时约一分钟；完成后 `availability` 变 `validated`、
`qrcode_available` 变 true。安装成功不等于立即可用，客户端应稍后重查 `schemas`。

### 本地模型

2.3.1 起本地模型由 `local-llamacpp` 插件提供，插件缺失或未加载时以下端点回 404 或 503；客户端据此读取插件列表与目录并给出安装、启用或重装引导，详见第 41 节。

核心端点：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/local-models/server` | `{available, installable, installed, port, model_name, message}` |
| POST | `/api/local-models/server/download` | 安装 llama.cpp 运行时，立即返回；进行中 409 |
| GET | `/api/local-models/server/download` | 运行时下载进度 |
| DELETE | `/api/local-models/server/download` | 取消运行时下载 |
| GET | `/api/local-models/models` | 可下载模型数组，元素含 `id`、`name`、`size_bytes`、`downloaded` 等 |
| POST | `/api/local-models/models/download` | body `{"model_name":"…","source":"auto"}`；进行中 409；参数不支持 400 |
| GET | `/api/local-models/models/download` | 模型下载进度 |
| DELETE | `/api/local-models/models/download` | 取消模型下载 |

进度形状：

```json
{"status":"idle|pending|downloading|canceling|completed|failed|cancelled",
 "model_name":null,"downloaded_bytes":0,"total_bytes":null,
 "speed_bytes_per_sec":0.0,"source":null,"error":null,"local_path":null}
```

- **没有百分比字段**，客户端自己算 `downloaded/total`；`total_bytes` 可能为 null，此时用不确定进度条。
- `canceling` 仍是进行中，要轮询到 `cancelled` 才结束。
- 磁盘满没有独立状态码，只体现为 `status=failed` 且 `error` 含系统错误。
- 已下载模型再次触发会**静默覆盖**，界面按 `downloaded` 禁用按钮。
- 服务端按内存推荐模型，内存不足时 `/models` 返回空数组；空列表应写「未推荐」，不是加载失败。
- **同一模型会按来源各返回一条**（`huggingface` 与 `modelscope`），`id` 不同、名称与体积相同。
  界面要标出来源，否则看起来是重复项。
- 同样不在鉴权公开路径里，需要 token。

**配置、运行时启停、删除与更新（2.3.0.post1 源码确认）**

| 方法 | 路径 | 请求与响应 |
| --- | --- | --- |
| GET / PUT | `/api/local-models/config` | `{max_context_length, port, generate_kwargs}`；`max_context_length` ≥32768，`port` 为 null 表示自动；PUT 省略字段=不改 |
| DELETE | `/api/local-models/models/{model_id:path}` | 删除模型文件；运行中的模型回 409，需先停止运行时 |
| GET | `/api/local-models/server/update` | `{has_update}`；更新仍走 `POST /server/download` |
| POST | `/api/local-models/server` | body `{model_id}`，用已下载模型启动 llama.cpp |
| DELETE | `/api/local-models/server` | 停止运行时 |

- `model_id` 走 path 转换器，可能包含 `/`；客户端按原值拼接。
- 配置 PUT 里 `port: null` 表示「改回自动端口」，与「省略不改」是两种语义，客户端必须显式区分。
- 更新运行时会停止正在运行的服务；确认文案要写明这一点。

---

## 39、配套插件更新状态（插件 v0.5.1，客户端使用）

客户端只使用 `GET /api/plugins/qwenpaw-node-bridge/update/status`，capability 名 `update`。
它返回插件自己的设置与最近一次 GitHub release 检查结果，供 QwenPaw Node 在进入对话列表/聊天页时提示更新；插件未装或低于 0.5.0 时该路径回 404，客户端按「无更新能力」跳过，不报错。

```json
{"enabled":true,"check_time":"09:00","notify_console":true,"notify_client":true,
 "update_available":true,"latest_version":"0.5.1","latest_url":"https://…",
 "checked_at":1795208530,"last_check_date":"2026-11-21","error":"",
 "plugin_version":"0.5.1","protocol_version":1,"server_version":"2.3.0.post1",
 "repo_url":"https://github.com/csdeTR/QwenPaw-Node-Bridge"}
```

- `notify_client` 由插件设置决定，客户端不得越过它自行提示；`latest_version` 为空或与当前插件版本相同则不提示。
- `checked_at` 是 epoch 秒；客户端目前不展示时间，只做提示判断。
- 该端点受插件访问策略保护：开了 Web 登录时需带 token，未开时只放行私有/回环/组网网段，或两侧都命中受信任的连接的来源。
- v0.5.1 起请求带 `Accept-Language` 时，插件按 `?lang` → `Accept-Language` → Console 语言 → 中文的顺序解析错误说明；当前只提供简体中文，旧客户端不带该头时行为不变。
- **`GET/PUT /update/settings` 与 `POST /update/check` 是 Console 专用**，不在客户端契约内；客户端不调用，也不依赖其形状。
- 客户端本地最多每 6 小时查询一次，并记录已跳过版本；插件端每天在 `check_time` 检查一次，服务端在该时间之后启动且当天未检查时会补查。

---

## 40、管理面写操作与 Git 写操作

2026-11-21 在 qp-test（2.3.0.post1）上源码与只读实测核对；`GET /api/models` 为**裸数组**（38 项），
`model-templates`、`providers/{id}/oauth/start`、`config/channels/{c}/conflict-check`、`skills/pool/*` 均实测 200。

### 40.1 模型与提供商

- `PUT /api/models/{provider_id}/config` body 字段均可选；服务端 `Provider.update_config` **跳过 `None`**，
  因此「未改」传 `null` 即保留，传空串会清空 `api_key`。客户端只提交改动项。
- `GET /api/models` 的提供商条目新增相关字段（2026-11-22 实测）：
  `is_local`、`is_custom`、`provider_group`、`provider_group_name`、`provider_variant`、
  `is_free_tier`、`model_count`（可为 `null`）、`api_key`（脱敏字符串，空串表示未设置）、
  `freeze_url`、`meta.base_url_options:[{label,value}]`。
  `qwenpaw-local`、`ollama`、`lmstudio` 的 `is_local=true`；`ollama`/`lmstudio` 默认停用。
  `provider_group` 为空字符串表示不分组；Zhipu、Aliyun、OpenAI 等按分组聚合多个变体。
- 提供商「已配置」判据：停用=false；`openai-chatgpt` 看 `oauth_connected`；
  `qwenpaw-local` 恒为已配置；自定义看 `base_url`；`require_api_key=false` 或已有 `api_key`。
  未配置的提供商（包括已停用的）归入「可用提供商」。
- `POST /api/models/custom-providers` body：`id/name/default_base_url/api_key/api_key_prefix/chat_model/models[]`；
  `chat_model` 只认 `OpenAIChatModel` / `OpenAIResponseModel` / `AnthropicChatModel`。
- 模型路由 `/{provider_id}/models/{model_id:path}` 的 `model_id` 可含 `/`（如 `kilo-auto/free`），
  客户端拼原始路径、不逐段编码，交给 path 转换器。
- `PUT /{provider}/models/{model}/config` 字段含 `model_type`（`chat`/`decision`）、
  `max_input_length`（≥1000）、`generate_kwargs`（字典）、`thinking_control`、`relay_reasoning`、
  `supports_image/audio/video/tool_calling`（`null` 表示自动）、`thinking_enabled`、
  `thinking_budget`、`reasoning_effort`。`max_tokens` 放在 `generate_kwargs` 内；
  `thinking_control` 含 `kind`（`unknown/unsupported/effort/budget`）、`wire`、`efforts`、
  `budget_min/max/default`、`supports_off`。
- 模型池 `GET /{provider}/pool` 查询参数 `tab(all|candidates|selected)`、`search`、`family`、`offset`、`limit`（≤100，默认 30）；
  返回 `models/total/selected_count/candidate_count/families/offset/limit`，**不带每个模型是否已选的标记**。
  客户端用 `provider.models + provider.extra_models` 的 id 集合判断选中态；**不要用 `allModels`**，
  它包含 `discovered_models`，会把探测到的候选误显示为已选。
  池条目含 `max_input_length`、`max_input_length_auto_detected`、`max_input_length_configured`、
  `effective_max_input_length`、`max_output_length`、`config_overrides` 与能力字段。
  单条选择 `PUT /{provider}/models/{model}/pool` body `{selected,seen}`；
  全选 `PUT /{provider}/pool/selection` body `{selected}`。选择后重新读取 provider 与池页。
- 把 `model_type` 改为 `decision` 只改类型，不清空既有 thinking、多模态与长度设置；服务端会禁止聊天与多模态探测。客户端详情页隐藏这些面板，但保存时仍按原值回传，避免覆盖。
- 决策模型：全局走 `PUT /api/models/active`（`model_type=decision`、`scope=global`）；
  智能体级该端点对非 `chat` 回 400，改走 `PATCH /api/agents/{agentId}/model-settings`（`{decision_model:{provider_id,model}}`）。
- 智能体模型设置：`GET /api/agents/{id}` 读取 `fallback_models`、`fallback_policy{enabled,target_scope}`、
  `subagent_model`、`thinking_level`、`thinking_budget`、`decision_model`；
  `PATCH /api/agents/{id}/model-settings` 提交同一组字段，**主模型不在其中**，主模型仍走 `PUT /api/models/active`（`scope=agent`）。
- OAuth：`POST /api/providers/{id}/oauth/start`（无 body）→ `{authorize_url,state,flow_type}`；
  `GET …/oauth/status?state=` → `{status: pending|completed|failed, error}`；只有 `openrouter` 注册了 flow，
  非 localhost 的 HTTP 部署在无 Hub 托管回调时会回 422。qp-test 因有托管回调，start 返回 200。

### 40.2 频道配置

- `GET /api/config/channels/schemas` 每个频道含 `config_fields`（`name/label/type/options/json_type/help/placeholder`），
  `type` 取 `switch/text/password/number/select/json`；字段名含 secret/token/password 的字符串自动标 `password`。
  **JSON 字段必须按 `json_type` 提交**：`allow_from` 在 2.3.0.post1 上是 `json_type=array`，默认 `[]`；
  提交 `{}` 或空串会得到 422 `list_type`。可选 JSON 字段留空时应沿用原值。
- `2.3.0.post1` 是 1.0.0 的完整功能基线；旧服务端仍可连接，但验证时提示部分功能不可用，频道等新端点可能返回 404。`console` 频道由服务端强制启用，
  客户端隐藏启用开关并在保存时强制 `enabled=true`。
- 未安装插件时 `GET /config/channels/{channel}` 会 404，但 schema 的 `availability` 为
  `missing_code/missing_runtime`、`repair.action=install`；客户端应显示安装面板，不能把它当作「对话不存在」。
- `POST /api/plugins/install` 安装官方频道插件（`source=bundled:<id>`）需要服务端集成频道运行时。
  纯 `qwenpaw app` 服务端返回 400 `channel_runtime_not_integrated`；这不是插件任务冲突，
  客户端应显示「服务端未集成频道运行时」，不要映射成对话正在运行。插件已加载时服务端回 409
  `Plugin 'x' is already loaded`，同样不是对话任务。
- `GET /api/config/channels/{channel}` 返回**完整配置含密钥明文**；`PUT` 是整段替换（缺省字段回落默认），
  必须 GET 后整体回写。密钥只写不读：界面不回显，未改时回写原值。
- `POST …/conflict-check` body 是拟保存配置，返回 `{conflict,agents:[{agent_id,agent_name}]}`，只做提示无强制覆盖。
- `GET …/health` 返回 `{channel,status: healthy|unhealthy|disabled,detail}`，未运行 404；`POST …/restart` 返回 `{channel,status:"restarted",detail}`。

### 40.3 技能池与技能配置

- 池列表元素含 `sync_status/tags/auto_sync/auto_update/external/external_path`；详情额外含
  `content/config/auto_sync_targets/available_builtin_languages/builtin_language`。
- `PUT /api/skills/pool/{name}/tags`、`PUT /api/skills/{name}/tags`、`PUT /api/skills/{name}/channels`、
  `POST /api/skills/pool/batch-delete` 的 body 都是**裸字符串数组**；`PUT /api/skills/{name}/preload` 是 `{preload}`。
- `PUT /api/skills/pool/{name}/automation` 原子提交 `{auto_update?, auto_sync:{enabled,targets?}}`；
  `auto_update` 仅内置技能可用（否则 400），两者都缺 422。
- 异步分发：`POST /api/skills/pool/downloads`（202）→ `{job_id,state,error,result}`，`state` 只有
  `running/cancelling/completed/failed`，**没有进度**；`GET`/`DELETE /pool/downloads/{job_id}` 轮询与取消。
  冲突预检走同步 `POST /api/skills/pool/download`（`preview_only=true`），409 detail 带 `conflicts`。
- 导入内置：`POST /api/skills/pool/import-builtin`（`{imports:[{skill_name,language}],overwrite_conflicts}`），
  冲突 409 detail 带 `conflicts`（status 取 `outdated/language_switch/conflict`）。

### 40.4 Git 写操作

- `POST /api/workspace/git/checkout` `{branch,create}` → `{branch}`；失败 400 带 stderr。
- `POST /api/workspace/git/discard` `{paths}`（空=全部）→ `{discarded:[…]}`；只影响未暂存改动，
  已跟踪文件走 `git restore`、未跟踪走 `git clean -fd`，已暂存内容不在其中。
- `POST /api/workspace/git/revert` `{commit_hash}` → `{reverted,output}`；生成一条新提交。

### 40.5 ACL 与邮件

- 聊天列表项 `POST /api/access-control/remark`（`{channel,user_id,remark}`）与 `/username`（`{channel,user_id,username}`）
  更新白/黑名单条目，与 `/pending/remark` 不是同一条。
- 邮件 `GET /api/mail-access-control/agents` → `{agents:[…]}`；`GET /processing-pauses` →
  `[{pause_id,reason,count,notified,agent_id}]`；`POST /processing/{agent_id}/resume` `{pause_id}`，暂停变化时 409。

### 40.6 修复补充

- 模型测试只走模型级：`POST /api/models/{provider_id}/models/test`，body **必填** `{"model_id": …}`；
  提供商级 `/{provider_id}/test` 仍存在，但客户端不再提供界面入口。
- 频率配置保存为差量提交：只有 `custom_headers` / `generate_kwargs` 实际变化时才发送；
  `api_key` 仅在替换或清除时出现，未改时省略以免破坏已脱敏的原值。
- 频道 `repair.action` 实测只有 `install` / `enable` / `repair` 三种，`repair.plugin_id` 与频道键同名
  （如 `mattermost`），`repair.source` 形如 `bundled:mattermost`。客户端按动作分别调用
  `/api/plugins/install`（`force=true`）、`/api/plugins/{id}/enabled` 与
  `/api/plugins/{id}/repair-dependencies`；安装成功后服务端热加载，`availability` 从
  `missing_code` 变为 `validated`，`repair` 消失。
- 频道 `config_fields` 的 `label/help/placeholder` 可能是字符串或 `{zh-CN,zh,en}` 对象；
  客户端优先 `zh-CN`，并为已知字段名补中文映射。
- 二维码授权与 Console 一致放在频道配置页；`qrcode_available` 为真才显示入口，
  `missing_code` 时显示安装动作。

---

## 41、上游 2.3.1 插件化与新聊天能力（客户端 1.0.5）

以下形状来自上游 2.3.1 源码与本地单测中的报文核对；客户端不按版本号分支，全部以端点可用性与错误码判定，2.3.0.post1 上缺失的路由回退到既有流程。

### 插件门禁与 MCP

- MCP 插件：`GET /api/mcp-plugin` 返回 `{id,installed,enabled,status,available,version,diagnostics,update?,workspace?,legacy_mcp_archived,official_plugins_path}`；`status` 实测含 `not_installed`、`disabled`、`failed`、`active`。`POST /api/mcp-plugin/install` 安装或修复；更新走通用 `POST /api/plugins/install {source, force:true}`，来源取自插件目录或 `update.source`（内置 `bundled:qwenpaw-mcp`）。`workspace.needs_review` 为真时提示待复核。
- 插件不可用时 MCP 写操作返回 `503`，`detail` 为 `{code:"mcp_plugin_unavailable", message:"…"}`。客户端保留 `errorCode`，同时保留原始 `detail` 字符串给既有的冲突解析使用，并在访问控制与运行时 ACP 页面给出前往 MCP 页面的入口。
- OAuth：`GET /api/mcp/oauth/status/{key}?session_id=` 支持会话标识（含 `/` 等字符需逐段编码），响应新增 `attempt_status` 字段。
- 插件目录：`GET /api/plugins/catalog` 的条目含 `id/plugin_id/install_url/installed/installed_version/upgrade_available`；`GET /api/plugins` 的行新增 `status` 与 `diagnostics`；启用仍为 `POST /api/plugins/{id}/enabled {enabled, interrupt_tasks}`。

### 本地 Whisper 与本地模型

- `GET /api/workspace/local-whisper-status` 在 2.3.1 新增 `plugin_installed`、`plugin_enabled`、`plugin_status`、`state`、`error`、`dependency_upgrade`；`state` 取值 `missing/disabled/installing/needs_confirmation/missing_dependencies/failed/inactive/ready`。`POST /api/workspace/local-whisper-install` 返回 202（异步安装，需轮询状态），启用走 `POST /api/plugins/local-whisper/enabled`。
- 本地模型由 `local-llamacpp` 插件提供。插件缺失或未加载时 `/api/local-models/*` 返回 404 或 503；客户端读取 `GET /api/plugins` 与 `/api/plugins/catalog` 区分「插件未安装 / 已停用 / 加载失败 / 旧版服务端不支持」，缺失时用 `install_url` 调 `POST /api/plugins/install`（已安装或存在升级时 `force=true`），停用时调启用，操作后复查。

### 频道插件

- 2.3.1 起频道 schema 行新增 `update {installed_version, version, source}` 与 `diagnostic`；`update.source` 非空表示有新版本，客户端展示版本并用 `force=true` 更新插件，更新后延时重查。飞书字段新增 `ignore_mention_all`。
- 频道列表在存在可更新版本时显示「插件有新版本 x」。

### 聊天：分支、修正与上下文

- 会话列表与历史请求统一带 `include_app_owned=false`。
- 历史响应新增 `steer_scope`、`steer {active_turn_id, needs_sync, receipts_by_turn}`、`turn_fork_capabilities {turn_id: bool}`、`history` 与 `context_state {generation, usage:{context_usage}}`。上下文用量优先取 `context_state.usage.context_usage`，为空时回退到最后一条消息 `metadata.metadata.qwenpaw_turn_usage.context_usage`。
- 分支：`GET /api/chats/{id}/fork-capability?turn_id=` 返回 `{can_fork, reason}`；`POST /api/chats/{id}/fork {turn_id}` 返回新 `ChatSpecDto`。消息元数据 `qwenpaw_transcript_position {turn_id, turn_seq, ordinal}` 提供 `turnId` 与排序位置；`ordinal` 为轮内序号、每轮从 0 开始，跨轮排序必须使用 `(turn_seq, ordinal)`。分支入口以「已完成的助手消息带 `turnId`」为条件，不以 `turnEnd` 为条件。
- 运行中修正：`GET /api/chats/{id}/steer?turn_id=` 返回 `{scope, turn_id, can_steer, needs_sync, reason, receipts}`；`POST /api/chats/{id}/steer {turn_id, client_message_id, content:[{type:"text", text}]}` 返回回执 `{turn_id, client_message_id, user_message_id, content, append_seq, revision, status, created_at, reason, message}`，`status` 取 `accepted/applied/failed/unknown` 等。消息元数据新增 `client_message_id`、`input_kind=steer`、`after_user_message_id`。4xx 视为明确失败，网络异常标为未知。服务端只把 `applied` 的修正写入 `messages`；非 `applied` 回执仅存在于 `history.steer.receipts_by_turn`，客户端需按 `content`/`status`/`reason` 重建用户消息并插入对应回合末尾。steer 用户消息在同一轮内作为行内气泡，不切分助手回合。
- SSE 解析新增 `replay_end` 与 `reconnect_required`；后者按重连需重新同步处理并提示。`object=content, delta=true` 的工具参数增量带 `type=data`，不能当作文本增量；`object=response` 的 `output` 可能是重连快照，需要导入当前轮消息。空的 message-start 帧不应生成可见的空白正文或思考行。

### 运行配置与其他

- 长期记忆 `reme_light_memory_config.memory_model` 为 `{provider_id, model}` 或 `null`，也兼容裸模型名字符串；客户端在未改动时保留原始 JSON，设置时写对象，清除时写 `null`。
- `ApprovalDto` 新增 `approval_behavior`，取 `once`、`session_rule`、`strict`、`session_app`、`unknown`；仅用于横幅标签展示，不改变按钮行为。
- Shell 工具 `execute_shell_command` 参数新增展示用 `title`；工具调用参数可能是 JSON 对象，客户端统一转成 JSON 文本后再解析 `title` 与 `command`，缺失时回退工具名。
- 智能体列表项新增 `available_in_chat`；客户端在智能体页、首页快捷入口、连接默认选择与探活结果中只保留为真的条目。

---

## 42、配套插件智能体本地数据（Bridge 1.0.2）

Bridge `1.0.2` 追加能力 `agent_data`（`protocol_version` 仍为 1），供 QwenPaw Node 按智能体保存和下发本地数据包。插件路由前缀为 `/api/plugins/qwenpaw-node-bridge/agent-data`，沿用敏感端点访问策略；请求带 `X-Agent-Id` 时校验智能体存在。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/agent-data` | 管理列表：`{version:1, agents:[{agent_id, size, sha256, updated_at}]}` |
| PUT | `/agent-data/{agentId}` | 上传原始 zip 字节，单包上限 64 MiB；原子写入插件数据目录 `agent_data/<sha256(agentId)>/bundle.zip`（目录 0700、文件 0600），返回 `{agent_id, size, sha256, updated_at}` |
| GET | `/agent-data/{agentId}` | 下载 zip，带 `Content-Length`、`ETag` 与 `Cache-Control: no-store`；缺失返回 404 `{code:"agent_data_not_found", message}` |
| DELETE | `/agent-data/{agentId}` | 删除该智能体数据，返回 `{deleted}` |

客户端数据包（zip）由 Node 定义：`agent-local-data.json` 保存版本、来源 `agentId`、不透明度、模糊、深浅色取景与进入对话设置；另外包含可选的 `avatar`、`light-background`、`dark-background` 图片条目。导入或下载后写入当前实例当前智能体；本地已有背景图时先弹窗确认覆盖。Bridge 设置页的「智能体数据」块读取管理列表并可刷新与确认删除；关于页新增「前往更新」（复制 zip 链接并跳转 `/settings/marketplace?tab=plugins`）与「复制下载链接」。

---

## 43、配套插件配置读取、数据存储与 TCP 中继（Bridge 1.1.0）

Bridge `1.1.0` 在同一 `protocol_version: 1` 上追加三个能力：`plugin_data`、`plugin_config`、`relay`，并移除 `push`、`browser`。所有端点沿用敏感端点访问策略：开启 Web 登录时只认有效令牌；未开启时只放行私有/回环来源或「受信任的连接」中的地址。

### 插件配置读取（`plugin_config`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/plugin-config/{plugin_id}` | 返回 `{version:1, plugin_id, config, configured}`，`config` 是服务端 `config.json` 的 `plugins.<id>` 去掉框架键 `enabled` 后的内容；`Cache-Control: no-store`。插件 id 只允许 `[A-Za-z0-9._-]{1,80}` |

`config.plugins` 只记录保存过配置的插件，因此已安装但从未保存过配置的插件没有这一行。这种插件返回 200，`config` 为 `{}`、`configured` 为 `false`；只有插件目录与配置行都不存在时才返回 404 `plugin_config_not_found`（文案为服务端未安装该插件）。客户端据此区分「尚未保存配置」与「未安装」。

客户端「插件配置编辑」先按 SSH 凭据闸门判定访问策略，允许时再读取并格式化预填；读不到时说明原因（Bridge 版本过旧、访问受限、插件未安装）并保留手工粘贴。

### 数据存储（`GET /data`）

返回 `{version:1, kinds:["agent","plugin"], items:[…]}`，按 `updated_at` 倒序。智能体条目为 `{kind:"agent", id, label, size, updated_at}`；插件条目另带 `plugin_id`、`scope`、`agent_id`。删除仍走既有 `DELETE /agent-data/{id}` 与 `DELETE /plugin-data/{id}?scope=…`；`agent` 作用域要带 `X-Agent-Id`。插件数据 `PUT` 的 meta 记录 `agent_id`，旧数据按 `agents.profiles` 的 id 反查目录 digest，归属不明的旧目录不展示。Bridge 设置页的「数据存储」块按类型与插件筛选。

### OpenAPI（`GET /openapi.json`）

返回本插件全部 HTTP 端点，以及 `/ssh`、`/relay/{service}` 的 `x-websocket` 扩展（协议、帧类型、关闭码）。`/events` 标 `text/event-stream`，`/agent-data/{id}` 标 `application/zip`，`/plugin-data/{id}` 标 `application/octet-stream`。后端按插件版本缓存；未带凭据的公网请求返回 401。

### TCP 中继（`relay`）

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET/PUT | `/relay/settings` | 服务列表 `{version:1, services:[{name, host, port, label}]}`；`relay_settings.json` 0600 原子写；最多 16 条，name 只允许小写字母、数字、点、下划线与短横线（1–32 字符），不允许重复 |
| GET/POST | `/relay/services` | 单条资源的列表与新增：列表与 `/relay/settings` 同形；新增成功返回 201，请求体 `{name, host, port, label?}`，重名 400 `duplicate_relay_service`，满 16 条 400 `too_many_relay_services` |
| GET/PUT/DELETE | `/relay/services/{service}` | 单条读取、整条替换与删除。`PUT` 的 `name` 省略时沿用路径名，改名重名返回 400；不存在统一 404 `relay_service_not_found`；删除返回 `{deleted:true, name}` |
| POST | `/relay/{service}/ticket` | 签发一次性 ticket：`{ticket, expires_in:60, service}`，绑定来源地址，60 秒内有效 |
| WS | `/relay/{service}` | 二进制帧转发到该服务的 `host:port`；优先用 `?ticket=`，也接受 Bearer/`?token=`；关闭码 1008（未授权/ticket 无效/未配置）、1011（目标不可达）、1013（并发已满，上限 8） |

单条端点与整表 `PUT /relay/settings` 并存：设置页仍用整表保存，OpenAPI 调用方可以按单条资源增删改查。请求体使用 Pydantic 模型，字段说明随 `/openapi.json` 一起公开。

端内插件通过 `QwenPawPlugin.bridge.relaySession(service)` 取连接地址，需要 `qwenpawApi` 权限。插件页面是 HTTPS 安全上下文，服务端为纯 HTTP 时 `ws://` 会被混合内容拦截，只能使用 `wss://`。详见 `docs/plugin-sdk/bridge-streaming.md`。

---

## 44、上游 2.3.1.post1 增量（客户端 1.1.x 评估）

以下形状来自 2.3.1 与 2.3.1.post1 两版源码的 AST 对比（493 → 502 条路由）及 qp-test 实测。**1.1.0 已接入其中三项**（本地模型开关、MCP 状态与重连、频道 `config_apply`）；平台设备管理明确不接入，原因见文末。2.3.1 客户端在 post1 上不做改动即可运行。

后台任务不接入。**2.3.1.post1 的 Web 控制台没有后台任务页面**：前端包内检索 `chat/tasks`、`caller_session_id`、`list_agent_tasks`、`result_summary` 等关键字均为 0 命中，29 条路由中无任务页；名字含「后台任务」的三处分别是工具转后台队列（`/offload-policy`，按 `toolCallId` 监听）、记忆工作器状态与 `submit_to_agent` 工具卡。该能力的入口只有 HTTP API、CLI（`qwenpaw agents chat --background`）与智能体工具（`submit_to_agent`/`check_agent_task`/`list_agent_tasks` 等）。客户端若在控制台与聊天页多出任务中心入口，会比 Web 控制台多一层功能，因此 1.1.0 不接。以下端点与形状记录保留，供 CLI 与工具侧排查使用。

### 端点增量

新增 9 条路由，无删除、无改名；`/console/*` 与 `/mcp/*` 的新路由同时挂在 `/agents/{agentId}` 作用域下。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/console/chat/tasks?caller_session_id=&state=&parent_task_id=&root_task_id=&limit=&cursor=` | 后台任务列表，`{tasks, next_cursor}`；`limit` 上限 200 |
| POST | `/console/chat/tasks/wait` | body `{caller_session_id, task_ids, mode:"all"|"any", timeout}`，`timeout` 最多 60 秒 |
| POST | `/console/chat/task/{task_id}/cancel?caller_session_id=&cascade=` | `cascade` 取 `abandon/request_cancel/terminate`；幂等 |
| GET | `/console/chat/task/{task_id}/events?caller_session_id=` | SSE：`event: state` 快照，终态后 `event: end` |
| GET | `/console/chat/task/{task_id}/artifacts/{name}` | 任务产物下载，仅允许白名单名 |
| GET | `/remote-access/platform/nodes` | `{quota:{used,limit,can_bind}, nodes:[{id,name,created_at}]}`；需 Platform 登录 |
| GET | `/remote-access/platform/nodes/status` | `{node_id: online}` |
| DELETE | `/remote-access/platform/nodes/{node_id}` | 204；吊销其他节点 |
| POST | `/mcp/reconnect/{client_key:path}` | 202，重连已保存配置不重写；客户端已禁用时 409 `Enable the MCP client to reconnect` |

### 字段增量（全部向后兼容）

- `GET /api/auth/status` 新增必填 `deployment_type`（`cloud`/`local`）与 `platform_origin`。本地部署为 `{"deployment_type":"local","platform_origin":null}`。客户端 `ignoreUnknownKeys=true`，无需改动。
- `GET /api/mcp` 每项新增 `connection_status`（`disabled/inactive/connecting/active/failed`，默认 `inactive`）与 `connection_error`。可用于在 MCP 页展示连接状态与「重连」按钮。
- `GET /api/config/channels/schemas` 每个频道新增 `config_apply {state, mode, deadline_at, interrupted_count, rolled_back, error, updated_at}`。`state` 至少含 `idle/applied/failed`；保存频道配置后由 `idle/none` 变为 `applied/graceful_replace`（实测 `console` 的 `show_tool_results` 改动）。客户端可轮询它以提示「配置已生效 / 应用失败」，不接也不影响保存。
- `GET /api/plugins/catalog` 的内置插件条目 `install_url` 可能是 venv 内绝对路径（如 `local-llamacpp 1.1.1`），`upgrade_available: true`；`POST /api/plugins/install {source, force:true}` 可直接用它升级。
- `PUT /api/local-models/config` 新增 `gpu_acceleration`（默认 true）与 `auto_update`（默认 false），仍是逐字段更新；不传不会清空。`GET` 只在 `local-llamacpp >= 1.1.1` 时返回这两个键。
- `POST /api/agents/{id}/memory/reindex?scope=` 新增 `scope=tag`；冲突返回 409 `{code:"memory_reindex_conflict"}`，标签索引不可用返回 `{code:"tag_index_unavailable", rebuild:{scopes:["tag"]}}`。
- `POST /api/console/upload` 的 `url` 经 `_normalize_resolved_path()`，Windows 为盘符路径，Linux 不变。

### 后台任务实测形状

`POST /api/console/chat/task` 返回 `{task_id, timeout}`（默认 3600 秒）。详情 `GET /api/console/chat/task/{id}` 含：

```json
{
  "task_id": "task-9bedf7ead8f8",
  "client_request_id": "smoke-req-1",
  "parent_task_id": null,
  "root_task_id": "task-9bedf7ead8f8",
  "depth": 0,
  "title": "…",
  "metadata": {},
  "state": "completed",
  "result_summary": "…",
  "error": null,
  "artifacts": [],
  "timeout_s": 3600,
  "created_at": 0.0,
  "started_at": 0.0,
  "finished_at": 0.0,
  "cancel_requested_at": null,
  "notified_at": 0.0,
  "status": "finished",
  "result": { }
}
```

`state` 取 `running/completed/failed/cancelled/timed_out`；列表项不含 `result`、`status`。`metadata` 上限 16 KiB、64 键、嵌套 3 层；`client_request_id` 与任务 id 最长 200 字符且禁止换行。`caller_session_id` 必须与创建时的会话一致，否则 403。

**`caller_session_id` 就是提交请求里原样传入的 `session_id`，服务端不做换算。** 实测：以聊天记录的 `id` 作为 `session_id` 提交，列表按这个 id 查得到；按该对话 `ChatSpec.session_id` 的原始值查不到，两者在服务端是两个会话。客户端发消息时用的就是 `ChatSpec.session_id`（见 `chatSendIdentity`），因此任何按会话查询任务的调用方都必须用同一个值作为归属键，不能用 chat id。一个 `session_id` 在 `/api/chats` 里可能对应多个对话（Web 端在同一会话里反复新建就会出现），任务归属落在会话级别。缺参数返回 422，归属不符 403，已完成任务的取消幂等返回 `cancelled:false`。

### 后台任务的完成通知（客户端需注意）

任务进入终态且提交方会话空闲时，服务端会在**提交方聊天**里主动注入一轮新回合，这轮由服务端生成，不是用户发的。实测流程：

1. `POST /api/console/chat/task` 用某个 `session_id` 提交任务后，目标智能体会**新开一个独立会话**执行（该会话的 `name` 取首条消息摘要，`session_id` 沿用提交时的值）。
2. 任务完成后，提交方会话收到一条 `role=user` 的原始消息，`text` 以 `<task-notification>` 开头、`</task-notification>` 结尾，内容列出每个任务的 id、标题、终态与 `result_summary`，并提示模型用 `check_agent_task` 取完整结果。
3. 随后同一会话多出一轮助手回复（服务端自动生成），向用户说明完成情况。多个任务同时完成会合并为一轮。

对 QP Node 的影响：这条 `<task-notification>` 在历史接口里是普通 `role=user` 文本。Web 控制台与 QP Node 都按普通用户消息渲染，会看到一段 XML 原文。这是两边一致的表现，不属于客户端缺陷；1.1.0 不为此增加特殊渲染分支。若上游将来在 Web 控制台补上任务界面并同时处理这条通知，客户端再跟随。

### 暂不接入

- **平台设备管理**（`GET/DELETE /remote-access/platform/nodes*`）：属 Platform 云账号中心的能力，需要先绑定平台账号、经网关与中继远程访问；QP Node 通过 Bridge 令牌直连本地实例，不占平台节点配额，该功能在手机端没有实际用途。实测本地部署调用返回 409 `Sign in to Platform first`。
- `QWENPAW_BASE_PATH`：服务端可选子路径部署，默认空/`/` 行为不变，本地客户端不受影响。
- 插件 SDK `themeTokens` 能力：要求 SDK 1.2.0，属插件主题扩展。
- `_trusted_tag`：服务端内部消息标记，请求体中的同名字段会被剥离。
- exFAT/SQLite 与会话迁移修复：服务端存储层，接口形状不变。
