# Plugin Manifest

`plugin.json` is UTF-8 encoded, at most 256 KB, and its root must be a JSON object. Unknown fields are ignored.

## Fields

| Field | Required | Description |
| --- | --- | --- |
| `format` | Yes | Fixed to `1` |
| `id` | Yes | Reverse-domain format: `^[a-z][a-z0-9]*(\.[a-z0-9][a-z0-9_-]*)+$`, for example `io.example.notes` |
| `name` | Yes | Display name, must not be empty |
| `version` | Yes | Three numeric segments, for example `1.0.0` |
| `minAppVersion` | No | Minimum app version, numeric segments, for example `1.1` or `1.1.0` |
| `description` | No | Short description |
| `author` | No | Author |
| `icon` | No | Relative path to an icon inside the package |
| `pages` | Yes | 1–16 pages |
| `handlers` | No | `codeLanguages` and `mimeTypes`, up to 16 items each |
| `permissions` | No | `storage`, `network`, `clipboard`, `qwenpawApi` |
| `storageScope` | No | `global` or `agent`, defaults to `global` |
| `i18n` | No | Reserved page title translation table |

## Pages

```json
{
  "id": "main",
  "title": "Notes",
  "entry": "ui/index.html",
  "icon": "icon.svg",
  "placements": ["console", "home", "tab"]
}
```

- `id`: `^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$`, unique within the plugin.
- `entry`: relative `.html` path inside the package; must not start with `/` or `\`, and must not contain `\`, `:`, `%`, or `..` path segments.
- `placements`: at least one item, drawn from `console`, `home`, `tab`.
- A plugin can have at most one page declaring `tab`.

## Validation error codes

| Error code | Meaning |
| --- | --- |
| `manifest_too_large` | Exceeds 256 KB |
| `manifest_invalid_json` | Not a valid JSON object |
| `manifest_bad_format` | `format` is not `1` |
| `manifest_bad_id` | Invalid plugin id |
| `manifest_bad_name` | Empty name |
| `manifest_bad_version` | Version is not three numeric segments |
| `manifest_bad_min_app_version` | Invalid minimum version format |
| `manifest_bad_pages` | Invalid page count or structure |
| `manifest_bad_page_id` | Invalid or duplicate page id |
| `manifest_bad_entry` | Entry is not a relative HTML path inside the package |
| `manifest_bad_placement` | Unknown or missing placement |
| `manifest_bad_handlers` | Handler count exceeds the limit |
| `manifest_unknown_permission` | Unknown permission |
| `manifest_bad_storage_scope` | Storage scope is not global/agent |
