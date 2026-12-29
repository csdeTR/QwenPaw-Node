# State Flow

## Sending a message

1. `ChatViewModel.send()` first checks `_state.value.pendingOffline` and `_state.value.running`. If there are pending messages waiting for the network, it intercepts the send and prompts immediately; if a run is in progress, it calls `sendSteer(trimmed)` to append a correction message to the current turn instead of discarding the input. `sendSteer()` first checks `canSteer` and `turnId` in `chatSteerStatus`. When unavailable, it shows "The current turn no longer accepts follow-up messages."; when available, it appends a local user message with status `submitting`, using `mobile-steer-<random string>` as the clientId, then calls `sendChatSteer` and updates the status to the `accepted` / `applied` / `failed` value returned by the server (network failures are recorded as `unknown`). Sending while a run is in progress supports text only; attachments do not participate in steer.

2. `ChatViewModel.beginSend()` calls `echoUser()` before initiating the network request; `StreamAccumulator.appendUserMessage()` inserts the user bubble and attachments into the message list immediately, achieving local optimistic rendering. This step is necessary: if display waited for server confirmation, users on weak networks would feel no response at all after typing.

3. `ChatStreamClient` establishes the SSE connection and hands each frame to `ChatEventParser`.

4. Incremental frames carry only `msg_id`, `index`, and `text`, and **not the content type**.
   The type is declared by an earlier `object=message` frame. `StreamAccumulator` maintains
   a `msg_id → Kind` mapping based on those frames, and subsequent increments look up the type by `msg_id`.

5. For each batch of events received, `pushSnapshot()` executes
   `_state.update { it.copy(messages = mergedMessages()) }`;
   `mergedMessages()` concatenates `historyPrefix` and `accumulator.snapshot()`,
   and `collectAsState` on the Compose side then triggers recomposition.

## `snapshot()` must filter empty placeholders and return a new list

`StreamAccumulator.snapshot()` returns `messages.filter { ... }`, producing a new list on every call. Filtering only hides agent messages with no content: messages whose role is not assistant are always kept; assistant messages are kept when `hasError`, `kind == IMAGE`, `tool != null`, or `text` is non-empty. As a result, an empty `object=message` start frame does not leave a blank thinking row or an empty reply, while tool cards, images, and error bubbles still appear.

Returning a new list after filtering is a correctness requirement, not a stylistic choice. Compose determines whether state changed by reference comparison: if the code instead mutated the same mutable list in place and returned it, the reference would never change, `collectAsState` would not consider the state changed, and the UI would not refresh. Worse, `LazyColumn` would also consider the data unchanged and skip entries that should have been recomputed.

The cost is that every push allocates a new list. At this project's message volume, that allocation cost is far smaller than the risk of a UI that does not refresh.

## Disconnection and stopping

- **A client disconnect does not affect the server.** To re-enter a chat, send another request with
  `reconnect: true` and an empty `input` to reattach to the stream that is still running.
- **History must be re-fetched after stopping.** After `stop`, the server keeps the partial content
  it has already generated. If only the local state were changed to "stopped", that persisted content
  would disappear from the UI and then suddenly reappear the next time the chat is opened.
- **Where cleanup runs when a coroutine is cancelled.** Cancelling the `Job` carrying the stream throws
  `CancellationException`; regular cleanup code after the cancellation point does not run, so
  `running = false` never takes effect and the button stays stuck on "Stop". The correct approach is
  to run the cleanup logic in a newly launched coroutine.

## Render units

Raw `ChatMessage` does not enter the list directly. It first goes through `ui/chat/ChatTimeline.kt` and is folded into `ChatItem`:

- The timeline is split into **turns** by user messages, and each agent turn is then collapsed according to the three-level `AssistantCollapse` setting;
- The final reply always stays outside the group; "Expand all" collects thinking, tools, and intermediate replies into a group that is expanded by default, "Collapse result" collects them into a group that is collapsed by default, and "Collapse process" groups consecutive thinking and tool entries;
- The step count in a group title equals the number of entries in the group, including intermediate replies; the title text is "Done, N steps";
- The collapse logic is a pure function that does not depend on Compose, so `ChatTimelineTest` can cover it on the JVM.

Intermediate body text inside a group is rendered with the same `MessageBubble` as normal replies (same avatar and action row), while thinking and tool entries still use compact rows. `countSteps()` counts only thinking and tools and serves as the default title for `ChatItem.Steps`; the timeline explicitly passes a `titleCount` computed from the group's entries.

`ChatScreen` then renders in windows by **item** (`buildTimeline`): the first screen lays out only the most recent page, and scrolling up loads further pages.

Windows must be computed by **grouped item**, not by raw message count. The reason is that the two differ greatly in magnitude:
a single "process" item containing several rounds of tool calls may swallow dozens of raw messages.
If pagination were based on message count, one page might yield only one or two items, which cannot fill the screen;
users would feel that "one scroll reaches the bottom" and trigger page loading repeatedly.

## Two message lists: history prefix and current-turn increments

The messages shown in the UI are always "history + current-turn increments", stored **separately**:

