"""타는 사람 3D 모델을 만든다 → mobile/src/main/assets/www/riders.js
모두 직접 정한 치수로 빚은 것이다. 단위 m, 앞 +x · 왼쪽 +y · 위 +z, 물 높이 z=0. 바람은 왼쪽(+y)에서 분다.
한 점 16바이트: 위치 int16×3(1/4000m) + 빈칸, 법선 int8×3 + 그늘 uint8, 색 uint8×3 + 재질재질(0 천, 1 반짝임, 2 세일, 3 보드)"""
import base64, os, sys
import numpy as np
from skimage.measure import marching_cubes
from scipy.sparse import coo_matrix
V = lambda *a: np.array(a, float)
unit = lambda v: v / (np.linalg.norm(v) + 1e-9)
hexc = lambda h: np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], float)

# ── 빚는 재료 (거리 함수)
def cone(a, b, r1, r2):
    def f(p):
        d = b - a; h = np.clip((p - a) @ d / (d @ d), 0, 1); return np.linalg.norm(p - a - h[:, None] * d, axis=1) - (r1 + (r2 - r1) * h)
    return f
def ell(c, R, rad):  # R: 행이 축인 회전
    rad = np.array(rad, float)
    def f(p):
        q = (p - c) @ R.T; k0 = np.linalg.norm(q / rad, axis=1); k1 = np.linalg.norm(q / rad ** 2, axis=1); return k0 * (k0 - 1) / (k1 + 1e-9)
    return f
def smin(a, b, k): h = np.maximum(k - np.abs(a - b), 0) / k; return np.minimum(a, b) - h * h * k * .25
def blend(fs_, k):
    def f(p):
        d = fs_[0](p)
        for g in fs_[1:]: d = smin(d, g(p), k)
        return d
    return f
def cut(f, *planes):  # planes: (점, 바깥 방향)
    def g(p):
        d = f(p)
        for c, n in planes: d = np.maximum(d, (p - c) @ n)
        return d
    return g
def scut(f, k, *planes):  # 모서리가 둥근 자르기
    def g(p):
        d = f(p)
        for c, n in planes: d = -smin(-d, -((p - c) @ n), k)
        return d
    return g
grow = lambda f, t: (lambda p: f(p) - t)
def frame(x, z): z = unit(z); y = unit(np.cross(z, x)); return np.array([unit(np.cross(y, z)), y, z])  # 앞·왼쪽·위

