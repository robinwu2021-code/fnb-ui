import test from 'node:test';
import assert from 'node:assert/strict';
import {dishes} from './menu.mjs';
import {addItem} from './model.mjs';
import {setup,setupSnapshot,replaceSetup,prepareDishes,isOrderable,menuChanges,publishStep,pendingChanges,comboProblems,sources,boardColumns,setLine,takeQty,findLine,sellOut,restoreDish,setLeft,soldState,slotProblem,tableCodes,hooks} from './pages/kitchen/data.mjs';
import kitchen from './pages/kitchen/index.mjs';
import {manageViews} from './pages/kitchen/manage-views.mjs';
import {setDemo} from './pages/kitchen/kit.mjs';

const cats=['热销','招牌','凉菜','热菜','主食','汤羹','饮品','套餐','甜品'].map(c=>[c,c]);
prepareDishes(dishes,cats);const start=setupSnapshot(),dishes0=structuredClone(dishes);
const reset=()=>{replaceSetup(start);dishes.splice(0,dishes.length,...structuredClone(dishes0));};
const table=(id,o={})=>({id,area:'hall',seats:4,status:'idle',minutes:0,reservation:'',paid:0,x:0,y:0,...o});
function context(lang='zh'){
  const log=[],orders={A01:{lines:[]},A03:{lines:[]}};addItem(orders.A03.lines,dishes.find(d=>d.name==='水煮鱼'),{qty:3});orders.A03.lines[0].status='sent';
  return {log,L:(a,b)=>lang==='en'?b:a,s:{lang},online:true,params:{},route:'',render(){},toast:a=>log.push(a),drawer:o=>log.push(['drawer',o]),closeDrawer:()=>log.push('closed'),confirm:async()=>true,go(){},
    data:{tables:[table('A01'),table('A03',{status:'dining'})],tableAreas:[['all','全部','All'],['hall','大厅','Hall']],dishes,categories:cats,orders},tableState:t=>t.status,store:{get:(_,f)=>f,set(){}}};
}
const formEl=(id='')=>({dataset:{id},querySelector:()=>({set textContent(x){this.t=x;formEl.error=x;},scrollIntoView(){}})});
const views={...manageViews,...Object.fromEntries(kitchen.pages.map(p=>[p.route,p]))};

