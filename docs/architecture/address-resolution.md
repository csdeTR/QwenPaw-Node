# 地址解析与网络感知

同一台服务端常有多个入口。局域网地址在家快、出门不通；EasyTier 之类的隧道地址相反。
用户不应为此手动切换实例，因此地址列表带优先级，请求时按顺序回退。

## 地址模型

`InstanceConfig.addresses: List<AddressEntry>`，每条含 `id`、`type`（`DIRECT` / `SSH`）、
`url`（仅直连）、可选的 `alias`（显示名）、可选的 `preferOn: NetworkHint`（`kind` 为
`vpn` 或 `wifi`，wifi 可再限定 `ssid`），以及仅 SSH 使用的 `tunnel: SshTunnelSpec`
（主机、端口、用户、认证、私钥 id、远端 QwenPaw 地址与本机监听参数）。
id 由 URL 或 SSH 端点的 SHA-1 前 16 位确定性生成；旧 JSON 无 id，加载时 `ensureId()` 补齐一次。

隧道凭据不放进 `AddressEntry` 的持久化字段：密码存 `TunnelCredentialStore`
（键 `cred|实例|地址`），私钥存全局 `SshKeyStore`，主机指纹按
`tunnel|实例|地址|host|port` 隔离。直连终端的 `SshProfileStore` 与隧道互不复用。

新增流程在进入表单或向导时就生成实例 id（`InstanceDraft.instanceId`），临时隧道、
正式连接、凭据与指纹共用同一个域；否则验证阶段确认的指纹在正式连接时读不到，
会反复弹出确认。隧道启动遇到未记录的主机密钥时挂起当前连接等待确认（上限 5 分钟），
确认后在同一次调用里重连；取消、关闭对话框或超时按失败处理。

两个旧字段只作为迁移源：`baseUrl`（最早的单地址）与 `baseUrls`（上一版的字符串列表）。
两者都标了 `@EncodeDefault(NEVER)`——存储用 `encodeDefaults = true`，
不加这个标记会把 `"baseUrl": null` 一起写进去。`migrated()` 按
`addresses > baseUrls > baseUrl` 三级迁移，且幂等。

## 解析顺序

`InstanceRepository.resolveOrder()` 输出一次请求应当尝试的地址顺序，五级优先：

1. 本次运行手动指定的地址（`sessionPick`，不落盘）
2. 当前网络命中某条地址的 `preferOn`（例如「检测到 VPN 时用 EasyTier」）
3. 用户长期指定的 `preferredBaseUrl`
4. 本次运行在该网络下已探明的可用地址（`runtimeHit`）
5. 用户设定的原始顺序

**`sessionPick` 与 `preferredBaseUrl` 是两层，不能合并。** 前者只影响本次打开
（用户在编辑实例页的「选择地址」里点某条地址），进程结束即失效；后者写进配置、长期有效
（在「编辑实例」的地址条目里改）。把两者塞进一个字段会导致「只想临时换一下」变成永久改动，
或反过来让长期偏好重启后丢失。「选择地址」对话框只列直连地址：SSH 条目的本地端口每次
启动都可能变化，不能作为稳定的选择键。

五级里前四级都只把地址**提到最前**，不去重也不排他。排他会让一次手动选择
在地址故障时使实例彻底不可用——这与「失败就回退」的诉求直接冲突。

地址级隧道的条目在解析时向 `AddressTunnelGateway.ensureStarted()` 取本地 URL：
DIRECT 直接用 `url`，SSH 先启动隧道，未就绪或失败就跳过并继续下一条。同步的
`resolveOrder()` 只读已运行的隧道，因此不会把未监听的本地端口写进请求链；
`connect` / `connectWithToken` / `probeReachable` 与已保存实例的智能体请求走
`AddressChain`：轮到某条 SSH 条目时才启动它，避免把列表里所有隧道依次拉起、
互相踢掉后只剩末尾一条可用。网关用互斥保证同一时刻只保活一条会话，切换条目时
先停旧再起新；`bind()` 解析出当前连接地址后调用 `InstanceRepository.reconcileTunnel()`，若运行中的隧道不属于当前实例，或当前地址已不是该隧道的本地 URL（例如改用直连地址），则断开会话、取消重连监听并移除通知与快捷入口；删除实例时同样停止该实例隧道。连接页草稿验证与诊断的临时隧道不经过该 reconcile。

优先级判定的实现抽成纯函数 `resolveOrderPure()`，因为它有五个输入、
五种组合，只有单测能覆盖到边界（例如 `sessionPick` 指向已从列表删掉的地址时应当忽略）。

**`sessionPick` 必须同步进 `AppState`。** 仓库里它是普通 `mutableMap`，
不是可观察对象；界面直接读仓库的话，用户在选择地址对话框里点完某条，
Compose 不会重组，界面停在「自动选择」。`AppViewModel.chooseSessionAddress()` 因此同时写仓库与
`_state.sessionPicks`，界面读后者。

## `runtimeHit` 必须按网络分桶

