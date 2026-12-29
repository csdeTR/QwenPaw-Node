# Chats

The "Chats" tab in the bottom bar lists all chats of the current instance; tap any entry to open the chat page. New chats, search, grouping, archiving and full-text search all start from this page.

## Chat list

The top bar title is "Chats", with the count "N" on the right. The icon in the top right is "More actions", and a "New chat" button floats in the bottom right, hidden after entering bulk management. The list supports pull-to-refresh to reload the chat list.

### Search and channels

The search box hint reads "Search chat names"; it filters locally by name without contacting the server, and "Clear search" appears on the right after you type. While searching, the list is temporarily ungrouped.

Below the search box is a row of channel options, shown only when the list contains more than one channel; the first item is "All". After selecting a channel, only chats in that channel are listed, and search is scoped to that channel too. Leaving the list page and coming back resets to "All".

### Grouping

The button to the right of the search box shows the current grouping mode; tap it to cycle between "By time", "By source" and "No grouping". Pinned chats are always listed separately at the top in every mode.

- **By time**: Pinned, Today, Last 7 days, Earlier.
- **By source**: Pinned, custom groups, Ungrouped, Scheduled task chats, Sub-agent chats.
- **No grouping**: no headers; all chats in one list.

Only in "By source" mode does "New group" appear to the right of the grouping button; fill in a "Group name" and tap "Create". A newly created group with no chats appears immediately as an empty header.

Group headers stay pinned at the top while scrolling and can be tapped to collapse or expand; the number of chats in the group is shown on the right. The collapsed state is remembered across app restarts; collapsing only hides the group's chats, while the header stays visible.

Long-press a custom group header to open a menu with the hint "Rename, reorder or delete this group. Deleted groups move their chats back to "Ungrouped"." The menu contains "Move up", "Move down", "Rename" and "Delete". Built-in groups have a fixed order; long-pressing shows "Built-in group order is fixed". The delete confirmation reads "After deleting "%1$s", its chats move back to "Ungrouped"; the chats themselves are kept.", with the impact "The group name and membership will need to be created again."

### Chat entries

Each row shows the chat icon, name, pin, time, a snippet of the latest message and a "Running" marker; a chat without a name shows "Untitled chat". Times within today show the time of day; yesterday and the past week use forms such as "Yesterday" and "Mon". With "Compact layout" on, the left icon is hidden.

Long-press a chat to open a menu (long-press does nothing in bulk management):

- **Rename**.
- **Pin** or **Unpin**.
- **Set icon**: opens the "Chat icon" dialog; choose one of 8 presets, or tap "Choose from gallery" to use an image, which is cropped to a square and compressed and takes priority over presets when displayed; "Restore default" returns to the unified icon. Hint: "A custom image is cropped to a square and compressed, and takes priority over presets."
- **Move to group**: shown only when custom groups exist on the server; the first item "Ungrouped" moves it back.
- **Archive**: the confirmation reads "Archived chats can be restored from "Archived". Archive "%1$s"?", with "Don't show again today". A chat that is generating a reply cannot be archived; stop generation first.
- **Delete**: the confirmation reads "Deletion cannot be undone. Delete "%1$s"?", listing three impacts: "All message history of this chat", "Images and file references saved with those messages" and "Offline history cached on this phone for this chat".

### Bulk management

Enter from "More actions" → "Bulk manage"; the item is not shown when the list is empty. After entering, the title becomes "Select chats"; once entries are selected it shows "N selected", with "Select all" or "Deselect all" and "Done" in the top right, and "Archive" and "Delete" at the bottom.

The bulk archive confirmation reads "Will archive the N selected chats; they can be restored from "Archived" afterwards. Running chats are skipped." The bulk delete confirmation reads "Will delete the N selected chats. Deletion cannot be undone." and lists the impact items.

### More actions

The "More actions" menu in the top right contains, in order:

- **Inbox**: the second line shows the count when there are unread events, and "99+" above 99. It refreshes before opening the inbox.
- **N archived**: shown only when archived chats exist; it refreshes the archived list before opening.
- **Usage**: opens the usage page.
- **Bulk manage**: shown when the list contains chats.
- **Full-text search**: opens the full-text search page when the companion plugin is available; otherwise it is grayed out and marked "(requires companion plugin)".
- **Terminal**: opens the terminal page.
- **Settings**: opens the home of This device settings directly.

### Empty states

- No chats: "No chats yet", with the hint "Tap the button below to start a chat".
- No search results: "No matching chats", with the hint "Try a different keyword".
- No chats in a channel: "This channel has no chats", with the hint "Switch to "All" or another channel".

## Archived

