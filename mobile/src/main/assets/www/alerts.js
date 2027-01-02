'use strict';
/* 알림 설정. 바람 알림의 지역과 조건은 폰(Alerts.kt)에만 저장한다. 클럽·운영자 알림은 이 폰의 알림 주소와 끈 것만 서버에 적는다 (Push.kt).
   방향 칸은 북 0 · 북동 1 … 북서 7, 바람이 불어오는 쪽. runOf 는 WindRule.kt 의 find 와 똑같은 답을 내야 한다 */
const ALL8 = [0, 1, 2, 3, 4, 5, 6, 7], DOW = '일월화수목금토', secOf = d => Math.floor((((d % 360) + 360) % 360 + 22.5) / 45) % 8;
let AL = null;
/* 클럽·운영자 알림은 정식 출시 때 켠다 (테스터 기간에는 너무 자주 울린다). 켤 때: 여기와 Push.kt 의 ON, 서버 settings 의 push_url, 설명서 */
let CLUB_PUSH = false;
/* 스팟 안내에 적힌 좋은 바람과 그 양옆 칸. 안내에 방향이 없으면 빈 목록 */
const goodDirs = n => { const p = place(n), f = p && infoOf(p); return [...new Set([...(f && f.wind || '').replace(/\(.*?\)/g, '').matchAll(/([동서남북]{1,3})풍/g)].map(m => m[1]).filter(k => WDIR[k] != null))]; };
const goodSecs = n => { const G = goodDirs(n).map(k => WDIR[k]); return ALL8.filter(s => G.some(g => { const x = Math.abs(g - s * 45) % 360; return Math.min(x, 360 - x) <= 45; })); };
function runOf(w, d, ms, hours, secs) {
  let best = null, s = -1; for (let h = 7; h <= 19; h++) { const ok = h <= 18 && w[h] != null && w[h] >= ms && (secs.length >= 8 || d[h] != null && secs.includes(secOf(d[h]))); if (ok) { if (s < 0) s = h; } else if (s >= 0) { if (!best || h - s > best[1] - best[0]) best = [s, h]; s = -1; } }
  return best && best[1] - best[0] >= hours ? best : null;
}
/* 이어진 방향은 "남동풍~남서풍", 아니면 하나씩. 네 개부터는 개수만 */
function dirText(x, full) {
  if (x.secs.length >= 8) return '방향 상관없이'; const S = x.secs, N = ALL8.map(i => DIR[i] + '풍'), st = S.filter(s => !S.includes((s + 7) % 8));
  if (x.dir === 'good' && !full) return goodDirs(x.n).slice(0, 2).join('·') + '풍 쪽'; if (st.length === 1 && S.length > 2) return `${N[st[0]]}~${N[(st[0] + S.length - 1) % 8]}`; return full || S.length < 3 ? S.map(s => N[s]).join(' · ') : `방향 ${S.length}개`;
}
const hourName = h => '저녁 ' + (h - 12) + '시', isAll = a => a.length === 7, dayText = a => isAll(a) ? '모든 요일' : [1, 2, 3, 4, 5, 6, 0].filter(d => a.includes(d)).map(d => DOW[d]).join(' · ');
const asw = (on, k, l) => `<button class="sw ${on ? 'on' : ''}" role="switch" aria-checked="${!!on}" aria-label="${esc(l)}" data-al="${k}"><i></i></button>`;
async function alSave() { AL.spots = AL.spots.map(s => { const p = place(s.n); return p ? { ...s, la: p.lat, lo: p.lon } : s; }); const r = await call('alertsSave', AL); if (r && r.spots) AL = r; else toast('저장하지 못했어요. 다시 해 주세요'); }
/* 알림 허락은 알림을 켤 때만 묻는다. 거절했으면 폰 설정으로 보낸다 */
async function alAllow(go_) { if (AL.allowed) return true; const r = await call('alertsAsk'); AL.allowed = !!(r && r.allowed); if (!AL.allowed && go_) call('alertsPhone'); return AL.allowed; }
const alOff = () => AL.allowed ? '' : `<button class="card p row" data-allow style="width:100%;text-align:left;gap:12px;background:#fff1cc"><span style="font-size:24px">🔕</span><span class="f"><b style="font-size:16px">폰에서 알림이 꺼져 있어요</b><br><span class="g">눌러서 윈드로그 알림을 켜 주세요</span></span><span class="val">켜기 ›</span></button>`;
const alSum = () => { const L = AL.spots.filter(s => s.on); return L.length ? `${esc(short(L[0].n))}${L.length > 1 ? ` 외 ${L.length - 1}곳` : ''} · 전날 ${hourName(AL.hour)}` : AL.spots.length ? '잠깐 꺼 두었어요' : '바람이 불기 전날 알려 드려요'; };
const alTop = () => stack[stack.length - 1], alShow = d => { const s = stack.find(x => x.d === d); if (s && s.show) s.show(); };

