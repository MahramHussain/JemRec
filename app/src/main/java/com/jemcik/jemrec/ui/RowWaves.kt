package com.jemcik.jemrec.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jemcik.jemrec.recordings.Recording
import com.jemcik.jemrec.recordings.Waveforms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Levels for rows whose calls are invented - the Theme screen's preview -
 * from the name, instead of the cache: an invented call has no sound, and is
 * not to be looked for among the real recordings' waveforms. Null, the cache,
 * everywhere else.
 */
internal val LocalInventedLevels = staticCompositionLocalOf<((name: String) -> List<Float>)?> { null }

/** Read only existing strips just beyond both edges of the viewport.
 * Headers and tips have their own keys, so use recording names for positions.
 * Offscreen rows never ask the decoder for work. */
@Composable
internal fun PrefetchRowWaves(list: LazyListState, recordings: List<Recording>) {
    val context = LocalContext.current
    LaunchedEffect(list, recordings) {
        val positions = recordings.indices.associateBy { recordings[it].name }
        var previous = emptySet<Int>()
        snapshotFlow {
            val visible = list.layoutInfo.visibleItemsInfo
            val first = visible.firstNotNullOfOrNull { positions[it.key] }
            val last = visible.asReversed().firstNotNullOfOrNull { positions[it.key] }
            if (first == null || last == null) null else first..last
        }.collectLatest { visible ->
            if (visible == null) return@collectLatest
            val nearby = buildSet {
                for (distance in 1..12) {
                    if (visible.last + distance < recordings.size) add(visible.last + distance)
                    if (visible.first >= distance) add(visible.first - distance)
                }
            }
            withContext(Dispatchers.IO) {
                for (index in nearby - previous) {
                    ensureActive()
                    Waveforms.cached(context, recordings[index].name)
                }
            }
            previous = nearby
        }
    }
}

/**
 * The recordings whose rows are on screen and have no waveform to draw, in
 * the order their rows found that out: what the fill-in works out
 * (WaveformFill). A row is in it from the cache having nothing for it until
 * it has, or is scrolled away.
 */
internal object RowsWithoutWaveform {
    private val _rows = MutableStateFlow<List<Recording>>(emptyList())
    val rows: StateFlow<List<Recording>> = _rows.asStateFlow()

    /** [recording]'s row is without, for as long as this is let run. */
    suspend fun ask(recording: Recording): Nothing {
        _rows.update { it + recording }
        try {
            awaitCancellation()
        } finally {
            // One of them: two calls can share a recording, a row each.
            _rows.update { it - recording }
        }
    }
}

/**
 * A row's waveform: the recording's levels from the cache, or null while it
 * has none - the row then draws none, rather than a made-up shape, and asks
 * for them while it is on screen (RowsWithoutWaveform). Looked
 * for again each time one is kept, by anyone (Waveforms.kept) - asked here,
 * by the row, where it was handed down five composables from the screen.
 * Held per recording: a row's place can come to hold
 * another (the Calls tab keeps a row per call, and a call's recording can
 * become its message), and a state kept across the change drew the last
 * one's waveform.
 */
@Composable
internal fun rememberRowLevels(recording: Recording): List<Float>? {
    LocalInventedLevels.current?.let { invented -> return remember(recording.name) { invented(recording.name) } }
    // A warm row can draw immediately and has no reason to observe every
    // other recording's cache updates as the list scrolls.
    var levels by remember(recording.name) { mutableStateOf(Waveforms.peek(recording.name)) }
    if (levels == null) {
        val context = LocalContext.current
        val version by Waveforms.kept.collectAsStateWithLifecycle()
        LaunchedEffect(recording.name, recording.uri, version) {
            levels = withContext(Dispatchers.IO) { Waveforms.cached(context, recording.name) }
            if (levels == null) RowsWithoutWaveform.ask(recording)
        }
    }
    return levels
}

/**
 * [levels] as a strip of bars, for a row: not a control - the player under
 * the row is - so nothing a screen reader visits. Bars 2dp wide, 1dp apart
 * at least; as many as fit, each its slice's loudest moment (loudestIn),
 * from 2dp up to the strip's height, drawn as the player's are (drawBars).
 */
@Composable
internal fun MiniWave(levels: List<Float>, color: Color, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val loudness = remember(levels) { BarLoudness(levels) }
    // Record the strip's drawing commands once. Moving the lane on screen
    // can then reuse its layer without redrawing every bar.
    Canvas(modifier.graphicsLayer()) {
        val barPx = max(2.dp.toPx(), 2f)
        val gapPx = max(1.dp.toPx(), 1f)
        drawBars(loudness.of(barCount(size.width, barPx, gapPx)), barPx, 2.dp.toPx(), size.height, rtl) { color }
    }
}
