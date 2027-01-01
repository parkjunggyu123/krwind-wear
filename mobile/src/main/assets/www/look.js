'use strict';
/* 프로필: 그림(글자·사진), 배경, 배지. 그림은 모두 새로 그린 것이다.
   서버가 아직 모르거나 인터넷이 없으면 세일넘버나 별명 첫 글자로 보여 준다 */
let gid = 0;
const FCOL = ['#12354b', '#0d8186', '#1c5cb8', '#c04607', '#c93a5c', '#6b4bc4'];
const wv = (y, a, c) => `<path d="M0 ${y}q25-${a} 50 0t50 0 50 0 50 0 50 0 50 0 50 0 50 0V160H0z" fill="${c}"/>`;
const BGS = {
  day: ['한낮 바다', '#8fdcff', '#d9f5ff', '<circle cx="70" cy="34" r="17" fill="#fff3b8"/><path d="M250 40q10-16 26-6 16-10 26 6z" fill="#fff" opacity=".9"/>' + wv(84, 7, '#35b6cf') + wv(106, 9, '#1690b4') + wv(130, 8, '#0c6a92')],
  sunset: ['노을', '#ffb45e', '#f0607a', '<circle cx="292" cy="62" r="24" fill="#ffeab0"/>' + wv(92, 8, '#7a3f7d') + wv(112, 9, '#4a2f6b') + wv(134, 8, '#2b2350')],
  night: ['밤바다', '#0a1c33', '#1f4a72', '<circle cx="272" cy="38" r="17" fill="#f7efc9"/><circle cx="280" cy="33" r="15" fill="#122e4c"/><g fill="#fff"><circle cx="50" cy="26" r="1.700"/><circle cx="105" cy="50" r="1.300"/><circle cx="150" cy="20" r="1.700"/><circle cx="215" cy="44" r="1.300"/><circle cx="240" cy="18" r="1.500"/></g>' + wv(98, 7, '#14406a') + wv(120, 8, '#0d2e50')],
  wave: ['큰 파도', '#c9f1ee', '#7fd6d2', '<path d="M0 160V70C70 0 170-6 214 40c-36-12-70 4-66 34 4 28 60 34 220 26v60z" fill="#0d979c"/><path d="M8 84C74 22 150 12 190 32" fill="none" stroke="#fff" stroke-width="7" stroke-linecap="round" opacity=".85"/>' + wv(134, 8, '#086066')],
  sail: ['돛', '#12354b', '#0d6f78', '<g fill="#fff" opacity=".15"><path d="M60 8c44 34 58 74 54 112H60z"/><path d="M175 26c34 28 46 58 42 94h-42z"/><path d="M280 0c48 38 62 80 58 120h-58z"/></g>' + wv(124, 8, '#0b2536')],
  wind: ['바람길', '#ffcf5a', '#ff9a3c', '<g fill="none" stroke="#fff" stroke-width="8" stroke-linecap="round" opacity=".55"><path d="M10 40h190c34 0 34-30 10-30M60 72h230c40 0 42 40 12 40M0 104h180"/></g>'],
  crew: ['창단 테스터', '#173f5a', '#071b28', '<g fill="#ffc935"><path d="M184 16c34 26 48 58 46 92h-46z"/><path d="M174 40c-22 22-33 44-36 68h36z" opacity=".65"/></g><g fill="none" stroke="#ffc935" stroke-width="2" opacity=".4"><path d="M20 30h70M8 52h54M290 26h66M310 48h46"/></g>' + wv(116, 8, '#c99210') + wv(128, 8, '#0d2c40')]
};
const bgSvg = k => { const b = BGS[k] || BGS.day, i = ++gid; return `<svg viewBox="0 0 368 150" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><defs><linearGradient id="bg${i}" x2="0" y2="1"><stop stop-color="${b[1]}"/><stop offset="1" stop-color="${b[2]}"/></linearGradient></defs><rect width="368" height="160" fill="url(#bg${i})"/>${b[3]}</svg>`; };

