package io.legado.app.feature.media

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.R
import io.legado.app.ui.main.LocalMainPageIndex
import io.legado.app.ui.main.LocalMainPagerTopBarHost
import io.legado.app.ui.main.MainPagerPageChromeEffect
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.tabRow.AppTabRow
import io.legado.app.ui.widget.components.progressIndicator.AppLinearProgressIndicator
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.settingItem.SwitchSettingItem
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.TopBarActionMenu
import io.legado.app.ui.widget.components.menu.AppAction
import io.legado.app.ui.widget.components.menu.AppActionGroup
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val JobStatus.label get() = when (this) {
    JobStatus.QUEUED -> R.string.media_status_queued
    JobStatus.RUNNING -> R.string.media_status_running
    JobStatus.SUCCEEDED -> R.string.media_status_ok
    JobStatus.FAILED -> R.string.media_status_failed
    JobStatus.CANCELLED -> R.string.media_status_cancelled
    JobStatus.INTERRUPTED -> R.string.media_status_interrupted
}

@Composable
internal fun MediaTasks(padding: PaddingValues, onTerminal: (String?) -> Unit) {
    val runtime = mediaRuntime()
    val jobs by runtime.jobs.collectAsStateWithLifecycle()
    val (active, history) = jobs.partition { it.status.active }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var clear by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeList = rememberLazyListState()
    val historyList = rememberLazyListState()
    val host = LocalMainPagerTopBarHost.current
    if (host != null) MainPagerPageChromeEffect(host, LocalMainPageIndex.current, null, actions = {
        val actions = buildList {
            add(AppAction("terminal", stringResource(R.string.media_terminal)))
            if (history.isNotEmpty()) add(AppAction("clear", stringResource(R.string.media_history_clear), destructive = true))
        }
        TopBarActionMenu(persistentListOf(AppActionGroup("tasks", actions = actions.toImmutableList()))) { action ->
            when (action) {
                "terminal" -> onTerminal(null)
                "clear" -> clear = true
            }
        }
    }, bottomContent = {
        AppTabRow(listOf(stringResource(R.string.media_task_pending), stringResource(R.string.media_status_ok)),
            tab, { tab = it }, modifier = Modifier.fillMaxWidth(), isScrollable = false)
    })
    TaskList(if (tab == 0) active else history, if (tab == 0) activeList else historyList, padding,
        if (tab == 0) R.string.media_pending_empty else R.string.media_history_empty, runtime, onTerminal) { deleteId = it }
    val remove = deleteId
    AppAlertDialog(show = clear || remove != null, onDismissRequest = { clear = false; deleteId = null },
        title = stringResource(if (clear) R.string.media_history_clear else R.string.media_history_delete),
        text = stringResource(if (clear) R.string.media_history_clear_confirm else R.string.media_history_delete_confirm),
        confirmText = stringResource(R.string.media_confirm), dismissText = stringResource(R.string.media_cancel),
        onConfirm = {
            if (clear) runtime.removeHistory() else if (remove != null) runtime.removeHistory(remove)
            clear = false
            deleteId = null
        }, onDismiss = { clear = false; deleteId = null })
}

@Composable
private fun TaskList(jobs: List<MediaJob>, state: LazyListState, padding: PaddingValues, emptyLabel: Int,
                     runtime: MediaRuntime, onTerminal: (String?) -> Unit, onDelete: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().consumeWindowInsets(padding), state = state,
        contentPadding = adaptiveContentPadding(top = padding.calculateTopPadding() + 12.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (jobs.isEmpty()) item { AppText(stringResource(emptyLabel)) }
        items(jobs, key = { it.id }) { JobCard(it, runtime, onTerminal, onDelete) }
    }
}

