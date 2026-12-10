package io.qwenpaw.node.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.terminal.SshProfileStore
import io.qwenpaw.node.ui.common.LocalSuppressWebEntryDialog
import io.qwenpaw.node.ui.design.QwenFieldHeader
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.settings.AddressEditPage
import io.qwenpaw.node.ui.settings.AddressEntryListSection
import io.qwenpaw.node.ui.settings.AddressVerifyOutcome
import io.qwenpaw.node.ui.settings.AddMode
import io.qwenpaw.node.ui.settings.rememberAddressEntrySectionState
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
    initialDiagnosticsOpen: Boolean = false,
    pagePadding: Int = 16,
    cardRadius: Int = 16,
) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(
            mode = ThemeMode.LIGHT,
            pagePadding = pagePadding.dp,
            cardRadius = cardRadius.dp,
        ) {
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
                cardRadius = cardRadius,
                onCardRadius = {},
                onUseMiSans = {},
                onCompactList = {},
                onKeepScreenOn = {},
                initialPage = page,
                initialAdding = initialAdding,
                initialAddMode = initialAddMode,
                initialEditing = initialEditing,
                initialDiagnosticsOpen = initialDiagnosticsOpen,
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
@Preview(name = "Settings corner 0 360", widthDp = 360, heightDp = 1400, showBackground = true)
@Composable
fun SettingsCardRadiusZeroPreview() {
    SettingsShell(SettingsPage.APPEARANCE, cardRadius = 0)
}

@PreviewTest
@Preview(name = "Settings corner 28 360", widthDp = 360, heightDp = 1400, showBackground = true)
@Composable
fun SettingsCardRadiusFullPreview() {
    SettingsShell(SettingsPage.APPEARANCE, cardRadius = 28)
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
    addresses = listOf(
        AddressEntry(url = "https://10.10.0.211:8088", alias = "本地"),
        AddressEntry(
            type = AddressType.SSH,
            alias = "公网隧道",
            tunnel = SshTunnelSpec(
                host = "ssh.example.com",
                user = "qwen",
                auth = io.qwenpaw.node.data.terminal.SshAuthType.PASSWORD,
            ),
        ),
    ),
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
@Preview(name = "Settings edit 360", widthDp = 360, heightDp = 1400, showBackground = true)
@Composable
fun SettingsEditPreview() {
    SettingsShell(initialEditing = previewEditInstance)
}

@PreviewTest
@Preview(name = "Diagnostics overlay 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun DiagnosticsOverlayPreview() {
    SettingsShell(
        initialEditing = previewEditInstance,
        initialDiagnosticsOpen = true,
    )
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
@Preview(name = "Ssh keys 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun SshKeysPreview() {
    val context = LocalContext.current
    val resources = context.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    val store = remember { io.qwenpaw.node.data.terminal.SshKeyStore(context) }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) {
            io.qwenpaw.node.ui.settings.SshKeysScreen(store = store, onBack = {})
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
    val keyStore = remember { io.qwenpaw.node.data.terminal.SshKeyStore(context) }
    CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
        QwenPawTheme(mode = ThemeMode.LIGHT) {
            SshProfileScreen(
                store = store,
                instanceId = "preview-ssh",
                keyStore = keyStore,
                onBack = {},
            )
        }
    }
}

@PreviewTest
@Preview(name = "Address details direct 360", widthDp = 360, heightDp = 1200, showBackground = true)
@Composable
fun AddressDetailsDirectPreview() {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AddressEditPage(
            initial = AddressEntry(url = "https://10.10.0.211:8088", alias = "局域网"),
            index = 0,
            currentKind = "WiFi",
            currentSsid = null,
            onDiscard = {},
            onSave = {},
            onOpenKeyLibrary = {},
        )
    }
}

@PreviewTest
@Preview(name = "Address details ssh 360", widthDp = 360, heightDp = 1500, showBackground = true)
@Composable
fun AddressDetailsSshPreview() {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        AddressEditPage(
            initial = AddressEntry(
                type = AddressType.SSH,
                alias = "公网隧道",
                tunnel = SshTunnelSpec(
                    host = "ssh.example.com",
                    user = "qwen",
                    auth = io.qwenpaw.node.data.terminal.SshAuthType.KEY,
                ),
            ),
            index = 1,
            currentKind = "WiFi",
            currentSsid = null,
            onDiscard = {},
            onSave = {},
            onOpenKeyLibrary = {},
            onVerifyEntry = {
                AddressVerifyOutcome(
                    ok = true,
                    message = "连接正常，服务端 2.3.0.post1，配套插件 1.0.0",
                )
            },
        )
    }
}

@PreviewTest
@Preview(name = "Address list 360", widthDp = 360, heightDp = 440, showBackground = true)
@Composable
fun AddressListPreview() {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AddressEntryListSection(
                entries = listOf(
                    AddressEntry(url = "https://10.10.0.211:8088", alias = "局域网"),
                    AddressEntry(
                        type = AddressType.SSH,
                        alias = "公网隧道",
                        tunnel = SshTunnelSpec(host = "ssh.example.com", user = "qwen"),
                    ),
                ),
                onChange = {},
                state = rememberAddressEntrySectionState(),
            )
        }
    }
}
