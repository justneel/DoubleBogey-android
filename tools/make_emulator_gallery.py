#!/usr/bin/env python3
"""Builds mocks/watch-emulator-screens.html from the screenshots in mocks/emulator/.

Take the screenshots with a Wear OS emulator running the debug build (see README), then run this.
"""
import base64, pathlib

root = pathlib.Path(__file__).resolve().parent.parent / "mocks"
screens = [
    ("01-tee-hole1", "1. Tee, hole 1", "Straight hole. The map points at the green, with the bunkers around it and the distance to the center."),
    ("02-tee-dogleg-hole3", "2. Tee, dogleg", "Hole 3. The map points at the bend. The yellow marker is the distance to the bend. The blue range is water."),
    ("03-confirm-club", "3. Confirm the club", "A swing was detected. The crown scrolls the bag, and the suggested club is preselected."),
    ("04-rate-hit", "4. Rate the hit", "One tap: thumbs up for a good hit, thumbs down for a bad one."),
    ("05-second-shot-hole1", "5. Next shot", "After a 250 yard drive. The map zooms to the green, and the header shows how far the last shot went."),
    ("06-water-hole8", "6. Water on the line", "Hole 8 from the tee. The blue range is the carry to the water."),
    ("09-tee-hole4", "7. Tee, hole 4", "The longest hole on the course."),
    ("10-approach-hole4", "8. Approach", "After two simulated 150 yard hits on hole 4. Close to the green, so the map shows the green and its bunker."),
    ("07-green", "9. On the green", "The putt count starts at the default of 2. Use + and - to adjust."),
    ("08-next-tee", "10. Walk to the next tee", "The arrow points to the next tee, with the distance in yards."),
]
cells = []
for name, title, caption in screens:
    data = base64.b64encode((root / "emulator" / f"{name}.png").read_bytes()).decode()
    cells.append(
        f'<figure><div class="watch"><img src="data:image/png;base64,{data}" alt="{title}"></div>'
        f"<figcaption><b>{title}</b>{caption}</figcaption></figure>"
    )

html = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Watch emulator screens</title>
<style>
  :root { color-scheme: light dark; --bg:#f4f5f4; --fg:#1d221e; --muted:#5d675e; }
  @media (prefers-color-scheme: dark) { :root { --bg:#121513; --fg:#e8ece8; --muted:#9aa59b; } }
  body { margin:0; padding:24px 16px 40px; background:var(--bg); color:var(--fg); font-family:system-ui,sans-serif; }
  h1 { font-size:18px; margin:0 0 4px; } p.sub { margin:0 0 20px; color:var(--muted); font-size:13px; max-width:60ch; }
  .grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(220px,1fr)); gap:28px 18px; }
  figure { margin:0; text-align:center; }
  .watch { width:100%; max-width:240px; aspect-ratio:1; margin:0 auto; border-radius:50%; overflow:hidden; background:#000;
    box-shadow:0 0 0 5px #2b2b30, 0 8px 18px rgba(0,0,0,.4); }
  .watch img { width:100%; height:100%; display:block; }
  figcaption { font-size:12px; color:var(--muted); margin-top:14px; line-height:1.4; } figcaption b { display:block; color:var(--fg); font-size:13px; }
</style></head><body>
<h1>Buchanan Fields on a Wear OS emulator</h1>
<p class="sub">Screenshots of the running watch app (454 by 454 pixels), cropped to a round face. The hole maps and distances come from OpenStreetMap data. The shots are simulated with the debug controls.</p>
<div class="grid">
""" + "\n".join(cells) + "\n</div></body></html>"
(root / "watch-emulator-screens.html").write_text(html)
print(f"{len(html) // 1024} KB")