| Variable | Content | Update timing |
| --- | --- | --- |
| `ChatViewModel.historyPrefix` | Read-only messages that existed before this turn | `openChat` success, offline cache read, `reconcileWithServer` |
| `StreamAccumulator` | Messages added from the moment the chat is opened | Appended frame by frame |
| `ChatUiState.messages` | The concatenation of the two | Produced uniformly by `mergedMessages()` |

The merge rule is the pure function `mergeHistory(history, live)`, covered by `MergeHistoryTest`.
It does not deduplicate: the two sides use different id systems (server ids vs `local-user-N`), and forcing a merge would swallow legitimate content.
Real alignment happens after the reply finishes, when `reconcileWithServer` replaces everything with the server history in one pass.

Historically these two lists were written together: `startRun()` and `pushSnapshot()` wrote
`messages = accumulator.snapshot()` directly, while the accumulator had just been cleared in `openChat`.
So every time a message was sent, all previous messages were wiped from the screen and only grew back as streaming content arrived.
This was the single root cause of both "the page is empty after sending" and "history is invisible until the reply finishes".

**Rule**: when the same piece of UI state has two write paths and one of them is a wholesale overwrite,
the other will eventually swallow the other's data. Overwrites must converge into a single merge function.
When switching instances, deleting a chat, archiving the current chat, or batch deleting/archiving, clear the prefix as well;
otherwise remnants from the old server get merged back in.

## `bind()` clears the chat only when the instance actually changed

`ChatViewModel.bind(instanceId)` is called from four places: switching instances, reconnecting from the top bar,
network recovery, and changing the address. Whether it clears `currentChatId` internally determines whether the next message
is sent into the current chat or creates a new one.

Historically it cleared unconditionally. So a reconnect to the same instance (for example, tapping reconnect once in the top bar) blanked the current chat,
and `send()` then took the create-new branch. The symptom users saw was "I had a chat selected, but sending created a new one".

The decision was extracted into the pure function `shouldClearOnBind(current, next)`: clear only when **both are non-blank and different**.
When `next` is blank (for example, a cold start with no instance yet), do not clear; when `current` is blank, there is nothing to clear either.
`ChatViewModelBindTest` covers this rule.

It is reasonable for `refreshAll()` to reuse `bind()`: it is literally "rebind the current instance".
The problem was not reuse; it was that `bind()` mistook "rebind" for "switch instance".

## Scheduled tasks: fetch the list and status separately

`CronViewModel` has the same structure as `InboxViewModel` (`SupervisorJob + Dispatchers.Main.immediate`,
`MutableStateFlow`, `ErrorText.of`), but does not reuse the pagination skeleton: the cron list itself is not paginated.

`GET /api/cron/jobs` does not include run status; status exists only in `/state` and the details. Therefore `refresh()`
is two steps: replace the list first, then fetch `/state` for each job with a concurrency limit of 4 and fill in `states`.
If a single `/state` request fails, only that row shows "Status unknown"; the whole page does not become an error state:
a missing status for one task does not affect toggling or operating the others.
`serverTimezone` is read in parallel with the list; on failure it stays null and the comparison block is not shown.

**Page-level errors and per-row errors are stored separately**: `error` is a list fetch failure, and `rowErrors[jobId]`
is a failure of a single action. A delete request returning 409 does not mean the page failed to load.
When a 409 response body contains `promotion`, the row is marked "Pending review" instead of "Operation failed", and the review entry point is exposed.

**When editing, `request` / `meta` are carried back in full.** `CronDraft` holds the original JSON as a `JsonObject`,
and `toSpec()` replaces only the three known keys `input` / `session_id` / `user_id`, leaving everything else untouched.
`id` and `enabled` are also carried back unchanged, avoiding a rename that silently re-enables a paused task,
or a `PUT` returning 400 because the id does not match the path.

## Tool call control: server snapshot + local countdown

The tool card's `ToolCard.callId` on the chat page is the `tool_call_id`, and `ChatUiState.toolCalls`
indexes server-registered entries by it. The action area is shown only when `!tool.done && toolCalls[callId] != null`:
the server keeps completed entries for only about 60 seconds and then returns 404 consistently, so leaving buttons on a finished card
would provide an entry point that is guaranteed to fail.

**The countdown cannot rely on server refreshes.** `offload_remaining` / `kill_remaining` are snapshots taken at fetch time.
The UI records `SystemClock.elapsedRealtime()` at fetch time and recalculates every second as "snapshot value − elapsed seconds"
(the pure function `toolDeadlineLabel` lives in `ui/chat/ToolDeadline.kt` and is covered by `ToolDeadlineLabelTest`). When it reaches zero,
the UI writes "Moving to background soon / Stopping soon" and triggers `refreshToolCalls()` once to obtain the real status.

Live output is subscribed through `ToolStreamClient` to `/stream`, which does not reconnect: the server does not replay,
and reconnecting would only immediately deliver `done`. After the stream ends, `toolLive` is replaced with the authoritative result from `/output`.
`currentSessionId` is a derived property computed on the fly from `currentChatId` and `chats`, not stored separately in state.
