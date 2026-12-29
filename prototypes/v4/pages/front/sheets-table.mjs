// A2 开桌、改人数、清台、客人离开、取消开桌；A8 转台与拼桌；A9 并台；A10 拆单。
import {btn,banner,chips,stepper,resultView,money,tag,billLines,listRow,list,keyValues,stateView} from '../../components/index.mjs';
import {submit,goButton,doButton,closeSheet,repaintSheet,soonTag,sheetField} from './sheet.mjs';
import {reasonPicker,effects,block,tablePick,emptyOnly,bookedNote,partRow,nameOf} from './common.mjs';
import {reasonOf,log,prepaid,bookings} from './data.mjs';
import * as R from './rules.mjs';

const tableOf=(ctx,id)=>ctx.data.tables.find(t=>t.id===id);
const cancelBtn=L=>btn({label:L('取消','Cancel'),action:'front-sheet-close'});
const needReason=(ctx,st,kind)=>{const why=reasonOf(kind,st.reason,st.other);if(!why){st.reasonMissing=true;repaintSheet(ctx,st);}return why;};
const clearMissing=(_ctx,st)=>{st.reasonMissing=false;};
const actStates=[['fail','没做成','Failed'],['stale','资料已变','Data changed'],['unsure','结果不明','Result unknown']];

// —— A2 ——
export const openTable={
  id:'front-open',title:({L},st)=>L('开桌','Seat guests')+' · '+st.table,skip:['empty','loading'],offlineOk:true,
  states:[['over','超过座位','Over capacity'],['soon','有快到的预订','Booking soon'],['taken','已被别人开了','Already taken'],['prepay','先付店','Pay-first store'],['fail','没做成','Failed']],
  init(ctx,{table},state){const t=tableOf(ctx,table),b=bookings.find(x=>x.table===table&&['booked','due','late'].includes(x.state));return {table,guests:state==='over'?Math.min(12,t.seats+2):b?.guests||Math.min(t.seats,2),booking:b,taken:false};},
  view(ctx,st){
    const {L}=ctx,t=tableOf(ctx,st.table),over=st.guests-t.seats,soon=st.demo==='soon';
    if(st.taken)return {body:resultView({tone:'warn',title:L(`${t.id} 刚刚被开走了`,`${t.id} was just taken`),text:L('2 号收银台在 12:46 开了这张桌，请换一张。','Register 02 seated this table at 12:46. Choose another.')}),footer:btn({label:L('换一张桌','Choose another'),action:'front-sheet-close',variant:'primary'})};
    return {body:`${st.booking?banner({text:L(`预订：${st.booking.time} ${st.booking.name} ${st.booking.guests} 人`,`Booking: ${st.booking.time} ${st.booking.name}, ${st.booking.guests} guests`)}):''}${soon?banner({tone:'warn',text:L('这张桌 40 分钟后有预订（19:00，5 人）','This table is booked in 40 minutes (19:00, 5 guests)')}):''}${st.demo==='prepay'?banner({text:L('这家店先付后吃：开桌后先点菜付款，再送厨。','Pay-first store: order and pay before sending to the kitchen.')}):''}
      ${block(L('用餐人数','Guests'),`${chips({label:L('用餐人数','Guests'),action:'front-set',data:{key:'guests'},value:String(st.guests),items:Array.from({length:12},(_,i)=>({value:String(i+1),label:String(i+1)}))})}<div class="front-line"><span>${L('更多人数','More guests')}</span>${stepper({value:st.guests,min:1,max:30,action:'front-step',data:{key:'guests'},L})}</div>`,`<small>${t.seats} ${L('座','seats')}</small>`)}
      ${over>0?banner({tone:'warn',text:L(`超过 ${over} 位，可以开桌后再拼一张桌。`,`${over} over capacity. You can join another table after seating.`)}):''}`,
      footer:st.demo==='prepay'?cancelBtn(L)+goButton(L,st,{label:L('先付点菜','Order & pay first')}):doButton({label:L('只开桌','Seat only'),name:'seat',disabled:st.busy})+goButton(L,st,{label:L('开桌并点菜','Seat & order')})};
  },
  changed(_c,st,key){if(key==='guests')st.guests=Number(st.guests);},
  do:{go:(ctx,st)=>seat(ctx,st,true),seat:(ctx,st)=>seat(ctx,st,false)}
};
function seat(ctx,st,order){submit(ctx,st,()=>{
  if(st.demo==='taken'){st.taken=true;return repaintSheet(ctx,st);}
  const t=tableOf(ctx,st.table),o=ctx.data.orders[t.id],pre=st.demo==='prepay';
  Object.assign(t,{status:pre?'prepaid':'dining',minutes:0,reservation:'',guestName:'',paid:0});o.guests=st.guests;o.prepay=pre;if(st.booking)Object.assign(st.booking,{state:'seated',table:t.id});
  log(t.id,`开桌，${st.guests} 人`,`Seated ${st.guests} guests`);closeSheet(ctx,st);
  if(order)ctx.openOrder(t.id);else ctx.openTables(t.id);
});}

