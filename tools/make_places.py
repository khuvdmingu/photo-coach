# 도시 자리표(assets/coach/places.json)를 만드는 스크립트. 한국과 일본만 담는다.
# 쓰는 법: python -I tools/make_places.py <cities15000.txt> app/src/main/assets/coach/places.json
# 원본: GeoNames cities15000 (https://download.geonames.org/export/dump/, CC BY 4.0). 이름을 한글로 고르고 줄였다.
# 제안 문장과 색감은 여기가 아니라 assets/coach/nudges.json 에서 고친다.
import io, json, re, sys

KO = re.compile('^[가-힣]{2,}( 시)?$')
FIX = {'Seoul': '서울', 'Tokyo': '도쿄', 'Seogwipo': '서귀포'}
BAD = set('경성 한성 한양 동경'.split())

def name(f):
    if f[2] in FIX:
        return FIX[f[2]]
    c = [a for a in f[3].split(',') if KO.match(a) and a not in BAD]
    if not c:
        return ''
    def short(a):
        a = a.replace(' 시', '')
        a = re.sub('(특별자치시|광역시|특별시)$', '', a)
        return a[:-1] if f[8] == 'KR' and len(a) > 2 and a.endswith('시') else a
    return min((short(a) for a in c), key=len)

rows = []
for l in io.open(sys.argv[1], encoding='utf-8'):
    f = l.rstrip('\n').split('\t')
    # PPLX 는 구, 동 같은 도시 안쪽이라 뺀다
    if f[8] in ('KR', 'JP') and f[7] != 'PPLX':
        rows.append([name(f), f[8], round(float(f[4]), 3), round(float(f[5]), 3), int(f[14]) // 1000])
rows.sort(key=lambda r: (r[1], -r[4]))
body = ',\n'.join(json.dumps(r, ensure_ascii=False, separators=(',', ':')) for r in rows)
io.open(sys.argv[2], 'w', encoding='utf-8', newline='\n').write(
    '{"_출처":"GeoNames (geonames.org), CC BY 4.0. 한국과 일본만 골라 줄임. tools/make_places.py",\n'
    '"_뜻":"이름(한글이 없으면 빈칸), 나라, 위도, 경도, 사람 수(천 명)",\n"cities":[\n' + body + '\n]}\n')
print(len(rows), {c: (sum(r[1] == c for r in rows), sum(r[1] == c and not r[0] for r in rows)) for c in ('KR', 'JP')})
