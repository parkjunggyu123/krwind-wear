'use strict';
/* 윈드로그 폰 앱 화면. 기록 · 저장 · 서버는 앱(Native)이 하고 여기서는 보여 주기만 한다 */
const $ = (q, r = document) => r.querySelector(q), $$ = (q, r = document) => [...r.querySelectorAll(q)];
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');
const ls = { get(k, d) { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch (_) { return d; } }, set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (_) {} } };
let seq = 0; const waits = new Map();
const call = (m, a = {}) => new Promise(r => { waits.set(++seq, r); Native.call(seq, m, JSON.stringify(a)); });
const I = {
  rec: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="3.5" fill="currentColor"/>', wind: '<path d="M3 9h11a3 3 0 1 0-3-3M3 13h15a3 3 0 1 1-3 3M3 17h7"/>',
  live: '<path d="M12 3v12M12 3c5 2 7 6 7 10l-7 2M4 18c2.7 2 5.300 2 8 0 2.700 2 5.300 2 8 0"/>', rank: '<path d="M8 4h8v5a4 4 0 0 1-8 0zM8 5H4c0 4 2 5 4 5M16 5h4c0 4-2 5-4 5M12 13v4M8 20h8"/>',
  me: '<circle cx="12" cy="8" r="4"/><path d="M4.500 20c1.200-4 4-6 7.500-6s6.300 2 7.500 6"/>', back: '<path d="M15 5l-7 7 7 7"/>', share: '<path d="M12 15V4M8 8l4-4 4 4M5 13v6h14v-6"/>',
  full: '<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>', re: '<path d="M20 11a8 8 0 1 0-2.300 6.300M20 4.500V11h-6.500"/>', find: '<circle cx="11" cy="11" r="6.500"/><path d="M16 16l4.500 4.500"/>', play: '<path d="M7 4l13 8-13 8z" fill="currentColor"/>', stop: '<path d="M8 5v14M16 5v14"/>', star: '<path d="M12 3.500l2.600 5.400 5.900.800-4.300 4.100 1 5.900-5.200-2.800-5.200 2.800 1-5.900L3.500 9.700l5.900-.800z"/>'
};
const ic = (n, x = '') => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true" ${x}>${I[n]}</svg>`;
let C = null, R = [], tab = 'home', timer = 0, stack = [], maps = [];
const kmh = k => k * 1.852, spd = k => (C.unit === 'kmh' ? kmh(k) : k).toFixed(1), U = () => C.unit === 'kmh' ? 'km/h' : 'kts', km = m => (m / 1000).toFixed(m < 99500 ? 1 : 0);
const hms = s => { s = Math.round(s); const h = s / 3600 | 0, m = s / 60 % 60 | 0; return `${h}:${String(m).padStart(2, '0')}`; }, ms = s => { s = Math.round(s); return `${s / 60 | 0}:${String(s % 60).padStart(2, '0')}`; };
const clock = t => { const d = new Date(t); return `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`; }, day = t => { const d = new Date(t); return `${d.getMonth() + 1}월 ${d.getDate()}일`; };
const sport = k => C.sports.find(s => s.key === k) || C.sports[0], icon = k => `<img class="av" src="/res/drawable/${sport(k).icon}.png" alt="">`;
const DIR = ['북', '북동', '동', '남동', '남', '남서', '서', '북서'], dirName = d => DIR[Math.round(d / 45) % 8] + '풍';
function toast(t) { const e = $('#toast'); e.textContent = t; e.classList.add('on'); clearTimeout(toast.t); toast.t = setTimeout(() => e.classList.remove('on'), 2600); }
const gearLine = g => g ? [['sail', '세일 ', ' m²'], ['wing', '윙 ', ' m²'], ['kite', '카이트 ', ' m²'], ['board', '보드 ', ''], ['front', '프론트윙 ', ''], ['back', '백윙 ', ''], ['fin', '핀 ', ''], ['mast', '마스트 ', '']].filter(f => g[f[0]]).slice(0, 4).map(f => f[1] + String(g[f[0]]).split('/')[0] + f[2]).join(' · ') : '';

/* 차 이동을 자른 기록은 자른 값으로 보여 준다 */
function norm(r) {
  const t = r.meta && r.meta.trim;
  return { ...r, spot: r.meta.spot || '', memo: r.meta.memo || '', watch: !!r.meta.watch, fc: r.meta.fc, trim: t, t: t ? t.startTs : r.startTs, sec: t ? t.sec : r.elapsedSec, m: t ? t.m : r.distM, max: t ? t.max : r.maxKts };
}
const reload = async () => { R = (await call('records')).map(norm); };
const open_ = async (fn, body) => call('open', { fn, body });

/* ───────── 틀 ───────── */
const TABS = [['home', 'rec', '기록'], ['wind', 'wind', '바람·물때'], ['live', 'live', '입수 중'], ['rank', 'rank', '랭킹'], ['me', 'me', '내 정보']];
function freeMaps() { maps.forEach(m => m.free()); maps = []; }
function go(t) {
  tab = t; clearInterval(timer); freeMaps(); $('#view').scrollTop = 0;
  $('#nav').innerHTML = TABS.map(x => `<button data-tab="${x[0]}" class="${x[0] === t ? 'on' : ''}" ${x[0] === t ? 'aria-current="page"' : ''}>${ic(x[1])}${x[2]}</button>`).join('');
  P[t](); newsDot();
}
function push(html, close) { const d = document.createElement('div'); d.innerHTML = html; stack.push({ d, close }); $('#over').replaceChildren(d); $('#over').hidden = false; $('#over').scrollTop = 0; return d; }
function pop() { const s = stack.pop(); if (!s) return; if (s.close) s.close(); const n = stack[stack.length - 1]; if (n) { $('#over').replaceChildren(n.d); if (n.show) n.show(); } else { $('#over').hidden = true; $('#over').replaceChildren(); go(tab); } }
let sheetClose = null;
function sheet(html, onClose) { const d = document.createElement('div'); d.innerHTML = html; $('#sheet').replaceChildren(d); $('#sheet').hidden = false; sheetClose = onClose || null; return d; }
function shut() { $('#sheet').hidden = true; $('#sheet').replaceChildren(); const f = sheetClose; sheetClose = null; if (f) f(); }
const ask = (title, text, yes, cls = 'main') => new Promise(r => { const d = sheet(`<div class="h2">${title}</div><p class="g" style="font-size:15px">${text}</p><button class="btn ${cls === 'red' ? 'main' : cls}" data-y style="${cls === 'red' ? 'background:#b8262d' : ''}">${yes}</button><button class="btn" data-n>취소</button>`, () => r(false)); $('[data-y]', d).onclick = () => { sheetClose = null; shut(); r(true); }; $('[data-n]', d).onclick = shut; });