/* 배지: 이름, 받는 방법, 색, 그림 */
const SAILB = '<path d="M31 14c9 7 13 17 13 27H31z" fill="@"/><path d="M28 20c-6 6-9 13-10 21h10z" fill="@" opacity=".65"/><path d="M15 46c5 4 9 4 13 1 4 3 9 3 13 0 3 2 5 2 8 1" fill="none" stroke="@" stroke-width="3" stroke-linecap="round"/>';
const kmB = n => `<text x="31" y="38" text-anchor="middle" font-size="${n.length < 4 ? 19 : 15}" font-weight="900" fill="@">${n}</text><text x="31" y="49" text-anchor="middle" font-size="9" font-weight="800" fill="@">km</text>`;
const BDG = {
  tester: ['창단 테스터', '출시 전에 14일 동안 함께한 한정판 배지'],
  speedking: ['스피드왕', '한 해 동안 가장 빨랐던 사람'],
  distking: ['거리왕', '한 해 동안 가장 멀리 탄 사람'],
  first: ['첫 입수', '첫 기록을 랭킹에 올렸어요', '#22b8b4', '#08696d', '#ffffff', '<path d="M12 40c8-18 24-24 34-10-7-3-13 1-12 8 3 4 9 4 14 2M12 47c6 4 10 4 14 1 5 3 9 3 13 0 4 2 7 2 10 1" fill="none" stroke="@" stroke-width="3.600" stroke-linecap="round" stroke-linejoin="round"/>'],
  km100: ['100km', '모두 더해 100km를 달렸어요', '#5a9bf0', '#1c4f9f', '#ffffff', kmB('100')],
  km1000: ['1,000km', '모두 더해 1,000km를 달렸어요', '#ffe07a', '#d99a06', '#5c3a00', kmB('1000')]
};
const EDGE = Array.from({ length: 24 }, (_, n) => { const r = n % 2 ? 27.4 : 30, t = n * Math.PI / 12; return (31 + r * Math.sin(t)).toFixed(1) + ',' + (31 - r * Math.cos(t)).toFixed(1); }).join(' ');
const TOP3 = ['tester', 'speedking', 'distking'];
/* 배지에 적는 글자: 창단 테스터는 번호, 연도 왕은 해 */
const tagOf = b => b.no ? 'No.' + String(b.no).padStart(3, '0') : b.y ? String(b.y) : '';
const lineOf = b => b.y ? `${b.y}년 ${sport(b.s).name}에서 ${b.k === 'speedking' ? '가장 빨랐어요' : '가장 멀리 탔어요'}` : b.no ? `${b.no}번째 창단 테스터예요. 14일 동안 함께해 주셨어요` : BDG[b.k][1];
const badge = (k, s, t = '') => { const b = BDG[k]; if (!b) return ''; if (TOP3.includes(k)) return topBadge(k, s, t); const i = ++gid; return `<svg width="${s}" height="${s}" viewBox="0 0 62 62" role="img" aria-label="${b[0]} 배지" style="flex:none;display:block"><defs><linearGradient id="bd${i}" x2="0" y2="1"><stop stop-color="${b[2]}"/><stop offset="1" stop-color="${b[3]}"/></linearGradient></defs><polygon points="${EDGE}" fill="url(#bd${i})" stroke="url(#bd${i})" stroke-width="2" stroke-linejoin="round"/><circle cx="31" cy="31" r="24" fill="none" stroke="${b[4]}" stroke-width="1.500" opacity=".6"/>${b[5].replace(/@/g, b[4])}</svg>`; };

/* 얼굴: 사진 → 정한 글자 → 세일넘버(6글자까지) → 별명 첫 글자 */
const faceText = x => x.text || (x.sail_no && [...x.sail_no].length <= 6 ? x.sail_no : [...(x.nickname || '나')][0]);
function face(x, s, ring = '') {
  if (x.shot) return `<span class="fc" style="width:${s}px;height:${s}px;${ring}"><img src="${x.shot}" alt=""></span>`;
  if (x.photo) return `<span class="fc" data-ph="${esc(x.photo)}" style="width:${s}px;height:${s}px;${ring}">${PH.has(x.photo) ? `<img src="${PH.get(x.photo)}" alt="">` : ''}</span>`;
  const t = faceText(x), w = [...t].reduce((a, c) => a + (c > '\u2e80' ? 1 : /[MW]/.test(c) ? .95 : /[ .\-il1]/.test(c) ? .45 : .66), 0), f = Math.min(34, 54 / w);
  return `<span class="fc" style="width:${s}px;height:${s}px;${ring}"><svg viewBox="0 0 64 64" aria-hidden="true"><rect width="64" height="64" fill="${FCOL[x.color] || FCOL[0]}"/><path d="M0 50q8-5 16 0t16 0 16 0 16 0v14H0z" fill="#fff" opacity=".16"/><text x="32" y="${(32 + f * .36).toFixed(1)}" text-anchor="middle" font-size="${f.toFixed(1)}" font-weight="900" fill="#fff">${esc(t)}</text></svg></span>`;
}
const cover = (x, h) => `<div class="cov" style="height:${h}px" ${!x.bgShot && x.bg_photo ? `data-ph="${esc(x.bg_photo)}"` : ''}>${x.bgShot ? `<img src="${x.bgShot}" alt="">` : x.bg_photo && PH.has(x.bg_photo) ? `<img src="${PH.get(x.bg_photo)}" alt="">` : bgSvg(x.bg)}</div>`;

/* 사진은 번호로 한 번만 받아 온다(바꾸면 번호가 달라진다) */
const PH = new Map(), PHW = new Set();
async function fillPhotos(root, own) {
  const set = () => $$('[data-ph]', root).forEach(e => { const u = PH.get(e.dataset.ph); if (u && !$('img', e)) e.innerHTML = `<img src="${u}" alt="">`; }); set();
  const need = [...new Set($$('[data-ph]', root).map(e => e.dataset.ph))].filter(i => !PH.has(i) && !PHW.has(i)); need.forEach(i => PHW.add(i));
  for (let i = 0; i < need.length; i += 20) {
    const ids = need.slice(i, i + 20), b = { p_ids: ids }, L = own ? (await call('look', { fn: 'photos_get', body: b }) || {}).data : await open_('photos_get', b);
    if (Array.isArray(L)) for (const x of L) if (/^[A-Za-z0-9+/=]+$/.test(x.data)) PH.set(x.id, 'data:image/jpeg;base64,' + x.data);
    ids.forEach(x => PHW.delete(x)); set();
  }
}

