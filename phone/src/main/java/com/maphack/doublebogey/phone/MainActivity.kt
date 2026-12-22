package com.maphack.doublebogey.phone

import com.maphack.doublebogey.phone.debug.DebugLogUI
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.maphack.doublebogey.holemap.GolfColors
import com.maphack.doublebogey.phone.bag.BagUI
import com.maphack.doublebogey.phone.bag.BagViewModel
import com.maphack.doublebogey.phone.bag.ClubDetailUI
import com.maphack.doublebogey.phone.bag.ClubDetailViewModel
import com.maphack.doublebogey.phone.home.HomeUI
import com.maphack.doublebogey.phone.home.HomeViewModel
import com.maphack.doublebogey.phone.ui.BottomTab
import com.maphack.doublebogey.phone.ui.GolfBottomBar
import com.maphack.doublebogey.phone.ui.StatusBarIcons
import com.maphack.doublebogey.phone.nearby.NearbyUI
import com.maphack.doublebogey.phone.nearby.NearbyViewModel
import com.maphack.doublebogey.phone.round.RoundUI
import com.maphack.doublebogey.phone.round.RoundViewModel
import com.maphack.doublebogey.phone.scorecard.ScorecardUI
import com.maphack.doublebogey.phone.scorecard.ScorecardViewModel
import com.maphack.doublebogey.phone.summary.RoundSummaryUI
import com.maphack.doublebogey.phone.summary.RoundSummaryViewModel
import com.maphack.doublebogey.phone.replay.RoundReplayUI
import com.maphack.doublebogey.phone.replay.RoundReplayViewModel
import com.maphack.doublebogey.phone.rounddetail.RoundDetailUI
import com.maphack.doublebogey.phone.rounddetail.RoundDetailViewModel
import com.maphack.doublebogey.phone.rounds.RoundsUI
import com.maphack.doublebogey.phone.licenses.LicensesUI
import com.maphack.doublebogey.phone.settings.SettingsUI
import com.maphack.doublebogey.phone.settings.SettingsViewModel
import com.maphack.doublebogey.phone.rounds.RoundsViewModel
import com.maphack.doublebogey.phone.ui.theme.DoubleBogeyTheme
import com.maphack.doublebogey.phone.update.UpdateRequiredUI
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PhoneApp() }
    }
}

/** The route each bottom bar tab goes to. */
private fun BottomTab.route(): Any = when (this) {
    BottomTab.Home -> HomeRoute
    BottomTab.Stats -> StatsRoute
    BottomTab.Bag -> BagRoute
    BottomTab.Settings -> SettingsRoute
}

