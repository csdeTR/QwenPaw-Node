# Debugging

## Developer mode

After enabling developer mode on the plugin management page, you can enter a development server address. A `DEV` badge appears at the top of the page, which is convenient for editing and refreshing repeatedly. Developer mode must be turned off and a release zip installed before publishing.

## Logs

- Use `QwenPawPlugin.log(level, message)` inside the page; logs go into the client logs so they can be found in device logs.
- WebView console errors do not pop up automatically; catch exceptions on critical paths and call `log("error", …)`.
- `request` returns `{ status, body, contentType }` normally for HTTP 4xx/5xx; only transport errors such as DNS, connection, and timeout throw.

## Common installation errors

| Error code | Handling |
| --- | --- |
| `manifest_invalid` | `plugin.json` is missing from the zip, or the manifest file cannot be located |
| `manifest_invalid_json` | `plugin.json` is not valid JSON, or field types are incorrect |
| `manifest_bad_entry` | The entry must be a relative `.html` path inside the package and must not contain `..`, `:`, or `%` |
| `missing_entry` | The HTML file declared in the manifest is missing from the zip |
| `min_app_version` | The current client version is lower than `minAppVersion` |
| `downgrade_not_allowed` | Cannot install a package lower than the installed version |
| `sha256_mismatch` | The SHA-256 in the index does not match the zip |
| `zip_too_large` | The zip exceeds 20 MB |

## Blank page troubleshooting

1. Confirm that the entry HTML path matches exactly, including case.
2. Check whether a nonexistent `QwenPawPlugin` method is being used; calls without a declared permission fail.
3. Check that resource references are relative paths and exist inside the zip.
4. Use developer mode to open the same page in an external browser to rule out HTML/JS syntax issues.
