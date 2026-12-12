package red.line.studentsuite.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import red.line.studentsuite.core.common.model.AppLanguage
import red.line.studentsuite.core.common.model.FontScaleOption
import red.line.studentsuite.core.common.model.LocalizedText
import red.line.studentsuite.core.common.model.ThemeMode

class CommonModelsTest {
  @Test
  fun `default language is Persian RTL`() {
    val defaultLang = AppLanguage.fromCode(null)
    assertEquals(AppLanguage.PERSIAN, defaultLang)
    assertTrue(defaultLang.isRtl)
  }

  @Test
  fun `english language is LTR`() {
    val english = AppLanguage.fromCode("en")
    assertEquals(AppLanguage.ENGLISH, english)
    assertFalse(english.isRtl)
  }

  @Test
  fun `localized text resolves based on language`() {
    val text = LocalizedText(fa = "سلام", en = "Hello")
    assertEquals("سلام", text.resolve(AppLanguage.PERSIAN))
    assertEquals("Hello", text.resolve(AppLanguage.ENGLISH))
  }

  @Test
  fun `theme and font scale parse safely with fallbacks`() {
    assertEquals(ThemeMode.SYSTEM, ThemeMode.fromName("UNKNOWN"))
    assertEquals(ThemeMode.DARK, ThemeMode.fromName("DARK"))
    assertEquals(FontScaleOption.STANDARD, FontScaleOption.fromName(null))
    assertEquals(FontScaleOption.COMFORTABLE, FontScaleOption.fromName("COMFORTABLE"))
  }
}
