package com.maphack.doublebogey.wear

import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.maphack.doublebogey.wear.debug.DebugLog
import com.maphack.doublebogey.wear.debug.DebugUi
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.maphack.doublebogey.wear.round.RoundUI
import com.maphack.doublebogey.wear.round.RoundViewModel
import com.maphack.doublebogey.wear.start.StartUI
import com.maphack.doublebogey.wear.start.LoadingUI
import com.maphack.doublebogey.wear.start.WaitingUI
import com.maphack.doublebogey.wear.update.UpdateRequiredUI
import com.maphack.doublebogey.wear.start.StartViewModel
import com.maphack.doublebogey.wear.summary.SummaryUI
import com.maphack.doublebogey.wear.summary.SummaryViewModel
import com.maphack.doublebogey.wear.ui.theme.DoubleBogeyTheme
import com.maphack.doublebogey.wear.data.exercise.HealthServicesExerciseRecorder
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Counts the times the phone opened the app while it was already running. */
    private val phoneOpens = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent { WearApp(phoneOpens.intValue) }
    }

    /**
     * The phone opens the app with a link to the round when it starts one. The round itself arrives on the Data Layer,
     * and the app opens its round screen when it does, so there's nothing to read from the link here.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // The app was already open, such as on its first screen, so it looks again at what the phone has sent.
        DebugLog.log("Watch app") { "opened by the phone while running: ${intent.data}" }
        phoneOpens.intValue++
    }
}

@Composable
private fun WearApp(phoneOpens: Int) {
    DoubleBogeyTheme {
        // The clock is hidden by default, because the club picker and other screens put their own title at the top. The hole map and the pages beside it show it themselves.
        AppScaffold(timeText = {}) {
            val navController = rememberSwipeDismissableNavController()
            val route by navController.currentBackStackEntryAsState()
            DebugUi.Provide("route") { buildJsonObject { put("route", route?.destination?.route) } }

            // The phone starts rounds. When one arrives while the start screen is showing, open it.
            val appViewModel: AppViewModel = hiltViewModel()
            val hasRound by appViewModel.hasRound.collectAsStateWithLifecycle()
            val ready by appViewModel.ready.collectAsStateWithLifecycle()
            val updateRequired by appViewModel.updateRequired.collectAsStateWithLifecycle()
            // The phone opens the app when it starts or resumes a round. If it was already open, take in what the phone sent.
            LaunchedEffect(phoneOpens) {
                if (phoneOpens > 0) appViewModel.onOpenedByPhone()
            }
            // GPS and the ongoing-round shortcut need these. The phone starts the round, so the watch asks when it arrives.
            val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
                DebugLog.log("Watch app") { "permissions answered: $answers" }
                appViewModel.onPermissionsAnswered()
            }
            val context = LocalContext.current
            val recordExercise by appViewModel.recordExercise.collectAsStateWithLifecycle()
            LaunchedEffect(hasRound, recordExercise) {
                if (hasRound) {
                    appViewModel.onAppVisible()
                    val wanted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS) +
                        if (recordExercise) HealthServicesExerciseRecorder.permissions else emptyList()
                    val missing = wanted
                        .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
                    if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
                }
                if (hasRound && navController.currentDestination?.route == Routes.WAITING) {
                    navController.navigate(Routes.round(0L, Routes.RESUME_ROUND))
                }
            }
            // Swiping back in the middle of a round would leave it. The round screens use their own back handling.
            val swipeEnabled = route?.destination?.route != Routes.ROUND

            updateRequired?.let { required ->
                UpdateRequiredUI().Content(required)
                return@AppScaffold
            }

            SwipeDismissableNavHost(
                navController = navController,
                startDestination = Routes.WAITING,
                userSwipeEnabled = swipeEnabled,
            ) {
                // Loading until the app has looked for a round, and while it opens one, so this screen doesn't flash up first.
                composable(Routes.WAITING) { if (ready && !hasRound) WaitingUI().Content() else LoadingUI().Content() }
                composable(
                    Routes.ROUND,
                    arguments = listOf(
                        navArgument(Routes.ARG_COURSE_ID) { type = NavType.LongType },
                        navArgument(Routes.ARG_STARTING_HOLE) { type = NavType.IntType },
                    ),
                ) {
                    val viewModel: RoundViewModel = hiltViewModel()
                    RoundUI(viewModel) { roundId ->
                        navController.navigate(Routes.summary(roundId)) { popUpTo(Routes.WAITING) }
                    }.Content()
                }
                composable(
                    Routes.SUMMARY,
                    arguments = listOf(navArgument(Routes.ARG_ROUND_ID) { type = NavType.StringType }),
                ) {
                    val viewModel: SummaryViewModel = hiltViewModel()
                    SummaryUI(viewModel) { navController.popBackStack(Routes.WAITING, inclusive = false) }.Content()
                }
            }
        }
    }
}
