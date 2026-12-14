package io.legado.app.help.config

import androidx.annotation.Keep
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import io.legado.app.domain.model.settings.ThemeExportData
import io.legado.app.utils.GSON
object ThemeImportExport {

    private fun parseThemeData(json: String): ThemeExportData? {
        val root = JsonParser.parseString(json).asJsonObject
        return when {
            root.has("appTheme") && root.has("themeMode") ->
                GSON.fromJson(root, ThemeExportData::class.java)

            root.has("a") && root.has("A") && root.has("y0") ->
                parseObfuscatedThemeV1(root)

            else -> null
        }
    }

    internal fun parseLegacyThemeData(json: String): ThemeExportData? = parseThemeData(json)

    /**
     * 兼容曾由 R8 混淆字段名导出的主题配置。
     * 该映射对应加入首页开关、但尚未加入导航顺序和日夜独立配色的旧格式。
     */
    private fun parseObfuscatedThemeV1(root: JsonObject): ThemeExportData {
        val assetsType = object : TypeToken<Map<String, String>>() {}.type
        return ThemeExportData(
            appTheme = root.string("a", "0"),
            themeMode = root.string("b", "0"),
            isPureBlack = root.boolean("c"),
            composeEngine = root.string("d", "material"),
            paletteStyle = root.string("e", "tonalSpot"),
            materialVersion = root.string("f", "material3"),
            customMode = root.nullableString("g"),
            customContrast = root.string("h", "Default"),
            launcherIcon = root.string("i", "ic_launcher"),
            isPredictiveBackEnabled = root.boolean("j", true),
            fontScale = root.int("k", 10),
            enableDeepPersonalization = root.boolean("l"),
            cPrimary = root.int("m"),
            cNPrimary = root.int("n"),
            themeColor = root.int("o"),
            secondaryThemeColor = root.int("p"),
            primaryTextColor = root.int("q"),
            secondaryTextColor = root.int("r"),
            themeBackgroundColor = root.int("s"),
            labelContainerColor = root.int("t"),
            containerOpacity = root.int("v", 100),
            enableItemDivider = root.boolean("w"),
            itemDividerWidth = root.float("x", 1f),
            itemDividerLength = root.float("y", 80f),
            itemDividerColor = root.int("z"),
            enableBlur = root.boolean("A"),
            enableProgressiveBlur = root.boolean("B"),
            topBarBlurRadius = root.int("C", 24),
            bottomBarBlurRadius = root.int("D", 8),
            topBarBlurAlpha = root.int("E", 73),
            bottomBarBlurAlpha = root.int("F", 40),
            bottomBarLensRadius = root.float("G", 24f),
            topBarOpacity = root.int("H", 100),
            bottomBarOpacity = root.int("I", 100),
            showStatusBar = root.boolean("O", true),
            swipeAnimation = root.boolean("P", true),
            showBottomView = root.boolean("Q", true),
            useFloatingBottomBar = root.boolean("R"),
            useFloatingBottomBarLiquidGlass = root.boolean("S"),
            tabletInterface = root.string("T", "auto"),
            labelVisibilityMode = root.string("U", "auto"),
            defaultHomePage = root.string("V", "home"),
            navIconHome = root.string("W"),
            navIconSecond = root.string("X"),
            navIconThird = root.string("Y"),
            navIconMy = root.string("a0"),
            useMiuixMonet = root.boolean("b0"),
            useFlexibleTopAppBar = root.boolean("c0", true),
            bgImageLight = root.nullableString("d0"),
            bgImageDark = root.nullableString("e0"),
            bgImageBlurring = root.int("f0"),
            bgImageNBlurring = root.int("g0"),
            appFontPath = root.nullableString("h0"),
            assets = root.get("y0")?.takeUnless { it.isJsonNull }?.let {
                GSON.fromJson(it, assetsType)
            },
        )
    }

    private fun JsonObject.string(key: String, default: String = ""): String =
        get(key)?.takeUnless { it.isJsonNull }?.asString ?: default

    private fun JsonObject.nullableString(key: String): String? =
        get(key)?.takeUnless { it.isJsonNull }?.asString

    private fun JsonObject.boolean(key: String, default: Boolean = false): Boolean =
        get(key)?.takeUnless { it.isJsonNull }?.asBoolean ?: default

    private fun JsonObject.int(key: String, default: Int = 0): Int =
        get(key)?.takeUnless { it.isJsonNull }?.asInt ?: default

    private fun JsonObject.float(key: String, default: Float = 0f): Float =
        get(key)?.takeUnless { it.isJsonNull }?.asFloat ?: default

}

/**
 * 已保存的主题
 */
@Keep
data class SavedTheme(
    val name: String,
    val data: ThemeExportData,
    val packageRootPath: String? = null,
    val packageManifest: ThemePackageManifest? = null,
)
