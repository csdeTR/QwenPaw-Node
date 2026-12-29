# JavaScript API

After the page loads, `window.QwenPawPlugin` is available. All asynchronous methods return a Promise; network and Bridge call failures throw errors.

## Context and payload

```js
const ctx = QwenPawPlugin.getContext()
// { pluginId, pageId, dark, chatFontScale, locale, appVersion }
```

```js
const payload = QwenPawPlugin.getPayload()
```

`getPayload()` returns only once; the host clears the payload after it is read.

- Code block: `{ type: "code", text, language, messageId? }`
- Attachment: `{ type: "attachment", url, mime, fileName, sizeBytes, text? }`

## Storage

| Method | Permission | Description |
| --- | --- | --- |
| `storageGet(key)` | `storage` | Returns the raw JSON string; `null` if absent. Call `JSON.parse` yourself to read objects |
| `storageSet(key, value)` | `storage` | The value must be JSON-serializable; returns `true` on success |
| `storageRemove(key)` | `storage` | Deletes the key; returns `true` on success |

The limit is 1 MB per plugin; once exceeded, `storageSet` returns `false`.

## Network

```js
const res = await QwenPawPlugin.request("GET", "/api/agents")
// { status, body, contentType }
```

- `body` is the Base64-encoded response body, up to 8 MB.
- `method` supports GET, POST, PUT, PATCH, and DELETE.
- Same-origin requests automatically include `X-Agent-Id` and sign-in credentials; cross-origin requests require the `network` permission.
- The `file:`, `content:`, and `javascript:` protocols are not allowed.
- Custom headers cannot override `Authorization` or `Host`.

## Bridge data

```js
const list = await QwenPawPlugin.bridge.list()
const { etag, data } = await QwenPawPlugin.bridge.get("io.example.notes", "global")
await QwenPawPlugin.bridge.put("io.example.notes", "global", base64, etag)
await QwenPawPlugin.bridge.delete("io.example.notes", "global")
```

Only the current plugin's own data can be accessed; the `qwenpawApi` permission is required. See [Bridge data](/en/plugin-sdk/bridge-data) for details.

```js
const { url, expiresIn } = await QwenPawPlugin.bridge.relaySession("vnc")
const socket = new WebSocket(url)
socket.binaryType = "arraybuffer"
```

`relaySession` exchanges a one-time ticket with the Bridge and returns a directly connectable WebSocket URL (already carrying `?ticket=`; do not append query parameters yourself). It requires the `qwenpawApi` permission, and the Bridge must have a TCP relay service with the same name configured. See [Bridge streaming endpoints](/en/plugin-sdk/bridge-streaming) for details.

## Other

| Method | Permission | Description |
| --- | --- | --- |
| `copyText(text)` | `clipboard` | Writes to the clipboard; returns `true`/`false` |
| `openPage(pluginId, pageId)` | None | Opens the page of the specified plugin; may pass the current plugin or the id of another installed plugin |
| `close()` | None | Closes the current plugin page |
| `setTitle(title)` | None | Changes the top bar title |
| `toast(message)` | None | Shows a short message |
| `log(level, message)` | None | Log levels: `debug`, `info`, `warn`, `error` |

## Theme

The host writes the following on the root element:

```css
:root[data-qwen-theme="dark"] { ... }
:root { --qwen-font-scale: 1; --qwen-bg: #ffffff; --qwen-text: #1b1b1f; }
```

Pages should use these variables and must not assume fixed colors or font sizes.
