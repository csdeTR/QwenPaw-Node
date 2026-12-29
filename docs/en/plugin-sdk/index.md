# QwenPaw Node On-Device Plugin Development

An on-device plugin is a piece of static HTML/CSS/JS packaged as a zip and installed into QwenPaw Node. Plugins run in the system WebView and call host capabilities through `window.QwenPawPlugin`. This system is unrelated to QwenPaw server plugins.

## What plugins can do

- Add pages under "QwenPaw Node plugins" in the Console, to Home shortcuts, or to the tab bar.
- Receive code blocks and attachments from chats, for example Mermaid, PlantUML, and Markdown previews.
- Access the network through a host proxy; sign-in credentials never enter JavaScript.
- Use 1 MB of local key-value storage.
- Save plugin data through the Bridge after installing QwenPaw Node Bridge 1.1.0 or later.

## Documentation map

| Page | Content |
| --- | --- |
| [Quick start](/en/plugin-sdk/quickstart) | Template, developer mode, installation, and debugging |
| [Plugin manifest](/en/plugin-sdk/manifest) | All `plugin.json` fields and validation rules |
| [JavaScript API](/en/plugin-sdk/js-api) | `QwenPawPlugin` methods, parameters, and return shapes |
| [Permissions and storage](/en/plugin-sdk/permissions-storage) | The four permissions and local storage limits |
| [Bridge data](/en/plugin-sdk/bridge-data) | The `plugin_data` endpoint, ETags, and scopes |
| [Bridge streaming endpoints](/en/plugin-sdk/bridge-streaming) | OpenAPI, TCP relay, and a VNC example |
| [Marketplace index](/en/plugin-sdk/market-index) | `index.json` format and relative addresses |
| [Packaging and publishing](/en/plugin-sdk/packaging) | Packaging script, size limits, and SHA-256 |
| [Debugging](/en/plugin-sdk/debugging) | Developer mode, logs, and common error codes |
| [FAQ](/en/plugin-sdk/faq) | Blank pages, permissions, upgrades, and compatibility |

## References

- Minimal template: [template/plugin.json](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/template/plugin.json)
- Type declarations: [qwenpaw-plugin.d.ts](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/qwenpaw-plugin.d.ts)
- Manifest schema: [plugin.schema.json](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/plugin.schema.json)
- Complete example: [examples/plantuml](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/plugin-sdk/examples/plantuml/plugin.json)
