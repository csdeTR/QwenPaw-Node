# JavaScript API

页面加载后可使用 `window.QwenPawPlugin`。所有异步方法返回 Promise；网络与 Bridge 调用失败时抛出错误。

## 上下文与载荷

```js
const ctx = QwenPawPlugin.getContext()
// { pluginId, pageId, dark, chatFontScale, locale, appVersion }
```

```js
const payload = QwenPawPlugin.getPayload()
```

`getPayload()` 只返回一次；读取后宿主清空载荷。

- 代码块：`{ type: "code", text, language, messageId? }`
- 附件：`{ type: "attachment", url, mime, fileName, sizeBytes, text? }`

## 存储

| 方法 | 权限 | 说明 |
| --- | --- | --- |
| `storageGet(key)` | `storage` | 返回原始 JSON 字符串；不存在返回 `null`，读取对象需自行 `JSON.parse` |
| `storageSet(key, value)` | `storage` | 值必须可 JSON 序列化，成功返回 `true` |
| `storageRemove(key)` | `storage` | 删除键，成功返回 `true` |

每插件上限 1 MB；超出后 `storageSet` 返回 `false`。

## 网络

```js
const res = await QwenPawPlugin.request("GET", "/api/agents")
// { status, body, contentType }
```

- `body` 是 Base64 编码的响应正文，最大 8 MB。
- `method` 支持 GET、POST、PUT、PATCH、DELETE。
- 同源请求自动附带 `X-Agent-Id` 与登录凭据；跨域需要 `network` 权限。
- 不允许 `file:`、`content:`、`javascript:` 协议。
- 自定义 header 中不能覆盖 `Authorization` 与 `Host`。

## Bridge 数据

```js
const list = await QwenPawPlugin.bridge.list()
const { etag, data } = await QwenPawPlugin.bridge.get("io.example.notes", "global")
await QwenPawPlugin.bridge.put("io.example.notes", "global", base64, etag)
await QwenPawPlugin.bridge.delete("io.example.notes", "global")
```

只允许访问当前插件自己的数据；需要 `qwenpawApi` 权限。详见 [Bridge 数据](/plugin-sdk/bridge-data)。

```js
const { url, expiresIn } = await QwenPawPlugin.bridge.relaySession("vnc")
const socket = new WebSocket(url)
socket.binaryType = "arraybuffer"
```

`relaySession` 向 Bridge 换取一次性 ticket，并返回可直接连接的 WebSocket 地址（已带 `?ticket=`，不要再自行拼接查询参数）；需要 `qwenpawApi` 权限，且 Bridge 必须已配置同名的 TCP 中继服务。详见 [Bridge 流式端点](/plugin-sdk/bridge-streaming)。

## 其它

| 方法 | 权限 | 说明 |
| --- | --- | --- |
| `copyText(text)` | `clipboard` | 写入剪贴板，返回 `true`/`false` |
| `openPage(pluginId, pageId)` | 无 | 打开指定插件的页面；可传当前插件或已安装的其他插件 id |
| `close()` | 无 | 关闭当前插件页 |
| `setTitle(title)` | 无 | 修改顶栏标题 |
| `toast(message)` | 无 | 显示短提示 |
| `log(level, message)` | 无 | 日志级别：`debug`、`info`、`warn`、`error` |

## 主题

宿主在根元素写入：

```css
:root[data-qwen-theme="dark"] { ... }
:root { --qwen-font-scale: 1; --qwen-bg: #ffffff; --qwen-text: #1b1b1f; }
```

页面应使用这些变量，不要假设固定颜色或字号。