/* 목록에 나온 사람들의 얼굴과 배지 */
const FC = new Map(), faceOf = x => FC.get(x.nickname) || { nickname: x.nickname, sail_no: x.sail_no };
async function loadFaces(L) {
  const names = [...new Set(L.map(x => x.nickname))]; if (!names.length) return;
  const r = await open_('faces', { p_names: names }); if (Array.isArray(r)) for (const f of r) FC.set(f.nickname, { ...f, text: f.face_text });
}
/* 내가 차단한 사람. 이 폰에만 둔다 */
const blocks = () => ls.get('wl_block', []), blocked = n => { const f = FC.get(n), L = blocks(); return L.some(b => b.n === n || f && f.pub === b.p); };
const nameOf = x => blocked(x.nickname) ? '차단한 사람' : x.nickname, wornOf = (x, s) => blocked(x.nickname) ? '' : badge(faceOf(x).worn, s), picOf = (x, s, ring) => face(blocked(x.nickname) ? { text: '–' } : faceOf(x), s, ring);

/* 배경 → 얼굴 → 이름 → 배지 한 줄. 내 정보·프로필·꾸미기가 함께 쓴다 */
const medals = (B, s = 58) => B.length ? `<div class="mds">${B.map(b => `<button data-bd="${esc(JSON.stringify(b))}">${badge(b.k, TOP3.includes(b.k) ? s + 8 : s)}<span>${BDG[b.k][0]}</span></button>`).join('')}</div>` : '';
const known = o => (o.badges || []).filter(b => BDG[b.k]);
const headCard = (o, sub, h = 118) => `${cover(o, h)}<div class="who"><div class="wf">${face(o, 92, 'border:4px solid #fff')}</div><div class="wn">${esc(o.nickname)}${o.chief ? ` ${CHIEF}` : ''}</div>${sub ? `<div class="g" style="font-size:14px">${esc(sub)}</div>` : ''}${medals(known(o))}</div>`;
const wireBadges = d => $$('[data-bd]', d).forEach(b => b.onclick = () => badgeSheet(JSON.parse(b.dataset.bd)));
const dayStr = s => { const m = /^(\d+)-(\d+)-(\d+)/.exec(s || ''); return m ? `${+m[1]}년 ${+m[2]}월 ${+m[3]}일` : ''; };
function badgeSheet(q, back) { const b = BDG[q.k]; if (!b) return; const e = sheet(`<div style="display:flex;flex-direction:column;align-items:center;text-align:center;gap:6px;padding:8px 0 4px">${badge(q.k, TOP3.includes(q.k) ? 210 : 132, tagOf(q))}<div class="h2" style="font-size:24px;margin-top:8px">${b[0]}</div><p class="g" style="font-size:16px">${q.how || esc(lineOf(q))}</p>${q.d ? `<p class="g">${dayStr(q.d)}에 받음</p>` : ''}</div><button class="btn main" data-n>닫기</button>`); $('[data-n]', e).onclick = back || shut; }
/* 배지 종류와 받는 방법 */
const HOW = { tester: '정식 출시 전에 들어와 별명을 정하고 14일 동안 이어서 쓴 사람만 받아요. 열흘 넘게 앱을 안 열면 처음부터 다시 세요. 번호는 받은 순서예요', speedking: '윈드포일 · 윈드서핑 · 윙포일마다 한 해에 한 명. 10초 최고 속도로 정해요. 다섯 명 이상 탄 종목만, 다음 해 1월 8일에 정해져요', distking: '윈드포일 · 윈드서핑 · 윙포일 · SUP마다 한 해에 한 명. 한 해 동안 탄 거리로 정해요. 다섯 명 이상 탄 종목만, 다음 해 1월 8일에 정해져요', first: '물 위에서 0.5km 넘게 탄 첫 기록을 랭킹에 올리면 받아요', km100: '랭킹에 올린 거리를 모두 더해 100km', km1000: '랭킹에 올린 거리를 모두 더해 1,000km' };
function allBadges() {
  const have = known(myLook()).map(b => b.k), d = sheet(`<div class="h2" style="font-size:20px">배지 모두 보기</div><section class="card">${Object.keys(BDG).map(k => `<button class="li" data-k="${k}">${badge(k, 46)}<span class="f"><b>${BDG[k][0]}</b><br><span class="g">${BDG[k][1]}</span></span><span class="val">${have.includes(k) ? '받음' : '›'}</span></button>`).join('')}</section><button class="btn main stick" data-n>닫기</button>`);
  $('[data-n]', d).onclick = shut; $$('[data-k]', d).forEach(b => b.onclick = () => badgeSheet({ k: b.dataset.k, y: /king/.test(b.dataset.k) ? new Date().getFullYear() : 0, how: HOW[b.dataset.k] + (b.dataset.k === 'tester' && !have.includes('tester') && C.look && C.look.tester_on ? `<br><b style="color:var(--teal2)">이대로 쓰면 ${dayStr(C.look.tester_on)}부터 받을 수 있어요</b>` : '') }, allBadges));
}

