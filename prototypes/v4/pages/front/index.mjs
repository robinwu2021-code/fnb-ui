// 堂食前台：A1–A18。桌台页和点餐页在 workbenches，这里是弹窗、独立页面和它们的动作。
import {btn,banner,card,chips} from '../../components/index.mjs';
import {demo} from './demo.mjs';
import {baseStates,openSheet,closeSheet,sheetActions,sheetInputs,soonTag} from './sheet.mjs';
import {dockStates,dockState,selectable} from './dock.mjs';
import {lineAction,recallBatch,mainTable,lockReason} from './rules.mjs';
import {log,prepaid,takeouts,deliveries,returns} from './data.mjs';
import * as onTable from './sheets-table.mjs';
import * as onDish from './sheets-dish.mjs';
import {scanSheet,noticeSheet,decideSheet,returnsPage,recordsPage} from './service.mjs';
import {bookingSheet,seatSheet,bookingsPage,partySheet,queuePage} from './arrivals.mjs';
import {prepaidPay,prepaidCancel,prepaidPage,takeoutNew,takeoutHand,takeoutVoid,takeoutPage,rejectSheet,deliveryPage} from './takeaway.mjs';

const sheets={open:onTable.openTable,guests:onTable.editGuests,clean:onTable.cleanTable,release:onTable.releaseTable,cancel:onTable.cancelOpen,move:onTable.moveTable,join:onTable.joinTables,merge:onTable.mergeTable,split:onTable.splitBill,
  spec:onDish.specSheet,'set-meal':onDish.setMeal,void:onDish.voidDish,gift:onDish.giftDish,short:onDish.shortDish,scan:scanSheet,notices:noticeSheet,decide:decideSheet,booking:bookingSheet,seat:seatSheet,party:partySheet,
  'prepaid-pay':prepaidPay,'prepaid-cancel':prepaidCancel,'takeout-new':takeoutNew,'takeout-hand':takeoutHand,'takeout-void':takeoutVoid,reject:rejectSheet};
const statesOf=d=>[...baseStates.filter(x=>!(d.skip||[]).includes(x[0])),...(d.states||[])];

// —— 总览 ——  [编号, 中, 英, 以后开放, [[小标题, 类型, 键, 参数]]]；类型 page 页面、sheet 弹窗、demo 工作台状态
const at=state=>ctx=>({table:ctx.data.tables.find(t=>!t.joinedTo&&ctx.tableState(t)===state)?.id});
const A03=()=>({table:'A03'}),firstId=(rows,test)=>()=>({id:(rows.find(test)||rows[0]).id});
const blockStates=baseStates.filter(x=>['normal','loading','error','denied'].includes(x[0]));
const catalog=[
  ['A1','桌台','Tables',0,[['桌台页','Tables page','demo','tables',baseStates]]],
  ['A2','开桌、改人数、清台、放台','Seat, guests, clean, release',0,[['开桌','Seat','sheet','open',at('idle')],['改人数','Guests','sheet','guests',A03],['清台','Clean','sheet','clean',at('cleaning')],['客人离开、放台','Release','sheet','release',A03],['取消开桌','Cancel seating','sheet','cancel',()=>({table:'A08'})]]],
  ['A3','桌单','Table order',0,[['桌单侧栏','Order dock','demo','dock',[...blockStates.slice(0,1),['empty','空','Empty'],...blockStates.slice(1),['offline','离线','Offline'],...dockStates]],['缺货处理','Out of stock','sheet','short',ctx=>({table:'A03',lines:ctx.data.orders.A03?.lines.find(l=>l.short)?.id||''})]]],
  ['A4','点菜、规格口味加料','Menu & options',0,[['菜单','Menu','demo','menu',baseStates],['规格弹窗','Options','sheet','spec',()=>({table:'A03',dish:'1'})]]],
  ['A5','套餐选菜','Set meals',1,[['选菜','Choose','sheet','set-meal',()=>({table:'A03',dish:'15'})]]],
  ['A6','退菜','Void dishes',0,[['退菜','Void','sheet','void',A03],['退菜申请','Requests','page',returnsPage],['审核','Review','sheet','decide',()=>({...firstId(returns,r=>r.state==='pending')(),kind:'ok'})]]],
  ['A7','赠送','Gift',0,[['赠送','Gift','sheet','gift',A03]]],
  ['A8','转台与拼桌','Move & join',0,[['转台','Move','sheet','move',A03],['拼桌','Join','sheet','join',A03]]],
  ['A9','并台','Merge bills',0,[['并台','Merge','sheet','merge',A03]]],
  ['A10','拆单','Split bill',0,[['拆单','Split','sheet','split',A03]]],
  ['A11','预订','Bookings',1,[['预订','Bookings','page',bookingsPage],['新增预订','New booking','sheet','booking',()=>({})],['到店入座','Seat booking','sheet','seat',()=>({booking:'b2'})]]],
  ['A12','候位','Waitlist',0,[['候位','Waitlist','page',queuePage],['取号','Add party','sheet','party',()=>({})],['选桌入座','Seat party','sheet','seat',()=>({party:'q1'})]]],
  ['A13','先付后吃','Prepaid orders',0,[['先付单','Orders','page',prepaidPage,()=>({table:'C03'})],['去付款','Pay','sheet','prepaid-pay',()=>({table:'C03'})],['撤单','Cancel','sheet','prepaid-cancel',()=>({id:(prepaid.find(p=>p.stage==='unpaid')||prepaid[0]).no})]]],
  ['A14','外带','Takeout',0,[['外带','Takeout','page',takeoutPage],['代客点单','New order','sheet','takeout-new',()=>({})],['交餐','Hand over','sheet','takeout-hand',firstId(takeouts,t=>t.state==='ready')],['作废','Void','sheet','takeout-void',firstId(takeouts,t=>t.state==='ready'&&t.pay==='due')]]],
  ['A15','外送','Delivery',1,[['外送','Delivery','page',deliveryPage],['拒单','Reject','sheet','reject',firstId(deliveries,d=>d.state==='new')]]],
  ['A16','扫码入桌','QR join',1,[['扫码入桌','QR join','sheet','scan',A03]]],
  ['A17','服务提醒','Service alerts',0,[['提醒','Alerts','sheet','notices',()=>({})]]],
  ['A18','桌台纪录','Table log',0,[['纪录','Log','page',recordsPage]]]];

