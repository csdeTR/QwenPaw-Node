# Permissions & Storage

## Permissions

Permissions are displayed at install time; plugins cannot request them at runtime.

| Permission | Allowed capabilities |
| --- | --- |
| `storage` | `storageGet`, `storageSet`, `storageRemove` |
| `network` | Access addresses outside the current server's origin |
| `clipboard` | `copyText` and reading the clipboard |
| `qwenpawApi` | `bridge.*` data reads and writes |

Calling the corresponding API without a declared permission returns `null`, `false`, an empty string, or throws an error. Same-origin requests do not require `network`; the host injects sign-in credentials automatically.

## Local storage

- Each plugin has an independent namespace, with a **1 MB** limit per plugin.
- Keys and values are stored as JSON; values must be serializable.
- `storageScope` retains only field semantics; local storage is currently isolated globally per plugin.
- Uninstalling a plugin deletes its local storage.

## Security boundaries

- Each plugin uses an independent origin (`p-<hash16>.qwenpaw.local`), so `localStorage` is not shared between plugins.
- WebView blocks `file:` / `content:` access; mixed content is blocked by default, with exceptions for private-network, loopback, or trusted connection addresses. See [Bridge streaming endpoints](/en/plugin-sdk/bridge-streaming) for details.
- Pages cannot navigate to external addresses; external links are handed to the system browser.
- Server tokens never enter JavaScript.

## Bridge data limits

Bridge-side limits (unrelated to local storage):

- Maximum single upload size **16 MB**.
- Global scope quota **64 MB**, with at most **200** plugin entries.
- Writing existing data must include `If-Match`, otherwise 412 is returned.
