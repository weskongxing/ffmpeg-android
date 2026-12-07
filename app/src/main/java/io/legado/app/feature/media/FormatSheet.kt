package io.legado.app.feature.media

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import io.legado.app.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.ui.Alignment
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.SearchBar
import io.legado.app.ui.widget.components.SplicedColumnDivider
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.icon.AppIcon
import io.legado.app.ui.widget.components.icon.AppIcons
import io.legado.app.ui.widget.components.menu.AppChoiceDropdown
import io.legado.app.ui.widget.components.menu.AppChoiceOption
import kotlinx.collections.immutable.persistentListOf
import io.legado.app.ui.widget.components.modalBottomSheet.AppModalBottomSheet
import io.legado.app.ui.widget.components.settingItem.SettingItem
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.title.AdaptiveTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class EngineFormat(val id: String, val description: String, val readable: Boolean, val writable: Boolean)

internal data class FormatCapabilities(val formats: List<EngineFormat>, val encoders: Set<String>) {
    fun canExport(format: OutputFormat): Boolean {
        if (formats.none { it.id == format.multiplexer && it.writable }) return false
        val encoder = format.encoder
        return (encoder == null || encoder in encoders || (encoder == "libopus" && "opus" in encoders)) &&
            (format.fixedVideoEncoder == null || format.fixedVideoEncoder in encoders)
    }
}

internal fun parseFormats(output: String): List<EngineFormat> {
    val linePattern = Regex("^[ \t]*(D?)(E?)[ \t]+([a-zA-Z0-9][a-zA-Z0-9_,.-]*)(?:[ \t]+(.*))?$")
    return output.lineSequence().flatMap { line ->
        val match = linePattern.matchEntire(line) ?: return@flatMap emptySequence()
        val (read, write, aliases, label) = match.destructured
        if (read.isEmpty() && write.isEmpty()) return@flatMap emptySequence()
        aliases.split(',').asSequence().map { EngineFormat(it, label.trim(), read.isNotEmpty(), write.isNotEmpty()) }
    }.groupBy { it.id }.map { (_, entries) ->
        entries.first().copy(description = entries.firstNotNullOfOrNull { it.description.takeIf(String::isNotBlank) }.orEmpty(), readable = entries.any { it.readable }, writable = entries.any { it.writable })
    }
}

internal suspend fun readFormatCapabilities(): FormatCapabilities = withContext(Dispatchers.IO) {
    fun read(command: String): String {
        val session = FFmpegKit.executeWithArguments(arrayOf("-hide_banner", command))
        check(ReturnCode.isSuccess(session.returnCode))
        return session.getAllLogsAsString(3_000)
    }
    val formats = parseFormats(read("-formats"))
    val encoders = Regex("^\\s*[VAS][A-Z.]{5}\\s+(\\S+)", RegexOption.MULTILINE)
        .findAll(read("-encoders")).map { it.groupValues[1] }.toSet()
    check(formats.isNotEmpty() && encoders.isNotEmpty())
    FormatCapabilities(formats, encoders)
}

@Composable
internal fun FormatSheet(
    selected: OutputFormat,
    allowed: (OutputFormat) -> Boolean,
    onDismiss: () -> Unit,
    onSelect: (OutputFormat) -> Unit,
) {
    val runtime = mediaRuntime()
    var query by rememberSaveable { mutableStateOf("") }
    var alphabetical by rememberSaveable { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    val capabilities by produceState<FormatCapabilities?>(null, runtime) {
        value = runtime.formatCapabilities.await()
        loaded = true
    }
    val search = query.trim().trimStart('.')
    val formats = capabilities?.let { engine ->
        OutputFormat.entries.filter { format ->
            allowed(format) && engine.canExport(format) &&
                (format.label.contains(search, ignoreCase = true) ||
                    format.extension.contains(search, ignoreCase = true) ||
                    (format == OutputFormat.JPG && "jpeg".contains(search, ignoreCase = true)))
        }
    }.orEmpty()
    val groups = (if (alphabetical) formats.sortedBy { it.label } else formats).groupBy { it.group }
    val sortTitle = stringResource(R.string.sort)
    AppModalBottomSheet(show = true, onDismissRequest = onDismiss, title = stringResource(R.string.media_format),
        animateContentSize = false, contentPaddingEnabled = false) {
        Column(Modifier.fillMaxWidth().imePadding().padding(adaptiveContentPadding(top = 0.dp, bottom = 0.dp))) {
            SearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(R.string.search_placeholder),
                autoFocus = false,
                hideCouiBackdropSource = true,
                trailingIcon = {
                    AppChoiceDropdown(
                        options = persistentListOf(
                            AppChoiceOption("default", stringResource(R.string.media_format_default_order)),
                            AppChoiceOption("alphabetical", stringResource(R.string.media_format_name_order)),
                        ),
                        selectedId = if (alphabetical) "alphabetical" else "default",
                        onSelect = { alphabetical = it == "alphabetical" },
                        title = sortTitle,
                        compact = true,
                    ) {
                        Box(this.modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            AppIcon(imageVector = Icons.AutoMirrored.Filled.Sort, contentDescription = sortTitle)
                        }
                    }
                },
            )
            val message = when {
                capabilities == null -> if (loaded) R.string.media_format_load_failed else R.string.media_format_loading
                groups.isEmpty() -> R.string.media_format_none
                else -> null
            }
            LazyColumn(
                Modifier.fillMaxWidth().height(420.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (message != null) item { AppText(stringResource(message), Modifier.padding(12.dp)) }
                for ((group, entries) in groups) {
                    item(key = group.name) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AdaptiveTitle(stringResource(when (group) {
                                FormatGroup.VIDEO -> R.string.media_formats_video
                                FormatGroup.AUDIO -> R.string.media_formats_audio
                                FormatGroup.IMAGE -> R.string.media_formats_image
                            }), Modifier.padding(horizontal = 12.dp))
                            SplicedColumnGroup {
                                for (format in entries) {
                                    val selectedLabel = if (format == selected) stringResource(R.string.media_format_selected) else null
                                    SplicedColumnDivider()
                                    SettingItem(
                                        title = format.label,
                                        semanticStateDescription = selectedLabel,
                                        trailingContent = if (format == selected) {
                                            { AppIcon(imageVector = AppIcons.Check, contentDescription = null) }
                                        } else null,
                                        onClick = { onSelect(format) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
