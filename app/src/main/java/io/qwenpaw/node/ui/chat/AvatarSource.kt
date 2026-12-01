package io.qwenpaw.node.ui.chat

/** 用户头像最终显示的来源。 */
enum class UserAvatarSource {
    /** 用户在本机选的图片，存在 `filesDir/avatars/user.*`。 */
    LOCAL,

    /** QwenPaw 服务端网页端设置的头像，缓存到 `filesDir/server-avatar/`。 */
    SERVER,

    /** 两者都没有时回落成昵称首字。 */
    INITIAL,
}

/**
 * 决定用户头像显示哪一张。
 *
 * 服务端有图且（开关打开，或本机压根没有头像）时用服务端图；
 * 开关只在「本机也设过头像」时才有选择意义：关掉表示优先本机图。
 * 本机没图时开关不渲染，此时服务端图直接生效。
 */
fun resolveUserAvatar(
    hasLocal: Boolean,
    serverEnabled: Boolean,
    hasServerImage: Boolean,
): UserAvatarSource = when {
    hasServerImage && (serverEnabled || !hasLocal) -> UserAvatarSource.SERVER
    hasLocal -> UserAvatarSource.LOCAL
    else -> UserAvatarSource.INITIAL
}

/**
 * 从来源判定得到实际要加载的文件。
 *
 * 服务端缓存文件解码失败（损坏、格式不支持）时回退本机图，而不是首字；
 * 本机图再失败才交给调用方显示首字。
 */
fun chooseAvatarFile(
    source: UserAvatarSource,
    local: java.io.File?,
    server: java.io.File?,
    serverFailed: Boolean,
): java.io.File? = when (source) {
    UserAvatarSource.LOCAL -> local
    UserAvatarSource.SERVER -> if (serverFailed) local else server
    UserAvatarSource.INITIAL -> null
}