Enter from "More actions" → "N archived"; the title is "Archived". Each chat has "Restore" and delete on the right; deletion asks for confirmation. "Select" in the top right enters multiselect, supporting "Select all", "Deselect all" and bulk "Delete N chats"; the confirmation says "Deletion cannot be undone." and lists the impact items. In multiselect, pressing the system back key only exits multiselect and clears the selection; it does not leave the chat list.

When there are no archived chats, "No archived chats yet" is shown with the hint "Long-press a chat in the list to archive it".

## Full-text search

Enter from "More actions" → "Full-text search"; this requires the companion plugin on the server. The title is "Full-text search" and the search hint "Search the content of all chats". Type keywords and press Enter to start; this searches the full message history of all chats, not just chat names.

- The initial hint reads "Type a keyword and press Enter to search."
- With no results: "No messages containing that keyword were found."
- With results: "N matches" at the top. Each result shows the chat name (when unnamed, "Conversation" plus the first 8 characters of the chat ID), the speaker role "Me" or "Assistant", the date and the matching snippet, with keywords highlighted.
- "Load more" at the bottom; once everything is loaded it shows "You have reached the end".

Tapping a result opens the corresponding chat and jumps to that message.

## Chat page

The chat page is the body of a chat and also hosts sending, approvals, model switching and other operations.

### Top bar

The left side is the back button, the center the chat title and status line, and the right side the context pill and "More" button. When the title is empty it shows "New chat"; tap the title to rename it directly.

The status line shows one status by priority:

- While generating a reply: "Generating".
- When the server cannot be reached: "Disconnected. Tap to reconnect."; tapping retries immediately.
- While establishing a connection: "Connecting...".
- When connected, by connection method: direct shows "Connected"; via an address shows "Connected to QwenPaw via 192.168.1.10:8088"; via an alias or SSH tunnel shows "Connected to QwenPaw via "alias"". After a "Server name" has been set for the instance under "This device → Server", the trailing QwenPaw is replaced by that name, for example "Connected to "Home machine" via "EasyTier"".

When the chat has context usage, a pill indicator appears on the right of the top bar; tap it to view context details, see [Usage](usage.md).

The "More" menu in the top right contains:

- **Refresh chat**.
- **[Local settings] Adjust chat font size**: opens the chat text size preview directly; going back returns to the chat.
- **[Local settings] Message display**: opens the message display page directly; going back returns to the chat.
- **Rename chat**.
- **Pin chat** or **Unpin**.
- **Move to group**: shown when custom groups exist; the first item is "Ungrouped".
- **Share Markdown**: hands the whole chat to the system share sheet as `chat-name.md`.
- **Archive chat**: archives directly, shows "Archived "name"" and can be undone. Running chats cannot be archived and show "The chat is running and cannot be archived. Stop it first."
- **Delete chat**: the confirmation reads "Deletion cannot be undone. Delete this chat?" and lists the impact items. After deletion you stay on the chat page and the next chat is opened automatically.

Read-only checkpoint chats keep only "Refresh chat".

### New chat home

A chat with no messages shows a home screen: the agent avatar, the greeting "Hello, how can I help you today?", the introduction "I am an intelligent assistant here to help answer your questions.", and two presets, "Let's start a new journey!" and "Can you tell me what skills you have?". The avatar matches the agent avatar in "My profile".

Tapping a preset first pops up "Send this message?"; tap "Send" to actually send it.

Leaving a new chat with no content pops up the "Delete empty chat" confirmation: "This chat has no content. Delete it?", with "Delete" or "Keep".

### Composer

The composer is a rounded box containing attachments, the input field and the toolbar. The input placeholder is "Type a message". The toolbar, from left to right, contains the "+" button, the current model name, the thinking button, the microphone (when "Show voice button" is on) and the send button.

- **Model name**: shows the model used by the current chat, truncated at the end when too long. Tap it to open the "Switch model" dialog, where you can choose "Follow agent default" or a model configured on the server; when the server has no usable model, it shows "No model is configured on the current server".
- **Thinking button**: fills according to the current thinking effort: the higher the effort, the fuller the fill; with thinking off it shows only a gray outline. Tap it to open the "Thinking effort" dialog, with "Follow default", "Thinking off", "Minimal", "Low", "Medium", "High", "Very high", "Max" or "Budget", depending on the current model. Models with discrete levels snap to a level; models with a numeric budget adjust continuously and show the token limit; the value is committed on release while the dialog stays open for repeated adjustment; "Restore default settings" returns to follow default. The button is hidden when the server does not support adjusting thinking effort.
- **Microphone**: visibility is controlled by "Show voice button"; see [Voice input](voice.md).
- **Send and stop**: while generating a reply, the button shows stop when the composer is empty; when the composer has content it shows send with the hint "Sending while running will amend this turn". Tapping submits it as an amendment to this turn; it appears in the message list first and is labeled in sequence "Submitting amendment", "Amendment received, waiting to apply", "Amendment applied", "Amendment rejected", "Amendment status unknown" or "Amendment could not be applied: reason". When the server does not support in-turn amendments, it shows "In-turn amendments are not supported for this reply yet. Wait or stop first."; after stopping generation it shows "Task stopped".

