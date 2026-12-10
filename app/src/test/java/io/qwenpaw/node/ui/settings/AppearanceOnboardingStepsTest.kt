package io.qwenpaw.node.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceOnboardingStepsTest {

    @Test
    fun backStep_keepsFirstStep() {
        assertEquals(1, appearanceBackStep(1))
    }

    @Test
    fun backStep_movesOneStepBack() {
        assertEquals(1, appearanceBackStep(2))
        assertEquals(2, appearanceBackStep(3))
    }

    @Test
    fun canAdvance_onlyBeforeLastStep() {
        assertTrue(appearanceStepCanAdvance(1))
        assertTrue(appearanceStepCanAdvance(2))
        assertFalse(appearanceStepCanAdvance(APPEARANCE_STEP_COUNT))
    }
}