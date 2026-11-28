package io.qwenpaw.node.ui.git

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitCommitRulesTest {

    @Test
    fun `stage all only runs when pending files exist`() {
        assertTrue(shouldStageBeforeCommit(stageAll = true, pendingChanges = 3))
        assertFalse(shouldStageBeforeCommit(stageAll = true, pendingChanges = 0))
        assertFalse(shouldStageBeforeCommit(stageAll = false, pendingChanges = 3))
    }

    @Test
    fun `commit allows staged files or stage all with pending files`() {
        assertTrue(canCommit(stagedCount = 1, pendingChanges = 0, stageAll = false))
        assertTrue(canCommit(stagedCount = 0, pendingChanges = 2, stageAll = true))
        assertFalse(canCommit(stagedCount = 0, pendingChanges = 2, stageAll = false))
        assertFalse(canCommit(stagedCount = 0, pendingChanges = 0, stageAll = true))
    }
}
