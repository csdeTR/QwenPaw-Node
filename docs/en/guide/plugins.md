# QwenPaw Node plugins

QwenPaw Node plugins are static web pages that run inside the client and are unrelated to QwenPaw server plugins. Plugins can add pages, receive code blocks or attachments from chats, save their own data through Bridge, and apply to join Home quick entries or the bottom bar.

Entry: Console home → QwenPaw Node plugins. For developer documentation see [Plugin development](/en/plugin-sdk/).

## Installation and management

- **Market**: browse plugin indexes grouped by source, and install, update or uninstall. The official source is shown as "QwenPaw Node"; users can add multiple index sources, which are displayed separately and not merged into one list.
- **Install from zip**: choose a local plugin package; before installation the manifest, entry file, version and SHA-256 (for index installs) are validated.
- **Local development**: enable developer mode on the management page and enter the development server address; a `DEV` badge appears at the top of the page and must be turned off before release.
- **Update**: the same plugin is compared by version number, and a lower version is rejected; the same version asks for overwrite confirmation only when the package SHA-256 differs from the installed version, and identical content is reinstalled directly.
- **Uninstall**: deletes plugin files and plugin data.

## Pages and entries

Plugins declare entry placements in `pages[].placements` in `plugin.json`:

| Placement | Where it appears |
| --- | --- |
| `console` | The "Plugin pages" list on the Console → QwenPaw Node plugins page |
| `home` | Home quick entry candidates |
| `tab` | Bottom bar candidates; a plugin can have at most one page declaring `tab` |

Plugin pages run in a separate WebView, and each plugin uses its own origin, so `localStorage` is not shared. Pages cannot access `file:` or `content:`; external links are handed to the system browser. Mixed content is disabled by default and allowed only when the current connection is a trusted connection (private, loopback and CGNAT addresses, and the `.local`, `.lan`, `.internal` and `.home` suffixes are trusted automatically; public addresses must be explicitly confirmed in the security notice), used for `ws://` relay. The "More" menu in the top right of the page can refresh, adjust whole-page zoom (50%–200%, default 100%) and enter full screen; when the development server address is http(s), it also offers copying the link and opening in an external browser. Full screen hides the system status bar, navigation bar and the app's top and bottom bars; the floating ball on the right can be dragged and becomes semi-hidden near the screen edge, and tapping it opens the more menu again.

"Open" on each row of the plugin list goes directly to the default page; for multi-page plugins, the first tap asks you to choose a page, and the default page can be set in the detail dialog; after it is set, long-pressing "Open" still lets you choose another page.

## Receiving chat content

Plugins can declare the code block languages and attachment MIME types they handle:

```json
"handlers": {
  "codeLanguages": ["mermaid", "plantuml"],
  "mimeTypes": ["text/markdown", "text/plain"]
}
```

The corresponding plugin entry then appears in the code block or attachment menu of chat messages. The plugin reads the one-time payload with `QwenPawPlugin.getPayload()`; it is cleared after reading to avoid duplicate processing.

## Permissions

| Permission | Capability |
| --- | --- |
| `storage` | 1 MB of local JSON key-value storage per plugin |
| `network` | Access external addresses other than the current server |
| `clipboard` | Read and write the clipboard |
| `qwenpawApi` | Read and write this plugin's own data through Bridge |

Same-origin requests are proxied by the host with sign-in credentials attached automatically, and the server token never enters JavaScript.

## Theme and appearance

The host writes variables such as `data-qwen-theme` and `--qwen-font-scale` on the page root element. Plugins should use these variables to adapt to dark mode and font scaling; do not assume a fixed screen size.

## Bridge data

After declaring `qwenpawApi`, a plugin can save data through `QwenPawPlugin.bridge` to the machine hosting QwenPaw, for remote backup (such as VNC connection details), content saving (such as Mermaid rendering sources) or cloud storage. Data is isolated by plugin id and by `global` / `agent` scope and supports ETag conflict detection; view and delete it under "Data storage" on the Bridge settings page, filtered by type and plugin. It is available after installing the companion Bridge plugin with the `plugin_data` capability: that capability has been provided since Bridge 1.1.0, the plugin contract's `protocol_version` remains 1, and the client judges by capability name rather than inferring from the Bridge plugin version number.

## Function self-test

The official catalog provides "Plugin function self-test" (`io.qwenpaw.selftest`) to verify the on-device plugin system item by item: page rendering and theme context, local storage, clipboard, host shell interaction, network proxy, Bridge data, WS relay, chat payload and report export. Each item gives a Pass, Fail or Limited result, and items that need manual checking are marked separately; "Export report" copies the full JSON conclusion.

The WS relay item depends on the host's mixed-content policy: `ws://` is allowed only when the current connection is a trusted connection (private, loopback and CGNAT addresses, and the `.local`, `.lan`, `.internal` and `.home` suffixes are trusted automatically; public addresses must be explicitly confirmed in the security notice). The connection-state selector at the top of the page declares the expectation; in untrusted environments the relay item is recorded as limited rather than failed.

## Limits

- The plugin zip must not exceed 20 MB, the extracted total must not exceed 50 MB, the entry count must not exceed 2000, and a single file must not exceed 16 MB.
- `plugin.json` must not exceed 256 KB, with at most 16 pages and at most 16 items per handler type.
- Plugin pages do not provide native file downloads, browser extensions or arbitrary system APIs.
- Plugin installation and permissions are not interchangeable with QwenPaw server plugins or PawApps.
