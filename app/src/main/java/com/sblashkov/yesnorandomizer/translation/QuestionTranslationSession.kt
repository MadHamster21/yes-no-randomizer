package com.sblashkov.yesnorandomizer.translation

import java.util.Locale

internal fun translationLanguage(tag: String): String =
  Locale.forLanguageTag(tag).language.lowercase(Locale.ROOT)

internal data class QuestionSnapshot(
  val text: String = "",
  val original: String = text,
  val translated: Boolean = false
)

internal data class QuestionTranslationResult(
  val text: String,
  val sourceLanguage: String,
  val translated: Boolean
)

internal data class QuestionTranslationRequest(
  val generation: Long,
  val original: String,
  val targetLanguage: String
)

/** Keep the user's own text as the source, rather than translating translations. */
internal class QuestionTranslationSession(
  initial: QuestionSnapshot = QuestionSnapshot(),
  initialSourceLanguage: String? = null
) {
  var snapshot = initial
    private set
  private var generation = 0L
  private val cache = mutableMapOf<String, QuestionTranslationResult>()
  var sourceLanguage: String? = initialSourceLanguage?.let(::translationLanguage)
    private set

  init {
    sourceLanguage?.let {
      cache[it] = QuestionTranslationResult(snapshot.original, it, false)
    }
  }

  fun edit(text: String) {
    generation++
    cache.clear()
    sourceLanguage = null
    snapshot = QuestionSnapshot(text)
  }

  fun showOriginal() {
    generation++
    snapshot = QuestionSnapshot(snapshot.original)
  }

  fun begin(target: String): QuestionTranslationRequest? {
    generation++
    if (snapshot.original.isBlank()) return null
    val language = translationLanguage(target)
    cache[language]?.let { (val text, val translated) ->
      snapshot = snapshot.copy(text = text, translated = translated)
      return null
    }
    return QuestionTranslationRequest(generation, snapshot.original, language)
  }

  fun complete(request: QuestionTranslationRequest, result: QuestionTranslationResult): Boolean {
    if (!identifySource(request, result.sourceLanguage)) return false
    cache[request.targetLanguage] = result
    snapshot = snapshot.copy(text = result.text, translated = result.translated)
    return true
  }

  fun identifySource(request: QuestionTranslationRequest, language: String): Boolean {
    if (request.generation != generation || request.original != snapshot.original) return false
    val source = translationLanguage(language)
    sourceLanguage = source
    cache[source] = QuestionTranslationResult(snapshot.original, source, false)
    return true
  }
}
