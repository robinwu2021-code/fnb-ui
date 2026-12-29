import {readFileSync} from 'node:fs';
import test from 'node:test';import assert from 'node:assert/strict';
import * as rules from './components/rules.mjs';
import * as lib from './components/index.mjs';
import {librarySections,libraryPanel,typeScale,typeWeights} from './components/gallery-library.mjs';
import {defaults} from './model.mjs';
import {dishes} from './menu.mjs';
import {appHeader} from './components/chrome.mjs';
import {tables,tableState,renderTables} from './workbenches/tables.mjs';
import {dishGroups,specOf} from './pages/front/rules.mjs';
const {money,toFen,keypadPress,quickCash,cashChange,splitEven,toTableState,toLineState,specSet,specMissing,specExtra,specRule}=rules;
const L=(zh,en)=>zh,E=(zh,en)=>en;
test('金额：分、负数、输入与找零',()=>{
  assert.equal(money(123400),'¥1,234.00');assert.equal(money(-500),'−¥5.00');
  assert.equal(toFen('12.5'),1250);assert.equal(toFen('0.05'),5);for(const x of ['','1.234','a','-1'])assert.equal(toFen(x),null);
  assert.deepEqual(quickCash(5460),[5460,6000,10000]);assert.equal(cashChange(6000,5460),540);assert.equal(cashChange(5000,5460),null);assert.equal(cashChange(null,0),null);
  assert.deepEqual(splitEven(10000,3),[3334,3333,3333]);assert.throws(()=>splitEven(100,0));
});
test('数字键盘',()=>{
  const type=(keys,o)=>[...keys].reduce((v,k)=>keypadPress(v,k,o),'');
  assert.equal(type('012.345'),'12.34');assert.equal(type('.5'),'0.5');assert.equal(type('01234',{mode:'pin'}),'0123');assert.equal(type('1.2',{mode:'number'}),'12');
  assert.equal(keypadPress('12','back'),'1');assert.equal(keypadPress('12','clear'),'');
});
test('桌台七态与旧数据',()=>{
  assert.equal(rules.tableStates7.length,7);assert.deepEqual(toTableState('paid'),{state:'cleaning',paid:true});assert.equal(toTableState('prepaid').paid,true);assert.throws(()=>toTableState('x'));
  assert.deepEqual(toLineState({status:'queued'}),{status:'new',pendingSync:true});assert.equal(toLineState({status:'rush'}).rushed,1);
  for(const state of ['bill','paying','prepaid'])assert.equal(tableState({id:'Z',status:state},{Z:{lines:[]}}),state);
  assert.ok(tables.length);
});
test('规格：必选单选不可取消，多选不超上限，缺项与加价',()=>{
  const g=[{id:'size',min:1,max:1,options:[{id:'s'},{id:'l',price:2000}]},{id:'top',min:0,max:2,options:[{id:'a',price:100,max:2},{id:'b',price:300},{id:'c',off:true}]}];
  assert.deepEqual(specMissing(g,{}),['size']);let p=specSet(g,{},'size','s',1);p=specSet(g,p,'size','l',1);assert.deepEqual(p.size,{l:1});assert.equal(specSet(g,p,'size','l',0),p);
  p=specSet(g,p,'top','a',2);assert.equal(specSet(g,p,'top','b',1),p);assert.equal(specSet(g,p,'top','c',1),p);assert.equal(specExtra(g,p),2200);assert.equal(specRule(g[0],L),'必选');
});
test('组件转义文字和属性',()=>{
  const x='<img src=x onerror=1>"';
  for(const html of [lib.btn({label:x,action:'a',data:{id:x}}),lib.tag(x),lib.banner({title:x}),lib.stateView({title:x,text:x}),lib.field({label:x,name:'n',value:x}),lib.card({title:x}),lib.chips({label:x,action:'a',items:[{value:x,label:x}]})])assert.doesNotMatch(html,/<img|="[^"]*<img/);
});
test('组件页：每个分区中英文都能画，没有空值漏出',()=>{
  assert.equal(librarySections.length,14);
  for(const f of [L,E])for(const [id] of librarySections){const html=libraryPanel({L:f,s:defaults,dishes,section:id});assert.ok(html.length>200,id);assert.doesNotMatch(html,/undefined|NaN|\[object/,id);}
});
test('桌台页：只有七态，旧的「已结账」并进待清台，筛选数量对得上',()=>{
  const orders=Object.fromEntries(tables.map(t=>[t.id,{lines:[],guests:t.seats}])),draw=(status='all')=>renderTables({L,orders,selected:'B03',area:'all',status,query:''});
  const html=draw();assert.doesNotMatch(html,/已结账|待送厨|开台|undefined|NaN/);assert.match(html,/已付清/);
  for(const [key,name] of rules.tableStates7){const n=tables.filter(t=>tableState(t,orders)===key).length;assert.ok(html.includes(`<span>${name}</span><small>${n}</small>`),key);assert.equal(draw(key).split('data-action="inspect-table"').length-1,n,key);}
  assert.equal(tableState({id:'Z',status:'paid'},{}),'cleaning');
});
test('点单行：旧状态换成统一名，保留原来的动作',()=>{
  const row=(status,batch=false)=>lib.orderLine({id:'l1',name:'鱼',en:'Fish',qty:2,unit:100,spec:'标准 / Regular',status},defaults,L,false,batch);
  assert.match(row('new'),/data-action="qty" data-id="l1" data-delta="-1"/);assert.doesNotMatch(row('new'),/ui-tag/);
  assert.match(row('queued'),/未送出.*待同步/);assert.doesNotMatch(row('queued'),/data-action/);
  assert.match(row('rush'),/待制作.*催 1/);assert.match(row('sent'),/data-action="rush".*data-action="served"/);assert.match(row('served'),/已上/);assert.doesNotMatch(row('served'),/data-action/);
  assert.match(row('sent',true),/data-line-select="l1"/);assert.doesNotMatch(row('served',true),/data-line-select/);
});
test('点餐页规格：三种规格数据都能算出单价，没选够不放行',()=>{
  const d={id:'x',price:4800};let g=dishGroups(d);const size=g.find(x=>x.options.some(o=>o.price===2000)),large=size.options.find(o=>o.price===2000),need=g.filter(x=>x.min>0).reduce((p,x)=>specSet(g,p,x.id,x.options[0].id,1),{});
  assert.equal(specOf(d,g,{}),null);assert.equal(specOf(d,g,need).unit,4800);
  const big=specOf(d,g,specSet(g,need,size.id,large.id,1));assert.equal(big.unit,6800);assert.match(big.spec,/大份/);assert.equal(big.skuKey,'');
  g=dishGroups(d,{custom:{name:'温度',en:'Temp',values:'冷:0,热:2.5'}});const hot=specOf(d,g,specSet(g,{},'custom','1',1));assert.equal(hot.unit,5050);assert.match(hot.spec,/热/);
  const k={id:'k',price:100,skus:[{key:'a',price:100,stock:1,choices:[{label:'小'}]},{key:'b',price:300,stock:5,choices:[{label:'大'},{label:'冷'}]}]};
  g=dishGroups(k,{usedOf:key=>key==='a'?1:0});assert.equal(specOf(k,g,{}),null);assert.equal(g[0].options[0].off,true);
  const b=specOf(k,g,specSet(g,{},'sku','b',1));assert.equal(b.unit,300);assert.equal(b.skuKey,'b');assert.match(b.spec,/大.*冷/);
});
test('A、B 组要的可选参数：不传时和原来一样',()=>{
  const t={source:'A03',minutes:1,lines:[{name:'鱼',en:'Fish',qty:1,state:'wait'},{name:'饭',en:'Rice',qty:1,state:'ready'}]};
  assert.doesNotMatch(lib.kitchenTicket(t,{L}),/line-actions/);assert.equal(lib.kitchenTicket(t,{L,lineActions:l=>l.state==='wait'?'<b>go</b>':''}).split('line-actions').length,2);
  const tile={id:'A1',area:'',seats:2,status:'dining'};assert.match(lib.tableTile({...tile,paid:true,marks:[['拼 <B02>','info']]},{L}),/已付清.*ui-tag info">拼 &lt;B02&gt;/);assert.doesNotMatch(lib.tableTile(tile,{L}),/ui-tt-flags/);
  assert.match(lib.dishCard({...dishes[0],set:true},defaults,L,0),/套餐 · 选菜/);
  const head=x=>appHeader({L,s:defaults,navigation:()=>'',...x});assert.match(head({}),/消息 2</);assert.match(head({notices:5}),/消息 5</);assert.match(head({notices:0}),/消息</);
});
test('二维码只是示意：同值同图，状态齐全；套餐内容写规则、加价和状态',()=>{
  const qr=(value,state)=>lib.qrCard({value,state,L});assert.equal(qr('a'),qr('a'));assert.notEqual(qr('a'),qr('b'));
  for(const s of ['valid','expired','revoked'])assert.match(qr('a',s),/示意，不能扫/);assert.match(qr('a','none'),/未生成/);assert.throws(()=>qr('a','x'));
  const html=lib.comboLines({L,groups:[{name:'主菜',en:'Main',min:1,max:1,items:[{name:'鱼',en:'Fish',extra:1000,state:'cooking'}]},{name:'饮品',en:'Drinks',items:[]}]});
  assert.match(html,/选 1 份.*×1.*制作中.*\+¥10\.00.*还没有菜/);
});
test('柱状图：高度按比例，空、全 0、负数、选中都对',()=>{
  const items=[{label:'10:00',value:50,text:'¥50'},{label:'11:00',value:100,text:'¥<100>'},{label:'12:00',value:0}],html=lib.barChart({items,label:'营业额',selected:'10:00',L});
  assert.match(html,/height:50%/);assert.match(html,/height:100%/);assert.match(html,/¥&lt;100&gt;/);assert.equal(html.split('class="selected"').length,2);assert.match(html,/<li>10:00 ¥50<\/li>/);assert.doesNotMatch(html,/NaN|undefined|data-action/);
  for(const x of [[],[{label:'a',value:0}]])assert.match(lib.barChart({items:x,L}),/暂无数据/);
  assert.match(lib.barChart({items:[{label:'a',value:-50},{label:'b',value:50}],L}),/class="neg" style="bottom:0%;height:50%"/);
  assert.match(lib.barChart({items,selected:1,action:'day',L}),/class="selected" data-action="day" data-id="1" aria-pressed="true"/);assert.throws(()=>lib.barChart({items,tone:'x'}));
});
test('二维码（只有码）：标明示例，过期盖住',()=>{
  assert.match(lib.qrCode({text:'a',label:'付款',L}),/aria-label="付款 · 示例".*>示例</);assert.match(lib.qrCode({text:'a',state:'expired',L}),/已过期<.*<small>示例/);assert.match(lib.qrCode({text:'a',L:E}),/Sample/);assert.throws(()=>lib.qrCode({state:'x'}));
});

test('字体规范：样式里不写死字号字重，NearGo 把每个旧数字都归到规范档位',()=>{
  const read=f=>readFileSync(new URL(f,import.meta.url),'utf8'),near=read('./tokens/neargo.css'),files=['ui.css',...['admin','controls','gallery','lib','recipes'].map(x=>`components/${x}.css`),'pages/front/front.css','pages/kitchen/kitchen.css','pages/cashier/cashier.css','tokens/pocket.css','tokens/neargo.css'];
  for(const f of files){const css=read('./'+f);assert.doesNotMatch(css,/font-size:[^;}v]*\d+px/,f);assert.doesNotMatch(css,/font-weight:\d/,f);for(const [,name] of css.matchAll(/var\(--([fw]\d+)/g))assert.match(near,new RegExp(`--${name}:var\\(--type-`),`${f} ${name}`);}
  for(const [k,px] of typeScale)assert.match(near,new RegExp(`--type-${k}:calc\\(${px}px`));for(const [k,w] of typeWeights)assert.match(near,new RegExp(`--type-${k}:${w}`));
});
test('默认字体是 Pocket 的 GlobalOne UI，三种粗细的文件都在，且没有浏览器会拒收的竖排表',()=>{
  assert.equal(defaults.font,'globalone');const css=readFileSync(new URL('./tokens/theme.css',import.meta.url),'utf8'),files=[...css.matchAll(/font-weight:(\d+);[^}]*url\((fonts\/[^)]+)\)/g)];assert.deepEqual(files.map(x=>x[1]),['400','500','600']);
  for(const [,,f] of files){const b=readFileSync(new URL('./tokens/'+f,import.meta.url)),tables=Array.from({length:b.readUInt16BE(4)},(_,i)=>b.toString('latin1',12+16*i,16+16*i));assert.ok(tables.includes('glyf'),f);assert.ok(!tables.includes('vmtx'),f);}
});
