'use strict';
/* 공지 · 업데이트, 클럽 소개와 원정 문의, 클럽장, 운영자 화면.
   공지는 스스로 뜨지 않는다. 권한은 모두 서버가 확인하고 여기서는 단추만 숨긴다 */
const CHIEF = '<span class="cf"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 19V5l10 3.500L10 12v7z" fill="#ffcf33"/></svg>클럽장</span>';
const FLAGE = s => `<span class="em" style="width:${s}px;height:${s}px"><svg viewBox="0 0 40 40" aria-hidden="true"><path d="M21 4c9 7 13 16 12 25H21z" fill="#fff"/><path d="M18 11c-6 5-9 11-10 18h10z" fill="#6fd0cc"/><path d="M5 34c5 3 8 3 12 0 4 3 8 3 12 0 3 2 4 2 6 1" stroke="#ffcf33" stroke-width="2.600" fill="none" stroke-linecap="round"/></svg></span>`;
const emblem = (c, s) => c && /^[A-Za-z0-9+/=]+$/.test(c.emblem || '') ? `<span class="em" style="width:${s}px;height:${s}px"><img src="data:image/jpeg;base64,${c.emblem}" alt=""></span>` : FLAGE(s);
const pageTop = (t, s = '') => `<div class="top" style="justify-content:flex-start"><button class="round" data-back aria-label="뒤로">${ic('back')}</button><div class="f"><h1 style="font-size:20px">${t}</h1>${s ? `<span class="g">${s}</span>` : ''}</div></div>`;
const ymd = s => { const m = /^(\d+)-(\d+)-(\d+)/.exec(s || ''); return m ? `${+m[1]}년 ${+m[2]}월 ${+m[3]}일` : ''; }, md_ = s => { const m = /^\d+-(\d+)-(\d+)/.exec(s || ''); return m ? `${+m[1]}월 ${+m[2]}일` : ''; };
/* 서버에 부탁하고 잘 안 되면 말로 알린다. 되면 결과, 안 되면 null */
async function srv(fn, body, btn) { if (btn) btn.disabled = true; const r = await call('look', { fn, body: body || {} }); if (btn) btn.disabled = false; if (!r || r.error || r.data == null) { toast(r && r.error || '잠시 뒤 다시 해 주세요'); return null; } return r.data; }