export const editGuests={
  id:'front-guests',title:({L},st)=>L('改人数','Change guests')+' · '+st.table,skip:['empty','loading'],states:[['refused','被拒绝','Refused'],['fail','没做成','Failed']],
  init(ctx,{table}){return {table,guests:ctx.data.orders[table].guests,before:ctx.data.orders[table].guests,refused:false};},
  view(ctx,st){const {L}=ctx;return {body:`${st.refused?banner({tone:'bad',text:L('没有改成：这桌已经发起结账。先取消结账再改人数。','Not changed: checkout has started. Cancel checkout first.')}):''}<div class="front-line big"><span>${L('用餐人数','Guests')}</span>${stepper({value:st.guests,min:1,max:30,action:'front-step',data:{key:'guests'},L})}</div>${effects([L(`原来 ${st.before} 人`,`Was ${st.before}`),L('按人收的茶位费会跟着变','Per-guest charges update as well')])}`,footer:cancelBtn(L)+goButton(L,st,{label:L('保存人数','Save'),disabled:st.guests===st.before})};},
  do:{go(ctx,st){submit(ctx,st,()=>{if(st.demo==='refused'||ctx.tableState(tableOf(ctx,st.table))==='paying'){st.refused=true;return repaintSheet(ctx,st);}ctx.data.orders[st.table].guests=st.guests;log(st.table,`改人数：${st.before} → ${st.guests}`,`Guests changed: ${st.before} → ${st.guests}`);closeSheet(ctx,st);ctx.render();ctx.toast('人数已改','Guests updated');});}}
};

export const cleanTable={
  id:'front-clean',title:({L},st)=>L('清台','Clean table')+' · '+st.table,skip:['empty','loading'],states:[['early','菜没上完就走了','Left before all served'],['fail','没做成','Failed']],
  init(ctx,{table}){return {table,joined:R.joinedTables(ctx.data.tables,table).map(t=>t.id)};},
  view(ctx,st){const {L}=ctx,o=ctx.data.orders[st.table],left=st.demo==='early'?2:R.liveLines(o).filter(l=>l.status!=='served').length;
    return {body:`<p>${L('桌子收拾好了吗？确认后马上可以再开。','Is the table ready? It becomes available right away.')}</p>${left?banner({tone:'warn',text:L(`还有 ${left} 道菜没上。客人提早离开的话，请先告诉厨房别做。`,`${left} dishes not served. If guests left early, tell the kitchen to stop.`)}):''}${st.joined.length?effects([L(`拼在一起的 ${st.joined.join('、')} 会一起清台`,`Joined tables ${st.joined.join(', ')} are cleaned too`)]):''}`,footer:cancelBtn(L)+goButton(L,st,{label:L('清台，变空闲','Clean & free up')})};},
  do:{go(ctx,st){submit(ctx,st,()=>{R.cleanTable(ctx.data.tables,ctx.data.orders,st.table);log(st.table,'清台','Table cleaned');closeSheet(ctx,st);ctx.openTables(st.table);ctx.toast(`${st.table} 可以开桌了`,`${st.table} is available`);});}}
};

