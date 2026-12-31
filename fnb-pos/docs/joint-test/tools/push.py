"""push.py paid <JP..> [nopush]  /  push.py refund <JR..>：假支付标成付完并（可选）发签名推送到本机后端"""
import sys,json,time,uuid,hmac,hashlib,os,urllib.request as U
R=os.path.dirname(os.path.abspath(__file__)); K=open(R+'/pushkey').read().strip()
g=lambda p:json.load(U.urlopen('http://127.0.0.1:8098'+p))
def push(f,key=K):
    raw=json.dumps(f,separators=(',',':')); ts=str(int(time.time())); n=str(uuid.uuid4())
    sig=hmac.new(key.encode(),'\n'.join([ts,n,'SANDBOX',raw]).encode(),hashlib.sha256).hexdigest()
    q=U.Request('http://127.0.0.1:8095/internal/payment-results/orders',raw.encode(),{'Content-Type':'application/json','X-Payment-Timestamp':ts,'X-Payment-Nonce':n,'X-Payment-Environment':'SANDBOX','X-Payment-Signature':sig})
    try: r=U.urlopen(q); print(r.status,r.read().decode()[:300])
    except U.HTTPError as e: print(e.code,e.read().decode()[:300])
k,no=sys.argv[1:3]; opt=sys.argv[3:]
if k=='paid':
    o=g('/stub/paid/'+no); print(o['no'],o['biz'],o['paid'])
    if 'nopush' not in opt: push({'schemaVersion':1,'stateVersion':2,'eventId':f'PAYMENT_SUCCEEDED|{no}|2','eventType':'PAYMENT_SUCCEEDED','payOrderNo':no,'outOrderNo':o['out'],'bizType':o['kind'],'bizNo':o['biz'],'storeNo':o['store'],'currency':'TWD','amountMinor':o['amt'],'paidMinor':o['paid'],'succeededAt':o['at'],'payChannel':'ECPAY','paymentMethod':'CREDIT'}, 'x'*48 if 'badsig' in opt else K)
else:
    a=g('/stub/all'); r=next(x for x in a['rf'] if x['payRefundNo']==no); o=next(x for x in a['po'] if x['no']==r['payOrderNo'])
    push({'schemaVersion':1,'eventId':f'REFUND_SUCCEEDED|{no}|1','eventType':'REFUND_SUCCEEDED','payOrderNo':o['no'],'outOrderNo':o['out'],'bizType':o['kind'],'bizNo':o['biz'],'storeNo':o['store'],'currency':'TWD','refundNo':no,'refundMinor':r['amountMinor'],'refundedMinorTotal':o['ref'],'refundedAt':r['succeededAt'],'kind':'REFUND'})
