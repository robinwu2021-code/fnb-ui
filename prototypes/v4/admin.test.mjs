import test from 'node:test';
import assert from 'node:assert/strict';
import {validateEntry} from './workbenches/admin.mjs';
test('products require bilingual names, cent precision and whole stock',()=>{const good={name:'新菜',en:'New dish',price:'28.50',stock:20};assert.equal(validateEntry('product',good,{}),true);for(const patch of [{name:''},{en:''},{price:'1.001'},{price:'-1'},{stock:1.5},{stock:-1}])assert.throws(()=>validateEntry('product',{...good,...patch},{}));});
test('出错时指出是哪一格',()=>{try{validateEntry('product',{name:'a',en:'b',price:'x',stock:1});assert.fail();}catch(e){assert.equal(e.field,'price');}});
test('菜品放进菜单只改草稿：不重复、不动位置、不碰已发布的版本',async()=>{
  const {syncProductMenus}=await import('./workbenches/admin.mjs'),live={items:['p']};
  const menus=[{id:'a',items:['p','q'],live},{id:'b',items:['p'],live},{id:'c',items:[],live:null}];
  syncProductMenus(menus,'p',['a','c']);syncProductMenus(menus,'p',['a','c']);
  assert.deepEqual(menus.map(m=>m.items),[['p','q'],[],['p']]);assert.deepEqual(menus[1].live,{items:['p']});
});
test('系统管理导航：每一项都有页面，旧的分类、餐牌、库存盘点不再各留一份',async()=>{
  const {managementGroups}=await import('./components/management.mjs'),{manageViews}=await import('./pages/kitchen/manage-views.mjs'),kitchen=(await import('./pages/kitchen/index.mjs')).default;
  const items=managementGroups.flatMap(g=>g[3]),ids=items.map(x=>x[0]);assert.equal(new Set(ids).size,ids.length);
  for(const [id,,,action] of items){if(action==='admin-tab')assert.ok(id==='specs'||manageViews[id],id);if(action==='page-open')assert.ok(kitchen.pages.some(p=>p.route===id),id);}
  for(const p of kitchen.pages)assert.ok(ids.includes(p.route),p.route+' 没有入口');
  for(const old of ['areas','categories','stock','devices'])assert.ok(!ids.includes(old));
});
