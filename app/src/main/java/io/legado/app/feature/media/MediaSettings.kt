package io.legado.app.feature.media

import android.Manifest
import androidx.compose.foundation.layout.PaddingValues
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.legado.app.ui.widget.components.title.AdaptiveTitle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.legado.app.App
import io.legado.app.R
import io.legado.app.help.LauncherIconHelp
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.alert.AppAlertDialog
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.settingItem.SwitchSettingItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MediaSettings(
    padding: PaddingValues,
    onAppearance: () -> Unit,
    onPerformance: () -> Unit,
    onStorage: () -> Unit,
    onAdvanced: () -> Unit,
    onAbout: () -> Unit,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var reset by rememberSaveable { mutableStateOf(false) }
    MediaColumn(padding) {
        SplicedColumnGroup {
            ClickableSettingItem(stringResource(R.string.theme_setting), onClick = onAppearance)
            ClickableSettingItem(stringResource(R.string.media_performance), onClick = onPerformance)
            ClickableSettingItem(stringResource(R.string.media_storage), onClick = onStorage)
            ClickableSettingItem(stringResource(R.string.media_advanced), onClick = onAdvanced)
            ClickableSettingItem(stringResource(R.string.about), onClick = onAbout)
        }
        SplicedColumnGroup {
            ClickableSettingItem(stringResource(R.string.media_reset)) { reset = true }
            ClickableSettingItem(stringResource(R.string.exit), onClick = onExit)
        }
    }
    AppAlertDialog(show = reset, onDismissRequest = { reset = false }, title = stringResource(R.string.media_reset),
        text = stringResource(R.string.media_reset_confirm), confirmText = stringResource(R.string.media_confirm),
        dismissText = stringResource(R.string.media_cancel), onDismiss = { reset = false }, onConfirm = {
            reset = false
            scope.launch {
                runCatching {
                    val language = appLanguage(context, app.media.preferences.value.language)
                    app.appearance.resetAll()
                    LauncherIconHelp.changeIcon(app.appearance.configuration.value.appShell.launcherIcon)
                    app.media.updatePreferences { MediaPreferences() }
                    if (language.isNotEmpty()) activity?.let { applyLanguage(it, "") }
                }.onFailure { Toast.makeText(context, R.string.media_reset_failed, Toast.LENGTH_SHORT).show() }
            }
        })
}

@Composable
internal fun PerformancePage(onBack: () -> Unit) {
    val runtime = mediaRuntime()
    val preferences by runtime.preferences.collectAsStateWithLifecycle()
    MediaPage(stringResource(R.string.media_performance), onBack) { padding ->
        MediaColumn(padding) {
            SplicedColumnGroup {
                MediaChoice(stringResource(R.string.media_threads), preferences.threads.toString(),
                    listOf(0, 1, 2, 4, 6, 8, 12, 16).map { it.toString() to if (it == 0) stringResource(R.string.media_auto) else it.toString() },
                    stringResource(R.string.media_threads_hint)) { count -> runtime.updatePreferences { it.copy(threads = count.toInt()) } }
                SwitchSettingItem(title = stringResource(R.string.media_hardware), description = stringResource(R.string.media_hardware_hint),
                    checked = preferences.hardware, onCheckedChange = { enabled -> runtime.updatePreferences { it.copy(hardware = enabled) } })
                MediaChoice(stringResource(R.string.media_schedule), preferences.shortFirst.toString(), listOf(
                    "false" to stringResource(R.string.media_fifo), "true" to stringResource(R.string.media_short_first),
                )) { value -> runtime.updatePreferences { it.copy(shortFirst = value.toBoolean()) } }
            }
        }
    }
}

