# Golf rangefinder: feature spec (draft 1)

## Product summary

A watch-first golf app for Android phones and Wear OS watches. The watch shows the hole layout and distances, detects swings, and records each shot. The phone prepares course data from OpenStreetMap (OSM), manages the club bag, and stores rounds.

## Decisions

| Area | Decision |
|---|---|
| Platform | Android phone (Jetpack Compose) and Wear OS (Compose for Wear OS). iOS later with Compose Multiplatform. |
| Data source | OpenStreetMap via the Overpass API. |
| GPS | The watch provides GPS. |
| Phone dependency | The phone is usually present. The watch doesn't need to work standalone. |
| Club bag | The user sets up a bag on the phone. A default bag applies until then. |
| Shot rating | Thumbs up or thumbs down. |
| Putts | Suggested default: 2 on the first hole, then the round's average putts per hole, capped at 4. The user adjusts it with a stepper. No sensor-based detection, because GPS accuracy (3-5 m) can't reliably show movement on the green. |
| Club statistics | Track thumbs-up and thumbs-down shots separately. Show the distance for good hits and bad hits as two figures per club. |
| Tee box | Chosen once per round. |
| Starting hole | Hole 1 by default. The user can change it on the phone. |

## Modules

- `shared` (Kotlin Multiplatform): OSM parsing, geometry and distance math, hole and green detection, shot and round models, club suggestion logic.
- `androidApp`: phone UI, course download and cache, bag setup, round history.
- `wearApp`: watch UI, GPS, sensors, swing and putt detection.
- `iosApp` (later): Compose Multiplatform UI on `shared`.

## Phone app features

1. Search for a course by name, or list nearby courses.
2. Download a course for offline use. Store the hole lines, greens, tees, bunkers, and water for each hole.
3. Show a coverage report for the course: which holes have a hole line, a green, tees, and hazards.
4. Set up the club bag. Provide a default bag.
5. Start a round. Choose the tee color and the starting hole.
6. Send the round setup and the current hole's simplified geometry to the watch.
7. Receive confirmed shots and putt counts from the watch.
8. Show the round: scorecard, shot map, and shot distances.
9. Show club statistics with two separate figures per club: average distance on good hits (thumbs up) and on bad hits (thumbs down), with the shot count for each.
10. Use the good-hit average for club suggestions.
9. Store round history on the device.

## Watch app features

### Hole view

- Rotate the map so the line from your position to the green points up.
- Show the hole line, green, tees, bunkers, and water.
- Show the distance to the front of each hazard and the carry past it.
- Show the dogleg point and the distance from it to the green.
- Show distance to the front, center, and back of the green.
- Update distances on every GPS fix.

### Shot loop

1. The watch detects a swing and records the GPS fix and timestamp.
2. The watch prompts for the club. The suggested club is preselected.
3. The watch prompts for thumbs up or thumbs down.
4. A **Not a shot** option discards the swing.
5. Confirmation can wait until the user raises their wrist.
6. Shot distance is the distance from this shot's position to the next shot's position.
7. A manual **Add shot** action covers missed detections.

### Green and putting

1. The watch detects the green when the position is inside the green polygon, with a buffer.
2. The watch shows the stroke count so far.
3. The watch suggests a putt count. The first hole defaults to 2. Later holes default to the average putts per hole so far in this round, rounded to the nearest whole number. The default never exceeds 4.
4. The watch shows the suggestion and lets the user adjust it with a stepper.
5. The watch saves the hole total: full swings plus putts.

### Navigation to the next tee

- Show an arrow and the distance to the next hole's selected tee.
- Switch to the next hole's layout when the user arrives at the tee.

## Open technical risks

- **OSM completeness.** Holes without a hole line or green need fallback behavior and a clear label on the watch.
- **GPS accuracy.** Expect a three to five meter error on the watch.
- **Battery.** Continuous GPS plus sensor sampling for a full round must be measured on real hardware early.
- **Swing detection.** Practice swings look like real swings. The confirmation step handles this.

## Open questions

- Does the default bag need to match a specific set (for example, 14 clubs), or is a standard set fine?
- What should the watch do when it loses its connection to the phone mid-round? (Likely: continue with the cached hole data and sync later.)
