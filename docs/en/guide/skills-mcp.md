# Skills and MCP

Skills and MCP are under "Console → Agent configuration". The skill market, official skills and installation queue are under "Console → Global settings → Extensions → Skills"; see [Extensions](extensions.md).

## Skills

The page lists only the skills available to the "current agent": you can search by name and filter by tag and enabled state; each row has a switch on the right that enables or disables the skill directly. The skill pool is not on this page; tap "Manage skill pool" to enter a separate page where browsing, creating, editing, deleting, bulk deleting, broadcasting and importing all happen; for the full description see [Admin features](admin.md). Skill templates in the pool have no enabled state themselves; the switch applies to "the copy in a given workspace".

Tap any row to open the details, showing the source (built-in / custom), version, channel, preload, update time, and the runtime dependencies declared by the skill: required command-line tools, environment variables and MCP clients. The body is rendered as Markdown so you can confirm what the skill actually does.

"Edit body" edits `SKILL.md` directly. Before saving it checks whether the frontmatter contains both `name` and `description`: the server requires both to be non-empty and rejects saving if either is missing. Leaving the edit page with unsaved content asks for confirmation first.

"New" creates a skill by pasting or writing a valid `SKILL.md`; the body is prefilled with a minimal frontmatter. When the name is duplicated, the server suggests a name with a timestamp, and the interface tells you directly. "Delete" has a second confirmation; the server has no recycle bin, and files under the skill directory are deleted as well.

A skill's `references/` and `scripts/` cannot be browsed on the phone: the server has no endpoint for listing files inside a skill directory. To view or modify these files, use the web console or edit them directly on the server. Importing, broadcasting and automatic syncing for the skill pool are provided on the skill pool page.

## MCP

Since 2.3.1, MCP is provided by the server's `qwenpaw-mcp` plugin: the top of the page shows the plugin status, and when the plugin is not installed, disabled or fails to load, it offers install, enable or recheck; when a new version exists, the plugin can be updated. If access control or runtime ACP writes are rejected by the server because the MCP plugin is unavailable, the error message includes a "Go to MCP page" entry.

The list shows each MCP client's name, transport and address (local processes show the command), with an enable switch on the right. Disabled clients are grayed out. Clients that have not completed OAuth authorization are marked "OAuth authorization required". Enabled clients show the connection status below the name: when the connection fails, the reason given by the server is shown as well, and "Retry" is offered at the end of the row to reconnect; disabled clients show no reconnect entry.

The details page has two sections:

- **Tool allowlist**: tick the tools to load one by one, and "Save allowlist" at the bottom. Selecting all is equivalent to clearing the allowlist and enabling all tools; selecting none loads no tools. When the client is disabled, this section shows only a notice instead of an empty list: the server returns empty directly for disabled clients.
- **Access policy**: the default effect (Allow / Ask / Deny) and the default effect for each tool. "Follow" means the tool has no individual setting and uses the default effect.

Rules by source and user (for example "ask once for requests from a certain channel") form a five-dimensional table that cannot be reviewed on the phone, so the page only lists the number of rules at the end and notes "Preserved as-is". Saving the policy does not change these rules.

Adding MCP clients, connection parameters, tool-level authorization and OAuth authorization are available on the phone; the access-subject rule table by source and user remains in the web console.

## Skills in the Extensions page

The skill market is under "Console → Global settings → Extensions → Skills". It supports multiple source selection, category filtering, keyword search and loading more per source; tap a result to view details and install it directly to the current agent or the skill pool. The installation queue is shown at the top of the page and is not lost when switching tabs. For the full description see [Extensions](extensions.md).

Skills can also be imported from a zip into the current agent or the skill pool, and pool skills can be broadcast to multiple agents. Same-name conflicts are reported first, and you can overwrite or rename and retry.
