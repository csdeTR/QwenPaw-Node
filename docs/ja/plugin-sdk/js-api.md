# JavaScript API

ページ読み込み後、`window.QwenPawPlugin` が使用できます。すべての非同期メソッドは Promise を返します。ネットワークと Bridge 呼び出しが失敗した場合はエラーを投げます。

## コンテキストとペイロード

```js
const ctx = QwenPawPlugin.getContext()
// { pluginId, pageId, dark, chatFontScale, locale, appVersion }
```

```js
const payload = QwenPawPlugin.getPayload()
```

`getPayload()` は 1 回だけ返します。読み取り後、ホストはペイロードをクリアします。

- コードブロック：`{ type: "code", text, language, messageId? }`
- 添付ファイル：`{ type: "attachment", url, mime, fileName, sizeBytes, text? }`

## ストレージ

| メソッド | 権限 | 説明 |
| --- | --- | --- |
| `storageGet(key)` | `storage` | 生の JSON 文字列を返す。存在しない場合は `null` を返し、オブジェクトを読むには自分で `JSON.parse` する |
| `storageSet(key, value)` | `storage` | 値は JSON シリアライズ可能である必要がある。成功時は `true` を返す |
| `storageRemove(key)` | `storage` | キーを削除する。成功時は `true` を返す |

1 プラグインあたり上限 1 MB。超過すると `storageSet` は `false` を返します。

## ネットワーク

```js
const res = await QwenPawPlugin.request("GET", "/api/agents")
// { status, body, contentType }
```

- `body` は Base64 エンコードされたレスポンス本文で、最大 8 MB。
- `method` は GET、POST、PUT、PATCH、DELETE をサポート。
- 同一オリジンのリクエストには `X-Agent-Id` とログイン認証情報が自動付与される。クロスオリジンには `network` 権限が必要。
- `file:`、`content:`、`javascript:` プロトコルは許可されない。
- カスタムヘッダーで `Authorization` と `Host` を上書きできない。

## Bridge データ

```js
const list = await QwenPawPlugin.bridge.list()
const { etag, data } = await QwenPawPlugin.bridge.get("io.example.notes", "global")
await QwenPawPlugin.bridge.put("io.example.notes", "global", base64, etag)
await QwenPawPlugin.bridge.delete("io.example.notes", "global")
```

現在のプラグイン自身のデータへのアクセスのみ許可されます。`qwenpawApi` 権限が必要です。詳細は [Bridge データ](/ja/plugin-sdk/bridge-data) を参照してください。

```js
const { url, expiresIn } = await QwenPawPlugin.bridge.relaySession("vnc")
const socket = new WebSocket(url)
socket.binaryType = "arraybuffer"
```

`relaySession` は Bridge とワンタイム ticket を交換し、直接接続できる WebSocket アドレスを返します（`?ticket=` 付きなので、クエリパラメータを自分で追加しないでください）。`qwenpawApi` 権限が必要で、Bridge に同名の TCP リレーサービスが設定されている必要があります。詳細は [Bridge ストリーミングエンドポイント](/ja/plugin-sdk/bridge-streaming) を参照してください。

## その他

| メソッド | 権限 | 説明 |
| --- | --- | --- |
| `copyText(text)` | `clipboard` | クリップボードに書き込み、`true`/`false` を返す |
| `openPage(pluginId, pageId)` | なし | 指定したプラグインのページを開く。現在のプラグインまたはインストール済みの他のプラグイン id を渡せる |
| `close()` | なし | 現在のプラグインページを閉じる |
| `setTitle(title)` | なし | トップバーのタイトルを変更する |
| `toast(message)` | なし | 短い通知を表示する |
| `log(level, message)` | なし | ログレベル：`debug`、`info`、`warn`、`error` |

## テーマ

ホストはルート要素に書き込みます：

```css
:root[data-qwen-theme="dark"] { ... }
:root { --qwen-font-scale: 1; --qwen-bg: #ffffff; --qwen-text: #1b1b1f; }
```

ページはこれらの変数を使用し、固定の色や文字サイズを仮定しないでください。