class Model:
    def __init__(s): s.parts = []; s.occ = []
    def sdf(s, f, lo, hi, col, mat=0, step=.011, tris=3000, occ=True):
        lo, hi = np.array(lo, float), np.array(hi, float); step = max(step, .004)
        for _ in range(4):  # 면 수에 맞는 고른 간격을 찾아 깎고, 점을 겉면에 딱 붙인다 (면을 줄이면 길쭉한 면 때문에 얼룩이 진다)
            n = np.ceil((hi - lo) / step).astype(int) + 1; g = np.stack(np.meshgrid(*[lo[i] + np.arange(n[i]) * step for i in range(3)], indexing='ij'), -1).reshape(-1, 3)
            v, t, _, _ = marching_cubes(f(g).reshape(n), 0, spacing=(step,) * 3); v = v + lo; t = t.astype(np.int64)
            if len(t) <= tris * 1.1: break
            step *= (len(t) / tris) ** .5
        e = .006; nr = lambda v: (lambda N: N / (np.linalg.norm(N, axis=1)[:, None] + 1e-9))(np.stack([f(v + e * np.eye(3)[i]) - f(v - e * np.eye(3)[i]) for i in range(3)], 1))
        for _ in range(2): v = v - nr(v) * np.clip(f(v), -step, step)[:, None] * .9
        N = nr(v)
        a, b, c = v[t[:, 0]], v[t[:, 1]], v[t[:, 2]]; bad = (np.cross(b - a, c - a) * N[t[:, 0]]).sum(1) < 0; t[bad] = t[bad][:, ::-1]
        C = col(v) if callable(col) else np.tile(hexc(col), (len(v), 1)); s.parts.append((v, N, C, np.full(len(v), mat), t)); occ and s.occ.append((f, lo - .3, hi + .3))
    def loop(s, f, c, x, y, h, col, off=.004, n=64):  # 겉면을 한 바퀴 두르는 띠
        z = unit(np.cross(x, y)); A = np.linspace(0, 2 * np.pi, n + 1); D = np.cos(A)[:, None] * x + np.sin(A)[:, None] * y; R = []
        for k in np.linspace(-1, 1, 5):
            o = c + z * h * k; lo, hi = np.zeros(n + 1), np.full(n + 1, .4)
            for _ in range(22): m = (lo + hi) / 2; q = f(o + D * m[:, None]) < 0; lo = np.where(q, m, lo); hi = np.where(q, hi, m)
            R.append(o + D * (lo + off - .003 * (abs(k) == 1) * 2)[:, None])
        k = len(s.parts); s.grid(np.array(R), hexc(col), 0, True); v, N, C, m, t = s.parts[k]; flip = ((v - c) * N).sum() < 0; s.parts[k] = (v, -N if flip else N, C, m, t)
    def grid(s, P, C, mat, close=False):  # P: (행, 열, 3)
        h, w = P.shape[:2]; du = np.gradient(P, axis=1); dv = np.gradient(P, axis=0)
        if close: du = np.roll(P, -1, 1) - np.roll(P, 1, 1); du[:, 0] = P[:, 1] - P[:, -2]; du[:, -1] = du[:, 0]
        N = np.cross(du, dv); N /= np.linalg.norm(N, axis=2)[..., None] + 1e-9; i = np.arange(h * w).reshape(h, w)
        a, b, c, d = i[:-1, :-1].ravel(), i[:-1, 1:].ravel(), i[1:, 1:].ravel(), i[1:, :-1].ravel()
        C = np.broadcast_to(C, P.shape).reshape(-1, 3); m = np.broadcast_to(mat, (h, w)).ravel(); s.parts.append((P.reshape(-1, 3), N.reshape(-1, 3), C, m, np.concatenate([np.stack([a, b, c], 1), np.stack([a, c, d], 1)])))
    def tube(s, pts, rad, col, mat=1, n=10):
        pts = np.array(pts, float); rad = np.broadcast_to(rad, len(pts)); T = np.gradient(pts, axis=0); up = V(0, 0, 1) if abs(unit(T[0])[2]) < .9 else V(1, 0, 0); R = []
        for p, t, r in zip(pts, T, rad): t = unit(t); x = unit(np.cross(up, t)); y = np.cross(t, x); up = y if abs(t @ y) < .5 else up; a = np.linspace(0, 2 * np.pi, n + 1); R.append(p + r * (np.cos(a)[:, None] * x + np.sin(a)[:, None] * y))
        P = np.array(R); P = np.concatenate([np.tile(pts[0], (1, n + 1, 1)), P, np.tile(pts[-1], (1, n + 1, 1))]); k = len(s.parts); s.grid(P, hexc(col), mat, True); v, N, C, m, t = s.parts[k]
        N = N.reshape(P.shape); N[0] = -unit(T[0]); N[-1] = unit(T[-1]); c = P.mean(1, keepdims=True); flip = ((P - c) * N).sum() < 0; N[1:-1] *= -1 if flip else 1; s.parts[k] = (v, N.reshape(-1, 3), C, m, t[:, ::-1] if flip else t)
    def done(s):
        s.v, N, C, M, T, o = [], [], [], [], [], 0
        for v, n, c, m, t in s.parts: s.v.append(v); N.append(n); C.append(c); M.append(m); T.append(t + o); o += len(v)
        v, N, C, M, T = np.concatenate(s.v), np.concatenate(N), np.concatenate(C), np.concatenate(M), np.concatenate(T); ao = np.ones(len(v))
        for d, w in ((.03, .55), (.07, .5), (.15, .35), (.26, .2)):
            q = v + N * d; m = np.full(len(v), d)
            for f, lo, hi in s.occ:
                k = ((q > lo) & (q < hi)).all(1)
                if k.any(): m[k] = np.minimum(m[k], f(q[k]))
            ao -= w * np.clip(1 - m / d, 0, 1) * (M != 2)
        E = np.concatenate([T[:, [0, 1]], T[:, [1, 2]], T[:, [2, 0]]]); W = coo_matrix((np.ones(len(E)), (E[:, 0], E[:, 1])), shape=(len(v),) * 2).tocsr(); W = W + W.T; dg = np.asarray(W.sum(1)).ravel() + 1e-9
        for _ in range(5): ao = .4 * ao + .6 * (W @ ao) / dg  # 그늘을 부드럽게
        return v, N, C, M, T, np.clip(ao, .22, 1)

# ── 사람
SUIT, SUIT2, VEST, VEST2, SKIN, BOOT, HELM, GLASS, HAIR = '#16324a', '#0fa3a8', '#ff7a2f', '#ffd23f', '#d99a72', '#101c28', '#f4f7f9', '#0a1016', '#2a1c14'
def bend(a, b, l1, l2, hint):  # 두 마디 팔다리의 가운데 마디 자리
    d = b - a; L = min(np.linalg.norm(d), (l1 + l2) * .998); u = unit(d); x = (l1 * l1 - l2 * l2 + L * L) / (2 * L); h = np.sqrt(max(0, l1 * l1 - x * x)); return a + u * x + unit(hint - (hint @ u) * u) * h
