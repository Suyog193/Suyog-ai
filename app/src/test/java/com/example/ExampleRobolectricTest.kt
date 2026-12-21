package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Suyog AI Studio", appName)
  }

  @Test
  fun `network observer and external url validation handle android context safely`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    // Must never throw on any Android version
    com.example.core.NetworkConnectivityObserver.isCurrentlyOnline(context)
    // Rejects non-HTTPS and malformed hostless URLs
    org.junit.Assert.assertFalse(com.example.media.StudioMediaExporter.openExternalUrl(context, "http://example.com"))
    org.junit.Assert.assertFalse(com.example.media.StudioMediaExporter.openExternalUrl(context, "https:///nohost"))
    org.junit.Assert.assertFalse(com.example.media.StudioMediaExporter.openExternalUrl(context, "javascript:alert(1)"))
  }
}