/* ───────── 공지 · 업데이트 ───────── */
const ymdNow = () => { const t = new Date(); return new Date(t - t.getTimezoneOffset() * 6e4).toISOString().slice(0, 10); };
const kindTag = k => `<span class="kd ${k === '업데이트' ? 'u' : ''}">${esc(k)}</span>`;
const newsRow = (n, i, x = '', solo) => `<button class="li" data-ni="${i}" style="min-height:76px">${picsOf(n)[0] ? `<span class="ntm" data-np="${esc(picsOf(n)[0].id)}" data-s></span>` : ''}<span class="f"><span class="row" style="gap:7px;margin-bottom:2px">${solo ? '' : kindTag(n.kind)}<span class="g">${ymd(n.written_on)}${x}</span></span><b>${esc(n.title)}</b></span><span class="val">›</span></button>`;
/* 글의 그림. 번호와 크기는 공지를 열 때 받고(wl_npics), 그림은 보일 때 한 장씩 받는다. 받은 그림은 폰이 보관한다 */
const NP = new Map(), picsOf = n => n.pics || (ls.get('wl_npics', null) || {})[n.id] || [];
async function npic(p, small, own) { const k = p.id + (small ? 's' : ''); if (!NP.has(k)) { const t = await call('noticePic', { id: p.id, small: !!small, own: !!own }); if (typeof t !== 'string' || !/^[A-Za-z0-9+/=]+$/.test(t)) return null; NP.set(k, `data:image/${t.startsWith('UklG') ? 'webp' : 'jpeg'};base64,${t}`); } return NP.get(k); }
/* data-np 자리에 그림을 채운다. 못 받았으면 누를 때 다시 받는다 */
async function fillPics(root, own) { for (const e of $$('[data-np]', root)) { if ($('img', e)) continue; const small = 's' in e.dataset, u = await npic({ id: e.dataset.np }, small, own); if (u) e.insertAdjacentHTML('afterbegin', `<img src="${u}" alt="">`); else if (small) e.classList.add('no'); const w = $('.npw', e); if (w) w.textContent = u ? '' : '그림을 못 받았어요. 눌러서 다시 받기'; } }
/* 글 안의 그림: 긴 그림은 윗부분만 보이고, 누르면 전체를 본다 */
const picBox = (p, i) => { const k = p.h / p.w, long = k > 1.35; return `<button class="npb ${long ? 'long' : ''}" data-np="${esc(p.id)}" data-pi="${i}" style="aspect-ratio:${long ? '1/1.12' : p.w + '/' + p.h}" aria-label="그림 ${i + 1} 크게 보기"><span class="npw">그림을 받는 중</span>${long ? '<span class="npm">눌러서 전체 보기</span>' : ''}</button>`; };
/* 전체 보기: 손가락 하나로 움직이고 둘로 벌려 키운다. 두 번 누르면 크게, 다시 두 번 누르면 처음 크기 */
function picView(u) {
  const d = push(`<div class="nz"><div class="nzs"><img src="${u}" alt="공지 그림"></div><button class="nzx" data-back aria-label="닫기">✕</button><div class="nzt">두 손가락으로 벌리면 더 커져요</div></div>`), s = $('.nzs', d), im = $('img', s); let z = 1, gap = 0, last = 0;
  const zoom = (n, x, y) => { n = Math.max(1, Math.min(4, n)); const k = n / z, l = (s.scrollLeft + x) * k - x, t = (s.scrollTop + y) * k - y; z = n; im.style.width = z * 100 + '%'; s.scrollLeft = l; s.scrollTop = t; }, two = e => { const [a, b] = e.touches; return [Math.hypot(a.clientX - b.clientX, a.clientY - b.clientY), (a.clientX + b.clientX) / 2, (a.clientY + b.clientY) / 2]; };
  s.addEventListener('touchstart', e => { if (e.touches.length === 2) { gap = two(e)[0]; $('.nzt', d).hidden = true; } }, { passive: true }); s.addEventListener('touchmove', e => { if (e.touches.length !== 2 || !gap) return; e.preventDefault(); const [g, x, y] = two(e); zoom(z * g / gap, x, y); gap = g; }, { passive: false }); s.addEventListener('touchend', () => { gap = 0; }, { passive: true });
  s.onclick = e => { const t = Date.now(); if (t - last < 320) { zoom(z > 1.05 ? 1 : 2.2, e.clientX, e.clientY); last = 0; } else last = t; };
  setTimeout(() => { const t = $('.nzt', d); if (t) t.hidden = true; }, 3500);
}
const HORN = '<svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="#0b7a7e" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 10v4h3l8 4.5v-13L7 10z"/><path d="M18.5 9.5a4 4 0 0 1 0 5"/><path d="M8 14.5l1.2 4.5h2.3l-1-3.6"/></svg>';
let newsAt = 0;
async function loadNews() {
  const L = await open_('notices'); if (!Array.isArray(L)) return null; newsAt = Date.now(); ls.set('wl_news', L);
  // 글을 처음 받은 폰은 공지와 업데이트에서 가장 최근 글 하나씩만 새 글로 본다 (옛 글마다 점이 뜨지 않게)
  if (L.length && !ls.get('wl_read', null)) ls.set('wl_read', L.filter((n, i) => L.findIndex(x => x.kind === n.kind) !== i).map(n => n.id));
  newsDot(); return L;
}
/* 읽은 글 번호(wl_read)는 이 폰에만 남는다. 글을 고쳐도 번호는 그대로라 점이 다시 뜨지 않는다 */
const isNew = n => { const r = ls.get('wl_read', null); return !!r && !r.includes(n.id); };
const readNews = n => { if (isNew(n)) ls.set('wl_read', [...ls.get('wl_read', []), n.id].slice(-500)); newsDot(); };
/* 안 읽은 글이 있으면 공지 버튼과 내 정보 탭에 빨간 점 */
function newsDot() {
  const on = ls.get('wl_news', []).some(isNew);
  for (const b of [$('#nav [data-tab="me"]'), $('.nbtn')]) { if (!b) continue; const e = $('.nd', b); if (on && !e) b.insertAdjacentHTML('beforeend', '<i class="nd" role="img" aria-label="새 글 있음"></i>'); else if (!on && e) e.remove(); }
}
async function news() {
  const d = push(`${pageTop('공지 · 업데이트')}<div class="pad" id="nw"></div>`), box = $('#nw', d), me = stack[stack.length - 1]; let kind = null, all = [], off = false;
  const draw = () => {
    // 처음에는 안 읽은 글이 있는 쪽을, 없으면 가장 최근 글이 있는 쪽을 연다
    const first = all.find(isNew) || all[0]; if (!kind && first) kind = first.kind; const k = kind || '공지', L = all.filter(n => n.kind === k);
    box.innerHTML = `<div class="seg" role="tablist">${['공지', '업데이트'].map(x => `<button role="tab" aria-selected="${x === k}" class="${x === k ? 'on' : ''}" data-nk="${x}">${x}${all.some(n => n.kind === x && isNew(n)) ? '<i class="nd in" role="img" aria-label="새 글 있음"></i>' : ''}</button>`).join('')}</div>${L.length ? `<section class="card">${L.map((n, i) => newsRow(n, i, isNew(n) ? '</span><span class="nd in" role="img" aria-label="새 글">' : '', true)).join('')}</section>${off ? '<div class="g" style="text-align:center">인터넷이 없어 전에 받은 글을 보여 드려요</div>' : ''}` : `<div class="card empty"><b>${off && !all.length ? '아직 볼 수 없어요' : k === '공지' ? '아직 공지가 없어요' : '아직 업데이트 소식이 없어요'}</b>${off && !all.length ? '인터넷 연결을 확인해 주세요' : '새 글이 생기면 여기에 올려요'}</div>`}`;
    $$('[data-nk]', box).forEach(b => b.onclick = () => { kind = b.dataset.nk; draw(); }); $$('[data-ni]', box).forEach(b => b.onclick = () => { const n = L[b.dataset.ni]; readNews(n); newsOne(n); }); fillPics(box);
  }; me.show = draw;
  all = ls.get('wl_news', []); if (all.length) draw(); else box.innerHTML = '<div class="card empty">소식을 보는 중</div>';
  const [L, q] = await Promise.all([loadNews(), open_('notice_pics')]); if (Array.isArray(q)) ls.set('wl_npics', Object.fromEntries(q.map(x => [x.notice_id, x.pics]))); if (L) all = L; else off = true; if (box.isConnected || stack.some(s => s.d === d)) draw();
}
/* 공지 글: https 주소는 누를 수 있게, [테스터 그림] 은 앱에 든 안내 그림으로 바꾼다. 나머지는 모두 글자 그대로 */
const bodyOf = s => String(s || '').split('[테스터 그림]').map(x => x.trim() && `<p class="nb1">${esc(x.trim()).replace(/https:\/\/[\w.\/?=%~#+:,-]+[\w\/=]/g, u => `<a href="${u}">${u.replace(/^https:\/\/(www\.)?/, '')}</a>`)}</p>`).join('<img class="nbi" src="g_t1.webp" alt="1단계: 신청한 Gmail인지 확인하고 파란 Become a tester 버튼을 누릅니다"><img class="nbi" src="g_t2.webp" alt="2단계: You are a tester 가 보이면 download it on Google Play 를 눌러 설치합니다. Leave the program 은 누르지 않습니다">');
function newsOne(n, own) {
  const P = picsOf(n), d = push(`${pageTop(esc(n.kind))}<div class="pad"><section class="card" style="padding:20px 18px 24px"><div class="row" style="gap:7px">${kindTag(n.kind)}<span class="g">${ymd(n.written_on)}${n.version ? ' · 버전 ' + esc(n.version) : ''}</span></div><div class="h2" style="font-size:21px;line-height:1.35;margin:9px 0 14px">${esc(n.title)}</div>${P.map(picBox).join('')}${bodyOf(n.body)}</section></div>`);
  $$('[data-pi]', d).forEach(b => b.onclick = async () => { const u = await npic(P[b.dataset.pi], 0, own); if (u) { await fillPics(d, own); picView(u); } else toast('인터넷 연결을 확인해 주세요'); }); fillPics(d, own);
}
/* 그림 줄이기: 화면에 새로 그려서 저장하므로 찍은 위치 같은 숨은 정보가 남지 않는다 */
const shrink = src => new Promise(res => { const im = new Image(); im.onerror = () => res(null); im.onload = () => {
  const W = im.naturalWidth, H = im.naturalHeight, mk = (w, h, sx, sy, sw, sh, max) => { const c = document.createElement('canvas'); c.width = w; c.height = h; const g = c.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, w, h); g.imageSmoothingQuality = 'high'; g.drawImage(im, sx, sy, sw, sh, 0, 0, w, h); let q = .86, u; do { u = c.toDataURL('image/webp', q); if (!u.startsWith('data:image/webp')) u = c.toDataURL('image/jpeg', q); q -= .08; } while (u.length > max && q > .2); return u.length > max ? null : u.split(',')[1]; };
  let k = Math.min(1, 1080 / W, 4000 / H), data; do { data = mk(Math.max(1, Math.round(W * k)), Math.max(1, Math.round(H * k)), 0, 0, W, H, 640000); if (!data) k *= .8; } while (!data && k > .1); const s = Math.min(W, H); res(data && { data, w: Math.max(1, Math.round(W * k)), h: Math.max(1, Math.round(H * k)), thumb: mk(176, 176, (W - s) / 2, H > W ? 0 : (H - s) / 2, s, s, 36000) });
}; im.src = src; });

