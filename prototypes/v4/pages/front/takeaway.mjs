// A13 先付单、A14 外带、A15 外送。
import {btn,banner,tag,tabs,chips,list,listRow,card,splitView,keyValues,stateView,orderItem,billLines,payMethods,payMethodList,stepper,segmentedControl,money,steps} from '../../components/index.mjs';
import {demoSelect,baseStates,blocked,pageState,soonTag,submit,goButton,doButton,closeSheet,repaintSheet,sheetField} from './sheet.mjs';
import {reasonPicker,effects,block,T,nameOf} from './common.mjs';
import {prepaid,prepaidStages,takeouts,takeoutStates,deliveries,deliveryStates,linesTotal,newLine,reasonOf,log,clock,nextNo} from './data.mjs';
import {demo} from './demo.mjs';
import {orderTotals} from './rules.mjs';
const cancelBtn=L=>btn({label:L('取消','Cancel'),action:'front-sheet-close'});
const needReason=(ctx,st,kind)=>{const why=reasonOf(kind,st.reason,st.other);if(!why){st.reasonMissing=true;repaintSheet(ctx,st);}return why;};
const stateTag=(all,key,L)=>{const x=all.find(s=>s[0]===key);return tag(L(x[1],x[2]),x[3]);};
const methods=L=>payMethodList.slice(0,3).map(([id,a,b,icon])=>({id,label:L(a,b),icon,sub:id==='card'?L('用手持机刷卡','Use the handheld'):''}));
const methodName=id=>{const m=payMethodList.find(x=>x[0]===id);return [m[1],m[2]];};
const lineRows=(lines,L)=>lines.map(l=>l.status?orderItem(l,{L}):orderItem({...l,status:'sent'},{L})).join('');
const summary=(x,L)=>x.lines.map(l=>`${nameOf(l,L)}×${l.qty}`).join('、');

// —— A13 ——
export const prepaidPay={
  id:'front-prepaid-pay',width:480,title:({L},st)=>L('先付款，再送厨','Pay, then send')+' · '+st.table,skip:['empty','loading'],states:[['quoting','报价中','Quoting'],['changed','价格变了','Price changed'],['unsure','送单结果不明','Result unknown'],['fail','没做成','Failed']],
  init:(ctx,{table})=>({table,method:'scan'}),
  view(ctx,st){const {L}=ctx,o=ctx.data.orders[st.table],lines=o.lines.filter(l=>l.status==='new'),t=orderTotals({...o,lines}),up=st.demo==='changed'?200:0;
    if(st.demo==='quoting')return {body:`${stateView({kind:'loading',title:L('正在算价钱…','Calculating…'),text:L('算好才能付款。','Payment opens once the price is confirmed.')})}`,footer:cancelBtn(L)};
    if(!lines.length)return {body:stateView({title:L('还没点菜','No dishes yet')})};
    return {body:`${up?banner({tone:'warn',text:L('价格变了：酸梅汤刚刚涨 ¥2.00，请和客人确认新的金额。','Price changed: plum drink went up ¥2.00. Confirm with the guest.')}):''}${billLines({lines,L})}${keyValues([[L('菜品小计','Subtotal'),money(t.sub+up)],[L('服务费','Service'),money(t.service)],...(t.discount?[[L('优惠','Savings'),money(-t.discount),'ok']]:[]),[L('应付','Amount due'),money(t.due+up),'total']])}${block(L('付款方式','Payment method'),payMethods({items:methods(L),value:st.method,action:'front-pay-method',L}))}${effects([L('付款成功才送厨；没付款的单可以撤掉','Dishes are sent only after payment'),L('之后加点会另开一张单','Add-ons open a new order')])}`,footer:doButton({label:L('先存成待付款','Save unpaid'),name:'later',disabled:st.busy})+goButton(L,st,{label:L('收款（演示）','Collect (demo)')+' '+money(t.due+up)})};},
  do:{go:(ctx,st)=>create(ctx,st,true),later:(ctx,st)=>create(ctx,st,false)}
};
function create(ctx,st,pay){submit(ctx,st,()=>{
  const o=ctx.data.orders[st.table],lines=o.lines.filter(l=>l.status==='new'),p={no:'P-'+(1000+nextNo()),table:st.table,stage:'unpaid',at:clock(),amount:orderTotals({...o,lines}).due,lines:lines.map(l=>({...l,status:''}))};
  prepaid.unshift(p);o.lines=o.lines.filter(l=>l.status!=='new');preNo=p.no;log(st.table,`先付单 ${p.no}，${money(p.amount)}`,`Prepaid order ${p.no}, ${money(p.amount)}`);closeSheet(ctx,st);ctx.go('front-prepaid',{table:st.table});if(pay)advance(ctx,p,st.method);});}
