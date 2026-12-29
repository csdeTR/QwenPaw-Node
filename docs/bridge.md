# QwenPaw Node Bridge

QwenPaw Node Bridge（下文简称 Bridge）是 QwenPaw Node 的配套服务端插件。插件运行在 QwenPaw 服务端进程内，通过 `/api/plugins/qwenpaw-node-bridge` 下的端点补上核心 API 没有提供的能力，包括全文检索、事件流、设备配对、SSH 中继、数据存储与更新检查等。

Bridge 与 QwenPaw Node 是两个独立仓库，版本号各自编号，不一一对应。客户端按插件自述里的 `capabilities` 判断某项功能是否可用，不按插件版本号推断。接口契约与实测细节见[协议文档](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md)：第 24、31.6、[37（设备配对）](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md#37设备配对与访问令牌登录插件-v043配对码扩展-bridge-100bridge-110-起移除隧道)、39、42、43 节。

- 仓库：[GitHub](https://github.com/csdeTR/QwenPaw-Node-Bridge) / [Gitee](https://gitee.com/csdetr/QwenPaw-Node-Bridge)
- 版本变化：[变更记录](https://github.com/csdeTR/QwenPaw-Node-Bridge/blob/master/CHANGELOG.md)
- 配对码替代工具：[QwenPaw Node Pair](pair.md)

## 安装与验证

在 QwenPaw Web 控制台的「插件」页填入下面的地址安装，GitHub 与 Gitee 任选其一。这两条地址始终指向最新版。

GitHub：

```
https://github.com/csdeTR/QwenPaw-Node-Bridge/releases/latest/download/qwenpaw-node-bridge.zip
```

Gitee：

```
https://gitee.com/csdetr/QwenPaw-Node-Bridge/releases/download/latest/qwenpaw-node-bridge.zip
```

也可以在服务端命令行安装：

```bash
~/.qwenpaw/venv/bin/qwenpaw plugin install \
  https://gitee.com/csdetr/QwenPaw-Node-Bridge/releases/download/latest/qwenpaw-node-bridge.zip
```

`2.3.0.post1` 只有 `plugin validate` 要求解压后的目录，`plugin install` 可以直接接受目录、zip 与 URL。`plugin validate` 遇到 `plugin.json not found` 一类报错时，先解压安装包，再对目录执行校验。

安装后插件会重新加载，通常需要数秒。若接口一直返回 404，重启服务端后再试。请求自述端点确认：

```bash
curl -s http://127.0.0.1:8088/api/plugins/qwenpaw-node-bridge/info
```

```json
{"plugin_version":"1.1.0","protocol_version":1,
 "server_version":"2.3.1",
 "capabilities":["info","search","sse","portability","ssh","pairing","update","pairing_v2","agent_data","plugin_data","plugin_config","relay"]}
```

返回 404 表示未安装，或安装后尚未加载完成；返回 401 表示服务端开启了登录而请求未携带有效令牌（未带、令牌无效或已过期），不代表插件不存在。安装后立刻请求可能仍是 404，稍等片刻再试。

## 能力一览

| 能力名 | 提供的能力 | 客户端入口 |
| --- | --- | --- |
| `info` | 插件自述，返回插件版本、契约版本、服务端版本与能力清单 | 连接验证时显示插件版本；未安装时给出安装提示 |
| `search` | 会话全文检索，中文按 `LIKE` 匹配，英文走 FTS5 | 对话页「更多操作 → 全文检索」 |
| `sse` | 收件箱未读数与待审批数的事件流 | 首页「待处理」与本地通知 |
| `portability` | 转发导入任务，绕开核心端点只允许回环访问的限制 | 控制台「智能体配置 → 从其他客户端导入」 |
| `ssh` | SSH 中继，手机经插件连接服务端可达的 SSH 目标 | 终端来源「Bridge 中继」 |
| `pairing` | 设备配对的基础能力，签发访问令牌并生成二维码 | 扫码登录、添加实例 |
| `pairing_v2` | 完整配对码：实例名称、多地址、别名、反向代理凭据与仅令牌模式 | 扫码登录、添加实例 |
| `update` | 检查插件的新版本 | Bridge 设置页「关于」与客户端更新提示 |
| `agent_data` | 按智能体保存与下发本地数据包 | 智能体资料「本地数据管理」 |
| `plugin_data` | 按插件保存与下发数据，支持 ETag 条件更新与配额 | Bridge 设置页「数据存储」按插件筛选 |
| `plugin_config` | 读取服务端 `config.json` 中某个插件的配置 | 「插件配置编辑」预填 |
| `relay` | 通用 TCP 中继，并提供 `/openapi.json` | 端内插件 `relaySession`；VNC 等客户端插件 |

客户端只按能力名开关功能。安装旧版 Bridge 时，缺少的能力对应的入口会置灰或隐藏，不影响其余功能。

## 设置页

安装后从 QwenPaw Web 控制台的「设置 → 扩展设置 → QwenPaw Node Bridge」进入设置页。页内按功能分块，每块独立保存，改动不会影响其它块。

| 分块 | 用途 |
| --- | --- |
| 设备配对 | 签发手机端登录用的访问令牌，并生成可直接扫描的二维码 |
| 数据存储 | 查看 Bridge 保存的智能体数据与插件数据，可按类型与插件筛选 |
| SSH 中继 | 配置手机端「Bridge 中继」使用的 SSH 目标与凭据 |
| TCP 中继 | 配置 VNC 等普通 TCP 服务，供客户端插件经 WebSocket 转发 |
| 受信任的连接 | 与 App 侧配合，决定哪些地址可以获取 SSH 凭据、配对令牌等敏感内容 |
| 插件日志 | 查看设置变更、SSH 连接与修复动作的最近记录，内容已在服务端脱敏 |
| 语言 | 设置 Bridge 设置页与后端提示使用的语言（简体中文、English），不改变 QwenPaw 控制台的语言 |
| 关于 | 查看插件与服务端版本，设置每日更新检查 |

## 设备配对

核心服务端没有签发设备令牌的端点，`qwenpaw auth` 也只有 `reset-password`。Bridge 在设置页签发专用访问令牌，并把地址、令牌与可选凭据拼成配对码画成二维码，供 QwenPaw Node 扫码登录。

**签发前提。** 服务端必须开启 Web 登录认证并至少有一个已注册用户。未开启认证时签发请求返回 409，令牌列表为空数组；这种情况下客户端本来就不需要登录，也就用不到配对码。

**两种模式。** 页面提供「扫码配对」与「仅令牌」两种模式：

- **扫码配对**：填写实例名称、服务器地址与别名，可选填反向代理 Basic 账号与密码。地址只支持直连地址，最多 8 条。生成的完整配对码要求 Bridge 1.0.0 及以上。
- **仅令牌**：二维码只包含访问令牌，地址与名称由用户在应用内填写。适合只更新访问令牌，或在表单里手动补全地址的场景。

有效期可选 7 天、30 天、90 天与长期。长期令牌正常由插件按固定到期日签发，不采用核心默认的一百年；核心私有签名接口不可用时会回退核心的一百年令牌。

**签发之后。** 令牌原文只在签发响应里出现一次，列表与登记文件都不保存原文。已签发的令牌可以改名、吊销与删除；删除前必须先吊销。正常情况下吊销立即生效；核心升级导致内部吊销接口不可用时，记录仍标记为已吊销，响应里的 `immediate` 为 `false`，但令牌实际要到到期时间才失效，界面只显示「已吊销」。

**二维码等同凭据。** 反向代理密码会随二维码一起出现，截图或转发二维码等同于泄露登录凭据。请勿在公共电脑上生成或保存二维码。

Bridge 不生成「无认证配对码」。服务端未开启 Web 登录时，可以使用 [QwenPaw Node Pair](pair.md) 的「无认证配对码」，但客户端尚未支持该版本，扫码后会提示升级应用。

## 数据存储

设置页的「数据存储」统一列出两类数据：

- **智能体数据**：按智能体保存的本地数据包，包含头像、浅色与深色背景、外观设置。客户端在智能体资料的「本地数据管理」里上传、下载、导入与导出；单个数据包上限 64 MiB。
- **插件数据**：端内插件通过 `qwenpawApi` 权限保存的数据，按插件 id 与 `agent` / `global` 作用域隔离。`agent` 作用域按请求头 `X-Agent-Id` 区分智能体，`global` 由所有智能体共享。单个插件上限 16 MiB，单个作用域总量上限 64 MiB，插件数上限 200。覆盖已有数据必须携带匹配的 `If-Match`，否则返回 412；新建无需条件头。

数据保存在 `~/.qwenpaw/plugin_data/qwenpaw-node-bridge/` 下，目录权限 0700，文件权限 0600，写入使用临时文件加原子替换。设置页可以刷新列表并确认删除，删除后无法恢复。

## SSH 中继与 TCP 中继

**SSH 中继**用于手机只能访问 QwenPaw Web 端口、但服务端可以到达目标 SSH 的场景。设置项包括主机、端口、用户名与认证方式：密钥认证可以填写服务端已有的私钥路径，也可以直接粘贴私钥；密码认证填写登录密码。私钥与密码不会通过设置读取接口回传。客户端把「Bridge 中继」作为终端来源，插件只连接设置里的目标，不接受客户端指定主机；同时最多 4 条连接。

**TCP 中继**用于 VNC 等普通 TCP 服务。设置页可以添加服务，字段为服务名、主机地址、端口与显示名称，最多 16 条。客户端插件先请求 60 秒有效的一次性 ticket，再用 WebSocket 连到 `/relay/{service}`，插件以二进制帧转发到配置的 `host:port`；同时最多 8 条连接。插件页面是 HTTPS 安全上下文时，纯 HTTP 服务端下的 `ws://` 会被混合内容策略拦截，只能使用 `wss://`。

`GET /api/plugins/qwenpaw-node-bridge/openapi.json` 返回本插件的 OpenAPI 文档，包含 HTTP 端点与 `/ssh`、`/relay/{service}` 的 WebSocket 扩展说明。

## 安全与受信任的连接

Bridge 的敏感端点包括 SSH 设置与凭据、设备配对、数据存储、TCP 中继、插件配置读取、插件日志与更新检查。这些端点都会自行校验访问策略，不依赖核心中间件：

- 服务端开启 Web 登录认证时，只接受携带有效令牌的请求。
- 未开启认证时，来自私有、回环、链路本地、CGNAT 或 ULA 网段的请求可以通过。
- 请求的 Host 命中 Bridge 侧「受信任的连接」时也可以通过。

**两侧都要配置（限服务端未开启 Web 登录认证时）。** 未开启认证时，从域名或非内网地址访问，App 侧与 Bridge 侧必须添加同一地址或域名，敏感内容才会下发。Bridge 只保存地址或域名，按请求 Host 匹配。开启 Web 登录认证后只接受有效令牌，受信任的连接不参与放行。受信任的连接表示用户确认该地址是私有的，属于访问策略，不是密码学认证。

**反向代理。** 经反向代理访问且直连对端属于私有、回环、链路本地、CGNAT 或组网网段时，必须设置 `QWENPAW_BRIDGE_TRUST_PROXY=1`，并确保代理覆盖 `X-Forwarded-For` 或 `X-Real-IP` 与 `X-Forwarded-Host` 等转发头；否则请求按来源不确定处理，敏感端点会拒绝。转发头只在开启该变量且直连对端属于上述网段时采信，公网直连的代理不会被当作可信来源。组网工具分配的非标准网段可以用 `QWENPAW_BRIDGE_TRUSTED_CIDRS` 声明为私有来源。

公网部署仍应开启 Web 登录认证并使用 HTTPS。受信任的连接不能替代认证。

## 更新检查

「关于」块默认开启每日检查，时间默认 09:00，检查对象是 Bridge 仓库的 GitHub 最新正式发布。可以分别关闭 Console 提示与 QwenPaw Node 提示，也可以手动点「检查更新」。检查失败不会抹掉上一次成功的结果，界面会同时显示错误信息；服务端在检查时间之后启动且当天尚未检查时会立即补查。

## 版本与兼容性

- 插件清单要求服务端版本不低于 `2.2.2`，契约版本 `protocol_version` 当前为 `1`。
- 新增能力只追加到 `capabilities`，不递增 `protocol_version`，旧客户端忽略未知能力即可。
- 设备配对基础能力从 Bridge 0.4.3 开始提供，完整配对码从 1.0.0 开始，智能体数据从 1.0.2 开始，插件数据、插件配置与 TCP 中继从 1.1.0 开始。
- Bridge 1.0.1 曾提供 SSH 隧道配对码能力（`pairing_v3`），1.1.0 已移除；配对码只承载直连地址。

## 故障排查

| 现象 | 原因与处理 |
| --- | --- |
| `/info` 返回 404 | 插件未安装，或安装后尚未加载完成；先确认「插件」页里有该插件，稍等再试 |
| `/info` 返回 401 | 服务端开启了登录，请求没有带令牌；在 Web 控制台内访问，或带上有效令牌后重试 |
| `plugin validate` 报 `plugin.json not found` | `plugin validate` 只接受解压后的目录，先解压再对目录执行；`plugin install` 可直接接受目录、zip 与 URL |
| 设备配对签发返回 409 | 服务端未开启 Web 登录认证；启用认证并注册用户后再签发 |
| 访问 SSH 凭据或数据接口返回 401，提示 `trusted_address_required` | 来源不在私有网段；开启 Web 登录认证，或在 App 与 Bridge 两侧添加同一受信任的连接 |
| 读取插件配置返回 404 `plugin_config_not_found` | 服务端既没有该插件目录，也没有保存过它的配置 |
| 插件数据写入返回 412 `plugin_data_etag_mismatch` | 覆盖时没有携带匹配的 ETag；重新读取后再写入 |
| 插件数据写入返回 413 `plugin_data_too_large` | 超过单插件 16 MiB 上限；减少单次数据或拆分到多个插件 |
| 插件数据写入返回 413 `quota_exceeded` | 超过单作用域总量或插件数上限；先清理不需要的数据 |
| 「关于」手动检查返回 502 | 无法访问 GitHub；保留上一次成功结果，网络恢复后重试 |

## 相关链接

- [使用手册：第一次连接](guide/connect.md)：安装提示、扫码登录与访问令牌的使用流程。
- [使用手册：对话](guide/chats.md)：全文检索的界面说明。
- [使用手册：终端与 Git](guide/terminal-git.md)：Bridge 中继的来源与安全限制。
- [使用手册：QwenPaw Node 插件](guide/plugins.md)：插件数据的用途与权限。
- [使用手册：配置、智能体与运行时](guide/config-agents.md)：「从其他客户端导入」的流程。
- [QwenPaw Node Pair](pair.md)：不安装插件时生成配对码。
- [协议文档](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md)：端点形状、字段与实测边界。
