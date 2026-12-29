# QwenPaw Node Pair

QwenPaw Node Pair（下文简称 Pair）是 QwenPaw Node 的本地配对码生成工具，纯静态网页，在本机拼装配对码并绘制二维码，不连接任何服务端。适合无法在服务端安装 Bridge，或只需要临时生成一枚配对码的场景。

- 在线工具：<https://csdetr.github.io/QwenPaw-Node-Pair/>
- 源码：[GitHub](https://github.com/csdetr/QwenPaw-Node-Pair) / [Gitee](https://gitee.com/csdetr/QwenPaw-Node-Pair)

## 快速开始

1. **取得访问令牌。** 打开「QwenPaw 令牌获取命令生成器」，按 QwenPaw 的部署方式选择「本机安装」「Docker 容器」或「登录接口」，复制生成的命令到 QwenPaw 所在机器执行，取得访问令牌。服务端未开启 Web 登录认证时跳过这一步，改用「无认证配对码」。
2. **填写配对码信息。** 回到「配对码生成器」，选择生成类型，填写实例名称（可选）、服务器地址与别名，粘贴访问令牌。
3. **生成并扫码。** 点击「生成配对码」，使用 QwenPaw Node 内的扫描入口读取二维码；也可以复制配对码文本或下载二维码 SVG。使用系统相机扫描只会得到一段文本。

## 使用前须知

- 二维码与访问令牌等同于登录凭据。请勿在公共电脑或装有不可信扩展的浏览器中使用，也不要截图外传。
- 页面不向任何服务器发送数据，也不发起业务网络请求。配对码、访问令牌与密码只存在于页面内存，关闭或刷新即清除。
- 页面只在本地保存三项界面偏好：`qwenpaw-node-pair:disclaimer-hidden`（「不再显示使用前提示」标记）、`qwenpaw-node-pair:theme`（外观）与 `qwenpaw-node-pair:locale`（语言）。不写入 Cookie、网址或日志。
- 二维码在本地用 [uqr](https://github.com/unjs/uqr) 生成，不调用第三方二维码接口。

首次打开页面会显示使用前提示，勾选「不再显示此提示」后以后不再弹出。提示中的所有内容都不影响离线使用。

## 界面与语言

- **外观**：页头右上角的显示器图标提供「跟随系统」「浅色」「深色」三态，默认跟随系统。
- **语言**：页头右上角的地球图标可切换简体中文、English 与日本語。首次访问按浏览器语言自动选择，其余语言回落到简体中文；手动选择后保存在本地，之后以保存的选择为准。

## 配对码生成器

打开页面后默认进入「配对码生成器」。生成类型有三项：

| 类型 | 适用场景 | 配对码内容 |
| --- | --- | --- |
| 完整配对码 | 服务端已开启 Web 登录认证，需要在扫码时一并填入地址与名称 | `v=1`，含名称、地址、别名、可选反向代理凭据与访问令牌 |
| 仅令牌码 | 只需要更新访问令牌，地址由用户在应用内填写 | `v=1&token=...` |
| 无认证配对码 | 服务端未开启 Web 登录认证 | `v=2&auth=none`，不含访问令牌，可含名称、地址、别名与反向代理凭据 |

完整配对码与无认证配对码均可填写实例名称（可选，最多 64 字符）、服务器地址与别名（最多 5 条），以及可选的 nginx 或 openresty Basic 验证账号与密码（各最多 128 字符，须同时填写）；完整配对码还需填写访问令牌。地址支持上移、下移与删除，第一条为默认地址，其余按顺序回退。仅令牌码只保留访问令牌输入框。

反向代理账号与密码的 128 字符上限由页面输入框的 `maxlength` 施加，生成函数本身不截断；无认证码（`v=2`）的实现只校验账号与密码成对，不校验该上限。这些是本地界面限制，不是服务端强制约束。

**反向代理验证。** 该区块默认收起，仅在反向代理启用了 Basic 验证时填写。账号与密码必须同时填写或同时留空；密码会随二维码下发，等同于凭据。

点击「生成配对码」后，页面显示二维码、配对码文本与字符数，并提供「复制配对码」与「下载二维码 SVG」。二维码请使用 QwenPaw Node 内的扫描入口读取；使用系统相机扫描只能得到一段文本。

**限制：**

| 项 | 上限 |
| --- | --- |
| 服务器地址 | 5 条 |
| 实例名称、别名 | 64 字符 |
| 反向代理账号与密码 | 128 字符（界面 maxlength；无认证码不校验） |
| 配对码总长 | 1800 字符 |

Pair 与 Bridge 的配对码都只包含直连地址，不生成协议中的 `ai`、`tun`、`tpass`（SSH 隧道）字段。需要在 QwenPaw Node 中使用 SSH 隧道时，请在实例的地址条目中单独添加。

## 令牌获取命令生成器

QwenPaw 核心不提供签发设备令牌的端点，`qwenpaw auth` 也只有 `reset-password`。这个选项卡按运行环境生成命令，命令在 QwenPaw 所在机器上执行，令牌只出现在终端输出里，网页不会接收或保存。

**三种运行方式：**

- **本机安装**：用运行 QwenPaw 的同一系统用户执行 `~/.qwenpaw/venv/bin/python`，调用 `qwenpaw.app.auth.create_token` 签发令牌，再请求 `/api/auth/verify` 校验。必须使用与 QwenPaw 相同的系统用户，不要使用 root 或 sudo，否则会读取另一份密钥目录，签发的令牌不被服务端认可。
- **Docker 容器**：通过 `docker exec` 在容器内执行同一段脚本。需要填写容器名，可选填容器内用户与解释器路径；容器内用户必须与运行 QwenPaw 的用户一致。
- **登录接口**：向 `POST /api/auth/login` 提交用户名与密码，`expires_in` 为秒数。适合任何能够访问实例的机器，也适合容器部署或已移出免认证白名单的场景；密码通过 `getpass` 读取，不进入命令行历史与进程参数。

有效期可选 7 天、30 天、90 天与长期。长期在核心侧表示约一百年。生成结果还附带一条可选的认证状态检查命令，用于确认 `/api/auth/status` 是否可达以及认证是否已开启。

本机与 Docker 方式会在签发后立即调用 `/api/auth/verify` 自检，避免把用错用户签出的令牌带到手机上才报 401。登录接口方式会区分密码错误（401）、账号锁定（423）与请求过多（429）。

以此方式取得的令牌不在 QwenPaw Node Bridge 的登记表中，Bridge 设置页无法查看、改名或吊销；核心提供 `POST /api/auth/revoke-token`，可携带令牌原文单独吊销。需要按设备管理令牌时，请使用 Bridge 的设备配对。

## 配对码格式

格式以 QwenPaw-Node 仓库的[协议文档第 37 节](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md#37设备配对与访问令牌登录插件-v043配对码扩展-bridge-100bridge-110-起移除隧道)为准。Pair 是继客户端 `PairQr` 与 Bridge `_pair_payload` 之后的第三份实现，靠协议里的样例串互相校准，`npm test` 会逐字比对。

### v1：需要访问令牌

```
qwenpaw-node://pair?v=1&name=<pct>&addr=<pct>&addr=<pct>&alias=<pct>&alias=<pct>&buser=<pct>&bpass=<pct>&token=<pct>
```

- 键序固定：`v` → `name` → 全部 `addr` → 全部 `alias` → `buser`/`bpass` → `token`。
- 百分号编码按 RFC3986 只保留 `A-Z a-z 0-9 - . _ ~`，其余按 UTF-8 字节转 `%XX`；`+` 不当作空格。
- 仅令牌模式为 `qwenpaw-node://pair?v=1&token=<pct>`，地址由用户在应用内填写。

### v2：未开启 Web 登录认证

```
qwenpaw-node://pair?v=2&auth=none&name=<pct>&addr=<pct>&alias=<pct>&buser=<pct>&bpass=<pct>
```

- 不含 `token`，也不含 QwenPaw 账号密码；`buser`/`bpass` 是反向代理 Basic 凭据，不是 QwenPaw 登录凭据。
- 旧客户端把 `v=2` 判为不支持的版本，提示升级应用，不会误报缺少令牌。
- **客户端尚未支持该版本。** Pair 先提供生成端；客户端需要按「`v=2` 且 `auth=none` 时不要求登录、令牌为空」的语义解析后才可使用。

## 与 Bridge 的分工

| 项目 | QwenPaw Node Bridge | QwenPaw Node Pair |
| --- | --- | --- |
| 运行位置 | 服务端插件 | 浏览器本地静态页 |
| 是否需要安装 | 需要 | 不需要 |
| 访问令牌来源 | 插件签发并登记 | 用户在本机取得后粘贴 |
| 能否在 Bridge 界面管理令牌 | 能 | 不能 |
| 支持 SSH 隧道地址 | 不支持 | 不支持 |
| 支持无认证配对码 | 不生成 | 支持生成，客户端尚未支持 |

多数情况下两者选其一即可：能安装服务端插件时优先用 Bridge，令牌可登记、可吊销；不能安装插件，或只需要临时生成一枚令牌的二维码时，用 Pair。

## 隐私

- 页面不向任何服务器发送数据，也不发起业务网络请求；发布版通过 `Content-Security-Policy` 的 `connect-src 'none'` 强制这一点。
- 配对码、访问令牌与密码只存在于页面内存，关闭或刷新即清除。
- 不写入 Cookie、网址或日志。持久化到 `localStorage` 的只有三项界面偏好，见「使用前须知」。
- 二维码在本地生成，不调用第三方接口。
- 请勿在公共电脑或装有不可信扩展的浏览器中使用。二维码与访问令牌等同于登录凭据。

## 常见问题

| 现象 | 原因与处理 |
| --- | --- |
| 用系统相机扫描二维码没有反应 | 系统相机只能读出一段文本；请使用 QwenPaw Node 内的扫描入口 |
| 扫码后提示「该二维码由更新版本的客户端生成，请升级应用」 | 选用了无认证配对码（`v=2`），当前客户端尚未支持；改用完整配对码，或等待客户端升级 |
| 本机安装方式签发后校验返回 401 | 执行用户与运行 QwenPaw 的用户不一致，或 `HOME`、venv 路径不对；不要使用 root 或 sudo，必要时改用登录接口 |
| Docker 方式提示找不到容器或用户 | 确认容器名正确；容器内用户必须与运行 QwenPaw 的用户一致；自定义镜像请填写 venv 内的解释器完整路径 |
| 登录接口提示用户名或密码错误、423 或 429 | 核对账号密码；账号被临时锁定或请求过多时稍后重试 |
| 反向代理环境无法连接 | 若 nginx 或 openresty 启用了 Basic 验证，在「反向代理验证」中同时填写账号与密码；否则保持留空 |
| 生成的配对码提示超过长度上限 | 减少服务器地址，或缩短实例名称、别名 |
| 页面语言或主题不是期望的值 | 使用页头右上角的地球/显示器图标切换；首次访问的语言按浏览器语言自动选择 |

## 本地开发与部署

只用于热更新，不打包、不压缩，`site/` 目录本身就是发布产物。

```bash
npm install
npm run vendor:qr   # 把 uqr 复制到 site/vendor/
npm run dev         # http://127.0.0.1:5173
npm test            # 协议样例与命令生成的单元测试
npm run serve       # 用静态服务器打开 site/，与线上行为一致
```

`npm run dev` 会在开发服务器里移除严格 CSP 以允许热更新；`site/index.html` 文件本身始终保持 `connect-src 'none'`。

`.github/workflows/pages.yml` 在每次推送到 `master` 时先跑测试，再把 `site/` 上传到 GitHub Pages。首次发布需要在仓库 Settings → Pages 中把来源设为 GitHub Actions。

## 相关链接

- [在线工具](https://csdetr.github.io/QwenPaw-Node-Pair/)
- [GitHub 仓库](https://github.com/csdetr/QwenPaw-Node-Pair) / [Gitee 仓库](https://gitee.com/csdetr/QwenPaw-Node-Pair)
- [QwenPaw Node Bridge](bridge.md)：安装插件后可在服务端直接生成并管理配对码。
- [使用手册：第一次连接](guide/connect.md)：扫码登录与访问令牌的使用流程。
- [协议文档第 37 节](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md#37设备配对与访问令牌登录插件-v043配对码扩展-bridge-100bridge-110-起移除隧道)：配对码格式与兼容规则。