/** 收款 → 确认中 → 送厨中 → 已付清。 */
function advance(ctx,p,method){p.method=methodName(method);p.stage='confirming';ctx.render();setTimeout(()=>{p.stage='sending';ctx.render();setTimeout(()=>{p.stage='paid';p.lines.forEach(l=>{l.status='sent';});ctx.render();ctx.toast(`${p.no} 已付清，已送厨`,`${p.no} paid and sent`);},900);},900);}
export const prepaidCancel={
  id:'front-prepaid-cancel',title:({L},st)=>L('撤单','Cancel order')+' · '+st.p.no,skip:['empty','loading'],states:[['stale','资料已变','Data changed'],['fail','没做成','Failed']],init:(_c,{id})=>({p:prepaid.find(x=>x.no===id)}),
  view(ctx,st){const {L}=ctx;return {body:`${billLines({lines:st.p.lines,L})}<p>${L('还没收钱，撤掉就好，不用退款。菜不会送厨。','No payment was taken, so no refund is needed. Nothing goes to the kitchen.')}</p>`,footer:cancelBtn(L)+goButton(L,st,{label:L('撤单','Cancel order'),danger:true})};},
  do:{go(ctx,st){submit(ctx,st,()=>{st.p.stage='cancelled';closeSheet(ctx,st);ctx.render();ctx.toast('已撤单','Order cancelled');});}}
};
let preNo='';
export const prepaidPage={
  route:'front-prepaid',states:baseStates,title:['先付单','Prepaid orders'],entry:{place:'manage'},shell:'full',back:'tables',fill:true,
  head:ctx=>demoSelect(ctx.L,'front-prepaid',baseStates,demo['front-prepaid']||'normal'),
  render(ctx){
    const {L,data}=ctx,table=ctx.params.table||data.tables.find(t=>ctx.tableState(t)==='prepaid')?.id||'',state=pageState(ctx,'front-prepaid'),stop=blocked(L,state==='offline'?'normal':state,{key:'front-prepaid',emptyTitle:L('这桌还没有先付单','No prepaid orders'),emptyText:L('点好菜，收款后会出现在这里。','Orders appear here after payment.')});if(stop)return stop;
    const rows=prepaid.filter(p=>!table||p.table===table),p=rows.find(x=>x.no===preNo)||rows[0],amount=x=>x.amount??linesTotal(x.lines),off=state==='offline',open=rows.filter(x=>['unpaid','confirming','sending'].includes(x.stage)).length;
    if(!rows.length)return stateView({title:L('这桌还没有先付单','No prepaid orders'),actionsHtml:table?btn({label:L('去点菜','Order'),variant:'primary',action:'front-open-order',data:{table}}):''});
    const main=`<div class="front-stack">${off?banner({tone:'warn',icon:'offline',text:L('离线：先付要连线才能收款和送厨。','Offline: prepaid orders need a connection.')}):''}<div class="front-toolbar"><b class="front-table-name">${table} · ${data.orders[table]?.guests||''} ${L('人','guests')}</b>${btn({label:L('加点（另开一张）','Add order'),icon:'plus',variant:'primary',disabled:off,action:'front-open-order',data:{table}})}${btn({label:L('转台','Move table'),disabled:off,action:'front-sheet',data:{sheet:'move',table}})}${btn({label:L('客人离开、清台','Guests left'),disabled:off||open>0,title:open?L('还有没付清的单，先收款或撤单','Unpaid orders remain'):'',action:'front-sheet',data:{sheet:'clean',table}})}</div>${card({flush:true,body:list(rows.map(x=>listRow({title:x.no,sub:`${x.at} · ${summary(x,L)}`,tags:stateTag(prepaidStages,x.stage,L),value:money(amount(x)),action:'front-prepaid-pick',data:{id:x.no},selected:x===p})))})}</div>`;
    const flow=['unpaid','confirming','sending','paid'],at=flow.indexOf(p.stage);
    const side=`<div class="front-stack"><div class="front-title"><h2>${p.no}</h2>${stateTag(prepaidStages,p.stage,L)}</div>${at>=0?steps({items:[L('待付款','Unpaid'),L('确认中','Confirming'),L('送厨中','Sending'),L('已付清','Paid')],current:p.stage==='paid'?4:at}):''}${({confirming:banner({tone:'warn',icon:'clock',text:L('已收款，正在确认，请不要再收一次。','Payment is being confirmed. Do not collect again.')}),unpaid:banner({tone:'warn',text:L('还没付款，菜没有送厨。要改菜请先撤单再重新点。','Not paid and not sent. To change dishes, cancel and reorder.')}),refunded:banner({text:L('这张单的钱已经全部退给客人。','This order was fully refunded.')}),cancelled:banner({text:L('没有收过钱，已撤单。','Cancelled before payment.')})})[p.stage]||''}<div>${p.stage==='paid'?lineRows(p.lines,L):billLines({lines:p.lines,L})}</div>${keyValues([[L('下单','Ordered'),p.at],...(p.method?[[L('付款方式','Method'),T(p.method,L)]]:[]),[L('金额','Amount'),money(amount(p)),'total']])}</div>`;
    const foot=p.stage==='unpaid'?btn({label:L('撤单','Cancel'),variant:'danger',disabled:off,action:'front-sheet',data:{sheet:'prepaid-cancel',id:p.no}})+btn({label:L('收款（演示）','Collect (demo)'),variant:'primary',disabled:off,action:'front-prepaid-collect',data:{id:p.no}}):p.stage==='paid'?btn({label:L('催菜','Rush'),disabled:off,action:'front-prepaid-rush',data:{id:p.no}})+btn({label:L('退款','Refund'),disabled:off,action:'page-open',data:{route:'cashier-refund',params:JSON.stringify({order:p.no,table:p.table})}}):'';
    return splitView({main,side,sideFoot:foot,label:L('先付单详情','Prepaid order details')});
  },
  actions:{'front-prepaid-pick'(el,ctx){preNo=el.dataset.id;ctx.render();},'front-prepaid-collect'(el,ctx){advance(ctx,prepaid.find(p=>p.no===el.dataset.id),'scan');},'front-prepaid-rush'(el,ctx){let n=0;for(const l of prepaid.find(p=>p.no===el.dataset.id).lines)if(['sent','cooking'].includes(l.status)){l.rushed=(l.rushed||0)+1;n++;}ctx.render();ctx.toast(n?`已催 ${n} 道`:'没有可以催的菜',n?`Rushed ${n}`:'Nothing to rush');}}
};

