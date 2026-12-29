# Voice input

Voice has two transcription sources: **on-device recognition** runs on the phone and is fully offline; **server transcription** uploads the recording to the connected QwenPaw server and requires a network connection and transcription configured on the server.

## First confirm which build is installed

Each release has two installers, and the only difference is whether the file name contains `-no-sherpa`:

- **Standard build** (file name without `-no-sherpa`): both sources are available, and you can switch between "On-device recognition" and "Server transcription" in This device settings; **on-device recognition is the default**. The size is about 31–55 MB, depending on architecture.
- **`-no-sherpa` build** (file name contains `no-sherpa`): server transcription only, no source option in This device settings, and no recognition model to download. About 16–19 MB.

Both builds share the same package name and can upgrade over each other while keeping connections, fonts and settings; however, both cannot be installed at the same time.

## Transcription source

Switch it on the "Transcription source" row under "This device → Voice". In the standard build the first use is on-device recognition:

- **On-device recognition**: recognition happens on the phone, audio does not leave the phone, and no network is needed. Before the first use, download the recognition model: the "Speech recognition model" row below shows "Not downloaded; on-device recognition unavailable"; tap "Download" on the right, about 150 MB, one-time download. Before it is downloaded, tapping the microphone does not start recording and instead shows "Download the recognition model first".
- **Server transcription**: audio is uploaded to the server. A "Server transcription" row below this option shows whether it is currently available, and "Check again" on the right refreshes immediately after the server configuration changes, without restarting the app.

The `-no-sherpa` build only has server transcription; This device settings shows no source option and no model row, keeping only the server status row.

## The server must have transcription configured first

This step is only needed when server transcription is selected. The "Server transcription" row has five possible outcomes:

- **Server transcription ready**: recording and transcription can be used.
- **Transcription service not checked yet**: just connected or just switched over, no result yet; wait or tap "Check again".
- **Voice transcription disabled on server**: the server has turned the feature off.
- **Server transcription not configured**: the feature is enabled but no usable provider is selected, or local transcription is missing dependencies.
- **Current server version does not support voice transcription**: the server version is too old.

Configuration is done in the server's settings and cannot be changed on the phone. When unavailable, the microphone is still shown; tapping it only explains the reason and does not start recording, avoiding recording a segment only to wait for a failed upload. Since 2.3.1, local Whisper is provided by a server plugin; the capability card shows states such as plugin not installed, disabled, installing, missing dependencies, failed to load or ready, and offers "Install plugin", "Enable plugin" or "Recheck" according to the state; installation is an async task and the status refreshes automatically afterwards.

## When the microphone button is shown

The "Show voice button" switch is on by default. Whether the microphone appears **depends only on this switch**, not on the transcription source or server availability.

When transcription is unavailable, the button is still shown, just lighter in color; tapping it gives the explanations listed above. If you choose "Turn off" in the explanation, the app asks again whether to hide the voice button as well: "Not this time" and "Never show again" are two different things.

## Two trigger methods

Two trigger methods can be selected in This device settings:

- **Tap to start** (default): tap the microphone to start recording, and tap again to stop and transcribe.
- **Hold to talk**: hold to record continuously, and release to stop and transcribe. Moving your finger on the screen during the hold does not interrupt recording; as long as you do not leave the screen, recording continues.

When on-device recognition is selected and "Tap to start" is used, a "Stop automatically when done" switch appears below (on by default). When on, a short pause ends recording automatically without tapping the microphone again; when off, tap again to end.

A single recording lasts at most 90 seconds and ends automatically at the limit. During recording the overlay shows the elapsed time. On-device recognition shows recognized text in the overlay as you speak; server transcription shows "Transcribing" after the recording ends until the server returns the full text.

## Where the transcription goes

The recognized text is inserted into the composer and is **not sent automatically**; you can edit it before sending. If the composer already contains text, the result is appended after it and does not overwrite what you have typed.

## Choosing between the two sources

On-device recognition makes the build larger: the standard build is about 31–55 MB depending on architecture, about 41.1 MB for arm64, of which about 22.4 MB is the recognition engine's native library; the benefit is that it works offline, does not depend on server configuration, and shows text as you speak. Server transcription makes the build about 16–19 MB, but it requires a network connection, transcription configured on the server, and offers no live captions. Choose one according to your device and network conditions.
