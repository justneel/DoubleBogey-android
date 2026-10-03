#!/usr/bin/env python3
"""Downloads one aerial image covering a course, for the watch's hole maps.

Source: USGS The National Map orthoimagery (NAIP). It's public domain, covers the United States only, and needs no
API key. For other countries, or a newer source, swap the URL. Imagery providers such as Mapbox, MapTiler and Esri
have their own terms about caching and redistribution, so check them before shipping.

Usage: fetch_course_imagery.py course.json out_dir [meters_per_pixel]
Writes out_dir/<osmId>.jpg and out_dir/<osmId>.json (the image's geographic bounds).
"""
import json, math, pathlib, subprocess, sys

course_path, out_dir = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
meters_per_pixel = float(sys.argv[3]) if len(sys.argv) > 3 else 1.1
MARGIN_DEG = 0.004  # about 400 m of context around the outermost feature, so a round screen stays filled whatever way the map is rotated

course = json.loads(course_path.read_text())
points = []
for hole in course["holes"]:
    points += hole["line"] + (hole.get("green") or [])
    for key in ("bunkers", "water", "fairways"):
        for ring in hole.get(key, []):
            points += ring
lats = [p["lat"] for p in points]
lons = [p["lon"] for p in points]
min_lat, max_lat = min(lats) - MARGIN_DEG, max(lats) + MARGIN_DEG
min_lon, max_lon = min(lons) - MARGIN_DEG, max(lons) + MARGIN_DEG

R = 6378137.0
def mercator(lat, lon):
    return math.radians(lon) * R, math.log(math.tan(math.pi / 4 + math.radians(lat) / 2)) * R

x0, y0 = mercator(min_lat, min_lon)
x1, y1 = mercator(max_lat, max_lon)
mercator_per_pixel = meters_per_pixel / math.cos(math.radians((min_lat + max_lat) / 2))
width, height = int((x1 - x0) / mercator_per_pixel), int((y1 - y0) / mercator_per_pixel)

url = (
    "https://basemap.nationalmap.gov/arcgis/rest/services/USGSImageryOnly/MapServer/export"
    f"?bbox={x0},{y0},{x1},{y1}&bboxSR=3857&imageSR=3857&size={width},{height}&format=jpg&f=image"
)
out_dir.mkdir(parents=True, exist_ok=True)
image = out_dir / f"{course['osmId']}.jpg"
subprocess.run(["curl", "-sf", "-m", "120", "-o", str(image), url], check=True)
(out_dir / f"{course['osmId']}.json").write_text(json.dumps({
    "minLat": min_lat, "minLon": min_lon, "maxLat": max_lat, "maxLon": max_lon, "width": width, "height": height,
}))
print(f"{image} ({width}x{height}, {image.stat().st_size // 1024} KB)")