/* 다른 사람 프로필. x 는 스피드왕에서 누른 줄(순위에 쓴 10초 기록) */
async function riderPage(pub, x) {
  const d = push(`<div class="top"><button class="link" data-back style="font-size:16px;font-weight:800">‹ 뒤로</button></div><div class="pad" id="rp"><div class="card empty">프로필을 보는 중</div></div>`), o = await open_('rider_profile', { p_pub: pub }), box = $('#rp', d); if (!box) return;
  if (!o || !o.nickname) { box.innerHTML = '<div class="card empty"><b>프로필을 볼 수 없어요</b>인터넷 연결을 확인해 주세요. 공개를 끈 사람일 수도 있어요</div>'; return; }
  const me = C.look && C.look.pub === pub, bk = blocks().some(b => b.p === pub), q = (t, v, u) => `<div><div class="g">${t}</div><b>${v}<small> ${u}</small></b></div>`;
  box.innerHTML = `<section class="card" style="overflow:hidden">${headCard(bk ? { nickname: '차단한 사람', text: '–', bg: 'day' } : o, bk ? '' : [o.sail_no, o.club && clubBits(o.club)[0]].filter(Boolean).join(' · '))}${o.km != null && !bk ? `<div class="wst">${q('달린 거리', (+o.km).toLocaleString('ko-KR', { maximumFractionDigits: 1 }), 'km')}${q('10초 최고', o.best10 == null ? '–' : spd(o.best10 / 1.852), U())}${q('입수', o.n, '번')}</div>` : ''}${o.avatar && !bk ? `<div class="chv">${cover({ bg: 'day' }, 262)}${charSvg(chRead(o.avatar))}</div>` : ''}</section>${x && x.top_kmh && !bk ? speedCard(x) : ''}${me ? '<button class="btn main" data-deco>내 프로필 꾸미기</button>' : `<div class="row" style="gap:10px"><button class="btn red" data-rep>신고하기</button><button class="btn red" data-blk>${bk ? '차단 풀기' : '차단하기'}</button></div>`}`;
  wireBadges(d); fillPhotos(d);
  if (me) return void ($('[data-deco]', d).onclick = () => decorate());
  $('[data-rep]', d).onclick = () => reportLook(pub, o.nickname);
  $('[data-blk]', d).onclick = async () => {
    if (bk) ls.set('wl_block', blocks().filter(b => b.p !== pub)); else { if (!await ask('이 사람을 차단할까요?', '이 폰에서 이 사람의 별명·사진·배지가 안 보여요. 상대에게는 알리지 않아요. 순위의 숫자는 그대로 있어요.', '차단하기', 'red')) return; ls.set('wl_block', [...blocks(), { p: pub, n: o.nickname }]); }
    pop(); toast(bk ? '차단을 풀었어요' : '차단했어요');
  };
}
const speedCard = x => { const v = k => x[k] == null ? '–' : spd(x[k] / 1.852), dt = x.day ? x.day.split('-').map(Number) : null, sp = C.sports.find(s => s.key === x.sport); return `<section class="card p"><div class="sb"><b class="h2">순위에 쓴 기록 · ${x.rank}위</b><span class="g">${[dt ? `${dt[1]}월 ${dt[2]}일` : '', sp ? sp.name : ''].filter(Boolean).join(' ')}</span></div><div class="t3 sp4">${[['10초', 'best_kmh'], ['5초', 'best5_kmh'], ['2초', 'best2_kmh'], ['최고', 'top_kmh']].map((k, i) => `<div class="tile" ${i ? '' : 'style="background:#dff4f3"'}><div class="g">${k[0]}</div><b style="color:${i ? 'var(--navy)' : 'var(--teal2)'}">${v(k[1])}</b></div>`).join('')}</div><p class="g" style="font-size:14px;margin-top:9px">순위는 10초로 정해요. 최고 속도는 GPS가 잠깐 튀면 높게 나올 수 있어요 (${U()})</p></section>`; };
function reportLook(pub, nick) {
  const d = sheet(`<div class="h2" style="font-size:20px">무엇이 문제인가요?</div><p class="g" style="font-size:15px">${esc(nick)} 님의 프로필을 운영자에게 알려요. 누가 신고했는지는 알리지 않아요</p>${['이상하거나 불쾌한 사진', '남의 사진이나 이름을 쓴 것 같아요', '욕설이나 나쁜 별명', '광고'].map(t => `<button class="btn" data-w="${t}">${t}</button>`).join('')}<button class="btn soft" data-n>취소</button>`);
  $('[data-n]', d).onclick = shut; $$('[data-w]', d).forEach(b => b.onclick = async () => { $$('button', d).forEach(e => e.disabled = true); const r = await call('look', { fn: 'report_look', body: { p_pub: pub, p_why: b.dataset.w } }); $$('button', d).forEach(e => e.disabled = false); if (!r || r.error) return toast(r && r.error || '잠시 뒤 다시 해 주세요'); shut(); toast('신고했어요. 확인하고 조치할게요'); });
}
function blockList() {
  const L = blocks(), d = sheet(`<div class="h2" style="font-size:20px">차단한 사람</div><section class="card">${L.map((b, i) => `<div class="li"><span class="f"><b>${esc(b.n)}</b></span><button class="mini" data-u="${i}">풀기</button></div>`).join('') || '<div class="empty">없어요</div>'}</section><button class="btn main" data-n>닫기</button>`);
  $('[data-n]', d).onclick = () => { shut(); go(tab); }; $$('[data-u]', d).forEach(b => b.onclick = () => { ls.set('wl_block', L.filter((_, i) => i !== +b.dataset.u)); blockList(); });
}

