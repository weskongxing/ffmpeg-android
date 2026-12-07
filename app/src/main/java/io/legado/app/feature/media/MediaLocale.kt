package io.legado.app.feature.media

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import kotlinx.serialization.json.Json

internal fun localizedContext(context: Context): Context {
    if (Build.VERSION.SDK_INT >= 33) return context
    val settings = context.getSharedPreferences("media_settings", Context.MODE_PRIVATE).getString("settings", "{}")
    val language = runCatching { Json.decodeFromString<MediaPreferences>(settings ?: "{}").language }.getOrDefault("")
    return if (language.isEmpty()) context else context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocales(LocaleList.forLanguageTags(language)) },
    )
}

internal fun appLanguage(context: Context, saved: String): String = if (Build.VERSION.SDK_INT >= 33) {
    context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
} else saved

internal fun applyLanguage(context: android.app.Activity, language: String) {
    if (Build.VERSION.SDK_INT >= 33) {
        context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language)
    } else context.recreate()
}
