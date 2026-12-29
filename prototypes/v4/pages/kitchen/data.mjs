// 厨房与餐饮设定的演示数据和纯规则。刷新后恢复；切店由 admin.mjs 一起保存、还原。
// 桌、菜、点单用外壳的 ctx.data；这里只放它没有的设定，并在 prepareDishes 里给菜品补字段。金额一律是分。
import {billing} from '../../model.mjs';
import {toLineState} from '../../components/rules.mjs';

const min=60000,ago=m=>Date.now()-m*min;
const initial=()=>({
  // 规格：管价格和库存，生成 SKU。口味：不加价。加料：加价。三样分开。
  specs:[{id:'size',name:'份量',en:'Portion',values:'标准:0,大份:20',required:true},{id:'cup',name:'杯型',en:'Cup size',values:'中杯:0,大杯:4',required:true}],
  flavors:[
    {id:'f1',name:'辣度',en:'Spice level',must:true,max:1,off:false,options:[['不辣','No spice'],['微辣','Mild'],['正常','Normal'],['特辣','Extra hot']],def:2},
    {id:'f2',name:'忌口',en:'Leave out',must:false,max:3,off:false,options:[['不要葱','No scallion'],['不要香菜','No cilantro'],['不要蒜','No garlic']],def:-1},
    {id:'f3',name:'温度',en:'Temperature',must:true,max:1,off:false,options:[['去冰','No ice'],['少冰','Less ice'],['常温','Room temp'],['热','Hot']],def:1},
    {id:'f4',name:'甜度',en:'Sweetness',must:false,max:1,off:true,options:[['正常','Regular'],['少糖','Less sugar']],def:0}],
  addons:[{id:'a1',name:'加蛋',en:'Extra egg',price:300,off:false},{id:'a2',name:'加豆腐',en:'Extra tofu',price:600,off:false},{id:'a3',name:'加宽粉',en:'Extra noodles',price:800,off:false},{id:'a4',name:'加芝士',en:'Extra cheese',price:500,off:true}],
  combos:[
    {id:'c1',dishId:'',name:'双人套餐',en:'Set for two',mode:'fixed',price:16800,groups:[
      {id:'g1',name:'主菜',en:'Main',pick:1,items:[['宫保鸡丁',0],['小炒黄牛肉',1000],['水煮鱼',2000]]},{id:'g2',name:'凉菜',en:'Cold dish',pick:1,items:[['拍黄瓜',0],['夫妻肺片',800]]},{id:'g3',name:'饮品',en:'Drink',pick:2,items:[['酸梅汤',0],['鲜榨橙汁',600]]}]},
    {id:'c2',dishId:'',name:'四人套餐（草稿）',en:'Set for four (draft)',mode:'sum',price:0,groups:[{id:'g1',name:'主菜',en:'Main',pick:2,items:[['酸菜鱼',0]]},{id:'g2',name:'主食',en:'Staple',pick:1,items:[]}]}],
  stations:[
    {id:'hot',name:'热菜站',en:'Hot line',type:'cook',on:true,printer:'p2',backup:'p1',copies:1},{id:'cold',name:'凉菜站',en:'Cold line',type:'cook',on:true,printer:'p3',backup:'p2',copies:1},
    {id:'staple',name:'主食点心站',en:'Staples & dessert',type:'cook',on:true,printer:'p2',backup:'',copies:1},{id:'bar',name:'水吧',en:'Bar',type:'drink',on:true,printer:'p4',backup:'p1',copies:1},
    {id:'pack',name:'打包台',en:'Packing',type:'pack',on:true,printer:'',backup:'',copies:1},{id:'grill',name:'烧烤站',en:'Grill',type:'cook',on:false,printer:'',backup:'',copies:1}],
  printers:[{id:'p1',name:'前台小票机',en:'Front receipt',width:80,state:'ok'},{id:'p2',name:'热厨打印机',en:'Hot kitchen',width:80,state:'ok'},{id:'p3',name:'凉菜打印机',en:'Cold kitchen',width:58,state:'paper'},{id:'p4',name:'水吧打印机',en:'Bar printer',width:58,state:'offline'}],
  host:{id:'POS-01',lastSeen:0},hosts:['POS-01','POS-02','KDS-01'],
  jobs:[
    {id:'j1',title:'A08 · 凉菜单',en:'A08 · Cold ticket',stationId:'cold',printer:'p3',time:'12:41',copies:1,state:'failed',reason:['缺纸','Out of paper']},
    {id:'j2',title:'V01 · 饮品单',en:'V01 · Drinks ticket',stationId:'bar',printer:'p4',time:'12:38',copies:1,state:'failed',reason:['打印机离线','Printer offline']},
    {id:'j3',title:'A02 · 热菜单',en:'A02 · Hot ticket',stationId:'hot',printer:'p2',time:'12:36',copies:1,state:'unknown',reason:['已送出，没收到回应','Sent, no reply']},
    {id:'j4',title:'A03 · 热菜单',en:'A03 · Hot ticket',stationId:'hot',printer:'p2',time:'12:30',copies:1,state:'done',reason:null}],
  autoPrint:{kitchen:true,change:true,void:true,bill:false},
  menus:[
    {id:'daily',name:'堂食菜单',en:'Dine-in menu',items:[],hidden:[],order:[],time:{all:true,days:[1,2,3,4,5,6,0],from:'11:00',to:'22:00'},src:['staff','qr'],ful:['dine','takeout'],off:false,live:null,at:'12-27 21:40'},
    {id:'lunch',name:'午市菜单',en:'Lunch menu',items:[],hidden:[],order:[],time:{all:false,days:[1,2,3,4,5],from:'11:00',to:'14:00'},src:['staff'],ful:['dine'],off:false,live:null,at:'12-20 09:10'},
    {id:'delivery',name:'外送菜单',en:'Delivery menu',items:[],hidden:[],order:[],time:{all:true,days:[1,2,3,4,5,6,0],from:'11:00',to:'22:00'},src:['platform'],ful:['delivery'],off:false,live:null,at:''},
    {id:'night',name:'宵夜菜单',en:'Late-night menu',items:[],hidden:[],order:[],time:{all:false,days:[5,6],from:'21:00',to:'02:00'},src:['staff'],ful:['dine'],off:true,live:null,at:'11-30 18:00'}],
  dirty:{stations:[],options:[],combos:[]},
  pub:{when:'now',status:'idle',done:[],failed:'',at:'12-29 05:00'},
  soldoutQueue:[],
  board:{lateMin:10,passLateMin:5,muted:false},
  policy:{pay:'post',emptyMin:15,cleanStep:true,hold:'120',join:'staff',selfOpen:false,prepayMin:15,keepMin:90},prepayReady:false,
  fees:{service:{on:true,value:500},tea:{on:false,value:200},pack:{on:false,value:null},min:{on:false,value:null}},
  hours:{all:false,days:[1,2,3,4,5,6,0].map(d=>({d,open:d!==1,slots:d===5||d===6?[['11:00','02:00']]:[['11:00','14:00'],['17:00','22:00']]}))},
  special:[{id:'s1',date:'2027-01-01',off:true,slots:[],note:'元旦'},{id:'s2',date:'2027-02-05',off:false,slots:[['11:00','15:00']],note:'除夕提早打烊'},{id:'s3',date:'2027-02-06',off:true,slots:[],note:'春节'}],
  notices:[
    {id:'ready',name:'菜可以上了',en:'Dish ready',on:true,to:['waiter'],voice:true,text:'{桌号} 桌可以上菜'},{id:'bill',name:'顾客要求结账',en:'Bill requested',on:true,to:['cashier','waiter'],voice:true,text:'{桌号} 桌要结账'},
    {id:'rush',name:'催菜',en:'Rush',on:true,to:['kitchen'],voice:true,text:'{桌号} 桌催菜'},{id:'void',name:'申请退菜',en:'Void requested',on:true,to:['manager'],voice:false,text:'{桌号} 桌申请退菜'},
    {id:'short',name:'缺货停做',en:'Out of stock',on:true,to:['waiter','cashier'],voice:true,text:'{桌号} 桌有菜停做'},{id:'pickup',name:'外带可取',en:'Takeout ready',on:false,to:['cashier'],voice:false,text:'{取餐号} 号可以取餐'},
    {id:'join',name:'顾客扫码入桌',en:'Guest joining',on:null,to:[],voice:false,text:'{桌号} 桌有顾客等入桌'},{id:'call',name:'呼叫服务员',en:'Call waiter',on:null,to:[],voice:false,text:'{桌号} 桌呼叫服务员',future:true}],
  platforms:[{id:'mt',name:'美团外卖',en:'Meituan',linked:true,today:18},{id:'ele',name:'饿了么',en:'Ele.me',linked:true,today:7},{id:'dy',name:'抖音外卖',en:'Douyin',linked:false,today:0}],
  delivery:{busy:false,auto:true,prep:15},
  qr:{A01:{state:'valid',at:'12-01'},A02:{state:'valid',at:'12-01'},A03:{state:'valid',at:'12-01'},A05:{state:'revoked',at:'12-20'},B01:{state:'valid',at:'12-01'}},
  // 桌单以外的出品来源，补齐堂食数据里没有的状态
  tickets:[
    {id:'w012',source:'外带 012',en:'Takeout 012',kind:'takeout',no:'#2012',at:ago(6),lines:[{id:'w1',name:'宫保鸡丁',en:'Kung Pao Chicken',qty:1,spec:'微辣',status:'cooking'},{id:'w2',name:'米饭',en:'Steamed Rice',qty:2,status:'ready',readyAt:ago(2)}]},
    {id:'w009',source:'外带 009',en:'Takeout 009',kind:'takeout',no:'#2009',at:ago(19),lines:[{id:'w3',name:'麻婆豆腐',en:'Mapo Tofu',qty:1,status:'ready',readyAt:ago(7)}]},
    {id:'c01',source:'C02',kind:'table',no:'#1031',at:ago(2),mark:'add',lines:[{id:'c1',name:'酸菜鱼',en:'Pickled Fish',qty:1,status:'sent',added:true}]},
    {id:'b05',source:'V02 · 先付',en:'V02 · Prepaid',kind:'prepaid',paid:true,no:'#1029',at:ago(8),lines:[{id:'b1',name:'小炒黄牛肉',en:'Stir-fried Beef',qty:1,status:'cooking',remake:1},{id:'b2',name:'酸梅汤',en:'Plum Drink',qty:2,status:'sent',combo:['双人套餐','Set for two']}]},
    {id:'a06',source:'A06',kind:'table',no:'#1027',at:ago(5),lines:[{id:'a1',name:'水煮鱼',en:'Sichuan Boiled Fish',qty:1,status:'void'}]}]
});
/** 当前门店的设定。用 replaceSetup 换内容，不要换对象，页面都握着这一个。 */
export const setup=initial();
export const setupSnapshot=()=>structuredClone(setup);
/** 服务费改了，点餐、桌台和结账一起跟着算；已锁桌的账单不变。 */
export function applyFees(){const f=setup.fees.service;billing.serviceRate=f.on&&f.value!=null?f.value/10000:0;}
export function replaceSetup(next){for(const k of Object.keys(setup))delete setup[k];Object.assign(setup,structuredClone(next));applyFees();timers.clear();baseline=false;}
/** 外壳给的回调：新桌要有空账单。由 admin.mjs 填。 */
export const hooks={onTable:()=>{}};

