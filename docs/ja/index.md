---
layout: home

hero:
  name: QwenPaw Node
  text: QwenPaw のサードパーティ製 Android クライアント
  tagline: いつでもより美しく効率的な方法でインスタンスにアクセスし、AI アシスタントが「あなたのニーズを理解し、そばに寄り添う」ことを実現します。
  image:
    src: /logo.png
    alt: QwenPaw Node
  actions:
    - theme: brand
      text: はじめに
      link: /ja/guide
    - theme: alt
      text: インストーラーをダウンロード
      link: https://github.com/csdeTR/QwenPaw-Node/releases
    - theme: alt
      text: GitHub
      link: https://github.com/csdeTR/QwenPaw-Node

features:
  - title: チャットとレンダリング
    details: SSE ストリーミング出力、Markdown レンダリング、コードブロックのコピー、LaTeX 数式と上付き・下付き文字。思考プロセス、ツール呼び出し、中間応答は 3 段階で折りたたみ可能。
  - title: 入力
    details: 添付ファイルの複数選択、画像は入力欄にサムネイルを表示してプレビュー可能。`/` スラッシュコマンド、音声入力、モデル切り替え、思考レベル調整、全画面入力に対応。
  - title: チャット通知
    details: 一度開いたチャットが出力中のとき、通知バーに常駐通知を表示。完了時にバナーを表示し、通知をタップするとチャットに戻ります。
  - title: マルチインスタンスと接続診断
    details: 複数のサーバーを保存でき、1 つのインスタンスに複数のアドレスを設定してネットワークに応じて自動切り替え。診断はアドレス項目ごとに実行し、レポートはコピー可能。
  - title: ワークスペースとターミナル
    details: ファイルの閲覧、プレビュー、ダウンロード、アップロード、テキスト編集。デフォルトターミナル、Bridge リレー、SSH 直接接続。Git の変更、ステージング、コミット、履歴。
  - title: SSH トンネル
    details: サーバーアドレスは直接接続か SSH トンネルを選択可能。ホストフィンガープリントは初回に確認、フォアグラウンドサービスで維持し、切断後はバックオフ付きで自動再接続。
  - title: プラグインと拡張機能
    details: アプリ内プラグインはページを追加し、チャットのコードブロックと添付ファイルを受信し、Bridge 経由でデータを保存可能。サーバー側の拡張ページでアプリ、プラグイン、スキルを一括管理。
---

## インターフェースプレビュー

以下のスクリーンショットはよく使う画面を示します。

| 画面 | 画面 | 画面 |
| --- | --- | --- |
| <img src="../images/readme/home.png" width="200" alt="ホーム"><br><sub>ホーム</sub> | <img src="../images/readme/chats.png" width="200" alt="チャット一覧"><br><sub>チャット一覧</sub> | <img src="../images/readme/chat.png" width="200" alt="チャット"><br><sub>チャット</sub> |
| <img src="../images/readme/agents.png" width="200" alt="エージェント"><br><sub>エージェント</sub> | <img src="../images/readme/console.png" width="200" alt="コンソール"><br><sub>コンソール</sub> | <img src="../images/readme/models.png" width="200" alt="モデルとプロバイダー"><br><sub>モデルとプロバイダー</sub> |
| <img src="../images/readme/git.png" width="200" alt="Git"><br><sub>Git</sub> | <img src="../images/readme/terminal.png" width="200" alt="ターミナル"><br><sub>ターミナル</sub> | <img src="../images/readme/usage.png" width="200" alt="使用量統計"><br><sub>使用量統計</sub> |

## チャットデモ

![チャット機能デモ](../media/chat-demo.gif)

チャット機能のデモ（2 倍速、約 25 秒）。左側が Web コンソール、右側が QwenPaw Node。

## 関連リンク

- [ユーザーマニュアル](/ja/guide)：初回接続から各機能までの項目別説明。
- [Gitee リリース](https://gitee.com/csdetr/QwenPaw-Node/releases)：GitHub Releases と同時に配布されるインストーラー。
- [変更履歴](https://github.com/csdeTR/QwenPaw-Node/blob/master/CHANGELOG.md)：各バージョンの具体的な変更点。

本プロジェクトは非公式プロジェクトであり、第三者によって独自に開発されたもので、QwenPaw の開発チームとは関係ありません。QwenPaw の名称とロゴはその所有者に帰属し、ここでは説明目的でのみ使用しています。