async function alertPage() {
  if (C.me.login && !C.club) await loadClub();   // 클럽장·운영자 칸을 보여 줄지
  AL = await call('alerts'); if (!AL || !AL.spots) return toast('잠시 뒤 다시 해 주세요');
  const d = push(`${pageTop('알림')}<div class="pad" data-alp></div>`), box = $('[data-alp]', d), row = (t, s, k) => `<div class="li"><span class="f"><b>${t}</b><br><span class="g">${s}</span></span>${asw(AL[k], k, t)}</div>`, hd = t => `<div class="g" style="font-weight:800;margin:4px 4px -4px">${t}</div>`;
  const draw = () => {
    const K = C.club || {}, sec = (t, h) => h ? `${hd(t)}<section class="card">${h}</section>` : ''; box.innerHTML = `${alOff()}<button class="card p row" data-w style="width:100%;text-align:left;gap:13px;background:#e3f4f4"><span style="font-size:30px">💨</span><span class="f"><b style="font-size:17px">바람 알림</b><br><span class="g">${alSum()}</span></span><span class="val">${AL.spots.length ? '고치기' : '만들기'} ›</span></button>${hd('기록할 때')}<section class="card">${row('끝내기를 잊었을 때', '30분 동안 안 움직이면 알려 드려요', 'stop')}${row('워치 기록이 왔을 때', '폰에 저장되면 알려 드려요', 'watch')}</section>${sec('우리 클럽', !CLUB_PUSH ? '' : (C.me.login && C.me.club ? row('오늘 첫 입수', '하루에 한 번, 처음 들어간 사람만', 'first') : '') + (K.chief ? row('새 회원', '누가 우리 클럽을 고르면 · 클럽장만 보여요', 'join') : ''))}${sec('운영자에게만 보여요', CLUB_PUSH && K.admin ? row('클럽장 신청', '실명은 알림에 안 나와요', 'op_chief') + row('신고', '프로필·클럽 소개 신고', 'op_report') + row('건의·문의', '스팟 등록 요청도 함께', 'op_ask') : '')}${hd('소식')}<section class="card">${row('창단 테스터 배지 지키기', '처음부터 다시 세기 전에 한 번', 'badge')}</section><p class="g" style="text-align:center;line-height:1.6">밤 9시부터 아침 8시까지는 보내지 않아요<br>끝내기 알림만 예외예요${CLUB_PUSH && (C.me.login && C.me.club || K.admin) ? '<br>클럽·운영자 알림은 밤에는 소리 없이 와요' : ''}</p>`;
    $('[data-w]', box).onclick = windAlerts; alWire(box, draw); $$('[data-al]', box).forEach(b => b.onclick = async () => { const k = b.dataset.al; AL[k] = !AL[k]; draw(); await alSave(); if (AL[k]) await alAllow(); draw(); });
  }; alTop().show = draw; draw();
}
const alWire = (box, draw) => { const b = $('[data-allow]', box); if (b) b.onclick = async () => { await alAllow(1); draw(); }; };

