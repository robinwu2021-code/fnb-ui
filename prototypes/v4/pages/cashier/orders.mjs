// C5 分开付入口、C6 餐饮订单、C7 退款与付款后退菜、C8 订单异常与没结的账单。
import {esc,money,btn,tag,banner,stateView,tabs,chips,listRow,list,card,splitView,billLines,billTotals,keyValues,steps,stepper,timeline,searchField,resultView,receiptPaper,field,amountDisplay,keypad,keypadPress,toFen,segmentedControl} from '../../components/index.mjs';
import {makePage,can,sceneOf,demo,approve,revealSide,now,nameOf,soonTag,roles,inLang,busyTables,paidAlready} from './common.mjs';
import {orders,openOrders,orderTypes,payState,findOrder,methodName,exceptions,exceptionKinds,unpaidChecks,shift,nextNo} from './data.mjs';
import {quote,refundable,refundForPicks,refundLegs,refundState,billable,lineAmount} from './calc.mjs';
import {openCheckout,stageOfTable,splitProgress,voidUnpaid,checkOf,liveCheck} from './checkout.mjs';
import {canCancel} from './check.mjs';

const placeOf=(o,ctx)=>ctx.L(o.place,o.placeEn||o.place);
const typeName=(type,ctx)=>{const t=orderTypes.find(x=>x[0]===type);return ctx.L(t[1],t[2]);};
const pair=(x,ctx)=>Array.isArray(x)?ctx.L(...x):x||'';
const myName=()=>roles.find(r=>r[0]===demo.role).slice(1);

// —— C5 分开付：选一张桌，进结账弹窗的分开付 ——
const split=makePage({route:'cashier-split',title:['分开付','Split payment'],entry:{place:'manage'},back:'tables',offline:['离线中，不能分开付；可以先看进度。','Offline. Splitting is unavailable; progress is view-only.'],
  states:[['off','尚未开放','Not open yet']],empty:['现在没有可以分开付的桌','No tables to split','桌台点了菜才会出现在这里。','Tables appear here once they have an order.'],
  enter(ctx){if(ctx.params.table&&ctx.data.orders[ctx.params.table]?.lines.length)setTimeout(()=>openCheckout(ctx,ctx.params.table,'split'));},
  body(ctx,{scene,offline}){
    const {L,data}=ctx,rows=busyTables(ctx);for(const t of rows)liveCheck(ctx,t.id);
    if(scene==='off')return card({body:stateView({kind:'denied',title:L('分开付尚未开放','Split payment is not open yet'),text:L('请回账单一次收清。','Collect the whole bill instead.')})});
    return `${banner({text:L('一张账单分几份收，桌单不变。正式版先关着，以后开放。','Collect one bill in several shares. Off in the current release.')})}${card({title:L('选一张桌','Choose a table'),extra:soonTag(ctx),body:list(rows.map(t=>{const p=splitProgress(t.id);return listRow({icon:'split',title:t.id+' · '+data.orders[t.id].guests+L(' 人',' guests'),sub:p?L(`分成 ${p.total} 份 · 已收 ${p.done} 份`,`${p.total} shares · ${p.done} paid`):stageOfTable(t.id)==='open'?L('还没开始收款','Payment not started'):L('已锁桌，可以分','Locked, ready to split'),value:money(ctx.billOf(t.id).due),action:'cashier-split-open',data:{id:t.id},chevron:true,disabled:offline});}))})}`;
  },
  actions:{'cashier-split-open'(el,ctx){openCheckout(ctx,el.dataset.id,'split');}}
});