const stationOf={招牌:'hot',热菜:'hot',汤羹:'hot',凉菜:'cold',主食:'staple',甜品:'staple',饮品:'bar'};
/** 给共用菜品补出品站、口味、加料、上下架，并填好供应菜单（已发布的带 live）。只在开始时调一次。 */
export function prepareDishes(dishes,cats){
  for(const d of dishes){
    d.stationId??=d.name==='红糖糍粑'?'':stationOf[d.category]||'';
    d.flavorIds??=d.category==='饮品'?['f3']:d.tags?.includes('辣')?['f1','f2']:[];
    d.addonIds??=['主食','招牌'].includes(d.category)?['a1','a3']:[];
    d.off??=false;d.limited??=d.stock>0&&d.stock<=10;if(d.stock===0){d.soldUntil??='today';d.stockBefore??=20;}
  }
  const byName=n=>dishes.find(d=>d.name===n)?.id;
  for(const c of setup.combos){c.dishId||=c.id==='c1'?byName(c.name)||'':'';for(const g of c.groups)g.items=g.items.map(([n,x])=>[byName(n)||n,x]);}
  const ids=dishes.map(d=>d.id),order=cats.map(c=>c[0]).filter(c=>c!=='热销'),[daily,lunch,delivery,night]=setup.menus;
  daily.items=[...ids];lunch.items=ids.slice(0,8);delivery.items=[];night.items=ids.slice(3,7);
  for(const m of setup.menus){m.order=[...order];if(m.id!=='delivery')m.live=liveOf(m);}
  lunch.hidden=lunch.items.slice(-1);            // 午市菜单留一项未发布的改动
}