/* ───────── 내 클럽 (서버가 알려 준 것) ───────── */
async function loadClub() { if (!C.me.login) { C.club = null; return; } if (!C.club) C.club = ls.get('wl_club', null); const r = await call('look', { fn: 'my_club' }); if (r && r.data) { C.club = r.data; ls.set('wl_club', r.data); } }
const setClub = c => { C.club = c; ls.set('wl_club', c); };
/* 내 정보에 넣는 줄 */
function clubRows(li) {
  const c = C.club && C.me.login ? C.club : null, my = C.me.club; if (!my) return ls.get('wl_noclub') ? '' : `<button class="card p row hlc" data-m="myclub">${HFLAG}<span class="f"><b style="font-size:17px">소속 클럽을 골라 주세요</b><br><span class="g">클럽 소개와 클럽장 신청이 여기에 나와요</span></span><span class="val">고르기 ›</span></button>`;
  const same = c && c.club === my, s = !same ? '' : c.chief ? '소개와 원정 문의 받을 곳 고치기' : c.ask === 'wait' ? '클럽장 신청을 확인하는 중이에요' : c.ask === 'no' && !c.taken ? '클럽장 신청이 반려됐어요' : c.taken ? '' : '아직 클럽장이 없어요 · 초대하거나 신청하기';
  return `<section class="card">${li('club', same && c.chief ? '내 클럽 관리' : '내 클럽', esc(clubBits(my)[0]), s)}</section>`;
}
const adminRow = li => C.club && C.club.admin && C.me.login ? `<section class="card">${li('admin', '운영자', C.club.todo ? C.club.todo + '건 기다림' : '열기', '이 계정에만 보여요')}</section>` : '';
const openClub = () => C.club && C.club.chief && C.club.club === C.me.club ? manage() : clubSheet(C.me.club);

/* ───────── 누구나 보는 클럽 카드 ───────── */
const tagsOf = c => (c.tags || []).length ? `<div class="cks">${c.tags.map(t => `<span class="ck on">${esc(t)}</span>`).join('')}</div>` : '';
const LINKS = [['openchat', '오픈채팅', '카카오톡에서 열려요', /^https:\/\/open\.kakao\.com\/[\w\/-]+$/], ['band', '밴드', '밴드에서 열려요', /^https:\/\/(www\.)?band\.us\/[\w\/@-]+$/]];
const linksOf = c => LINKS.filter(l => l[3].test(c[l[0]] || ''));
/* 클럽 이름이 걸린 창(d)의 #cc 자리에 소개를 채운다 */
async function clubInto(d, name) {
  const c = await open_('club_card', { p_club: name }), box = $('#cc', d); if (!box) return;
  const mineC = C.me.club === name, st = C.club && C.club.club === name ? C.club : null;
  if (!c || !c.club) { if (st && st.taken) { box.innerHTML = ''; return; } box.innerHTML = mineC && C.me.login !== false ? `<div class="card p"><b>${st && st.ask === 'wait' ? '클럽장 신청을 확인하는 중이에요' : '아직 클럽장이 없어요'}</b><p class="g" style="margin:3px 0 ${st && st.ask === 'wait' ? 0 : 11}px">${st && st.ask === 'no' && st.reply ? '지난 신청 답장: ' + esc(st.reply) : '클럽장은 클럽을 소개하고 원정 문의를 받을 곳을 열어 둘 수 있어요'}</p>${st && st.ask === 'wait' ? '' : `<div style="display:flex;flex-direction:column;gap:9px">${INV}${INVG}<button class="btn" data-ask1 style="background:var(--bg)">제가 클럽장이에요 · 신청하기</button></div>`}</div>` : ''; if ($('[data-ask1]', box)) $('[data-ask1]', box).onclick = () => { shut(); askChief(); }; if ($('[data-inv]', box)) $('[data-inv]', box).onclick = inviteChief; return; }
  const L = linksOf(c); if (c.emblem && $('#ce', d)) $('#ce', d).innerHTML = emblem(c, 52);
  box.innerHTML = `<div class="card p" style="display:flex;flex-direction:column;gap:11px">${c.hidden ? '<p class="g">신고가 들어와 소개를 잠시 가렸어요</p>' : (c.intro ? `<p style="font-size:16px;line-height:1.55;font-weight:600">${esc(c.intro)}</p>` : '') + tagsOf(c)}<div class="row" style="gap:7px"><b class="ell" style="max-width:60%">${esc(nameOf({ nickname: c.chief }))}</b>${CHIEF}</div></div>${L.length ? '<button class="btn teal" data-go1>원정 문의</button>' : ''}${c.hidden || !c.intro && !c.emblem && !L.length || st && st.chief ? '' : '<button class="link" data-rep1 style="align-self:center;padding:2px 12px">소개글 신고</button>'}`;
  if (L.length) $('[data-go1]', box).onclick = () => askTrip(c, L); if ($('[data-rep1]', box)) $('[data-rep1]', box).onclick = () => reportClub(name);
}
function askTrip(c, L) {
  const d = sheet(`<div class="row">${emblem(c, 48)}<div class="f"><div class="h2" style="font-size:20px">원정 문의</div><div class="g">${esc(clubBits(c.club)[0])} 클럽장이 열어 둔 곳이에요</div></div></div><section class="card">${L.map(l => `<a class="li" href="${esc(c[l[0]])}"><span class="f"><b>${l[1]}</b><br><span class="g">${l[2]}</span></span><span class="val">열기 ›</span></a>`).join('')}</section><p class="g" style="line-height:1.6">윈드로그 밖으로 나가요. 입금이나 개인정보를 달라고 하면 조심해 주세요.</p><button class="btn" data-n>닫기</button>`); $('[data-n]', d).onclick = shut;
}
/* 지도에 자리가 없는 클럽(하위 클럽 등)이나 랭킹에서 눌렀을 때 */
function clubSheet(name) {
  const p = place(name); if (p) return placeSheet(p); const [a, b] = clubBits(name);
  const d = sheet(`<div class="row"><span id="ce">${FLAGE(52)}</span><div class="f"><div class="h2" style="font-size:20px">${esc(a)}</div><div class="g" style="font-size:14px">클럽${b ? ' · ' + esc(b) : ''}</div></div></div><div id="cc" class="ccb"></div><button class="btn" data-n>닫기</button>`); $('[data-n]', d).onclick = shut; clubInto(d, name);
}
function reportClub(name) {
  const d = sheet(`<div class="h2" style="font-size:20px">무엇이 문제인가요?</div><p class="g" style="font-size:15px">${esc(clubBits(name)[0])}의 소개를 운영자에게 알려요. 누가 신고했는지는 알리지 않아요</p>${['광고나 가격 홍보', '다른 클럽을 깎아내려요', '클럽장이 아닌 것 같아요', '불쾌한 글이나 그림'].map(t => `<button class="btn" data-w="${t}">${t}</button>`).join('')}<button class="btn soft" data-n>취소</button>`);
  $('[data-n]', d).onclick = shut; $$('[data-w]', d).forEach(b => b.onclick = async () => { if (await srv('report_club', { p_club: name, p_why: b.dataset.w }, b)) { shut(); toast('신고했어요. 확인하고 조치할게요'); } });
}

