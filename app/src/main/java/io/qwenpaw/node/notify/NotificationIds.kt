package io.qwenpaw.node.notify

/**
 * 全应用通知 ID 的唯一分配表。
 *
 * 历史上聊天、终端与 SSH 各自在类里写常量，`1003` 与 `1004` 被两处同时使用：
 * 停掉终端会把聊天审批通知一起撤掉。静态通知统一放在 `1001..1006`，
 * 按对话区分的监控通知单独使用高位区间，两者不重叠。
 */
object NotificationIds {

    const val CHAT_DONE = 1001
    const val CHAT_APPROVAL = 1002
    const val CHAT_INBOX = 1003
    const val TERMINAL_SESSION = 1004
    const val SSH_TUNNEL = 1005
    const val SSH_IDLE = 1006

    /** 静态通知的完整清单，供唯一性与区间测试使用。 */
    val staticIds: List<Int> = listOf(
        CHAT_DONE,
        CHAT_APPROVAL,
        CHAT_INBOX,
        TERMINAL_SESSION,
        SSH_TUNNEL,
        SSH_IDLE,
    )

    /** 对话监控通知的起始值；每对话取 24 位哈希。 */
    const val CHAT_MONITOR_BASE = 20_000

    /** 「已完成」通知相对运行中通知的固定偏移。 */
    const val CHAT_MONITOR_DONE_OFFSET = 0x0100_0000

    /** 对话监控通知区间的上界（运行中；完成通知再加 [CHAT_MONITOR_DONE_OFFSET]）。 */
    const val CHAT_MONITOR_END = CHAT_MONITOR_BASE + 0x00FF_FFFF
}