/* 내가 타는 종목. 바람·물때의 스팟 목록도 지금 고른 종목으로 추린다 */
const mine = () => { const L = (ls.get('wl_sports') || []).filter(k => C.sports.some(s => s.key === k)); return L.length ? L : [C.lastSport]; };
const grp = k => /^(SUP|SUPFoil|Kayak|Surfski|Rowing)$/.test(k) ? 'sup' : /^(Surf|ProneFoil|Wakesurf)$/.test(k) ? 'surf' : 'windsurf';
/* 지금 타는 곳: 고른 곳 → 소속 클럽 → 즐겨찾기 순서. 스팟 목록과 지도가 여기를 중심으로 나온다 */
const place = n => C.places.find(p => p.name === n);
/* 하위 클럽(뚝섬 13호 등): 서버가 알려 준다. 소속과 클럽 랭킹에만 쓰고 지도·찾기에는 넣지 않는다 */
const ro = w => { if (/[0-9A-Za-z)]$/.test(w)) return w + (/[036]$/.test(w) ? '으로' : '로'); const c = w.charCodeAt(w.length - 1) - 44032, b = c >= 0 && c < 11172 ? c % 28 : 0; return w + (b && b !== 8 ? '으로' : '로'); };   // 울산으로 · 거제로
const subsOf = n => ls.get('wl_subs', []).filter(x => x.parent === n), subOf = n => ls.get('wl_subs', []).find(x => x.name === n);
const clubBits = n => { const m = subOf(n) && /^(.*) \(([^()]+)\)$/.exec(n); return m ? [m[1], m[2]] : [n, '']; }, homeClub = () => { const x = subOf(C.me.club); return x ? x.parent : C.me.club; };
const base = () => place(ls.get('wl_base')) || place(homeClub()) || place(favs()[0]) || C.places[0];
const far = p => haversineM(base().lat, base().lon, p.lat, p.lon);
const fits = p => p.own || p.name === base().name || p.country !== '한국' || p.sports.split(' ').includes(grp(C.lastSport));
const spots = () => C.places.filter(p => p.country === base().country && !p.pin && fits(p)).sort((a, b) => far(a) - far(b));
/* 최근에 본 곳: 찾아서 고른 스팟이 다른 곳을 눌러도 줄에 그대로 남는다 */
const seen = n => { const L = ls.get('wl_recent', []); if (!L.includes(n)) ls.set('wl_recent', [...L, n].slice(-6)); };
function see(n) { const p = place(n); if (!p) return; if (!p.pin) seen(n); spotNow = n; dayNow = 0; }
/* 지도에 찍을 자리. 예보는 앞바다(lat·lon), 표시는 실제 클럽·스팟 자리(mlat·mlon) */
const spotAt = p => [p.mlat ?? p.lat, p.mlon ?? p.lon];
/* 지도에서 찍은 자리와 내가 저장한 곳. 이 폰에만 있고 서버로 보내지 않는다 */
const nearC = (la, lo) => { let b = null, d = 6e5; for (const p of C.places) if (!p.own && !p.pin) { const x = Math.min(haversineM(la, lo, p.lat, p.lon), haversineM(la, lo, ...spotAt(p))); if (x < d) { d = x; b = p; } } return b ? { c: b.country, n: b.name, km: d / 1000 } : { c: '내 장소', n: '', km: 0 }; };
const mk = o => ({ sports: 'windsurf sup surf', club: false, ...o, country: nearC(o.lat, o.lon).c, region: o.region || (nearC(o.lat, o.lon).n ? short(nearC(o.lat, o.lon).n) + ' 근처' : '내가 추가한 곳') });
function merge(extra) { // 앱에 든 목록 + 운영자가 받아들인 곳 + 내 장소
  C.places = C.builtin.slice(); for (const x of extra || ls.get('wl_extra', [])) if (!place(x.name)) { C.places.push(mk({ name: x.name, club: !!x.is_club, lat: +x.lat, lon: +x.lon, sports: (x.sports || []).join(' ') })); if (x.is_club && !C.clubs.includes(x.name)) C.clubs.push(x.name); }
  for (const x of ls.get('wl_places', [])) if (!place(x.name)) C.places.push(mk({ ...x, own: 1 }));
}
const PIN = '지도에서 찍은 곳';
function pinAt(la, lo) { C.places = C.places.filter(p => !p.pin); delete wx[PIN]; C.places.push({ ...mk({ name: PIN, lat: +la.toFixed(4), lon: +lo.toFixed(4) }), pin: 1 }); spotNow = PIN; dayNow = 0; }
function saveOwn(la, lo, done) {
  const d = sheet(`<div class="h2">내 장소로 저장</div><p class="g" style="font-size:15px">이 폰에만 저장돼요. 다른 사람에게는 안 보여요</p><input class="t" maxlength="20" placeholder="이름 (예: 우리 바다)" aria-label="이름"><button class="btn main" data-y>저장</button><button class="btn" data-n>취소</button>`); $('[data-n]', d).onclick = shut;
  $('[data-y]', d).onclick = () => { const n = $('input', d).value.trim(); if (!n) return toast('이름을 넣어 주세요'); if (place(n) || n === PIN) return toast('이미 있는 이름이에요'); const L = ls.get('wl_places', []); if (L.length >= 50) return toast('50곳까지 저장할 수 있어요'); ls.set('wl_places', [...L, { name: n, lat: la, lon: lo }]); C.places = C.places.filter(p => !p.pin); merge(); see(n); shut(); toast('저장했어요'); if (done) done(n); else go('wind'); };
}
async function dropOwn(n) { if (!await ask('이 장소를 지울까요?', esc(n) + ' — 저장해 둔 이름과 자리가 지워져요', '지우기', 'red')) return; ls.set('wl_places', ls.get('wl_places', []).filter(x => x.name !== n)); ls.set('wl_recent', ls.get('wl_recent', []).filter(x => x !== n)); ls.set('wl_fav', favs().filter(x => x !== n)); if (ls.get('wl_base') === n) ls.set('wl_base', null); dropAlert(n); spotNow = null; merge(); go('wind'); }
/* 지도에 클럽 · 스팟 · 내 장소 그리기. 이름은 겹치지 않을 때만 쓴다 */
function drawPlaces(g, m, o = {}) {
  const show = ls.get('wl_show', { club: 1, spot: 1 }), by = o.by || new Map(), hits = [], box = []; g.textAlign = 'center'; const F = (w, z) => `${w} ${z}px "Noto Sans KR","Noto Sans CJK KR",sans-serif`;
  const near = C.places.map(p => ({ p, n: (by.get(p.name) || []).length, a: m.xy(...spotAt(p)) })).filter(h => h.a[0] > -30 && h.a[1] > -30 && h.a[0] < m.w + 30 && h.a[1] < m.h + 30 && (h.n || h.p.own || h.p.pin || h.p.name === base().name || ((h.p.club ? show.club : show.spot) && (!o.g || h.p.country !== '한국' || h.p.sports.split(' ').includes(o.g)))));
  near.sort((a, b) => b.n - a.n || (b.p.pin | 0) - (a.p.pin | 0) || (b.p.own | 0) - (a.p.own | 0) || b.p.club - a.p.club); const hit = (x, y, w, h) => box.some(b => x < b[0] + b[2] && x + w > b[0] && y < b[1] + b[3] && y + h > b[1]);
  for (const h of near.slice().reverse()) { const [x, y] = h.a, p = h.p; g.lineWidth = 2; g.strokeStyle = '#fff'; g.beginPath();
    if (p.club) { g.arc(x, y, 12, 0, 7); g.fillStyle = '#12354b'; g.fill(); g.stroke(); g.fillStyle = '#ffcf33'; g.beginPath(); g.moveTo(x - 4, y + 6); g.lineTo(x - 4, y - 7); g.lineTo(x + 6, y - 3.500); g.lineTo(x - 2.500, y); g.lineTo(x - 2.500, y + 6); g.fill(); }
    else if (p.own || p.pin) { g.arc(x, y, 10, 0, 7); g.fillStyle = p.pin ? '#dd362c' : '#cc4a08'; g.fill(); g.stroke(); g.beginPath(); g.arc(x, y, 3.500, 0, 7); g.fillStyle = '#fff'; g.fill(); }
    else { g.arc(x, y, 7, 0, 7); g.fillStyle = '#0d979c'; g.fill(); g.stroke(); }
    hits.push({ x, y, p, on: h.n }); box.push([x - 11, y - 11, 22, 22]); }
  for (const h of near) { const [x, y] = h.a, p = h.p;
    if (h.n) { const t = h.n + '명'; g.font = F(900, 15); const w = g.measureText(t).width + 38; g.beginPath(); pill(g, x - w / 2, y - 49, w, 32); g.fillStyle = '#04242b'; g.fill(); g.strokeStyle = '#2ee6c5'; g.lineWidth = 2; g.stroke(); g.beginPath(); g.arc(x - w / 2 + 16, y - 33, 4.500, 0, 7); g.fillStyle = '#2ee6c5'; g.fill(); g.fillStyle = '#fff'; g.fillText(t, x + 7, y - 27.500); box.push([x - w / 2, y - 49, w, 32]); }
    const t = p.pin ? '여기' : short(p.name); g.font = F(800, p.club || h.n || p.own ? 13 : 12); const w = g.measureText(t).width + 4, ty = y + (p.club ? 26 : 22); if (!h.n && !p.pin && hit(x - w / 2, ty - 12, w, 15)) continue; box.push([x - w / 2, ty - 12, w, 15]); g.lineJoin = 'round'; g.lineWidth = 4; g.strokeStyle = '#fff'; g.strokeText(t, x, ty); g.fillStyle = p.club ? '#12354b' : p.own || p.pin ? '#a83c05' : '#075e61'; g.fillText(t, x, ty); }
  return hits;
}
const hitAt = (H, x, y) => H.map(h => ({ h, d: Math.hypot(h.x - x, h.y - y) })).filter(q => q.d < 26).sort((a, b) => a.d - b.d).map(q => q.h)[0];
const layers = () => { const s = ls.get('wl_show', { club: 1, spot: 1 }); return `<div class="lay"><button data-lay="club" class="${s.club ? 'on' : ''}" aria-pressed="${!!s.club}"><i style="background:#12354b"></i>클럽</button><button data-lay="spot" class="${s.spot ? 'on' : ''}" aria-pressed="${!!s.spot}"><i style="background:#0d979c"></i>스팟</button></div>`; };
function layTap(root, map) { $$('[data-lay]', root).forEach(b => b.onclick = () => { const s = ls.get('wl_show', { club: 1, spot: 1 }), k = b.dataset.lay; s[k] = s[k] ? 0 : 1; ls.set('wl_show', s); b.classList.toggle('on', !!s[k]); b.setAttribute('aria-pressed', !!s[k]); map.paint(); }); }
/* 지도에서 누른 곳에 대해 할 수 있는 것 */
/* 운영자가 쓴 클럽·스팟 안내 (places.js) */
const WDIR = { 북: 0, 북북동: 22.5, 북동: 45, 동북동: 67.5, 동: 90, 동남동: 112.5, 남동: 135, 남남동: 157.5, 남: 180, 남남서: 202.5, 남서: 225, 서남서: 247.5, 서: 270, 서북서: 292.5, 북서: 315, 북북서: 337.5 };
const infoOf = p => p.own || p.pin ? null : PLACE_INFO[p.name], windChips = t => esc(t).replace(/ \(오프쇼어\)$/, '').replace(/([동서남북]{1,3})풍/g, (m, k) => WDIR[k] == null ? m : `<span class="wd">${m}${arrow(WDIR[k], 13, '#075e61')}</span>`);
const infoLbl = p => ({ surf: ['좋은 파도 시기', '오프쇼어 바람'], sup: ['좋은 시기', '좋은 날씨'] }[p.sports.split(' ')[0]] || ['잘 부는 시기', '좋은 바람']);
function infoRows(p, skipWind) { const f = infoOf(p); if (!f) return ''; const [a, b] = infoLbl(p), r = (k, v) => v ? `<div class="ir"><span>${k}</span><div>${v}</div></div>` : ''; return (skipWind ? '' : r(b, f.wind && windChips(f.wind))) + r(a, f.season && esc(f.season)) + r('주소', f.addr && esc(f.addr)) + (f.desc ? `<p class="id">${esc(f.desc)}</p>` : ''); }
function placeSheet(p, n) {
  const f = favs().includes(p.name), cl = p.club && !p.own, d = sheet(`<div class="row">${cl ? `<span id="ce">${FLAGE(52)}</span>` : ''}<div class="f"><div class="h2" style="font-size:20px">${esc(p.name)}</div><div class="g" style="font-size:14px">${p.club ? '클럽' : p.own ? '내 장소' : '스팟'} · ${esc(p.region)}${n ? ` · <b style="color:var(--teal2)">지금 ${n}명</b>` : ''}${p.mlat != null && haversineM(p.lat, p.lon, p.mlat, p.mlon) > 200 ? '<br>바람·물때는 앞바다 기준이에요' : ''}</div></div></div>${cl ? '<div id="cc" class="ccb"></div>' : ''}${infoOf(p) ? `<div class="card p info">${infoRows(p)}</div>` : ''}<button class="btn main" data-w>바람·물때 보기</button><div class="row"><button class="btn" data-b>지금 타는 곳으로</button><button class="btn" data-f>${f ? '★ 즐겨찾기 빼기' : '☆ 즐겨찾기'}</button></div>${p.own ? '<button class="btn red" data-x>내 장소에서 지우기</button>' : '<button class="btn" data-e>정보 수정 요청</button>'}`); if (!p.own) $('[data-e]', d).onclick = () => report(...spotAt(p), { edit: true, name: p.name, club: !!p.club, sp: (p.sports || 'windsurf').split(' ').filter(Boolean) });
  if (cl) clubInto(d, p.name);
  $('[data-w]', d).onclick = () => { see(p.name); shut(); while (stack.length) pop(); go('wind'); }; $('[data-b]', d).onclick = () => { ls.set('wl_base', p.name); spotNow = null; shut(); while (stack.length) pop(); go(tab); toast(short(p.name) + '에서 타는 걸로 맞췄어요'); };
  $('[data-f]', d).onclick = () => { ls.set('wl_fav', f ? favs().filter(x => x !== p.name) : [...favs(), p.name]); shut(); toast(f ? '즐겨찾기에서 뺐어요' : '즐겨찾기에 넣었어요'); }; if (p.own) $('[data-x]', d).onclick = () => dropOwn(p.name);
}
function pointSheet(la, lo) {
  const q = nearC(la, lo), d = sheet(`<div><div class="h2" style="font-size:20px">이 자리</div><div class="g" style="font-size:14px">${la.toFixed(3)}, ${lo.toFixed(3)}${q.n ? ` · ${esc(short(q.n))}에서 ${q.km < 10 ? q.km.toFixed(1) : Math.round(q.km)} km` : ''}</div></div><button class="btn main" data-w>여기 바람·물때 보기</button><button class="btn" data-s>내 장소로 저장</button><button class="btn" data-r>모두가 보는 클럽·스팟으로 등록 요청</button>`);
  $('[data-w]', d).onclick = () => { pinAt(la, lo); shut(); while (stack.length) pop(); go('wind'); }; $('[data-s]', d).onclick = () => saveOwn(+la.toFixed(4), +lo.toFixed(4), () => { while (stack.length) pop(); go('wind'); }); $('[data-r]', d).onclick = () => report(la, lo);
}
/* 지도에서 자리 고르기 (화면 전체) */
function mapPick(title, use) {
  let at = null, H = [], map, kind = 'road'; const b = base(), d = push(`<div style="height:100vh;display:flex;flex-direction:column"><div class="top" style="justify-content:flex-start"><button class="round" data-back aria-label="뒤로">${ic('back')}</button><div class="f"><h1 style="font-size:19px">${title}</h1><span class="g">지도를 톡 눌러 자리를 찍어 주세요</span></div></div><div class="map f" id="pm">${layers()}<div class="two" style="left:auto;right:12px;top:12px;margin:0"><button data-k="road" class="on">지도</button><button data-k="sat">위성</button></div></div><div style="padding:12px 14px 16px"><button class="btn main" data-ok disabled>자리를 먼저 찍어 주세요</button></div></div>`, () => map.free());
  map = new TileMap($('#pm', d), { label: '자리를 고르는 지도', tap(x, y) { const o = map.org(); at = map.back(o[0] + x, o[1] + y, map.z); $('[data-ok]', d).disabled = false; $('[data-ok]', d).textContent = '이 자리로 할게요'; map.paint(); }, draw(g, m) { H = drawPlaces(g, m); if (at) { const [x, y] = m.xy(at[0], at[1]); g.beginPath(); g.moveTo(x, y); g.bezierCurveTo(x - 5, y - 12, x - 15, y - 17, x - 15, y - 28); g.arc(x, y - 28, 15, Math.PI, 0); g.bezierCurveTo(x + 15, y - 17, x + 5, y - 12, x, y); g.fillStyle = '#dd362c'; g.fill(); g.lineWidth = 2.500; g.strokeStyle = '#fff'; g.stroke(); g.beginPath(); g.arc(x, y - 28, 5.500, 0, 7); g.fillStyle = '#fff'; g.fill(); } } }); map.fit([b.lat - .3, b.lon - .36, b.lat + .3, b.lon + .36]); layTap(d, map);
  $$('[data-k]', d).forEach(x => x.onclick = () => { kind = x.dataset.k; map.set(kind); $$('[data-k]', d).forEach(y => y.classList.toggle('on', y === x)); }); $('[data-ok]', d).onclick = () => use(at[0], at[1]);
}
/* 클럽·스팟 등록 요청: 운영자가 확인하면 모두의 지도에 나온다 */
function report(la, lo, keep = {}) {
  const v = { club: false, name: '', sp: [grp(C.lastSport)], note: '', ...keep }, d = sheet(`<div class="h2" style="font-size:20px">${v.sub ? '하위 클럽 추가 요청' : v.edit ? '정보 수정 요청' : '클럽·스팟 등록 요청'}</div><p class="g" style="font-size:15px">${v.sub ? '우리 클럽 번호와 이름을 적어 주세요. 확인한 뒤에 목록에 넣을게요' : v.edit ? '위치나 종목이 다르면 고치고, 무엇이 다른지 적어 주세요. 확인한 뒤에 고칠게요' : '확인한 뒤에 모두의 지도에 나와요. 공개된 클럽과 바다만 보내 주세요. 집이나 개인 장소는 안 돼요'}</p><div class="seg" ${v.edit ? 'hidden' : ''}><button data-c="0">스팟</button><button data-c="1">클럽</button></div><input class="t" id="r1" maxlength="30" placeholder="이름 (예: 여수 모사금 해변)" value="${esc(v.name)}" aria-label="이름" ${v.edit ? 'readonly' : ''}><button class="btn" data-m>${la == null ? '📍 지도에서 자리 찍기' : `📍 ${la.toFixed(3)}, ${lo.toFixed(3)} · 다시 찍기`}</button><div class="chips" style="padding:0">${[['windsurf', '윈드서핑·포일'], ['sup', 'SUP'], ['surf', '서핑']].map(x => `<button class="chip ${v.sp.includes(x[0]) ? 'on' : ''}" data-g1="${x[0]}">${x[1]}</button>`).join('')}</div><input class="t" id="r2" maxlength="200" placeholder="${v.edit ? '무엇을 고칠까요?' : '한마디 (주차, 바람 방향 · 안 적어도 돼요)'}" value="${esc(v.note)}" aria-label="한마디"><p id="r3" role="alert" style="color:#c42b22;font-weight:700;font-size:15px" hidden></p><button class="btn teal" data-y>보내기</button><button class="btn" data-n>취소</button>`);
  const grab = () => { v.name = $('#r1', d).value; v.note = $('#r2', d).value; }, seg = () => $$('[data-c]', d).forEach(b => b.classList.toggle('on', (b.dataset.c === '1') === v.club)); seg(); $$('[data-c]', d).forEach(b => b.onclick = () => { v.club = b.dataset.c === '1'; seg(); }); $('[data-n]', d).onclick = shut;
  $$('[data-g1]', d).forEach(b => b.onclick = () => { const k = b.dataset.g1; v.sp = v.sp.includes(k) ? v.sp.filter(x => x !== k) : [...v.sp, k]; b.classList.toggle('on', v.sp.includes(k)); });
  $('[data-m]', d).onclick = () => { grab(); shut(); mapPick('등록할 자리', (a, o) => { pop(); report(a, o, v); }); };
  $('[data-y]', d).onclick = async e => {
    grab(); if (v.name.trim().length < 2) return toast('이름을 넣어 주세요'); if (la == null) return toast('지도에서 자리를 찍어 주세요'); if (!v.sp.length) return toast('종목을 하나 이상 골라 주세요'); if (v.sub && /:$/.test(v.note.trim())) return toast('클럽 번호와 이름을 적어 주세요'); if (v.edit && !v.note.trim()) return toast('무엇을 고칠지 적어 주세요');
    const b = e.currentTarget, er = $('#r3', d), what = v.edit ? '수정' : '등록'; b.disabled = true; b.textContent = '전송 중…'; er.hidden = true;
    const q = await call('suggest', { name: v.name.trim(), club: v.club, lat: la, lon: lo, sports: v.sp, note: v.note.trim(), edit: !!v.edit });
    if (q && q.share) { shut(); toast('아직 서버 준비 중이라 메시지로 보내요'); call('shareText', { text: `[윈드로그 ${v.club ? '클럽' : '스팟'} ${what} 요청]\n이름: ${v.name.trim()}\n자리: ${la.toFixed(3)}, ${lo.toFixed(3)}\n종목: ${v.sp.join(', ')}\n${v.note.trim()}` }); return; }
    if (!q || q.error) { b.disabled = false; b.textContent = '다시 보내기'; er.textContent = q && q.error || '보내지 못했어요. 다시 눌러 주세요'; er.hidden = false; return; }
    shut(); toast(v.edit ? '보냈어요! 확인하고 고칠게요' : '보냈어요! 확인하면 지도에 나와요');
  };
}
/* 사용설명서 (guide.js). 인터넷이 없어도 보인다 */
function gBlock([k, a, b]) {
  const img = (x, c, w) => `<figure><div class="${w ? 'gw' : 'gp1'}"><img src="g_${x}.webp" alt="${c || ''}"></div>${c ? `<figcaption>${c}</figcaption>` : ''}</figure>`;
  if (k === 'h') return `<h2>${a}</h2>`; if (k === 'note' || k === 'warn') return `<div class="gn ${k}">${a}</div>`;
  if (k === 'steps') return `<ol>${a.map((x, i) => `<li><i>${i + 1}</i><div>${x}</div></li>`).join('')}</ol>`; if (k === 'dots') return `<ul>${a.map(x => `<li>${x}</li>`).join('')}</ul>`;
  if (k === 'table') return a.map(x => `<div class="gt"><b>${x[0]}</b><div>${x[1]}</div></div>`).join('');
  if (k === 'imgs') return `<div class="gr">${a.map(x => img(x[0], x[1])).join('')}</div>`; if (k === 'watch') return `<div class="gws">${a.map((x, i) => img(x[0], `${i + 1} ${x[1]}`, 1)).join('')}</div>`;
  return `<div class="gs">${img(a)}<div>${gBlock(b)}</div></div>`;
}
function guide() {
  const d = push(`<div class="top" style="justify-content:flex-start"><button class="round" data-back aria-label="뒤로">${ic('back')}</button><h1 class="f">사용설명서</h1></div><div style="padding:4px 14px 30px"><div class="card">${GUIDE.map((g, i) => `<button class="li" data-gi="${i}"><b style="width:26px;color:var(--teal2);font-size:18px;font-weight:900">${i + 1}</b><span class="f"><b>${g.t}</b><br><span class="g">${g.l}</span></span><span class="val">›</span></button>`).join('')}</div><button class="btn" data-ask style="margin-top:12px">찾는 내용이 없으면 · 문의하기</button><p class="g" style="text-align:center;padding:14px 0 0">화면 속 기록과 이름은 모두 예시예요</p></div>`);
  $$('[data-gi]', d).forEach(b => b.onclick = () => chapter(+b.dataset.gi)); $('[data-ask]', d).onclick = askUs;
}
function chapter(i) {
  const g = GUIDE[i], n = GUIDE[i + 1], d = push(`<div class="top" style="justify-content:flex-start"><button class="round" data-back aria-label="목차로">${ic('back')}</button><div class="f"><h1 style="font-size:21px">${i + 1}. ${g.t}</h1><span class="g" style="font-size:14px">${g.l}</span></div></div><div class="gd">${g.b.map(gBlock).join('')}<button class="btn main" data-gn>${n ? `다음 · ${n.t} ›` : '목차로'}</button></div>`);
  $('[data-gn]', d).onclick = () => { pop(); if (n) chapter(i + 1); };
}
/* 건의 · 문의: 운영자 메일로 간다. 답장 받을 곳은 적은 사람 것만 보낸다 */
const ASK = { 건의: '이런 기능이 있으면 좋겠어요', 고장: '어느 화면에서 무엇을 눌렀을 때 그랬나요?', 문의: '궁금한 것을 적어 주세요' };
function askUs() {
  let k = '건의'; const d = sheet(`<div class="h2" style="font-size:20px">건의 · 문의하기</div><p class="g" style="font-size:15px">윈드로그를 만드는 사람에게 바로 가요</p><div class="seg">${Object.keys(ASK).map(x => `<button data-a="${x}">${x}</button>`).join('')}</div><textarea class="t" id="a1" maxlength="1000" rows="5" aria-label="내용"></textarea><input class="t" id="a2" maxlength="100" placeholder="답장 받을 메일 (안 적어도 돼요)" aria-label="답장 받을 메일" inputmode="email" autocapitalize="off"><p class="g" style="font-size:13px">폰 종류와 앱 버전이 함께 가요. 위치와 기록은 안 가요</p><p id="a3" role="alert" style="color:#c42b22;font-weight:700;font-size:15px" hidden></p><button class="btn teal" data-y>보내기</button><button class="btn" data-n>취소</button>`), t = $('#a1', d);
  const seg = () => { $$('[data-a]', d).forEach(b => b.classList.toggle('on', b.dataset.a === k)); t.placeholder = ASK[k]; }; seg(); t.value = ls.get('wl_ask') || ''; t.oninput = () => ls.set('wl_ask', t.value); $$('[data-a]', d).forEach(b => b.onclick = () => { k = b.dataset.a; seg(); }); $('[data-n]', d).onclick = shut;
  $('[data-y]', d).onclick = async e => {
    const note = t.value.trim(); if (note.length < 5) return toast('조금만 더 자세히 적어 주세요');
    const b = e.currentTarget, er = $('#a3', d); b.disabled = true; b.textContent = '전송 중…'; er.hidden = true;
    const q = await call('ask', { kind: k, note, contact: $('#a2', d).value.trim() });
    if (!q || q.error) { b.disabled = false; b.textContent = '다시 보내기'; er.textContent = q && q.error || '보내지 못했어요. 다시 눌러 주세요'; er.hidden = false; return; }
    ls.set('wl_ask', null); shut(); toast('보냈어요! 고마워요');
  };
}
const short = n => n.replace(/ \(.*\)$/, '');
function pickBase(first) {
  const MY = '내 장소', L = [...(C.places.some(p => p.own) ? [MY] : []), ...new Set(C.places.filter(p => !p.own && !p.pin).map(p => p.country))].filter((x, i, a) => a.indexOf(x) === i); let c = base().own ? MY : base().country; const d = sheet(`<div class="h2" style="font-size:21px">지금 어디서 타세요?</div><p class="g" style="font-size:15px">고른 곳의 바람과 지도가 먼저 나와요. 여행 가면 여기만 바꾸면 돼요</p><button class="btn" data-add style="justify-content:flex-start;color:var(--teal2)">＋ 지도에서 찍어 추가하기</button><div class="chips" id="bc" style="padding:0"></div><div class="card" id="bl"></div>${first ? '<button class="btn stick" data-n>나중에 고르기</button>' : ''}`);
  const f = () => { $('#bc', d).innerHTML = L.map(x => `<button class="chip ${x === c ? 'on' : ''}" data-co="${esc(x)}">${esc(x)}</button>`).join(''); $('#bl', d).innerHTML = C.places.filter(p => c === MY ? p.own : p.country === c && !p.own && !p.pin).map(p => `<button class="li" data-b="${esc(p.name)}">${mark(p)}<span class="f"><b>${esc(p.name)}</b><br><span class="g">${esc(p.region)}</span></span>${p.name === (ls.get('wl_base') || homeClub()) ? '<span class="val">지금</span>' : ''}</button>`).join(''); $$('[data-co]', d).forEach(b => b.onclick = () => { c = b.dataset.co; const x = $('#bc', d).scrollLeft; f(); $('#bc', d).scrollLeft = x; }); $$('[data-b]', d).forEach(b => b.onclick = () => { ls.set('wl_base', b.dataset.b); spotNow = null; dayNow = 0; shut(); go(tab); toast(short(b.dataset.b) + '에서 타는 걸로 맞췄어요'); }); }; f(); $('[data-add]', d).onclick = () => { shut(); mapPick('지역 추가', (a, o) => { pop(); pointSheet(a, o); }); }; if (first) $('[data-n]', d).onclick = shut;
}
const baseBtn = () => `<button class="basep" data-base aria-label="지금 타는 곳 바꾸기"><svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="currentColor" stroke-width="2.400" aria-hidden="true"><path d="M12 21c-4-5-7-8-7-12a7 7 0 0 1 14 0c0 4-3 7-7 12z"/><circle cx="12" cy="9" r="2.500"/></svg><span class="ell">${esc(short(base().name))}</span> ▾</button>`;
function setSport(k) { if (grp(k) !== grp(C.lastSport)) { spotNow = null; dayNow = 0; } C.lastSport = k; ls.set('wl_sport', k); }
const sportRow = () => `<div class="chips" style="margin:0 -14px;gap:8px">${mine().map(k => `<button class="sp ${k === C.lastSport ? 'on' : ''}" data-sp="${k}" aria-pressed="${k === C.lastSport}"><img src="/res/drawable/${sport(k).icon}.png" alt="">${esc(sport(k).name)}</button>`).join('')}<button class="sp" data-mysp aria-label="내 종목 고르기"><span class="plus">＋</span>종목</button></div>`;
function mySports(first) {
  const sel = new Set(ls.get('wl_sports') || []); let done = false; const d = sheet(`<div class="h2" style="font-size:21px">${first ? '어떤 종목을 타세요?' : '내 종목'}</div><p class="g" style="font-size:15px">여러 개 골라도 돼요. 고른 종목에 맞는 스팟만 보여 드려요</p><div class="sports">${C.sports.map(s => `<button data-s="${s.key}" class="${sel.has(s.key) ? 'on' : ''}" aria-pressed="${sel.has(s.key)}"><img src="/res/drawable/${s.icon}.png" alt="">${esc(s.name)}</button>`).join('')}</div><button class="btn main stick" data-ok></button>`);
  const f = () => { $('[data-ok]', d).disabled = !sel.size; $('[data-ok]', d).textContent = sel.size ? `${sel.size}개 골랐어요` : '하나 이상 골라 주세요'; }; f();
  $$('[data-s]', d).forEach(b => b.onclick = () => { const k = b.dataset.s, on = !sel.has(k); on ? sel.add(k) : sel.delete(k); b.classList.toggle('on', on); b.setAttribute('aria-pressed', on); f(); });
  $('[data-ok]', d).onclick = () => { if (done) return; done = true; ls.set('wl_sports', [...sel]); if (!sel.has(C.lastSport)) setSport([...sel][0]); shut(); go(tab); if (first) needHello() ? hello(null, 1) : !ls.get('wl_base') && pickBase(true); };
}

/* ───────── 1 기록 ───────── */
const MEMO = '<svg class="mmi" viewBox="0 0 24 24" aria-hidden="true"><path d="M4 20l1-4L16.500 4.500a2.100 2.100 0 0 1 3 3L8 19zM14 7l3 3"/></svg>', MEMOS = ['바람 좋았음', '바람 약했음', '돌풍 많음', '파도 높음', '장비 딱 맞음', '장비 컸음', '장비 작았음', '몸이 무거움'];
/* 기록 메모. 폰에만 저장하고 서버·랭킹·자랑 카드에는 넣지 않는다 */
const memoCard = r => r.memo ? `<section class="card p" id="mm"><div class="sb" style="margin-bottom:6px"><h2 class="h2" style="display:flex;align-items:center;gap:7px">${MEMO}메모</h2><button class="mini" data-mm>고치기</button></div><p class="mmt">${esc(r.memo)}</p></section>` : `<button class="card p row mme" id="mm" data-mm>${MEMO}<span class="f"><b style="font-size:16px">오늘 어땠나요?</b><br><span class="g">메모를 남겨 보세요</span></span></button>`;
function memoSheet(r, done) {
  const d = sheet(`<div class="sb"><div class="h2" style="font-size:20px">메모</div><span class="g">나만 볼 수 있어요</span></div><div class="mmc">${MEMOS.map(t => `<button class="chip" data-c="${t}">${t}</button>`).join('')}</div><textarea class="t" rows="5" maxlength="300" aria-label="메모" placeholder="예: 백윙 각도를 1도 올리니 이륙이 빨라졌다"></textarea><div class="g" style="text-align:right;margin-top:-6px" id="mn"></div><button class="btn main" data-ok>저장</button><button class="btn" data-n>취소</button>`), t = $('textarea', d);
  const has = c => t.value.split(/[.\n]+/).some(x => x.trim() === c), view = () => { $('#mn', d).textContent = `${t.value.length} / 300`; $$('[data-c]', d).forEach(b => { const on = has(b.dataset.c); b.classList.toggle('on', on); b.setAttribute('aria-pressed', on); }); };
  t.value = r.memo; t.oninput = view; view();
  $$('[data-c]', d).forEach(b => b.onclick = () => { const c = b.dataset.c, v = t.value.trim(); if (has(c)) t.value = t.value.split('\n').map(l => l.split('.').filter(x => x.trim() !== c).join('.').trim()).filter(Boolean).join('\n'); else { const n = (v ? v + (/[.!?~)\]]$/.test(v) ? ' ' : '. ') : '') + c + '.'; if (n.length > 300) return toast('300자까지 쓸 수 있어요'); t.value = n; } view(); });
  $('[data-n]', d).onclick = shut;
  $('[data-ok]', d).onclick = async e => { const b = e.currentTarget, v = t.value.trim(); b.disabled = true; const q = await call('memo', { id: r.id, text: v }); b.disabled = false; if (!q || q.error) return toast((q && q.error) || '저장하지 못했어요'); const was = r.memo; await reload(); shut(); done(v); if (v !== was) toast(v ? '메모를 저장했어요' : '메모를 지웠어요'); };
}
const recCard = r => `<button class="card" data-rec="${esc(r.id)}" style="display:block;width:100%">
<div class="row" style="padding:14px 16px 10px">${icon(r.sportKey)}<div class="f"><div style="font-size:17px;font-weight:800">${esc(r.sportName)} <span class="tag">${r.watch ? '⌚ 워치' : '폰'}</span>${r.water === false ? ' <span class="tag" style="background:#fdeedd;color:#8a4a06">물 밖</span>' : ''}</div><div class="g ell">${day(r.t)}${r.spot ? ' · ' + esc(r.spot) : ''}</div></div></div>
${gearHead(r) ? `<div class="ell" style="margin:0 16px 10px;padding:7px 12px;border-radius:12px;background:var(--bg);font-size:13px;font-weight:700;color:var(--navy)">${esc(gearHead(r))}</div>` : ''}
<div class="t3 g" style="padding:0 16px 14px"><div>거리<br><b style="font-size:20px;color:var(--blue)">${km(r.m)} km</b></div><div>최고 속도<br><b style="font-size:20px;color:var(--org);white-space:nowrap">${spd(r.max)} <small>${U()}</small></b></div><div>시간<br><b style="font-size:20px;color:#15181c">${hms(r.sec)}</b></div></div>${r.memo ? `<div class="mml">${MEMO}<span class="ell">${esc(r.memo.replace(/\s+/g, ' '))}</span></div>` : ''}</button>`;
/* 폰과 워치로 동시에 잰 기록은 합계에서 긴 쪽 하나만 센다 (서버 랭킹과 같은 규칙) */
const once = L => L.filter(s => !L.some(o => { const a = Math.max(o.t, s.t), b = Math.min(o.t + o.sec * 1e3, s.t + s.sec * 1e3); return o !== s && b - a > Math.min(o.sec, s.sec) * 500 && (o.m > s.m || o.m === s.m && o.id > s.id); }));
/* 합계와 최고에 세는 기록: 차 이동이 섞였거나 물 위가 아니면 뺀다 */
const onSea = r => r.water !== false && (!!r.trim || !r.trimSuggested);
const P = {};
P.home = () => {
  const now = new Date(), all_ = R.filter(r => { const d = new Date(r.t); return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear(); }), mon = once(all_.filter(onSea)), off = all_.filter(r => !onSea(r)).length;
  $('#view').innerHTML = `<div class="top" style="justify-content:flex-start"><img src="logo.png" alt="" style="width:32px;height:32px;border-radius:8px"><h1 style="font-size:21px">윈드로그</h1><div class="f" style="text-align:right">${baseBtn()}</div><button class="mini" data-pair style="min-height:40px;border-radius:20px;background:#fff;font-size:13px" id="wt">${ls.get('wl_watch', 0) ? '<span style="color:#1d9a55">●</span> 워치 연결됨' : '워치 연결'}</button></div>
<div class="pad">${sportRow()}<button class="start" data-start><span class="dot0"><i></i></span><span><b style="font-size:23px;font-weight:900">${C.live.on ? '기록 중 · 다시 보기' : sport(C.lastSport).name + ' 시작'}</b><br><span style="font-size:14px">워치가 없어도 폰만으로 기록해요</span></span></button>
<button class="card p row" data-tab="live" style="background:#04242b;color:#fff;width:100%"><span class="pulse off" id="lp"></span><span class="f"><b style="font-size:17px;font-weight:900" id="lt">입수 중 확인하는 중</b><br><span id="ls" class="ell" style="display:block;font-size:13px;color:#b9d6da">&nbsp;</span></span><span style="font-size:14px;font-weight:700;color:#7ff3df">보기</span></button>
<section class="card p"><div class="sb"><h2 style="font-size:16px;font-weight:800">${now.getMonth() + 1}월에 탄 거리</h2><span class="g">${mon.length}번 탔어요</span></div><div class="row" style="align-items:flex-end;justify-content:space-between;margin-top:4px"><div style="font-size:44px;line-height:1.1;font-weight:900;color:var(--navy)">${km(mon.reduce((a, r) => a + r.m, 0))}<span style="font-size:18px"> km</span></div><div class="g" style="text-align:right">최고 <b style="color:var(--org);font-size:16px">${spd(Math.max(0, ...mon.map(r => r.max)))} ${U()}</b><br><span id="rk"></span></div></div>${off ? `<p class="g" style="margin-top:6px">차로 움직였거나 물 위가 아닌 기록 ${off}개는 뺐어요</p>` : ''}</section>
<div class="sb" style="padding:2px 4px 0"><h2 style="font-size:16px;font-weight:800">내 기록</h2>${R.length > 3 ? '<button class="link" data-all>전체 보기</button>' : ''}</div>
${R.length ? R.slice(0, 3).map(recCard).join('') : '<div class="card empty"><b>아직 기록이 없어요</b>기록 시작을 누르고 바다로 나가 보세요!</div><button class="btn" data-guide style="color:var(--teal2)">처음이세요? 사용설명서 보기</button>'}</div>`;
  open_('live_now').then(L => { if (tab !== 'home' || !$('#lt')) return; if (!L) { $('#lt').textContent = '입수 중을 볼 수 없어요'; $('#ls').textContent = '인터넷 연결을 확인해 주세요'; return; } const by = count(L); $('#lt').textContent = L.length ? `지금 ${L.length}명 입수 중` : '지금은 아무도 안 타요'; $('#ls').textContent = L.length ? by.slice(0, 3).map(x => x[0] + ' ' + x[1].length).join(' · ') : '첫 번째로 들어가 볼까요?'; $('#lp').classList.toggle('off', !L.length); });
  if (C.me.rank && C.me.nick) open_('ranking', { p_period: 'month', p_by: 'distance' }).then(L => { const m = L && L.find(x => x.nickname === C.me.nick); if (m && $('#rk')) $('#rk').innerHTML = `랭킹 <b style="color:var(--teal2);font-size:16px">${m.rank}위</b>`; });
};
function allRecords() { push(`<div class="top" style="justify-content:flex-start"><button class="round" data-back aria-label="뒤로">${ic('back')}</button><h1>내 기록 ${R.length}개</h1></div><div class="pad">${R.map(recCard).join('')}</div>`).dataset.all = 1; }

