# クイックスタート

## ディレクトリ構造

```
my-plugin/
├── plugin.json
├── icon.svg
└── ui/
    ├── index.html
    ├── style.css
    └── app.js
```

`plugin.json` の最小例：

```json
{
  "format": 1,
  "id": "io.example.hello",
  "name": "Hello",
  "version": "1.0.0",
  "minAppVersion": "1.1.0",
  "pages": [
    {
      "id": "main",
      "title": "Hello",
      "entry": "ui/index.html",
      "placements": ["console"]
    }
  ]
}
```

`ui/index.html`：

```html
<!doctype html>
<html>
  <head>
    <meta charset="utf-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1" />
    <style>
      body { font-family: system-ui; background: var(--qwen-bg); color: var(--qwen-text); }
    </style>
  </head>
  <body>
    <h1>Hello</h1>
    <p id="ctx"></p>
    <script>
      const ctx = QwenPawPlugin.getContext()
      document.getElementById('ctx').textContent = `${ctx.pluginId} / ${ctx.pageId}`
    </script>
  </body>
</html>
```

## 開発モード

1. プラグイン管理ページで開発者モードを有効にする。
2. 開発サーバーアドレスを入力する。例：`http://10.0.2.2:5173`（エミュレータからホストマシンにアクセス）または LAN アドレス。
3. ページ上部に `DEV` マークが表示される。公開前に開発者モードを無効にする。
4. 静的ファイルを変更してプラグインページをリロードすればよく、再インストールは不要。

## インストール

- 管理ページの「ローカルからインストール」で zip を選択する。
- 管理ページの「URL からインストール」で zip アドレスを入力する。
- マーケットからのインストールはインデックスが提供する SHA-256 を検証する。

インストール時には `plugin.json`、エントリファイルの存在、バージョン番号、パッケージサイズを検証します。検証に失敗した場合はプラグインディレクトリに書き込まれません。