// —— 供应菜单与发布 ——
export const liveOf=m=>structuredClone({name:m.name,items:m.items,hidden:m.hidden,order:m.order,time:m.time,src:m.src,ful:m.ful});
export const menuItems=m=>m.items.filter(id=>!m.hidden.includes(id));
/** 点餐页能不能点：没下架，且在某份启用菜单「已发布」的版本里。 */
export const isOrderable=(d,menus=setup.menus)=>!d.off&&menus.some(m=>!m.off&&m.live&&m.live.items.includes(d.id)&&!(m.live.hidden||[]).includes(d.id));
/** 一份菜单还没发布的改动：[[中, 英]]。 */
export function menuChanges(m){
  if(m.off)return [];
  if(!m.live)return m.items.length?[['新菜单','New menu']]:[];
  const a=new Set(menuItems(m)),b=new Set(m.live.items.filter(id=>!m.live.hidden.includes(id))),same=(x,y)=>JSON.stringify(x)===JSON.stringify(y),out=[];
  const add=[...a].filter(x=>!b.has(x)).length,cut=[...b].filter(x=>!a.has(x)).length;
  if(add)out.push([`加 ${add} 道菜`,`${add} added`]);if(cut)out.push([`减 ${cut} 道菜`,`${cut} removed`]);
  if(!same(m.order,m.live.order)||!add&&!cut&&!same(menuItems(m),m.live.items.filter(id=>!m.live.hidden.includes(id))))out.push(['改了排序','Reordered']);
  if(!same(m.time,m.live.time))out.push(['改了供应时间','Hours changed']);
  if(!same([m.src,m.ful],[m.live.src,m.live.ful]))out.push(['改了渠道','Channels changed']);
  if(m.name!==m.live.name)out.push(['改了名称','Renamed']);
  return out;
}
export const publishSteps=[['stations','出品站','Stations'],['options','口味与加料','Flavors & add-ons'],['combos','套餐','Combos'],['menus','供应菜单','Menus']];
export function pendingChanges(){
  return {...setup.dirty,menus:setup.menus.flatMap(m=>menuChanges(m).map(([a,b])=>[`${m.name}：${a}`,`${m.en||m.name}: ${b}`]))};
}
export const pendingCount=()=>Object.values(pendingChanges()).reduce((n,x)=>n+x.length,0);
export function markDirty(step,zh,en){if(!setup.dirty[step].some(x=>x[0]===zh))setup.dirty[step].push([zh,en]);}
/** 发布一步；套餐分组不完整时抛错，前面成功的保留。 */
export function publishStep(step,{dishes,cats,stamp,forceFail=false}){
  if(forceFail)throw Error(step);
  if(step==='menus'){
    const used=setup.menus.filter(m=>!m.off).flatMap(menuItems),bad=setup.combos.find(c=>c.dishId&&used.includes(c.dishId)&&comboProblems(c,dishes).length);
    if(bad)throw Error('combo:'+bad.name);
    for(const m of setup.menus)if(!m.off&&(m.items.length||m.live)&&menuChanges(m).length){m.live=liveOf(m);m.at=stamp;}
    // 点餐页的分类顺序跟着第一份菜单走
    const order=setup.menus.find(m=>!m.off&&m.live)?.live.order||[];cats.sort((a,b)=>rank(a[0],order)-rank(b[0],order));
  }else setup.dirty[step]=[];
}
const rank=(name,order)=>name==='热销'?-1:order.includes(name)?order.indexOf(name):99;

