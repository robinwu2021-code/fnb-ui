import test from 'node:test';import assert from 'node:assert/strict';
import * as R from './pages/front/rules.mjs';
import {seedOrders,setMeals} from './pages/front/data.mjs';
import front from './pages/front/index.mjs';
import {tables,tableState,visibleTables} from './workbenches/tables.mjs';
import {dishes} from './menu.mjs';
const line=(id,status,more={})=>({id,dishId:id,name:id,en:id,qty:2,unit:1000,spec:'',note:'',status,...more});
const seats=()=>[{id:'T1',seats:4,status:'dining',minutes:30,paid:0},{id:'T2',seats:4,status:'idle',minutes:0,paid:0},{id:'T3',seats:2,status:'idle',minutes:0,paid:0,joinedTo:'T1'}];
const ordersOf=ts=>Object.fromEntries(ts.map(t=>[t.id,R.makeOrder(t.id,t.seats)]));

test('合计：已退不算，赠送只算份数，旧状态不再出现',()=>{
  const t=R.orderTotals({lines:[line('a','served'),line('b','void'),line('c','sent',{gift:true})]});assert.equal(t.sub,2000);assert.equal(t.qty,4);assert.equal(R.orderTotals(undefined).due,0);
  const orders=seedOrders(tables,dishes);for(const o of Object.values(orders))for(const l of o.lines)assert.ok(['new','hold','sent','cooking','ready','served','void'].includes(l.status),l.status);
});
test('演示桌台七态都有，副桌跟主桌走',()=>{
  const orders=seedOrders(tables,dishes),seen=new Set(tables.map(t=>tableState(t,orders)));
  for(const s of ['idle','dining','bill','paying','prepaid','reserved','cleaning'])assert.ok(seen.has(s),s);
  assert.equal(tableState(tables.find(t=>t.id==='B03'),orders),'bill');
  const t=tables.find(x=>x.id==='A01');t.off=true;assert.equal(visibleTables({area:'all',status:'all',query:'A01'},orders).length,0);delete t.off;
});
test('送厨：后上变等叫；离线只标待同步，连线后补送且不重复',()=>{
  const o=R.makeOrder('T1',2),d={id:'9',name:'饭',en:'Rice',price:300,stock:null};
  R.addLine(o.lines,d);R.addLine(o.lines,d,{later:true});R.addLine(o.lines,d);assert.deepEqual(o.lines.map(l=>[l.qty,!!l.later]),[[2,false],[1,true]]);
  assert.equal(R.sendLines(o,{online:false}),3);assert.ok(o.lines.every(l=>l.status==='new'&&l.pendingSync));assert.equal(R.unsentQty(o),0);assert.equal(R.sendLines(o,{online:false}),0);
  R.addLine(o.lines,d);assert.equal(o.lines.length,3,'待同步的行不能再合并');
  assert.equal(R.syncLines(o),3);assert.deepEqual(o.lines.map(l=>l.status),['sent','hold','new']);assert.equal(R.syncLines(o),0);
  assert.equal(R.sendLines(o,{fail:[o.lines[2].id]}),0);assert.equal(o.lines[2].status,'new');
});
test('批量：不适用的跳过并报出来，催菜是标记不是状态',()=>{
  const ls=[line('a','sent'),line('b','ready'),line('c','cooking',{voidPending:true}),line('d','hold')],r=R.lineAction(ls,['a','b','c','d'],'rush');
  assert.deepEqual(r.done.map(l=>l.id),['a']);assert.equal(r.skipped.length,3);assert.equal(ls[0].status,'sent');assert.equal(ls[0].rushed,1);
  R.lineAction(ls,['d'],'fire');assert.equal(ls[3].status,'sent');R.lineAction(ls,['a','b'],'serve');assert.equal(ls[0].rushed,0);assert.equal(ls[1].status,'served');
});
test('退菜、赠送部分份数会拆行；秤重只能整道；撤回要整批没开始',()=>{
  const ls=[line('a','sent',{rushed:1}),line('w','cooking',{weighed:true})];const v=R.voidPart(ls,'a',1,['x','x']);assert.equal(v.status,'void');assert.equal(v.rushed,0);assert.deepEqual(ls.map(l=>l.qty),[1,1,2]);
  assert.throws(()=>R.takePart(ls,'w',1),/qty/);assert.throws(()=>R.takePart(ls,'a',5),/qty/);assert.equal(R.needsReview({status:'hold'}),false);assert.equal(R.needsReview({status:'served'}),true);
  const o={batch:2,lines:[line('a','served',{batch:1}),line('b','sent',{batch:2}),line('c','cooking',{batch:2})]};assert.equal(R.recallable(o).length,0);o.lines[2].status='sent';assert.equal(R.recallBatch(o),2);assert.equal(o.batch,1);
});
test('放台拦截和取消开桌',()=>{
  const o={lines:[line('a','cooking'),line('b','ready'),line('c','served',{voidPending:true})]};assert.deepEqual(R.releaseStops('paying',o).map(x=>x.kind),['settling','returns','cooking','ready']);assert.deepEqual(R.releaseStops('dining',{lines:[line('a','served')]}),[]);
  assert.equal(R.cancelStop('dining',{lines:[]}),'');assert.equal(R.cancelStop('dining',{lines:[line('a','new')]}),'cart');assert.equal(R.cancelStop('dining',{lines:[line('a','sent')]}),'ordered');
});
test('转台、并台：菜、拼桌跟着走，原桌待清台',()=>{
  let ts=seats(),os=ordersOf(ts);os.T1.lines=[line('a','sent')];R.moveTable(ts,os,'T1','T2');assert.equal(os.T2.lines.length,1);assert.equal(os.T2.table,'T2');assert.equal(ts[0].status,'cleaning');assert.equal(ts[2].joinedTo,'T2');assert.equal(os.T1.lines.length,0);
  ts=seats();os=ordersOf(ts);ts[1].status='dining';os.T1.lines=[line('a','sent'),line('n','new')];os.T2.lines=[line('b','served')];R.mergeOrders(ts,os,'T1','T2');assert.deepEqual(os.T2.lines.map(l=>l.id),['b','a']);assert.equal(os.T2.guests,8);assert.equal(ts[0].status,'cleaning');assert.equal(ts[2].joinedTo,undefined);
});
test('拆单：总份数和金额守恒，不能全拆，赠送和秤重不能拆',()=>{
  const os={A:{lines:[line('a','sent',{qty:3}),line('g','served',{gift:true}),line('w','served',{weighed:true})]},B:{lines:[]}},before=R.orderTotals(os.A).sub;
  assert.throws(()=>R.splitLines(os,'A','B',{}),/none/);assert.throws(()=>R.splitLines(os,'A','B',{g:1}),/blocked/);assert.throws(()=>R.splitLines(os,'A','B',{w:2}),/blocked/);
  assert.equal(R.splitLines(os,'A','B',{a:2}),2);assert.equal(R.orderTotals(os.A).sub+R.orderTotals(os.B).sub,before);
  assert.throws(()=>R.splitLines({A:{lines:[line('a','sent')]},B:{lines:[]}},'A','B',{a:2}),/all/);
});
test('收完款：菜没上完留在用餐中并标已付清，上完进待清台；清台一步变空闲',()=>{
  const ts=seats(),os=ordersOf(ts);os.T1.lines=[line('a','cooking')];assert.equal(R.settleTable(ts,os,'T1',{amount:2100}),'paid');assert.equal(ts[0].status,'dining');assert.equal(R.lockReason('dining',os.T1),'paid');
  os.T1.paid=false;os.T1.lines[0].status='served';assert.equal(R.settleTable(ts,os,'T1',{amount:2100}),'cleaning');assert.deepEqual(ts.map(t=>[t.status,t.paid]),[['cleaning',2100],['idle',0],['cleaning',0]]);R.cleanTable(ts,os,'T1');assert.equal(ts[0].status,'idle');assert.equal(ts[0].paid,0);
});
test('套餐：没选够、选满、换选、加价',()=>{
  const m=setMeals['15'];let p={};assert.equal(R.setMealStatus(m,p).left,6);p=R.setMealPick(m,p,'main','1');p=R.setMealPick(m,p,'main','2');assert.equal(R.setMealPick(m,p,'main','3'),p,'选满不动');assert.equal(R.setMealStatus(m,p).extra,2000);
  p=R.setMealPick(m,p,'cold','8');p=R.setMealPick(m,p,'cold','7');assert.deepEqual(p.cold,['7']);assert.equal(R.setMealPick(m,p,'staple','10'),p,'沽清不能选');
});
test('约定的跨组路由都在，每个独立页都有空、读取中、失败、离线、无权限',()=>{
  const routes=front.pages.map(p=>p.route);for(const r of ['front-returns','front-bookings','front-queue','front-takeout'])assert.ok(routes.includes(r),r);assert.ok(!routes.includes('front-sample'));
  for(const p of front.pages)if(p.route!=='front-index')for(const s of ['empty','loading','error','offline','denied'])assert.ok(p.states.some(x=>x[0]===s),p.route+' '+s);
});

test('后台设的口味和加料进到规格弹窗，规格价和加料一起算',()=>{
  const options={flavors:[{id:'f1',name:'辣度',en:'Spice',must:true,max:1,def:1,options:[['不辣','No'],['微辣','Mild']]}],addons:[{id:'a1',name:'加蛋',en:'Egg',price:300}]};
  const g=R.dishGroups({price:1000},{options});assert.deepEqual(g.map(x=>x.id),['f-f1','extra']);
  assert.deepEqual(R.defaultPicks(g),{'f-f1':{1:1}});assert.equal(R.specOf({price:1000},g,{}),null);
  assert.equal(R.specOf({price:1000},g,{'f-f1':{0:1},extra:{a1:2}}).unit,1600);
  const d={price:1000,skus:[{key:'k',price:2000,stock:5,choices:[{label:'大'}]}]},h=R.dishGroups(d,{options});
  const hit=R.specOf(d,h,{sku:{k:1},'f-f1':{0:1},extra:{a1:1}});assert.equal(hit.unit,2300);assert.equal(hit.skuKey,'k');
  assert.deepEqual(R.picksFromSpec(g,'标准 · 微辣'),{'f-f1':{1:1}});
});