def person(m, feet, toes, hip, chest, up, face, look, hands, knees, elbows, helmet=True, vest=True, barefoot=False, grip=None):
    """hip·chest: 골반과 어깨 가운데, face: 가슴이 보는 쪽, look: 얼굴이 보는 쪽. feet/hands 는 [왼쪽, 오른쪽]"""
    spine = unit(chest - hip); F = frame(face, spine); f, l, z = F; Hf = frame(unit(face * .7 + unit(look) * .3), spine)
    # 왼손은 왼쪽 것을, 왼발은 왼쪽 자리를 쓰게 한다 (팔다리가 꼬이지 않게)
    if (hands[0] - hands[1]) @ l < 0: hands, elbows, grip = hands[::-1], elbows[::-1], grip and grip[::-1]
    if (feet[0] - feet[1]) @ Hf[1] < 0: feet, toes, knees = feet[::-1], toes[::-1], knees[::-1]
    sh = [chest + l * .175 - z * .015, chest - l * .175 - z * .015]; hj = [hip + Hf[1] * .088 - z * .04, hip - Hf[1] * .088 - z * .04]; mid = hip * .55 + chest * .45
    torso = [ell(chest - z * .15 + f * .012, F, (.115, .168, .19)), ell(chest - z * .065 + f * .01, F, (.10, .185, .09)), ell(mid - f * .004, F, (.096, .132, .16)), ell(hip + Hf[2] * .01, Hf, (.094, .148, .11)), ell(hip - Hf[0] * .022 - z * .055 + Hf[1] * .06, Hf, (.066, .07, .088)), ell(hip - Hf[0] * .022 - z * .055 - Hf[1] * .06, Hf, (.066, .07, .088)), cone(sh[0] + z * .012, chest + z * .07, .055, .06), cone(sh[1] + z * .012, chest + z * .07, .055, .06)]
    body, boots, skin = [blend(torso, .07)], [], []
    for i in (0, 1):
        ank = feet[i] + V(0, 0, .085); k = bend(hj[i], ank, .43, .43, knees[i]); fw = unit(k - hj[i]); back = unit(hj[i] + ank - 2 * k + 1e-4); t = unit(toes[i])
        body += [blend([cone(hj[i], k, .079, .056), cone(hj[i] + fw * .1 - back * .015, k - fw * .1, .076, .05), ell(k, np.eye(3), (.056, .056, .056)), cone(k, ank, .052, .036), ell(k * .68 + ank * .32 + back * .018, frame(back, unit(k - ank)), (.052, .05, .115))], .04)]
        FR = frame(t, V(0, 0, 1)); boots.append(cut(blend([cone(ank + V(0, 0, .05), ank - V(0, 0, .02), .043, .042), ell(feet[i] - t * .045 + V(0, 0, .035), FR, (.045, .036, .038)), ell(feet[i] + t * .07 + V(0, 0, .03), FR, (.10, .044, .032)), cone(ank, feet[i] + t * .1 + V(0, 0, .025), .038, .026)], .04), (feet[i] + V(0, 0, .002), V(0, 0, -1))))
        w = hands[i]; e = bend(sh[i], w, .29, .255, elbows[i]); u = unit(w - e); body += [blend([ell(sh[i] + l * (.012 if i == 0 else -.012), F, (.061, .058, .063)), cone(sh[i], e, .058, .047), ell((sh[i] * .55 + e * .45) + f * .01, np.eye(3), (.056, .055, .055)), cone(e, e * .3 + w * .7, .048, .037), cone(e, w - u * .075, .044, .0325)], .03)]
        g = grip[i] if grip else None
        if g is not None:  # 봉을 감아쥔 손: 손등은 위, 손가락 네 개가 앞으로 넘어가 아래로 감기고 엄지는 밑에서 받친다
            g = unit(g); a = unit(u - (u @ g) * g); n = unit(np.cross(a, g)); ref = V(0, 0, 1) if abs(g[2]) < .7 else unit(w - chest); n = n if n @ ref > 0 else -n; at = lambda x, y, k: w + a * x + g * y + n * k
            palm = blend([ell(at(-.034, 0, .020), np.array([a, g, n]), (.046, .043, .019)), cone(at(-.008, -.031, .029), at(-.008, .031, .029), .0125, .0125), cone(w - u * .115, at(-.05, 0, .014), .027, .025)], .022); fin = []
            for q in range(4):
                y = (q - 1.5) * .0208; L = (1, 1.06, 1.03, .9)[q]; P = [at(-.006, y, .030), at(.027 * L, y, .022), at(.033 * L, y, -.010), at(.010, y, -.030)]; fin.append(blend([cone(P[0], P[1], .0112, .0102), cone(P[1], P[2], .0102, .0095), cone(P[2], P[3], .0095, .0085)], .004))
            tb = blend([cone(at(-.05, -.034, .006), at(-.026, -.038, -.014), .0145, .012), cone(at(-.026, -.038, -.014), at(.004, -.022, -.032), .0118, .0092)], .006); hb = [blend([palm, tb], .012), *fin]
            skin.append(blend([hb[0], lambda p, F=fin: np.min([f(p) for f in F], 0)], .007)); continue
        n = unit(np.cross(u, l if abs(u @ l) < .9 else z)); m_ = unit(np.cross(n, u)); hb = [blend([ell(w + u * .01, np.array([u, n, m_]), (.05, .041, .017)), cone(w - u * .09, w - u * .03, .026, .024)], .02)]
        for q in range(4): y = (q - 1.5) * .0195; L = (.9, 1.03, 1.06, .96)[q]; k0 = w + u * .045 + n * y; k1 = k0 + u * .036 * L + n * y * .12 - m_ * .006; hb.append(blend([cone(k0, k1, .0105, .0095), cone(k1, k1 + u * .032 * L - m_ * .013, .0095, .0078)], .004))
        hb.append(cone(w - u * .012 + n * .036, w + u * .03 + n * .062, .0135, .0095))
        skin.append(blend(hb, .010))
    suit = blend([body[0], body[1], body[3]], .09); suit = blend([suit, blend([body[2], body[4]], 5e-3)], .07); allp = np.array([*feet, *hands, hip, chest]); lo, hi = allp.min(0) - .3, allp.max(0) + .3
    m.sdf(suit, lo, hi, SUIT, 0, .012, 13000)
    for i in (0, 1): w = hands[i]; e = bend(sh[i], w, .29, .255, elbows[i]); u = unit(e - sh[i]); x = unit(np.cross(u, f + .01)); m.loop(cone(sh[i], e, .058, .047), sh[i] + u * .17, x, np.cross(u, x), .017, SUIT2, .008, 40)
    for i, b in enumerate(boots): m.sdf(b, feet[i] - .2, feet[i] + .22, SKIN if barefoot else BOOT, 0, .008, 700)
    for i, h in enumerate(skin): m.sdf(h, hands[i] - .14, hands[i] + .14, SKIN, 0, .004, 2600)
    if vest:
        vt = blend([*torso[:3], torso[6], torso[7]], .07); planes = [(hip + z * .10, -z), (chest + z * .045, z), (chest + l * .15, unit(l + z * .25)), (chest - l * .15, unit(-l + z * .25))]
        lo2, hi2 = np.minimum(hip, chest) - .3, np.maximum(hip, chest) + .3; m.sdf(scut(grow(vt, .019), .022, *planes), lo2, hi2, VEST, 0, .008, 7000)
        m.loop(grow(vt, .019), chest - z * .215, f, l, .017, VEST2, .0045); zf = chest - z * .215; fr = [chest - z * k for k in np.linspace(.03, .33, 16)]; R = []
        for c in fr:
            a, b = 0, .4
            for _ in range(22): q = (a + b) / 2; a, b = (q, b) if grow(vt, .019)((c + f * q)[None])[0] < 0 else (a, q)
            R.append(c + f * (a + .001))
        m.tube(R, .0055, SUIT, 0, 8)
    # 머리
    neck = chest + z * .075; hc = chest + unit(z * .8 + up * .35) * .245 + unit(look) * .03; H = frame(look, unit(unit(up) * .8 + z * .35)); a, b, c = H; at = lambda x, y, k: hc + a * x + b * y + c * k
    head = blend([ell(at(-.008, 0, .03), H, (.096, .076, .092)), ell(at(.022, 0, -.035), H, (.066, .058, .078)), ell(at(.05, 0, -.082), H, (.03, .032, .026)), ell(at(.045, .034, -.022), H, (.03, .026, .026)), ell(at(.045, -.034, -.022), H, (.03, .026, .026))], .035)
    face_ = blend([head, cone(at(.083, 0, .012), at(.102, 0, -.022), .0085, .013), ell(at(-.004, .078, -.012), H, (.019, .009, .03)), ell(at(-.004, -.078, -.012), H, (.019, .009, .03)), cone(at(.072, .017, -.056), at(.072, -.017, -.056), .0085, .0085)], .014)
    fs2 = blend([face_, cone(neck - z * .03, hc - c * .05 - a * .015, .054, .05)], .03)
    def skincol(p): q = (p - hc) @ H.T; C = np.tile(hexc(SKIN), (len(p), 1)); C[(np.abs(q[:, 2] + .057) < .0075) & (np.abs(q[:, 1]) < .024) & (q[:, 0] > .05)] = hexc('#bd7862'); C[(q[:, 2] > .0) & (q[:, 0] < .035) & (np.abs(q[:, 1]) < .074)] = hexc(HAIR); return C
    m.sdf(fs2, hc - .24, hc + .2, skincol, 0, .006, 5200)
    eye = lambda y: ell(at(.072, y, .014), np.array([unit(a + b * np.sign(y) * .45), unit(b - a * np.sign(y) * .45), c]), (.02, .034, .023))
    m.sdf(blend([eye(.034), eye(-.034), cone(at(.096, .01, .018), at(.096, -.01, .018), .006, .006), cone(at(.06, .066, .016), at(-.03, .08, .012), .0055, .005), cone(at(.06, -.066, .016), at(-.03, -.08, .012), .0055, .005)], .008), hc - .15, hc + .15, GLASS, 1, .005, 1500)
    if helmet:
        sh_ = ell(at(-.012, 0, .038), H, (.122, .098, .108)); ear = lambda s: ell(at(-.008, s * .084, -.012), H, (.038, .017, .05))
        hl = scut(sh_, .01, (at(0, 0, .036), unit(a * .45 - c))); brim = cut(ell(at(.06, 0, .05), H, (.088, .078, .013)), (at(.05, 0, 0), -a)); strip = scut(grow(hl, .0065), .004, (at(0, .019, 0), b), (at(0, -.019, 0), -b))
        m.sdf(hl, hc - .2, hc + .22, HELM, 1, .005, 3600); m.sdf(brim, hc - .2, hc + .22, SUIT, 1, .006, 500); m.sdf(strip, hc - .2, hc + .22, VEST, 1, .004, 2200, False); m.sdf(blend([ear(1), ear(-1)], .01), hc - .2, hc + .22, SUIT, 1, .006, 600)
    else:
        rng = np.random.default_rng(3); tuft = [cone(at(x, y, k), at(x - .035 - .02 * abs(y) / .07, y * 1.16, k - .012), .024, .012) for x, y, k in [(r[0] * .07 - .01, r[1] * .07, .085 + .03 * (1 - r[1] ** 2 - r[0] ** 2 * .5)) for r in rng.uniform(-1, 1, (26, 2))]]
        m.sdf(blend([cut(ell(at(-.014, 0, .036), H, (.11, .086, .098)), (at(.03, 0, .045), unit(a * .9 - c * .6)), (at(-.02, 0, -.045), -c)), *tuft], .02), hc - .2, hc + .22, HAIR, 0, .006, 2800)

