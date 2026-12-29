"""폰 화면을 브라우저에서 시험한다 (앱 기능은 가짜). python3 tools/phonetest/run.py [결과 폴더]
기록 · 사람 · 예보는 모두 지어낸 것이고, 경로는 실제 기록과 무관한 바다 위 자리다."""
import json, math, pathlib, random, re, sys
from playwright.sync_api import sync_playwright
R = pathlib.Path(__file__).parents[2]; W = R / 'mobile/src/main/assets/www'; D = R / 'shared/res/drawable'; OUT = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else '/tmp/phone'); OUT.mkdir(exist_ok=True, parents=True)
src = (R / 'shared/java/com/krwind/wear/data/PlaceList.kt').read_text(); places = [dict(name=a, club=b == 'true', lat=float(c), lon=float(d), sports=s, country=co, region=rg) for a, b, c, d, s, co, rg in re.findall(r'Place\("([^"]+)", (\w+), -?[\d.]+, -?[\d.]+, (-?[\d.]+), (-?[\d.]+), "([^"]+)", "([^"]+)", "([^"]+)"\)', src)]
sp = re.findall(r'Sport\("(\w+)", "([^"]+)", SportCategory\.(\w+), R\.drawable\.(\w+),[^\n]*?(true|false)\)', (R / 'shared/java/com/krwind/wear/data/Sport.kt').read_text())
sports = [dict(key=k, name=n, cat=c, icon=i, foil=f == 'true' and k != 'Windsurf', paddle=k in ('SUP', 'Kayak', 'Surfski', 'Rowing'), surf=k in ('Surf', 'SUPFoil', 'ProneFoil', 'Wakesurf')) for k, n, c, i, f in sp]
assert len(places) == 82 and len(sports) == 19, (len(places), len(sports))
random.seed(3)
def track(top, car=False, n=14, leg=70):
    lat, lon, h, t, p = 34.02, 128.52, 70, 0, []
    for i in range(n):
        for j in range(leg):
            v = top * min(1, .35 + j / 14, .35 + (leg - j) / 14) * random.uniform(.95, 1.02); hd = math.radians(h + (180 * j / 12 if j < 12 and i else 180 if i else 0) * (1 if i % 2 else -1)); lat += v * .5144 * math.cos(hd) / 111320; lon += v * .5144 * math.sin(hd) / 92000; t += 1; p.append([t, round(lat, 7), round(lon, 7), round(v, 2), 0, 110 + i])
        if i: h = (h + 180) % 360
    if car:
        for j in range(200): lat += 20 / 111320; t += 1; p.append([t, lat, lon, 38 if j > 10 else 1, 0])
    return p
def rec(i, key, name, days, top, spot, gear, **k):
    p = track(top, k.pop('car', False)); m = sum(math.hypot((b[1] - a[1]) * 111320, (b[2] - a[2]) * 92000) for a, b in zip(p, p[1:]))
    return dict(id=i, sportKey=key, sportName=name, days=days, elapsedSec=p[-1][0], distM=m, maxKts=max(q[3] for q in p), gear=gear, meta=dict(spot=spot), p=p, **k)
