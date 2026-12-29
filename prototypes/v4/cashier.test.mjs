import test from 'node:test';import assert from 'node:assert/strict';
import {allocate,quote,cashResult,storedPart,splitAmounts,splitProblem,refundable,paidPerLine,refundForPicks,refundLegs,refundState,countTotal,drawerExpected,changeRate} from './pages/cashier/calc.mjs';
import {newCheck,lockCheck,startAttempt,finishAttempt,stageOf,paidOf,leftOf,canCancel,cancelCheck,reopenDone,canCollect,startSplit,cancelSplit,canUnsplit} from './pages/cashier/check.mjs';
import {totals} from './model.mjs';
const sum=a=>a.reduce((n,x)=>n+x,0);
const line=(id,unit,qty,more={})=>({id,unit,qty,status:'served',...more});

test('按比例分：合计不变，除不尽的给余数大的',()=>{
  assert.deepEqual(allocate(100,[1,1,1]),[34,33,33]);assert.deepEqual(allocate(10,[0,0]),[0,0]);
  for(let i=1;i<200;i++){const out=allocate(i*37,[i,3,17,0]);assert.equal(sum(out),i*37);assert.equal(out[3],0);}
  assert.throws(()=>allocate(1.5,[1]));
});
test('试算：和点餐页的合计一致；赠送记 0、已退不算；优惠不会让应收变负',()=>{
  const lines=[line('a',8800,2),line('b',6800,1)],old=totals(lines,{member:true,coupon:true,activity:true});
  const q=quote(lines,{member:{percent:5},coupon:{min:20000,off:1000},activity:{min:10000,off:500}});
  assert.deepEqual([q.sub,q.service,q.discount,q.due],[old.sub,old.service,old.discount,old.due]);
  assert.equal(quote([line('a',1000,2,{gift:true}),line('b',500,1),line('c',900,1,{status:'void'})]).sub,500);
  assert.equal(quote([line('a',1000,1)],{coupon:{min:2000,off:500}}).discount,0);
  const all=quote([line('a',1000,1,{gift:true})]);assert.equal(all.allGift,true);assert.equal(all.due,0);
  assert.equal(quote([line('a',1000,1)],{member:{percent:60},percent:90}).due,0);
});
test('现金：不足、刚好、找零',()=>{
  assert.deepEqual(cashResult(9000,10000),{ok:false,change:0,short:1000});assert.deepEqual(cashResult(null,100),{ok:false,change:0,short:100});
  assert.deepEqual(cashResult(10000,10000),{ok:true,change:0,short:0});assert.equal(cashResult(20000,18765).change,1235);
  assert.equal(storedPart(50000,32000),32000);assert.equal(storedPart(1000,32000),1000);
});
test('分开付：三种分法合计都等于还要收的',()=>{
  assert.deepEqual(splitAmounts(10000,{way:'even',count:3}),[3334,3333,3333]);
  assert.deepEqual(splitAmounts(10000,{way:'amount',amounts:[2500]}),[2500,7500]);
  assert.equal(splitProblem(10000,{way:'amount',amounts:[12000]}),'over');assert.equal(splitProblem(10000,{way:'amount',amounts:[10000]}),'count');assert.equal(splitProblem(10000,{way:'amount',amounts:[0]}),'zero');
  assert.equal(splitProblem(10000,{way:'even',count:1}),'count');assert.equal(splitProblem(10000,{way:'even',count:21}),'count');assert.equal(splitProblem(1,{way:'even',count:2}),'zero');
  const lines=[{id:'a',qty:2,amount:10000},{id:'b',qty:1,amount:5000},{id:'c',qty:1,amount:3000}];
  const full={way:'dishes',lines,picks:[{a:1},{a:1,b:1}]};assert.equal(splitProblem(17111,full),null);
  const out=splitAmounts(17111,full);assert.equal(sum(out),17111);assert.ok(out[1]>out[0]);
  assert.equal(splitProblem(17111,{way:'dishes',lines,picks:[{a:1},{b:1}]}),'rest');assert.equal(splitProblem(17111,{way:'dishes',lines,picks:[{a:2},{}]}),'empty');
  assert.ok(sum(splitAmounts(17111,{way:'dishes',lines,picks:[{a:1},{b:1}]}))<17111,'没分完的不算到别人头上');
});
test('账单：锁桌、取消、收部分、结清',()=>{
  const lines=[line('a',10000,1)],bill=quote(lines),c=newCheck('A03');assert.equal(stageOf(c),'open');
  assert.throws(()=>lockCheck(newCheck('x'),{lines:[line('a',1,1,{status:'new'})],bill}),/unsent/);assert.throws(()=>lockCheck(newCheck('x'),{lines:[line('a',1,1,{voidPending:true})],bill}),/void-pending/);assert.throws(()=>lockCheck(newCheck('x'),{lines:[],bill}),/empty/);
  lockCheck(c,{lines,bill});assert.equal(stageOf(c),'unpaid');assert.equal(canCancel(c),true);
  cancelCheck(c);assert.equal(stageOf(c),'reopening');reopenDone(c);assert.equal(stageOf(c),'open');
  lockCheck(c,{lines,bill});startAttempt(c,{method:'cash',amount:4000});finishAttempt(c,'paid',{received:5000,change:1000});
  assert.equal(stageOf(c),'partial');assert.equal(leftOf(c),6500);assert.equal(canCancel(c),false);assert.throws(()=>cancelCheck(c),/paid/);
  assert.throws(()=>startAttempt(c,{method:'cash',amount:6501}),/amount/);
  startAttempt(c,{method:'scan',amount:6500});finishAttempt(c,'paid');assert.equal(stageOf(c),'settled');assert.equal(paidOf(c),10500);assert.equal(canCollect(c),false);
});
test('结果不明：禁止再收，只能查到已收或没收',()=>{
  const lines=[line('a',10000,1)],c=lockCheck(newCheck('A03'),{lines,bill:quote(lines)});
  startAttempt(c,{method:'scan',amount:10500});assert.throws(()=>startAttempt(c,{method:'cash',amount:10500}),/pending/);
  finishAttempt(c,'unknown');assert.equal(stageOf(c),'confirming');assert.equal(canCollect(c),false);assert.equal(canCancel(c),false);
  assert.throws(()=>startAttempt(c,{method:'cash',amount:10500}),/pending/);assert.throws(()=>finishAttempt(c,'cancelled'),/unknown/);assert.throws(()=>finishAttempt(c,'expired'),/unknown/);
  finishAttempt(c,'failed');assert.equal(stageOf(c),'unpaid');assert.equal(canCollect(c),true);
  startAttempt(c,{method:'scan',amount:10500});finishAttempt(c,'unknown');finishAttempt(c,'paid');assert.equal(stageOf(c),'settled');assert.equal(c.payments.length,1);
});
test('分开付：逐份收，收过一份不能取消分账',()=>{
  const lines=[line('a',10000,1)],c=lockCheck(newCheck('A03'),{lines,bill:quote(lines)});
  startSplit(c,{way:'even',count:3});assert.equal(canUnsplit(c),true);cancelSplit(c);startSplit(c,{way:'even',count:2});
  assert.throws(()=>startAttempt(c,{method:'cash',amount:100,share:'1'}),/share/);
  startAttempt(c,{method:'cash',amount:5250,share:'1'});finishAttempt(c,'failed');assert.equal(c.split.shares[0].state,'unpaid');
  startAttempt(c,{method:'cash',amount:5250,share:'1'});finishAttempt(c,'paid');assert.equal(stageOf(c),'partial');assert.throws(()=>cancelSplit(c),/paid/);
  assert.throws(()=>startAttempt(c,{method:'cash',amount:5250,share:'1'}),/share/);
  startAttempt(c,{method:'scan',amount:5250,share:'2'});finishAttempt(c,'paid');assert.equal(stageOf(c),'settled');
});
const order=()=>({lines:[line('a',3333,3),line('b',5000,1)],payments:[{id:'p1',method:'cash',amount:6000},{id:'p2',method:'scan',amount:8001}],refunds:[]});
test('退款：上限、按菜摊、先退电子付款',()=>{
  const o=order(),paid=paidPerLine(o);assert.equal(sum(Object.values(paid)),14001);
  let total=0;for(let i=0;i<3;i++){total+=refundForPicks(o,{a:1});o.lines[0].refunded=i+1;}assert.equal(total,paid.a,'分三次退完等于这一行付的钱');
  assert.throws(()=>refundForPicks(o,{a:1}),/qty/);
  const p=order();assert.equal(refundLegs(p,14002),null);assert.equal(refundLegs(p,0),null);assert.deepEqual(refundLegs(p,9000).map(l=>[l.payment,l.amount]),[['p2',8001],['p1',999]]);
  p.refunds.push({amount:9000,state:'unknown',legs:refundLegs(p,9000).map(l=>({...l,state:'unknown'}))});
  assert.equal(refundable(p),5001,'结果不明的也占额度');assert.deepEqual(refundLegs(p,5001).map(l=>[l.payment,l.amount]),[['p1',5001]]);assert.equal(refundLegs(p,5002),null);
  p.refunds[0].state='failed';assert.equal(refundable(p),14001);
});
test('退款状态由各笔推出',()=>{
  const s=(...x)=>refundState(x.map(state=>({state})));
  assert.equal(s('done','done'),'done');assert.equal(s('done','failed'),'partial');assert.equal(s('failed'),'failed');assert.equal(s('done','processing'),'processing');assert.equal(s('unknown','failed'),'unknown');
});
test('点钞与钱箱应有',()=>{
  assert.equal(countTotal({10000:3,5000:1,50:3,10:'2'}),35170);
  assert.equal(drawerExpected({float:50000,cashIn:12000,cashRefund:2000,moves:[{kind:'in',amount:1000},{kind:'out',amount:6000}]}),55000);
  assert.equal(changeRate(110,100),10);assert.equal(changeRate(5,0),null);
});

