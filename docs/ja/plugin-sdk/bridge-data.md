# Bridge データ

QwenPaw Node Bridge 1.1.0 以降は `plugin_data` 機能を提供し、アプリ内プラグインが任意のバイトデータを QwenPaw のあるマシンに保存できるようにします。プラグインのリモートバックアップ（例：VNC 接続情報）、コンテンツ保存（例：Mermaid レンダリングのソース）、クラウドストレージとして使えます。プラグインは `QwenPawPlugin.bridge` 経由で呼び出し、HTTP を直接組み立てません。

データはプラグイン id で分離され、各プラグインは自分のエントリのみ読み書きできます。Bridge 設定ページの「データストレージ」は種類とプラグインでフィルターでき、表示と削除が可能です。QwenPaw Node のプラグイン詳細には個別のバックアップ・復元入口はありません。

## エンドポイント

Bridge プラグインのルートプレフィックスは `/api/plugins/qwenpaw-node-bridge`。

| メソッド | パス | 説明 |
| --- | --- | --- |
| GET | `/plugin-data` | 現在表示可能なプラグインデータを一覧表示 |
| GET | `/plugin-data/{plugin_id}?scope=agent` | データをダウンロード。`application/octet-stream` と `ETag` を返す |
| PUT | `/plugin-data/{plugin_id}?scope=agent` | データをアップロード。`If-Match` をサポート |
| DELETE | `/plugin-data/{plugin_id}?scope=agent` | データを削除 |

`scope` は `agent` または `global` で、デフォルトは `agent`。`agent` スコープには `X-Agent-Id` リクエストヘッダーが必要で、そのエージェントが存在しなければなりません。`global` はすべてのエージェントで共有されます。

## レスポンス

一覧：

```json
{
  "version": 1,
  "items": [
    { "plugin_id": "io.example.notes", "scope": "agent", "size": 1234, "etag": "…", "updated_at": "…" }
  ]
}
```

ダウンロードのレスポンスヘッダーには `ETag` が付き、本文は生のバイト列です。アップロード成功時は新しいメタデータを返し、削除成功時は空オブジェクトを返します。

## ETag と競合

既存データへの PUT 時には、前回の GET で取得した `ETag` を必ず付与します：

```
If-Match: "<etag>"
```

不一致または欠落時は `412 plugin_data_etag_mismatch` を返します。プラグインは再 GET してからマージして書き込むべきです。

## クォータとエラー

| エラーコード | HTTP | 意味 |
| --- | --- | --- |
| `plugin_data_not_found` | 404 | データが存在しない |
| `plugin_data_too_large` | 413 | 1 回で 16 MB を超過 |
| `quota_exceeded` | 413 | スコープのクォータまたはエントリ数が満杯（64 MB / 200 件） |
| `invalid_scope` | 400 | scope が agent/global でない |
| `agent_id_required` | 400 | agent スコープに X-Agent-Id がない |
| `plugin_data_etag_mismatch` | 412 | ETag が不一致 |

プラグインは自分の `plugin_id` のみ読み書きできます。ホストは他の id を拒否します。
