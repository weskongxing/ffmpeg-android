package io.legado.app.feature.media

import android.net.Uri
import android.media.MediaPlayer
import androidx.compose.ui.platform.LocalContext
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.legado.app.R
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.widget.components.AppSlider
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.button.SecondaryButton
import io.legado.app.ui.widget.components.text.AppText
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
internal fun ClipEditor(source: SourceMedia, options: MediaOptions, cropEnabled: Boolean, onChange: (MediaOptions) -> Unit) {
    var player by remember { mutableStateOf<VideoView?>(null) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val context = LocalContext.current
    var prepared by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    val duration = source.durationMs
    val optionsState by rememberUpdatedState(options)
    val playerHeight = (source.height.toFloat() / source.width.coerceAtLeast(1)).coerceAtLeast(.2f)
    fun pause() { player?.pause(); if (prepared) audioPlayer?.pause(); playing = false }
    fun seek(ms: Long) {
        val position = ms.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
        player?.seekTo(position)
        if (prepared) audioPlayer?.seekTo(position)
    }
    if (!source.video) DisposableEffect(source.uri) {
        val audio = MediaPlayer()
        audioPlayer = audio
        runCatching {
            audio.setDataSource(context, Uri.parse(source.uri))
            audio.setOnPreparedListener { prepared = true; seek(optionsState.startMs) }
            audio.setOnCompletionListener { playing = false }
            audio.setOnErrorListener { _, _, _ -> failure = true; prepared = false; playing = false; true }
            audio.prepareAsync()
        }.onFailure { failure = true }
        onDispose { prepared = false; audioPlayer = null; audio.release() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { pause() }
    LaunchedEffect(player, audioPlayer, playing) {
        if (!playing) return@LaunchedEffect
        while (true) {
            val position = player?.currentPosition ?: audioPlayer?.currentPosition ?: break
            if (position >= optionsState.endMs) {
                pause()
                seek(optionsState.startMs)
                break
            }
            delay(45)
        }
    }
    SplicedColumnGroup {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (source.video) BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                val width = minOf(maxWidth, 300.dp / playerHeight)
                Box(Modifier.width(width).height(width * playerHeight)) {
                    AndroidView(
                        factory = { context ->
                            VideoView(context).also { view ->
                                view.setOnPreparedListener { prepared = true; view.seekTo(optionsState.startMs.toInt()) }
                                view.setOnErrorListener { _, _, _ -> failure = true; prepared = false; playing = false; true }
                                view.setOnCompletionListener { playing = false; view.seekTo(optionsState.startMs.toInt()) }
                                view.setVideoURI(Uri.parse(source.uri))
                                player = view
                            }
                        }, modifier = Modifier.matchParentSize(),
                        onRelease = { it.stopPlayback() }, update = {},
                    )
                    if (cropEnabled) CropOverlay(options.crop, Modifier.matchParentSize()) { onChange(optionsState.copy(crop = it)) }
                }
            }
            if (failure) AppText(stringResource(R.string.media_preview_error), color = LegadoTheme.colorScheme.error)
            SecondaryButton(onClick = {
                if (playing) pause() else {
                    seek(options.startMs)
                    player?.start()
                    audioPlayer?.start()
                    playing = true
                }
            }, enabled = prepared, text = stringResource(if (playing) R.string.media_pause else R.string.media_play))
            val minimum = minOf(100L, duration)
            ClipSlider(stringResource(R.string.media_start_time), options.startMs.toFloat() / duration, mediaTime(options.startMs)) { f ->
                val value = (f * duration).roundToLong().coerceIn(0, (options.endMs - minimum).coerceAtLeast(0))
                onChange(options.copy(startMs = value))
                if (!playing && prepared) seek(value)
            }
            ClipSlider(stringResource(R.string.media_end_time), options.endMs.toFloat() / duration, mediaTime(options.endMs)) { f ->
                val value = (f * duration).roundToLong().coerceIn(minOf(duration, options.startMs + minimum), duration)
                onChange(options.copy(endMs = value))
                if (!playing && prepared) seek((value - 1).coerceAtLeast(0))
            }
            if (cropEnabled) {
                AppText(stringResource(R.string.media_crop), style = LegadoTheme.typography.titleMedium)
                AppText(stringResource(R.string.media_crop_hint), style = LegadoTheme.typography.bodySmall)
                SecondaryButton(onClick = { onChange(options.copy(crop = CropRegion())) }, text = stringResource(R.string.media_crop_full))
                val crop = options.crop
                listOf(
                    Triple(R.string.media_crop_left, crop.left, { x: Float -> crop.copy(left = x.coerceAtMost(crop.right - .10f)) }),
                    Triple(R.string.media_crop_top, crop.top, { y: Float -> crop.copy(top = y.coerceAtMost(crop.bottom - .10f)) }),
                    Triple(R.string.media_crop_right, crop.right, { x: Float -> crop.copy(right = x.coerceAtLeast(crop.left + .10f)) }),
                    Triple(R.string.media_crop_bottom, crop.bottom, { y: Float -> crop.copy(bottom = y.coerceAtLeast(crop.top + .10f)) }),
                ).forEach { (label, value, update) ->
                    ClipSlider(stringResource(label), value, java.text.NumberFormat.getPercentInstance().format(value)) {
                        onChange(options.copy(crop = update(it)))
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipSlider(label: String, value: Float, display: String, onChange: (Float) -> Unit) {
    AppText("$label · $display", style = LegadoTheme.typography.bodySmall)
    AppSlider(value.coerceIn(0f, 1f), onChange, Modifier.fillMaxWidth(), accessibilityLabel = label, accessibilityValue = display)
}

@Composable
private fun CropOverlay(region: CropRegion, modifier: Modifier, onChange: (CropRegion) -> Unit) {
    val state by rememberUpdatedState(region)
    val change by rememberUpdatedState(onChange)
    val border = LegadoTheme.colorScheme.primary
    Canvas(modifier.pointerInput(Unit) {
        var selection = region
        var resizeX = 0
        var resizeY = 0
        var drag = false
        detectDragGestures(onDragStart = { position ->
            selection = state
            val x = position.x / size.width
            val y = position.y / size.height
            resizeX = when { abs(x - selection.left) < .14f -> -1; abs(x - selection.right) < .14f -> 1; else -> 0 }
            resizeY = when { abs(y - selection.top) < .14f -> -1; abs(y - selection.bottom) < .14f -> 1; else -> 0 }
            drag = resizeX != 0 || resizeY != 0 || (x in selection.left..selection.right && y in selection.top..selection.bottom)
        }) { pointer, amount ->
            if (!drag) return@detectDragGestures
            pointer.consume()
            val dx = amount.x / size.width
            val dy = amount.y / size.height
            val r = selection
            selection = if (resizeX == 0 && resizeY == 0) {
                val x = dx.coerceIn(-r.left, 1 - r.right)
                val y = dy.coerceIn(-r.top, 1 - r.bottom)
                CropRegion(r.left + x, r.top + y, r.right + x, r.bottom + y)
            } else CropRegion(
                if (resizeX < 0) (r.left + dx).coerceIn(0f, r.right - .099f) else r.left,
                if (resizeY < 0) (r.top + dy).coerceIn(0f, r.bottom - .099f) else r.top,
                if (resizeX > 0) (r.right + dx).coerceIn(r.left + .099f, 1f) else r.right,
                if (resizeY > 0) (r.bottom + dy).coerceIn(r.top + .099f, 1f) else r.bottom,
            )
            change(selection)
        }
    }) {
        val l = region.left * size.width
        val t = region.top * size.height
        val r = region.right * size.width
        val b = region.bottom * size.height
        val shade = Color.Black.copy(alpha = .52f)
        drawRect(shade, size = Size(size.width, t))
        drawRect(shade, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(shade, Offset(0f, t), Size(l, b - t))
        drawRect(shade, Offset(r, t), Size(size.width - r, b - t))
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.dp.toPx()))
        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach {
            drawCircle(Color.White, 6.dp.toPx(), it)
            drawCircle(border, 4.dp.toPx(), it)
        }
    }
}
