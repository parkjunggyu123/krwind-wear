'use strict';
/* 지도: 온라인 지도 조각 위에 경로와 스팟을 그린다. 인터넷이 없으면 바탕만 남고 경로는 그대로 보인다 */
const TILES = {
  road: { max: 18, url: (z, x, y) => `https://tile.openstreetmap.org/${z}/${x}/${y}.png`, by: '© OpenStreetMap', bg: '#cfe6f2' },
  sat: { max: 18, url: (z, x, y) => `https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/${z}/${y}/${x}`, by: '© Esri, Maxar, Earthstar', bg: '#17384a' }
};
class TileMap {
  constructor(el, o) {
    this.el = el; this.kind = o.kind || 'road'; this.draw2 = o.draw; this.onTap = o.tap; this.pad = o.pad || [0, 0, 0, 0];
    this.cv = document.createElement('canvas'); this.cv.setAttribute('role', 'img'); this.cv.setAttribute('aria-label', o.label || '지도'); el.prepend(this.cv);
    this.by = document.createElement('div'); this.by.className = 'mapby'; el.append(this.by);
    this.c = [34.9, 127.9]; this.z = 8; this.img = new Map(); this.pt = new Map();
    this.ro = new ResizeObserver(() => { const had = this.w; this.size(); if (!had && this.box) this.fit(this.box); else this.paint(); }); this.ro.observe(el);
    this.size(); this.touch(); this.set(this.kind);
  }
  size() { const r = this.el.getBoundingClientRect(), d = Math.min(3, devicePixelRatio || 1); this.w = r.width; this.h = r.height; this.d = d; this.cv.width = r.width * d; this.cv.height = r.height * d; }
  set(kind) { this.kind = kind; this.by.textContent = TILES[kind].by; this.paint(); }
  world(lat, lon, z) { const s = 256 * 2 ** z, a = Math.sin(lat * Math.PI / 180); return [(lon + 180) / 360 * s, (.5 - Math.log((1 + a) / (1 - a)) / (4 * Math.PI)) * s]; }
  back(x, y, z) { const s = 256 * 2 ** z, n = Math.PI - 2 * Math.PI * y / s; return [180 / Math.PI * Math.atan(Math.sinh(n)), x / s * 360 - 180]; }
  xy(lat, lon) { const a = this.world(lat, lon, this.z), o = this.o; return [a[0] - o[0], a[1] - o[1]]; }
  fit(b) { // [남, 서, 북, 동]
    this.box = b; if (!this.w) return; const [t, r, bo, l] = this.pad, A = this.world(b[2], b[1], 0), B = this.world(b[0], b[3], 0);
    this.z = Math.max(3, Math.min(17, Math.log2(Math.min((this.w - l - r) / Math.max(1e-6, B[0] - A[0]), (this.h - t - bo) / Math.max(1e-6, B[1] - A[1])))));
    const C = this.world(b[2], b[1], this.z), D = this.world(b[0], b[3], this.z);
    this.c = this.back((C[0] + D[0]) / 2 + (r - l) / 2, (C[1] + D[1]) / 2 + (bo - t) / 2, this.z); this.paint();
  }
  paint() { if (!this.raf) this.raf = requestAnimationFrame(() => { this.raf = 0; this.now(); }); }
  now() {
    if (!this.w) return; const g = this.cv.getContext('2d'), T = TILES[this.kind]; g.setTransform(this.d, 0, 0, this.d, 0, 0); g.fillStyle = T.bg; g.fillRect(0, 0, this.w, this.h);
    this.o = this.org();
    const tz = Math.max(0, Math.min(T.max, Math.round(this.z + (this.d > 1.5 ? .5 : 0)))), k = 2 ** (this.z - tz), S = 256 * k, N = 2 ** tz; let miss = 0;
    for (const pass of [0, 1]) for (let x = Math.floor(this.o[0] / S); x * S < this.o[0] + this.w; x++) for (let y = Math.max(0, Math.floor(this.o[1] / S)); y * S < this.o[1] + this.h && y < N; y++) {
      const tx = ((x % N) + N) % N, i = this.tile(tz, tx, y), X = x * S - this.o[0], Y = y * S - this.o[1];
      if (pass) { if (i.ok) g.drawImage(i, X, Y, S + .5, S + .5); else if (!i.bad) miss++; }
      else if (!i.ok) for (let u = 1; u < 5; u++) { const p = this.img.get(this.kind + (tz - u) + '/' + (tx >> u) + '/' + (y >> u)); if (p && p.ok) { const q = 256 >> u, m = (1 << u) - 1; g.drawImage(p, (tx & m) * q, (y & m) * q, q, q, X, Y, S + .5, S + .5); break; } }
    }
    this.draw2(g, this);
  }
  tile(z, x, y) {
    const k = this.kind + z + '/' + x + '/' + y; let i = this.img.get(k); if (i) return i;
    i = new Image(); i.onload = () => { i.ok = 1; this.paint(); }; i.onerror = () => { i.bad = 1; }; i.src = TILES[this.kind].url(z, x, y); this.img.set(k, i);
    if (this.img.size > 260) this.img.delete(this.img.keys().next().value); return i;
  }
  org() { const c = this.world(this.c[0], this.c[1], this.z); return [c[0] - this.w / 2, c[1] - this.h / 2]; }
  zoomAt(dz, x, y) { const a = this.org(), z = Math.max(4, Math.min(18, this.z + dz)), p = this.back(a[0] + x, a[1] + y, this.z); this.z = z; const b = this.world(p[0], p[1], z); this.c = this.back(b[0] - x + this.w / 2, b[1] - y + this.h / 2, z); this.paint(); }
  touch() {
    const e = this.cv; let moved = 0, last = 0; const at = v => { const r = e.getBoundingClientRect(); return [v.clientX - r.left, v.clientY - r.top]; };
    e.onpointerdown = v => { try { e.setPointerCapture(v.pointerId); } catch (_) {} if (!this.pt.size) moved = 0; this.pt.set(v.pointerId, at(v)); };
    e.onpointermove = v => {
      const p = this.pt.get(v.pointerId); if (!p) return; const q = at(v), o = [...this.pt.entries()].find(z => z[0] !== v.pointerId);
      const w = this.world(this.c[0], this.c[1], this.z), n = this.pt.size; this.c = this.back(w[0] - (q[0] - p[0]) / n, w[1] - (q[1] - p[1]) / n, this.z);
      if (o) { const a = Math.hypot(p[0] - o[1][0], p[1] - o[1][1]), b = Math.hypot(q[0] - o[1][0], q[1] - o[1][1]); if (a > 10 && b > 10) this.zoomAt(Math.log2(b / a), (q[0] + o[1][0]) / 2, (q[1] + o[1][1]) / 2); }
      moved += Math.hypot(q[0] - p[0], q[1] - p[1]); this.pt.set(v.pointerId, q); this.paint();
    };
    e.onpointerup = e.onpointercancel = v => {
      const p = this.pt.get(v.pointerId); this.pt.delete(v.pointerId); if (v.type !== 'pointerup' || !p || moved > 9 || this.pt.size) return;
      if (v.timeStamp - last < 300) { clearTimeout(this.tt); last = 0; return this.zoomAt(1, p[0], p[1]); } last = v.timeStamp; if (this.onTap) this.tt = setTimeout(() => this.onTap(p[0], p[1]), 290);
    };
    e.onwheel = v => { v.preventDefault(); const p = at(v); this.zoomAt(-v.deltaY / 400, p[0], p[1]); };
  }
  free() { clearTimeout(this.tt); this.ro.disconnect(); this.img.clear(); this.el.querySelectorAll('canvas,.mapby').forEach(x => x.remove()); }
}