const indexPage={
  route:'front-index',title:['前台画面总览','Front of house screens'],entry:{place:'manage'},
  render(ctx){
    const {L}=ctx,dirty=!ctx.online||Object.values(demo).some(v=>v!=='normal');
    const part=(x,i,no)=>{const [zh,en,kind,ref,arg]=x,def=kind==='sheet'?sheets[ref]:ref,states=kind==='demo'?arg:kind==='sheet'?statesOf(def):def.states;return `<section class="front-block"><h3>${L(zh,en)}</h3>${chips({label:L(zh,en),action:'front-show',data:{no,part:i},value:'',items:states.map(([value,a,b])=>({value,label:value==='normal'?L('打开','Open'):L(a,b)}))})}</section>`;};
    return `<div class="front-stack">${banner({text:L('每个画面都可以从这里打开，后面的标签直接看那个状态。真实入口在桌台页、点餐页和「更多」里。','Open any screen here. Chips jump straight to that state.')})}${dirty?banner({tone:'warn',text:L('现在有演示状态开着，其他页面会受影响。','A demo state is active and affects other pages.'),actionHtml:btn({label:L('恢复正常','Reset'),size:'sm',variant:'text',action:'front-normal'})}):''}<div class="front-line"><span>${L('网络','Network')}<small>${L('影响所有页面；送厨会排队，恢复后补送','Affects every page')}</small></span>${btn({label:ctx.online?L('改成离线','Go offline'):L('恢复连线','Go online'),action:'front-network'})}</div>${catalog.map(([no,zh,en,soon,parts])=>card({title:`${no} ${L(zh,en)}`,extra:soon?soonTag(L):'',body:parts.map((x,i)=>part(x,i,no)).join('')})).join('')}</div>`;
  }
};