recs = [rec('a', 'Windfoil', '윈드포일', 0, 23.5, '광양 풍해인', dict(sail='6.2', board='118L/72cm', front='870', back='195')), rec('b', 'Wingfoil', '윙포일', 3, 17, '여수 소호요트마리나', dict(wing='4.5', board='75L', front='1200')), rec('c', 'SUP', 'SUP', 5, 4, '', None), rec('d', 'Surf', '서핑', 9, 12, '부산 송정 클럽', dict(board='32L'), waves=11, longestWaveM=132.0, surfSec=190), rec('e', 'Windsurf', '윈드서핑(핀)', 20, 22, '고성 당항포 클럽', None, car=True, trimSuggested=True)]
EVIL = '<img src=x onerror=window.HACK=1>'
MOCK = r'''(()=>{const S=__D__,now=Date.now();S.recs.forEach(r=>{const d=new Date(now-r.days*864e5);d.setHours(13,5,0,0);r.startTs=+d});
const F=(a,b)=>Array.from({length:24},(_,h)=>+(a+b*Math.exp(-((h-14)**2)/18)).toFixed(1));if(S.recs[0])S.recs[0].meta.fc={at:S.recs[0].startTs+4e4,w:F(2.5,4.8),g:F(4,7),d:F(320,-8),t:F(2,6),sea:Array.from({length:24},(_,h)=>Math.cos((h-15)/12.4*6.283))};
const own={Windfoil:{sail:['5.4','6.2'],board:['118L/72cm'],front:['870'],back:['195']}},me={asked:S.asked,live:S.asked,rank:S.asked,nick:S.asked?'바람이좋아':'',sail:'KOR-12',club:'광양 풍해인',login:S.asked};let live={},tm;
const FL={Windfoil:['sail','board','front','back'],Windsurf:['sail','board','fin'],Wingfoil:['wing','board','front'],SUP:['board'],Surf:['board']},LB={sail:'세일',board:'보드',front:'프론트윙',back:'백윙',wing:'윙',fin:'핀'};
const A={init:()=>({version:'시험',sports:S.sports,places:S.places,clubs:S.places.filter(p=>p.club).map(p=>p.name),unit:'kmh',lastSport:'Windfoil',me,live}),me:()=>me,records:()=>S.recs.map(({p,...r})=>r),track:o=>{const r=S.recs.find(r=>r.id===o.id);return{t0:r.startTs,p:r.p}},forecast:o=>S.recs.find(r=>r.id===o.id).meta,
gearOf:o=>({fields:(FL[o.sport]||[]).map(k=>({key:k,label:LB[k],unit:k==='board'?'L':'m²',own:(own[o.sport]||{})[k]||[],cur:((own[o.sport]||{})[k]||[])[0]||'',ex:'5.4'}))}),gearAdd:o=>{if(+o.num>900)return{error:'크기를 다시 봐 주세요'};((own[o.sport]??={})[o.field]??=[]).push(o.num);return A.gearOf(o)},gearDel:o=>{own[o.sport][o.field]=own[o.sport][o.field].filter(v=>v!==o.v);return A.gearOf(o)},gearPick:()=>true,
gearSet:o=>{S.recs.find(r=>r.id===o.id).gear=o.gear},trim:o=>{S.recs.find(r=>r.id===o.id).meta.trim=o.trim},remove:o=>{S.recs=S.recs.filter(r=>r.id!==o.id)},
start:o=>{let n=0;clearInterval(tm);live={on:true,paused:false,sport:o.sport,kts:0,max:0,avg:0,m:0,sec:0,foil:0,fix:false,lost:false,waves:0,pace:0,spot:'',pb:15};WL.live(live);tm=setInterval(()=>{if(live.paused)return;n++;live={...live,fix:n>1,kts:Math.min(21.7,n*4),max:Math.min(21.7,n*4),avg:7,m:n*11,sec:n,foil:62,spot:'광양 풍해인'};WL.live(live)},300);return{}},
pause:()=>{live={...live,paused:true};WL.live(live)},resume:()=>{live={...live,paused:false};WL.live(live)},stop:()=>{clearInterval(tm);live={saving:true};WL.live(live);setTimeout(()=>{live={savedId:'a'};WL.live(live)},200)},seen:()=>{live={}},
open:o=>S.net?S.open[o.fn]:null,share:o=>Object.assign(me,o,{asked:true,login:true}),profile:o=>o.nick==='중복'?{error:'이미 있는 별명이에요'}:Object.assign(me,o),pair:o=>o.code==='482913'?me:{error:'숫자가 달라요. 워치를 다시 봐 주세요'},refresh:()=>({...me,ok:true,devices:1}),suggest:o=>{window.SENT=o;if(window.OFF)return {error:'인터넷 연결을 확인해 주세요'};return S.old?{share:true}:o.name==='광양 풍해인'?{error:'이미 지도에 있는 곳이에요'}:{error:null}},wipe:()=>Object.assign(me,{nick:'',login:false,live:false,rank:false})};
S.open.live_now.forEach((x,i)=>x.started_at=new Date(now-(i*37+23)*6e4).toISOString());window.CALLS=[];
window.Native={call(n,m,a){CALLS.push(m);const o=JSON.parse(a);setTimeout(()=>WL.cb(n,A[m]?(m==='open'?A[m](o):A[m](o)??true):true),5)}}})()'''
def data(asked=True, net=True, n=5, recs=recs, fresh=False):
    g = lambda nick, s, grp, spot, sail=None: dict(nickname=nick, sail_no=sail, sport=s, sport_group=grp, club=None, spot=spot)
    L = [g('바람돌이', 'Windfoil', 'windsurf', '광양 풍해인', 'KOR-77'), g(EVIL, 'Wingfoil', 'windsurf', '광양 풍해인'), g('파랑새', 'Windsurf', 'windsurf', '고성 당항포 클럽'), g('거북선', 'SUP', 'sup', '여수 소호요트마리나'), g('이름이열두글자나되는사람', 'Surf', 'surf', None)][:n]
    rk = [dict(rank=i + 1, nickname=a, club=c, km=k, best_kmh=44.1 - i, sail_no=None, minutes=90, sessions=3) for i, (a, c, k) in enumerate([('바람돌이', '광양 풍해인', 241.3), (EVIL, '광양 풍해인', 208.1), ('북풍이', '포항 죽천 클럽', 167.9), ('바람이좋아', '광양 풍해인', 142.6), ('이름이열두글자나되는사람', '무안 홀통윈드서핑클럽', 133.0)])][:n]
    cl = [dict(rank=i + 1, club=c, km=k, riders=4 - i, sessions=9) for i, (c, k) in enumerate([('광양 풍해인', 592.0), ('포항 죽천 클럽', 167.9)])][:n]
    return ('' if fresh else "localStorage.wl_sports??='[\"Windfoil\",\"Wingfoil\",\"SUP\"]';") + MOCK.replace('__D__', json.dumps(dict(sports=sports, places=places, recs=recs, asked=asked, net=net, open=dict(places_extra=[dict(name='시험 새 클럽', is_club=True, lat=34.86, lon=127.62, sports=['windsurf'])], live_now=L, ranking=rk, club_ranking=cl)), ensure_ascii=False))
