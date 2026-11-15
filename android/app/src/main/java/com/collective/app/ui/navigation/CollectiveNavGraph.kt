package com.collective.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.collective.app.R
import com.collective.app.ui.admin.AdminScreen
import com.collective.app.ui.auth.LoginScreen
import com.collective.app.ui.auth.RegisterScreen
import com.collective.app.ui.components.FullScreenLoading
import com.collective.app.ui.components.OfflineBanner
import com.collective.app.ui.components.ReadableWidth
import com.collective.app.ui.home.HomeScreen
import com.collective.app.notifications.ActiveChat
import com.collective.app.ui.messages.ChatScreen
import com.collective.app.ui.messages.MessagesScreen
import com.collective.app.ui.onboarding.OnboardingScreen
import com.collective.app.ui.profile.BlockedUsersScreen
import com.collective.app.ui.profile.DeleteAccountScreen
import com.collective.app.ui.profile.DriverVerificationScreen
import com.collective.app.ui.reviews.ReviewsScreen
import com.collective.app.ui.profile.EditProfileScreen
import com.collective.app.ui.profile.HistoryScreen
import com.collective.app.ui.profile.ProfileScreen
import com.collective.app.ui.profile.SettingsScreen
import com.collective.app.ui.services.CreateServiceScreen
import com.collective.app.ui.services.ServiceDetailScreen
import com.collective.app.ui.services.ServicesScreen
import com.collective.app.ui.transport.OfferRideScreen
import com.collective.app.ui.transport.TransportScreen
import java.net.URLDecoder

