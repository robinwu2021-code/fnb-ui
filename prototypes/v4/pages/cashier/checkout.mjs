// C1–C5：账单与结账弹窗。同一个弹窗里换右栏内容；左栏一直是账单。规则在 check.mjs、calc.mjs。
import {serviceLabel} from '../../model.mjs';
import {esc,money,btn,tag,banner,stateView,skeleton,chips,segmentedControl,listRow,list,keyValues,billTotals,orderItem,receiptPaper,resultView,couponCard,payMethods,cashPanel,keypad,keypadPress,amountDisplay,toFen,fenToInput,splitShares,stepper,field,formGrid,searchField} from '../../components/index.mjs';
import {quote,cashResult,storedPart,billable,lineAmount,splitAmounts,splitProblem,SPLIT_MAX} from './calc.mjs';
import {sendLines} from '../front/rules.mjs';
import * as ck from './check.mjs';
import {demo,can,sceneOf,demoTools,approve,keepFocus,now,nameOf,soonTag,qr,roles,specLabel,paidAlready} from './common.mjs';
import {methods,methodName,members,memberLedger,coupons,activities,orders,unpaidChecks,shift,nextNo,addToToday} from './data.mjs';

const ROUTE='checkout';
const scenes=[['normal','正常','Normal'],['loading','读取中','Loading'],['error','读取失败','Load failed'],['quotefail','优惠没算成功','Offer quote failed'],['offline','离线：不能收款','Offline: no payment'],['offlinecash','离线：只能收现金','Offline: cash only'],['denied','没有收款权限','No payment access'],['confirming','已收款，结帐确认中','Paid, confirming'],['printfail','打印失败','Print failed'],['splitoff','分开付尚未开放','Split pay not open']];
const checks=new Map(),deals=new Map();
let st={};
const reset=key=>{st={key,view:'bill',method:'',share:'',text:'',part:'',editPart:false,flash:'',print:null,quoting:false,answer:'still',querying:false,tender:'transfer',ref:'',plan:{way:'even',count:2,amounts:[],text:'',picks:[{},{}],current:0},q:'',invoice:'person',invoiceError:''};};
const pickText=(ctx,x,key='title')=>ctx.L(x[key],x.en);

// —— 数据 ——
/** 一张账单从哪来：桌台的点单，或客人已离开的没结账单（U- 开头）。 */
function sourceOf(ctx,key){
  const u=unpaidChecks.find(x=>x.id===key);
  if(u)return {key,unpaid:u,place:u.place,guests:u.guests,order:u.deal||(u.deal={paidRecords:[],note:''}),lines:u.lines};
  const order=ctx.data.orders[key];return order?{key,table:ctx.data.tables.find(t=>t.id===key),place:key,guests:order.guests,order,lines:order.lines}:null;
}
/** 上一单结清后又点了新菜：换一张新账单。 */
function freshCheck(src){const c=checkOf(src.key);if(!(c.closed||c.voided)||!src.lines.length||src.order.paid)return c;checks.delete(src.key);deals.delete(src.key);return checkOf(src.key);}
export function checkOf(key){if(!checks.has(key))checks.set(key,ck.newCheck(key));return checks.get(key);}
/** 优惠选择；会员、满200减10券、午市活动和点餐页共用同一组标记，两边改了都算。 */
function dealOf(src){
  const o=src.order,d=deals.get(src.key)||{member:null,coupon:null,activity:null,percent:0,by:''};deals.set(src.key,d);
  if(!!o.member!==!!d.member)d.member=o.member?members[0].id:null;
  if(!!o.coupon!==(d.coupon==='c1'))d.coupon=o.coupon?'c1':d.coupon==='c1'?null:d.coupon;
  if(!!o.activity!==!!d.activity)d.activity=o.activity?activities[0].id:null;
  o.deal=dealFor(d);return d;
}
/** 点餐页算预计应收要用的部分：整单折扣，和满200减10以外的券。 */
const dealFor=d=>{const x=d.coupon&&d.coupon!=='c1'&&coupons.find(q=>q.id===d.coupon);return d.percent||x?{percent:d.percent,coupon:x?{min:x.min,off:x.off}:null}:null;};
function saveDeal(src,d){Object.assign(src.order,{deal:dealFor(d),member:!!d.member,coupon:d.coupon==='c1',activity:!!d.activity});}
const memberOf=d=>members.find(m=>m.id===d.member)||null;
const billFor=(c,src)=>c.locked?c.bill:quote(src.lines,{member:memberOf(dealOf(src)),coupon:coupons.find(x=>x.id===dealOf(src).coupon),activity:activities.find(x=>x.id===dealOf(src).activity),percent:dealOf(src).percent});
/** 有一项不能一起用时返回原因。 */
function couponReason(ctx,x,d,sub){
  const {L}=ctx;
  if(x.expired)return L('已过期','Expired');if(sub<x.min)return L(`菜品小计还差 ${money(x.min-sub)}`,`${money(x.min-sub)} short`);
  if(x.member&&!d.member)return L('先选会员才能用','Select a member first');
  if(d.percent)return L('不能和整单折扣一起用','Not with whole-bill discount');
  if(x.alone&&d.activity)return L('不能和活动一起用','Not with activities');
  return '';
}
const unsent=lines=>lines.filter(l=>['new','queued'].includes(l.status)),notServed=lines=>billable(lines).filter(l=>!['served','new','queued'].includes(l.status));
const offlineMode=ctx=>{const s=sceneOf(ROUTE);return s==='offlinecash'?'cash':!ctx.online||s==='offline'?'none':'';};

// —— 画面 ——
export const isOpen=()=>{const m=document.querySelector('#modal');return !!m?.open&&!!m.querySelector('.cashier-check');};
function paint(ctx){
  const modal=document.querySelector('#modal'),scrolls={};
  for(const el of modal.querySelectorAll('[data-keep]'))scrolls[el.dataset.keep]=el.scrollTop;
  // 平板上滚内容区，窄屏上滚整个弹窗
  const scroller=()=>{const b=modal.querySelector('.modal-body');return b&&b.scrollHeight>b.clientHeight+1?b:modal;},top=scroller().scrollTop||0;
  const {title,body,footer}=view(ctx);
  keepFocus(()=>{ctx.show(title,body,footer);modal.classList.add('checkout-modal');});
  for(const el of modal.querySelectorAll('[data-keep]'))if(scrolls[el.dataset.keep])el.scrollTop=scrolls[el.dataset.keep];
  const box=scroller();box.scrollTop=st.jump?0:top;
  // 窄屏上下排时，账单在上面，换步骤要直接看到收款那一栏
  const items=modal.querySelector('.checkout-items'),right=modal.querySelector('.checkout-summary');
  if(st.jump&&st.view!=='bill'&&items&&right&&right.offsetTop>items.offsetTop+20)box.scrollTop+=right.getBoundingClientRect().top-(box===modal?modal.querySelector('.modal-header').getBoundingClientRect().bottom:box.getBoundingClientRect().top)-8;
  st.jump=false;
}
const repaint=ctx=>{if(isOpen())paint(ctx);};
demo.after=repaint;
const to=(ctx,name)=>{st.view=name;st.jump=true;paint(ctx);};

