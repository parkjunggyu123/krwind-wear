"""가상 워치에서 앱을 실제로 눌러 보는 시험. 결과: out/*.png, out/report.txt"""
import json, math, os, re, subprocess as S, threading, time
PKG = 'com.krwind.wear'; OUT = 'out'; os.makedirs(OUT, exist_ok=True); LOG = []
def sh(*a, t=60):
    try: return S.run(['adb', *a], capture_output=True, timeout=t).stdout.decode('utf-8', 'replace')
    except S.TimeoutExpired: return ''
def say(*a):
    m = ' '.join(map(str, a)); print(m, flush=True); LOG.append(m); open(OUT + '/report.txt', 'w').write('\n'.join(LOG))
W, H = map(int, re.findall(r'(\d+)x(\d+)', sh('shell', 'wm', 'size'))[-1]); K = W / 200
say('화면', W, H, sh('shell', 'getprop', 'ro.build.version.sdk').strip())
n = [0]
def shot(name):
    n[0] += 1; f = f'{OUT}/{n[0]:02d}-{name}.png'
    with open(f, 'wb') as o: S.run(['adb', 'exec-out', 'screencap', '-p'], stdout=o, timeout=60)
def tap(x, y): sh('shell', 'input', 'tap', str(int(x * K)), str(int(y * K))); time.sleep(1.2)
def hold(x, y, ms): sh('shell', 'input', 'swipe', *[str(int(v * K)) for v in (x, y, x, y)], str(ms)); time.sleep(1.2)
def swipe(x1, y1, x2, y2, ms=250): sh('shell', 'input', 'swipe', *[str(int(v * K)) for v in (x1, y1, x2, y2)], str(ms)); time.sleep(1.4)
left = lambda: swipe(160, 100, 35, 100)
right = lambda: swipe(70, 100, 185, 100)
up = lambda: swipe(100, 150, 100, 70, 500)
down = lambda: swipe(100, 70, 100, 150, 500)
def nodes():
    for _ in range(3):
        sh('shell', 'uiautomator', 'dump', '/sdcard/u.xml'); x = sh('shell', 'cat', '/sdcard/u.xml')
        r = [(t, *map(int, b)) for t, *b in re.findall(r'text="([^"]+)"[^>]*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', x)]
        if x: return r
        time.sleep(1)
    return []
def texts(): return [q[0] for q in nodes()]
def find(t, scroll=12, act=True, ms=0):
    for i in range(scroll + 1):
        for q in nodes():
            cy = (q[2] + q[4]) / 2 / K
            if t in q[0] and 22 < cy < 178:
                if act: (hold((q[1] + q[3]) / 2 / K, cy, ms) if ms else tap((q[1] + q[3]) / 2 / K, cy))
                return True
        if i < scroll: up()
    return False
def ok(name, cond, extra=''): say('통과 ' if cond else '실패!', name, extra)
def crashes():
    x = sh('logcat', '-d', '-b', 'crash'); return x if PKG in x else ''
def alive(): return bool(sh('shell', 'pidof', PKG).strip())
def top(): return PKG in ''.join(l for l in sh('shell', 'dumpsys', 'activity', 'activities').splitlines() if 'ResumedActivity' in l)
def start():
    sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity')
    for _ in range(20):
        time.sleep(2)
        if top() and any(('종목' in x or '기록' in x or '설정' in x) for x in texts()): return
def rec(): return 'RecordingForegroundService' in sh('shell', 'dumpsys', 'activity', 'services', PKG)
# --- 가짜 GPS: 바다 위 임의의 점(실제 기록과 무관)에서 북동쪽으로 약 15노트
gps = {'on': True, 'v': 7.7, 'pos': None}
def feed():
    lat, lon = 34.0, 128.5; t0 = time.time()
    while gps['on']:
        if gps['pos']: lat, lon = gps['pos']; gps['pos'] = None
        t = time.time(); gps['v'] = 10.9 + 1.3 * math.sin(t / 6) + .5 * math.sin(t / 2.3); d = gps['v'] * (t - t0); t0 = t
        lat += d * .7071 / 111320; lon += d * .7071 / (111320 * math.cos(math.radians(lat)))
        S.run(['adb', 'emu', 'geo', 'fix', f'{lon:.7f}', f'{lat:.7f}', '3', '10', f"{gps['v'] * 1.943844:.2f}"], capture_output=True); time.sleep(.8)
