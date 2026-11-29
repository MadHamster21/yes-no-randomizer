package com.sblashkov.yesnorandomizer.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ReviewPromptTrackerTest {
  @Test
  fun requiresBothThreeDistinctDaysAndTenCompletedRolls() {
    var state = ReviewPromptState()
    repeat(15) {
      state = ReviewPromptPolicy.recordCompletedRoll(state, epochDay = 20_000L)
    }
    assertEquals(1, state.activeDays)
    assertEquals(15, state.completedRolls)
    assertFalse(
      "Single day must not trigger review",
      ReviewPromptPolicy.shouldRequestReview(state, 28L, 20_000L)
    )

    state = ReviewPromptPolicy.recordActiveDay(state, epochDay = 20_001L)
    assertEquals(2, state.activeDays)
    assertFalse(
      "Two days must not trigger review",
      ReviewPromptPolicy.shouldRequestReview(state, 28L, 20_001L)
    )

    state = ReviewPromptPolicy.recordActiveDay(state, epochDay = 20_002L)
    assertEquals(3, state.activeDays)
    assertTrue(
      "Three days and >= 10 rolls must qualify",
      ReviewPromptPolicy.shouldRequestReview(state, 28L, 20_002L)
    )
  }

  @Test
  fun tenRollsNotYetReachedBlocksReviewEvenAcrossManyDays() {
    var state = ReviewPromptState()
    for (day in 100L..108L) {
      state = ReviewPromptPolicy.recordCompletedRoll(state, epochDay = day)
    }
    assertEquals(9, state.activeDays)
    assertEquals(9, state.completedRolls)
    assertFalse(ReviewPromptPolicy.shouldRequestReview(state, 28L, 108L))

    state = ReviewPromptPolicy.recordCompletedRoll(state, epochDay = 108L)
    assertEquals(10, state.completedRolls)
    assertTrue(ReviewPromptPolicy.shouldRequestReview(state, 28L, 108L))
  }

  @Test
  fun clockRollbacksAndDuplicateDaysDoNotInflateActiveDays() {
    var state = ReviewPromptPolicy.recordActiveDay(ReviewPromptState(), 500L)
    state = ReviewPromptPolicy.recordActiveDay(state, 500L)
    state = ReviewPromptPolicy.recordActiveDay(state, 499L)
    assertEquals(1, state.activeDays)
    assertEquals(500L, state.lastActiveEpochDay)
  }

  @Test
  fun promptsAtMostOncePerVersionCodeAndEnforcesThirtyDayCooldownAcrossVersions() {
    val eligible = ReviewPromptState(activeDays = 3, lastActiveEpochDay = 100L, completedRolls = 10)
    assertTrue(ReviewPromptPolicy.shouldRequestReview(eligible, 28L, 100L))
    val prompted = ReviewPromptPolicy.markPrompted(eligible, 28L, 100L)

    // Same version never prompts again, even well after 30 days.
    assertFalse(ReviewPromptPolicy.shouldRequestReview(prompted, 28L, 100L))
    assertFalse(ReviewPromptPolicy.shouldRequestReview(prompted, 28L, 200L))

    // Upgrading within the 30-day cooldown or under a clock rollback stays blocked.
    assertFalse(ReviewPromptPolicy.shouldRequestReview(prompted, 29L, 90L))
    assertFalse(ReviewPromptPolicy.shouldRequestReview(prompted, 29L, 129L))

    // Upgrading at or after the 30-day cooldown becomes eligible again.
    assertTrue(ReviewPromptPolicy.shouldRequestReview(prompted, 29L, 130L))
  }

  @Test
  fun invalidVersionCodeNeverTriggersPrompt() {
    val eligible = ReviewPromptState(activeDays = 5, lastActiveEpochDay = 10L, completedRolls = 20)
    assertFalse(ReviewPromptPolicy.shouldRequestReview(eligible, 0L, 10L))
    assertFalse(ReviewPromptPolicy.shouldRequestReview(eligible, -1L, 10L))
  }

  @Test
  fun localEpochDayRespectsTimeZoneOffset() {
    val utc = TimeZone.getTimeZone("UTC")
    val plusFour = TimeZone.getTimeZone("GMT+04:00")
    // 22:00 UTC is already the next day in UTC+4.
    val twentyTwoHours = 22L * 3_600_000L
    assertEquals(0L, localEpochDay(twentyTwoHours, utc))
    assertEquals(1L, localEpochDay(twentyTwoHours, plusFour))
  }
}
