package com.justneel.golfrangefinder.phone.courses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.Success

/** The courses saved on the phone. */
@OptIn(ExperimentalMaterial3Api::class)
class CoursesUI(
    private val viewModel: CoursesViewModel,
    private val onCourseClick: (courseId: Long) -> Unit,
    private val onFindNearby: () -> Unit,
    private val onOpenSettings: () -> Unit = {},
    private val onResumeRound: () -> Unit = {},
) {
    @Composable
    fun Content() {
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        Content(state)
    }

    @Composable
    fun Content(state: CoursesViewState) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.courses)) },
                    actions = {
                        IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
                    },
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = onFindNearby,
                    icon = { Icon(Icons.Default.Search, contentDescription = null) },
                    text = { Text(stringResource(R.string.find_nearby_courses)) },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (val courses = state.courses) {
                    is Success -> if (courses().isEmpty()) {
                        Text(stringResource(R.string.no_courses), Modifier.align(Alignment.Center).padding(24.dp))
                    } else {
                        CourseList(courses(), state.activeRound)
                    }
                    is Fail -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.something_went_wrong))
                        Button(onClick = viewModel::refresh) { Text(stringResource(R.string.try_again)) }
                    }
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
        }
    }

    @Composable
    private fun CourseList(courses: List<CourseListItem>, activeRound: ActiveRound?) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            activeRound?.let { round ->
                item {
                    ListItem(
                        modifier = Modifier.clickable(onClick = onResumeRound),
                        overlineContent = { Text(stringResource(R.string.round_in_progress_title)) },
                        headlineContent = { Text(stringResource(R.string.round_in_progress_detail, round.courseName ?: stringResource(R.string.course), round.holeRef)) },
                        trailingContent = { Button(onClick = onResumeRound) { Text(stringResource(R.string.resume)) } },
                    )
                    HorizontalDivider()
                }
            }
            items(courses, key = { it.osmId }) { course ->
                ListItem(
                    modifier = Modifier.clickable { onCourseClick(course.osmId) },
                    headlineContent = { Text(course.name) },
                    supportingContent = {
                        Text(
                            if (course.isPlayable) {
                                stringResource(R.string.holes_ready, course.holeCount)
                            } else {
                                stringResource(R.string.holes_missing_greens, course.holesWithGreen, course.holeCount)
                            },
                            color = if (course.isPlayable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    },
                )
            }
        }
    }
}
