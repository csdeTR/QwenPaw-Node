package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.data.CredentialMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WizardGateTest {
    @Test
    fun authDisabledSkipsBothLoginModes() {
        assertTrue(wizardAutoSkip(false, CredentialMode.TOKEN))
        assertTrue(wizardAutoSkip(false, CredentialMode.PASSWORD))
    }

    @Test
    fun authEnabledOrUnknownDoesNotSkip() {
        assertFalse(wizardAutoSkip(true, CredentialMode.TOKEN))
        assertFalse(wizardAutoSkip(null, CredentialMode.TOKEN))
    }

    @Test
    fun authDisabledAllowsEmptyCredentials() {
        assertTrue(wizardSecondStepCanAdvance(CredentialMode.TOKEN, false, "", "", ""))
        assertTrue(wizardSecondStepCanAdvance(CredentialMode.PASSWORD, false, "", "", ""))
    }

    @Test
    fun tokenModeRequiresTokenWhenAuthEnabled() {
        assertFalse(wizardSecondStepCanAdvance(CredentialMode.TOKEN, true, "", "", ""))
        assertTrue(wizardSecondStepCanAdvance(CredentialMode.TOKEN, true, "token", "", ""))
    }

    @Test
    fun passwordModeRequiresAuthAndBothFields() {
        assertFalse(wizardSecondStepCanAdvance(CredentialMode.PASSWORD, true, "", "u", ""))
        assertFalse(wizardSecondStepCanAdvance(CredentialMode.PASSWORD, null, "", "u", "p"))
        assertTrue(wizardSecondStepCanAdvance(CredentialMode.PASSWORD, true, "", "u", "p"))
    }

    @Test
    fun backFromThirdStepWithAuthDisabledReturnsToFirst() {
        assertTrue(wizardBackStep(3, false) == 1)
    }
}
