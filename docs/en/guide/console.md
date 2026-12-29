# Console

The "Console" tab in the bottom bar is the entry point for server configuration and This device settings. The title is "Console" and the subtitle "Agent configuration and server settings". From top to bottom the page contains:

- **Top card**: the upper half shows the current server's name and address; the lower half shows the current agent name and "Current agent". Tapping this row opens the "Switch agent" panel.
- **Two scope cards**: Agent configuration and Global settings. Each card shows the title, a one-line description, the names of the first three entries and the total count "N items".
- **Two shortcut cards**: "QwenPaw Node plugins" and "This device".

Opening a scope card shows a second-level full-screen page with the bottom bar hidden; going back returns to the Console home. The scope page lists all entries in that group at the top; tapping any entry opens its page, and going back unwinds one level at a time. The two shortcut cards open the on-device plugin management page and This device settings respectively.

Some server management pages have an explanatory card at the top: "This page involves server-side management configuration and is better completed in the web console on a large-screen device. QwenPaw Node does its best to optimize the interaction, but cannot fully overcome the limitations of a small mobile device." The card has an "Open web console" button on the right that opens the instance's web console; when the console address is unavailable, only the text is shown. Channels, Skills, MCP, Models and providers, Access control, Git, Plugin management, Dependency upgrade and Local models have this card.

The Console menu is divided into Agent switching, Agent configuration, Global settings, QwenPaw Node plugins and This device. Every entry except Agent switching has a second-level page.

## Agent switching

This has only one function. The second row of the top card on the Console home shows the current agent; tapping it opens the "Switch agent" panel, with the hint "Console configuration and later chats switch to the selected agent." After switching, you stay on the current page.

The "Agent configuration" scope page also has a current-agent card and a "Switch agent" button at the top, which opens the same panel.