function windAlerts() {
  const d = push(`${pageTop('바람 알림')}<div class="pad" data-alw></div>`), box = $('[data-alw]', d);
  const draw = () => {
    const one = (s, i) => `<section class="card p"><div class="row"><div class="f"><b style="font-size:17px">${esc(s.n)}</b><div class="g">${esc((place(s.n) || {}).region || '내가 추가한 곳')}</div></div>${asw(s.on, i, s.n + ' 바람 알림')}</div><div class="row" style="gap:8px;margin-top:11px;flex-wrap:wrap${s.on ? '' : ';opacity:.55'}"><span class="alc t">💨 ${s.ms} m/s 이상</span><span class="alc">🧭 ${esc(dirText(s))}</span><button class="mini" data-ed="${i}" style="margin-left:auto">고치기</button></div></section>`;
    box.innerHTML = `${alOff()}<div class="sb" style="padding:0 4px"><h2 class="h2">알림 받을 지역</h2><span class="g">${AL.spots.length} / 5곳</span></div>${AL.spots.map(one).join('') || '<div class="card empty"><b>아직 고른 지역이 없어요</b>자주 가는 곳을 골라 두면<br>바람이 불기 전날 알려 드려요</div>'}${AL.spots.length < 5 ? '<button class="btn" data-add style="color:var(--teal2)">＋ 지역 추가하기</button>' : ''}<section class="card"><button class="li" data-h><span class="f"><b>언제 알려 드릴까요?</b><br><span class="g">다음 날 예보를 보고 알려 드려요</span></span><span class="val">${hourName(AL.hour)} ›</span></button><button class="li" data-dy><span class="f"><b>타는 요일만</b><br><span class="g">고른 요일의 바람만 알려 드려요</span></span><span class="val">${dayText(AL.days)} ›</span></button></section>${AL.spots.some(s => s.on) ? '<button class="btn" data-try>내일 예보로 지금 한번 받아 보기</button>' : ''}<p class="g" style="text-align:center;line-height:1.6">바람 화면에서 고른 대표 예보로 봐요<br>폰이 절전 중이면 조금 늦게 올 수 있어요<br>기상특보는 따로 꼭 확인해 주세요</p>`;
    alWire(box, draw); $$('[data-ed]', box).forEach(b => b.onclick = () => editSpot(AL.spots[b.dataset.ed], () => alShow(d))); { const a = $('[data-add]', box); if (a) a.onclick = () => addSpot(() => alShow(d)); }
    $$('[data-al]', box).forEach(b => b.onclick = async () => { const s = AL.spots[b.dataset.al]; s.on = !s.on; const on = s.on; draw(); await alSave(); if (on) await alAllow(); draw(); });
    $('[data-h]', box).onclick = () => { const q = sheet(`<div class="h2">언제 알려 드릴까요?</div><p class="g" style="font-size:15px">다음 날 예보를 보고 알려 드려요</p><section class="card">${[17, 18, 19, 20].map(h => `<button class="li" data-x="${h}"><span class="f"><b>${hourName(h)}</b></span>${h === AL.hour ? '<span class="val">지금</span>' : ''}</button>`).join('')}</section><button class="btn" data-n>취소</button>`); $('[data-n]', q).onclick = shut; $$('[data-x]', q).forEach(b => b.onclick = async () => { AL.hour = +b.dataset.x; shut(); draw(); await alSave(); draw(); }); };
    $('[data-dy]', box).onclick = () => daySheet(draw);
    { const t = $('[data-try]', box); if (t) t.onclick = async () => { if (!await alAllow(1)) return draw(); t.disabled = true; t.textContent = '예보를 보는 중'; const r = await call('alertsTry'); draw(); toast(!r ? '잠시 뒤 다시 해 주세요' : r.sent ? `알림 ${r.sent}개를 보냈어요` : r.fail ? '예보를 받지 못했어요. 인터넷을 확인해 주세요' : '내일은 조건에 맞는 곳이 없어요'); }; }
  }; alTop().show = draw; draw();
}
function daySheet(done) {
  let D = [...AL.days]; const q = sheet(`<div class="h2">타는 요일</div><p class="g" style="font-size:15px">고른 요일에 바람이 불 때만 전날 알려 드려요</p><div class="seg"><button data-q="0123456">모든 요일</button><button data-q="06">토 · 일</button></div><div class="ald">${[1, 2, 3, 4, 5, 6, 0].map(i => `<button data-x="${i}">${DOW[i]}</button>`).join('')}</div><button class="btn main" data-ok>저장</button><button class="btn" data-n>취소</button>`);
  const f = () => { D.sort(); $$('[data-x]', q).forEach(b => { const on = D.includes(+b.dataset.x); b.classList.toggle('on', on); b.setAttribute('aria-pressed', on); }); $$('[data-q]', q).forEach(b => b.classList.toggle('on', b.dataset.q === D.join(''))); }; f();
  $$('[data-x]', q).forEach(b => b.onclick = () => { const x = +b.dataset.x; if (D.includes(x)) { if (D.length === 1) return toast('하루는 골라야 해요'); D = D.filter(y => y !== x); } else D.push(x); f(); }); $$('[data-q]', q).forEach(b => b.onclick = () => { D = [...b.dataset.q].map(Number); f(); });
  $('[data-n]', q).onclick = shut; $('[data-ok]', q).onclick = async () => { AL.days = D; shut(); done(); await alSave(); done(); };
}
/* 지역 고르기: 자주 쓰는 곳이 먼저, 해외와 내 장소도 찾을 수 있다 */
function addSpot(done) {
  const had = new Set(AL.spots.map(s => s.n)), first = [...new Set([base().name, ...favs(), ...ls.get('wl_recent', []), ...C.places.filter(p => p.own).map(p => p.name), ...spots().slice(0, 12).map(p => p.name)])].map(place).filter(p => p && !p.pin && !had.has(p.name));
  const q = sheet(`<div class="h2">어디 바람을 알려 드릴까요?</div><input class="t" placeholder="이름이나 지역 (예: 통영, 베트남)" aria-label="이름이나 지역으로 찾기"><div class="card" data-l></div><button class="btn stick" data-n>취소</button>`), f = () => {
    const t = $('input', q).value.trim(), L = t ? C.places.filter(p => !p.pin && !had.has(p.name) && [p.name, p.region, p.country].some(x => x.includes(t))).slice(0, 40) : first;
    $('[data-l]', q).innerHTML = L.map(p => `<button class="li" data-b="${esc(p.name)}">${mark(p)}<span class="f"><b>${esc(p.name)}</b><br><span class="g">${esc(p.region)}${p.country !== '한국' && !p.own ? ' · ' + esc(p.country) : ''}</span></span></button>`).join('') || `<div class="empty">${had.size && t && C.places.some(p => had.has(p.name) && p.name.includes(t)) ? '이미 넣은 곳이에요' : '찾는 곳이 없어요'}</div>`;
    $$('[data-b]', q).forEach(b => b.onclick = () => { const p = place(b.dataset.b), g = goodSecs(p.name); shut(); editSpot({ n: p.name, la: p.lat, lo: p.lon, ms: 6, h: 2, dir: g.length ? 'good' : 'any', secs: g.length ? g : ALL8, on: true }, done, 1); });
  }; $('input', q).oninput = f; $('[data-n]', q).onclick = shut; f();
}
/* 지역 하나의 조건. fresh = 새로 넣는 중 */
function editSpot(src, done, fresh, draft) {
  const s = draft || { ...src, secs: [...src.secs] }; let fc = null;
  const q = sheet(`<div class="h2" style="font-size:21px">${esc(short(s.n))} 바람 알림</div><div class="card p"><div class="sb"><b>이만큼 불면 알려 주세요</b><b data-ms style="color:var(--teal2);font-size:22px;font-weight:900;white-space:nowrap"></b></div><input type="range" min="3" max="15" step="1" value="${s.ms}" aria-label="바람 세기" style="margin-top:12px"><div class="sb g"><span>3 약해요</span><span>9 세요</span><span>15 아주 세요</span></div></div><div class="card p"><b>몇 시간 넘게 불 때</b><div class="row" style="gap:8px;margin-top:10px">${[1, 2, 3].map(h => `<button class="chip" data-h="${h}" style="flex:1;text-align:center">${h}시간</button>`).join('')}</div></div><button class="card li" data-dir><span class="f"><b>바람 방향</b><br><span class="g">${esc(dirText(s, 1))}</span></span><span class="val">바꾸기 ›</span></button><p class="g" data-pv style="text-align:center;min-height:44px;line-height:1.5">예보를 보는 중</p><button class="btn main" data-ok>저장</button>${fresh ? '<button class="btn" data-n>취소</button>' : '<button class="btn red" data-x>이 지역 빼기</button>'}`);
  const pv = () => { $('[data-ms]', q).textContent = s.ms + ' m/s 이상'; $$('[data-h]', q).forEach(b => { const on = +b.dataset.h === s.h; b.classList.toggle('on', on); b.style.background = on ? '' : 'var(--bg)'; b.setAttribute('aria-pressed', on); });
    const e = $('[data-pv]', q); if (!fc) return; const M = mdRows(fc, mdMain()) || Object.values(fc.m)[0], L = []; for (let i = 1; i <= 7; i++) { const t = fc.time[i * 24]; if (!t) break; const x = new Date(t).getDay(); if (AL.days.includes(x) && runOf(M.w.slice(i * 24, i * 24 + 24), M.d.slice(i * 24, i * 24 + 24), s.ms, s.h, s.secs)) L.push(DOW[x]); }
    e.innerHTML = L.length ? `지금 예보라면 다음 7일 중 <b style="color:var(--teal2)">${L.length}일</b> 알림이 와요<br>${L.join(' · ')}요일 바람` : `지금 예보라면 다음 7일 동안 알림이 없어요<br>세기를 낮추거나 방향을 넓혀 보세요`; };
  $('input', q).oninput = e => { s.ms = +e.target.value; pv(); }; $$('[data-h]', q).forEach(b => b.onclick = () => { s.h = +b.dataset.h; pv(); }); pv();
  $('[data-dir]', q).onclick = () => dirSheet(s, x => editSpot(src, done, fresh, x)); { const n = $('[data-n]', q); if (n) n.onclick = shut; }
  $('[data-ok]', q).onclick = async () => { const i = AL.spots.findIndex(x => x.n === s.n); if (i >= 0) AL.spots[i] = s; else { if (AL.spots.length >= 5) return toast('5곳까지 고를 수 있어요'); AL.spots.push(s); } shut(); await alSave(); if (s.on) await alAllow(); done(); toast('저장했어요'); };
  { const x = $('[data-x]', q); if (x) x.onclick = async () => { if (!await ask('이 지역을 뺄까요?', `${esc(short(s.n))} 바람 알림이 더 오지 않아요`, '빼기', 'red')) return editSpot(src, done, fresh, s); AL.spots = AL.spots.filter(y => y.n !== s.n); await alSave(); done(); toast('뺐어요'); }; }
  weather(place(s.n) || { name: s.n, lat: s.la, lon: s.lo }).then(w => { if (!q.isConnected) return; if (w) { fc = w; pv(); } else $('[data-pv]', q).textContent = '인터넷이 연결되면 며칠이나 오는지 미리 볼 수 있어요'; });
}
/* 나침반: 바람이 불어오는 쪽 8칸 */
function dirSheet(s, back) {
  const G = goodSecs(s.n); let m = s.dir, own = s.dir === 'own' ? [...s.secs] : []; const pt = (a, r) => `${(150 + r * Math.sin(a * D2R)).toFixed(1)} ${(150 - r * Math.cos(a * D2R)).toFixed(1)}`, seg = k => { const a = k * 45 - 21.5, b = k * 45 + 21.5; return `M${pt(a, 138)}A138 138 0 0 1 ${pt(b, 138)}L${pt(b, 62)}A62 62 0 0 0 ${pt(a, 62)}Z`; };
  const q = sheet(`<div class="h2" style="font-size:21px">${esc(short(s.n))} 바람 방향</div><div class="seg">${[['any', '상관없이'], ...(G.length ? [['good', '좋은 방향']] : []), ['own', '직접 고르기']].map(([k, t]) => `<button data-t="${k}">${t}</button>`).join('')}</div><div class="card p"><svg class="cmp" viewBox="0 0 300 300">${ALL8.map(k => `<g data-c="${k}" role="button" tabindex="0" aria-label="${DIR[k]}풍"><path d="${seg(k)}"/><text x="${pt(k * 45, 100).split(' ')[0]}" y="${+pt(k * 45, 100).split(' ')[1] + 6}" font-size="${k % 2 ? 16 : 19}">${DIR[k]}</text></g>`).join('')}<circle cx="150" cy="150" r="52" fill="#fff" stroke="#dde4ec" stroke-width="2"/><path d="M133 160L150 126l17 34-17-9z" fill="#12354b"/><text x="150" y="182" font-size="12" style="fill:#5b6a77">내 자리</text></svg><p data-p style="text-align:center;font-size:15.500px;line-height:1.55;font-weight:600;margin-top:10px;min-height:48px"></p></div><p class="g" style="text-align:center">바람이 <b>불어오는 쪽</b>이에요</p><button class="btn main" data-ok>이대로 하기</button><button class="btn" data-n>돌아가기</button>`);
  const T = t => `<b style="color:var(--teal2)">${t}</b>`, sel = () => m === 'any' ? ALL8 : m === 'good' ? G : own;
  const f = () => { const S = sel(); $$('[data-t]', q).forEach(b => b.classList.toggle('on', b.dataset.t === m)); $$('[data-c]', q).forEach(g => { const on = S.includes(+g.dataset.c); g.classList.toggle('on', on); g.setAttribute('aria-pressed', on); });
    $('[data-p]', q).innerHTML = m === 'any' ? `방향은 안 보고 ${T('세기와 시간')}만 봐요` : m === 'good' ? `이 스팟은 ${T(goodDirs(s.n).map(k => k + '풍').join(' · '))}이 좋아요<br>${S.length >= 8 ? '모든 방향을' : T(dirText({ n: s.n, secs: S }, 1)) + '까지 넓혀서'} 알려 드려요` : S.length ? `${T(S.map(k => DIR[k] + '풍').join(' · '))}일 때만 알려 드려요<br>다시 누르면 빠져요` : '원하는 방향을 눌러 주세요<br>여러 개 고를 수 있어요'; };
  const tap = k => { if (m !== 'own') { own = m === 'good' ? [...G] : []; m = 'own'; } own = own.includes(k) ? own.filter(x => x !== k) : [...own, k].sort(); f(); };
  $$('[data-t]', q).forEach(b => b.onclick = () => { m = b.dataset.t; f(); }); $$('[data-c]', q).forEach(g => { g.onclick = () => tap(+g.dataset.c); g.onkeydown = e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); tap(+g.dataset.c); } }; });
  $('[data-n]', q).onclick = () => back(s); $('[data-ok]', q).onclick = () => { const S = sel(); if (!S.length) return toast('방향을 하나는 골라 주세요'); back({ ...s, dir: m, secs: [...S] }); }; f();
}
/* 내 장소를 지우면 그곳 알림도 지운다 */
async function dropAlert(n) { const a = await call('alerts'); if (!a || !a.spots || !a.spots.some(s => s.n === n)) return; AL = a; AL.spots = AL.spots.filter(s => s.n !== n); await alSave(); }
/* 배지를 아직 못 받은 사람에게만 "지켜 주세요" 알림을 준비한다 */
const tellBadge = () => { const L = C.look; call('alertsBadge', { need: !!(C.me.login && C.me.nick && L && L.tester_on && !(L.badges || []).some(b => b.k === 'tester')) }); };
/* 알림을 눌러서 들어왔을 때 */
async function openWhere(w) {
  const i = w.indexOf(':'), k = i < 0 ? w : w.slice(0, i), v = i < 0 ? '' : w.slice(i + 1); if (k === 'home' && C.live && C.live.on) return recD ? 0 : recScreen();
  if (recD) return; shut(); while (stack.length) pop();
  if (k === 'wind') { const [day, ...r] = v.split('|'), n = r.join('|'); if (!place(n)) return go('wind'); const t = new Date(); see(n); dayNow = Math.max(0, Math.min(7, Math.round((new Date(day + 'T00:00') - new Date(t.getFullYear(), t.getMonth(), t.getDate())) / 864e5) || 0)); go('wind'); }
  else if (k === 'alert') { go('me'); await alertPage(); if (!AL) return; windAlerts(); const d = alTop().d, s = AL.spots.find(x => x.n === v); if (s) editSpot(s, () => alShow(d)); }
  else if (k === 'rec' || k === 'memo') { await reload(); go('home'); if (!R.some(r => r.id === v)) return; await detail(v); if (k === 'memo') { const b = $('#over [data-mm]'); if (b) b.click(); } }
  else if (k === 'live') go('live');
  else if (k === 'club') go('me');
  else if (k === 'admin') { go('me'); admin(); }
  else go('home');
}
/* 폰 설정에서 알림을 켜고 돌아오면 노란 줄을 없앤다 */
document.addEventListener('visibilitychange', async () => { if (document.hidden || !AL || !stack.some(s => $('[data-alp],[data-alw]', s.d))) return; const a = await call('alerts'); if (a && a.allowed !== AL.allowed) { AL.allowed = a.allowed; const t = alTop(); if (t && t.show && $('[data-alp],[data-alw]', t.d)) t.show(); } });
