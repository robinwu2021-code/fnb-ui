#!/usr/bin/env python3
# 本机记录代理 8096 -> 8095：记下每个请求的回应码（不记请求头；登录接口不记内容）
import os, http.server, http.client, json, time, socketserver
S='__JOINT_DIR__/run/log/tap.log'
M='__JOINT_DIR__/run/tapmode'
class H(http.server.BaseHTTPRequestHandler):
    protocol_version='HTTP/1.1'
    def log_message(self,*a): pass
    def go(self):
        mode=open(M).read().strip() if os.path.exists(M) else ''
        if mode=='cut': self.close_connection=True; self.connection.close(); return
        n=int(self.headers.get('Content-Length') or 0); body=self.rfile.read(n) if n else None
        c=http.client.HTTPConnection('127.0.0.1',8095,timeout=3600)
        h={k:v for k,v in self.headers.items() if k.lower() not in('host','connection','accept-encoding')}
        c.request(self.command,self.path,body,h); r=c.getresponse()
        secret='/auth' in self.path
        sse='event-stream' in (r.getheader('Content-Type') or '')
        data=None if sse else r.read()
        if mode.startswith('lose ') and mode[5:] in self.path:
            open(S,'a').write(f"{time.strftime('%H:%M:%S')} {self.command} {self.path} {r.status} LOST req={(body or b'')[:200].decode('utf8','replace')} key={self.headers.get('Idempotency-Key')} resp={data[:300].decode('utf8','replace')}\n")
            self.close_connection=True; self.connection.close(); return
        self.send_response(r.status)
        for k,v in r.getheaders():
            if k.lower() not in('transfer-encoding','connection','content-length','server','date'): self.send_header(k,v)
        self.send_header('Connection','close')
        if data is not None: self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        with open(S,'a') as f:
            f.write(f"{time.strftime('%H:%M:%S')} {self.command} {self.path} {r.status} req={'-' if secret or not body else body[:300].decode('utf8','replace')} resp={'(sse)' if sse else '-' if secret else data[:400].decode('utf8','replace')}\n")
        if sse:
            while True:
                b=r.read1(4096)
                if not b: break
                if os.path.exists(M) and open(M).read().strip()=='cut': break
                self.wfile.write(b); self.wfile.flush()
        else: self.wfile.write(data)
        self.close_connection=True
    do_GET=do_POST=do_PUT=do_DELETE=do_PATCH=go
class T(socketserver.ThreadingMixIn,http.server.HTTPServer): daemon_threads=True; allow_reuse_address=True
T(('127.0.0.1',8096),H).serve_forever()