/* ───────── 기록 시작 → 기록 중 ───────── */
async function startFlow() {
  if (C.live && C.live.on) return recScreen();
  let cur = C.lastSport, every = false; const draw = async () => {
    const g = (await call('gearOf', { sport: cur })).fields.filter(f => f.own.length && f.key !== 'angle'), has = (await call('gearOf', { sport: cur })).fields.length;
    const d = sheet(`<div class="h2" style="font-size:20px">오늘 뭐 탈까요?</div><div class="sports">${C.sports.filter(s => every || s.key === cur || mine().includes(s.key)).map(s => `<button data-s="${s.key}" class="${s.key === cur ? 'on' : ''}"><img src="/res/drawable/${s.icon}.png" alt="">${esc(s.name)}</button>`).join('')}${every ? '' : '<button data-every><span class="plus">＋</span>다른 종목</button>'}</div>
${g.map(f => `<div><div class="g" style="font-weight:800;margin-bottom:5px">${esc(f.label)}</div><div class="chips" style="padding:0">${f.own.map(v => `<button class="chip ${v === f.cur ? 'on' : ''}" data-f="${f.key}" data-v="${esc(v)}">${esc(v.split('/')[0])}</button>`).join('')}</div></div>`).join('')}
${has ? `<button class="link" data-gear>${g.length ? '장비 추가 · 고치기' : '＋ 내 장비 등록하기 (안 해도 돼요)'}</button>` : ''}
<button class="btn main stick" data-go style="min-height:60px;font-size:19px">${esc(sport(cur).name)} 기록 시작</button>`);
    $$('[data-s]', d).forEach(b => b.onclick = () => { cur = b.dataset.s; const y = d.scrollTop; draw().then(() => { $('#sheet>div').scrollTop = y; }); });
    $$('[data-f]', d).forEach(b => b.onclick = async () => { await call('gearPick', { sport: cur, field: b.dataset.f, v: b.dataset.v }); const y = d.scrollTop; await draw(); $('#sheet>div').scrollTop = y; });
    if ($('[data-every]', d)) $('[data-every]', d).onclick = () => { every = true; draw(); };
    if ($('[data-gear]', d)) $('[data-gear]', d).onclick = () => gearEdit(cur, draw);
    $('[data-go]', d).onclick = async () => { if (!C.me.asked) { await askPublic(); } begin(cur); };
  }; draw();
}
async function begin(key) {
  shut(); setSport(key); const e = await call('start', { sport: key }); if (e && e.error) return toast(e.error); recScreen();
}
/* v 가 있으면 처음 설정에서 별명을 이미 적은 것이라 다시 묻지 않는다 */
function askPublic(v) {
  return new Promise(res => {
    const d = sheet(`<div class="h2" style="font-size:20px">입수 중 · 랭킹에 나를 보여 줄까요?</div><div class="card p"><b>보이는 것</b><p class="g">별명 · 클럽 · 종목 · 스팟 이름 · 거리 · 시간 · 최고 속도 · 10초 속도</p><b style="display:block;margin-top:8px">절대 안 보내는 것</b><p class="g">내 위치와 이동 경로 · 심박</p></div>${v ? '' : `<input class="t" maxlength="12" placeholder="별명 (안 적어도 돼요)" value="${esc(C.me.nick)}" aria-label="별명">`}<button class="btn teal" data-y>보여 주기</button><button class="btn" data-n>나만 보기</button><p class="g" style="text-align:center">${v ? '나만 보기를 골라도 별명과 클럽은 서버에 저장돼요. 다른 사람에게는 안 보이고, ' : ''}내 정보에서 언제든 바꿀 수 있어요</p>`, () => res());
    $('[data-y]', d).onclick = async () => { const n = v ? '' : $('input', d).value.trim(); $('[data-y]', d).disabled = true; C.me = await call('share', { live: true, rank: true }); if (n) { const r = await call('profile', { nick: n, sail: C.me.sail, club: C.me.club }); if (r.error) { $('[data-y]', d).disabled = false; toast(r.error); if (/별명/.test(r.error)) return; } else C.me = r; } sheetClose = null; shut(); res(); };
    $('[data-n]', d).onclick = async () => { C.me = await call('share', { live: false, rank: false }); sheetClose = null; shut(); res(); };
  });
}
let recD = null;
/* 기록 중 화면: 워치처럼 기본 · 구간 최고 · 전체 세 장. 기본의 네 칸은 꾹 눌러 바꾼다 */
const hmss = t => `${t / 3600 | 0}:${String(t / 60 % 60 | 0).padStart(2, '0')}:${String(t % 60).padStart(2, '0')}`, tm = t => { t = Math.max(0, Math.round(t)); return t < 3600 ? ms(t) : hmss(t); };
const dir8 = d => ['북', '북동', '동', '남동', '남', '남서', '서', '북서'][(Math.round(d) + 22) / 45 % 8 | 0] + ' ' + Math.round(d) % 360 + '°';
const PACE = v => v > 0 && v < 3600 ? ms(v) : '–', LSPD = v => v == null ? '–' : spd(v);
const MET = {
  dist: ['거리 km', L => (L.m / 1000).toFixed(2)], elapsed: ['시간', L => hmss(L.sec)], max: [() => '최고 ' + U(), L => spd(L.max), '#ff9a62'], avg: [() => '평균 ' + U(), L => spd(L.avg)],
  foilPct: ['포일링 %', L => L.foil, , s => s.foil], hdg: ['방향', L => L.lost || !L.fix || L.hdg == null ? '–' : dir8(L.hdg)], pace: ['페이스 /km', L => PACE(L.apace || (L.m > 20 ? L.sec * 1000 / L.m : 0))],
  bpace: ['최고 페이스', L => PACE(L.bpace), , s => s.paddle], mpace: ['이동 페이스', L => PACE(L.mpace), , s => s.paddle], waves: ['파도', L => L.waves, '#7fc4ff', s => s.surf], lwave: ['가장 긴 파도 m', L => Math.round(L.lwave || 0) || '–', , s => s.surf], surf: ['파도 탄 시간', L => ms(L.surf || 0), , s => s.surf],
  b2: ['2초 최고', L => LSPD(L.b2)], b5: ['5초 최고', L => LSPD(L.b5)], b10: ['10초 최고', L => LSPD(L.b10)], b20: ['20초 최고', L => LSPD(L.b20)], b100: ['100 m 최고', L => LSPD(L.b100)], b500: ['500 m 최고', L => LSPD(L.b500)],
  pb: ['지금까지 최고', L => L.pb > 0 ? spd(L.pb) : '–'], clock: ['지금 시각', () => new Date().toTimeString().slice(0, 5)], batt: ['폰 배터리', L => L.batt ? L.batt + '%' : '–']
};
const metFor = s => Object.keys(MET).filter(k => !MET[k][3] || MET[k][3](s)), autoMet = s => s.foil ? 'foilPct' : s.surf ? 'waves' : s.paddle ? 'pace' : 'avg';
const cells = s => { const c = ls.get('wl_cells', []), ok = metFor(s); return ['dist', 'elapsed', 'max', autoMet(s)].map((d, i) => ok.includes(c[i]) ? c[i] : d); };
const mcell = (k, x = '') => `<${x ? 'button' : 'div'} class="cell" ${x} data-mk="${k}"><span></span><b style="${MET[k][2] ? 'color:' + MET[k][2] : ''}"></b></${x ? 'button' : 'div'}>`;
let bzAt = 0, bzSeq = 0;
function recScreen() {
  if (recD) return; while (stack.length) stack.pop(); shut(); const s = sport(C.live.sport), P3 = ['기본', '구간 최고', '전체'];
  recD = push(`<div class="rec"><div class="row" style="width:100%"><button class="mini" data-min style="background:#17323c;color:#fff">‹ 다른 화면</button><span class="f ell" id="r0" style="text-align:right;font-weight:800;color:#7ff3df"></span></div>
<div class="rtab">${P3.map((t, i) => `<button data-pg="${i}">${t}</button>`).join('')}</div>
<div id="gb" class="gb" hidden><div class="f"><small>지금 장비</small><b class="ell" id="gt"></b></div><button data-gc>장비 바꾸기</button></div>
<div class="pgs" id="pgs"><section><div class="mid"><div id="r1" class="spd">0.0</div><div style="font-size:20px;font-weight:800;color:#a9c0c8">${U()}</div></div><div class="cells" id="rc"></div></section>
<section><div class="now"><b data-now></b> ${U()}</div><div class="cells t">${['b2', 'b5', 'b10', 'b20', 'b100', 'b500'].map(k => mcell(k)).join('')}</div></section>
<section><div class="now"><b data-now></b> ${U()}</div><div class="cells t">${metFor(s).filter(k => !/^b\d/.test(k)).map(k => mcell(k)).join('')}</div></section></div>
<div id="r2" role="status"></div>
<div class="row" style="width:100%"><button class="hold" id="hp"><i></i><span>잠깐 멈춤</span></button><button class="hold stop" id="hs"><i></i><span>끝내기</span></button></div><p style="margin-top:9px;font-size:13px;color:#a9c0c8">물에서 잘못 눌리지 않게 1초 꾹 눌러 주세요</p></div>`, () => { recD = null; });
  const g = $('#pgs', recD), tabs = () => { const n = Math.round(g.scrollLeft / Math.max(1, g.clientWidth)); $$('[data-pg]', recD).forEach((b, i) => { b.classList.toggle('on', i === n); b.setAttribute('aria-pressed', i === n); }); };
  g.onscroll = tabs; $$('[data-pg]', recD).forEach(b => b.onclick = () => g.scrollTo({ left: b.dataset.pg * g.clientWidth, behavior: 'smooth' })); tabs();
  hold($('#hp', recD), () => call(C.live.paused ? 'resume' : 'pause')); hold($('#hs', recD), () => call('stop')); $('[data-min]', recD).onclick = pop; drawCells(); paintRec();
  call('gearOf', { sport: s.key }).then(x => { if (!recD || !x.fields.length) return; $('#gb', recD).hidden = false; $('.rec', recD).classList.add('hasg'); $('[data-gc]', recD).onclick = changeGear; paintRec(); });
}
/* 타는 중에 장비 바꾸기: 기록은 그대로 이어지고, 누른 순간부터 새 장비로 적는다 */
let gcAt = 0, gcText = '';
function changeGear() {
  const L = C.live, now = L.gear || {}, had = gearShort(now) !== '';
  gearSheet({ sport: L.sport, gear: now, title: had ? '어떤 장비로 바꿨어요?' : '지금 타는 장비', sub: '기록은 멈추지 않고 그대로 이어져요', must: true, yes: g => { const d = gearDiff(now, g); return d ? ro(d) + (had ? ' 바꾸기' : ' 적기') : '바꾼 장비를 눌러 주세요'; }, done: async g => {
    await call('gearChange', { sport: L.sport, gear: g }); shut(); gcText = had ? ro(gearDiff(now, g)) + ' 바꿨어요' : '장비를 적었어요'; gcAt = Date.now(); if (C.live.on) { C.live.gear = g; paintRec(); }
  } });
}
function drawCells() {
  const s = sport(C.live.sport), c = cells(s); $('#rc', recD).innerHTML = c.map((k, i) => mcell(k, `data-slot="${i}"`)).join('');
  $$('[data-slot]', recD).forEach(b => hold(b, () => { const i = +b.dataset.slot, d = sheet(`<div class="h2">이 자리에 볼 숫자</div><div class="chips" style="padding:0;flex-wrap:wrap">${metFor(s).map(k => `<button class="chip ${k === c[i] ? 'on' : ''}" data-mm="${k}">${typeof MET[k][0] === 'string' ? MET[k][0] : MET[k][0]()}</button>`).join('')}</div><button class="btn" data-n>닫기</button>`); $('[data-n]', d).onclick = shut; $$('[data-mm]', d).forEach(x => x.onclick = () => { const a = ls.get('wl_cells', []); for (let n = 0; n < 4; n++) a[n] = a[n] || ''; a[i] = x.dataset.mm; ls.set('wl_cells', a); shut(); if (recD) { drawCells(); paintRec(); } }); }));
}
function hold(b, f) { let t = 0; const off = () => { clearTimeout(t); t = 0; b.classList.remove('go'); }; b.onpointerdown = () => { off(); b.classList.add('go'); t = setTimeout(() => { off(); f(); }, 900); }; b.onpointerup = b.onpointercancel = b.onpointerleave = off; b.onkeydown = e => { if (e.key === 'Enter') f(); }; }
function paintRec() {
  const L = C.live; if (!recD || !L.on) return; const s = sport(L.sport), now = L.paused ? '멈춤' : spd(L.kts);
  if (L.bz && L.bz !== bzSeq) { bzSeq = L.bz; bzAt = Date.now(); }
  $('#r0').textContent = s.name + (L.spot ? ' · ' + L.spot : ''); $('#r1').textContent = now; $$('[data-now]', recD).forEach(b => b.textContent = now);
  $('#gt').textContent = gearShort(L.gear) || '아직 안 적었어요'; $('[data-gc]', recD).textContent = gearShort(L.gear) ? '장비 바꾸기' : '장비 적기'; const gc = Date.now() - gcAt < 3000;
  const flash = bzAt && Date.now() - bzAt < 3000; $('#r2').className = gc || flash ? 'bz' : ''; $('#r2').textContent = gc ? gcText : L.paused ? '' : !L.fix ? 'GPS 찾는 중 — 하늘이 보이는 곳으로' : L.lost ? 'GPS가 잠깐 끊겼어요' : flash ? `${L.bzPb ? '내 최고 기록!' : '새 최고!'} ${spd(L.bzKts)} ${U()}` : L.wave ? '파도 타는 중!' : L.max > L.pb && L.pb > 0 ? '내 최고 기록이에요!' : '';
  $$('[data-mk]', recD).forEach(e => { const m = MET[e.dataset.mk]; e.firstChild.textContent = typeof m[0] === 'string' ? m[0] : m[0](); e.lastChild.textContent = m[1](L); });
  $('#hp span').textContent = L.paused ? '이어서 타기' : '잠깐 멈춤'; $('#hp').classList.toggle('play', !!L.paused);
}