/** 打开结账。view 可指定 split（分开付）。 */
export function openCheckout(ctx,key,viewName='bill'){
  key=ctx.data.tables.find(t=>t.id===key)?.joinedTo||key; // 拼到别桌的副桌，账单看主桌
  const src=sourceOf(ctx,key);if(!src){ctx.toast('没有这张账单','Bill not found');return;}
  if(src.order.prepay&&!paidAlready(src.order))return ctx.go('front-prepaid',{table:key}); // 先付桌的加点由先付单收
  const c=freshCheck(src);
  // 桌台已经是「结账中」（别的设备发起的）：直接接着收
  if(src.table?.status==='paying'&&!c.locked&&!c.reopening&&!unsent(src.lines).length&&!src.lines.some(l=>l.voidPending))ck.lockCheck(c,{lines:src.lines,bill:billFor(c,src)});
  reset(key);st.view=viewName;
  if(viewName==='bill'&&c.locked&&!c.closed&&(ck.paidOf(c)||c.attempt))st.view=c.split?'split':'pay';
  paint(ctx);
}
function view(ctx){
  const {L}=ctx,src=sourceOf(ctx,st.key),c=checkOf(st.key),bill=billFor(c,src),scene=sceneOf(ROUTE),stage=ck.stageOf(c);
  const s=ck.stages.find(x=>x[0]===stage);
  const context=`<div class="checkout-context cashier-context"><div><strong>${esc(src.place)} · ${c.guests||src.guests} ${src.unpaid?L('人 · 没结的账单','guests · Unsettled'):L('人 · 堂食','guests · Dine-in')}</strong><small>${src.unpaid?esc(src.unpaid.id):'#30'+esc(src.place)} · ${bill.qty} ${L('份菜品','items')}</small></div>${tag(L(s[1],s[2]),s[3])}${demoTools(ctx,ROUTE,[],scenes)}</div>`;
  const wrap=(right,footer='',wide=false)=>({title:st.view==='split'?L('分开付','Split payment'):L('账单与结账','Bill & checkout'),footer,body:`<div class="cashier-check">${context}<div class="checkout-grid">${wide?'':`<section class="checkout-items">${left(ctx,src,c,stage)}</section>`}<section class="checkout-summary ${wide?'cashier-wide':''}">${right}</section></div></div>`});
  const back=btn({label:src.unpaid?L('关闭','Close'):L('返回点餐','Back to order'),action:'cashier-check-close',size:'lg'});
  if(scene==='loading')return {...wrap(`<div class="benefits-section">${skeleton({count:7,L})}</div>`,back)};
  if(scene==='error')return wrap(stateView({kind:'error',title:L('没读到账单','Could not load the bill'),text:L('桌单没有变动，可以再试一次。','The order is unchanged. Try again.'),actionsHtml:btn({label:L('重试','Retry'),action:'cashier-check-retry',variant:'primary'})}),back);
  if(stage==='reopening')return wrap(stateView({kind:'loading',title:L('正在更新桌台','Updating the table'),text:L('结帐单已取消，更新好就能加菜。','Checkout cancelled. You can add dishes once updated.')}),back);
  if(paidAlready(src.order)&&!c.closed)return wrap(resultView({tone:'ok',title:L('这桌已付清','This table is paid'),amount:bill.due,text:L('客人还在坐，不用再收钱。要退款或看明细，请到「餐饮订单」。','Guests are still seated. Nothing more to collect. See Orders for details and refunds.'),actionsHtml:btn({label:L('餐饮订单','Orders'),action:'page-open',data:{route:'cashier-orders',params:JSON.stringify({id:src.key})}})}),back);
  if(stage==='voided')return wrap(stateView({title:L('这张账单已作废','This bill is voided')}),back);
  if(stage==='settled')return finished(ctx,src,c,bill,wrap);
  const panels={bill:billView,pay:payView,split:splitView_,receipt:receiptView,note:noteView,platform:platformView};
  return (panels[st.view]||billView)(ctx,src,c,bill,wrap,back,stage);
}
function left(ctx,src,c,stage){
  const {L}=ctx,lines=c.locked?c.lines:src.lines,fresh=lines.filter(l=>['new','queued'].includes(l.status)),sent=lines.filter(l=>!['new','queued'].includes(l.status));
  const group=(label,rows)=>rows.length?`<div class="bill-group-heading"><h3>${label}</h3><small>${billable(rows).reduce((n,l)=>n+l.qty,0)} ${L('份','items')} · ${money(billable(rows).reduce((n,l)=>n+lineAmount(l),0))}</small></div>${rows.map(l=>orderItem({...l,spec:specLabel(ctx,l.spec)},{L})).join('')}`:'';
  const records=c.records||src.order.paidRecords||[];
  return `<div class="checkout-title"><h3>${L('本次账单','Current bill')}</h3>${stage==='open'&&!src.unpaid?btn({label:L('继续加菜','Add dishes'),action:'cashier-check-close',variant:'text',size:'sm'}):c.closed||stage==='open'?'':tag(L('已锁桌，不能加菜','Table locked'),'warn')}</div><div class="checkout-lines" data-keep="lines">${group(L('未送出','Not sent'),fresh)}${group(L('已送厨','Sent'),sent)||(fresh.length?'':`<p class="bill-empty">${L('还没有菜品','No items yet')}</p>`)}</div>${src.order.note?`<p class="cashier-note">${L('整单备注','Order note')}：${esc(src.order.note)}</p>`:''}<section class="settled-section"><h3>${L('已结清记录','Settled bills')} <small>${records.length}</small></h3>${records.length?records.map(r=>`<div class="settled-row"><div><strong>${esc(L(r.label,r.en))}</strong><small>${esc(r.id)} · ${esc(r.time)} · ${esc(L(...String(r.method).split(' / ').concat(r.method).slice(0,2)))}</small></div><b>${money(r.amount)}</b>${tag(L('已结清','Settled'),'ok')}</div>`).join(''):`<small>${L('暂无已结清记录','No settled bills')}</small>`}</section>`;
}
const discountNames=(ctx,d)=>({member:ctx.L(`会员${100-(memberOf(d)?.percent??5)}折`,`Member ${memberOf(d)?.percent??5}% off`),coupon:ctx.L('优惠券','Coupon')+' · '+(d.coupon?pickText(ctx,coupons.find(x=>x.id===d.coupon)):''),activity:ctx.L('活动','Activity')+' · '+pickText(ctx,activities[0]),percent:ctx.L(`整单减 ${d.percent}%`,`${d.percent}% off whole bill`)});
function amounts(ctx,src,c,bill,estimated){
  const {L}=ctx,names=discountNames(ctx,dealOf(src));
  return `<section class="amount-section"><h3>${L('金额明细','Bill breakdown')}</h3>${billTotals({subtotal:bill.sub,fees:[[serviceLabel(L,bill.rate),bill.service]],discounts:bill.discounts.map(([k,v])=>[names[k],v]),due:bill.due,paid:c.locked?ck.paidOf(c):0,estimated,L})}${estimated?`<small>${L('还没开始收款，金额是预估，以锁桌后的为准。','Estimated until payment starts and the table is locked.')}</small>`:''}</section>`;
}
const tile=(label,value,action,{active=false,disabled=false}={})=>`<button type="button" class="btn ${active?'active':''}" data-action="${action}" aria-pressed="${active}"${disabled?' disabled':''}><span>${esc(label)}</span><strong>${esc(value)}</strong></button>`;
function dealTiles(ctx,src,c,bill,off){
  const {L}=ctx,d=dealOf(src),m=memberOf(d),lock=c.locked||off,sub=bill.sub,a=activities[0],x=coupons.find(q=>q.id===d.coupon);
  const applied=k=>bill.discounts.some(q=>q[0]===k)?L('已选','Applied'):L('未达门槛','Below minimum');
  return `<div class="benefit-cards">${tile(L('会员','Member'),m?nameOf(m,ctx)+' · '+L(`${100-m.percent}折`,`${m.percent}% off`):L('查会员','Find member'),'cashier-deal-member',{active:!!m,disabled:lock})}${tile(L('优惠券','Coupon'),x?pickText(ctx,x)+' · '+applied('coupon'):L('选优惠券','Choose coupon'),'cashier-deal-coupon',{active:!!x,disabled:lock})}${tile(L('活动','Activity'),pickText(ctx,a)+(d.activity?' · '+applied('activity'):sub<a.min?' · '+L('未达门槛','Below minimum'):''),'cashier-deal-activity',{active:!!d.activity,disabled:lock})}${tile(L('整单折扣','Whole-bill discount'),d.percent?L(`减 ${d.percent}% · ${d.by}`,`${d.percent}% off · ${d.by}`):L('要授权','Needs approval'),'cashier-deal-percent',{active:!!d.percent,disabled:lock})}${tile(L('储值卡','Stored value'),m?L('余额 ','Balance ')+money(m.balance):L('先选会员','Select a member first'),'cashier-deal-stored',{active:st.method==='stored',disabled:!m||off})}</div>`;
}
function billView(ctx,src,c,bill,wrap,back,stage){
  const {L}=ctx,mode=offlineMode(ctx),scene=sceneOf(ROUTE),open=stage==='open',fresh=unsent(src.lines),pendingVoid=src.lines.some(l=>l.voidPending),noPay=scene==='denied',failed=scene==='quotefail'&&open;
  const notes=[
    mode==='none'&&banner({tone:'warn',icon:'offline',text:L('离线中，不能收款；账单可以看，连线后再收。','Offline. You can view the bill, but not take payment.')}),
    mode==='cash'&&banner({tone:'warn',icon:'offline',text:L('离线中，只能收现金，连线后自动同步。','Offline: cash only. It syncs when back online.')}),
    noPay&&banner({tone:'warn',icon:'lock',text:L('这个账号不能收款，请顾客到收银台付款。','This account cannot take payment. Ask the guest to pay at the counter.')}),
    pendingVoid&&banner({tone:'warn',text:L('有退菜还在等审核，处理完才能收款。','A void is awaiting review. Resolve it before payment.'),actionHtml:btn({label:L('去处理','Review'),action:'cashier-go-returns',variant:'text',size:'sm'})}),
    failed&&banner({tone:'bad',text:L('优惠没算成功，不能开始收款。','Offers could not be calculated. Payment cannot start.'),actionHtml:btn({label:L('重试','Retry'),action:'cashier-check-retry',variant:'text',size:'sm'})}),
    bill.allGift&&banner({tone:'info',text:L('整单都是赠送，不用收钱，确认后直接结清。','Everything is complimentary. Confirm to settle at zero.')}),
    st.print&&printBanner(ctx)
  ].filter(Boolean).join('');
  const minor=`<div class="checkout-minor-actions">${btn({label:L('整单备注','Order note'),action:'cashier-check-view',data:{view:'note'},variant:'text',size:'sm'})}${btn({label:L('平台券','Voucher'),action:'cashier-check-view',data:{view:'platform'},variant:'text',size:'sm'})}${btn({label:L('小票预览','Receipt'),action:'cashier-check-view',data:{view:'receipt'},variant:'text',size:'sm'})}${ctx.entries('checkout-more',{table:src.key},{variant:'text',size:'sm'})}</div>`;
  const off=mode!==''||failed;
  const right=`${notes}<section class="benefits-section"><h3>${L('会员与优惠','Member & offers')}${st.quoting?` <small role="status">${L('试算中…','Calculating…')}</small>`:''}</h3>${dealTiles(ctx,src,c,bill,mode!=='')}${mode?`<small>${L('离线时不能选优惠','Offers unavailable offline')}</small>`:c.locked?`<small>${L('取消结帐后才能改优惠','Cancel checkout to change offers')}</small>`:''}${minor}</section>${amounts(ctx,src,c,bill,open)}<div class="cashier-ops">${btn({label:L('打印预结单','Print pre-bill'),icon:'print',action:'cashier-prebill',disabled:!bill.qty,loading:st.print?.state==='printing'})}${btn({label:L('分开付','Split payment'),icon:'split',action:'cashier-check-view',data:{view:'split'},disabled:!bill.due||mode!==''||noPay})}${!open?btn({label:L('取消结帐','Cancel checkout'),variant:'danger',action:'cashier-check-cancel',disabled:!ck.canCancel(c),title:ck.paidOf(c)?L('收过钱，要先退款','Already collected. Refund first'):''}):''}</div>${!open&&ck.paidOf(c)?`<small>${L('收过钱，不能直接取消；要先退款。','Money has been collected. Refund before cancelling.')}</small>`:''}`;
  const block=!bill.qty||fresh.length||pendingVoid||noPay||off&&mode!=='cash'||st.quoting;
  return wrap(right,open?back+(src.unpaid?'':btn({label:L('送厨','Send')+' · '+fresh.reduce((n,l)=>n+l.qty,0),action:'cashier-check-send',size:'lg',disabled:!fresh.length}))+btn({label:bill.allGift?L('确认结清','Confirm'):L('开始收款','Start payment')+' '+money(bill.due),action:'cashier-check-start',variant:'primary',size:'lg',disabled:block}):back+btn({label:(c.split?L('继续分开付','Continue split'):L('收款','Collect'))+' '+money(ck.leftOf(c)),action:'cashier-check-view',data:{view:c.split?'split':'pay'},variant:'primary',size:'lg',disabled:noPay||mode==='none'}));
}
function printBanner(ctx){
  const {L}=ctx,p=st.print,name=p.what==='prebill'?L('预结单','Pre-bill'):L('小票','Receipt');
  return p.state==='printing'?banner({tone:'info',icon:'print',text:name+L('打印中…',' printing…')}):p.state==='done'?banner({tone:'ok',icon:'print',text:name+L('已送到打印机',' sent to printer')}):banner({tone:'bad',icon:'print',text:name+L('没打出来：打印机缺纸',' not printed: out of paper'),actionHtml:btn({label:L('重试','Retry'),action:p.what==='prebill'?'cashier-prebill':'cashier-receipt-print',variant:'text',size:'sm'})});
}

