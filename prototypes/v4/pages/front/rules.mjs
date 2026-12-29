// 堂食前台的纯规则：不碰 DOM，可直接测试。桌台、点餐页和 front 页面共用。金额一律用「分」。
import {addItem,totals} from '../../model.mjs';
import {toTableState,isServing} from '../../components/rules.mjs';
import {specMissing,specExtra} from '../../components/rules.mjs';

const uid=()=>globalThis.crypto.randomUUID();
const sum=(list,f)=>list.reduce((n,x)=>n+f(x),0);
export const makeOrder=(table,guests)=>({table,guests,lines:[],member:false,coupon:false,activity:false,paidRecords:[],note:'',batch:0});

// —— 算钱 ——
export const liveLines=o=>(o?.lines||[]).filter(l=>l.status!=='void');
/** 账单合计：已退的不算，赠送的算份数不算钱。 */
export function orderTotals(o){const live=liveLines(o);return {...totals(live.filter(l=>!l.gift),o||{}),qty:sum(live,l=>l.qty)};}
export const unsentQty=o=>sum((o?.lines||[]).filter(l=>l.status==='new'&&!l.pendingSync),l=>l.qty);
export const readyQty=o=>sum((o?.lines||[]).filter(l=>l.status==='ready'),l=>l.qty);

// —— 桌台 ——
export const mainTable=(tables,t)=>t?.joinedTo?tables.find(x=>x.id===t.joinedTo)||t:t;
export const joinedTables=(tables,id)=>tables.filter(t=>t.joinedTo===id);
/** 七态之一；拼桌的副桌跟主桌。有菜的桌至少是「用餐中」。 */
export function tableStateOf(t,orders,tables=[]){
  const m=mainTable(tables,t),{state}=toTableState(m.status);
  return isServing(state)||state==='cleaning'||!orders[m.id]?.lines.length?state:'dining';
}
/** 开了桌 10 分钟还没点菜。 */
export const idleSeated=(t,o,state)=>state==='dining'&&!o?.lines.length&&t.minutes>=10;
/** 整单锁住、不能改的原因；空字符串＝可以改。 */
export const lockReason=(state,o)=>state==='paying'?'paying':o?.paid?'paid':'';

// —— 点菜 ——
/** 加进未送出；规格、备注、单价、先后都一样的合并。later＝等叫。返回那一行。 */
export function addLine(lines,d,{later=false,...rest}={}){
  const hidden=lines.filter(l=>l.status==='new'&&(!!l.later!==later||l.pendingSync));
  hidden.forEach(l=>{l.status='other';});
  try{addItem(lines,d,rest);}finally{hidden.forEach(l=>{l.status='new';});}
  const key=l=>l.dishId===d.id&&l.status==='new'&&!hidden.includes(l)&&l.spec===(rest.spec||'')&&l.note===(rest.note||'')&&(l.skuKey||'')===(rest.skuKey||'');
  const hit=lines.filter(key).at(-1);if(later)hit.later=true;return hit;
}
/** 送厨。fail＝没送成的行 id。离线时只标「待同步」。返回送出的份数。 */
export function sendLines(o,{online=true,fail=[]}={}){
  const draft=o.lines.filter(l=>l.status==='new'&&!fail.includes(l.id)&&(online||!l.pendingSync));if(!draft.length)return 0;
  o.batch=(o.batch||0)+1;
  for(const l of draft){l.batch=o.batch;if(online){l.status=l.later?'hold':'sent';delete l.pendingSync;}else l.pendingSync=true;}
  return sum(draft,l=>l.qty);
}
/** 连线后把待同步的补送出去。 */
export function syncLines(o){let n=0;for(const l of o.lines)if(l.pendingSync){if(l.status==='new')l.status=l.later?'hold':'sent';delete l.pendingSync;n+=l.qty;}return n;}
const can={rush:['sent','cooking'],serve:['sent','cooking','ready'],hold:['sent'],fire:['hold']};
/** 催菜、上菜、等叫、叫起。返回做成的和没做成的行；退菜待审的不动。 */
export function lineAction(lines,ids,action){
  if(!can[action])throw Error('action: '+action);
  const picked=lines.filter(l=>ids.includes(l.id)),ok=picked.filter(l=>can[action].includes(l.status)&&!l.voidPending&&!(l.short&&action!=='fire'));
  for(const l of ok){if(action==='rush')l.rushed=(l.rushed||0)+1;else{l.status={serve:'served',hold:'hold',fire:'sent'}[action];if(action==='serve')l.rushed=0;}}
  return {done:ok,skipped:picked.filter(l=>!ok.includes(l))};
}
/** 从一行里分出 qty 份；整行都要就返回原行。秤重的只能整道。 */
export function takePart(lines,id,qty){
  const l=lines.find(x=>x.id===id);if(!l||!Number.isInteger(qty)||qty<1||qty>l.qty||l.weighed&&qty!==l.qty)throw Error('qty');
  if(qty===l.qty)return l;
  const part={...l,id:uid(),qty};l.qty-=qty;lines.splice(lines.indexOf(l)+1,0,part);return part;
}
/** 最近一批能不能整批撤回：都还没开始做。 */
export function recallable(o){
  const batch=o.lines.filter(l=>o.batch&&l.batch===o.batch&&l.status!=='void');
  return batch.length&&batch.every(l=>['sent','hold'].includes(l.status)&&!l.voidPending)?batch:[];
}
export function recallBatch(o){const batch=recallable(o);for(const l of batch){l.status='new';l.rushed=0;delete l.batch;}if(batch.length)o.batch=Math.max(0,...o.lines.map(l=>l.batch||0));return batch.length;}