/* ───────── 7·8 기록 자세히 ───────── */
const LV = [30, 35, 40], COL = ['#1fa55b', '#e8a400', '#ee7416', '#dd362c'];
const TCOL = ['#187a45', '#8a6200', '#c4500c', '#c02a21'];
function levels(max) { const k = kmh(max); return k >= 33 ? LV : k < 6 ? [2, 4, 6] : [.55, .75, .9].map(x => Math.round(k * x)); }
async function detail(id) {
  const r = R.find(x => x.id === id); if (!r) return; const lv = levels(r.max), lvl = v => { const k = kmh(v); return k < lv[0] ? 0 : k < lv[1] ? 1 : k < lv[2] ? 2 : 3; }, u = x => C.unit === 'kmh' ? x : +(x / 1.852).toFixed(lv[2] < 20 ? 1 : 0);
  let kind = ls.get('wl_map', 'sat'), map, playing = 0; const s = sport(r.sportKey), many = logOf(r).length > 1;
  const d = push(`<div class="map" style="height:316px" id="dm"><button class="round" data-back aria-label="뒤로" style="position:absolute;left:14px;top:14px;z-index:1">${ic('back')}</button><div class="two" style="z-index:1"><button data-k="road">지도</button><button data-k="sat">위성</button></div><div style="position:absolute;right:14px;top:14px;display:flex;flex-direction:column;gap:8px;z-index:1"><button class="round" data-card aria-label="자랑 카드">${ic('share')}</button><button class="round" data-full aria-label="지도 크게 보기">${ic('full')}</button></div><div class="legend">${COL.map((c, i) => `<span><i style="background:${c}"></i>${i ? u(lv[i - 1]) + '~' : '~' + u(lv[0])}${i === 3 ? ' ' + U() : ''}</span>`).join('')}</div></div>
<div class="body"><div class="row">${icon(r.sportKey)}<div class="f"><h1 style="font-size:22px;line-height:1.2;font-weight:900;color:var(--navy)">${esc(r.sportName)}${r.watch ? ' <span class="tag" style="vertical-align:4px">⌚ 워치</span>' : ''}</h1><div class="g" style="font-size:14px">${day(r.t)} ${clock(r.t)}${r.spot ? ' · ' + esc(r.spot) : ''}</div></div></div>
<div class="card row" style="padding:4px 4px 4px 14px;border-radius:16px"><span class="f" style="font-size:14px;font-weight:700;color:var(--navy)">${esc(gearHead(r)) || '<span class="g">장비를 적어 두면 비교하기 좋아요</span>'}</span>${many ? '<span style="height:44px"></span>' : `<button class="mini" data-ge>${gearLine(r.gear) ? '고치기' : '넣기'}</button>`}</div>
<div id="dx"><div class="card empty">기록을 읽는 중</div></div></div>`, () => { cancelAnimationFrame(playing); if (map) map.free(); });
  d.dataset.detail = id;
  const tr = await call('track', { id }); if (!d.isConnected) return;
  const all = tr.p.map(p => ({ t: p[0], lat: p[1], lon: p[2], v: p[3], brk: !!p[4], hr: p[5] })); const cut = r.trim ? [r.trim.a, r.trim.b] : [0, all.length - 1], pts = all.slice(cut[0], cut[1] + 1); if (pts.length) pts[0].brk = false;
  if (pts.length < 2) { $('#dx', d).innerHTML = '<div class="card empty"><b>이동 경로가 없어요</b></div>'; return; }
  let at = pts.reduce((a, p, i) => p.v > pts[a].v ? i : a, 0); const T0 = pts[0].t, T = pts[pts.length - 1].t - T0;
  const box = [Math.min(...pts.map(p => p.lat)), Math.min(...pts.map(p => p.lon)), Math.max(...pts.map(p => p.lat)), Math.max(...pts.map(p => p.lon))];
  map = new TileMap($('#dm', d), { kind, label: '속도 색으로 그린 이동 경로', pad: [66, 60, 80, 24], draw(g, m) {
    const q = pts.map(p => m.xy(p.lat, p.lon)); g.lineCap = g.lineJoin = 'round';
    g.strokeStyle = kind === 'sat' ? 'rgba(255,255,255,.65)' : 'rgba(18,53,75,.25)'; g.lineWidth = 6; g.beginPath(); q.forEach((a, i) => i && !pts[i].brk ? g.lineTo(a[0], a[1]) : g.moveTo(a[0], a[1])); g.stroke(); g.lineWidth = 3.500;
    for (let c = 0; c < 4; c++) { g.strokeStyle = COL[c]; g.beginPath(); for (let i = 1; i < q.length; i++) if (!pts[i].brk && lvl(pts[i].v) === c) { g.moveTo(q[i - 1][0], q[i - 1][1]); g.lineTo(q[i][0], q[i][1]); } g.stroke(); }
    const a = q[at]; g.beginPath(); g.arc(a[0], a[1], 8, 0, 7); g.fillStyle = '#12354b'; g.fill(); g.lineWidth = 3; g.strokeStyle = '#fff'; g.stroke();
  } }); map.fit(box); const kinds = () => $$('[data-k]', d).forEach(b => { b.classList.toggle('on', b.dataset.k === kind); b.onclick = () => { kind = b.dataset.k; ls.set('wl_map', kind); map.set(kind); kinds(); }; }); kinds();
  const big = $('[data-full]', d); big.onclick = () => { const e = $('#dm', d), on = e.style.height === '316px'; e.style.height = on ? (innerHeight - 20) + 'px' : '316px'; $('#over').scrollTop = 0; big.classList.toggle('sel', on); setTimeout(() => map.fit(box), 60); };
  if (!many) $('[data-ge]', d).onclick = () => gearOfRecord(r); $('[data-card]', d).onclick = () => card(r, pts, lvl);

  const fo = foilAnalysis(pts), hrs = pts.filter(p => p.hr), hr = hrs.length ? { lo: Math.min(...hrs.map(p => p.hr)), hi: Math.max(...hrs.map(p => p.hr)), av: Math.round(hrs.reduce((a, p) => a + p.hr, 0) / hrs.length) } : null, avg = r.m / Math.max(1, r.sec) * KTS_FROM_MS;
  const calc = bestSpeeds(pts), b = r.trim ? calc : { ...calc, ...Object.fromEntries(Object.keys(calc).filter(k => r[k] != null).map(k => [k, r[k]])) };
  if (r.max > 0) for (const k in b) if (b[k] > r.max) b[k] = r.max;   // 구간 최고는 최고 속도를 넘을 수 없다 (예전 기록도)
  const B = (l, v, un, c) => `<div><div class="g">${l}</div><b style="color:${c}">${v}<small> ${un}</small></b></div>`, tile = (l, v, un = '', c = 'var(--navy)') => `<div class="tile"><div class="g">${l}</div><b style="color:${c}">${v}<small> ${un}</small></b></div>`;
  const pt = (l, v) => tile(l, PACE(v), v > 0 && v < 3600 ? '/km' : '');
  const more = []; if (s.foil) more.push(B('포일링', Math.min(100, Math.round(fo.sec / Math.max(1, r.sec) * 100)), '%', 'var(--teal2)')); if (s.paddle) more.push(B('페이스', avg > .5 ? ms(3600 / kmh(avg)) : '–', '/km', 'var(--teal2)')); if (s.surf && !r.trim) more.push(B('파도', r.waves || 0, '번', 'var(--blue)')); if (hr) more.push(B('평균 심박', hr.av, '', '#b8262d'));
  const sec = (t, h, x = '') => `<section class="card p"><div class="sb" style="margin-bottom:10px"><h2 class="h2">${t}</h2><span class="g">${x}</span></div>${h}</section>`;
  const N = 110, bins = Array(N).fill(0); pts.forEach(p => { const i = Math.min(N - 1, (p.t - T0) / Math.max(1, T) * N | 0); bins[i] = Math.max(bins[i], p.v); }); if (pts.length < N * 3) bins.forEach((v, i) => { if (!v && i) bins[i] = bins[i - 1]; }); const mx = Math.max(...bins, 1);
  const spT = (l, v) => v == null ? tile(l, '–', '', '#8a93a0') : tile(l, spd(v), U(), TCOL[lvl(v)]); const three = [spT('2초', b.best2sKts), spT('5초', b.best5sKts), spT('10초', b.best10sKts), spT('20초', b.best20sKts), spT('100 m', b.best100mKts), spT('500 m', b.best500mKts), b.best1hKts == null ? '' : spT('1시간', b.best1hKts)].filter(Boolean);
  let turns = ''; if (['Windfoil', 'Windsurf', 'Wingfoil', 'Kite', 'Kitefoil', 'Parawing'].includes(r.sportKey)) { const D = gtDetectTurns(pts, pts.map(p => p.v)), fd = r.fc && r.fc.d && r.fc.d[new Date(r.t).getHours()]; gtClassify(D.turns, fd ?? D.autoDeg); const line = (n, k, c) => { const L = D.turns.filter(x => x.kind === k), ok = L.filter(x => x.ok).length; return L.length ? `<div class="row" style="margin-top:10px"><b style="width:46px">${n}</b><div class="bar f" style="height:14px;border-radius:7px;margin:0"><i style="height:14px;border-radius:7px;width:${ok / L.length * 100}%;background:${c}"></i></div><b style="width:94px;text-align:right;font-weight:800">${L.length}번 중 ${ok}번</b></div>` : ''; }; const h = line('자이브', 'gybe', 'var(--teal)') + line('태킹', 'tack', '#e8a400'); turns = sec('방향 바꾸기', h || '<p class="g">자이브·태킹을 하면 몇 번 성공했는지 나와요</p>', '속도를 지키며 돌기'); }
  const bars = bins.map((v, i) => `<rect x="${i * 3}" y="${80 - v / mx * 72}" width="2.400" height="${v / mx * 72}" fill="${COL[lvl(v)]}"/>`).join(''), svg0 = `<svg width="100%" height="92" viewBox="0 0 330 88" preserveAspectRatio="none" style="display:block"><path d="M0 81H330" stroke="#c9d2dd" stroke-width="1.500"/>${bars}</svg>`;
  const fields = (await call('gearOf', { sport: r.sportKey })).fields; if (!d.isConnected) return; const canGear = fields.length && T > 180, parts = gearParts(r, pts, tr.t0), LG = logOf(r), marks = LG.slice(1).map(x => ((x.t - tr.t0) / 1000 - T0) / Math.max(1, T) * 330).filter(x => x > 1 && x < 329);
  const partsCard = () => {
    const best = parts.reduce((a, q) => q.max > a.max ? q : a), o = parts.length === 2 ? parts.find(q => q !== best) : null, gap = o && o.sec >= 60 && best.sec >= 60 ? (C.unit === 'kmh' ? kmh(best.max - o.max) : best.max - o.max) : 0, len = x => x < 60 ? Math.round(x) + '초' : Math.round(x / 60) + '분', line = (l, v, u, c) => `<div class="sb" style="align-items:baseline;padding:2px 0"><span class="g">${l}</span><b style="font-size:17px;font-weight:900;white-space:nowrap;color:${c}">${v}<small style="font-size:12px"> ${u}</small></b></div>`;
    return `<section class="card p"><h2 class="h2" style="margin-bottom:10px">장비별 기록</h2><div class="gp">${parts.map((q, i) => `<button data-gp="${q.i}" class="${q === best ? 'on' : ''}" aria-label="${esc(q.name)} 장비 고치기"><span class="row" style="gap:7px"><i>${i + 1}</i><b class="ell" style="font-size:18px;font-weight:900;color:var(--navy)">${esc(q.name)}</b></span>${q.more ? `<span class="g ell" style="display:block">${esc(q.more)}</span>` : ''}<span class="g" style="display:block;margin:1px 0 6px">${i ? '그다음' : '처음'} ${len(q.sec)}</span>${line('최고', spd(q.max), U(), 'var(--org)')}${line('평균', spd(q.sec ? Math.min(q.max, q.m / q.sec * KTS_FROM_MS) : 0), U(), 'var(--navy)')}${line('거리', km(q.m), 'km', 'var(--blue)')}${s.foil ? line('포일링', q.foil, '%', 'var(--teal2)') : ''}</button>`).join('')}</div>${gap >= .1 ? `<p style="margin-top:11px;font-size:15px;font-weight:800;color:var(--teal2)">${esc(ro(best.name))} 탈 때 최고 속도가 ${gap.toFixed(1)} ${U()} 더 빨랐어요</p>` : ''}${LG.slice(1).map((x, i) => `${LG.length > 2 ? `<div class="g" style="margin-top:10px;font-weight:800">${clock(x.t)} ${esc(gearDiff(LG[i].gear, x.gear))}</div>` : ''}<div class="row" style="gap:8px;margin-top:${LG.length > 2 ? 4 : 10}px"><button class="mini f" style="text-align:center" data-gm="${i + 1}">바꾼 순간 옮기기</button><button class="mini f" style="text-align:center;color:#b8262d" data-gr="${i + 1}">지우기</button></div>`).join('')}</section>`;
  };
  const bat = r.battery, perH = bat && !bat.charged && bat.sec >= 600 ? Math.max(0, bat.start - bat.end) * 3600 / bat.sec : null;
  const car = !r.trim && r.trimSuggested && carCut(all);
  $('#dx', d).innerHTML = `<div style="display:flex;flex-direction:column;gap:12px">${car ? `<div class="card p" style="background:#fff3dc"><b>차로 이동한 구간이 섞인 것 같아요</b><p class="g" style="margin:3px 0 10px">빼면 거리와 최고 속도가 맞아지고 랭킹에도 올라가요</p><button class="btn main" data-car>차 이동 빼기</button></div>` : ''}
${r.m < 50 && !car ? '<div class="card p" style="background:#e3f4f4"><b>거의 움직이지 않은 기록이에요</b><p class="g" style="margin-top:3px">달리면 아래 칸이 모두 채워져요</p></div>' : ''}${rankNote(r, car)}<div class="card p big3">${B('거리', km(r.m), 'km', 'var(--blue)')}${B('최고 속도', spd(r.max), U(), 'var(--org)')}${B('시간', tm(r.sec), '', '#15181c')}${B('평균 속도', spd(avg), U(), 'var(--navy)')}${more.slice(0, 2).join('')}</div>
${pts.length > 20 && r.m > 200 ? `<button class="btn" data-replay style="background:var(--teal);color:#fff">${ic('play')} 내 경로 3D로 다시 보기</button>` : ''}
${memoCard(r)}
${parts.length > 1 ? partsCard() : ''}
<div class="card p"><div class="sb"><h2 style="font-size:16px;font-weight:800">속도</h2><span style="font-size:14px;font-weight:800;color:var(--navy)" id="cv"></span></div><svg width="100%" height="88" viewBox="0 0 330 88" preserveAspectRatio="none" role="img" aria-label="시간에 따른 속도" style="display:block;margin-top:6px"><path d="M0 81H330" stroke="#c9d2dd" stroke-width="1.500"/>${bars}${marks.map(x => `<path d="M${x.toFixed(1)} 0V84" stroke="#12354b" stroke-width="1.500" stroke-dasharray="4 3"/>`).join('')}<path id="cl" d="M0 0V86" stroke="#12354b" stroke-width="2.500"/></svg><div class="row" style="margin-top:8px"><button class="round" data-play aria-label="다시 보기" style="background:var(--navy);color:#fff"></button><input type="range" min="0" max="${pts.length - 1}" value="${at}" aria-label="시간"></div>${canGear ? `<button class="btn" data-gx style="margin-top:12px;background:#dff4f3;color:#075e61">＋ 중간에 장비를 ${many ? '또 ' : ''}바꿨어요</button>` : ''}</div>
<div id="fc"></div>${sec('구간 최고 속도', `<div class="t3">${three.join('')}</div>`)}
${s.foil ? sec('포일링', `<div class="bar" style="height:16px;border-radius:8px;margin:0 0 10px"><i style="height:16px;border-radius:8px;width:${Math.min(100, fo.sec / Math.max(1, r.sec) * 100)}%"></i></div><div class="t3">${tile('떠 있던 시간', tm(fo.sec))}${fo.longM < 1000 ? tile('가장 길게', Math.round(fo.longM), 'm') : tile('가장 길게', (fo.longM / 1000).toFixed(1), 'km')}${tile('횟수', fo.n, '번')}</div>`) : ''}
${s.surf && !r.trim ? sec('파도', `<div class="t3">${tile('탄 파도', r.waves || 0, '번')}${tile('가장 길게', Math.round(r.longestWaveM || 0) || '–', r.longestWaveM ? 'm' : '')}${tile('가장 오래', r.longestWaveSec ? ms(r.longestWaveSec) : '–')}${tile('파도 탄 시간', ms(r.surfSec || 0))}</div>`) : ''}${s.paddle && !r.trim ? sec('페이스', `<div class="t3">${pt('평균', r.avgPaceSecPerKm)}${pt('이동 중', r.movingPaceSecPerKm)}${pt('최고', r.bestPaceSecPerKm)}${tile('움직인 시간', tm(r.movingSec || 0))}${r.strokes ? tile('총 젓기', r.strokes, '번') + tile('분당 젓기', Math.round(r.avgSpm)) + tile('한 번에', (+r.distPerStrokeM).toFixed(2), 'm') : ''}</div>`) : ''}${turns}
${hr ? sec('심박', `<div class="t3">${tile('최저', hr.lo)}${tile('평균', hr.av)}${tile('최고', hr.hi, '', '#b8262d')}</div>`) : ''}
${sec('기록 정보', `<div class="t3">${tile('시작', clock(r.t))}${tile('끝', clock(tr.t0 + pts[pts.length - 1].t * 1000))}${tile('이전 최고', r.pbAtStartKts > 0 ? spd(r.pbAtStartKts) : '–', r.pbAtStartKts > 0 ? U() : '')}${bat ? tile('배터리', `${bat.start}→${bat.end}`, '%') + tile('시간당 배터리', perH == null ? '–' : '약 ' + Math.round(perH), perH == null ? '' : '%') : ''}${tile('위치 기록', pts.length, '개')}</div>${bat && bat.charged ? '<p class="g" style="margin-top:8px">중간에 충전해서 시간당 배터리는 계산하지 않았어요</p>' : bat && perH == null ? '<p class="g" style="margin-top:8px">시간당 배터리는 10분 넘게 기록하면 나와요</p>' : ''}`)}
${sec('기록 다듬기', r.trim ? `<div class="row"><div class="f"><b>앞뒤를 잘라 냈어요</b><div class="g">거리와 최고 속도에 넣지 않아요</div></div><button class="mini" data-undo>되돌리기</button></div>` : `<div class="row"><div class="f g">차로 이동한 앞뒤 구간을 뺄 수 있어요</div><button class="mini" data-trim>자르기</button></div>`)}
<div class="row"><button class="btn main" data-card2>자랑 카드 만들기</button><button class="btn" data-gpx>GPX로 저장</button></div><button class="btn red" data-del>이 기록 지우기</button></div>`;
  const cur = i => { at = i; const p = pts[i]; $('#cv', d).innerHTML = `${(p.t - T0) / 60 | 0}분째 <b style="color:var(--org)">${spd(p.v)} ${U()}</b>`; $('#cl', d).setAttribute('transform', `translate(${(p.t - T0) / Math.max(1, T) * 330})`); $('input', d).value = i; map.paint(); }, pb = $('[data-play]', d); cur(at); pb.innerHTML = ic('play'); $('input[type=range]', d).oninput = e => { stop(); cur(+e.target.value); };
  const memo = () => { $('#mm', d).outerHTML = memoCard(r); $('[data-mm]', d).onclick = open; }, open = () => memoSheet(r, v => { r.memo = v; memo(); [document, ...stack.map(x => x.d)].flatMap(x => $$(`[data-rec="${CSS.escape(id)}"]`, x)).filter((e, i, L) => L.indexOf(e) === i).forEach(e => { e.outerHTML = recCard(R.find(x => x.id === id) || r); }); }); $('[data-mm]', d).onclick = open;
  const stop = () => { cancelAnimationFrame(playing); playing = 0; pb.innerHTML = ic('play'); pb.setAttribute('aria-label', '다시 보기'); };
  pb.onclick = () => { if (playing) return stop(); if (at >= pts.length - 2) at = 0; const sp = Math.max(8, T / 40); let last = 0, t = pts[at].t; pb.innerHTML = ic('stop'); pb.setAttribute('aria-label', '멈추기'); const f = n => { if (last) t += Math.min(100, n - last) / 1000 * sp; last = n; const i = Math.min(pts.length - 1, idxAtTime(pts, t)); cur(i); if (i < pts.length - 1) playing = requestAnimationFrame(f); else stop(); }; playing = requestAnimationFrame(f); };
  const saveTrim = async (a, z, isCar) => { const q = all.slice(a, z + 1); let m = 0, mxv = 0, sc = 0; q.forEach((p, i) => { mxv = Math.max(mxv, p.v); if (i) { m += haversineM(q[i - 1].lat, q[i - 1].lon, p.lat, p.lon); const dt = p.t - q[i - 1].t; sc += dt > 60 && p.brk ? 0 : dt; } }); await call('trim', { id, trim: { a, b: z, startTs: Math.round(tr.t0 + q[0].t * 1000), sec: Math.max(1, Math.round(sc)), m, max: mxv, car: false, ...cutBest(q, mxv) } }); await reload(); again(id); toast('잘라 냈어요'); wetCheck(); };
  if (canGear) $('[data-gx]', d).onclick = () => LG.length >= 12 ? toast('장비는 12번까지 나눌 수 있어요') : pickChange(r, pts, tr.t0, svg0);
  $$('[data-gm]', d).forEach(b => b.onclick = () => pickChange(r, pts, tr.t0, svg0, +b.dataset.gm));
  $$('[data-gr]', d).forEach(b => b.onclick = async () => { const n = +b.dataset.gr; if (await ask('바꾼 표시를 지울까요?', `${esc(gearShort(LG[n - 1].gear) || '앞 장비')} 하나로 계속 탄 것으로 합쳐요. 기록은 그대로예요.`, '지우기', 'red')) saveLog(r, LG.filter((_, i) => i !== n), '지웠어요'); });
  $$('[data-gp]', d).forEach(b => b.onclick = () => { const n = +b.dataset.gp; gearSheet({ sport: r.sportKey, gear: LG[n].gear, title: '이때 쓴 장비', none: true, yes: () => '저장', done: g => saveLog(r, LG.map((x, i) => i === n ? { t: x.t, gear: g } : x), '고쳤어요') }); });
  if ($('[data-wet]', d)) $('[data-wet]', d).onclick = () => { ls.set('wl_ask', `물 위에서 탄 기록인데 「물 밖」으로 나와요. 탄 곳(강·호수·바다 이름): `); askUs(); };
  if (car) $('[data-car]', d).onclick = () => saveTrim(car[0], car[1]);
  if ($('[data-undo]', d)) $('[data-undo]', d).onclick = async () => { await call('trim', { id }); await reload(); again(id); toast('되돌렸어요'); wetCheck(); };
  if ($('[data-trim]', d)) $('[data-trim]', d).onclick = () => { const n = all.length - 1, q = sheet(`<div class="h2">앞뒤 자르기</div><div class="card p"><div class="sb"><b>여기부터</b><b id="ta" style="color:var(--teal2)"></b></div><input type="range" id="t1" min="0" max="${n}" value="0" aria-label="여기부터"><div class="sb"><b>여기까지</b><b id="tb" style="color:var(--teal2)"></b></div><input type="range" id="t2" min="0" max="${n}" value="${n}" aria-label="여기까지"></div><p class="g">원래 기록은 남아 있어서 언제든 되돌릴 수 있어요</p><button class="btn main" data-y>이대로 자르기</button><button class="btn" data-n>취소</button>`); const x = $('#t1', q), y = $('#t2', q), f = () => { $('#ta', q).textContent = clock(tr.t0 + all[x.value].t * 1000) + ' · ' + spd(all[x.value].v) + ' ' + U(); $('#tb', q).textContent = clock(tr.t0 + all[y.value].t * 1000) + ' · ' + spd(all[y.value].v) + ' ' + U(); $('[data-y]', q).disabled = y.value - x.value < 10; }; x.oninput = y.oninput = f; f(); $('[data-n]', q).onclick = shut; $('[data-y]', q).onclick = () => { shut(); saveTrim(+x.value, +y.value); }; };
  if ($('[data-replay]', d)) $('[data-replay]', d).onclick = () => { stop(); replay(r, pts, tr.t0); };
  $('[data-card2]', d).onclick = () => card(r, pts, lvl); $('[data-gpx]', d).onclick = () => call('gpx', { id });
  $('[data-del]', d).onclick = async () => { if (await ask('이 기록을 지울까요?', '이동 경로까지 지워지고 되돌릴 수 없어요. 랭킹에 올린 거리에서도 빠져요.', '지우기', 'red')) { await call('remove', { id }); await reload(); pop(); const n = stack[stack.length - 1]; if (n && n.d.dataset.all) { pop(); if (R.length) allRecords(); } toast('지웠어요'); } };
  const fcDraw = () => { const h = fcCard(r, tile); if ($('#fc', d)) $('#fc', d).innerHTML = h; }; fcDraw();
  if (!r.fc && Date.now() - r.t < 80 * 864e5) call('forecast', { id, spot: r.spot, lat: pts[0].lat, lon: pts[0].lon }).then(m => { if (m && m.fc) { r.fc = m.fc; if (d.isConnected) fcDraw(); } });
}
/* 자른 뒤의 구간 최고: 스피드 순위가 자른 값으로 매겨지게 */
function cutBest(q, top) { const b = bestSpeeds(q.map((p, i) => i ? p : { ...p, brk: false })), f = v => v == null ? null : Math.min(v, top); return { b2: f(b.best2sKts), b5: f(b.best5sKts), b10: f(b.best10sKts) }; }
function again(id) { pop(); detail(id); }
/* 랭킹에 안 올라간 까닭 */
function rankNote(r, car) {
  if (car || !r.trim && r.trimSuggested || r.m < 50) return ''; const box = (t, x, b = '') => `<div class="card p" style="background:#fff3dc"><b>${t}</b><p class="g" style="margin-top:3px">${x}</p>${b}</div>`;
  if (r.water === false) return box('물 위에서 탄 기록이 아닌 것 같아요', '지도에서 지나온 길이 대부분 땅이에요. 그래서 랭킹과 이달 거리에 넣지 않았어요', '<button class="mini" data-wet style="margin-top:10px;background:#fff">물 위가 맞아요 · 알려 주기</button>');
  if (!C.me.rank) return ''; if (r.m < 500) return box('랭킹에는 0.5km부터 올라가요', '이 기록은 폰에만 있어요'); return r.water == null && !r.watch && Date.now() - r.t < 28 * 864e5 ? box('물 위인지 아직 확인하지 못했어요', '인터넷이 되면 확인하고 랭킹에 올려요') : '';
}
/* 아직 모르는 기록이 물 위였는지 앱이 지도로 확인한다. 달라졌으면 화면을 다시 그린다 */
let wetting = 0;
async function wetCheck() {
  if (wetting) return; wetting = 1; const n = await call('water'); wetting = 0; if (!(n > 0)) return; await reload();
  if (!$('#sheet').hidden || C.live && C.live.on) return; const t = stack.length && stack[stack.length - 1].d.dataset.detail; if (!stack.length && tab === 'home') go('home'); else if (t && stack.length === 1 && $('#over').scrollTop < 40) again(t);
}
/* 그날 예보: 기록과 함께 저장된 것 */
function fcCard(r, tile) {
  const f = r.fc; if (!f || !f.w || f.w[12] == null) return ''; const h0 = new Date(r.t).getHours(), h1 = new Date(r.t + r.sec * 1000).getHours(), endH = h1 >= h0 ? h1 : 23, from = Math.max(0, Math.min(16, Math.round((h0 + endH) / 2) - 3)), H = Array.from({ length: 8 }, (_, i) => from + i);
  const span = f.w.slice(h0, endH + 1), av = span.reduce((a, b) => a + b, 0) / span.length, gs = f.g.slice(h0, endH + 1).filter(x => x != null), g = gs.length ? Math.max(...gs) : null, late = f.at - r.t > 6 * 36e5 || new Date(f.at).getDate() !== new Date(r.t).getDate();
  const ev = tides(f.sea), x0 = new Date(r.t).getHours() + new Date(r.t).getMinutes() / 60, mid = Math.min(23, x0 + r.sec / 7200), up = f.sea && f.sea[Math.min(23, Math.ceil(mid + .01))] > f.sea[Math.floor(mid)];
  return `<section class="card p"><div class="sb" style="margin-bottom:10px"><h2 class="h2">그날 예보</h2><span class="g">${dirName(f.d[h0])} · ${mul(new Date(r.t))}</span></div><div class="t3">${tile('바람', av.toFixed(1), 'm/s')}${g == null ? '' : tile('돌풍', g.toFixed(1), 'm/s')}${ev.length ? tile('물때', up ? '들물' : '날물', '', 'var(--blue)') : ''}</div><div style="margin-top:12px">${table(H.map(h => ({ h, w: f.w[h], g: f.g[h], d: f.d[h], t: f.t[h], on: h >= h0 && h <= endH })))}</div>${ev.length ? tideSvg(f.sea, ev, [x0, x0 + r.sec / 3600], '탄 시간') : ''}<div class="g" style="margin-top:8px">${late ? '나중에 받아 온 그날 예보예요' : clock(f.at) + '에 저장한 예보예요'}${f.m ? ' · ' + esc(f.m) : ''}</div></section>`;
}
const G3 = [['sail', '세일 '], ['wing', '윙 '], ['kite', '카이트 '], ['board', '보드 '], ['front', '프론트윙 '], ['back', '백윙 '], ['fin', '핀 '], ['mast', '마스트 ']];
const gearBits = (g, ks) => G3.filter(f => g && g[f[0]] && (!ks || ks.includes(f[0]))).map(f => f[1] + String(g[f[0]]).split('/')[0]);
const gearShort = g => gearBits(g).slice(0, 2).join(' · ');
/* 바뀐 것 가운데 가장 큰 것 하나: "세일 6.2" */
const gearDiff = (a, b) => { const ks = G3.map(f => f[0]).filter(k => (a[k] || '') !== (b[k] || '')); return gearBits(b, ks)[0] || (ks.length ? '새 장비' : ''); };
/* 장비 고르기 창. must: 바꾼 것이 있어야 누를 수 있다. none: "없음"도 고를 수 있다 */
async function gearSheet(o) {
  const g = { ...o.gear }; let had = null;
  const draw = async () => {
    const F = (await call('gearOf', { sport: o.sport })).fields.filter(f => f.key !== 'angle' || o.none); if (!F.length) return toast('이 종목은 적을 장비가 없어요');
    if (had) for (const f of F) { const n = f.own.filter(v => !(had[f.key] || []).includes(v)); if (n.length) g[f.key] = n[n.length - 1]; }   // 방금 등록한 장비를 골라 둔다
    had = Object.fromEntries(F.map(f => [f.key, [...f.own]]));
    const show = F.map(f => [f, [...new Set([...f.own, ...(g[f.key] ? [g[f.key]] : [])])]]).filter(x => o.none || x[1].length);
    const d = sheet(`<div class="h2" style="font-size:20px">${o.title}</div>${o.sub ? `<p class="g" style="font-size:15px;margin-top:-6px">${o.sub}</p>` : ''}${show.map(([f, L]) => `<div><div class="g" style="font-weight:800;margin-bottom:5px">${esc(f.label)}</div><div class="chips" style="padding:0">${o.none ? `<button class="chip lg ${g[f.key] ? '' : 'on'}" data-f="${f.key}" data-v="">없음</button>` : ''}${L.map(v => `<button class="chip lg ${v === g[f.key] ? 'on' : ''}" data-f="${f.key}" data-v="${esc(v)}">${esc(L.filter(x => x.split('/')[0] === v.split('/')[0]).length > 1 ? v : v.split('/')[0])}</button>`).join('')}</div></div>`).join('') || '<p class="g" style="font-size:15px">등록한 장비가 아직 없어요</p>'}<button class="link" data-add style="text-align:left">＋ 목록에 없는 장비 넣기</button><button class="btn main stick" data-ok style="min-height:58px;font-size:18px"></button>`);
    const y = $('[data-ok]', d), paint = () => { y.textContent = o.yes(g); y.disabled = !!o.must && !gearDiff(o.gear, g); }; paint();
    $$('[data-f]', d).forEach(b => b.onclick = () => { g[b.dataset.f] = b.dataset.v; $$(`[data-f="${b.dataset.f}"]`, d).forEach(x => x.classList.toggle('on', x === b)); paint(); });
    $('[data-add]', d).onclick = () => gearEdit(o.sport, draw); y.onclick = () => { y.disabled = true; o.done(g); };
  }; await draw();
}
const gearOfRecord = r => gearSheet({ sport: r.sportKey, gear: r.gear || {}, title: '이날 쓴 장비', none: true, yes: () => '저장', done: async g => { await call('gearSet', { id: r.id, gear: g }); await reload(); shut(); again(r.id); } });

