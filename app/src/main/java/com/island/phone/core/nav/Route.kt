package com.island.phone.core.nav

sealed interface Route {
    data object Home : Route
    data object Settings : Route
    data object Account : Route
}