When the agent calls `view_image` to read an image, a thumbnail appears below the tool card; tapping the thumbnail opens the same full-size preview as message images, with zoom and pan. The image is shown even when the tool card is collapsed, so you can confirm which image the model saw without expanding it.

Attachments are arranged above the input: images show thumbnails, and tapping previews the full image and offers removal; non-images show file-name cards. On send, multiple attachments merge into one user message: images show a thumbnail grid, other files show cards; tapping an image attachment opens the full-size preview, and tapping a non-image attachment opens the preview page, which supports text, Markdown, CSV, PDF and download. Attachment cards, the preview page top bar and the saved file name use the original file name and do not show the random prefix of the server storage name; the exception is the file information card on the preview page, which shows the full server storage file name including the random prefix.

The top bar of the non-image attachment preview has back on the left and download on the right, with the original file name and known file size in the middle. The body is a scrollable area; at the top is the file information card with the full server storage file name (including the random prefix), type and size; when preview is supported, the content follows the card and scrolls with it. Entering the preview page and returning to the chat use a 240 ms full-screen horizontal transition, and the chat keeps its state and scroll position. When preview is unsupported or a PDF cannot be decoded, the area below the card shows "Preview is not supported yet. You can still view metadata and download the file." directly, with no separate dialog and no extra close or download button.

When scrolling up through history, "Jump to latest" floats in the bottom right; it is hidden when you are at the bottom. At the top, "Loading earlier messages" or "Swipe up to view earlier messages" is shown.

### "+" menu

Tapping "+" shows five items: "Add attachment", "Magic commands", "Approval mode", "Fullscreen input" and "Files".

- **Add attachment**: opens the system file picker; images and documents share one entry and multiple files can be selected at once. Selected files upload one by one; a failure of one does not interrupt the rest.
- **Magic commands**: opens the command list, see below.
- **Approval mode**: the second line shows the current level; tap to open the "Approval mode" dialog. The item is hidden when the server does not provide approval levels.
- **Fullscreen input**: expands the editor to the whole page, good for writing long messages.
- **Files**: the second line shows the working directory name of the current chat; opens the current chat's Files page, see below.

The approval mode dialog offers five levels, scoped to all chats of the agent:

| Level | Description |
| --- | --- |
| Strict | Approve before every tool call and external file access |
| Smart | Low risk runs automatically; medium and high risk need approval |
| Decision model | Risk is assessed by a decision model beyond local rules; configure a decision model in model settings first; not selectable when unconfigured, with the hint "Configure a decision model in model settings first" |
| Auto | Only rule-matched actions need approval (default) |
| Off | Disable tool and file approvals |

### Magic commands and slash commands

The "Magic commands" window lists all chat-facing slash commands by category, each with a one-line description, and the hint at the top reads "Tap to insert into the composer; long-press to view usage".

- Tap a command: the command plus a trailing space is inserted into the composer and the window closes. Existing composer content is replaced, and the command must be at the start of the whole message.
- Long-press a command: "Effect" and "Example" are overlaid.
- If the list cannot be read: "Could not read the command list. You can type slash commands directly in the composer."
- Debug and internal commands are not shown; if you know the name, you can still run it by typing it directly in the composer.

Typing `/` at the start of the composer pops up command completion above it, grouped by category with a one-line description; typing further narrows the range; tapping an entry inserts it into the composer with a space. Completion appears only when the command is typed from the first character.

### Approval bar

When a tool call is waiting for approval, an approval bar appears on the chat page with the title "Approval needed: tool name", showing the authorization scope returned by the server ("Allow once", "Session rule", "Strict" or "App-wide"), a risk summary and a parameter summary. Tap "Allow" or "Deny" to submit the decision. While a tool call is waiting for approval, the corresponding entry also appears under "Pending" on Home.

### Messages

Each message contains an avatar, nickname, time and bubble. Your own messages sit on the right and agent replies on the left; times show year, month, day, hour, minute and second. Below each message is the action row: "Copy" copies plain text, "Copy as Markdown" keeps the formatting markers, and "Select text" enters selection mode; completed agent messages with a turn identifier get an extra "Branch" to the right of "Select text". Whether the action row shows text or icons is set under "This device → Message display". The message being generated shows no time or action row until it finishes.

