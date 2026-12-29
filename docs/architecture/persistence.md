# 本地持久化

Room 数据库 `qwenpaw-node.db` 当前版本为 3，共有三张表：

- `drafts`：每个 `(实例, 会话)` 组合存一条草稿，主键为 `instanceId:chatId`，写入带 400ms 防抖。防抖是为了避免每次按键都写磁盘，同时保证用户切走时草稿不丢。
- `cached_messages`：用于离线查看历史，主键为 `(instanceId, chatId, id)`。写入时按会话整体替换，避免本地回显 id 与服务端 id 不同导致重复气泡。
- `pending_sends`：网络不可用或请求明确未发出时暂存的纯文本待发消息，主键为 `(instanceId, agentId, chatId)`；`chatId` 为空串表示尚未创建的新对话，附件不进入离线队列。

迁移记录：v1→v2 重建 `cached_messages`，主键由 `id` 改为 `(instanceId, chatId, id)`；v2→v3 新增 `pending_sends`，即当前版本。

智能体本地展示数据（头像、背景、取景、不透明度、模糊与进入对话设置）由 `AgentPresentationStore` 保存在 `qwenpaw_ui` 的 `agent_presentations_2_0` 与 `filesDir/agent_presentation/`，键为 `instanceId|agentId`，新图片文件名含实例哈希；旧 `agent_presentations_1_0` 首次读取时迁移到当前活动实例，删除实例时清理对应记录与文件。

**服务端自己保存会话上下文**，客户端发消息时只传 `session_id`，不传历史。
因此本地不需要消息同步、冲突合并、增量对账这一整套机制。
这也是本项目能保持较小体量的主要原因之一。

## 端内插件

端内插件的数据都在 `filesDir` 下，不写入 Room：

- `local-plugins/`：插件包目录与 `registry.json`，安装时先写 `.staging` 再原子替换。
- `local-plugins/data/`：每插件 1 MB 上限的 JSON 键值存储。
- 插件市场来源保存在 SharedPreferences；官方来源由 `PluginSourceStore.ensureOfficial` 维护，用户来源可增删与排序。
- 插件自身的大型导入/导出数据不落本地，通过 QwenPaw Node Bridge 的 `plugin_data` 端点保存到服务端。
