"""Play Console 포그라운드 서비스(FOREGROUND_SERVICE_LOCATION) 선언용 짧은 시연 영상 녹화.
가상 폰에서 앱을 켜고 → 위치 권한(설치 시 부여) → 기록 시작(GO) → 상태 표시줄의 '기록 중' 알림
(포그라운드 서비스) → 기록 화면 계속 → 종료 장면을 화면 녹화해 out/fgs-demo.mp4 로 남긴다."""
import json, os, subprocess as S, threading, time, urllib.request
import websocket
PKG = 'com.krwind.wear'; os.makedirs('out', exist_ok=True); LOG = []
def sh(*a, t=60):
    try: return S.run(['adb', *a], capture_output=True, timeout=t).stdout.decode('utf-8', 'replace')
    except S.TimeoutExpired: return ''
def say(*a):
    m = ' '.join(map(str, a)); print(m, flush=True); LOG.append(m); open('out/report.txt', 'w').write('\n'.join(LOG))
W = [None, 0]
def connect():
    for _ in range(40):
        pid = sh('shell', 'pidof', PKG).strip()
        if pid:
            sh('forward', 'tcp:9333', f'localabstract:webview_devtools_remote_{pid}')
            try:
                u = json.load(urllib.request.urlopen('http://127.0.0.1:9333/json', timeout=5))
                W[0] = websocket.create_connection(u[0]['webSocketDebuggerUrl'], timeout=60, suppress_origin=True)
                if js("!!document.querySelector('nav button')"): return True
            except Exception: pass
        time.sleep(2)
    return False
def js(e):
    W[1] += 1
    W[0].send(json.dumps(dict(id=W[1], method='Runtime.evaluate', params=dict(expression=e, awaitPromise=True, returnByValue=True))))
    while True:
        r = json.loads(W[0].recv())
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
    lat, lon, t0 = 35.172, 129.211, time.time()
    while g['on']:
        t = time.time(); d = g['v'] * (t - t0); t0 = t; lat -= d * .5 / 111320; lon += d * .866 / 91000
        S.run(['adb', 'emu', 'geo', 'fix', f'{lon:.7f}', f'{lat:.7f}', '3', '10', f"{g['v'] * 1.94:.2f}"], capture_output=True); time.sleep(.8)
threading.Thread(target=feed, daemon=True).start()
sh('shell', 'svc', 'wifi', 'enable'); sh('shell', 'svc', 'data', 'enable'); sh('logcat', '-c')
sh('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1'); time.sleep(15)
sh('shell', 'am', 'start', '-n', PKG + '/.MainActivity')
say('앱이 켜짐', connect()); time.sleep(4)
if js("!!document.querySelector('#sheet [data-ok]')"):
    js("document.querySelector('#sheet [data-s=Windfoil]').click();document.querySelector('#sheet [data-ok]').click();document.querySelector('#sheet [data-n]').click()")
    say('첫 화면 종목 고름'); time.sleep(2)
say('위치 권한', 'ACCESS_FINE_LOCATION: granted=true' in sh('shell', 'dumpsys', 'package', PKG))
# 화면 녹화 시작 (기기 안 /sdcard). 기기 screenrecord 가 없으면 에뮬레이터 콘솔 녹화로 대체한다.
DEV = '/sdcard/fgs-demo.mp4'; HOST = '/tmp/fgs-demo.webm'; mode = 'device'
sh('shell', 'rm', '-f', DEV)
rec = S.Popen(['adb', 'shell', 'screenrecord', '--size', '540x1170', '--bit-rate', '2500000', '--time-limit', '80', DEV])
time.sleep(2)
if rec.poll() is not None:   # 바로 끝났으면 기기 screenrecord 실패 → 에뮬레이터 녹화
    mode = 'emulator'; sh('emu', 'screenrecord', 'start', '--time-limit', '80', '--bit-rate', '2500000', HOST)
say('녹화 방식', mode); time.sleep(2)
js("go('home');begin('Windfoil')"); say('기록 시작 누름'); time.sleep(6)
say('포그라운드 서비스', 'PhoneRecordingService' in sh('shell', 'dumpsys', 'activity', 'services', PKG))
say('GPS 잡힘', wait('C.live.fix&&C.live.m>20', 40)); time.sleep(3)
say('기록 중', js('JSON.stringify(C.live)'))
sh('shell', 'cmd', 'statusbar', 'expand-notifications'); time.sleep(7)   # 기록 중 알림이 보이는 장면
sh('shell', 'cmd', 'statusbar', 'collapse'); time.sleep(2)
time.sleep(4)                                                            # 기록 화면 숫자가 올라가는 장면
js("call('pause')"); time.sleep(4); js("call('resume')"); time.sleep(2)  # 일시정지/다시 시작
js("call('stop')"); say('기록 종료'); time.sleep(5)
if mode == 'device':
    sh('shell', 'pkill', '-INT', 'screenrecord'); time.sleep(3)
    sh('pull', DEV, 'out/fgs-demo.mp4')
else:
    sh('emu', 'screenrecord', 'stop'); time.sleep(2)
    if os.path.exists(HOST): S.run(['cp', HOST, 'out/fgs-demo.mp4'])
g['on'] = False
for f in ('out/fgs-demo.mp4', 'out/fgs-demo.webm'):
    if os.path.exists(f): say('영상 파일', f, os.path.getsize(f))
say('끝')
