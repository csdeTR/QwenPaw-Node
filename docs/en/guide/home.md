# Home

The app opens on Home after launch, and the "Home" bottom tab returns here. From top to bottom the page contains the greeting area, connection card, pending, recent chats and quick entries; cards can be reordered or hidden under "Home display".

## Top greeting area

- **Date row**: shows year, month, day, hour, minute, second and weekday. The seven items can each be toggled under "Date" in "Home display", and the whole row is hidden when all are off.
- **Greeting**: fixed to "Hello" by default; it can also be changed to time-based under "Home display", with a separate line for morning, noon, afternoon, evening and late night. Size and weight are adjusted there as well.
- **Subtitle**: random copy by default; tapping the gray subtitle or the refresh icon "Another one" on the right switches immediately. A fixed subtitle shows no refresh entry. Random copy can come from a "Custom" list or from "Use Hitokoto URL".
- **Avatar**: the avatar on the right shows the current nickname and avatar; tapping it opens "My profile". When the page scrolls up, the top collapses into a compact bar that keeps the "Home" title, subtitle and avatar.

The search button to the left of the avatar opens global search, which can search feature entries, This device settings, quick actions and recent chats; see "Global search" in [Interface structure](interface.md).

## Connection card

The upper half of the connection card is the server and the lower half the current agent; each half can be hidden separately under "Home display".

The server section shows the instance name, status pill, current address and "Switch":

- **Status pill**: shows "Connected", "Connection failed", "Connecting" or "Not connected". When connected but the most recent probe failed, it shows "Connection failed" and a refresh icon appears to the right of the status; tap to retry immediately, long-press to open the instance's connection diagnostics.
- **Address**: shows the alias when set, with a tag on the right stating whether the current route is "Direct" or "SSH tunnel".
- **Switch**: opens "This device → Server", where you can switch instances, edit addresses or add instances; see [First connection](connect.md).

The agent section shows the avatar, name, description, card background, and two pills for approval mode and current model. When more than one agent is available, "Switch" appears; tapping it opens the "Switch agent" panel with the hint "Console configuration and later chats switch to the selected agent." The "Continue chat" and "New chat" buttons below open the continue dialog and create a new chat directly. When the information is available, the bottom of the card shows `QwenPaw x.y.z` and `Companion plugin x.y.z`.

## Continue chat dialog

When "Continue chat" is tapped and there is no globally most recently active chat, a new chat is created directly; otherwise the "Continue chat" dialog appears with these choices:

- **Globally most recent**: the most recently active chat on the server.
- **Recent in QwenPaw Node**: the last chat opened on this device.
- **Specific chat**: opens the "Choose chat" list to pick from all unarchived chats.

Select one and tap "Open". When there is no candidate at all, it shows "No chat to continue. Start a new one."

## Pending

Shown only when there are tool calls waiting for approval or unread inbox events; the total count "N items" is shown to the right of the title. Two rows may appear in the card:

- **N approvals waiting**: subtitle "Tool calls need confirmation".
- **Inbox**: subtitle "N unread messages".

Tapping either row refreshes and then opens the Inbox. Tool-call approvals are completed in the corresponding chat page; see [Chats](chats.md).

## Recent chats

Lists up to 3 unarchived chats, each showing the name, snippet and time; tapping one opens the chat page. "All" to the right of the title switches to the "Chats" bottom tab. When there are no chats, "No chats yet" is shown.

## Quick entries

"Manage" to the right of the title opens the "Home display" settings. Each group is one card, with up to 4 entries per row. The default group "Common" contains New chat, Terminal, Workspace files and Inbox.

Entries that can be added fall into three categories: the built-in New chat, Terminal, Workspace files, Inbox and This device; the "QwenPaw Node plugins" shortcut and pages provided by installed plugins; and all entries in Console. New chat creates and opens a chat directly; Terminal opens the terminal page; Workspace files opens the console's workspace files page; Inbox refreshes and then opens; This device opens This device settings; a plugin entry opens the corresponding plugin page; a Console entry jumps to the corresponding page. When there are no entries at all, "No quick entries yet. Tap "Manage" to add one." is shown.

## Home display

There are two entries: "Manage" to the right of the Quick entries title, or "This device → Home display". Changes take effect immediately, and random copy refreshes the next time the app opens. The page contains these sections:

- **Preview**: shows the effect of the date, greeting and subtitle with the current settings.
- **Greeting**: switch between "Fixed" and "By time of day". Fixed mode takes one greeting line; time-based mode takes five lines for morning, noon, afternoon, evening and late night. Text size ranges from 24 to 38 and weight from 400 to 800.
- **Subtitle**: switch between "Fixed" and "Random". Fixed mode takes one subtitle line; random mode chooses a source, "Custom" or "Use Hitokoto URL". For the custom source, tap "Custom subtitle lines" to open the subtitle editor; the Hitokoto URL defaults to `https://v1.hitokoto.cn/` and is requested once each time the app opens, falling back to the custom list on failure.
- **Date**: seven switches for year, month, day, hour, minute, second and weekday.
- **Home cards**: the five items Connection, Current agent, Pending, Recent chats and Quick entries can be moved up or down or toggled. Connection and Current agent merge into one card, whose order follows whichever of the two comes first; when one section is hidden, the other still shows.
- **Quick entries**: each group can be renamed, moved up, moved down or deleted, with at least one group kept. Entries within a group can be moved up, moved down or removed; "Add entry" opens the "Choose entry" panel, and entries already added are marked "Added". "New group" at the bottom adds an empty group.
- **Restore default**: restores the greeting, subtitle, date, cards and quick entries to their default values, including the custom subtitle content.

## Subtitle editor

From "Home display → Custom subtitle lines" you enter a full-screen editor with the title "Custom subtitle lines" and the hint "One per line; a random line is chosen each time QwenPaw Node opens." Line numbers appear on the left, long lines wrap automatically, and continuation lines are not numbered again. On save, leading and trailing whitespace is trimmed from each line and empty lines are discarded; if there are unsaved changes, going back asks for confirmation first. The content is stored in a JSON file in the app's private directory, kept separately from the default copy provided by the app; copy that older versions stored in preferences is migrated automatically on first load.

## Reachable subpages

| Entry | Destination |
| --- | --- |
| Greeting area avatar | This device → My profile |
| Connection card server "Switch" | This device → Server |
| Connection card status refresh icon (long-press) | The instance's connection diagnostics |
| Quick entries "Manage" | Home display (including subtitle editing) |
| Quick entry "This device" | This device |
| Quick entry "New chat" or connection card "New chat" | Chat page (new chat) |
| Recent chat entry, continue chat "Open" | Chat page |
| Recent chats "All" | Chats bottom tab |
| Any pending row, quick entry "Inbox" | Inbox |
| Quick entry "Terminal" | Terminal |
| Quick entry "Workspace files" | Console → Agent configuration → Workspace files |
| Console entries in quick entries | The corresponding Console page, see [Console](console.md) |
| Connection card agent "Switch" | Switch agent panel |
