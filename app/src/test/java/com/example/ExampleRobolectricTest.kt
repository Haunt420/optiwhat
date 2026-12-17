package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.perchance.PerchanceAiBridge
import com.example.domain.model.OptiHauntParams
import com.example.util.AppDebugLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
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
  fun `perchance bridge forwards textEncoder messages and keeps verify surface visible`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val bridge = PerchanceAiBridge(context)
    val html = bridge.buildBridgeHtml()
    assertTrue(html.contains("""d.type.startsWith("textEncoder")"""))
    assertTrue(html.contains("encHost.receive(e)"))
    assertTrue(html.contains("originNotify"))
    assertTrue(html.contains("referenceImage: null"))
    assertTrue(html.contains("resolveImageDataUrl"))
    assertTrue(html.contains("img-verify-host"))
    assertTrue(html.contains("background:#ffffff"))
    assertTrue(html.contains("optihauntReloadVerification"))
    assertTrue(html.contains("ensureManualProbeIfEmpty"))
    assertTrue(html.contains("FORCE_SAFE_WASM = true"))
    assertTrue(html.contains("""msg.settings.backend = "wasm""""))
    assertTrue(html.contains("OffscreenCanvas"))
    assertTrue(html.contains("AndroidBridge.onDebugCritical"))
    assertTrue(bridge.diagnosticsSummary().contains("forceSafeWasm=true"))
    assertEquals(3, OptiHauntParams().parallel)
  }

  @Test
  fun `debug logger records events and targets expected git logs folder`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    AppDebugLogger.init(context)
    AppDebugLogger.i("TestTag", "diagnostic \u0000probe\u001B[0;93m line\u001B[m")
    val report = AppDebugLogger.buildShareableReport("unit_test_state")
    assertEquals("/storage/emulated/0/git/logs", AppDebugLogger.TARGET_SHARED_LOGS_DIR)
    assertTrue(report.contains("diagnostic probe line"))
    assertTrue(!report.contains("\u0000"))
    assertTrue(report.contains("unit_test_state"))
  }

  @Test
  fun `main activity launches without window or compose crash`() {
    val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    assertEquals("OptiHaunt", activity.getString(R.string.app_name))
  }
}
