package com.maphack.doublebogey.phone

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.maphack.doublebogey.phone.coursedetail.CourseDetailUI
import com.maphack.doublebogey.phone.coursedetail.CourseDetailViewState
import com.maphack.doublebogey.phone.nearby.LocationUnavailableException
import com.maphack.doublebogey.phone.nearby.NearbyUI
import com.maphack.doublebogey.phone.nearby.NearbyViewState
import com.maphack.doublebogey.phone.round.session.RoundInProgressException
import com.maphack.doublebogey.shared.api.CourseSummaryDto
import com.maphack.doublebogey.shared.geo.LatLng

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
    CourseSummaryDto(Fixtures.course.osmId, "Franklin Canyon Golf Course", LatLng(38.0036, -122.2165), holeCount = 18, hasScorecard = true, distanceMeters = 1_800.0),
    CourseSummaryDto(2L, "Diablo Creek Golf Course", LatLng(37.97, -122.01), holeCount = 18, hasScorecard = false, distanceMeters = 6_400.0),
    CourseSummaryDto(3L, "Pine Meadow Executive Course", LatLng(37.95, -122.0), holeCount = 9, hasScorecard = false, distanceMeters = 9_100.0),
    CourseSummaryDto(5L, "Diablo Hills Golf Course", LatLng(37.92, -122.04), holeCount = 3, hasScorecard = true, scorecardHoles = 9, distanceMeters = 9_300.0),
    CourseSummaryDto(4L, "Half Moon Bay Golf Links - The Ocean Course", LatLng(37.43, -122.43), holeCount = 0, hasScorecard = true, mapped = false, distanceMeters = 9_800.0),
)

@PreviewTest
@Preview(name = "Nearby courses", device = PHONE)
@Composable
fun NearbyCourses() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(
            NearbyViewState(search = Success(nearby), starting = 2L),
            onCourseSelected = {}, onRetry = {},
        )
    }
}

@PreviewTest
@Preview(name = "Nearby courses, app too old", device = PHONE)
@Composable
fun NearbyCoursesUpdateRequired() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(
            NearbyViewState(updateRequired = true),
            onCourseSelected = {}, onRetry = {},
        )
    }
}

@PreviewTest
@Preview(name = "Nearby courses, standing at the first course", device = PHONE)
@Composable
fun NearbyCoursesAtFirst() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(
            NearbyViewState(search = Success(nearby.mapIndexed { i, c -> if (i == 0) c.copy(distanceMeters = 120.0) else c })),
            onCourseSelected = {}, onRetry = {},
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
            onCourseSelected = {}, onRetry = {},
        )
    }
}

@PreviewTest
@Preview(name = "Nearby courses, no location", device = PHONE)
@Composable
fun NearbyNoLocation() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(NearbyViewState(search = Fail(LocationUnavailableException())), onCourseSelected = {}, onRetry = {})
    }
}

@PreviewTest
@Preview(name = "Nearby courses, offline", device = PHONE)
@Composable
fun NearbyOffline() {
    PhonePreview {
        NearbyUI(unused(), onBack = {}).Content(NearbyViewState(search = Fail(java.io.IOException("offline")), online = false), onCourseSelected = {}, onRetry = {})
    }
}
