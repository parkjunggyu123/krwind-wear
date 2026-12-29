'use strict';
/* 기록 분석 — 윈드로그 미니앱(ws-analysis.js · ws-core2.js)의 계산을 그대로 옮겼다 */
const D2R = Math.PI / 180, KTS_FROM_MS = 1.943844, FOIL_STD_KTS = 8.0;
const GT = { minAng: 60, win: 12, debounce: 18, half: 8, base: 4, minSpd: 2.0, consistency: 0.6 };
function gtWrap(a) { a = ((a + 180) % 360 + 360) % 360 - 180; return a; }
function gtAngDist(a, b) { return Math.abs(gtWrap(a - b)); }
function haversineM(a, b, c, d) { const x = (d - b) * D2R * Math.cos((a + c) / 2 * D2R), y = (c - a) * D2R; return Math.hypot(x, y) * 6371008.8; }
function segM(a, b) { const dt = b.t - a.t; return dt > 0 && dt <= 30 && !b.brk ? haversineM(a.lat, a.lon, b.lat, b.lon) : 0; }
function idxAtTime(pts, t) {
  let lo = 0, hi = pts.length - 1;
  while (lo < hi) { const mid = (lo + hi) >> 1; if (pts[mid].t < t) lo = mid + 1; else hi = mid; }
  return lo;
}
function bearingDeg(lat1, lon1, lat2, lon2) {
  const y = Math.sin((lon2 - lon1) * D2R) * Math.cos(lat2 * D2R);
  const x = Math.cos(lat1 * D2R) * Math.sin(lat2 * D2R) - Math.sin(lat1 * D2R) * Math.cos(lat2 * D2R) * Math.cos((lon2 - lon1) * D2R);
  return (Math.atan2(y, x) / D2R + 360) % 360;
}
/* heading at every sample: bearing over a ±4 s baseline, ignored while the ground speed is tiny */
function gtHeadingSeries(pts) {
  const n = pts.length, hd = new Float64Array(n), ok = new Uint8Array(n);
  for (let i = 0; i < n; i++) {
    const a = idxAtTime(pts, pts[i].t - GT.base), b = idxAtTime(pts, pts[i].t + GT.base);
    if (b <= a) continue;
    const dt = pts[b].t - pts[a].t;
    if (dt <= 0 || dt > GT.base * 2 + 4) continue;
    let dist = 0;
    for (let k = a; k < b; k++) dist += segM(pts[k], pts[k + 1]);
    if (dist / dt * KTS_FROM_MS < GT.minSpd) continue;
    hd[i] = bearingDeg(pts[a].lat, pts[a].lon, pts[b].lat, pts[b].lon);
    ok[i] = 1;
  }
  return { hd, ok };
}
/* share of the heading swing in [i, j] that really went one way (drops GPS wobble at slow speed) */
function gtConsistency(pts, hd, ok, i, j) {
  let s = 0, ab = 0, prev = hd[i], k = i;
  while (k < j) {
    let k2 = idxAtTime(pts, pts[k].t + 2);
    if (k2 <= k) k2 = k + 1;
    if (k2 >= pts.length || !ok[k2]) break;
    const d = gtWrap(hd[k2] - prev);
    s += d; ab += Math.abs(d); prev = hd[k2]; k = k2;
  }
  return ab > 0 ? Math.abs(s) / ab : 0;
}