键是 `id@网络类型`。单桶缓存会造成很具体的问题：在家连上局域网后缓存记下
`192.168.x.x`，出门 VPN 上线时缓存仍指向那个地址，于是每条请求都要先等一遍
连接超时才回退——这正是「备用地址不生效」的观感来源。网络一变桶就换，缓存自然失效。

`remove(id)` 必须按 `id@` 前缀清掉该实例的全部桶，否则删除实例后缓存残留。

## 冷启动必须探测

`resolvedBaseUrl()` 返回的只是「排序后的第一个」，**不保证可达**。
冷启动或重装后运行期缓存为空，若用户把已在当前网络下失效的地址排在第一位，
界面会直接报连接失败，备用地址没有机会被尝试。

因此 `AppViewModel` 在冷启动绑定后调用 `probeReachable()`：按解析顺序用
`probeClient()`（`DEFAULT` 档，8 秒 `callTimeout`）逐个探测 `GET /api/version`，
命中地址与当前绑定不同就重绑并重载。全部失败则保持原状，由用户手动处理。

## 网络感知

`NetworkMonitor` 注册 `registerDefaultNetworkCallback`，输出 `current: Snapshot(kind, ssid)`
与 `online: Boolean`。三个实现约束：

1. **必须同时覆写 `onAvailable`、`onLost` 与 `onCapabilitiesChanged`。**
   VPN 断开时系统只回调 `onLost`，不再给一次能力变化；只听能力变化的话，
   VPN 拔掉后客户端仍以为自己在 VPN 上。
2. **判 VPN 看 `TRANSPORT_VPN` 本身**，不能用「非 wifi 即 vpn」反推——
   VPN 生效时 `TRANSPORT_WIFI` 通常仍为 true。
3. **SSID 拿不到时返回 null**，不主动申请定位权限。不用该功能的用户不应被打扰；
   代价是无法按 WiFi 名称绑定地址，VPN 判断不受影响。

`AppViewModel` 订阅 `online`，只在 `false → true` 跳变时重载。
订阅时要 `drop(1)`：`StateFlow` 在订阅瞬间会先发一次当前值，
不丢会立刻重复拉一轮会话列表。

## 验证与探测的超时

主客户端 `defaultClient()` 的连接超时 20 秒、读超时 10 分钟，且没有 `callTimeout`。
这对正常请求合适（生成可能很久），但「连上但对端不回包」（隧道或 VPN 半开连接）
会让验证界面干等十分钟。

因此新增 `probeClient(policy)`：按 `AddressProbePlan.ProbePolicy` 分档创建客户端。默认档 `DEFAULT` 为 connect 4s / read 5s / `callTimeout 8s`，用于冷启动探测、诊断以及插件与检索等其他探测；验证连接时按主机地址分为 `LAN`（connect 1.5s / read 2.5s / `callTimeout 3s`）与 `WAN`（connect 2.5s / read 3.5s / `callTimeout 4.5s`）两档。验证采用并行探测，相邻地址间隔 200ms、总预算 5s。同一档位的客户端实例按 `ProbePolicy` 缓存复用，但内部使用 `ConnectionPool(0, 1, TimeUnit.NANOSECONDS)`，连接池不保留空闲连接，每次探测都重新握手。原因是 QwenPaw（uvicorn）的 keep-alive 只有 5 秒，两次验证的间隔通常远超它，复用旧连接只会读到 EOF，把可用地址误报为网络中断。探测同时设置 `retryOnConnectionFailure = false`，一次失败即为真实失败。验证只发一个 `GET /api/version`：验证的目的是回答「这个地址现在通不通」，不需要同时判断是否要登录，鉴权交给真正连接时的流程。

## 地址规范化：协议、端口与托管平台

所有入口（验证、连接、列智能体、保存实例）最终都调用
`InstanceRepository.normalizeBaseUrl()`，因此地址相关的三条规则集中在这一个函数里，
不在各页面重复。

**协议按主机判断，不再一律补 `http://`。** 内网地址（`localhost`、`127.*`、`::1`、
`10/8`、`172.16/12`、`192.168/16`、`169.254/16`、`100.64/10`，以及
`.local`、`.lan`、`.internal`、`.home` 结尾的域名）补 http，其余补 https。
显式写了协议的地址不改写。判据是「这个地址在内网还是公网」，
而不是「服务端是否支持 https」——后者客户端无从得知。

**端口回填跟随协议**：https 回填 443，http 回填 80。此前统一回填 80，
`https://example.com` 会变成 `https://example.com:80`，请求直接连不上。

**托管平台域名在规范化阶段拦截。** `qwenpaw.platform.agentscope.io`
（含子域名）与 `modelscope.cn`（含子域名）抛 `IllegalArgumentException`，
消息即给用户看的提示。这两类实例连接走平台自己的鉴权与转发，
按自建实例直连只会得到 401/404，在填地址这一步说明白比让用户反复试更好。

放在这里同时解决了「阻止进入下一步」：验证连接必然经过本函数，
抛错后 `InstanceWizard` 的 `verified` 保持 false，「下一步」因此不可点，
不需要在界面层再写一次域名判断。
