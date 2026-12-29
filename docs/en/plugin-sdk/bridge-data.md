# Bridge Data

QwenPaw Node Bridge 1.1.0 and later provides the `plugin_data` capability, which lets on-device plugins save arbitrary byte data to the machine running QwenPaw. It can serve as remote backup for a plugin (for example, VNC connection details), content storage (for example, Mermaid rendering source), or a cloud drive; plugins call it through `QwenPawPlugin.bridge` instead of composing HTTP requests themselves.

Data is isolated by plugin id; each plugin can read and write only its own entries. The "Data storage" section on the Bridge settings page filters by type and plugin and supports viewing and deletion. QwenPaw Node's plugin details do not provide a separate backup and restore entry point.

## Endpoints

The Bridge plugin route prefix is `/api/plugins/qwenpaw-node-bridge`.

| Method | Path | Description |
| --- | --- | --- |
| GET | `/plugin-data` | List currently visible plugin data |
| GET | `/plugin-data/{plugin_id}?scope=agent` | Download data; returns `application/octet-stream` and `ETag` |
| PUT | `/plugin-data/{plugin_id}?scope=agent` | Upload data; supports `If-Match` |
| DELETE | `/plugin-data/{plugin_id}?scope=agent` | Delete data |

`scope` is `agent` or `global`, defaulting to `agent`. The `agent` scope must include the `X-Agent-Id` request header, and that agent must exist; `global` is shared by all agents.

## Responses

List:

```json
{
  "version": 1,
  "items": [
    { "plugin_id": "io.example.notes", "scope": "agent", "size": 1234, "etag": "…", "updated_at": "…" }
  ]
}
```

The download response includes an `ETag` header; the body is raw bytes. A successful upload returns the new metadata; a successful delete returns an empty object.

## ETag and conflicts

When PUTting to existing data, the `ETag` obtained from the previous GET must be included:

```
If-Match: "<etag>"
```

A mismatch or absence returns `412 plugin_data_etag_mismatch`. The plugin should GET again and then merge and write.

## Quota and errors

| Error code | HTTP | Meaning |
| --- | --- | --- |
| `plugin_data_not_found` | 404 | Data does not exist |
| `plugin_data_too_large` | 413 | Exceeds 16 MB in a single request |
| `quota_exceeded` | 413 | Scope quota or entry count is full (64 MB / 200 entries) |
| `invalid_scope` | 400 | scope is not agent/global |
| `agent_id_required` | 400 | The agent scope is missing X-Agent-Id |
| `plugin_data_etag_mismatch` | 412 | ETag mismatch |

Plugins can read and write only their own `plugin_id`; the host rejects other ids.