/* detect turns on the currently displayed track (filter ON/OFF both respected) */
function gtDetectTurns(pts, speeds) {
  const n = pts.length;
  if (n < 8) return { turns: [], autoDeg: 0 };
  const ser = gtHeadingSeries(pts), hd = ser.hd, ok = ser.ok;
  // sliding ~12 s windows where the heading swings ≥ 60° in one direction
  const cands = [];
  for (let i = 0; i < n; i++) {
    if (!ok[i]) continue;
    const j = idxAtTime(pts, pts[i].t + GT.win);
    if (j <= i || !ok[j]) continue;
    if (pts[j].t - pts[i].t < GT.win * 0.75) continue;
    if (Math.abs(gtWrap(hd[j] - hd[i])) < GT.minAng) continue;
    if (gtConsistency(pts, hd, ok, i, j) < GT.consistency) continue;
    cands.push([i, j]);
  }
  // overlapping windows belong to the same turn → one wide gybe/tack counts once
  const clusters = [];
  for (const c of cands) {
    const last = clusters[clusters.length - 1];
    if (last && pts[c[0]].t <= pts[last[1]].t + 0.1) { if (c[1] > last[1]) last[1] = c[1]; }
    else clusters.push([c[0], c[1]]);
  }
  // debounce: turns less than 18 s apart are the same maneuver
  const merged = [];
  for (const c of clusters) {
    const last = merged[merged.length - 1];
    if (last) {
      const tcPrev = (pts[last[0]].t + pts[last[1]].t) / 2, tcCur = (pts[c[0]].t + pts[c[1]].t) / 2;
      if (tcCur - tcPrev < GT.debounce) { if (c[1] > last[1]) last[1] = c[1]; continue; }
    }
    merged.push(c.slice());
  }
  const turns = [];
  for (const cl of merged) {
    const i0 = cl[0], j1 = cl[1];
    const from = hd[i0], to = hd[j1];
    // signed cumulative swing sampled along the cluster (handles swings wider than 180°)
    let cum = 0, prev = from, k = i0;
    while (k < j1) {
      let k2 = idxAtTime(pts, pts[k].t + 2);
      if (k2 <= k) k2 = k + 1;
      if (k2 > j1) k2 = j1;
      if (ok[k2]) { cum += gtWrap(hd[k2] - prev); prev = hd[k2]; }
      k = k2;
    }
    if (Math.abs(cum) < GT.minAng) continue;      // swung out and straight back → not a turn
    // rotation core: first sample leaving `from` → last sample reaching `to`
    let cs = i0, ce = j1;
    for (let m = i0; m <= j1; m++) { if (ok[m] && Math.abs(gtWrap(hd[m] - from)) >= 10) { cs = m; break; } }
    for (let m = j1; m >= i0; m--) { if (ok[m] && Math.abs(gtWrap(to - hd[m])) >= 10) { ce = m; break; } }
    if (ce <= cs) { cs = i0; ce = j1; }
    const tc = (pts[cs].t + pts[ce].t) / 2;
    // heading halfway through the swing → which side of the wind the turn went through
    const midDeg = ((from + cum / 2) % 360 + 360) % 360;
    const ci = idxAtTime(pts, tc);
    // the turn window (±8 s around the rotation) → lowest / best / average speed in the turn
    const wa = idxAtTime(pts, Math.max(pts[0].t, tc - GT.half)), wb = idxAtTime(pts, Math.min(pts[n - 1].t, tc + GT.half));
    let mn = Infinity, mx = -Infinity, sum = 0, cnt = 0;
    for (let m = wa; m <= wb; m++) { const v = speeds[m]; if (v < mn) mn = v; if (v > mx) mx = v; sum += v; cnt++; }
    if (!cnt) continue;
    turns.push({ tc, t0: pts[cs].t, t1: pts[ce].t, from, to, swing: Math.abs(cum), mid: midDeg, minKts: mn, maxKts: mx, avgKts: sum / cnt, elapsed: tc - pts[0].t, idx: ci, kind: 'gybe', ok: false });
  }
  /* wind direction: perpendicular to the dominant sailing axis (doubled-bearing circular mean);
     of the two perpendiculars, the one that makes most turns gybes is the auto default */
  let sx = 0, sy = 0, wsum = 0;
  for (let i = 0; i < n - 1; i++) {
    if (speeds[i] < GT.minSpd) continue;
    const dt = pts[i + 1].t - pts[i].t; if (dt <= 0) continue;
    const b = bearingDeg(pts[i].lat, pts[i].lon, pts[i + 1].lat, pts[i + 1].lon) * D2R;
    sx += dt * Math.cos(2 * b); sy += dt * Math.sin(2 * b); wsum += dt;
  }
  const axis = wsum ? (Math.atan2(sy, sx) / 2 / D2R) : 0;
  let autoDeg = ((axis - 90) % 360 + 360) % 360;
  if (turns.length) {
    const altDeg = (autoDeg + 180) % 360;
    let g1 = 0, g2 = 0;
    for (const tr of turns) {
      if (gtAngDist(tr.mid, (autoDeg + 180) % 360) <= gtAngDist(tr.mid, autoDeg)) g1++;
      if (gtAngDist(tr.mid, (altDeg + 180) % 360) <= gtAngDist(tr.mid, altDeg)) g2++;
    }
    if (g2 > g1) autoDeg = altDeg;
  }
  return { turns, autoDeg: Math.round(autoDeg) % 360 };
}
/* heading at mid-turn: closer to downwind (wind+180°) → gybe, closer to upwind (wind) → tack */
function gtClassify(turns, windDeg) {
  const up = ((windDeg % 360) + 360) % 360, down = (up + 180) % 360;
  let g = 0, t = 0;
  for (const tr of turns) {
    tr.kind = gtAngDist(tr.mid, down) <= gtAngDist(tr.mid, up) ? 'gybe' : 'tack';
    tr.ok = tr.minKts >= FOIL_STD_KTS;
    if (tr.kind === 'gybe') g++; else t++;
  }
  return { gybe: g, tack: t };
}

