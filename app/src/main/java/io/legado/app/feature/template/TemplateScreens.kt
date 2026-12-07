package io.legado.app.feature.template

import android.widget.ImageView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.ui.theme.LegadoTheme
import io.legado.app.ui.theme.adaptiveContentPadding
import io.legado.app.ui.widget.components.AppScaffold
import io.legado.app.ui.widget.components.SplicedColumnGroup
import io.legado.app.ui.widget.components.settingItem.ClickableSettingItem
import io.legado.app.ui.widget.components.text.AppText
import io.legado.app.ui.widget.components.topbar.GlassMediumFlexibleTopAppBar
import io.legado.app.ui.widget.components.topbar.TopBarNavigationButton

@Composable
internal fun MyScreen(padding: PaddingValues, onSettings: () -> Unit, onAbout: () -> Unit, onExit: () -> Unit, onStorage: () -> Unit) {
    PageContent(padding) {
        SplicedColumnGroup {
            ClickableSettingItem(title = stringResource(R.string.setting), onClick = onSettings)
            ClickableSettingItem(title = stringResource(R.string.media_storage), onClick = onStorage)
            ClickableSettingItem(title = stringResource(R.string.about), onClick = onAbout)
            ClickableSettingItem(title = stringResource(R.string.exit), onClick = onExit)
        }
    }
}

@Composable
internal fun AboutScreen(onBack: () -> Unit, onLicenses: () -> Unit) {
    val links = LocalUriHandler.current
    TemplatePage(stringResource(R.string.about), onBack) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AndroidView(
                factory = { context -> ImageView(context).apply { setImageResource(R.mipmap.ic_launcher) } },
                modifier = Modifier.size(88.dp),
            )
            AppText(stringResource(R.string.app_name), style = LegadoTheme.typography.headlineSmall)
            AppText(stringResource(R.string.template_version, BuildConfig.VERSION_NAME))
        }
        AppText(stringResource(R.string.media_about))
        AppText(stringResource(R.string.template_attribution))
        SplicedColumnGroup {
            ClickableSettingItem(title = stringResource(R.string.media_upstream)) { links.openUri("https://ffmpeg.org/") }
            ClickableSettingItem(title = stringResource(R.string.media_engine_source)) { links.openUri("https://github.com/ffmpegkit-maintained/ffmpeg") }
            ClickableSettingItem(title = stringResource(R.string.template_licenses), onClick = onLicenses)
        }
    }
}

@Composable
private fun TemplatePage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    AppScaffold(topBar = {
        GlassMediumFlexibleTopAppBar(title = title, navigationIcon = { TopBarNavigationButton(onClick = onBack) })
    }) { padding -> PageContent(padding, content) }
}

@Composable
private fun PageContent(padding: PaddingValues, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
            adaptiveContentPadding(top = padding.calculateTopPadding() + 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}
