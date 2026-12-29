# Fonts and appearance

## Text size and page layout

Open "Appearance" in This device settings to see four sliders:

- **Interface text size**: affects titles, buttons, list items and other interface elements, from 75% to 160%.
- **Chat text size**: adjusts only the chat body text and can be enlarged separately, from 60% to 220%.
- **Page margin**: 0–32dp, default 16dp; 0 means full width. Affects page content only; a few immersive or fixed-margin pages are exempt; tap "View list of pages not using the page margin" to confirm.
- **Card corner radius**: 0–28dp, default 16dp; 0 means square corners. Affects page-level cards only.

Each slider has a "Reset" button on its right, and changes take effect immediately. When you increase the chat text size, the top bar and composer keep their original size and do not grow.

Interface text size applies to the whole typographic system: large headings, body text, button labels and small list text all scale together, and the model name, skill descriptions and home greeting in the composer are converted at the same ratio. After enlarging, buttons and the search box grow naturally with the text; when the text size is large, the two main buttons on Home switch to a vertical layout so labels do not wrap inside the buttons. Tool parameters and output in the chat body scale with the chat text size, while tool card titles and other interface elements scale with the interface text size.

There is a "Preview" button to the right of "Chat text size". Tapping it opens a sample chat page containing a user bubble, an assistant bubble, a formula and code, so you can see the actual result at different sizes. The user avatar in the sample messages uses the currently effective avatar and nickname, falling back to the first character of the nickname only when there is no avatar. At the bottom of the preview, where the composer normally is, a text-size slider lets you adjust the size; the value is written back to settings in sync. The note on the preview page reads "Affects chat text only. The top bar and composer keep their size." The "Reset" button to the left of "Preview" restores the chat text size to 100%.

## MiSans font

Open "Appearance" in This device settings to find "Force MiSans font". The switch is off by default; when on, you can choose between two sources:

- **Font pack**: tap to download an approximately 20 MB font pack and use it. Until the download finishes, the interface keeps the system default font.
- **System**: use the MiSans already preinstalled on HyperOS directly, with no second download and no app storage. If the system does not have the font, the interface keeps the system default font and shows a notice.

After customizing the system font, rich text, formulas and interface text in chats may show missing glyphs or inconsistent shapes. With MiSans enabled, all of this content uses the same glyph set. The MiSans settings section itself always uses the system default font, so even if other pages show boxes because of missing glyphs, you can still read it and turn the font off.

The font copyright belongs to Xiaomi Technology Co., Ltd. and is governed by the MiSans license. The app does not bundle font files in the installer; the font pack is downloaded from the project's font distribution address only when the user taps to download, while the system source reads files already on the device.

## Other appearance options

- **Dark mode**: follows the system by default; you can also switch it manually in This device settings.
- **Lock portrait**: off by default; when on, the interface stays in portrait, and when off it follows the system orientation.
- **Use WebView for chat content**: on by default, used for Mermaid and other diagram previews. When off, diagrams in chats show their source instead, reducing memory use; plugin pages are unaffected.
- **Run appearance setup again**: re-enters the three-step appearance and display guide with the current settings carried in; adjustments take effect immediately.

"Compact chat list" and "Keep screen on while generating" now live under "This device → Notifications and behavior".

## Page structure of This device

"This device" is a first-level list arranged in four sections. The card at the top has three entries: "Home display", "Bottom bar" and "Server"; below it are three groups in order: "Profile and appearance", "This phone" and "About". "Profile and appearance" contains My profile, Appearance and Message display; "This phone" contains Interface language, Voice, Notifications and behavior, Runtime logs and SSH key store; "About" contains only About.

The subtitle on the right of each row states the current status, so you can confirm it without opening the row. Tapping a row opens a subpage; the back button in the top left or the system back key returns to the list, one level at a time. For the full description, see [This device](console.md#this-device).

## Avatars

Open "My profile" in This device settings to choose images separately for "My avatar" and "Default agent avatar". "Default agent avatar" applies only when an agent has not set an avatar through "Edit profile and background".

- After selecting a static image you enter a crop page: pinch to zoom, drag with one finger; the white square is the final display area; tap "Save" in the top right. The image is compressed to 500×500 and takes very little space.
- Selecting an animated GIF does not open the crop page; it is saved directly. The avatar loops at its original frame rate. GIFs are not cropped or scaled, so use a square GIF no larger than 500 pixels per side; otherwise the edges are cropped in a circle.
- When no avatar is set, the avatar position shows the first character of the nickname on a colored circle; the same name always gets the same color.
- Tap "Remove" to restore the initial-letter circle. Local avatars stay on the phone; they are never uploaded or synced with the instance.

## Using the QwenPaw server avatar

If you have set an avatar on the web, the client can display the same image:

- **When there is no local avatar, the server avatar is used directly.** No switch is shown; it appears whenever the server has an avatar.
- **The "Use QwenPaw server avatar" switch appears only after a local avatar has been set, and is off by default.** When on, the server avatar takes priority over the local avatar; when off, the local avatar is shown.
- **Server avatars can be uploaded, cleared and switched among history.** The "Server avatar" row shows whether one has been read; "Upload" on the right lets you pick an image from the gallery (up to 2 MB), which is selected automatically after a successful upload; when an avatar exists, "Clear" is offered, and "Avatar history" below lets you pick a previously used image.

The server avatar is cached on the phone, so the last image still appears on cold start and when offline. It is used only for your own avatar; agent avatars are still set separately on the phone.

## My nickname

"My profile" also contains "My nickname", which appears at the top of every message you send.

The default is "Me". After you change it, the new name takes effect immediately; return to a chat and the headers of historical messages will have changed too. Leaving the input empty restores the default "Me". Input is saved character by character; no extra confirmation or focus loss is needed.

## Runtime logs

Open "Runtime logs" in This device settings. It is off by default.

When enabled, the app records events during the current run: network requests, chat stream setup and interruption, interface operations, storage reads and writes, and recording transcription. When disabled, nothing new is written; existing records are kept and can still be viewed and shared.

- **Categories**: keep only the categories you care about; when troubleshooting connection issues, turning off the others removes a lot of noise.
- **View runtime logs**: shows time, category, source and content entry by entry; "Import" and "Export" are available at the top, and importing replaces what is currently shown.
- **Share runtime logs**: sends them to other apps through the system share sheet, convenient when reporting an issue.

This records **client events on the phone**, separately from QwenPaw server logs. Server backend logs are viewed under "Console → Global settings → Debug". Tokens in logs are replaced with asterisks before being written.