/* ───────── 내 프로필 ───────── */
const myLook = () => ({ ...(C.look || C.me.login && ls.get('wl_look', null) || {}), nickname: C.me.nick || '별명 없음', sail_no: C.me.sail, club: C.me.club });
async function loadLook() {
  if (!C.look) C.look = ls.get('wl_look', null); if (!C.me.login) { C.look = null; tellBadge(); return; }
  const r = await call('look', { fn: 'my_look' }); if (r && r.data && r.data.pub) { C.look = r.data; ls.set('wl_look', r.data); }
  tellBadge();
}
/* 새 배지를 받았으면 한 번만 축하한다 */
function cheer() {
  if (!C.look || !C.look.badges || stack.length || !$('#sheet').hidden || C.live && C.live.on) return; const had = ls.get('wl_badges', []), id = b => b.k + (b.y ? b.y + b.s : b.no || ''), q = known(C.look).find(b => !had.includes(id(b))); if (!q) return; const k = q.k;
  ls.set('wl_badges', [...had, id(q)]); const d = push(`<div class="yay"><div class="y1">새 배지를 받았어요!</div>${badge(k, TOP3.includes(k) ? 250 : 190, tagOf(q))}<div class="y2">${BDG[k][0]}</div><p>${esc(lineOf(q))}</p><button class="btn" data-w style="background:#ffc935">이름 옆에 달기</button><button class="btn" data-back style="background:none;color:#fff">닫기</button></div>`);
  $('[data-w]', d).onclick = async e => { e.currentTarget.disabled = true; const r = await saveLook({ ...C.look, worn: k }); if (r) { toast(r); if ($('[data-w]', d)) $('[data-w]', d).disabled = false; return; } pop(); toast('이름 옆에 달았어요!'); };
}
const saveLook = async v => { const r = await call('look', { fn: 'save_look', body: { p: { text: v.text || '', color: v.color || 0, bg: v.bg || 'day', worn: v.worn || '', face_photo: !!v.photo, bg_photo: !!v.bg_photo } } }); if (!r || r.error || !r.data) return r && r.error || '잠시 뒤 다시 해 주세요'; C.look = r.data; ls.set('wl_look', r.data); FC.clear(); return null; };
const nextBadge = o => { const k = +o.km || 0, t = k < 100 ? 100 : k < 1000 ? 1000 : 0; return t && o.km != null ? `<div class="nb"><div class="sb"><span>다음 배지 <b>${t.toLocaleString('ko-KR')}km</b></span><span class="g">${k.toFixed(1)} / ${t.toLocaleString('ko-KR')}</span></div><div class="bar"><i style="width:${Math.min(100, k / t * 100)}%"></i></div></div>` : ''; };
function meCard() {
  const o = myLook(), auto = !C.me.nick || /^라이더[0-9A-F]{7}$/.test(C.me.nick);
  return `<section class="card" style="overflow:hidden">${headCard(o, [C.me.sail, C.me.club].filter(Boolean).join(' · ') || '세일넘버와 클럽을 넣어 보세요', 104)}${nextBadge(o)}<div style="text-align:center;margin-top:-4px"><button class="link" data-m="badges">배지 모두 보기 ›</button></div>${o.hidden ? '<div class="gn warn" style="margin:0 16px 12px">신고가 들어와 사진을 잠시 가렸어요. 다른 사진으로 바꿔 주세요</div>' : ''}<div class="row" style="gap:9px;padding:0 16px 16px"><button class="btn teal" style="min-height:48px" data-m="deco">프로필 꾸미기</button><button class="btn soft" style="min-height:48px" data-m="edit">${auto ? '별명 정하기' : '고치기'}</button></div><button class="chb" data-m="char" style="border-top:1px solid var(--line);padding-top:12px"><i>${charSvg(chRead(o.avatar), 'face')}</i><span class="f"><b>내 캐릭터</b><br><span class="g">${o.avatar ? '랭킹 시상대에 이 모습으로 서요' : '얼굴, 머리, 옷을 골라 나를 만들어요'}</span></span><span class="val">꾸미기 ›</span></button></section>`;
}
/* 별명이 없으면 구글 로그인 바로 뒤에 묻는다 */
function nameAsk() {
  if (C.me.nick && !/^라이더[0-9A-F]{7}$/.test(C.me.nick)) return; const d = sheet(`<div class="h2" style="font-size:21px">별명을 정해 주세요</div><p class="g" style="font-size:15px">랭킹과 입수 중에 이 이름으로 나와요. 안 정하면 '라이더…'로 나와요</p><input class="t" maxlength="12" placeholder="별명 (12글자까지)" aria-label="별명"><button class="btn teal" data-y>저장</button><button class="btn" data-n>나중에</button>`);
  $('[data-n]', d).onclick = shut; $('[data-y]', d).onclick = async e => { const n = $('input', d).value.trim(), b = e.currentTarget; if (!n) return toast('별명을 적어 주세요'); b.disabled = true; const r = await call('profile', { nick: n, sail: C.me.sail, club: C.me.club }); b.disabled = false; if (!r || r.error) return toast(r && r.error || '잠시 뒤 다시 해 주세요'); C.me = r; shut(); go(tab); toast('저장했어요'); };
}