// —— 退菜、赠送 ——
export const returnable=l=>!['new','void'].includes(l.status)&&!l.voidPending;
/** 还没开始做的可以直接退；做了的要审核。 */
export const needsReview=l=>!['hold','sent'].includes(l.status);
export function voidPart(lines,id,qty,reason=''){const p=takePart(lines,id,qty);p.status='void';p.reason=reason;p.rushed=0;delete p.voidPending;delete p.short;return p;}
/** 这道菜不能赠送、不能拆的原因；空＝可以。 */
export const partBlock=(l,kind)=>l.status==='void'?'void':l.gift?'gifted':l.voidPending?'returning':kind==='split'&&l.weighed?'weighed':kind==='split'&&l.status==='new'?'unsent':'';
export function giftPart(lines,id,qty,reason=''){const p=takePart(lines,id,qty);p.gift=true;p.giftReason=reason;return p;}

// —— 客人离开（放台）五种拦截 ——
export function releaseStops(state,o){
  const live=liveLines(o),rest=live.filter(l=>!l.voidPending&&l.status!=='new');
  return [state==='paying'&&{kind:'settling'},o?.linesMissing&&{kind:'missing'},live.some(l=>l.voidPending)&&{kind:'returns',lines:live.filter(l=>l.voidPending)},
    rest.some(l=>['hold','sent','cooking'].includes(l.status))&&{kind:'cooking',lines:rest.filter(l=>['hold','sent','cooking'].includes(l.status))},rest.some(l=>l.status==='ready')&&{kind:'ready',lines:rest.filter(l=>l.status==='ready')}].filter(Boolean);
}
/** 不能取消开桌的原因；空＝可以。 */
export const cancelStop=(state,o)=>state==='paying'?'checkout':o?.paid?'checkout':o?.lines.some(l=>l.pendingSync)?'unsettled':o?.lines.some(l=>l.status==='new')?'cart':liveLines(o).length?'ordered':'';

