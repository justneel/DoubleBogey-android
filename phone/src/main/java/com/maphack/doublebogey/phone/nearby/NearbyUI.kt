package com.maphack.doublebogey.phone.nearby

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalContext
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.maphack.doublebogey.phone.Fail
import com.maphack.doublebogey.phone.R
import com.maphack.doublebogey.phone.Success
import com.maphack.doublebogey.phone.ui.SectionTitle
import com.maphack.doublebogey.phone.ui.WhiteCard
import com.maphack.doublebogey.shared.api.ApiException
import java.io.IOException
import com.maphack.doublebogey.shared.api.CourseSummaryDto

/** Finds golf courses near the phone, or by name. Tapping one downloads it, if needed, and starts a round. */
class NearbyUI(
    private val viewModel: NearbyViewModel,
    private val onBack: () -> Unit,
    private val onRoundStarted: () -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            viewModel.search()
        }
        LaunchedEffect(Unit) {
            if (state.search.shouldLoad) {
                permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
        LaunchedEffect(state.roundStarted) {
            if (state.roundStarted) {
                onRoundStarted()
                viewModel.onRoundStartHandled()
            }
        }
        Content(
            state, onCourseSelected = viewModel::onCourseSelected, onRetry = viewModel::search, onQueryChanged = viewModel::onQueryChanged,
            onSearch = viewModel::searchByName, onTeeSelected = viewModel::onTeeSelected, onTeeChoiceDismissed = viewModel::onTeeChoiceDismissed,
        )
    }

    @Composable
    fun Content(
        state: NearbyViewState,
        onCourseSelected: (CourseSummaryDto) -> Unit,
        onRetry: () -> Unit,
        onQueryChanged: (String) -> Unit = {},
        onSearch: () -> Unit = {},
        onTeeSelected: (String) -> Unit = {},
        onTeeChoiceDismissed: () -> Unit = {},
    ) {
        state.teeChoice?.let { TeeSheet(it, onTeeSelected, onTeeChoiceDismissed) }
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onBackground)
                }
                Text(stringResource(R.string.find_a_course), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
            }
            if (state.updateRequired) {
                UpdateRequired(Modifier.fillMaxWidth().weight(1f))
                return@Column
            }
            SearchField(state.query, onQueryChanged, onSearch, Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (val search = state.search) {
                    is Success -> if (search().isEmpty()) {
                        Message(stringResource(R.string.no_nearby_courses), Modifier.align(Alignment.Center))
                    } else {
                        Results(search(), state, onCourseSelected)
                    }
                    is Fail -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Message(stringResource(errorMessage(search.error, state.online)))
                        PillButton(stringResource(R.string.try_again), onRetry)
                    }
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    /** Tells the player the server won't answer this version of the app, and opens its page in the store. */
    @Composable
    private fun UpdateRequired(modifier: Modifier = Modifier) {
        val context = LocalContext.current
        Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(stringResource(R.string.update_required_title), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onBackground)
            Message(stringResource(R.string.update_required_message), Modifier.padding(vertical = 16.dp), textAlign = TextAlign.Center)
            PillButton(stringResource(R.string.update_app)) {
                val link = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))
                try {
                    context.startActivity(link)
                } catch (_: ActivityNotFoundException) {
                    // No store or browser to open the page.
                }
            }
        }
    }

    /** Asks which tee to play from. The choice holds for the whole round. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun TeeSheet(choice: TeeChoice, onSelected: (String) -> Unit, onDismiss: () -> Unit) {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.choose_tee), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                Text(choice.courseName, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                choice.tees.forEach { tee ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onSelected(tee.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(tee.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        val details = listOfNotNull(
                            tee.totalYards?.let { stringResource(R.string.tee_yards, it) },
                            tee.rating?.let { r -> tee.slope?.let { stringResource(R.string.tee_rating, r, it) } },
                        )
                        if (details.isNotEmpty()) Text(details.joinToString(" · "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    @Composable
    private fun SearchField(query: String, onQueryChanged: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier = Modifier) {
        TextField(
            value = query,
            onValueChange = onQueryChanged,
            placeholder = { Text(stringResource(R.string.search_by_name)) },
            leadingIcon = { Icon(Icons.Default.Search, stringResource(R.string.search), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            singleLine = true,
            shape = RoundedCornerShape(26.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            modifier = modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(26.dp)),
        )
    }

    @Composable
    private fun Results(courses: List<CourseSummaryDto>, state: NearbyViewState, onSelected: (CourseSummaryDto) -> Unit) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                SectionTitle(stringResource(if (state.query.isBlank()) R.string.near_you else R.string.search_results))
            }
            if (state.roundInProgress) item { Message(stringResource(R.string.round_already_in_progress), error = true) }
            if (state.courseNotMapped) item { Message(stringResource(R.string.course_not_mapped_error), error = true) }
            if (state.downloadNetworkError) item { Message(stringResource(if (state.online) R.string.server_unreachable_start else R.string.network_offline_start), error = true) }
            state.downloadError?.let { error -> item { Message(error, error = true) } }
            item {
                WhiteCard {
                    courses.forEachIndexed { index, course ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        // When you're standing at the course, it's almost certainly the one you want.
                        val atCourse = index == 0 && state.query.isBlank() && course.mapped &&
                            (course.distanceMeters ?: Double.MAX_VALUE) <= AT_COURSE_METERS
                        CourseRow(course, state, onSelected, featured = atCourse)
                    }
                }
            }
        }
    }

    @Composable
    private fun CourseRow(course: CourseSummaryDto, state: NearbyViewState, onSelected: (CourseSummaryDto) -> Unit, featured: Boolean = false) {
        val busy = state.starting != null
        // A course that isn't mapped, or has no scorecard, is dimmed so the ones that are ready stand out.
        val dimmed = !course.mapped || !course.hasScorecard
        Row(
            Modifier.fillMaxWidth().alpha(if (dimmed) DIMMED_ALPHA else 1f).clickable(enabled = !busy) { onSelected(course) }
                .padding(horizontal = 16.dp, vertical = if (featured) 28.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(course.name.orEmpty(), fontSize = if (featured) 22.sp else 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                val detail = listOfNotNull(
                    when {
                        !course.mapped -> stringResource(R.string.not_mapped_yet)
                        course.scorecardHoles > course.holeCount -> stringResource(R.string.partly_mapped, course.holeCount, course.scorecardHoles)
                        course.hasScorecard -> stringResource(R.string.holes_with_scorecard, course.holeCount)
                        else -> stringResource(R.string.holes_only, course.holeCount)
                    },
                    course.distanceMeters?.let { stringResource(R.string.miles_away, it / METERS_PER_MILE) },
                ).joinToString(" · ")
                Text(detail, fontSize = if (featured) 15.sp else 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                course.id == state.starting -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.primary)
                course.mapped -> Text(
                    stringResource(R.string.play),
                    Modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = if (featured) 26.dp else 18.dp, vertical = if (featured) 12.dp else 8.dp),
                    color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = if (featured) 17.sp else 14.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
    }

    @Composable
    private fun Message(text: String, modifier: Modifier = Modifier, error: Boolean = false, textAlign: TextAlign? = null) {
        Text(
            text, modifier, fontSize = 14.sp, textAlign = textAlign,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    @Composable
    private fun PillButton(label: String, onClick: () -> Unit) {
        Box(
            Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primary).clickable(onClick = onClick).padding(horizontal = 28.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = MaterialTheme.colorScheme.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }

    private fun errorMessage(error: Throwable, online: Boolean): Int = when {
        error is LocationUnavailableException -> R.string.location_unavailable
        error is ApiException && error.status == 401 -> R.string.server_wrong_token
        !online || error is IOException -> R.string.network_offline
        else -> R.string.server_unreachable
    }

    private companion object {
        const val METERS_PER_MILE = 1_609.344

        /** The first course is shown larger when it is this close. */
        const val AT_COURSE_METERS = 500.0

        /** How faint an unmapped or scorecard-less course is. */
        const val DIMMED_ALPHA = 0.5f
    }
}