// —— C3 收款 ——
function methodItems(ctx,src){
  const {L}=ctx,mode=offlineMode(ctx),m=memberOf(dealOf(src));
  const reason=id=>mode==='none'?L('离线不能收','Unavailable offline'):mode==='cash'&&id!=='cash'?L('离线不能用','Unavailable offline'):id==='cash'&&!can('cash')?L('服务员不能收现金','Servers cannot take cash'):id==='cash'&&shift.state!=='open'?L('先开班才能收现金','Open a shift first'):id==='stored'&&!m?L('先选会员','Select a member first'):id==='stored'&&!m.balance?L('余额不足','No balance'):'';
  return methods.map(x=>({id:x.id,label:nameOf(x,ctx),icon:x.icon,reason:reason(x.id),sub:x.id==='stored'&&m?L('余额 ','Balance ')+money(m.balance):''}));
}
const shareOf=c=>c.split?.shares.find(x=>x.id===st.share)||null;
function askAmount(c){const s=shareOf(c),left=ck.leftOf(c);if(s)return s.amount;const part=toFen(st.part);return !st.editPart&&part&&part<left?part:left;}
function payView(ctx,src,c,bill,wrap,back,stage){
  if(c.attempt)return attemptView(ctx,src,c,wrap);
  if(!c.locked)return billView(ctx,src,c,bill,wrap,back,stage);
  if(c.split&&!shareOf(c))return splitView_(ctx,src,c,bill,wrap,back,stage);
  const {L}=ctx,items=methodItems(ctx,src),chosen=items.find(i=>i.id===st.method&&!i.reason)||null,left=ck.leftOf(c),amount=askAmount(c),share=shareOf(c),noShift=shift.state!=='open'&&can('cash');
  const head=`<section class="amount-section cashier-stack"><div class="checkout-due"><span>${share?L(`第 ${share.id} 份要收`,`Share ${share.id} due`):amount<left?L('这次收','This payment'):L('还要收','Left to pay')}</span><b>${money(amount)}</b></div>${ck.paidOf(c)||amount<left?keyValues([[L('应收','Amount due'),money(c.bill.due)],[L('已收','Paid'),money(ck.paidOf(c))],...(amount<left?[[L('这次收完还差','Left after this'),money(left-amount)]]:[])]):''}${share?'':st.editPart?`${amountDisplay({label:L('这次收多少','Amount this time'),text:st.part,tone:(toFen(st.part)||0)>left?'bad':''})}${(toFen(st.part)||0)>left?`<small class="cashier-bad">${L('不能超过还要收的金额','Cannot exceed the amount left')}</small>`:''}${keypad({action:'cashier-part-key',L})}<div class="cashier-ops">${btn({label:L('收全部','Collect all'),action:'cashier-part',data:{do:'all'}})}${btn({label:L('就收这么多','Use this amount'),variant:'primary',action:'cashier-part',data:{do:'ok'},disabled:!(toFen(st.part)>0&&toFen(st.part)<=left)})}</div>`:`<div>${btn({label:amount<left?L('改收全部','Collect all'):L('只收一部分','Collect part'),action:'cashier-part',data:{do:amount<left?'all':'edit'},variant:'text',size:'sm'})}</div>`}</section>`;
  const cash=cashResult(toFen(st.text),amount),card=storedPart(memberOf(dealOf(src))?.balance||0,amount);
  const more={
    cash:()=>cashPanel({due:amount,text:st.text,quickAction:'cashier-cash-quick',L})+keypad({action:'cashier-cash-key',L}),
    stored:()=>keyValues([[L('储值卡扣','From stored value'),money(card)],[L('还差，用别的方式付','Left for another method'),money(amount-card),amount>card?'warn':'']]),
    other:()=>formGrid(field({label:L('收款方式','Tender'),type:'select',input:'cashier-tender',id:'cashier-tender',value:st.tender,options:[['transfer',L('当面转账','Bank transfer')],['voucher',L('平台券抵付','Platform voucher')],['company',L('公司挂账','Company account')]]})+field({label:L('备注','Note'),id:'cashier-ref',input:'cashier-ref',value:st.ref,placeholder:L('例如：转账末四位','e.g. last 4 of the transfer')}))+`<small>${L('只做登记，要主管授权。','Record only. A supervisor must approve.')}</small>`,
    scan:()=>`<p>${L('按下后请扫顾客手机上的付款码。','Then scan the code on the guest’s phone.')}</p>`,storeqr:()=>`<p>${L('按下后显示收款码，顾客自己扫。','Then show a QR code for the guest to scan.')}</p>`,
    card:()=>`<p>${L('金额会送到手持机，请在手持机上刷卡。平板本身不能刷卡。','The amount is sent to the handheld. This tablet cannot read cards.')}</p>`,link:()=>`<p>${L('发一个付款连结给顾客，付款前可以取消。','Send the guest a payment link. It can be cancelled before payment.')}</p>`
  };
  const right=`${st.flash?banner({tone:'ok',text:st.flash}):''}${offlineMode(ctx)?banner({tone:'warn',icon:'offline',text:offlineMode(ctx)==='cash'?L('离线中，只能收现金','Offline: cash only'):L('离线中，不能收款','Offline: no payment')}):''}${head}${st.editPart?'':`<section class="payment-section cashier-stack"><h3>${L('收款方式','Payment method')}</h3>${payMethods({items,value:chosen?.id,action:'cashier-pay-method',L})}${noShift?banner({tone:'warn',text:L('还没开班，不能收现金。','No open shift. Cash is unavailable.'),actionHtml:btn({label:L('去开班','Open shift'),action:'page-open',data:{route:'cashier-shift'},variant:'text',size:'sm'})}):''}${chosen?`<div class="cashier-stack cashier-method">${more[chosen.id]()}</div>`:''}</section>`}`;
  const go=chosen?.id==='stored'?card:amount,ready=chosen&&!st.editPart&&(chosen.id!=='cash'||cash.ok)&&(chosen.id!=='other'||st.ref.trim());
  return wrap(right,btn({label:c.split?L('返回各份','Back to shares'):L('返回账单','Back to bill'),action:'cashier-check-view',data:{view:c.split?'split':'bill'},size:'lg'})+btn({label:!chosen?L('先选收款方式','Choose a method'):chosen.id==='cash'?L('确认收现金','Confirm cash')+' '+money(go):L('收款','Collect')+' '+money(go),action:'cashier-pay-go',variant:'primary',size:'lg',disabled:!ready}));
}
/** 等结果：等待、处理中、失败、过期、结果不明。 */
function attemptView(ctx,src,c,wrap){
  const {L}=ctx,a=c.attempt,name=methodName(a.method,ctx);
  const says={scan:[L('请扫顾客的付款码','Scan the guest’s payment code'),L('把顾客手机上的付款码对准扫码头。','Point the scanner at the guest’s phone.')],storeqr:[L('请顾客扫码付款','Ask the guest to scan'),L('付完会自动更新，不用再按。','Updates by itself once paid.')],card:[L('等手持机收款','Waiting for the handheld'),L('已送到「手持机 01」，请在手持机上刷卡。','Sent to Handheld 01. Take the card there.')],link:[L('付款连结已发出','Payment link sent'),L('等顾客付款，付完会自动更新。','Waiting for the guest to pay.')]}[a.method]||[name,''];
  const chip=(v,zh,en)=>({value:v,label:L(zh,en)}),demoRow=(items,action,value='')=>`<div class="cashier-sim"><small>${L('演示：选一个结果','Demo: pick an outcome')}</small>${chips({label:L('演示结果','Demo outcome'),items,action,value})}</div>`;
  let body,foot='';
  if(a.state==='waiting'){
    body=`<div class="cashier-wait"><h2>${esc(says[0])}</h2><b class="cashier-big">${money(a.amount)}</b>${a.method==='storeqr'?qr(ctx,{text:a.id,label:L('收款码（示例）','Payment QR (sample)'),state:'ready'}):`<span class="ui-spinner"></span>`}<p>${esc(says[1])}</p></div>${demoRow([chip('processing','处理中','Processing'),chip('paid','已收到','Paid'),chip('failed','失败','Failed'),chip('expired',a.method==='card'?'手持机超时':'过期',a.method==='card'?'Timed out':'Expired'),chip('unknown','结果不明','Unknown')],'cashier-sim')}`;
    foot=btn({label:L('不收了，换一种','Cancel this payment'),action:'cashier-pay-cancel',size:'lg'});
  }else if(a.state==='processing'){
    body=`<div class="cashier-wait"><h2>${L('处理中，请稍候','Processing')}</h2><b class="cashier-big">${money(a.amount)}</b><span class="ui-spinner"></span><p>${L('顾客已经付款，正在等结果。不要再收一次。','Waiting for the result. Do not collect again.')}</p></div>${demoRow([chip('paid','已收到','Paid'),chip('failed','失败','Failed'),chip('unknown','结果不明','Unknown')],'cashier-sim')}`;
  }else if(a.state==='unknown'){
    body=resultView({tone:'warn',title:L('收款结果不明','Payment result unknown'),amount:a.amount,text:L('可能已经收到钱。查清楚之前不能再收，也不能取消结帐。','The money may have been taken. You cannot collect again or cancel until this is resolved.')})+(st.asked?banner({tone:'warn',text:L('还是没有结果，请稍后再查，或请主管到后台核对。','Still no result. Try again later or ask a supervisor to check.')}):'')+demoRow([chip('paid','查到已收','Found paid'),chip('failed','查到没收','Found unpaid'),chip('still','仍然不明','Still unknown')],'cashier-sim-query',st.answer);
    foot=btn({label:st.querying?L('查询中…','Checking…'):L('查询结果','Check result'),action:'cashier-pay-query',variant:'primary',size:'lg',loading:st.querying});
  }else{
    const expired=a.state==='expired';
    body=resultView({tone:'bad',title:expired?a.method==='card'?L('手持机没有回应','Handheld timed out'):L('已过期','Expired'):L('没有收到款','Payment failed'),amount:a.amount,text:expired?L('这次没有收钱，可以重新收。','Nothing was charged. You can try again.'):L('顾客那边没有扣款，可以再试或换一种方式。','The guest was not charged. Retry or use another method.')});
    foot=btn({label:L('换一种方式','Use another method'),action:'cashier-pay-clear',size:'lg'})+btn({label:L('再收一次','Try again'),action:'cashier-pay-again',variant:'primary',size:'lg'});
  }
  return wrap(`<section class="payment-section cashier-stack"><div class="checkout-title"><h3>${esc(name)}</h3>${a.share?tag(L(`第 ${a.share} 份`,`Share ${a.share}`)):''}</div>${body}</section>`,foot);
}