/* 타는 중에 장비를 바꾼 기록. log = [{t: 시작 시각, gear}], 첫 칸은 처음 장비 */
const logOf = r => (r.gearLog && r.gearLog.length > 1 ? r.gearLog : [{ t: r.startTs || r.t, gear: r.gear || {} }]).map(x => ({ t: x.t, gear: x.gear || {} }));
/* 한 줄로: 바꿨으면 "세일 5.4 → 세일 6.2 · 보드 118L" */
function gearHead(r) { const L = logOf(r); if (L.length < 2) return gearLine(r.gear); const all = G3.map(f => f[0]), ks = all.filter(k => new Set(L.map(x => x.gear[k] || '')).size > 1); return [L.map(x => gearBits(x.gear, ks)[0] || '안 적음').join(' → '), ...gearBits(L[0].gear, all.filter(k => !ks.includes(k)))].slice(0, 3).join(' · '); }
async function saveLog(r, log, msg) {
  const L = []; for (const x of log.sort((a, b) => a.t - b.t)) if (!L.length || gearDiff(L[L.length - 1].gear, x.gear)) L.push(x);   // 같은 장비가 이어지면 한 칸으로
  await call('gearLog', { id: r.id, log: L }); await reload(); shut(); again(r.id); toast(msg);
}
/* 구간마다 숫자를 낸다. 잘라 낸 앞뒤는 빼고, 구간 거리의 합은 전체 거리와 맞춘다 */
function gearParts(r, pts, t0) {
  const log = logOf(r), at = p => { const t = t0 + p.t * 1000; let k = 0; while (k < log.length - 1 && t >= log[k + 1].t) k++; return k; }, P = log.map((x, i) => ({ i, gear: x.gear, pts: [], sec: 0, m: 0, max: 0, t: x.t }));
  pts.forEach((p, i) => { const q = P[at(p)]; q.pts.push(p); q.max = Math.max(q.max, p.v); if (i) { const dt = p.t - pts[i - 1].t; if (!p.brk) { q.m += haversineM(pts[i - 1].lat, pts[i - 1].lon, p.lat, p.lon); q.sec += dt; } } });
  const sum = P.reduce((a, q) => a + q.m, 0), k = sum > 1 && r.m > 0 ? r.m / sum : 1, L = P.filter(q => q.pts.length > 1), ks = G3.map(f => f[0]).filter(k2 => new Set(L.map(q => q.gear[k2] || '')).size > 1);
  for (const q of L) { q.m *= k; if (r.max > 0) q.max = Math.min(q.max, r.max); q.foil = q.sec ? Math.min(100, Math.round(foilAnalysis(q.pts).sec / q.sec * 100)) : 0; const n = gearBits(q.gear, ks); q.name = n[0] || '장비 안 적음'; q.more = n.slice(1).join(' · '); }
  return L;
}
/* 쉬었던 자리: 1분 넘게 거의 안 움직인 구간 가운데 가장 긴 것의 한가운데(초). 없으면 null */
function restAt(pts, taken) {
  const A = pts[0].t + 60, Z = pts[pts.length - 1].t - 60; let b = null, s = null;
  const end = e => { if (s != null && e - s >= 60) { const m = (s + e) / 2; if (m > A && m < Z && !taken.some(t => t >= s - 60 && t <= e + 60) && (!b || e - s > b[1] - b[0])) b = [s, e]; } s = null; };
  for (let i = 1; i < pts.length; i++) { const p = pts[i], hole = p.t - pts[i - 1].t > 30; if (p.v < 3 || hole) { if (s == null) s = pts[i - 1].t; if (p.v >= 3) end(p.t); } else end(pts[i - 1].t); }
  end(pts[pts.length - 1].t); return b && (b[0] + b[1]) / 2;
}
/* 그래프에서 바꾼 순간 짚기. n 이 있으면 n 번째 바꾼 순간을 옮긴다 */
function pickChange(r, pts, t0, svg, n) {
  const log = logOf(r), sec = x => (x.t - t0) / 1000, lo = n && n > 1 ? sec(log[n - 1]) + 1 : pts[0].t + 1, hi = n && n < log.length - 1 ? sec(log[n + 1]) - 1 : pts[pts.length - 1].t - 1, T0 = pts[0].t, T = pts[pts.length - 1].t - T0;
  const rest = n ? null : restAt(pts, log.slice(1).map(sec)); let t = Math.min(hi, Math.max(lo, n ? sec(log[n]) : rest ?? T0 + T / 2)); const hm = x => clock(t0 + x * 1000);
  const d = sheet(`<div class="h2" style="font-size:20px">언제 장비를 바꿨어요?</div><p class="g" style="font-size:15px;margin-top:-6px">그래프를 짚거나 옆으로 밀어 주세요</p><div class="card p"><div style="position:relative;height:24px"><b id="pt" class="ptag"></b></div><div id="pg" style="position:relative;touch-action:none">${svg}<i id="pl" class="pline"></i><i id="ps" class="pshade"></i></div><input type="range" min="${Math.ceil(lo)}" max="${Math.floor(hi)}" step="1" aria-label="바꾼 시각"><div class="sb g"><span>${hm(T0)}</span><span>${hm(T0 + T)}</span></div></div><div class="row" style="gap:8px"><button class="btn" data-m="-60">‹ 1분 앞</button><button class="btn" data-m="60">1분 뒤 ›</button></div>${n ? '' : `<div class="card" style="padding:12px 14px;border-radius:16px;background:#e3f4f4;font-size:15px;font-weight:700;color:#075e61">${rest == null ? '멈춘 곳을 못 찾았어요. 바꾼 때를 짚어 주세요' : hm(rest) + '쯤 멈춰 있었어요. 여기 맞나요?'}</div>`}<button class="btn main" data-ok style="min-height:58px;font-size:18px">${n ? '여기로 옮기기' : '여기서 바꿨어요'}</button>`);
  const set = x => { t = Math.min(hi, Math.max(lo, x)); const k = (t - T0) / Math.max(1, T) * 100; $('#pl', d).style.left = $('#ps', d).style.left = k + '%'; const g = $('#pt', d); g.style.left = Math.min(90, Math.max(10, k)) + '%'; g.textContent = hm(t); $('input', d).value = Math.round(t); }; set(t);
  $('input', d).oninput = e => set(+e.target.value); $$('[data-m]', d).forEach(b => b.onclick = () => set(t + +b.dataset.m)); const pg = $('#pg', d), mv = e => { const b = pg.getBoundingClientRect(); set(T0 + (e.clientX - b.left) / b.width * T); }; pg.onpointerdown = e => { try { pg.setPointerCapture(e.pointerId); } catch (_) {} mv(e); }; pg.onpointermove = e => { if (e.buttons) mv(e); };
  $('[data-ok]', d).onclick = () => {
    const at = Math.round(t0 + t * 1000); if (n) { log[n].t = at; return saveLog(r, log, '옮겼어요'); }
    let k = log.length - 1; while (k > 0 && log[k].t > at) k--; const was = log[k].gear;
    gearSheet({ sport: r.sportKey, gear: was, title: hm(t) + '부터 어떤 장비였어요?', sub: '그 전까지는 ' + esc(gearShort(was) || '장비를 안 적었어요'), must: true, yes: g => gearDiff(was, g) ? '저장' : '바꾼 장비를 눌러 주세요', done: g => { log.splice(k + 1, 0, { t: at, gear: g }); saveLog(r, log, '장비별로 나눴어요'); } });
  };
}
/* 자랑 카드: 지도 없이 달린 모양만 (어디인지 정확히 드러나지 않게) */
async function card(r, pts, lvl) {
  const c = document.createElement('canvas'); c.width = 1080; c.height = 1350; const g = c.getContext('2d'), G = g.createLinearGradient(0, 0, 1080, 1350); G.addColorStop(0, '#0b7d82'); G.addColorStop(.55, '#12354b'); G.addColorStop(1, '#0a56b0'); g.fillStyle = G; g.fillRect(0, 0, 1080, 1350);
  const k = Math.cos(pts[0].lat * D2R), xs = pts.map(p => p.lon * k), ys = pts.map(p => -p.lat), x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys), s = Math.min(860 / Math.max(1e-9, x1 - x0), 520 / Math.max(1e-9, y1 - y0)), X = i => 540 + (xs[i] - (x0 + x1) / 2) * s, Y = i => 560 + (ys[i] - (y0 + y1) / 2) * s;
  g.lineCap = 'round'; g.lineWidth = 9; const CC = ['#4be08a', '#ffd23f', '#ff9a45', '#ff6a5c']; for (let i = 1; i < pts.length; i++) if (!pts[i].brk) { g.strokeStyle = CC[lvl(pts[i].v)]; g.beginPath(); g.moveTo(X(i - 1), Y(i - 1)); g.lineTo(X(i), Y(i)); g.stroke(); }
  const t = (x, y, z, w, a, f = '#fff', al = 'left') => { g.font = `${w} ${z}px "Noto Sans KR","Noto Sans CJK KR",sans-serif`; g.fillStyle = f; g.textAlign = al; g.fillText(a, x, y); };
  t(80, 130, 72, 900, r.sportName); t(80, 190, 36, 500, day(r.t) + (r.spot ? ' · ' + r.spot : ''), '#d5e9ef'); t(1000, 130, 38, 900, '윈드로그', '#7ff3df', 'right');
  [['거리', km(r.m), 'km'], ['최고 속도', spd(r.max), U()], ['시간', hms(r.sec), '']].forEach((v, i) => { const x = [80, 400, 770][i]; t(x, 1000, 34, 700, v[0], '#bcd6e0'); t(x, 1090, 82, 900, v[1]); if (v[2]) t(x, 1138, 34, 800, v[2], '#bcd6e0'); }); if (gearHead(r)) t(80, 1260, 34, 700, gearHead(r), '#d5e9ef');
  const url = c.toDataURL('image/png'), d = sheet(`<img src="${url}" alt="자랑 카드" style="width:100%;max-width:300px;margin:0 auto;border-radius:18px"><button class="btn main" data-y>보내기</button><button class="btn" data-n>닫기</button>`); $('[data-y]', d).onclick = () => { call('card', { png: url.split(',')[1] }); shut(); }; $('[data-n]', d).onclick = shut;
}

