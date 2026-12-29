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
  full: '<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>', find: '<circle cx="11" cy="11" r="6.500"/><path d="M16 16l4.500 4.500"/>', play: '<path d="M7 4l13 8-13 8z" fill="currentColor"/>', stop: '<path d="M8 5v14M16 5v14"/>', star: '<path d="M12 3.500l2.600 5.400 5.900.800-4.300 4.100 1 5.900-5.200-2.800-5.200 2.800 1-5.900L3.500 9.700l5.900-.800z"/>'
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
  return { ...r, spot: r.meta.spot || '', fc: r.meta.fc, trim: t, t: t ? t.startTs : r.startTs, sec: t ? t.sec : r.elapsedSec, m: t ? t.m : r.distM, max: t ? t.max : r.maxKts };
}
const reload = async () => { R = (await call('records')).map(norm); };
const open_ = async (fn, body) => call('open', { fn, body });

/* ───────── 틀 ───────── */
const TABS = [['home', 'rec', '기록'], ['wind', 'wind', '바람·물때'], ['live', 'live', '입수 중'], ['rank', 'rank', '랭킹'], ['me', 'me', '내 정보']];
function freeMaps() { maps.forEach(m => m.free()); maps = []; }
function go(t) {
  tab = t; clearInterval(timer); freeMaps(); $('#view').scrollTop = 0;
  $('#nav').innerHTML = TABS.map(x => `<button data-tab="${x[0]}" class="${x[0] === t ? 'on' : ''}" ${x[0] === t ? 'aria-current="page"' : ''}>${ic(x[1])}${x[2]}</button>`).join('');
  P[t]();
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
const spots = () => C.places.filter(p => p.sports.split(' ').includes(grp(C.lastSport)));
function setSport(k) { if (grp(k) !== grp(C.lastSport)) { spotNow = null; dayNow = 0; } C.lastSport = k; ls.set('wl_sport', k); }
const sportRow = () => `<div class="chips" style="margin:0 -14px;gap:8px">${mine().map(k => `<button class="sp ${k === C.lastSport ? 'on' : ''}" data-sp="${k}" aria-pressed="${k === C.lastSport}"><img src="/res/drawable/${sport(k).icon}.png" alt="">${esc(sport(k).name)}</button>`).join('')}<button class="sp" data-mysp aria-label="내 종목 고르기"><span class="plus">＋</span>종목</button></div>`;
function mySports(first) {
  const sel = new Set(ls.get('wl_sports') || []); let done = false; const d = sheet(`<div class="h2" style="font-size:21px">${first ? '어떤 종목을 타세요?' : '내 종목'}</div><p class="g" style="font-size:15px">여러 개 골라도 돼요. 고른 종목에 맞는 스팟만 보여 드려요</p><div class="sports">${C.sports.map(s => `<button data-s="${s.key}" class="${sel.has(s.key) ? 'on' : ''}" aria-pressed="${sel.has(s.key)}"><img src="/res/drawable/${s.icon}.png" alt="">${esc(s.name)}</button>`).join('')}</div><button class="btn main stick" data-ok></button>`);
  const f = () => { $('[data-ok]', d).disabled = !sel.size; $('[data-ok]', d).textContent = sel.size ? `${sel.size}개 골랐어요` : '하나 이상 골라 주세요'; }; f();
  $$('[data-s]', d).forEach(b => b.onclick = () => { const k = b.dataset.s, on = !sel.has(k); on ? sel.add(k) : sel.delete(k); b.classList.toggle('on', on); b.setAttribute('aria-pressed', on); f(); });
  $('[data-ok]', d).onclick = () => { if (done) return; done = true; ls.set('wl_sports', [...sel]); if (!sel.has(C.lastSport)) setSport([...sel][0]); shut(); go(tab); };
}

/* ───────── 1 기록 ───────── */
const recCard = r => `<button class="card" data-rec="${esc(r.id)}" style="display:block;width:100%">
<div class="row" style="padding:14px 16px 10px">${icon(r.sportKey)}<div class="f"><div style="font-size:17px;font-weight:800">${esc(r.sportName)} <span class="tag">폰</span></div><div class="g ell">${day(r.t)}${r.spot ? ' · ' + esc(r.spot) : ''}</div></div></div>
${gearLine(r.gear) ? `<div class="ell" style="margin:0 16px 10px;padding:7px 12px;border-radius:12px;background:var(--bg);font-size:13px;font-weight:700;color:var(--navy)">${esc(gearLine(r.gear))}</div>` : ''}
<div class="t3 g" style="padding:0 16px 14px"><div>거리<br><b style="font-size:20px;color:var(--blue)">${km(r.m)} km</b></div><div>최고 속도<br><b style="font-size:20px;color:var(--org);white-space:nowrap">${spd(r.max)} <small>${U()}</small></b></div><div>시간<br><b style="font-size:20px;color:#15181c">${hms(r.sec)}</b></div></div></button>`;
const P = {};
P.home = () => {
  const now = new Date(), mon = R.filter(r => { const d = new Date(r.t); return d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear(); });
  $('#view').innerHTML = `<div class="top" style="justify-content:flex-start"><img src="logo.png" alt="" style="width:32px;height:32px;border-radius:8px"><h1 class="f" style="font-size:21px">윈드로그</h1><button class="mini" data-pair style="min-height:40px;border-radius:20px;background:#fff;font-size:13px" id="wt">${ls.get('wl_watch', 0) ? '<span style="color:#1d9a55">●</span> 워치 연결됨' : '워치 연결'}</button></div>
<div class="pad">${sportRow()}<button class="start" data-start><span class="dot0"><i></i></span><span><b style="font-size:23px;font-weight:900">${C.live.on ? '기록 중 · 다시 보기' : sport(C.lastSport).name + ' 시작'}</b><br><span style="font-size:14px">워치가 없어도 폰만으로 기록해요</span></span></button>
<button class="card p row" data-tab="live" style="background:#04242b;color:#fff;width:100%"><span class="pulse off" id="lp"></span><span class="f"><b style="font-size:17px;font-weight:900" id="lt">입수 중 확인하는 중</b><br><span id="ls" class="ell" style="display:block;font-size:13px;color:#b9d6da">&nbsp;</span></span><span style="font-size:14px;font-weight:700;color:#7ff3df">보기</span></button>
<section class="card p"><div class="sb"><h2 style="font-size:16px;font-weight:800">${now.getMonth() + 1}월에 탄 거리</h2><span class="g">${mon.length}번 탔어요</span></div><div class="row" style="align-items:flex-end;justify-content:space-between;margin-top:4px"><div style="font-size:44px;line-height:1.1;font-weight:900;color:var(--navy)">${km(mon.reduce((a, r) => a + r.m, 0))}<span style="font-size:18px"> km</span></div><div class="g" style="text-align:right">최고 <b style="color:var(--org);font-size:16px">${spd(Math.max(0, ...mon.filter(r => r.trim || !r.trimSuggested).map(r => r.max)))} ${U()}</b><br><span id="rk"></span></div></div></section>
<div class="sb" style="padding:2px 4px 0"><h2 style="font-size:16px;font-weight:800">내 기록</h2>${R.length > 3 ? '<button class="link" data-all>전체 보기</button>' : ''}</div>
${R.length ? R.slice(0, 3).map(recCard).join('') : '<div class="card empty"><b>아직 기록이 없어요</b>기록 시작을 누르고 바다로 나가 보세요!</div>'}</div>`;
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
function askPublic() {
  return new Promise(res => {
    const d = sheet(`<div class="h2" style="font-size:20px">입수 중 · 랭킹에 나를 보여 줄까요?</div><div class="card p"><b>보이는 것</b><p class="g">별명 · 클럽 · 종목 · 스팟 이름 · 거리 · 시간 · 최고 속도</p><b style="display:block;margin-top:8px">절대 안 보내는 것</b><p class="g">내 위치와 이동 경로 · 심박</p></div><input class="t" maxlength="12" placeholder="별명 (안 적어도 돼요)" value="${esc(C.me.nick)}" aria-label="별명"><button class="btn teal" data-y>보여 주기</button><button class="btn" data-n>나만 보기</button><p class="g" style="text-align:center">내 정보에서 언제든 바꿀 수 있어요</p>`, () => res());
    $('[data-y]', d).onclick = async () => { const n = $('input', d).value.trim(); $('[data-y]', d).disabled = true; C.me = await call('share', { live: true, rank: true }); if (n) { const r = await call('profile', { nick: n, sail: C.me.sail, club: C.me.club }); if (r.error) { $('[data-y]', d).disabled = false; toast(r.error); if (/별명/.test(r.error)) return; } else C.me = r; } sheetClose = null; shut(); res(); };
    $('[data-n]', d).onclick = async () => { C.me = await call('share', { live: false, rank: false }); sheetClose = null; shut(); res(); };
  });
}
let recD = null;
function recScreen() {
  if (recD) return; while (stack.length) stack.pop(); shut();
  recD = push(`<div class="rec"><div class="row" style="width:100%"><button class="mini" data-min style="background:#17323c;color:#fff">‹ 다른 화면</button><span class="f ell" id="r0" style="text-align:right;font-weight:800;color:#7ff3df"></span></div>
<div style="flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;width:100%"><div id="r1" class="spd">0.0</div><div style="font-size:20px;font-weight:800;color:#a9c0c8">${U()}</div><div id="r2" style="margin-top:8px;min-height:24px;font-weight:800;color:#ffcf33"></div></div>
<div class="row" style="width:100%"><div class="cell">거리 km<b id="r3">0.00</b></div><div class="cell">시간<b id="r4">0:00:00</b></div></div><div class="row" style="width:100%;margin:12px 0 20px"><div class="cell">최고 ${U()}<b id="r5" style="color:#ff9a62">0.0</b></div><div class="cell"><span id="r6l">평균 ${U()}</span><b id="r6">0.0</b></div></div>
<div class="row" style="width:100%"><button class="hold" id="hp"><i></i><span>잠깐 멈춤</span></button><button class="hold stop" id="hs"><i></i><span>끝내기</span></button></div><p style="margin-top:9px;font-size:13px;color:#a9c0c8">물에서 잘못 눌리지 않게 1초 꾹 눌러 주세요</p></div>`, () => { recD = null; });
  hold($('#hp', recD), () => call(C.live.paused ? 'resume' : 'pause')); hold($('#hs', recD), () => call('stop')); $('[data-min]', recD).onclick = pop; paintRec();
}
function hold(b, f) { let t = 0; const off = () => { clearTimeout(t); t = 0; b.classList.remove('go'); }; b.onpointerdown = () => { off(); b.classList.add('go'); t = setTimeout(() => { off(); f(); }, 900); }; b.onpointerup = b.onpointercancel = b.onpointerleave = off; b.onkeydown = e => { if (e.key === 'Enter') f(); }; }
function paintRec() {
  const L = C.live; if (!recD || !L.on) return; const s = sport(L.sport), t = L.sec;
  $('#r0').textContent = s.name + (L.spot ? ' · ' + L.spot : ''); $('#r1').textContent = L.paused ? '멈춤' : spd(L.kts); $('#r2').textContent = L.paused ? '' : !L.fix ? 'GPS 찾는 중 — 하늘이 보이는 곳으로' : L.lost ? 'GPS가 잠깐 끊겼어요' : L.max > L.pb && L.pb > 0 ? '내 최고 기록이에요!' : '';
  $('#r3').textContent = (L.m / 1000).toFixed(2); $('#r4').textContent = `${t / 3600 | 0}:${String(t / 60 % 60 | 0).padStart(2, '0')}:${String(t % 60).padStart(2, '0')}`; $('#r5').textContent = spd(L.max);
  const x = s.foil ? ['포일링 %', L.foil] : s.surf ? ['파도', L.waves] : s.paddle ? ['페이스 /km', L.pace > 0 && L.pace < 3600 ? ms(L.pace) : '-'] : ['평균 ' + U(), spd(L.avg)]; $('#r6l').textContent = x[0]; $('#r6').textContent = x[1];
  $('#hp span').textContent = L.paused ? '이어서 타기' : '잠깐 멈춤'; $('#hp').classList.toggle('play', !!L.paused);
}

/* ───────── 7·8 기록 자세히 ───────── */
const LV = [30, 35, 40], COL = ['#1fa55b', '#e8a400', '#ee7416', '#dd362c'];
const TCOL = ['#187a45', '#8a6200', '#c4500c', '#c02a21'];
function levels(max) { const k = kmh(max); return k >= 33 ? LV : [.55, .75, .9].map(x => Math.max(1, Math.round(k * x))); }
async function detail(id) {
  const r = R.find(x => x.id === id); if (!r) return; const lv = levels(r.max), lvl = v => { const k = kmh(v); return k < lv[0] ? 0 : k < lv[1] ? 1 : k < lv[2] ? 2 : 3; }, u = x => C.unit === 'kmh' ? x : Math.round(x / 1.852);
  let kind = ls.get('wl_map', 'sat'), map, playing = 0; const s = sport(r.sportKey);
  const d = push(`<div class="map" style="height:316px" id="dm"><button class="round" data-back aria-label="뒤로" style="position:absolute;left:14px;top:14px;z-index:1">${ic('back')}</button><div class="two" style="z-index:1"><button data-k="road">지도</button><button data-k="sat">위성</button></div><div style="position:absolute;right:14px;top:14px;display:flex;flex-direction:column;gap:8px;z-index:1"><button class="round" data-card aria-label="자랑 카드">${ic('share')}</button><button class="round" data-full aria-label="지도 크게 보기">${ic('full')}</button></div><div class="legend">${COL.map((c, i) => `<span><i style="background:${c}"></i>${i ? u(lv[i - 1]) + '~' : '~' + u(lv[0])}${i === 3 ? ' ' + U() : ''}</span>`).join('')}</div></div>
<div class="body"><div class="row">${icon(r.sportKey)}<div class="f"><h1 style="font-size:22px;line-height:1.2;font-weight:900;color:var(--navy)">${esc(r.sportName)}</h1><div class="g" style="font-size:14px">${day(r.t)} ${clock(r.t)}${r.spot ? ' · ' + esc(r.spot) : ''}</div></div></div>
<div class="card row" style="padding:4px 4px 4px 14px;border-radius:16px"><span class="f" style="font-size:14px;font-weight:700;color:var(--navy)">${esc(gearLine(r.gear)) || '<span class="g">장비를 적어 두면 비교하기 좋아요</span>'}</span><button class="mini" data-ge>${gearLine(r.gear) ? '고치기' : '넣기'}</button></div>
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
  $('[data-ge]', d).onclick = () => gearOfRecord(r); $('[data-card]', d).onclick = () => card(r, pts, lvl);

  const fo = foilAnalysis(pts), hrs = pts.filter(p => p.hr), hr = hrs.length ? { lo: Math.min(...hrs.map(p => p.hr)), hi: Math.max(...hrs.map(p => p.hr)), av: Math.round(hrs.reduce((a, p) => a + p.hr, 0) / hrs.length) } : null, avg = r.m / Math.max(1, r.sec) * KTS_FROM_MS;
  const calc = bestSpeeds(pts), b = r.trim ? calc : { ...calc, ...Object.fromEntries(Object.keys(calc).filter(k => r[k] != null).map(k => [k, r[k]])) };
  const B = (l, v, un, c) => `<div><div class="g">${l}</div><b style="color:${c}">${v}<small> ${un}</small></b></div>`, tile = (l, v, un = '', c = 'var(--navy)') => `<div class="tile"><div class="g">${l}</div><b style="color:${c}">${v}<small> ${un}</small></b></div>`;
  const more = []; if (s.foil) more.push(B('포일링', Math.min(100, Math.round(fo.sec / Math.max(1, r.sec) * 100)), '%', 'var(--teal2)')); if (s.paddle && avg > .5) more.push(B('페이스', ms(3600 / kmh(avg)), '/km', 'var(--teal2)')); if (s.surf && r.waves != null && !r.trim) more.push(B('파도', r.waves, '번', 'var(--blue)')); if (hr) more.push(B('평균 심박', hr.av, '', '#b8262d'));
  const sec = (t, h, x = '') => `<section class="card p"><div class="sb" style="margin-bottom:10px"><h2 class="h2">${t}</h2><span class="g">${x}</span></div>${h}</section>`;
  const N = 110, bins = Array(N).fill(0); pts.forEach(p => { const i = Math.min(N - 1, (p.t - T0) / Math.max(1, T) * N | 0); bins[i] = Math.max(bins[i], p.v); }); if (pts.length < N * 3) bins.forEach((v, i) => { if (!v && i) bins[i] = bins[i - 1]; }); const mx = Math.max(...bins, 1);
  const spT = (l, v) => v == null ? '' : tile(l, spd(v), U(), TCOL[lvl(v)]); const three = [spT('2초', b.best2sKts), spT('10초', b.best10sKts), spT('20초', b.best20sKts), spT('100 m', b.best100mKts), spT('500 m', b.best500mKts), spT('1시간', b.best1hKts)].filter(Boolean);
  let turns = ''; if (['Windfoil', 'Windsurf', 'Wingfoil', 'Kite', 'Kitefoil', 'Parawing'].includes(r.sportKey)) { const D = gtDetectTurns(pts, pts.map(p => p.v)), fd = r.fc && r.fc.d && r.fc.d[new Date(r.t).getHours()]; gtClassify(D.turns, fd ?? D.autoDeg); const line = (n, k, c) => { const L = D.turns.filter(x => x.kind === k), ok = L.filter(x => x.ok).length; return L.length ? `<div class="row" style="margin-top:10px"><b style="width:46px">${n}</b><div class="bar f" style="height:14px;border-radius:7px;margin:0"><i style="height:14px;border-radius:7px;width:${ok / L.length * 100}%;background:${c}"></i></div><b style="width:94px;text-align:right;font-weight:800">${L.length}번 중 ${ok}번</b></div>` : ''; }; const h = line('자이브', 'gybe', 'var(--teal)') + line('태킹', 'tack', '#e8a400'); if (h) turns = sec('방향 바꾸기', h, '속도를 지키며 돌기'); }
  const car = !r.trim && r.trimSuggested && carCut(all);
  $('#dx', d).innerHTML = `<div style="display:flex;flex-direction:column;gap:12px">${car ? `<div class="card p" style="background:#fff3dc"><b>차로 이동한 구간이 섞인 것 같아요</b><p class="g" style="margin:3px 0 10px">빼면 거리와 최고 속도가 맞아지고 랭킹에도 올라가요</p><button class="btn main" data-car>차 이동 빼기</button></div>` : ''}
<div class="card p big3">${B('거리', km(r.m), 'km', 'var(--blue)')}${B('최고 속도', spd(r.max), U(), 'var(--org)')}${B('시간', hms(r.sec), '', '#15181c')}${B('평균 속도', spd(avg), U(), 'var(--navy)')}${more.slice(0, 2).join('')}</div>
<div class="card p"><div class="sb"><h2 style="font-size:16px;font-weight:800">속도</h2><span style="font-size:14px;font-weight:800;color:var(--navy)" id="cv"></span></div><svg width="100%" height="88" viewBox="0 0 330 88" preserveAspectRatio="none" role="img" aria-label="시간에 따른 속도" style="display:block;margin-top:6px"><path d="M0 81H330" stroke="#c9d2dd" stroke-width="1.500"/>${bins.map((v, i) => `<rect x="${i * 3}" y="${80 - v / mx * 72}" width="2.400" height="${v / mx * 72}" fill="${COL[lvl(v)]}"/>`).join('')}<path id="cl" d="M0 0V86" stroke="#12354b" stroke-width="2.500"/></svg><div class="row" style="margin-top:8px"><button class="round" data-play aria-label="다시 보기" style="background:var(--navy);color:#fff"></button><input type="range" min="0" max="${pts.length - 1}" value="${at}" aria-label="시간"></div></div>
<div id="fc"></div>${three.length ? sec('구간 최고 속도', `<div class="t3">${three.join('')}</div>`) : ''}
${s.foil && fo.n ? sec('포일링', `<div class="bar" style="height:16px;border-radius:8px;margin:0 0 10px"><i style="height:16px;border-radius:8px;width:${Math.min(100, fo.sec / Math.max(1, r.sec) * 100)}%"></i></div><div class="t3">${tile('떠 있던 시간', hms(fo.sec))}${tile('가장 길게', (fo.longM / 1000).toFixed(1), 'km')}${tile('횟수', fo.n, '번')}</div>`) : ''}
${s.surf && r.waves && !r.trim ? sec('파도', `<div class="t3">${tile('탄 파도', r.waves, '번')}${tile('가장 길게', Math.round(r.longestWaveM), 'm')}${tile('파도 탄 시간', ms(r.surfSec))}</div>`) : ''}${turns}
${hr ? sec('심박', `<div class="t3">${tile('최저', hr.lo)}${tile('평균', hr.av)}${tile('최고', hr.hi, '', '#b8262d')}</div>`) : ''}
${sec('기록 다듬기', r.trim ? `<div class="row"><div class="f"><b>앞뒤를 잘라 냈어요</b><div class="g">거리와 최고 속도에 넣지 않아요</div></div><button class="mini" data-undo>되돌리기</button></div>` : `<div class="row"><div class="f g">차로 이동한 앞뒤 구간을 뺄 수 있어요</div><button class="mini" data-trim>자르기</button></div>`)}
<div class="row"><button class="btn main" data-card2>자랑 카드 만들기</button><button class="btn" data-gpx>GPX로 저장</button></div><button class="btn red" data-del>이 기록 지우기</button></div>`;
  const cur = i => { at = i; const p = pts[i]; $('#cv', d).innerHTML = `${(p.t - T0) / 60 | 0}분째 <b style="color:var(--org)">${spd(p.v)} ${U()}</b>`; $('#cl', d).setAttribute('transform', `translate(${(p.t - T0) / Math.max(1, T) * 330})`); $('input', d).value = i; map.paint(); }, pb = $('[data-play]', d); cur(at); pb.innerHTML = ic('play'); $('input[type=range]', d).oninput = e => { stop(); cur(+e.target.value); };
  const stop = () => { cancelAnimationFrame(playing); playing = 0; pb.innerHTML = ic('play'); pb.setAttribute('aria-label', '다시 보기'); };
  pb.onclick = () => { if (playing) return stop(); if (at >= pts.length - 2) at = 0; const sp = Math.max(8, T / 40); let last = 0, t = pts[at].t; pb.innerHTML = ic('stop'); pb.setAttribute('aria-label', '멈추기'); const f = n => { if (last) t += Math.min(100, n - last) / 1000 * sp; last = n; const i = Math.min(pts.length - 1, idxAtTime(pts, t)); cur(i); if (i < pts.length - 1) playing = requestAnimationFrame(f); else stop(); }; playing = requestAnimationFrame(f); };
  const saveTrim = async (a, z, isCar) => { const q = all.slice(a, z + 1); let m = 0, mxv = 0, sc = 0; q.forEach((p, i) => { mxv = Math.max(mxv, p.v); if (i) { m += haversineM(q[i - 1].lat, q[i - 1].lon, p.lat, p.lon); const dt = p.t - q[i - 1].t; sc += dt > 60 && p.brk ? 0 : dt; } }); await call('trim', { id, trim: { a, b: z, startTs: Math.round(tr.t0 + q[0].t * 1000), sec: Math.max(1, Math.round(sc)), m, max: mxv, car: false } }); await reload(); again(id); toast('잘라 냈어요'); };
  if (car) $('[data-car]', d).onclick = () => saveTrim(car[0], car[1]);
  if ($('[data-undo]', d)) $('[data-undo]', d).onclick = async () => { await call('trim', { id }); await reload(); again(id); toast('되돌렸어요'); };
  if ($('[data-trim]', d)) $('[data-trim]', d).onclick = () => { const n = all.length - 1, q = sheet(`<div class="h2">앞뒤 자르기</div><div class="card p"><div class="sb"><b>여기부터</b><b id="ta" style="color:var(--teal2)"></b></div><input type="range" id="t1" min="0" max="${n}" value="0" aria-label="여기부터"><div class="sb"><b>여기까지</b><b id="tb" style="color:var(--teal2)"></b></div><input type="range" id="t2" min="0" max="${n}" value="${n}" aria-label="여기까지"></div><p class="g">원래 기록은 남아 있어서 언제든 되돌릴 수 있어요</p><button class="btn main" data-y>이대로 자르기</button><button class="btn" data-n>취소</button>`); const x = $('#t1', q), y = $('#t2', q), f = () => { $('#ta', q).textContent = clock(tr.t0 + all[x.value].t * 1000) + ' · ' + spd(all[x.value].v) + ' ' + U(); $('#tb', q).textContent = clock(tr.t0 + all[y.value].t * 1000) + ' · ' + spd(all[y.value].v) + ' ' + U(); $('[data-y]', q).disabled = y.value - x.value < 10; }; x.oninput = y.oninput = f; f(); $('[data-n]', q).onclick = shut; $('[data-y]', q).onclick = () => { shut(); saveTrim(+x.value, +y.value); }; };
  $('[data-card2]', d).onclick = () => card(r, pts, lvl); $('[data-gpx]', d).onclick = () => call('gpx', { id });
  $('[data-del]', d).onclick = async () => { if (await ask('이 기록을 지울까요?', '이동 경로까지 지워지고 되돌릴 수 없어요. 랭킹에 올린 거리에서도 빠져요.', '지우기', 'red')) { await call('remove', { id }); await reload(); pop(); const n = stack[stack.length - 1]; if (n && n.d.dataset.all) { pop(); if (R.length) allRecords(); } toast('지웠어요'); } };
  const fcDraw = () => { const h = fcCard(r, tile); if ($('#fc', d)) $('#fc', d).innerHTML = h; }; fcDraw();
  if (!r.fc && Date.now() - r.t < 80 * 864e5) call('forecast', { id, spot: r.spot, lat: pts[0].lat, lon: pts[0].lon }).then(m => { if (m && m.fc) { r.fc = m.fc; if (d.isConnected) fcDraw(); } });
}
function again(id) { pop(); detail(id); }
/* 그날 예보: 기록과 함께 저장된 것 */
function fcCard(r, tile) {
  const f = r.fc; if (!f || !f.w || f.w[12] == null) return ''; const h0 = new Date(r.t).getHours(), h1 = new Date(r.t + r.sec * 1000).getHours(), endH = h1 >= h0 ? h1 : 23, from = Math.max(0, Math.min(16, Math.round((h0 + endH) / 2) - 3)), H = Array.from({ length: 8 }, (_, i) => from + i);
  const span = f.w.slice(h0, endH + 1), av = span.reduce((a, b) => a + b, 0) / span.length, g = Math.max(...f.g.slice(h0, endH + 1)), late = f.at - r.t > 6 * 36e5 || new Date(f.at).getDate() !== new Date(r.t).getDate();
  const ev = tides(f.sea), x0 = new Date(r.t).getHours() + new Date(r.t).getMinutes() / 60, mid = Math.min(23, x0 + r.sec / 7200), up = f.sea && f.sea[Math.min(23, Math.ceil(mid + .01))] > f.sea[Math.floor(mid)];
  return `<section class="card p"><div class="sb" style="margin-bottom:10px"><h2 class="h2">그날 예보</h2><span class="g">${dirName(f.d[h0])} · ${mul(new Date(r.t))}</span></div><div class="t3">${tile('바람', av.toFixed(1), 'm/s')}${tile('돌풍', g.toFixed(1), 'm/s')}${ev.length ? tile('물때', up ? '들물' : '날물', '', 'var(--blue)') : ''}</div><div style="margin-top:12px">${table(H.map(h => ({ h, w: f.w[h], g: f.g[h], d: f.d[h], t: f.t[h], on: h >= h0 && h <= endH })))}</div>${ev.length ? tideSvg(f.sea, ev, [x0, x0 + r.sec / 3600], '탄 시간') : ''}<div class="g" style="margin-top:8px">${late ? '나중에 받아 온 그날 예보예요' : clock(f.at) + '에 저장한 예보예요'}</div></section>`;
}
async function gearOfRecord(r) {
  const fs = (await call('gearOf', { sport: r.sportKey })).fields; if (!fs.length) return toast('이 종목은 적을 장비가 없어요'); const g = { ...(r.gear || {}) };
  const draw = async () => { const F = (await call('gearOf', { sport: r.sportKey })).fields; const d = sheet(`<div class="h2">이날 쓴 장비</div>${F.map(f => { const L = [...new Set([...f.own, ...(g[f.key] ? [g[f.key]] : [])])]; return `<div><div class="g" style="font-weight:800;margin-bottom:5px">${esc(f.label)}</div><div class="chips" style="padding:0"><button class="chip ${g[f.key] ? '' : 'on'}" data-f="${f.key}" data-v="">없음</button>${L.map(v => `<button class="chip ${v === g[f.key] ? 'on' : ''}" data-f="${f.key}" data-v="${esc(v)}">${esc(v)}</button>`).join('')}</div></div>`; }).join('')}<button class="link" data-add>＋ 새 장비 등록하기</button><button class="btn main" data-ok>저장</button>`);
    $$('[data-f]', d).forEach(b => b.onclick = () => { g[b.dataset.f] = b.dataset.v; $$(`[data-f="${b.dataset.f}"]`, d).forEach(x => x.classList.toggle('on', x === b)); }); $('[data-add]', d).onclick = () => gearEdit(r.sportKey, draw); $('[data-ok]', d).onclick = async () => { await call('gearSet', { id: r.id, gear: g }); await reload(); shut(); again(r.id); }; }; draw();
}
/* 자랑 카드: 지도 없이 달린 모양만 (어디인지 정확히 드러나지 않게) */
async function card(r, pts, lvl) {
  const c = document.createElement('canvas'); c.width = 1080; c.height = 1350; const g = c.getContext('2d'), G = g.createLinearGradient(0, 0, 1080, 1350); G.addColorStop(0, '#0b7d82'); G.addColorStop(.55, '#12354b'); G.addColorStop(1, '#0a56b0'); g.fillStyle = G; g.fillRect(0, 0, 1080, 1350);
  const k = Math.cos(pts[0].lat * D2R), xs = pts.map(p => p.lon * k), ys = pts.map(p => -p.lat), x0 = Math.min(...xs), x1 = Math.max(...xs), y0 = Math.min(...ys), y1 = Math.max(...ys), s = Math.min(860 / Math.max(1e-9, x1 - x0), 520 / Math.max(1e-9, y1 - y0)), X = i => 540 + (xs[i] - (x0 + x1) / 2) * s, Y = i => 560 + (ys[i] - (y0 + y1) / 2) * s;
  g.lineCap = 'round'; g.lineWidth = 9; const CC = ['#4be08a', '#ffd23f', '#ff9a45', '#ff6a5c']; for (let i = 1; i < pts.length; i++) if (!pts[i].brk) { g.strokeStyle = CC[lvl(pts[i].v)]; g.beginPath(); g.moveTo(X(i - 1), Y(i - 1)); g.lineTo(X(i), Y(i)); g.stroke(); }
  const t = (x, y, z, w, a, f = '#fff', al = 'left') => { g.font = `${w} ${z}px "Noto Sans KR","Noto Sans CJK KR",sans-serif`; g.fillStyle = f; g.textAlign = al; g.fillText(a, x, y); };
  t(80, 130, 72, 900, r.sportName); t(80, 190, 36, 500, day(r.t) + (r.spot ? ' · ' + r.spot : ''), '#d5e9ef'); t(1000, 130, 38, 900, '윈드로그', '#7ff3df', 'right');
  [['거리', km(r.m), 'km'], ['최고 속도', spd(r.max), U()], ['시간', hms(r.sec), '']].forEach((v, i) => { const x = [80, 400, 770][i]; t(x, 1000, 34, 700, v[0], '#bcd6e0'); t(x, 1090, 82, 900, v[1]); if (v[2]) t(x, 1138, 34, 800, v[2], '#bcd6e0'); }); if (gearLine(r.gear)) t(80, 1260, 34, 700, gearLine(r.gear), '#d5e9ef');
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
const wx = {};
async function weather(p) {
  const k = p.name, now = Date.now(); if (wx[k] && now - wx[k].at < 20 * 6e4) return wx[k]; const q = `latitude=${p.lat}&longitude=${p.lon}&timezone=Asia%2FSeoul&forecast_days=7`;
  try {
    const [a, b] = await Promise.all([fetch(`https://api.open-meteo.com/v1/forecast?${q}&wind_speed_unit=ms&hourly=wind_speed_10m,wind_gusts_10m,wind_direction_10m,temperature_2m`).then(r => { if (!r.ok) throw 0; return r.json(); }), fetch(`https://marine-api.open-meteo.com/v1/marine?${q}&hourly=sea_level_height_msl`).then(r => r.ok ? r.json() : null).catch(() => null)]);
    const h = a.hourly, o = { at: now, time: h.time, w: h.wind_speed_10m, g: h.wind_gusts_10m, d: h.wind_direction_10m, t: h.temperature_2m, sea: b && b.hourly ? b.hourly.sea_level_height_msl : null }; wx[k] = o; ls.set('wl_wx', { k, o }); return o;
  } catch (_) { const c = ls.get('wl_wx'); return c && c.k === k ? { ...c.o, old: 1 } : null; }
}
const favs = () => ls.get('wl_fav', ['광양 풍해인', '고성 당항포 클럽']);
let spotNow = null, dayNow = 0;
P.wind = async () => {
  const A = favs(), S = spots(), F = A.filter(n => S.some(x => x.name === n)), name = spotNow || F[0] || S[0].name, p = C.places.find(x => x.name === name), L = F.includes(name) ? F : [name, ...F], fv = F.includes(name);
  const head = `<div class="top"><h1>바람·물때</h1><div class="row" style="gap:8px"><a class="web" href="https://kr-wind-seven.vercel.app" aria-label="KR-WIND 웹사이트 열기">KR-WIND ↗</a><button class="round" data-fav aria-label="${fv ? '즐겨찾기 빼기' : '즐겨찾기 넣기'}">${ic('star', fv ? 'style="fill:#ffcf33;stroke:#8a6200"' : '')}</button><button class="round" data-find aria-label="스팟 찾기">${ic('find')}</button></div></div><div style="padding:0 14px 12px">${sportRow()}</div><div class="chips">${L.map(n => `<button class="chip ${n === name ? 'on' : ''}" data-spot="${esc(n)}">${esc(n)}</button>`).join('')}</div>`;
  $('#view').innerHTML = head + '<div class="pad" style="padding-top:12px" id="wb"><div class="card empty">예보를 받아 오는 중</div></div>';
  $('[data-fav]').onclick = () => { ls.set('wl_fav', fv ? A.filter(n => n !== name) : [...A, name]); spotNow = name; P.wind(); }; $('[data-find]').onclick = findSpot; $$('[data-spot]').forEach(b => b.onclick = () => { spotNow = b.dataset.spot; dayNow = 0; P.wind(); });
  const w = await weather(p); if (tab !== 'wind' || !$('#wb') || (spotNow || name) !== name) return; if (!w) { $('#wb').innerHTML = '<div class="card empty"><b>예보를 받지 못했어요</b>인터넷 연결을 확인해 주세요<br><br><button class="btn main" data-tab="wind">다시 하기</button></div>'; return; }
  const n = new Date(), iso = `${n.getFullYear()}-${String(n.getMonth() + 1).padStart(2, '0')}-${String(n.getDate()).padStart(2, '0')}T${String(n.getHours()).padStart(2, '0')}:00`, i0 = Math.max(0, w.time.indexOf(iso)), days = Math.floor(w.time.length / 24);
  const draw = () => {
    const b = dayNow * 24, dt = new Date(w.time[b]), H = [6, 8, 10, 12, 14, 16, 18, 20]; let best = null, run = null, gone = 0; for (let h = 7; h <= 19; h++) { const v = w.w[b + h], fine = v >= 5.5 && v <= 13 && w.g[b + h] <= 17, ok = fine && (dayNow || h >= n.getHours()); if (fine && !ok) gone++; if (ok) { run = run ? [run[0], h] : [h, h]; if (!best || run[1] - run[0] > best[1] - best[0]) best = [...run]; } else run = null; }
    const good = best && best[1] > best[0], top = Math.max(...w.g.slice(b + 7, b + 20)), txt = h => h < 12 ? `아침 ${h}시` : h === 12 ? '낮 12시' : h < 18 ? `낮 ${h - 12}시` : `저녁 ${h - 12}시`, sea = w.sea && w.sea.slice(b, b + 24), ev = tides(sea), i = dayNow ? b + 12 : i0;
    const msg = good ? [`${txt(best[0])}~${txt(best[1])} 바람이 좋아요`, '#1df229', '#0c2a14'] : top > 17 ? ['바람이 아주 세요. 조심하세요', '#ffb06b', '#3d1c00'] : gone > 1 ? ['오늘 좋은 바람은 지나갔어요', '#d5e2ea', '#12354b'] : ['바람이 약한 날이에요', '#d5e2ea', '#12354b'];
    $('#wb').innerHTML = `<section class="card p" style="background:var(--navy);color:#fff"><div class="sb" style="align-items:flex-start"><div><div style="font-size:14px;font-weight:700;color:#c4d6e2">${dayNow ? '낮 12시' : '지금'} · ${dirName(w.d[i])}</div><div style="font-size:50px;line-height:1.1;font-weight:900">${w.w[i].toFixed(1)}<span style="font-size:19px"> m/s</span></div></div><div style="width:76px;height:76px;border:3px solid #3f6178;border-radius:38px;display:flex;align-items:center;justify-content:center">${arrow(w.d[i], 48, '#2ee6c5')}</div></div><div style="margin-top:8px;padding:10px 12px;border-radius:12px;background:${msg[1]};color:${msg[2]};font-size:16px;font-weight:900">${msg[0]}</div></section>
<div class="chips" style="margin:0 -14px">${Array.from({ length: days }, (_, k) => { const x = new Date(w.time[k * 24]); return `<button class="chip ${k === dayNow ? 'on' : ''}" data-d="${k}">${k ? x.getDate() + '일 ' + '일월화수목금토'[x.getDay()] : '오늘'}</button>`; }).join('')}</div>
<section class="card" style="padding:14px 12px 14px 14px"><div class="sb" style="margin-bottom:8px"><h2 style="font-size:16px;font-weight:800">${dt.getMonth() + 1}월 ${dt.getDate()}일 ${'일월화수목금토'[dt.getDay()]}요일</h2><span class="g">m/s</span></div>${table(H.map(h => ({ h, w: w.w[b + h], g: w.g[b + h], d: w.d[b + h], t: w.t[b + h], on: good && h >= best[0] && h <= best[1] })))}</section>
${ev.length ? `<section class="card p"><div class="sb"><h2 style="font-size:16px;font-weight:800">물때 <span style="color:var(--teal2)">${mul(dt)}</span></h2><span class="g" style="font-size:14px;font-weight:700">${dayNow ? '' : '지금 ' + (w.sea[i0 + 1] > w.sea[i0] ? '들물' : '날물')}</span></div>${tideSvg(sea, ev, dayNow ? null : [n.getHours() + n.getMinutes() / 60])}</section>` : ''}
<div class="g" style="text-align:center">${w.old ? '인터넷이 없어 ' : ''}${clock(w.at)}에 받은 예보 · 날씨 자료 Open-Meteo<br>물때 시각은 어림값이라 항해에 쓰면 안 돼요</div>`;
    $$('[data-d]').forEach(x => x.onclick = () => { dayNow = +x.dataset.d; const l = $('[data-d]').parentNode.scrollLeft; draw(); $('[data-d]').parentNode.scrollLeft = l; });
  }; draw();
};
function findSpot() {
  const d = sheet(`<div class="h2">${esc(sport(C.lastSport).name)} 스팟 찾기</div><input class="t" placeholder="이름으로 찾기" aria-label="이름으로 찾기"><div class="card" id="fl"></div>`), f = () => { const q = $('input', d).value.trim(); $('#fl', d).innerHTML = spots().filter(p => p.name.includes(q)).map(p => `<button class="li" data-n="${esc(p.name)}"><b class="f">${esc(p.name)}</b><span class="g">${p.sports.split(' ').map(s => ({ windsurf: '윈드', sup: 'SUP', surf: '서핑' }[s] || '')).filter(Boolean).join(' · ')}</span></button>`).join('') || '<div class="empty">이 종목 스팟에는 없어요</div>'; $$('[data-n]', d).forEach(b => b.onclick = () => { spotNow = b.dataset.n; dayNow = 0; shut(); P.wind(); }); }; $('input', d).oninput = f; f();
}

/* ───────── 3 입수 중 ───────── */
const count = L => { const m = new Map(); L.forEach(x => { const k = x.spot || '다른 바다'; m.set(k, [...(m.get(k) || []), x]); }); return [...m].sort((a, b) => b[1].length - a[1].length); };
const GR = [['', '전체'], ['windsurf', '윈드서핑·포일'], ['sup', 'SUP'], ['surf', '서핑']]; let liveG = '';
P.live = () => {
  $('#view').innerHTML = `<div style="min-height:100%;display:flex;flex-direction:column"><div class="top"><h1>입수 중</h1><span class="g" id="lw" style="font-size:14px;font-weight:700">확인하는 중</span></div><div class="chips" id="lc"></div><div class="map" id="lm" style="height:290px;margin-top:12px"></div><section style="position:relative;flex:1;margin-top:-20px;background:#fff;border-radius:24px 24px 0 0;box-shadow:0 -4px 16px rgba(16,24,40,.1);display:flex;flex-direction:column"><h2 id="lh" style="padding:15px 16px 11px;font-size:18px;font-weight:900">&nbsp;</h2><div id="ll" class="f"></div><div class="row" style="margin:12px 14px;padding:11px 14px;border-radius:16px;background:#e6f6f4"><div class="f" style="font-size:14px"><b>나도 보여 주기</b><br><span class="g">별명과 스팟 이름만 보여요</span></div>${sw(C.me.live, 'live', '나도 보여 주기')}</div></section></div>`;
  let L = null, hits = []; const vis = () => (L || []).filter(x => !liveG || x.sport_group === liveG);
  const map = new TileMap($('#lm'), { label: '입수 중인 스팟 지도', pad: [44, 40, 40, 40], tap: (x, y) => { const h = hits.find(q => Math.hypot(q.x - x, q.y - y) < 34); if (h) { spotNow = h.n; dayNow = 0; go('wind'); } }, draw(g, m) {
    const by = new Map(count(vis())); hits = []; g.textAlign = 'center';
    for (const p of C.places) { const n = (by.get(p.name) || []).length, a = m.xy(p.lat, p.lon); if (a[0] < -40 || a[1] < -40 || a[0] > m.w + 40 || a[1] > m.h + 40) continue; hits.push({ x: a[0], y: a[1], n: p.name, on: n }); if (n) continue; g.beginPath(); g.arc(a[0], a[1], 5, 0, 7); g.fillStyle = '#62727f'; g.fill(); g.lineWidth = 2; g.strokeStyle = '#fff'; g.stroke(); }
    for (const h of hits.filter(q => q.on)) { g.beginPath(); g.arc(h.x, h.y, 7, 0, 7); g.fillStyle = '#0d979c'; g.fill(); g.lineWidth = 2.500; g.strokeStyle = '#fff'; g.stroke(); const t = h.on + '명'; g.font = '900 15px "Noto Sans KR",sans-serif'; const w = g.measureText(t).width + 38; g.beginPath(); pill(g, h.x - w / 2, h.y - 46, w, 32); g.fillStyle = '#04242b'; g.fill(); g.strokeStyle = '#2ee6c5'; g.lineWidth = 2; g.stroke(); g.beginPath(); g.arc(h.x - w / 2 + 16, h.y - 30, 4.500, 0, 7); g.fillStyle = '#2ee6c5'; g.fill(); g.fillStyle = '#fff'; g.fillText(t, h.x + 7, h.y - 24.500); g.font = '800 13px "Noto Sans KR",sans-serif'; g.lineWidth = 3.500; g.strokeStyle = '#fff'; g.strokeText(h.n, h.x, h.y + 22); g.fillStyle = '#12354b'; g.fillText(h.n, h.x, h.y + 22); }
    hits.sort((a, b) => b.on - a.on);
  } }); maps.push(map); let fitted = 0; map.fit([33.9, 126.1, 37.8, 129.6]);
  const draw = () => {
    if (tab !== 'live' || !$('#lc')) return; $('#lc').innerHTML = GR.map(x => `<button class="chip ${x[0] === liveG ? 'on' : ''}" data-g="${x[0]}">${x[1]}${L ? ' ' + L.filter(y => !x[0] || y.sport_group === x[0]).length : ''}</button>`).join(''); $$('[data-g]').forEach(b => b.onclick = () => { liveG = b.dataset.g; draw(); });
    const v = vis(); $('#lh').innerHTML = !L ? '입수 중을 볼 수 없어요' : v.length ? `지금 <span style="color:var(--teal2)">${v.length}명</span>이 타고 있어요` : '지금은 아무도 안 타요'; $('#lw').textContent = L ? '방금 확인' : '인터넷 확인';
    $('#ll').innerHTML = v.map(x => { const t = Date.parse(x.started_at), m = Math.max(0, (Date.now() - t) / 6e4 | 0); return `<div class="row" style="padding:10px 16px;border-top:1px solid var(--line)">${icon(x.sport)}<div class="f"><div class="ell" style="font-size:16px;font-weight:800">${x.sail_no ? `<span style="font-size:12px;color:#fff;background:var(--navy);border-radius:6px;padding:1px 7px">${esc(x.sail_no)}</span> ` : ''}${esc(x.nickname)}</div><div class="g ell">${esc(sport(x.sport).name)}${x.spot ? ' · ' + esc(x.spot) : ''}</div></div><div style="text-align:right"><b style="font-size:16px;color:var(--teal2);white-space:nowrap">${m >= 60 ? (m / 60 | 0) + '시간 ' : ''}${m % 60}분</b><div class="g">${clock(t)} 입수</div></div></div>`; }).join('') || `<div class="empty">${L ? '첫 번째로 들어가 볼까요?' : '인터넷 연결을 확인해 주세요'}</div>`;
    const on = C.places.filter(p => v.some(x => x.spot === p.name)); if (on.length && !fitted) { fitted = 1; const a = on.map(p => p.lat), o = on.map(p => p.lon); map.fit([Math.min(...a) - .12, Math.min(...o) - .16, Math.max(...a) + .12, Math.max(...o) + .16]); } map.paint();
  };
  const load = async () => { if (document.hidden) return; L = await open_('live_now'); draw(); }; load(); timer = setInterval(load, 60000);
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
  if (!L) { $('#rl').innerHTML = '<div class="card empty"><b>랭킹을 볼 수 없어요</b>인터넷 연결을 확인해 주세요</div>'; return; } if (!L.length) { $('#rl').innerHTML = `<div class="card empty"><b>아직 아무도 없어요</b>첫 번째 주인공이 되어 보세요!</div>${join()}`; return; }
  const nm = x => club ? x.club : x.nickname, sub = x => club ? `${x.riders}명 · ${x.sessions}번` : x.club || '', mine = x => club ? C.me.club && x.club === C.me.club : C.me.rank && C.me.nick && x.nickname === C.me.nick, top = Math.max(...L.map(num));
  const pod = (x, h, c, z) => x ? `<div class="pod"><div class="ell" style="max-width:100%;font-size:15px;font-weight:900">${esc(nm(x))}</div><div class="ell" style="max-width:100%;font-size:12px;color:#c4d6e2">${esc(sub(x)) || '&nbsp;'}</div><div style="height:${h}px;background:${c}"><span style="font-size:${z}px;line-height:1.05">${x.rank}</span><span style="font-size:14px">${V(x)}</span></div></div>` : '<div class="pod"></div>';
  const i = L.findIndex(mine), row = x => `<div class="row" style="padding:10px 14px;border-radius:16px;background:${mine(x) ? '#dff4f3;box-shadow:inset 0 0 0 2px var(--teal)' : '#fff'}"><b style="width:26px;text-align:center;font-size:18px;color:var(--navy)">${x.rank}</b><div class="f"><div class="ell" style="font-size:16px;font-weight:800">${esc(nm(x))} <span class="g">${mine(x) && !club ? '나' : esc(sub(x))}</span></div><div class="bar"><i style="width:${top ? num(x) / top * 100 : 0}%"></i></div></div><b style="font-size:16px;color:var(--blue);white-space:nowrap">${V(x)}</b></div>`;
  $('#rl').innerHTML = `<section style="padding:16px 14px 0;border-radius:22px;background:var(--navy);color:#fff;display:flex;align-items:flex-end;gap:8px;text-align:center">${pod(L[1], 84, '#cfd8e3', 34)}${pod(L[0], 116, '#ffcf33', 46)}${pod(L[2], 70, '#f0a56b', 30)}</section>${L.slice(3).map(row).join('')}${i > 2 && rk.by === 'distance' ? `<div style="text-align:center;font-size:14px;font-weight:700">3위까지 <b style="color:var(--org)">${(L[2].km - L[i].km).toFixed(1)} km</b> 남았어요!</div>` : ''}${join()}`;
};
const join = () => C.me.rank ? '' : `<div class="card p row"><div class="f"><b>나도 랭킹에 올리기</b><div class="g">거리·시간·최고 속도만 올라가요</div></div>${sw(0, 'rank', '랭킹에 올리기')}</div>`;

/* ───────── 5 내 정보 ───────── */
P.me = () => {
  const m = C.me, n = m.nick || '별명 없음', li = (k, t, v, s = '') => `<button class="li" data-m="${k}"><span class="f"><b>${t}</b>${s ? `<br><span class="g">${s}</span>` : ''}</span><span class="val">${v} ›</span></button>`;
  $('#view').innerHTML = `<div class="top"><h1>내 정보</h1></div><div class="pad"><section class="card p row"><div style="width:62px;height:62px;border-radius:31px;background:var(--navy);color:#fff;display:flex;align-items:center;justify-content:center;font-size:26px;font-weight:900;flex:none">${esc([...(m.nick || '나')][0])}</div><div class="f"><div class="ell" style="font-size:21px;font-weight:900">${esc(n)}</div><div class="g" style="font-size:14px">${esc([m.sail, m.club].filter(Boolean).join(' · ')) || '세일넘버와 클럽을 넣어 보세요'}</div></div><button class="mini" data-m="edit">고치기</button></section>
<section class="card">${li('pair', '갤럭시 워치', ls.get('wl_watch', 0) ? '연결됨' : '연결하기')}<div class="li"><span class="f"><b>입수 중에 보여 주기</b><br><span class="g">별명·종목·스팟 이름</span></span>${sw(m.live, 'live', '입수 중에 보여 주기')}</div><div class="li"><span class="f"><b>랭킹에 올리기</b><br><span class="g">거리·시간·최고 속도</span></span>${sw(m.rank, 'rank', '랭킹에 올리기')}</div></section>
<section class="card">${li('sports', '내 종목', mine().length + '개')}${li('gear', '내 장비', '등록 · 고치기')}${li('unit', '속도 단위', U())}${li('backup', '기록 백업', '파일로 저장', '기록 전부를 압축 파일 하나로')}${li('restore', '백업 불러오기', '파일 고르기', '있던 기록은 그대로 두고 없는 것만 더해요')}</section>
${m.login ? `<button class="btn red" data-m="wipe">서버의 내 정보 지우기</button>` : ''}<div class="g" style="text-align:center">내 위치와 이동 경로는 서버로 보내지 않아요<br><a href="https://github.com/parkjunggyu123/krwind-wear/blob/main/docs/privacy.html" style="color:var(--teal2);display:inline-block;padding:8px">개인정보 안내</a> 버전 ${esc(C.version)}</div></div>`;
  const F = { edit: profile, pair, sports: () => mySports(), restore: () => call('restore'), gear: gearSports, unit: async () => { C.unit = C.unit === 'kmh' ? 'kts' : 'kmh'; await call('unit', { v: C.unit }); P.me(); }, backup: () => R.length ? call('backup') : toast('아직 저장할 기록이 없어요'), wipe: async () => { if (await ask('서버의 내 정보를 지울까요?', '별명과 랭킹에 올린 기록이 모두 지워져요. 연결한 워치에서 올린 것도 지워져요. 폰 안의 기록은 그대로예요.', '모두 지우기', 'red')) { const r = await call('wipe'); if (r.error) toast(r.error); else { C.me = r; ls.set('wl_watch', 0); toast('지웠어요'); } P.me(); } } };
  $$('[data-m]').forEach(b => b.onclick = F[b.dataset.m]); if (m.login) refresh();
};
async function refresh() { const r = await call('refresh'); if (!r || !r.ok) return; const w = r.devices > 1 ? 1 : 0, ch = w !== ls.get('wl_watch', 0) || r.nick !== C.me.nick; C.me = r; ls.set('wl_watch', w); if (ch && !stack.length && $('#sheet').hidden && (tab === 'me' || tab === 'home')) go(tab); }
function profile() {
  if (!C.me.asked) return askPublic().then(() => go(tab)); const m = C.me, d = sheet(`<div class="h2">내 정보 고치기</div><label class="g">별명 (12글자까지)<input class="t" id="p1" maxlength="12" value="${esc(m.nick)}"></label><label class="g">세일넘버 (없으면 비워 두세요)<input class="t" id="p2" maxlength="10" value="${esc(m.sail)}"></label><div class="g">클럽</div><div class="chips" style="padding:0;flex-wrap:wrap">${['', ...C.clubs].map(c => `<button class="chip ${c === m.club ? 'on' : ''}" data-c="${esc(c)}">${esc(c) || '없음'}</button>`).join('')}</div><button class="btn main stick" data-ok style="">저장</button>`); let club = m.club;
  $$('[data-c]', d).forEach(b => b.onclick = () => { club = b.dataset.c; $$('[data-c]', d).forEach(x => x.classList.toggle('on', x === b)); }); $('[data-ok]', d).onclick = async e => { e.target.disabled = true; const r = await call('profile', { nick: $('#p1').value.trim(), sail: $('#p2').value.trim(), club }); e.target.disabled = false; if (r.error) return toast(r.error); C.me = r; shut(); go(tab); toast('저장했어요'); };
}
function gearSports() { const d = sheet(`<div class="h2">어떤 종목의 장비인가요?</div><div class="sports">${C.sports.map(s => `<button data-s="${s.key}"><img src="/res/drawable/${s.icon}.png" alt="">${esc(s.name)}</button>`).join('')}</div>`); $$('[data-s]', d).forEach(b => b.onclick = async () => { if (!(await call('gearOf', { sport: b.dataset.s })).fields.length) return toast('이 종목은 적을 장비가 없어요'); gearEdit(b.dataset.s, gearSports); }); }
async function gearEdit(key, back) {
  const F = (await call('gearOf', { sport: key })).fields.filter(f => f.key !== 'angle'), d = sheet(`<div class="h2">${esc(sport(key).name)} 내 장비</div><p class="g">크기를 숫자로 넣어 두면 기록할 때 골라 쓸 수 있어요</p>${F.map(f => `<div class="card p"><b>${esc(f.label)}</b> <span class="g">${esc(f.unit)}</span><div style="display:flex;flex-wrap:wrap;gap:7px;margin:8px 0">${f.own.map(v => `<button class="chip" style="background:var(--bg)" data-del="${f.key}" data-v="${esc(v)}" aria-label="${esc(v)} 지우기">${esc(v)} ✕</button>`).join('')}</div><div class="row" style="gap:8px"><input class="t" inputmode="decimal" data-i="${f.key}" placeholder="${esc(f.ex)}" aria-label="${esc(f.label)} 크기">${f.key === 'board' ? '<input class="t" inputmode="decimal" data-w placeholder="폭 cm" aria-label="보드 폭">' : ''}<button class="btn main" style="width:76px;flex:none" data-add="${f.key}">추가</button></div></div>`).join('')}<button class="btn teal stick" data-ok style="">다 넣었어요</button>`, null);
  const redo = async () => { const y = d.scrollTop; await gearEdit(key, back); $('#sheet>div').scrollTop = y; };
  $$('[data-add]', d).forEach(b => b.onclick = async () => { const num = $(`[data-i="${b.dataset.add}"]`, d).value.trim(), w = b.dataset.add === 'board' ? $('[data-w]', d).value.trim() : ''; if (!num) return toast('숫자를 먼저 넣어 주세요'); const r = await call('gearAdd', { sport: key, field: b.dataset.add, num, width: w }); if (r.error) return toast(r.error); redo(); });
  $$('[data-del]', d).forEach(b => b.onclick = async () => { await call('gearDel', { sport: key, field: b.dataset.del, v: b.dataset.v }); redo(); }); $('[data-ok]', d).onclick = () => { shut(); if (back) back(); };
}

/* ───────── 6 워치 연결 ───────── */
async function pair() {
  if (!C.me.asked) { await askPublic(); if (!C.me.asked) return; } let v = '', busy = 0; const d = push(`<div class="top"><button class="link" data-back style="font-size:16px;font-weight:800">‹ 뒤로</button></div><div class="pad" style="align-items:center;text-align:center"><div class="watch" style="position:relative;width:190px;height:210px"><div style="position:absolute;left:47px;top:0;width:96px;height:210px;border-radius:26px;background:#2a3947"></div><div style="position:absolute;left:5px;top:15px;width:180px;height:180px;border-radius:90px;background:#000;border:9px solid #6f7f8d;color:#fff;display:flex;flex-direction:column;align-items:center;justify-content:center"><span style="font-size:13px;font-weight:800;color:#22e6c8">폰에 입력하세요</span><span style="font-size:32px;font-weight:900">숫자 6개</span></div></div><div><h1 style="font-size:23px;font-weight:900;color:var(--navy)">워치에 뜬 숫자를 넣어 주세요</h1><p class="g" style="font-size:14px">워치: 설정 → 공개 · 별명 → 폰과 연결</p></div><div class="dig" id="dg"></div><div class="keys">${['1', '2', '3', '4', '5', '6', '7', '8', '9', '', '0', '⌫'].map(k => k ? `<button data-key="${k}" ${k === '⌫' ? 'aria-label="지우기"' : ''}>${k}</button>` : '<span></span>').join('')}</div><p class="g" style="font-size:14px">연결하면 워치로 탄 거리도 랭킹에서 내 이름으로 합쳐져요</p></div>`);
  const draw = () => { $('#dg', d).innerHTML = Array.from({ length: 6 }, (_, i) => `<span class="${i === v.length ? 'cur' : ''}">${v[i] || ''}</span>`).join(''); }; draw();
  $$('[data-key]', d).forEach(b => b.onclick = async () => { if (busy) return; v = b.dataset.key === '⌫' ? v.slice(0, -1) : (v + b.dataset.key).slice(0, 6); draw(); if (v.length < 6) return; busy = 1; toast('연결하는 중'); const r = await call('pair', { code: v }); busy = 0; if (r.error) { v = ''; draw(); return toast(r.error); } C.me = r; ls.set('wl_watch', 1); pop(); toast('워치와 연결했어요!'); });
}

/* ───────── 앱이 부르는 것 ───────── */
window.WL = {
  cb(n, r) { const f = waits.get(n); waits.delete(n); if (f) f(r); }, toast,
  async restored(n) { await reload(); go(tab); toast(n < 0 ? '윈드로그 백업 파일이 아니에요' : n ? `기록 ${n}개를 불러왔어요` : '새로 더할 기록이 없어요'); },
  live(L) { if (!C) return; const was = C.live && (C.live.on || C.live.saving); C.live = L; if (L.on) paintRec(); else if (L.savedId || L.error) { call('seen'); if (recD) { recD = null; stack = []; $('#over').hidden = true; $('#over').replaceChildren(); } reload().then(() => { go('home'); if (L.savedId) { detail(L.savedId); toast('저장했어요!'); } else toast(L.error); }); } else if (L.saving && recD) { $('#r1').textContent = '저장 중'; $('#r2').textContent = ''; } const s = $('.start b'); if (s) s.textContent = L.on ? '기록 중 · 다시 보기' : sport(C.lastSport).name + ' 시작'; void was; },
  back() { if (!$('#sheet').hidden) return shut(); if (stack.length) return pop(); if (tab !== 'home') return go('home'); call('exit'); }
};
document.addEventListener('click', e => {
  if (e.target.id === 'sheet') return shut(); const b = e.target.closest('button'); if (!b) return; const D = b.dataset;
  if (D.tab) go(D.tab); else if ('back' in D) pop(); else if (D.rec) detail(D.rec); else if ('start' in D) startFlow(); else if ('all' in D) allRecords(); else if ('pair' in D) pair(); else if (D.sw) flip(D.sw); else if (D.sp) { setSport(D.sp); go(tab); } else if ('mysp' in D) mySports();
});
document.addEventListener('visibilitychange', () => { if (!document.hidden && C && !stack.length && (tab === 'live' || tab === 'wind')) go(tab); });
(async () => { C = await call('init'); const k = ls.get('wl_sport'); if (k && C.sports.some(s => s.key === k)) C.lastSport = k; await reload(); go('home'); if (C.live.on) recScreen(); else if (C.live.savedId) WL.live(C.live); if (C.me.login) refresh(); if (!ls.get('wl_sports') && !C.live.on) mySports(true); })();
