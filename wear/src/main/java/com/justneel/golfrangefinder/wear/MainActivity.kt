package com.justneel.golfrangefinder.wear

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
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WearApp() }
    }

    /**
     * The phone opens the app with a link to the round when it starts one. The round itself arrives on the Data Layer,
     * and the app opens its round screen when it does, so there's nothing to read from the link here.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
private fun WearApp() {
    GolfRangefinderTheme {
        // The hole map uses the top of the screen for the hole header, so the clock is hidden.
        AppScaffold(timeText = {}) {
            val navController = rememberSwipeDismissableNavController()
            val route by navController.currentBackStackEntryAsState()

            // The phone starts rounds. When one arrives while the start screen is showing, open it.
            val appViewModel: AppViewModel = hiltViewModel()
            val hasRound by appViewModel.hasRound.collectAsStateWithLifecycle()
            // GPS and the ongoing-round shortcut need these. The phone starts the round, so the watch asks when it arrives.
            val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                appViewModel.onPermissionsAnswered()
            }
            val context = LocalContext.current
            LaunchedEffect(hasRound) {
                if (hasRound) {
                    appViewModel.onAppVisible()
                    val missing = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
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
                    WaitingUI().Content()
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
