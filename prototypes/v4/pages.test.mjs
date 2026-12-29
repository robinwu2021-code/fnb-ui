import test from 'node:test';import assert from 'node:assert/strict';
import {checkModule,createRegistry,loadRegistry,parseHash,toHash,entryPlaces,moduleIds} from './pages/registry.mjs';
import {createPageHost} from './pages/host.mjs';
import {managementGroups} from './components/management.mjs';
const page=(route,more={})=>({route,title:['页','Page'],render:()=>'<p>ok</p>',...more});
const mod=(id,pages,more={})=>({id,title:['组','Group'],pages,...more});
const L=zh=>zh;
const hostFor=(registry,more={})=>createPageHost({registry,sidebar:()=>'<nav></nav>',base:{L,render(){},toast(){},openRoute(){},...more}});

test('三个目录都能加载，没有问题',async()=>{const r=await loadRegistry();assert.deepEqual(r.problems,[]);assert.deepEqual(r.modules.map(m=>m.id),moduleIds);for(const p of r.pages)assert.equal(r.owner(p.route),p.moduleId);});
test('检查：路由前缀、重复、标题、render、入口位置、动作前缀',()=>{
  assert.deepEqual(checkModule(mod('front',[page('front-a')]),'front'),[]);
  const bad=(pages,more)=>checkModule(mod('front',pages,more),'front').join('\n');
  assert.match(bad([page('kitchen-a')]),/路由要写成/);assert.match(bad([page('front-A')]),/路由要写成/);
  assert.match(bad([page('front-a'),page('front-a')]),/路由重复/);
  assert.match(bad([page('front-a',{title:['只有中文']})]),/title/);assert.match(bad([page('front-a',{render:null})]),/缺 render/);
  assert.match(bad([page('front-a',{shell:'rail'})]),/shell/);assert.match(bad([page('front-a',{entry:{place:'topbar'}})]),/入口位置/);
  assert.match(bad([page('front-a',{actions:{save(){}}})]),/要以 front- 开头/);assert.match(bad([page('front-a')],{forms:{'front-x':1}}),/不是函数/);
  assert.match(checkModule(undefined,'front')[0],/default/);
});
test('一个目录坏了只停用它自己',async()=>{
  const r=await loadRegistry(async id=>{if(id==='front')throw Error('语法错误');return {default:mod(id,[page(id+'-a')])};});
  assert.match(r.problems.join(),/front: 语法错误/);assert.deepEqual(r.pages.map(p=>p.route),['kitchen-a','cashier-a']);
  assert.equal(r.owner('front-a'),'front');assert.equal(r.page('front-a'),null);assert.match(hostFor(r).render('front-a'),/页面打不开/);
});
test('入口：每个位置都能放，管理导航归组且不改原数组',()=>{
  const r=createRegistry([{id:'front',mod:mod('front',[page('front-a',{entry:entryPlaces.map(place=>({place}))}),page('front-b',{entry:{place:'manage',group:'store',label:['乙','B']}}),page('front-c')])}]);
  for(const place of entryPlaces)assert.ok(r.entries(place).some(e=>e.route==='front-a'),place);
  const before=JSON.stringify(managementGroups),groups=r.managementGroups(managementGroups);
  assert.equal(JSON.stringify(managementGroups),before);
  assert.deepEqual(groups.find(g=>g[0]==='store')[3].at(-1),['front-b','乙','B','page-open']);
  assert.deepEqual(groups.at(-1),['front','组','Group',[['front-a','页','Page','page-open']]]);
  assert.equal(JSON.stringify(groups).includes('front-c'),false);
  assert.deepEqual(createRegistry([]).managementGroups(managementGroups),managementGroups);
});
test('地址参数来回转换',()=>{
  assert.deepEqual(parseHash('#front-split?table=A03&n=2'),{route:'front-split',params:{table:'A03',n:'2'}});assert.deepEqual(parseHash('#tables'),{route:'tables',params:{}});
  assert.equal(toHash('front-split',{table:'A 3',x:null,y:''}),'front-split?table=A+3');assert.equal(parseHash('#'+toHash('front-a',{q:'包间&1'})).params.q,'包间&1');
});
test('处理函数参数顺序一律是 值、ctx、元素；换页触发 leave 和 enter',()=>{
  const log=[],base={toast(){}};
  const r=createRegistry([{id:'front',mod:mod('front',[page('front-a',{enter:c=>log.push('enter a '+c.params.table),leave:()=>log.push('leave a'),
    actions:{'front-go':(el,ctx)=>log.push([el.dataset.id,ctx.route])},inputs:{'front-q':(v,ctx,el)=>log.push([v,ctx.route,el.type])}}),page('front-b',{enter:()=>log.push('enter b')})])}]);
  const host=hostFor(r,base);host.sync('#front-a?table=A03');host.sync('#front-a?table=A03');
  assert.equal(host.click({dataset:{action:'front-go',id:'7'}}),true);assert.equal(host.click({dataset:{action:'checkout'}}),false);
  const field=(type,x)=>{const el={type,dataset:{input:'front-q'},...x};return {target:{closest:()=>el}};};
  assert.equal(host.input(field('search',{value:'鱼'})),true);assert.equal(host.input(field('checkbox',{value:'on',checked:false})),true);assert.equal(host.input({...field('search',{value:'y'}),isComposing:true}),false);
  host.sync('#front-b');
  assert.deepEqual(log,['enter a A03',['7','front-a'],['鱼','front-a','search'],[false,'front-a','checkbox'],'leave a','enter b']);
});
test('页面 render 抛错时显示错误状态，不影响外壳',()=>{
  const r=createRegistry([{id:'front',mod:mod('front',[page('front-a',{render(){throw Error('<坏了>');}})])}]),old=console.error;console.error=()=>{};
  try{const html=hostFor(r).render('front-a');assert.match(html,/这个页面出错了/);assert.match(html,/&lt;坏了&gt;/);}finally{console.error=old;}
});
