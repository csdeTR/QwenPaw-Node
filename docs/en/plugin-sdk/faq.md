# FAQ

## Are on-device plugins and QwenPaw server plugins the same thing?

No. On-device plugins are static web pages inside QwenPaw Node and can only use the Web APIs provided by the host; server plugins are loaded by the QwenPaw server. Their installation, permissions, and data are entirely separate.

## Why won't a plugin page open?

First check whether `placements` is declared, whether the entry is an `.html` file, and whether that file exists in the zip. If installation succeeds but the page is blank, see the blank-page troubleshooting in [Debugging](/en/plugin-sdk/debugging).

## Why does `storageSet` return false?

The `storage` permission is not declared, the single-plugin storage has exceeded 1 MB, or the value cannot be JSON-serialized.

## Why does a cross-origin request fail?

Cross-origin requests require the `network` permission. Same-origin requests have sign-in credentials attached automatically by the host and do not need this permission.

## Why does a Bridge call report "missing server data permission"?

You need to declare `qwenpawApi` in `permissions`, and the QwenPaw Node Bridge installed on the server must be version 1.1.0 or later.

## Can a plugin be placed in the tab bar?

Yes, but only one page can declare `tab`. The tab bar is user-configurable; plugins do not appear automatically after installation and must be selected in the tab bar settings.

## Will updating a plugin lose data?

Local storage and Bridge data are both stored by plugin id, and a normal upgrade does not delete them; uninstalling deletes local storage, while Bridge data must be deleted by the plugin itself.

## Are native Android APIs supported?

No. Plugins can only use the capabilities exposed by `window.QwenPawPlugin`.