/* ───────── 클럽장 초대 ───────── */
/* 비공개 테스트 동안 쓰는 길. 정식 출시하면 JOIN 을 비우고 STORE 만 남긴다 */
const JOIN = 'https://docs.google.com/forms/d/e/1FAIpQLSeMoIwGYqpRItoow5aoQIzqSl8Fmagj9eP_jRnNzWDx4HwcCQ/viewform', TESTER = 'https://play.google.com/apps/testing/com.krwind.wear?hl=ko', STORE = 'https://play.google.com/store/apps/details?id=com.krwind.wear';
const TALK = '<svg viewBox="0 0 24 24" width="20" height="20" style="margin-right:8px;vertical-align:-4px" fill="none" stroke="currentColor" stroke-width="2.200" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M21 3L10 14M21 3l-7 18-4-7-7-4z"/></svg>';
const inviteText = club => { const n = clubBits(club)[0]; return `[윈드로그] ${n} 클럽장님을 찾고 있어요 🚩

안녕하세요! 윈드서핑 기록 앱 윈드로그에 「${n}」 클럽장 자리가 아직 비어 있어요.
클럽장이 되시면 클럽 소개를 올리고, 원정 오는 분들의 문의를 받을 수 있어요. 무료이고 광고도 없어요.

1️⃣ 테스터 신청 (Gmail 주소만 남기면 돼요)
${JOIN}

2️⃣ 등록됐다는 연락을 받으면 「테스터 되기」 누르기
${TESTER}

3️⃣ 앱 설치하기 (안드로이드 폰)
${STORE}

4️⃣ 앱에서 「${n}」${eul(n)} 고르고 「클럽장 신청하기」를 누르면 끝!`; };
const eul = w => { const c = w.charCodeAt(w.length - 1) - 0xac00; return c >= 0 && c < 11172 ? (c % 28 ? '을' : '를') : '을(를)'; };
const inviteChief = () => call('shareKakao', { text: inviteText(C.me.club) });
const INV = '<button class="btn teal" data-inv>' + TALK + '카카오톡으로 클럽장님 초대하기</button>', INVG = '<p class="g" style="text-align:center;margin-top:-4px">신청 방법과 설치 링크가 적힌 글이 함께 가요</p>';

/* ───────── 클럽장 신청 ───────── */
async function askChief() {
  if (!C.me.asked) { await askPublic(); if (!C.me.asked) return; }
  const g = C.me.google && !C.me.lost, d = push(`${pageTop('클럽장 신청')}<div class="pad"><section class="card p row">${FLAGE(48)}<div class="f"><b style="font-size:17px">${esc(clubBits(C.me.club)[0])}</b><div class="g">내 소속 클럽 · 아직 클럽장이 없어요</div></div></section><section class="card p"><b>클럽장이 하는 일</b><ul class="ul"><li>클럽 소개와 체크 항목 채우기</li><li>원정 문의 받을 곳 열어 두기</li></ul></section>${g ? `<label class="g">실명<input class="t" id="c0" maxlength="20" autocomplete="name" placeholder="예: 홍길동"></label><div><div class="g" style="margin-bottom:6px">클럽에서 맡은 일</div><div class="rg3" data-role>${['회장', '총무', '강사', '기타'].map(t => `<button data-v="${t}" aria-pressed="false">${t}</button>`).join('')}</div></div><label class="g">운영자에게 한마디 (안 써도 돼요)<textarea class="t" id="c1" rows="3" maxlength="200" placeholder="예: 2020년부터 회장을 맡고 있어요"></textarea></label><section class="card p g" style="line-height:1.65;font-size:14px"><b style="color:var(--navy)">실명은 이렇게 써요</b><br>클럽장이 맞는지 확인할 때만 써요<br>운영자만 보고, 다른 사람에게는 안 보여요<br>승인하거나 반려하면 바로 지워요<br><br>별명과 클럽 이름도 운영자에게 가요. 소속 클럽을 바꾸면 클럽장도 내려놓게 돼요.</section><button class="btn main" data-y>동의하고 신청하기</button>` : `<section class="card p" style="line-height:1.6"><b>구글을 먼저 연결해 주세요</b><p class="g" style="font-size:14px">폰을 바꿔도 클럽장이 이어지고, 다른 사람이 클럽장인 척하는 것을 막을 수 있어요</p></section>${C.me.canGoogle ? '<button class="btn main" data-y2>Google로 계속하기</button>' : ''}`}</div>`);
  if ($('[data-y2]', d)) $('[data-y2]', d).onclick = () => { wish = 1; while (stack.length) pop(); go('me'); google(); };
  let role = ''; $$('[data-role] button', d).forEach(b => b.onclick = () => { role = b.dataset.v; $$('[data-role] button', d).forEach(x => { x.classList.toggle('on', x === b); x.setAttribute('aria-pressed', x === b); }); });
  if ($('[data-y]', d)) $('[data-y]', d).onclick = async e => { const n = $('#c0', d).value.trim().replace(/\s+/g, ' '); if (!/^[가-힣A-Za-z][가-힣A-Za-z .-]{1,19}$/.test(n)) { $('#c0', d).focus(); return toast('실명을 넣어 주세요'); } if (!role) return toast('맡은 일을 골라 주세요'); const r = await srv('ask_chief', { p_note: $('#c1', d).value.trim(), p_name: n, p_role: role }, e.currentTarget); if (!r) return; setClub(r); while (stack.length) pop(); go('me'); toast('신청했어요! 확인하면 여기에 나와요'); };
}

