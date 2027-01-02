'use strict';
/* 다시 보기 영상의 땅. 앱에 담긴 해안선(coast.js · GSHHG, LGPL)으로 폰 안에서 만든다. 인터넷도 지도 사진도 쓰지 않는다
   해안선과 섬은 실제 모양이고, 산의 높낮이와 색은 보기 좋게 지어낸 것이다 */
const Land = (() => {
  const S = .25, Q = 8192, HALF = 26000, N = 1024, M = 512, cl = (x, a, b) => Math.max(a, Math.min(b, x)); let idx = null;
  const NAMES = '여수34.765,127.69,32|돌산도34.655,127.765|가막만34.675,127.655|남해도34.80,127.91,28|고흥34.61,127.29,28|광양34.97,127.65,30|순천34.95,127.49,28|하동35.05,127.79|사천35.0,128.09,28|통영34.855,128.43,30|거제도34.87,128.62,30|고성34.975,128.32,28|창원35.22,128.68,30|진해35.145,128.69|가덕도35.04,128.83|부산35.165,129.05,34|영도35.075,129.065|기장35.245,129.20|울산35.55,129.30,32|경주35.84,129.21,30|포항36.02,129.33,32|호미곶36.05,129.55|영덕36.41,129.36,28|강릉37.75,128.87,32|동해37.51,129.10,28|주문진37.885,128.81|양양38.07,128.60,30|속초38.195,128.56,30|고성38.36,128.46,28|제주33.485,126.53,32|한라산33.362,126.533|서귀포33.26,126.56,30|성산33.45,126.90|우도33.505,126.955|한림33.40,126.28|목포34.81,126.41,30|무안34.99,126.47,28|압해도34.87,126.31|해남34.57,126.60,28|진도34.46,126.23,28|완도34.35,126.70|안산37.32,126.82,30|대부도37.24,126.58|인천37.45,126.69,32|영종도37.49,126.50|강화도37.70,126.44|태안36.75,126.28,30|안면도36.50,126.36|서산36.78,126.46,28|보령36.35,126.60,28|군산35.97,126.72,30'.split('|').map(s => { const m = /^([^\d]+)([\d.]+),([\d.]+),?(\d+)?$/.exec(s); return [m[1], +m[2], +m[3], +(m[4] || 24)]; });
  const book = () => { if (idx) return idx; const t = atob(COAST), b = new Uint8Array(t.length); for (let i = 0; i < t.length; i++) b[i] = t.charCodeAt(i); const v = new DataView(b.buffer), C = new Map(); let p = 0;
    while (p < b.length) { const i = v.getInt16(p, true), j = v.getInt16(p + 2, true), n = v.getUint16(p + 4, true); p += 6; C.set(i + ',' + j, [p, n]); for (let k = 0; k < n; k++) { let c = 0, s = 0, x; do { x = b[p++]; c |= (x & 127) << s; s += 7; } while (x > 127); while (c && p < b.length) if (b[p++] < 128) c--; } } return idx = { b, C }; };
  const rest = () => new Promise(r => setTimeout(r, 0));
  const hash = (x, y) => { let h = Math.imul(x, 374761393) + Math.imul(y, 668265263) | 0; h = Math.imul(h ^ h >>> 13, 1274126177); return ((h ^ h >>> 16) >>> 0) / 4294967296; };
  const noise = (x, y) => { const i = Math.floor(x), j = Math.floor(y); let u = x - i, v = y - j; u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v); const a = hash(i, j), b = hash(i + 1, j), c = hash(i, j + 1), d = hash(i + 1, j + 1); return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v; };
  /* c: [위도, 경도] 가운데, P: 가운데를 0으로 한 미터 길, day: 그날 전체 길. 바다 자료가 없거나 길이 땅 위(강·호수)면 null 을 돌려 바다만 그리게 한다 */
  async function make(c, P, wind, day = []) {
    const { b, C } = book(), kx = 111320 * Math.cos(c[0] * Math.PI / 180), cv = document.createElement('canvas'); cv.width = cv.height = N; const g = cv.getContext('2d', { willReadFrequently: true }), px = 2 * HALF / N, dy = HALF / 111320, dx = HALF / kx; let have = 0, all = 0;
    for (let i = Math.floor((c[0] - dy) / S); i * S < c[0] + dy; i++) for (let j = Math.floor((c[1] - dx) / S); j * S < c[1] + dx; j++) {
      all++; const q = C.get(i + ',' + j); if (!q) continue; have++; let [p, n] = q; const rd = () => { let v = 0, s = 0, x; do { x = b[p++]; v |= (x & 127) << s; s += 7; } while (x > 127); return v; }, zz = () => { const v = rd(); return v & 1 ? -(v + 1) / 2 : v / 2; };
      const X0 = (j * S - c[1]) * kx / px + N / 2, Y0 = N / 2 - (i * S - c[0]) * 111320 / px, fx = S / Q * kx / px, fy = S / Q * 111320 / px; g.beginPath(); while (n--) { let k = zz(), x = 0, y = 0, f = 1; while (k--) { x += zz(); y += zz(); g[f ? 'moveTo' : 'lineTo'](X0 + x * fx, Y0 - y * fy); f = 0; } g.closePath(); } g.fill('evenodd');
    }
    if (have < all * .5) return null;
    let A = g.getImageData(0, 0, N, N).data, bad = 0; const at = p => [N / 2 + p[0] / px, N / 2 - p[1] / px]; for (const Q of [P, day]) { let on = 0; for (const p of Q) { const [x, y] = at(p); if (A[(Math.floor(y) * N + Math.floor(x)) * 4 + 3] > 127) on++; } if (on > Q.length * .25) bad = 1; } if (bad) return null;
    /* 해안선 오차로 길이 땅에 닿지 않게 길 둘레는 물로 비운다 */
    g.globalCompositeOperation = 'destination-out'; g.lineWidth = 220 / px; g.lineCap = g.lineJoin = 'round'; for (const Q of [P, day]) { g.beginPath(); Q.forEach((p, i) => g[i ? 'lineTo' : 'moveTo'](...at(p))); g.stroke(); } A = g.getImageData(0, 0, N, N).data; cv.width = cv.height = 1; await rest();
    /* 바닷가까지 거리(땅 +, 물 -) */
    const D = new Float32Array(N * N), L = new Uint8Array(N * N); let any = 0; for (let i = 0; i < N * N; i++) { L[i] = A[i * 4 + 3] > 127; any += L[i]; } if (!any) return null;
    for (let y = 0, i = 0; y < N; y++) for (let x = 0; x < N; x++, i++) { const l = L[i]; D[i] = (x && L[i - 1] !== l) || (x < N - 1 && L[i + 1] !== l) || (y && L[i - N] !== l) || (y < N - 1 && L[i + N] !== l) ? Math.abs(A[i * 4 + 3] / 255 - .5) + .02 : 1e6; }
    for (let y = 0, i = 0; y < N; y++) for (let x = 0; x < N; x++, i++) { let d = D[i]; if (x) d = Math.min(d, D[i - 1] + 1); if (y) { d = Math.min(d, D[i - N] + 1); if (x) d = Math.min(d, D[i - N - 1] + 1.414); if (x < N - 1) d = Math.min(d, D[i - N + 1] + 1.414); } D[i] = d; }
    for (let y = N - 1, i = N * N - 1; y >= 0; y--) for (let x = N - 1; x >= 0; x--, i--) { let d = D[i]; if (x < N - 1) d = Math.min(d, D[i + 1] + 1); if (y < N - 1) { d = Math.min(d, D[i + N] + 1); if (x < N - 1) d = Math.min(d, D[i + N + 1] + 1.414); if (x) d = Math.min(d, D[i + N - 1] + 1.414); } D[i] = d; }
    for (let i = 0; i < N * N; i++) D[i] *= L[i] ? px : -px; await rest();
    /* 산: 어느 자리에서 봐도 같은 곳은 같은 모양이 되게 위도·경도로 정한다 */
    const H = new Float32Array(M * M), ox = c[1] * 88000, oy = c[0] * 111320, st = 2 * HALF / M; for (let y = 0; y < M; y++) for (let x = 0; x < M; x++) {
      const i = y * 2 * N + x * 2, d = Math.max(D[i], D[i + 1], D[i + N], D[i + N + 1]); if (d <= 0) continue; const X = ox + (x + .5) * st - HALF, Y = oy + HALF - (y + .5) * st; let h = 0, w = 1, a = .5, f = 1 / 3700;
      for (let k = 0; k < 5; k++) { let r = 1 - Math.abs(noise(X * f + k * 17, Y * f) * 2 - 1); r *= r; h += a * r * w; w = Math.min(1, r * 1.5); a *= .52; f *= 2; } H[y * M + x] = 3 + (1 - Math.exp(-d / 520)) * (20 + 540 * h * (.25 + .75 * cl((noise(X / 5800, Y / 5800) - .22) * 1.6, 0, 1)));
    } await rest();
    const im = new ImageData(N, N), o = im.data, hh = (x, y) => H[cl(y, 0, M - 1) * M + cl(x, 0, M - 1)], nx = new Float32Array(M * M), ny = new Float32Array(M * M); for (let y = 0; y < M; y++) for (let x = 0; x < M; x++) { const a = (hh(x - 1, y) - hh(x + 1, y)) / 2 / st, b2 = (hh(x, y + 1) - hh(x, y - 1)) / 2 / st, l = Math.hypot(a, b2, 1); nx[y * M + x] = a / l; ny[y * M + x] = b2 / l; }
    for (let y = 0, i = 0; y < N; y++) for (let x = 0; x < N; x++, i++) { const u = cl((x - .5) / 2, 0, M - 1.001), v = cl((y - .5) / 2, 0, M - 1.001), a = u | 0, e = v | 0, p = u - a, q = v - e, k = e * M + a, f = T => (T[k] * (1 - p) + T[k + 1] * p) * (1 - q) + (T[k + M] * (1 - p) + T[k + M + 1] * p) * q, d = D[i], j = i * 4; o[j] = f(nx) * 127 + 128; o[j + 1] = f(ny) * 127 + 128; o[j + 2] = cl(128 + Math.sign(d) * Math.sqrt(Math.abs(d) / 900) * 127, 0, 255); o[j + 3] = 255; }
    /* 산이 잘 보이고, 카메라 자리가 땅이 아니고, 돛에 사람이 덜 가리고, 해를 마주 보지 않는 방향 */
    const h = (x, y) => Math.abs(x) > HALF || Math.abs(y) > HALF ? 0 : hh(Math.floor((x / HALF + 1) / 2 * M), Math.floor((1 - y / HALF) / 2 * M)); let face = 0, best = -9; for (let k = 0; k < 24; k++) { const t = k * Math.PI / 12; let s = 0; for (const a of [-.2, .1, .4, .7, 1, 1.3, 1.6]) { const X = Math.cos(t + a), Y = Math.sin(t + a); let m = 0; for (let r = 500; r < 14000; r *= 1.25) m = Math.max(m, h(X * r, Y * r) / r); s += Math.min(.12, m) / 7; for (const r of [60, 120, 250, 500]) if (h(-X * r, -Y * r) > 0) s -= .02; s += .004 * -(X * wind[0] + Y * wind[1]) + .002 * Y - .05 * Math.max(0, Math.cos(t + a - .87) - .8); } if (s > best) { best = s; face = t; } }
    return { half: HALF, n: M, h: H, img: im, face, names: NAMES.map(([t, a, n, z]) => [t, (n - c[1]) * kx, (a - c[0]) * 111320, z]).filter(q => Math.abs(q[1]) < HALF && Math.abs(q[2]) < HALF) };
  }
  return { make };
})();