// —— C6 订单 ——
const os={tab:'open',type:'all',q:'',id:''};
/** 进行中：桌上的单加上外带、外送；键就是桌号或单号。 */
function openList(ctx){
  const tables=busyTables(ctx,false).map(t=>{const o=ctx.data.orders[t.id],live=liveCheck(ctx,t.id);return {id:'#30'+t.id,table:t.id,type:ctx.tableState(t)==='prepaid'?'prepaid':'dinein',place:t.id,placeEn:t.id,guests:o.guests,time:now(t.minutes||0),lines:o.lines,bill:live.bill,payments:live.check.payments.length?live.check.payments:paidAlready(o)?[{id:'P-'+t.id,method:'scan',amount:live.bill.due,time:''}]:[],refunds:[],by:['林晓','Lin Xiao']};});
  for(const o of tables){const c=checkOf(o.table);if(c.locked){o.bill=c.bill;o.payments=c.payments;o.unsure=['unknown','processing'].includes(c.attempt?.state);}}
  return [...tables,...openOrders.filter(o=>!o.done)];
}
const stateTag=(o,ctx)=>{const [a,b,tone]=payState(o);return tag(ctx.L(a,b),tone);};
const ordersPage=makePage({route:'cashier-orders',title:['餐饮订单','Orders'],entry:[{place:'manage'},{place:'order-more',label:['餐饮订单','Orders']}],back:'manage',fill:true,
  states:[['partial','部分资料读不到','Partly unavailable'],['unsure','有一笔待确认','One unconfirmed'],['voided','有一笔已作废','One voided']],
  offline:['离线中，只看得到本机的订单，不能退款。','Offline. Only local orders are shown; refunds are unavailable.'],empty:['今天还没有订单','No orders today'],
  enter({params}){if(params.id){os.id=params.id;os.tab=orders.some(o=>o.id===params.id)?'done':'open';}},
  body(ctx,{scene,offline}){
    const {L}=ctx,open=openList(ctx),done=orders,q=os.q.trim().toLowerCase(),base=os.tab==='open'?open:done;
    const rows=base.filter(o=>(os.type==='all'||o.type===os.type)&&(!q||[o.id,o.place,o.placeEn].some(x=>x.toLowerCase().includes(q)))).map((o,i)=>os.tab==='done'&&i===1&&scene==='unsure'?{...o,unsure:true}:os.tab==='done'&&i===1&&scene==='voided'?{...o,voided:true}:o);
    const hit=rows.find(o=>o.id===os.id||o.table&&o.table===os.id)||rows[0];
    const main=`<div class="cashier-stack">${tabs({label:L('订单','Orders'),action:'cashier-orders-tab',value:os.tab,items:[['open',L('进行中','In progress'),open.length],['done',L('今天已完成','Done today'),done.length]]})}${searchField({id:'cashier-orders-q',input:'cashier-orders-q',value:os.q,label:L('桌号或单号','Table or order no.')})}${chips({label:L('类型','Type'),action:'cashier-orders-type',value:os.type,items:[{value:'all',label:L('全部','All')},...orderTypes.map(([v,a,b])=>({value:v,label:L(a,b),count:base.filter(o=>o.type===v).length}))]})}${scene==='partial'?banner({tone:'warn',text:L('外送订单没读到，其他的可以先看。','Delivery orders could not be loaded. Others are shown.'),actionHtml:btn({label:L('重试','Retry'),action:'cashier-retry',variant:'text',size:'sm'})}):''}${card({flush:true,body:rows.length?list(rows.filter(o=>scene!=='partial'||o.type!=='delivery').map(o=>listRow({title:placeOf(o,ctx),tags:tag(typeName(o.type,ctx))+stateTag(o,ctx),sub:`${o.id} · ${o.time} · ${billable(o.lines).reduce((n,l)=>n+l.qty,0)} ${L('份','items')}`,value:money(o.bill.due),action:'cashier-orders-pick',data:{id:o.id},selected:hit?.id===o.id}))):stateView({title:L('没有找到订单','No orders found'),text:L('换个桌号、单号或类型试试。','Try another table, number or type.')})})}</div>`;
    if(!hit)return splitView({main,side:stateView({title:L('选一张单看明细','Choose an order')}),label:L('订单详情','Order details')});
    const paid=hit.payments.reduce((n,p)=>n+p.amount,0),names={member:L('会员','Member'),coupon:L('优惠券','Coupon'),activity:L('活动','Activity'),percent:L('整单折扣','Discount')};
    const events=[...hit.payments.map(p=>({title:L('收款 ','Paid ')+money(p.amount)+' · '+methodName(p.method,ctx),time:p.time,tone:'ok'})),...hit.refunds.map(r=>({title:L('退款 ','Refund ')+money(r.amount)+' · '+refundWord(r.state,ctx)[0],time:r.time,sub:pair(r.reason,ctx)+' · '+pair(r.by,ctx),tone:r.state==='failed'?'bad':r.state==='done'?'ok':'warn'}))];
    const side=`<div class="cashier-stack"><div class="cashier-between"><h2>${esc(placeOf(hit,ctx))}</h2><span>${tag(typeName(hit.type,ctx))} ${stateTag(hit,ctx)}</span></div><small>${esc(hit.id)} · ${hit.guests} ${L('人','guests')} · ${L('经手','By')} ${esc(pair(hit.by,ctx))}</small>${billLines({lines:inLang(ctx,hit.lines),L})}${hit.lines.some(l=>l.refunded)?`<small>${L('已退：','Refunded: ')}${esc(hit.lines.filter(l=>l.refunded).map(l=>`${nameOf(l,ctx)} ×${l.refunded}`).join('、'))}</small>`:''}${billTotals({subtotal:hit.bill.sub,fees:[[L('服务费','Service'),hit.bill.service]],discounts:hit.bill.discounts.map(([k,v])=>[names[k],v]),due:hit.bill.due,paid:paid&&paid<hit.bill.due?paid:0,L})}${events.length?`<h3>${L('收退款纪录','Payments')}</h3>${timeline(events)}`:''}</div>`;
    const foot=os.tab==='open'?(hit.table&&paidAlready(ctx.data.orders[hit.table])?btn({label:L('退款','Refund'),action:'page-open',data:{route:'cashier-refund',params:JSON.stringify({table:hit.table})},variant:'primary',size:'lg',disabled:offline}):hit.table?btn({label:L('收款','Collect'),action:'cashier-checkout-open',data:{table:hit.table},variant:'primary',size:'lg'}):hit.payments.length?btn({label:L('平台已付','Paid on platform'),disabled:true,size:'lg'}):btn({label:L('收款','Collect'),action:'cashier-orders-takeout',data:{id:hit.id},variant:'primary',size:'lg'})):btn({label:L('小票','Receipt'),icon:'print',action:'cashier-orders-receipt',data:{id:hit.id},size:'lg'})+btn({label:L('退款','Refund'),action:'cashier-orders-refund',data:{id:hit.id},variant:'primary',size:'lg',disabled:offline||hit.voided||hit.unsure||!refundable(hit),title:!refundable(hit)?L('已经退完','Fully refunded'):''});
    return splitView({main,side,sideFoot:foot,label:L('订单详情','Order details')});
  },
  actions:{
    'cashier-orders-tab'(el,ctx){os.tab=el.dataset.value;os.id='';ctx.render();},'cashier-orders-type'(el,ctx){os.type=el.dataset.value;os.id='';ctx.render();},
    'cashier-orders-pick'(el,ctx){os.id=el.dataset.id;ctx.render();revealSide();},
    'cashier-orders-refund':(el,ctx)=>ctx.go('cashier-refund',{order:el.dataset.id}),
    'cashier-orders-takeout':(_,ctx)=>ctx.go('front-takeout'),
    'cashier-orders-receipt'(el,ctx){const o=findOrder(el.dataset.id),{L}=ctx;ctx.drawer({title:L('小票','Receipt'),body:`<div class="cashier-paper">${receiptPaper({title:ctx.storeName(),sub:`${placeOf(o,ctx)} · ${o.id}`,rows:[...o.lines.map(l=>[`${nameOf(l,ctx)} ×${l.qty}`,money(lineAmount(l))]),'-',[L('应收','Amount due'),money(o.bill.due),'strong'],...o.payments.map(p=>[methodName(p.method,ctx),money(p.amount)]),...o.refunds.filter(r=>r.state==='done').map(r=>[L('已退','Refunded'),money(-r.amount)])],foot:L('补印 · 示例，不是正式凭证','Reprint · Sample only')})}</div>`,footer:btn({label:L('补印','Reprint'),icon:'print',action:'cashier-orders-print',variant:'primary'})});},
    'cashier-orders-print'(_,ctx){ctx.closeDrawer();ctx.toast('已送到打印机（演示）','Sent to printer (demo)');}
  },
  inputs:{'cashier-orders-q'(v,ctx){os.q=v;os.id='';ctx.render();}}
});

