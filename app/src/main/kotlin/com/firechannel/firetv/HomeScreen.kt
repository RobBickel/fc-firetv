package com.firechannel.firetv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.firechannel.core.Home
import com.firechannel.core.Title
import kotlin.math.roundToInt

private val Focus = Color(0xFFFFB000)
fun Title.a11yLabel() = "$name, $year, ${(durationSec / 60.0).roundToInt()} min"

@Composable
fun HomeScreen(home: Home, focusedId: String, onPlay: (Title) -> Unit) {

    LazyColumn(
        Modifier.fillMaxSize().background(Color(0xFF0B0D12)),
        contentPadding = PaddingValues(horizontal = 48.dp, vertical = 27.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("fire_channel", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        items(home.rails, key = { it.id }) { rail ->
            Column {
                Text(rail.name, fontSize = 16.sp, color = Color(0xFF9AA3B2), modifier = Modifier.padding(vertical = 8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)) {
                    items(rail.titles, key = { it.id }) { t -> Tile(t, initiallyFocused = t.id == focusedId, onPlay) }
                }
            }
        }
    }
}

@Composable
private fun Tile(t: Title, initiallyFocused: Boolean, onPlay: (Title) -> Unit) {
    val requester = remember { FocusRequester() }
    // Launch focuses the first tile; returning from the player restores focus to the tile that was played.
    // Requested from the tile's own effect: lazy rows attach items a frame after the screen composes,
    // so a screen-level requestFocus() crashed on launch ("FocusRequester is not initialized").
    if (initiallyFocused) LaunchedEffect(Unit) { requester.requestFocus() }
    val accent = Color(android.graphics.Color.parseColor(t.accent))
    Card(
        onClick = { onPlay(t) },
        modifier = Modifier.size(220.dp, 124.dp).focusRequester(requester).semantics { contentDescription = t.a11yLabel() },
        border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Focus))),
        scale = CardDefaults.scale(focusedScale = 1.08f),
    ) {
        Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(accent, Color(0xFF111111)))).padding(12.dp), contentAlignment = androidx.compose.ui.Alignment.BottomStart) {
            Column {
                Text(t.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("${t.year} · ${t.stream.format.name}", fontSize = 11.sp, color = Color(0xFFD6D6D6))
            }
        }
    }
}
