package com.oklookat.spectra.model

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.oklookat.spectra.R

enum class Screen(
    val route: String,
    val icon: ImageVector,
    @StringRes val labelRes: Int,
    val showInNav: Boolean = true
) {
    Main("main", Icons.Outlined.Home, R.string.home),
    Profiles("profiles", Icons.Outlined.Person, R.string.profiles),
    Logs("logs", Icons.AutoMirrored.Outlined.List, R.string.logs, showInNav = false),
    Settings("settings", Icons.Outlined.Settings, R.string.settings),
    Resources("resources", Icons.Outlined.Folder, R.string.resources, showInNav = false),
    ShareHotspot("share_hotspot", Icons.Outlined.Settings, R.string.share_vpn_hotspot, showInNav = false),
    ShareUsb("share_usb", Icons.Outlined.Settings, R.string.share_vpn_usb, showInNav = false),
    AppRouting("app_routing", Icons.Outlined.Settings, R.string.app_routing, showInNav = false);

    companion object {
        fun fromRoute(route: String?): Screen = entries.find { it.route == route } ?: Main
    }
}
