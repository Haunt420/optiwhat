package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.perchance.PerchanceAiBridge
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
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("OptiHaunt", appName)
  }

  @Test
  fun `perchance bridge forwards all textEncoder messages and originNotify`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bridge = PerchanceAiBridge(context)
    val html = bridge.buildBridgeHtml()
    assertTrue(html.contains("""d.type.startsWith("textEncoder")"""))
    assertTrue(html.contains("encHost.receive(e)"))
    assertTrue(html.contains("originNotify"))
    assertTrue(html.contains("referenceImage: null"))
    assertTrue(html.contains("resolveImageDataUrl"))
  }
}
