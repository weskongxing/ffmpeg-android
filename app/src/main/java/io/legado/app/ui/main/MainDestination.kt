package io.legado.app.ui.main

import androidx.annotation.StringRes
import io.legado.app.R
import kotlinx.collections.immutable.persistentListOf

sealed class MainDestination(
    val route: String,
    @StringRes val labelId: Int
) {
    object Home : MainDestination(
        route = "home",
        labelId = R.string.media_convert
    )

    object Second : MainDestination(
        route = "second",
        labelId = R.string.template_tab_two
    )

    object Third : MainDestination(
        route = "third",
        labelId = R.string.template_tab_three
    )

    object My : MainDestination(
        route = "my",
        labelId = R.string.my
    )

    companion object {
        val mainDestinations = persistentListOf<MainDestination>(Home, Second, Third, My)

        // Old theme archives used these names for the same icon slots.
        fun normalizeRoute(route: String): String = when (route.trim()) {
            "bookshelf" -> Second.route
            "explore" -> Third.route
            else -> route.trim()
        }

        fun ordered(order: String): List<MainDestination> {
            val byRoute = mainDestinations.associateBy { it.route }
            val ordered = order
                .split(',')
                .map(::normalizeRoute)
                .distinct()
                .mapNotNull(byRoute::get)
            return ordered + mainDestinations.filterNot { it in ordered }
        }
    }
}
