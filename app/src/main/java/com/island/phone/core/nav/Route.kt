package com.island.phone.core.nav

sealed interface Route {
    data object Home : Route
    data object Settings : Route
    data object Account : Route
    data object ApiList : Route
    data object ApiPresets : Route
    data class ApiKindPage(val kindKey: String) : Route
    data class ApiPresetEdit(val id: String) : Route
    data class ApiModelPick(val kindKey: String) : Route
    data object SystemSettings : Route
    data object SystemNotify : Route
    data object SystemRingtone : Route
    data object SystemBackground : Route
    data object SystemBackup : Route
    data object SystemStorage : Route
}