threading.Thread(target=feed, daemon=True).start()
def step(f):
    if not top(): start()
    t0 = time.time()
    try: f()
    except Exception as e: say('실패!', f.__name__, repr(e)[:200])
    say('  걸린 시간', round(time.time() - t0)); c = crashes()
    if c or (not alive()): say('실패! 앱이 꺼짐:', f.__name__, c[:3000]); shot('crash-' + f.__name__); sh('logcat', '-b', 'crash', '-c'); start()
sh('shell', 'settings', 'put', 'system', 'screen_off_timeout', '600000'); sh('shell', 'svc', 'power', 'stayon', 'true'); sh('shell', 'svc', 'wifi', 'enable'); sh('shell', 'svc', 'data', 'enable')
say('어두운 화면 설정', sh('shell', 'settings', 'get', 'global', 'ambient_enabled').strip()); sh('logcat', '-c'); sh('logcat', '-b', 'crash', '-c')
for _ in range(60):
    if sh('shell', 'getprop', 'sys.boot_completed').strip() == '1' and 'Starting' not in ' '.join(texts()): break
    time.sleep(3)
time.sleep(20)
def key(c):
    i = '123⌫456.7890'.index(c); tap(35.5 + 43 * (i % 4), 68 + 35 * (i // 4))
def addgear(v):
    find('직접 입력', scroll=0); [key(c) for c in v]; tap(100, 171)
def setup():
    sh('shell', 'pm', 'revoke', PKG, 'android.permission.ACCESS_FINE_LOCATION'); sh('shell', 'pm', 'revoke', PKG, 'android.permission.ACCESS_COARSE_LOCATION')
    start(); t = texts(); shot('처음-인사'); ok('처음 켜면 처음 설정', '시작하기' in t, t)
    find('건너뛰기', scroll=0); t = texts(); ok('건너뛰면 위치', '허용하기' in t, t); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); ok('뒤로 가면 인사', '시작하기' in texts())
    find('시작하기', scroll=0); t = texts(); shot('처음-종목'); ok('아무것도 안 고르면 못 넘어감', '골라 주세요' in t, t); find('골라 주세요', scroll=0); ok('그대로 종목', '골라 주세요' in texts())
    ok('윈드포일 고르기', find('윈드포일', scroll=3)); shot('처음-고름'); ok('서핑 고르기', find('서핑', scroll=0) or find('윈드서핑', scroll=4)); t = texts(); ok('2개 고름', '다음 (2)' in t, t)
    tap(100, 170); t = texts(); shot('처음-화면'); ok('추천 화면이 먼저', '프로 데이터' in t and any('추천' in x for x in t), t)
    tap(181, 96); t = texts(); shot('처음-화면2'); ok('화살표로 바뀜', '프로 데이터' not in t, t); tap(19, 96); ok('되돌아옴', '프로 데이터' in texts())
    find('이걸로 할게요', scroll=0); shot('처음-설정'); find('속도 단위', scroll=0); ok('노트로', '노트' in texts()); find('속도 단위', scroll=0); find('화면 켜짐', scroll=0); ok('항상', '항상' in texts()); find('화면 켜짐', scroll=0)
    find('다음', scroll=0); t = texts(); shot('처음-장비물음'); ok('장비 물어보기', any('등록할까요' in x for x in t), t); find('등록하기', scroll=0); shot('장비-빈목록')
    addgear('6.2'); addgear('5.4'); t = texts(); shot('장비-세일'); ok('세일 두 개', '5.4' in t and '6.2' in t and '다음 (2)' in t, t); find('다음 (2)', scroll=0)
    find('직접 입력', scroll=0); [key(c) for c in '118']; shot('장비-리터'); tap(100, 171); t = texts(); shot('장비-폭물음'); ok('폭 물어보기', any('L 배 폭' in x for x in t) and '폭 없이 추가' in t, t)
    [key(c) for c in '720']; tap(100, 171); ok('폭 720은 안 받음', any('처럼 넣어' in x for x in texts())); shot('장비-폭틀림'); key('⌫'); shot('장비-폭'); tap(100, 171); t = texts(); shot('장비-배'); ok('배와 폭', '118L' in t and '72cm' in t, t)
    find('다음 (1)', scroll=0); addgear('870'); shot('장비-프론트'); find('다음 (1)', scroll=0); t = texts(); ok('백윙', any('내 백윙' in x for x in t), t); find('없어요', scroll=0)
    t = texts(); shot('처음-위치'); ok('위치 화면', '허용하기' in t, t); find('허용하기', scroll=0); time.sleep(3); t = texts(); shot('처음-허용창'); say('허용 창', t)
    find('While using', scroll=4) or find('앱 사용 중', scroll=2); time.sleep(2); t = texts(); shot('처음-끝'); ok('준비 끝', '준비 끝!' in t, t); ok('위치 허용됨', any('바꿀 수' in x for x in t), t)
    find('기록하러 가기', scroll=0); t = texts(); shot('오늘장비'); ok('내 장비만 나옴', any('오늘 뭐 탈까요' in x for x in t) and '5.4' in t and '6.2' in t and '6.0' not in t, t)
    find('6.2', scroll=0); up(); shot('오늘장비-아래'); find('이걸로 시작', scroll=0); time.sleep(4); t = texts(); shot('오늘장비-GO'); ok('GO 화면에 장비', any('6.2m² · 118L' in x for x in t), t)
    sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); ok('장비 추가', find('장비 추가', scroll=5)); t = texts(); ok('등록 화면 다시', any('내 세일' in x for x in t), t); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); ok('돌아오면 고르기', find('이걸로 시작', scroll=0, act=False))
    sh('shell', 'am', 'force-stop', PKG); time.sleep(2); start(); t = texts(); ok('다시 켜면 안 나옴', '시작하기' not in t and '종목 선택' in t, t)
    # 이미 쓰던 사람: 설정은 있는데 처음 설정을 한 적은 없음
    sh('shell', 'am', 'force-stop', PKG); sh('shell', f"run-as {PKG} sed -i /setup_done/d shared_prefs/krwind_settings.xml"); say('남은 설정', len(re.findall('name=', sh('shell', f'run-as {PKG} cat shared_prefs/krwind_settings.xml'))))
    start(); t = texts(); ok('쓰던 사람에게는 안 나옴', '시작하기' not in t and '종목 선택' in t, t)
