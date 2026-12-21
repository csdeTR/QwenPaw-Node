# 本地持久化

本地只有两张表，结构都很轻：

- `drafts`：每个 `(实例, 会话)` 组合存一条草稿，写入带 400ms 防抖。
  防抖是为了避免每次按键都写磁盘，同时保证用户切走时草稿不丢。
- `cached_messages`：用于离线查看历史。

智能体本地展示数据（头像、背景、取景、不透明度、模糊与进入对话设置）由 `AgentPresentationStore` 保存在 `qwenpaw_ui` 的 `agent_presentations_2_0` 与 `filesDir/agent_presentation/`，键为 `instanceId|agentId`，新图片文件名含实例哈希；旧 `agent_presentations_1_0` 首次读取时迁移到当前活动实例，删除实例时清理对应记录与文件。

**服务端自己保存会话上下文**，客户端发消息时只传 `session_id`，不传历史。
因此本地不需要消息同步、冲突合并、增量对账这一整套机制。
这也是本项目能保持较小体量的主要原因之一。
