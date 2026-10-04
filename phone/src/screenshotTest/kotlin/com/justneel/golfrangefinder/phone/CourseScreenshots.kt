package com.justneel.golfrangefinder.phone

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.justneel.golfrangefinder.phone.courses.CourseListItem
import com.justneel.golfrangefinder.phone.courses.CoursesUI
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetailUI
import com.justneel.golfrangefinder.phone.coursedetail.CourseDetailViewState
import com.justneel.golfrangefinder.phone.nearby.LocationUnavailableException
import com.justneel.golfrangefinder.phone.nearby.NearbyUI
import com.justneel.golfrangefinder.phone.nearby.NearbyViewState
import com.justneel.golfrangefinder.phone.round.session.RoundInProgressException
import com.justneel.golfrangefinder.phone.courses.CoursesViewState
import com.justneel.golfrangefinder.shared.api.CourseSummaryDto
import com.justneel.golfrangefinder.shared.geo.LatLng

private val courses = listOf(
    CourseListItem(1L, "Buchanan Fields Golf Course", holeCount = 9, holesWithGreen = 9, isPlayable = true),
    CourseListItem(2L, "Diablo Creek Golf Course", holeCount = 18, holesWithGreen = 18, isPlayable = true),
    CourseListItem(3L, "Pine Meadow Executive Course", holeCount = 9, holesWithGreen = 6, isPlayable = false),
)

@PreviewTest
@Preview(name = "Courses", device = PHONE)
@Composable
fun CoursesList() {
    PhonePreview {
        CoursesUI(unused(), onCourseClick = {}, onFindNearby = {}).Content(CoursesViewState(courses = Success(courses)))
    }
}

@PreviewTest
@Preview(name = "Courses, none saved", device = PHONE)
@Composable
fun CoursesEmpty() {
    PhonePreview { CoursesUI(unused(), onCourseClick = {}, onFindNearby = {}).Content(CoursesViewState(courses = Success(emptyList()))) }
}

@PreviewTest
@Preview(name = "Course detail", device = PHONE)
@Composable
fun CourseDetail() {
    PhonePreview {
        CourseDetailUI(unused(), onBack = {}).Content(CourseDetailViewState(detail = Success(Fixtures.courseDetail), startingHole = 1))
    }
}

@PreviewTest
@Preview(name = "Course detail, choosing tees", device = PHONE)
@Composable
fun CourseDetailTees() {
    PhonePreview {
        CourseDetailUI(unused(), onBack = {}).Content(
            CourseDetailViewState(detail = Success(Fixtures.courseDetailWithTees), startingHole = 1, teeId = "blue"),
        )
    }
}

@PreviewTest
@Preview(name = "Course detail, round already in progress", device = PHONE)
@Composable
fun CourseDetailRoundInProgress() {
    PhonePreview {
        CourseDetailUI(unused(), onBack = {}).Content(
            CourseDetailViewState(detail = Success(Fixtures.courseDetail), startRound = Fail(RoundInProgressException())),
        )
    }
}

@PreviewTest
@Preview(name = "Course detail, dark", device = PHONE)
@Composable
fun CourseDetailDark() {
    PhonePreview(darkTheme = true) {
        CourseDetailUI(unused(), onBack = {}).Content(CourseDetailViewState(detail = Success(Fixtures.courseDetail), startingHole = 2))
    }
}

private val nearby = listOf(
    CourseSummaryDto(1L, "Buchanan Fields Golf Course", LatLng(37.98, -122.06), holeCount = 9, hasScorecard = true, distanceMeters = 1_800.0),
    CourseSummaryDto(2L, "Diablo Creek Golf Course", LatLng(37.97, -122.01), holeCount = 18, hasScorecard = false, distanceMeters = 6_400.0),
    CourseSummaryDto(3L, "Pine Meadow Executive Course", LatLng(37.95, -122.0), holeCount = 9, hasScorecard = false, distanceMeters = 9_100.0),
    CourseSummaryDto(4L, "Half Moon Bay Golf Links - The Ocean Course", LatLng(37.43, -122.43), holeCount = 0, hasScorecard = true, mapped = false, distanceMeters = 9_800.0),
)

@PreviewTest
@Preview(name = "Nearby courses", device = PHONE)
@Composable
fun NearbyCourses() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(
            NearbyViewState(search = Success(nearby), downloading = setOf(2L), downloaded = setOf(1L)),
            onDownload = {}, onRetry = {},
        )
    }
}

@PreviewTest
@Preview(name = "Nearby courses, course with no map data tapped", device = PHONE)
@Composable
fun NearbyCoursesNotMapped() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(
            NearbyViewState(search = Success(nearby), courseNotMapped = true),
            onDownload = {}, onRetry = {},
        )
    }
}

@PreviewTest
@Preview(name = "Nearby courses, no location", device = PHONE)
@Composable
fun NearbyNoLocation() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(NearbyViewState(search = Fail(LocationUnavailableException())), onDownload = {}, onRetry = {})
    }
}