/* ───────── 2 바람·물때 ───────── */
const wcol = w => { const k = w * 1.944; for (const [a, c] of [[5.5, '#fff'], [7.5, '#a8f0ff'], [9.5, '#5ef5e3'], [11.5, '#4cf58d'], [14.5, '#1df229'], [17.5, '#b7f716'], [20.5, '#ffe600'], [24.5, '#ff9900'], [30, '#ff6b6b']]) if (k < a) return c; return '#e58bff'; };
const arrow = (d, z = 19, c = '#12354b') => `<svg width="${z}" height="${z}" viewBox="0 0 24 24" aria-label="${dirName(d)}" style="transform:rotate(${(d + 180) % 360}deg)"><path d="M12 2l7 10h-4.500v10h-5V12H5z" fill="${c}"/></svg>`;
function table(L) {
  const c = (h, bg, s = '') => `<div class="c" style="background:${bg};${s}">${h}</div>`, n = v => v == null ? '-' : v.toFixed(1);
  return `<div class="wt"><div>${['', '바람', '돌풍', '방향', '기온'].map(t => `<div class="c l">${t}</div>`).join('')}</div><div class="cols">${L.map(x => `<div>${c(x.h + '시', x.on ? '#12354b' : '#eef1f5', `font-size:13px;color:${x.on ? '#fff' : '#3c434d'}`)}${c(n(x.w), wcol(x.w))}${c(n(x.g), wcol(x.g))}${c(x.d == null ? '-' : arrow(x.d), '#fff')}${c(x.t == null ? '-' : Math.round(x.t) + '°', x.t > 24 ? '#ffd9b8' : x.t > 15 ? '#fff1cc' : x.t > 7 ? '#e0f2fe' : x.t > 3 ? '#bae6fd' : '#93c5fd', 'font-size:13.500px')}</div>`).join('')}</div></div>`;
}
/* 바다 높이(시간별)에서 만조 · 간조 찾기. 꼭짓점은 앞뒤 값으로 이어 분까지 어림한다 */
function tides(s) { const o = []; if (!s) return o; for (let i = 1; i < s.length - 1; i++) { const a = s[i - 1], b = s[i], c = s[i + 1]; if (a == null || b == null || c == null) continue; const hi = b > a && b >= c, lo = b < a && b <= c; if (hi || lo) o.push({ h: i + (a - c) / (2 * (a - 2 * b + c) || 1), v: b, hi }); } return o; }
const hm = h => { const m = Math.round(h * 60); return `${String(m / 60 | 0).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`; };
function tideSvg(s, ev, band, label) {
  const lo = Math.min(...s.filter(x => x != null)), hi = Math.max(...s.filter(x => x != null)), n = s.length - 1, X = h => h / n * 330, Y = v => 72 - (v - lo) / Math.max(.01, hi - lo) * 48; let p = ''; const P = i => s[Math.max(0, Math.min(n, i))] ?? lo;
  for (let q = 0; q <= n * 4; q++) { const i = Math.floor(q / 4), t = q / 4 - i, a = P(i - 1), b = P(i), c = P(i + 1), d = P(i + 2), v = .5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t); p += (q ? 'L' : 'M') + X(q / 4).toFixed(1) + ' ' + Y(v).toFixed(1); }
  const w = band && Math.max(3, X(Math.min(n, band[1])) - X(band[0]));
  return `<svg width="100%" viewBox="0 0 330 ${label ? 118 : 100}" role="img" aria-label="${ev.map(e => (e.hi ? '만조 ' : '간조 ') + hm(e.h)).join(', ')}" style="display:block;margin-top:12px">${label ? `<rect x="${X(band[0])}" y="22" width="${w}" height="64" rx="4" fill="#ffd9a8"/>` : ''}<path d="${p}V86H0z" fill="#cfe6fb" fill-opacity=".75"/><path d="${p}" fill="none" stroke="#1c66ce" stroke-width="2.600"/>${!label && band ? `<path d="M${X(band[0])} 16V86" stroke="#dd362c" stroke-width="2"/>` : ''}<g font-size="12" font-weight="800" fill="#12354b" text-anchor="middle">${ev.map(e => `<text x="${Math.max(33, Math.min(297, X(e.h)))}" y="${e.hi ? 14 : 99}">${e.hi ? '만조' : '간조'} ${hm(e.h)}</text>`).join('')}${label ? `<text x="${Math.max(26, Math.min(304, X(band[0]) + w / 2))}" y="115" fill="#a83c05">${label}</text>` : ''}</g></svg>`;
}
/* 물때(서해·남해에서 흔히 쓰는 7물때식): 음력 1일 = 7물 */
function mul(d) { let l; try { l = +new Intl.DateTimeFormat('en-u-ca-dangi', { day: 'numeric' }).format(d).replace(/\D/g, ''); } catch (_) {} if (!l || l > 30) l = Math.floor(((d / 864e5 - 20595.036) % 29.530588 + 29.530588) % 29.530588) + 1; const m = (l + 6) % 15; return m === 14 ? '조금' : m === 0 ? '무시' : m + '물'; }
/* 예보 모델: KR-WIND 와 같은 7가지. 켠 것들의 평균이 종합평균이다 */
const MD = [['gfs_seamless', 'GFS', '미국'], ['ecmwf_ifs025', 'ECMWF', '유럽'], ['icon_seamless', 'ICON', '독일'], ['jma_seamless', 'JMA', '일본'], ['ukmo_seamless', 'UKMO', '영국'], ['gem_seamless', 'GEM', '캐나다'], ['meteofrance_seamless', 'Météo-FR', '프랑스']];
/* 예보마다 짧은 설명. km 는 예보를 계산하는 칸의 크기다. 일본 예보의 촘촘한 칸은 한국·일본 둘레에만 있다 */
const MDTX = { avg: '켜 둔 예보들의 평균이라 한쪽으로 덜 치우쳐요', gfs_seamless: '13km · 어디서나 무난하게 보는 기본 예보', ecmwf_ifs025: '25km · 며칠 뒤까지 잘 맞는 편', icon_seamless: '11km · 돌풍과 바람 변화에 민감해요', jma_seamless: '5km · 남해·동해 바다 바람에 강해요', ukmo_seamless: '10km · 바다를 촘촘하게 봐요', gem_seamless: '15km · 다른 예보와 견줘 볼 때', meteofrance_seamless: '며칠 앞을 다른 예보와 견줘 볼 때' };
const mdName = k => k === 'avg' ? '종합평균' : (MD.find(m => m[0] === k) || [0, k])[1];
const mdOn = () => { const L = (ls.get('wl_models') || ['avg', 'gfs_seamless', 'ecmwf_ifs025', 'icon_seamless', 'jma_seamless']).filter(k => k === 'avg' || MD.some(m => m[0] === k)); return L.length ? L : ['avg']; };
const mdMain = () => { const m = ls.get('wl_main', 'avg'), L = mdOn(); return L.includes(m) ? m : L[0]; };
const mdReal = () => { const L = mdOn().filter(k => k !== 'avg'); return L.length ? L : MD.map(m => m[0]); };
/* 기록에 붙는 그날 예보도 같은 예보로 저장되게 앱에 알려 둔다 */
const mdTell = () => call('fcModels', { ids: mdMain() === 'avg' ? mdReal() : [mdMain()], name: mdName(mdMain()) });
const VARS = { w: 'wind_speed_10m', g: 'wind_gusts_10m', d: 'wind_direction_10m', t: 'temperature_2m', p: 'precipitation' };
const wx = {}, WXMIN = 20; // 받은 지 이만큼(분) 지나면 저절로 새로 받는다
async function weather(p, force) {
  const k = p.name, now = Date.now(); if (!force && wx[k] && now - wx[k].at < WXMIN * 6e4) return wx[k]; const q = `latitude=${p.lat}&longitude=${p.lon}&timezone=auto`;
  try {
    const [a, b] = await Promise.all([fetch(`https://api.open-meteo.com/v1/forecast?${q}&forecast_days=10&wind_speed_unit=ms&models=${MD.map(m => m[0]).join(',')}&hourly=${Object.values(VARS).join(',')}`).then(r => { if (!r.ok) throw 0; return r.json(); }), fetch(`https://marine-api.open-meteo.com/v1/marine?${q}&forecast_days=8&hourly=sea_level_height_msl,wave_height`).then(r => r.ok ? r.json() : null).catch(() => null)]);
    const h = a.hourly, o = { at: now, off: a.utc_offset_seconds || 0, zone: a.timezone || '', time: h.time, m: {}, sea: b && b.hourly ? b.hourly.sea_level_height_msl : null, wave: b && b.hourly ? b.hourly.wave_height : null };
    for (const [id] of MD) { const r = {}; for (const v in VARS) r[v] = h[VARS[v] + '_' + id] || []; if (r.w.some(x => x != null)) o.m[id] = r; }
    if (!Object.keys(o.m).length) throw 0; wx[k] = o; ls.set('wl_wx2', { k, o }); return o;
  } catch (_) { const c = ls.get('wl_wx2'); return c && c.k === k ? { ...c.o, old: 1 } : null; }
}
/* 켠 예보들의 평균. 방향은 숫자가 아니라 화살표끼리 평균 낸다 (350도와 10도의 평균은 0도) */
function mdRows(w, k) {
  if (k !== 'avg') return w.m[k] || null; const L = mdReal().map(i => w.m[i]).filter(Boolean); if (!L.length) return null; const o = { n: L.length };
  for (const v in VARS) o[v] = w.time.map((_, i) => { const x = L.map(m => m[v][i]).filter(z => z != null); if (!x.length) return null; if (v !== 'd') return x.reduce((a, b) => a + b, 0) / x.length; let sx = 0, sy = 0; for (const z of x) { sx += Math.sin(z * D2R); sy += Math.cos(z * D2R); } return (Math.atan2(sx, sy) / D2R + 360) % 360; });
  return o;
}
const favs = () => ls.get('wl_fav', ['광양 풍해인', '고성 당항포 클럽']);
let spotNow = null, dayNow = 0;
/* 보던 날짜와 자리를 그대로 두고 예보만 새로 받는다 */
async function wxFresh(p, quiet) {
  const b = $('[data-re]'), old = wx[p.name]; if (!quiet && old && Date.now() - old.at < 6e4) return toast('방금 받은 예보예요'); if (b) { b.disabled = true; b.classList.add('run'); }
  const w = await weather(p, 1), v = $('#view'), g = $('#wg'); if (tab !== 'wind' || !g || stack.length && quiet) return; if (b) { b.disabled = false; b.classList.remove('run'); } if (!w || w.old) return quiet || toast('인터넷 연결을 확인해 주세요');
  const y = v.scrollTop, x = g.scrollLeft, o = !!$('details.info[open]'), h = $('#wb').offsetHeight; $('#wb').style.minHeight = h + 'px'; await P.wind(1); if (tab !== 'wind' || !$('#wg')) return; if (o && $('details.info')) $('details.info').open = true; $('#wg').scrollLeft = x; v.scrollTop = y; if (!quiet) toast('새 예보를 받았어요');
}
P.wind = async keep => {
  const A = favs(), S = spots(), F = A.filter(n => S.some(x => x.name === n)); if (spotNow && !place(spotNow)) spotNow = null; const name = spotNow || base().name, p = place(name), near = n => { const q = place(n); return q && !q.pin && (q.country === base().country || q.own); };
  // 줄 순서는 늘 같다: 지금 타는 곳 → 즐겨찾기 → 최근에 본 곳. 무엇을 눌러도 사라지지 않는다
  const L = [...new Set([...(p.pin ? [name] : []), base().name, ...F, ...ls.get('wl_recent', []).filter(near), name, ...(base().country !== '한국' ? S.map(x => x.name).slice(0, 5) : [])])], fv = A.includes(name);
  clearInterval(timer); timer = setInterval(() => { if (!document.hidden && !stack.length && $('#sheet').hidden && (!wx[name] || Date.now() - wx[name].at >= WXMIN * 6e4)) wxFresh(p, 1); }, 6e4);
  const head = `<div class="top"><h1>바람·물때</h1><div class="row" style="gap:7px"><a class="web" href="https://kr-wind-seven.vercel.app" aria-label="KR-WIND 웹사이트 열기">KR-WIND ↗</a><button class="round" data-fav aria-label="${fv ? '즐겨찾기 빼기' : '즐겨찾기 넣기'}">${ic('star', fv ? 'style="fill:#ffcf33;stroke:#8a6200"' : '')}</button><button class="round" data-find aria-label="스팟 찾기">${ic('find')}</button></div></div><div class="chips" style="padding-bottom:8px">${mine().map(k => `<button class="chip sm w ${k === C.lastSport ? 'on' : ''}" data-sp="${k}" aria-pressed="${k === C.lastSport}">${esc(sport(k).name)}</button>`).join('')}<button class="chip sm w" data-mysp>＋ 종목</button></div><div class="chips"><button class="chip loc" data-base aria-label="지금 타는 곳 바꾸기">📍 지역 ▾</button>${L.map(n => `<button class="chip ${n === name ? 'on' : ''}" data-spot="${esc(n)}">${A.includes(n) ? '★ ' : ''}${esc(short(n))}</button>`).join('')}</div>`;
  if (!keep) $('#view').innerHTML = head + '<div class="pad" style="padding-top:12px" id="wb"><div class="card empty">예보를 받아 오는 중</div></div>';
  $('[data-fav]').onclick = () => { if (p.pin) return saveOwn(p.lat, p.lon); ls.set('wl_fav', fv ? A.filter(n => n !== name) : [...A, name]); spotNow = name; P.wind(); }; $('[data-find]').onclick = findSpot; $$('[data-spot]').forEach(b => b.onclick = () => { see(b.dataset.spot); P.wind(); }); { const o = $('.chip[data-spot].on'); if (o) o.parentNode.scrollLeft = Math.max(0, o.offsetLeft - 110); }
  const w = await weather(p); if (tab !== 'wind' || !$('#wb') || (spotNow || name) !== name) return; if (!w) { $('#wb').innerHTML = '<div class="card empty"><b>예보를 받지 못했어요</b>인터넷 연결을 확인해 주세요<br><br><button class="btn main" data-tab="wind">다시 하기</button></div>'; return; }
  const u = new Date(Date.now() + w.off * 1000), n = new Date(u.getUTCFullYear(), u.getUTCMonth(), u.getUTCDate(), u.getUTCHours(), u.getUTCMinutes()), iso = `${n.getFullYear()}-${String(n.getMonth() + 1).padStart(2, '0')}-${String(n.getDate()).padStart(2, '0')}T${String(n.getHours()).padStart(2, '0')}:00`, i0 = Math.max(0, w.time.indexOf(iso)), kt = () => ls.get('wl_wunit', 'ms') === 'kt', V = v => v == null ? '-' : kt() ? Math.round(v * 1.944) : v.toFixed(1), UN = () => kt() ? 'kt' : 'm/s';
  const dayOf = i => Math.floor(i / 24), dn = (d, long) => { const x = new Date(w.time[d * 24]); return d || long ? `${x.getDate()}일 ${'일월화수목금토'[x.getDay()]}` : '오늘'; };
  const top = () => { // 위쪽 요약과 물때: 고른 날과 대표 예보를 따른다
    const M = mdRows(w, mdMain()) || Object.values(w.m)[0], b = dayNow * 24, dt = new Date(w.time[b]); let best = null, run = null, gone = 0; for (let h = 7; h <= 19; h++) { const v = M.w[b + h], g = M.g[b + h], fine = v != null && v >= 5.5 && v <= 13 && (g == null || g <= 17), ok = fine && (dayNow || h >= n.getHours()); if (fine && !ok) gone++; if (ok) { run = run ? [run[0], h] : [h, h]; if (!best || run[1] - run[0] > best[1] - best[0]) best = [...run]; } else run = null; }
    const good = best && best[1] > best[0], most = Math.max(...M.w.slice(b + 7, b + 20), ...M.g.slice(b + 7, b + 20)), txt = h => h < 12 ? `아침 ${h}시` : h === 12 ? '낮 12시' : h < 18 ? `낮 ${h - 12}시` : `저녁 ${h - 12}시`, sea = w.sea && w.sea.slice(b, b + 24), ev = sea && sea.length > 20 ? tides(sea) : [], i = dayNow ? b + 12 : i0, none = M.w[b + 12] == null;
    const msg = none ? ['이 예보는 여기까지만 나와요', '#d5e2ea', '#12354b'] : good ? [`${txt(best[0])}~${txt(best[1])} 바람이 좋아요`, '#1df229', '#0c2a14'] : most > 17 ? ['바람이 아주 세요. 조심하세요', '#ffb06b', '#3d1c00'] : gone > 1 ? ['오늘 좋은 바람은 지나갔어요', '#d5e2ea', '#12354b'] : ['바람이 약한 날이에요', '#d5e2ea', '#12354b'];
    $('#ws').innerHTML = `<div class="wxt"><span class="f"><b>${w.old ? '인터넷이 없어 ' : ''}${clock(w.at)}에 받은 예보</b><br>${WXMIN}분마다 자동으로 새로 받아요</span><button data-re aria-label="예보 새로 고침">${ic('re')}새로 고침</button></div><div class="row" style="align-items:center"><div class="f"><div style="font-size:13px;font-weight:700;color:#c4d6e2">${dayNow ? dn(dayNow) + ' 낮 12시' : '지금'}${M.d[i] == null ? '' : ' · ' + dirName(M.d[i])} · ${esc(mdName(mdMain()))}</div><div style="font-size:42px;line-height:1.1;font-weight:900">${V(M.w[i])}<span style="font-size:17px"> ${UN()}</span></div></div>${M.d[i] == null ? '' : arrow(M.d[i], 46, '#2ee6c5')}</div><div style="margin-top:8px;padding:9px 12px;border-radius:12px;background:${msg[1]};color:${msg[2]};font-size:16px;font-weight:900">${msg[0]}</div>`;
    $('[data-re]').onclick = () => wxFresh(p);
    $('#wd').innerHTML = ev.length ? `<div class="sb"><h2 style="font-size:16px;font-weight:800">${dn(dayNow, 1)} 물때 <span style="color:var(--teal2)">${mul(dt)}</span></h2><span class="g" style="font-size:14px;font-weight:700">${dayNow ? '' : '지금 ' + (w.sea[i0 + 1] > w.sea[i0] ? '들물' : '날물')}</span></div>${tideSvg(sea, ev, dayNow ? null : [n.getHours() + n.getMinutes() / 60])}` : `<b>${dn(dayNow, 1)} 물때 ${mul(dt)}</b><p class="g">${w.sea && w.sea.some(x => x != null) ? '만조·간조 시각은 며칠 앞까지만 나와요' : '이 자리에서는 바다 자료가 없어요. 바다 쪽을 찍으면 물때가 나와요'}</p>`;
    $$('#wdays [data-d]').forEach(x => { const on = +x.dataset.d === dayNow; x.classList.toggle('on', on); if (on) { const P = x.parentNode; P.scrollLeft = x.offsetLeft - P.offsetLeft - 60; } });
  };
  const draw = keep => {
    const old = keep && $('#wg') ? $('#wg').scrollLeft : null, step = ls.get('wl_step', 2), night = ls.get('wl_night', 0), on = mdOn(), main = mdMain(), cols = [], last = Math.min(w.time.length, 240);
    for (let i = 0; i < last; i++) { const h = i % 24; if ((night || (h >= 6 && h <= 20)) && h % step === 0) cols.push(i); }
    const cls = (i, j) => (j && dayOf(cols[j - 1]) !== dayOf(i) ? 'ds' : ''), row = (l, f, bg) => `<tr><th class="s">${l}</th>${cols.map((i, j) => `<td class="${cls(i, j)}" ${bg ? `style="background:${bg(i)}"` : ''}>${f(i)}</td>`).join('')}</tr>`;
    const spans = []; cols.forEach(i => { const d = dayOf(i); if (spans.length && spans[spans.length - 1][0] === d) spans[spans.length - 1][1]++; else spans.push([d, 1]); });
    const tb = t => t == null ? '#fff' : t > 24 ? '#ffd9b8' : t > 15 ? '#fff1cc' : t > 7 ? '#e0f2fe' : t > 3 ? '#bae6fd' : '#93c5fd', order = [main, ...['avg', ...MD.map(m => m[0])].filter(k => k !== main && on.includes(k))];
    const block = k => { const M = mdRows(w, k), sub = k === 'avg' ? (M ? M.n + '개 평균' : '') : MD.find(m => m[0] === k)[2], tx = k === 'jma_seamless' && !['한국', '일본'].includes(p.country) && !p.own && !p.pin ? '아시아 바다를 볼 때 견줘 보기 좋아요' : MDTX[k]; return `<tr class="mh"><td colspan="${cols.length + 1}"><button data-star="${k}" aria-pressed="${k === main}" aria-label="${esc(mdName(k))} 대표 예보로">${ic('star', k === main ? 'style="width:18px;height:18px;fill:#ffcf33;stroke:#8a6200"' : 'style="width:18px;height:18px;stroke:#7c8b98"')}<b>${esc(mdName(k))}</b><span>${sub}${k === main ? ' · 대표' : ''} · ${UN()}</span><em>${tx}</em></button></td></tr>` + (k !== main && M ? `<tr class="hr"><th class="s">시간</th>${cols.map((i, j) => `<td class="${cls(i, j)}">${i % 24}시</td>`).join('')}</tr>` : '') + (M ? row('바람', i => V(M.w[i]), i => M.w[i] == null ? '#fff' : wcol(M.w[i])) + (M.g.some(x => x != null) ? row('돌풍', i => V(M.g[i]), i => M.g[i] == null ? '#fff' : wcol(M.g[i])) : '') + row('방향', i => M.d[i] == null ? '-' : arrow(M.d[i], 15)) + (k === main ? row('기온', i => M.t[i] == null ? '-' : Math.round(M.t[i]) + '°', i => tb(M.t[i])) + row('비 mm', i => M.p[i] >= .1 ? M.p[i].toFixed(1) : '', i => M.p[i] >= .1 ? '#c7d2fe' : '#fff') + (w.wave && w.wave.some(x => x != null) ? row('파도 m', i => w.wave[i] == null ? '-' : w.wave[i].toFixed(1)) : '') : '') : `<tr><th class="s"></th><td colspan="${cols.length}" style="text-align:left;padding-left:8px">이곳은 이 예보가 없어요</td></tr>`); };
    $('#wt2').innerHTML = `<div id="wg" class="wg"><table><thead><tr><th class="s">날짜</th>${spans.map(x => `<th colspan="${x[1]}" class="dh ${x[0] ? 'ds' : ''}"><span>${dn(x[0])}</span></th>`).join('')}</tr><tr><th class="s">시간</th>${cols.map((i, j) => `<th class="h ${cls(i, j)} ${i === i0 || (j + 1 < cols.length && i < i0 && cols[j + 1] > i0) ? 'now' : ''}">${i % 24}시</th>`).join('')}</tr></thead><tbody>${order.map(block).join('')}</tbody></table></div>`;
    $('#wm').innerHTML = [['avg', '⚡ 종합평균'], ...MD.map(m => [m[0], m[1]])].map(m => `<button class="chip sm ${on.includes(m[0]) ? 'on' : ''}" data-md="${m[0]}" aria-pressed="${on.includes(m[0])}">${on.includes(m[0]) ? '✓ ' : ''}${esc(m[1])}</button>`).join('');
    $('#wo').innerHTML = [1, 2, 3].map(x => `<button class="chip sm ${x === step ? 'on' : ''}" data-st="${x}">${x}시간</button>`).join('') + `<button class="chip sm ${night ? 'on' : ''}" data-ni aria-pressed="${!!night}">24시간 보기</button><button class="chip sm" data-un>${kt() ? 'kt → m/s' : 'm/s → kt'}</button>`;
    const g = $('#wg'), cw = () => { const c = $('thead th.h', g); return c ? c.offsetWidth : 38; }, first = d => cols.findIndex(i => dayOf(i) === d); let quiet = 0;
    const to = (d, now) => { quiet = Date.now() + 700; const j = !d ? Math.max(0, cols.findIndex(i => i >= i0) - 1) : first(d); g.scrollTo({ left: Math.max(0, j) * cw(), behavior: now ? 'instant' : 'smooth' }); };
    if (old != null) { quiet = Date.now() + 300; g.scrollLeft = old; } else to(dayNow, 1);
    // 표를 옆으로 밀면 위쪽 날짜와 물때도 따라간다
    g.onscroll = () => { if (Date.now() < quiet || !g.isConnected || !g.offsetWidth) return; const d = dayOf(cols[Math.min(cols.length - 1, Math.round(g.scrollLeft / cw() + .3))]); if (d !== dayNow) { dayNow = d; top(); } };
    $$('[data-d]', $('#wdays')).forEach(x => x.onclick = () => { dayNow = +x.dataset.d; top(); to(dayNow); });
    $$('[data-md]').forEach(x => x.onclick = () => { const k = x.dataset.md, L = mdOn(), N = L.includes(k) ? L.filter(z => z !== k) : [...L, k]; if (!N.length) return toast('예보를 하나는 켜 두어야 해요'); ls.set('wl_models', N); mdTell(); const y = $('#wm').scrollLeft; draw(1); $('#wm').scrollLeft = y; top(); });
    $$('[data-star]').forEach(x => x.onclick = () => { ls.set('wl_main', x.dataset.star); mdTell(); draw(1); top(); toast(`대표 예보: ${mdName(x.dataset.star)}`); });
    $$('[data-st]').forEach(x => x.onclick = () => { ls.set('wl_step', +x.dataset.st); draw(); }); $('[data-ni]').onclick = () => { ls.set('wl_night', night ? 0 : 1); draw(); }; $('[data-un]').onclick = () => { ls.set('wl_wunit', kt() ? 'ms' : 'kt'); draw(1); top(); };
  };
  const own = p.pin ? `<section class="card p"><b>${esc(PIN)}</b><div class="g">${p.lat.toFixed(3)}, ${p.lon.toFixed(3)} · ${esc(p.region)}</div><div class="row" style="margin-top:10px"><button class="btn teal" data-keep style="min-height:44px">내 장소로 저장</button><button class="btn soft" data-rep style="min-height:44px">등록 요청</button></div></section>` : p.own ? `<div class="sb" style="padding:0 4px"><span class="g">내 장소 · ${esc(p.region)}</span><button class="link" data-drop style="padding:0;color:#b8262d">지우기</button></div>` : '';
  $('#wb').innerHTML = own + `<section class="card" id="ws" style="background:var(--navy);color:#fff;padding:13px 16px"></section>${infoOf(p) ? `<details class="card info"><summary><span class="f"><b>${infoLbl(p)[1]}</b> ${windChips(infoOf(p).wind || '')}</span><span class="more">${p.club ? '클럽' : '스팟'} 정보</span></summary><div class="in">${infoRows(p, 1)}</div></details>` : ''}<div class="chips" id="wdays" style="margin:0 -14px">${Array.from({ length: Math.min(10, Math.floor(w.time.length / 24)) }, (_, k) => `<button class="chip" data-d="${k}">${dn(k)}</button>`).join('')}</div>
<section class="card" style="padding:12px 0 10px;overflow:hidden"><div class="chips" id="wm" style="padding:0 12px 8px"></div><div class="chips" id="wo" style="padding:0 12px 10px"></div><div id="wt2"></div><p class="g" style="padding:8px 14px 0">옆으로 밀면 다음 날이 나와요. ☆을 누르면 그 예보가 맨 위로 와요. km는 예보를 계산하는 칸의 크기라 작을수록 자세해요</p></section><section class="card p" id="wd"></section>
<div class="g" style="text-align:center">날씨 자료 Open-Meteo${w.off !== 32400 ? '<br>시간은 모두 <b>그곳 시각</b>이에요 (한국보다 ' + Math.abs(9 - w.off / 3600) + '시간 ' + (w.off < 32400 ? '느려요' : '빨라요') + ')' : ''}<br>물때 시각은 어림값이라 항해에 쓰면 안 돼요</div>`;
  draw(); top(); if (p.pin) { $('[data-keep]').onclick = () => saveOwn(p.lat, p.lon); $('[data-rep]').onclick = () => report(p.lat, p.lon); } if (p.own) $('[data-drop]').onclick = () => dropOwn(p.name);
};
/* 지도와 같은 표시: 남색 깃발 = 클럽, 청록 점 = 스팟, 주황 = 내 장소 */
const mark = p => p.club ? '<i class="mk c" aria-hidden="true"><svg viewBox="0 0 24 24"><path d="M8 19V5l10 3.500L10 12v7z" fill="#ffcf33"/></svg></i>' : `<i class="mk ${p.own ? 'o' : 's'}" aria-hidden="true"></i>`;
const kindOf = p => p.own ? '내 장소' : p.club ? '클럽' : '스팟';
function findSpot() {
  let kind = ''; const d = sheet(`<div class="h2">${base().country === '한국' ? esc(sport(C.lastSport).name) : esc(base().country)} 클럽·스팟 찾기</div><input class="t" placeholder="이름이나 지역 (예: 통영, 제주)" aria-label="이름이나 지역으로 찾기"><div class="row"><button class="btn" data-pickm style="min-height:46px;font-size:14px;color:var(--teal2)">＋ 지도에서 찍기</button><button class="btn" data-base style="min-height:46px;font-size:14px">다른 지역 ›</button></div><div class="chips" id="fk" style="padding:0"></div><div id="fl"></div>`);
  const f = () => {
    const q = $('input', d).value.trim(), L = q ? C.places.filter(p => !p.pin && (p.name.includes(q) || !/ 근처$/.test(p.region) && p.region.includes(q))).sort((a, b) => b.name.includes(q) - a.name.includes(q) || far(a) - far(b)) : spots(), K = ['클럽', '스팟', '내 장소'].map(k => [k, L.filter(p => kindOf(p) === k)]);
    if (kind && !K.find(k => k[0] === kind)[1].length) kind = '';
    $('#fk', d).innerHTML = [['', L], ...K].filter(k => !k[0] || k[1].length).map(([k, l]) => `<button class="chip ${k === kind ? 'on' : ''}" data-k="${k}" aria-pressed="${k === kind}">${k ? mark(l[0]) : ''}${k || '전체'} ${l.length}</button>`).join('');
    $('#fl', d).innerHTML = K.filter(k => k[1].length && (!kind || k[0] === kind)).map(([k, l]) => `<div class="fh">${k}</div><div class="card">${l.map(p => `<button class="li" data-n="${esc(p.name)}">${mark(p)}<span class="f"><b>${esc(p.name)}</b><br><span class="g">${esc(p.region)} · ${p.sports.split(' ').map(s => ({ windsurf: '윈드', sup: 'SUP', surf: '서핑' }[s] || '')).filter(Boolean).join('·')}</span></span>${favs().includes(p.name) ? '<span class="val" aria-label="즐겨찾기">★</span>' : ''}</button>`).join('')}</div>`).join('') || '<div class="empty">찾는 곳이 없어요</div>';
    $$('[data-k]', d).forEach(b => b.onclick = () => { kind = b.dataset.k; f(); }); $$('[data-n]', d).forEach(b => b.onclick = () => { see(b.dataset.n); shut(); P.wind(); });
  };
  $('[data-base]', d).onclick = () => pickBase(); $('input', d).oninput = f; f(); $('[data-pickm]', d).onclick = () => { shut(); mapPick('지도에서 찍기', (a, o) => { pop(); pointSheet(a, o); }); };
}

