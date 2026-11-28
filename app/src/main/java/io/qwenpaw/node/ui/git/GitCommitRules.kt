package io.qwenpaw.node.ui.git

/** 勾选暂存全部且确有未处理文件时，提交前才需要先暂存。 */
fun shouldStageBeforeCommit(stageAll: Boolean, pendingChanges: Int): Boolean =
    stageAll && pendingChanges > 0

/** 已有暂存，或勾选暂存全部且确有未处理文件时，可以提交。 */
fun canCommit(stagedCount: Int, pendingChanges: Int, stageAll: Boolean): Boolean =
    stagedCount > 0 || shouldStageBeforeCommit(stageAll, pendingChanges)