// —— 转台、拼桌、并台、拆单 ——
/** 目标桌不能选的原因；空＝可以。预订中的桌可以选，由页面提醒。 */
export const targetStop=state=>state==='idle'||state==='reserved'?'':state==='cleaning'?'cleaning':'busy';
export const mergeStop=(state,o)=>state==='paying'?'settling':state==='prepaid'?'prepay':o?.paid||o?.partPaid?'paid':liveLines(o).some(l=>l.voidPending)?'returns':'';
export function moveTable(tables,orders,from,to){
  const a=tables.find(t=>t.id===from),b=tables.find(t=>t.id===to),o=orders[from];
  Object.assign(b,{status:a.status,minutes:a.minutes,paid:0,reservation:'',guestName:''});
  for(const t of joinedTables(tables,from))t.joinedTo=to;
  orders[to]={...o,table:to};orders[from]=makeOrder(from,a.seats);
  Object.assign(a,{status:'cleaning',minutes:0,paid:0});
}
/** from 的单并进 to；没送出的会清掉。 */
export function mergeOrders(tables,orders,from,to){
  const a=orders[from],b=orders[to],t=tables.find(x=>x.id===from);
  b.lines.push(...a.lines.filter(l=>l.status!=='new').map(l=>({...l,batch:0})));b.guests+=a.guests;b.member=b.coupon=b.activity=false;b.paidRecords.push(...a.paidRecords);
  for(const x of [t,...joinedTables(tables,from)]){delete x.joinedTo;orders[x.id]=makeOrder(x.id,x.seats);Object.assign(x,{status:'cleaning',minutes:0,paid:0});}
}
/** picks：{行id:份数}。整单都拆走时抛错，应该用转台。 */
export function splitLines(orders,from,to,picks){
  const a=orders[from],b=orders[to],live=liveLines(a);
  if(!Object.values(picks).some(n=>n>0))throw Error('none');
  if(live.every(l=>(picks[l.id]||0)>=l.qty))throw Error('all');
  let qty=0;
  for(const [id,n] of Object.entries(picks))if(n>0){if(partBlock(a.lines.find(l=>l.id===id),'split'))throw Error('blocked');const p=takePart(a.lines,id,n);a.lines.splice(a.lines.indexOf(p),1);b.lines.push({...p,batch:0});qty+=n;}
  return qty;
}
/** 收完款：菜都上完进「待清台」，还有菜没上或 staying 就留在用餐中并标「已付清」。 */
export function settleTable(tables,orders,id,{amount=orderTotals(orders[id]).due,method='',staying=false,time=''}={}){
  const t=tables.find(x=>x.id===id),o=orders[id],record={id:'PAY-'+id+'-'+(o.paidRecords.length+1),label:'本桌账单',en:'Table bill',amount,method,time};
  if(staying||liveLines(o).some(l=>l.status!=='served')){o.paid=true;o.paidRecords.push(record);t.status='dining';return 'paid';}
  for(const x of [t,...joinedTables(tables,id)]){Object.assign(x,{status:'cleaning',minutes:0,paid:x===t?amount:0});delete x.joinedTo;orders[x.id]=makeOrder(x.id,x.seats);}
  return 'cleaning';
}
/** 清台：一步变空闲。 */
export function cleanTable(tables,orders,id){for(const t of tables.filter(x=>x.id===id||x.joinedTo===id)){Object.assign(t,{status:'idle',minutes:0,paid:0,reservation:'',guestName:''});delete t.joinedTo;orders[t.id]=makeOrder(t.id,t.seats);}}