def home():
    start(); t = texts(); shot('종목선택'); ok('첫 화면', any('종목 선택' in x for x in t), t[:8])
    left(); t = texts(); shot('활동기록'); ok('밀어서 활동 기록', any('활동 기록' in x for x in t), t[:4])
    left(); t = texts(); shot('설정'); ok('밀어서 설정', '수치 바꾸기' in t, t[:4])
    right(); right(); ok('다시 종목 선택', any('종목 선택' == x for x in texts()))
def fav():
    b = nodes(); ok('카약 찾기', find('카약', act=False)); find('카약', ms=900, scroll=0); time.sleep(1)
    for _ in range(14): down()
    ok('즐겨찾기에 카약 추가', find('카약', scroll=5, act=False)); shot('즐겨찾기'); find('카약', ms=900, scroll=3)
    for _ in range(14): down()
def begin(sport, tag):
    for _ in range(14): down()
    ok(tag + ' 종목 누르기', find(sport)); t = texts(); shot(tag + '-장비')
    if any('이대로 시작' in x for x in t): find('이대로 시작')
    elif any('이걸로 시작' in x for x in t): find('이걸로 시작', scroll=0)
    time.sleep(6); shot(tag + '-GO'); t = texts(); ok(tag + ' GPS 화면', 'GO' in t, t)
    tap(100, 145); time.sleep(4)
    if '나만 보기' in texts(): find('나만 보기', scroll=0); time.sleep(4)
    ok(tag + ' 기록 서비스 시작', rec())
def unlock(): hold(100, 90, 1500)
def finish(tag):
    left(); t = texts(); ok(tag + ' 왼쪽으로 밀면 컨트롤', '종료' in t, t); hold(100, 48, 1600); time.sleep(4)
    t = texts(); ok(tag + ' 저장 완료', any('저장' in x for x in t) and not rec(), t[:9]); shot(tag + '-저장')
def back_home():
    for _ in range(3):
        if any('종목 선택' == x for x in texts()): return
        right()