// —— A14 ——
export const takeoutNew={
  id:'front-takeout-new',width:760,title:({L})=>L('代客点外带','New takeout'),skip:['empty','loading'],states:[['fail','没做成','Failed'],['unsure','结果不明','Result unknown']],
  init:()=>({pay:'later',name:'',qty:{},cat:'热菜',method:'scan'}),
  view(ctx,st){const {L,data}=ctx,cats=data.categories.filter(c=>data.dishes.some(d=>d.category===c[0]&&!d.spec)),chosen=data.dishes.filter(d=>st.qty[d.id]>0),lines=chosen.map(d=>({...d,qty:st.qty[d.id],unit:d.price,status:'sent'})),total=linesTotal(lines),cat=cats.some(c=>c[0]===st.cat)?st.cat:cats[0][0];
    return {body:`<div class="front-line"><span>${L('什么时候付款','When to pay')}</span>${segmentedControl({items:[['later',L('取餐时付','On pickup')],['first',L('先付款','Pay now')]],value:st.pay,action:'front-takeout-pay',label:L('什么时候付款','When to pay')})}</div><div class="front-two"><section>${chips({label:L('分类','Category'),action:'front-set',data:{key:'cat'},value:cat,items:cats.map(([value,en])=>({value,label:L(value,en)}))})}${list(data.dishes.filter(d=>d.category===cat&&!d.spec).map(d=>listRow({title:nameOf(d,L),sub:d.stock===0?L('沽清','Sold out'):d.timed?L('不在供应时段','Not served now'):money(d.price),disabled:d.stock===0||!!d.timed,trail:d.stock===0||d.timed?'':stepper({value:st.qty[d.id]||0,max:d.stock??99,action:'front-step',data:{key:'qty',id:d.id},label:nameOf(d,L),L})})))}<p class="front-muted">${L('要选规格的菜请到点餐页点。','Dishes with options are ordered on the order page.')}</p></section><section class="front-bill"><h3>${L('外带单','Takeout order')}</h3>${lines.length?billLines({lines,L}):`<p class="front-muted">${L('左边选菜','Choose dishes on the left')}</p>`}${sheetField('name',{label:L('称呼（选填）','Name (optional)'),value:st.name,placeholder:L('例如 王小姐','e.g. Ms Wang')})}${st.pay==='first'?payMethods({items:methods(L),value:st.method,action:'front-pay-method',L}):''}${keyValues([[L('合计','Total'),money(total),'total']])}</section></div>${effects([st.pay==='first'?L('付款成功才送厨','Sent after payment'):L('送出就开始做，交餐前收款。要加菜请再开一张。','Cooking starts now. Collect before handover. Add-ons need a new order.')])}`,
      footer:cancelBtn(L)+goButton(L,st,{label:(st.pay==='first'?L('收款并送厨（演示）','Collect & send (demo)'):L('送厨','Send'))+(total?' '+money(total):''),disabled:!lines.length})};},
  do:{go(ctx,st){submit(ctx,st,()=>{const lines=ctx.data.dishes.filter(d=>st.qty[d.id]>0).map(d=>newLine(d.name,d.en,st.qty[d.id],d.price,'sent')),paid=st.pay==='first',t={id:'t'+nextNo(),no:'W0'+(nextNo()-80),name:st.name.trim(),at:clock(),state:'cooking',pay:paid?'paid':'due',calls:0,staff:true,code:paid?String(100000+nextNo()*37%899999):'',lines};takeouts.unshift(t);outId=t.id;outTab='all';closeSheet(ctx,st);ctx.render();ctx.toast(paid?'已收款并送厨':'已送厨，交餐前收款',paid?'Paid and sent':'Sent. Collect before handover');});}}
};
export const takeoutHand={
  id:'front-takeout-hand',title:({L},st)=>L('交餐','Hand over')+' · '+st.t.no,skip:['empty','loading'],states:[['wrong','取餐码不对','Wrong code'],['fail','没做成','Failed']],init:(_c,{id})=>({t:takeouts.find(x=>x.id===id),code:'',codeError:''}),
  view(ctx,st){const {L}=ctx,{t}=st;return {body:`${billLines({lines:t.lines,L})}${t.pay==='due'?banner({tone:'warn',text:L('还没收款。先收款，再交餐。','Not paid. Collect before handing over.')}):t.code?`${sheetField('code',{label:L('取餐码','Pickup code'),value:st.code,placeholder:L('6 位数字','6 digits'),error:st.codeError,attrs:'inputmode="numeric" maxlength="6"',hint:L(`演示：${t.code}`,`Demo: ${t.code}`)})}`:banner({text:L('店员代下的单，核对称呼就可以交餐。','Placed by staff. Check the name.')})}`,footer:cancelBtn(L)+(t.pay==='due'?doButton({label:L('收款（演示）','Collect (demo)')+' '+money(linesTotal(t.lines)),name:'pay',variant:'primary'}):goButton(L,st,{label:L('确认交餐','Hand over')}))};},
  do:{pay(ctx,st){st.t.pay='paid';ctx.render();repaintSheet(ctx,st);ctx.toast('已收款（演示）','Collected (demo)');},
    go(ctx,st){if(st.t.code&&(st.code!==st.t.code||st.demo==='wrong')){st.codeError=ctx.L('取餐码不对，请核对','Wrong code. Please check');return repaintSheet(ctx,st);}submit(ctx,st,()=>{st.t.state='gone';closeSheet(ctx,st);ctx.render();ctx.toast(`${st.t.no} 已交餐`,`${st.t.no} handed over`);});}}
};
export const takeoutVoid={
  id:'front-takeout-void',title:({L},st)=>L('作废外带','Void takeout')+' · '+st.t.no,skip:['empty','loading'],states:[['cooking','厨房还没做完','Still cooking'],['stale','资料已变','Data changed'],['fail','没做成','Failed'],['unsure','结果不明','Result unknown']],init:(_c,{id})=>({t:takeouts.find(x=>x.id===id),reason:'',other:''}),changed(_c,st){st.reasonMissing=false;},
  view(ctx,st){const {L}=ctx;if(st.demo==='cooking'||st.t.state==='cooking')return {body:stateView({icon:'flame',title:L('厨房还没做完','Still cooking'),text:L('还没做好的请改用退菜；做好了客人不来拿才作废。','Void the dishes instead. Write off only when ready and not collected.')}),footer:btn({label:L('知道了','Got it'),variant:'primary',action:'front-sheet-close'})};
    return {body:`${keyValues([[L('还没收','Unpaid'),money(linesTotal(st.t.lines)),'total']])}${effects([L('作废后不能再收款，也不能交餐','No payment or handover after this'),L('已经用掉的食材不会加回库存','Used ingredients are not returned to stock')])}${reasonPicker(L,'writeoff',st)}`,footer:cancelBtn(L)+goButton(L,st,{label:L('不收了，作废','Void'),danger:true})};},
  do:{go(ctx,st){const why=needReason(ctx,st,'writeoff');if(!why)return;submit(ctx,st,()=>{st.t.state='void';st.t.reason=why;closeSheet(ctx,st);ctx.render();ctx.toast(`${st.t.no} 已作废`,`${st.t.no} voided`);});}}
};
const outNav=(L,on)=>tabs({items:[['front-takeout',L('外带','Takeout'),takeouts.filter(t=>!['gone','void'].includes(t.state)).length],['front-delivery',L('外送','Delivery'),deliveries.filter(d=>['new','cooking','ready'].includes(d.state)).length]],value:on,action:'front-out-nav',label:L('外带和外送','Takeout and delivery')});
let outTab='all',outId='t1',delId='d1',delTab='open';
const outStates=[...baseStates,['callfail','叫号失败','Call failed']];
export const activeTakeouts=()=>takeouts.filter(t=>!['gone','void'].includes(t.state)).length;
export const takeoutPage={
  route:'front-takeout',states:outStates,title:['外带','Takeout'],entry:{place:'manage'},shell:'full',back:'tables',fill:true,
  head:ctx=>demoSelect(ctx.L,'front-takeout',outStates,demo['front-takeout']||'normal')+btn({label:ctx.L('代客点单','New takeout'),variant:'primary',icon:'plus',action:'front-sheet',data:{sheet:'takeout-new'}}),
  render(ctx){
    const {L}=ctx,state=pageState(ctx,'front-takeout'),stop=blocked(L,state==='offline'?'normal':state,{key:'front-takeout',emptyTitle:L('没有外带单','No takeout orders'),emptyText:L('点「代客点单」开一张。','Use New takeout to create one.')});if(stop)return outNav(L,'front-takeout')+stop;
    const hit=(t,k)=>k==='all'?!['gone','void'].includes(t.state):k==='due'?t.pay==='due'&&t.state!=='void':t.state===k,n=k=>takeouts.filter(t=>hit(t,k)).length,rows=takeouts.filter(t=>hit(t,outTab)),t=rows.find(x=>x.id===outId)||rows[0],off=state==='offline';
    const payTag=x=>x.state==='void'?'':x.pay==='due'?tag(L('待收','Unpaid'),'warn'):tag(L('已收','Paid'),'ok');
    const main=`<div class="front-stack">${outNav(L,'front-takeout')}${off?banner({tone:'warn',icon:'offline',text:L('离线：只能看，叫号、收款、交餐要连线。','Offline: view only.')}):''}${state==='callfail'?banner({tone:'bad',text:L('叫号没有成功：取餐屏没回应。请口头叫，或再叫一次。','Call failed: the pickup screen did not respond.')}):''}${chips({label:L('外带状态','Takeout status'),action:'front-takeout-tab',value:outTab,items:[{value:'all',label:L('进行中','Active'),count:n('all')},...takeoutStates.slice(0,3).map(([value,a,b])=>({value,label:L(a,b),count:n(value)})),{value:'due',label:L('待收','Unpaid'),count:n('due')},...takeoutStates.slice(3).map(([value,a,b])=>({value,label:L(a,b),count:n(value)}))]})}${card({flush:true,body:rows.length?list(rows.map(x=>listRow({lead:`<span class="ui-row-no">${x.no}</span>`,title:x.name||L('未留称呼','No name'),sub:`${x.at} · ${summary(x,L)}`,tags:stateTag(takeoutStates,x.state,L)+payTag(x),value:money(linesTotal(x.lines)),action:'front-takeout-pick',data:{id:x.id},selected:x===t}))):stateView({title:L('这一类没有单','Nothing in this status')})})}</div>`;
    if(!t)return splitView({main,side:stateView({title:L('选一张单看详情','Select an order')})});
    const live=!['gone','void'].includes(t.state),i=['cooking','pack','ready','gone'].indexOf(t.state);
    const side=`<div class="front-stack"><div class="front-title"><h2 class="front-number">${t.no}</h2>${stateTag(takeoutStates,t.state,L)}${payTag(t)}</div>${i>=0?steps({items:takeoutStates.slice(0,4).map(x=>L(x[1],x[2])),current:i===3?4:i}):''}${t.reason?banner({tone:'bad',text:L('作废原因：','Reason: ')+T(t.reason,L)}):''}<div>${lineRows(t.lines,L)}</div>${keyValues([[L('称呼','Name'),t.name||'—'],[L('下单','Ordered'),t.at],[L('来源','Source'),t.staff?L('店员代下','Staff'):L('顾客自己下','Guest')],[L('叫过','Called'),`${t.calls} ${L('次','times')}`],[t.pay==='due'?L('待收','Unpaid'):L('已收','Paid'),money(linesTotal(t.lines)),'total']])}${live&&t.pay==='due'?`<div class="front-actions">${btn({label:L('收款（演示）','Collect (demo)'),size:'sm',icon:'cash',disabled:off,action:'front-takeout-do',data:{id:t.id,do:'pay'}})}${btn({label:L('作废','Void'),size:'sm',variant:'danger',disabled:off,action:'front-sheet',data:{sheet:'takeout-void',id:t.id}})}</div>`:''}</div>`;
    const go=(label,act,variant='')=>btn({label,variant,size:'lg',disabled:off,action:'front-takeout-do',data:{id:t.id,do:act}});
    return splitView({main,side,label:L('外带详情','Takeout details'),sideFoot:t.state==='cooking'?go(L('都做好了','All cooked'),'cooked','primary'):t.state==='pack'?go(L('打包好了','Packed'),'packed','primary'):t.state==='ready'?go(t.calls?L('再叫一次','Call again'):L('叫号','Call'),'call')+btn({label:L('交餐','Hand over'),variant:'primary',size:'lg',disabled:off,action:'front-sheet',data:{sheet:'takeout-hand',id:t.id}}):''});
  },
  actions:{
    'front-out-nav'(el,ctx){ctx.go(el.dataset.value);},'front-takeout-tab'(el,ctx){outTab=el.dataset.value;ctx.render();},'front-takeout-pick'(el,ctx){outId=el.dataset.id;ctx.render();},
    'front-takeout-do'(el,ctx){const t=takeouts.find(x=>x.id===el.dataset.id);switch(el.dataset.do){case 'cooked':t.state='pack';t.lines.forEach(l=>{l.status='ready';});break;case 'packed':t.state='ready';ctx.toast(`${t.no} 可以取餐了`,`${t.no} is ready`);break;case 'pay':t.pay='paid';ctx.toast('已收款（演示）','Collected (demo)');break;case 'call':if(demo['front-takeout']==='callfail'){ctx.toast('叫号没有成功，请再试一次','Call failed. Please try again');return;}t.calls++;ctx.toast(`已叫 ${t.no}`,`Called ${t.no}`);}ctx.render();}
  }
};

