# QwenPaw Node 插件

QwenPaw Node 插件是运行在客户端内部的静态网页，与 QwenPaw 服务端插件互不相关。插件可以添加页面、接收聊天中的代码块或附件、通过 Bridge 保存自己的数据，并申请加入首页快捷入口或底栏。

入口：控制台首页 → QwenPaw Node 插件。开发者文档见 [插件开发](/plugin-sdk/)。

## 安装与管理

- **市场**：按来源分组浏览插件索引，安装、更新或卸载。官方来源显示为「QwenPaw Node」；用户可以添加多个索引来源，不同来源分别展示，不合并列表。
- **从 zip 安装**：选择本地插件包，安装前会校验 manifest、入口文件、版本与 SHA-256（索引安装时）。
- **本地开发**：在管理页开启开发者模式，填写开发服务器地址；页面顶部会显示 `DEV` 标记，发布前必须关闭。
- **更新**：同一插件按版本号比较，较低版本会被拒绝；同版本需要确认。
- **卸载**：删除插件文件与插件数据。

## 页面与入口

插件在 `plugin.json` 的 `pages[].placements` 声明入口位置：

| 位置 | 出现处 |
| --- | --- |
| `console` | 控制台 → QwenPaw Node 插件页面的「插件页面」列表 |
| `home` | 首页快捷入口候选 |
| `tab` | 底栏候选；一个插件最多一个页面声明 `tab` |

插件页面在独立 WebView 中运行，每个插件使用独立 origin，`localStorage` 互不互通。页面不能访问 `file:` 或 `content:`，混合内容被禁用，外链交给系统浏览器。页面右上角的「更多」菜单可刷新、调整整页缩放（50%–200%，默认 100%）与进入全屏；开发服务器地址为 http(s) 时还提供复制链接与使用外部浏览器打开。全屏会隐藏系统状态栏、导航栏与应用顶栏底栏，右侧悬浮球可拖动并在靠近屏幕边缘时半隐，点击可再次打开更多菜单。

## 聊天内容接收

插件可以声明能处理的代码块语言与附件 MIME：

```json
"handlers": {
  "codeLanguages": ["mermaid", "plantuml"],
  "mimeTypes": ["text/markdown", "text/plain"]
}
```

聊天消息的代码块或附件菜单会出现对应插件入口。插件通过 `QwenPawPlugin.getPayload()` 读取一次性载荷；读取后清空，避免重复处理。

## 权限

| 权限 | 能力 |
| --- | --- |
| `storage` | 每插件 1 MB 的本地 JSON 键值存储 |
| `network` | 访问非当前服务器的外网地址 |
| `clipboard` | 读写剪贴板 |
| `qwenpawApi` | 通过 Bridge 读写本插件自己的数据 |

同源请求由宿主代理并自动附带登录凭据，服务端 token 不会进入 JavaScript。

## 主题与外观

宿主在页面根元素写入 `data-qwen-theme` 与 `--qwen-font-scale` 等变量。插件应使用这些变量适配深色模式与字体缩放；不要假设固定屏幕尺寸。

## Bridge 数据

声明 `qwenpawApi` 后，插件可通过 `QwenPawPlugin.bridge` 在 QwenPaw Bridge 上保存导入/导出数据。数据按插件 id 与 `global` / `agent` 作用域隔离，支持 ETag 冲突检测。安装配套的 Bridge 插件并使用 1.1.0 及以上协议后可用。

## 限制

- 插件包 zip 不超过 20 MB，解压后总大小不超过 50 MB，条目不超过 2000 个，单文件不超过 16 MB。
- `plugin.json` 不超过 256 KB，最多 16 个页面，每类 handler 最多 16 项。
- 插件页面不提供原生文件下载、浏览器扩展或任意系统 API。
- 插件与 QwenPaw 服务端插件、PawApp 的安装和权限互不通用。
