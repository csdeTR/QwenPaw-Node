# FAQ

## Cannot connect

First check that the port is correct, then that the server is listening on an address the phone can reach. When it listens on `0.0.0.0` or a LAN IP, the phone can connect directly; when it only listens on `127.0.0.1`, it must be exposed through a reverse proxy or a tunnel, otherwise the phone cannot reach it.

If the instance has multiple addresses configured, tap "Verify connection" first. It tries them one by one in order and states in the result which one was ultimately used. If it says "fell back to …", the earlier addresses were unreachable at the time.

When only a domain name is entered, private addresses are tried over http and public domains over https. If the server can only be reached over http, write the address as `http://…`; if it asks you to switch to https, the address only accepts encrypted connections. With the wrong protocol, the symptom may look like a sign-in failure or missing endpoints rather than a connection failure, so check this first.

## The top bar says "Disconnected"

Tap that row to reconnect. The app also reloads by itself after the network recovers, so no restart is needed. If it still cannot connect for a long time, check whether the server is still running.

## Works at home but not when out

This usually means the LAN address works at home but not outside. Add a VPN or tunnel address for the outside case and select "Prefer on VPN" under "Usage timing"; the app will prefer it when a VPN is detected. When automatic switching by Wi-Fi name is not possible, you can also specify an address manually with "Choose address" on the "Edit instance" page.

## Scrolling is not smooth

Make sure you installed a release build. Debug builds run noticeably slower, and scrolling the same chat costs more than twice as much as in the release build; stutter in a debug build is expected.

## No microphone button

First check that the "Show voice button" switch under "This device → Voice" is on. It is on by default; if it was turned off, turn it back on. Whether the button appears has nothing to do with the transcription source or server availability.

## Tapping the microphone only shows a message

The dialog title states the reason, in two cases:

- **"Download the recognition model first"**: the current source is on-device recognition and the model has not been downloaded. Tap "Go to settings" and tap "Download" on the "Speech recognition model" row under "This device → Voice"; if you only need it temporarily, you can also switch "Transcription source" to server transcription. If you want to avoid the model entirely, install the `-no-sherpa` build instead.
- **Server unavailable**: when transcription is disabled or not configured, complete the transcription configuration on the server (the web console, or "Console → Global settings → Voice transcription" in this app), then return to the "Voice" page and tap "Check again". If the server version is too old, upgrade the server.

## No completion notifications

Completion reminders only cover chats you have entered: while such a chat is running, a persistent "Conversation "name" is replying" notification stays in the notification bar; when it finishes, the persistent entry is removed first and then "Conversation "name" finished" pops up. Make sure system notification permission is granted and "Reply finished" is on under "This device → Notifications and behavior"; if you have tapped "Stop listening" on that chat's persistent notification, this run will not remind you again, but entering the chat again starts the next run. After the app is force-stopped by the system, reminders cannot continue, and this client has no server push channel either.

## Cannot install on an emulator

Installers are split into eight packages by voice variant and CPU architecture; download the one matching your device. An x86_64 emulator needs the `x86_64` package, and an ARM64 device needs the `arm64-v8a` package; choose the standard build without a suffix if you need on-device recognition, or the `-no-sherpa` build if you only need server transcription. Installing the wrong architecture reports that installation is not possible.

## Images do not display

Images are read through the server's `files/preview` path, which requires the server to be able to access files in the working directory normally. External images are downloaded directly, which requires the phone to be able to reach their address.

## Cannot find the "Extensions" page

Server extension management is under "Console → Global settings → Extensions", with three tabs "Apps", "Plugins" and "Skills", and no Community. The "QwenPaw Node plugins" card on the Console home is a different, on-device plugin system with a different entry; see [QwenPaw Node plugins](plugins.md).

## What is the difference between QwenPaw Node plugins and server plugins

QwenPaw Node plugins are static web pages that run inside the client; they can add pages, receive chat code blocks and attachments, and save data through Bridge. Server plugins are managed by QwenPaw and provide server capabilities such as channels and model runtimes. The installers, permissions and data of the two systems are not interchangeable. Server plugins are managed under "Extensions → Plugins", and on-device plugins under "QwenPaw Node plugins".

## Mermaid diagrams show as source

Open "This device → Appearance" and make sure "Use WebView for chat content" is on. When it is off, Mermaid code blocks in chats show only their source to reduce memory use; a reply that is still generating also shows source temporarily and renders after it finishes. Rendering failures likewise keep the source and show a notice.