# ── 보드와 포일
def board(m, x0, x1, w, th, z, rocker=.1, nose=2.2, tail=.62, wide=.5):
    L = x1 - x0; rows = 44; cols = 32; s = .5 - .5 * np.cos(np.linspace(0, np.pi, rows)); P = np.zeros((rows, cols + 1, 3)); C = np.zeros_like(P)
    for i, u in enumerate(s):
        q = (u - wide) / (1 - wide) if u > wide else (wide - u) / wide; h = w / 2 * (max(0, 1 - q ** nose) ** .62 if u > wide else (1 - (1 - tail) * q ** 2.4) * min(1, (u / .018 + 1e-4)) ** .35); t = th / 2 * min(1, (1 - u) / .09 + .12) ** .6 * min(1, u / .05 + .35) ** .5
        zc = z - th / 2 + rocker * max(0, (u - .55) / .45) ** 2.1 + rocker * .12 * max(0, (.25 - u) / .25) ** 2
        for j in range(cols + 1): a = 2 * np.pi * j / cols; cs, sn = np.cos(a), np.sin(a); y = h * np.sign(cs) * abs(cs) ** .62; zz = t * np.sign(sn) * abs(sn) ** .62; P[i, j] = (x0 + u * L, y, zc + zz); C[i, j] = (255 * u, 255 * abs(y) / (w / 2), 255 if sn > .02 else 0 if sn < -.02 else 127)
    k = len(m.parts); m.grid(P, hexc('#ffffff'), 3, True); v, N, _, mm, t = m.parts[k]; c = P.mean(1, keepdims=True); out = ((P - c).reshape(-1, 3) * N).sum() < 0; m.parts[k] = (v, -N if out else N, C.reshape(-1, 3), mm, t[:, ::-1] if out else t)
    f = cut(ell(V((x0 + x1) / 2, 0, z - th / 2), np.eye(3), (L * .62, w * .62, th * 9)), (V(0, 0, z), V(0, 0, 1)), (V(0, 0, z - th), V(0, 0, -1)), (V(0, w / 2, 0), V(0, 1, 0)), (V(0, -w / 2, 0), V(0, -1, 0))); m.occ.append((f, V(x0, -w, z - .4), V(x1, w, z + .4)))