const mainId=(ctx,id)=>mainTable(ctx.data.tables,ctx.data.tables.find(t=>t.id===id))?.id||id;
function show(ctx,name,params,state='normal'){ctx.dismiss();return openSheet(ctx,sheets[name],params,state);}
function reset(ctx){for(const k of Object.keys(demo))delete demo[k];dockState.notice='';ctx.setOnline(true);}
/** 当前桌；锁住时提示并返回 null。 */
function editable(ctx){const id=ctx.data.activeTable,o=ctx.data.orders[id],why=lockReason(ctx.tableState(ctx.data.tables.find(t=>t.id===id)),o);if(why==='paying'){ctx.toast('结账中，不能改','Locked during checkout');return null;}return {id,o};}
const words={rush:['催','Rushed'],serve:['上','Served'],hold:['等叫','On hold'],fire:['叫起','Fired']};
const actions={...sheetActions,
  'front-sheet'(el,ctx){const {sheet,state,action:_,...params}=el.dataset;params.table=mainId(ctx,params.table||ctx.data.activeTable);show(ctx,sheet,params,state);},
  'front-bill'(el,ctx){closeSheet(ctx);ctx.checkout(el.dataset.table);},
  'front-open-order'(el,ctx){ctx.openOrder(el.dataset.table);},'front-open-table'(el,ctx){ctx.openTables(el.dataset.table);},
  'front-line-pick'(el,ctx){const {selection}=dockState,{id}=el.dataset;selection.has(id)?selection.delete(id):selection.add(id);ctx.render();},
  'front-line-all'(_,ctx){for(const l of ctx.data.orders[ctx.data.activeTable].lines)if(selectable(l))dockState.selection.add(l.id);ctx.render();},
  'front-line-none'(_,ctx){dockState.selection.clear();ctx.render();},
  'front-notice-clear'(_,ctx){dockState.notice='';if(demo.dock==='partial')demo.dock='normal';ctx.render();},
  'front-line-act'(el,ctx){
    const it=editable(ctx);if(!it)return;let {name,id}=el.dataset;const {L}=ctx;
    if(!ctx.online&&name!=='serve'){ctx.toast('离线时厨房收不到，连线后再试','The kitchen cannot be reached offline');return;}
    let ids=id?[id]:[...dockState.selection];if(name==='fire-all'){name='fire';ids=it.o.lines.filter(l=>l.status==='hold').map(l=>l.id);}
    const {done,skipped}=lineAction(it.o.lines,ids,name),n=done.reduce((s,l)=>s+l.qty,0),[zh,en]=words[name];
    dockState.notice=skipped.length?L(`${zh}了 ${done.length} 道，${skipped.length} 道没做：${skipped.map(l=>l.name).join('、')} 现在的状态不适用`,`${en} ${done.length}, skipped ${skipped.length}: ${skipped.map(l=>l.en).join(', ')}`):'';
    dockState.selection.clear();if(done.length)log(it.id,`${zh}：${done.map(l=>l.name).join('、')}`,`${en}: ${done.map(l=>l.en).join(', ')}`);ctx.render();if(!skipped.length)ctx.toast(`已${zh} ${n} 份`,`${en} ${n}`);
  },
  async 'front-recall'(el,ctx){
    ctx.dismiss();const {L}=ctx,id=el.dataset.table,o=ctx.data.orders[id];if(!await ctx.confirm({title:L('撤回上一批？','Recall the last batch?'),text:L('厨房还没开始做，菜会回到「未送出」。','Not started yet. Dishes go back to Not sent.'),ok:L('撤回','Recall')}))return;
    const n=recallBatch(o);if(n)log(id,'撤回上一批','Recalled last batch');ctx.render();ctx.toast(n?'已撤回，可以改了再送':'厨房已经开始做，不能撤回',n?'Recalled':'Already started, cannot recall');
  },
  'front-ask-bill'(el,ctx){ctx.dismiss();const t=ctx.data.tables.find(x=>x.id===el.dataset.table),on=t.status!=='bill';t.status=on?'bill':'dining';log(t.id,on?'顾客要结账':'取消待结账',on?'Guest asked for the bill':'Bill request undone');ctx.render();ctx.toast(on?`${t.id} 待结账`:`${t.id} 回到用餐中`,on?`${t.id} bill due`:`${t.id} dining`);},
  'front-network'(_,ctx){ctx.setOnline(!ctx.online);},'front-normal'(_,ctx){reset(ctx);},
  'front-show'(el,ctx){
    const {no,part,value}=el.dataset,[,,kind,ref,arg,more]=catalog.find(x=>x[0]===no)[4][part];
    if(kind==='sheet'){const params=arg(ctx);show(ctx,ref,{...params,table:params.table||ctx.data.activeTable},value);return;}
    if(value==='offline')ctx.setOnline(false);
    if(kind==='page'){demo[ref.route]=value;ctx.go(ref.route,arg?arg(ctx):{});return;}
    demo[ref]=value==='offline'||ref==='dock'&&value==='empty'?'normal':value;
    if(ref==='tables')ctx.openTables();else ctx.openOrder(ref==='dock'&&value==='empty'?'A08':'A03');
  }
};
/** 窄屏时详情排在列表下面：点了一行就滚到详情。 */
const pages=[indexPage,bookingsPage,queuePage,prepaidPage,takeoutPage,deliveryPage,returnsPage,recordsPage];
for(const p of pages)for(const [name,fn] of Object.entries(p.actions||{}))if(name.endsWith('-pick'))p.actions[name]=(el,ctx)=>{fn(el,ctx);const side=document.querySelector('.ui-split-side'),list=document.querySelector('.ui-split-main');if(side&&list&&side.getBoundingClientRect().top>=list.getBoundingClientRect().bottom)side.scrollIntoView({block:'nearest',behavior:'smooth'});};
export default {id:'front',title:['堂食前台','Front of house'],css:['front.css'],pages,actions,inputs:sheetInputs};
