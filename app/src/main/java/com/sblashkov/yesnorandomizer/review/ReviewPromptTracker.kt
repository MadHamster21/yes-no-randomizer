package com.sblashkov.yesnorandomizer.review

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.google.android.play.core.review.ReviewManagerFactory
import java.util.TimeZone

internal data class ReviewPromptState(
  val activeDays: Int = 0,
  val lastActiveEpochDay: Long = Long.MIN_VALUE,
  val completedRolls: Int = 0,
  val lastPromptedVersionCode: Long = 0L,
  val lastPromptedEpochDay: Long = Long.MIN_VALUE
)

internal object ReviewPromptPolicy {
  const val MIN_ACTIVE_DAYS = 3
  const val MIN_COMPLETED_ROLLS = 10
  const val MIN_DAYS_BETWEEN_PROMPTS = 30L

  fun recordActiveDay(state: ReviewPromptState, epochDay: Long): ReviewPromptState {
    if (epochDay <= state.lastActiveEpochDay) return state
    return state.copy(
      activeDays = state.activeDays + 1,
      lastActiveEpochDay = epochDay
    )
  }

  fun recordCompletedRoll(state: ReviewPromptState, epochDay: Long): ReviewPromptState {
    val withDay = recordActiveDay(state, epochDay)
    return withDay.copy(completedRolls = withDay.completedRolls + 1)
  }

  // Google Play itself suppresses the in-app review dialog server-side when the signed-in account
  // has already reviewed the app (or is within Play's quota). We also enforce a local cooldown and
  // once-per-version gate so quick successive updates never repeatedly invoke the API.
  fun shouldRequestReview(
    state: ReviewPromptState,
    currentVersionCode: Long,
    currentEpochDay: Long
  ): Boolean =
    currentVersionCode > 0L &&
        state.activeDays >= MIN_ACTIVE_DAYS &&
        state.completedRolls >= MIN_COMPLETED_ROLLS &&
        state.lastPromptedVersionCode < currentVersionCode &&
        (state.lastPromptedEpochDay == Long.MIN_VALUE ||
            currentEpochDay - state.lastPromptedEpochDay >= MIN_DAYS_BETWEEN_PROMPTS)

  fun markPrompted(
    state: ReviewPromptState,
    currentVersionCode: Long,
    currentEpochDay: Long
  ): ReviewPromptState =
    state.copy(
      lastPromptedVersionCode = currentVersionCode,
      lastPromptedEpochDay = currentEpochDay
    )
}

internal fun localEpochDay(
  nowMillis: Long = System.currentTimeMillis(),
  timeZone: TimeZone = TimeZone.getDefault()
): Long = (nowMillis + timeZone.getOffset(nowMillis)) / MILLIS_PER_DAY

internal class ReviewPromptController(
  context: Context,
  private val epochDayProvider: () -> Long = { localEpochDay() },
  private val launchReview: (Activity) -> Unit = ::launchGooglePlayReview
) {
  private val prefs =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun onAppOpened() {
    val updated = ReviewPromptPolicy.recordActiveDay(prefs.readState(), epochDayProvider())
    prefs.writeState(updated)
  }

  fun onRollLanded(activity: Activity, currentVersionCode: Long) {
    val today = epochDayProvider()
    val updated = ReviewPromptPolicy.recordCompletedRoll(prefs.readState(), today)
    if (ReviewPromptPolicy.shouldRequestReview(updated, currentVersionCode, today)) {
      prefs.writeState(ReviewPromptPolicy.markPrompted(updated, currentVersionCode, today))
      launchReview(activity)
    } else {
      prefs.writeState(updated)
    }
  }

  /** Records a widget or Quick Settings roll without requiring a foreground Activity. */
  fun onBackgroundRollCompleted() {
    val today = epochDayProvider()
    val updated = ReviewPromptPolicy.recordCompletedRoll(prefs.readState(), today)
    prefs.writeState(updated)
  }

  private fun SharedPreferences.readState(): ReviewPromptState = ReviewPromptState(
    activeDays = getInt(KEY_ACTIVE_DAYS, 0),
    lastActiveEpochDay = getLong(KEY_LAST_ACTIVE_DAY, Long.MIN_VALUE),
    completedRolls = getInt(KEY_COMPLETED_ROLLS, 0),
    lastPromptedVersionCode = getLong(KEY_LAST_PROMPTED_VERSION, 0L),
    lastPromptedEpochDay = getLong(KEY_LAST_PROMPTED_DAY, Long.MIN_VALUE)
  )

  private fun SharedPreferences.writeState(state: ReviewPromptState) = edit {
    putInt(KEY_ACTIVE_DAYS, state.activeDays)
    putLong(KEY_LAST_ACTIVE_DAY, state.lastActiveEpochDay)
    putInt(KEY_COMPLETED_ROLLS, state.completedRolls)
    putLong(KEY_LAST_PROMPTED_VERSION, state.lastPromptedVersionCode)
    putLong(KEY_LAST_PROMPTED_DAY, state.lastPromptedEpochDay)
  }

  private companion object {
    const val PREFS_NAME = "review_prompt"
    const val KEY_ACTIVE_DAYS = "active_days"
    const val KEY_LAST_ACTIVE_DAY = "last_active_day"
    const val KEY_COMPLETED_ROLLS = "completed_rolls"
    const val KEY_LAST_PROMPTED_VERSION = "last_prompted_version"
    const val KEY_LAST_PROMPTED_DAY = "last_prompted_day"
  }
}

private fun launchGooglePlayReview(activity: Activity) {
  val _ = runCatching {
    val manager = ReviewManagerFactory.create(activity)
    manager.requestReviewFlow().addOnCompleteListener { task ->
      if (task.isSuccessful && !activity.isFinishing && !activity.isDestroyed) {
        val _ = runCatching { manager.launchReviewFlow(activity, task.result) }
      }
    }
  }
}

private const val MILLIS_PER_DAY = 86_400_000L
