# QwenPaw Node 端内插件开发

端内插件是一段静态 HTML/CSS/JS，打包为 zip 后安装到 QwenPaw Node。插件在系统 WebView 中运行，通过 `window.QwenPawPlugin` 调用宿主能力。该体系与 QwenPaw 服务端插件互不相关。

## 能做什么

- 在控制台「QwenPaw Node 插件」、首页快捷入口或底栏增加页面。
- 接收聊天中的代码块与附件，例如 Mermaid、PlantUML、Markdown 预览。
- 通过宿主代理访问网络，登录凭据不会进入 JavaScript。
- 使用 1 MB 的本地键值存储。
- 在安装 QwenPaw Node Bridge 1.1.0 及以上版本后，通过 Bridge 保存插件数据。

## 文档导航

| 页面 | 内容 |
| --- | --- |
| [快速开始](/plugin-sdk/quickstart) | 模板、开发模式、安装与调试 |
| [插件清单](/plugin-sdk/manifest) | `plugin.json` 全部字段与校验规则 |
| [JavaScript API](/plugin-sdk/js-api) | `QwenPawPlugin` 方法、参数与返回形状 |
| [权限与存储](/plugin-sdk/permissions-storage) | 四项权限、本地存储限制 |
| [Bridge 数据](/plugin-sdk/bridge-data) | `plugin_data` 端点、ETag 与作用域 |
| [Bridge 流式端点](/plugin-sdk/bridge-streaming) | OpenAPI、TCP 中继与 VNC 示例 |
| [市场索引](/plugin-sdk/market-index) | `index.json` 格式与相对地址 |
| [打包与发布](/plugin-sdk/packaging) | 打包脚本、大小限制与 SHA-256 |
| [调试](/plugin-sdk/debugging) | 开发者模式、日志与常见错误码 |
| [常见问题](/plugin-sdk/faq) | 白屏、权限、升级与兼容性 |

## 参考

- 最小模板：[template/plugin.json](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/template/plugin.json)
- 类型声明：[qwenpaw-plugin.d.ts](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/qwenpaw-plugin.d.ts)
- Manifest schema：[plugin.schema.json](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/plugin.schema.json)
- 完整示例：[examples/plantuml](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/examples/plantuml/plugin.json)