// —— C4 结果、小票、发票 ——
function finished(ctx,src,c,bill,wrap){
  const {L}=ctx,toTables=btn({label:src.unpaid?L('完成','Done'):L('回桌台','Back to tables'),action:'cashier-done',variant:'primary',size:'lg'}),back=btn({label:L('返回','Back'),action:'cashier-check-view',data:{view:'result'},size:'lg'});
  if(sceneOf(ROUTE)==='confirming')return wrap(resultView({tone:'warn',title:L('已收款，结帐确认中','Paid, confirming'),amount:ck.paidOf(c),text:L('钱已经收到，账单还在更新。请不要再收一次。','Payment received; the bill is updating. Do not collect again.'),actionsHtml:btn({label:L('重新查询','Check again'),action:'cashier-check-retry'})}));
  if(st.view==='receipt')return wrap(receipt(ctx,src,c,bill),back+btn({label:L('打印小票','Print receipt'),icon:'print',action:'cashier-receipt-print',variant:'primary',size:'lg',loading:st.print?.state==='printing'}));
  if(st.view==='invoice')return invoiceView(ctx,c,wrap,back);
  const change=c.payments.reduce((n,p)=>n+(p.change||0),0),pending=c.payments.some(p=>p.offline),inv=c.invoice;
  const right=`${st.print?printBanner(ctx):''}<section class="payment-section cashier-stack">${resultView({tone:'ok',title:pending?L('已收款 · 待同步','Paid · Not synced'):bill.due?L('已收款','Paid'):L('已结清，不用收钱','Settled at zero'),amount:bill.due,text:pending?L('现金已收，连线后自动上传。','Cash received. It uploads when back online.'):''})}${change?`<div class="checkout-due"><span>${L('找零','Change')}</span><b>${money(change)}</b></div>`:''}${c.payments.length?keyValues(c.payments.map(p=>[`${p.share?L(`第 ${p.share} 份 · `,`Share ${p.share} · `):''}${methodName(p.method,ctx)} · ${p.time}`,money(p.amount)])):''}</section>${src.unpaid?'':`<section class="benefits-section cashier-stack"><h3>${L('客人','Guests')}</h3>${chips({label:L('客人离开了吗','Have the guests left?'),action:'cashier-after',value:c.staying?'stay':'left',items:[{value:'left',label:L('已离开 · 桌台待清台','Left · Table to clean')},{value:'stay',label:L('还在用餐 · 标已付清','Still dining · Marked paid')}]})}</section>`}${inv?banner({tone:inv==='issued'?'ok':inv==='none'?'neutral':'warn',icon:'receipt',text:inv==='issued'?L('发票已开（演示）','Invoice issued (demo)'):inv==='none'?L('不开发票','No invoice'):L('发票待补资料','Invoice details missing')}):''}`;
  return wrap(right,btn({label:L('小票','Receipt'),icon:'print',action:'cashier-check-view',data:{view:'receipt'},size:'lg'})+btn({label:L('发票','Invoice'),icon:'receipt',action:'cashier-check-view',data:{view:'invoice'},size:'lg',disabled:!bill.due})+toTables);
}
function receipt(ctx,src,c,bill){
  const {L}=ctx,lines=billable(c.locked?c.lines:src.lines),names=discountNames(ctx,c.deal||dealOf(src)),paid=c.closed;
  return `${st.print?printBanner(ctx):''}<div class="cashier-paper">${receiptPaper({title:ctx.storeName(),sub:(paid?L('小票','Receipt'):L('预结单','Pre-bill'))+` · ${src.place}${c.no?' · '+c.no:''}`,rows:[...lines.map(l=>[`${nameOf(l,ctx)} ×${l.qty}${l.gift?L('（赠）',' (gift)'):''}`,money(lineAmount(l))]),'-',[L('菜品小计','Subtotal'),money(bill.sub)],[L('服务费','Service'),money(bill.service)],...bill.discounts.map(([k,v])=>[names[k],money(-v)]),[L('应收','Amount due'),money(bill.due),'strong'],...(paid?['-',...c.payments.map(p=>[methodName(p.method,ctx),money(p.amount)]),...c.payments.filter(p=>p.change).map(p=>[L('找零','Change'),money(p.change)])]:[])],foot:L('示例，不是正式凭证','Sample only. Not a valid receipt')})}</div>`;
}
const receiptView=(ctx,src,c,bill,wrap)=>wrap(receipt(ctx,src,c,bill),btn({label:L_(ctx,'返回账单','Back to bill'),action:'cashier-check-view',data:{view:'bill'},size:'lg'})+btn({label:L_(ctx,'打印预结单','Print pre-bill'),icon:'print',action:'cashier-prebill',variant:'primary',size:'lg',loading:st.print?.state==='printing'}));
const L_=(ctx,...x)=>ctx.L(...x);
function invoiceView(ctx,c,wrap,back){
  const {L}=ctx,type=st.invoice;
  return wrap(`<section class="benefits-section cashier-stack"><h3>${L('开发票','Invoice')}</h3>${chips({label:L('发票类型','Invoice type'),action:'cashier-invoice-type',value:type,items:[{value:'person',label:L('个人','Personal')},{value:'company',label:L('公司','Company')},{value:'none',label:L('不开发票','No invoice')}]})}<form id="cashier-invoice" data-form="cashier-invoice">${type==='none'?`<p>${L('小票上会注明没有开发票，之后可以在订单里补开。','You can still issue one later from the order.')}</p>`:formGrid(type==='company'?field({label:L('公司名称','Company name'),name:'title',required:false,placeholder:L('示例公司','Sample company')})+field({label:L('税号','Tax ID'),name:'tax',placeholder:'SAMPLE-0000',hint:L('没有的话先留空，标为待补','Leave blank to add later')}):field({label:L('抬头','Name'),name:'title',value:L('个人','Personal')}))}</form>${banner({tone:'neutral',text:L('演示：不会真的开发票，请不要填真实资料。','Demo only. Do not enter real details.')})}</section>`,back+btn({label:L('确定','Confirm'),variant:'primary',size:'lg',submit:true,form:'cashier-invoice'}));
}
const noteView=(ctx,src,c,bill,wrap)=>wrap(`<section class="benefits-section"><form id="cashier-note" data-form="cashier-note">${field({label:ctx.L('整单备注','Order note'),name:'note',type:'textarea',value:src.order.note||'',attrs:'maxlength="120"',placeholder:ctx.L('例如：先上凉菜','e.g. cold dishes first')})}</form></section>`,btn({label:ctx.L('返回账单','Back to bill'),action:'cashier-check-view',data:{view:'bill'},size:'lg'})+btn({label:ctx.L('保存备注','Save note'),variant:'primary',size:'lg',submit:true,form:'cashier-note'}));
const platformView=(ctx,src,c,bill,wrap)=>wrap(`<section class="benefits-section cashier-stack"><div class="checkout-title"><h3>${ctx.L('平台券','Platform voucher')}</h3>${soonTag(ctx)}</div><p>${ctx.L('平台验券还没接上，这里不会核销任何券。店里自己发的券，可以到「优惠活动与券核销」核销。','Platform validation is not connected; nothing is redeemed here. Store coupons can be redeemed under Offers & coupons.')}</p></section>`,btn({label:ctx.L('返回账单','Back to bill'),action:'cashier-check-view',data:{view:'bill'},size:'lg'})+btn({label:ctx.L('去券核销','Redeem coupons'),action:'page-open',data:{route:'cashier-promos',params:'{"tab":"redeem"}'},size:'lg'}));