Official documentation: [Multi-agent](https://qwenpaw.agentscope.io/docs/multi-agent/)

## Agent configuration

The subtitle is "Runtime, capabilities and connections of the current agent", with 10 items in page order.

### Scheduled tasks

Subtitle "Run automatically on a schedule". Each row shows the name, schedule frequency and an enable switch; the "⋯" menu at the end of the row lets you run now, edit, view run history or delete. Imported tasks show "Approve" until reviewed. "New task" supports loop or one-time schedules, quick presets and custom Cron expressions. See [Scheduled tasks](scheduled-tasks.md).

Official documentation: [Scheduled tasks](https://qwenpaw.agentscope.io/docs/cron/)

### Channels

Subtitle "WeChat, Feishu and more". Each row opens the channel detail, then tap "Configure" on the page body to enter the configuration page; the configuration page follows the web console's grouped form and shows the running status, with the option to restart the channel. Installed channel rows show no inline action buttons; uninstalled ones keep "Install plugin", and plugin repair is on the "Access control" page. Pending approvals, whitelist and blacklist are also in this group of pages. See [Admin features](admin.md).

Official documentation: [Channels](https://qwenpaw.agentscope.io/docs/channels/)

### Heartbeat

Subtitle "Run a self-check at a fixed interval". You can enable or disable the heartbeat and set the interval (hours), heartbeat instruction, reply target and execution timeout (1 to 3600 seconds). The reply target can be "Silent", "Last chat" or "Inbox"; active hours run only within the configured range, and off means all day. "Run now" runs once; "Edit" opens the "Edit HEARTBEAT.md" page, and the next heartbeat uses the new content.

Official documentation: [Heartbeat](https://qwenpaw.agentscope.io/docs/heartbeat/)

### Skills

Subtitle "Browse, enable and edit". Filter by "All", "Enabled" and "Disabled" and search skills; the switch on each row enables or disables that skill for the current agent; the details show the source, version, dependencies and Markdown body, and let you edit `SKILL.md`. "New", "Import zip" and bulk actions are at the top. See [Skills, MCP and the extension market](skills-mcp.md).

Official documentation: [Skills](https://qwenpaw.agentscope.io/docs/skills/)

### Tools

Subtitle "Toggles and async execution". Lists the server's registered tools grouped by "Files and code", "Web and browser", "Image and video", "Agent collaboration", "Run and automation" and "App migration"; filter by "All tools", "Enabled" and "Disabled" and search, with "Enable all" and "Disable all". Each tool can be set to "Sync" or "Async"; tools that need parameters have a "Fill in" form.

Official documentation: [Tools and MCP](https://qwenpaw.agentscope.io/docs/mcp/)

### MCP

Subtitle "Servers and tool allowlist". Lists each MCP client's name, transport and address, with a switch on the right to enable or disable it; clients that need OAuth authorization are marked. Details let you tick the tool allowlist and set the access policy (Allow, Ask, Deny). The MCP plugin status is shown at the top of the page. See [Skills, MCP and the extension market](skills-mcp.md).

Official documentation: [MCP](https://qwenpaw.agentscope.io/docs/mcp/)

### ACP

Subtitle "Connect tools over the ACP protocol". Supports search and the filters "All", "Presets" and "Custom"; built-in ACP agents are listed on the page. The page notes "This page manages ACP tool integrations. Third-party backends in agent management use their own built-in protocols; the two are configured independently." See [Configuration, agents and runtime](config-agents.md).

Official documentation: [ACP integration](https://qwenpaw.agentscope.io/docs/acp-integration/)

### Import

Subtitle "Import from another client". The wizard has three steps: "Choose app" → "Choose content" → "Start import"; only agents on the QwenPaw backend can receive imports, and importing plugins requires enabling "Allow imported plugins to execute" first. See [Importing from other clients](agents.md#importing-from-other-clients).

Official documentation: [Import from another client](https://qwenpaw.agentscope.io/docs/import/)

### Runtime config

Subtitle "Model, loop and context". Five tabs matching the web console: Work environment, Execution mode, Failures and waiting, Context capacity, Memory and retrieval. You can adjust the maximum iteration count, input and history length, command timeout and interpreter, automatic retry and concurrency limits, approval mode and context compression threshold, long-term memory backend and memory write model, among others. Saving writes the whole block back; returning without changes does not validate the original configuration; returning with unsaved changes asks first. See [Configuration, agents and runtime](config-agents.md).

Official documentation: [Runtime config](https://qwenpaw.agentscope.io/docs/config/)

### Workspace files

Subtitle "Browse, preview and download". Opens the "Files" page with the subtitle "Agent workspace": you can switch between "Workspace", "Profile", "Daily", "Knowledge" and "Tags"; Profile, Daily and Knowledge are read-only sources; upload, download, preview and edit text files are supported. The "Git commit", "Checkpoints" and "Agent settings" icons in the top bar open the Git page, the Checkpoints page and the runtime config page respectively. See [Workspace files](workspace.md).

Official documentation: [Workspace files](https://qwenpaw.agentscope.io/docs/console/#Files)

## Global settings

The subtitle is "Server-level models, security and data", with 11 items. "Extensions" is at the very top, followed by the rest in page order.

### Extensions

Subtitle "Apps, plugins and skills". The page corresponds to `/settings/marketplace` in the web console, with three tabs "Apps / Plugins / Skills" and no Community. See [Extensions](extensions.md).

### Agent management

Subtitle "Create, toggle and reorder". Create, edit, copy, enable or disable, pin, reorder and delete agents; deleting the agent currently used by the instance automatically falls back to the default agent. "Export this agent" creates a temporary backup and exports a zip, and the temporary backup is deleted automatically after a successful export. See [Agents](agents.md) and [Configuration, agents and runtime](config-agents.md).

Official documentation: [Multi-agent](https://qwenpaw.agentscope.io/docs/multi-agent/)

### Models and providers

Subtitle "Default model and connectivity tests". Contains the default model, the provider list and adding providers; the provider detail page configures the address, key, request headers and generation parameters, and models support "Test connection". QwenPaw Local's runtime and local models are also merged into its provider page. See [Usage](usage.md).

Official documentation: [Models and providers](https://qwenpaw.agentscope.io/docs/models/)

### Skill pool

Subtitle "Server-level skills and distribution". Manages skill templates stored on the server: create, edit, delete, bulk delete and distribute; the built-in library is a separate page where each skill can choose its language version; "Import from workspace" picks skills from a workspace. See [Admin features](admin.md).

Official documentation: [Skill pool](https://qwenpaw.agentscope.io/docs/skills/)

### Environment variables

Subtitle "Secrets and runtime variables". Divided into "Configured", "Live configuration" and "Read-only configuration": "Configured" lists variables explicitly saved on the server and lets you edit, delete or restore defaults; "Live configuration" takes effect as soon as it is changed; "Read-only configuration" is view-only, and tapping an entry shows the current value, default value, source, description and how to change it. "Add variable" at the bottom creates custom variables; the note reads "New variables are created with "Add variable" under "Configured"; after submission they are written into the server process environment."

Official documentation: [Environment variables](https://qwenpaw.agentscope.io/docs/config/#Environment-Variables)

### Security

Subtitle "Tools, files and sandbox". Contains tool protection, file protection, the skill scanner and the unauthenticated host allowlist; turning off any protection first explains the impact. Protected tools, forbidden tools, protected paths and the scanning allowlist can be viewed, added and removed on this page; JSON rule editing remains in the web console. See [Configuration, agents and runtime](config-agents.md).

Official documentation: [Security](https://qwenpaw.agentscope.io/docs/security/)

### Tool background policy

Subtitle "Move to background after timeout". There is only one switch, under "After tool timeout", titled "Move to background and continue": when off, timed-out tools are aborted; when on, tools continue running in the background and the result is delivered later. The page note reads "This sets the default action; individual tools can still be set to async execution on the Tools page."

Official documentation: [Tool background policy](https://qwenpaw.agentscope.io/docs/console/#Tool-Offload)

### Usage

Subtitle "Token and tool trends". A read-only page with ranges for the last 7 days, last 30 days, last 90 days or a custom start and end date; the range overview, current agent, call trends and by-model blocks all use the same range. Call trends can switch between "Call trends" and "Activity". See [Usage](usage.md).

Official documentation: [Usage](https://qwenpaw.agentscope.io/docs/console/#Token-Usage)

### Backup

Subtitle "Export, restore and migrate". You can create a backup (name, description, all content or a selection of agent workspaces, global settings, skill pool and secret information; secret information is excluded by default), import a backup file, view details in the backup list, export or restore (full restore and selective restore), and delete backups. Backups do not include local model files.

Official documentation: [Backup](https://qwenpaw.agentscope.io/docs/backup/)

### Debug

Subtitle "View server backend logs". Shows the server backend logs with refresh, copy and search, filters "All", "INFO", "WARN" and "ERROR", newest first by default, and an optional auto-refresh. These are server logs; the phone client's runtime logs are under "This device → Runtime logs".

### Voice transcription

Subtitle "Configure how received audio and voice messages are handled". Audio mode can be "Auto" or "Native"; the transcription provider can be "Disabled", "Whisper API" or "Local Whisper". For Whisper API you can then choose a provider and a transcription model (leave empty to use the default `whisper-1`).

Official documentation: [Voice transcription](https://qwenpaw.agentscope.io/docs/console/#Voice-transcription)

## QwenPaw Node plugins

The shortcut card on the Console home opens the on-device plugin management page. On-device plugins and QwenPaw server plugins are unrelated; on-device plugins can add pages, receive chat code blocks and attachments, and use Bridge to save data. The official market source is shown as "QwenPaw Node". See [QwenPaw Node plugins](plugins.md) and [Plugin development](/en/plugin-sdk/).

## This device

The subtitle is "Appearance, language, voice and connections", and below the title bar it states "Affects this device and its connections only". This device settings only change the client on the phone and do not touch the server, so no official documentation link is provided.

The card at the top of the page contains three entries:

- **Home display**: order and visibility of the greeting, subtitle, date and home cards; see [Home display](home.md#home-display).
- **Bottom bar**: bottom bar entries and order; see [Bottom bar settings](interface.md#bottom-bar-settings).
- **Server**: instance list, adding instances and trusted connections; see [First connection](connect.md).

"Profile and appearance" group:

- **My profile**: my avatar, default agent avatar, use QwenPaw server avatar and my nickname; see [Fonts and appearance](appearance.md).
- **Appearance**: theme (follow system, light, dark), interface text size, chat text size, page margin, card corner radius, MiSans font and lock portrait; "Run appearance setup again" is at the bottom of the page; see [Fonts and appearance](appearance.md).
- **Message display**: agent message collapsing, thinking process and tool display, usage display, message action row style and the Markdown rendering switches on both sides; see [Message display](messages.md).

"This phone" group:

- **Interface language**: set QwenPaw Node's interface language; see [Language pack format](../language-packs.md).
- **Voice**: voice button, transcription source, trigger method and server transcription status; see [Voice input](voice.md).
- **Notifications and behavior**: the three notification switches Approval alerts, Reply finished and Background messages, plus "Compact chat list" and "Keep screen on while generating".
- **Runtime logs**: records client events on the phone; choose categories, view, share and import; see [Fonts and appearance](appearance.md#runtime-logs).
- **SSH key store**: keys shared by direct connections and tunnels, supporting pasted keys and import from file.

"About" group:

- **About**: shows the version number, project repository, companion plugin repository and third-party assets, and lets you check for updates; see [Update checks](terminal-git.md#update-checks).