// —— 规格、口味、加料 ——
const single=(id,name,en,options)=>({id,name,en,min:1,max:1,options});
/** 菜品 → specPicker 的组。规格带价和库存，口味不加价，加料加价。custom 是后台给这道菜挂的规格组。 */
export function dishGroups(d,{custom=null,usedOf=()=>0,options=null}={}){
  const own=options&&(options.flavors.length||options.addons.length)?[...options.flavors.map(f=>({id:'f-'+f.id,name:f.name,en:f.en,min:f.must?1:0,max:f.max,def:f.def,options:f.options.map(([name,en],i)=>({id:String(i),name,en}))})),...(options.addons.length?[{id:'extra',name:'加料',en:'Add-ons',min:0,max:3,options:options.addons.map(a=>({id:a.id,name:a.name,en:a.en,price:a.price,max:2}))}]:[])]:null;
  if(d.skus?.length)return [single('sku','规格','Size',d.skus.map(k=>{const name=k.choices.map(c=>c.label).join(' / '),left=Math.max(0,k.stock-usedOf(k.key));return {id:k.key,name,en:name,amount:k.price,left,off:left===0};})),...(own||[])];
  if(custom)return [single('custom',custom.name,custom.en,custom.values.split(',').map((p,i)=>{const [label,extra]=p.split(':');return {id:String(i),name:label.trim(),en:label.trim(),price:Math.round(Number(extra)*100)};})),...(own||[])];
  if(own)return [...(d.spec?[single('size','规格','Size',[{id:'regular',name:'标准',en:'Regular'},{id:'large',name:'大份',en:'Large',price:2000}])]:[]),...own];
  return [single('size','规格','Size',[{id:'regular',name:'标准',en:'Regular'},{id:'large',name:'大份',en:'Large',price:2000}]),
    single('spice','口味','Taste',[{id:'normal',name:'正常',en:'Normal'},{id:'mild',name:'微辣',en:'Mild'},{id:'none',name:'不辣',en:'No spice'}]),
    {id:'extra',name:'加料',en:'Add-ons',min:0,max:3,options:[{id:'egg',name:'加蛋',en:'Egg',price:300,max:2},{id:'peanut',name:'加花生',en:'Peanuts',price:200},{id:'tofu',name:'加豆腐',en:'Tofu',price:500},{id:'beef',name:'加牛肉',en:'Beef',price:1800,off:true}]}];
}
/** 选够了返回 {unit,spec,skuKey}；没选够返回 null。 */
export function specOf(d,groups,picked){
  if(specMissing(groups,picked).length)return null;
  const chosen=groups.flatMap(g=>g.options.filter(o=>picked[g.id]?.[o.id]).map(o=>({...o,n:picked[g.id][o.id]})));
  const sku=groups[0]?.id==='sku'?d.skus.find(k=>picked.sku?.[k.key]):null;
  return {unit:(sku?sku.price:d.price)+specExtra(groups,picked),spec:chosen.map(o=>o.name===o.en?o.name:`${o.name}${o.n>1?' ×'+o.n:''} / ${o.en}${o.n>1?' ×'+o.n:''}`).join(' · '),skuKey:sku?.key||''};
}

/** 后台设了默认口味的，打开就先选好。 */
export const defaultPicks=groups=>Object.fromEntries(groups.filter(g=>g.def>=0&&g.options[g.def]).map(g=>[g.id,{[g.options[g.def].id]:1}]));
/** 改旧的点单行：没存选择时，按行上的规格文字对回选项。 */
export const picksFromSpec=(groups,spec='')=>{const words=spec.split(' · ').map(x=>x.split(' / ')[0].trim());return Object.fromEntries(groups.map(g=>[g.id,g.options.find(o=>words.includes(o.name))]).filter(x=>x[1]).map(([id,o])=>[id,{[o.id]:1}]));};

// —— 套餐 ——
/** picks：{组id:[菜id…]}。返回还差几道、加价合计。 */
export function setMealStatus(meal,picks){
  const missing=meal.groups.filter(g=>(picks[g.id]||[]).length<g.pick).map(g=>g.id);
  return {missing,left:sum(meal.groups,g=>g.pick-(picks[g.id]||[]).length),extra:sum(meal.groups,g=>sum(picks[g.id]||[],id=>g.options.find(o=>o.id===id)?.price||0)),
    stopped:meal.stopped||meal.groups.some(g=>g.options.filter(o=>!o.off).length<g.pick)};
}
/** 点一下：已选就取消；只选一道的组直接换；选满了不动。 */
export function setMealPick(meal,picks,groupId,id){
  const g=meal.groups.find(x=>x.id===groupId),o=g?.options.find(x=>x.id===id),now=picks[groupId]||[];if(!o||o.off)return picks;
  if(now.includes(id))return {...picks,[groupId]:now.filter(x=>x!==id)};
  if(g.pick===1)return {...picks,[groupId]:[id]};
  return now.length>=g.pick?picks:{...picks,[groupId]:[...now,id]};
}