// —— 套餐 ——
export function comboProblems(c,dishes){
  const out=[];if(!c.groups.length)out.push(['还没有分组','No groups yet']);
  for(const g of c.groups){
    const items=g.items.filter(([id])=>dishes.some(d=>d.id===id)),live=items.filter(([id])=>!dishes.find(d=>d.id===id).off);
    if(live.length<g.pick)out.push([`「${g.name}」要选 ${g.pick} 道，只有 ${live.length} 道能选`,`"${g.en||g.name}" needs ${g.pick}, only ${live.length} available`]);
    if(live.length<items.length)out.push([`「${g.name}」里有菜已下架`,`"${g.en||g.name}" contains a delisted dish`]);
  }
  return out;
}
export function comboPrice(c,dishes){
  if(c.mode==='fixed')return c.price;
  return c.groups.reduce((n,g)=>n+g.items.map(([id,x])=>(dishes.find(d=>d.id===id)?.price||0)+x).sort((a,b)=>a-b).slice(0,g.pick).reduce((a,b)=>a+b,0),0);
}

// —— 出品：按每道菜算 ——
/** 菜品行 id → {at 送厨时间, readyAt, servedAt, fresh}；桌单本身没有时间，第一次看到时记下。 */
export const timers=new Map();
const demoMinutes={A02:13,A03:4,B02:7,V01:3};
let baseline=false;
export function lineTime(line,source=''){
  if(!timers.has(line.id))timers.set(line.id,{at:line.at||(baseline?Date.now():ago(demoMinutes[source]??3)),fresh:baseline});
  return timers.get(line.id);
}
export const minutesSince=(t,now=Date.now())=>Math.max(0,Math.floor((now-t)/min));
/** 所有出品来源统一成 [{id,source,no,kind,paid,lines:[{raw,status,…}]}]；raw 是原始行，改状态直接改它。 */
export function sources(orders,dishes){
  const out=[];
  for(const [id,o] of Object.entries(orders)){
    const lines=o.lines.filter(l=>!['new','queued','hold'].includes(l.status));
    if(!lines.length)continue;
    const seen=lines.map(l=>lineTime(l,id)),at=Math.min(...seen.map(t=>t.at));
    const fresh=lines.map((l,i)=>seen[i].fresh&&toLineState(l).status==='sent'&&l.id);
    out.push({id:'t:'+id,source:id,kind:'table',table:id,no:'#30'+id,at,mark:fresh.every(Boolean)?'new':fresh.some(Boolean)?'add':'',lines:lines.map((l,i)=>view(l,dishes,seen[i],id,!!fresh[i]))});
  }
  baseline=true;
  for(const t of setup.tickets)out.push({...t,raw:t,lines:t.lines.map(l=>view(l,dishes,{at:t.at,readyAt:l.readyAt,servedAt:l.servedAt},t.source,l.added))});
  return out;
}
function view(raw,dishes,time,source,added){
  const l=toLineState(raw),d=dishes.find(x=>x.id===l.dishId)||dishes.find(x=>x.name===l.name);
  const unsure=d&&d.category==='套餐';
  return {...l,raw,added,readyAt:time.readyAt||raw.readyAt||time.at,servedAt:time.servedAt||0,at:time.at,dish:d,stationId:unsure?'':d?.stationId||'',source};
}
/** 按 id 找原始菜品行和它所在的单。 */
export function findLine(id,orders){
  for(const o of [...Object.values(orders),...setup.tickets]){const raw=o.lines.find(l=>l.id===id);if(raw)return {raw,list:o.lines,owner:o};}
  return null;
}
/** 只处理其中几份时，把这几份拆成单独一行；全部处理就用原来那行。 */
export function takeQty({raw,list},qty){
  if(!Number.isInteger(qty)||qty<1||qty>raw.qty)throw Error('qty');
  if(qty===raw.qty)return raw;
  const part={...raw,id:globalThis.crypto.randomUUID(),qty};raw.qty-=qty;list.splice(list.indexOf(raw)+1,0,part);
  if(timers.has(raw.id))timers.set(part.id,{...timers.get(raw.id),fresh:false});
  return part;
}
/** 看板三栏。一张单里各道菜状态不同时，分别出现在各自的栏。 */
export function boardColumns(all,{station='all'}={}){
  const mine=all.map(t=>({...t,lines:t.lines.filter(l=>(station==='all'||l.stationId===station)&&!l.raw.acked&&!l.short)})).filter(t=>t.lines.length);
  const live=t=>t.lines.filter(l=>['sent','cooking'].includes(l.status));
  const pick=states=>mine.map(t=>({...t,lines:t.lines.filter(l=>states.includes(l.status))})).filter(t=>t.lines.length);
  const wait=mine.map(t=>{const w=t.lines.filter(l=>l.status==='sent'),v=t.lines.filter(l=>l.status==='void'),allVoid=!live(t).length&&!t.lines.some(l=>l.status==='ready')&&v.length>0;return {...t,allVoid,lines:w.length||allVoid?[...w,...v]:[]};}).filter(t=>t.lines.length);
  const cooking=pick(['cooking']),done=pick(['ready']).map(t=>({...t,readyAt:Math.max(...t.lines.map(l=>l.readyAt))})).sort((a,b)=>b.readyAt-a.readyAt);
  const old=(a,b)=>a.at-b.at;
  return {wait:wait.sort(old),cooking:cooking.sort(old),done};
}
/** 改一道菜的状态；不合法的跳转不改并返回 false。 */
const next={sent:['cooking','ready'],cooking:['ready','sent'],ready:['cooking','served','sent'],served:['ready']};
export function setLine(raw,to){
  const from=toLineState(raw);if(!next[from.status]?.includes(to))return false;
  if(from.rushed)raw.rushed=from.rushed;
  raw.status=to;const t=timers.get(raw.id)||{at:Date.now()};t.fresh=false;
  if(to==='ready'&&from.status!=='served')t.readyAt=raw.readyAt=Date.now();
  if(to==='served'){t.servedAt=raw.servedAt=Date.now();raw.rushed=0;}
  timers.set(raw.id,t);return true;
}