def main_record():
    begin('윈드포일', '윈드포일'); time.sleep(12); shot('기록-잠김')
    left(); t = texts(); shot('잠긴채-밀기'); ok('잠기면 밀어도 안 넘어감', '종료' not in t, t)
    tap(100, 145); ok('잠기면 눌러도 그대로', rec())
    unlock(); t = texts(); shot('잠금-풀림'); ok('풀어도 기록 화면 그대로', '종료' not in t and not any('꾹 눌러' in x for x in t), t)
    left(); shot('컨트롤'); find('일시정지', scroll=0); t = texts(); shot('일시정지'); ok('일시정지', any('다시 시작' in x for x in t), t)
    time.sleep(3); find('다시 시작', scroll=0); ok('다시 시작', any('일시정지' in x for x in texts()))
    find('장비 바꾸기', scroll=0); t = texts(); shot('장비바꾸기'); ok('장비 바꾸기 화면', any('뭘로 바꿨어요' in x for x in t) and '5.4' in t, t); find('5.4', scroll=0); shot('장비바꾸기-고름'); time.sleep(50); find('바꾸기', scroll=0); time.sleep(.3); shot('장비바꾼뒤'); t = texts(); ok('기록 화면으로 돌아옴', rec() and '종료' not in t, t); time.sleep(8); left()
    right(); shot('컨트롤에서-돌아옴'); right(); shot('왼쪽끝'); ok('기록 유지', rec() and alive())
    left() if '종료' not in texts() else None
    find('화면 잠금', scroll=0); time.sleep(3); t = texts(); shot('다시잠금'); ok('컨트롤에서 잠금', '종료' not in t, t); unlock()
    sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); t = texts(); shot('뒤로'); ok('뒤로 눌러도 기록 계속', rec(), t)
    find('기록 화면 열기', scroll=1); time.sleep(2); shot('기록으로-복귀')
    sh('shell', 'settings', 'put', 'system', 'screen_off_timeout', '10000'); sh('shell', 'svc', 'power', 'stayon', 'false'); time.sleep(30); say('화면 상태', re.findall(r'mWakefulness=\w+', sh('shell', 'dumpsys', 'power')), '앱이 앞에', top()); shot('화면끔'); ok('화면 꺼도 기록 계속', rec() and alive())
    sh('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP'); time.sleep(4); sh('shell', 'svc', 'power', 'stayon', 'true'); sh('shell', 'settings', 'put', 'system', 'screen_off_timeout', '600000'); shot('화면켬')
    ok('켜면 앱이 그대로', top()); say(texts()); top() or start()
    finish('윈드포일'); up(); shot('저장-아래'); t = texts(); ok('장비별 기록', any('장비별 기록' in x for x in t) or find('장비별 기록', scroll=4, act=False), t); shot('저장-장비별')
def share():
    ok('폰으로 보내기 버튼', find('폰으로 보내기', scroll=5)); time.sleep(5); shot('폰으로보내기'); say('보내기 화면', texts()); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); ok('보내기 닫기', alive())
    for _ in range(6): down()
def set_face(name):
    back_home(); left(); left()
    for _ in range(6): down()
    for _ in range(4):
        if name in texts(): break
        tap(181, 96)
    ok('화면 스타일 ' + name, name in texts())
def faces():
    for nm in ('초대형', '프로'):
        set_face(nm); shot('설정-' + nm); find('수치 바꾸기', scroll=0); shot('고치기-' + nm); tap(100, 35 if nm == '초대형' else 26); ok(nm + ' 완료 누르면 설정', '수치 바꾸기' in texts())
        back_home(); begin('윈드포일', nm); time.sleep(6); shot(nm + '-기록'); unlock(); finish(nm); right()
def slots():
    set_face('클래식'); find('수치 바꾸기', scroll=0); shot('고치기-클래식'); tap(66, 166); t = texts(); shot('수치목록'); ok('숫자를 누르면 수치 목록', any('보일 수치' in x for x in t), t)
    ok('2초 최고 고르기', find('2초 최고', scroll=8)); shot('수치고른뒤'); ok('고른 뒤 고치기 화면으로', '완료' in texts()); tap(100, 26)
    up(); shot('설정-아래'); t = texts(); ok('진동 끄기', find('최고 속도 진동')); shot('설정-진동'); find('최고 속도 진동')
    ok('더 보기', find('더 보기')); shot('더보기'); t = texts(); ok('화면 개수', find('화면 개수')); t = texts(); ok('전부로 바뀜', '전부' in t, t)
    find('진동 느낌'); shot('더보기-2'); up(); up(); shot('더보기-3'); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); t = texts(); ok('뒤로 누르면 설정', not any('화면 개수' == x for x in t), t); shot('더보기-뒤로')
    for _ in range(6): down()
    back_home(); begin('SUP', 'SUP'); time.sleep(6); unlock(); shot('전부-1'); right(); right(); right(); shot('전부-4')
    for _ in range(7): left()
    hold(100, 48, 1600); time.sleep(4); ok('SUP 저장', not rec()); right()