// —— C5 分开付 ——
const planLines=c=>billable(c.lines).filter(l=>lineAmount(l)>0).map(l=>({id:l.id,qty:l.qty,amount:lineAmount(l),name:l.name,en:l.en}));
function planOf(c){const p=st.plan;return p.way==='even'?{way:'even',count:p.count}:p.way==='amount'?{way:'amount',amounts:p.amounts}:{way:'dishes',lines:planLines(c),picks:p.picks};}
function splitView_(ctx,src,c,bill,wrap,back,stage){
  const {L}=ctx,toBill=btn({label:L('返回账单','Back to bill'),action:'cashier-check-view',data:{view:'bill'},size:'lg'}),box=html=>`<section class="benefits-section cashier-stack"><div class="checkout-title"><h3>${L('分开付','Split payment')}</h3>${soonTag(ctx)}</div>${html}</section>`;
  if(c.attempt)return attemptView(ctx,src,c,wrap);
  if(sceneOf(ROUTE)==='splitoff')return wrap(box(stateView({kind:'denied',title:L('分开付尚未开放','Split payment is not open yet'),text:L('请回账单一次收清。','Go back and collect the whole bill.')})),toBill);
  if(!c.locked){
    const blocked=!src.lines.length||unsent(src.lines).length||src.lines.some(l=>l.voidPending);
    return wrap(box(stateView({icon:'lock',title:L('先开始收款，再分开付','Start payment before splitting'),text:blocked?L('还有菜没送厨或退菜待审，先回账单处理。','Some items are unsent or awaiting void review.'):L('开始收款会锁桌，不能再加菜。','Starting payment locks the table.'),actionsHtml:btn({label:L('开始收款并分开付','Start and split'),action:'cashier-check-start',data:{then:'split'},variant:'primary',disabled:!!blocked})})),toBill);
  }
  if(!c.split&&c.lines.some(l=>l.gift||l.splitFrom))return wrap(box(stateView({icon:'split',title:L('这张账单不能分开付','This bill cannot be split'),text:L('有赠送的菜，或拆过单。请一次收清，或用「只收一部分」。','It has complimentary or moved dishes. Collect in full, or use “Collect part”.')})),toBill);
  if(c.split){
    const shares=c.split.shares,done=shares.filter(s=>s.state==='paid').length,next=shares.find(s=>s.id===st.share&&s.state!=='paid')||shares.find(s=>s.state!=='paid');if(next)st.share=next.id;
    return wrap(`${st.flash?banner({tone:'ok',text:st.flash}):''}${box(`${splitShares({shares:shares.map(s=>({...s,method:s.method?methodName(s.method,ctx):''})),action:'cashier-share',selected:st.share,L})}${keyValues([[L('应收','Amount due'),money(c.bill.due)],[L(`已收 ${done} 份`,`${done} paid`),money(ck.paidOf(c))],[L('还要收','Left to pay'),money(ck.leftOf(c)),'strong']])}<div>${btn({label:L('取消分账，重新分','Undo split'),action:'cashier-unsplit',variant:'text',size:'sm',disabled:!ck.canUnsplit(c)})}</div>${done?`<small>${L('已经收过一份，不能取消分账。','One share is paid. The split cannot be undone.')}</small>`:''}`)}`,toBill+btn({label:L(`收第 ${next?.id} 份`,`Collect share ${next?.id}`)+' '+money(next?.amount||0),action:'cashier-share-pay',variant:'primary',size:'lg'}));
  }
  if(!ck.canSplit(c))return wrap(box(stateView({icon:'split',title:L('已经收过钱，不能再分','Already part paid'),text:L('请回账单，把剩下的收完。','Collect the remaining amount from the bill.')})),toBill);
  const p=st.plan,plan=planOf(c),left=ck.leftOf(c),problem=splitProblem(left,plan),amountsNow=splitAmounts(left,plan);
  const words={count:L('至少分成 2 份','At least 2 shares'),over:L('加起来超过还要收的','Total exceeds the amount left'),zero:L('每一份都要大于 0','Each share must be above 0'),empty:L('还有一份没选菜','A share has no dishes'),rest:L('有的菜只分了一部分，要分完','Some dishes are only partly assigned')};
  const even=()=>listRow({title:L('分成几份','Number of shares'),trail:stepper({value:p.count,min:2,max:SPLIT_MAX,action:'cashier-split-count',L})});
  const amount=()=>`${p.amounts.length?list(p.amounts.map((n,i)=>listRow({title:L(`第 ${i+1} 份`,`Share ${i+1}`),value:money(n),trail:btn({label:L('删除','Remove'),action:'cashier-split-del',data:{index:i},variant:'text',size:'sm'})}))):''}${amountDisplay({label:L(`第 ${p.amounts.length+1} 份的金额`,`Amount of share ${p.amounts.length+1}`),text:p.text})}${keypad({action:'cashier-split-key',L})}${btn({label:L('加这一份','Add share'),action:'cashier-split-add',disabled:!(toFen(p.text)>0)||p.amounts.reduce((a,b)=>a+b,0)+toFen(p.text)>=left})}<small>${L('剩下的自动成为最后一份。','The remainder becomes the last share.')}</small>`;
  const dishes=()=>`${chips({label:L('选一份','Choose a share'),action:'cashier-split-current',value:String(p.current),items:p.picks.map((_,i)=>({value:String(i),label:L(`第 ${i+1} 份`,`Share ${i+1}`)}))})}<div class="cashier-ops">${btn({label:L('加一份','Add share'),action:'cashier-split-count',data:{delta:1},size:'sm',disabled:p.picks.length>=SPLIT_MAX})}${btn({label:L('减一份','Remove share'),action:'cashier-split-count',data:{delta:-1},size:'sm',disabled:p.picks.length<=2})}</div>${list(plan.lines.map(l=>{const mine=p.picks[p.current][l.id]||0,taken=p.picks.reduce((n,x)=>n+(x[l.id]||0),0);return listRow({title:nameOf(l,ctx),sub:taken===l.qty?L('分完了','All assigned'):taken?L(`还剩 ${l.qty-taken} 份`,`${l.qty-taken} left`):L('没人选，大家平分','Shared by all'),trail:stepper({value:mine,max:mine+l.qty-taken,action:'cashier-split-pick',data:{id:l.id},label:nameOf(l,ctx),L})});}))}`;
  return wrap(box(`${segmentedControl({items:[['even',L('平均分','Evenly')],['dishes',L('按菜分','By dish')],['amount',L('按金额','By amount')]],value:p.way,action:'cashier-split-way',label:L('怎么分','How to split')})}${{even,amount,dishes}[p.way]()}${amountsNow.length?`<div class="cashier-preview"><h3>${L('每份约','Shares')}</h3>${splitShares({shares:amountsNow.map((n,i)=>({id:'p'+i,amount:n,state:'unpaid'})),action:'cashier-split-look',L})}</div>`:''}${problem?`<small class="cashier-bad" role="status">${words[problem]}</small>`:''}`),toBill+btn({label:L(`确定分成 ${amountsNow.length} 份`,`Split into ${amountsNow.length}`),action:'cashier-split-ok',variant:'primary',size:'lg',disabled:!!problem}));
}

