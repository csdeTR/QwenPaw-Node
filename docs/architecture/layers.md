# 整体分层

```
MainActivity ──> AppViewModel ──> InstanceRepository ──> InstanceStore + QwenPawApi
     │                                                            │
     └──> ChatViewModel ──> ChatStreamClient ──> SseReader ──> ChatEventParser
                  │                                                  │
                  │                                    StreamAccumulator
                  │                                                  │
                  └──> AppDatabase (Room: drafts / cached_messages) ─┘
```

依赖采用**手工装配**，没有引入依赖注入框架。所有单例在 `QwenPawApp.onCreate` 中一次性创建
（`QwenPawApi`、`ChatStreamClient`、`AppDatabase`、`NetworkMonitor`、`AvatarStore`、
`InstanceRepository`、`FontManager`），再由 `MainActivity` 传给各个 `ViewModel`。

选择手工装配而非 Hilt 的理由是本项目的依赖图规模很小：需要注入的对象不足十个，
层次也只有两层。引入注解处理器会同时增加编译期开销与调试时的间接性，
而这个规模的项目用构造函数传参已经足够清晰。
