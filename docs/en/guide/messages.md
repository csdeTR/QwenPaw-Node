# Message display

## Three collapse modes

Open "Message display" in This device settings to configure "Collapse assistant messages", which has three options:

| Option | Effect |
| --- | --- |
| Expand all | Thinking, tools and intermediate replies are grouped together and expanded by default; tap to collapse. The final reply always stays outside the group |
| Collapse process | Body text is shown message by message; consecutive thinking and tool entries merge into a group, whose body is still shown message by message outside the group |
| Collapse result | Except for the last body message, everything merges into a group, leaving only the last body message |

The default is "Collapse result", matching the behavior of the official QwenPaw web console. Ordinary turns without thinking or tools are shown message by message in every mode and do not create a group.

A collapsed group shows a single summary line reading "Done, N steps". N is the number of entries in the group, counting thinking, tool calls and intermediate replies, matching what is actually collapsed in the group.

Tap the line to expand and tap again to collapse. During generation the group expands automatically; after you collapse it manually, new steps still join the group but it does not force itself open again.

## Other display options

The same page also offers:

- **Show reasoning**: on by default; controls whether the model's thinking process is shown in the conversation; does not affect the model's actual reasoning.
- **Background task wrap-up marker**: hidden by default. When on, the task wrap-up information appended by the server is shown at the end of agent replies.
- **Show usage at the end of replies**: off by default. When on, the last message of each reply shows input and output tokens, the model used and the completion time; for detailed definitions see [Usage](usage.md).
- **Render Markdown in user messages** and **Render Markdown in assistant messages**: both on by default; when off, text is shown as-is and math is not typeset.
- **Message action row**: choose "Text" or "Icons", default Icons; the actions in the long-press menu always show text.

## Tool display

"Tool display" has two modes, applying to the chat page and the appearance guide sample:

| Option | Effect |
| --- | --- |
| Card view | Shows only the text part of tool output, without input parameters; tool cards are collapsed by default |
| Raw parameters | Expanded by default, showing input and output in full |

In raw parameters mode, a partial parameter summary is still shown when collapsed, making it easy to judge the current operation at a glance. In both modes, overly long output is truncated with "(Output truncated)" appended. The step summary and card title of the Shell tool prefer the command intent provided by the server, falling back to the first line of the command or the tool name when absent.

## Message width

Bubble width is fixed at 640dp (`MessageMaxWidth`) and does not change with the window or settings. The web console's "message width" is a page layout option and is not carried over to this app.

## Files delivered by the agent

When the agent sends you files, file cards are listed separately at the end of the turn, each row showing a thumbnail, file name, full path and "Sent", matching the QwenPaw web version. Images can be opened full screen with pinch-to-zoom. The same file sent repeatedly within one turn is listed only once.

File cards are not affected by the "Collapse assistant messages" setting and appear even when the process is collapsed. Non-image types show only the file name and path; the client does not download them on your behalf. To retrieve one, look in the server workspace directory at that path.

## Long messages

If a message you sent exceeds 6 lines or 420 characters, only the first few lines are shown by default, with "Show full text" at the end; after expanding, it can be collapsed again.

Assistant replies do not use this kind of folding. The body itself is the content to read, and folding would break the Markdown layout instead.
