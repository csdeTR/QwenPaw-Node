# 全体のレイヤー構成

```
MainActivity ──> AppViewModel ──> InstanceRepository ──> InstanceStore + QwenPawApi
     │                                                            │
     └──> ChatViewModel ──> ChatStreamClient ──> SseReader ──> ChatEventParser
                  │                                                  │
                  │                                    StreamAccumulator
                  │                                                  │
                  └──> AppDatabase (Room: drafts / cached_messages / pending_sends) ─┘
```

依存関係は**手動で組み立て**ており、依存性注入フレームワークは導入していません。`QwenPawApp` は `onCreate` で 26 個のアプリケーションレベルの依存関係を一度に生成します。代表的なインスタンスには `QwenPawApi`、`ChatStreamClient`、`ToolStreamClient`、`AppDatabase`、`InstanceRepository`、`NetworkMonitor`、`AvatarStore`、`ServerAvatarClient`、`ChatIconStore`、`FontManager`、`MermaidRenderer`、`PluginProbe`、`TranscriptionProbe`、`DownloadClient`、アプリ内プラグインの 7 コンポーネント（`PluginStore`、`PluginRegistry`、`PluginDataStore`、`PluginSourceStore`、`PluginInstaller`、`PluginIndexClient`、`PluginPayloadHolder`）、`LocalAsr`、`TerminalViewModel`、`AddressTunnelGateway`、`ChatOutputMonitor`、`TunnelIdleReminder` が含まれます。`MainActivity` の ViewModel ファクトリが `QwenPawApp` からこれらのインスタンスを取得し、`AppViewModel` と `ChatViewModel` を組み立てます。

Hilt ではなく手動組み立てを選んだ理由は、レイヤーが 2 層（Application → ViewModel）しかなく、依存関係をコンストラクタで明示的に渡すため、コンパイル時にアノテーションプロセッサが不要だからです。代償として、依存関係はすでに 26 個あり、生成順序とオプション依存（たとえば `tunnelGateway` を `InstanceRepository` へ設定する処理）を `QwenPawApp` で手動管理する必要があります。