@Composable
private fun PhoneApp() {
    DoubleBogeyTheme {
        val navController = rememberNavController()
        // Picks up the watch's copy of a round that arrived while the app wasn't running.
        val appViewModel: AppViewModel = hiltViewModel()
        val updateRequired by appViewModel.updateRequired.collectAsStateWithLifecycle()
        updateRequired?.let { required ->
            StatusBarIcons(dark = true)
            Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
                Box(Modifier.padding(padding)) { UpdateRequiredUI().Content(required) }
            }
            return@DoubleBogeyTheme
        }
        val roundInProgress by appViewModel.roundInProgress.collectAsStateWithLifecycle()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val destination = backStackEntry?.destination
        val selectedTab = BottomTab.entries.firstOrNull { destination?.hasRoute(it.route()::class) == true }
        val showBottomBar = selectedTab != null

        // The round screen and the replay draw the map edge to edge, and the summary starts with a dark header behind the status bar.
        // Both handle the system bars' insets themselves.
        val showingRound = destination?.hasRoute(RoundRoute::class) == true || destination?.hasRoute(ReplayRoute::class) == true
        val handlesOwnInsets = showingRound || destination?.hasRoute(RoundSummaryRoute::class) == true
        // Those two screens have a dark background behind the status bar, so its icons are light there and dark everywhere else.
        StatusBarIcons(dark = !handlesOwnInsets)

        Scaffold(
            containerColor = if (showingRound) GolfColors.Rough else MaterialTheme.colorScheme.background,
            contentWindowInsets = if (handlesOwnInsets) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            bottomBar = {
                if (showBottomBar) {
                    GolfBottomBar(
                        selected = selectedTab,
                        roundInProgress = roundInProgress,
                        onTab = { tab ->
                            navController.navigate(tab.route()) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        // Play resumes the round under way, or finds a course to start one.
                        onPlay = { navController.navigate(if (roundInProgress) RoundRoute else NearbyRoute) },
                    )
                }
            },
        ) { padding ->
            // The scaffold's padding already covers the status bar and the bottom bar. Consuming it keeps the screens inside from adding it again.
            NavHost(navController, startDestination = HomeRoute, modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
                composable<HomeRoute> {
                    val viewModel: HomeViewModel = hiltViewModel()
                    HomeUI(
                        viewModel,
                        onResumeRound = { navController.navigate(RoundRoute) },
                        onRoundFinished = { roundId -> navController.navigate(RoundSummaryRoute(roundId)) },
                        onOpenRound = { navController.navigate(RoundDetailRoute(it)) },
                        onSeeAllRounds = { navController.navigate(StatsRoute) },
                    ).Content()
                }
                composable<BagRoute> {
                    val viewModel: BagViewModel = hiltViewModel()
                    BagUI(viewModel, onClubClick = { navController.navigate(ClubDetailRoute(it)) }).Content()
                }
                composable<ClubDetailRoute> {
                    val viewModel: ClubDetailViewModel = hiltViewModel()
                    ClubDetailUI(viewModel, onBack = { navController.popBackStack() }).Content()
                }
                composable<StatsRoute> {
                    val viewModel: RoundsViewModel = hiltViewModel()
                    RoundsUI(viewModel, onRoundClick = { navController.navigate(RoundDetailRoute(it)) }).Content()
                }
                composable<RoundDetailRoute> {
                    val viewModel: RoundDetailViewModel = hiltViewModel()
                    RoundDetailUI(
                        viewModel,
                        onBack = { navController.popBackStack() },
                        onHoleClick = { roundId, holeRef -> navController.navigate(ReplayRoute(roundId, holeRef)) },
                    ).Content()
                }
                composable<ReplayRoute> {
                    val viewModel: RoundReplayViewModel = hiltViewModel()
                    RoundReplayUI(viewModel, onBack = { navController.popBackStack() }).Content()
                }
                composable<SettingsRoute> {
                    val viewModel: SettingsViewModel = hiltViewModel()
                    SettingsUI(
                        viewModel,
                        onOpenDebugLog = { navController.navigate(DebugLogRoute) },
                        onOpenLicenses = { navController.navigate(LicensesRoute) },
                    ).Content()
                }
                composable<LicensesRoute> {
                    LicensesUI(onBack = { navController.popBackStack() }).Content()
                }
                composable<DebugLogRoute> {
                    DebugLogUI(onBack = { navController.popBackStack() }).Content()
                }
                composable<NearbyRoute> {
                    val viewModel: NearbyViewModel = hiltViewModel()
                    NearbyUI(
                        viewModel,
                        onBack = { navController.popBackStack() },
                        // The round opens from Home, so Back from it doesn't return to the course search.
                        onRoundStarted = { navController.navigate(RoundRoute) { popUpTo<NearbyRoute> { inclusive = true } } },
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
                        // A discarded round has no summary, so the app goes back to Home.
                        onDiscarded = { navController.popBackStack(HomeRoute, inclusive = false) },
                    ).Content()
                }
                composable<RoundSummaryRoute> {
                    val viewModel: RoundSummaryViewModel = hiltViewModel()
                    RoundSummaryUI(
                        viewModel,
                        onDone = { navController.popBackStack(HomeRoute, inclusive = false) },
                        onReplay = { navController.navigate(ReplayRoute(it)) },
                    ).Content()
                }
            }
        }
    }
}
