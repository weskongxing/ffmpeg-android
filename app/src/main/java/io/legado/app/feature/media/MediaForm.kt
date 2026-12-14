package io.legado.app.feature.media

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.App
import io.legado.app.R
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.*
import io.legado.app.ui.widget.components.button.PrimaryButton
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.settingItem.DropdownListSettingItem
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.*
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

internal val MediaOperation.titleRes get() = when (this) {
    MediaOperation.CONVERT -> R.string.media_convert
    MediaOperation.COMPRESS -> R.string.media_compress
    MediaOperation.EXTRACT -> R.string.media_extract
    MediaOperation.GIF -> R.string.media_gif
    MediaOperation.TRIM -> R.string.media_trim
    MediaOperation.SMOOTH -> R.string.media_smooth
    MediaOperation.MERGE -> R.string.media_merge
}

@Composable
internal fun mediaRuntime(): MediaRuntime = (LocalContext.current.applicationContext as App).media

@Composable
internal fun MediaPage(title: String, onBack: () -> Unit, preview: Boolean = false, content: @Composable (PaddingValues) -> Unit) {
    val scroll = GlassTopAppBarDefaults.defaultScrollBehavior()
    AppScaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        disableContentSampling = preview,
        topBar = { GlassMediumFlexibleTopAppBar(title = title, scrollBehavior = scroll,
            navigationIcon = { TopBarNavigationButton(onClick = onBack) }) },
        content = content,
    )
}

