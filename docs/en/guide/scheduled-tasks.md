# Scheduled tasks

The entry is "Console → Agent configuration → Scheduled tasks". Each task occupies one row in the list, showing the name, schedule frequency and an enable switch; the line below explains the next run time or the result of the last run. The "⋯" menu at the end of the row contains "Run now", "Edit", "Run history" and "Delete"; imported tasks also show "Approve" until reviewed. While an imported task is unreviewed, the row is marked "Pending migration review", and tapping the switch is rejected with "Confirm first".

## New task

"New task" at the bottom of the list opens the form:

- **Basic information**: enter the task name and choose the task type. "Message" delivers a piece of text directly; "Agent" hands the request to the agent for execution. The latter requires the request content.
- **Schedule**: first choose "Recurring" or "One-time". Recurring tasks offer "Quick" and "Custom" forms. Quick is a row of common presets; one tap completes the setup. Custom selects each item by frequency type, and the generated Cron expression is shown live below. To write expressions beyond the presets, turn on "Edit expression directly", and the expression becomes an editable text box.
- **One-time tasks**: choose the date and time, optionally enable "Repeat" and set an interval in days, and choose an end condition of unlimited, until a certain time, or a fixed number of runs.
- **Delivery**: choose the target conversation. The picker lists chat names and can search by name or chat identifier; when the name is unavailable it shows the identifier, never a blank item. Agent tasks can enable "Silent delivery" to run the task without pushing the process to the channel.
- **Advanced**: collapsed by default. Contains shared conversation, maximum concurrency, timeout in seconds, missed-run grace period, whether to enable tool approval checks, and whether results are stored in the Inbox.

  "Store results in Inbox" has three values: `Auto`, `Store` and `Don't store`. `Auto` does not always store: message-type tasks on a recurring schedule are not stored by default, while other combinations are stored by default. This value is fixed when saving and does not change later with settings. Only successful runs are written to the Inbox; failures stay only in the task history, while timeouts and delivery failures are recorded as a separate event.

Tasks are always created and displayed in Beijing time and do not follow the phone's time zone. Required fields are checked before saving: an empty name, empty message content or empty Agent request is rejected.

## Time comparison

If the time zone configured on the server differs from Beijing time, a "Time comparison" block appears at the top of the list and on the edit page, showing the same trigger moment in both places side by side, for example:

```
Beijing time  11-04 09:00 (UTC+8)
Server time zone  11-03 20:00 (UTC-5)
The server time zone differs from Beijing time; tasks still run on Beijing time.
```

Saved tasks show the next run time calculated by the server; a draft being edited is calculated locally in Beijing time, and when a custom expression cannot be recognized only the final explanatory line is shown.

## Tool card actions

While the agent is running a tool on the chat page, expand the tool card to see the actions:

- "Cancel execution": interrupts this tool call and requires a second confirmation.
- "Move to background": lets the tool continue running in the background, with the result delivered later.
- "Postpone moving to background" and "Extend execution timeout": each extends the automatic background move or automatic abort deadline by 30 seconds.

The current status is shown to the right of the card title: "Running", "Moved to background", "Done" or "Cancelled". A small line below gives the countdown. Actions disappear after the tool finishes, because the server keeps records only for a limited time.

If a tool has been running for more than about 7.5 seconds without finishing, the card expands automatically so you can see the output without tapping it. If you manually collapsed the card before that, it will not be expanded automatically again.
