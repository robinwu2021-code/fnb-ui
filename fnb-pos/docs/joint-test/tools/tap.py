#!/usr/bin/env python3
# 本机记录代理 8096 -> 8095：记下每个请求的回应码（不记请求头；登录接口不记内容）
import threading, os, http.server, http.client, json, time, socketserver
S='__JOINT_DIR__/run/log/tap.jsonl'
M='__JOINT_DIR__/run/tapmode'
K=threading.Lock(); LIVE=[0]
FAKE={'/biz/x/commerce/store/orders':[{'channelOrderNo':'CO1','connectionNo':'CN1','externalOrderRef':'EX1','orderedAt':'2026-12-31T10:00:00Z','version':1,'platformStatus':'WAITING_ACCEPTANCE','acceptanceStatus':'UNCONFIRMED','importStatus':'RECEIVED','customerPayableMinor':10000}],
 '/biz/x/commerce/store/connections':[{'connectionNo':'CN1','profileNo':'PF1'}],'/biz/x/commerce/providers':[{'providerNo':'PV1','name':'UberEats'}],
 '/biz/x/commerce/provider/profiles':[{'profileNo':'PF1'}],'/biz/x/commerce/store/resource-mappings':[],'/biz/x/commerce/order/lines':[{'skuExternalRef':'x','quantity':'1','externalLineRef':'1'}]}
def note(t0,h,st,b,d,live,tag=''):
    sec='/auth' in h.path
    with K,open(S,'a') as f: f.write(json.dumps({'t':round(t0,3),'ms':round((time.time()-t0)*1000),'live':live,'m':h.command,'p':h.path,'st':st,'key':h.headers.get('Idempotency-Key'),'req':'-' if sec or not b else b[:1500].decode('utf8','replace'),'resp':'-' if sec or d is None else d[:600].decode('utf8','replace'),'tag':tag},ensure_ascii=False)+'\n')
class H(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(self,*a): pass
    def go(self):
        mode=open(M).read().strip() if os.path.exists(M) else ''
        if mode=='cut': self.close_connection=True; self.connection.close(); return
        n=int(self.headers.get('Content-Length') or 0); body=self.rfile.read(n) if n else None
        t0=time.time()
        with K: LIVE[0]+=1; live=LIVE[0]
        try: self.fwd(mode,body,t0,live)
        finally:
            with K: LIVE[0]-=1
    def fwd(self,mode,body,t0,live):
        base=self.path.split('?')[0]
        if mode=='commerce' and base in FAKE:
            data=json.dumps({'code':0,'msg':'success','data':{'records':FAKE[base],'total':len(FAKE[base]),'page':1,'size':100}}).encode()
            self.send_response(200); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(data))); self.send_header('Connection','close'); self.end_headers(); self.wfile.write(data); self.close_connection=True
            note(t0,self,200,body,data,live,'fake'); return
        c=http.client.HTTPConnection('127.0.0.1',8095,timeout=3600)
        h={k:v for k,v in self.headers.items() if k.lower() not in('host','connection','accept-encoding')}
        c.request(self.command,self.path,body,h); r=c.getresponse()
        sse='event-stream' in (r.getheader('Content-Type') or '')
        data=None if sse else r.read()
        if mode.startswith('lose ') and mode[5:] in self.path:
            note(t0,self,r.status,body,data,live,'LOST')
            self.close_connection=True; self.connection.close(); return
        self.send_response(r.status)
        for k,v in r.getheaders():
            if k.lower() not in('transfer-encoding','connection','content-length','server','date'): self.send_header(k,v)
        self.send_header('Connection','close')
        if data is not None: self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        note(t0,self,r.status,body,data,live,'sse' if sse else '')
        if sse:
            with K: LIVE[0]-=1
        if sse:
            try:
              while True:
                b=r.read1(4096)
                if not b: break
                if os.path.exists(M) and open(M).read().strip()=='cut': break
                self.wfile.write(b); self.wfile.flush()
            finally:
                with K: LIVE[0]+=1
        else: self.wfile.write(data)
        self.close_connection=True
    do_GET=do_POST=do_PUT=do_DELETE=do_PATCH=go
class T(socketserver.ThreadingMixIn,http.server.HTTPServer): daemon_threads=True; allow_reuse_address=True
T(('127.0.0.1',8096),H).serve_forever()