// —— C2 抽屉 ——
function memberDrawer(ctx){
  const {L}=ctx,src=sourceOf(ctx,st.key),d=dealOf(src),q=st.q.trim().toLowerCase(),hits=members.filter(m=>!q||[m.name,m.en,m.phone.slice(-4),m.id].some(x=>x.toLowerCase().includes(q)));
  keepFocus(()=>ctx.drawer({title:L('选会员','Choose member'),body:`<div class="cashier-stack">${searchField({id:'cashier-member-q',value:st.q,label:L('姓名、手机末四位或会员号','Name, last 4 digits or member no.'),input:'cashier-member-q'})}${hits.length?list(hits.map(m=>listRow({icon:'user',title:nameOf(m,ctx),tags:tag(L(...m.level))+(m.active?'':tag(L('已停用','Disabled'),'bad')),sub:`${can('phone')?m.phone:L('无权看电话','Phone hidden')} · ${L('余额','Balance')} ${money(m.balance)}`,action:'cashier-member-pick',data:{id:m.id},selected:d.member===m.id,disabled:!m.active}))):stateView({icon:'user',title:L('找不到这位会员','No member found'),text:L('可以现在建一位，再回来结账。','Create one, then return to checkout.'),actionsHtml:can('memberEdit')?btn({label:L('新增会员','New member'),action:'page-open',data:{route:'cashier-members',params:JSON.stringify({new:'1'})},variant:'primary'}):''})}</div>`,footer:d.member?btn({label:L('不用会员','Remove member'),action:'cashier-member-pick',data:{id:''}}):''}));
}
function couponDrawer(ctx){
  const {L}=ctx,src=sourceOf(ctx,st.key),d=dealOf(src),sub=quote(src.lines).sub;
  ctx.drawer({title:L('选优惠券','Choose coupon'),body:`<div class="cashier-stack">${coupons.map(x=>couponCard({id:x.id,value:'−'+money(x.off),title:pickText(ctx,x),rule:x.min?L(`菜品满 ${money(x.min)}`,`Food over ${money(x.min)}`):L('不限金额','No minimum'),valid:L('有效到 ','Valid until ')+x.until,reason:couponReason(ctx,x,d,sub)},{L,selected:d.coupon===x.id,action:'cashier-coupon-pick'})).join('')}</div>`,footer:d.coupon?btn({label:L('不用券','Remove coupon'),action:'cashier-coupon-pick',data:{id:''}}):''});
}
function percentDrawer(ctx){
  const {L}=ctx,d=dealOf(sourceOf(ctx,st.key));
  ctx.drawer({title:L('整单折扣','Whole-bill discount'),body:`<div class="cashier-stack">${d.coupon?banner({tone:'warn',text:L('不能和优惠券一起用，请先取消券。','Cannot combine with a coupon. Remove it first.')}):''}${chips({label:L('折扣','Discount'),action:'cashier-percent-pick',value:String(d.percent),items:[['0','不打折','None'],['5','95折','5% off'],['10','9折','10% off'],['20','8折','20% off']].map(([v,a,b])=>({value:v,label:L(a,b),off:!!d.coupon&&v!=='0'}))})}<small>${L('收银要主管或店长授权。','Cashiers need a supervisor or manager to approve.')}</small></div>`});
}
function changed(ctx,src,d){saveDeal(src,d);ctx.closeDrawer();ctx.render();st.quoting=true;paint(ctx);const key=st.key;setTimeout(()=>{if(st.key!==key)return;st.quoting=false;repaint(ctx);},450);}

