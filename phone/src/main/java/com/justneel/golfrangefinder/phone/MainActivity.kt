package com.justneel.golfrangefinder.phone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.justneel.golfrangefinder.holemap.GolfColors
import com.justneel.golfrangefinder.phone.bag.BagUI
import com.justneel.golfrangefinder.phone.bag.BagViewModel
import com.justneel.golfrangefinder.phone.courses.CoursesUI
import com.justneel.golfrangefinder.phone.courses.CoursesViewModel
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetailUI
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetailViewModel
import com.justneel.golfrangefinder.phone.nearby.NearbyUI
import com.justneel.golfrangefinder.phone.nearby.NearbyViewModel
import com.justneel.golfrangefinder.phone.round.RoundUI
import com.justneel.golfrangefinder.phone.round.RoundViewModel
import com.justneel.golfrangefinder.phone.scorecard.ScorecardUI
import com.justneel.golfrangefinder.phone.scorecard.ScorecardViewModel
import com.justneel.golfrangefinder.phone.summary.RoundSummaryUI
import com.justneel.golfrangefinder.phone.summary.RoundSummaryViewModel
import com.justneel.golfrangefinder.phone.rounddetail.RoundDetailUI
import com.justneel.golfrangefinder.phone.rounddetail.RoundDetailViewModel
import com.justneel.golfrangefinder.phone.rounds.RoundsUI
import com.justneel.golfrangefinder.phone.settings.SettingsUI
import com.justneel.golfrangefinder.phone.settings.SettingsViewModel
import com.justneel.golfrangefinder.phone.rounds.RoundsViewModel
import com.justneel.golfrangefinder.phone.ui.theme.GolfRangefinderTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PhoneApp() }
    }
}

private data class TopLevelDestination(val route: Any, val label: Int, val icon: ImageVector)

private val topLevelDestinations = listOf(
    TopLevelDestination(CoursesRoute, R.string.courses, Icons.Default.Place),
    TopLevelDestination(BagRoute, R.string.bag, Icons.Default.Build),
    TopLevelDestination(RoundsRoute, R.string.rounds, Icons.Default.List),
)

@Composable
private fun PhoneApp() {
    GolfRangefinderTheme {
        val navController = rememberNavController()
        // Picks up the watch's copy of a round that arrived while the app wasn't running.
        hiltViewModel<AppViewModel>()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val destination = backStackEntry?.destination
        val showBottomBar = topLevelDestinations.any { top -> destination?.hasRoute(top.route::class) == true }

        // The round screen draws the map edge to edge, and the summary starts with a dark header behind the status bar.
        // Both handle the system bars' insets themselves.
        val showingRound = destination?.hasRoute(RoundRoute::class) == true
        val handlesOwnInsets = showingRound || destination?.hasRoute(RoundSummaryRoute::class) == true

        Scaffold(
            containerColor = if (showingRound) GolfColors.Rough else MaterialTheme.colorScheme.background,
            contentWindowInsets = if (handlesOwnInsets) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        topLevelDestinations.forEach { top ->
                            NavigationBarItem(
                                selected = destination?.hasRoute(top.route::class) == true,
                                onClick = {
                                    navController.navigate(top.route) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(top.icon, contentDescription = null) },
                                label = { Text(stringResource(top.label)) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(navController, startDestination = CoursesRoute, modifier = Modifier.padding(padding)) {
                composable<CoursesRoute> {
                    val viewModel: CoursesViewModel = hiltViewModel()
                    CoursesUI(
                        viewModel,
                        onCourseClick = { navController.navigate(CourseDetailRoute(it)) },
                        onResumeRound = { navController.navigate(RoundRoute) },
                        onFindNearby = { navController.navigate(NearbyRoute) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                    ).Content()
                }
                composable<BagRoute> {
                    val viewModel: BagViewModel = hiltViewModel()
                    BagUI(viewModel).Content()
                }
                composable<RoundsRoute> {
                    val viewModel: RoundsViewModel = hiltViewModel()
                    RoundsUI(viewModel, onRoundClick = { navController.navigate(RoundDetailRoute(it)) }).Content()
                }
                composable<RoundDetailRoute> {
                    val viewModel: RoundDetailViewModel = hiltViewModel()
                    RoundDetailUI(viewModel, onBack = { navController.popBackStack() }).Content()
                }
                composable<SettingsRoute> {
                    val viewModel: SettingsViewModel = hiltViewModel()
                    SettingsUI(viewModel, onBack = { navController.popBackStack() }).Content()
                }
                composable<NearbyRoute> {
                    val viewModel: NearbyViewModel = hiltViewModel()
                    NearbyUI(viewModel, onBack = { navController.popBackStack() }).Content()
                }
                composable<CourseDetailRoute> {
                    val viewModel: CourseDetailViewModel = hiltViewModel()
                    CourseDetailUI(
                        viewModel,
                        onBack = { navController.popBackStack() },
                        onRoundStarted = { navController.navigate(RoundRoute) },
                    ).Content()
                }
                composable<RoundRoute> {
                    val viewModel: RoundViewModel = hiltViewModel()
                    RoundUI(
                        viewModel,
                        onLeave = { navController.popBackStack() },
                        onFinished = { roundId -> navController.navigate(RoundSummaryRoute(roundId)) { popUpTo<RoundRoute> { inclusive = true } } },
                        onOpenScorecard = { navController.navigate(ScorecardRoute) },
                    ).Content()
                }
                composable<ScorecardRoute> {
                    val viewModel: ScorecardViewModel = hiltViewModel()
                    ScorecardUI(
                        viewModel,
                        onBack = { navController.popBackStack() },
                        // Ending the round from here leaves both this screen and the round screen below it.
                        onFinished = { roundId -> navController.navigate(RoundSummaryRoute(roundId)) { popUpTo<RoundRoute> { inclusive = true } } },
                    ).Content()
                }
                composable<RoundSummaryRoute> {
                    val viewModel: RoundSummaryViewModel = hiltViewModel()
                    RoundSummaryUI(viewModel, onDone = { navController.popBackStack(CoursesRoute, inclusive = false) }).Content()
                }
            }
        }
    }
}
