import base64, json, pathlib, math
src = open('tools/phonetest/run.py').read().replace('pathlib.Path(__file__).parents[2]', "pathlib.Path('.')").split("    for w, h in ((390, 844)")[0]
src = src.replace("Image.new('RGB', (256, 256), (150, 185, 205))", "Image.new('RGB', (8, 8))").replace("if 'openstreetmap' in u or 'arcgis' in u: return r.fulfill(body=TILE, content_type='image/png')", "if 'openstreetmap' in u or 'arcgis' in u: return r.continue_()").replace("p.goto(", "p.clock.set_fixed_time('2026-12-29T11:20:00+09:00'); p.goto(").replace("sys.argv[1] if len(sys.argv) > 1 else '/tmp/phone'", "'out'")
src = src.replace("EVIL = '<img src=x onerror=window.HACK=1>'", """EVIL = '호수돌이'
q = json.load(open('tools/phonetest/demo.json')); dist = sum(math.hypot((b[1] - a[1]) * 111320, (b[2] - a[2]) * 91300) for a, b in zip(q, q[1:]))
recs[0].update(p=q, distM=dist, elapsedSec=int(q[-1][0]), maxKts=max(x[3] for x in q), days=2)
recs = recs[:4]; recs[1].update(distM=18700, elapsedSec=5400); recs[2].update(distM=6200, elapsedSec=4300); recs[3].update(distM=4100, elapsedSec=5000)""").replace("'이름이열두글자나되는사람'", "'파도소리'").replace("f(2.5, 5)", "f(3, 5.2)")
src = src.replace('now=Date.now();', "now=Date.parse('2026-12-29T11:20:00+09:00');").replace(', 110 + i]', ']')
exec(src + r'''
    def s(n): p.wait_for_timeout(2600); p.screenshot(path=f'out/{n}.jpg', type='jpeg', quality=84); d = base64.b64encode(open(f'out/{n}.jpg', 'rb').read()).decode(); [print('IMG', n, d[i:i + 3000]) for i in range(0, len(d), 3000)]
    p = page(fresh=True); p.click('#sheet [data-s=Windfoil]'); p.click('#sheet [data-s=Wingfoil]'); s('sports'); p.click('#sheet [data-ok]'); p.click('#sheet [data-co="베트남"]'); s('place'); p.click('#sheet [data-b="무이네 (Mui Ne)"]'); p.click('nav [data-tab=wind]'); p.wait_for_selector('#wg'); s('muine'); p.context.close()
    p = page(); s('home'); p.click('[data-tab=wind]'); s('wind'); p.click('[data-tab=live]'); s('live'); p.click('[data-tab=rank]'); s('rank'); p.click('[data-tab=me]'); s('me')
    p.click('[data-tab=home]'); p.click('[data-rec=a]'); p.wait_for_selector('[data-del]'); s('detail'); p.evaluate("document.querySelector('#over').scrollTop=document.querySelector('#fc').offsetTop+300-20"); s('forecast'); p.evaluate("document.querySelector('#over').scrollTop=99999"); s('more'); p.click('[data-card2]'); s('card'); p.evaluate('WL.back()'); p.evaluate('WL.back()'); p.click('#wt'); s('pair'); p.evaluate('WL.back()'); p.click('[data-start]'); p.wait_for_selector('[data-go]'); s('start'); p.click('[data-go]'); p.wait_for_timeout(6000); s('rec')
    p.context.close(); p = page(asked=False); p.click('[data-start]'); p.click('[data-go]'); p.wait_for_selector('#sheet [data-y]'); s('ask'); print('오류', p.errs)
''')
