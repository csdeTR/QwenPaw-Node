package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.ui.navigation.SettingsOpen

/**
 * 路由参数到设置子页的映射。
 *
 * 只映射设置一级列表里真有的子页；`ABOUT`/`PROFILE`/`SERVER`/`MESSAGES`/
 * `APPEARANCE_PREVIEW` 仍走各自的一次性标志（它们的来源页与返回语义不同），
 * 因此这里返回 null 时不会把页面拉回一级列表以外的位置。
 */
internal fun SettingsOpen.toSettingsPage(): SettingsPage? = when (this) {
    SettingsOpen.TRUSTED -> SettingsPage.TRUSTED
    SettingsOpen.APPEARANCE -> SettingsPage.APPEARANCE
    SettingsOpen.VOICE -> SettingsPage.VOICE
    SettingsOpen.BEHAVIOR -> SettingsPage.BEHAVIOR
    SettingsOpen.LOGS -> SettingsPage.LOGS
    SettingsOpen.LANGUAGE -> SettingsPage.LANGUAGE
    SettingsOpen.PROFILE,
    SettingsOpen.SERVER,
    SettingsOpen.ABOUT,
    SettingsOpen.MESSAGES,
    SettingsOpen.APPEARANCE_PREVIEW -> null
}
