package com.collective.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.collective.app.R

private data class BottomNavItem(val screen: Screen, val labelRes: Int, val icon: ImageVector)

private val bottomNavItems = listOf(
    BottomNavItem(Screen.Home, R.string.nav_home, Icons.Filled.Home),
    BottomNavItem(Screen.Services, R.string.nav_services, Icons.Filled.Storefront),
    BottomNavItem(Screen.Transport, R.string.nav_transport, Icons.Filled.DirectionsCar),
    BottomNavItem(Screen.Messages, R.string.nav_messages, Icons.Filled.Chat),
    BottomNavItem(Screen.Profile, R.string.nav_profile, Icons.Filled.Person),
)

@Composable
fun CollectiveBottomNavBar(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        bottomNavItems.forEach { item ->
            val selected = currentDestination?.hierarchy?.any { it.route == item.screen.route } == true
            NavigationBarItem(
                selected = selected,
                onClick = { navController.navigateToTab(item.screen) },
                icon = { Icon(item.icon, contentDescription = stringResourceCompat(item.labelRes)) },
                label = { Text(stringResourceCompat(item.labelRes)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
    }
}

/**
 * The same five destinations as a side rail, for wide windows (tablets,
 * foldables opened, landscape) - Material's pattern instead of a stretched
 * phone bottom bar.
 */
@Composable
fun CollectiveNavigationRail(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxHeight(),
    ) {
        Spacer(modifier = Modifier.weight(1f))
        bottomNavItems.forEach { item ->
            val selected = currentDestination?.hierarchy?.any { it.route == item.screen.route } == true
            NavigationRailItem(
                selected = selected,
                onClick = { navController.navigateToTab(item.screen) },
                icon = { Icon(item.icon, contentDescription = stringResourceCompat(item.labelRes)) },
                label = { Text(stringResourceCompat(item.labelRes)) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                ),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

/** Switches tab the way Material expects: one copy of each tab, its scroll state kept. */
private fun NavHostController.navigateToTab(screen: Screen) {
    navigate(screen.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

// Small indirection so this file doesn't need androidx.compose.ui.res.stringResource imported twice above.
@Composable
private fun stringResourceCompat(resId: Int) = androidx.compose.ui.res.stringResource(id = resId)
