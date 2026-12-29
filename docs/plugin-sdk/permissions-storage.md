# 权限与存储

## 权限

权限在安装时展示，插件无法在运行时自行申请。

| 权限 | 允许的能力 |
| --- | --- |
| `storage` | `storageGet`、`storageSet`、`storageRemove` |
| `network` | 访问非当前服务器 origin 的地址 |
| `clipboard` | `copyText` 与读取剪贴板 |
| `qwenpawApi` | `bridge.*` 数据读写 |

未声明的权限调用对应 API 时返回 `null`、`false`、空字符串或抛出错误。同源请求不需要 `network`，由宿主自动注入登录凭据。

## 本地存储

- 每个插件独立命名空间，单插件上限 **1 MB**。
- 键值以 JSON 保存；值必须可序列化。
- `storageScope` 仅保留字段语义，当前本地存储按插件全局隔离。
- 卸载插件会删除本地存储。

## 安全边界

- 每个插件使用独立 origin（`p-<hash16>.qwenpaw.local`），不同插件的 `localStorage` 不互通。
- WebView 禁止 `file:` / `content:` 访问；默认禁止混合内容，私网、回环或受信任连接地址例外，详见 [Bridge 流式端点](/plugin-sdk/bridge-streaming)。
- 页面不能跳转外部地址；外链交给系统浏览器。
- 服务端 token 不会进入 JavaScript。

## Bridge 数据限制

Bridge 侧限制（与本地存储无关）：

- 单次上传最大 **16 MB**。
- 全局作用域配额 **64 MB**，最多 **200** 个插件条目。
- 写入已有数据必须带 `If-Match`，否则返回 412。
