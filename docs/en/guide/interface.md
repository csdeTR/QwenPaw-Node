# Interface structure

## Launching into Home

The app opens Home after launch; see [Home](home.md). The 6 bottom bar entries each have their own page guide; this page explains the bottom bar itself, the bottom bar settings, page switching and back, global search in the Home top bar, and the global dialogs that may appear on any page.

## Bottom bar

The bottom bar is fixed at the bottom of the 6 built-in first-level pages: Home, Agents, Chats, Console, Terminal and Inbox. Plugin pages that declare `tab` can also join the bottom bar and are treated as first-level pages once added. The default bottom bar contains Home, Agents, Chats and Console; Terminal and Inbox are placed under "More entries" by default and can be added under "This device → Bottom bar" when needed.

Apart from these 6 built-in pages and plugin pages already added to the bottom bar, second-level pages entered from any page (chat page, settings subpages, management pages and so on) are full-screen: the bottom bar is hidden and the top bar has a back button.

| Bottom bar entry | Page guide |
| --- | --- |
| Home | [Home](home.md) |
| Agents | [Agents](agents.md) |
| Chats | [Chats](chats.md) |
| Console | [Console](console.md) |
| Terminal | [Terminal](terminal.md) |
| Inbox | [Inbox](inbox.md) |

## Bottom bar settings

The entry is "This device → Bottom bar"; the title is "Bottom bar" and the subtitle "Choose entries and order". The page has two sections:

- **Bottom bar entries**: the entries currently shown in the bottom bar, in bottom bar order. Each row has an icon, a name, move-up and move-down buttons, and a switch. Home is always kept, its switch cannot be turned off, and "Home is always kept" is noted below the row, but it can be moved up or down. The page notes "Keep at least 2 entries"; when only two entries remain, the others can no longer be turned off.
- **More entries**: entries not in the bottom bar, one switch per row; turning one on adds it to the end of "Bottom bar entries".

Plugin pages that declare `tab` also appear in both sections, named after the plugin page title, and are ordered and toggled in the same way. Changes take effect and are saved immediately. If the entry you are currently on is removed from the bottom bar, the interface returns to Home.

## Page switching and back

- When tapping the bottom bar to switch first-level pages, each page remembers its own state (scroll position and so on) and restores it when switched back; switching between bottom-bar pages does not keep a per-page back stack.
- Entering a second-level page from a first-level page or from another second-level page stacks it on the same back stack. Top-bar back and system back both return one level, to the page you came from.
- Pressing system back on a first-level page: first returns to the previously visited bottom-bar page, repeatedly, remembering at most 8; when there is no earlier bottom-bar page, it returns to Home; pressing back again on Home exits the app.
- Tapping "Inbox" in the bottom bar refreshes the unread count and the list before opening the Inbox.
- When the channel configuration page has unsaved changes, top-bar back and system back both first show a "Not saved" dialog with Save, Discard and Cancel; after a successful save it automatically returns to the channel detail.

## Global search

The search button to the left of the avatar in the Home top bar opens global search. It does not search chat content, only matching titles and subtitles, so it does not request the server and works offline; full-text message search is on the chat page's search entry, and the two are unrelated.

- **Empty query**: lists all quick actions (New chat, Full-text message search, Terminal, Inbox, Workspace files, Voice) and the five most recent chats.
- **Keyword**: case-insensitive substring matching against titles and subtitles; results are grouped into "Features" (from the same source as the Console list), "Local settings" (subpages reachable from the settings home), "Quick actions" and "Recent chats". Recent chats show up to five; when there are more, "Browse all chats" appears at the end.
- **Chats**: archived chats do not appear in the results; tapping opens the corresponding chat, and going back returns to the search page.

## Global dialogs

The following dialogs are unrelated to a specific page and may appear on any page:

- **Install companion plugin**: shown when the current instance does not have QwenPaw Node Bridge installed, explaining "QwenPaw Node Bridge provides full-text search, event streams, SSH and data storage. It is not installed on the current server." It is always shown on the first connection; afterwards each cold start has a 30% chance of showing it again. "Go install" jumps to "Console → Global settings → Extensions → Plugins" with the plugin install address prefilled; "Not now" closes it for this time; after canceling once, the next time it appears it also offers "Don't show again", and it will no longer appear for this instance afterwards.
- **New version vX.Y.Z found**: shown when the daily automatic check finds a new version, explaining "Current version X. Downloading and installing the new version keeps your existing instances and preferences." with the release notes. "Download" opens the download page in the browser; "Later" only closes it for this time; "Skip this version" silences only the current version and still prompts for the next; "Turn off update checks" jumps to "This device → About" and turns the switch off only after a second confirmation.
- **New companion plugin version vX.Y.Z**: explains "Current version X. The update takes effect after it is installed into the server plugin directory; existing configuration is kept.", with "Update", "Skip this version" or "Later". Whether it is shown depends on the switch returned by the plugin.
- **Cannot generate pairing code**: shown before QR sign-in when no pairing code can be obtained, explaining that a pairing code can be generated by QwenPaw Node Pair or QwenPaw Node Bridge, with separate explanations for a missing plugin and an outdated plugin version; offers "Update plugin" (jumps to the install address under "Extensions → Plugins") and "Got it", and the text also suggests using QwenPaw Node Pair to generate a pairing code.
- **Cannot recognize pairing code**: shown when the scanned QR code is not a pairing code. If it is the QwenPaw console's "Add to phone" QR code, it explains that QwenPaw Node is an unofficial client and cannot handle it, and "Documentation" opens the QR pairing instructions in the built-in web page; other QR codes only report that they are not pairing codes. You can continue scanning after closing it.
- **Public address security notice**: shown when adding an instance or starting the app detects that the address is reachable from the public internet and the server has not enabled web login authentication or does not use HTTPS; see [First connection](connect.md).
