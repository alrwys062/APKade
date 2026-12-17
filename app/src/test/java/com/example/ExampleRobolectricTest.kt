package com.example

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name and localized titles resolve across all five languages`() {
        val base = ApplicationProvider.getApplicationContext<Context>()
        for (tag in listOf("en", "ar", "fr", "es", "tr")) {
            val cfg = Configuration(base.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            }
            val ctx = base.createConfigurationContext(cfg)
            assertEquals("APKade", ctx.getString(R.string.app_name))
            assertTrue("Missing convert title for $tag", ctx.getString(R.string.convert_title).isNotBlank())
            assertTrue("Missing ownership notice for $tag", ctx.getString(R.string.ownership_notice_body).isNotBlank())
        }
    }
}
