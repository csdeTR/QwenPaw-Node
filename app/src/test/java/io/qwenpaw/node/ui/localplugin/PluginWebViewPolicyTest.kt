package io.qwenpaw.node.ui.localplugin

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginWebViewPolicyTest {

    @Test
    fun `redroid hardware uses software rendering`() {
        assertTrue(isSoftwareRenderedHost(hardware = "redroid", fingerprint = "unknown"))
    }

    @Test
    fun `emulator fingerprints use software rendering`() {
        assertTrue(
            isSoftwareRenderedHost(
                hardware = "ranchu",
                fingerprint = "google/sdk_gphone64_x86_64/emu64x:15/AP3A/123456:userdebug/dev-keys",
            ),
        )
        assertTrue(
            isSoftwareRenderedHost(
                hardware = "goldfish",
                fingerprint = "Android/sdk_phone64_x86_64/emu64x:15/AP3A/123456:userdebug/dev-keys",
            ),
        )
    }

    @Test
    fun `physical device keeps hardware layer`() {
        assertFalse(
            isSoftwareRenderedHost(
                hardware = "qcom",
                fingerprint = "google/husky/husky:15/AP4A/123456:user/release-keys",
            ),
        )
    }
}
