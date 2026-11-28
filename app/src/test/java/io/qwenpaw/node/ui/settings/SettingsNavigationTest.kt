package io.qwenpaw.node.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsNavigationTest {

    @Test
    fun topLevelSectionsReturnToMain() {
        listOf(
            SettingsPage.SERVER,
            SettingsPage.PROFILE,
            SettingsPage.APPEARANCE,
            SettingsPage.MESSAGES,
            SettingsPage.VOICE,
            SettingsPage.BEHAVIOR,
            SettingsPage.LOGS,
            SettingsPage.ABOUT,
        ).forEach { page ->
            assertEquals(SettingsPage.MAIN, settingsParent(page))
        }
        assertNull(settingsParent(SettingsPage.MAIN))
    }

    @Test
    fun profileEntryRootExitsSettings() {
        assertEquals(SettingsBack.EXIT, settingsBackAction(SettingsPage.PROFILE, true))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.PROFILE, false))
        // 一级列表本身总是退出设置，与是否入口根无关。
        assertEquals(SettingsBack.EXIT, settingsBackAction(SettingsPage.MAIN, true))
        assertEquals(SettingsBack.EXIT, settingsBackAction(SettingsPage.MAIN, false))
    }

    @Test
    fun backActionIsSharedByTopBarAndSystemBack() {
        assertEquals(SettingsBack.SERVER, settingsBackAction(SettingsPage.TRUSTED, false))
        assertEquals(SettingsBack.APPEARANCE, settingsBackAction(SettingsPage.APPEARANCE_PREVIEW, false))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.APPEARANCE, false))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.SERVER, false))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.ADD_FORM, false))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.ADD_WIZARD, false))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.ADD_MODE, false))
        assertEquals(SettingsBack.MAIN, settingsBackAction(SettingsPage.EDIT, false))
    }

    @Test
    fun ancestorCheckSupportsMultiLevelBack() {
        assertEquals(true, settingsIsAncestor(SettingsPage.MAIN, SettingsPage.ADD_FORM))
        assertEquals(true, settingsIsAncestor(SettingsPage.ADD_MODE, SettingsPage.ADD_FORM))
        assertEquals(true, settingsIsAncestor(SettingsPage.MAIN, SettingsPage.TRUSTED))
        assertEquals(false, settingsIsAncestor(SettingsPage.ADD_FORM, SettingsPage.MAIN))
        assertEquals(false, settingsIsAncestor(SettingsPage.MAIN, SettingsPage.MAIN))
    }

    @Test
    fun nestedSectionsReturnToTheirOwnParent() {
        assertEquals(SettingsPage.SERVER, settingsParent(SettingsPage.TRUSTED))
        assertEquals(
            SettingsPage.APPEARANCE,
            settingsParent(SettingsPage.APPEARANCE_PREVIEW),
        )
        assertEquals(SettingsPage.ADD_MODE, settingsParent(SettingsPage.ADD_FORM))
        assertEquals(SettingsPage.ADD_MODE, settingsParent(SettingsPage.ADD_WIZARD))
        assertEquals(SettingsPage.MAIN, settingsParent(SettingsPage.ADD_MODE))
        assertEquals(SettingsPage.MAIN, settingsParent(SettingsPage.EDIT))
    }
}
