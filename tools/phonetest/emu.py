"""가상 폰에서 진짜 앱을 켜 보는 시험: 폰만으로 기록 → 화면 끔 → 끝내기 → 그날 예보 · 입수 중 · 랭킹 → 서버 기록 지우기.
위치는 실제 기록과 무관한 바다 위 자리(목록에 있는 스팟 앞바다)이고, 만든 별명과 기록은 끝에 지운다."""
import json, math, os, subprocess as S, threading, time, random, urllib.request
import websocket
PKG = 'com.krwind.wear'; os.makedirs('out', exist_ok=True); LOG = []; bad = []
def sh(*a, t=60):
    try: return S.run(['adb', *a], capture_output=True, timeout=t).stdout.decode('utf-8', 'replace')
    except S.TimeoutExpired: return ''
def say(*a): m = ' '.join(map(str, a)); print(m, flush=True); LOG.append(m); open('out/report.txt', 'w').write('\n'.join(LOG))
def ok(n, c, x=''): say('통과' if c else '실패!', n, '' if c else x); c or bad.append(n)
k = [0]
def shot(n): k[0] += 1; time.sleep(1); open(f'out/{k[0]:02d}-{n}.png', 'wb').write(S.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
W = [None, 0]
sh('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')   # 가상 폰의 홈 앱이 멈췄다는 창이 화면을 가리지 않게
def connect():
    for _ in range(40):
        pid = sh('shell', 'pidof', PKG).strip()
        if pid:
            sh('forward', 'tcp:9333', f'localabstract:webview_devtools_remote_{pid}')
            try:
                u = json.load(urllib.request.urlopen('http://127.0.0.1:9333/json', timeout=5)); W[0] = websocket.create_connection(u[0]['webSocketDebuggerUrl'], timeout=60, suppress_origin=True)
                if js("!!document.querySelector('nav button')"): return True
            except Exception: pass
        time.sleep(2)
    return False
def js(e):
    W[1] += 1; W[0].send(json.dumps(dict(id=W[1], method='Runtime.evaluate', params=dict(expression=e, awaitPromise=True, returnByValue=True))))
    while True:
        try: r = json.loads(W[0].recv())
        except Exception:  # 앱이나 화면 그리기가 꺼졌으면 이유를 남긴다
            say('연결 끊김:', e[:200], '| 앱', sh('shell', 'pidof', PKG).strip() or '없음'); say(sh('logcat', '-d', '-b', 'crash')[-3500:]); say('\n'.join(l for l in sh('logcat', '-d').splitlines() if any(t in l for t in ('lowmemorykiller', 'am_proc_died', 'has died', 'Fatal signal', 'RenderProcessGone', 'render_process', 'gfxstream', 'cr_', 'Killing')))[-3500:]); raise
        if r.get('id') == W[1]:
            if 'exceptionDetails' in r['result']: say('  화면 오류', json.dumps(r['result']['exceptionDetails'], ensure_ascii=False)[:300])
            return r['result']['result'].get('value')
def wait(e, t=30):
    for _ in range(t):
        if js(e): return True
        time.sleep(1)
    return False
g = dict(on=True, v=7.5)
def feed():
    lat, lon, t0, h = 35.172, 129.211, time.time(), 1
    while g['on']:
        t = time.time(); d = g['v'] * (t - t0); t0 = t; lat -= d * .5 / 111320; lon += d * .866 / 91000
        S.run(['adb', 'emu', 'geo', 'fix', f'{lon:.7f}', f'{lat:.7f}', '3', '10', f"{g['v'] * 1.94:.2f}"], capture_output=True); time.sleep(.8)
threading.Thread(target=feed, daemon=True).start()
sh('shell', 'svc', 'wifi', 'enable'); sh('shell', 'svc', 'data', 'enable'); sh('logcat', '-c'); sh('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1'); time.sleep(15)
sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity'); ok('앱이 켜짐', connect()); time.sleep(4); shot('기록'); ok('처음에 종목 묻기', js("!!document.querySelector('#sheet [data-ok]')")); js("document.querySelector('#sheet [data-s=Windfoil]').click();document.querySelector('#sheet [data-ok]').click()"); ok('이어서 별명과 클럽', js("!!document.querySelector('#h1')&&document.querySelector('#sheet [data-ok]').disabled")); time.sleep(1); shot('처음설정'); js("document.querySelector('#sheet [data-n]').click();document.querySelector('#sheet [data-n]').click()"); time.sleep(1); shot('기록-종목'); say('첫 화면:', js("document.querySelector('#view').innerText.slice(0,120)").replace('\n', ' / '))
ok('종목 그림', js("(async()=>(await Promise.all(C.sports.map(s=>new Promise(r=>{const i=new Image();i.onload=()=>r(1);i.onerror=()=>r(0);i.src='/res/drawable/'+s.icon+'.png'})))).every(Boolean))()"))
ok('입수 중 서버 연결', wait("/입수 중|안 타요/.test(document.querySelector('#lt').textContent)&&!/없어요|확인/.test(document.querySelector('#lt').textContent)", 20), js("document.querySelector('#lt').textContent"))
js("go('wind')"); ok('실제 예보', wait("!!document.querySelector('[data-d]')", 30), js("document.querySelector('#view').innerText")); ok('물때 그래프', js("/만조/.test(document.querySelector('#wb').innerHTML)")); say('들어온 예보:', js("JSON.stringify(Object.entries(wx[favs()[0]].m).map(([k,m])=>[k,m.w.filter(x=>x!=null).length,m.g.filter(x=>x!=null).length]))")); ok('예보 4개 이상', js('Object.keys(wx[favs()[0]].m).length') >= 4); time.sleep(1); shot('바람')
say('물때 숫자', js("mul(new Date())"), '음력', js("new Intl.DateTimeFormat('en-u-ca-dangi',{day:'numeric'}).format(new Date())"))
js("ls.set('wl_base','무이네 (Mui Ne)');spotNow=null;go('wind')"); ok('무이네 실제 예보', wait("!!document.querySelector('#wg')&&/그곳 시각/.test(document.querySelector('#wb').innerText)", 30)); time.sleep(1); shot('무이네'); js("go('live')"); time.sleep(5); shot('무이네-지도'); js("ls.set('wl_base',null);pinAt(34.60,127.78);go('wind')"); ok('찍은 자리 실제 예보와 물때', wait("!!document.querySelector('#wg')&&/만조/.test(document.querySelector('#wd').innerHTML)", 30), js("document.querySelector('#wb').innerText.slice(0,200)")); time.sleep(1); shot('찍은자리'); js("spotNow=null;go('live')"); time.sleep(1); js("mapPick('시험',()=>{})"); time.sleep(5); shot('지도찍기'); js('pop()'); say('등록 요청 칸:', js("open_('places_extra').then(x=>JSON.stringify(x))")); time.sleep(5); shot('입수중'); ok('지도 조각', js("[...maps[0].img.values()].filter(i=>i.ok).length") > 0)
js("go('rank')"); ok('랭킹 화면', wait("!/보는 중/.test(document.querySelector('#rl').innerText)")); shot('랭킹')
name = '시험' + str(random.randint(1000, 9999)); r = js(f"(async()=>{{C.me=await call('share',{{live:true,rank:true}});const r=await call('profile',{{nick:'{name}',sail:'',club:''}});if(!r.error)C.me=r;return r.error||r.nick}})()"); ok('별명 저장', r == name, r); pf = lambda n, s='': js(f"call('profile',{{nick:'{n}',sail:'{s}',club:''}}).then(r=>{{if(!r.error)C.me=r;return r.error||r.nick+'/'+r.sail}})"); a = [pf(name + 'a'), pf(name + 'b'), pf(name + 'c'), pf(name + 'b', 'KOR-7')]; ok('별명은 한 번 바꾸고 한 번 고친 뒤 막힘, 세일넘버는 됨', a[0] == name + 'a/' and a[1] == name + 'b/' and '일부터 바꿀 수 있어요' in (a[2] or '') and a[3] == name + 'b/KOR-7', a); js(f"saveHello({{nick:'{name}b',sail:'KOR-7',club:'',solo:true,back:0}})"); ok('처음 설정 저장', js(f"C.me.nick==='{name}b'&&C.me.sail==='KOR-7'&&ls.get('wl_noclub')===1")); name += 'b'; r = js("open_('sub_clubs').then(L=>L?L.length:-1)"); ok('하위 클럽 목록', (r or 0) >= 23, r)
js("call('gearAdd',{sport:'Windfoil',field:'sail',num:'6.2',width:''})"); js("go('home');begin('Windfoil')"); time.sleep(6); shot('기록중-시작'); ok('기록 서비스', 'PhoneRecordingService' in sh('shell', 'dumpsys', 'activity', 'services', PKG)); ok('GPS 잡힘', wait('C.live.fix&&C.live.m>20', 40), js('JSON.stringify(C.live)')); shot('기록중')
say('지금', js('JSON.stringify(C.live)')); ok('스팟 이름', js('C.live.spot').startswith('부산 송정') if js('C.live.spot') else False, js('C.live.spot'))
sh('shell', 'input', 'keyevent', 'KEYCODE_SLEEP'); time.sleep(45); sh('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP'); sh('shell', 'wm', 'dismiss-keyguard'); time.sleep(3)
s1, m1 = js('C.live.sec'), js('C.live.m'); ok('화면을 꺼도 이어짐', s1 > 50 and m1 > 250, (s1, m1)); say('시간·거리', s1, m1)
L = js("open_('live_now').then(L=>JSON.stringify(L))"); ok('입수 중에 내가 보임', name in (L or ''), L); ok('서버에 좌표가 없음', '35.1' not in (L or '') and '129.' not in (L or ''))
wait('C.live.sec>75', 40); js("call('gearAdd',{sport:'Windfoil',field:'sail',num:'5.4',width:''})"); js('changeGear()'); time.sleep(2); js("document.querySelector('#sheet [data-v=\"5.4\"]').click()"); shot('장비바꾸기'); js("document.querySelector('#sheet [data-ok]').click()"); time.sleep(1.5); shot('장비바꾼뒤'); ok('타는 중에 장비 바꾸기', js("C.live.gear.sail==='5.4'&&C.live.on"), js('JSON.stringify(C.live.gear)')); time.sleep(15); js("call('pause')"); time.sleep(3); a = js('C.live.sec'); time.sleep(4); ok('멈추면 시간도 멈춤', js('C.live.sec') == a); js("call('resume')"); time.sleep(2); js("call('stop')")
ok('저장되고 자세히 열림', wait("!!document.querySelector('[data-del]')", 40)); ok('장비 적힘', js("/6\\.2/.test(document.querySelector('.body').innerText)")); wait("!!document.querySelector('.gp')", 15); gp = js("document.querySelector('.gp')?document.querySelector('.gp').innerText:''") or ''; ok('장비별로 나뉨', '세일 6.2' in gp and '세일 5.4' in gp, gp.replace('\n', ' ')); say('장비별:', gp.replace('\n', ' '), js('JSON.stringify(R[0].gearLog)')); js("document.querySelector('[data-replay]').click()"); ok('3D 다시 보기 켜짐', wait("!!document.querySelector('.rpb canvas')&&window.__rp&&!!__rp.e", 40), js("document.querySelector('#over').innerText.slice(0,200)")); time.sleep(6); say('3D 그리기:', js("(async()=>{const e=__rp.e;let n=0;const o=e.draw.bind(e);e.draw=s=>{n++;o(s)};await new Promise(r=>setTimeout(r,4000));return JSON.stringify({초당:n/4,크기:e.q,오류:e.gl.getError(),점:e.N})})()")); js("__rp.seek(__rp.e.sTop+1)"); shot('3D-고르기'); js("(()=>{const o=ridePath;window.ridePath=(...a)=>({...o(...a),c:[34.715,127.676]});const q=Land.make;Land.make=async(...a)=>{const t=performance.now(),r=await q(...a);window.__lt=Math.round(performance.now()-t);return r};document.querySelector('[data-next]').click();const w=document.querySelector('[data-w=spot],[data-w=land]');if(w.getAttribute('aria-checked')!=='true')w.click();document.querySelector('[data-go]').click()})()"); ok('주변 땅 그림', wait("!!__rp.e.ld&&!document.querySelector('.rpl')", 60)); time.sleep(6); say('땅 만들기:', js("JSON.stringify({밀리초:window.__lt,화질:__rp.e.q,오류:__rp.e.gl.getError()})")); js("__rp.seek(1.3)"); shot('3D-하늘에서'); js("__rp.seek(5.2)"); shot('3D-내려옴'); js("__rp.seek(__rp.e.sTop+1)"); shot('3D-재생'); js("__rp.seek(__rp.e.t2+2)"); shot('3D-전체'); js("__rp.seek(__rp.e.END-.5)"); shot('3D-끝'); sh('shell', 'input', 'keyevent', 'KEYCODE_HOME'); time.sleep(3); sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity'); time.sleep(3); js("__rp.seek(__rp.e.sTop+1)"); shot('3D-돌아와서'); ok('앱을 나갔다 와도 그림', js("__rp.e&&!__rp.e.gl.isContextLost()")); js("pop();pop();pop()"); ok('3D 닫고 기록으로', js("!!document.querySelector('[data-del]')")); time.sleep(3); shot('자세히'); say('자세히:', js("document.querySelector('.big3').innerText").replace('\n', ' ')); mm = js("(async()=>{const id=R[0].id,g=async()=>((await call('records')).find(x=>x.id===id).meta.memo||''),a=await call('memo',{id,text:' 바람 좋았음.\\n둘째 줄 '}),b=await g();const e=await call('memo',{id:'없는기록',text:'x'});await call('memo',{id,text:'가'.repeat(400)});const l=(await g()).length;await call('memo',{id,text:' '});const z=await g();await call('memo',{id,text:'남는 메모'});return JSON.stringify([a===true,b,!!e.error,l,z])})()"); ok('메모 저장·길이·지우기', json.loads(mm or '[]') == [True, '바람 좋았음.\n둘째 줄', True, 300, ''], mm); ok('그날 예보 저장', js("!!(R[0].fc&&R[0].fc.w.length===24&&R[0].fc.w[12]!=null&&R[0].fc.m==='종합평균')"), js('JSON.stringify(R[0].meta)')); say('예보 줄:', js("document.querySelector('#fc').innerText.slice(0,60)").replace('\n', ' '))
js("document.querySelector('#over').scrollTop=620"); time.sleep(1); shot('자세히-아래')
# 물 위인지: 목록에 있는 공개 스팟의 앞바다는 물, 시청 같은 뭍은 뭍으로 나와야 한다
sea = json.loads(js("(async()=>{const o=[];for(const p of C.places.filter(p=>!p.own&&!p.pin&&p.country==='한국')){let w=await call('waterTest',{lat:p.lat,lon:p.lon}),near=w;for(let i=0;i<8&&near!==true;i++)near=await call('waterTest',{lat:p.lat+.0036*Math.cos(i*Math.PI/4),lon:p.lon+.0044*Math.sin(i*Math.PI/4)});o.push([p.name,w,near])}return JSON.stringify(o)})()") or '[]'); no = [n for n, w, _ in sea if w is not True]; say('자리 바로 그 점이 물이 아닌 곳', len(no), '/', len(sea), no); no = [n for n, _, w in sea if w is not True]
land = json.loads(js("(async()=>{const o=[];for(const [n,a,b] of [['서울시청',37.5663,126.9779],['광양시청',34.9407,127.6959],['부산역',35.1151,129.0414],['대전시청',36.3504,127.3845],['한라산',33.3617,126.5292],['경부고속도로',36.9,127.17]])o.push([n,await call('waterTest',{lat:a,lon:b})]);return JSON.stringify(o)})()") or '[]'); ok('뭍은 뭍', len(land) == 6 and all(w is False for _, w in land), land)
lake = json.loads(js("(async()=>{const o=[];for(const [n,a,b] of [['한강 뚝섬',37.5275,127.0660],['경포호',37.7941,128.9008],['함덕 해변 앞',33.5445,126.6690],['무창포 갯벌',36.2480,126.5340],['함평만 갯벌',35.1200,126.4100]])o.push([n,await call('waterTest',{lat:a,lon:b})]);return JSON.stringify(o)})()") or '[]'); say('강·호수·갯벌', lake); ok('강과 호수도 물', len(lake) == 5 and lake[0][1] is True and lake[1][1] is True, lake)
ok('이 기록은 물 위', wait("reload().then(()=>R[0].water===true)", 40), js('JSON.stringify([R[0].water,R[0].distM])'))
q = "open_('live_now').then(L=>!L.some(x=>x.nickname==='%s'))" % name; ok('끝내면 입수 중에서 빠짐', wait(q, 40)); ok('랭킹에 올라감', wait("open_('ranking',{p_period:'today',p_by:'distance'}).then(L=>L.some(x=>x.nickname==='%s'))" % name, 20))
x = js("open_('ranking',{p_period:'today',p_by:'speed'}).then(L=>JSON.stringify(L.find(x=>x.nickname==='%s')||null))" % name); y = json.loads(x or 'null') or {}; ok('10초로 스피드 순위', bool(y) and 0 < (y.get('best_kmh') or 0) <= (y.get('best2_kmh') or 0) <= (y.get('top_kmh') or 0) and y.get('sport') == 'Windfoil', x)
# 워치에서 온 것처럼 넣어 보기 (실제 폰·워치 연결은 가상 기기에서 못 해 본다)
TW = "(async()=>{const s=(await call('records'))[0],g='<gpx><trk><trkseg>'+Array.from({length:120},(_,i)=>`\\n      <trkpt lat=\"${(34.9310+i*5/111195).toFixed(7)}\" lon=\"127.7790000\"><time>${new Date(s.startTs-864e5+i*1000).toISOString()}</time><extensions><krw:speedKts>9.7</krw:speedKts></extensions></trkpt>`).join('')+'\\n</trkseg></trk></gpx>';return JSON.stringify(await call('watchTest',{id:'20261229-101010-Windfoil',summary:JSON.stringify({...s,startTs:s.startTs-864e5,distM:595,elapsedSec:120}),gpx:g,cid:'00000000-0000-0000-0000-000000000001'}))})()"
a = js(TW); b = js(TW); js('reload()'); time.sleep(1); ok('워치 기록이 들어옴', a == 'true' and b == 'false' and js("R.length===2&&R[1].watch&&R[1].spot==='광양 풍해인'"), (a, b, js('JSON.stringify(R.map(r=>[r.id,r.watch,r.spot]))'))); js("go('home');detail(R[1].id)"); ok('워치 기록 자세히', wait("!!document.querySelector('[data-del]')", 20)); time.sleep(2); shot('워치기록'); js("pop()"); js("call('remove',{id:R[1].id}).then(reload)"); time.sleep(1.5); ok('워치 기록 지우기', js('R.length') == 1)
x = js("call('watchPull').then(r=>JSON.stringify(r))"); ok('워치 없이 눌러도 괜찮음', '"nodes":0' in (x or ''), x)
sh('shell', 'am', 'force-stop', PKG); time.sleep(2); sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity'); connect(); ok('껐다 켜도 기록이 있음', js('R.length') == 1); ok('예보도 남아 있음', js('!!R[0].fc'))
js("begin('SUP')"); time.sleep(40); sh('shell', 'am', 'crash', PKG); time.sleep(3); sh('logcat', '-b', 'crash', '-c'); sh('shell', 'am', 'force-stop', PKG); sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity'); connect(); ok('갑자기 꺼진 기록 되살림', wait('R.length===2', 10), js('R.length'))

def click(*words):
    import re
    for _ in range(8):
        # 가상 폰 자체의 '응답 없음' 창이 버튼을 가리면 닫는다
        sh('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')
        sh('shell', 'uiautomator', 'dump', '/sdcard/u.xml'); x = sh('shell', 'cat', '/sdcard/u.xml')
        # 가상 폰의 홈 화면 앱이 멈춘 창만 닫는다. 우리 앱이 멈춘 창이면 닫지 않고 실패로 남긴다
        if "isn't responding" in x:
            if 'Launcher isn' in x: words_ = ('Close app',)
            else: say('  응답 없음 창', re.findall(r'text="([^"]*responding)"', x)); words_ = words
        else: words_ = words
        for w in words_:
            m = re.search(r'text="[^"]*' + w + r'[^"]*"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
            if m: a, b, c, d = map(int, m.groups()); sh('shell', 'input', 'tap', str((a + c) // 2), str((b + d) // 2)); time.sleep(3)
            if m and words_ is words: return True
            if m: break
        time.sleep(1)
    return False
js("call('memo',{id:R[0].id,text:'백업 메모'})"); n0 = js('R.length'); js("call('backup')"); time.sleep(4); shot('백업창'); ok('백업 저장', click('SAVE', 'Save')); time.sleep(2); old = js('R[0].id'); js(f"call('remove',{{id:'{old}'}}).then(reload)"); time.sleep(2); ok('하나 지움', js('R.length') == n0 - 1)
js("call('restore')"); time.sleep(4); shot('불러오기창'); ok('백업 고르기', click('windlog-')); time.sleep(3); ok('불러오면 돌아옴', js('R.length') == n0 and js(f"R.some(r=>r.id==='{old}')"), js('R.length')); ok('메모도 돌아옴', js(f"(R.find(r=>r.id==='{old}')||{{}}).memo||''") == '백업 메모'); ok('경로도 돌아옴', (js(f"call('track',{{id:'{old}'}}).then(t=>t.p.length)") or 0) > 5); js("call('restore')"); time.sleep(4); click('windlog-'); ok('두 번 불러와도 안 겹침', js('R.length') == n0)
i = js('R[0].id'); js(f"call('remove',{{id:'{i}'}})"); js('reload()'); ok('기록 지우기', js('R.length') == 1)
r = js("call('pairx')"); r = js("call('pair',{code:'000000'}).then(r=>r.error)"); ok('틀린 연결 숫자', '달라요' in (r or ''), r)
r = js("call('ask',{kind:'문의',note:'시험',contact:'x'.repeat(201)}).then(r=>r.error)"); ok('문의가 서버까지 닿음 (긴 연락처는 거절, 메일은 안 감)', '잠시 뒤' in (r or ''), r)
from PIL import Image as PI; import base64 as B6, io as IO0
b0 = IO0.BytesIO(); im0 = PI.new('RGB', (4000, 3000), (200, 60, 40)); im0.paste((20, 60, 200), (0, 0, 2000, 3000)); ex = PI.Exif(); ex[274] = 6; ex[34853] = {1: 'N', 2: (34.0, 0.0, 0.0), 3: 'E', 4: (128.0, 0.0, 0.0)}; im0.save(b0, 'JPEG', exif=ex)
open('/tmp/t.jpg', 'wb').write(b0.getvalue()); sh('push', '/tmp/t.jpg', '/data/local/tmp/t.jpg'); sh('shell', 'chmod', '644', '/data/local/tmp/t.jpg'); say('사진 넣기', sh('shell', 'run-as', PKG, 'cp', '/data/local/tmp/t.jpg', 'files/t.jpg'), sh('shell', 'run-as', PKG, 'ls', '-l', 'files')); r = js("call('photoTest').then(r=>r.img||r.error)"); say('앱이 남긴 말', sh('logcat', '-d', '-s', 'WindLog:W')[-500:]); raw = B6.b64decode(r) if len(r or '') > 500 else b''
im1 = PI.open(IO0.BytesIO(raw)) if raw else None; ok('사진을 바로 세우고 줄임, 찍은 위치 없음', bool(im1) and im1.size == (960, 1280) and b'Exif' not in raw and im1.getpixel((480, 200))[2] > 150 and im1.getpixel((480, 1100))[0] > 150, im1 and (im1.size, im1.getpixel((480, 200))) or r)
# 공지 그림: 길쭉한 그림도 너비가 그대로라 글자가 읽히는지, 진짜 웹뷰에서 줄여지는지, 운영자가 아니면 못 올리는지
b9 = IO0.BytesIO(); PI.effect_noise((1080, 2966), 60).convert('RGB').save(b9, 'JPEG', quality=90); open('/tmp/l.jpg', 'wb').write(b9.getvalue()); sh('push', '/tmp/l.jpg', '/data/local/tmp/l.jpg'); sh('shell', 'chmod', '644', '/data/local/tmp/l.jpg'); sh('shell', 'run-as', PKG, 'cp', '/data/local/tmp/l.jpg', 'files/t.jpg')
r = json.loads(js("(async()=>{const g=await call('photoTest',{long:true}),s=await shrink('data:image/jpeg;base64,'+g.img);window.SH=s;return JSON.stringify([s.w,s.h,s.data.length,s.thumb.length,s.data.slice(0,4)])})()") or '[]'); ok('긴 그림 줄이기', len(r) == 5 and abs(r[1] / r[0] - 2966 / 1080) < .01 and r[2] <= 640000 and r[3] <= 36000 and r[4] == 'UklG', r)
r = js("(async()=>{const a=await open_('notice_pics'),b=await call('noticePic',{id:'11111111-1111-1111-1111-111111111111'}),c=await call('noticePic',{id:'../x'}),d=await call('look',{fn:'admin_pic_add',body:{p_data:SH.data,p_thumb:SH.thumb,p_w:SH.w,p_h:SH.h}});return JSON.stringify([Array.isArray(a),b,c,d.error])})()"); ok('실제 서버: 그림 목록은 누구나, 올리기는 운영자만', json.loads(r or '[]') == [True, None, None, '운영자만 할 수 있어요'], r)
js("window.PP=null;void call('pickPhoto').then(r=>window.PP=r)"); time.sleep(5); shot('사진고르기'); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(3)
if not js('!!window.PP'): sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(3)
ok('사진을 안 고르고 닫아도 됨', js('JSON.stringify(window.PP)') == '{}', js('JSON.stringify(window.PP)'))
v0 = js("call('look',{fn:'save_look',body:{p:{text:'KR89',color:2,bg:'wave',worn:''}}}).then(r=>JSON.stringify(r))"); READY = '준비 중' not in (v0 or ''); say('프로필 서버', '적용됨' if READY else '아직', v0)
if READY:
    v0 = json.loads(v0)['data']; ok('프로필 저장', v0['text'] == 'KR89' and v0['bg'] == 'wave' and not any(x['k'] == 'tester' for x in v0['badges']) and bool(v0.get('tester_on')) and '받지 않은' in (js("call('look',{fn:'save_look',body:{p:{worn:'tester'}}}).then(r=>r.error||'')") or ''), v0)
    p1 = js("(async()=>{const s=await crop0();const r=await call('look',{fn:'save_photo',body:{p_kind:'face',p_data:s}});return JSON.stringify(r.data?[r.data.photo,r.data.pub]:r)})()".replace('crop0()', "new Promise(async z=>{const g=await call('photoTest'),i=new Image();i.onload=()=>{const c=document.createElement('canvas');c.width=c.height=320;c.getContext('2d').drawImage(i,0,0,320,427);z(c.toDataURL('image/jpeg',.85).split(',')[1])};i.src='data:image/jpeg;base64,'+g.img})")); q1 = json.loads(p1); ok('사진 올리기', isinstance(q1, list) and bool(q1[0]), p1)
    if isinstance(q1, list): ok('남이 보는 프로필과 사진', js(f"open_('rider_profile',{{p_pub:'{q1[1]}'}}).then(async o=>o&&o.nickname==='{name}'&&o.photo==='{q1[0]}'&&(await open_('photos_get',{{p_ids:[o.photo]}}))[0].data.length>1000)"), p1); ok('숨은 정보가 있으면 서버가 거절', '쓸 수 없어요' in (js("call('look',{fn:'save_photo',body:{p_kind:'face',p_data:btoa('\\xff\\xd8\\xffExif'+'a'.repeat(400)+'\\xff\\xd9')}}).then(r=>r.error||'')") or ''))
    js("lookAt=0;go('me')"); time.sleep(4); shot('배지축하'); js("while(stack.length)pop()"); js("lookAt=Date.now();go('me')"); time.sleep(2); shot('내프로필')
if READY:
    AV = js("call('look',{fn:'save_avatar',body:{p_avatar:'11010604222'}}).then(r=>JSON.stringify(r))"); ok('캐릭터 저장', '11010604222' in (AV or ''), AV); ok('이상한 캐릭터는 거절', js("call('look',{fn:'save_avatar',body:{p_avatar:'99999999999'}}).then(r=>!!r.error)")); js("while(stack.length)pop();shut();charPage()"); time.sleep(2); shot('캐릭터'); js("while(stack.length)pop()")
    ok('캐릭터 그림을 사진으로', js("charShot(chRead('11010604222')).then(s=>!!s&&s.startsWith('data:image/jpeg')&&s.length>4000&&s.length<80000)"))
ok('시상대 캐릭터 읽기', js("open_('avatars',{p_names:['없는사람']}).then(L=>Array.isArray(L))")); js("go('rank')"); time.sleep(4); shot('시상대'); js("go('me')"); time.sleep(1)
# 클럽장 초대: 카카오톡이 없는 폰에서는 보낼 앱을 고르는 창이 떠야 한다
js("call('shareKakao',{text:'시험 초대'})"); time.sleep(4); w_ = sh('shell', 'dumpsys', 'activity', 'activities'); ok('카카오톡이 없으면 앱 고르기', 'ChooserActivity' in w_ or 'ResolverActivity' in w_, [l.strip()[:160] for l in w_.splitlines() if 'Resumed' in l][:3]); shot('초대-고르기'); sh('shell', 'input', 'keyevent', '4'); time.sleep(2); ok('돌아오면 앱 그대로', js('!!C.me'))
# 시상대를 여러 번 여닫아도 앱이 그대로인지 (그림이 무거워 꺼지지 않는지)
p0 = sh('shell', 'pidof', PKG).strip()
for _ in range(20): js("go('rank')"); time.sleep(1.2); js("go('me')"); time.sleep(.4)
ok('시상대 20번 여닫아도 그대로', p0 and sh('shell', 'pidof', PKG).strip() == p0 and PKG not in sh('logcat', '-d', '-b', 'crash'))
say('메모리', ' '.join(l.strip() for l in sh('shell', 'dumpsys', 'meminfo', PKG).splitlines() if 'TOTAL PSS' in l or 'Graphics:' in l))
nw = js("open_('notices').then(L=>Array.isArray(L)?L.length:-1)"); ok('공지 읽기', (nw or 0) >= 0, nw); mc = js("call('look',{fn:'my_club'}).then(r=>JSON.stringify(r))"); ok('내 클럽 읽기', '"admin": false' in (mc or '') or '"admin":false' in (mc or ''), mc)
js("call('profile',{nick:C.me.nick,sail:'',club:'광양 풍해인'}).then(r=>{if(!r.error)C.me=r})"); time.sleep(2); ok('구글 없이는 클럽장 신청이 막힘', '구글을 먼저' in (js("call('look',{fn:'ask_chief',body:{p_note:''}}).then(r=>r.error||'')") or '')); ok('운영 기능이 막힘', '운영자만' in (js("call('look',{fn:'admin_home'}).then(r=>r.error||'')") or '') and '운영자만' in (js("call('look',{fn:'admin_notice_save',body:{p:{kind:'공지',title:'a',body:'b'}}}).then(r=>r.error||'')") or '')); js("clubSheet('광양 풍해인')"); time.sleep(3); shot('클럽창'); js('shut()'); js("go('rank')"); time.sleep(4); shot('황금무대'); js("news()"); time.sleep(2); shot('공지'); js("while(stack.length)pop()")
js("go('me')"); ok('구글 단추가 보임', js("C.me.canGoogle&&!!document.querySelector('[data-google]')")); shot('구글단추'); old = js('C.me.nick')
js("window.GR=null;void call('google',{}).then(r=>window.GR=r)"); time.sleep(8); shot('구글창'); say('구글 창:', js("JSON.stringify(window.GR&&[window.GR.error,window.GR.stop])"))
for _ in range(3):
    if js('!!window.GR'): break
    sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(3)
sh('shell', 'monkey', '-p', PKG, '-c', 'android.intent.category.LAUNCHER', '1'); time.sleep(3)
ok('구글 계정이 없거나 닫아도 별명 그대로', js("!!window.GR&&!window.GR.google&&window.GR.nick==='%s'" % old), js('JSON.stringify(window.GR)')); shot('구글닫은뒤')
r = js("call('wipe').then(r=>r.error||'ok')"); ok('서버 기록 모두 지움', r == 'ok', r); ok('랭킹에서도 사라짐', wait("open_('ranking',{p_period:'today',p_by:'distance'}).then(L=>!L.some(x=>x.nickname==='%s'))" % name, 20))
# ── 알림 ── 낮 12시인 시간대로 바꿔서 밤이라 안 보내는 일이 없게 한다
off = 12 - time.gmtime().tm_hour; sh('shell', 'cmd', 'alarm', 'set-timezone', f"Etc/GMT{-off:+d}"); sh('shell', 'setprop', 'persist.sys.timezone', f"Etc/GMT{-off:+d}"); sh('shell', 'pm', 'grant', PKG, 'android.permission.POST_NOTIFICATIONS')
sh('shell', 'am', 'force-stop', PKG); sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity'); connect(); wait('ready', 15); say('폰 시각', sh('shell', 'date').strip(), js('new Date().getHours()'))
note = lambda: sh('shell', 'dumpsys', 'notification', '--noredact'); posted = lambda t: any(t in l for l in note().split('mNotificationList')[0].split('Notification List:')[-1].splitlines())
def tap(t):  # 알림 창을 내리고 그 글자를 누른다
    sh('shell', 'cmd', 'statusbar', 'expand-notifications'); time.sleep(3); sh('shell', 'uiautomator', 'dump', '/sdcard/u.xml'); x = sh('shell', 'cat', '/sdcard/u.xml'); import re
    m = [b for n, b in re.findall(r'text="([^"]*)"[^>]*?bounds="(\[[^"]+)"', x) if t in n]; shot('알림창')
    if not m: say('  알림 창에 없음', t, re.findall(r'text="([^"]+)"', x)[:30]); sh('shell', 'cmd', 'statusbar', 'collapse'); return False
    a_, b_, c_, d_ = map(int, re.findall(r'\d+', m[0])); sh('shell', 'input', 'tap', str((a_ + c_) // 2), str((b_ + d_) // 2)); time.sleep(3); return True
js("go('me');alertPage().then(windAlerts)"); time.sleep(2); ok('알림 허락됨', js('AL.allowed')); SP = ['제주 삼양 윈드서핑', '무이네 (Mui Ne)', '부산 송정 클럽', '고성 당항포 클럽', '광양 풍해인']
r = js("(async()=>{AL.spots=%s.map(place).filter(Boolean).map(p=>({n:p.name,la:p.lat,lo:p.lon,ms:3,h:1,dir:'any',secs:ALL8,on:true}));await alSave();return AL.spots.length})()" % json.dumps(SP, ensure_ascii=False)); ok('지역 저장', (r or 0) >= 4, r); time.sleep(1); js("alTop().show()"); shot('바람알림')
j = sh('shell', 'dumpsys', 'jobscheduler', PKG); ok('다음 확인이 예약됨', 'SystemJobService' in j, j[:600])
t = json.loads(js("call('alertsTry').then(r=>JSON.stringify(r))") or '{}'); ok('예보 다 받음', t.get('fail') == 0, t); time.sleep(2); ok('바람 알림이 옴', (t.get('sent') or 0) > 0 and posted('바람'), t); say('바람 알림:', t, [l.strip()[:220] for l in note().splitlines() if 'android.title=' in l or 'android.bigText=' in l][:12])
# 폰이 계산한 것과 화면 미리보기가 같은지
pv = js("(async()=>{const o=[];for(const s of AL.spots){const w=await weather(place(s.n)),M=mdRows(w,mdMain());if(runOf(M.w.slice(24,48),M.d.slice(24,48),s.ms,s.h,s.secs))o.push(s.n)}return JSON.stringify(o)})()"); ok('미리보기와 알림 수가 같음', len(json.loads(pv or '[]')) == t.get('sent'), (pv, t))
sh('shell', 'input', 'keyevent', 'KEYCODE_HOME'); time.sleep(1); hit = tap('바람 좋아요') or tap('바람이 아주 세요'); ok('누르면 내일 예보로', hit and wait("tab==='wind'&&dayNow===1", 10), js('JSON.stringify([tab,dayNow,spotNow])')); shot('알림으로연예보')
js("call('alertsClear')"); time.sleep(1); js("call('alertsSoon')"); SENT = lambda: sh('shell', 'run-as', PKG, 'cat', f'/data/data/{PKG}/shared_prefs/windlog_alerts.xml').count('|'); ok('정한 시각 일이 알림을 보냄', any(time.sleep(3) or SENT() >= t.get('sent', 9) for _ in range(30)) and posted('바람'), SENT()); time.sleep(2); js("call('alertsClear')"); time.sleep(1); js("call('alertsSoon')"); time.sleep(20); ok('같은 날 두 번은 안 보냄', not posted('바람 좋아요') and not posted('바람이 아주'))
js("call('alertsClear')"); js(TW); js("reload().then(()=>call('watchTell'))"); time.sleep(2); ok('워치 기록 알림', posted('워치 기록이 저장됐어요')); ok('눌러서 메모', tap('메모 남기기') and wait("!!document.querySelector('#sheet textarea')", 10)); js("shut();while(stack.length)pop()"); js("call('remove',{id:(R.find(r=>r.watch)||{}).id||'x'}).then(reload)")
# 바로 오는 알림 (v0.18.0): 구글이 주소를 내주는지, 받은 글이 알림으로 뜨는지, 끄면 안 뜨는지, 누르면 그곳이 열리는지
js("call('alertsClear')"); n = js("call('pushProbe').then(r=>JSON.stringify(r))"); ok('알림 주소를 받음', (n or '0').isdigit() and int(n) > 80, n)
PT = lambda k, t: js("call('pushTry',%s).then(r=>JSON.stringify(r))" % json.dumps(dict(kind=k, title=t, body='파도지기 님 · 광양 풍해인', tap='live' if k == 'first' else 'admin'), ensure_ascii=False))
ok('첫 입수 알림', PT('first', '오늘 첫 입수예요') == 'true' and (time.sleep(2) or posted('오늘 첫 입수예요'))); ok('모르는 종류는 안 뜸', PT('x', '이상한 것') == 'false')
js("(async()=>{AL.op_ask=false;await alSave()})()"); time.sleep(1); ok('끄면 안 뜸', PT('op_ask', '건의가 왔어요') == 'false' and js('AL.op_ask===false&&AL.first===true')); shot('첫입수알림')
sh('shell', 'input', 'keyevent', 'KEYCODE_HOME'); time.sleep(1); ok('누르면 입수 중', tap('오늘 첫 입수예요') and wait("tab==='live'", 10), js('tab'))
g['v'] = 6; js("call('alertsStill',{ms:25000})"); js("go('home');begin('SUP')"); wait('C.live.fix', 30); time.sleep(40); ok('움직이면 안 울림', not posted('아직 기록 중')); g['v'] = 0; ok('멈추면 알림', any(time.sleep(5) or posted('아직 기록 중') for _ in range(14))); ok('계속 탈래요', tap('계속 탈래요')); time.sleep(3); sh('shell', 'cmd', 'statusbar', 'collapse'); ok('알림만 사라지고 기록은 그대로', not posted('아직 기록 중') and js('C.live.on')); time.sleep(35); ok('계속 멈춰 있어도 또 안 울림', not posted('아직 기록 중'))
g['v'] = 6; time.sleep(25); g['v'] = 0; ok('다시 타다 멈추면 또 알림', any(time.sleep(5) or posted('아직 기록 중') for _ in range(14))); n0 = js('R.length'); ok('알림에서 끝내기', tap('끝내기')); sh('shell', 'cmd', 'statusbar', 'collapse'); ok('기록이 저장됨', wait("!C.live.on&&!C.live.saving&&R.length>%d" % (n0 or 0), 30), js('JSON.stringify([C.live,R.length])')); ok('끝내면 알림도 사라짐', not posted('아직 기록 중')); g['v'] = 7.5
js("(async()=>{AL.spots=[];await alSave()})()"); js("call('wipe')"); ok('알림 시험 동안 안 꺼짐', PKG not in sh('logcat', '-d', '-b', 'crash'))
sh('shell', 'monkey', '-p', PKG, '--throttle', '60', '--pct-syskeys', '0', '-s', '7', '1200', t=180); time.sleep(3); c = sh('logcat', '-d', '-b', 'crash'); ok('마구 눌러도 안 꺼짐', PKG not in c, c[:2500]); shot('마구누른뒤')
connect(); ok('마구 누른 뒤 서버 흔적 지움', js("call('wipe').then(r=>r.error||'ok')") == 'ok')
g['on'] = False; open('out/logcat.txt', 'w').write('\n'.join(l for l in sh('logcat', '-d').splitlines() if 'WindLog' in l or 'chromium' in l or 'AndroidRuntime' in l)[-20000:]); say('실패', len(bad), bad)
import base64, glob, io
from PIL import Image
fs = sorted(glob.glob('out/*.png')); im = Image.new('RGB', (6 * 366, (len(fs) + 5) // 6 * 806), 'white')
for i, f in enumerate(fs):
    try: im.paste(Image.open(f).convert('RGB').resize((360, 800)), (i % 6 * 366, i // 6 * 806))
    except Exception: pass
b = io.BytesIO(); im.save(b, 'JPEG', quality=70); d = base64.b64encode(b.getvalue()).decode()
for i in range(0, len(d), 3000): print('IMG', d[i:i + 3000])
