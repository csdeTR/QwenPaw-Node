# Bridge 数据

QwenPaw Node Bridge 1.1.0 起提供 `plugin_data` 能力，用于让端内插件把任意字节数据保存到 QwenPaw 所在机器。它可以作为插件的远端备份（例如 VNC 连接信息）、内容保存（例如 Mermaid 渲染源码）或云盘；插件通过 `QwenPawPlugin.bridge` 调用，不直接拼接 HTTP。

数据按插件 id 隔离，每个插件只能读写自己的条目；Bridge 设置页的「数据存储」按类型与插件筛选，可查看和删除。QwenPaw Node 的插件详情不提供单独的备份与恢复入口。

## 端点

Bridge 插件路由前缀为 `/api/plugins/qwenpaw-node-bridge`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/plugin-data` | 列出当前可见的插件数据 |
| GET | `/plugin-data/{plugin_id}?scope=agent` | 下载数据，返回 `application/octet-stream` 与 `ETag` |
| PUT | `/plugin-data/{plugin_id}?scope=agent` | 上传数据，支持 `If-Match` |
| DELETE | `/plugin-data/{plugin_id}?scope=agent` | 删除数据 |

`scope` 取 `agent` 或 `global`，默认 `agent`。`agent` 作用域必须带 `X-Agent-Id` 请求头，且该智能体必须存在；`global` 由所有智能体共享。

## 响应

列表：

```json
{
  "version": 1,
  "items": [
    { "plugin_id": "io.example.notes", "scope": "agent", "size": 1234, "etag": "…", "updated_at": "…" }
  ]
}
```

下载响应头带 `ETag`；正文是原始字节。上传成功返回新的元数据；删除成功返回空对象。

## ETag 与冲突

PUT 到已存在的数据时必须携带上一次 GET 得到的 `ETag`：

```
If-Match: "<etag>"
```

不匹配或缺失返回 `412 plugin_data_etag_mismatch`。插件应重新 GET 后再合并写入。

## 配额与错误

| 错误码 | HTTP | 含义 |
| --- | --- | --- |
| `plugin_data_not_found` | 404 | 数据不存在 |
| `plugin_data_too_large` | 413 | 单次超过 16 MB |
| `quota_exceeded` | 413 | 作用域配额或条目数已满（64 MB / 200 条） |
| `invalid_scope` | 400 | scope 不是 agent/global |
| `agent_id_required` | 400 | agent 作用域缺少 X-Agent-Id |
| `plugin_data_etag_mismatch` | 412 | ETag 不匹配 |

插件只能读写自己的 `plugin_id`；宿主会拒绝其他 id。
