#!/usr/bin/env python3
"""模拟器小工具：ui.py texts | tap 文字[#n] | xy X Y | type 文本 | key CODE | back | shot 名字 | wait 秒 | swipe x1 y1 x2 y2；可用 ; 串多步。坐标是 2560x1600"""
import subprocess, sys, time, re, html, os
A=[os.path.expanduser('~/.local/opt/android-sdk/platform-tools/adb'),'-s','emulator-5584']
S='__JOINT_DIR__'
def sh(*a): return subprocess.run(A+list(a),capture_output=True)
def nodes():
    for _ in range(3):
        sh('shell','uiautomator','dump','/sdcard/u.xml')
        x=sh('shell','cat','/sdcard/u.xml').stdout.decode('utf-8','replace')
        if '<hierarchy' in x: break
        time.sleep(1)
    out=[]
    for m in re.finditer(r'<node [^>]*>',x):
        g=lambda k:(re.search(k+'="([^"]*)"',m.group(0)) or [None,''])[1]
        t=html.unescape(g('text') or g('content-desc'))
        b=list(map(int,re.findall(r'\d+',g('bounds'))))
        if t and len(b)==4: out.append((t,(b[0]+b[2])//2,(b[1]+b[3])//2,g('enabled')))
    return out
def step(a):
    c=a[0]
    if c=='texts': print(' | '.join(f'{t}@{x},{y}'+('' if e=='true' else '(off)') for t,x,y,e in nodes()))
    elif c=='tap':
        q=' '.join(a[1:]); n=0
        if '#' in q and q.rsplit('#',1)[1].isdigit(): q,n=q.rsplit('#',1); n=int(n)
        ns=nodes(); hit=[v for v in ns if v[0]==q] or [v for v in ns if q in v[0]]
        if len(hit)<=n: print('NOT FOUND',q,'::',' | '.join(v[0] for v in ns)[:900]); sys.exit(1)
        sh('shell','input','tap',str(hit[n][1]),str(hit[n][2])); time.sleep(1.2)
    elif c=='xy': sh('shell','input','tap',a[1],a[2]); time.sleep(1.2)
    elif c=='type': sh('shell','input','text',"'"+a[1].replace(' ','%s')+"'"); time.sleep(0.6)
    elif c=='key': sh('shell','input','keyevent',a[1]); time.sleep(0.6)
    elif c=='back': sh('shell','input','keyevent','4'); time.sleep(1)
    elif c=='swipe': sh('shell','input','swipe',*a[1:5],'400'); time.sleep(1)
    elif c=='wait': time.sleep(float(a[1]))
    elif c=='shot':
        p=f'{S}/shots/{a[1]}.png'; open(p,'wb').write(sh('exec-out','screencap','-p').stdout)
        subprocess.run(['sips','-Z','1280',p,'--out',p],capture_output=True); print(p)
args=sys.argv[1:]; cur=[]
for w in args+[';']:
    if w==';':
        if cur: step(cur)
        cur=[]
    else: cur.append(w)
