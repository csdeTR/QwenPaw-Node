package io.qwenpaw.node.ui.chat

/** 用户头像最终显示的来源。 */
enum class UserAvatarSource {
    /** 用户在本机选的图片，存在 `filesDir/avatars/user.*`。 */
    LOCAL,

    /** QwenPaw 服务端网页端设置的头像，缓存到 `filesDir/server-avatar/`。 */
    SERVER,

    /** 两者都没有（或服务端头像被关掉）时回落成昵称首字。 */
    INITIAL,
}

/**
 * 决定用户头像显示哪一张。
 *
 * 开关打开时服务端头像优先，即使本机也设过头像；开关关闭时才回落到本机。
 * 没有本机头像时开关不显示，直接使用服务端图片。
 */
fun resolveUserAvatar(
    hasLocal: Boolean,
    serverEnabled: Boolean,
    hasServerImage: Boolean,
): UserAvatarSource = when {
    serverEnabled && hasServerImage -> UserAvatarSource.SERVER
    hasLocal -> UserAvatarSource.LOCAL
    else -> UserAvatarSource.INITIAL
}