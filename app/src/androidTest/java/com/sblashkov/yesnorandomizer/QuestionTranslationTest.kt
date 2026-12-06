package com.sblashkov.yesnorandomizer

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.sblashkov.yesnorandomizer.translation.MlKitQuestionTranslator
import com.sblashkov.yesnorandomizer.translation.translationLanguage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds

@RunWith(AndroidJUnit4::class)
class QuestionTranslationTest {
  private val mixedQuestion = "Нужно ли подключить USB и настроить API?"

  @Test
  fun manifestDiscoveredMlKitRegistrarsHavePublicConstructors() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Suppress("DEPRECATION")
    val service = context.packageManager.getServiceInfo(
      ComponentName(context, "com.google.mlkit.common.internal.MlKitComponentDiscoveryService"),
      PackageManager.GET_META_DATA
    )
    val prefix = "com.google.firebase.components:"
    val registrars = service.metaData.keySet().filter { it.startsWith(prefix) }
    assertTrue(registrars.size >= 4)
    for (key in registrars) {
      assertNotNull(Class.forName(key.removePrefix(prefix)).getConstructor().newInstance())
    }
  }

  @Test
  fun detectsRussianWithEnglishAbbreviationsOnDevice() {
    val identifier = LanguageIdentification.getClient()
    try {
      assertEquals(
        "ru",
        Tasks.await(identifier.identifyLanguage(mixedQuestion), 30, TimeUnit.SECONDS)
      )
    } finally {
      identifier.close()
    }
  }

  @Test
  fun sameLanguageSkipsTranslationAndModelDownloads() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    (val text, val translated) = withTimeout(30_000.milliseconds) {
      MlKitQuestionTranslator(context).translate(mixedQuestion, "ru") {
        fail("A matching detected language must not download translation models")
      }
    }
    assertEquals(mixedQuestion, text)
    assertFalse(translated)
  }

  @Test
  fun allBundledPickerLocalesHaveTranslationSupport() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val parser = context.resources.getXml(R.xml.locale_config)
    val locales = mutableListOf<String>()
    parser.use {
      while (it.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
        if (it.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && it.name == "locale") {
          locales += it.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
        }
      }
    }
    assertEquals(18, locales.size)
    for (locale in locales) assertNotNull(
      locale,
      TranslateLanguage.fromLanguageTag(translationLanguage(locale))
    )
  }

  @Test
  fun realTranslationHandlesMixedRussianWithAbbreviations() = runBlocking {
    assumeTrue(
      "Opt in to model downloads", InstrumentationRegistry.getArguments()
        .getString("translationModels") == "true"
    )
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    (val text, val sourceLanguage, val translated) = withTimeout(180_000.milliseconds) {
      MlKitQuestionTranslator(context).translate(mixedQuestion, "en", allowModelDownload = true) {}
    }
    assertTrue(translated)
    assertEquals("ru", sourceLanguage)
    // Google's model can normalize capitalization; do not rewrite its result.
    assertTrue(text, text.contains("USB", ignoreCase = true))
    assertTrue(text, text.contains("API", ignoreCase = true))
    assertNotEquals(mixedQuestion, text)
  }

  @Test
  fun realTranslationNaturallyPreservesCommonAddressesAndUrls() = runBlocking {
    assumeTrue(
      "Opt in to model downloads", InstrumentationRegistry.getArguments()
        .getString("translationModels") == "true"
    )
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val translator = MlKitQuestionTranslator(context)
    val samples = listOf(
      "Нужно ли отправить PDF на test@example.com через API?" to listOf(
        "PDF",
        "test@example.com",
        "API"
      ),
      "Мне нужно открыть сайт https://example.com для настройки API?" to listOf(
        "https://example.com",
        "API"
      )
    )
    for ([question, terms] in samples) {
      (val text, val translated) = withTimeout(180_000.milliseconds) {
        translator.translate(
          question,
          "en",
          allowModelDownload = true
        ) {}
      }
      assertTrue(translated)
      for (term in terms) assertTrue(text, text.contains(term))
    }
  }
}