@Composable
internal fun MediaColumn(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().consumeWindowInsets(padding).verticalScroll(rememberScrollState()).padding(
            adaptiveContentPadding(top = padding.calculateTopPadding() + 12.dp, bottom = padding.calculateBottomPadding() + 20.dp),
        ), verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

@Composable
internal fun MediaToolbox(padding: PaddingValues, open: (MediaOperation) -> Unit) {
    MediaColumn(padding) {
        SplicedColumnGroup {
            listOf(
                MediaOperation.COMPRESS to R.string.media_compress_hint,
                MediaOperation.EXTRACT to R.string.media_extract_hint,
                MediaOperation.GIF to R.string.media_gif_hint,
                MediaOperation.TRIM to R.string.media_trim_hint,
                MediaOperation.SMOOTH to R.string.media_smooth_hint,
                MediaOperation.MERGE to R.string.media_merge_hint,
            ).forEach { (operation, description) ->
                ClickableSettingItem(stringResource(operation.titleRes), description = stringResource(description)) { open(operation) }
            }
        }
    }
}

@Composable
internal fun MediaForm(operation: MediaOperation, padding: PaddingValues) {
    val runtime = mediaRuntime()
    val context = LocalContext.current
    var sourceJson by rememberSaveable { mutableStateOf<String?>(null) }
    val source = remember(sourceJson) { sourceJson?.let { Json.decodeFromString<SourceMedia>(it) } }
    val audioOnly = operation in listOf(MediaOperation.EXTRACT, MediaOperation.SMOOTH)
    val merge = operation == MediaOperation.MERGE
    val videoOnly = operation in listOf(MediaOperation.COMPRESS, MediaOperation.GIF, MediaOperation.MERGE)
    val clip = operation in listOf(MediaOperation.TRIM, MediaOperation.GIF)
    var alternateJson by rememberSaveable { mutableStateOf<String?>(null) }
    val alternate = remember(alternateJson) { alternateJson?.let { Json.decodeFromString<SourceMedia>(it) } }
    var formatName by rememberSaveable { mutableStateOf(when (operation) {
        MediaOperation.GIF -> OutputFormat.GIF.name
        MediaOperation.EXTRACT, MediaOperation.SMOOTH -> OutputFormat.M4A.name
        else -> OutputFormat.MP4.name
    }) }
    val format = OutputFormat.valueOf(formatName)
    var optionsJson by rememberSaveable { mutableStateOf(Json.encodeToString(when (operation) {
        MediaOperation.GIF -> MediaOptions(longEdge = 480, fps = 12)
        MediaOperation.COMPRESS -> MediaOptions(longEdge = 720, quality = 28)
        else -> MediaOptions()
    })) }
    val options = remember(optionsJson) { Json.decodeFromString<MediaOptions>(optionsJson) }
    val changeOptions: (MediaOptions) -> Unit = { optionsJson = Json.encodeToString(it) }
    var requestUri by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingAudio by rememberSaveable { mutableStateOf(false) }
    var showFormats by rememberSaveable { mutableStateOf(false) }
    var errorRes by rememberSaveable { mutableStateOf<Int?>(null) }
    var showParams by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(remember {
        object : ActivityResultContracts.OpenDocument() {
            override fun createIntent(context: android.content.Context, input: Array<String>): Intent =
                super.createIntent(context, input).addCategory(Intent.CATEGORY_OPENABLE)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
    }) { uri ->
        if (uri != null) {
            requestUri = uri.toString()
            errorRes = null
        }
    }
    LaunchedEffect(requestUri) {
        val uri = requestUri ?: return@LaunchedEffect
        try {
            val inspected = runtime.files.importAndInspect(Uri.parse(uri))
            if (merge && pickingAudio) {
                if (inspected.audio) alternateJson = Json.encodeToString(inspected)
                else errorRes = R.string.media_source_type
            } else if ((audioOnly && !inspected.audio) || (videoOnly && (!inspected.video || inspected.still)) ||
                (clip && inspected.durationMs < 100)) {
                errorRes = R.string.media_source_type
            } else {
                sourceJson = Json.encodeToString(inspected)
                changeOptions(options.copy(startMs = 0, endMs = if (clip) {
                    if (operation == MediaOperation.GIF) minOf(5_000, inspected.durationMs) else inspected.durationMs
                } else 0, crop = CropRegion()))
                if (operation == MediaOperation.CONVERT || operation == MediaOperation.TRIM) {
                    formatName = when {
                        inspected.still && !format.image -> OutputFormat.PNG.name
                        !inspected.video && format.group != FormatGroup.AUDIO -> OutputFormat.M4A.name
                        !format.accepts(inspected) || (operation == MediaOperation.TRIM && format.video && !inspected.video) -> OutputFormat.MP4.name
                        else -> formatName
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorRes = R.string.media_bad_source
            android.util.Log.w("MediaProbe", "Unable to probe selected document", e)
        } finally {
            requestUri = null
        }
    }
    val allowed: (OutputFormat) -> Boolean = { candidate ->
        val accepts = candidate.accepts(source)
        when (operation) {
            MediaOperation.CONVERT -> accepts && (source?.still != true || candidate.image)
            MediaOperation.GIF -> candidate == OutputFormat.GIF
            MediaOperation.EXTRACT, MediaOperation.SMOOTH -> candidate.group == FormatGroup.AUDIO
            MediaOperation.TRIM -> accepts && !candidate.image && (source == null || if (source.video) candidate.video else !candidate.video)
            MediaOperation.MERGE -> candidate in listOf(OutputFormat.MP4, OutputFormat.MKV, OutputFormat.MOV, OutputFormat.WEBM)
            MediaOperation.COMPRESS -> candidate.video
        }
    }
    MediaColumn(padding) {
        val hint = when {
            requestUri != null -> stringResource(R.string.media_reading)
            source != null -> source.name
            audioOnly -> stringResource(R.string.media_choose_audio)
            videoOnly -> stringResource(R.string.media_choose_video)
            else -> stringResource(R.string.media_input_hint)
        }
        SplicedColumnGroup {
            ClickableSettingItem(stringResource(if (merge) R.string.media_merge_video else R.string.media_pick), description = hint) {
                if (requestUri == null) {
                    pickingAudio = false
                    picker.launch(when {
                        videoOnly -> arrayOf("video/*", "application/octet-stream")
                        operation == MediaOperation.CONVERT -> arrayOf("video/*", "audio/*", "image/*", "application/octet-stream")
                        else -> arrayOf("video/*", "audio/*", "application/octet-stream")
                    })
                }
            }
            if (merge) ClickableSettingItem(stringResource(R.string.media_merge_audio),
                description = alternate?.name ?: stringResource(R.string.media_choose_audio)) {
                if (requestUri == null) {
                    pickingAudio = true
                    picker.launch(arrayOf("audio/*", "video/*", "application/octet-stream"))
                }
            }
            ClickableSettingItem(stringResource(R.string.media_format), description = format.label) { showFormats = true }
            ClickableSettingItem(stringResource(R.string.media_params), description = if (format.advancedQuality) {
                val codec = if (format == OutputFormat.WEBM) VideoCodec.VP9 else options.codec
                "${codec.label} · " + if (options.videoKbps > 0) stringResource(R.string.media_kbps, options.videoKbps) else
                    "CRF ${options.quality}"
            } else null) { showParams = true }
        }
        errorRes?.let { AppText(stringResource(it), color = LegadoTheme.colorScheme.error) }
        if (clip && source != null) key(source.uri) {
            ClipEditor(source, options, operation == MediaOperation.TRIM && source.video, changeOptions)
        }
        PrimaryButton(onClick = {
            source?.let { accepted ->
                runtime.submit(accepted, operation, format, options, alternate.takeIf { merge })
                Toast.makeText(context, R.string.media_queued_hint, Toast.LENGTH_SHORT).show()
            }
        }, modifier = Modifier.fillMaxWidth(), enabled = source != null && requestUri == null && allowed(format) && (!merge || alternate != null),
            text = stringResource(
                when (operation) {
                    MediaOperation.COMPRESS -> R.string.media_start_compress
                    MediaOperation.EXTRACT -> R.string.media_start_extract
                    MediaOperation.TRIM -> R.string.media_start_trim
                    MediaOperation.MERGE -> R.string.media_start_merge
                    else -> R.string.media_start
                }
            ))
    }
    if (showFormats) FormatSheet(format, allowed,
        onDismiss = { showFormats = false }, onSelect = { selected -> formatName = selected.name; showFormats = false })
    if (showParams) AppModalBottomSheet(true, { showParams = false }, title = stringResource(R.string.media_params)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            SplicedColumnGroup {
                if (format.video) {
                    if (format.userVideoCodec) MediaChoice(stringResource(R.string.media_codec), options.codec.name,
                        listOf(VideoCodec.AVC, VideoCodec.HEVC).map { it.name to it.label }) { changeOptions(options.copy(codec = VideoCodec.valueOf(it))) }
                    MediaChoice(stringResource(R.string.media_bitrate), options.videoKbps.toString(),
                        listOf(0, 400, 800, 1500, 2500, 4000, 8000, 15000).map { rate -> rate.toString() to
                            if (rate == 0) stringResource(R.string.media_auto) else stringResource(R.string.media_kbps, rate) }) {
                        changeOptions(options.copy(videoKbps = it.toInt()))
                    }
                    if (format.advancedQuality && options.videoKbps == 0) MediaChoice(stringResource(R.string.media_quality), options.quality.toString(),
                        listOf(18, 23, 28, 32, 36).map { it.toString() to it.toString() }, stringResource(R.string.media_quality_hint)) {
                        changeOptions(options.copy(quality = it.toInt()))
                    }
                }
                if (format.video || (format == OutputFormat.GIF && source?.still != true)) {
                    val sizes = if (format == OutputFormat.GIF) listOf(240, 360, 480, 720) else listOf(0, 480, 720, 1080, 1440, 2160)
                    val rates = if (format == OutputFormat.GIF) listOf(8, 12, 15, 24) else listOf(0, 24, 25, 30, 50, 60)
                    MediaChoice(stringResource(R.string.media_size), options.longEdge.toString(), sizes.map { size -> size.toString() to
                        if (size == 0) stringResource(R.string.media_keep) else stringResource(R.string.media_pixels, size) }) {
                        changeOptions(options.copy(longEdge = it.toInt()))
                    }
                    MediaChoice(stringResource(R.string.media_fps), options.fps.toString(), rates.map { rate -> rate.toString() to
                        if (rate == 0) stringResource(R.string.media_keep) else stringResource(R.string.media_fps_value, rate) }) {
                        changeOptions(options.copy(fps = it.toInt()))
                    }
                }
                if (format.lossyAudio && (merge || source?.audio != false)) {
                    MediaChoice(stringResource(R.string.media_audio_bitrate), options.audioKbps.toString(),
                        listOf(64, 96, 128, 160, 192, 256, 320).map { it.toString() to stringResource(R.string.media_kbps, it) }) {
                        changeOptions(options.copy(audioKbps = it.toInt()))
                    }
                }
                if (operation == MediaOperation.SMOOTH) MediaChoice(stringResource(R.string.media_lufs), options.integratedLufs.toString(),
                    listOf(-23, -18, -16, -14, -12).map { it.toString() to stringResource(R.string.media_lufs_value, it) }) {
                    changeOptions(options.copy(integratedLufs = it.toInt()))
                }
                if (!format.video && !format.lossyAudio && operation != MediaOperation.SMOOTH) AppText(format.label, Modifier.padding(16.dp))
            }
            PrimaryButton(onClick = { showParams = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                text = stringResource(R.string.media_done))
        }
    }
}

@Composable
internal fun MediaChoice(title: String, selected: String, options: List<Pair<String, String>>, description: String? = null,
                         commitAfterDismiss: Boolean = true, onSelect: (String) -> Unit) {
    DropdownListSettingItem(title = title, selectedValue = selected,
        displayEntries = options.map { it.second }.toTypedArray(), entryValues = options.map { it.first }.toTypedArray(),
        description = description, commitAfterDismiss = commitAfterDismiss, onValueChange = onSelect)
}

internal fun mediaTime(ms: Long) = "%02d:%02d.%03d".format(java.util.Locale.ROOT, ms / 60_000, ms / 1000 % 60, ms % 1000)