MDS = ['gfs_seamless', 'ecmwf_ifs025', 'icon_seamless', 'jma_seamless', 'ukmo_seamless', 'gem_seamless', 'meteofrance_seamless']
def wx(url):
    import datetime; N = 240; d0 = datetime.datetime.combine(datetime.date.today(), datetime.time()); T = [(d0 + datetime.timedelta(hours=i)).strftime('%Y-%m-%dT%H:%M') for i in range(N)]
    if 'marine' in url: return dict(hourly=dict(time=T, sea_level_height_msl=[round(math.cos((i - 4) / 12.42 * 2 * math.pi) + .2 * math.cos(i / 25 * 6.28), 3) for i in range(192)], wave_height=[round(.4 + .3 * math.sin(i / 20), 2) for i in range(192)]))
    f = lambda a, b, k: [round((a + b * math.exp(-((i % 24 - 14) ** 2) / 18) * (1 - i // 24 * .08)) * k, 1) for i in range(N)]
    H = dict(time=T)
    for j, m in enumerate(MDS):
        k = .85 + j * .06; end = 168 if m == 'ukmo_seamless' else N
        H['wind_speed_10m_' + m] = [v if i < end else None for i, v in enumerate(f(2.5, 5, k))]; H['wind_gusts_10m_' + m] = [None] * N if m == 'jma_seamless' else f(4, 7, k); H['wind_direction_10m_' + m] = [(350 if j % 2 else 10)] * N
        H['temperature_2m_' + m] = f(1, 7, 1); H['precipitation_' + m] = [.6 if i % 24 in (18, 20) and i > 24 else 0 for i in range(N)]
    if 'meteofrance' in url: H.update({k: [None] * N for k in H if k.endswith('meteofrance_seamless')})
    return dict(hourly=H, utc_offset_seconds=25200 if 'longitude=10' in url else 32400, timezone='시험')
from PIL import Image; import io
b = io.BytesIO(); Image.new('RGB', (256, 256), (150, 185, 205)).save(b, 'PNG'); TILE = b.getvalue(); bad = []
def ok(n, c, x=''):
    print('통과 ' if c else '실패!', n, x if not c else ''); c or bad.append(n)
with sync_playwright() as pw:
    br = pw.chromium.launch()
    def page(w=390, h=844, net=True, **k):
        c = br.new_context(viewport=dict(width=w, height=h), device_scale_factor=2 if w < 900 else 1, has_touch=True, timezone_id='Asia/Seoul', locale='ko-KR'); p = c.new_page(); p.errs = []
        p.on('pageerror', lambda e: p.errs.append(str(e))); p.on('console', lambda m: m.type == 'error' and net and p.errs.append(m.text))
        def route(r):
            u = r.request.url
            if 'appassets' in u:
                n = u.split('/')[-1]; f = D / n if '/res/' in u else W / n; return r.fulfill(path=str(f)) if f.exists() else r.fulfill(status=404)
            if not net: return r.abort()
            if 'open-meteo' in u: return r.fulfill(json=wx(u), headers={'Access-Control-Allow-Origin': '*'})
            if 'openstreetmap' in u or 'arcgis' in u: return r.fulfill(body=TILE, content_type='image/png')
            p.errs.append('모르는 주소 ' + u); r.abort()
        p.route('**/*', route); p.add_init_script(data(net=net, **k)); p.goto('https://appassets.androidplatform.net/assets/www/index.html')
        try: p.wait_for_selector('.start', timeout=5000)
        except Exception: print('안 켜짐', p.errs); raise
        p.wait_for_timeout(1); p.wait_for_timeout(250)
        p.wide = lambda: p.evaluate("""()=>[...document.querySelectorAll('main,#over,#sheet>div')].filter(e=>e.scrollWidth>e.clientWidth+1).map(e=>e.id+e.scrollWidth)"""); return p
    def shot(p, n): p.wait_for_timeout(300); p.screenshot(path=str(OUT / f'{n}.png')); ok(f'{n} 가로 넘침 없음', not p.wide(), p.wide())
    for w, h in ((390, 844), (360, 640), (430, 932), (1280, 800)):
        p = page(w, h); t = f'{w}-'
        shot(p, t + '1기록')
        for i, n in enumerate(('바람', '입수중', '랭킹', '내정보')): p.click(f'nav button:nth-child({i + 2})'); p.wait_for_timeout(400); shot(p, f'{t}{i + 2}{n}')
        p.click('[data-tab=home]'); p.click('[data-rec=a]'); p.wait_for_selector('[data-del]'); shot(p, t + '7자세히')
        p.evaluate("document.querySelector('#over').scrollTop=560"); shot(p, t + '8아래'); p.evaluate("document.querySelector('#over').scrollTop=99999"); shot(p, t + '8끝')
        p.evaluate("document.querySelector('#over').scrollTop=0"); p.click('[data-back]'); p.click('#wt'); shot(p, t + '6워치'); p.evaluate('WL.back()'); p.click('[data-start]'); p.wait_for_selector('[data-go]'); shot(p, t + '시작'); p.click('[data-go]'); p.wait_for_timeout(1900); shot(p, t + '기록중')
        ok(t + '오류 0', not p.errs, p.errs); ok(t + '나쁜 별명이 실행되지 않음', not p.evaluate('window.HACK')); p.context.close()
    p = page()
    p.click('[data-start]'); p.click('[data-go]'); p.wait_for_timeout(1500); p.click('#hs'); p.wait_for_timeout(300); ok('살짝 누르면 안 끝남', 'stop' not in p.evaluate('CALLS'))
    def hold(q): b = p.locator(q).bounding_box(); p.mouse.move(b['x'] + 40, b['y'] + 30); p.mouse.down(); p.wait_for_timeout(1050); p.mouse.up()
    hold('#hp'); ok('꾹 누르면 멈춤', p.inner_text('#r1') == '멈춤'); hold('#hp'); p.wait_for_timeout(500); ok('이어서 타기', p.inner_text('#r1') != '멈춤')
    p.click('[data-min]'); ok('다른 화면에서도 기록 중', '기록 중' in p.inner_text('.start')); p.click('[data-tab=wind]'); p.click('[data-tab=home]'); p.wait_for_timeout(200); p.click('.start'); hold('#hs'); p.wait_for_selector('[data-del]'); ok('끝내면 자세히로', p.locator('#over [data-del]').count() == 1)
    p.click('[data-play]'); a = p.input_value('.body input[type=range]'); p.wait_for_timeout(700); ok('다시 보기 움직임', p.input_value('.body input[type=range]') != a); p.click('[data-play]')
    p.click('[data-k=road]'); ok('지도로 바꾸기', '구글' not in p.inner_text('.mapby') and 'OpenStreetMap' in p.inner_text('.mapby')); p.click('[data-k=sat]'); ok('위성 출처', 'Esri' in p.inner_text('.mapby')); p.click('[data-full]'); shot(p, '지도크게'); p.click('[data-full]')
    p.click('[data-ge]'); p.click('#sheet [data-f=sail][data-v="5.4"]'); shot(p, '장비고치기'); p.click('[data-ok]'); p.wait_for_timeout(500); ok('장비 바뀜', '5.4' in p.inner_text('.body'))
    p.click('[data-card2]'); shot(p, '자랑카드'); p.click('#sheet [data-y]'); ok('카드 보내기', 'card' in p.evaluate('CALLS'))
    p.click('[data-trim]'); p.evaluate("()=>{const e=document.querySelector('#t1');e.value=300;e.oninput()}"); shot(p, '자르기'); m0 = p.inner_text('.big3 b'); p.click('#sheet [data-y]'); p.wait_for_selector('[data-undo]'); ok('자르면 거리가 줄음', p.inner_text('.big3 b') != m0); p.click('[data-undo]'); p.wait_for_selector('[data-trim]'); ok('되돌리면 원래대로', p.inner_text('.big3 b') == m0)
    p.click('[data-del]'); p.click('#sheet [data-n]'); ok('지우기 취소', 'remove' not in p.evaluate('CALLS')); p.click('[data-del]'); p.click('#sheet [data-y]'); p.wait_for_timeout(300); ok('지움', p.locator('[data-rec=a]').count() == 0)
    p.click('[data-all]'); shot(p, '전체보기'); 
    for i, x in (('c', '페이스'), ('d', '파도'), ('b', '포일링')): p.click(f'#over [data-rec={i}]'); p.wait_for_selector('[data-del]'); shot(p, '종목-' + i); ok(i + ' 에 ' + x, x in p.inner_text('.body')); p.evaluate('WL.back()')
    p.click('#over [data-rec=e]'); p.wait_for_selector('[data-car]'); shot(p, '차이동'); p.click('[data-car]'); p.wait_for_selector('[data-undo]'); v = p.inner_text('.big3'); ok('차 속도 빠짐', '70.4' not in v, v); p.evaluate('WL.back()'); p.evaluate('WL.back()')
    p.click('[data-tab=wind]'); p.wait_for_selector('#wg'); g = lambda: p.evaluate("(()=>{const w=wx[spotNow||favs()[0]],i=14;const M=mdRows(w,'avg');return [M.n,M.w[i],mdReal().map(k=>w.m[k]).filter(Boolean).map(m=>m.w[i]).reduce((a,b)=>a+b,0)/M.n,M.d[i]]})()"); a = g(); ok('4개 평균', a[0] == 4 and abs(a[1] - a[2]) < 1e-6, a); ok('350도와 10도의 평균은 북쪽', min(a[3], 360 - a[3]) < 1, a)
    shot(p, '바람-조합'); n0 = p.locator('.mh').count(); p.click('[data-md=ukmo_seamless]'); p.click('[data-md=gfs_seamless]'); ok('켜고 끄기', p.locator('.mh').count() == n0 and g()[0] == 4 and p.locator('[data-star=gfs_seamless]').count() == 0); p.click('[data-star=ecmwf_ifs025]'); ok('대표가 맨 위로', 'ECMWF' in p.locator('.mh').first.inner_text() and 'ECMWF' in p.inner_text('#ws')); ok('앱에 알림', 'fcModels' in p.evaluate('CALLS')); shot(p, '바람-대표')
    p.click('[data-md=meteofrance_seamless]'); ok('없는 예보 알려 주기', '예보가 없어요' in p.inner_text('#wg')); p.click('[data-md=meteofrance_seamless]'); p.click('[data-d="4"]'); p.wait_for_timeout(900); shot(p, '바람-나중날'); d4 = p.locator('.chip[data-d].on').get_attribute('data-d'); ok('날짜 누르면 그날로', d4 == '4' and p.evaluate("document.querySelector('#wg').scrollLeft") > 500, d4); p.evaluate("document.querySelector('#wg').scrollLeft=0"); p.wait_for_timeout(200); ok('표를 밀면 날짜도 따라옴', p.locator('.chip[data-d].on').get_attribute('data-d') == '0')
    p.click('[data-st="1"]'); p.click('[data-un]'); shot(p, '바람-1시간-노트'); ok('노트로', 'kt' in p.inner_text('#ws')); p.click('[data-un]'); p.click('[data-st="2"]'); [p.click(f'[data-md={k}]') for k in p.evaluate('mdOn()')]; ok('하나는 남김', p.evaluate('mdOn().length') == 1); p.evaluate("ls.set('wl_models',null);ls.set('wl_main','avg');go('wind')"); p.wait_for_selector('#wg')
    p.click('[data-find]'); ok('윈드 스팟만', p.locator('#sheet [data-n]').count() == sum('windsurf' in q['sports'].split() and q['country'] == '한국' for q in places) + 1); p.fill('#sheet input', '송정'); ok('스팟 찾기', p.locator('#sheet [data-n]').count() >= 1); p.click('#sheet [data-n]'); p.wait_for_timeout(300); ok('고른 스팟', '송정' in p.inner_text('.chip[data-spot].on'))
    p.click('[data-sp=SUP]'); p.wait_for_timeout(300); shot(p, '바람-SUP'); nm = p.locator('.chip[data-spot]').all_inner_texts(); ok('SUP 스팟만', nm[0].endswith('광양 풍해인'), nm); p.click('[data-fav]') if '빼기' not in p.get_attribute('[data-fav]', 'aria-label') else 0; p.click('[data-sp=Windfoil]'); p.wait_for_timeout(200); ok('윈드 즐겨찾기 그대로', any('광양 풍해인' in x for x in p.locator('.chip[data-spot]').all_inner_texts())); ok('웹사이트 버튼', p.get_attribute('.web', 'href') == 'https://kr-wind-seven.vercel.app')
    p.click('[data-tab=home]'); p.click('.basep'); p.click('#sheet [data-co="베트남"]'); shot(p, '장소고르기'); p.click('#sheet [data-b="무이네 (Mui Ne)"]'); p.wait_for_timeout(300); ok('첫 화면에 무이네', '무이네' in p.inner_text('.basep')); p.click('[data-tab=wind]'); p.wait_for_selector('#wg'); shot(p, '무이네-바람'); c = p.locator('.chip[data-spot]').all_inner_texts(); ok('베트남 스팟만', c[0] == '무이네' and any('판랑' in x for x in c) and not any('광양' in x for x in c), c); ok('그곳 시각 안내', '2시간 느려요' in p.inner_text('#wb')); p.click('[data-sp=SUP]'); p.wait_for_selector('#wg'); ok('종목을 바꿔도 무이네', '무이네' in p.inner_text('.chip[data-spot].on')); p.click('[data-sp=Windfoil]')
    p.click('[data-tab=live]'); p.wait_for_timeout(500); shot(p, '무이네-입수중'); q = p.evaluate('maps[0].c'); ok('지도가 무이네', abs(q[0] - 10.93) < .1 and abs(q[1] - 108.26) < .1, q); p.click('.basep'); p.click('#sheet [data-co="한국"]'); p.click('#sheet [data-b="광양 풍해인"]'); p.wait_for_timeout(300)
    p.click('[data-tab=live]'); p.wait_for_timeout(400); ok('5명', '5명' in p.inner_text('#lh')); p.click('[data-g=sup]'); ok('SUP 1명', '1명' in p.inner_text('#lh')); p.click('[data-tab=rank]'); p.click('[data-by=speed]'); p.wait_for_timeout(200); shot(p, '스피드왕'); p.click('[data-by=club]'); p.wait_for_timeout(200); shot(p, '클럽')
    p.click('[data-tab=live]'); p.wait_for_timeout(700); c = p.context.new_cdp_session(p); o = p.evaluate("(()=>{const r=document.querySelector('#lm').getBoundingClientRect();return [r.x,r.y]})()"); st = lambda: p.evaluate("[maps[0].z,...maps[0].c]")
    def pinch(d0, d1, cx=195, cy=130, dx=0):
        T = lambda t: [dict(x=o[0] + cx + dx * t + k * (d0 + (d1 - d0) * t) / 2, y=o[1] + cy, id=j) for j, k in enumerate((-1, 1))]
        c.send('Input.dispatchTouchEvent', dict(type='touchStart', touchPoints=T(0))); [c.send('Input.dispatchTouchEvent', dict(type='touchMove', touchPoints=T(i / 20))) for i in range(1, 21)]; c.send('Input.dispatchTouchEvent', dict(type='touchEnd', touchPoints=[])); p.wait_for_timeout(150)
    geo = lambda x, y: p.evaluate(f"(()=>{{const m=maps[0],a=m.org();return m.back(a[0]+{x},a[1]+{y},m.z)}})()")
    a = st(); g0 = geo(120, 90); pinch(80, 160, 120, 90); b = st(); g1 = geo(120, 90); ok('두 배 벌리면 두 배만 확대', abs(b[0] - a[0] - 1) < .02, (a, b)); ok('손가락 사이 땅이 그대로', max(abs(x - y) for x, y in zip(g0, g1)) < .002, (g0, g1)); pinch(160, 80, 120, 90); d = st(); ok('오므리면 제자리', max(abs(x - y) for x, y in zip(a, d)) < .01, (a, d)); g0 = geo(150, 130); pinch(100, 100, 150, 130, 60); ok('두 손가락으로 밀면 따라옴', max(abs(x - y) for x, y in zip(g0, geo(210, 130))) < .002)
    p.click('[data-tab=me]'); p.click('[data-m=unit]'); p.wait_for_timeout(200); ok('노트', 'kts' in p.inner_text('#view')); p.click('[data-tab=home]'); shot(p, '노트-기록'); p.click('[data-tab=me]'); p.click('[data-m=unit]'); p.wait_for_timeout(200); p.click('[data-m=edit]'); shot(p, '내정보고치기'); p.fill('#p1', '중복'); p.click('#sheet [data-ok]'); p.wait_for_timeout(200); ok('같은 별명 알려 주기', '이미 있는' in p.inner_text('#toast')); p.evaluate('WL.back()')
    p.click('[data-m=gear]'); p.click('#sheet [data-s=Windsurf]'); p.wait_for_selector('[data-add=sail]'); p.fill('[data-i=sail]', '7.8'); p.click('[data-add=sail]'); p.wait_for_timeout(300); ok('장비 등록', p.locator('#sheet [data-v="7.8"]').count() == 1); shot(p, '장비등록'); p.evaluate('WL.back()')
    p.click('[data-m=pair]'); [p.click(f'[data-key="{c}"]') for c in '111111']; p.wait_for_timeout(200); ok('틀린 숫자', '달라요' in p.inner_text('#toast')); [p.click(f'[data-key="{c}"]') for c in '482913']; p.wait_for_timeout(300); ok('맞는 숫자', '연결했어요' in p.inner_text('#toast'))
    ok('전체 흐름 오류 0', not p.errs, p.errs); p.context.close()
    p = page(); T = lambda: p.locator('.chip[data-spot]').all_inner_texts(); p.click('[data-tab=wind]'); p.wait_for_selector('#wg'); p.click('[data-find]'); p.fill('#sheet input', '웅천'); p.click('#sheet [data-n]'); p.wait_for_selector('#wg'); t0 = T(); ok('찾은 곳이 줄에 생김', any('웅천' in x for x in t0), t0)
    p.click('.chip[data-spot]:has-text("광양")'); p.wait_for_selector('#wg'); ok('다른 곳을 눌러도 그대로', T() == t0, (t0, T())); p.click('.chip[data-spot]:has-text("고성")'); p.wait_for_selector('#wg'); ok('또 눌러도 그대로', T() == t0); shot(p, '스팟줄')
    p.click('[data-base]'); p.click('#sheet [data-b="여수 소호요트마리나"]'); p.wait_for_selector('#wg'); t1 = T(); ok('지역을 바꾸면 그곳이 맨 앞', '소호' in t1[0] and any('웅천' in x for x in t1), t1); ok('시간 표시', '시간' in p.inner_text('#wg thead') and '8시' in p.inner_text('#wg thead') and p.locator('.wg .hr').count() == p.locator('.mh').count() - 1)
    p.click('[data-find]'); p.click('[data-pickm]'); p.wait_for_timeout(400); ok('찍기 전에는 못 누름', p.is_disabled('#over [data-ok]')); b = p.locator('#pm').bounding_box(); p.mouse.click(b['x'] + 200, b['y'] + 300); p.wait_for_timeout(500); shot(p, '지도찍기'); p.click('#over [data-ok]'); shot(p, '찍은자리'); p.click('#sheet [data-w]'); p.wait_for_selector('#wg'); shot(p, '찍은곳-바람'); ok('찍은 곳 예보와 물때', '찍은' in T()[0] and '만조' in p.inner_text('#wb') or '만조' in p.inner_html('#wd'))
    p.click('[data-keep]'); p.fill('#sheet input', '광양 풍해인'); p.click('#sheet [data-y]'); p.wait_for_timeout(150); ok('같은 이름은 안 됨', '이미' in p.inner_text('#toast')); p.fill('#sheet input', '우리 바다'); p.click('#sheet [data-y]'); p.wait_for_selector('#wg'); ok('내 장소 저장', '우리 바다' in p.inner_text('.chip[data-spot].on'), T()); p.reload(); p.wait_for_selector('.start'); p.click('.basep'); p.click('#sheet [data-co="내 장소"]'); shot(p, '내장소'); p.click('#sheet [data-b="우리 바다"]'); p.wait_for_timeout(300); ok('다시 켜도 있고 타는 곳으로 됨', '우리 바다' in p.inner_text('.basep'))
    p.click('nav [data-tab=live]'); p.wait_for_timeout(700); shot(p, '클럽지도'); H = p.evaluate("(()=>{const m=maps[0],q=place('여수 소호요트마리나');m.fit([q.lat-.2,q.lon-.2,q.lat+.2,q.lon+.2]);return 1})()"); p.wait_for_timeout(400); x, y = p.evaluate("(()=>{const m=maps[0],q=place('여수 소호요트마리나'),r=document.querySelector('#lm').getBoundingClientRect(),a=m.xy(q.lat,q.lon);return [r.x+a[0],r.y+a[1]]})()"); p.mouse.click(x, y); p.wait_for_timeout(500); shot(p, '클럽눌림'); ok('클럽을 누르면 안내', '소호' in p.inner_text('#sheet') and '클럽' in p.inner_text('#sheet') and '지금 1명' in p.inner_text('#sheet')); p.click('#sheet [data-w]'); p.wait_for_selector('#wg'); ok('거기 바람으로', '소호' in p.inner_text('.chip[data-spot].on'))
    p.click('nav [data-tab=live]'); p.wait_for_timeout(500); p.click('[data-lay=spot]'); ok('스팟 끄기', not p.evaluate("ls.get('wl_show').spot")); p.click('[data-addp]'); p.click('#sheet [data-y]'); ok('이름 없이는 안 보냄', p.evaluate('window.SENT') is None); p.fill('#r1', '시험 스팟'); p.click('#sheet [data-c="1"]'); p.click('#sheet [data-m]'); p.wait_for_timeout(400); b = p.locator('#pm').bounding_box(); p.mouse.click(b['x'] + 150, b['y'] + 250); p.wait_for_timeout(400); p.click('#over [data-ok]'); shot(p, '등록요청'); ok('적던 이름이 남아 있음', p.input_value('#r1') == '시험 스팟'); p.evaluate('window.OFF=1'); p.click('#sheet [data-y]'); p.wait_for_timeout(200); shot(p, '전송실패'); ok('실패하면 이유와 다시 보내기', '인터넷' in p.inner_text('#r3') and p.inner_text('#sheet [data-y]') == '다시 보내기' and p.input_value('#r1') == '시험 스팟'); p.evaluate('window.OFF=0;window.SENT=null'); p.click('#sheet [data-y]'); p.wait_for_timeout(200); q = p.evaluate('window.SENT'); ok('등록 요청 보냄', q and q['club'] and q['name'] == '시험 스팟' and 33 < q['lat'] < 36, q); p.evaluate("placeSheet(place('여수 소호요트마리나'),0)"); p.click('#sheet [data-e]'); shot(p, '수정요청'); p.evaluate('window.SENT=null'); p.click('#sheet [data-y]'); ok('고칠 내용 없이는 안 보냄', p.evaluate('window.SENT') is None); p.fill('#r2', '주차장이 바뀜'); ok('전송 중에는 버튼 잠김', p.evaluate("(()=>{const b=document.querySelector('#sheet [data-y]');b.click();return b.disabled&&b.textContent==='전송 중…'})()")); p.wait_for_timeout(200); q = p.evaluate('window.SENT'); ok('수정 요청 보냄', q and q['edit'] and '소호' in q['name'] and q['sports'] and all(x in ('windsurf','sup','surf') for x in q['sports']), q)
    p.click('nav [data-tab=wind]'); p.wait_for_selector('#wg'); p.click('.chip[data-spot]:has-text("우리 바다")'); p.wait_for_selector('[data-drop]'); p.click('[data-drop]'); p.click('#sheet [data-y]'); p.wait_for_selector('#wg'); ok('내 장소 지우기', not any('우리 바다' in x for x in T())); ok('새 흐름 오류 0', not p.errs, p.errs); p.context.close()
    p = page(fresh=True); shot(p, '첫종목'); ok('처음에 종목 묻기', p.locator('#sheet [data-ok]').is_disabled()); p.click('#sheet [data-s=Wingfoil]'); p.click('#sheet [data-s=Surf]'); p.click('#sheet [data-ok]'); shot(p, '첫장소'); ok('이어서 타는 곳 묻기', '어디서' in p.inner_text('#sheet')); p.click('#sheet [data-n]'); ok('고른 종목만 나옴', p.locator('.sp[data-sp]').count() == 2 and '윙포일' in p.inner_text('.start')); p.click('[data-sp=Surf]'); ok('눌러서 바꾸기', '서핑 시작' in p.inner_text('.start')); p.click('[data-start]'); p.wait_for_selector('[data-go]'); ok('시작 창도 내 종목', p.locator('#sheet [data-s]').count() == 2); shot(p, '시작-내종목'); p.context.close()
    p = page(asked=False, n=0, recs=[]); shot(p, '빈-기록'); p.click('[data-start]'); p.click('[data-go]'); p.wait_for_selector('#sheet [data-y]'); shot(p, '첫물음'); ok('묻기 전에는 시작 안 함', 'start' not in p.evaluate('CALLS')); p.click('#sheet [data-n]'); p.wait_for_timeout(400); ok('나만 보기로 시작', 'start' in p.evaluate('CALLS')); p.click('[data-min]')
    for t in ('live', 'rank', 'me'): p.click(f'nav [data-tab={t}]'); p.wait_for_timeout(300); shot(p, '빈-' + t)
    ok('빈 상태 오류 0', not p.errs, p.errs); p.context.close()
    p = page(net=False)
    for t in ('home', 'wind', 'live', 'rank'): p.click(f'nav [data-tab={t}]'); p.wait_for_timeout(300); shot(p, '끊김-' + t)
    p.click('[data-tab=home]'); p.click('[data-rec=b]'); p.wait_for_selector('[data-del]'); shot(p, '끊김-자세히'); ok('끊겨도 오류 0', not p.errs, p.errs)
print('\n실패', len(bad), bad)
