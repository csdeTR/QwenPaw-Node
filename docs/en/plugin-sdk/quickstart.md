# Quick Start

## Directory structure

```
my-plugin/
├── plugin.json
├── icon.svg
└── ui/
    ├── index.html
    ├── style.css
    └── app.js
```

Minimal `plugin.json` example:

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

`ui/index.html`:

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

## Developer mode

1. Enable developer mode on the plugin management page.
2. Enter a development server address, for example `http://10.0.2.2:5173` (emulator accessing the host machine) or a LAN address.
3. A `DEV` badge appears at the top of the page; turn off developer mode before publishing.
4. After changing static files, simply refresh the plugin page; no reinstall is needed.

## Installation

- On the management page, choose "Install from file" and select a zip.
- On the management page, choose "Install from URL" and enter the zip URL.
- Marketplace installation validates the SHA-256 provided by the index.

During installation, `plugin.json`, the existence of entry files, the version number, and the package size are validated; if validation fails, nothing is written to the plugin directory.