// —— 页面：每页 × 每种演示状态 × 角色 × 语言都能画出来，按钮都有处理函数 ——
import cashier from './pages/cashier/index.mjs';
import {demo,sceneOf} from './pages/cashier/common.mjs';
import {tables} from './workbenches/tables.mjs';
import {dishes} from './menu.mjs';
import {tableState} from './workbenches/tables.mjs';
const shellActions=['page-open','page-back'];
function fakeCtx(lang,route){
  const orders=Object.fromEntries(tables.map(t=>[t.id,{table:t.id,guests:2,lines:[],paidRecords:[],note:''}])),d=dishes[0];
  for(const id of ['A02','A03'])orders[id].lines.push({id:'x'+id,dishId:d.id,name:d.name,en:d.en,unit:d.price,qty:2,spec:'',note:'',status:'served'});
  return {L:(zh,en)=>lang==='en'?en:zh,s:{lang},online:true,params:{},route,data:{tables,dishes,orders,activeTable:'A03',selectedTable:'A03'},tableState:t=>tableState(t,orders),billOf:id=>totals(orders[id].lines,orders[id]),entries:()=>'',storeName:()=>lang==='en'?'Store':'店',render(){},toast(){},go(){}};
}
test('每页的每种状态都能画，不漏英文，按钮都接了处理函数',()=>{
  const known=new Set([...Object.keys(cashier.actions),...cashier.pages.flatMap(p=>Object.keys(p.actions||{})),...shellActions]);
  const inputs=new Set([...Object.keys(cashier.inputs),...cashier.pages.flatMap(p=>Object.keys(p.inputs||{}))]),forms=new Set([...Object.keys(cashier.forms),...cashier.pages.flatMap(p=>Object.keys(p.forms||{}))]);
  assert.equal(cashier.pages.length,14);
  for(const page of cashier.pages)for(const lang of ['zh','en']){
    const ctx=fakeCtx(lang,page.route);demo.scenes[page.route]='normal';demo.role='manager';
    const scenes=[...page.head(ctx).matchAll(/<option value="([^"]+)"/g)].map(m=>m[1]).filter(x=>!['server','cashier','lead','manager'].includes(x));
    for(const need of ['normal','empty','loading','error','offline','denied'])assert.ok(scenes.includes(need),page.route+' '+need);
    page.enter?.(ctx);
    for(const role of ['server','cashier','lead','manager'])for(const scene of scenes){
      demo.role=role;demo.scenes[page.route]=scene;assert.equal(sceneOf(page.route),scene);const html=page.head(ctx)+page.render(ctx),where=`${page.route} ${scene} ${role} ${lang}`;
      assert.doesNotMatch(html,/undefined|NaN|\[object/,where);
      if(lang==='en'){const zh=html.replace(/<[^>]+>/g,' ').match(/[\u4e00-\u9fff]+/);assert.equal(zh?.[0],undefined,where);}
      for(const [,name] of html.matchAll(/data-action="([^"]+)"/g))assert.ok(known.has(name),where+' 没有处理函数 '+name);
      for(const [,name] of html.matchAll(/data-input="([^"]+)"/g))assert.ok(inputs.has(name),where+' '+name);
      for(const [,name] of html.matchAll(/data-form="([^"]+)"/g))assert.ok(forms.has(name),where+' '+name);
    }
    page.leave?.(ctx);demo.scenes[page.route]='normal';
  }
  demo.role='cashier';
});

// —— 和堂食前台的数据约定对接 ——
import {settleTable,makeOrder,sendLines} from './pages/front/rules.mjs';
import {openCheckout,checkoutActions,liveCheck,checkOf} from './pages/cashier/checkout.mjs';
import {orders as history} from './pages/cashier/data.mjs';
function realCtx(){
  const list=[{id:'Z1',status:'dining',seats:4},{id:'Z2',status:'idle',seats:2,joinedTo:'Z1'}],orders={Z1:makeOrder('Z1',4),Z2:makeOrder('Z2',2)};
  const nodes={innerHTML:'',open:true,classList:{add(){}},querySelector:()=>({scrollTop:0}),querySelectorAll:()=>[]};
  globalThis.document={activeElement:null,querySelector:q=>q==='#modal'?nodes:null,querySelectorAll:()=>[],getElementById:()=>null};
  const ctx={...fakeCtx('zh','order'),data:{tables:list,dishes,orders,activeTable:'Z1',selectedTable:'Z1'},html:'',show(t,b,f){ctx.html=b+f;},drawer(){},closeDrawer(){},dismiss(){},confirm:async()=>true,openTables(){},openOrder(){},settleTable:(id,o)=>settleTable(list,orders,id,o)};
  return ctx;
}
const press=(ctx,name,dataset={})=>checkoutActions[name]({dataset},ctx);
const row=(id,status)=>({id,name:'甲',en:'A',unit:10000,qty:1,status,spec:''});
test('真的 settleTable：有菜没上留在用餐中，离开后待清台，新客人是新账单',async()=>{
  const ctx=realCtx(),{orders,tables:[t]}=ctx.data;demo.role='cashier';demo.scenes.checkout='normal';
  orders.Z1.lines=[row('a','new')];sendLines(orders.Z1,{online:true});
  openCheckout(ctx,'Z2');await press(ctx,'cashier-check-start');assert.equal(t.status,'paying');
  press(ctx,'cashier-pay-method',{value:'cash'});press(ctx,'cashier-cash-quick',{value:'20000'});await press(ctx,'cashier-pay-go');
  assert.equal(t.status,'dining');assert.equal(orders.Z1.paid,true);assert.equal(t.paid,10500);assert.match(ctx.html,/95\.00/);assert.equal(orders.Z1.paidRecords.length,1);
  press(ctx,'cashier-after',{value:'left'});assert.equal(t.status,'cleaning');assert.equal(ctx.data.orders.Z1.lines.length,0);
  assert.equal(history[0].bill.due,10500);assert.equal(liveCheck(ctx,'Z1').check.closed,true);
  ctx.data.orders.Z1=makeOrder('Z1',2);ctx.data.orders.Z1.lines=[row('b','served')];t.status='dining';
  assert.equal(liveCheck(ctx,'Z1').check.closed,false);
  openCheckout(ctx,'Z1');await press(ctx,'cashier-check-start');press(ctx,'cashier-pay-method',{value:'cash'});press(ctx,'cashier-cash-quick',{value:'10500'});await press(ctx,'cashier-pay-go');
  assert.equal(t.status,'cleaning');assert.equal(ctx.data.orders.Z1.lines.length,0);
  delete globalThis.document;
});
test('桌台已经是结账中：打开就是锁好的账单',()=>{
  const ctx=realCtx();ctx.data.tables[0].id='Z9';ctx.data.orders.Z9={...makeOrder('Z9',2),lines:[row('c','served')]};ctx.data.tables[0].status='paying';
  openCheckout(ctx,'Z9');assert.equal(checkOf('Z9').locked,true);assert.equal(checkOf('Z9').bill.due,10500);delete globalThis.document;
});

test('点餐页的预计应收和结账弹窗同一个数：整单折扣、其他券、服务费率',async()=>{
  const {billing}=await import('./model.mjs'),lines=[line('a',24400,1)],same=(deal,opt)=>assert.equal(totals(lines,{deal}).due,quote(lines,opt).due);
  same({percent:10,coupon:null},{percent:10});same({percent:0,coupon:{min:10000,off:2500}},{coupon:{min:10000,off:2500}});same({percent:0,coupon:{min:90000,off:2500}},{coupon:{min:90000,off:2500}});
  try{billing.serviceRate=.1;assert.equal(totals(lines).service,2440);same(null,{});billing.serviceRate=0;assert.equal(quote(lines).due,24400);same(null,{});}finally{billing.serviceRate=.05;}
});
