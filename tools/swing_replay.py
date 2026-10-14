"""Replays labeled swing windows (swing-data.jsonl) and scores candidate features.

Usage: python3 -I replay.py swing-data.jsonl
Each 'confirmed' / 'false_positive' row has the detector's swing at -swingMsBefore ms (times are relative to `at`).
"""
import json, math, sys, statistics as st

rows = [json.loads(l) for l in open(sys.argv[1])]
rows = [r for r in rows if r["kind"] in ("confirmed", "false_positive")]


def speed(s):
    return math.sqrt(s[1] ** 2 + s[2] ** 2 + s[3] ** 2)


def feats(r):
    ts = -r["swingMsBefore"]
    S = r["samples"]
    sp = [(s[0], speed(s), s) for s in S]
    near = [x for x in sp if abs(x[0] - ts) <= 400]
    if not near:
        return None
    peak = max(x[1] for x in near)
    # burst extent: contiguous samples around the peak above 90 deg/s
    pi = min(range(len(sp)), key=lambda i: abs(sp[i][0] - ts))
    lo = pi
    while lo > 0 and sp[lo - 1][1] >= 90 and sp[pi][0] - sp[lo - 1][0] < 2000:
        lo -= 1
    hi = pi
    while hi < len(sp) - 1 and sp[hi + 1][1] >= 90 and sp[hi + 1][0] - sp[pi][0] < 2000:
        hi += 1
    burst = sp[lo:hi + 1]
    dur = burst[-1][0] - burst[0][0] + 50
    area = sum(x[1] for x in burst) * 0.05  # degrees turned
    sharp = peak / (sum(x[1] for x in burst) / len(burst))

    def frac_still(a, b, limit=60):
        w = [x for x in sp if ts + a <= x[0] <= ts + b]
        return (sum(1 for x in w if x[1] < limit) / len(w)) if len(w) > 5 else None

    def mean_speed(a, b):
        w = [x[1] for x in sp if ts + a <= x[0] <= ts + b]
        return st.mean(w) if len(w) > 5 else None

    # dominant axis, and the signed direction of the fastest part
    ax = max(range(1, 4), key=lambda a: sum(abs(x[2][a]) for x in burst))
    pk = max(burst, key=lambda x: x[1])
    sign_at_peak = 1 if pk[2][ax] > 0 else -1
    # a real swing winds up the opposite way before the downswing
    pre = [x for x in sp if ts - 1500 <= x[0] < burst[0][0]]
    opp = max((-sign_at_peak * x[2][ax] for x in pre), default=0)
    # earlier bursts in the window: practice swings come before the real shot
    earlier = [b for b in r["bursts"] if b[0] < ts - 1000 and b[5]]
    all_earlier = [b for b in r["bursts"] if b[0] < ts - 1000]
    return {
        "peak": peak,
        "dur": dur,
        "area_deg": area,
        "sharpness": sharp,
        "still_before_3s": frac_still(-3500, -700),
        "still_before_1s": frac_still(-1500, -500),
        "mean_before_3s": mean_speed(-3500, -700),
        "mean_after_2s": mean_speed(400, 2400),
        "still_after_2s": frac_still(500, 2500),
        "windup_opposite": opp,
        "earlier_accepted": len(earlier),
        "earlier_bursts": len(all_earlier),
        "gap_to_prev_burst_ms": (ts - max((b[0] for b in all_earlier), default=ts - 99999)),
    }


data = []
for r in rows:
    f = feats(r)
    if f:
        data.append((r["kind"] == "confirmed", f))
print(len(data), "windows,", sum(1 for y, _ in data if y), "confirmed")


def auc(name):
    pos = [f[name] for y, f in data if y and f[name] is not None]
    neg = [f[name] for y, f in data if not y and f[name] is not None]
    if not pos or not neg:
        return None
    wins = sum((p > n) + 0.5 * (p == n) for p in pos for n in neg)
    return wins / (len(pos) * len(neg)), st.median(pos), st.median(neg), len(pos), len(neg)


print(f"{'feature':26} {'AUC':>5} {'med conf':>9} {'med false':>9}")
for k in data[0][1]:
    a = auc(k)
    if a:
        print(f"{k:26} {a[0]:5.2f} {a[1]:9.1f} {a[2]:9.1f}")

# best single-threshold rule per feature: keep >= 80% of confirmed, report % of false removed
print("\nBest single threshold keeping >=80% of confirmed:")
for k in data[0][1]:
    vals = [(f[k], y) for y, f in data if f[k] is not None]
    pos = sorted(v for v, y in vals if y)
    neg = [v for v, y in vals if not y]
    best = None
    for direction in (1, -1):
        keep_idx = int(len(pos) * 0.2)
        thr = pos[keep_idx] if direction == 1 else pos[-keep_idx - 1]
        kept_neg = sum(1 for v in neg if (v >= thr if direction == 1 else v <= thr))
        removed = 1 - kept_neg / len(neg)
        if best is None or removed > best[0]:
            best = (removed, ">=" if direction == 1 else "<=", thr)
    print(f"  {k:26} {best[1]} {best[2]:8.1f}  removes {best[0]*100:3.0f}% of false")


# Spikes: a real swing is a short burst above ~1400 deg/s. Count them per label, over every window.
print("\nSpikes (clusters of samples at or above the threshold, 1.5 s apart) per window:")
all_rows = [json.loads(l) for l in open(sys.argv[1])]


def spikes(r, thr):
    ev = []
    for s in r["samples"]:
        if speed(s) >= thr:
            if ev and s[0] - ev[-1][1] < 1500:
                ev[-1][1] = s[0]
            else:
                ev.append([s[0], s[0]])
    return ev


for thr in (1000, 1400, 1600):
    print(f" threshold {thr} deg/s")
    for kind in ("confirmed", "false_positive", "missed", "background"):
        rs = [r for r in all_rows if r["kind"] == kind]
        if rs:
            print(f"   {kind:15} windows {len(rs):3}  with a spike {sum(1 for r in rs if spikes(r, thr)):3}")
