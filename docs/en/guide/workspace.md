# Workspace files

## Entries

- **Console → Agent configuration → Workspace files**: opens the "Files" page with the subtitle "Agent workspace", showing the agent's default working directory.
- **Chat page "+" → "Files"**: opens the same page with the subtitle changed to "From conversation", showing the current chat's working directory; the top bar has no Git, Checkpoints or Agent settings icons.
- **Home quick entry "Workspace files"**: opens the console's workspace files page.

## Directory navigation and sources

At the top of the page is the file navigator card, showing the current directory name and full path. After entering a subdirectory, "Up" appears, along with "Switch directory" and "Refresh"; on the list page "Upload files" is also available.

Below the list are five source tabs: "Workspace", "Profile", "Daily", "Knowledge" and "Tags". The bottom of the page notes "Files come from the agent workspace; profile, daily notes and knowledge are read-only sources." "Tags" lists memory tags and the number of files under each tag; Profile, Daily, Knowledge and Tags cannot be uploaded to or edited.

"Switch directory" opens one of two pages depending on the entry:

- When entered from the console it opens the "Agent workspace" page (subtitle "Agent workspace"): lists "Workspace projects", and tapping a project offers "Set as current"; you can also create a project (create an empty directory and initialize a Git repository), import from an existing server path, upload and extract a zip, or clone a public repository from GitHub. "Restore workspace default" returns to the default directory, and "Choose a directory remotely" browses by server absolute path and selects one.
- When entered from a chat it opens the "Agent workspace" page (subtitle "From conversation"): enter an absolute path and tap "Add", or "Choose a directory remotely"; the first item in the list is "Primary", and the others offer "Set as primary" or removal; tapping an item under "Workspace projects" sets it as the primary directory. After ticking "Use this workspace configuration as the default for new tasks", tapping "Apply" also updates the default configuration; "Restore default" returns to the default directory.

## Browsing and preview

The list shows directories first and then files; the download button on the right of each row saves a single file directly. Under the "Profile" tab, each file is marked "In system prompt" or "Not in system prompt" with a switch, and "Add from workspace" at the top opens a candidate list so workspace files can be added to the system prompt.

- **Text files**: content is shown directly and can be selected and copied. Small files are read in one go; larger files show the beginning first, with "Load more" at the bottom that loads on demand, and "End of file" once the end is reached.
- **Images**: scaled proportionally to the screen width. Images over 20 MB are not previewed and are only available for download.
- **Other types**: show the file size and a download button.

When a text file is fully loaded and no larger than 2 MB, the edit button in the top bar opens the edit page; when it is not fully loaded, version information is missing, or it exceeds 2 MB, editing is unavailable and a corresponding notice is shown. When saving, if the content on disk has already changed, "The file changed elsewhere" appears, with "Reload" (discard the draft) or "Force overwrite" (save the draft).

## Upload

"Upload files" can select multiple files at once; they upload one by one with progress and can be cancelled. If the target directory already contains a file with the same name, a confirmation offers "Overwrite" or "Skip". Files over the limit or unreadable are skipped, and the count is reported at the end.

## Download

The download location is chosen with the system file picker; the app does not request storage permission:

- **Single file**: tap the download button at the end of the row, confirm, then choose the save location and file name.
- **Whole directory**: tap the download button in the top bar; the file count and total size are counted first, then you confirm and choose a target folder. Subdirectories are created as they are, and file names are kept unchanged.

During the download the dialog shows the current file, the downloaded size and progress, and it can be cancelled at any time; files already completed are kept, and the unfinished one is deleted. Resuming is not supported after an interruption; downloading again starts from the beginning.

**Data usage notice**: when a single file exceeds 100 MB, or you are currently using mobile data or a VPN (for example connecting through an EasyTier relay), the confirmation additionally explains the possible data usage. Directory downloads are judged by total size.

## Top bar icons

When entered from the console and staying on the "Workspace" source, the top bar has three icons: "Git commit", "Checkpoints" and "Agent settings":

- **Git commit**: enters the Git commit flow; see [Terminal and Git](terminal-git.md).
- **Checkpoints**: opens the Checkpoints page to view the chat timeline and rollback.
- **Agent settings**: opens the "Runtime config" page; see [Configuration, agents and runtime](config-agents.md).