const stopText={settling:['正在结账','Checkout in progress','先收完，或取消结账','Finish or cancel checkout'],returns:['有退菜还没审核','Void request pending','审核完再放台','Review it first'],missing:['桌上的菜读不到','Could not read the order','重新读取后再试','Reload and try again'],cooking:['厨房还没做完','Kitchen still cooking','等做完，或先退菜','Wait, or void them'],ready:['做好了还没上','Ready but not served','客人没拿到的别标已上，会多收钱','Only mark as served if guests got it']};
export const releaseTable={
  id:'front-release',width:480,title:({L},st)=>L('客人离开、放台','Release table')+' · '+st.table,skip:['empty','loading'],
  states:[['settling','拦：结账中','Stop: checkout'],['returns','拦：有待审退菜','Stop: void pending'],['missing','拦：菜读不到','Stop: order unreadable'],['cooking','拦：还在做','Stop: cooking'],['ready','拦：可上菜','Stop: ready'],['clear','可以放台','Can release'],['fail','没做成','Failed'],['stale','资料已变','Data changed'],['unsure','结果不明','Result unknown']],
  init(ctx,{table}){return {table,reason:'',other:'',done:null};},changed:clearMissing,
  view(ctx,st){
    const {L}=ctx,o=ctx.data.orders[st.table],demo=st.demo,forced=demo in stopText;
    if(st.done)return {body:resultView({title:L(`${st.table} 已放台`,`${st.table} released`),amount:st.done.owed,text:L('这笔钱还没收，账单在「没结的账单」里。桌子现在是待清台。','Still unpaid. The bill stays in Unsettled bills. The table is now waiting for cleaning.')}),footer:btn({label:L('稍后再清','Clean later'),action:'front-sheet-close'})+doButton({label:L('现在清台','Clean now'),name:'clean',variant:'primary'})};
    const stops=forced?[{kind:demo,lines:[]}]:['clear','fail','stale','unsure'].includes(demo)?[]:R.releaseStops(ctx.tableState(tableOf(ctx,st.table)),o);
    if(stops.length)return {body:`${banner({tone:'warn',text:L(`还不能放台。处理完下面这些，才能把 ${st.table} 空出来。`,`Cannot release ${st.table} yet. Finish these first.`)})}${list(stops.map(x=>{const [a,b,c,d]=stopText[x.kind];const names=(x.lines||[]).map(l=>nameOf(l,L)).join('、');
      const go={settling:doButton({label:L('去看账单','Open bill'),name:'bill',size:'sm'}),returns:btn({label:L('去审核','Review'),size:'sm',action:'page-open',data:{route:'front-returns'}}),missing:doButton({label:L('重新读取','Reload'),name:'reload',size:'sm'}),cooking:btn({label:L('去退菜','Void'),size:'sm',action:'front-sheet',data:{sheet:'void',table:st.table,lines:(x.lines||[]).map(l=>l.id).join(',')}}),ready:doButton({label:L('标为已上','Mark served'),name:'serve',size:'sm'})}[x.kind];
      return listRow({icon:x.kind==='settling'?'cash':x.kind==='ready'?'flame':'alert',title:L(a,b),sub:[names,L(c,d)].filter(Boolean).join(' · '),trail:go});}))}`,footer:cancelBtn(L)};
    return {body:`${keyValues([[L('还没收','Unpaid'),money(R.orderTotals(o).due),'total']])}${effects([L('这不是免单。账单留在「没结的账单」，之后可以补收或作废。','This is not free. The bill stays in Unsettled bills for later.'),L(`${st.table} 变成待清台，清好就能再开`,`${st.table} becomes To clean`),R.unsentQty(o)>0&&L('还没送出的菜会清掉','Unsent items are removed'),L('顾客手机不能再用这桌点菜','Guests can no longer order from this table')])}${reasonPicker(L,'release',st)}`,footer:cancelBtn(L)+goButton(L,st,{label:L('放台','Release'),danger:true})};
  },
  do:{
    go(ctx,st){const why=needReason(ctx,st,'release');if(!why)return;submit(ctx,st,()=>{const o=ctx.data.orders[st.table],t=tableOf(ctx,st.table);st.done={owed:R.orderTotals(o).due};for(const x of [t,...R.joinedTables(ctx.data.tables,st.table)]){ctx.data.orders[x.id]=R.makeOrder(x.id,x.seats);Object.assign(x,{status:'cleaning',minutes:0,paid:0});}log(st.table,`客人离开、放台：${why[0]}`,`Released: ${why[1]}`);ctx.render();repaintSheet(ctx,st);});},
    clean(ctx,st){R.cleanTable(ctx.data.tables,ctx.data.orders,st.table);log(st.table,'清台','Table cleaned');closeSheet(ctx,st);ctx.render();ctx.toast(`${st.table} 可以开桌了`,`${st.table} is available`);},
    serve(ctx,st){const {lines}=ctx.data.orders[st.table];R.lineAction(lines,lines.filter(l=>l.status==='ready').map(l=>l.id),'serve');if(st.demo==='ready')st.demo='normal';ctx.render();repaintSheet(ctx,st);},
    reload(ctx,st){st.demo='normal';repaintSheet(ctx,st);},bill(ctx,st){closeSheet(ctx,st);ctx.checkout(st.table);}
  }
};

