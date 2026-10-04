package com.justneel.golfrangefinder.phone.nearby

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justneel.golfrangefinder.phone.Fail
import com.justneel.golfrangefinder.phone.R
import com.justneel.golfrangefinder.phone.Success
import com.justneel.golfrangefinder.shared.api.ApiException
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.phone.data.server.ServerNotConfiguredException

/** Finds golf courses near the phone in OpenStreetMap and downloads them. */
@OptIn(ExperimentalMaterial3Api::class)
class NearbyUI(
    private val viewModel: NearbyViewModel,
    private val onBack: () -> Unit,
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
        Content(state, onDownload = viewModel::download, onRetry = viewModel::search, onQueryChanged = viewModel::onQueryChanged, onSearch = viewModel::searchByName)
    }

    @Composable
    fun Content(
        state: NearbyViewState,
        onDownload: (CourseSummaryDto) -> Unit,
        onRetry: () -> Unit,
        onQueryChanged: (String) -> Unit = {},
        onSearch: () -> Unit = {},
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.nearby_courses)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                    },
                )
            },
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChanged,
                placeholder = { Text(stringResource(R.string.search_by_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                trailingIcon = { IconButton(onClick = onSearch) { Icon(Icons.Default.Search, stringResource(R.string.search)) } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (val search = state.search) {
                    is Success -> if (search().isEmpty()) {
                        Text(stringResource(R.string.no_nearby_courses), Modifier.align(Alignment.Center).padding(24.dp))
                    } else {
                        Column {
                            state.downloadError?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                            if (state.courseNotMapped) {
                                Text(stringResource(R.string.course_not_mapped_error), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                            }
                            LazyColumn {
                                items(search(), key = { it.id }) { course ->
                                    CourseRow(course, state, onDownload)
                                }
                            }
                        }
                    }
                    is Fail -> Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(errorMessage(search.error)))
                        Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) }
                    }
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
            }
            }
        }
    }

    private fun errorMessage(error: Throwable): Int = when {
        error is LocationUnavailableException -> R.string.location_unavailable
        error is ServerNotConfiguredException -> R.string.server_not_configured
        error is ApiException && error.status == 401 -> R.string.server_wrong_token
        else -> R.string.server_unreachable
    }

    @Composable
    private fun CourseRow(course: CourseSummaryDto, state: NearbyViewState, onDownload: (CourseSummaryDto) -> Unit) {
        ListItem(
            headlineContent = { Text(course.name ?: stringResource(R.string.unnamed_course)) },
            supportingContent = {
                Text(
                    when {
                        !course.mapped -> stringResource(R.string.not_mapped_yet)
                        course.hasScorecard -> stringResource(R.string.holes_with_scorecard, course.holeCount)
                        else -> stringResource(R.string.holes_only, course.holeCount)
                    },
                )
            },
            trailingContent = {
                when {
                    course.id in state.downloaded -> Icon(Icons.Default.Check, stringResource(R.string.saved))
                    course.id in state.downloading -> CircularProgressIndicator(Modifier.padding(4.dp))
                    else -> OutlinedButton(onClick = { onDownload(course) }) { Text(stringResource(R.string.download)) }
                }
            },
        )
    }
}
