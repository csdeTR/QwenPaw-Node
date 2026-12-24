# 插件清单

`plugin.json` 使用 UTF-8 编码，最大 256 KB，根必须是 JSON 对象。未知字段会被忽略。

## 字段

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `format` | 是 | 固定为 `1` |
| `id` | 是 | 反向域名格式：`^[a-z][a-z0-9]*(\.[a-z0-9][a-z0-9_-]*)+$`，例如 `io.example.notes` |
| `name` | 是 | 显示名称，不能为空 |
| `version` | 是 | 三段数字，例如 `1.0.0` |
| `minAppVersion` | 否 | 最低 App 版本，每段数字，例如 `1.1` 或 `1.1.0` |
| `description` | 否 | 简介 |
| `author` | 否 | 作者 |
| `icon` | 否 | 包内图标相对路径 |
| `pages` | 是 | 1–16 个页面 |
| `handlers` | 否 | `codeLanguages` 与 `mimeTypes`，每类最多 16 项 |
| `permissions` | 否 | `storage`、`network`、`clipboard`、`qwenpawApi` |
| `storageScope` | 否 | `global` 或 `agent`，默认 `global` |
| `i18n` | 否 | 预留的页面标题翻译表 |

## 页面

```json
{
  "id": "main",
  "title": "Notes",
  "entry": "ui/index.html",
  "icon": "icon.svg",
  "placements": ["console", "home", "tab"]
}
```

- `id`：`^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$`，同一插件内唯一。
- `entry`：包内相对 `.html` 路径；不能以 `/` 或 `\` 开头，不能包含 `\`、`:`、`%` 或 `..` 路径段。
- `placements`：至少一项，取 `console`、`home`、`tab`。
- 一个插件最多一个页面声明 `tab`。

## 校验错误码

| 错误码 | 含义 |
| --- | --- |
| `manifest_too_large` | 超过 256 KB |
| `manifest_invalid_json` | 不是合法 JSON 对象 |
| `manifest_bad_format` | `format` 不是 `1` |
| `manifest_bad_id` | 插件 id 不合法 |
| `manifest_bad_name` | 名称为空 |
| `manifest_bad_version` | 版本不是三段数字 |
| `manifest_bad_min_app_version` | 最低版本格式错误 |
| `manifest_bad_pages` | 页面数量或结构错误 |
| `manifest_bad_page_id` | 页面 id 不合法或重复 |
| `manifest_bad_entry` | 入口不是包内相对 HTML |
| `manifest_bad_placement` | 位置未知或缺少 |
| `manifest_bad_handlers` | handler 数量超限 |
| `manifest_unknown_permission` | 权限未知 |
| `manifest_bad_storage_scope` | 存储作用域不是 global/agent |
