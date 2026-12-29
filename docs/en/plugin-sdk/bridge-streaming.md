# Bridge Streaming Endpoints

QwenPaw Node Bridge 1.1.0 and later provides two types of WebSocket streaming endpoints and publishes OpenAPI documentation. On-device plugins use the TCP relay through `QwenPawPlugin.bridge.relaySession` without handling authentication details themselves; other clients can integrate directly by reading the OpenAPI documentation.

## OpenAPI documentation

```
GET /api/plugins/qwenpaw-node-bridge/openapi.json
```

It returns descriptions of all HTTP endpoints of this plugin, plus extended descriptions of the two WebSocket endpoints. A sign-in token or a trusted source address is required, consistent with other sensitive endpoints. FastAPI does not include WebSocket routes in the standard schema, so `/ssh` and `/relay/{service}` are described with an `x-websocket` field:

```json
"/api/plugins/qwenpaw-node-bridge/relay/{service}": {
  "x-websocket": {
    "summary": "通用 TCP 中继（二进制帧）",
    "protocol": "websocket",
    "frames": "binary"
  }
}
```

The streaming download endpoints are also marked with their content types in the documentation: `/events` is `text/event-stream`, `/agent-data/{id}` is `application/zip`, and `/plugin-data/{id}` is `application/octet-stream`.

## TCP relay

The "TCP relay" block on the Bridge settings page maintains the service list: service name, target host, port, and display name. Services connect only to targets configured on the machine running the Bridge; plugins cannot specify arbitrary hosts.

### Per-entry CRUD

In addition to the whole-table `GET/PUT /relay/settings` used by the settings page, `/relay/services` provides per-entry reads and writes. The fields and validation rules are also documented in the OpenAPI documentation:

```bash
BASE=http://127.0.0.1:8088/api/plugins/qwenpaw-node-bridge

# Create; returns 201 and {version:1, service:{...}}
curl -s -X POST "$BASE/relay/services" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"vnc","host":"127.0.0.1","port":5900,"label":"VNC"}'

# Read, replace the whole entry, delete
curl -s "$BASE/relay/services/vnc" -H "Authorization: Bearer $TOKEN"
curl -s -X PUT "$BASE/relay/services/vnc" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"desktop","host":"10.0.0.5","port":5901,"label":"Desktop"}'
curl -s -X DELETE "$BASE/relay/services/desktop" -H "Authorization: Bearer $TOKEN"
```

When `PUT` omits `name`, the service name in the path is used. A duplicate service name returns 400 `duplicate_relay_service`, a missing one returns 404 `relay_service_not_found`, and at most 16 services are allowed.

### Obtain a ticket and connect

```js
const session = await QwenPawPlugin.bridge.relaySession("vnc")
const socket = new WebSocket(session.url)
socket.binaryType = "arraybuffer"
socket.onmessage = (event) => renderFrame(event.data)
socket.send(new Uint8Array([...]))
```

`relaySession` calls `POST /relay/{service}/ticket` in the host process and returns:

```json
{
  "service": "vnc",
  "url": "ws://10.0.0.2:8088/api/plugins/qwenpaw-node-bridge/relay/vnc?ticket=…",
  "expiresIn": 60
}
```

The ticket is one-time, valid for 60 seconds, and bound to the source address at issue time; after disconnecting, simply call it again.

### Close codes

| Close code | Meaning |
| --- | --- |
| 1008 | Unauthorized, invalid ticket, or service not configured |
| 1011 | Target unreachable |
| 1013 | Concurrency limit reached (8) |

### Protocol

Frames contain raw TCP bytes with no additional framing. Taking VNC as an example, the server first sends `RFB 003.008\n` and then exchanges data according to the RFB protocol; the plugin side can hand this WebSocket directly to noVNC's `RFB` class:

```js
import RFB from "@novnc/novnc/core/rfb.js"

const session = await QwenPawPlugin.bridge.relaySession("vnc")
const rfb = new RFB(document.getElementById("screen"), session.url)
```

VNC passwords and other handshake content travel inside the WebSocket and do not pass through QwenPaw Node's sign-in credentials.

## Limitations

- Plugin pages run at `https://p-<hash16>.qwenpaw.local`, which is a secure context. When the server is plain HTTP, `ws://` is blocked by the WebView as mixed content by default; the client allows `ws://` only when the address is on a private network, loopback, or has been added as a trusted connection. Otherwise the relay must use `wss://` (with HTTPS enabled on the server).
- Relay targets are configured by the server administrator; plugins can only choose a service name.
- The concurrency limit is 8; excess connections are closed immediately with 1013.