def strap(m, c, d, z): d = unit(d); a = np.linspace(0, np.pi, 11); m.tube([c + d * np.cos(t) * .09 + V(0, 0, .115 * np.sin(t)) for t in a], .016, '#0e1a24', 0, 7)
def foil(m, x, z, depth=.95, span=.95):
    P = []; 
    for k in np.linspace(0, 1, 8): a = np.linspace(0, 2 * np.pi, 15); P.append(np.stack([x + .062 * np.cos(a), .0085 * np.sin(a) * (1 + .5 * np.cos(a)), np.full(15, z - k * depth)], 1))
    m.grid(np.array(P), hexc('#1b252e'), 1, True); zb = z - depth; m.tube([V(x + .42, 0, zb), V(x + .3, 0, zb), V(x - .35, 0, zb), V(x - .5, 0, zb)], [.012, .021, .018, .01], '#1b252e')
    for cx, sp, ch, arch in ((x + .30, span, .2, -.07), (x - .46, .42, .085, .03)):
        R = []
        for t in np.linspace(-1, 1, 25): c = ch * np.sqrt(max(.03, 1 - t ** 2 * .96)); a = np.linspace(0, 2 * np.pi, 15); R.append(np.stack([cx - abs(t) ** 2 * ch * .35 + c / 2 * np.cos(a), np.full(15, t * sp / 2), zb + .012 + arch * t * t + .011 * c / ch * np.sin(a) * (1 + .5 * np.cos(a))], 1))
        m.grid(np.array(R), hexc('#ff7a2f' if ch > .1 else '#1b252e'), 1, True)

