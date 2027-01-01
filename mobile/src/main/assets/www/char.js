'use strict';
/* 내 캐릭터: 모두 새로 그린 그림이다. 서버에는 고른 번호만 한 줄(글자 11개)로 저장한다.
   자리 순서: 몸 · 피부 · 얼굴 · 눈 · 수염 · 머리 · 머리색 · 옷 · 옷 색 · 모자 · 안경. 번호는 뒤에 더하기만 한다(예전 캐릭터가 그대로 나오게) */
const CHK = ['sex', 'skin', 'face', 'eye', 'beard', 'hair', 'hc', 'wear', 'c', 'hat', 'glass'], CHM = [1, 5, 3, 3, 2, 9, 7, 5, 7, 4, 3];
const CHDEF = '01000100100', CHSEAT = { 1: '01200000011', 2: '02000010123', 3: '11000522211' };   // 처음 모습 / 안 꾸민 사람이 시상대에 설 때
const chRead = s => { const t = /^[0-9]{11}$/.test(s || '') ? s : CHDEF, o = {}; CHK.forEach((k, i) => { o[k] = Math.min(+t[i], CHM[i]); }); if (o.sex) o.beard = 0; return o; };
const chPack = o => CHK.map(k => o[k]).join('');
const SKINS = [['#f9dcc4', '#e3b799'], ['#f2c8a2', '#d9a47b'], ['#e5b07f', '#c48c5b'], ['#c68a5c', '#a36a40'], ['#96603c', '#754627'], ['#643f2a', '#47291a']];
const HAIRS = ['#1d1a1c', '#3c2a22', '#6b4327', '#a8713a', '#dcb268', '#b8452f', '#8f979e', '#3c6fb5'];
const WEARC = [['#ffc21f', '#d8930a'], ['#1c7fc0', '#115686'], ['#ec5a3c', '#b43a22'], ['#16a08a', '#0d6f60'], ['#e86aa0', '#b44275'], ['#7a57c0', '#543a8c'], ['#f4f6f8', '#bccad4'], ['#3d4f5d', '#26343f']];

