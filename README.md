<p align="center">
  <img src="branding/double-bogey-icon-no-text.svg" width="110" alt="Double Bogey icon">
</p>

<h1 align="center">Double Bogey</h1>

<p align="center">
  A golf rangefinder that puts the watch first, for Wear OS and Android.
</p>

<p align="center">
  <img src="docs/images/watch-club.webp" width="240" alt="Watch: hole 3 from above, 116 yards to the pin, with a pitching wedge recommended">
  <img src="docs/images/watch-dogleg.webp" width="240" alt="Watch: a par 5 with a dogleg and water, with the distance to each">
  <img src="docs/images/watch-walk.webp" width="240" alt="Watch: the route along the cart path to the 10th tee">
</p>

Double Bogey shows the hole on your wrist: an aerial map with the distances drawn on the things they measure. When you swing, the watch notices and asks which club you used. The phone finds the course, keeps your club bag, and stores your rounds.

The app draws the maps over aerial photos. The screenshots here show the maps it draws without them.

The app is in development and isn't on Google Play yet.

## On the watch

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/watch-tee.webp" width="190" alt="Hole 1 from the tee"><br><b>See the hole</b><br>The target is always up, with distances to bunkers, water, and the green.</td>
    <td align="center" width="25%"><img src="docs/images/watch-which-club.webp" width="190" alt="Club picker"><br><b>Swing, then pick a club</b><br>The watch detects the swing and records where you hit it.</td>
    <td align="center" width="25%"><img src="docs/images/watch-rate-hit.webp" width="190" alt="Thumbs down and thumbs up buttons"><br><b>Rate the hit</b><br>Good and bad hits count separately in your club distances.</td>
    <td align="center" width="25%"><img src="docs/images/watch-score.webp" width="190" alt="Shots and putts counters"><br><b>Save the score</b><br>Shots are already counted, and putts start at a suggestion.</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/watch-plays-like.webp" width="190" alt="9 iron, plays 118 yards"><br><b>Plays like</b><br>The recommended club allows for the climb or drop to the pin.</td>
    <td align="center"><img src="docs/images/watch-wind.webp" width="190" alt="Wind arrow, 12 mph headwind"><br><b>Wind</b><br>An arrow shows the wind relative to your shot.</td>
    <td align="center"><img src="docs/images/watch-measure.webp" width="190" alt="Measuring to a spot and on to the pin"><br><b>Tap to measure</b><br>Get the distance to any spot, and from there to the pin. Off by default.</td>
    <td align="center"><img src="docs/images/watch-green.webp" width="190" alt="On the green, with a Save hole button"><br><b>Finds the green</b><br>Reach the green and the <b>Save hole</b> button appears.</td>
  </tr>
</table>

After you save a hole, the map leads you to the next tee, along the cart path when the course has one mapped.

## On the phone

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/phone-find.webp" width="200" alt="Find a course screen"><br><b>Find a course</b><br>Search by name or pick one nearby. The round starts on both devices.</td>
    <td align="center" width="25%"><img src="docs/images/phone-round.webp" width="200" alt="Round screen on the first tee"><br><b>Play from the phone</b><br>The same map on a bigger screen. Zoom, drag, and measure.</td>
    <td align="center" width="25%"><img src="docs/images/phone-shot.webp" width="200" alt="Shot sheet with clubs and rating"><br><b>Add shots by hand</b><br>The suggested club is already selected.</td>
    <td align="center" width="25%"><img src="docs/images/phone-scorecard.webp" width="200" alt="Live scorecard"><br><b>Live scorecard</b><br>Score, strokes, and putts as you play.</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/phone-replay.webp" width="200" alt="Replay of a hole with each shot and club"><br><b>Replay a round</b><br>Watch the ball travel from shot to shot.</td>
    <td align="center"><img src="docs/images/phone-summary.webp" width="200" alt="Round summary"><br><b>Round summary</b><br>Your score, putts, longest shot, and clubs.</td>
    <td align="center"><img src="docs/images/phone-bag.webp" width="200" alt="Club bag"><br><b>Your bag</b><br>Each club with the distance you really hit it.</td>
    <td align="center"><img src="docs/images/phone-club.webp" width="200" alt="Pitching wedge with three partial swings"><br><b>Partial swings</b><br>Track a half swing apart from a full one.</td>
  </tr>
</table>

## More features