/* ───────── 내 클럽 관리 ───────── */
function manage() {
  const d = push('<div></div>'), draw = () => {
    const c = C.club || {}, k = c.card || {}, L = linksOf(k), li = (m, t, v, s) => `<button class="li" data-g="${m}"><span class="f"><b>${t}</b><br><span class="g">${s}</span></span><span class="val">${v} ›</span></button>`;
    d.innerHTML = `${pageTop('내 클럽 관리', esc(clubBits(c.club || '')[0]))}<div class="pad">${k.hidden ? '<div class="gn warn">신고가 들어와 소개를 잠시 가렸어요. 운영자가 확인하고 있어요</div>' : ''}<section class="card">${li('intro', '클럽 소개', '고치기', '엠블럼, 한 줄 소개, 체크 항목')}${li('link', '원정 문의 받을 곳', L.length ? L.length + '곳 열림' : '열기', L.map(l => l[1]).join(' · ') || '오픈채팅이나 밴드로 문의를 받아요')}${li('see', '모두에게 보이는 모습', '보기', '지도에서 클럽을 누르면 나와요')}</section><button class="btn red" data-quit>클럽장 그만두기</button></div>`;
    const F = { intro: editIntro, link: editLinks, see: () => clubSheet(c.club) }; $$('[data-g]', d).forEach(b => b.onclick = () => F[b.dataset.g]());
    $('[data-quit]', d).onclick = async () => { if (!await ask('클럽장을 그만둘까요?', '클럽 소개와 원정 문의 주소가 모두 지워져요. 내 기록과 소속은 그대로예요.', '그만두기', 'red')) return; const r = await srv('drop_chief'); if (!r) return; setClub(r); pop(); toast('클럽장을 내려놓았어요'); };
  }; stack[stack.length - 1].show = draw; draw();
}
const TAGS = ['주차 가능', '샤워실', '장비 보관', '원정 환영', '강습 가능'];
/* 서버와 같은 규칙 (13_clubs.sql) */
const hasLink = t => /(https?:|www\.|[a-z0-9-]\.(com|net|org|kr|co|me|us|io|gl|ly|shop|store|link|app)([^a-z]|$)|[0-9][0-9 .)-]{7,}[0-9])/i.test(t);
const cardBody = (k, v) => ({ p: { intro: k.intro || '', tags: k.tags || [], openchat: k.openchat || '', band: k.band || '', ...v } });
function editIntro() {
  const k = C.club.card || {}, on = new Set(k.tags || []); let shotE = null, del = false;
  const d = push(`${pageTop('클럽 소개', esc(clubBits(C.club.club)[0]))}<div class="pad"><section class="card p row"><span id="ee">${emblem(k, 54)}</span><div class="f"><b>엠블럼</b><div class="g">없으면 돛 그림이 보여요</div></div><button class="mini" data-pic>사진 고르기</button></section><div class="note">여기는 홍보·광고 공간이 아닌, 우리 클럽을 따뜻하게 소개하는 공간이에요. 가격 안내나 타 클럽 비교, 외부 판매 링크는 자제해 주세요.</div><label class="g">한 줄 소개<textarea class="t" id="i1" rows="3" maxlength="80" placeholder="예: 주말마다 모여요. 처음 오셔도 자리 안내해 드려요">${esc(k.intro)}</textarea></label><div class="sb" style="margin-top:-6px"><span id="i2" role="alert" style="color:#b8262d;font-weight:700;font-size:14px"></span><span class="g" id="i3"></span></div><div class="g" style="font-weight:700">우리 클럽은요</div><div class="cks big">${TAGS.map(t => `<button class="ck" data-tg="${t}">${t}</button>`).join('')}</div><button class="btn main stick" data-ok>저장</button></div>`), t = $('#i1', d);
  const f = () => { const bad = hasLink(t.value); $('#i3', d).textContent = `${[...t.value].length} / 80`; $('#i2', d).textContent = bad ? '링크와 전화번호는 넣을 수 없어요' : ''; t.classList.toggle('bad', bad); $('[data-ok]', d).disabled = bad; $$('[data-tg]', d).forEach(b => { const o = on.has(b.dataset.tg); b.classList.toggle('on', o); b.setAttribute('aria-pressed', o); }); };
  t.oninput = f; $$('[data-tg]', d).forEach(b => b.onclick = () => { const g = b.dataset.tg; on.has(g) ? on.delete(g) : on.add(g); f(); }); f();
  $('[data-pic]', d).onclick = async () => {
    if (k.emblem && !shotE && !del) { const q = await new Promise(r => { const e = sheet('<div class="h2" style="font-size:20px">엠블럼</div><button class="btn teal" data-a>다른 사진 고르기</button><button class="btn" data-b>엠블럼 빼기</button><button class="btn soft" data-n>취소</button>', () => r(0)), z = v => () => { sheetClose = null; shut(); r(v); }; $('[data-a]', e).onclick = z(1); $('[data-b]', e).onclick = z(2); $('[data-n]', e).onclick = z(0); }); if (!q) return; if (q === 2) { del = true; $('#ee', d).innerHTML = FLAGE(54); return; } }
    if (!ls.get('wl_photook', 0)) { if (!await ask('모두에게 보이는 사진이에요', '우리 클럽 엠블럼이나 써도 되는 사진만 올려 주세요. 신고가 들어오면 가려져요. 사진에 숨은 찍은 위치는 올리기 전에 지워요.', '알겠어요')) return; ls.set('wl_photook', 1); }
    const r = await call('pickPhoto'); if (!r || r.error) return toast(r && r.error || '사진을 열지 못했어요'); if (!r.img) return; const s = await crop('data:image/jpeg;base64,' + r.img, 'face'); if (!s) return; shotE = s.split(',')[1]; del = false; $('#ee', d).innerHTML = emblem({ emblem: shotE }, 54);
  };
  $('[data-ok]', d).onclick = async e => { const b = e.currentTarget; let r = await srv('save_club', cardBody(k, { intro: t.value.trim(), tags: [...on], ...(del ? { emblem: false } : {}) }), b); if (!r) return; if (shotE) { r = await srv('save_emblem', { p_data: shotE }, b); if (!r) return; } setClub(r); pop(); toast('저장했어요'); };
}
/* 붙여 넣은 글에서 주소만 꺼낸다 (카톡 초대 글을 통째로 넣어도 된다) */
const pickLink = (k, t) => { const m = (k === 'openchat' ? /https:\/\/open\.kakao\.com\/[\w\/-]+/ : /https:\/\/(?:www\.)?band\.us\/[\w\/@-]+/).exec(t); return m ? m[0].replace(/\/$/, '') : null; };
function editLinks() {
  const k = C.club.card || {}, on = Object.fromEntries(LINKS.map(l => [l[0], !!k[l[0]]])), PH_ = { openchat: 'https://open.kakao.com/o/…', band: 'https://band.us/@…' };
  const d = push(`${pageTop('원정 문의 받을 곳', esc(clubBits(C.club.club)[0]))}<div class="pad">${LINKS.map(l => `<section class="card p"><div class="row"><b class="f">${l[1]}</b><button class="sw" data-o="${l[0]}" role="switch" aria-label="${l[1]} 열기"><i></i></button></div><input class="t" id="l-${l[0]}" style="margin-top:10px;font-size:15px;font-weight:600" maxlength="300" inputmode="url" autocapitalize="off" value="${esc(k[l[0]])}" placeholder="${PH_[l[0]]}" aria-label="${l[1]} 주소"></section>`).join('')}<p class="g" style="line-height:1.6">켠 것만 「원정 문의」에 나와요. 언제든 끌 수 있고, 클럽장을 그만두면 모두 지워져요.</p><button class="btn main" data-ok>저장</button></div>`);
  const f = () => $$('[data-o]', d).forEach(b => { const o = on[b.dataset.o]; b.classList.toggle('on', o); b.setAttribute('aria-checked', o); $('#l-' + b.dataset.o, d).hidden = !o; }); f(); $$('[data-o]', d).forEach(b => b.onclick = () => { const o = b.dataset.o; on[o] = !on[o]; f(); if (on[o]) $('#l-' + o, d).focus(); });
  $('[data-ok]', d).onclick = async e => { const v = {}; for (const l of LINKS) { if (!on[l[0]]) { v[l[0]] = ''; continue; } const u = pickLink(l[0], $('#l-' + l[0], d).value); if (!u) return toast(`${l[1]} 주소를 넣어 주세요`); v[l[0]] = u; } const r = await srv('save_club', cardBody(k, v), e.currentTarget); if (!r) return; setClub(r); pop(); toast('저장했어요'); };
}

