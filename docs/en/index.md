---
layout: home

hero:
  name: QwenPaw Node
  text: A third-party Android client for QwenPaw
  tagline: Reach your instances anytime with a faster, more polished experience, so your AI assistant understands what you need and stays by your side.
  image:
    src: /logo.png
    alt: QwenPaw Node
  actions:
    - theme: brand
      text: Get started
      link: /en/guide
    - theme: alt
      text: Download
      link: https://github.com/csdeTR/QwenPaw-Node/releases
    - theme: alt
      text: GitHub
      link: https://github.com/csdeTR/QwenPaw-Node

features:
  - title: Chat and rendering
    details: SSE streaming, Markdown rendering, code block copying, LaTeX formulas and sub/superscripts; thinking, tool calls and intermediate replies can be collapsed in three modes.
  - title: Input
    details: Multi-select attachments, with image thumbnails in the composer and full preview; `/` slash commands, voice input, model switching, thinking effort adjustment and full-screen input.
  - title: Chat notifications
    details: While a chat you have entered is generating output, a persistent notification stays in the notification bar; when it finishes, a banner appears and tapping the notification returns to the chat.
  - title: Multiple instances and connection diagnostics
    details: Save multiple servers; a single instance can have several addresses and switch between them automatically based on the network; diagnostics test each address entry one by one and the report can be copied.
  - title: Workspace and terminal
    details: Browse, preview, download, upload and edit files; default terminal, Bridge relay and direct SSH; Git changes, staging, commits and history.
  - title: SSH tunnel
    details: Each server address can be direct or an SSH tunnel; the host fingerprint is confirmed on first use, a foreground service keeps the tunnel alive, and it reconnects automatically with backoff after a drop.
  - title: Plugins and extensions
    details: On-device plugins can add pages, receive chat code blocks and attachments, and save data through Bridge; the server Extensions page manages apps, plugins and skills.
---

## Interface preview

The screenshots below show the most commonly used screens.

| Screen | Screen | Screen |
| --- | --- | --- |
| <img src="../images/readme/home.png" width="200" alt="Home"><br><sub>Home</sub> | <img src="../images/readme/chats.png" width="200" alt="Chat list"><br><sub>Chat list</sub> | <img src="../images/readme/chat.png" width="200" alt="Conversation"><br><sub>Conversation</sub> |
| <img src="../images/readme/agents.png" width="200" alt="Agents"><br><sub>Agents</sub> | <img src="../images/readme/console.png" width="200" alt="Console"><br><sub>Console</sub> | <img src="../images/readme/models.png" width="200" alt="Models and providers"><br><sub>Models and providers</sub> |
| <img src="../images/readme/git.png" width="200" alt="Git"><br><sub>Git</sub> | <img src="../images/readme/terminal.png" width="200" alt="Terminal"><br><sub>Terminal</sub> | <img src="../images/readme/usage.png" width="200" alt="Usage"><br><sub>Usage</sub> |

## Chat demo

![Chat feature demo](../media/chat-demo.gif)

Chat feature demo (2× speed, about 25 seconds). Left: web console. Right: QwenPaw Node.

## Related links

- [User guide](/en/guide): step-by-step coverage from the first connection to every feature.
- [Gitee releases](https://gitee.com/csdetr/QwenPaw-Node/releases): installers from the same release batch as GitHub Releases.
- [Changelog](https://github.com/csdeTR/QwenPaw-Node/blob/master/CHANGELOG.md): what changed in each version.

This is an unofficial project, independently developed by a third party and not affiliated with the QwenPaw development team. The QwenPaw name and logo belong to their respective owners and are used here for identification only.