const charSvg = (() => {
  const WS = '#1b2831', WL = '#3a4e58', R = v => Math.round(v * 10) / 10;
  /* 두 원을 감싼 모양: 팔다리 */
  const limb = (x1, y1, a, x2, y2, b, c) => { const d = Math.hypot(x2 - x1, y2 - y1), nx = -(y2 - y1) / d, ny = (x2 - x1) / d; return `<path d="M${R(x1 + nx * a)} ${R(y1 + ny * a)}L${R(x2 + nx * b)} ${R(y2 + ny * b)}A${R(b)} ${R(b)} 0 0 0 ${R(x2 - nx * b)} ${R(y2 - ny * b)}L${R(x1 - nx * a)} ${R(y1 - ny * a)}A${R(a)} ${R(a)} 0 0 0 ${R(x1 + nx * a)} ${R(y1 + ny * a)}Z" fill="${c}"/>`; };
  const sh = (x1, y1, a, x2, y2, b, c, k) => limb(x1 + a * .5, y1, a * k, x2 + b * .5, y2, b * k, c);
  const FACE = ['M-17-5C-17 12-9 23 0 23S17 12 17-5C17-27-17-27-17-5Z', 'M-18.5-4C-19 14-11 22 0 22S19 14 18.5-4C18.5-27-18.5-27-18.5-4Z', 'M-17.5-6L-17 9Q-14 19-6 23H6Q14 19 17 9L17.5-6C17.5-27-17.5-27-17.5-6Z', 'M-16-5C-16 10-7 25 0 25S16 10 16-5C16-27-16-27-16-5Z'];
  const JAW = ['M-17 1C-16 14-9 23 0 23S16 14 17 1', 'M-18.6 1C-17.4 15-10 22 0 22S17.4 15 18.6 1', 'M-17.3 1L-17 9Q-14 19-6 23H6Q14 19 17 9L17.3 1', 'M-15.7 1C-14.3 13-7 25 0 25S14.3 13 15.7 1'];
  const eye = (t, q, fe) => {
    const x = 7.6 * q; if (t === 3) return `<path d="M${R(x - 4)} 0Q${x}-4.5 ${R(x + 4)} 0" stroke="#2b1a14" stroke-width="2" fill="none" stroke-linecap="round"/>`;
    const h = [2.3, 3.1, 3.9][t];
    return `<path d="M${R(x - 4.4)} 0Q${x} ${R(-h * 1.7)} ${R(x + 4.4)}-.8Q${x} ${R(h * 1.25)} ${R(x - 4.4)} 0Z" fill="#fff"/><circle cx="${x}" cy="-.3" r="${Math.min(2.5, R(h * .9))}" fill="#2b1a14"/><circle cx="${R(x + .8)}" cy="-1.1" r=".8" fill="#fff"/><path d="M${R(x - 4.6)} .2Q${x} ${R(-h * 1.75)} ${R(x + 4.6)}-.8" stroke="#22150f" stroke-width="${fe ? 1.9 : 1.5}" fill="none" stroke-linecap="round"/>${t === 1 ? `<path d="M${R(x - 3.8)}-3Q${x}-6.4 ${R(x + 4)}-3.6" stroke="#22150f" stroke-width=".7" fill="none" opacity=".6"/>` : ''}${fe ? `<path d="M${R(x + 4.3 * q)}-.8l${2 * q}-1.8" stroke="#22150f" stroke-width="1.3" stroke-linecap="round"/>` : ''}`;
  };
  /* 머리: [몸 뒤로 가는 부분, 머리 뒤, 앞]. 모자를 쓰면 모자 밖으로 삐져나올 부분을 뺀다 */
  const CAP = 'M-18.5-4C-21-31-8-32 0-32S21-31 18.5-4', SHN = '<path d="M-10-26Q-3-30 6-29" stroke="#fff" stroke-width="2.2" fill="none" stroke-linecap="round" opacity=".28"/>', dots = (L, c) => L.map(p => `<circle cx="${p[0]}" cy="${p[1]}" r="${p[2]}" fill="${c}"/>`).join('');
  const SIDE = c => `<path d="M-18.3-12L-18.5-1-15.8-7V-12ZM18.3-12L18.5-1 15.8-7V-12Z" fill="${c}"/>`, SWEPT = c => `<path d="${CAP}C14-18 8-22 0-22S-14-18-18.5-4Z" fill="${c}"/>`;
  const hair = (t, c, hat) => {
    const P = d => `<path d="${d}" fill="${c}"/>`;
    if (t === 0) return ['', '', hat ? SIDE(c) : P(`${CAP}L16-9C15-16 10-18 4-16.5-4-14.5-10-17-14-13L-16-8Z`) + SHN];
    if (t === 1) return ['', '', hat ? SIDE(c) : P('M-18.5-3C-22-25-13-36 3-36 19-35 23-22 18.5-3L16.5-11C12-19 2-17-7-22-8-16-13-13-16.5-9Z') + '<path d="M-7-22C0-28 8-30 14-27" stroke="#fff" stroke-width="1.8" fill="none" opacity=".25" stroke-linecap="round"/>'];
    if (t === 2) return hat ? ['', dots([[-19, -5, 6.5], [19, -5, 6.5], [-20, 3, 6], [20, 3, 6]], c), ''] : ['', dots(Array.from({ length: 10 }, (_, i) => [R(21 * Math.sin(i * .42 - 1.9)), R(-12 - 17 * Math.cos(i * .42 - 1.9)), 8.5]).concat([[0, -16, 19]]), c), dots([[-15, -12, 5], [-9, -17, 5], [-3, -19, 5], [4, -19, 5], [10, -17, 5], [15, -12, 5]], c)];
    if (t === 3) return ['', '', hat ? '' : `<path d="${CAP}C15-17 9-20 0-20S-15-17-18.5-4Z" fill="${c}" opacity=".42"/>`];
    if (t === 4) return [P('M-22-6C-25-36 25-36 22-6L23 15Q14 21 0 20T-23 15Z'), '', (hat ? '' : P(`${CAP}L17-7C12-10 7-12 0-9-7-12-12-10-17-7Z`)) + P('M-19-8C-22 2-22 10-21 16L-16 15C-17 6-17 0-16-7ZM19-8C22 2 22 10 21 16L16 15C17 6 17 0 16-7Z') + (hat ? '' : SHN)];
    if (t === 5) return [P(hat ? 'M14-12C30-16 35-2 29 10 27 18 31 24 24 32 24 20 18 12 16 0Z' : 'M6-28C28-36 36-14 29 6 27 16 31 24 24 32 24 20 18 12 19-2 20-12 14-18 8-20Z'), '', hat ? SIDE(c) : SWEPT(c) + SHN];
    if (t === 6) return [P('M-22-8C-25-38 25-38 22-8L26 44Q14 50 0 48T-26 44Z'), '', P(hat ? 'M-19-12C-21-4-20 6-20 14-17 6-16 0-15-9ZM19-12C21-4 20 6 20 14 17 6 16 0 15-9Z' : 'M0-32C-21-32-22-12-20 14-16 4-14-13 0-22 14-13 16 4 20 14 22-12 21-32 0-32Z') + (hat ? '' : SHN)];
    if (t === 7) return [dots([[-20, -8, 10], [20, -8, 10], [-23, 6, 10], [23, 6, 10], [-22, 20, 10.5], [22, 20, 10.5], [-18, 33, 10], [18, 33, 10], [-6, 30, 11], [6, 30, 11], [0, 12, 21]].concat(hat ? [] : [[-10, -22, 12], [10, -22, 12]]).map(p => hat && p[1] < 0 ? [p[0], -2, 9] : p), c), '', P(hat ? 'M-19-12C-21-4-20 4-20 10-17 4-16 0-15-9ZM19-12C21-4 20 4 20 10 17 4 16 0 15-9Z' : 'M0-33C-21-33-23-12-20 8-15 0-13-13 2-23 14-14 16 0 20 8 23-12 21-33 0-33Z') + (hat ? '' : SHN)];
    if (t === 8) return [[-20, -14, -8, 8, 14, 20].map(x => { const d = `M${hat ? R(x * .9) : x} ${hat ? -4 : -16}C${R(x * 1.25)} 0 ${R(x * 1.2)} 20 ${R(x * 1.15)} ${R(44 - Math.abs(x) * .3)}`; return `<path d="${d}" stroke="${c}" stroke-width="5.5" stroke-linecap="round" fill="none"/><path d="${d}" stroke="#fff" stroke-dasharray="1.5 4" opacity=".35" fill="none"/>`; }).join(''), '', hat ? SIDE(c) : SWEPT(c) + '<path d="M-12-19-9-30M-4-22-3-32M4-22 3-32M12-19 9-30" stroke="#fff" stroke-width=".9" opacity=".3"/>'];
    return ['', hat ? '' : `<circle cx="0" cy="-37" r="9.5" fill="${c}"/>`, hat ? SIDE(c) : SWEPT(c) + `<path d="M-18.8-6Q-20 4-17.5 10" stroke="${c}" stroke-width="2" fill="none"/>` + SHN];
  };
  const HAT = [null,
    (c, d) => `<path d="M-22 4C-26-29-11-36 0-36S26-29 22 4L18 2 17-9Q0-15-17-9L-18 2Z" fill="${c}"/><path d="M6-36C22-32 24-18 22 4L18 2 17-9Q12-11 8-12 15-24 6-36Z" fill="${d}"/><path d="M-13-28Q-8-32 0-32" stroke="#fff" stroke-width="2.8" stroke-linecap="round" fill="none" opacity=".8"/><path d="M-10-24V-17M0-26V-18M10-24V-17" stroke="${WS}" stroke-width="3.3" stroke-linecap="round"/>`,
    (c, d) => `<path d="M-19.5-8C-22-31-9-35 0-35S22-31 19.5-8Q0-14-19.5-8Z" fill="${c}"/><path d="M5-35C20-32 21-22 19.5-8Q14-10 8-11 14-24 5-35Z" fill="${d}"/><path d="M-20-8.5Q0-17 20-8.5L23.5-3Q0-11-23.5-3Z" fill="${d}"/><circle cy="-23" r="5" fill="#fff"/>`,
    (c, d) => `<path d="M-18.5-13C-19-34-9-37 0-37S19-34 18.5-13Z" fill="${c}"/><path d="M-19-19Q0-24 19-19L29-6Q0-17-29-6Z" fill="${d}"/><path d="M-18.7-19Q0-24 18.7-19L19-15Q0-20-19-15Z" fill="#fff" opacity=".7"/>`,
    (c, d) => `<path d="M-20-7C-23-32-10-38 0-38S23-32 20-7Z" fill="${c}"/><path d="M-21-14Q0-19 21-14L21-5Q0-11-21-5Z" fill="${d}"/><circle cy="-40" r="5" fill="#fff"/><circle cx="1.5" cy="-38.5" r="2.5" fill="#d5dee5"/>`];
  const GLASS = ['',
    '<path d="M-19-6H19L17 4.5Q12 9 5.5 6.5L2 1H-2L-5.5 6.5Q-12 9-17 4.5Z" fill="#101a21"/><path d="M-15.5-4H-4L-6.5 4Q-12 6-14.5 3ZM4-4H15.5L14.5 3Q12 6 6.5 4Z" fill="#ff9b3d"/><path d="M-13-3l6 0-6 6zM7-3l6 0-6 6z" fill="#fff" opacity=".6"/>',
    '<g fill="#fff" fill-opacity=".18" stroke="#2a2a2e" stroke-width="1.7"><circle cx="-7.8" cy="-.5" r="6.4"/><circle cx="7.8" cy="-.5" r="6.4"/></g><path d="M-1.4-1.5Q0-2.6 1.4-1.5M-14-2L-18-2.5M14-2L18-2.5" stroke="#2a2a2e" stroke-width="1.6" fill="none"/>',
    '<path d="M-16-5H-1.5L-3 3Q-8 8-13.5 4ZM16-5H1.5L3 3Q8 8 13.5 4Z" fill="#161b20"/><path d="M-18-5H18" stroke="#161b20" stroke-width="2"/><path d="M-13-3.5h5l-4 5zM5-3.5h5l-4 5z" fill="#fff" opacity=".35"/>'];
  /* 머리 전체. 가운데가 (0,0). [몸 뒤, 앞] */
  const head = o => {
    const [s, d] = SKINS[o.skin], hc = HAIRS[o.hc], [b0, b, f] = hair(o.hair, hc, o.hat), [c, cd] = WEARC[o.c], fe = o.sex, hid = o.glass === 1 || o.glass === 3, low = `${JAW[o.face]}C${o.face === 3 ? 14 : 15} 9 9 8.4 5 8.2H-5C-9 8.4-${o.face === 3 ? 14 : 15} 9-${[17, 18.6, 17.3, 15.7][o.face]} 1Z`;
    return [b0, `${b}<circle cx="-17.5" cy="2" r="4.2" fill="${s}"/><circle cx="17.5" cy="2" r="4.2" fill="${d}"/><path d="${FACE[o.face]}" fill="${s}"/><path d="M5-23C15-21 15.8-8 15.8-5C15.8 11 9 22 0 22C10 14 13-8 5-23Z" fill="${d}" opacity=".32"/><g fill="#e8735a" opacity="${fe ? .28 : .14}"><ellipse cx="-10.5" cy="7" rx="3.6" ry="2.2"/><ellipse cx="10.5" cy="7" rx="3.6" ry="2.2"/></g>${o.beard === 1 ? `<path d="${low}" fill="${hc}" opacity=".38"/>` : o.beard === 2 ? `<path d="${low}" fill="${hc}" stroke="${hc}" stroke-width="3" stroke-linejoin="round"/>` : ''}<path d="M-.8 1Q-2.8 6 0 6.5 1.8 6.6 2.4 5.6" stroke="${d}" stroke-width="1.7" fill="none" stroke-linecap="round"/><path d="M-6 11.5Q0 19 6 11.5Q0 13.2-6 11.5Z" fill="#fff" stroke="${fe ? '#c2443f' : '#8e4a3a'}" stroke-width="1.7" stroke-linejoin="round"/>${hid ? '' : [-1, 1].map(q => { const x = 7.6 * q; return eye(o.eye, q, fe) + `<path d="M${R(x - 4.6)} ${q < 0 ? -6.2 : -7.4}Q${x}-10 ${R(x + 4.6)} ${q < 0 ? -7.4 : -6.2}" stroke="${o.hc === 4 ? '#a07a3c' : o.hc === 6 ? '#6d757c' : o.hc === 7 ? '#2a4f83' : hc}" stroke-width="${fe ? 1.7 : 2.5}" fill="none" stroke-linecap="round"/>`; }).join('')}${f}${o.hat === 1 ? `<path d="${JAW[o.face]}" fill="none" stroke="${WS}" stroke-width="2.2"/>` : ''}${o.hat ? HAT[o.hat](c, cd) : ''}${GLASS[o.glass]}`];
  };
  const TR = { 1: ['#fff0a8', '#f5b921', '#b87808', '#7a4d05'], 2: ['#ffffff', '#c3ced8', '#7f909e', '#566571'], 3: ['#ffd9b8', '#d98a50', '#9a5426', '#64330f'] };
  /* 금속 느낌은 면을 나눠 칠한다. 작은 그림에 그라데이션을 쓰면 일부 그래픽에서 화면이 통째로 죽는다 */
  const trophy = (k, x, y, w) => { const [l, m, d, o] = TR[k], z = w / 100; return `<g transform="translate(${R(x - 50 * z)} ${R(y - 124 * z)}) scale(${z})"><path d="M43 2C72 16 88 48 80 84L41 86C47 58 49 28 43 2Z" fill="${m}"/><path d="M43 2C72 16 88 48 80 84L69 84.600C75 50 66 22 43 2Z" fill="${d}" opacity=".6"/><path d="M43 2C49 28 47 58 41 86L48 85.600C54 58 54 28 43 2Z" fill="${d}" opacity=".5"/><path d="M44 4C58 24 66 52 62 85L53 85.400C58 56 56 28 44 4Z" fill="${l}" opacity=".85"/><path d="M43 2C72 16 88 48 80 84L41 86C47 58 49 28 43 2Z" fill="none" stroke="${o}" stroke-width="2.4" stroke-linejoin="round"/><path d="M43 2C50 30 48 60 41 86" fill="none" stroke="${o}" stroke-width="4" stroke-linecap="round"/><path d="M48 27Q61 27 71 36M48 46Q66 45 79 54M46 65Q64 63 82 69" fill="none" stroke="${o}" stroke-width="1.8" opacity=".6"/><path d="M53 50Q62 49 70 52L72 62Q62 60 52 61Z" fill="#fff" opacity=".55"/><path d="M50 12C60 20 66 28 69 36" stroke="#fff" stroke-width="3" fill="none" stroke-linecap="round" opacity=".8"/><path d="M2 91C20 83 76 82 99 89 82 97 22 99 2 91Z" fill="${m}"/><path d="M2 91C30 93.500 70 93 99 89 82 97 22 99 2 91Z" fill="${d}" opacity=".65"/><path d="M30 87.500C46 85.500 62 85.500 76 87 62 89.500 44 90 30 87.500Z" fill="${l}" opacity=".9"/><path d="M2 91C20 83 76 82 99 89 82 97 22 99 2 91Z" fill="none" stroke="${o}" stroke-width="2"/><path d="M46 95h10l2 8H44z" fill="${d}"/><path d="M24 102H78L82 112H20Z" fill="#2a353e"/><path d="M18 111H84L88 124H14Z" fill="#131b21"/><path d="M36 113.5H66V122H36Z" fill="${m}"/><path d="M36 113.5H66V116.500H36Z" fill="${l}" opacity=".8"/></g>`; };
  const star = (x, y, r) => `<path d="M${x} ${y - r}Q${x} ${y} ${x + r} ${y}Q${x} ${y} ${x} ${y + r}Q${x} ${y} ${x - r} ${y}Q${x} ${y} ${x} ${y - r}Z" fill="#fff" stroke="#f5b921" stroke-width=".8"/>`;
  /* pose 0: 손을 내린 평소 모습, 1~3: 시상대에서 트로피를 든 모습 */
  const body = (o, pose) => {
    const [s, sd] = SKINS[o.skin], [c, cd] = WEARC[o.c], fe = o.sex, w = o.wear, bare = w === 2 || w === 5, mark = o.c === 6 && w !== 3 ? '#12354b' : '#fff'; let leg = '', back = '', arms = '', tr = '', st = '';
    for (const q of [-1, 1]) {
      const hx = q * (fe ? 10 : 9), kx = q * (fe ? 12.5 : 14), ax = q * (fe ? 13 : 15), r = fe ? .86 : 1, low = w === 0 || w === 4 ? WS : s, up = bare ? s : WS, sx = q * (fe ? 12 : 11), sy = w === 5 ? -61 : -66;
      leg += limb(kx, -46, 8.6 * r, ax, -9, 5.2 * r, low) + sh(kx, -46, 8.6 * r, ax, -9, 5.2 * r, low === s ? sd : WL, .34) + limb(hx, -88, fe ? 12.4 : 12.8, kx, -46, 8.8 * r, up) + sh(hx, -88, 12.8, kx, -46, 8.8 * r, up === s ? sd : WL, .34);
      if (bare) leg += limb(hx, -88, 13.8, sx, sy, fe ? 11.2 : 11.8, w === 2 ? '#17414f' : cd) + `<path d="M${sx - 10.5} ${sy - 1}h21" stroke="${w === 2 ? c : '#fff'}" stroke-width="3"/>`;
      if (w === 1 || w === 3) leg += `<path d="M${R(kx - 8 * r)}-47h${R(16 * r)}" stroke="${c}" stroke-width="3"/>`;
      leg += `<path d="M${ax - 5.5}-12H${ax + 5.5}Q${ax + q * 8}-5 ${ax + q * 13}-2.5 ${ax + q * 14} 0 ${ax + q * 11} 0H${ax - q * 6}Q${ax - q * 7}-6 ${ax - q * 5.5}-12Z" fill="${w === 4 ? WS : s}"/>`;
    }
    const S = q => [q * (fe ? 21.5 : 26), fe ? -139 : -141], ar = fe ? .84 : 1, sl = w === 0 || w === 4, ac = sl ? WS : s, ad = sl ? WL : sd;
    const arm = (a, e, h) => { let g = limb(...a, 9.6 * ar, ...e, 7.2 * ar, ac) + limb(...e, 7.4 * ar, ...h, 5 * ar, ac) + sh(...a, 9.6 * ar, ...e, 7.2 * ar, ad, .3) + sh(...e, 7.4 * ar, ...h, 5 * ar, ad, .3); if (w === 2 || w === 3 || w === 5) g += limb(...a, 10.6 * ar, a[0] + (e[0] - a[0]) * .55, a[1] + (e[1] - a[1]) * .55, 9.8 * ar, w === 3 ? WS : c); return g; };
    const fist = (x, y) => `<rect x="${R(x - 6.8)}" y="${y - 7.5}" width="13.6" height="14" rx="5.5" fill="${s}"/><path d="M${R(x - 4.5)} ${y - 3}h9M${R(x - 4.5)} ${y + .5}h9M${R(x - 4.5)} ${y + 4}h9" stroke="${sd}" stroke-width="1.3" stroke-linecap="round"/>`;
    if (pose === 1) { tr = trophy(1, 0, -234, 112); arms = arm(S(-1), [-46, -183], [-29, -229]) + arm(S(1), [46, -183], [29, -229]) + fist(-27, -235) + fist(27, -235); st = star(34, -350, 9) + star(-40, -280, 6); }
    else if (pose) { const q = pose === 2 ? -1 : 1; tr = trophy(pose, q * 43, -220, 88); arms = arm(S(q), [q * 51, -174], [q * 43, -215]) + fist(q * 43, -220); back = arm(S(-q), [-q * 47, -116], [-q * 23, -94]) + fist(-q * 24, -95); st = star(pose === 2 ? -15 : 68, -314, 7); }
    else arms = [-1, 1].map(q => { const h = [q * (fe ? 35 : 41), -84]; return `<path d="M${h[0] - 5}-87h10q3 7 1 13-2 5-6 5t-6-5q-2-6 1-13z" fill="${s}"/><path d="M${h[0] - 1.5}-77v6M${h[0] + 2}-77v6" stroke="${sd}" stroke-width="1.2" stroke-linecap="round"/>${arm(S(q), [q * (fe ? 33 : 39), -112], h)}`; }).join('');
    const tc = w === 3 ? WS : c, td = w === 3 ? '#0f181e' : cd, ww = fe ? 18 : 24;
    let t = `<path d="M-8-168H8V-148Q0-140-8-148Z" fill="${sd}"/><path d="${fe ? 'M-28-138Q-24-149-11-151L0-145 11-151Q24-149 28-138C29-124 18-114 17-104 18-96 22-90 22-82H-22C-22-90-18-96-17-104-18-114-29-124-28-138Z' : 'M-34-139Q-30-151-13-153L0-146 13-153Q30-151 34-139C34-124 25-112 22-96L21-84H-21L-22-96C-25-112-34-124-34-139Z'}" fill="${tc}"/><path d="${fe ? 'M10-150.5Q24-149 28-138C29-124 18-114 17-104 18-96 22-90 22-82H9C13-104 15-126 10-150.5Z' : 'M12-152.5Q30-151 34-139C34-124 25-112 22-96L21-84H8C14-104 17-126 12-152.5Z'}" fill="${td}" opacity=".7"/>`;
    if (w < 2) t += `<path d="M0-146V-84" stroke="${cd}" stroke-width="2"/><path d="M${-ww}-107H${ww}M${1 - ww}-94H${ww - 1}" stroke="${WS}" stroke-width="4.5"/><rect x="-5" y="-110.5" width="10" height="7" rx="1.5" fill="#e8eef2"/><rect x="-5" y="-97.5" width="10" height="7" rx="1.5" fill="#e8eef2"/>`;
    if (w === 2) t += `<path d="${fe ? 'M-22-121Q0-113 22-121L19-112Q0-105-19-112Z' : 'M-30-124Q0-114 30-124L27-115Q0-105-27-115Z'}" fill="${o.c === 6 ? '#1c7fc0' : '#fff'}" opacity=".85"/>`;
    if (w === 3) t += `<path d="${fe ? 'M-22-139C-20-124-13-112-15-83M22-139C20-124 13-112 15-83' : 'M-28-141C-22-122-18-106-18-85M28-141C22-122 18-106 18-85'}" stroke="${o.c === 7 ? '#8fa3b0' : c}" stroke-width="5" fill="none"/>`;
    if (w === 4) t += `<path d="${fe ? 'M-24-129L18-115' : 'M-30-131L26-116'}" stroke="${mark}" stroke-width="4"/><path d="M-11-151Q0-145 11-151L9.5-160H-9.5Z" fill="${WS}"/>`;
    t += `<g transform="translate(${w < 2 ? (fe ? 9 : 12) : 0} ${w === 2 ? -135 : w === 4 ? -104 : -131}) scale(.48)" fill="${mark}"><path d="M3-17C12-10 16 1 15 11H3Z"/><path d="M0-10C-7-4-10 4-11 11H0Z" opacity=".8"/></g>`;
    const [b0, h] = head(o), hg = g => g ? `<g transform="translate(0-183)${fe ? ' scale(.98)' : ' scale(1.02)'}">${g}</g>` : '';
    return pose ? back + hg(b0) + leg + t + tr + (pose === 1 ? arms + hg(h) : hg(h) + arms) + st : hg(b0) + leg + arms + t + hg(h);
  };
  /* view: full(서 있는 모습) · seat(시상대) · face(얼굴만) · wear(옷만) */
  return (o, view = 'full', pose = 0, size = '') => {
    if (view === 'face') { const [a, b] = head(o); return `<svg viewBox="-37-49 74 76" ${size} aria-hidden="true"><path d="M-8 15H8V30H-8Z" fill="${SKINS[o.skin][1]}"/>${a}<path d="M-8 15H8V30H-8Z" fill="${SKINS[o.skin][1]}"/>${b}</svg>`; }
    return `<svg viewBox="${view === 'seat' ? '-92-380 184 382' : view === 'wear' ? '-62-160 124 163' : '-62-238 124 242'}" ${size} ${view === 'seat' ? 'class="ppl"' : ''} aria-hidden="true">${body(o, pose)}</svg>`;
  };
})();
