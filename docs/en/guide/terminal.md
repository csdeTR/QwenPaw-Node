# Terminal

The terminal page runs commands in a server PTY, Bridge relay or Direct SSH session. For the full description of source configuration, multiple tabs, shortcuts and zoom, see [Terminal and Git](terminal-git.md). This page only explains the difference between the bottom-bar entry and direct entry.

## Bottom bar entry

The terminal is not in the bottom bar by default. After adding "Terminal" to "Bottom bar entries" under "This device → Bottom bar", it appears in the bottom bar like any other bottom-bar page.

Tapping "Terminal" in the bottom bar opens the terminal as a first-level page: the bottom bar stays, the terminal icon is highlighted, and the top bar has no back button. Tapping another bottom-bar entry switches directly to that page; pressing the system back key on the terminal first-level page returns to the previously visited bottom-bar page, or to Home if there is none, and pressing it again exits the app.

Leaving the terminal page does not end the session; switch to another page and tap "Terminal" in the bottom bar again, and the tabs, screen and input are all still there.

## Direct entry

The following entries open the terminal as a second-level page: the bottom bar is hidden, the top bar has a back button, and going back returns to the page you came from.

- The "Terminal" quick entry on Home, in the "Common" group by default.
- "More actions" → "Terminal" in the top right of the chat list.
- The terminal session's background notification: while sessions exist, a persistent "X terminal sessions running" notification appears in the notification bar; tapping it returns to the terminal page.
- "Open terminal page" in the dialog shown when switching server instances while the terminal has sessions.

## Common points

Both entries open the same terminal page and share the same set of sessions. When tabs already exist, the existing content is shown directly without creating new tabs; when there are none, a tab is created automatically using the default source remembered for the current instance and agent, and when no default source is set, the "Choose terminal type" dialog appears.

A short tap on "+" creates a tab with the default source, showing the source selection when there is none; long-pressing "+" always shows the source selection. The client has at most 8 tabs at the same time. Sessions continue running in the background, and "Stop terminals" on the notification ends all sessions.