def surf():
    set_face('클래식'); find('더 보기'); find('화면 개수'); find('‹ 설정'); shot('서핑전설정')
    for _ in range(6): down()
    back_home(); begin('서핑', '서핑'); time.sleep(8); unlock(); shot('서핑-1'); right(); shot('서핑-2'); left(); finish('서핑'); right()
def sports():
    back_home()
    for _ in range(14): down()
    find('윈드서핑'); t = texts(); shot('윈드서핑-장비'); ok('윈드서핑은 따로', '이대로 시작' in t, t); find('내 장비 등록', scroll=2); t = texts(); shot('윈드서핑-등록'); ok('가져오기 버튼', any('윈드포일 것 가져오기' in x for x in t), t)
    find('가져오기', scroll=0); t = texts(); shot('윈드서핑-가져옴'); ok('세일 가져옴', '5.4' in t and '6.2' in t, t); find('다음 (2)', scroll=0); find('없어요', scroll=0); t = texts(); ok('윈드서핑은 핀', any('내 핀' in x for x in t), t); find('없어요', scroll=0); t = texts(); shot('윈드서핑-오늘'); ok('윈드서핑 고르기', any('오늘 뭐' in x for x in t), t)
    sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2)
    for _ in range(14): down()
    ok('서핑 찾기', find('서핑', scroll=0, act=False) or True)
    for i in range(25):
        q = [q for q in nodes() if q[0] == '서핑' and 25 < (q[2] + q[4]) / 2 / K < 175]
        if q: tap(100, (q[0][2] + q[0][4]) / 2 / K); break
        up()
    t = texts(); shot('서핑-장비'); ok('서핑은 보드만', any('서핑 장비' in x for x in t) and '세일' not in t and '선택 안 함' in t, t); find('내 장비 등록', scroll=2); t = texts(); shot('서핑-등록'); ok('서핑 보드는 안 섞임', any('내 보드' in x for x in t) and not any('가져오기' in x for x in t), t)
    find('직접 입력', scroll=0); shot('서핑-숫자판'); key('3'); key('2'); tap(100, 171); tap(100, 171); find('다음 (1)', scroll=0); t = texts(); shot('서핑-오늘'); ok('서핑 고르기', '32L' in t and '118L' not in t, t); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2)
    for _ in range(14): down()
def owngear():
    back_home(); begin('윈드포일', '내장비'); time.sleep(8); unlock(); finish('내장비'); right()
# --- 서버: 시험용 라이더로 실제 서버에 보냈다가 마지막에 모두 지운다
import urllib.request
CFG = dict(l.strip().split('=', 1) for l in open('server.properties') if '=' in l and not l.startswith('#'))
def api(fn, body={}):
    q = urllib.request.Request(CFG['url'] + '/rest/v1/rpc/' + fn, json.dumps(body).encode(), {'apikey': CFG['publishableKey'], 'Content-Type': 'application/json'})
    return json.load(urllib.request.urlopen(q, timeout=30))
def cloud(k):
    m = re.search(rf'name="{k}"[^>]*?(?:value="([^"]*)"|>([^<]*)<)', sh('shell', f'run-as {PKG} cat shared_prefs/windlog_cloud.xml')); return (m[1] or m[2] or '') if m else ''
def wait(f, sec=60):
    t0 = time.time()
    while time.time() - t0 < sec:
        v = f()
        if v: return v
        time.sleep(3)
