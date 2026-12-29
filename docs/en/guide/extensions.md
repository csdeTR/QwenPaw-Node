# Extensions

The "Extensions" page corresponds to `/settings/marketplace` in the QwenPaw web console and manages the apps, plugins and skills provided by the server. It is a separate system from QwenPaw Node's on-device plugins; for on-device plugins see [QwenPaw Node plugins](/en/guide/plugins).

Entry: Console → Global settings → Extensions. The top of the page has three tabs, "Apps / Plugins / Skills", which scroll with the content.

All three tabs support pull-to-refresh: pull down from the top of the content to refetch the current tab's data; content that has already been loaded is not skipped due to an "already loaded" flag.

## Apps

Apps are PawApps with standalone pages that can be opened directly inside the client as a WebView.

- **My apps**: lists installed apps with name search and a category dropdown filter. Tap an entry to view details; before uninstalling, a prompt warns that both the app files and app data will be deleted.
- **Official apps**: official entries with `category=app` and `is_featured=true`, supporting search, install and update.
- **App market**: supports All, Featured and Popular scopes, sorting by downloads, recently updated or favorites, search and paginated loading.

Installation and updates use the plugin installation API to download a zip. If the compatible version noted on the entry differs from the server's major version, a compatibility warning appears first, and installation can continue. The app detail dialog summarizes the ID, version, author, category and install source; when the source resolves to a platform page, "Details" is offered, opening the corresponding page on `platform.agentscope.io/plugins` after browser confirmation.

App and plugin descriptions prefer `description_i18n` or the market `locales` matching the current interface language, falling back to English when there is no matching language. When opening an app, the client prefers the server-returned `iframe_url` and falls back to `/apps/{id}` when absent. The web console frontend reads the sign-in token from `localStorage["qwenpaw_auth_token"]`, so the in-app WebView first loads a lightweight same-origin endpoint that writes the token and current agent, then navigates to the app address; Basic Auth is handled by the WebView's authentication callback. On load failure, HTTP error or an empty page, an error message appears with options to retry or open in the system browser. The "More" menu in the top right of the app page likewise offers refresh, whole-page zoom (50%–200%, step 10%, default 100%, kept after in-page navigation) and full screen; when the current address is http(s), you can also copy the link or open it in an external browser. Full screen hides the system status bar, navigation bar and the app's top and bottom bars; the floating ball on the right can be dragged and becomes semi-hidden near the edge; tapping it opens the same "More" menu, and the back key exits full screen first. For the corresponding notes for on-device plugin pages, see [QwenPaw Node plugins](plugins.md#pages-and-entries).

## Plugins

The Plugins page manages QwenPaw server plugins and has nothing to do with on-device plugins.

- **Installed plugins**: search, card/list toggle, update all and manage. Enablement is shown by the status badge in the top right of the card; tapping the badge opens an enable or disable confirmation; the card body keeps only one "Manage" button, and the list view behaves the same. Tap an entry to view details; the actions area in the detail dialog offers enable/disable, manage, repair and uninstall. A plugin type tag follows the name, colored by type.
- **Official plugins**: reads the official catalog and groups entries by `plugin_id` with multiple versions; the plugin type becomes a dropdown, and you can choose a version to install or update. A type tag follows the name: plugin bundles are purple, other types blue, and unrecorded raw type names are displayed as-is.
- **Plugin market**: filters match the app market (All/Featured/Popular, downloads/recently updated/favorites), the plugin type is a dropdown, and search and pagination are supported; the install address is generated from the entry's owner/name. Cards show a category tag and a QwenPaw compatibility version tag, green for compatible and orange for incompatible.
- The plugin detail dialog summarizes the ID, version, author, type, status and install source; when the source resolves to a platform page, "Details" is offered, opening the corresponding page on `platform.agentscope.io/plugins` after browser confirmation. Installed plugins offer enable/disable, manage, repair and uninstall in the "Actions" area of the dialog body; installed apps show "Open" in the detail dialog. Market and official entries that match an installed item show the corresponding actions as well.
- The top of the page offers "Install from file" and "Install from URL". A same-name conflict during installation can be confirmed for overwrite; a dependency upgrade conflict leads to the dependency upgrade page. Apps and plugins share a single installation task: while any installation is in progress, the install, update and "Update all" entries in both tabs are grayed out, and they stay grayed out while a same-name conflict awaits confirmation.
- Installation progress is shown inside the entry card that started it (a spinner to the left of the button); installs from file or URL have no corresponding entry, so a progress line appears below the "Install from file" / "Install from URL" buttons instead. No progress dialog appears when installation ends; success and failure are both reported by a result toast at the top of the page.

The states of installation, enable/disable and uninstall follow the server response. Disabling only unloads the instance from the current process without deleting files; uninstalling deletes files and configuration. When the official catalog's remote index fails to load, the server still returns local plugins; the page keeps these entries and shows an error message, and you can retry later.

## Skills

The Skills page searches skills from multiple sources and installs selected skills into the current agent or the skill pool.

- Tap the "Sources" card to open a selection dialog; all available sources are selected by default and at least one must remain selected to confirm; unavailable sources are disabled with a reason.
- The category is a dropdown, and the keyword search bar matches the app market's style; results are paginated by source, with more loading available.
- Results are shown as cards; tap to view details and choose "Install to current agent" or "Install to skill pool".
- The installation queue is shown at the top of the page and is not lost when switching tabs; it supports cancel, retry failed tasks and clearing completed tasks.

Installing to the current agent uses `hub/install/start` and polls the status every second; a timeout or failure can be retried. Installing to the skill pool uses `skills/pool/import` and requires the entry's source, version and name.

## Differences from the web console

- The "Community" tab is not included.
- Plugin configuration forms are still completed in the web console; this page provides whole-JSON editing and status management, and the edit page opens as an in-page overlay with a yellow bar at the top explaining the risk of full replacement.
- Apps run in the client WebView and cannot use browser extensions or download files; when full browser capability is needed, use "Open in browser".
