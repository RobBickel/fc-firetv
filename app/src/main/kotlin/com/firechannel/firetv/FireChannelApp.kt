package com.firechannel.firetv

import androidx.compose.runtime.*
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.firechannel.core.Home
import com.firechannel.core.QoeEvent
import com.firechannel.core.Title

@Composable
fun FireChannelApp(home: Home, onQoe: (QoeEvent) -> Unit = {}, heartbeatMs: Long = HEARTBEAT_MS) {
    var playing by remember { mutableStateOf<Title?>(null) }
    var lastFocused by remember { mutableStateOf(home.rails.first().titles.first().id) }
    MaterialTheme(colorScheme = darkColorScheme()) {
        when (val t = playing) {
            null -> HomeScreen(home, focusedId = lastFocused, onPlay = { lastFocused = it.id; playing = it })
            else -> PlayerScreen(t, onExit = { playing = null }, onQoe = onQoe, heartbeatMs = heartbeatMs)
        }
    }
}