const cancelText={ordered:['桌上已经有菜，还有钱没收。客人不吃就先退菜，要吃就照常结账。','There are dishes on the bill. Void them first, or check out as usual.'],cart:['还有选好没送出的菜。先送出或清空，再取消开桌。','There are unsent items. Send or clear them first.'],checkout:['这桌正在结账，或已经收过钱。先看账单。','Checkout started or money was collected. See the bill first.'],unsettled:['有一批菜还没同步，不知道送成没有。连线后再取消。','A batch is still unsynced. Try again once online.'],changed:['这桌刚刚有人动过，已重新读取。看过内容再取消一次。','Someone just changed this table. Check it and try again.']};
export const cancelOpen={
  id:'front-cancel',title:({L},st)=>L('取消开桌','Cancel seating')+' · '+st.table,skip:['empty','loading'],states:[['ordered','拒绝：有菜','Refused: has dishes'],['cart','拒绝：有未送出','Refused: unsent'],['checkout','拒绝：结账中','Refused: checkout'],['unsettled','拒绝：待同步','Refused: unsynced'],['changed','拒绝：刚被改过','Refused: changed'],['fail','没做成','Failed']],
  init:(_c,{table})=>({table}),
  view(ctx,st){const {L}=ctx,why=st.demo in cancelText?st.demo:R.cancelStop(ctx.tableState(tableOf(ctx,st.table)),ctx.data.orders[st.table]);
    if(why)return {body:stateView({icon:'lock',title:L(`${st.table} 不能取消开桌`,`Cannot cancel ${st.table}`),text:L(...cancelText[why])}),footer:btn({label:L('知道了','Got it'),variant:'primary',action:'front-sheet-close'})};
    return {body:`<p>${L('这桌还没点菜。取消后变回空闲，不留账单。','No dishes ordered. The table becomes available and no bill is kept.')}</p>`,footer:cancelBtn(L)+goButton(L,st,{label:L('取消开桌','Cancel seating'),danger:true})};},
  do:{go(ctx,st){submit(ctx,st,()=>{R.cleanTable(ctx.data.tables,ctx.data.orders,st.table);log(st.table,'取消开桌','Seating cancelled');closeSheet(ctx,st);ctx.openTables(st.table);ctx.toast('已取消开桌','Seating cancelled');});}}
};