/* 포일링: 8노트 이상으로 이어진 구간 */
function foilAnalysis(pts) {
  const secs = []; let cur = null;
  pts.forEach((p, i) => {
    if (p.v >= FOIL_STD_KTS && !(cur && p.brk)) { if (!cur) cur = { a: i, b: i, gap: 0 }; cur.b = i; cur.gap = 0; }
    else if (cur && (++cur.gap > 2 || p.brk)) { secs.push(cur); cur = null; }
  });
  if (cur) secs.push(cur);
  const r = { sec: 0, n: 0, longM: 0 };
  for (const s of secs) {
    let d = 0; for (let i = s.a + 1; i <= s.b; i++) d += segM(pts[i - 1], pts[i]);
    const t = pts[s.b].t - pts[s.a].t; if (t <= 0) continue;
    r.n++; r.sec += t; r.longM = Math.max(r.longM, d);
  }
  return r;
}

/* 구간 최고 속도(노트). 신호가 끊긴 자리는 건너뛰지 않는다 */
function bestSpeeds(pts) {
  const n = pts.length, cum = new Float64Array(n), seg = new Int32Array(n);
  for (let i = 1; i < n; i++) { cum[i] = cum[i - 1] + segM(pts[i - 1], pts[i]); seg[i] = seg[i - 1] + (pts[i].brk || pts[i].t - pts[i - 1].t > 30 ? 1 : 0); }
  const time = sec => { let b = null; for (let i = 0, j = 0; j < n; j++) { while (i < j && (seg[i] !== seg[j] && sec < 600 || pts[j].t - pts[i + 1].t >= sec)) i++; const dt = pts[j].t - pts[i].t; if (dt >= sec && dt < sec * 1.5 + 2) b = Math.max(b || 0, (cum[j] - cum[i]) / dt * KTS_FROM_MS); } return b; };
  const dist = m => { let b = null; for (let i = 0, j = 0; j < n; j++) { while (i < j && (seg[i] !== seg[j] || cum[j] - cum[i + 1] >= m)) i++; if (cum[j] - cum[i] >= m && pts[j].t > pts[i].t) b = Math.max(b || 0, (cum[j] - cum[i]) / (pts[j].t - pts[i].t) * KTS_FROM_MS); } return b; };
  return { best2sKts: time(2), best5sKts: time(5), best10sKts: time(10), best20sKts: time(20), best100mKts: dist(100), best500mKts: dist(500), best1hKts: time(3600) };
}

/* 차로 이동한 구간 찾기: 시속 60km 이상이 20초 넘게 이어진 곳. 앞쪽이면 앞을, 뒤쪽이면 뒤를 자르자고 권한다 */
function carCut(pts) {
  const runs = []; let a = -1;
  for (let i = 0; i <= pts.length; i++) {
    const fast = i < pts.length && pts[i].v > 32.4 && !(a >= 0 && pts[i].brk);
    if (fast && a < 0) a = i;
    if (!fast && a >= 0) { if (pts[i - 1].t - pts[a].t >= 20) runs.push([a, i - 1]); a = -1; }
  }
  if (!runs.length) return null;
  const T = pts[pts.length - 1].t; let from = 0, to = pts.length - 1;
  for (const [x, y] of runs) {
    // 멈춰 있던 자리(시속 4km 아래)까지 넓혀서 자른다
    if (pts[x].t < T - pts[y].t) { let k = y; while (k < pts.length - 1 && pts[k].v > 2.2) k++; from = Math.max(from, k); }
    else { let k = x; while (k > 0 && pts[k].v > 2.2) k--; to = Math.min(to, k); }
  }
  return to - from > 10 ? [from, to] : null;
}
