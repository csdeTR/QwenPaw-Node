# QwenPaw Node アプリ内プラグイン開発

アプリ内プラグインは静的な HTML/CSS/JS の一式で、zip にパッケージして QwenPaw Node にインストールします。プラグインはシステム WebView で動作し、`window.QwenPawPlugin` を通じてホスト機能を呼び出します。この体系は QwenPaw サーバープラグインとは互いに無関係です。

## できること

- コンソールの「QwenPaw Node プラグイン」、ホームのショートカット、またはタブバーにページを追加する。
- チャット内のコードブロックと添付ファイルを受け取る。例：Mermaid、PlantUML、Markdown プレビュー。
- ホストプロキシ経由でネットワークにアクセスする。ログイン認証情報は JavaScript に渡らない。
- 1 MB のローカルキーバリューストレージを使用する。
- QwenPaw Node Bridge 1.1.0 以上をインストールした後、Bridge 経由でプラグインデータを保存する。

## ドキュメントナビゲーション

| ページ | 内容 |
| --- | --- |
| [クイックスタート](/ja/plugin-sdk/quickstart) | テンプレート、開発モード、インストールとデバッグ |
| [プラグインマニフェスト](/ja/plugin-sdk/manifest) | `plugin.json` の全フィールドと検証規則 |
| [JavaScript API](/ja/plugin-sdk/js-api) | `QwenPawPlugin` のメソッド、パラメータ、戻り値の形状 |
| [権限とストレージ](/ja/plugin-sdk/permissions-storage) | 4 種類の権限、ローカルストレージの制限 |
| [Bridge データ](/ja/plugin-sdk/bridge-data) | `plugin_data` エンドポイント、ETag、スコープ |
| [Bridge ストリーミングエンドポイント](/ja/plugin-sdk/bridge-streaming) | OpenAPI、TCP リレー、VNC の例 |
| [マーケットインデックス](/ja/plugin-sdk/market-index) | `index.json` の形式と相対アドレス |
| [パッケージングと公開](/ja/plugin-sdk/packaging) | パッケージスクリプト、サイズ制限、SHA-256 |
| [デバッグ](/ja/plugin-sdk/debugging) | 開発者モード、ログ、よくあるエラーコード |
| [よくある質問](/ja/plugin-sdk/faq) | 白画面、権限、アップグレード、互換性 |

## 参考

- 最小テンプレート：[template/plugin.json](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/template/plugin.json)
- 型宣言：[qwenpaw-plugin.d.ts](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/qwenpaw-plugin.d.ts)
- Manifest schema：[plugin.schema.json](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/plugin.schema.json)
- 完全なサンプル：[examples/plantuml](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/examples/plantuml/plugin.json)
