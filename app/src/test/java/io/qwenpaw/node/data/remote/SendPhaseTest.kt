package io.qwenpaw.node.data.remote

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class SendPhaseTest {

    @Test
    fun `connection failures before request starts are never sent`() {
        assertEquals(SendPhase.NEVER_SENT, classifySendFailure(UnknownHostException("no dns")))
        assertEquals(SendPhase.NEVER_SENT, classifySendFailure(ConnectException("refused")))
        assertEquals(
            SendPhase.NEVER_SENT,
            classifySendFailure(SocketTimeoutException("failed to connect to server")),
        )
        assertEquals(
            SendPhase.NEVER_SENT,
            classifySendFailure(IOException("wrapper", ConnectException("refused"))),
        )
    }

    @Test
    fun `wrapped phases win over generic io classification`() {
        assertEquals(
            SendPhase.NEVER_SENT,
            classifySendFailure(IOException("x").withPhase(SendPhase.NEVER_SENT)),
        )
        assertEquals(
            SendPhase.AMBIGUOUS,
            classifySendFailure(IOException("x").withPhase(SendPhase.AMBIGUOUS)),
        )
    }

    @Test
    fun `timeouts after send and http errors are ambiguous`() {
        assertEquals(SendPhase.AMBIGUOUS, classifySendFailure(SocketTimeoutException("timeout")))
        assertEquals(SendPhase.AMBIGUOUS, classifySendFailure(IOException("connection reset")))
        assertEquals(SendPhase.AMBIGUOUS, classifySendFailure(ApiException(500, "server error")))
        assertEquals(SendPhase.NEVER_SENT, SendPhaseTracker().phase())
    }
}
