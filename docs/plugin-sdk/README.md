# QP Node 端内插件开发

端内插件是一段静态 HTML/CSS/JS，打包为 zip 后安装到 QP Node。插件在系统 WebView 中运行，通过 `window.QwenPawPlugin` 调用宿主能力。插件体系与 QwenPaw 服务端插件互不相关。

## 包结构

```
my-plugin/
├── plugin.json
├── icon.svg
└── ui/
    ├── index.html
    ├── style.css
    └── app.js
```

`plugin.json` 示例：

```json
{
  "format": 1,
  "id": "io.example.notes",
  "name": "Notes",
  "version": "1.0.0",
  "minAppVersion": "1.1.0",
  "description": "把聊天附件发送到自建笔记服务。",
  "author": "Example",
  "icon": "icon.svg",
  "pages": [
    {
      "id": "main",
      "title": "Notes",
      "entry": "ui/index.html",
      "icon": "icon.svg",
      "placements": ["console", "home", "tab"]
    }
  ],
  "handlers": {
    "codeLanguages": ["markdown", "md"],
    "mimeTypes": ["text/markdown", "text/plain"]
  },
  "permissions": ["storage", "network", "qwenpawApi"],
  "storageScope": "global"
}
```

### 字段

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `format` | 是 | 固定为 `1` |
| `id` | 是 | 反向域名格式，只允许小写字母、数字、`.`、`_`、`-`，例如 `io.example.notes` |
| `name` | 是 | 显示名称 |
| `version` | 是 | 三段数字，例如 `1.0.0` |
| `minAppVersion` | 否 | 最低 App 版本；低于该版本的安装会被拒绝 |
| `pages` | 是 | 至少一页；每页的 `entry` 必须是包内 `.html` 相对路径 |
| `handlers.codeLanguages` | 否 | 可接收的代码块语言；常见别名会自动归一（`puml` → `plantuml`） |
| `handlers.mimeTypes` | 否 | 可接收的附件 MIME，支持 `text/*` 与全局通配 |
| `permissions` | 否 | `storage`、`network`、`clipboard`、`qwenpawApi` |
| `storageScope` | 否 | `global` 或 `agent`，默认 `global` |
| `i18n` | 否 | 预留的页面标题翻译表 |

`placements` 可取 `console`、`home`、`tab`。同一个页面可以声明多个位置；底栏最多出现一个插件页面。

## 宿主 API

页面加载完成后可使用 `window.QwenPawPlugin`：

```js
const ctx = QwenPawPlugin.getContext();
// { pluginId, pageId, dark, chatFontScale, locale, appVersion }

const payload = QwenPawPlugin.getPayload();
if (payload?.type === "code") {
  render(payload.text, payload.language);
}
```

| 方法 | 权限 | 说明 |
| --- | --- | --- |
| `getContext()` | 无 | 读取插件 id、页面 id、主题、字号与语言 |
| `getPayload()` | 无 | 一次性读取聊天发送过来的代码块或附件；读取后清空 |
| `storageGet/Set/Remove` | `storage` | 每插件独立的 JSON 键值存储，单插件上限 1 MB |
| `request(method, url, headers, body)` | `network`（外网） | 由宿主代理请求；同源请求自动附带登录凭据，token 不进入 JS |
| `bridgeList()` | `qwenpawApi` | 列出 Bridge 上该插件的数据 |
| `bridgeGet(pluginId, scope)` | `qwenpawApi` | 下载自己的插件数据，返回 `{ etag, data }`，`data` 为 base64 |
| `bridgePut(pluginId, scope, base64, ifMatch)` | `qwenpawApi` | 上传自己的插件数据，支持 ETag 冲突检测 |
| `bridgeDelete(pluginId, scope)` | `qwenpawApi` | 删除自己的插件数据 |
| `copyText(text)` | `clipboard` | 写入剪贴板 |
| `openPage(pluginId, pageId)` | 无 | 打开同插件的另一页面 |
| `close()` | 无 | 关闭当前插件页 |
| `setTitle(title)` | 无 | 修改顶栏标题 |
| `toast(message)` | 无 | 显示短提示 |

`bridge*` 只允许访问当前插件自己的数据；传入其他插件 id 会被拒绝。`scope` 取 `global` 或 `agent`。

### 聊天载荷

代码块：

```json
{ "type": "code", "text": "graph TD...", "language": "plantuml", "messageId": "..." }
```

附件：

```json
{
  "type": "attachment",
  "url": "https://...",
  "mime": "text/markdown",
  "fileName": "notes.md",
  "sizeBytes": 1234,
  "text": "文本类附件会附带正文"
}
```

## 主题与安全

宿主在页面根元素写入：

```css
:root[data-qwen-theme="dark"] { ... }
:root { --qwen-font-scale: 1; --qwen-bg: #ffffff; --qwen-text: #1b1b1f; }
```

每个插件使用独立 origin（`p-<hash>.qwenpaw.local`），不同插件的 `localStorage` 不互通。WebView 禁止 `file:` / `content:` 访问与混合内容；页面不能跳转外部地址，外链会交给系统浏览器。

## 本地开发

1. 用任意静态服务器启动插件目录，例如 `python3 -m http.server 5173`。
2. 在插件管理页打开开发者模式，填写 `http://10.0.2.2:5173`（模拟器访问宿主机）或局域网地址。
3. 页面顶部会显示 `DEV` 标记；发布前必须移除。

## 打包与发布

```bash
node plugins/scripts/package-plugin.mjs plugins/source/plantuml
```

脚本会生成 zip、SHA-256 与可直接放入 `index.json` 的条目。索引格式：

```json
{
  "format": 1,
  "name": "QwenPaw Node 插件目录",
  "plugins": [
    {
      "id": "io.qwenpaw.plantuml",
      "name": "PlantUML",
      "version": "1.0.0",
      "minAppVersion": "1.1.0",
      "url": "packages/plantuml-1.0.0.zip",
      "sha256": "...",
      "size": 3689
    }
  ]
}
```

相对 `url` 与 `icon` 会按索引地址解析。用户可以在插件市场添加多个索引来源，各来源独立展示。

## 参考

- 最小模板：[template/plugin.json](template/plugin.json)
- 类型声明：[qwenpaw-plugin.d.ts](qwenpaw-plugin.d.ts)
- Manifest schema：[plugin.schema.json](plugin.schema.json)
- 完整示例：[examples/plantuml](examples/plantuml/plugin.json)
