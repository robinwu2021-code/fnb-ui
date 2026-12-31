import http.server, json, time, sys, urllib.parse
LOG = open('__JOINT_DIR__/run/log/fakepay.log', 'a', buffering=1)
import re, uuid
PO = {}; RF = {}
try: PO.update({o['no']:o for o in json.load(open('po.json'))['po']})
except Exception: pass
def row(o): return {'payOrderNo':o['no'],'source':'BIZ_COLLECT','channel':'ECPAY','method':'CREDIT','currency':'TWD','amountMinor':o['amt'],'paidMinor':o['paid'],'refundedMinor':o['ref'],'status':{'PAID':'SUCCEEDED' if not o['ref'] else ('REFUNDED' if o['ref']>=o['paid'] else 'PARTIALLY_REFUNDED')}.get(o['st'],o['st']),'payerMasked':None,'cardLast4':None,'terminalLabel':None,'bizRef':{'kind':o['kind'],'no':o['biz']},'succeededAt':o['at'],'createdAt':o['c'],'payEntry':'QR','payState':o['st'],'operatorNo':o['op']}
def rv(r): return {k:r[k] for k in ('payRefundNo','amountMinor','currency','status','reason','requestedBy','createdAt','succeededAt','storeOrderNo','payOrderNo')} | {'payOrderId':1,'pendingReason':None,'failCode':None}
def detail(o):
    return {'row':row(o),'amounts':{'paidMinor':o['paid'],'refundedMinor':o['ref'],'refundableMinor':o['paid']-o['ref'],'feeMinor':0,'feeEstimated':True,'feeRateBps':0,'expectedNetMinor':o['paid']},'settlement':None,'payer':None,'refs':{'payOrderNo':o['no'],'outTradeNo':'TX'+o['no'],'channelTradeNo':'CT'+o['no'],'channelMerchantNo':'STUB'},'source':None,'failure':None,'refunds':[],'timeline':[],'payerNote':None}
def pay(method, path, body):
    # 假付款服务：建单、查单、作废、退款；/stub/paid/<单号> = 顾客付完了（不推送）
    path = path.split('?')[0]; q = json.loads(body) if body.strip().startswith('{') else {}; now = int(time.time()*1000)
    ok = lambda v: {'value':v,'errorCode':None,'args':[]}; no = {'value':None,'errorCode':'NOT_FOUND','args':[]}
    if path.startswith('/stub/paid/'):
        o = PO[path.split('/')[3]]; o.update(st='PAID', paid=o['amt'], at=now); return o
    if path == '/stub/all': return {'po':list(PO.values()),'rf':list(RF.values())}
    m = re.match(r'/internal/pay/v1/biz/stores/([^/]+)/(.*)', path)
    if not m: return None
    store, t = m.groups()
    if t == 'collect-status': return ok({'enabled':True,'channels':['ECPAY']})
    if t == 'collections':
        o = next((x for x in PO.values() if x['out']==q.get('outOrderNo')), None)
        if not o:
            n = 'JP'+str(now); o = PO[n] = {'no':n,'out':q.get('outOrderNo'),'biz':q.get('bizNo'),'kind':q.get('bizType') or 'BIZ_COLLECT','store':store,'amt':q['amountMinor'],'paid':0,'ref':0,'st':'PENDING','at':None,'c':now,'op':q.get('operatorNo'),'exp':now+60000*(q.get('expireMinutes') or 5)}
        return ok({'payOrderNo':o['no'],'token':'stub'+o['no'],'expireAt':o['exp'],'checkoutUrl':'http://localhost:8098/c/'+o['no'],'amountMinor':o['amt'],'currency':'TWD','subject':None,'storeName':'stub'})
    if t == 'order-receipts':
        b = urllib.parse.parse_qs(QS.get('q','')).get('bizNo',[''])[0]
        return ok({'links':[{'payOrderNo':o['no'],'status':o['st'],'currency':'TWD','amountMinor':o['amt'],'paidMinor':o['paid'],'refundedMinor':o['ref'],'createdAt':o['c'],'paidAt':o['at']} for o in PO.values() if o['biz']==b],'storedValue':[]})
    if t == 'payment-orders/search': return ok({'items':[row(o) for o in PO.values()],'nextCursor':None})
    d = re.match(r'payment-orders/(JP\d+)(/query)?$', t)
    if d: return ok(detail(PO[d[1]])) if d[1] in PO else no
    d = re.match(r'payment-links/(JP\d+)/void$', t)
    if d:
        o = PO.get(d[1])
        if not o: return no
        if o['st']=='PENDING': o['st']='VOIDED'
        return ok({'payOrderNo':o['no'],'amountMinor':o['amt'],'currency':'TWD','subject':None,'status':o['st'],'createdAt':o['c'],'expireAt':o['exp'],'paidAt':o['at'],'channel':None,'operatorNo':o['op'],'voidedBy':q.get('operatorNo')})
    if t == 'refunds' and method == 'POST':
        r = RF.get(q.get('outRefundNo'))
        if not r:
            o = PO.get(q['payOrderNo'])
            if not o: return no
            a = q.get('amountMinor') or o['paid']-o['ref']; o['ref'] += a
            r = RF[q.get('outRefundNo') or str(uuid.uuid4())] = {'payRefundNo':'JR'+str(now),'amountMinor':a,'currency':'TWD','status':'SUCCEEDED','reason':q.get('reason'),'requestedBy':q.get('operatorNo'),'createdAt':now,'succeededAt':now,'storeOrderNo':o['biz'],'payOrderNo':o['no']}
        return ok(rv(r))
    if t == 'refunds': return ok([rv(r) for r in RF.values()])
    return None