// —— 收到钱之后 ——
const bucketOf=m=>['storeqr','link'].includes(m)?'scan':m;
function paidUp(ctx,c,src,payment){
  const bucket=bucketOf(payment.method);shift.sales[bucket]=(shift.sales[bucket]||0)+payment.amount;
  if(payment.method==='cash')shift.cashIn+=payment.amount;if(payment.offline)shift.unsynced++;
  st.flash=ctx.L('已收 ','Received ')+money(payment.amount)+(payment.change?ctx.L(' · 找零 ',' · Change ')+money(payment.change):'');
  Object.assign(st,{text:'',part:'',editPart:false,method:'',ref:'',asked:false,answer:'still',share:''});
  if(ck.stageOf(c)==='settled')settle(ctx,c,src);else st.view=c.split?'split':'pay';
  st.jump=true;
}
function settle(ctx,c,src){
  c.guests=src.guests;shift.count++;addToToday(c.bill.due,src.guests,c.payments,bucketOf,now().slice(0,2));c.closed=true;c.deal={...dealOf(src)};st.view='result';const time=now(),id=nextNo('D1228-');
  orders.unshift({id,type:'dinein',place:src.place,placeEn:src.place,guests:src.guests,time,lines:c.lines.filter(l=>l.status!=='void').map(l=>({...l,refunded:0})),bill:c.bill,payments:c.payments.map(p=>({id:p.id,method:p.method,amount:p.amount,time:p.time})),refunds:[],invoice:'none',by:roles.find(r=>r[0]===demo.role).slice(1),done:true});c.order=id;
  const o=src.order,m=c.payments.length>1?'多种方式 / Mixed':c.payments[0]?methods.find(x=>x.id===c.payments[0].method).name+' / '+methods.find(x=>x.id===c.payments[0].method).en:'不用收钱 / No charge';
  const record={id,label:'本次账单',en:'This bill',amount:c.bill.due,method:m,time};c.staying=!src.unpaid&&(!!o.prepay||notServed(c.lines).length>0);
  if(src.unpaid||!ctx.settleTable)(o.paidRecords||(o.paidRecords=[])).push(record);
  c.records=[...(o.paidRecords||[]),...(o.paidRecords||[]).includes(record)?[]:[record]];
  if(src.unpaid)src.unpaid.state='paid';
  else{ctx.settleTable?.(src.key,{...record,staying:c.staying});seat(ctx,src,c);}
  deals.delete(src.key);ctx.render();
}
/** 付清后：还在坐 → 用餐中＋已付清，菜留着；离开 → 待清台。 */
function seat(ctx,src,c){
  Object.assign(src.table,{status:c.staying?'dining':'cleaning',paid:c.bill.due});
  Object.assign(ctx.data.orders[src.key],c.staying?{lines:c.lines.map(l=>({...l})),paid:true}:{lines:[],paid:false,prepay:false,member:false,coupon:false,activity:false,note:''});
}
const current=ctx=>{const src=sourceOf(ctx,st.key);return {src,c:checkOf(st.key)};};
/** 动作里抛出的规则错误翻成人话。 */
const why={unsent:['还有菜没送厨，先送厨或删掉','Send or remove unsent items first'],'void-pending':['有退菜待审，处理完才能收款','Resolve the pending void first'],pending:['上一笔还没有结果，不能再收','The last payment is still pending'],paid:['收过钱，不能直接取消','Already collected; refund first'],empty:['还没有菜品','No items'],amount:['金额不对','Invalid amount']};
const guard=fn=>async(el,ctx)=>{try{await fn(el,ctx);}catch(e){if(!why[e.message])throw e;ctx.toast(...why[e.message]);}};

