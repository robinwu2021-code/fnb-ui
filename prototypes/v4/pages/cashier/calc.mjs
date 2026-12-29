// 收银的纯计算：不碰 DOM，可直接测试。金额一律是「分」（整数）。
import {billing} from '../../model.mjs';
import {splitEven,cashChange} from '../../components/rules.mjs';

const sum=list=>list.reduce((n,x)=>n+x,0);
const isFen=n=>Number.isSafeInteger(n)&&n>=0;

/** 按权重分 total，除不尽的先给余数大的，合计不变；权重全 0 时都是 0。 */
export function allocate(total,weights){
  if(!isFen(total)||weights.some(w=>!isFen(w)))throw Error('invalid');
  const all=sum(weights);if(!all||!total)return weights.map(()=>0);
  const exact=weights.map(w=>total*w/all),out=exact.map(Math.floor);
  const order=weights.map((_,i)=>i).sort((a,b)=>(exact[b]-out[b])-(exact[a]-out[a])||a-b);
  for(let k=0;k<total-sum(out);)out[order[k]]++,order.splice(k,1);
  return out;
}

// —— 账单 ——
/** 要算钱的菜：已退的不算，赠送的记 0。 */
export const billable=lines=>lines.filter(l=>l.status!=='void');
export const lineAmount=l=>l.gift?0:l.unit*l.qty;
/**
 * 优惠试算。deal：{member,coupon,activity,percent}；coupon {min,off}、activity {min,off}、percent 如 10 表示减 10%。
 * 每项优惠都按菜品小计算，合计不超过「小计 + 服务费」。
 */
export function quote(lines,{member=null,coupon=null,activity=null,percent=0}={}){
  const live=billable(lines),sub=sum(live.map(lineAmount)),service=Math.round(sub*billing.serviceRate);
  const cut=x=>x&&sub>=x.min?Math.min(x.off,sub):0;
  const parts=[['member',member?Math.round(sub*(member.percent??5)/100):0],['activity',cut(activity)],['coupon',cut(coupon)],['percent',Math.round(sub*percent/100)]].filter(([,v])=>v>0);
  let room=sub+service;const discounts=[];
  for(const [kind,v] of parts){const n=Math.min(v,room);if(n)discounts.push([kind,n]);room-=n;}
  return {sub,service,rate:billing.serviceRate,discounts,discount:sum(discounts.map(d=>d[1])),due:room,qty:sum(live.map(l=>l.qty)),allGift:live.length>0&&sub===0};
}

// —— 收款 ——
/** 现金：实收 → {ok, change, short}。 */
export function cashResult(received,due){
  const change=cashChange(received,due);
  return {ok:change!=null,change:change??0,short:change==null?due-(received??0):0};
}
/** 储值卡最多能付多少：余额、还要收两者取小。 */
export const storedPart=(balance,left)=>Math.max(0,Math.min(balance,left));

// —— 分开付 ——
export const SPLIT_MIN=2,SPLIT_MAX=20;
/**
 * 每份金额。way：even {count}；amount {amounts}，剩下的自动成为最后一份；
 * dishes {lines:[{id,qty,amount}], picks:[{行id:份数}]}，没人选的菜由大家按比例分。
 */