// —— A8 ——
const noTables=L=>stateView({icon:'table',title:L('现在没有空桌','No free tables'),text:L('等有桌清出来，或先把客人放进候位。','Wait for a table to clear, or use the waitlist.')});
export const moveTable={
  id:'front-move',width:560,title:({L},st)=>L('转台','Move table')+' · '+st.table,skip:['loading'],states:[['booked','目标有预订','Target booked'],['settling','结账中不能转','Checkout in progress'],['unpaid','先付未付清','Prepaid unpaid'],...actStates],
  init(ctx,{table},state){const booked=ctx.data.tables.find(t=>ctx.tableState(t)==='reserved');return {table,to:state==='booked'?booked?.id||'':'',reason:'',other:'',pickView:'list'};},changed:clearMissing,
  block:({L})=>({emptyTitle:L('现在没有空桌','No free tables'),emptyText:L('等有桌清出来，或先把客人放进候位。','Wait for a table to clear, or use the waitlist.')}),
  view(ctx,st){
    const {L}=ctx,o=ctx.data.orders[st.table],t=tableOf(ctx,st.table),state=ctx.tableState(t),pre=o.prepay||st.demo==='unpaid';
    if(state==='paying'||st.demo==='settling')return {body:stateView({icon:'lock',title:L('结账中不能转台','Cannot move during checkout'),text:L('先收完款，或取消结账。','Finish or cancel checkout first.')}),footer:btn({label:L('去看账单','Open bill'),action:'front-bill',data:{table:st.table},variant:'primary'})};
    if(st.demo==='unpaid'||pre&&prepaid.some(p=>p.table===st.table&&['unpaid','confirming','sending'].includes(p.stage)))return {body:stateView({icon:'lock',title:L('还不能换桌','Cannot move yet'),text:L(`${st.table} 还有没付清的先付单，先收款或撤单。`,`${st.table} has an unpaid order. Collect or cancel it first.`)}),footer:btn({label:L('去处理','Go to orders'),variant:'primary',action:'page-open',data:{route:'front-prepaid',params:JSON.stringify({table:st.table})}})};
    const target=tableOf(ctx,st.to),booked=target&&ctx.tableState(target)==='reserved';
    return {body:`${ctx.data.tables.some(x=>x.id!==st.table&&!emptyOnly(ctx,L)(x))?tablePick(ctx,st,{from:st.table,stopOf:emptyOnly(ctx,L),noteOf:bookedNote(ctx,L)}):noTables(L)}${booked?banner({tone:'warn',text:L(`${st.to} 在 ${target.reservation} 有预订，请确认来得及。`,`${st.to} is booked at ${target.reservation}. Make sure there is time.`)}):''}${target&&target.seats<o.guests?banner({tone:'warn',text:L(`${st.to} 只有 ${target.seats} 座，这桌有 ${o.guests} 人。`,`${st.to} seats ${target.seats}, party of ${o.guests}.`)}):''}${effects([L('整桌的菜、账单和拼桌都跟着走','Dishes, bill and joined tables all move'),L('厨房会收到转台单','The kitchen gets a move ticket'),L(`${st.table} 变成待清台`,`${st.table} becomes To clean`)])}${pre?reasonPicker(L,'move',st):''}`,
      footer:cancelBtn(L)+goButton(L,st,{label:st.to?L(`转到 ${st.to}`,`Move to ${st.to}`):L('请选一张桌','Choose a table'),disabled:!st.to})};
  },
  do:{go(ctx,st){const pre=ctx.data.orders[st.table].prepay;if(pre&&!needReason(ctx,st,'move'))return;submit(ctx,st,()=>{const b=bookings.find(x=>x.table===st.to&&['booked','due','late'].includes(x.state));if(b)b.table='';R.moveTable(ctx.data.tables,ctx.data.orders,st.table,st.to);for(const p of prepaid)if(p.table===st.table)p.table=st.to;log(st.to,`从 ${st.table} 转台过来`,`Moved from ${st.table}`);closeSheet(ctx,st);ctx.openTables(st.to);ctx.toast(`已转到 ${st.to}，${st.table} 待清台`,`Moved to ${st.to}. ${st.table} needs cleaning`);});}}
};
export const joinTables={
  id:'front-join',width:560,title:({L},st)=>L('拼桌','Join tables')+' · '+st.table,skip:['loading'],states:[['settling','结账中不能改','Checkout in progress'],...actStates],
  init:(_c,{table})=>({table,to:'',pickView:'list'}),block:moveTable.block,
  view(ctx,st){
    const {L}=ctx,joined=R.joinedTables(ctx.data.tables,st.table),main=tableOf(ctx,st.table),lock=ctx.tableState(main)==='paying'||st.demo==='settling';
    const seats=main.seats+joined.reduce((n,t)=>n+t.seats,0);
    return {body:`${lock?banner({tone:'warn',text:L('结账中不能改拼桌，先取消结账。','Cannot change joined tables during checkout.')}):''}${block(joined.length?L(`已拼 ${joined.length} 张`,`${joined.length} joined`):L('还没拼桌','Not joined yet'),list([listRow({icon:'table',title:st.table,sub:`${main.seats} ${L('座','seats')}`,tags:tag(L('主桌','Main'),'solid')}),...joined.map(t=>listRow({icon:'table',title:t.id,sub:`${t.seats} ${L('座','seats')}`,trail:doButton({label:L('移除','Remove'),name:'remove',size:'sm',disabled:lock||st.busy,data:{id:t.id}})}))]),`<small>${L('合计','Total')} ${seats} ${L('座','seats')}</small>`)}${lock?'':block(L('再加一张空桌','Add a free table'),tablePick(ctx,st,{from:st.table,list:ctx.data.tables.filter(t=>t.joinedTo!==st.table),stopOf:emptyOnly(ctx,L),noteOf:bookedNote(ctx,L)}))}${effects([L('一张单占几张桌，只收一次钱','One bill across the tables')])}`,
      footer:btn({label:L('完成','Done'),action:'front-sheet-close'})+(lock?'':goButton(L,st,{label:st.to?L(`加上 ${st.to}`,`Add ${st.to}`):L('请选一张桌','Choose a table'),disabled:!st.to}))};
  },
  do:{go(ctx,st){submit(ctx,st,()=>{const t=tableOf(ctx,st.to);t.joinedTo=st.table;log(st.table,`拼桌：加上 ${st.to}`,`Joined ${st.to}`);st.to='';ctx.render();repaintSheet(ctx,st);ctx.toast('已拼桌','Tables joined');});},
    remove(ctx,st,el){const t=tableOf(ctx,el.dataset.id);delete t.joinedTo;Object.assign(t,{status:'cleaning',minutes:0,paid:0});log(st.table,`拼桌：移除 ${t.id}`,`Removed ${t.id}`);ctx.render();repaintSheet(ctx,st);ctx.toast(`${t.id} 已移除，变成待清台`,`${t.id} removed, needs cleaning`);}}
};