/* ───────── 운영자 ───────── */
async function admin() {
  const d = push(`${pageTop('운영자', '이 계정에만 보여요')}<div class="pad" id="ad"><div class="card empty">불러오는 중</div></div>`), box = $('#ad', d); let H = null;
  const draw = () => {
    box.innerHTML = `<div class="h2" style="padding:0 4px">클럽장 신청</div>${H.asks.map((q, i) => `<section class="card p" style="display:flex;flex-direction:column;gap:11px"><div><b style="font-size:16px">${esc(q.nickname)}${q.sail_no ? ` <span class="tag">${esc(q.sail_no)}</span>` : ''}</b><div class="g">${esc(q.club)} · 기록 ${q.n}번 · ${md_(q.at)}</div></div><div class="row" style="justify-content:space-between"><span class="g">실명</span><b>${q.name ? esc(q.name) + (q.role ? ' · ' + esc(q.role) : '') : '<span class="g">안 적음 (예전 앱)</span>'}</b></div>${q.note ? `<div class="g qn">${esc(q.note)}</div>` : ''}${q.now !== q.club ? '<div class="g" style="color:#b8262d">신청한 뒤에 소속을 바꿨어요</div>' : ''}<div class="row"><button class="btn soft" data-no="${i}">반려</button><button class="btn main" data-ok="${i}">승인</button></div></section>`).join('') || '<div class="card empty">기다리는 신청이 없어요</div>'}<div class="h2" style="padding:4px 4px 0">소개글 신고</div>${H.reports.map((q, i) => `<section class="card p" style="display:flex;flex-direction:column;gap:11px"><div class="row">${emblem(q.card, 44)}<div class="f"><b style="font-size:16px">${esc(q.club)}</b><div class="g">신고 ${q.n}명 · ${esc(q.why)}</div></div></div>${q.card && q.card.intro ? `<div class="g qn">${esc(q.card.intro)}</div>` : ''}<div class="row"><button class="btn soft" data-rok="${i}">문제없음</button><button class="btn soft" data-rcl="${i}">소개 비우기</button></div><button class="btn red" style="min-height:40px" data-fire="${esc(q.club)}">클럽장 권한 거두기</button></section>`).join('') || '<div class="card empty">신고가 없어요</div>'}<section class="card"><button class="li" data-nn><span class="f"><b>공지 · 업데이트 쓰기</b></span><span class="val">열기 ›</span></button></section>${H.chiefs.length ? `<div class="h2" style="padding:4px 4px 0">지금 클럽장</div><section class="card">${H.chiefs.map(q => `<div class="li"><span class="f"><b>${esc(q.nickname)}</b><br><span class="g">${esc(q.club)}</span></span><button class="mini" data-fire="${esc(q.club)}">거두기</button></div>`).join('')}</section>` : ''}`;
    const go1 = async (fn, body, b, msg) => { const r = await srv(fn, body, b); if (!r) return; H = r; if (C.club) C.club.todo = H.asks.length + H.reports.length; draw(); toast(msg); };
    $$('[data-ok]', box).forEach(b => b.onclick = async () => { const q = H.asks[b.dataset.ok]; if (await ask('클럽장으로 승인할까요?', `${esc(q.nickname)} 님이 ${esc(q.club)}의 클럽장이 돼요.`, '승인', 'main')) go1('admin_chief', { p_id: q.id, p_ok: true }, b, '승인했어요'); });
    $$('[data-no]', box).forEach(b => b.onclick = () => { const q = H.asks[b.dataset.no], e = sheet(`<div class="h2" style="font-size:20px">반려할까요?</div><label class="g">${esc(q.nickname)} 님에게 보이는 이유 (안 써도 돼요)<input class="t" maxlength="100" style="font-size:16px"></label><button class="btn main" data-y>반려</button><button class="btn" data-n>취소</button>`); $('[data-n]', e).onclick = shut; $('[data-y]', e).onclick = () => { const w = $('input', e).value.trim(); shut(); go1('admin_chief', { p_id: q.id, p_ok: false, p_reply: w }, b, '반려했어요'); }; });
    $$('[data-rok]', box).forEach(b => b.onclick = () => go1('admin_club', { p_club: H.reports[b.dataset.rok].club, p_do: 'ok' }, b, '다시 보이게 했어요'));
    $$('[data-rcl]', box).forEach(b => b.onclick = async () => { const q = H.reports[b.dataset.rcl]; if (await ask('소개를 비울까요?', '소개글과 엠블럼이 지워져요. 클럽장은 그대로예요.', '비우기', 'red')) go1('admin_club', { p_club: q.club, p_do: 'clear' }, b, '비웠어요'); });
    $$('[data-fire]', box).forEach(b => b.onclick = async () => { if (await ask('클럽장 권한을 거둘까요?', `${esc(b.dataset.fire)}의 소개와 원정 문의 주소도 함께 지워져요.`, '거두기', 'red')) go1('admin_club', { p_club: b.dataset.fire, p_do: 'fire' }, b, '거뒀어요'); });
    $('[data-nn]', box).onclick = adminNews;
  };
  H = await srv('admin_home'); if (!H) { box.innerHTML = '<div class="card empty"><b>불러오지 못했어요</b>잠시 뒤 다시 열어 주세요</div>'; return; } draw();
}
async function adminNews() {
  const d = push(`${pageTop('공지 · 업데이트 쓰기', '운영자만 쓸 수 있어요')}<div class="pad" id="an"><div class="card empty">불러오는 중</div></div>`), box = $('#an', d); let L = await srv('admin_notices'); if (!L) L = [];
  const draw = () => { box.innerHTML = `<button class="btn main" data-new>새 글 쓰기</button>${L.length ? `<section class="card">${L.map((n, i) => newsRow(n, i, n.is_published ? '' : ' · <b style="color:var(--org)">초안</b>')).join('')}</section>` : '<div class="card empty">아직 쓴 글이 없어요</div>'}`; $('[data-new]', box).onclick = () => edit({ kind: '공지' }); $$('[data-ni]', box).forEach(b => b.onclick = () => edit(L[b.dataset.ni])); fillPics(box, 1); };
  const edit = n => {
    let k = n.kind, pb = !!n.is_published, P = [...(n.pics || [])], busy = false; const e = push(`${pageTop(n.id ? '글 고치기' : '새 글')}<div class="pad"><div class="seg">${['공지', '업데이트'].map(x => `<button data-kd="${x}">${x}</button>`).join('')}</div><label class="g" id="n0">버전 (없으면 비워 두세요)<input class="t" id="n1" maxlength="12" value="${esc(n.version)}" placeholder="${esc(C.version)}"></label><label class="g">제목<input class="t" id="n2" maxlength="40" style="font-size:17px" value="${esc(n.title)}"></label><label class="g">내용<textarea class="t" id="n3" rows="9" maxlength="2000" style="font-size:16px;font-weight:600">${esc(n.body)}</textarea></label><section class="card p"><div class="sb"><b>그림</b><span class="g" id="n5"></span></div><div class="nps" id="n4"></div><div class="g" id="n6" style="margin-top:12px"></div></section><section class="card p row"><div class="f"><b>모두에게 보이기</b><div class="g">끄면 나만 보는 초안이에요</div></div><button class="sw" data-pb role="switch" aria-label="모두에게 보이기"><i></i></button></section><button class="btn" data-see style="color:var(--teal2)">미리 보기</button><button class="btn main" data-ok>저장</button>${n.id ? '<button class="btn red" data-del1>이 글 지우기</button>' : ''}</div>`);
    const f = () => { $$('[data-kd]', e).forEach(b => b.classList.toggle('on', b.dataset.kd === k)); $('#n0', e).hidden = k !== '업데이트'; $('[data-pb]', e).classList.toggle('on', pb); $('[data-pb]', e).setAttribute('aria-checked', pb); }; f(); $$('[data-kd]', e).forEach(b => b.onclick = () => { k = b.dataset.kd; f(); }); $('[data-pb]', e).onclick = () => { pb = !pb; f(); };
    const pics = () => {
      $('#n5', e).textContent = `${P.length} / 4장`; $('#n6', e).textContent = P.length > 1 ? '첫 그림이 목록에 보여요. 다른 그림을 누르면 맨 앞으로 와요' : '폰 사진첩에서 골라요. 첫 그림이 목록에 보여요';
      $('#n4', e).innerHTML = P.map((p, i) => `<div><button class="ntm" data-np="${esc(p.id)}" data-s data-fr="${i}" aria-label="그림 ${i + 1}${i ? ' 맨 앞으로' : ' 대표'}"></button><button class="npx" data-rm="${i}" aria-label="그림 ${i + 1} 빼기">✕</button>${i ? '' : '<span class="npt">대표</span>'}</div>`).join('') + (P.length < 4 ? `<button class="npa" data-pa aria-label="그림 넣기" ${busy ? 'disabled' : ''}>${busy ? '…' : '＋'}</button>` : '');
      $$('[data-rm]', e).forEach(b => b.onclick = () => { P.splice(b.dataset.rm, 1); pics(); }); $$('[data-fr]', e).forEach(b => b.onclick = () => { if (+b.dataset.fr) { P.unshift(...P.splice(b.dataset.fr, 1)); pics(); } }); fillPics($('#n4', e), 1);
      const a = $('[data-pa]', e); if (a) a.onclick = async () => {
        const r = await call('pickPhoto', { long: true }); if (!r || r.error) return toast(r && r.error || '사진을 열지 못했어요'); if (!r.img) return; busy = true; pics(); const s = await shrink('data:image/jpeg;base64,' + r.img), id = s && s.thumb ? await srv('admin_pic_add', { p_data: s.data, p_thumb: s.thumb, p_w: s.w, p_h: s.h }) : toast('이 사진은 쓸 수 없어요. 다른 사진으로 해 주세요'); busy = false;
        if (typeof id === 'string') { const m = x => `data:image/${x.startsWith('UklG') ? 'webp' : 'jpeg'};base64,${x}`; NP.set(id, m(s.data)); NP.set(id + 's', m(s.thumb)); P.push({ id, w: s.w, h: s.h }); } pics();
      };
    }; pics();
    $('[data-see]', e).onclick = () => newsOne({ id: 0, kind: k, version: k === '업데이트' ? $('#n1', e).value.trim() : '', title: $('#n2', e).value.trim() || '제목', body: $('#n3', e).value, written_on: n.written_on || ymdNow(), pics: P }, 1);
    const done = (r, m) => { L = r; newsAt = 0; pop(); draw(); toast(m); };
    $('[data-ok]', e).onclick = async b => { const title = $('#n2', e).value.trim(), body = $('#n3', e).value.trim(); if (!title || !body) return toast('제목과 내용을 적어 주세요'); if (busy) return toast('그림을 올리는 중이에요. 잠시만요'); const r = await srv('admin_notice_save', { p: { id: n.id ? String(n.id) : '', kind: k, version: k === '업데이트' ? $('#n1', e).value.trim() : '', title, body, is_published: pb, pics: P.map(p => p.id) } }, b.currentTarget); if (r) done(r, pb ? '모두에게 보여요' : '초안으로 저장했어요'); };
    if (n.id) $('[data-del1]', e).onclick = async () => { if (!await ask('이 글을 지울까요?', '지우면 되돌릴 수 없어요.', '지우기', 'red')) return; const r = await srv('admin_notice_delete', { p_id: n.id }); if (r) done(r, '지웠어요'); };
  }; draw();
}

