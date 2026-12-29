# Inbox

The Inbox lists server events from sources including scheduled tasks, heartbeat, memory, skill updates and mail. The top of the page shows the title "Inbox" and the unread count "N unread"; when there are unread events and no filter is active, "Mark all read" appears in the top right. This page only explains the difference between the bottom-bar entry and direct entry.

## Page content

- **Filters**: two buttons at the top of the list, labeled "Source · current value" and "Agent · current value", scroll up and down with the content and are not fixed below the title. Tapping one opens an option list: sources are "All", "Scheduled task", "Heartbeat", "Memory", "Skill update" and "Mail" in that order; the first agent item is "All", and "Could not load agent list" is shown if the agent list fails to load. Both dimensions are single-select and can be combined. When either filter is active, "Clear" appears on the right and resets both dimensions at once.
- **Events**: tapping an event marks it read; long-pressing opens the "Delete event" confirmation, which states "Deletion cannot be undone. Delete this event?" and lists the impact items. 30 events are read per page, and reaching the bottom loads the next page automatically.
- **Empty states**: "Loading" while not yet read; "No matching records" when a filter returns nothing; "The inbox is empty" when there are no events, with the hint "Results from scheduled tasks and memory writes appear here".
- **Screen reader**: an event row's status description includes "Unread / Read" and the severity (Critical, Error, Warning, Success, Notice). The color bar on the left is only a visual cue and is not read separately.
- **When a filter is active**, the unread count only covers records in the filtered range, and "Mark all read" is not shown. The filter state is kept for the current run and remains when you switch pages or instances and come back; tapping "Clear" or restarting the app returns to "All".

## Bottom bar entry

The Inbox is not in the bottom bar by default. After adding "Inbox" to "Bottom bar entries" under "This device → Bottom bar", it appears in the bottom bar like any other bottom-bar page.

Tapping "Inbox" in the bottom bar refreshes it before opening. It opens as a first-level page: the bottom bar stays, the Inbox icon is highlighted, and there is no back button in the top bar. Tapping another bottom-bar entry switches directly; pressing the system back key first returns to the previously visited bottom-bar page, or to Home if there is none, and pressing it again exits the app.

## Direct entry

The following entries open the Inbox as a second-level page, also refreshing it first; the bottom bar is hidden, the top bar has a back button, and going back returns to the page you came from without locating a specific event.

- The "Inbox" row and the "N approvals waiting" row on the Home "Pending" card.
- The "Inbox" quick entry on Home, in the "Common" group by default.
- "More actions" → "Inbox" in the top right of the chat list, with the count on the second line when there are unread events.

## Background message notification

After enabling "Background messages" under "This device → Notifications and behavior", when the app is not in the foreground and the unread count increases compared with the previous value, a "Background messages" notification appears in the notification bar with the content "N unread messages". The unread change comes from the event stream provided by the companion plugin; no reminder is shown when the plugin is not installed on the server or does not support the event stream. Tapping this notification only opens the app and does not jump directly to the Inbox.

## Common points

Both entries open the same Inbox page, sharing the same event list and filter state.
