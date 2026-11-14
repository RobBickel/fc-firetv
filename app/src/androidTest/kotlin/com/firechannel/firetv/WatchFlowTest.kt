package com.firechannel.firetv

import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.firechannel.core.Catalog
import com.firechannel.core.EndReason
import com.firechannel.core.Engagement
import com.firechannel.core.Home
import com.firechannel.core.QoeEvent
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Emulator E2E: launch → D-pad → play → first frame → Back, driven only by remote keys and
 * located only by accessibility labels. The stream is the shared 12 s HLS fixture served by
 * MockWebServer on the device, so the test never touches a public CDN.
 */
@OptIn(ExperimentalTestApi::class)
class WatchFlowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val server = MockWebServer()
    private val testAssets = InstrumentationRegistry.getInstrumentation().context.assets

    @Before fun startStreamServer() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val name = request.path!!.substringAfterLast('/')
                return MockResponse().setBody(Buffer().readFrom(testAssets.open("hls/$name")))
            }
        }
        server.start()
    }

    @After fun stop() = server.shutdown()

    /** The real catalog, with Big Buck Bunny pointed at the local fixture. */
    private fun testHome(): Home {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val home = Catalog.parseHome(ctx.assets.open("home.json").bufferedReader().readText())
        val local = server.url("/hls/fixture.m3u8").toString()
        return home.copy(rails = home.rails.map { r ->
            r.copy(titles = r.titles.map { t -> if (t.id == "big-buck-bunny") t.copy(stream = t.stream.copy(url = local)) else t })
        })
    }

    private fun press(key: Key) = rule.onRoot().performKeyInput { pressKey(key) }

    @Test fun launchBrowsePlayBack() {
        val home = testHome() // resolve the server URL off the main thread
        val events = CopyOnWriteArrayList<QoeEvent>()
        // 1 s heartbeat so the test doesn't wait 30 s; production uses HEARTBEAT_MS.
        rule.setContent { FireChannelApp(home = home, onQoe = { events += it }, heartbeatMs = 1_000) }

        val bunny = rule.onNodeWithContentDescription("Big Buck Bunny, 2008, 11 min")
        rule.waitUntil(5_000) { runCatching { bunny.assertIsFocused() }.isSuccess }

        press(Key.DirectionRight)
        rule.onNodeWithContentDescription("Sintel", substring = true).assertIsFocused()
        press(Key.DirectionDown)
        rule.onNodeWithContentDescription("Angel One (DASH)", substring = true).assertIsFocused()
        press(Key.DirectionUp); press(Key.DirectionLeft)
        bunny.assertIsFocused()

        press(Key.DirectionCenter)
        rule.onNodeWithContentDescription("Player").assertExists()
        rule.waitUntil(20_000) { rule.onAllNodesWithText("Time to first frame", substring = true).fetchSemanticsNodes().isNotEmpty() }

        // Engagement (architecture §2): heartbeats flow while playing, and remote keys keep the session active.
        rule.waitUntil(5_000) { events.any { it.type == "heartbeat" } }
        press(Key.DirectionUp)
        rule.waitUntil(5_000) { events.count { it.type == "heartbeat" } >= 2 }
        val hb = events.last { it.type == "heartbeat" }
        assert(hb.engagement == Engagement.ACTIVE && hb.positionSec != null) { "heartbeat: $hb" }

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithContentDescription("Player").assertDoesNotExist()
        rule.waitUntil(5_000) { runCatching { bunny.assertIsFocused() }.isSuccess }
        val end = events.last()
        assert(end.type == "session_end" && end.endReason == EndReason.BACK) { "last event: $end" }
        assert(events.none { it.type == "rebuffer_start" }) { "unexpected rebuffer: $events" }
    }
}
