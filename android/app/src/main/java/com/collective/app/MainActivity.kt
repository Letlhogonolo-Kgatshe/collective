package com.collective.app

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.collective.app.data.repository.AuthRepository
import com.collective.app.data.repository.SettingsRepository
import com.collective.app.security.AppLock
import com.collective.app.security.LockState
import com.collective.app.ui.security.LockScreen
import com.collective.app.notifications.NotificationChannels
import com.collective.app.ui.components.SplashScreen
import androidx.compose.foundation.layout.Box
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.collective.app.data.repository.ThemeMode
import com.collective.app.ui.navigation.CollectiveNavGraph
import com.collective.app.ui.navigation.Screen
import com.collective.app.ui.theme.CollectiveTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Single-Activity host for the whole app. All screens (Login, Home,
 * Services, Transport, Messages, Profile, ...) are Composables reached via
 * Navigation Compose - see ui/navigation/CollectiveNavGraph.kt.
 *
 * Deliberately an AppCompatActivity rather than a plain ComponentActivity:
 * AppCompatDelegate.setApplicationLocales() (the runtime language switch in
 * SettingsScreen) only takes effect while at least one AppCompat activity is
 * registered with the delegate - with a plain ComponentActivity the call is
 * silently a no-op.
 *
 * The lifecycle callbacks below only log. Filtering Logcat on the tag
 * "MainActivity" shows the activity moving through its lifecycle as the user
 * backgrounds the app, rotates the screen, or switches language (which
 * recreates the activity).
 *
 * Reference: https://developer.android.com/develop/ui/views/launch/splash-screen
 * Reference: https://developer.android.com/guide/topics/resources/app-languages
 */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var appLock: AppLock
    @Inject lateinit var authRepository: AuthRepository

    /** A screen a tapped notification asked for (a navigation route), until it's been opened. */
    private var openRoute by mutableStateOf<String?>(null)

    /**
     * The clasping-hands animation: played once, the first time the app is
     * opened, and never when the phone's "Remove animations" setting is on.
     * Every launch already shows the system splash with the logo.
     */
    private var playIntro by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Must come before super.onCreate: the system splash hands over to the app's theme.
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        var introDecided = savedInstanceState != null
        splash.setKeepOnScreenCondition { !introDecided }
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                playIntro = animationsEnabled() && !settingsRepository.introAnimationSeen()
                introDecided = true
            }
        }
        Log.d(TAG, "onCreate (restoredState=${savedInstanceState != null})")
        if (savedInstanceState == null) openRoute = intent?.getStringExtra(NotificationChannels.EXTRA_OPEN_ROUTE)
        enableEdgeToEdge()
        setContent {
            // Settings -> Theme: follow the system, or force light/dark.
            val themeMode by settingsRepository.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status/navigation bar icons have to contrast with the chosen theme, not the system's.
            DisposableEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            CollectiveTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    val lockState by appLock.state.collectAsState()
                    // Both "Use password instead" buttons (the system prompt's and
                    // the lock screen's) can fire; only the first may sign out.
                    var signingOut by remember { mutableStateOf(false) }
                    // The app stays composed underneath, so unlocking returns to the same screen.
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (lockState != LockState.CHECKING) {
                            CollectiveNavGraph(
                                navController = navController,
                                openRoute = openRoute,
                                onRouteOpened = { openRoute = null },
                            )
                        }
                        if (lockState == LockState.LOCKED) {
                            LockScreen(
                                onUnlocked = appLock::unlock,
                                onUsePassword = {
                                    if (!signingOut) {
                                        signingOut = true
                                        lifecycleScope.launch {
                                            Log.i(TAG, "Lock screen: password chosen instead - signing out")
                                            authRepository.signOut()
                                            // Go to Login through navigation, exactly like Settings -> Sign out.
                                            // (recreate() kept the old ViewModels, so the app reopened on Home
                                            // with nobody signed in and every database read was refused.)
                                            navController.navigate(Screen.Login.route) {
                                                popUpTo(0) { inclusive = true }
                                            }
                                            appLock.clear()
                                            signingOut = false
                                        }
                                    }
                                },
                            )
                        }
                        if (playIntro) {
                            SplashScreen(
                                onFinished = {
                                    playIntro = false
                                    lifecycleScope.launch { settingsRepository.setIntroAnimationSeen() }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    /** False when the phone's developer or accessibility setting has turned animations off. */
    private fun animationsEnabled(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    /** Tapping a notification while the app is already open lands here (singleTop). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(NotificationChannels.EXTRA_OPEN_ROUTE)?.let { openRoute = it }
    }

    override fun onStart() {
        super.onStart()
        Log.d(TAG, "onStart")
        lifecycleScope.launch { appLock.onForeground() }
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume - app in the foreground")
    }

    override fun onPause() {
        Log.d(TAG, "onPause")
        super.onPause()
    }

    override fun onStop() {
        Log.d(TAG, "onStop - app in the background")
        appLock.onBackground()
        super.onStop()
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy (isChangingConfigurations=$isChangingConfigurations)")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}