export const checkoutActions={
  'cashier-checkout-open':(el,ctx)=>openCheckout(ctx,el.dataset.table,el.dataset.view||'bill'),
  'cashier-check-close'(_,ctx){const {src}=current(ctx);ctx.dismiss();if(src.unpaid)ctx.render();else ctx.openOrder(src.key);},
  'cashier-check-retry'(_,ctx){demo.scenes[ROUTE]='normal';paint(ctx);},
  'cashier-check-view'(el,ctx){st.print=null;to(ctx,el.dataset.view);},
  'cashier-go-returns'(_,ctx){ctx.go('front-returns',{table:st.key});},
  'cashier-check-send'(_,ctx){const {src}=current(ctx);sendLines(src.order,{online:ctx.online});ctx.render();paint(ctx);ctx.toast(ctx.online?'已送厨（演示）':'已排队，连线后送厨',ctx.online?'Sent to kitchen (demo)':'Queued for the kitchen');},
  'cashier-check-start':guard(async(el,ctx)=>{
    const {src,c}=current(ctx),waiting=notServed(src.lines);
    if(waiting.length&&!await ctx.confirm({title:ctx.L('还有菜没上','Some dishes are not served'),text:ctx.L(`${waiting.map(l=>l.name).join('、')} 还没上，会一起结账。不要的请先退菜。`,`${waiting.map(l=>l.en).join(', ')} will be billed too. Void unwanted dishes first.`),ok:ctx.L('仍要收款','Continue'),cancel:ctx.L('再等等','Wait')}))return;
    if(!isOpen()||c.locked)return;
    ck.lockCheck(c,{lines:src.lines,bill:billFor(c,src)});if(src.table)src.table.status='paying';
    if(ck.stageOf(c)==='settled')settle(ctx,c,src);else st.view=el.dataset.then||'pay';
    st.jump=true;ctx.render();paint(ctx);
  }),
  'cashier-check-cancel':guard(async(_,ctx)=>{
    const {src,c}=current(ctx);
    if(!await ctx.confirm({title:ctx.L('取消结帐？','Cancel checkout?'),text:ctx.L('结帐单会作废，桌台回到用餐中，可以再加菜。','The checkout is voided and the table returns to dining.'),ok:ctx.L('取消结帐','Cancel checkout'),cancel:ctx.L('不取消','Keep'),danger:true}))return;
    ck.cancelCheck(c);st.view='bill';paint(ctx);
    setTimeout(()=>{ck.reopenDone(c);if(src.table)src.table.status='dining';ctx.render();if(st.key===c.key)repaint(ctx);},1100);
  }),
  'cashier-prebill':(_,ctx)=>print(ctx,'prebill'),'cashier-receipt-print':(_,ctx)=>print(ctx,'receipt'),
  // 优惠
  'cashier-deal-member'(_,ctx){st.q='';memberDrawer(ctx);},'cashier-deal-coupon':(_,ctx)=>couponDrawer(ctx),'cashier-deal-percent':(_,ctx)=>percentDrawer(ctx),
  'cashier-deal-stored'(_,ctx){const {c}=current(ctx);st.method=st.method==='stored'?'':'stored';if(c.locked&&!c.split)st.view='pay';paint(ctx);},
  'cashier-deal-activity'(_,ctx){const {src}=current(ctx),d=dealOf(src),x=coupons.find(q=>q.id===d.coupon);if(!d.activity&&x?.alone)return ctx.toast('这张券不能和活动一起用','This coupon cannot be combined with activities');d.activity=d.activity?null:activities[0].id;changed(ctx,src,d);},
  'cashier-member-pick'(el,ctx){const {src}=current(ctx),d=dealOf(src);d.member=el.dataset.id||null;if(!d.member&&coupons.find(x=>x.id===d.coupon)?.member)d.coupon=null;if(!d.member&&st.method==='stored')st.method='';changed(ctx,src,d);},
  'cashier-coupon-pick'(el,ctx){const {src}=current(ctx),d=dealOf(src);d.coupon=!el.dataset.id||d.coupon===el.dataset.id?null:el.dataset.id;changed(ctx,src,d);},
  async 'cashier-percent-pick'(el,ctx){const {src}=current(ctx),d=dealOf(src),n=Number(el.dataset.value);let by='';if(n){ctx.closeDrawer();by=await approve(ctx,ctx.L(`整单减 ${n}%，要主管或店长授权。`,`${n}% off the whole bill needs approval.`));if(!by)return;}d.percent=n;d.by=by;changed(ctx,src,d);},
  // 收款
  'cashier-pay-method'(el,ctx){st.method=el.dataset.value;st.text='';paint(ctx);document.querySelector('.cashier-method')?.scrollIntoView({block:'nearest'});},
  'cashier-cash-key'(el,ctx){st.text=keypadPress(st.text,el.dataset.key);paint(ctx);},'cashier-cash-quick'(el,ctx){st.text=fenToInput(Number(el.dataset.value));paint(ctx);},
  'cashier-part'(el,ctx){const what=el.dataset.do;if(what==='all')st.part='';st.editPart=what==='edit';st.text='';paint(ctx);},'cashier-part-key'(el,ctx){st.part=keypadPress(st.part,el.dataset.key);paint(ctx);},
  'cashier-pay-go':guard(async(_,ctx)=>{
    const {src,c}=current(ctx),method=st.method,share=shareOf(c)?.id||null;let amount=askAmount(c);st.flash='';
    if(method==='stored'){
      const m=memberOf(dealOf(src));amount=storedPart(m.balance,amount);
      if(share&&amount<shareOf(c).amount)return ctx.toast('余额不够付这一份，请换一种方式','Balance does not cover this share');
      ck.startAttempt(c,{method,amount,share});const p=ck.finishAttempt(c,'paid',{time:now()});m.balance-=amount;memberLedger[m.id].push({id:p.id,type:'spend',amount:-amount,time:'12-28 '+now(),state:'done'});paidUp(ctx,c,src,p);return paint(ctx);
    }
    if(method==='cash'){const got=toFen(st.text),r=cashResult(got,amount);if(!r.ok)return;ck.startAttempt(c,{method,amount,share,offline:offlineMode(ctx)==='cash'});paidUp(ctx,c,src,ck.finishAttempt(c,'paid',{received:got,change:r.change,time:now()}));return paint(ctx);}
    if(method==='other'){const by=await approve(ctx,ctx.L(`登记一笔其他收款 ${money(amount)}`,`Record another tender of ${money(amount)}`));if(!by)return;ck.startAttempt(c,{method,amount,share});paidUp(ctx,c,src,ck.finishAttempt(c,'paid',{time:now()}));return paint(ctx);}
    ck.startAttempt(c,{method,amount,share});to(ctx,'pay');
  }),
  'cashier-sim':guard((el,ctx)=>{const {src,c}=current(ctx),r=el.dataset.value,p=ck.finishAttempt(c,r,{time:now()});if(p)paidUp(ctx,c,src,p);paint(ctx);}),
  'cashier-sim-query'(el,ctx){st.answer=el.dataset.value;paint(ctx);},
  'cashier-pay-query'(_,ctx){const {src,c}=current(ctx);st.querying=true;st.asked=false;paint(ctx);const key=st.key;setTimeout(()=>{if(st.key!==key||c.attempt?.state!=='unknown')return;st.querying=false;if(st.answer==='still')st.asked=true;else{const found=st.answer,p=ck.finishAttempt(c,found,{time:now()});if(p)paidUp(ctx,c,src,p);}repaint(ctx);},700);},
  'cashier-pay-cancel':guard((_,ctx)=>{ck.finishAttempt(current(ctx).c,'cancelled');paint(ctx);}),
  'cashier-pay-clear'(_,ctx){ck.clearAttempt(current(ctx).c);st.method='';paint(ctx);},
  'cashier-pay-again':guard((_,ctx)=>{const {c}=current(ctx),a=c.attempt;ck.clearAttempt(c);ck.startAttempt(c,a);paint(ctx);}),
  'cashier-after'(el,ctx){const {src,c}=current(ctx);c.staying=el.dataset.value==='stay';seat(ctx,src,c);ctx.render();paint(ctx);},
  'cashier-done'(_,ctx){const {src}=current(ctx);ctx.dismiss();if(src.unpaid)ctx.render();else ctx.openTables(src.key);},
  'cashier-invoice-type'(el,ctx){st.invoice=el.dataset.value;paint(ctx);},
  // 分开付
  'cashier-split-way'(el,ctx){st.plan.way=el.dataset.value;paint(ctx);},
  'cashier-split-count'(el,ctx){const p=st.plan,n=Number(el.dataset.delta);if(p.way==='even')p.count=Math.min(SPLIT_MAX,Math.max(2,p.count+n));else if(n>0)p.picks.push({});else if(p.picks.length>2){p.picks.pop();p.current=Math.min(p.current,p.picks.length-1);}paint(ctx);},
  'cashier-split-key'(el,ctx){st.plan.text=keypadPress(st.plan.text,el.dataset.key);paint(ctx);},
  'cashier-split-add'(_,ctx){st.plan.amounts.push(toFen(st.plan.text));st.plan.text='';paint(ctx);},'cashier-split-del'(el,ctx){st.plan.amounts.splice(Number(el.dataset.index),1);paint(ctx);},
  'cashier-split-current'(el,ctx){st.plan.current=Number(el.dataset.value);paint(ctx);},'cashier-split-look'(){},
  'cashier-split-pick'(el,ctx){const mine=st.plan.picks[st.plan.current],n=(mine[el.dataset.id]||0)+Number(el.dataset.delta);if(n>0)mine[el.dataset.id]=n;else delete mine[el.dataset.id];paint(ctx);},
  'cashier-split-ok'(_,ctx){const {c}=current(ctx);ck.startSplit(c,planOf(c));st.flash='';to(ctx,'split');},
  'cashier-share'(el,ctx){st.share=el.dataset.id;paint(ctx);},'cashier-share-pay'(_,ctx){st.flash='';st.method='';st.text='';to(ctx,'pay');},
  async 'cashier-unsplit'(_,ctx){if(!await ctx.confirm({title:ctx.L('取消分账？','Undo the split?'),text:ctx.L('可以重新选分法。','You can choose another way to split.'),ok:ctx.L('取消分账','Undo split'),cancel:ctx.L('不取消','Keep')}))return;ck.cancelSplit(current(ctx).c);st.share='';paint(ctx);}
};
function print(ctx,what){st.print={what,state:'printing'};paint(ctx);const mine=st.print;setTimeout(()=>{if(st.print!==mine)return;mine.state=sceneOf(ROUTE)==='printfail'?'failed':'done';repaint(ctx);},800);}
export const checkoutInputs={
  'cashier-member-q'(v,ctx){st.q=v;memberDrawer(ctx);},'cashier-tender'(v){st.tender=v;},
  'cashier-ref'(v,ctx){const had=!!st.ref.trim();st.ref=v;if(had!==!!v.trim())paint(ctx);}
};
export const checkoutForms={
  'cashier-note'(v,ctx){current(ctx).src.order.note=v.note.trim();ctx.render();to(ctx,'bill');ctx.toast('备注已保存','Note saved');},
  'cashier-invoice'(v,ctx){const {c}=current(ctx);c.invoice=st.invoice==='none'?'none':st.invoice==='company'&&!(v.title?.trim()&&v.tax?.trim())?'missing':'issued';const o=orders.find(x=>x.id===c.order);if(o)o.invoice=c.invoice;to(ctx,'result');}
};
/** 桌台的分开付进度，给 cashier-split 页用。 */
export const splitProgress=key=>{const c=checks.get(key);return c?.split?{done:c.split.shares.filter(s=>s.state==='paid').length,total:c.split.shares.length}:null;};
export const stageOfTable=key=>checks.has(key)?ck.stageOf(checks.get(key)):'open';
/** 没结的账单作废：收过钱或正在收的不行。 */
export function voidUnpaid(key){const c=checkOf(key);if(c.locked&&!ck.canCancel(c))return false;c.voided=true;return true;}
/** 客显跟着哪张账单走。 */
export const liveCheck=(ctx,key)=>{const src=sourceOf(ctx,key);if(!src)return null;const c=freshCheck(src);return {src,check:c,stage:ck.stageOf(c),bill:billFor(c,src),lines:c.locked?c.lines:src.lines};};