/* ───────── 3 입수 중 ───────── */
const count = L => { const m = new Map(); L.forEach(x => { const k = x.spot || '다른 바다'; m.set(k, [...(m.get(k) || []), x]); }); return [...m].sort((a, b) => b[1].length - a[1].length); };
let liveK = ''; // 입수 중에서 고른 종목 (빈 값 = 전체)
P.live = () => {
  $('#view').innerHTML = `<div style="min-height:100%;display:flex;flex-direction:column"><div class="top"><h1>입수 중</h1><span class="g f" id="lw" style="font-size:13px;font-weight:700">확인하는 중</span>${baseBtn()}</div><div class="chips" id="lc"></div><div class="map" id="lm" style="height:max(300px,46vh);margin-top:12px">${layers()}<button class="addp" data-addp>＋ 클럽·스팟 등록</button></div><section style="position:relative;flex:1;margin-top:-20px;background:#fff;border-radius:24px 24px 0 0;box-shadow:0 -4px 16px rgba(16,24,40,.1);display:flex;flex-direction:column"><h2 id="lh" style="padding:15px 16px 11px;font-size:18px;font-weight:900">&nbsp;</h2><div id="ll" class="f"></div><div class="row" style="margin:12px 14px;padding:11px 14px;border-radius:16px;background:#e6f6f4"><div class="f" style="font-size:14px"><b>나도 보여 주기</b><br><span class="g">별명과 스팟 이름만 보여요</span></div>${sw(C.me.live, 'live', '나도 보여 주기')}</div></section></div>`;
  let L = null, hits = []; const vis = () => (L || []).filter(x => (!liveK || x.sport === liveK) && !blocked(x.nickname));
  const map = new TileMap($('#lm'), { label: '입수 중인 스팟 지도', pad: [44, 40, 40, 40], tap: (x, y) => { const h = hitAt(hits, x, y); if (h) return placeSheet(h.p, h.on); const o = map.org(), q = map.back(o[0] + x, o[1] + y, map.z); pointSheet(q[0], q[1]); }, draw(g, m) { hits = drawPlaces(g, m, { by: new Map(count(vis())), g: liveK && grp(liveK) });
  } }); maps.push(map); layTap($('#lm'), map); $('[data-addp]').onclick = () => report(null, null); let fitted = 0; const bs = base(), r0 = bs.country === '한국' ? .32 : .22; const [bla, blo] = spotAt(bs); map.fit([bla - r0, blo - r0 * 1.2, bla + r0, blo + r0 * 1.2]);
  const draw = () => {
    if (tab !== 'live' || !$('#lc')) return; const K = new Map(); for (const x of L || []) K.set(x.sport, (K.get(x.sport) || 0) + 1); if (liveK && L && !K.has(liveK)) liveK = ''; const y = $('#lc').scrollLeft; // 지금 타는 사람이 있는 종목만, 많은 순서로
    $('#lc').innerHTML = [['', L ? L.length : 0], ...[...K].sort((a, b) => b[1] - a[1])].map(([k, n]) => `<button class="chip ${k === liveK ? 'on' : ''}" data-g="${esc(k)}" aria-pressed="${k === liveK}">${k ? icon(k) + esc(sport(k).name) : '전체'}${L ? ' ' + n : ''}</button>`).join(''); $('#lc').scrollLeft = y; $$('[data-g]').forEach(b => b.onclick = () => { liveK = b.dataset.g; draw(); });
    const home = x => { const q = place(x.spot); return q && q.country === bs.country ? 0 : 1; }, v = vis().slice().sort((a, b) => home(a) - home(b)); $('#lh').innerHTML = !L ? '입수 중을 볼 수 없어요' : v.length ? `지금 <span style="color:var(--teal2)">${v.length}명</span>이 타고 있어요` : '지금은 아무도 안 타요'; $('#lw').textContent = L ? '방금 확인' : '인터넷 확인';
    $('#ll').innerHTML = v.map(x => { const t = Date.parse(x.started_at), m = Math.max(0, (Date.now() - t) / 6e4 | 0); return `<div class="row" ${FC.get(x.nickname) ? `data-lv="${esc(FC.get(x.nickname).pub)}" role="button" tabindex="0"` : ''} style="padding:10px 16px;border-top:1px solid var(--line)">${icon(x.sport)}<div class="f"><div class="ell" style="font-size:16px;font-weight:800">${x.sail_no ? `<span style="font-size:12px;color:#fff;background:var(--navy);border-radius:6px;padding:1px 7px">${esc(x.sail_no)}</span> ` : ''}${esc(x.nickname)}<span class="wb">${wornOf(x, 21)}</span></div><div class="g ell">${esc(sport(x.sport).name)}${x.spot ? ' · ' + esc(x.spot) : ''}</div></div><div style="text-align:right"><b style="font-size:16px;color:var(--teal2);white-space:nowrap">${m >= 60 ? (m / 60 | 0) + '시간 ' : ''}${m % 60}분</b><div class="g">${clock(t)} 입수</div></div></div>`; }).join('') || `<div class="empty">${L ? '첫 번째로 들어가 볼까요?' : '인터넷 연결을 확인해 주세요'}</div>`; $$('[data-lv]').forEach(b => { b.onclick = () => riderPage(b.dataset.lv); b.onkeydown = e => { if (e.key === 'Enter') b.click(); }; });
    const on = C.places.filter(p => p.country === bs.country && far(p) < 25e4 && v.some(x => x.spot === p.name)); if (on.length && !on.includes(bs)) on.push(bs); if (on.length && !fitted) { fitted = 1; const a = on.map(p => spotAt(p)[0]), o = on.map(p => spotAt(p)[1]); map.fit([Math.min(...a) - .12, Math.min(...o) - .16, Math.max(...a) + .12, Math.max(...o) + .16]); } map.paint();
  };
  const load = async () => { if (document.hidden) return; L = await open_('live_now'); draw(); if (L && L.length) { await loadFaces(L); draw(); } }; load(); timer = setInterval(load, 60000);
};
const pill = (g, x, y, w, h) => { const r = h / 2; g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath(); };
const sw = (on, k, l) => `<button class="sw ${on ? 'on' : ''}" role="switch" aria-checked="${!!on}" aria-label="${l}" data-sw="${k}"><i></i></button>`;
async function flip(k) { if (!C.me.asked) await askPublic(); else C.me = await call('share', { live: k === 'live' ? !C.me.live : C.me.live, rank: k === 'rank' ? !C.me.rank : C.me.rank }); go(tab); }

/* ───────── 4 랭킹 ───────── */
let rk = { by: 'distance', per: 'month' };
P.rank = async () => {
  const mon = new Date().getMonth() + 1 + '월', V = rk.by === 'speed' ? x => spd(x.best_kmh / 1.852) + ' ' + U() : x => (+x.km).toFixed(1) + ' km', num = rk.by === 'speed' ? x => +x.best_kmh : x => +x.km;
  $('#view').innerHTML = `<div class="top"><h1>랭킹</h1></div><div class="pad" style="gap:10px"><div class="seg">${[['distance', '거리왕'], ['speed', '스피드왕'], ['club', '클럽 대항']].map(x => `<button data-by="${x[0]}" class="${x[0] === rk.by ? 'on' : ''}">${x[1]}</button>`).join('')}</div><div class="chips" style="margin:0 -14px">${[['today', '오늘'], ['week', '이번 주'], ['month', mon], ['all', '전체']].map(x => `<button data-per="${x[0]}" class="chip ${x[0] === rk.per ? 'on' : ''}">${x[1]}</button>`).join('')}</div><div id="rl" style="display:flex;flex-direction:column;gap:10px"><div class="card empty">랭킹을 보는 중</div></div></div>`;
  $$('[data-by]').forEach(b => b.onclick = () => { rk.by = b.dataset.by; P.rank(); }); $$('[data-per]').forEach(b => b.onclick = () => { rk.per = b.dataset.per; P.rank(); });
  const key = rk.by + rk.per, club = rk.by === 'club', L = await open_(club ? 'club_ranking' : 'ranking', club ? { p_period: rk.per } : { p_period: rk.per, p_by: rk.by }); if (tab !== 'rank' || key !== rk.by + rk.per || !$('#rl')) return;
  if (!L) { $('#rl').innerHTML = '<div class="card empty"><b>랭킹을 볼 수 없어요</b>인터넷 연결을 확인해 주세요</div>'; return; } if (!L.length) { $('#rl').innerHTML = `${rk.by === 'speed' ? tenPill : ''}<div class="card empty"><b>아직 아무도 없어요</b>첫 번째 주인공이 되어 보세요!</div>${rk.by === 'speed' ? tenNote : ''}${join()}`; return; }
  const nm = x => club ? clubBits(x.club)[0] : nameOf(x), sub = x => club ? (clubBits(x.club)[1] ? `${clubBits(x.club)[1]} · ${x.riders}명` : `${x.riders}명 · ${x.sessions}번`) : x.club ? clubBits(x.club)[0] : '', mine = x => club ? C.me.club && x.club === C.me.club : C.me.rank && C.me.nick && x.nickname === C.me.nick, top = Math.max(...L.map(num));
  const fast = rk.by === 'speed', tap = x => club || fast && x.top_kmh || FC.get(x.nickname) ? `data-rk="${L.indexOf(x)}" role="button" tabindex="0"` : '';
  const seat = x => x && { rank: x.rank, name: esc(nm(x)), sub: esc(sub(x)), val: V(x).split(' ')[0], unit: V(x).split(' ')[1], char: club || blocked(x.nickname) ? '' : AV.get(x.nickname.toLowerCase()), worn: club ? '' : wornOf(x, 20), tap: tap(x) };
  const i = L.findIndex(mine), row = x => `<div class="row" ${tap(x)} style="padding:10px 14px;border-radius:16px;background:${mine(x) ? '#dff4f3;box-shadow:inset 0 0 0 2px var(--teal)' : '#fff'}"><b style="width:26px;text-align:center;font-size:18px;color:var(--navy)">${x.rank}</b>${club ? '' : picOf(x, 40)}<div class="f"><div class="ell" style="font-size:16px;font-weight:800">${esc(nm(x))}${club ? '' : `<span class="wb">${wornOf(x, 21)}</span>`} <span class="g">${mine(x) && !club ? '나' : esc(sub(x))}</span></div><div class="bar"><i style="width:${top ? num(x) / top * 100 : 0}%"></i></div></div><div style="text-align:right;white-space:nowrap"><b style="font-size:16px;color:var(--blue)">${V(x)}</b>${fast && x.top_kmh ? `<div class="g" style="font-size:12px">최고 ${spd(x.top_kmh / 1.852)}</div>` : ''}</div></div>`;
  const draw = () => { $('#rl').innerHTML = `${fast ? tenPill : ''}${stage(L.slice(0, 3).map(seat))}${L.slice(3).map(row).join('')}${i > 2 && !club && num(L[2]) > num(L[i]) ? `<div style="text-align:center;font-size:14px;font-weight:700">3위까지 <b style="color:var(--org)">${fast ? ((L[2].best_kmh - L[i].best_kmh) / (C.unit === 'kmh' ? 1 : 1.852)).toFixed(1) + ' ' + U() : (L[2].km - L[i].km).toFixed(1) + ' km'}</b> 남았어요!</div>` : ''}${fast ? tenNote : ''}${join()}`;
  $$('[data-rk]').forEach(b => { b.onclick = () => { const x = L[b.dataset.rk]; if (club) return clubSheet(x.club); const f = FC.get(x.nickname); if (f) riderPage(f.pub, fast ? x : null); else rider(x); }; b.onkeydown = e => { if (e.key === 'Enter') b.click(); }; }); if (!club) fillPhotos($('#rl')); };
  draw(); if (!club) { await Promise.all([loadFaces(L), loadChars(L.slice(0, 3))]); if (tab === 'rank' && key === rk.by + rk.per && $('#rl')) draw(); }
};
const tenPill = '<div style="display:flex;align-items:center;gap:9px;padding:9px 13px;border-radius:14px;background:#dff4f3;color:#075e61;font-size:14px;font-weight:700"><b style="flex:none;padding:2px 9px;border-radius:10px;background:var(--teal2);color:#fff;font-weight:900">10초</b>가장 빨랐던 10초의 평균 속도로 겨뤄요</div>';
const tenNote = '<div class="g" style="text-align:center;font-size:14px;line-height:1.6;padding:4px 10px">10초 기록이 없는 예전 기록은 여기에 안 나와요<br>거리왕과 클럽 대항에는 그대로 있어요</div>';
/* 스피드왕에서 한 명을 누르면: 순위에 쓴 10초와 참고용 속도 */
function rider(x) {
  const v = k => x[k] == null ? '–' : spd(x[k] / 1.852), dt = x.day ? x.day.split('-').map(Number) : null, sp = C.sports.find(s => s.key === x.sport), line = [x.club ? clubBits(x.club)[0] : '', [dt ? `${dt[1]}월 ${dt[2]}일` : '', sp ? sp.name : ''].filter(Boolean).join(' ')].filter(Boolean).join(' · ');
  const d = sheet(`<div class="row"><b style="flex:none;width:46px;height:46px;border-radius:23px;background:#dfe5ed;color:var(--navy);font-size:22px;font-weight:900;display:flex;align-items:center;justify-content:center">${x.rank}</b><div class="f"><div class="h2 ell" style="font-size:20px">${esc(x.nickname)}</div><div class="g ell" style="font-size:14px">${esc(line)}</div></div></div><div class="card p" style="text-align:center;box-shadow:inset 0 0 0 2.5px var(--teal)"><div class="g" style="font-weight:800">10초 최고 · 순위에 쓰는 속도</div><b style="font-size:44px;line-height:1.2;font-weight:900;color:var(--teal2)">${v('best_kmh')}<small style="font-size:18px"> ${U()}</small></b></div><div class="g" style="font-weight:800">참고로 보는 속도</div><div class="t3">${[['5초', 'best5_kmh'], ['2초', 'best2_kmh'], ['최고 속도', 'top_kmh']].map(k => `<div class="tile" style="background:#fff"><div class="g">${k[0]}</div><b style="color:var(--navy)">${v(k[1])}<small> ${U()}</small></b></div>`).join('')}</div><p class="g" style="font-size:14px">최고 속도는 GPS가 잠깐 튀면 높게 나올 수 있어서 순위에는 안 써요</p><button class="btn main" data-n>닫기</button>`); $('[data-n]', d).onclick = shut;
}
const join = () => C.me.rank ? '' : `<div class="card p row"><div class="f"><b>나도 랭킹에 올리기</b><div class="g">거리·시간·속도만 올라가요</div></div>${sw(0, 'rank', '랭킹에 올리기')}</div>`;

/* ───────── 구글로 계속하기 ───────── */
const G_ICON = '<svg viewBox="0 0 48 48" width="20" height="20" aria-hidden="true" style="flex:none"><path fill="#EA4335" d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.56 13.22l7.98 6.19C12.43 13.72 17.74 9.5 24 9.5z"/><path fill="#4285F4" d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.78 7.18l7.73 6c4.51-4.18 7.09-10.36 7.09-17.65z"/><path fill="#FBBC05" d="M10.53 28.59c-.48-1.45-.76-2.99-.76-4.59s.27-3.14.76-4.59l-7.98-6.19C.92 16.46 0 20.12 0 24c0 3.88.92 7.54 2.56 10.78l7.97-6.19z"/><path fill="#34A853" d="M24 48c6.48 0 11.93-2.13 15.89-5.81l-7.73-6c-2.15 1.45-4.92 2.3-8.16 2.3-6.26 0-11.57-4.22-13.47-9.91l-7.98 6.19C6.51 42.62 14.62 48 24 48z"/></svg>';
function googleCard() {
  const m = C.me, btn = t => `<button class="gbtn" data-google>${G_ICON}<span>${t}</span></button>`;
  if (m.google && !m.lost) return `<section class="card p row gok">${G_ICON}<div class="f"><b>구글 연결됨</b><div class="g ell" style="font-size:14px">${esc(m.google)}</div></div><button class="mini" data-logout style="background:var(--bg);color:var(--navy)">로그아웃</button></section>`;
  if (!m.canGoogle) return '';
  if (m.lost) return `<section class="card p" style="display:flex;flex-direction:column;gap:11px;box-shadow:inset 0 0 0 2px #e9a90c"><div><b>구글 로그인이 풀렸어요</b><div class="g">다시 로그인하면 못 보낸 기록까지 올라가요. 폰 안의 기록은 그대로예요</div></div>${btn('Google로 다시 로그인')}<button class="link" data-logout style="padding:4px;font-size:14px">로그아웃하고 그냥 쓰기</button></section>`;
  return `<section class="card p" style="display:flex;flex-direction:column;gap:11px"><div><b>폰을 바꿔도 이어서 쓰기</b><div class="g">별명과 랭킹이 구글 계정에 묶여요. 지금 별명과 기록은 그대로예요</div></div>${btn('Google로 계속하기')}</section>`;
}
async function google(merge) {
  if (C.live && C.live.on) return toast('기록을 끝낸 뒤에 해 주세요');
  $$('[data-google]').forEach(b => b.disabled = true); const r = await call('google', { merge: !!merge }); $$('[data-google]').forEach(b => b.disabled = false);
  if (!r) return toast('잠시 뒤 다시 해 주세요'); if (r.ask) return mergeAsk(r.ask); if (r.error) return toast(r.error); if (r.stop) return;
  C.me = r; ls.set('wl_watch', 0); if (tab === 'me') P.me(); toast(r.how === 'back' ? `${r.nick || '내 정보'} 돌아왔어요!` : r.how === 'merged' ? '하나로 합쳤어요!' : '구글에 연결했어요!'); if (!r.asked) { await askPublic(); go(tab); } loadLook().then(() => { if (tab === 'me' && !stack.length && $('#sheet').hidden) go('me'); nameAsk(); wishChief(); });
}
/* 이 폰에도, 구글 계정에도 기록이 있을 때 */
function mergeAsk(q) {
  const box = (t, x, s) => `<div class="card p" style="flex:1;min-width:0;text-align:center"><div class="g" style="font-size:14px;font-weight:800">${t}</div><div class="ell" style="font-size:18px;font-weight:900">${esc(x.nickname)}</div><div class="g" style="font-size:14px">랭킹 기록 ${+x.n}개<br>${(+x.km).toFixed(1)} km</div>${s}</div>`;
  const d = sheet(`<div class="h2" style="font-size:20px">기록을 하나로 합칠까요?</div><p class="g" style="font-size:15px">이 구글 계정으로 쓰던 윈드로그가 이미 있어요</p><div class="row" style="gap:10px;align-items:stretch">${box('이 폰', q.phone, '')}${box('구글 계정', q.google, '')}</div><p class="g" style="font-size:15px">합치면 별명은 <b>${esc(q.google.nickname)}</b> 하나로 쓰고, 연결한 워치도 함께 와요. 다시 나눌 수는 없어요</p><button class="btn teal" data-y>합치기</button><button class="btn" data-n>취소 · 지금 그대로 쓰기</button>`, () => { if (!yes) call('googleNo'); }); let yes = 0;
  $('[data-y]', d).onclick = () => { yes = 1; shut(); toast('합치는 중'); google(1); }; $('[data-n]', d).onclick = shut;
}
async function logout(force) {
  if (C.live && C.live.on) return toast('기록을 끝낸 뒤에 해 주세요');
  if (!force && !await ask('구글에서 로그아웃할까요?', '이 폰 안의 기록은 그대로 남아요. 별명과 랭킹은 서버에 있다가 다시 로그인하면 돌아와요.', '로그아웃', 'main')) return;
  const r = await call('logout', { force: !!force }); if (!r) return toast('잠시 뒤 다시 해 주세요');
  if (r.error === 'queue') { if (await ask('아직 못 보낸 기록이 있어요', '지금 로그아웃하면 그 기록은 랭킹에 안 올라가요. 인터넷을 연결하고 다시 하면 올라가요. 폰 안의 기록은 지워지지 않아요.', '그래도 로그아웃', 'red')) logout(1); return; }
  if (r.error) return toast(r.error); C.me = r; C.look = null; C.club = null; ls.set('wl_club', null); ls.set('wl_look', null); ls.set('wl_watch', 0); go(tab); toast('로그아웃했어요');
}