# ── 윈드서핑 리그: 세일 색은 화면에서 (u 앞뒤, v 아래위)로 칠한다
def rig(m, foot, top, clew_dir, boom=1.46, size=1.0):
    ax = top - foot; L = np.linalg.norm(ax); ax /= L; bd = np.linspace(0, 1, 30); mast = lambda v: foot + ax * (L * v) + unit(V(-1, 0, 0)) * (.30 * max(0, v - .33) ** 2 + .05 * np.sin(np.pi * v) * 0)
    ch = lambda v: size * np.interp(v, [.03, .07, .14, .24, .335, .45, .6, .75, .88, .96, 1], [1.25, 1.52, 1.72, 1.86, 1.93, 1.74, 1.38, .99, .62, .38, .2]); drop = lambda v: np.interp(v, [.03, .1, .2, .335, 1], [.20, .08, .0, 0, 0])
    back0 = unit(clew_dir - (clew_dir @ ax) * ax); lee = unit(np.cross(ax, back0)); lee = lee if lee[1] < 0 else -lee; vs = np.linspace(.03, 1, 44); us = np.linspace(0, 1, 26); P = np.zeros((44, 26, 3)); C = np.zeros_like(P); M = np.full((44, 26), 2)
    def pt(u, v): tw = np.radians(2 + 17 * max(0, v - .3) ** 1.1); d = back0 * np.cos(tw) + lee * np.sin(tw); c = ch(v); return mast(v) + d * (u * c) + ax * (drop(v) * u * u * 1.0 - .05 * u * (v > .5)) + lee * (c * .125 * np.sin(np.pi * min(1, u ** .72)) * (1 - .35 * v))
    for i, v in enumerate(vs):
        for j, u in enumerate(us): P[i, j] = pt(u, v); C[i, j] = (255 * u, 255 * (v - .03) / .97, 0)
    m.grid(P, hexc('#ffffff'), 2); k = len(m.parts) - 1; v_, N, _, mm, t = m.parts[k]; m.parts[k] = (v_, N, C.reshape(-1, 3), mm, t)
    m.tube([mast(v) for v in np.linspace(0, 1.0, 20)], np.interp(np.linspace(0, 1, 20), [0, .05, .1, .3, 1], [.018, .018, .03, .033, .011]), '#14212c', 1, 10)
    b = boom / L; h0, hc = mast(b) + back0 * -.06, pt(1.0, b) + back0 * .10; arms = {}
    for s in (1, -1):
        pts = []; 
        for u in np.linspace(0, 1, 22): w = .20 * np.sin(np.pi * u ** .62) ** .8 + .018; pts.append(h0 * (1 - u) + hc * u + lee * (-s * w + .05 * np.sin(np.pi * u)))
        m.tube(pts, .0155, '#1b2a36', 1, 9); arms[s] = np.array(pts)
    m.tube([h0 + lee * .03, h0 - lee * .03], .045, '#ff7a2f'); m.tube([foot - ax * .05, foot + ax * .07], .03, '#2b3a46')
    line = arms[1]; a = line[8]; z = line[11]; m.tube([a + (z - a) * t - ax * (.24 * np.sin(np.pi * t)) - lee * .05 * np.sin(np.pi * t) for t in np.linspace(0, 1, 12)], .0045, '#ffd23f', 0, 6)
    return line, a * .5 + z * .5 - ax * .24 - lee * .05
def along(line, d): s = np.r_[0, np.cumsum(np.linalg.norm(np.diff(line, axis=0), axis=1))]; return np.array([np.interp(d, s, line[:, i]) for i in range(3)])

def windsurf(fl):
    m = Model(); z = .80 if fl else .13
    if fl: board(m, -1.30, .95, .80, .115, z, .07, nose=2.6, tail=.8, wide=.46); foil(m, -1.02, z - .1, .98, 1.0)
    else: board(m, -1.25, 1.15, .62, .11, z, .17, nose=2.0, tail=.55, wide=.45)
    foot = V(.06, 0, z + .03); line, _ = rig(m, foot, foot + V(-.72, .62, 4.18), V(-1, -.14, 0)); hf, hb = along(line, .58), along(line, 1.10); G = unit(hb - hf)
    w = .25 if fl else .17; ff, fb = V(-.42, w, z), V(-.98, w * .92, z); mid = (hf + hb) / 2; chest = V(mid[0] + .0, mid[1] + .50, z + 1.33); hip = V(mid[0] - .02, mid[1] + .47, z + .80)
    hip = V(mid[0] - .02, w + .46, z + .76); chest = V(mid[0] + .01, w + .62, z + 1.27)
    person(m, [fb, ff], [V(.35, -1, 0), V(.75, -1, 0)], hip, chest, V(0, -.1, 1), V(.18, -1, .12), V(1, -.38, .02), [hb, hf], [V(-.25, -1, .5), V(.35, -1, .5)], [V(-.3, .1, -1), V(.3, .1, -1)], grip=[G, G])
    for f in (ff, fb): strap(m, f + V(.05, -.06, 0), V(1, .35, 0), z)
    return m