- **Club distances that learn.** Every tracked shot updates the averages, and the next recommendation uses them.
- **Handicap estimate.** Your saved rounds give an index based on the World Handicap System, with a cap on each hole that you choose. It isn't an official index.
- **Penalties and missed shots.** Add penalty strokes, or a shot the watch didn't catch, from the watch.
- **Exercise recording.** Optionally save the round to Health Connect, with heart rate, steps, and calories.
- **Yards or meters** on the round screens.
- **Works without aerial images.** The map is drawn from the course's shapes when images are off or still downloading.

## How it works

```mermaid
flowchart LR
    API[Course server] --> Phone[phone]
    Esri[Esri aerial images] --> Phone
    Wind[Open-Meteo wind] --> Phone
    Phone <-->|Wear Data Layer| Watch[wear]
```

The phone starts the round and sends the watch everything it needs. Both devices keep a copy of the round and merge changes, so you can score on either one. The phone gets each course from a server that isn't part of this repository. The course shapes come from OpenStreetMap.

| Module | What it is |
|---|---|
| [`wear`](wear) | The Wear OS app: hole map, swing detection, shot confirmation, scoring. |
| [`phone`](phone) | The Android app: courses, club bag, rounds, replay, statistics, settings. |
| [`shared`](https://github.com/justneel/DoubleBogey-shared) | A Git submodule from its own repository. Kotlin Multiplatform logic with no Android dependencies: geometry, round rules, club suggestions, handicap. JVM target only for now. |
| [`holemap`](holemap) | The Compose hole map that both apps draw. |
| [`datalayer`](datalayer) | Sends and reads items between the phone and the watch. |
| [`cli`](cli) | Summarizes a course or exports it as JSON. |

The apps use Kotlin, Jetpack Compose, Compose for Wear OS, and Hilt.

## Build it

You need the Android SDK. Both apps run on Android API level 30 or higher.

1. Clone the repository with its `shared` submodule:

   ```bash
   git clone --recurse-submodules https://github.com/justneel/DoubleBogey-android.git
   ```

   In a clone you already have, run `git submodule update --init`.

2. Add the course server's token to `local.properties`, which Git ignores:

   ```properties
   serverToken=<the server's API_TOKEN>
   # Optional: use your own server. 10.0.2.2 is this computer, seen from the emulator.
   serverUrl=http://10.0.2.2:8099
   ```

   Without a token, the apps build and the tests run, but the phone can't find or download courses.

3. Build both apps:

   ```bash
   ./gradlew :wear:assembleDebug :phone:assembleDebug
   ```

4. Install each one on its device:

   ```bash
   adb -s <phone> install -r phone/build/outputs/apk/debug/phone-debug.apk
   adb -s <watch> install -r wear/build/outputs/apk/debug/wear-debug.apk
   ```

5. Start a round on the phone. The watch can't start one.

To try a round without walking a course, turn on **Settings > Debug builds > Simulate location** in a debug build. Then use the pin button on the round screen to move the player.

### Run the tests

```bash
./gradlew :shared:jvmTest :datalayer:testDebugUnitTest :wear:testDebugUnitTest :phone:testDebugUnitTest
```

### Render the screens

The previews render every screen to PNG files, with no emulator:

```bash
./gradlew :wear:updateDebugScreenshotTest :phone:updateDebugScreenshotTest
```

The maps in them are drawn from the course's shapes, because this repository has no aerial photos.

The screenshots on this page come from those previews. Their sample data is based on a real round at Franklin Canyon Golf Course.

## Status

Still to do:

- Tune swing detection, battery use, and GPS accuracy on real watches.
- Test exercise recording on a real watch and phone.
- Choose tees and show the scorecard's yardages on the watch.
- Build an iOS app on `shared`.

## License

Copyright 2026 Neel Parekh. The code is available under the [PolyForm Noncommercial License 1.0.0](LICENSE.md):

- You can read, use, change, and share it for noncommercial purposes, such as personal projects and study.
- You can't sell it or use it for commercial purposes. Only the copyright holder can.
- If you share it, include the license and its copyright notice.

This summary isn't the license. Read [LICENSE.md](LICENSE.md) for the terms. For commercial use, ask for a separate license first.

The license doesn't cover the third-party data and libraries that come with the project, or the aerial images the app downloads. They keep their own terms: see the credits below.

## Credits

- Course shapes: © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright), ODbL.
- Golf course data: contains data from [OpenGolfAPI](https://opengolfapi.org) (opengolfapi.org), ODbL.
- Aerial images, which the app downloads: Esri, Vantor, Earthstar Geographics, and the GIS User Community.
- Wind: weather data by [Open-Meteo.com](https://open-meteo.com), CC BY 4.0.