test('19 页的每个演示状态都画得出来，中英文都没有 undefined',()=>{
  reset();assert.equal(Object.keys(views).length,19);
  for(const [id,p] of Object.entries(views))for(const lang of ['zh','en']){
    const states=[...p.head(context(lang)).matchAll(/<option value="([\w-]+)"/g)].map(m=>m[1]);assert.ok(['empty','loading','error','offline','denied'].every(x=>states.includes(x)),id);
    for(const st of states){setDemo(id,st);const html=p.head(context(lang))+p.render(context(lang));assert.doesNotMatch(html,/undefined|NaN|\[object/,`${id} ${st} ${lang}`);
      for(const [,kind,name] of html.matchAll(/data-(action|input|form)="(kitchen-[^"]+)"/g))assert.ok(kitchen[kind+'s'][name],`${id}: ${name} 没有处理函数`);}
    setDemo(id,'normal');
  }
});
test('离线时按钮停用，也执行不了；沽清除外',async()=>{
  reset();const ctx=context();setDemo('fees','offline');assert.match(views.fees.render(ctx),/kitchen-fee-on[^>]*disabled/);
  const on=setup.fees.tea.on;await kitchen.actions['kitchen-fee-on']({dataset:{id:'tea'}},ctx);assert.equal(setup.fees.tea.on,on);setDemo('fees','normal');
  setDemo('kitchen-soldout','offline');views['kitchen-soldout'].render(ctx);const d=dishes.find(d=>d.stock>0&&!d.skus?.length);await kitchen.forms['kitchen-sold-off']({until:'today'},ctx,formEl(d.id));assert.equal(d.stock,0);assert.deepEqual(setup.soldoutQueue,[d.id]);setDemo('kitchen-soldout','normal');views.fees.render(ctx);
});
test('菜单改动是草稿，发布后点餐页才换',()=>{
  reset();const m=setup.menus[0],d=dishes.find(d=>d.id===m.items.at(-1));setup.menus.slice(1).forEach(x=>x.off=true);
  assert.equal(isOrderable(d),true);m.hidden=[d.id];assert.equal(isOrderable(d),true);assert.equal(menuChanges(m).length,1);
  publishStep('menus',{dishes,cats:structuredClone(cats),stamp:'x'});assert.equal(isOrderable(d),false);assert.equal(pendingChanges().menus.length,0);
  d.off=true;m.hidden=[];publishStep('menus',{dishes,cats:structuredClone(cats),stamp:'x'});assert.equal(isOrderable(d),false,'下架的菜不能点');
});
test('套餐分组不完整时发布失败，旧菜单照旧',()=>{
  reset();const c=setup.combos.find(c=>c.dishId);assert.ok(c);c.groups[0].items=[];assert.ok(comboProblems(c,dishes).length);const old=structuredClone(setup.menus[0].live);
  assert.throws(()=>publishStep('menus',{dishes,cats:structuredClone(cats),stamp:'x'}),/combo/);assert.deepEqual(setup.menus[0].live,old);
});
test('出品按每道菜算：同一张单的菜可以在不同栏，部分份数会拆行',()=>{
  reset();const ctx=context(),{orders}=ctx.data;addItem(orders.A03.lines,dishes.find(d=>d.name==='拍黄瓜'),{qty:1});orders.A03.lines[1].status='sent';
  const id=orders.A03.lines[0].id;assert.equal(setLine(findLine(id,orders).raw,'cooking'),true);
  const c=boardColumns(sources({A03:orders.A03},dishes)),has=(col,s)=>col.some(t=>t.table==='A03'&&t.lines.some(l=>l.status===s));assert.ok(has(c.wait,'sent')&&has(c.cooking,'cooking'));
  const part=takeQty(findLine(id,orders),1);assert.equal(part.qty,1);assert.equal(orders.A03.lines[0].qty,2);assert.throws(()=>takeQty(findLine(id,orders),9));
  assert.equal(setLine({id:'z',status:'void'},'ready'),false);
});
test('沽清、恢复、限量',()=>{
  reset();const d=dishes.find(d=>d.stock>10);sellOut(d);assert.equal(soldState(d),'out');restoreDish(d);assert.ok(d.stock>0);setLeft(d,3);assert.equal(soldState(d),'limited');setLeft(d,0);assert.equal(soldState(d),'out');assert.throws(()=>setLeft(d,-1));
});
test('营业时段：重叠和跨夜',()=>{assert.equal(slotProblem([['11:00','14:00'],['17:00','02:00']]),null);assert.ok(slotProblem([['11:00','14:00'],['13:00','15:00']]));assert.ok(slotProblem([['01:00','09:00'],['20:00','02:00']]));assert.ok(slotProblem([]));});
test('批量加桌：重号整批不加；成功的有空账单',async()=>{
  reset();const ctx=context(),made=[];hooks.onTable=t=>made.push(t.id);views.tables.render(ctx);const add=v=>kitchen.forms['kitchen-table-add']({area:'hall',prefix:'a',start:'1',count:'2',seats:'4',...v},ctx,formEl());
  await add();assert.equal(ctx.data.tables.length,2);assert.match(formEl.error,/A01/);await add({seats:'0'});assert.match(formEl.error,/座位/);
  await add({start:'10'});assert.deepEqual(made,['A10','A11']);assert.deepEqual(tableCodes('b',9,2),['B09','B10']);
});
test('使用中的桌不能停用或删除',async()=>{reset();const ctx=context();views.tables.render(ctx);for(const a of ['kitchen-table-off','kitchen-table-del'])await kitchen.actions[a]({dataset:{id:'A03'}},ctx);const t=ctx.data.tables.find(t=>t.id==='A03');assert.ok(t&&!t.off);await kitchen.actions['kitchen-table-del']({dataset:{id:'A01'}},ctx);assert.equal(ctx.data.tables.length,1);});
