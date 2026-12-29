// 一张账单从「未发起」到「已结清」的规则，不碰 DOM。状态名照 02 第三节 3.3。
import {splitAmounts,splitProblem} from './calc.mjs';

export const stages=[['open','未发起','Not started','neutral'],['unpaid','待收款','Awaiting payment','info'],['partial','已收部分','Partly paid','warn'],['confirming','确认中','Confirming','warn'],['reopening','更新中','Updating','warn'],['settled','已结清','Settled','ok'],['voided','已作废','Voided','neutral']];

let seq=0;const nextId=p=>`${p}${String(++seq).padStart(4,'0')}`;
export const newCheck=key=>({key,no:'',locked:false,reopening:false,voided:false,lines:[],bill:null,payments:[],attempt:null,split:null,closed:false});

export const paidOf=c=>c.payments.reduce((n,p)=>n+p.amount,0);
export const leftOf=c=>c.bill?Math.max(0,c.bill.due-paidOf(c)):0;
/** 正在等结果的收款：处理中或结果不明。 */
export const isPending=c=>['waiting','processing','unknown'].includes(c.attempt?.state);
export function stageOf(c){
  if(c.voided)return 'voided';if(c.reopening)return 'reopening';if(!c.locked)return 'open';
  if(['processing','unknown'].includes(c.attempt?.state))return 'confirming';
  return leftOf(c)===0?'settled':paidOf(c)?'partial':'unpaid';
}
/** 开始收款：锁桌，菜和金额从这一刻固定。 */
export function lockCheck(c,{lines,bill,no}){
  if(c.locked||c.reopening)throw Error('locked');
  if(!lines.some(l=>l.status!=='void'))throw Error('empty');
  if(lines.some(l=>l.status==='new'))throw Error('unsent');
  if(lines.some(l=>l.voidPending))throw Error('void-pending');
  c.locked=true;c.no=no||nextId('S1228-');c.lines=lines.map(l=>({...l}));c.bill=bill;return c;
}
/** 没收过钱、也没有在等结果的，才能取消。 */
export const canCancel=c=>c.locked&&!paidOf(c)&&!isPending(c)&&stageOf(c)==='unpaid';
export function cancelCheck(c){if(!canCancel(c))throw Error('paid');Object.assign(c,{locked:false,reopening:true,lines:[],bill:null,split:null,attempt:null});}
export function reopenDone(c){c.reopening=false;}

/** 能不能再收一笔：结果没出来之前一律不行。 */
export const canCollect=c=>c.locked&&leftOf(c)>0&&!isPending(c);
export function startAttempt(c,{method,amount,share=null,offline=false}){
  if(!canCollect(c))throw Error('pending');
  if(!Number.isSafeInteger(amount)||amount<=0||amount>leftOf(c))throw Error('amount');
  if(c.split){const s=c.split.shares.find(x=>x.id===share);if(!s||s.state==='paid'||s.amount!==amount)throw Error('share');s.state='paying';}
  c.attempt={id:nextId('P'),method,amount,share,offline,state:'waiting'};return c.attempt;
}
/** result：processing / paid / failed / expired / unknown / cancelled。 */
export function finishAttempt(c,result,{received=null,change=0,time=''}={}){
  const a=c.attempt;if(!a||!isPending(c))throw Error('no attempt');
  if(a.state==='unknown'&&!['paid','failed'].includes(result))throw Error('unknown');
  const share=c.split?.shares.find(x=>x.id===a.share);
  if(result==='paid'){c.payments.push({id:a.id,method:a.method,amount:a.amount,received,change,time,offline:a.offline,share:a.share});if(share){share.state='paid';share.method=a.method;}c.attempt=null;return c.payments.at(-1);}
  if(result==='cancelled')c.attempt=null;else a.state=result;
  if(share&&!isPending(c))share.state='unpaid';
  return null;
}
export const clearAttempt=c=>{if(isPending(c))throw Error('pending');c.attempt=null;};

/** 分开付：锁桌后、还没收过钱、没有在收款时才能分。 */
export const canSplit=c=>c.locked&&!c.split&&!paidOf(c)&&!isPending(c)&&leftOf(c)>1;
export function startSplit(c,plan){
  if(!canSplit(c))throw Error('split');const bad=splitProblem(leftOf(c),plan);if(bad)throw Error(bad);
  c.split={way:plan.way,shares:splitAmounts(leftOf(c),plan).map((amount,i)=>({id:String(i+1),amount,state:'unpaid',method:''}))};
}
export const canUnsplit=c=>!!c.split&&!isPending(c)&&c.split.shares.every(s=>s.state!=='paid');
export function cancelSplit(c){if(!canUnsplit(c))throw Error('paid');c.split=null;c.attempt=null;}
