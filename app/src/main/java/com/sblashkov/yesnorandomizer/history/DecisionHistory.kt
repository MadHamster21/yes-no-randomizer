package com.sblashkov.yesnorandomizer.history

import android.content.Context
import androidx.core.content.edit
import com.sblashkov.yesnorandomizer.mode.DiePreset
import com.sblashkov.yesnorandomizer.widget.DecisionAccent
import com.sblashkov.yesnorandomizer.widget.QuickDecisionState
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.UUID

internal const val RECENT_ROLL_LIMIT = 20
internal const val FAVORITE_ROLL_LIMIT = 20

internal enum class RollMethod(val id: String, val isRandom: Boolean) {
  RANDOM("random", true),
  SWIPE("swipe", false),
  SHAKE("shake", true);

  companion object {
    fun fromId(id: String?): RollMethod? = entries.firstOrNull { it.id == id }
  }
}

internal data class HistoryOutcome(val key: String, val customLabel: String?)

internal data class DecisionHistoryEntry(
  val id: String,
  val timeMillis: Long,
  val modeId: String,
  val customModeTitle: String?,
  val question: String,
  val outcome: HistoryOutcome,
  val accent: DecisionAccent,
  val method: RollMethod,
  val revision: Long? = null
)

internal data class DecisionHistory(
  val recent: List<DecisionHistoryEntry> = emptyList(),
  val favorites: List<DecisionHistoryEntry> = emptyList()
) {
  fun withRoll(entry: DecisionHistoryEntry): DecisionHistory =
    copy(recent = (listOf(entry) + recent).take(RECENT_ROLL_LIMIT))

  fun questionFor(decision: QuickDecisionState): String {
    val recorded =
      (recent.asSequence() + favorites.asSequence()).firstOrNull { (val modeId, val outcome, val revision) ->
        modeId == decision.modeId && revision == decision.revision &&
            outcome.key == decision.outcomeKey
      }
    if (recorded != null) return recorded.question
    // Earlier versions wrote history without a revision. Match the latest roll for this die.
    return recent.firstOrNull { it.modeId == decision.modeId }
      ?.takeIf { (val outcome, val revision) -> revision == null && outcome.key == decision.outcomeKey }
      ?.question.orEmpty()
  }

  fun toggleFavorite(id: String): DecisionHistory {
    if (favorites.any { it.id == id }) {
      return copy(favorites = favorites.filterNot { it.id == id })
    }
    if (favorites.size >= FAVORITE_ROLL_LIMIT) return this
    val entry = recent.firstOrNull { it.id == id } ?: return this
    return copy(favorites = listOf(entry) + favorites)
  }

  fun statsFor(preset: DiePreset): RollStats {
    val randomRolls =
      recent.filter { (val modeId, val method) -> modeId == preset.id && method.isRandom }
    val currentOutcomes = preset.options.map { (val key, val label, val isBuiltInLabel) ->
      HistoryOutcome(key, label.takeUnless { isBuiltInLabel })
    }
    val counts = randomRolls.groupingBy { it.outcome }.eachCount()
    val streakOutcome = randomRolls.firstOrNull()?.outcome
    return RollStats(
      total = randomRolls.size,
      counts = (currentOutcomes + counts.keys).distinct().associateWith { counts[it] ?: 0 },
      streakOutcome = streakOutcome,
      streakCount = randomRolls.takeWhile { it.outcome == streakOutcome }.size
    )
  }
}

internal data class RollStats(
  val total: Int,
  val counts: Map<HistoryOutcome, Int>,
  val streakOutcome: HistoryOutcome?,
  val streakCount: Int
)

internal class DecisionHistoryStore(context: Context) {
  private val preferences = context.applicationContext.getSharedPreferences(
    PREFS_NAME, Context.MODE_PRIVATE
  )

  fun read(): DecisionHistory = synchronized(lock) {
    DecisionHistory(
      recent = readEntries(RECENT_KEY, RECENT_ROLL_LIMIT),
      favorites = readEntries(FAVORITES_KEY, FAVORITE_ROLL_LIMIT)
    )
  }

  fun append(
    decision: QuickDecisionState,
    customModeTitle: String?,
    question: String,
    method: RollMethod
  ) = synchronized(lock) {
    val entry = DecisionHistoryEntry(
      id = UUID.randomUUID().toString(),
      timeMillis = System.currentTimeMillis(),
      modeId = decision.modeId,
      customModeTitle = customModeTitle,
      question = question,
      outcome = HistoryOutcome(checkNotNull(decision.outcomeKey), decision.customLabel),
      accent = decision.accent,
      method = method,
      revision = decision.revision
    )
    val updated =
      DecisionHistory(recent = readEntries(RECENT_KEY, RECENT_ROLL_LIMIT)).withRoll(entry)
    preferences.edit { putString(RECENT_KEY, encodeEntries(updated.recent)) }
  }

  fun toggleFavorite(id: String): DecisionHistory = synchronized(lock) {
    val current = read()
    val updated = current.toggleFavorite(id)
    if (updated != current) {
      preferences.edit { putString(FAVORITES_KEY, encodeEntries(updated.favorites)) }
    }
    updated
  }

  fun clear() = synchronized(lock) {
    preferences.edit {
      remove(RECENT_KEY)
      remove(FAVORITES_KEY)
    }
  }

  private fun readEntries(key: String, limit: Int): List<DecisionHistoryEntry> {
    val encoded = preferences.getString(key, null) ?: return emptyList()
    val entries = try {
      JSONArray(encoded)
    } catch (_: JSONException) {
      return emptyList()
    }
    return (0 until minOf(entries.length(), limit)).mapNotNull { index ->
      val row = entries.optJSONObject(index) ?: return@mapNotNull null
      try {
        DecisionHistoryEntry(
          id = row.getString("id"),
          timeMillis = row.getLong("time"),
          modeId = row.getString("mode"),
          customModeTitle = row.optString("title").ifEmpty { null },
          question = row.getString("question"),
          outcome = HistoryOutcome(
            row.getString("outcome"),
            row.optString("label").ifEmpty { null }),
          accent = DecisionAccent.fromId(row.getString("accent")),
          method = RollMethod.fromId(row.optString("method"))
            ?: if (row.optBoolean("swipe")) RollMethod.SWIPE else RollMethod.RANDOM,
          revision = row.optLong("revision", -1L).takeIf { it >= 0 }
        )
      } catch (_: JSONException) {
        null
      }
    }
  }

  private fun encodeEntries(entries: List<DecisionHistoryEntry>): String = JSONArray().apply {
    entries.forEach { (val id, val timeMillis, val modeId, val customModeTitle, val question, val outcome, val accent, val method, val revision) ->
      put(JSONObject().apply {
        put("id", id)
        put("time", timeMillis)
        put("mode", modeId)
        put("title", customModeTitle)
        put("question", question)
        put("outcome", outcome.key)
        put("label", outcome.customLabel)
        put("accent", accent.id)
        put("method", method.id)
        put("revision", revision)
      })
    }
  }.toString()

  companion object {
    const val PREFS_NAME = "decision_history"
    private const val RECENT_KEY = "recent"
    private const val FAVORITES_KEY = "favorites"
    private val lock = Any()
  }
}