/* ───────── 처음 켰을 때: 별명과 클럽 ───────── */
let wish = 0;   // 클럽장을 신청하려고 구글을 연결하는 중
const HFLAG = '<svg viewBox="0 0 24 24" width="26" height="26" style="flex:none" aria-hidden="true"><path d="M7 3v18" stroke="#0b777a" stroke-width="2.400" stroke-linecap="round"/><path d="M8 4l10 3.500L8 11z" fill="#ffcf33" stroke="#0b777a" stroke-width="1.400"/></svg>';
const autoNick = n => !n || /^라이더[0-9A-F]{7}$/.test(n), dots3 = n => `<div class="d3" aria-hidden="true">${[0, 1, 2].map(k => `<i class="${k === n ? 'on' : ''}"></i>`).join('')}</div>`;
/* 클럽도 없고 혼자 탄다고도 안 했으면 한 번 묻는다. 나중에를 눌렀으면 내 정보의 노란 줄로만 알린다 */
const needHello = () => !C.me.club && !C.me.lost && !ls.get('wl_noclub') && !ls.get('wl_hello');
const noChief = () => { const c = C.club; return !!(c && C.me.club && c.club === C.me.club && !c.chief && !c.taken && c.ask !== 'wait'); };
function hello(v, first) {
  v = v || { nick: autoNick(C.me.nick) ? '' : C.me.nick, sail: C.me.sail || '', club: C.me.club || '', solo: false, first }; v.back = hello;
  const [cn, cs] = clubBits(v.club || ''), d = sheet(`${dots3(1)}<div class="h2" style="font-size:23px">어떻게 불러 드릴까요?</div><p class="g" style="font-size:15px;margin-top:-6px">별명과 클럽만 넣으면 끝이에요</p><label class="g">별명 (12글자까지)<input class="t" id="h1" maxlength="12" value="${esc(v.nick)}" placeholder="예: 바람이좋아" autocomplete="off"></label><div class="g" style="margin-bottom:-6px">내 클럽</div><button class="card li" data-club style="min-height:64px;gap:10px">${HFLAG}<span class="f"><b>${v.club ? esc(cn) : v.solo ? '클럽 없이 혼자 타요' : '눌러서 골라 주세요'}</b>${cs ? `<br><span class="g">${esc(cs)}</span>` : ''}</span><span class="val">${v.club || v.solo ? '바꾸기' : '고르기'} ›</span></button>${v.club || v.solo ? '' : '<button class="btn" data-solo style="min-height:46px;font-size:15px;color:var(--teal2)">클럽이 없어요 · 혼자 타요</button>'}<button class="btn main" data-ok>다음</button><div class="hlk"><button class="link" data-n>나중에 할게요</button>${C.me.canGoogle && !C.me.google ? '<button class="link" data-old>전에 쓰던 별명 불러오기</button>' : ''}</div>`, () => ls.set('wl_hello', 1));
  const t = $('#h1', d), ok = $('[data-ok]', d), f = () => { v.nick = t.value.trim(); ok.disabled = !v.nick || !(v.club || v.solo); }, go1 = fn => { sheetClose = null; fn(); }; f(); t.oninput = f;
  $('[data-club]', d).onclick = () => { f(); go1(() => pickClub(v)); }; if ($('[data-solo]', d)) $('[data-solo]', d).onclick = () => { f(); v.solo = true; go1(() => hello(v)); };
  $('[data-n]', d).onclick = () => { shut(); if (v.first && !ls.get('wl_base')) pickBase(true); };
  if ($('[data-old]', d)) $('[data-old]', d).onclick = async () => { f(); sheetClose = null; shut(); await google(); if (!C.me.google && $('#sheet').hidden && !stack.length) hello(v); };
  ok.onclick = async () => { f(); if (ok.disabled) return; ok.disabled = true; sheetClose = null; if (!C.me.asked) { shut(); await askPublic(v); if (!C.me.asked) return hello(v); } saveHello(v); };
}
/* 별명과 클럽을 한 번에 저장하고, 클럽장이 없는 클럽이면 신청까지 이어 준다 */
async function saveHello(v) {
  const r = await call('profile', { nick: v.nick, sail: v.sail, club: v.club }); if (!r || r.error) { toast(r && r.error || '잠시 뒤 다시 해 주세요'); if (v.back === hello) hello(v); return; }
  C.me = r; lookAt = 0; ls.set('wl_hello', 1); ls.set('wl_noclub', v.club ? null : 1); shut(); go(tab); await loadClub(); if (stack.length || !$('#sheet').hidden) return;
  if (v.club && noChief()) return chiefHello(); toast('저장했어요! 이제 타러 가 볼까요?'); if (tab === 'me') go('me'); if (v.first && !v.club && !ls.get('wl_base')) pickBase(true);
}
function chiefHello() {
  const d = sheet(`${dots3(2)}<div style="display:grid;place-items:center"><span class="hfl">${HFLAG.replace(/26"/g, '46"')}</span></div><div class="h2" style="font-size:22px;text-align:center;line-height:1.35">${esc(clubBits(C.me.club)[0])}에<br>아직 클럽장이 없어요</div><p class="g" style="font-size:15px;text-align:center">클럽을 소개하고 원정 문의를 받을 분이 필요해요.<br>클럽장님께 알려 드릴까요?</p>${INV}${INVG}<button class="btn main" data-y>제가 클럽장이에요 · 신청하기</button><button class="btn" data-n>괜찮아요, 그냥 쓸게요</button>`);
  $('[data-inv]', d).onclick = inviteChief; $('[data-y]', d).onclick = () => { shut(); askChief(); }; $('[data-n]', d).onclick = () => { shut(); go(tab); toast('저장했어요! 이제 타러 가 볼까요?'); };
}
/* 내 정보의 「소속 클럽을 골라 주세요」. 별명이 있으면 클럽만 고르고 바로 저장한다 */
const myclub = () => C.me.asked && !autoNick(C.me.nick) ? pickClub({ nick: C.me.nick, sail: C.me.sail, club: '', back: v => v.club || v.solo ? saveHello(v) : shut() }) : hello();
/* 클럽장 신청을 누르고 구글을 연결했으면 신청 화면으로 돌아온다 */
async function wishChief() { if (!wish) return; wish = 0; if (!C.me.google) return; await loadClub(); if (noChief() && !stack.length && $('#sheet').hidden) askChief(); }
