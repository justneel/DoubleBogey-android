package com.justneel.golfrangefinder.wear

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
            LaunchedEffect(hasRound) {
                if (hasRound) appViewModel.onAppVisible()
                if (hasRound && navController.currentDestination?.route == Routes.START) {
                    navController.navigate(Routes.round(0L, Routes.RESUME_ROUND))
                }
            }
            // Swiping back in the middle of a round would leave it. The round screens use their own back handling.
            val swipeEnabled = route?.destination?.route != Routes.ROUND

            SwipeDismissableNavHost(
                navController = navController,
                startDestination = Routes.START,
                userSwipeEnabled = swipeEnabled,
            ) {
                composable(Routes.START) {
                    val viewModel: StartViewModel = hiltViewModel()
                    StartUI(
                        viewModel,
                        onStart = { courseId, hole -> navController.navigate(Routes.round(courseId, hole)) },
                        onResume = { navController.navigate(Routes.round(0L, Routes.RESUME_ROUND)) },
                    ).Content()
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
                        navController.navigate(Routes.summary(roundId)) { popUpTo(Routes.START) }
                    }.Content()
                }
                composable(
                    Routes.SUMMARY,
                    arguments = listOf(navArgument(Routes.ARG_ROUND_ID) { type = NavType.StringType }),
                ) {
                    val viewModel: SummaryViewModel = hiltViewModel()
                    SummaryUI(viewModel) { navController.popBackStack(Routes.START, inclusive = false) }.Content()
                }
            }
        }
    }
}