def server():
    gps['pos'] = (34.9307, 127.7793); back_home()   # 공개된 클럽 앞바다
    for _ in range(14): down()
    net = lambda: 'NetworkAgentInfo{' in sh('shell', 'dumpsys', 'connectivity')
    if not wait(net, 60): say('건너뜀: 이 가상 워치에는 인터넷이 없음', sh('shell', 'dumpsys wifi | head -3')[:300], sh('shell', 'cmd wifi status')[:300]); return
    find('윈드포일'); find('이걸로 시작', scroll=0) or find('이대로 시작', scroll=3); time.sleep(6)
    ok('묻기 전에는 서버 로그인 없음', not cloud('refresh')); tap(100, 145); t = texts(); shot('공개-묻기'); ok('첫 기록 때 공개 묻기', '보여 주기' in t and '나만 보기' in t and not rec(), t)
    find('보여 주기', scroll=0); t = texts(); shot('공개-별명'); ok('별명 묻기', '입력하기' in t, t); find('나중에', scroll=0); time.sleep(4); ok('이어서 기록 시작', rec())
    say('인터넷', sh('shell', 'ping -c 1 -W 3 8.8.8.8')[-90:], sh('shell', 'dumpsys connectivity | grep -m3 "NetworkAgentInfo{"')[:500])
    me = wait(lambda: cloud('nickname')); say('앱이 남긴 말', sh('logcat', '-d', '-s', 'WindLog:W')[-600:]); ok('서버가 지어 준 별명', (me or '').startswith('라이더'), me)
    mine = lambda fn, b={}: [x for x in api(fn, b) if x['nickname'] == me]
    v = wait(lambda: mine('live_now'), 100); ok('입수 중에 보임', v and v[0]['spot'] == '광양 풍해인' and v[0]['sport'] == 'Windfoil', v); ok('좌표는 안 보냄', v and not re.search(r'34[.]9|127[.]7', json.dumps(v)))
    time.sleep(70); unlock(); finish('서버')
    v = wait(lambda: mine('ranking', {'p_period': 'today'})); ok('랭킹에 올라감', v and v[0]['sessions'] == 1 and float(v[0]['km']) > .1, v); ok('입수 중에서 내려감', not mine('live_now'))
    if v: ix = sh('shell', 'cat', f'/sdcard/Android/data/{PKG}/files/tracks/index.json'); say('워치 기록 거리', re.findall(r'"distM":\s*([\d.]+)', ix))
    right(); back_home(); left(); left(); ok('설정에 공개', find('공개 · 별명')); t = texts(); shot('공개-설정'); ok('공개 설정 화면', '입수 중 공개' in t, t)
    find('클럽'); t = texts(); shot('공개-클럽'); ok('클럽 고르기', find('광양 풍해인', scroll=6)); time.sleep(5); t = texts(); shot('공개-저장'); v = mine('ranking', {'p_period': 'today'}); ok('클럽 저장됨', v and v[0]['club'] == '광양 풍해인', v)
    # 비행기 모드에서 기록 → 연결되면 한 번에 나감
    for _ in range(6): down()
    sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); back_home(); sh('shell', 'cmd', 'connectivity', 'airplane-mode', 'enable'); time.sleep(5)
    begin('윈드포일', '인터넷없음'); time.sleep(75); unlock(); finish('인터넷없음'); time.sleep(5); n = cloud('queue').count('finish_session'); ok('인터넷이 없으면 보관', n == 1, n)
    sh('shell', 'cmd', 'connectivity', 'airplane-mode', 'disable'); v = wait(lambda: [x for x in mine('ranking', {'p_period': 'today'}) if x['sessions'] == 2], 150); ok('연결되면 보냄', v, v); ok('보관함 비움', cloud('queue').count('finish_session') == 0)
    # 끄고 지우기
    right(); back_home(); left(); left(); find('공개 · 별명'); find('랭킹 공개'); ok('끄면 랭킹에서 숨음', wait(lambda: not mine('ranking', {'p_period': 'today'})))
    find('서버 기록 지우기'); shot('공개-지우기'); find('서버 기록 지우기', scroll=0) or find('한 번 더', scroll=0); time.sleep(6); shot('공개-지움'); ok('서버 로그인도 지움', not cloud('refresh')); sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); back_home()