// —— C7 退款 ——
const refundWords={waiting:['等同意','Awaiting approval','warn'],processing:['退款中','Processing','info'],done:['已退','Refunded','ok'],failed:['失败','Failed','bad'],partial:['部分成功','Partly refunded','warn'],unknown:['结果不明','Unknown','warn'],rejected:['已驳回','Rejected','neutral']};
const refundWord=(state,ctx)=>{const w=refundWords[state];return [ctx.L(w[0],w[1]),w[2]];};
const reasons=[['quality','菜品有问题','Dish quality'],['missing','少上菜','Missing item'],['wrong','上错菜','Wrong item'],['mistake','收错钱','Charged wrongly'],['other','其他','Other']];
const outcomes=[['done','都退成功','All refunded'],['processing','退款中','Processing'],['partial','一笔失败','One failed'],['failed','都失败','All failed'],['unknown','结果不明','Unknown']];
let rf={};const resetRefund=order=>{rf={order,step:0,by:'dish',picks:{},text:'',reason:'',record:null,outcome:'done'};};resetRefund('');
const refundAmount=o=>rf.by==='dish'?refundForPicks(o,rf.picks):toFen(rf.text)||0;
const allRefunds=()=>orders.flatMap(o=>o.refunds.map(r=>({...r,place:o.place,placeEn:o.placeEn,ref:r})));
/** 要退哪张单：先看单号；只给桌号时找这桌最近一张，付清还在坐的桌就从桌单补一张出来。 */
function wantedOrder(ctx){
  const {order='',table=''}=ctx.params;if(order&&findOrder(order))return order;
  const o=table&&ctx.data.orders[table];if(!o)return '';
  const mine=orders.find(x=>x.place===table&&(x.live===o||!paidAlready(o)));if(mine)return mine.id;
  if(!paidAlready(o))return '';
  const paid=orders.find(x=>x.id===checkOf(table).order)||{...openList(ctx).find(x=>x.table===table),id:order||'D1228-'+table};
  paid.live=o;paid.done=true;if(!orders.includes(paid)){paid.lines=paid.lines.filter(l=>l.status!=='void').map(l=>({...l,refunded:0}));orders.unshift(paid);}
  return paid.id;
}
const refundPage=makePage({route:'cashier-refund',title:['退款与退菜','Refunds'],entry:{place:'manage'},back:'manage',fill:true,offline:'block',
  states:[['waiting','有一笔等同意','One awaiting approval']],empty:['没有可以退款的订单','Nothing to refund','付过款的订单才能退。','Only paid orders can be refunded.'],
  enter(ctx){resetRefund(wantedOrder(ctx));},
  body(ctx){
    const {L}=ctx,want=wantedOrder(ctx);if(want!==rf.order&&!rf.record)resetRefund(want);
    const o=findOrder(rf.order);
    if(!o)return refundHome(ctx);
    const left=refundable(o),amount=refundAmount(o),over=amount>left,legs=!over&&amount?refundLegs(o,amount):null;
    const head=steps({items:[L('选菜或金额','Items'),L('原因与确认','Confirm'),L('结果','Result')],current:rf.step});
    const legRows=list=>keyValues(list.map(l=>[l.method==='cash'?L('退现金给顾客','Cash back to guest'):methodName(l.method,ctx)+L(' · 原路退',' · Original method'),money(l.amount)]));
    if(rf.step===2)return refundResult(ctx,o,head,legRows);
    const items=o.lines.filter(l=>lineAmount(l)>0);
    const pick=rf.step===0?`${segmentedControl({items:[['dish',L('按菜退','By dish')],['amount',L('按金额退','By amount')]],value:rf.by,action:'cashier-refund-by',label:L('怎么退','Refund by')})}${rf.by==='dish'?list(items.map(l=>listRow({title:nameOf(l,ctx),tags:l.refunded?tag(L(`已退 ${l.refunded}`,`${l.refunded} refunded`)):'',sub:`${money(l.unit)} × ${l.qty}`,trail:stepper({value:rf.picks[l.id]||0,max:l.qty-(l.refunded||0),action:'cashier-refund-pick',data:{id:l.id},label:nameOf(l,ctx),L})}))):`<div class="cashier-narrow">${amountDisplay({label:L('退多少','Refund amount'),text:rf.text,tone:over?'bad':''})}${over?`<small class="cashier-bad" role="alert">${L(`最多能退 ${money(left)}`,`Up to ${money(left)}`)}</small>`:''}${keypad({action:'cashier-refund-key',L})}</div>`}`
      :`<h3>${L('为什么退','Reason')}</h3>${chips({label:L('原因','Reason'),action:'cashier-refund-reason',value:rf.reason,items:reasons.map(([v,a,b])=>({value:v,label:L(a,b)}))})}${rf.by==='dish'?`<h3>${L('退这些菜','Items')}</h3>${list(items.filter(l=>rf.picks[l.id]).map(l=>listRow({title:nameOf(l,ctx),value:'×'+rf.picks[l.id]})))}`:''}${banner({tone:'neutral',text:can('approve')?L('你可以直接退款。','You can refund directly.'):L('退款要主管或店长授权；他们不在时可以先送出申请。','A supervisor or manager must approve. You can submit a request if they are away.')})}<h3>${L('演示：这次的结果','Demo: outcome')}</h3>${chips({label:L('演示结果','Demo outcome'),action:'cashier-refund-outcome',value:rf.outcome,items:outcomes.map(([v,a,b])=>({value:v,label:L(a,b)}))})}`;
    const side=`<div class="cashier-stack"><div class="cashier-between"><h2>${esc(placeOf(o,ctx))}</h2>${stateTag(o,ctx)}</div><small>${esc(o.id)} · ${o.time}</small>${keyValues([[L('已收','Paid'),money(o.payments.reduce((n,p)=>n+p.amount,0))],[L('还能退','Refundable'),money(left)],[L('这次退','This refund'),money(over?0:amount),'total']])}${legs?`<h3>${L('怎么退回去','How it is returned')}</h3>${legRows(legs)}<small>${L('先退电子付款，再退现金。优惠和服务费按菜价摊，所以可能和菜单价不同。','Electronic payments first, then cash. Offers and service are shared across dishes, so amounts may differ from menu prices.')}</small>`:''}</div>`;
    const foot=rf.step===0?btn({label:L('下一步','Next'),action:'cashier-refund-step',data:{to:1},variant:'primary',size:'lg',disabled:!legs}):btn({label:L('上一步','Back'),action:'cashier-refund-step',data:{to:0},size:'lg'})+(can('approve')?'':btn({label:L('送出申请','Request'),action:'cashier-refund-ask',size:'lg',disabled:!rf.reason||!legs}))+btn({label:L('确认退款','Refund'),action:'cashier-refund-ok',variant:'primary',size:'lg',disabled:!rf.reason||!legs});
    return splitView({main:card({body:`<div class="cashier-stack">${head}${left?pick:stateView({title:L('这张单已经退完','Fully refunded')})}</div>`}),side,sideFoot:foot,label:L('退款金额','Refund amount')});
  },
  actions:{
    'cashier-refund-open'(el,ctx){resetRefund(el.dataset.id);ctx.go('cashier-refund',{order:el.dataset.id});},
    'cashier-refund-by'(el,ctx){rf.by=el.dataset.value;ctx.render();},'cashier-refund-key'(el,ctx){rf.text=keypadPress(rf.text,el.dataset.key);ctx.render();},
    'cashier-refund-pick'(el,ctx){rf.picks[el.dataset.id]=(rf.picks[el.dataset.id]||0)+Number(el.dataset.delta);ctx.render();},
    'cashier-refund-step'(el,ctx){rf.step=Number(el.dataset.to);ctx.render();},'cashier-refund-reason'(el,ctx){rf.reason=el.dataset.value;ctx.render();},'cashier-refund-outcome'(el,ctx){rf.outcome=el.dataset.value;ctx.render();},
    'cashier-refund-ask'(_,ctx){makeRefund(ctx,'waiting','');},
    async 'cashier-refund-ok'(_,ctx){const o=findOrder(rf.order),who=await approve(ctx,ctx.L(`退款 ${money(refundAmount(o))}，要授权。`,`Refund of ${money(refundAmount(o))} needs approval.`));if(who)makeRefund(ctx,rf.outcome,who);},
    async 'cashier-refund-approve'(_,ctx){const who=await approve(ctx,ctx.L('同意这笔退款','Approve this refund'));if(who)applyOutcome(ctx,rf.outcome==='waiting'?'done':rf.outcome,who);},
    'cashier-refund-reject'(_,ctx){rf.record.state='rejected';ctx.render();},
    'cashier-refund-sim'(el,ctx){applyOutcome(ctx,el.dataset.value);},
    'cashier-refund-record'(el,ctx){const o=orders.find(x=>x.refunds.some(r=>r.id===el.dataset.id));resetRefund(o.id);rf.record=o.refunds.find(r=>r.id===el.dataset.id);rf.step=2;ctx.render();},
    'cashier-refund-home'(_,ctx){resetRefund('');ctx.go('cashier-refund');}
  }
});
function refundHome(ctx){
  const {L}=ctx,done=allRefunds(),paid=orders.filter(o=>refundable(o)>0);
  if(sceneOf('cashier-refund')==='waiting')done.unshift({id:'R1228-0003',place:'C01',placeEn:'C01',amount:2730,time:'12:52',state:'waiting',reason:['上错菜','Wrong item'],by:['林晓','Lin Xiao'],demo:true});
  return `<div class="cashier-cols">${card({title:L('选一张单退款','Choose an order'),body:list(paid.map(o=>listRow({title:placeOf(o,ctx),tags:stateTag(o,ctx),sub:`${o.id} · ${o.time}`,value:money(refundable(o)),action:'cashier-refund-open',data:{id:o.id},chevron:true})))})}${card({title:L('退款纪录','Refund records'),body:done.length?list(done.map(r=>{const [w,tone]=refundWord(r.state,ctx);return listRow({title:`${ctx.L(r.place,r.placeEn)} · ${money(r.amount)}`,tags:tag(w,tone),sub:`${r.id} · ${r.time} · ${pair(r.reason,ctx)}`,action:r.demo?'':'cashier-refund-record',data:{id:r.id},chevron:!r.demo});})):stateView({title:L('还没有退款','No refunds yet')})})}</div>`;
}
function makeRefund(ctx,outcome,who){
  const o=findOrder(rf.order),amount=refundAmount(o),legs=refundLegs(o,amount);if(!legs)return;
  rf.record={id:nextNo('R1228-'),order:o.id,amount,time:now(),reason:reasons.find(r=>r[0]===rf.reason).slice(1),by:who||myName(),state:'waiting',legs:legs.map(l=>({...l,state:'waiting'})),picks:rf.by==='dish'?{...rf.picks}:{}};
  o.refunds.push(rf.record);rf.step=2;
  if(outcome==='waiting')return ctx.render();applyOutcome(ctx,outcome,who);
}
/** 现金由店员当场交给顾客，电子付款看结果。菜的已退份数和钱箱只在真的退成时记一次。 */
function applyOutcome(ctx,outcome,who=''){
  const r=rf.record,o=findOrder(r.order);if(who)r.by=who;
  const open=r.legs.filter(l=>l.state!=='done');
  open.forEach((l,i)=>{l.state=outcome==='partial'?(r.legs.length>1?(i?'done':'failed'):'failed'):outcome;if(l.state==='done'&&l.method==='cash')shift.cashRefund+=l.amount;});
  r.state=refundState(r.legs);
  if(!r.counted&&['done','partial'].includes(r.state)){r.counted=true;for(const l of o.lines)if(r.picks[l.id])l.refunded=(l.refunded||0)+r.picks[l.id];}
  ctx.render();
}
function refundResult(ctx,o,head,legRows){
  const {L}=ctx,r=rf.record,[word,tone]=refundWord(r.state,ctx);
  const text={waiting:L('申请已送出，主管或店长同意后才会退钱。','Request sent. Money is returned once approved.'),processing:L('银行处理中，通常几分钟内有结果。不要再退一次。','The bank is processing it. Do not refund again.'),done:r.legs.some(l=>l.method==='cash')?L('请把现金交给顾客。','Hand the cash to the guest.'):L('已原路退回，到账时间看付款方。','Returned to the original method.'),failed:L('钱没有退出去，可以再试。','Nothing was returned. You can try again.'),partial:L('有一笔没退成，请单独处理。','One part failed. Handle it separately.'),unknown:L('可能已经退了。查清楚之前不要再退，这笔金额先占住。','It may have gone through. Do not refund again until resolved.'),rejected:L('主管没有同意，没有退钱。','Not approved. Nothing was returned.')}[r.state];
  const wordsRow=r.legs.map(l=>{const [w,t]=refundWord(l.state==='rejected'?'rejected':r.state==='rejected'?'rejected':l.state,ctx);return listRow({icon:l.method==='cash'?'cash':'card',title:l.method==='cash'?L('退现金','Cash'):methodName(l.method,ctx),tags:tag(w,t),value:money(l.amount)});});
  const sim=(items)=>`<div class="cashier-sim"><small>${L('演示：再查一次得到','Demo: next check returns')}</small>${chips({label:L('演示结果','Demo outcome'),action:'cashier-refund-sim',value:'',items})}</div>`;
  const actions=r.state==='waiting'?btn({label:L('驳回','Reject'),action:'cashier-refund-reject'})+btn({label:L('主管同意','Approve'),action:'cashier-refund-approve',variant:'primary'}):['failed','partial'].includes(r.state)?btn({label:L('没退成的再退一次','Retry failed part'),action:'cashier-refund-sim',data:{value:'done'},variant:'primary'}):'';
  return splitView({main:card({body:`<div class="cashier-stack">${head}${resultView({tone:tone==='ok'?'ok':tone==='bad'?'bad':'warn',title:word,amount:r.amount,text,actionsHtml:actions})}${['processing','unknown'].includes(r.state)?sim([{value:'done',label:L('已退','Refunded')},{value:'failed',label:L('没退','Not refunded')}]):''}</div>`}),
    side:`<div class="cashier-stack"><h2>${esc(placeOf(o,ctx))}</h2><small>${esc(r.id)} · ${esc(o.id)}</small>${list(wordsRow)}${keyValues([[L('原因','Reason'),pair(r.reason,ctx)],[L('经手','By'),pair(r.by,ctx)],[L('还能退','Refundable'),money(refundable(o))]])}</div>`,
    sideFoot:btn({label:L('退款纪录','All refunds'),action:'cashier-refund-home',size:'lg'})+btn({label:L('看订单','View order'),action:'page-open',data:{route:'cashier-orders',params:JSON.stringify({id:o.id})},variant:'primary',size:'lg'}),label:L('退款进度','Refund progress')});
}

