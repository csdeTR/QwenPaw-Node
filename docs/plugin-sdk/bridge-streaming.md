# Bridge 流式端点

QwenPaw Node Bridge 1.1.0 起提供两类 WebSocket 流式端点，并公开 OpenAPI 文档。端内插件通过 `QwenPawPlugin.bridge.relaySession` 使用 TCP 中继，不需要自己处理认证细节；其他客户端可以直接读 OpenAPI 文档对接。

## OpenAPI 文档

```
GET /api/plugins/qwenpaw-node-bridge/openapi.json
```

返回本插件全部 HTTP 端点与两个 WebSocket 端点的扩展说明。需要登录令牌或来自受信任地址，与其它敏感端点一致。FastAPI 不会把 WebSocket 路由写进标准 schema，因此 `/ssh` 与 `/relay/{service}` 以 `x-websocket` 字段描述：

```json
"/api/plugins/qwenpaw-node-bridge/relay/{service}": {
  "x-websocket": {
    "summary": "通用 TCP 中继（二进制帧）",
    "protocol": "websocket",
    "frames": "binary"
  }
}
```

流式下载端点同样在文档里标出内容类型：`/events` 为 `text/event-stream`，`/agent-data/{id}` 为 `application/zip`，`/plugin-data/{id}` 为 `application/octet-stream`。

## TCP 中继

Bridge 设置页的「TCP 中继」块维护服务列表：服务名、目标主机、端口与显示名称。服务只连本机配置的目标，插件无法指定任意主机。

### 单条增删改查

除设置页使用的整表 `GET/PUT /relay/settings` 外，`/relay/services` 提供按条读写，字段与校验规则同时出现在 OpenAPI 文档里：

```bash
BASE=http://127.0.0.1:8088/api/plugins/qwenpaw-node-bridge

# 新增，返回 201 与 {version:1, service:{...}}
curl -s -X POST "$BASE/relay/services" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"vnc","host":"127.0.0.1","port":5900,"label":"VNC"}'

# 读取、整条替换、删除
curl -s "$BASE/relay/services/vnc" -H "Authorization: Bearer $TOKEN"
curl -s -X PUT "$BASE/relay/services/vnc" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"desktop","host":"10.0.0.5","port":5901,"label":"Desktop"}'
curl -s -X DELETE "$BASE/relay/services/desktop" -H "Authorization: Bearer $TOKEN"
```

`PUT` 省略 `name` 时沿用路径中的服务名。服务名重复返回 400 `duplicate_relay_service`，不存在返回 404 `relay_service_not_found`，最多 16 条。

### 取 ticket 并连接

```js
const session = await QwenPawPlugin.bridge.relaySession("vnc")
const socket = new WebSocket(session.url)
socket.binaryType = "arraybuffer"
socket.onmessage = (event) => renderFrame(event.data)
socket.send(new Uint8Array([...]))
```

`relaySession` 在宿主进程中调用 `POST /relay/{service}/ticket`，返回：

```json
{
  "service": "vnc",
  "url": "ws://10.0.0.2:8088/api/plugins/qwenpaw-node-bridge/relay/vnc?ticket=…",
  "expiresIn": 60
}
```

ticket 一次性、60 秒内有效，并与签发时的来源地址绑定；断开后重新调用即可。

### 关闭码

| 关闭码 | 含义 |
| --- | --- |
| 1008 | 未授权、ticket 无效或服务未配置 |
| 1011 | 目标不可达 |
| 1013 | 并发已满（上限 8） |

### 协议

帧内是原始 TCP 字节，没有额外封装。以 VNC 为例，服务端先发 `RFB 003.008\n`，之后按 RFB 协议交换；插件端可以直接用 noVNC 的 `RFB` 类接管这个 WebSocket：

```js
import RFB from "@novnc/novnc/core/rfb.js"

const session = await QwenPawPlugin.bridge.relaySession("vnc")
const rfb = new RFB(document.getElementById("screen"), session.url)
```

VNC 密码等握手内容都在 WebSocket 内传输，不经过 QwenPaw Node 的登录凭据。

## 限制

- 插件页面运行在 `https://p-<hash16>.qwenpaw.local`，属于安全上下文。服务端是纯 HTTP 时，`ws://` 默认会被 WebView 按混合内容拦截；仅当该地址属于私网、回环或已加入受信任的连接时，客户端才允许 `ws://`，否则中继必须使用 `wss://`（服务端启用 HTTPS）。
- 中继目标由服务端管理员配置，插件只能选择服务名。
- 并发上限 8，超出连接立即以 1013 关闭。