// —— A9 ——
const mergeText={settling:['正在结账，先取消结账','Checkout in progress'],paid:['已经收过款','Already collected'],returns:['有退菜还没审核','Void request pending'],prepay:['是先付后吃的桌','Pay-first table']};
export const mergeTable={
  id:'front-merge',width:760,title:({L},st)=>L(`并到 ${st.table}`,`Merge into ${st.table}`),skip:['loading'],states:[['self','这桌不能并','This table is blocked'],['changed','金额变化','Amount changed'],['stale','资料已变，要重选','Changed, pick again'],['fail','没做成','Failed'],['unsure','结果不明','Result unknown'],['done','完成','Done']],
  init:(ctx,{table},state)=>({table,from:'',reason:'',other:'',done:state==='done'?'B02':''}),
  block:({L})=>({emptyTitle:L('没有其他用餐中的桌','No other dining tables')}),
  changed(_c,st,key){st.reasonMissing=false;if(key==='from')st.tried=false;},
  view(ctx,st){
    const {L,data}=ctx,main=data.orders[st.table],self=st.demo==='self'?'returns':R.mergeStop(ctx.tableState(tableOf(ctx,st.table)),main);
    if(st.done)return {body:resultView({title:L(`${st.done} 已并进来`,`${st.done} merged`),text:L(`${st.done} 变成待清台。要再分开，请用拆单。`,`${st.done} needs cleaning. Use Split to separate again.`)}),footer:btn({label:L('完成','Done'),variant:'primary',action:'front-sheet-close'})};
    if(self)return {body:stateView({icon:'lock',title:L(`${st.table} 现在不能并台`,`${st.table} cannot be merged`),text:L(...mergeText[self])}),footer:btn({label:L('知道了','Got it'),variant:'primary',action:'front-sheet-close'})};
    const others=data.tables.filter(t=>t.id!==st.table&&!t.joinedTo&&['dining','bill','paying','prepaid'].includes(ctx.tableState(t))).map(t=>({t,o:data.orders[t.id],stop:R.mergeStop(ctx.tableState(t),data.orders[t.id])})).sort((a,b)=>!!a.stop-!!b.stop);
    if(!others.length)return {body:stateView({icon:'table',title:L('没有其他用餐中的桌','No other dining tables')})};
    const other=data.orders[st.from],a=R.orderTotals(main),b=other&&R.orderTotals({...other,lines:other.lines.filter(l=>l.status!=='new')});
    const bill=(id,o,t)=>`<section class="front-bill"><h3>${id}<small>${o.guests} ${L('人','guests')}</small></h3>${billLines({lines:o.lines,L})}${keyValues([[L('菜品小计','Subtotal'),money(t.sub),'strong']])}</section>`;
    const together=b&&R.orderTotals({lines:[...main.lines,...other.lines.filter(l=>l.status!=='new')]});
    return {body:`${block(L('把哪一桌并进来','Which table to merge in'),`<div class="front-seats">${others.map(({t,o,stop})=>`<button type="button" class="front-seat ${ctx.tableState(t)} ${st.from===t.id?'selected':''}" data-action="front-set" data-key="from" data-value="${t.id}" aria-pressed="${st.from===t.id}"${stop?' disabled':''}><strong>${t.id}</strong><span>${o.guests} ${L('人','guests')} · ${money(R.orderTotals(o).due)}</span><small>${stop?L(...mergeText[stop]):L('可以并','Available')}</small></button>`).join('')}</div>`)}
      ${other?`<div class="front-two">${bill(st.table,main,a)}${bill(st.from,other,b)}</div>${st.demo==='changed'?banner({tone:'warn',text:L('费用重新算过：服务费按合并后的金额收，和两张单相加差 ¥0.05。','Fees were recalculated on the combined bill. The total differs by ¥0.05.')}):''}${keyValues([[L('人数','Guests'),`${main.guests} + ${other.guests} = ${main.guests+other.guests}`],[L('一起结','Combined due'),money(together.due),'total']])}${effects([L(`${st.from} 变成待清台，桌上的扫码点餐会失效`,`${st.from} becomes To clean and its QR ordering stops`),R.unsentQty(other)>0&&L(`${st.from} 还没送出的菜会清掉，要的请先送出`,`Unsent items on ${st.from} are removed`),L('会员和优惠在结账时重新选','Reselect member and offers at checkout'),L('并好后不能一键还原，要分开请用拆单','Merging cannot be undone. Use Split instead')])}${reasonPicker(L,'merge',st)}`:''}`,
      footer:cancelBtn(L)+goButton(L,st,{label:other?L(`把 ${st.from} 并进来`,`Merge ${st.from}`):L('请选一桌','Choose a table'),disabled:!other})};
  },
  do:{go(ctx,st){const why=needReason(ctx,st,'merge');if(!why)return;const stale=st.demo==='stale'&&!st.tried;submit(ctx,st,()=>{R.mergeOrders(ctx.data.tables,ctx.data.orders,st.from,st.table);log(st.table,`并台：${st.from} 并进来，${why[0]}`,`Merged ${st.from}: ${why[1]}`);st.done=st.from;ctx.render();repaintSheet(ctx,st);});if(stale)st.from='';}}
};

