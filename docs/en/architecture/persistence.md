# Persistence

The Room database `qwenpaw-node.db` is currently at version 3 and has three tables:

- `drafts`: one draft per `(instance, chat)` pair, keyed by `instanceId:chatId`, with a 400 ms write debounce. The debounce avoids writing to disk on every keystroke while ensuring the draft is not lost when the user switches away.
- `cached_messages`: used for viewing history offline, keyed by `(instanceId, chatId, id)`. Writes replace the whole chat at once, so local echo ids that differ from server ids do not produce duplicate bubbles.
- `pending_sends`: text-only messages held when the network is unavailable or a request clearly was not sent, keyed by `(instanceId, agentId, chatId)`; an empty `chatId` means a new chat that has not been created yet. Attachments do not enter the offline queue.

Migration history: v1→v2 rebuilt `cached_messages`, changing the primary key from `id` to `(instanceId, chatId, id)`; v2→v3 added `pending_sends`, which is the current version.

Agent local presentation data (avatar, background, framing, opacity, blur, and enter-chat settings) is stored by `AgentPresentationStore` in `agent_presentations_2_0` of the `qwenpaw_ui` database and in `filesDir/agent_presentation/`, keyed by `instanceId|agentId`; new image filenames include an instance hash. The old `agent_presentations_1_0` is migrated to the currently active instance on first read, and deleting an instance clears the corresponding records and files.

**The server stores chat context itself**; when sending a message, the client passes only `session_id`, not history.
As a result, the client does not need message synchronization, conflict merging, or incremental reconciliation at all.
This is one of the main reasons the project stays small.

## On-device plugins

All on-device plugin data lives under `filesDir` and is not written to Room:

- `local-plugins/`: plugin package directory and `registry.json`; installation writes to `.staging` first and then replaces atomically.
- `local-plugins/data/`: JSON key-value storage with a 1 MB limit per plugin.
- Plugin marketplace sources are stored in SharedPreferences; the official source is maintained by `PluginSourceStore.ensureOfficial`, while user sources can be added, removed, and reordered.
- Large import/export data belonging to plugins is not stored locally; it is saved to the server through the `plugin_data` endpoint of QwenPaw Node Bridge.