def wing(m, c, strut, span, hs=1.62, chord=1.35):
    strut, span = unit(strut), unit(span - (span @ unit(strut)) * unit(strut)); n = unit(np.cross(strut, span)); n = n if n[1] < 0 else -n  # 바람 아래쪽
    le = lambda t: c + span * (t * hs) + strut * (.62 * abs(t) ** 2.2) - n * (.46 * abs(t) ** 2.0); te = lambda t: c + span * (t * hs * .97) + strut * (chord * (1 - .42 * abs(t) ** 2.2) + .10 * abs(t)) - n * (.50 * abs(t) ** 2.1)
    ts = np.linspace(-1, 1, 52); us = np.linspace(0, 1, 18); P = np.zeros((52, 18, 3)); C = np.zeros_like(P)
    for i, t in enumerate(ts):
        a, b = le(t), te(t)
        if abs(t) > .93: b = a + (b - a) * (1 - (abs(t) - .93) / .07 * .75)
        L = np.linalg.norm(b - a)
        for j, u in enumerate(us): P[i, j] = a + (b - a) * u + n * (L * .15 * np.sin(np.pi * u ** .7) * (1 - .3 * abs(t)) * (.55 + .45 * min(1, abs(t) / .22))); C[i, j] = (255 * u, 255 * (t + 1) / 2, 255)
    m.grid(P, hexc('#ffffff'), 2); k = len(m.parts) - 1; v_, N, _, mm, t = m.parts[k]; m.parts[k] = (v_, N, C.reshape(-1, 3), mm, t)
    q = np.linspace(-1, 1, 41); m.tube([le(t) - n * .03 for t in q], .088 * (1 - .62 * abs(q) ** 2.4), '#ff7a2f', 0, 14)
    s0 = c - n * .05; st = [s0 + strut * (x * chord * .98) - n * (.05 * np.sin(np.pi * x)) for x in np.linspace(0, 1, 16)]; m.tube(st, np.interp(np.linspace(0, 1, 16), [0, .1, .7, 1], [.07, .066, .055, .025]), '#14324a', 0, 12); st = np.array(st); G = []
    for a, b in ((.20, .40), (.50, .72)):
        pa, pb = along(st, a * chord), along(st, b * chord); m.tube([pa - n * .05, pa - n * .125, pb - n * .125, pb - n * .05], .0165, '#0e1a24', 0, 8); G.append((pa + pb) / 2 - n * .125)
    return G, strut
def wingfoil():
    m = Model(); z = .74; board(m, -.82, .84, .62, .12, z, .07, nose=2.4, tail=.72, wide=.5); foil(m, -.42, z - .1, .92, .98)
    (hf, hb), s = wing(m, V(.98, -.30, z + 1.62), V(-1, -.20, -.10), V(-.12, .62, .80)); ff, fb = V(.27, .02, z), V(-.36, .03, z)
    person(m, [fb, ff], [V(-.05, -1, 0), V(.45, -1, 0)], V(-.10, .30, z + .66), V(.10, .27, z + 1.17), V(0, -.1, 1), V(.45, -1, .05), V(1, -.25, .05), [hb, hf], [V(-.5, -1, .3), V(.7, -1, .3)], [V(-.4, .3, -1), V(.2, .3, -1)], grip=[s, s]); strap(m, ff + V(.02, -.05, 0), V(1, .2, 0), z); return m
def sup():
    m = Model(); z = .13; board(m, -1.55, 1.75, .76, .14, z, .22, nose=2.0, tail=.5, wide=.48); top, blade = V(.42, -.02, z + 1.60), V(.86, -.50, -.20); u = unit(blade - top); low = top + u * .78
    m.tube([top - u * .03, blade - u * .2], .0145, '#1b252e'); m.tube([top + V(-.03, .055, 0), top + V(.03, -.055, 0)], .016, '#ff7a2f', 0); sd = unit(np.cross(u, V(1, 0, .2))); R = []
    for k in np.linspace(0, 1, 14): w = .098 * np.sin(np.pi * (.10 + .84 * k)) ** .7; a = np.linspace(0, 2 * np.pi, 15); R.append(np.stack([blade + u * (k * .46 - .22) + sd * (w * np.cos(t)) + np.cross(u, sd) * (.008 * np.sin(t)) for t in a]))
    m.grid(np.array(R), hexc('#ffd23f'), 1, True)
    person(m, [V(-.06, .17, z), V(.02, -.17, z)], [V(1, .12, 0), V(1, -.12, 0)], V(-.20, 0, z + .76), V(.10, -.03, z + 1.19), V(.15, 0, 1), V(1, -.18, -.25), V(1, -.08, -.12), [top, low], [V(1, .2, .2), V(1, -.2, .2)], [V(-.2, 1, -.2), V(-.5, -1, -.4)], helmet=False, barefoot=True, grip=[V(-.03, .055, 0), u]); return m
def surf():
    m = Model(); z = .12; board(m, -.98, 1.0, .53, .07, z, .17, nose=1.9, tail=.62, wide=.5)
    for x, y in ((-.72, .15), (-.72, -.15), (-.86, 0)): m.tube([V(x, y, z - .07), V(x - .05, y, z - .13), V(x - .11, y, z - .18)], [.012, .01, .004], '#14212c')
    person(m, [V(-.52, .0, z), V(.28, .02, z)], [V(-.12, -1, 0), V(.5, -1, 0)], V(-.20, .20, z + .50), V(.06, -.02, z + .92), V(.1, -.1, 1), V(.5, -1, -.2), V(1, -.25, -.08), [V(-.42, .38, z + 1.12), V(.56, -.36, z + .84)], [V(-.1, -1, .5), V(.75, -.8, .5)], [V(-.3, .3, -1), V(.2, -.2, -1)], helmet=False, vest=False, barefoot=True); return m