// —— 沽清与限量：stock 为 0 是沽清，null 是不限量；limited 表示按剩余份数卖 ——
export const soldState=d=>d.stock===0?'out':d.limited?'limited':'on';
export function sellOut(d,until='today'){if(d.stock!==0)d.stockBefore=d.stock;d.stock=0;d.soldUntil=until;d.skus?.forEach(k=>{k.before??=k.stock;k.stock=0;});}
export function restoreDish(d,left=d.stockBefore??null){d.stock=left;d.limited=left!=null&&left<=10;d.soldUntil='';d.skus?.forEach(k=>{k.stock=k.before??k.stock;delete k.before;});if(d.skus?.length)d.stock=d.skus.reduce((n,k)=>n+k.stock,0);}
export function setLeft(d,left){if(!Number.isInteger(left)||left<0||left>9999)throw Error('left');if(left===0)return sellOut(d);d.stock=left;d.limited=true;d.soldUntil='';}

// —— 营业时间 ——
const toMin=t=>{const m=/^([01]?\d|2[0-3]):([0-5]\d)$/.exec(t);return m?m[1]*60+ +m[2]:null;};
export const overnight=([a,b])=>toMin(b)<toMin(a);
/** 一天的时段有没有问题；没有返回 null，有返回 [中, 英]。 */
export function slotProblem(slots){
  const list=slots.map(([a,b])=>[toMin(a),toMin(b)]);
  if(!list.length)return ['至少填一段时间','Add at least one period'];
  if(list.some(([a,b])=>a==null||b==null))return ['时间写成 11:00 这样','Use a time such as 11:00'];
  if(list.some(([a,b])=>a===b))return ['开始和结束不能一样','Start and end must differ'];
  const spans=list.map(([a,b])=>[a,b<a?b+1440:b]).sort((x,y)=>x[0]-y[0]);
  for(let i=1;i<spans.length;i++)if(spans[i][0]<spans[i-1][1])return ['两段时间重叠了','Periods overlap'];
  if(spans.at(-1)[1]-1440>spans[0][0])return ['跨夜的时间和当天第一段重叠了','Overnight period overlaps the first one'];
  return null;
}
/** 批量加桌：「A」从 10 号加 3 张 → A10 A11 A12。 */
export function tableCodes(prefix,start,count){return Array.from({length:count},(_,i)=>prefix.toUpperCase()+String(start+i).padStart(2,'0'));}
export const inUse=state=>state!=='idle';
