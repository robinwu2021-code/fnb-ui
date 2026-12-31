"""seg.py mark | seg.py show <mark> [all]  ：两次之间平板发的请求，按先后"""
import json,sys,os
F='__JOINT_DIR__/run/log/tap.jsonl'
if sys.argv[1]=='mark': print(sum(1 for _ in open(F))); sys.exit()
a=int(sys.argv[2]); b=int(sys.argv[3]) if len(sys.argv)>3 and sys.argv[3].isdigit() else None
r=sorted((json.loads(l) for l in open(F).read().splitlines()[a:b]),key=lambda x:x['t'])
from collections import Counter
if 'sum' in sys.argv:
    print('總數',len(r),'同時最多',max([x['live'] for x in r] or [0]),'歷時',round(r[-1]['t']-r[0]['t'],1) if r else 0,'秒')
    for (m,p),n in Counter((x['m'],x['p'].split('?')[0]) for x in r).most_common(): print(f'{n:3} {m} {p}')
else:
    for x in r:
        code=''
        try: code=json.loads(x['resp']).get('code')
        except Exception:
            import re; q=re.match(r'\{"code":(\d+)',x['resp']); code=q and q[1]
        print(f"{x['t']-r[0]['t']:6.2f} {x['m']} {x['p'].split('?')[0]} {x['st']}/{code} {x['tag']}"+(f" {x['req'][:int(os.environ.get('W','0'))]}" if x['m']!='GET' else ''))
