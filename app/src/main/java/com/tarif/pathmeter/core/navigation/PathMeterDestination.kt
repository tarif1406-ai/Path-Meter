package com.tarif.pathmeter.core.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

object PathMeterRoutes {
    const val SPEED = "speed"
    const val TRACK = "track"
    const val STATISTICS = "statistics"
    const val HISTORY = "history"
    const val OFFLINE_MAPS = "offline_maps"
    const val SETTINGS = "settings"
    const val GPS_INFO = "gps_info"
}

enum class MainTabDestination(
    val route: String,
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    SPEED(
        route = PathMeterRoutes.SPEED,
        labelRes = R.string.nav_speed,
        selectedIcon = Icons.Rounded.Speed,
        unselectedIcon = Icons.Outlined.Speed,
    ),
    TRACK(
        route = PathMeterRoutes.TRACK,
        labelRes = R.string.nav_track,
        selectedIcon = Icons.Rounded.Route,
        unselectedIcon = Icons.Outlined.Route,
    ),
    STATISTICS(
        route = PathMeterRoutes.STATISTICS,
        labelRes = R.string.nav_statistics,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
    ),
    HISTORY(
        route = PathMeterRoutes.HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
    ),
    OFFLINE_MAPS(
        route = PathMeterRoutes.OFFLINE_MAPS,
        labelRes = R.string.nav_maps,
        selectedIcon = Icons.Rounded.Map,
        unselectedIcon = Icons.Outlined.Map,
    ),
    SETTINGS(
        route = PathMeterRoutes.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
    ),
}
