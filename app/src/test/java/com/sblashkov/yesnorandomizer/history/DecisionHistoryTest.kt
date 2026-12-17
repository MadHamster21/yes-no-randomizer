package com.sblashkov.yesnorandomizer.history

import com.sblashkov.yesnorandomizer.mode.DieMechanics
import com.sblashkov.yesnorandomizer.mode.DieOption
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.widget.DecisionAccent
import com.sblashkov.yesnorandomizer.widget.MODE_YES_NO
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DecisionHistoryTest {
  private val yes = HistoryOutcome("yes", null)
  private val no = HistoryOutcome("no", null)

  @Test
  fun recentRollsAreCappedAndFavoritesSurviveEviction() {
    val pinned = entry(0, yes)
    var history = DecisionHistory().withRoll(pinned).toggleFavorite(pinned.id)
    for (id in 1..25) history = history.withRoll(entry(id, yes))
    assertEquals((25 downTo 6).map(Int::toString), history.recent.map { it.id })
    assertEquals(listOf(pinned), history.favorites)
    assertEquals(emptyList<DecisionHistoryEntry>(), history.toggleFavorite(pinned.id).favorites)
  }

  @Test
  fun favoritesLimitPreservesPreviouslyPinnedEntries() {
    var history = DecisionHistory()
    for (id in 1..FAVORITE_ROLL_LIMIT + 1) {
      val roll = entry(id, yes)
      history = history.withRoll(roll).toggleFavorite(roll.id)
    }
    assertEquals(FAVORITE_ROLL_LIMIT, history.favorites.size)
    assertFalse(history.favorites.any { it.id == (FAVORITE_ROLL_LIMIT + 1).toString() })
  }

  @Test
  fun sharingMatchesTheRollRevisionEvenWhenTwoRollsHaveTheSameAnswer() {
    val first = entry(1, yes).copy(question = "First question?", revision = 1)
    val second = entry(2, yes).copy(question = "Second question?", revision = 2)
    val history = DecisionHistory(recent = listOf(second), favorites = listOf(first))
    val decision = QuickDecisionState(outcomeKey = yes.key, revision = 2)

    assertEquals(second.question, history.questionFor(decision))
    assertEquals(first.question, history.questionFor(decision.copy(revision = 1)))
    assertEquals("", history.questionFor(decision.copy(revision = 3)))
    assertEquals("", history.questionFor(decision.copy(modeId = "another_die")))
    assertEquals("", DecisionHistory().questionFor(decision))
  }

  @Test
  fun sharingCanUseTheLatestMatchingHistoryEntryFromBeforeRevisionsWereStored() {
    val latest = entry(2, no)
    val history = DecisionHistory(recent = listOf(latest, entry(1, yes)))

    assertEquals(latest.question, history.questionFor(QuickDecisionState(outcomeKey = no.key)))
    assertEquals("", history.questionFor(QuickDecisionState(outcomeKey = yes.key)))
  }

  @Test
  fun statsUseTheRecentRandomRollsForTheSelectedModeAndKeepOldLabelsDistinct() {
    val newest = HistoryOutcome("opt_1", "Tea 🍵")
    val renamed = HistoryOutcome("opt_1", "Coffee")
    val notRolled = HistoryOutcome("opt_2", "Water")
    val preset = DiePreset(
      id = "custom_1",
      title = "Drinks",
      options = listOf(
        DieOption(newest.key, newest.customLabel!!),
        DieOption(notRolled.key, "Water")
      ),
      isBuiltIn = false
    )
    val history = DecisionHistory(
      recent = listOf(
        entry(6, newest, preset.id), entry(5, notRolled, preset.id, RollMethod.SWIPE),
        entry(4, no), entry(3, newest, preset.id, RollMethod.SHAKE), entry(2, renamed, preset.id)
      ),
      favorites = listOf(entry(1, notRolled, preset.id))
    )
    (val total, val counts, val streakOutcome, val streakCount) = history.statsFor(preset)
    assertEquals(3, total)
    assertEquals(mapOf(newest to 2, notRolled to 0, renamed to 1), counts)
    assertEquals(newest, streakOutcome)
    assertEquals(2, streakCount)
    assertEquals(
      mapOf(yes to 0, no to 1),
      history.statsFor(DieMechanics.previewYesNoPreset()).counts
    )
  }

  private fun entry(
    id: Int,
    outcome: HistoryOutcome,
    modeId: String = MODE_YES_NO,
    method: RollMethod = RollMethod.RANDOM
  ) = DecisionHistoryEntry(
    id.toString(), id.toLong(), modeId, null, "Question?", outcome, DecisionAccent.PRIMARY, method
  )
}
