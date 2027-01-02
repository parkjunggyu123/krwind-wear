"""다시 보기 영상의 땅 모양(coast.js)을 만든다.
자료: GSHHG 해안선(Wessel·Smith, LGPL) — pip download basemap-data-hires 로 받은 묶음 파일.
쓰기: pip install shapely numpy; python3 tools/gen_coast.py basemap_data_hires-….whl
형식: 0.25도 칸마다 [칸 위도 i16, 칸 경도 i16, 고리 수 u16], 고리마다 [점 수, 이어 붙인 차이(지그재그 가변 정수)]. 한 단위는 0.25도/8192(약 3m)
"""
import base64, re, struct, sys, zipfile
from pathlib import Path
import numpy as np
from shapely.geometry import Polygon, box
from shapely.ops import unary_union
from shapely import make_valid

ROOT = Path(__file__).resolve().parents[1]
z = zipfile.ZipFile(sys.argv[1]); P = 'mpl_toolkits/basemap_data/gshhs'
src = z.read(P + '_f.dat'); rows = [l.split() for l in z.read(P + 'meta_f.dat').decode().splitlines()]
S, PAD, Q = .25, .002, 8192
want = {(i, j) for i in range(int(32.75 / S), int(38.75 / S)) for j in range(int(124.5 / S), int(131 / S))}
spots = [(float(a), float(b)) for a, b in re.findall(r'Place\("[^"]+", \w+, [-\d.]+, [-\d.]+, ([-\d.]+), ([-\d.]+)', (ROOT / 'shared/java/com/krwind/wear/data/PlaceList.kt').read_text())]
for a, b in spots: want |= {(int(np.floor((a + u * .24) / S)), int(np.floor((b + v * .26) / S))) for u in (-1, 0, 1) for v in (-1, 0, 1)}
print('스팟', len(spots), '칸', len(want)); cells = {c: [[], []] for c in want}
la = np.array([c[0] for c in want]) * S; lo = np.array([c[1] for c in want]) * S; W = list(want)
for r in rows:
    if r[0] not in '12': continue
    s, n = float(r[3]), float(r[4]); k = np.nonzero((la < n + .01) & (la + S > s - .01))[0]
    if not len(k): continue
    a = np.frombuffer(src[int(r[5]):int(r[5]) + int(r[6])], '<f4').reshape(-1, 2).astype(float)
    for sh in (-360, 0, 360):
        x0, x1 = a[:, 0].min() + sh, a[:, 0].max() + sh; kk = [i for i in k if lo[i] < x1 and lo[i] + S > x0]
        if not kk: continue
        g = Polygon(np.c_[a[:, 0] + sh, a[:, 1]])
        if len(a) < 200000 and not g.is_valid: g = make_valid(g)
        if len(a) > 20000:   # 큰 땅은 위도 띠로 먼저 잘라 빠르게
            for y in sorted({W[i][0] for i in kk}):
                row = [i for i in kk if W[i][0] == y]; b = g if g.is_valid else make_valid(g); g = b; t = b.intersection(box(min(lo[row]) - .01, y * S - .01, max(lo[row]) + S + .01, y * S + S + .01))
                for i in row: cells[W[i]][int(r[0]) - 1].append(t)
        else:
            for i in kk: cells[W[i]][int(r[0]) - 1].append(g)
def var(v):
    v = v * 2 if v >= 0 else -v * 2 - 1; o = bytearray()
    while v > 127: o.append(v & 127 | 128); v >>= 7
    o.append(v); return bytes(o)
out = bytearray(); nc = npt = 0
for (i, j), (land, lake) in sorted(cells.items()):
    B = box(j * S - PAD, i * S - PAD, j * S + S + PAD, i * S + S + PAD); g = unary_union([make_valid(x.intersection(B)) for x in land])
    if lake: g = g.difference(unary_union([make_valid(x.intersection(B)) for x in lake]))
    g = g.simplify(.00010); R = []
    for p in getattr(g, 'geoms', [g]):
        if p.geom_type == 'Polygon' and not p.is_empty: R += [p.exterior, *p.interiors]
    rings = []
    for r in R:
        q = np.round((np.array(r.coords)[:-1] - [j * S, i * S]) / S * Q).astype(int); q = q[np.r_[True, np.any(np.diff(q, axis=0), axis=1)]]
        if len(q) > 2: rings.append(q)
    nc += 1; out += struct.pack('<hhH', i, j, len(rings))
    for q in rings:
        out += var(len(q)); npt += len(q); d = np.diff(np.vstack([[0, 0], q]), axis=0)
        for x, y in d: out += var(int(x)) + var(int(y))
f = ROOT / 'mobile/src/main/assets/www/coast.js'; f.write_text("/* tools/gen_coast.py 가 만든 해안선. 자료: GSHHG (Wessel & Smith, LGPL) */\nconst COAST = '" + base64.b64encode(out).decode() + "';\n"); print('칸', nc, '점', npt, '크기', len(out))