/* ───────── 5 내 정보 ───────── */
let lookAt = 0;
P.me = () => {
  const m = C.me, n = m.nick || '별명 없음', li = (k, t, v, s = '') => `<button class="li" data-m="${k}"><span class="f"><b>${t}</b>${s ? `<br><span class="g">${s}</span>` : ''}</span><span class="val">${v} ›</span></button>`;
  $('#view').innerHTML = `<div class="top"><h1>내 정보</h1><button class="nbtn" data-m="news">${HORN}<span>공지 · 업데이트</span></button></div><div class="pad">${meCard()}${m.club ? googleCard() + clubRows(li) : clubRows(li) + googleCard()}
<section class="card">${li('pair', '갤럭시 워치', ls.get('wl_watch', 0) ? '연결됨' : '연결하기', '랭킹에서 워치와 폰을 한 사람으로')}${li('pull', '워치 기록 가져오기', '지금 가져오기', '기록을 끝내면 저절로 넘어와요')}<div class="li"><span class="f"><b>입수 중에 보여 주기</b><br><span class="g">별명·종목·스팟 이름</span></span>${sw(m.live, 'live', '입수 중에 보여 주기')}</div><div class="li"><span class="f"><b>랭킹에 올리기</b><br><span class="g">거리·시간·속도</span></span>${sw(m.rank, 'rank', '랭킹에 올리기')}</div></section>
<section class="card">${li('base', '지금 타는 곳', esc(short(base().name)))}${li('report', '클럽·스팟 등록', '요청하기')}${li('sports', '내 종목', mine().length + '개')}${li('gear', '내 장비', '등록 · 고치기')}${li('unit', '속도 단위', U())}${li('alert', '알림', '고르기', '바람 · 기록 · 배지')}${li('buzz', '새 최고 속도 진동', C.buzz === false ? '끔' : '켬', '기록 중에 최고 속도를 넘으면 떨려요')}${li('backup', '기록 백업', '파일로 저장', '기록 전부를 압축 파일 하나로')}${li('restore', '백업 불러오기', '파일 고르기', '있던 기록은 그대로 두고 없는 것만 더해요')}</section>
<section class="card">${li('guide', '사용설명서', '보기', '처음이면 여기부터 · 인터넷 없이도 보여요')}${blocks().length ? li('blocks', '차단한 사람', blocks().length + '명') : ''}${li('ask', '건의 · 문의하기', '보내기', '있으면 좋을 기능, 고장, 궁금한 점')}</section>${adminRow(li)}
${m.login ? `<button class="btn red" data-m="wipe">서버의 내 정보 지우기</button>` : ''}<div class="g" style="text-align:center">내 위치와 이동 경로는 서버로 보내지 않아요<br><a href="https://github.com/parkjunggyu123/krwind-wear/blob/main/docs/privacy.html" style="color:var(--teal2);display:inline-block;padding:8px">개인정보 안내</a> 버전 ${esc(C.version)}</div></div>`;
  newsDot(); if (Date.now() - newsAt > 6e5) loadNews();
  const F = { alert: alertPage, club: openClub, myclub, news, admin, badges: allBadges, deco: () => decorate(), char: charPage, blocks: blockList, edit: () => profile(), pair, pull: async () => { toast('워치를 찾는 중'); const x = await call('watchPull'); if (!x || x.error) return toast('잠시 뒤 다시 해 주세요'); if (x.n) return; toast(x.nodes ? '새 기록이 있으면 곧 넘어와요' : '워치가 안 보여요. 블루투스와 워치 앱을 확인해 주세요'); }, report: () => report(null, null), ask: askUs, guide, sports: () => mySports(), base: () => pickBase(), restore: () => call('restore'), gear: gearSports, buzz: async () => { C.buzz = C.buzz === false; await call('buzz', { on: C.buzz }); P.me(); }, unit: async () => { C.unit = C.unit === 'kmh' ? 'kts' : 'kmh'; await call('unit', { v: C.unit }); P.me(); }, backup: () => R.length ? call('backup') : toast('아직 저장할 기록이 없어요'), wipe: async () => { if (await ask('서버의 내 정보를 지울까요?', '별명과 랭킹에 올린 기록이 모두 지워져요. 연결한 워치에서 올린 것도 지워져요. 폰 안의 기록은 그대로예요.', '모두 지우기', 'red')) { const r = await call('wipe'); if (r.error) toast(r.error); else { C.me = r; C.look = null; C.club = null; ls.set('wl_club', null); ls.set('wl_look', null); ls.set('wl_watch', 0); toast('지웠어요'); } P.me(); } } };
  $$('[data-m]').forEach(b => b.onclick = F[b.dataset.m]); wireBadges($('#view')); fillPhotos($('#view'), 1); if (m.login) { refresh(); if (Date.now() - lookAt > 15000) { lookAt = Date.now(); const st = () => JSON.stringify([C.look, C.club]), was = st(); Promise.all([loadLook(), loadClub()]).then(() => { if (tab !== 'me' || stack.length || !$('#sheet').hidden) return; if (st() !== was) P.me(); cheer(); }); } }
};
async function refresh() { const r = await call('refresh'); if (r && r.lost && !C.me.lost) { C.me = r; if (!stack.length && $('#sheet').hidden && tab === 'me') go(tab); } if (!r || !r.ok) return; const w = r.devices > 1 ? 1 : 0, ch = w !== ls.get('wl_watch', 0) || r.nick !== C.me.nick; C.me = r; ls.set('wl_watch', w); if (ch && !stack.length && $('#sheet').hidden && (tab === 'me' || tab === 'home')) go(tab); }
function profile(v) {
  if (!C.me.asked) return askPublic().then(() => go(tab)); v = v || { nick: C.me.nick, sail: C.me.sail, club: C.me.club }; const [cn, cs] = clubBits(v.club || '');
  const d = sheet(`<div class="h2">내 정보 고치기</div><label class="g">별명 (12글자까지)<input class="t" id="p1" maxlength="12" value="${esc(v.nick)}"><span style="display:block;margin-top:6px;font-size:14px">30일에 한 번 바꿀 수 있어요. 바꾼 뒤 24시간 안에는 한 번 더 고칠 수 있어요.</span></label><label class="g">세일넘버 (없으면 비워 두세요)<input class="t" id="p2" maxlength="10" value="${esc(v.sail)}"></label><div class="g">클럽</div><button class="card li" data-club><span class="f"><b>${esc(cn) || '없음'}</b>${cs ? `<br><span class="g">${esc(cs)}</span>` : ''}</span><span class="val">바꾸기 ›</span></button><button class="btn main" data-ok>저장</button>`);
  const grab = () => { v.nick = $('#p1', d).value.trim(); v.sail = $('#p2', d).value.trim(); };
  $('[data-club]', d).onclick = () => { grab(); pickClub(v); };
  $('[data-ok]', d).onclick = async e => { const b = e.currentTarget; grab(); if (C.club && C.club.chief && C.club.club !== v.club && !await ask('소속 클럽을 바꿀까요?', `${esc(clubBits(C.club.club)[0])} 클럽장도 내려놓게 되고, 클럽 소개와 원정 문의 주소가 지워져요.`, '바꾸기', 'red')) return profile(v); b.disabled = true; const r = await call('profile', v); b.disabled = false; if (r.error) { if (/^별명은 .*바꿀 수/.test(r.error)) $('#p1', d).value = v.nick = C.me.nick; return toast(r.error); } C.me = r; if (v.club || v.solo) ls.set('wl_noclub', v.club ? null : 1); lookAt = 0; shut(); go(tab); toast('저장했어요'); };
}
/* 소속 클럽 고르기. up 이 있으면 그곳의 하위 클럽 */
function pickClub(v, up) {
  const back = v.back || profile;
  const d = sheet(`<div class="h2" style="font-size:20px">${up ? `${esc(up.split(' ')[0])} 어느 클럽이세요?` : '내 클럽'}</div><input class="t" placeholder="${up ? (subsOf(up).some(x => /호\)$/.test(x.name)) ? '번호나 이름 (예: 13, 돌핀)' : '클럽 이름') : '클럽 이름이나 지역'}" aria-label="클럽 찾기"><button class="btn" data-ask style="flex:none;min-height:46px;font-size:15px;color:var(--teal2)">＋ 우리 클럽이 없어요 · 추가 요청</button><section class="card" id="cl" style="flex:none"></section><button class="btn" data-n>돌아가기</button>`);
  const li = (k, n, t, s, no) => `<button class="li" data-${k}="${esc(n)}">${no == null ? '' : `<span class="no">${esc(no)}</span>`}<span class="f"><b>${esc(t)}</b><br><span class="g">${esc(s)}</span></span>${n === v.club ? '<span class="val">지금</span>' : k === 'p' ? '<span class="val">›</span>' : ''}</button>`;
  const nums = up && subsOf(up).some(x => /호\)$/.test(x.name)), sub = x => { const [n, h] = clubBits(x.name); return li('c', x.name, n, h, nums ? (/([\d·-]+)호$/.exec(h) || [0, '–'])[1] : null); };
  const top = c => { const p = place(c), S = subsOf(c), k = S.length > 1; return li(k ? 'p' : 'c', c, c, [p && p.region, k && '하위 클럽 고르기'].filter(Boolean).join(' · ')) + (S.length === 1 ? sub(S[0]) : ''); };   // 하위 클럽이 하나뿐이면 바로 아래에 보여 준다
  const hit = (c, q) => c.includes(q) || (place(c) || { region: '' }).region.includes(q), solo = x => x.parent && C.clubs.includes(x.parent) && subsOf(x.parent).length === 1;
  const f = () => { const q = $('input', d).value.trim(), L = up ? (q ? '' : li('c', up, '소속 클럽 없음', `${ro(up.split(' ')[0])}만 나와요`, nums ? '–' : null)) + subsOf(up).filter(x => x.name.includes(q)).map(sub).join('')
    : (q ? '' : li('c', '', '없음', '소속 클럽을 정하지 않아요')) + C.clubs.filter(c => hit(c, q)).map(top).join('') + ls.get('wl_subs', []).filter(x => q ? !(solo(x) && hit(x.parent, q)) && x.name.includes(q) && (!x.parent || clubBits(x.name)[0].includes(q)) : !x.parent).map(sub).join('');
    $('#cl', d).innerHTML = L || '<div class="empty"><b>찾는 클럽이 없어요</b>위의 추가 요청을 눌러 알려 주세요</div>'; $$('[data-c]', d).forEach(b => b.onclick = () => { v.club = b.dataset.c; v.solo = !v.club; back(v); }); $$('[data-p]', d).forEach(b => b.onclick = () => pickClub(v, b.dataset.p)); };
  $('input', d).oninput = f; $('[data-n]', d).onclick = () => up ? pickClub(v) : back(v); f();
  $('[data-ask]', d).onclick = () => { const q = $('input', d).value.trim(); if (!up) return report(null, null, { club: true, name: q }); const p = place(up); report(...spotAt(p), { edit: 1, sub: 1, club: true, name: up, sp: p.sports.split(' '), note: '하위 클럽 추가: ' + q }); };
}
function gearSports() { const d = sheet(`<div class="h2">어떤 종목의 장비인가요?</div><div class="sports">${C.sports.map(s => `<button data-s="${s.key}"><img src="/res/drawable/${s.icon}.png" alt="">${esc(s.name)}</button>`).join('')}</div>`); $$('[data-s]', d).forEach(b => b.onclick = async () => { if (!(await call('gearOf', { sport: b.dataset.s })).fields.length) return toast('이 종목은 적을 장비가 없어요'); gearEdit(b.dataset.s, gearSports); }); }
async function gearEdit(key, back) {
  const F = (await call('gearOf', { sport: key })).fields.filter(f => f.key !== 'angle'), d = sheet(`<div class="h2">${esc(sport(key).name)} 내 장비</div><p class="g">크기를 숫자로 넣어 두면 기록할 때 골라 쓸 수 있어요</p>${F.map(f => `<div class="card p"><b>${esc(f.label)}</b> <span class="g">${esc(f.unit)}</span><div style="display:flex;flex-wrap:wrap;gap:7px;margin:8px 0">${f.own.map(v => `<button class="chip" style="background:var(--bg)" data-del="${f.key}" data-v="${esc(v)}" aria-label="${esc(v)} 지우기">${esc(v)} ✕</button>`).join('')}</div><div class="row" style="gap:8px"><input class="t" inputmode="decimal" data-i="${f.key}" placeholder="${esc(f.ex)}" aria-label="${esc(f.label)} 크기">${f.key === 'board' ? '<input class="t" inputmode="decimal" data-w placeholder="폭 cm" aria-label="보드 폭">' : ''}<button class="btn main" style="width:76px;flex:none" data-add="${f.key}">추가</button></div></div>`).join('')}<button class="btn teal" data-ok>다 넣었어요</button>`, null);
  const typed = () => $$('input', d).map(i => i.value), redo = async skip => { const y = d.scrollTop, old = typed(); await gearEdit(key, back); $$('#sheet input').forEach((i, n) => { if (!skip || !skip.includes(n)) i.value = old[n] || ''; }); $('#sheet>div').scrollTop = y; };
  const inputs = $$('input', d), add = async f => { const w = f === 'board' ? $('[data-w]', d) : null, i = $(`[data-i="${f}"]`, d), num = i.value.trim(); if (!num) { toast('숫자를 먼저 넣어 주세요'); return false; } const r = await call('gearAdd', { sport: key, field: f, num, width: w ? w.value.trim() : '' }); if (r.error) { toast(`${F.find(x => x.key === f).label}: ${r.error}`); return false; } return [inputs.indexOf(i), inputs.indexOf(w)]; };
  const go1 = async f => { const n = await add(f); if (n) { await redo(n); toast('추가했어요'); } };
  $$('[data-add]', d).forEach(b => { b.onclick = () => go1(b.dataset.add); $$('input', b.parentNode).forEach(i => { i.enterKeyHint = 'done'; i.onkeydown = e => { if (e.key === 'Enter') { e.preventDefault(); i.blur(); go1(b.dataset.add); } }; }); });
  $$('[data-del]', d).forEach(b => b.onclick = async () => { await call('gearDel', { sport: key, field: b.dataset.del, v: b.dataset.v }); redo(); });
  // 추가를 안 누르고 끝내도 적어 둔 숫자를 버리지 않는다
  $('[data-ok]', d).onclick = async e => { const b = e.currentTarget; if (b.disabled) return; b.disabled = true; for (const f of F) if ($(`[data-i="${f.key}"]`, d).value.trim()) { const n = await add(f.key); if (!n) { b.disabled = false; $(`[data-i="${f.key}"]`, d).focus(); return; } n.forEach(i => { if (i >= 0) inputs[i].value = ''; }); } shut(); if (back) back(); };
}

/* ───────── 6 워치 연결 ───────── */
async function pair() {
  if (!C.me.asked) { await askPublic(); if (!C.me.asked) return; } let v = '', busy = 0; const d = push(`<div class="top"><button class="link" data-back style="font-size:16px;font-weight:800">‹ 뒤로</button></div><div class="pad" style="align-items:center;text-align:center"><div class="watch" style="position:relative;width:190px;height:210px"><div style="position:absolute;left:47px;top:0;width:96px;height:210px;border-radius:26px;background:#2a3947"></div><div style="position:absolute;left:5px;top:15px;width:180px;height:180px;border-radius:90px;background:#000;border:9px solid #6f7f8d;color:#fff;display:flex;flex-direction:column;align-items:center;justify-content:center"><span style="font-size:13px;font-weight:800;color:#22e6c8">폰에 입력하세요</span><span style="font-size:32px;font-weight:900">숫자 6개</span></div></div><div><h1 style="font-size:23px;font-weight:900;color:var(--navy)">워치에 뜬 숫자를 넣어 주세요</h1><p class="g" style="font-size:14px">워치: 설정 → 공개 · 별명 → 폰과 연결</p></div><div class="dig" id="dg"></div><div class="keys">${['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫'].map(k => k ? `<button data-key="${k}" ${k === '⌫' ? 'aria-label="지우기"' : ''}>${k}</button>` : '<span></span>').join('')}</div><p class="g" style="font-size:14px">연결하면 워치로 탄 거리도 랭킹에서 내 이름으로 합쳐져요</p></div>`);
  const draw = () => { $('#dg', d).innerHTML = Array.from({ length: 6 }, (_, i) => `<span class="${i === v.length ? 'cur' : ''}">${v[i] || ''}</span>`).join(''); }; draw();
  $$('[data-key]', d).forEach(b => b.onclick = async () => { if (busy) return; v = b.dataset.key === '⌫' ? v.slice(0, -1) : (v + b.dataset.key).slice(0, 6); draw(); if (v.length < 6) return; busy = 1; toast('연결하는 중'); const r = await call('pair', { code: v }); busy = 0; if (r.error) { v = ''; draw(); return toast(r.error); } C.me = r; ls.set('wl_watch', 1); pop(); toast('워치와 연결했어요!'); });
}

/* ───────── 앱이 부르는 것 ───────── */
let syncN = 0;
let ready = false, want = null;
window.WL = {
  /* 워치에서 온 기록 수(앱이 켜진 뒤 모두). 늘었으면 목록을 새로 그린다 */
  async synced(n) { if (!C || n <= syncN) return; const d = n - syncN; syncN = n; await reload(); if (tab === 'home' && !stack.length && $('#sheet').hidden) go('home'); toast(`⌚ 워치 기록 ${d}개를 가져왔어요`); },
  /* 알림을 눌렀을 때. 아직 켜지는 중이면 다 켜진 뒤에 연다 */
  open(w) { if (ready) openWhere(w); else want = w; },
  cb(n, r) { const f = waits.get(n); waits.delete(n); if (f) f(r); }, toast,
  async restored(n) { await reload(); go(tab); toast(n < 0 ? '윈드로그 백업 파일이 아니에요' : n ? `기록 ${n}개를 불러왔어요` : '새로 더할 기록이 없어요'); },
  live(L) { if (!C) return; const was = C.live && (C.live.on || C.live.saving); C.live = L; if (L.on) paintRec(); else if (L.savedId || L.error) { call('seen'); if (recD) { recD = null; stack = []; $('#over').hidden = true; $('#over').replaceChildren(); } reload().then(() => { go('home'); if (L.savedId) { detail(L.savedId); toast('저장했어요!'); wetCheck(); } else toast(L.error); }); } else if (L.saving && recD) { $('#r1').textContent = '저장 중'; $('#r2').textContent = ''; } const s = $('.start b'); if (s) s.textContent = L.on ? '기록 중 · 다시 보기' : sport(C.lastSport).name + ' 시작'; void was; },
  back() { if (!$('#sheet').hidden) return shut(); if (stack.length) return pop(); if (tab !== 'home') return go('home'); call('exit'); }
};
document.addEventListener('click', e => {
  if (e.target.id === 'sheet') return shut(); const b = e.target.closest('button'); if (!b) return; const D = b.dataset;
  if (D.tab) go(D.tab); else if ('back' in D) pop(); else if (D.rec) detail(D.rec); else if ('start' in D) startFlow(); else if ('all' in D) allRecords(); else if ('guide' in D) guide(); else if ('google' in D) google(); else if ('logout' in D) logout(); else if ('pair' in D) pair(); else if (D.sw) flip(D.sw); else if (D.sp) { setSport(D.sp); go(tab); } else if ('mysp' in D) mySports(); else if ('base' in D) pickBase();
});
/* 자판이 올라와 화면이 줄면 쓰던 칸을 가운데로 */
addEventListener('resize', () => { const a = document.activeElement; if (a && a.matches('#sheet input,#sheet textarea')) setTimeout(() => a.scrollIntoView({ block: 'center' }), 60); });
document.addEventListener('visibilitychange', () => { if (!document.hidden && C && !stack.length && (tab === 'live' || tab === 'wind')) go(tab); });
(async () => { C = await call('init'); C.builtin = C.places; merge(); open_('sub_clubs').then(L => { if (Array.isArray(L)) ls.set('wl_subs', L); }); open_('places_extra').then(L => { if (Array.isArray(L)) { ls.set('wl_extra', L); call('extra', { list: L }); const pin = C.places.find(p => p.pin); merge(L); if (pin) C.places.push(pin); if (L.length && !stack.length && $('#sheet').hidden && tab !== 'me') go(tab); } }); const k = ls.get('wl_sport'); if (k && C.sports.some(s => s.key === k)) C.lastSport = k; mdTell(); await reload(); go('home'); wetCheck(); loadNews(); if (C.live.on) recScreen(); else if (C.live.savedId) WL.live(C.live); if (C.me.login) refresh(); if (!C.live.on) { if (!ls.get('wl_sports')) mySports(true); else if (needHello() && $('#sheet').hidden) hello(); } if (C.me.login && !((ls.get('wl_look', null) || {}).badges || []).some(b => b.k === 'tester')) loadLook(); ready = true; want = want || C.open; if (want && $('#sheet').hidden) openWhere(want); })();