// —— A15 ——
export const rejectSheet={
  id:'front-reject',soon:true,title:({L},st)=>L('拒单','Reject order')+' · '+st.d.no,skip:['empty','loading'],states:[['stale','顾客已取消','Already cancelled'],['fail','没做成','Failed']],init:(_c,{id})=>({d:deliveries.find(x=>x.id===id),reason:'',other:''}),changed(_c,st){st.reasonMissing=false;},
  view(ctx,st){const {L}=ctx;return {body:`<p>${L('拒单会影响平台评分，原因会给顾客看。','Rejecting affects your platform rating. The guest sees the reason.')}</p>${reasonPicker(L,'reject',st)}`,footer:cancelBtn(L)+goButton(L,st,{label:L('拒单','Reject'),danger:true})};},
  do:{go(ctx,st){const why=needReason(ctx,st,'reject');if(!why)return;submit(ctx,st,()=>{st.d.state='rejected';st.d.reason=why;closeSheet(ctx,st);ctx.render();ctx.toast('已拒单','Rejected');});}}
};
const delStates=[...baseStates,['broken','平台断线','Platform disconnected']];
export const deliveryPage={
  route:'front-delivery',states:delStates,title:['外送','Delivery'],entry:{place:'manage'},shell:'full',back:'tables',fill:true,
  head:ctx=>soonTag(ctx.L)+demoSelect(ctx.L,'front-delivery',delStates,demo['front-delivery']||'normal'),
  render(ctx){
    const {L}=ctx,state=pageState(ctx,'front-delivery'),stop=blocked(L,state==='offline'?'normal':state,{key:'front-delivery',emptyTitle:L('没有外送单','No delivery orders'),emptyText:L('平台来单会自动出现，并响铃。','New platform orders appear here with a sound.')});if(stop)return outNav(L,'front-delivery')+stop;
    const open=d=>['new','cooking','ready'].includes(d.state),rows=deliveries.filter(d=>delTab==='open'?open(d):!open(d)),d=rows.find(x=>x.id===delId)||rows[0],off=state==='offline';
    const late=x=>open(x)&&x.late?tag(x.state==='new'?L(`超时未接 ${x.minutes} 分`,`Unaccepted ${x.minutes} min`):L('超过出餐时间','Past due'),'bad'):'';
    const main=`<div class="front-stack">${outNav(L,'front-delivery')}${off?banner({tone:'warn',icon:'offline',text:L('离线：收不到新单，接单要连线。','Offline: new orders cannot arrive.')}):''}${state==='broken'?banner({tone:'bad',icon:'offline',text:L('平台乙断线了，新单进不来。请到平台自己的设备上接单。','Platform B is disconnected. Accept orders on its own device.')}):''}${tabs({items:[['open',L('进行中','Active'),deliveries.filter(open).length],['done',L('已结束','Finished'),deliveries.filter(x=>!open(x)).length]],value:delTab,action:'front-delivery-tab',label:L('外送单','Delivery orders')})}${card({flush:true,body:rows.length?list(rows.map(x=>listRow({lead:`<span class="ui-row-no">${x.no}</span>`,title:T(x.platform,L),sub:`${x.at} · ${summary(x,L)}`,tags:stateTag(deliveryStates,x.state,L)+late(x),value:money(linesTotal(x.lines)),action:'front-delivery-pick',data:{id:x.id},selected:x===d}))):stateView({title:L('没有单','No orders')})})}</div>`;
    if(!d)return splitView({main,side:stateView({title:L('选一张单看详情','Select an order')})});
    const side=`<div class="front-stack"><div class="front-title"><h2 class="front-number">${d.no}</h2>${stateTag(deliveryStates,d.state,L)}${late(d)}</div>${d.note?banner({icon:'note',text:L('顾客备注：','Guest note: ')+d.note}):''}${d.reason?banner({tone:'bad',text:L('拒单原因：','Reason: ')+T(d.reason,L)}):''}${billLines({lines:d.lines,L})}${keyValues([[L('平台','Platform'),T(d.platform,L)],[L('下单','Ordered'),d.at],[L('要在几点前出餐','Ready by'),d.eta||'—'],[L('骑手','Courier'),d.courier||L('还没分配','Not assigned')],[L('平台已收','Paid on platform'),money(linesTotal(d.lines)),'total']])}</div>`;
    const go=(label,to,variant='primary')=>btn({label,variant,size:'lg',disabled:off,action:'front-delivery-do',data:{id:d.id,to}});
    return splitView({main,side,label:L('外送详情','Delivery details'),sideFoot:d.state==='new'?btn({label:L('拒单','Reject'),variant:'danger',size:'lg',disabled:off,action:'front-sheet',data:{sheet:'reject',id:d.id}})+go(L('接单并送厨','Accept & send'),'cooking'):d.state==='cooking'?go(L('备好了','Ready'),'ready'):d.state==='ready'?go(L('骑手已取走','Picked up'),'picked'):''});
  },
  actions:{'front-delivery-tab'(el,ctx){delTab=el.dataset.value;ctx.render();},'front-delivery-pick'(el,ctx){delId=el.dataset.id;ctx.render();},'front-delivery-do'(el,ctx){const d=deliveries.find(x=>x.id===el.dataset.id);d.state=el.dataset.to;d.late=false;ctx.render();ctx.toast(...({cooking:['已接单，已送厨','Accepted and sent'],ready:['已通知骑手取餐','Courier notified'],picked:['骑手已取走','Picked up']})[d.state]);}}
};