// —— C8 异常与没结的账单 ——
const ex={tab:'issues',id:'',busy:''};
const exActions={send:['补送厨房','Send to kitchen','已补送厨房','Sent to kitchen'],cooked:['厨房已在做','Already cooking','已记为在做','Marked as cooking'],ret:['整单退菜','Void all','已转退菜申请','Sent for void review'],retry:['再退一次','Refund again','已重新送出退款','Refund sent again'],close:['结束','Close','已结束','Closed']};
const exSay={send:['厨房会收到这张单并开始做。已经在做的话不要补送。','The kitchen will receive it and start. Do not resend if it is already cooking.'],cooked:['之后不会再把这张单送到厨房。','It will not be sent to the kitchen again.'],ret:['会建立一笔退菜申请，同意后才退钱。','Creates a void request. Money is returned after approval.'],retry:['会重新建立这道菜的退款申请。','Creates a new refund request for this dish.'],close:['结束后不会再提醒，也不会自动退钱。','No more reminders and no automatic refund.']};
const exFor={kitchen:['send','cooked','ret'],shortage:['retry','close'],elsewhere:['close'],preorder:['send','cooked','ret'],other:['close']};
const exceptionsPage=makePage({route:'cashier-exceptions',title:['订单异常','Order issues'],entry:[{place:'manage'},{place:'messages',label:['订单异常','Order issues']}],back:'manage',fill:true,
  offline:['离线中，只能看，不能处理。','Offline. View only.'],empty:['没有要处理的异常','Nothing to handle','有新的会在消息里提醒。','New issues appear in the inbox.'],
  enter({params}){ex.tab=params.tab==='unpaid'?'unpaid':'issues';ex.id=params.id||'';},
  body(ctx,{offline}){
    const {L}=ctx,todo=exceptions.filter(e=>!e.done),unpaid=unpaidChecks.filter(u=>u.state==='open'),done=[...exceptions.filter(e=>e.done),...unpaidChecks.filter(u=>u.state!=='open')];
    const lists={issues:todo,unpaid,done},rows=lists[ex.tab],hit=rows.find(x=>x.id===ex.id)||rows[0];
    const row=x=>x.kind?listRow({icon:'alert',title:`${L(...exceptionKinds[x.kind])} · ${placeOf(x,ctx)}`,tags:x.done?tag(L(...x.done),'ok'):'',sub:x.time+' · '+x.lines.map(l=>nameOf(l,ctx)+' ×'+l.qty).join('、'),action:'cashier-ex-pick',data:{id:x.id},selected:hit?.id===x.id}):listRow({icon:'receipt',title:`${x.place} · ${x.guests} ${L('人','guests')}`,tags:tag(...(x.state==='open'?[L('待补收','Unsettled'),'warn']:x.state==='paid'?[L('已补收','Collected'),'ok']:[L('已作废','Voided')])),sub:`${x.id} · ${x.date} ${x.time}`,value:money(quote(x.lines).due),action:'cashier-ex-pick',data:{id:x.id},selected:hit?.id===x.id});
    const main=`<div class="cashier-stack">${tabs({label:L('订单异常','Order issues'),action:'cashier-ex-tab',value:ex.tab,items:[['issues',L('异常','Issues'),todo.length],['unpaid',L('没结的账单','Unsettled bills'),unpaid.length],['done',L('已处理','Done'),done.length]]})}${card({flush:true,body:rows.length?list(rows.map(row)):stateView({title:ex.tab==='unpaid'?L('没有客人走了还没结的账单','No unsettled bills'):ex.tab==='done'?L('还没有处理过的','Nothing handled yet'):L('都处理好了','All clear')})})}</div>`;
    if(!hit)return splitView({main,side:stateView({title:L('没有要看的','Nothing selected')})});
    if(hit.kind){
      const k=exceptionKinds[hit.kind],busy=ex.busy===hit.id;
      return splitView({main,label:L('异常详情','Issue details'),side:`<div class="cashier-stack"><h2>${L(k[0],k[1])}</h2><small>${esc(placeOf(hit,ctx))} · ${hit.time}${hit.order?' · '+hit.order:''}</small>${hit.done?banner({tone:'ok',text:L(...hit.done)+' · '+hit.doneAt}):banner({tone:'warn',text:L(k[2],k[3])})}${billLines({lines:inLang(ctx,hit.lines),L})}${hit.order?btn({label:L('看订单','View order'),action:'page-open',data:{route:'cashier-orders',params:JSON.stringify({id:hit.order})},variant:'text',size:'sm'}):''}${busy?`<p role="status">${L('处理中…','Working…')}</p>`:''}</div>`,
        sideFoot:hit.done?'':exFor[hit.kind].map((a,i)=>btn({label:L(...exActions[a]),action:'cashier-ex-do',data:{do:a,id:hit.id},variant:i?'':'primary',disabled:offline||busy||!can('handle')})).join('')});
    }
    const total=quote(hit.lines),c=checkOf(hit.id),locked=c.locked&&!canCancel(c);
    return splitView({main,label:L('账单详情','Bill details'),side:`<div class="cashier-stack"><div class="cashier-between"><h2>${esc(hit.place)}</h2><small>${esc(hit.id)}</small></div>${hit.state==='open'?banner({tone:'warn',text:L('客人已离开、桌子已空出来，这张账单还没结。收得到钱就补收，确定收不到才作废。','The guests left and the table is free, but the bill is unsettled. Collect if possible; void only if not.')}):banner({tone:'ok',text:hit.state==='paid'?L('已补收','Collected'):L('已作废：','Voided: ')+(hit.reason||'')})}${billLines({lines:inLang(ctx,hit.lines),L})}${billTotals({subtotal:total.sub,fees:[[L('服务费','Service'),total.service]],due:total.due,estimated:hit.state==='open',L})}${locked?`<small>${L('正在结帐或收过钱，不能作废。','In checkout or part paid; it cannot be voided.')}</small>`:''}</div>`,
      sideFoot:hit.state==='open'?btn({label:L('作废账单','Void bill'),variant:'danger',size:'lg',action:'cashier-ex-void',data:{id:hit.id},disabled:offline||locked})+btn({label:L('补收','Collect'),variant:'primary',size:'lg',action:'cashier-checkout-open',data:{table:hit.id},disabled:offline}):''});
  },
  actions:{
    'cashier-ex-tab'(el,ctx){ex.tab=el.dataset.value;ex.id='';ctx.render();},'cashier-ex-pick'(el,ctx){ex.id=el.dataset.id;ctx.render();revealSide();},
    async 'cashier-ex-do'(el,ctx){
      const x=exceptions.find(e=>e.id===el.dataset.id),a=exActions[el.dataset.do],{L}=ctx;
      if(!await ctx.confirm({title:L(a[0],a[1])+L('？','?'),text:L(...exSay[el.dataset.do]),ok:L(a[0],a[1]),danger:el.dataset.do==='ret'}))return;
      ex.busy=x.id;ctx.render();setTimeout(()=>{ex.busy='';x.done=[a[2],a[3]];x.doneAt=now();ex.id='';ctx.toast(a[2],a[3]);ctx.render();},700);
    },
    'cashier-ex-void'(el,ctx){const {L}=ctx;ctx.drawer({title:L('作废这张账单？','Void this bill?'),body:`<form id="cashier-void" data-form="cashier-ex-void"><div class="cashier-stack"><p>${L('作废后不能恢复，也不能再收款。','This cannot be undone and the bill can no longer be collected.')}</p><input type="hidden" name="id" value="${esc(el.dataset.id)}">${field({label:L('原因','Reason'),name:'reason',type:'select',options:[['left',L('没付钱就离开','Left without paying')],['nocontact',L('联络不上客人','Cannot reach the guest')],['mistake',L('开错单','Opened by mistake')]]})}</div></form>`,footer:btn({label:L('下一步','Next'),submit:true,form:'cashier-void',variant:'danger'})});}
  },
  forms:{async 'cashier-ex-void'(v,ctx){
    const u=unpaidChecks.find(x=>x.id===v.id),{L}=ctx,due=quote(u.lines).due;ctx.closeDrawer();
    if(!await ctx.confirm({title:L('还有钱没收，确定不收了？','Money is still owed. Give up?'),text:L(`${money(due)} 会记在操作纪录。`,`${money(due)} will be logged.`),ok:L('不收了，作废','Void it'),danger:true}))return;
    const who=await approve(ctx,L(`作废账单 ${u.id}`,`Void bill ${u.id}`));if(!who)return;
    if(!voidUnpaid(u.id))return ctx.toast('正在结帐或收过钱，不能作废','In checkout or part paid');
    u.state='void';u.reason=L(...({left:['没付钱就离开','Left without paying'],nocontact:['联络不上客人','Cannot reach the guest'],mistake:['开错单','Opened by mistake']})[v.reason])+' · '+who;ctx.toast('已作废','Voided');ctx.render();
  }}
});
export const orderPages=[split,ordersPage,refundPage,exceptionsPage];
