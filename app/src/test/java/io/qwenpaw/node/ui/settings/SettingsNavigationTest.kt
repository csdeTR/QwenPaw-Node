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
            SettingsPage.LANGUAGE,
            SettingsPage.ABOUT,
        ).forEach { page ->
            assertEquals(SettingsPage.MAIN, settingsParent(page))
        }
        assertNull(settingsParent(SettingsPage.MAIN))
    }

    @Test
    fun profileEntryRootExitsSettings() {
        assertNull(settingsBackTarget(SettingsPage.PROFILE, true))
        assertEquals(SettingsPage.MAIN, settingsBackTarget(SettingsPage.PROFILE, false))
        // 一级列表本身总是退出设置，与是否入口根无关。
        assertNull(settingsBackTarget(SettingsPage.MAIN, true))
        assertNull(settingsBackTarget(SettingsPage.MAIN, false))
    }

    @Test
    fun backTargetIsSharedByTopBarAndSystemBack() {
        assertEquals(SettingsPage.SERVER, settingsBackTarget(SettingsPage.TRUSTED, false))
        assertEquals(
            SettingsPage.APPEARANCE,
            settingsBackTarget(SettingsPage.APPEARANCE_PREVIEW, false),
        )
        assertEquals(SettingsPage.MAIN, settingsBackTarget(SettingsPage.APPEARANCE, false))
        assertEquals(SettingsPage.MAIN, settingsBackTarget(SettingsPage.SERVER, false))
        assertEquals(SettingsPage.ADD_MODE, settingsBackTarget(SettingsPage.ADD_FORM, false))
        assertEquals(SettingsPage.ADD_MODE, settingsBackTarget(SettingsPage.ADD_WIZARD, false))
        // 添加与编辑的入口都在服务器页，返回必须回 SERVER 才能走 pop 转场。
        assertEquals(SettingsPage.SERVER, settingsBackTarget(SettingsPage.ADD_MODE, false))
        assertEquals(SettingsPage.SERVER, settingsBackTarget(SettingsPage.EDIT, false))
    }

    @Test
    fun ancestorCheckSupportsMultiLevelBack() {
        assertEquals(true, settingsIsAncestor(SettingsPage.MAIN, SettingsPage.ADD_FORM))
        assertEquals(true, settingsIsAncestor(SettingsPage.ADD_MODE, SettingsPage.ADD_FORM))
        assertEquals(true, settingsIsAncestor(SettingsPage.SERVER, SettingsPage.ADD_FORM))
        assertEquals(true, settingsIsAncestor(SettingsPage.SERVER, SettingsPage.ADD_WIZARD))
        assertEquals(true, settingsIsAncestor(SettingsPage.SERVER, SettingsPage.EDIT))
        assertEquals(true, settingsIsAncestor(SettingsPage.MAIN, SettingsPage.EDIT))
        assertEquals(true, settingsIsAncestor(SettingsPage.MAIN, SettingsPage.TRUSTED))
        assertEquals(false, settingsIsAncestor(SettingsPage.ADD_FORM, SettingsPage.MAIN))
        assertEquals(false, settingsIsAncestor(SettingsPage.EDIT, SettingsPage.SERVER))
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
        assertEquals(SettingsPage.SERVER, settingsParent(SettingsPage.ADD_MODE))
        assertEquals(SettingsPage.SERVER, settingsParent(SettingsPage.EDIT))
    }
}
