# 快速开始

## 目录结构

```
my-plugin/
├── plugin.json
├── icon.svg
└── ui/
    ├── index.html
    ├── style.css
    └── app.js
```

`plugin.json` 最小示例：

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

## 开发模式

1. 在插件管理页开启开发者模式。
2. 输入开发服务器地址，例如 `http://10.0.2.2:5173`（模拟器访问宿主机）或局域网地址。
3. 页面顶部显示 `DEV` 标记；发布前关闭开发者模式。
4. 修改静态文件后刷新插件页面即可，无需重新安装。

## 安装

- 管理页「从本地安装」选择 zip。
- 管理页「从 URL 安装」填写 zip 地址。
- 市场安装会校验索引提供的 SHA-256。

安装时会校验 `plugin.json`、入口文件存在性、版本号与包大小；校验失败不会再写入插件目录。