QS = {}
class H(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def do(self):
        n = int(self.headers.get('Content-Length') or 0); b = self.rfile.read(n).decode(errors='replace')
        LOG.write(f"{time.strftime('%H:%M:%S')} {self.command} {self.path} {b[:600]}\n")
        if '/platform-mall/' in self.path: return self.mall(b)
        QS['q'] = self.path.partition('?')[2]
        try: a = pay(self.command, self.path, b)
        except KeyError as e: a = {'value':None,'errorCode':'NOT_FOUND','args':[]}
        if a is not None:
            r = json.dumps(a).encode(); self.send_response(200); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(r))); self.end_headers(); self.wfile.write(r); return
        r = json.dumps({'code': 50300, 'msg': 'joint-test stub: not implemented', 'data': None}).encode()
        self.send_response(200); self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(r))); self.end_headers(); self.wfile.write(r)
    def mall(self, b):
        # 假商城平台：任何门店都回“专业版、权益全开”
        now = int(time.time()*1000); E = 1861056000000; S0 = 1766448000000; st = 200
        if self.path.endswith('store-context'):
            q = json.loads(b); m = q['member']; f = m['store']; no = q['store']['storeNo']
            codes = sorted(q['grants']['states'])
            src = {'sourceNo':'JT-P1','sourceType':'PLAN','planNo':'JT-PRO','planVersionNo':'JT-PRO-1','tier':'PRO','displayName':'專業版','gift':False,'planStartsAt':S0,'planEndsAt':E,'grantedDurationMs':E-S0,'entitlementCodes':codes,'lifecycle':'NORMAL','revokedDurationMs':0}
            items = [{'entitlementCode':c,'endCode':c,'commercialStatus':'ACTIVE','current':{'startsAt':S0,'endsAt':E},'future':[],'slices':[{'sourceNo':'JT-P1','startsAt':S0,'endsAt':E}],'remainingMs':E-now,'nextBoundaryAt':E,'nextAction':'CHECK_END_ACCESS'} for c in codes]
            r = {'storeNo':no,'entityNo':f.get('merchantNo'),'commerceModel':f['model'],'businessTypeCode':f['businessTypeCode'],'storeStatus':m['storeStatus'],'entityStatus':m['entityStatus'],'owner':m['owner'],'roles':m['roles'],'canProcure':m['canProcure'],'serverNow':now,'entitlementVersion':1,'nextBoundaryAt':E,
                 'subscription':{'storeNo':no,'commerceModel':f['model'],'entitlementVersion':1,'free':None,'currentPlan':src,'sources':[src],'serverNow':now,'nextBoundaryAt':E,'purchaseAvailable':False,'nextAction':None,'status':'ACTIVE','planConfirmed':True,'tier':'GROWTH','periodEnd':E},
                 'entitlements':{'storeNo':no,'commerceModel':f['model'],'entitlementVersion':1,'items':items,'serverNow':now,'nextBoundaryAt':E}}
            r = {'code':0,'result':r}
        else:
            st = 503; r = {'code':503,'msg':'DEPLOYMENT_UNAVAILABLE'}
        d = json.dumps(r).encode(); self.send_response(st); self.send_header('Content-Type','application/json'); self.send_header('Content-Length',str(len(d))); self.end_headers(); self.wfile.write(d)
    do_GET = do_POST = do_PUT = do_DELETE = do
    def log_message(self, *a): pass
http.server.ThreadingHTTPServer(('127.0.0.1', 8098), H).serve_forever()
