# Limits

The following capabilities are not provided or only partially supported by this client; knowing this in advance saves futile searching.

- **Server management features**: in-depth management items such as security rule JSON editing are not provided; use the QwenPaw web console instead. Agent configuration and skill management are available on the phone, and server backend logs can be viewed under "Console → Global settings → Debug". "Runtime logs" in This device settings records client-side events on this device, not server logs.
- **Offline automatic resend is limited to plain text that was clearly never sent**: drafts are kept while offline, and the interface also shows a failure notice; plain-text messages that fail before a connection is established (no network, DNS failure, connection refused) are marked "Waiting for network", and when the network recovers or the app returns to the foreground you are prompted to send or discard them. Failures with attachments, timeouts or an error already returned by the server are not automatically queued and still require tapping "Retry".
- **Mermaid rendering depends on WebView**: an offscreen WebView is created only the first time a Mermaid code block in a chat is rendered; after turning off "Use WebView for chat content", diagrams are shown as source.
- **Real-time push**: approval status relies on polling every 2.5 seconds, so there can be a delay of a little over two seconds.
- **Time to first token**: the QwenPaw server does not provide this metric.
- **Community features**: the [QwenPaw community](https://platform.agentscope.io/community) is already well optimized for portrait browsing, so a browser is enough; this client does not reimplement it; "Extensions" in the Console keeps only the Apps, Plugins and Skills tabs.

The reasoning behind these trade-offs is recorded in the "Known trade-offs" section of [protocol.md](https://github.com/csdeTR/QwenPaw-Node/blob/master/docs/protocol.md).
