#!/usr/bin/env python3
"""本机联调用：api.py METHOD PATH [json] [--as owner|mgr|waiter] [--store ST] ；登录后令牌缓存在 run/tok-*"""
import sys, json, urllib.request, urllib.error, uuid, os
S='__JOINT_DIR__/run'; B='http://127.0.0.1:8095'
K=dict(l.strip().split('=',1) for l in open(S+'/keys') if '=' in l)
def call(m,p,body=None,token=None,store=None,idem=None):
    h={'Content-Type':'application/json','Accept-Language':'zh-TW'}
    if token: h['Authorization']='Bearer '+token
    if store: h['X-Store-No']=store
    if m!='GET': h['Idempotency-Key']=idem or str(uuid.uuid4())
    r=urllib.request.Request(B+p,data=None if body is None else json.dumps(body).encode(),headers=h,method=m)
    try:
        with urllib.request.urlopen(r,timeout=60) as x: return json.loads(x.read() or b'null')
    except urllib.error.HTTPError as e: return {'http':e.code,'body':e.read().decode()[:600]}
if __name__=='__main__':
    a=sys.argv[1:]; who=store=None
    while '--as' in a: i=a.index('--as'); who=a[i+1]; del a[i:i+2]
    while '--store' in a: i=a.index('--store'); store=a[i+1]; del a[i:i+2]
    tok=open(f'{S}/tok-{who}').read().strip() if who else None
    print(json.dumps(call(a[0],a[1],json.loads(a[2]) if len(a)>2 else None,tok,store),ensure_ascii=False))
