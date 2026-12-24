package io.qwenpaw.node.ui.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TabSlotCodecTest {

    @Test
    fun builtinWireRoundTripsThroughEnumName() {
        AppTab.entries.forEach { tab ->
            assertEquals(TabSlot.Builtin(tab), TabSlot.fromWire(tab.name))
            assertEquals(tab.name, TabSlot.Builtin(tab).wire)
        }
    }

    @Test
    fun pluginWireRoundTripsIdsAndPage() {
        val slot = TabSlot.Plugin("io.example.plantuml", "main")
        assertEquals("plugin:io.example.plantuml:main", slot.wire)
        assertEquals(slot, TabSlot.fromWire(slot.wire))
        // 页面 id 中的连字符与下划线保持原样。
        assertEquals(
            TabSlot.Plugin("io.example.a_b", "page-1"),
            TabSlot.fromWire("plugin:io.example.a_b:page-1"),
        )
    }

    @Test
    fun malformedPluginWireIsRejected() {
        assertNull(TabSlot.fromWire("plugin:"))
        assertNull(TabSlot.fromWire("plugin:only-id"))
        assertNull(TabSlot.fromWire("plugin::page"))
        assertNull(TabSlot.fromWire("plugin:id:"))
        assertNull(TabSlot.fromWire("not-a-tab"))
    }

    @Test
    fun encodeAndDecodeListUsesCommaSeparatedWire() {
        val slots = listOf(
            TabSlot.Builtin(AppTab.HOME),
            TabSlot.Plugin("io.example.plantuml", "main"),
            TabSlot.Builtin(AppTab.CONSOLE),
        )
        assertEquals(
            "HOME,plugin:io.example.plantuml:main,CONSOLE",
            encodeTabSlots(slots),
        )
        assertEquals(slots, decodeTabSlots(encodeTabSlots(slots)))
    }

    @Test
    fun legacyWireMigratesEnumNamesToBuiltinSlots() {
        assertEquals(
            listOf(
                TabSlot.Builtin(AppTab.HOME),
                TabSlot.Builtin(AppTab.AGENTS),
                TabSlot.Builtin(AppTab.CONSOLE),
            ),
            decodeLegacyTabSlots("HOME,AGENTS,UNKNOWN,CONSOLE"),
        )
        assertEquals(emptyList<TabSlot>(), decodeLegacyTabSlots(""))
    }

    @Test
    fun migratedLegacyConfigStillNormalizes() {
        val migrated = decodeLegacyTabSlots("AGENTS,HOME")
        assertEquals(
            listOf(TabSlot.Builtin(AppTab.AGENTS), TabSlot.Builtin(AppTab.HOME)),
            AppTabConfig.normalize(migrated),
        )
    }
}