// —— A10 ——
const splitText={gifted:['赠送的不能拆，要先撤销赠送','Gifted. Undo the gift first'],returning:['退菜待审，处理完才能拆','Void pending'],weighed:['秤重的菜不能拆','Weighed dishes cannot be split'],unsent:['还没送出，不能拆','Not sent yet']};
export const splitBill={
  id:'front-split',width:760,title:({L},st)=>L('拆单','Split')+' · '+st.table,skip:['loading'],states:[['all','不能全部拆走','Cannot move everything'],['blocked','有菜不能拆','Some dishes blocked'],...actStates,['done','完成','Done']],
  init(ctx,{table,lines=''},state){const o=ctx.data.orders[table],picks={};for(const l of o.lines)if(!R.partBlock(l,'split')&&(lines.split(',').includes(l.id)||state==='all'))picks[l.id]=l.qty;return {table,picks,to:'',reason:'',other:'',pickView:'list',done:state==='done'?{to:'B02',qty:2}:null};},
  block:({L})=>({emptyTitle:L('桌上没有可以拆的菜','Nothing to split')}),changed:clearMissing,
  view(ctx,st){
    const {L,data}=ctx,o=data.orders[st.table],lines=R.liveLines(o),qty=Object.values(st.picks).reduce((n,x)=>n+x,0);
    if(st.done)return {body:resultView({title:L(`已拆 ${st.done.qty} 份到 ${st.done.to}`,`Moved ${st.done.qty} items to ${st.done.to}`),text:L('厨房不会重新出单。做好的菜请自己送到对的桌。','The kitchen does not reprint. Deliver ready dishes to the right table.')}),footer:btn({label:L('完成','Done'),variant:'primary',action:'front-sheet-close'})};
    if(!lines.some(l=>!R.partBlock(l,'split')))return {body:stateView({title:L('桌上没有可以拆的菜','Nothing to split')})};
    const all=st.demo==='all'||lines.every(l=>(st.picks[l.id]||0)>=l.qty),moved=lines.filter(l=>st.picks[l.id]>0).map(l=>({...l,qty:st.picks[l.id]})),kept=lines.map(l=>({...l,qty:l.qty-(st.picks[l.id]||0)})).filter(l=>l.qty>0);
    const stop=t=>{const s=ctx.tableState(t);return s==='paying'?L('结账中','Checkout'):s==='prepaid'?L('先付桌','Pay-first'):s==='cleaning'?L('待清台','To clean'):data.orders[t.id].paid?L('已付清','Paid'):t.joinedTo?L('拼桌的副桌','Joined table'):'';};
    return {body:`${all?banner({tone:'warn',text:L('全部都要移走，请用转台。','To move everything, use Move table.'),actionHtml:btn({label:L('去转台','Move table'),variant:'text',size:'sm',action:'front-sheet',data:{sheet:'move',table:st.table}})}):''}<div class="front-two"><section class="front-bill"><h3>${st.table}<small>${L('拆几份过去','Choose quantities')}</small></h3>${list(lines.map(l=>{const b=R.partBlock(l,'split');return partRow(ctx,st,l,{why:b?L(...splitText[b]):''});}))}${keyValues([[L('留下','Stays'),money(R.orderTotals({lines:kept}).sub),'strong']])}</section><section class="front-bill"><h3>${st.to||L('新单','New bill')}<small>${qty} ${L('份','items')}</small></h3>${moved.length?billLines({lines:moved,L}):`<p class="front-muted">${L('左边选要拆的菜','Choose dishes on the left')}</p>`}${keyValues([[L('拆过去','Moves'),money(R.orderTotals({lines:moved}).sub),'strong']])}</section></div>${block(L('拆到哪一桌','Target table'),tablePick(ctx,st,{from:st.table,stopOf:stop,noteOf:bookedNote(ctx,L)}))}${effects([L('选空桌会先开桌；两桌各结各的','A free table is seated first. Each table pays separately')])}${reasonPicker(L,'split',st)}`,
      footer:cancelBtn(L)+goButton(L,st,{label:!qty?L('请选要拆的菜','Choose dishes'):!st.to?L('请选一张桌','Choose a table'):L(`拆 ${qty} 份到 ${st.to}`,`Move ${qty} to ${st.to}`),disabled:!qty||!st.to||all})};
  },
  do:{go(ctx,st){const why=needReason(ctx,st,'split');if(!why)return;submit(ctx,st,()=>{const t=tableOf(ctx,st.to),fresh=['idle','reserved'].includes(ctx.tableState(t)),qty=R.splitLines(ctx.data.orders,st.table,st.to,st.picks);if(fresh){Object.assign(t,{status:'dining',minutes:0,paid:0,reservation:''});ctx.data.orders[st.to].guests=1;}log(st.table,`拆单：${qty} 份到 ${st.to}，${why[0]}`,`Split ${qty} items to ${st.to}: ${why[1]}`);st.done={to:st.to,qty};ctx.render();repaintSheet(ctx,st);});}}
};
