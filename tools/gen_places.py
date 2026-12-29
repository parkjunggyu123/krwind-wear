"""클럽·스팟 이름과 자리를 워치·폰 앱에 넣는다.  python3 tools/gen_places.py <pickle-projects>/kr-wind/beaches.js
스팟 이름은 기기 안에서만 찾고 좌표는 서버로 보내지 않는다. 이름은 서버(windlog.places)와 같아야 한다."""
import re, sys, pathlib
js = pathlib.Path(sys.argv[1]).read_text(encoding='utf-8')
part = js[js.index('KR_WINDSURF_CLUBS'):]; part = part[:part.index('\n];')]
rows = []
for l in part.splitlines():
    m = re.search(r'name:\s*"([^"]+)"', l)
    if not m: continue
    n = lambda k: float(re.search(r'[ {]' + k + r':\s*(-?[\d.]+)', l)[1]) if re.search(r'[ {]' + k + r':\s*(-?[\d.]+)', l) else None
    sp = re.search(r'sports:\s*\[([^\]]*)\]', l); sp = re.findall(r'"(\w+)"', sp[1]) if sp else ['windsurf']
    la, lo = n('lat'), n('lon'); rg = re.search(r'region:\s*"([^"]+)"', l)[1]; rows.append((m[1], 'isSpot: true' not in l, la, lo, n('sea_lat') or la, n('sea_lon') or lo, ' '.join(sp), '한국', rg))
# 해외 스팟 (겨울에 많이 가는 베트남 등). 나라 이름은 region 의 첫 낱말
part = js[js.index('WORLD_WINDSURF_SPOTS = ['):]; part = part[:part.index('\n];')]; same = {'북마리아나': '사이판·괌', '미국령': '사이판·괌'}
for l in part.splitlines():
    m = re.search(r'name:\s*"([^"]+)"', l)
    if not m: continue
    n = lambda k: float(re.search(r'[ {]' + k + r':\s*(-?[\d.]+)', l)[1]) if re.search(r'[ {]' + k + r':\s*(-?[\d.]+)', l) else None
    rg = re.search(r'region:\s*"([^"]+)"', l)[1]; c = rg.split()[0]; la, lo = n('lat'), n('lon'); rows.append((m[1], False, la, lo, n('sea_lat') or la, n('sea_lon') or lo, 'windsurf', same.get(c, c), rg))
assert len(rows) == len({r[0] for r in rows}), '이름이 겹칩니다'
out = 'package com.krwind.wear.data\n\n// tools/gen_places.py 가 만든 파일 — 직접 고치지 않는다\ninternal val PLACE_LIST: List<Place> = listOf(\n'
out += ',\n'.join(f'    Place("{a}", {str(b).lower()}, {c}, {d}, {e}, {f}, "{g}", "{co}", "{rg}")' for a, b, c, d, e, f, g, co, rg in rows) + '\n)\n'
pathlib.Path(__file__).parent.parent.joinpath('shared/java/com/krwind/wear/data/PlaceList.kt').write_text(out, encoding='utf-8')
print(len(rows))
