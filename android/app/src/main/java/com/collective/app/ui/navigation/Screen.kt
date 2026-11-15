package com.collective.app.ui.navigation

/**
 * Route definitions - mirrors the Navigation Flow Diagram in the Part 1
 * design doc: Login -> {Services, Transport, Messages, Profile}, each with
 * their own Details/Book/Create sub-screens.
 */
sealed class Screen(val route: String) {
    data object Login : Screen("login")
    data object Register : Screen("register")
    data object Onboarding : Screen("onboarding")

    data object Home : Screen("home")

    data object Services : Screen("services")
    data object ServiceDetail : Screen("services/{serviceId}") {
        fun createRoute(serviceId: String) = "services/$serviceId"
    }
    data object CreateService : Screen("services/create")
    data object EditService : Screen("services/edit/{serviceId}") {
        fun createRoute(serviceId: String) = "services/edit/$serviceId"
    }

    data object Transport : Screen("transport")
    data object OfferRide : Screen("transport/offer")

    data object Messages : Screen("messages")
    data object Chat : Screen("messages/{userId}/{userName}") {
        /** Stands in for a blank name: an empty path segment wouldn't match this route at all. */
        const val NO_NAME = "-"

        fun createRoute(userId: String, userName: String) =
            "messages/$userId/${java.net.URLEncoder.encode(userName.ifBlank { NO_NAME }, "UTF-8")}"
    }

    data object Profile : Screen("profile")
    data object EditProfile : Screen("profile/edit")
    data object Settings : Screen("profile/settings")
    data object BlockedUsers : Screen("profile/settings/blocked")
    data object DeleteAccount : Screen("profile/settings/delete")
    data object DriverVerification : Screen("profile/settings/driver")
    data object Reviews : Screen("users/{userId}/reviews/{name}") {
        fun createRoute(userId: String, name: String) =
            "users/$userId/reviews/${java.net.URLEncoder.encode(name.ifBlank { Chat.NO_NAME }, "UTF-8")}"
    }
    data object History : Screen("profile/history")
    data object Admin : Screen("profile/admin")

    companion object {
        /**
         * Routes that show the bottom navigation bar. Computed lazily (rather
         * than eagerly in the companion's own init) so it's evaluated after
         * Screen's static initializer has fully finished - referencing sibling
         * objects (Home, Services, ...) while Screen's <clinit> is still on
         * the stack is a circular-initialization trap that can leave them
         * null on ART.
         */
        val bottomNavRoutes: Set<String> by lazy {
            setOf(Home.route, Services.route, Transport.route, Messages.route, Profile.route)
        }
    }
}
