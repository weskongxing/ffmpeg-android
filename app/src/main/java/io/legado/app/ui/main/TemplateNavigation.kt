package io.legado.app.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.background
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberNavigationEventState
import androidx.navigation3.scene.rememberSceneState
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import io.legado.app.feature.template.AboutScreen
import io.legado.app.feature.media.*
import androidx.compose.ui.res.stringResource
import io.legado.app.feature.about.ThirdPartyLicensesScreen
import io.legado.app.ui.config.customTheme.CustomThemeRouteScreen
import io.legado.app.ui.config.themeConfig.ThemeConfigRouteScreen
import io.legado.app.ui.config.themeManage.ThemeManageRouteScreen
import io.legado.app.ui.theme.LocalAppUiConfiguration
import kotlinx.serialization.Serializable

@Serializable private data object Tabs : NavKey
@Serializable private data object Appearance : NavKey
@Serializable private data object CustomColors : NavKey
@Serializable private data object ThemePackages : NavKey
@Serializable private data object About : NavKey
@Serializable private data object Licenses : NavKey
@Serializable private data object Performance : NavKey
@Serializable private data object Advanced : NavKey
@Serializable private data object Storage : NavKey
@Serializable private data class Toolbox(val operation: MediaOperation) : NavKey
@Serializable private data class Logs(val job: String?) : NavKey

@Composable
internal fun TemplateNavigation(onExit: () -> Unit) {
    val shell = LocalAppUiConfiguration.current.appShell
    val backStack = rememberNavBackStack(Tabs)
    val layoutDirection = LocalLayoutDirection.current
    val displayLeft = remember { mutableFloatStateOf(0f) }
    // Let the active scene finish before NavDisplay receives a second stack mutation.
    var transitioning by remember { mutableStateOf(false) }
    var pendingBack by remember { mutableStateOf(false) }
    var activeSceneKey by remember { mutableStateOf<Any?>(null) }
    val pop: () -> Unit = {
        if (transitioning) {
            if (backStack.size > 1) pendingBack = true
        } else if (backStack.size > 1) {
            transitioning = true
            backStack.removeAt(backStack.lastIndex)
        }
    }
    val decorators = remember {
        listOf(NavigationPageSceneDecorator(displayLeft) { settledKey ->
            if (activeSceneKey == settledKey) {
                transitioning = false
                if (pendingBack) {
                    pendingBack = false
                    pop()
                }
            }
        })
    }
    val gestureInProgress = remember { mutableStateOf(false) }
    fun push(key: NavKey) {
        if (!transitioning && !gestureInProgress.value && backStack.lastOrNull() != key) {
            transitioning = true
            backStack.add(key)
        }
    }

    val entries = rememberDecoratedNavEntries(
        backStack = backStack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<Tabs> {
                MainScreen({ push(Appearance) }, { push(Performance) }, { push(Advanced) },
                     { push(About) }, onExit, { push(Storage) },
                    { push(Toolbox(it)) }, { push(Logs(it)) })
            }
            entry<Performance> { PerformancePage(pop) }
            entry<Advanced> { AdvancedPage(pop) }
            entry<Storage> { StoragePage(pop) }
            entry<Toolbox> { route ->
                MediaPage(stringResource(route.operation.titleRes), pop,
                    preview = route.operation in listOf(MediaOperation.TRIM, MediaOperation.GIF)) { padding ->
                    MediaForm(route.operation, padding)
                }
            }
            entry<Logs> { TerminalPage(it.job, pop) }
            entry<Appearance> {
                ThemeConfigRouteScreen(pop, { push(CustomColors) }, { push(ThemePackages) }, useNavigationRail = useTemplateRail())
            }
            entry<CustomColors> { CustomThemeRouteScreen(pop) }
            entry<ThemePackages> { ThemeManageRouteScreen(pop) }
            entry<About> { AboutScreen(pop) { push(Licenses) } }
            entry<Licenses> { ThirdPartyLicensesScreen(pop) }
        },
    )
    val scenes = rememberSceneState(
        entries = entries,
        sceneStrategies = remember { listOf(SinglePaneSceneStrategy()) },
        sceneDecoratorStrategies = decorators,
        onBack = pop,
    )
    val backEvents = rememberNavigationEventState(scenes)
    val backInProgress = backEvents.transitionState is NavigationEventTransitionState.InProgress
    SideEffect {
        activeSceneKey = scenes.currentScene.key
        gestureInProgress.value = backInProgress
    }
    NavigationBackHandler(
        state = backEvents,
        isBackEnabled = shell.predictiveBackEnabled && !transitioning && backStack.size > 1,
        onBackCompleted = pop,
    )
    BackHandler(enabled = (!shell.predictiveBackEnabled || transitioning) && backStack.size > 1, onBack = pop)

    NavDisplay(
        sceneState = scenes,
        navigationEventState = backEvents,
        modifier = Modifier.background(io.legado.app.ui.theme.LegadoTheme.colorScheme.background)
            .onGloballyPositioned { displayLeft.floatValue = it.positionInRoot().x },
        transitionSpec = {
            navigationPreset(shell.navigationAnimationStyle, true, layoutDirection,
                enabled = shell.navigationAnimationEnabled) ?: (fadeIn() togetherWith fadeOut())
        },
        popTransitionSpec = {
            navigationPreset(shell.navigationAnimationStyle, false, layoutDirection,
                enabled = shell.navigationAnimationEnabled) ?: (fadeIn() togetherWith fadeOut())
        },
        predictivePopTransitionSpec = { edge ->
            if (shell.predictiveBackEnabled) {
                navigationPreset(shell.navigationAnimationStyle, false, layoutDirection, edge,
                    shell.navigationAnimationEnabled) ?: (fadeIn() togetherWith fadeOut())
            } else EnterTransition.None togetherWith ExitTransition.None
        },
    )
}
