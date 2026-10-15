package com.justneel.golfrangefinder.wear

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import com.justneel.golfrangefinder.wear.debug.DebugLogUI
import com.justneel.golfrangefinder.wear.debug.DebugLog
import com.justneel.golfrangefinder.wear.debug.DebugUi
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
import com.justneel.golfrangefinder.wear.round.RoundUI
import com.justneel.golfrangefinder.wear.round.RoundViewModel
import com.justneel.golfrangefinder.wear.start.StartUI
import com.justneel.golfrangefinder.wear.start.WaitingUI
import com.justneel.golfrangefinder.wear.start.StartViewModel
import com.justneel.golfrangefinder.wear.summary.SummaryUI
import com.justneel.golfrangefinder.wear.summary.SummaryViewModel
import com.justneel.golfrangefinder.wear.ui.theme.GolfRangefinderTheme
import com.justneel.golfrangefinder.wear.data.exercise.HealthServicesExerciseRecorder
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Counts the times the phone opened the app while it was already running. */
    private val phoneOpens = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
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
    GolfRangefinderTheme {
        // The clock is hidden by default, because the club picker and other screens put their own title at the top. The hole map and the pages beside it show it themselves.
        AppScaffold(timeText = {}) {
            val navController = rememberSwipeDismissableNavController()
            val route by navController.currentBackStackEntryAsState()
            DebugUi.Provide("route") { buildJsonObject { put("route", route?.destination?.route) } }

            // The phone starts rounds. When one arrives while the start screen is showing, open it.
            val appViewModel: AppViewModel = hiltViewModel()
            val hasRound by appViewModel.hasRound.collectAsStateWithLifecycle()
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

            SwipeDismissableNavHost(
                navController = navController,
                startDestination = Routes.WAITING,
                userSwipeEnabled = swipeEnabled,
            ) {
                composable(Routes.WAITING) {
                    // Debug builds can open the debug log from the first screen, to see why a round didn't arrive.
                    var showDebugLog by remember { mutableStateOf(false) }
                    if (showDebugLog) {
                        DebugLogUI(onBack = { showDebugLog = false }).Content()
                    } else {
                        WaitingUI(onOpenDebugLog = if (BuildConfig.DEBUG) ({ showDebugLog = true }) else null).Content()
                    }
                }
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
