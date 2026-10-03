#!/usr/bin/env python3
"""Convert an OSM API 0.6 map.json response into the shape of an Overpass `out geom` response.

Used to build the test fixture while the public Overpass servers were overloaded.
Replace the fixture with a real Overpass response when one is available.

Usage: osm_api_to_overpass_fixture.py map.json COURSE_WAY_ID out.json
"""
import json, sys

src, course_id, dst = sys.argv[1], int(sys.argv[2]), sys.argv[3]
els = json.load(open(src))["elements"]
nodes = {e["id"]: e for e in els if e["type"] == "node"}
ways = {e["id"]: e for e in els if e["type"] == "way"}

def pt(n): return {"lat": n["lat"], "lon": n["lon"]}
def geom(way): return [pt(nodes[i]) for i in way["nodes"]]
def keep(tags):
    return "golf" in tags or tags.get("natural") in ("water", "sand") or tags.get("leisure") == "golf_course"

out = []
for e in els:
    tags = e.get("tags", {})
    if not keep(tags):
        continue
    if e["type"] == "node":
        out.append({"type": "node", "id": e["id"], "lat": e["lat"], "lon": e["lon"], "tags": tags})
    elif e["type"] == "way" and (e["id"] == course_id or tags.get("leisure") != "golf_course"):
        out.append({"type": "way", "id": e["id"], "nodes": e["nodes"], "geometry": geom(e), "tags": tags})
    elif e["type"] == "relation":
        members = [{"type": m["type"], "ref": m["ref"], "role": m["role"], "geometry": geom(ways[m["ref"]])}
                   for m in e["members"] if m["type"] == "way" and m["ref"] in ways]
        out.append({"type": "relation", "id": e["id"], "members": members, "tags": tags})

json.dump({"version": 0.6, "generator": "converted from OSM API 0.6", "elements": out}, open(dst, "w"), separators=(",", ":"))
print(len(out), "elements")
