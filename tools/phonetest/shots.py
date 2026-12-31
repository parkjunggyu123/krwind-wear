import base64, json, pathlib, math, os
src = open('tools/phonetest/run.py').read().replace('pathlib.Path(__file__).parents[2]', "pathlib.Path('.')").split("    for w, h in ((390, 844)")[0]
def rp(a, b):
    global src
    assert a in src, a; src = src.replace(a, b)
if not os.environ.get('DRY'): rp("return r.fulfill(body=TILE, content_type='image/png')", "return r.continue_()")
rp("p.goto(", "p.clock.set_fixed_time('2026-12-31T11:20:00+09:00'); p.goto("); rp("sys.argv[1] if len(sys.argv) > 1 else '/tmp/phone'", "'out'"); rp('device_scale_factor=2 if w < 900 else 1', 'device_scale_factor=3')
rp("EVIL = '<img src=x onerror=window.HACK=1>'", """EVIL = '파랑새'
q = json.load(open('tools/phonetest/demo.json')); dist = sum(math.hypot((b[1] - a[1]) * 111320, (b[2] - a[2]) * 91300) for a, b in zip(q, q[1:]))
recs[0].update(p=q, distM=dist, elapsedSec=int(q[-1][0]), maxKts=max(x[3] for x in q), days=1); recs[0].pop('best2sKts'); recs[0].pop('best100mKts'); recs[0]['meta']['watch'] = True
recs = recs[:4]; recs[1].update(distM=18700, elapsedSec=5400); recs[2].update(distM=6200, elapsedSec=4300); recs[3].update(distM=4100, elapsedSec=5000)""")
rp("g('파랑새',", "g('갈매기',"); rp("'이름이열두글자나되는사람'", "'파도소리'"); rp("f(2.5, 5, k)", "f(3, 5.2, k)"); rp('now=Date.now();', "now=Date.parse('2026-12-31T11:20:00+09:00');"); rp(', 110 + i]', ']'); rp("places_extra=[dict(name='시험 새 클럽', is_club=True, lat=34.86, lon=127.62, sports=['windsurf'])]", 'places_extra=[]')
exec(src + r'''
    def s(n):
        p.wait_for_timeout(2600); p.screenshot(path=f'out/{n}.jpg', type='jpeg', quality=86); d = base64.b64encode(open(f'out/{n}.jpg', 'rb').read()).decode()
        if not os.environ.get('DRY'): [print('IMG', n, d[i:i + 3000]) for i in range(0, len(d), 3000)]
    top = lambda q, o=70: p.evaluate("([q,o])=>{const b=document.querySelector('#over'),e=[...b.querySelectorAll('section')].find(e=>e.textContent.includes(q));b.scrollTop+=e.getBoundingClientRect().top-o}", [q, o])
    p = page(fresh=True); p.click('#sheet [data-s=Windfoil]'); p.click('#sheet [data-s=Wingfoil]'); s('sports'); p.click('#sheet [data-ok]'); s('place'); p.context.close()
    p = page(); s('home'); p.click('[data-tab=wind]'); s('wind'); p.click('[data-tab=live]'); s('live'); p.click('[data-tab=rank]'); s('rank'); p.click('[data-by=speed]'); s('speed'); p.click('[data-rk="4"]'); s('speed2'); p.click('#sheet [data-n]'); p.click('[data-by=club]'); s('club'); p.click('[data-tab=me]'); s('me')
    p.click('[data-tab=home]'); p.click('[data-rec=a]'); p.wait_for_selector('[data-del]'); s('detail'); p.evaluate("(async()=>{const r=R.find(x=>x.id==='a');await call('gearLog',{id:'a',log:[{t:r.startTs,gear:r.gear},{t:r.startTs+r.sec*560,gear:{...r.gear,sail:'5.4'}}]});await reload();WL.back();detail('a')})()"); p.wait_for_selector('.gp'); s('detailgear'); p.evaluate("document.querySelector('#over').scrollTop+=document.querySelector('.gp').getBoundingClientRect().top-70"); s('gearlog')
    p.click('[data-gx]'); p.wait_for_selector('#sheet #pt'); s('gearlater'); p.evaluate('WL.back()')
    top('그날 예보'); s('forecast'); top('구간 최고 속도'); s('best'); p.evaluate("document.querySelector('#over').scrollTop=99999"); s('more'); p.click('[data-card2]'); s('card'); p.evaluate('WL.back()'); p.evaluate('WL.back()')
    p.click('#wt'); s('pair'); p.evaluate('WL.back()'); p.click('[data-start]'); p.wait_for_selector('[data-go]'); s('start'); p.click('[data-go]'); p.wait_for_timeout(6000); s('rec'); p.click('[data-gc]'); p.wait_for_selector('#sheet [data-ok]'); p.click('#sheet [data-v="6.2"]'); s('gearpick'); p.click('#sheet [data-ok]'); p.wait_for_timeout(300); p.screenshot(path='out/gearok.jpg', type='jpeg', quality=86); d = base64.b64encode(open('out/gearok.jpg', 'rb').read()).decode(); [print('IMG gearok', d[i:i + 3000]) for i in range(0, len(d), 3000)] if not os.environ.get('DRY') else 0
    print('오류', p.errs); p.context.close(); p = page(); p.click('[data-tab=wind]'); p.click('[data-find]'); p.wait_for_timeout(2500); s('find'); p.fill('#sheet input', '당항포'); p.click('#sheet [data-n]'); p.wait_for_selector('#wg'); s('wind2'); p.evaluate("document.querySelector('details.info').open=true"); s('guide')
    p.context.close(); p = page(asked=False); p.click('[data-start]'); p.click('[data-go]'); p.wait_for_selector('#sheet [data-y]'); s('ask'); print('오류', p.errs)
''')
