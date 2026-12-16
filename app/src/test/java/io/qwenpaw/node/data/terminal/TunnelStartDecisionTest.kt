package io.qwenpaw.node.data.terminal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelStartDecisionTest {

    @Test
    fun `确认页有待回复的指纹时才等待`() {
        val needKey = SshTunnelState.NeedHostKey("host", 22, "SHA256:x")
        assertTrue(tunnelNeedsHostKeyWait(needKey, hasPending = true))
        assertFalse(tunnelNeedsHostKeyWait(needKey, hasPending = false))
    }

    @Test
    fun `运行或失败状态不进入等待`() {
        assertFalse(
            tunnelNeedsHostKeyWait(
                SshTunnelState.Running(
                    localBind = "127.0.0.1",
                    localPort = 18080,
                    sshHost = "127.0.0.1",
                    sshPort = 22,
                    remoteHost = "127.0.0.1",
                    remotePort = 8088,
                    since = 0L,
                ),
                hasPending = true,
            ),
        )
        assertFalse(tunnelNeedsHostKeyWait(SshTunnelState.Failed("x"), hasPending = true))
        assertFalse(tunnelNeedsHostKeyWait(SshTunnelState.Disabled, hasPending = true))
    }
}