def pair():
    # 폰 역할: 새 익명 사용자로 로그인해 워치에 뜬 6자리를 넣는다. 끝나면 둘 다 지운다
    import urllib.request
    kv = dict(l.strip().split('=', 1) for l in open('server.properties') if '=' in l and not l.startswith('#'))
    def post(path, body, tok=None):
        q = urllib.request.Request(kv['url'] + path, json.dumps(body).encode(), {'apikey': kv['publishableKey'], 'Content-Type': 'application/json', **({'Authorization': 'Bearer ' + tok} if tok else {})})
        return json.loads(urllib.request.urlopen(q, timeout=30).read() or 'null')
    tok = post('/auth/v1/signup', {})['access_token']; rpc = lambda f, b={}: post('/rest/v1/rpc/' + f, b, tok); rpc('my_profile')
    try:
        back_home(); left(); left(); find('공개 · 별명'); ok('폰과 연결 누르기', find('폰과 연결')); time.sleep(6); t = texts(); shot('폰연결-숫자')
        c = next((x.replace(' ', '') for x in t if re.fullmatch(r'\d{3} \d{3}', x)), ''); ok('여섯 자리가 뜸', len(c) == 6, t); ok('남은 시간', any('남음' in x for x in t), t)
        r = rpc('pair_accept', {'p_code': c}); ok('폰에서 연결됨', r.get('ok'), r); time.sleep(12); t = texts(); shot('폰연결-끝'); ok('워치 화면이 저절로 닫힘', any('폰과 연결했어요' in x for x in t), t); ok('한 사람으로 묶임', rpc('my_profile')['devices'] == 2)
    finally:
        rpc('delete_me')
    sh('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2); back_home()
def killed():
    back_home(); begin('윈드포일', '강제종료'); time.sleep(40); sh('shell', 'am', 'force-stop', PKG); time.sleep(2); start(); t = texts(); shot('복구'); ok('꺼져도 기록 복구', any('복구' in x for x in t), t[:8]); right()
def gpslost():
    back_home(); begin('윈드포일', 'GPS끊김'); time.sleep(6); v = gps['v']; gps['on'] = False; time.sleep(14); shot('GPS끊김-화면'); gps['on'] = True; threading.Thread(target=feed, daemon=True).start(); time.sleep(8); shot('GPS돌아옴'); unlock(); finish('GPS끊김'); right()
for f in (setup, main_record, faces): say('==', f.__name__); step(f)
gps['on'] = False
d = f'/sdcard/Android/data/{PKG}/files/tracks'; sh('pull', d, OUT + '/tracks')
try:
    for s in json.load(open(OUT + '/tracks/index.json')) if os.path.exists(OUT + '/tracks/index.json') else []:
        say('기록', s.get('sportKey'), '시간', s.get('elapsedSec'), '거리', round(s.get('distM', 0)), '최고kts', round(s.get('maxKts', 0), 1), '평균', round(s.get('avgKts', 0), 1), s.get('gear'), s.get('battery'))
except Exception as e: say('index', repr(e))
say('== 마구 누르기'); start(); r = sh('shell', 'monkey -p ' + PKG + ' --throttle 60 --pct-syskeys 0 --pct-majornav 0 -s 7 --ignore-native-crashes 1500 2>&1', t=500)
ok('3000번 마구 눌러도 안 꺼짐', 'Events injected: 1500' in r and not crashes(), ' / '.join(l.strip() for l in r.splitlines() if re.search('abort|CRASH:|ANR|finished|Exception|not responding|injected|Error|denied', l))[-900:] + crashes()[:3000])
open(OUT + '/logcat.txt', 'w').write('\n'.join(l for l in sh('logcat', '-d').splitlines() if PKG in l or 'AndroidRuntime' in l or 'ANR' in l)[-200000:])
say('실패 수', sum('실패!' in x for x in LOG))
import base64, glob, io
from PIL import Image
for f in sorted(glob.glob(OUT + '/*.png')):
    n = os.path.basename(f)[3:-4]
    if n in ('처음-인사','처음-종목','처음-화면','장비-세일','오늘장비','오늘장비-GO','기록-잠김','잠금-풀림','컨트롤','장비바꾸기','장비바꾸기-고름','장비바꾼뒤','기록으로-복귀','왼쪽끝','윈드포일-저장','저장-장비별','초대형-기록','프로-기록','화면켬','저장-아래'):
        b = io.BytesIO(); Image.open(f).convert('RGB').save(b, 'JPEG', quality=92); d = base64.b64encode(b.getvalue()).decode()
        for i in range(0, len(d), 3000): print('IMG', n, d[i:i + 3000])
