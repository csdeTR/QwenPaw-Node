# Bridge ストリーミングエンドポイント

QwenPaw Node Bridge 1.1.0 以降は 2 種類の WebSocket ストリーミングエンドポイントを提供し、OpenAPI ドキュメントを公開します。アプリ内プラグインは `QwenPawPlugin.bridge.relaySession` 経由で TCP リレーを使用し、認証の詳細を自分で処理する必要はありません。その他のクライアントは OpenAPI ドキュメントを直接読んで接続できます。

## OpenAPI ドキュメント

```
GET /api/plugins/qwenpaw-node-bridge/openapi.json
```

本プラグインのすべての HTTP エンドポイントと 2 つの WebSocket エンドポイントの拡張説明を返します。ログイントークンまたは信頼済みアドレスからのアクセスが必要で、他の機密エンドポイントと同様です。FastAPI は WebSocket ルートを標準スキーマに書き込まないため、`/ssh` と `/relay/{service}` は `x-websocket` フィールドで記述されます：

```json
"/api/plugins/qwenpaw-node-bridge/relay/{service}": {
  "x-websocket": {
    "summary": "通用 TCP 中继（二进制帧）",
    "protocol": "websocket",
    "frames": "binary"
  }
}
```

ストリーミングダウンロードエンドポイントもドキュメントにコンテンツタイプが記載されています：`/events` は `text/event-stream`、`/agent-data/{id}` は `application/zip`、`/plugin-data/{id}` は `application/octet-stream`。

## TCP リレー

Bridge 設定ページの「TCP リレー」ブロックでサービス一覧を管理します：サービス名、ターゲットホスト、ポート、表示名。サービスは本機で設定されたターゲットにのみ接続し、プラグインは任意のホストを指定できません。

### 単一エントリの CRUD

設定ページが使う一括 `GET/PUT /relay/settings` のほか、`/relay/services` はエントリ単位の読み書きを提供します。フィールドと検証規則は OpenAPI ドキュメントにも記載されています：

```bash
BASE=http://127.0.0.1:8088/api/plugins/qwenpaw-node-bridge

# 追加。201 と {version:1, service:{...}} を返す
curl -s -X POST "$BASE/relay/services" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"vnc","host":"127.0.0.1","port":5900,"label":"VNC"}'

# 読み取り、全体置換、削除
curl -s "$BASE/relay/services/vnc" -H "Authorization: Bearer $TOKEN"
curl -s -X PUT "$BASE/relay/services/vnc" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"desktop","host":"10.0.0.5","port":5901,"label":"Desktop"}'
curl -s -X DELETE "$BASE/relay/services/desktop" -H "Authorization: Bearer $TOKEN"
```

`PUT` で `name` を省略した場合はパスのサービス名を継承します。サービス名の重複は 400 `duplicate_relay_service`、存在しない場合は 404 `relay_service_not_found`、最大 16 件です。

### ticket を取得して接続する

```js
const session = await QwenPawPlugin.bridge.relaySession("vnc")
const socket = new WebSocket(session.url)
socket.binaryType = "arraybuffer"
socket.onmessage = (event) => renderFrame(event.data)
socket.send(new Uint8Array([...]))
```

`relaySession` はホストプロセス内で `POST /relay/{service}/ticket` を呼び、次を返します：

```json
{
  "service": "vnc",
  "url": "ws://10.0.0.2:8088/api/plugins/qwenpaw-node-bridge/relay/vnc?ticket=…",
  "expiresIn": 60
}
```

ticket はワンタイムで 60 秒有効、発行時の送信元アドレスにバインドされます。切断後は再度呼び出せばよいです。

### クローズコード

| クローズコード | 意味 |
| --- | --- |
| 1008 | 未認証、ticket 無効、またはサービス未設定 |
| 1011 | ターゲットに到達不能 |
| 1013 | 同時接続が満杯（上限 8） |

### プロトコル

フレーム内は生の TCP バイトで、追加のカプセル化はありません。VNC を例にすると、サーバーはまず `RFB 003.008\n` を送り、その後 RFB プロトコルで交換します。プラグイン側は noVNC の `RFB` クラスでこの WebSocket をそのまま引き継げます：

```js
import RFB from "@novnc/novnc/core/rfb.js"

const session = await QwenPawPlugin.bridge.relaySession("vnc")
const rfb = new RFB(document.getElementById("screen"), session.url)
```

VNC パスワードなどのハンドシェイク内容はすべて WebSocket 内で転送され、QwenPaw Node のログイン認証情報を通りません。

## 制限

- プラグインページは `https://p-<hash16>.qwenpaw.local` で動作し、セキュアコンテキストに属する。サーバーが純粋な HTTP の場合、`ws://` はデフォルトで WebView により混合コンテンツとしてブロックされる。そのアドレスがプライベートネットワーク、ループバック、または信頼済み接続に属する場合に限りクライアントは `ws://` を許可し、それ以外ではリレーに `wss://`（サーバーで HTTPS を有効化）を使う必要がある。
- リレーのターゲットはサーバー管理者が設定し、プラグインはサービス名だけを選択できる。
- 同時接続上限は 8。超過した接続は即座に 1013 でクローズされる。
