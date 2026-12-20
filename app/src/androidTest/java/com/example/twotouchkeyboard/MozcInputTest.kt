package com.example.twotouchkeyboard

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mozcengine.ConversionMode
import com.example.mozcengine.MozcSession
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Requires the arm64 APK with the Mozc dictionary. Do not substitute the dummy engine. */
@RunWith(AndroidJUnit4::class)
class MozcInputTest {
    @Test
    fun keyboardEditsPredictFromTheCurrentReading() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue("Mozc requires an arm64 installation", context.applicationInfo.nativeLibraryDir.endsWith("/arm64"))
        val session = MozcSession.open(context)
        try {
            assertTrue(MozcSession.getDataVersion().isNotEmpty())
            fun convert(text: String) = session.convert(text, ConversionMode.HIRAGANA)

            convert("か")
            val appended = convert("かん")
            assertFalse(appended.any { it.value == "化" && it.reading == "か" })
            convert("かんし")
            assertTrue(convert("かんじ").any { it.value == "漢字" })

            session.resetSession()
            convert("て")
            assertTrue(convert("てす").any { it.value == "テスト" })
            convert("てすと")
            assertTrue(convert("てす").any { it.value == "テスト" })

            session.resetSession()
            convert("いつ")
            convert("いっ")
            val values = convert("いって").map { it.value }
            assertTrue("行って" in values && "言って" in values)
        } finally {
            session.deleteSession()
        }
    }
}
