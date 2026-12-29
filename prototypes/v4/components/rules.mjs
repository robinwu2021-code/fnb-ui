// 组件用到的纯规则：不碰 DOM，可直接测试。金额一律用「分」（整数）。

/** 「¥1,234.00」；负数把减号放在货币符号前：「−¥5.00」。 */
export const money=n=>(n<0?'−':'')+'¥'+(Math.abs(n)/100).toLocaleString('en-US',{minimumFractionDigits:2,maximumFractionDigits:2});
/** 「12.5」→ 1250；空、格式不对或超过两位小数返回 null。 */
export function toFen(text){
  const m=/^(\d+)(?:\.(\d{0,2}))?$/.exec(String(text??'').trim());
  return m?Number(m[1])*100+Number((m[2]||'').padEnd(2,'0')):null;
}
/** 1250 → 「12.50」，用于回填输入框。 */
export const fenToInput=n=>(n/100).toFixed(2);

/** 键盘按一下之后的新值。mode：amount 金额（两位小数）、number 整数、pin 密码（保留前导 0）。 */
export function keypadPress(value,key,{mode='amount',max=mode==='pin'?4:mode==='number'?4:8}={}){
  const v=String(value??'');
  if(key==='clear')return '';
  if(key==='back')return v.slice(0,-1);
  if(key==='.'){return mode!=='amount'||v.includes('.')?v:(v||'0')+'.';}
  if(!/^\d{1,2}$/.test(key))return v;
  let next=v+key;
  if(mode!=='pin')next=next.replace(/^0+(?=\d)/,'');
  const [whole,decimal='']=next.split('.');
  return whole.length>max||decimal.length>2?v:next;
}

/** 常用实收：刚好、凑整到 10 / 50 / 100 元，去重。 */
export const quickCash=due=>[...new Set([due,...[1000,5000,10000].map(step=>Math.ceil(due/step)*step)])];
/** 找零；实收不足或没填返回 null。 */
export const cashChange=(received,due)=>received==null||received<due?null:received-due;
/** 平分金额：除不尽的分给前面几份，合计不变。 */
export function splitEven(total,count){
  if(!Number.isInteger(total)||total<0||!Number.isInteger(count)||count<1)throw Error('invalid');
  const base=Math.floor(total/count),rest=total-base*count;
  return Array.from({length:count},(_,i)=>base+(i<rest?1:0));
}

/** 桌台七态：[键, 中文, 英文]。口径见 Pocket《餐饮平板与手持共享方案》6.3，方案待用户确认。 */
export const tableStates7=[['idle','空闲','Available'],['dining','用餐中','Dining'],['bill','待结账','Bill due'],['paying','结账中','Settling'],['prepaid','先付用餐中','Prepaid · Dining'],['reserved','已预订','Reserved'],['cleaning','待清台','To clean']];
/** 有客人在用的桌：可以看单、加菜。 */
export const isServing=state=>['dining','bill','paying','prepaid'].includes(state);
/** 五态旧数据换成七态：「已结账」= 待清台 + 已付标记，其余同名。未知状态抛错。 */
export function toTableState(status){
  if(status==='paid')return {state:'cleaning',paid:true};
  if(!tableStates7.some(([key])=>key===status))throw Error('table state: '+status);
  return {state:status,paid:status==='prepaid'};
}

/** 点单行，状态名照《02 业务组件清单》3.2；旧状态「催菜中」= 待制作 + 催菜，「待同步」= 未送出 + 待同步（厨房还没收到）。 */
export const lineStates=[['new','未送出','Not sent','neutral'],['hold','等叫','On hold','neutral'],['sent','待制作','To cook','info'],['cooking','制作中','Cooking','warn'],['ready','可上菜','Ready','ok'],['served','已上','Served','neutral'],['void','已退','Voided','bad']];
export function toLineState(line){
  if(line.status==='queued')return {...line,status:'new',pendingSync:true};
  if(line.status==='rush')return {...line,status:'sent',rushed:line.rushed||1};
  return line;
}

// —— 规格选择。group：{id,name,en,min,max,options:[{id,name,en,price,max,off}]}；picked：{组id:{选项id:份数}} ——
const groupQty=(picked,g)=>Object.values(picked[g.id]||{}).reduce((n,q)=>n+q,0);
/** 组名旁的规则文字；不限时返回空字符串。 */
export function specRule(g,L){
  if(g.min===1&&g.max===1)return L('必选','Required');
  if(g.min>0&&g.min===g.max)return L(`选 ${g.min} 份`,`Pick ${g.min}`);
  if(g.min>0)return L(`选 ${g.min}–${g.max} 份`,`Pick ${g.min}–${g.max}`);
  return g.max>=g.options.reduce((n,o)=>n+(o.max||1),0)?'':L(`最多 ${g.max} 份`,`Up to ${g.max}`);
}
/** 把某选项设成 qty 份，返回新的 picked。单选组换选；必选单选不能取消；超出组或选项上限则不变。 */
export function specSet(groups,picked,groupId,optionId,qty){
  const g=groups.find(x=>x.id===groupId),o=g?.options.find(x=>x.id===optionId);
  if(!o||o.off||!Number.isInteger(qty)||qty<0||qty>(o.max||1))return picked;
  const now={...(picked[g.id]||{})};
  if(g.max===1){
    if(qty===0&&g.min===1)return picked;
    return {...picked,[g.id]:qty?{[o.id]:1}:{}};
  }
  if(qty)now[o.id]=qty;else delete now[o.id];
  const next={...picked,[g.id]:now};
  return qty>(picked[g.id]?.[o.id]||0)&&groupQty(next,g)>g.max?picked:next;
}
/** 还没选够的组 id。 */
export const specMissing=(groups,picked)=>groups.filter(g=>groupQty(picked,g)<g.min).map(g=>g.id);
/** 加价合计（分）。 */
export const specExtra=(groups,picked)=>groups.reduce((sum,g)=>sum+g.options.reduce((n,o)=>n+(o.price||0)*(picked[g.id]?.[o.id]||0),0),0);
/** specPicker 的点击：把按钮的 dataset 换成新的 picked（标签带 qty，步进器带 current + delta）。 */
export const specClick=(groups,picked,data)=>specSet(groups,picked,data.group,data.option,data.delta?Number(data.current)+Number(data.delta):Number(data.qty));
