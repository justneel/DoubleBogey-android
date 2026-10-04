# Phone app design

This is a draft. It sets the look and flow of the phone app, and it points to the mocks in `mocks/phone/`.

To see the mocks, open `mocks/phone/index.html` in a browser, or render them to images:

```bash
mocks/phone/render.sh /tmp/mocks
java tools/ContactSheet.java /tmp/mocks /tmp/mocks.png 4 330   # one image of all screens
```

The hole maps in the mocks are real: they're rendered by the shared `holemap` code at phone size, from the Buchanan Fields data.

## What the other apps do

These notes come from each app's public App Store screenshots and from published reviews, not from hands-on use.

| | 18Birdies | The Grint | Hole19 |
|---|---|---|---|
| Look | Bright blue brand, white cards, big badge numbers | Dark navy with a lime-green accent in marketing, white app screens, a green handicap badge | Indigo brand, very plain white screens, large numerals |
| Navigation | Tabs, with the course map one tap from "Enter Score" | Bottom bar: Home, Stats, **Play** (raised, in the center), Career, Courses | Bottom hole bar on the map: hole number, par, stroke index, next and previous |
| In-round screen | Full-bleed satellite map, large round distance bubbles (front, middle, back), a movable target, tools in the corners | Dark satellite map, white-bordered distance pills, a header with hole, par, and yards | Full-bleed map, a big yardage top right, distance pills on the left edge, a column of round tool buttons on the right |
| Scoring | "Post your score in three taps" from the map | A panel with plus and minus steppers for score and putts, a tee-shot direction pad, bunker and penalty buttons, and a Basic or Advanced switch | Scorecard that also tracks putts, fairways, and greens in regulation |
| Stats | Handicap badge with a bar and line trend | Filter chips, a hit-and-miss target diagram, bars by hole distance | Handicap and score-differential cards, small charts |
| Watch | Distances and scoring | Distances and a score keypad | A "Distances" screen with huge back, center, and front numbers |

## What we take

- **A bottom bar with a raised Play button** (The Grint). Starting a round is the main action, so it gets the center.
- **A full-bleed map with floating controls** (all three). The map is the screen. Controls sit on frosted glass above it.
- **A hole bar at the bottom** (Hole19) for the hole number, par, and moving between holes.
- **Plus and minus steppers** (The Grint) for putts.
- **White cards on a soft background** for everything that isn't the map. A single big number per card (the handicap badge idea) becomes the round's score.

## What we do differently

- **The watch comes first.** The phone starts the round, shows the map, and fixes mistakes. It never asks you to score every shot, because the watch does that. The in-round screens answer "what did the watch record, and is it right?"
- **The map matches the watch.** The imagery is dimmed, and the fairway, green, bunkers, and water are cut out bright, as on the watch. Distances sit on what they measure.
- **Your own distances are the main statistic.** Other apps bury club distances. Here, the first stats screen is how far you hit each club, with a mark for your bad-hit average, and the club suggestion uses it.
- **No social feed, ads, or upsell.** The screens stay quiet.

## Style

**Color.** One deep green carries the brand, with a bright green for the main action on dark surfaces.

| Role | Value |
|---|---|
| Primary | `#2D6A35` |
| Bright green (main action on dark) | `#5CC468` |
| Background | `#F3F6F1` |
| Surface | `#FFFFFF` |
| Ink | `#0E1A12` |
| Muted | `#66756B` |
| Gold (current target, dogleg) | `#F2B705` |
| Player blue | `#4DA3FF` |
| Danger (over par) | `#D9573F` |

**Two surfaces.** Management screens (home, courses, stats, bag, scorecard, summary) are light. Playing screens (map, shot, putts) are dark over the map, so they stay readable in sun and match the watch. Dark mode for the light screens is a follow-up.

**Shape.** Cards have 20 dp corners and bottom sheets 30 dp. Buttons are full pills, 52 dp tall. Numbers are heavy and large: scores 30 sp and up, putts 84 sp.

**Score marks.** Circles for under par (blue for a birdie, gold double ring for an eagle), plain for par, squares for over par (red for a bogey, filled dark red for a double bogey or worse). The scorecard and the summary use the same marks.

**Map controls.** Frosted glass: a dark green tint at 62% with a blur and a one-pixel light border.

## Flow

1. **Home.** The next round (the last course, a starting hole, the watch's state) and a **Start round** button. While a round is running, the card becomes the live round: score, strokes, putts, and **Resume** or **End**.
2. **Courses.** Saved courses, with a badge for whether they're ready (greens mapped). Nearby and search results with **Save**. Course detail has the starting hole, the watch status, and **Start round**.
3. **Round.** The map opens on the current hole. Shots the watch detects raise a **Shot** sheet: club, then a thumbs up or down. **On the green** opens the putts sheet. The list button opens the scorecard, and the hole bar moves between holes.
4. **Finish.** The last hole's **Save hole** ends the round, and the summary appears: score, hole-by-hole marks, putts, longest drive, and the clubs used.
5. **Stats and Bag.** Club distances, hit rate, and round history on Stats. The bag editor, with carry adjustments that sync to the watch.

## Screens in the mocks

1. Home
2. Home, round in progress
3. Courses
4. Course detail and start
5. Round: hole map
6. Round: confirm a shot
7. Round: on the green
8. Scorecard
9. Round summary
10. Stats: clubs
11. Bag

## Open questions

- **Imagery detail.** The phone maps look soft because the watch gets one image of the whole course. Per-hole images at a higher zoom are the next step in `CLAUDE.md`, and the phone map needs them.
- **Controls over the map.** The map should leave room for the controls at the bottom. `SceneFrame` can take a larger bottom margin on the phone.
- **Tee boxes and handicap.** Neither exists in the data yet, so the mocks don't show a tee choice or a handicap.
- **Full 18 holes.** The sample course has 9 holes. The starting-hole row needs a front 9 and back 9 shortcut for 18-hole courses.
- **Units.** Yards only for now.