@Composable
internal fun AdvancedPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val runtime = mediaRuntime()
    val preferences by runtime.preferences.collectAsStateWithLifecycle()
    val manager = context.getSystemService(NotificationManager::class.java)
    var notificationsAllowed by remember { mutableStateOf(manager.areNotificationsEnabled()) }
    var liveAllowed by remember { mutableStateOf(Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsAllowed = manager.areNotificationsEnabled()
        liveAllowed = Build.VERSION.SDK_INT >= 36 && manager.canPostPromotedNotifications()
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsAllowed = it }
    MediaPage(stringResource(R.string.media_advanced), onBack) { padding ->
        MediaColumn(padding) {
            SplicedColumnGroup {
                MediaChoice(stringResource(R.string.media_language), appLanguage(context, preferences.language), listOf(
                    "" to stringResource(R.string.media_system), "zh-CN" to stringResource(R.string.media_new_locale_chinese),
                    "en" to stringResource(R.string.media_new_locale_english),
                ), commitAfterDismiss = true) { language ->
                    runtime.updatePreferences { it.copy(language = language) }
                    activity?.let { applyLanguage(it, language) }
                }
                SwitchSettingItem(title = stringResource(R.string.media_background), description = stringResource(R.string.media_background_hint),
                    checked = preferences.background, onCheckedChange = { enabled -> runtime.updatePreferences { it.copy(background = enabled) } })
            }
            AdaptiveTitle(stringResource(R.string.media_notification_section))
            SplicedColumnGroup {
                MediaChoice(stringResource(R.string.media_notification_style), preferences.notificationStyle.name, listOf(
                    ProgressStyle.NORMAL.name to stringResource(R.string.media_notification_normal),
                    ProgressStyle.LIVE.name to stringResource(R.string.media_notification_live),
                ), description = when {
                    Build.VERSION.SDK_INT < 36 -> stringResource(R.string.media_notification_legacy)
                    preferences.notificationStyle == ProgressStyle.LIVE && !liveAllowed -> stringResource(R.string.media_notification_live_blocked)
                    else -> null
                }) { value ->
                    runtime.updatePreferences { it.copy(notificationStyle = ProgressStyle.valueOf(value)) }
                    if (!notificationsAllowed && Build.VERSION.SDK_INT >= 33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                ClickableSettingItem(stringResource(R.string.media_notification_permission)) {
                    if (Build.VERSION.SDK_INT >= 33 && !notificationsAllowed) {
                        request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
                if (Build.VERSION.SDK_INT >= 36 && preferences.notificationStyle == ProgressStyle.LIVE && !liveAllowed) {
                    ClickableSettingItem(stringResource(R.string.media_notification_system_live)) {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        runCatching { context.startActivity(intent) }.onFailure {
                            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StoragePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val runtime = mediaRuntime()
    val preferences by runtime.preferences.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    check(DocumentFile.fromTreeUri(context, uri)?.canWrite() == true)
                }
            }.onSuccess { runtime.updatePreferences { it.copy(directory = uri.toString()) } }
                .onFailure { Toast.makeText(context, R.string.media_invalid_dir, Toast.LENGTH_SHORT).show() }
        }
    }
    val directory by produceState<String?>(null, preferences.directory) {
        value = preferences.directory?.let { withContext(Dispatchers.IO) { runCatching { runtime.files.directoryName(it) }.getOrNull() ?: it } }
    }
    MediaPage(stringResource(R.string.media_storage), onBack) { padding ->
        MediaColumn(padding) {
            SplicedColumnGroup {
                ClickableSettingItem(stringResource(R.string.media_directory), description = directory ?: stringResource(
                    if (Build.VERSION.SDK_INT >= 29) R.string.media_default_dir else R.string.media_private_dir)) { picker.launch(null) }
                if (preferences.directory != null) ClickableSettingItem(stringResource(R.string.media_default_location)) {
                    runtime.updatePreferences { it.copy(directory = null) }
                }
                ClickableSettingItem(stringResource(R.string.media_cache), description = stringResource(R.string.media_cache_hint)) {
                    scope.launch {
                        val removed = runtime.clearCache()
                        Toast.makeText(context, context.getString(R.string.media_cleaned, removed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }
}