def kite():
    """카이트보딩. 줄은 실제(20 m 남짓)보다 짧게 그려 사람과 카이트가 한 화면에 들어오게 한다"""
    m = Model(); z = .12; board(m, -.70, .70, .42, .035, z, .05, nose=3.2, tail=.9, wide=.5); hip = V(-.02, .40, z + .66); chest = V(.03, .70, z + 1.11); B = V(.12, .24, z + 1.36); K0 = V(2.3, -3.5, 5.75); L = unit(K0 - B)
    g = unit(V(1, -.12, 0) - (V(1, -.12, 0) @ L) * L); hf, hb = B + g * .14, B - g * .14; ff, fb = V(.27, -.02, z), V(-.27, -.02, z)
    person(m, [fb, ff], [V(-.25, -1, 0), V(.35, -1, 0)], hip, chest, V(0, .05, 1), V(.15, -1, .25), V(1, -.45, .12), [hb, hf], [V(-.45, -1, .5), V(.45, -1, .5)], [V(-.7, .1, -1), V(.7, .1, -1)], grip=[g, g])
    for q in (ff, fb): strap(m, q + V(.0, -.05, 0), V(1, 0, 0), z); m.tube([q + V(-.07, .09, .0), q + V(-.07, -.10, .004), q + V(.07, -.10, .004), q + V(.07, .09, .0)], .010, '#2b3a46', 0, 6)
    for x in (-.60, .60): m.tube([V(x, .13, z - .03), V(x, .13, z - .085)], [.016, .006], '#14212c')
    m.tube([B - g * .26, B - g * .22, B + g * .22, B + g * .26], [.022, .0155, .0155, .022], '#1b2a36'); hook = hip + unit(V(0, -1, .25)) * .15; cl = B + L * .55; m.tube([hook, B, cl], .0075, '#ff7a2f', 0, 7)
    F = V(.72, 0, .70); F = unit(F - (F @ L) * L); S = unit(np.cross(L, F)); R = 1.55; arc = lambda t: K0 + S * (R * 1.12 * np.sin(1.22 * t)) - L * (R * (1 - np.cos(1.22 * t)) * .95); out = lambda t: unit(S * np.sin(1.22 * t) + L * np.cos(1.22 * t))
    le = lambda t: arc(t) + F * (.42 - .50 * abs(t) ** 2.3); ch = lambda t: 1.12 * (1 - .62 * abs(t) ** 2.6); pt = lambda t, u: le(t) - F * (ch(t) * u) + out(t) * (ch(t) * .13 * np.sin(np.pi * u ** .7)) + L * 0
    ts, us = np.linspace(-1, 1, 56), np.linspace(0, 1, 16); P = np.array([[pt(t, u) for u in us] for t in ts]); C = np.array([[(255 * u, 255 * (t + 1) / 2, 160) for u in us] for t in ts]); m.grid(P, hexc('#ffffff'), 2); v_, N, _, mm, t_ = m.parts[-1]; m.parts[-1] = (v_, N, C.reshape(-1, 3), mm, t_)
    q = np.linspace(-1, 1, 44); m.tube([le(t) - out(t) * .03 for t in q], .078 * (1 - .55 * abs(q) ** 2.4), '#ff7a2f', 0, 12)
    for t in (-.62, 0, .62): m.tube([pt(t, u) - out(t) * .03 for u in np.linspace(.02, .97, 12)], np.linspace(.048, .022, 12), '#14324a', 0, 10)
    line = lambda a, b: m.tube([a, (a + b) / 2, b], .0065, '#e9eef2', 0, 5)
    for s in (1, -1): br = cl + (le(s * .5) - cl) * .72; line(cl, br); [line(br, le(t * s) - out(t * s) * .05) for t in (.28, .78)]; line(B + g * (.25 * (s if (S @ g) > 0 else -s)), pt(s * .99, .92))
    return m

if __name__ == '__main__':
    out = {}; 
    for k, f in dict(foil=lambda: windsurf(True), surf_w=lambda: windsurf(False), wing=wingfoil, sup=sup, surf=surf, kite=kite).items():
        v, N, C, M, T, ao = f().done(); n = len(v); assert n < 65536; A = np.zeros(n, dtype=[('p', '<i2', 4), ('n', 'i1', 3), ('a', 'u1'), ('c', 'u1', 3), ('m', 'u1')]); A['p'][:, :3] = np.round(v * 4000); A['n'] = np.round(N * 127); A['a'] = ao * 255; A['c'] = np.clip(np.round(C), 0, 255); A['m'] = M
        o = np.argsort(M[T].max(1) == 2, kind='stable'); T = T[o].astype('<u2'); solid = int((M[T].max(1) != 2).sum()); out[k] = (n, len(T), solid, base64.b64encode(A.tobytes()).decode(), base64.b64encode(T.tobytes()).decode()); print(k, n, '점', len(T), '면')
    p = os.path.join(os.path.dirname(__file__), '../../mobile/src/main/assets/www/riders.js'); open(p, 'w').write("'use strict';\n/* 타는 사람 3D 모델. tools/rider/make.py 가 만든 파일이라 직접 고치지 않는다 */\nconst RIDERS = {\n" + ',\n'.join(f"{k}: [{a},{b},{c},'{d}','{e}']" for k, (a, b, c, d, e) in out.items()) + '\n};\n'); print(os.path.getsize(p) // 1024, 'KB')