async function decorate(first = 'face') {
  if (!C.me.asked) { await askPublic(); if (!C.me.asked) return; } if (!C.look) { toast('잠시만요'); await loadLook(); } const o = myLook(), v = { text: o.text || '', color: o.color || 0, photo: o.photo, bg: o.bg || 'day', bg_photo: o.bg_photo, worn: o.worn || '' }; let t = first, ph = !!v.photo, dirty = 0, busy = 0;
  const d = push(`<div class="top"><button class="link" data-back style="font-size:16px;font-weight:800">‹ 뒤로</button><h1 style="font-size:19px">프로필 꾸미기</h1><span style="width:44px"></span></div><div class="pad"><section class="card" id="dv" style="overflow:hidden"></section><div class="seg" id="dt"></div><section class="card p" id="db"></section><button class="btn main stick" data-ok>저장</button></div>`);
  const now = () => ({ ...o, ...v, photo: ph ? v.photo : null, shot: ph ? v.shot : null }), view = () => { $('#dv', d).innerHTML = headCard(now(), '모두에게 이렇게 보여요', 112); wireBadges($('#dv', d)); fillPhotos($('#dv', d), 1); }, ch = () => { dirty = 1; view(); };
  const pick = async kind => {
    if (!ls.get('wl_photook', 0)) { if (!await ask('모두에게 보이는 사진이에요', '내가 찍었거나 써도 되는 사진만 올려 주세요. 불쾌한 사진이나 허락받지 않은 다른 사람 사진은 안 돼요. 신고가 들어오면 가려져요. 사진에 숨은 찍은 위치는 올리기 전에 지워요.', '알겠어요')) return; ls.set('wl_photook', 1); }
    const r = await call('pickPhoto'); if (!r || r.error) return toast(r && r.error || '사진을 열지 못했어요'); if (!r.img) return; const s = await crop('data:image/jpeg;base64,' + r.img, kind); if (!s) return;
    if (kind === 'face') { v.shot = s; ph = true; } else v.bgShot = s; ch(); body();
  };
  const body = () => {
    $('#dt', d).innerHTML = [['face', '그림'], ['bg', '배경'], ['worn', '이름 옆 배지']].map(x => `<button data-t="${x[0]}" class="${x[0] === t ? 'on' : ''}">${x[1]}</button>`).join(''); $$('[data-t]', d).forEach(b => b.onclick = () => { t = b.dataset.t; body(); }); const B = $('#db', d);
    if (t === 'face') {
      B.innerHTML = `<div class="seg"><button data-f="0" class="${ph ? '' : 'on'}">글자</button><button data-f="1" class="${ph ? 'on' : ''}">사진</button><button data-av>캐릭터</button></div>${ph ? `<button class="btn teal" data-pick style="margin-top:13px">${v.shot || v.photo ? '다른 사진 고르기' : '사진 고르기'}</button><p class="g" style="margin-top:9px;font-size:14px">사진에 숨은 찍은 위치는 올리기 전에 지워요</p>` : `<div class="row" style="gap:8px;margin-top:13px"><input class="t f" id="dx" maxlength="6" value="${esc(v.text)}" placeholder="${esc(faceText({ ...o, text: '' }))}" aria-label="프로필 글자 (6글자까지)">${o.sail_no ? '<button class="mini" data-sail>세일넘버 쓰기</button>' : ''}</div><div class="cols">${FCOL.map((c, i) => `<button data-c="${i}" class="${i === v.color ? 'on' : ''}" style="background:${c}" aria-label="바탕색 ${i + 1}"></button>`).join('')}</div>`}`;
      $$('[data-f]', B).forEach(b => b.onclick = () => { ph = b.dataset.f === '1'; if (ph && !v.shot && !v.photo) { body(); return void pick('face').then(() => { if (!v.shot && !v.photo) { ph = false; body(); } }); } ch(); body(); }); $('[data-av]', B).onclick = async () => { const s = await charShot(chRead(o.avatar)); if (!s) return toast('그림을 만들지 못했어요'); v.shot = s; ph = true; ch(); body(); toast('내 캐릭터 얼굴로 바꿨어요. 저장을 눌러 주세요'); }; if ($('[data-pick]', B)) $('[data-pick]', B).onclick = () => pick('face');
      if ($('#dx', B)) $('#dx', B).oninput = e => { v.text = e.target.value.trim(); ch(); }; if ($('[data-sail]', B)) $('[data-sail]', B).onclick = () => { v.text = [...o.sail_no].slice(0, 6).join(''); ch(); body(); }; $$('[data-c]', B).forEach(b => b.onclick = () => { v.color = +b.dataset.c; ch(); body(); });
    } else if (t === 'bg') {
      const p = v.bgShot || v.bg_photo, tst = known(o).some(b => b.k === 'tester');
      B.innerHTML = `<button class="btn teal" data-pick>${p ? '다른 사진 고르기' : '내 사진으로 하기'}</button><div class="bgs">${Object.keys(BGS).filter(k => k !== 'crew' || tst).map(k => `<button data-b="${k}" class="${!p && k === v.bg ? 'on' : ''}"><i>${bgSvg(k)}</i>${BGS[k][0]}</button>`).join('')}</div>`;
      $('[data-pick]', B).onclick = () => pick('bg'); $$('[data-b]', B).forEach(b => b.onclick = () => { v.bg = b.dataset.b; v.bgShot = null; v.bg_photo = null; ch(); body(); });
    } else {
      const L = known(o).filter((b, i, a) => a.findIndex(x => x.k === b.k) === i); B.innerHTML = L.length ? `<div class="wrn"><button data-w="" class="${v.worn ? '' : 'on'}"><i></i>안 달기</button>${L.map(b => `<button data-w="${b.k}" class="${b.k === v.worn ? 'on' : ''}">${badge(b.k, 54)}${BDG[b.k][0]}</button>`).join('')}</div><p class="g" style="font-size:14px;margin-top:11px;text-align:center">랭킹에서 이렇게 보여요</p><div class="row" style="justify-content:center;gap:7px;margin-top:5px">${face(now(), 38)}<b style="font-size:17px">${esc(o.nickname)}</b>${badge(v.worn, 25)}</div>` : '<div class="empty"><b>아직 받은 배지가 없어요</b>별명을 정하고 첫 기록을 올려 보세요</div>';
      $$('[data-w]', B).forEach(b => b.onclick = () => { v.worn = b.dataset.w; dirty = 1; body(); }); fillPhotos(B, 1);
    }
  }; view(); body();
  $('[data-ok]', d).onclick = async e => {
    if (busy) return; if (!dirty) return pop(); const b = e.currentTarget, stop = m => { busy = 0; b.disabled = false; b.textContent = '저장'; toast(m); }; busy = 1; b.disabled = true; b.textContent = '저장하는 중';
    for (const [k, s, f] of [['face', ph && v.shot, 'photo'], ['bg', v.bgShot, 'bg_photo']]) if (s) { const r = await call('look', { fn: 'save_photo', body: { p_kind: k, p_data: s.split(',')[1] } }); if (!r || r.error || !r.data) return stop(r && r.error || '잠시 뒤 다시 해 주세요'); v[f] = r.data[f]; PH.set(v[f], s); if (k === 'face') v.shot = null; else v.bgShot = null; }
    const err = await saveLook({ ...v, photo: ph && v.photo }); if (err) return stop(err); if (stack.length && stack[stack.length - 1].d === d) pop(); toast('저장했어요');
  };
}

