package io.legado.app

import android.app.Application
import io.legado.app.data.repository.AppearanceStore
import io.legado.app.domain.gateway.AppShellSettingsGateway
import io.legado.app.domain.gateway.ThemePackageSettingsGateway
import io.legado.app.domain.gateway.ThemeSettingsGateway
import io.legado.app.help.LauncherIconHelp
import io.legado.app.help.config.ThemePackageManager
import io.legado.app.ui.config.customTheme.CustomThemeViewModel
import io.legado.app.ui.config.themeConfig.ThemeConfigViewModel
import io.legado.app.ui.config.themeManage.ThemeManageViewModel
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

class App : Application() {
    internal val media by lazy { io.legado.app.feature.media.MediaRuntime(this) }
    val appearance by lazy { AppearanceStore(this) }

    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@App)
            modules(module {
                single<AppShellSettingsGateway> { appearance.appShellSettings }
                single<ThemeSettingsGateway> { appearance.themeSettings }
                single<ThemePackageSettingsGateway> { appearance }
                single { ThemePackageManager(get(), get()) }
                viewModelOf(::ThemeConfigViewModel)
                viewModelOf(::CustomThemeViewModel)
                viewModelOf(::ThemeManageViewModel)
            })
        }
        LauncherIconHelp.changeIcon(appearance.configuration.value.appShell.launcherIcon)
    }
}
