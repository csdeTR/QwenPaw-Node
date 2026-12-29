# 调试

## 开发者模式

插件管理页开启开发者模式后，可以填写开发服务器地址。页面顶部显示 `DEV` 标记，适合边改边刷新。发布前必须关闭开发者模式并安装正式 zip。

## 日志

- 页面内使用 `QwenPawPlugin.log(level, message)`；日志进入客户端日志，便于在设备日志中检索。
- WebView 控制台错误不会自动弹出，建议在关键路径捕获异常并调用 `log("error", …)`。
- `request` 对 HTTP 4xx/5xx 正常返回 `{ status, body, contentType }`；只有 DNS、连接、超时等传输错误才抛出错误。

## 常见安装错误

| 错误码 | 处理 |
| --- | --- |
| `manifest_invalid` | zip 内缺少 `plugin.json`，或无法定位清单文件 |
| `manifest_invalid_json` | `plugin.json` 不是合法 JSON，或字段类型不正确 |
| `manifest_bad_entry` | 入口必须是包内相对 `.html` 路径，不能含 `..`、`:`、`%` |
| `missing_entry` | zip 内缺少 manifest 声明的 HTML 文件 |
| `min_app_version` | 当前客户端版本低于 `minAppVersion` |
| `downgrade_not_allowed` | 不能安装低于已安装版本的包 |
| `sha256_mismatch` | 索引中的 SHA-256 与 zip 不一致 |
| `zip_too_large` | zip 超过 20 MB |

## 白屏排查

1. 确认入口 HTML 路径与大小写完全一致。
2. 检查是否使用了不存在的 `QwenPawPlugin` 方法；未声明权限的调用会失败。
3. 检查资源引用是否为相对路径且在 zip 内。
4. 用开发者模式在外部浏览器打开同一页面，排除 HTML/JS 语法问题。
