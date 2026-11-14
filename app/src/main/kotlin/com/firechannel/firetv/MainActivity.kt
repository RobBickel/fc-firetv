package com.firechannel.firetv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.firechannel.core.Catalog
import com.firechannel.core.EventSender
import okhttp3.OkHttpClient
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    // QoE and engagement events go to fc-qoe-ingest (architecture §2). Dev URL; `adb reverse tcp:8092 tcp:8092`.
    private val sender = EventSender("http://localhost:8092/v1/events", OkHttpClient())
    private val io = Executors.newSingleThreadScheduledExecutor { Thread(it, "qoe-sender").apply { isDaemon = true } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        io.scheduleWithFixedDelay({ sender.flush() }, 10, 10, TimeUnit.SECONDS)
        // Until the catalog API exists, the home screen is the shared contract fixture bundled as an asset.
        val home = Catalog.parseHome(assets.open("home.json").bufferedReader().use { it.readText() })
        setContent { FireChannelApp(home, onQoe = { e -> sender.push(e); if (sender.isFull) io.execute { sender.flush() } }) }
    }

    override fun onStop() { super.onStop(); io.execute { sender.flush() } }
}