export function splitAmounts(left,plan){
  if(plan.way==='even')return splitEven(left,plan.count);
  if(plan.way==='amount'){const rest=left-sum(plan.amounts);return rest<0?[]:rest?[...plan.amounts,rest]:[...plan.amounts];}
  const n=plan.picks.length,weights=Array(n+1).fill(0);
  for(const l of plan.lines){
    const mine=plan.picks.map(p=>p[l.id]||0),taken=sum(mine);
    // 选了几份还没分完的留在最后一格，免得选到一半时别份显示成全部的钱
    allocate(l.amount,[...mine,taken?Math.max(0,l.qty-taken):0]).forEach((v,i)=>weights[i]+=v);
  }
  return allocate(left,weights).slice(0,n);
}
/** 不能这样分的原因；null 表示可以。 */
export function splitProblem(left,plan){
  const n=plan.way==='even'?plan.count:plan.way==='dishes'?plan.picks.length:splitAmounts(left,plan).length;
  if(plan.way==='amount'&&sum(plan.amounts)>left)return 'over';
  if(plan.way==='amount'&&plan.amounts.some(a=>a<=0))return 'zero';
  if(n<SPLIT_MIN||n>SPLIT_MAX)return 'count';
  if(plan.way==='dishes'){
    if(plan.picks.some(p=>!sum(Object.values(p))))return 'empty';
    for(const l of plan.lines){const taken=sum(plan.picks.map(p=>p[l.id]||0));if(taken>l.qty)return 'over';if(taken&&taken<l.qty)return 'rest';}
  }
  const amounts=splitAmounts(left,plan);
  return amounts.some(a=>a<=0)?'zero':sum(amounts)!==left?'over':null;
}

// —— 退款 ——
/** 还能退多少：已收减去已退和正在退的（含结果不明）。 */
export const refundable=order=>Math.max(0,sum(order.payments.map(p=>p.amount))-sum((order.refunds||[]).filter(r=>r.state!=='failed'&&r.state!=='rejected').map(r=>r.amount)));
/** 每一行实际付了多少：优惠和服务费按菜价摊到各行。 */
export function paidPerLine(order){
  const live=order.lines,paid=sum(order.payments.map(p=>p.amount)),shares=allocate(paid,live.map(lineAmount));
  return Object.fromEntries(live.map((l,i)=>[l.id,shares[i]]));
}
/** 选几份菜退多少：累计取整，分几次退完时合计正好等于这一行付的钱。picks：{行id:份数}。 */
export function refundForPicks(order,picks){
  const paid=paidPerLine(order);let total=0;
  for(const l of order.lines){
    const n=picks[l.id]||0,done=l.refunded||0;if(!n)continue;
    if(!Number.isInteger(n)||n<0||n+done>l.qty)throw Error('qty');
    const upTo=q=>Math.round(paid[l.id]*q/l.qty);total+=upTo(done+n)-upTo(done);
  }
  return Math.min(total,refundable(order));
}
/** 退款分到各笔收款：先退电子付款（原路退），再退现金；超过可退返回 null。 */
export function refundLegs(order,amount){
  if(!isFen(amount)||!amount||amount>refundable(order))return null;
  const used={};for(const r of order.refunds||[])if(r.state!=='failed'&&r.state!=='rejected')for(const leg of r.legs)if(leg.state!=='failed')used[leg.payment]=(used[leg.payment]||0)+leg.amount;
  const legs=[];let left=amount;
  for(const p of [...order.payments].sort((a,b)=>(a.method==='cash')-(b.method==='cash'))){
    const n=Math.min(left,p.amount-(used[p.id]||0));if(n>0){legs.push({payment:p.id,method:p.method,amount:n});left-=n;}
  }
  return left?null:legs;
}
/** 整笔退款的状态，由各笔推出。 */
export function refundState(legs){
  const has=s=>legs.some(l=>l.state===s);
  if(has('unknown'))return 'unknown';if(has('processing'))return 'processing';
  return has('failed')?has('done')?'partial':'failed':'done';
}

// —— 班次 ——
export const DENOMS=[10000,5000,2000,1000,500,100,50,10];
/** 点钞合计。counts：{面额:张数}。 */
export const countTotal=counts=>sum(DENOMS.map(d=>d*(Number(counts[d])||0)));
/** 钱箱应有：备用金 + 现金收入 − 退现金 + 存入 − 取出。 */
export const drawerExpected=s=>s.float+s.cashIn-s.cashRefund+sum(s.moves.map(m=>m.kind==='in'?m.amount:-m.amount));
/** 百分比变化，前期为 0 时没有意义，返回 null。 */
export const changeRate=(now,before)=>before?Math.round((now-before)/before*1000)/10:null;
