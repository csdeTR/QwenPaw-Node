package io.qwenpaw.node.preview

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.VerifyResult
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.terminal.SshProfileStore
import io.qwenpaw.node.ui.common.LocalSuppressWebEntryDialog
import io.qwenpaw.node.ui.design.QwenFieldHeader
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.settings.AddMode
import io.qwenpaw.node.ui.settings.InstanceSubPage
import io.qwenpaw.node.ui.settings.ProxyAuthScreen
import io.qwenpaw.node.ui.settings.SettingsPage
import io.qwenpaw.node.ui.settings.SettingsScreen
import io.qwenpaw.node.ui.settings.SshProfileScreen
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

@Composable
private fun SettingsShell(
    page: SettingsPage = SettingsPage.MAIN,
    initialAdding: Boolean = false,
    initialAddMode: AddMode? = null,
    initialEditing: InstanceConfig? = null,
    pagePadding: Int = 16,
) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT, pagePadding = pagePadding.dp) {
            SettingsScreen(
                instances = emptyList(),
                activeId = null,
                themeMode = ThemeMode.LIGHT,
                uiScale = 1f,
                chatScale = 1f,
                useMiSans = false,
                compactList = false,
                keepScreenOn = false,
                appVersion = "1.0.2",
                onBack = {},
                onSwitch = {},
                onRemove = {},
                onPickAgent = {},
                onAdd = { _, _ -> },
                onVerifyHosts = { _, _, _, _, _ ->
                    VerifyResult(baseUrl = "", version = "2.3.0", needsLogin = false)
                },
                onThemeMode = {},
                onUiScale = {},
                onChatScale = {},
                onPagePadding = {},
                onUseMiSans = {},
                onCompactList = {},
                onKeepScreenOn = {},
                initialPage = page,
                initialAdding = initialAdding,
                initialAddMode = initialAddMode,
                initialEditing = initialEditing,
            )
        }
    }
}

@PreviewTest
@Preview(name = "Instance subpage 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun InstanceSubPagePreview() {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) {
            InstanceSubPage(subtitle = "反向代理认证", onBack = {}) {
                QwenFieldHeader(label = "用户名")
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                QwenFieldHeader(label = "密码")
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@PreviewTest
@Preview(name = "Settings main 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsMainPreview() {
    SettingsShell(SettingsPage.MAIN)
}

@PreviewTest
@Preview(name = "Settings appearance 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsAppearancePreview() {
    SettingsShell(SettingsPage.APPEARANCE)
}

@PreviewTest
@Preview(name = "Settings appearance full 360", widthDp = 360, heightDp = 2000, showBackground = true)
@Composable
fun SettingsAppearanceFullPreview() {
    SettingsShell(SettingsPage.APPEARANCE)
}

@PreviewTest
@Preview(name = "Settings margin 0 360", widthDp = 360, heightDp = 1400, showBackground = true)
@Composable
fun SettingsPagePaddingZeroPreview() {
    SettingsShell(SettingsPage.APPEARANCE, pagePadding = 0)
}

@PreviewTest
@Preview(name = "Settings margin 32 360", widthDp = 360, heightDp = 1400, showBackground = true)
@Composable
fun SettingsPagePaddingWidePreview() {
    SettingsShell(SettingsPage.APPEARANCE, pagePadding = 32)
}

@PreviewTest
@Preview(name = "Settings voice 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsVoicePreview() {
    SettingsShell(SettingsPage.VOICE)
}

@PreviewTest
@Preview(name = "Settings language 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsLanguagePreview() {
    SettingsShell(SettingsPage.LANGUAGE)
}

@PreviewTest
@Preview(name = "Settings trusted 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsTrustedPreview() {
    SettingsShell(SettingsPage.TRUSTED)
}

@PreviewTest
@Preview(name = "Settings server 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsServerPreview() {
    SettingsShell(SettingsPage.SERVER)
}

@PreviewTest
@Preview(name = "Settings profile 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsProfilePreview() {
    SettingsShell(SettingsPage.PROFILE)
}

@PreviewTest
@Preview(name = "Settings messages 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsMessagesPreview() {
    SettingsShell(SettingsPage.MESSAGES)
}

@PreviewTest
@Preview(name = "Settings behavior 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsBehaviorPreview() {
    SettingsShell(SettingsPage.BEHAVIOR)
}

@PreviewTest
@Preview(name = "Settings logs 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsLogsPreview() {
    SettingsShell(SettingsPage.LOGS)
}

@PreviewTest
@Preview(name = "Settings about 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsAboutPreview() {
    SettingsShell(SettingsPage.ABOUT)
}

@PreviewTest
@Preview(name = "Settings about credits 360", widthDp = 360, heightDp = 1400, showBackground = true)
@Composable
fun SettingsAboutCreditsPreview() {
    SettingsShell(SettingsPage.ABOUT)
}

@PreviewTest
@Preview(name = "Settings appearance preview 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsAppearancePreviewPage() {
    SettingsShell(SettingsPage.APPEARANCE_PREVIEW)
}

private val previewEditInstance = InstanceConfig(
    id = "preview-instance",
    name = "本地测试",
    agentId = "default",
    addresses = listOf(AddressEntry(url = "https://10.10.0.211:8088", alias = "本地")),
)

@PreviewTest
@Preview(name = "Settings add mode 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsAddModePreview() {
    SettingsShell(initialAdding = true)
}

@PreviewTest
@Preview(name = "Settings add form 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsAddFormPreview() {
    SettingsShell(initialAdding = true, initialAddMode = AddMode.FORM)
}

@PreviewTest
@Preview(name = "Settings add wizard 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsAddWizardPreview() {
    SettingsShell(initialAdding = true, initialAddMode = AddMode.WIZARD)
}

@PreviewTest
@Preview(name = "Settings edit 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SettingsEditPreview() {
    SettingsShell(initialEditing = previewEditInstance)
}

@PreviewTest
@Preview(name = "Proxy auth 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun ProxyAuthPreview() {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) {
            ProxyAuthScreen(
                initialUser = "proxy-user",
                onBack = {},
                applyWindowInsets = false,
                onSave = { _, _ -> },
            )
        }
    }
}

@PreviewTest
@Preview(name = "Ssh profile 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SshProfilePreview() {
    val context = LocalContext.current
    val resources = context.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    val store = remember { SshProfileStore(context) }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) {
            SshProfileScreen(store = store, instanceId = "preview-ssh", onBack = {})
        }
    }
}