/* ───────── 내 캐릭터 ───────── */
/* 시상대에 설 사람들의 캐릭터. 못 받아 오면 기본 선수로 선다 */
const AV = new Map();
async function loadChars(L) { const names = L.map(x => x.nickname).filter(Boolean); if (!names.length) return; const r = await open_('avatars', { p_names: names }); if (!Array.isArray(r)) return; names.forEach(n => AV.delete(n.toLowerCase())); r.forEach(x => AV.set(x.nickname.toLowerCase(), x.avatar)); }
/* 캐릭터 얼굴을 프로필 사진으로 쓸 수 있게 그림 파일로 바꾼다 */
const charShot = o => new Promise(res => { const im = new Image(), S = 320; im.onerror = () => res(null); im.onload = () => { const c = document.createElement('canvas'); c.width = c.height = S; const g = c.getContext('2d'); g.fillStyle = '#cfe6f2'; g.fillRect(0, 0, S, S); g.drawImage(im, 0, 4, S, S); try { res(c.toDataURL('image/jpeg', .88)); } catch (e) { res(null); } }; im.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(charSvg(o, 'face', 0, `xmlns="http://www.w3.org/2000/svg" width="${S}" height="${S}"`)); });
const CHT = [['얼굴', [['sex', '몸', ['남자', '여자']], ['skin', '피부색', SKINS.map(x => x[0])], ['face', '얼굴 모양', ['보통', '둥근', '각진', '갸름한']], ['eye', '눈', ['홑꺼풀', '쌍꺼풀', '동그란', '웃는']], ['beard', '수염', ['없음', '짧은', '덥수룩']]]], ['머리', [['hair', '머리 모양', ['짧은', '가르마', '곱슬', '삭발', '단발', '포니테일', '긴 생머리', '웨이브', '땋은', '올림']], ['hc', '머리색', HAIRS]]], ['옷', [['wear', '옷', ['조끼+슈트', '조끼', '래시가드', '반슈트', '겨울 슈트', '티셔츠']], ['c', '옷과 모자 색', WEARC.map(x => x[0])]]], ['모자·안경', [['hat', '모자', ['없음', '헬멧', '캡', '서핑 모자', '비니']], ['glass', '안경', ['없음', '고글', '안경', '선글라스']]]]];
async function charPage() {
  if (!C.me.asked) { await askPublic(); if (!C.me.asked) return; } if (!C.look) { toast('잠시만요'); await loadLook(); }
  const was = myLook().avatar || '', o = chRead(was); let t = 0, busy = 0;
  const d = push(`<div class="top"><button class="link" data-back style="font-size:16px;font-weight:800">‹ 뒤로</button><h1 style="font-size:19px">내 캐릭터</h1><button class="mini" data-mix>🎲 섞기</button></div><div class="pad"><div class="chw"><div class="chs"><section class="card chv" id="cv"></section><div class="seg" id="ct"></div></div><div id="cb" style="display:flex;flex-direction:column;gap:11px;min-width:0"></div></div><button class="btn main stick" data-ok>저장</button></div>`);
  const view = () => { $('#cv', d).innerHTML = cover({ bg: 'day' }, 262) + charSvg(o); };
  const body = () => {
    $('#ct', d).innerHTML = CHT.map((x, i) => `<button data-t="${i}" class="${i === t ? 'on' : ''}">${x[0]}</button>`).join(''); $$('[data-t]', d).forEach(b => b.onclick = () => { t = +b.dataset.t; body(); });
    const opt = ([k, name, L]) => k === 'beard' && o.sex ? '' : `<div><div class="g" style="font-weight:800;margin:0 2px 6px">${name}</div>${L[0][0] === '#' ? `<div class="chc">${L.map((c, i) => `<button data-k="${k}" data-v="${i}" class="${o[k] === i ? 'on' : ''}" style="background:${c}" aria-label="${name} ${i + 1}" aria-pressed="${o[k] === i}"></button>`).join('')}</div>` : k === 'sex' ? `<div class="seg">${L.map((n, i) => `<button data-k="sex" data-v="${i}" class="${o.sex === i ? 'on' : ''}" aria-pressed="${o.sex === i}">${n}</button>`).join('')}</div>` : `<div class="chg">${L.map((n, i) => `<button data-k="${k}" data-v="${i}" class="${k === 'wear' ? 'w ' : ''}${o[k] === i ? 'on' : ''}" aria-pressed="${o[k] === i}">${charSvg({ ...o, ...(k === 'hair' ? { hat: 0 } : {}), [k]: i }, k === 'wear' ? 'wear' : 'face')}${n}</button>`).join('')}</div>`}</div>`;
    $('#cb', d).innerHTML = CHT[t][1].map(opt).join(''); $$('[data-k]', d).forEach(b => b.onclick = () => { o[b.dataset.k] = +b.dataset.v; if (o.sex) o.beard = 0; if (b.dataset.k === 'hair' && o.hat) { o.hat = 0; toast('머리가 보이게 모자를 벗었어요'); } view(); body(); });
  }; view(); body();
  $('[data-mix]', d).onclick = () => { CHK.forEach((k, i) => { if (k !== 'sex' && k !== 'skin') o[k] = Math.random() * (CHM[i] + 1) | 0; }); if (o.sex || Math.random() < .5) o.beard = 0; if (Math.random() < .5) o.hat = 0; if (Math.random() < .5) o.glass = 0; view(); body(); };
  $('[data-ok]', d).onclick = async e => { const b = e.currentTarget, a = chPack(o); if (busy) return; if (a === was) return pop(); busy = 1; b.disabled = true; b.textContent = '저장하는 중'; const r = await call('look', { fn: 'save_avatar', body: { p_avatar: a } }); busy = 0; if (!r || r.error || !r.data) { b.disabled = false; b.textContent = '저장'; return toast(r && r.error || '잠시 뒤 다시 해 주세요'); } C.look = r.data; ls.set('wl_look', r.data); AV.set((C.me.nick || '').toLowerCase(), a); if (stack.length && stack[stack.length - 1].d === d) pop(); toast('저장했어요! 시상대에 이 모습으로 서요'); };
}

