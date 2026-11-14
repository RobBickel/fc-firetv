package com.firechannel.firetv

import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.Player
import com.firechannel.core.EndReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.firechannel.core.LicenseClient
import com.firechannel.core.requestDevEntitlement
import okhttp3.OkHttpClient
import kotlin.concurrent.thread
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.firechannel.core.Platform
import com.firechannel.core.QoeEvent
import com.firechannel.core.QoeSession
import com.firechannel.core.Title
import com.firechannel.player.Media3QoeBridge
import com.firechannel.player.toMediaItem
import com.firechannel.player.cmcdFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import com.firechannel.core.BandwidthSeed
import java.util.UUID

private data class Stats(val ttffMs: Long? = null, val kbps: Int? = null, val rebuffers: Int = 0, val error: String? = null) {
    fun reduce(e: QoeEvent) = when (e.type) {
        "first_frame" -> copy(ttffMs = e.startupMs)
        "bitrate_change" -> copy(kbps = e.bitrateKbps)
        "rebuffer_start" -> copy(rebuffers = rebuffers + 1)
        "error" -> copy(error = e.errorCode)
        else -> this
    }
}

/** Architecture §2.2 (initial). */
const val HEARTBEAT_MS = 30_000L
/** Half the DRM server's 10-min lease (architecture §3.2). */
const val LICENSE_RENEW_MS = 300_000L
private val http by lazy { OkHttpClient() }

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(title: Title, onExit: () -> Unit, onQoe: (QoeEvent) -> Unit = {}, heartbeatMs: Long = HEARTBEAT_MS) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var stats by remember(title) { mutableStateOf(Stats()) }
    val sessionId = remember(title) { "ftv-" + UUID.randomUUID().toString() }
    // CMCD on every segment request, with the same session ID as QoE events and the DRM lease (architecture §3.4).
    // ABR start (architecture §1.2): seed the first bandwidth estimate from this device's last measurement.
    val seed = remember {
        val prefs = context.getSharedPreferences("abr", android.content.Context.MODE_PRIVATE)
        BandwidthSeed(get = { k -> prefs.getLong(k, -1).takeIf { it >= 0 } }, put = { k, v -> prefs.edit().putLong(k, v).apply() })
    }
    val meter = remember(title) {
        DefaultBandwidthMeter.Builder(context).apply { seed.initialEstimateBps()?.let { setInitialBitrateEstimate(it) } }.build()
    }
    val player = remember(title) {
        ExoPlayer.Builder(context)
            .setBandwidthMeter(meter)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setCmcdConfigurationFactory(cmcdFactory(sessionId, title.id)))
            .build()
    }
    val qoe = remember(title) {
        QoeSession(title.id, Platform.FIRETV, sessionId, send = { e ->
            Log.i("qoe", e.toJson())
            stats = stats.reduce(e)
            onQoe(e)
        })
    }
    val position = { player.currentPosition / 1000.0 }
    var endReason by remember(title) { mutableStateOf(EndReason.APP_EXIT) }
    val license = remember(title) { arrayOfNulls<LicenseClient>(1) }
    // Ends the QoE session and releases the DRM lease (with final consumption) off the main thread. Both are idempotent.
    val finish = { reason: EndReason ->
        val p = position()
        qoe.end(reason, p)
        license[0]?.let { lic -> thread(name = "license-release") { lic.release(reason, p) } }
    }
    val focus = remember { FocusRequester() }

    DisposableEffect(title) {
        Media3QoeBridge(qoe).attach(player)
        val ended = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) finish(EndReason.COMPLETED) }
        }
        player.addListener(ended)
        // App backgrounded / TV switched away: nobody is watching (architecture §2.1).
        val lifecycleObserver = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) qoe.absent() }
        lifecycle.addObserver(lifecycleObserver)
        qoe.playRequested() // TTFF clock starts at the OK press (and includes the entitlement round trip), as on web
        onDispose {
            lifecycle.removeObserver(lifecycleObserver)
            finish(endReason)
            seed.record(meter.bitrateEstimate)
            player.release()
        }
    }
    LaunchedEffect(title) {
        focus.requestFocus()
        val drm = title.stream.drm
        val token = drm?.let {
            withContext(Dispatchers.IO) { runCatching { requestDevEntitlement(it.licenseUrl, title.id, sessionId, http) }.getOrNull() }
                ?: return@LaunchedEffect qoe.error("ENTITLEMENT_FAILED")
        }
        val lic = token?.let { LicenseClient(drm.licenseUrl, it, qoe, http) }?.also { license[0] = it }
        player.setMediaItem(title.stream.toMediaItem(token))
        player.prepare()
        player.playWhenReady = true
        if (lic != null) launch { while (true) { delay(LICENSE_RENEW_MS); val p = position(); withContext(Dispatchers.IO) { lic.renew(p) } } }
        while (true) { delay(heartbeatMs); qoe.heartbeat(position()) }
    }
    BackHandler { endReason = EndReason.BACK; onExit() }

    Box(
        Modifier.fillMaxSize().background(Color.Black).semantics { contentDescription = "Player" }
            .focusRequester(focus).focusable()
            // Any remote key counts as input; never consumes it, so Back and future controls still work.
            .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) qoe.input(); false },
    ) {
        AndroidView(factory = { PlayerView(it).apply { this.player = player; useController = false } }, modifier = Modifier.fillMaxSize())
        Column(Modifier.padding(24.dp).background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(title.name, fontSize = 18.sp, color = Color.White)
            Text(stats.ttffMs?.let { "Time to first frame: $it ms" } ?: "Starting…", fontSize = 13.sp, color = Color.White)
            stats.kbps?.let { Text("Bitrate: $it kbps", fontSize = 13.sp, color = Color.White) }
            Text("Rebuffers: ${stats.rebuffers}", fontSize = 13.sp, color = Color.White)
            stats.error?.let { Text("Error: $it", fontSize = 13.sp, color = Color(0xFFFF6B6B)) }
        }
    }
}