@Composable
private fun JobCard(job: MediaJob, runtime: MediaRuntime, onTerminal: (String?) -> Unit, onDelete: (String) -> Unit) {
    val context = LocalContext.current
    SplicedColumnGroup {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AppText(job.source.name, style = LegadoTheme.typography.titleMedium)
            val label = stringResource(job.status.label)
            val percent = job.progress?.takeIf { job.status == JobStatus.RUNNING }?.let {
                java.text.NumberFormat.getPercentInstance().format(it / 100.0)
            }
            AppText(listOfNotNull(stringResource(job.operation.titleRes), job.format.label, label, percent).joinToString(" · "),
                style = LegadoTheme.typography.bodySmall)
            if (job.status == JobStatus.RUNNING) {
                AppLinearProgressIndicator(Modifier.fillMaxWidth(), job.progress?.div(100f))
            }
            job.outputName?.let { AppText(it, style = LegadoTheme.typography.bodySmall) }
            job.error?.let { error ->
                AppText(stringResource(when (error) {
                    JobError.INPUT -> R.string.media_error_input
                    JobError.EXPORT -> R.string.media_error_export
                    JobError.ENGINE -> R.string.media_error_engine
                    JobError.INTERRUPTED -> R.string.media_error_interrupted
                }), color = LegadoTheme.colorScheme.error)
            }
        }
        when (job.status) {
            JobStatus.QUEUED, JobStatus.RUNNING -> ClickableSettingItem(stringResource(R.string.media_cancel)) { runtime.cancel(job.id) }
            JobStatus.SUCCEEDED -> {
                ClickableSettingItem(stringResource(R.string.media_open)) { accessOutput(context, job, false) }
                ClickableSettingItem(stringResource(R.string.media_share)) { accessOutput(context, job, true) }
            }
            else -> ClickableSettingItem(stringResource(R.string.media_retry)) { runtime.retry(job) }
        }
        ClickableSettingItem(stringResource(R.string.media_terminal)) { onTerminal(job.id) }
        if (!job.status.active) ClickableSettingItem(stringResource(R.string.media_history_delete)) { onDelete(job.id) }
    }
}

private fun accessOutput(context: Context, job: MediaJob, share: Boolean) {
    val uri = job.output?.let(Uri::parse) ?: return
    val action = if (share) Intent(Intent.ACTION_SEND).setType(job.format.mime).putExtra(Intent.EXTRA_STREAM, uri) else
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, job.format.mime)
    action.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    action.clipData = ClipData.newRawUri(job.outputName, uri)
    runCatching { context.startActivity(if (share) Intent.createChooser(action, null) else action) }
        .onFailure { Toast.makeText(context, R.string.media_open_failed, Toast.LENGTH_SHORT).show() }
}

@Composable
internal fun TerminalPage(initialJob: String?, onBack: () -> Unit) {
    val runtime = mediaRuntime()
    val context = LocalContext.current
    val jobs by runtime.jobs.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf(initialJob) }
    val id = selected?.takeIf { selectedId -> jobs.any { it.id == selectedId } } ?: jobs.firstOrNull { it.status == JobStatus.RUNNING }?.id ?: jobs.firstOrNull()?.id
    val running = jobs.any { it.id == id && it.status == JobStatus.RUNNING }
    var follow by rememberSaveable { mutableStateOf(true) }
    val lines by produceState(emptyList<String>(), id, running) {
        value = emptyList()
        if (id != null) {
            val log = runtime.files.log(id)
            var previousLength = -1L
            do {
                val length = log.length()
                if (length != previousLength) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { log.bufferedReader().useLines { it.toList() } }.getOrDefault(emptyList())
                    }
                    previousLength = length
                }
                if (running) delay(650)
            } while (running)
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(lines.size, follow) { if (follow && lines.isNotEmpty()) list.scrollToItem(lines.size) }
    MediaPage(stringResource(R.string.media_terminal), onBack) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().consumeWindowInsets(padding), state = list,
            contentPadding = adaptiveContentPadding(top = padding.calculateTopPadding() + 12.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        ) {
            item {
                if (id != null) SplicedColumnGroup {
                    MediaChoice(stringResource(R.string.media_pick_task), id, jobs.map { it.id to
                        "${it.source.name} · ${it.format.label} · ${it.id.take(8)}" }) { selected = it }
                    SwitchSettingItem(title = stringResource(R.string.media_follow), checked = follow, onCheckedChange = { follow = it })
                    if (lines.isNotEmpty()) ClickableSettingItem(stringResource(R.string.media_copy)) {
                        val text = lines.joinToString("\n").takeLast(300_000)
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("FFmpeg", text))
                        Toast.makeText(context, R.string.media_copied, Toast.LENGTH_SHORT).show()
                    }
                }
                if (lines.isEmpty()) AppText(stringResource(R.string.media_terminal_empty), Modifier.padding(top = 12.dp))
            }
            items(lines.size) { index ->
                AppText(lines[index], modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 1.dp),
                    style = LegadoTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        }
    }
}
