# Agents

The "Agents" tab in the bottom bar lists all agents of the current instance as cards. To the right of the title is the count "N"; in the top right are "Manage" and "+". Above the list is the hint "Tap a card to switch the current agent, tap again to open its chat." Pull down in the list area to refresh the current instance's agents; cards already shown stay visible while refreshing.

## Agent cards

Each card shows the background image, avatar, name and status, with a "More actions" menu in the top right. Badges appear next to the name as applicable: "Default", "Current", "Pinned" and "Third-party"; the name shows only the agent name and does not fall back to the ID when empty. The status line may read "Idle", "Status unknown" or "Running · N tasks", and disabled agents additionally show "Disabled" below. Below the status line only the agent description is shown, not the model, backend or `profile.md` content; the description prefers the plain description returned by the detail endpoint, and before it is available or if the request fails, takes the part of the list description before ` | `, leaving no placeholder when empty.

The buttons at the bottom of a card vary by page and state:

- On bottom-bar pages, the current agent shows "Open chat" and the others show "Set as current".
- The agent management page shows "Agent configuration" on every card.

On the bottom-bar page, tapping a non-current card sets it as current, and tapping the current card opens its chat. On the management page, tapping a card neither switches nor opens anything; only the inline buttons and the menu work.

## Switching and opening chats

"Set as current" takes effect immediately; subsequent chats, the home connection card and console configuration all follow the current agent. Opening a chat follows the "When opening a chat" setting:

- **Ask every time** (default): shows the "Open chat" panel, where you can choose "New chat" or any existing chat.
- **New chat**: creates and opens a chat directly.
- **Specific chat**: opens the preselected chat directly.

Change this setting under "Edit profile and background → Edit QwenPaw Node local data".

## More actions

The menu in the top right of a card contains:

- **Set as current**: shown only for non-current agents.
- **Agent configuration**: opens "Console → Agent configuration" to configure the current agent's runtime, capabilities and connections.
- **Edit profile and background**: then choose "Edit QwenPaw Node local data" or "Edit agent data".
- The management page additionally offers:
  - **Import data**: import from another client; requires companion plugin support.
  - **Backend**: switch the backend the agent uses, shown only when a third-party backend exists on this device; the hint reads "Models for third-party backends are chosen on the chat screen. Restart the agent's chat after switching."
  - **Copy**: enter a new name (default "original name copy"), and optionally choose "Copy skills" and "Copy scheduled tasks".
  - **Export**: generates `QwenPaw-agent-<id>.zip` and lets you choose where to save it.
  - **Delete**: not offered for the default agent. The confirmation lists that the workspace directory, chats, scheduled tasks and skills will all be deleted, and that the server has no recycle bin.

## Subpages

### Agent management

The entry is "Manage" in the top right of the bottom-bar page. The title is "Agent management", with the hint "Reorder, pin, enable or disable agents here. The card menu can import data, switch backend, copy or delete."

Cards for non-default agents offer inline actions: "Pin" or "Unpin", "Move up", "Move down", and "Disable" or "Enable". A full-width "New" button at the bottom opens the same page as "+" in the top right.

### New agent

The title is "New agent", the subtitle "The server starts it after configuration", and "Save" is in the top right. The page is divided into these sections:

- **Agent architecture**: choose "QwenPaw native agent" or "Third-party agent". Third-party requires selecting an available runtime; when none is installed, "Install backend plugin" is offered; "Backend settings" and "Runtime status" are also in this section.
- **Basic information**: name is required; the ID may be left empty and, when filled, must be 2–64 letters, digits, hyphens or underscores, cannot start or end with a hyphen or underscore, and cannot be `default`; the description is optional.
- **Workspace directory**: leave empty to use the server's default workspace.
- **Mail management**: opens a separate subpage with three choices: "No mail management", "Manage your personal mailbox" and "Provision a dedicated mailbox for the agent". Depending on the choice, fill in the email name, email suffix, provider and auth code, choose "Auto-response to new mail" (Off, Wake on every email, Rules only, Rules + on-demand wake) and decide whether to enable "Mail access control".
- **Initial skills**: opens a separate subpage to select skills from the skill pool. Supports "Select all", "Built-in", "Clear" and search, and shows the selected count.
- **More settings**: can enable "Import data from another client after creation", available only for the QwenPaw backend with a supporting companion plugin.

### Edit agent

Open from "Edit profile and background → Edit agent data". The title is "Edit agent - name" and the subtitle "Changes are saved to the server; the ID and workspace cannot be changed". You can edit the name, description, mail settings and more; the ID and workspace path are read-only. Changing the mailbox requires re-entering the auth code; leaving it empty keeps the existing credential; "Mail access control" leads to the whitelist, blacklist and pending approval pages.

### Edit profile and background

Open from "Edit profile and background → Edit QwenPaw Node local data". The page states "Avatar, background and chat entry behavior take effect only on this device", and data is stored separately per instance and agent. It includes:

- **Agent avatar**: choose an image, adjust the framing or restore the default; when unset, the "Default agent avatar" from "My profile" is used.
- **Background image**: set "Light background" and "Dark background" separately, and adjust the framing after choosing; below are "Background opacity" (0–1) and "Background blur" (0–10) sliders.
- **When opening a chat**: choose between "Ask every time", "New chat" and "Specific chat"; for a specific chat, pick one from the list.
- **Local data management**: export local data and import local data; when the companion plugin supports `agent_data`, you can also "Upload to server" and "Download from server". Importing or downloading overwrites the existing avatar and background, with confirmation before overwriting.
- **Preview**: shows the real effect of the "Agent card" and the "Home connection card"; the home connection card is a static preview and its buttons are not clickable.

### Importing from other clients

Open from "Import data" in the management page menu, or from "Import data from another client after creation" when creating an agent. The wizard has three steps: "Choose app" → "Choose content" → "Start import". The page header names the target agent; only agents on the QwenPaw backend can receive imports. Before importing plugins, enable "Allow imported plugins to execute". When the import ends, the results and failed items are shown, with "Retry failed items".

### Agent configuration

Open "Console → Agent configuration", the same first section reached from the bottom-bar "Console"; see [Console](console.md#agent-configuration).

## Relationship with other pages

- "Switch" on the home connection card opens the same agent-switch panel.
- Both the Console home and the "Agent configuration" scope page can switch the current agent.
- The chat page has no agent-switch entry; switch agents on Home, Agents, Console or in the instance editor under "This device → Server".
- The Inbox "Agent" filter filters events by agent; see [Inbox](inbox.md).