/* 사진 자르기: 한 손가락으로 옮기고 두 손가락이나 막대로 키운다. 새로 그려서 저장하므로 숨은 위치 정보가 남지 않는다 */
function crop(src, kind) {
  return new Promise(res => {
    const W = 320, H = kind === 'face' ? 320 : 130, im = new Image(); im.onerror = () => { toast('이 사진은 열 수 없어요'); res(null); };
    im.onload = () => {
      let done = null; const d = sheet(`<div class="h2" style="font-size:20px">사진 맞추기</div><canvas class="crp ${kind}" width="${W * 2}" height="${H * 2}" aria-label="사진을 끌어서 맞추기"></canvas><div class="row"><span class="g">작게</span><input type="range" class="f" min="1" max="4" step=".01" value="1" aria-label="크기"><span class="g">크게</span></div><button class="btn teal" data-y>이대로 쓰기</button><button class="btn" data-n>취소</button>`, () => res(done)), c = $('canvas', d), rg = $('input', d);
      const s0 = Math.max(W / im.naturalWidth, H / im.naturalHeight); let z = 1, x = 0, y = 0; const P = new Map(); let gap = 0;
      const paint = (cv, w) => { const k = w / W, s = s0 * z, iw = im.naturalWidth * s, ih = im.naturalHeight * s, mx = (iw - W) / 2, my = (ih - H) / 2; x = Math.max(-mx, Math.min(mx, x)); y = Math.max(-my, Math.min(my, y)); const g = cv.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, cv.width, cv.height); g.imageSmoothingQuality = 'high'; g.drawImage(im, (W / 2 - iw / 2 + x) * k, (H / 2 - ih / 2 + y) * k, iw * k, ih * k); }, draw = () => paint(c, W * 2);
      const zoom = n => { n = Math.max(1, Math.min(4, n)); x *= n / z; y *= n / z; z = n; rg.value = z; draw(); }, dist = () => { const [a, b] = [...P.values()]; return Math.hypot(a[0] - b[0], a[1] - b[1]); };
      c.onpointerdown = e => { c.setPointerCapture(e.pointerId); P.set(e.pointerId, [e.clientX, e.clientY]); if (P.size === 2) gap = dist(); };
      c.onpointermove = e => { const o = P.get(e.pointerId); if (!o) return; const k = W / c.getBoundingClientRect().width; P.set(e.pointerId, [e.clientX, e.clientY]); if (P.size === 1) { x += (e.clientX - o[0]) * k; y += (e.clientY - o[1]) * k; draw(); } else if (P.size === 2) { const n = dist(); if (gap) zoom(z * n / gap); gap = n; } };
      c.onpointerup = c.onpointercancel = e => { P.delete(e.pointerId); gap = 0; }; rg.oninput = () => zoom(+rg.value); draw();
      $('[data-n]', d).onclick = shut; $('[data-y]', d).onclick = () => { const w = kind === 'face' ? 320 : 960, o = document.createElement('canvas'); o.width = w; o.height = Math.round(w * H / W); paint(o, w); let q = .88, u; do { u = o.toDataURL('image/jpeg', q); q -= .1; } while (u.length > (kind === 'face' ? 79000 : 219000) && q > .2); done = u; shut(); };
    }; im.src = src;
  });
}