@Composable
fun CollectiveNavGraph(
    navController: NavHostController = rememberNavController(),
    /** A screen a tapped notification asked for; opened once the graph is up, if someone is signed in. */
    openRoute: String? = null,
    onRouteOpened: () -> Unit = {},
    authGateViewModel: AuthGateViewModel = hiltViewModel(),
    connectivityViewModel: ConnectivityViewModel = hiltViewModel(),
) {
    val startDestinationState by authGateViewModel.startDestination.collectAsState()
    val isOnline by connectivityViewModel.isOnline.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val wideWindow = LocalConfiguration.current.screenWidthDp >= WIDE_WINDOW_DP
    val showBottomBar = backStackEntry?.destination?.hierarchy?.any { destination ->
        destination.route in Screen.bottomNavRoutes
    } == true

    if (startDestinationState == StartDestination.LOADING) {
        FullScreenLoading()
        return
    }

    val startRoute = when (startDestinationState) {
        StartDestination.ONBOARDING -> Screen.Onboarding.route
        StartDestination.LOGIN -> Screen.Login.route
        StartDestination.HOME -> Screen.Home.route
        StartDestination.LOADING -> Screen.Login.route
    }

    // A tapped notification: open its screen (History, a chat, reviews) on top of where the app is.
    LaunchedEffect(openRoute, startDestinationState) {
        val route = openRoute ?: return@LaunchedEffect
        if (authGateViewModel.isSignedIn) {
            // Wait a frame so the NavHost (laid out in the Scaffold below) has its graph.
            withFrameNanos { }
            runCatching { navController.navigate(route) { launchSingleTop = true } }
        }
        onRouteOpened()
    }

    Scaffold(
        topBar = {
            // One banner for the whole app: everything keeps working offline
            // (Firestore serves saved data and queues changes), so the user
            // just needs to know why nothing new is arriving.
            if (!isOnline) {
                Box(modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant).statusBarsPadding()) {
                    OfflineBanner(message = stringResource(R.string.offline_global_banner))
                }
            }
        },
        // Phones get the bottom bar; tablets, foldables and landscape (600dp+ wide)
        // get a navigation rail down the side instead, as Material recommends.
        bottomBar = { if (showBottomBar && !wideWindow) CollectiveBottomNavBar(navController) },
    ) { padding ->
        // consumeWindowInsets: the insets this Scaffold already padded for
        // (status bar, nav bar, bottom nav) mustn't be added again by the
        // screens' own top bars and bottom action bars.
        Row(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            if (showBottomBar && wideWindow) CollectiveNavigationRail(navController)
            NavHost(
                navController = navController,
                startDestination = startRoute,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                composable(Screen.Onboarding.route) { ReadableWidth {
                    OnboardingScreen(
                        onFinished = {
                            // Replayed from Settings: go back there. First run: on to Login.
                            if (navController.previousBackStackEntry != null) {
                                navController.popBackStack()
                            } else {
                                navController.navigate(Screen.Login.route) {
                                    popUpTo(Screen.Onboarding.route) { inclusive = true }
                                }
                            }
                        },
                    )
                } }
                composable(Screen.Login.route) { ReadableWidth {
                    LoginScreen(
                        onLoginSuccess = {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Login.route) { inclusive = true }
                            }
                        },
                        onNavigateToRegister = { navController.navigate(Screen.Register.route) },
                    )
                } }
                composable(Screen.Register.route) { ReadableWidth {
                    RegisterScreen(
                        onRegisterSuccess = {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Login.route) { inclusive = true }
                            }
                        },
                        onNavigateToLogin = { navController.popBackStack() },
                    )
                } }
                composable(Screen.Home.route) { ReadableWidth {
                    HomeScreen(
                        onOpenServices = { navController.navigate(Screen.Services.route) },
                        onOpenTransport = { navController.navigate(Screen.Transport.route) },
                        onOpenServiceDetail = { id -> navController.navigate(Screen.ServiceDetail.createRoute(id)) },
                        onOfferService = { navController.navigate(Screen.CreateService.route) },
                        onOfferRide = { navController.navigate(Screen.OfferRide.route) },
                        onOpenHistory = { navController.navigate(Screen.History.route) },
                    )
                } }

                composable(Screen.Services.route) { ReadableWidth {
                    ServicesScreen(
                        onOpenService = { id -> navController.navigate(Screen.ServiceDetail.createRoute(id)) },
                        onCreateService = { navController.navigate(Screen.CreateService.route) },
                    )
                } }
                composable(Screen.ServiceDetail.route) { entry ->
                    ServiceDetailScreen(
                        onBack = { navController.popFrom(entry) },
                        onMessageProvider = { userId, userName ->
                            navController.navigate(Screen.Chat.createRoute(userId, userName))
                        },
                        // After booking: straight to the bookings, or home - not back to the listing.
                        onViewBookings = {
                            navController.navigate(Screen.History.route) {
                                popUpTo(Screen.ServiceDetail.route) { inclusive = true }
                            }
                        },
                        onGoHome = {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Home.route) { inclusive = true }
                            }
                        },
                        onEdit = { serviceId -> navController.navigate(Screen.EditService.createRoute(serviceId)) },
                        onOpenReviews = { userId, name -> navController.navigate(Screen.Reviews.createRoute(userId, name)) },
                    )
                }
                composable(Screen.CreateService.route) { entry ->
                    CreateServiceScreen(
                        onBack = { navController.popFrom(entry) },
                        onServiceCreated = { navController.popFrom(entry) },
                    )
                }
                composable(Screen.EditService.route) { entry ->
                    CreateServiceScreen(
                        onBack = { navController.popFrom(entry) },
                        onServiceCreated = { navController.popFrom(entry) },
                        editServiceId = entry.arguments?.getString("serviceId"),
                    )
                }

                composable(Screen.Transport.route) {
                    TransportScreen(onOfferRide = { navController.navigate(Screen.OfferRide.route) })
                }
                composable(Screen.OfferRide.route) { entry ->
                    OfferRideScreen(
                        onBack = { navController.popFrom(entry) },
                        onRideOffered = { navController.popFrom(entry) },
                        onGetVerified = { navController.navigate(Screen.DriverVerification.route) },
                    )
                }

                composable(Screen.Messages.route) { ReadableWidth {
                    MessagesScreen(
                        onOpenChat = { userId, userName -> navController.navigate(Screen.Chat.createRoute(userId, userName)) },
                    )
                } }
                composable(Screen.Chat.route) { entry ->
                    // While this chat is open, its new messages don't also need a notification.
                    val otherUserId = entry.arguments?.getString("userId")
                    DisposableEffect(otherUserId) {
                        ActiveChat.otherUserId = otherUserId
                        onDispose { if (ActiveChat.otherUserId == otherUserId) ActiveChat.otherUserId = null }
                    }
                    val userName = URLDecoder.decode(entry.arguments?.getString("userName").orEmpty(), "UTF-8")
                    ChatScreen(
                        userName = userName.takeIf { it != Screen.Chat.NO_NAME }.orEmpty(),
                        onBack = { navController.popFrom(entry) },
                    )
                }

                composable(Screen.Profile.route) { ReadableWidth {
                    ProfileScreen(
                        onOpenSettings = { navController.navigate(Screen.Settings.route) },
                        onOpenHistory = { navController.navigate(Screen.History.route) },
                        onOpenAdmin = { navController.navigate(Screen.Admin.route) },
                        onOpenReviews = { userId, name -> navController.navigate(Screen.Reviews.createRoute(userId, name)) },
                    )
                } }
                composable(Screen.EditProfile.route) { entry ->
                    EditProfileScreen(
                        onBack = { navController.popFrom(entry) },
                        onSaved = { navController.popFrom(entry) },
                    )
                }
                composable(Screen.Settings.route) { entry ->
                    SettingsScreen(
                        onBack = { navController.popFrom(entry) },
                        onEditProfile = { navController.navigate(Screen.EditProfile.route) },
                        onBlockedUsers = { navController.navigate(Screen.BlockedUsers.route) },
                        onSignedOut = {
                            navController.navigate(Screen.Login.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onDeleteAccount = { navController.navigate(Screen.DeleteAccount.route) },
                        onShowIntro = { navController.navigate(Screen.Onboarding.route) },
                        onDriverVerification = { navController.navigate(Screen.DriverVerification.route) },
                    )
                }
                composable(Screen.DriverVerification.route) { entry ->
                    DriverVerificationScreen(onBack = { navController.popFrom(entry) })
                }
                composable(Screen.Reviews.route) { entry ->
                    val name = URLDecoder.decode(entry.arguments?.getString("name").orEmpty(), "UTF-8")
                    ReviewsScreen(
                        name = name.takeIf { it != Screen.Chat.NO_NAME }.orEmpty(),
                        onBack = { navController.popFrom(entry) },
                    )
                }
                composable(Screen.DeleteAccount.route) { entry ->
                    DeleteAccountScreen(
                        onBack = { navController.popFrom(entry) },
                        onDeleted = {
                            navController.navigate(Screen.Login.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                    )
                }
                composable(Screen.BlockedUsers.route) { entry ->
                    BlockedUsersScreen(onBack = { navController.popFrom(entry) })
                }
                composable(Screen.History.route) { entry ->
                    HistoryScreen(onBack = { navController.popFrom(entry) })
                }
                composable(Screen.Admin.route) { entry ->
                    AdminScreen(onBack = { navController.popFrom(entry) })
                }
            }
        }
    }
}

/** From this width up (Material's "medium" window), the side rail replaces the bottom bar. */
const val WIDE_WINDOW_DP = 600

/**
 * Pops [entry] only while it's the screen in front. A double-tap on a back
 * arrow (or Save then back) would otherwise pop twice and leave the screen
 * *underneath* as well.
 */
private fun NavHostController.popFrom(entry: NavBackStackEntry) {
    if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) popBackStack()
}