Long-pressing a bubble pops up the same three options: "Copy", "Copy as Markdown" and "Select text".

- **Select text**: first asks "Show the Markdown/LaTeX source?", with the explanation "What you see is the typeset result; formulas and tables have been reflowed. Viewing the source lets you select and copy the markup completely." Choose "Show" to open the "Markdown source" page, where the entire message source is laid out as-is and can be drag-selected or copied with "Copy full text"; choose "Don't show" to enter selection mode on the typeset result, with the hint "Selection mode is active. The "Done selecting" button is below this message."; tap "Done selecting" to exit; choose "Cancel" to leave everything unchanged.
- **Branch**: the confirmation title is "Create branch chat", with the text "A new chat will be created from the history before this reply; the original chat stays unchanged." Tap "Create" to check whether the turn can be branched; on success it shows "Branch chat created from this turn" and switches to the new chat; when it cannot be branched, it gives a reason such as "This turn cannot be branched yet."

For message collapsing, thinking process and tool display, Markdown and formula rendering, see [Message display](messages.md).

### Diagrams and plugins

Mermaid code blocks render inline as diagrams after the reply finishes; the source is still shown during generation. Tap a diagram to view it full screen; the full-screen page can switch between "Diagram" and "Source", and the source can be selected and copied; when rendering fails, the source is kept with the hint "Diagram rendering failed; the source has been kept." An offscreen WebView is created only when a diagram first appears. After turning off "Use WebView for chat content" under "This device → Appearance", diagrams in chats show their source with the note "WebView rendering is off; diagrams are shown as source." Plugin pages are unaffected.

After an installed QwenPaw Node plugin declares the code block languages or attachment types it can handle, a "Send to plugin" button appears in the top right of the corresponding code block, and an "Open with plugin" icon appears in the top bar of the attachment preview page. Tap and choose the target plugin; the app opens it on the plugin page and passes in the content; the plugin clears it after reading once, so it is not processed twice. For how plugins declare and read this content, see [QwenPaw Node plugins](plugins.md) and [Plugin development](/en/plugin-sdk/js-api).

### Fullscreen input

The title is "Fullscreen input", the editor fills the page, the input placeholder is "Type a message", the close button is in the top right, and "Send" is at the bottom right. When the composer has attachments, "N files attached" is shown.

### Files page in a chat

Enter from "+" → "Files". The title is "Files" and the subtitle "From conversation", showing the contents of the current chat's working directory. Unlike the console Files page, the top bar has no Git, Checkpoints or Agent settings icons.

Tap "Switch directory" to open the "Agent workspace" page, also with the subtitle "From conversation": you can add directories, set one as primary, choose one from workspace projects, browse server directories or choose a directory remotely, then tap "Apply"; "Restore default" returns to the agent's default directory, and you can tick "Use this workspace configuration as the default for new tasks". For the full description, see [Workspace files](workspace.md).

### Chat output notifications

When notification permission has been granted and a chat you have entered in the current instance is generating output, a persistent notification appears in the notification bar with the title "Conversation "name" is replying" ("Conversation is replying" when unnamed); it remains after the app goes to the background or you leave the chat.

When the chat finishes, the persistent entry is removed first, then, depending on the "Reply finished" switch under "This device → Notifications and behavior", a high-importance banner "Conversation "name" finished" appears with the subtitle "Tap to open the conversation". Tapping the notification opens that chat.

"Stop listening" on the persistent notification only stops monitoring this chat: the persistent entry disappears immediately, and no completion notification appears when this run finishes. Chats you have never entered never appear in the notification bar; after the app is force-stopped by the system, reminders cannot continue either. This client does not provide server push.

## Reachable subpages

| Entry | Destination |
| --- | --- |
| Chat entry, "New chat" | Chat page |
| "More actions" → "Inbox" | Inbox |
| "More actions" → "N archived" | Archived |
| "More actions" → "Usage", chat page context pill | Usage |
| "More actions" → "Full-text search" | Full-text search (requires companion plugin) |
| "More actions" → "Terminal" | Terminal |
| "More actions" → "Settings" | This device |
| Chat page "More" → local settings items | Adjust chat font size, Message display |
| Chat page "+" → "Fullscreen input" | Fullscreen input |
| Chat page "+" → "Files" | Files (from conversation) |
| Files page "Switch directory" | Agent workspace (from conversation) |
| Message "Select text" → "Show" | Markdown source |
| Message "Branch" | Create branch chat |
