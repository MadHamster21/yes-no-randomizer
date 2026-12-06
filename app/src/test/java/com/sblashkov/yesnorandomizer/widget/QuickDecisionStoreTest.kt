package com.sblashkov.yesnorandomizer.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickDecisionStoreTest {
  @Test
  fun initialStateStartsNeutralWithoutAnswer() {
    val initial = QuickDecisionState()
    assertFalse(initial.hasAnswer)
    assertNull(initial.outcomeKey)
    assertEquals(DecisionAccent.NEUTRAL, initial.accent)
    assertEquals(0, initial.rollCount)
    assertEquals(0, initial.displayedSlot)
    assertEquals(0L, initial.revision)
  }

  @Test
  fun consecutiveIdenticalOutcomesStillAlternateFlipperSlotAndRetainOutgoingWord() {
    var state = QuickDecisionState()

    state = QuickDecisionEngine.rollNext(state) { true }
    assertTrue(state.hasAnswer)
    assertEquals(OUTCOME_YES, state.outcomeKey)
    assertEquals(DecisionAccent.PRIMARY, state.accent)
    assertNull(state.previousOutcomeKey)
    assertEquals(DecisionAccent.NEUTRAL, state.previousAccent)
    assertEquals(1, state.displayedSlot)
    assertEquals(1, state.rollCount)
    assertEquals(1, state.yesCount)
    assertEquals(0, state.noCount)
    assertEquals(1L, state.revision)

    // Rolling YES a second time in a row must flip displayedSlot (1 -> 0) and keep YES in the
    // outgoing slot so ViewFlipper runs the full exit/enter animation without ellipses.
    state = QuickDecisionEngine.rollNext(state) { true }
    assertEquals(OUTCOME_YES, state.outcomeKey)
    assertEquals(OUTCOME_YES, state.previousOutcomeKey)
    assertEquals(DecisionAccent.PRIMARY, state.previousAccent)
    assertEquals(0, state.displayedSlot)
    assertEquals(2, state.rollCount)
    assertEquals(2, state.yesCount)
    assertEquals(0, state.noCount)
    assertEquals(2L, state.revision)

    // Recording an app outcome (NO) transitions outgoing YES -> incoming NO on slot 1 + rev 3.
    state = QuickDecisionEngine.recordOutcome(state, OUTCOME_NO)
    assertEquals(OUTCOME_NO, state.outcomeKey)
    assertEquals(DecisionAccent.TERTIARY, state.accent)
    assertEquals(OUTCOME_YES, state.previousOutcomeKey)
    assertEquals(DecisionAccent.PRIMARY, state.previousAccent)
    assertEquals(1, state.displayedSlot)
    assertEquals(3, state.rollCount)
    assertEquals(2, state.yesCount)
    assertEquals(1, state.noCount)
    assertEquals(3L, state.revision)
  }

  @Test
  fun resetClearsTallyAndAnimatesBackToNeutralOnce() {
    var state = QuickDecisionEngine.rollNext(QuickDecisionState()) { false }
    assertEquals(1, state.displayedSlot)
    assertEquals(1L, state.revision)

    state = QuickDecisionEngine.reset(state)
    assertFalse(state.hasAnswer)
    assertNull(state.outcomeKey)
    assertEquals(DecisionAccent.NEUTRAL, state.accent)
    assertEquals(OUTCOME_NO, state.previousOutcomeKey)
    assertEquals(DecisionAccent.TERTIARY, state.previousAccent)
    assertEquals(0, state.rollCount)
    assertEquals(0, state.yesCount)
    assertEquals(0, state.noCount)
    assertEquals(0, state.displayedSlot)
    assertEquals(2L, state.revision)

    // Resetting an already-empty state does not flip the slot or revision again.
    val idempotent = QuickDecisionEngine.reset(state)
    assertEquals(0, idempotent.displayedSlot)
    assertEquals(2L, idempotent.revision)
  }

  @Test
  fun switchingActiveModeResetsModeSpecificTalliesCleanly() {
    val yesNoRolled = QuickDecisionEngine.rollNext(QuickDecisionState(), MODE_YES_NO) { true }
    assertEquals(1, yesNoRolled.rollCount)

    val customModeFirstRoll = QuickDecisionEngine.rollNext(yesNoRolled, "custom_die") { false }
    assertEquals("custom_die", customModeFirstRoll.modeId)
    assertEquals(1, customModeFirstRoll.rollCount)
    assertEquals(0, customModeFirstRoll.yesCount)
    assertEquals(1, customModeFirstRoll.noCount)
  }

  @Test
  fun resolveSizeTierSeparatesSingleRowWidgetsFromMultiRowCards() {
    // 1x1 and narrow vertical 1-col x 2-row use COMPACT
    assertEquals(
      DecisionAppWidgetProvider.SizeTier.COMPACT,
      DecisionAppWidgetProvider.resolveSizeTier(minWidthDp = 80, minHeightDp = 95)
    )
    assertEquals(
      DecisionAppWidgetProvider.SizeTier.COMPACT,
      DecisionAppWidgetProvider.resolveSizeTier(minWidthDp = 90, minHeightDp = 210)
    )

    // Horizontal single-row 1x2 / 2x1 and 4x1 (including tall ~115dp launcher rows) use ROW
    assertEquals(
      DecisionAppWidgetProvider.SizeTier.ROW,
      DecisionAppWidgetProvider.resolveSizeTier(minWidthDp = 180, minHeightDp = 108)
    )
    assertEquals(
      DecisionAppWidgetProvider.SizeTier.ROW,
      DecisionAppWidgetProvider.resolveSizeTier(minWidthDp = 340, minHeightDp = 120)
    )

    // 2x2 and 4x2 multi-row widgets use MEDIUM and WIDE
    assertEquals(
      DecisionAppWidgetProvider.SizeTier.MEDIUM,
      DecisionAppWidgetProvider.resolveSizeTier(minWidthDp = 180, minHeightDp = 190)
    )
    assertEquals(
      DecisionAppWidgetProvider.SizeTier.WIDE,
      DecisionAppWidgetProvider.resolveSizeTier(minWidthDp = 320, minHeightDp = 190)
    )
  }
}
