// 餐饮业务组件：全部返回 HTML 字符串，不改数据。金额单位是分；L 是 L(中, 英)。
// 约定同 base.mjs。菜品等双语数据用 {name, en} 传入，由组件按语言取。
import {escapeText as esc} from './controls.mjs';
import {btn,icon,tag,stepper,chips,listRow,keyValues,dataAttrs} from './base.mjs';
import {money,tableStates7,isServing,toTableState,lineStates,toLineState,specRule,quickCash,cashChange,toFen} from './rules.mjs';

const pick=(x,L)=>L(x.name,x.en||x.name);
const find=(list,key,kind)=>{const hit=list.find(x=>x[0]===key);if(!hit)throw Error(kind+': '+key);return hit;};
const wordOf=(list,key,L,kind)=>{const x=find(list,key,kind);return {text:L(x[1],x[2]),tone:x[3]};};

/** 桌台状态文字，七态；旧的「已结账」显示为待清台。 */
export const tableStateText=(status,L)=>{const x=tableStates7.find(s=>s[0]===toTableState(status).state);return L(x[1],x[2]);};
/**
 * 桌台格，七态。t：{id,area,seats,status,guests,minutes,amount,items,reservation,guestName,ready,pendingSync,reopened}。
 * 底色表示状态，选中加主色框；待上（ready）、未送出（unsent）、待同步、反结账、已付清（paid）是附加标签，不占状态。
 * marks：页面自己的标签 [[文字, 色调], …]，排在最后。
 */
export function tableTile(t,{L,selected=false,action='',compact=false,dim=false}){
  const {state,paid}=toTableState(t.status),serving=isServing(state);
  const middle=serving?`${t.guests??t.seats} ${L('人','guests')} · ${t.minutes??0} ${L('分钟','min')}`:state==='reserved'?`${t.reservation||''} ${t.guestName||L('已留位','Held')}`:state==='cleaning'?L('等待清洁','Awaiting cleaning'):L('可开桌','Ready to seat');
  const flags=[t.ready>0&&tag(L('待上','Ready')+' '+t.ready,'ok'),t.unsent>0&&tag(L('未送出','Unsent')+' '+t.unsent,'warn'),t.pendingSync&&tag(L('待同步','Unsynced'),'warn'),t.reopened&&tag(L('反结账','Reopened'),'warn'),(t.paid||paid&&state==='cleaning')&&tag(L('已付清','Paid'),'ok'),...(t.marks||[]).map(([text,tone])=>tag(text,tone||'neutral'))].filter(Boolean).join('');
  return `<button type="button" class="ui-table-tile ${state} ${selected?'selected':''} ${compact?'compact':''} ${dim?'dim':''}"${action?` data-action="${esc(action)}"`:''}${dataAttrs({id:t.id})} aria-pressed="${selected}" aria-label="${esc(t.id+' '+tableStateText(t.status,L))}"><span class="ui-tt-top"><strong>${esc(t.id)}</strong><span class="ui-tt-state">${esc(tableStateText(t.status,L))}</span></span>${compact?'':`<span class="ui-tt-meta">${t.area?esc(t.area)+' · ':''}${t.seats} ${L('座','seats')}</span>`}<span class="ui-tt-mid">${esc(middle.trim())}</span>${flags?`<span class="ui-tt-flags">${flags}</span>`:''}<span class="ui-tt-bottom"><span>${serving&&t.items!=null?`${t.items} ${L('份','items')}`:''}</span><b>${t.amount?money(t.amount):''}</b></span></button>`;
}
/** 七态筛选条。counts：{idle:3,…}；total 是全部数量。 */
export const tableFilter=({value,counts={},total,action,L})=>chips({label:L('桌台状态','Table status'),action,value,items:[{value:'all',label:L('全部','All'),count:total},...tableStates7.map(([key,a,b])=>({value:key,label:L(a,b),count:counts[key]||0,dot:key}))]});

/** 规格选择。选项用 price 写加价，或用 amount 写整份价；left 是剩余份数。每项最多一份的画成标签，可选多份的画成步进；missing 是没选够的组 id（标红）。两种键都带 data-group、data-option。 */
export function specPicker({groups,picked,action,L,missing=[]}){
  return `<div class="ui-spec">${groups.map(g=>{
    const rule=specRule(g,L),bad=missing.includes(g.id),mine=picked[g.id]||{},used=Object.values(mine).reduce((n,q)=>n+q,0);
    const price=o=>o.amount!=null?` ${money(o.amount)}`:o.price?` +${money(o.price)}`:'';
    const single=g.options.filter(o=>o.off||(o.max||1)<=1||g.max<=1),multi=g.options.filter(o=>!single.includes(o));
    return `<section class="${bad?'missing':''}"><h3>${esc(pick(g,L))}${rule?`<small>${rule}</small>`:''}${bad?`<small class="bad" role="alert">${L('请选择','Please choose')}</small>`:''}</h3>${single.length?`<div class="ui-chips" role="group" aria-label="${esc(pick(g,L))}">${single.map(o=>`<button type="button" class="ui-chip ${mine[o.id]?'active':''} ${o.off?'off':''}" data-action="${esc(action)}"${dataAttrs({group:g.id,option:o.id,qty:mine[o.id]?0:1})} aria-pressed="${!!mine[o.id]}"${o.off?' disabled':''}><span>${esc(pick(o,L))}${price(o)}</span>${o.off?`<small>${L('沽清','Sold out')}</small>`:o.left!=null?`<small>${L('剩','Left')} ${o.left}</small>`:''}</button>`).join('')}</div>`:''}${multi.length?`<div class="ui-list">${multi.map(o=>listRow({title:pick(o,L)+price(o),trail:stepper({value:mine[o.id]||0,max:Math.min(o.max||1,(mine[o.id]||0)+g.max-used),action,data:{group:g.id,option:o.id,current:mine[o.id]||0},label:pick(o,L),L})})).join('')}</div>`:''}</section>`;
  }).join('')}</div>`;
}

/**
 * 点单行。line：{id,name,en,qty,unit,spec,note,status,rushed,pendingSync,gift,remake}；旧的 queued / rush 状态自动换算。
 * sub 是第二语言菜名；leadHtml 放在行首（如勾选框）。
 * 未送出的行显示步进器（qtyAction）；其余显示状态标签。actionsHtml 是行下的操作。
 */
export function orderItem(raw,{L,qtyAction='',selectAction='',selected=false,actionsHtml='',max=Infinity,sub='',leadHtml=''}){
  const l=toLineState(raw),state=wordOf(lineStates,l.status,L,'line state'),voided=l.status==='void',draft=l.status==='new'&&!l.pendingSync,editable=draft&&!!qtyAction;
  const marks=[!draft&&tag(state.text,state.tone),l.rushed>0&&tag(L('催','Rushed')+' '+l.rushed,'bad'),l.remake>0&&tag(L('重做','Remake')+' ×'+l.remake,'bad'),l.gift&&tag(L('赠送','Gift'),'ok'),l.voidPending&&tag(L('退菜待审','Void pending'),'warn'),l.short&&tag(L('缺货','Out of stock'),'bad'),l.pendingSync&&tag(L('待同步','Unsynced'),'warn')].filter(Boolean).join('');
  const detail=l.spec||l.note?`<small>${esc([l.spec,l.note].filter(Boolean).join(' · '))}</small>`:'',beside=editable&&!selectAction;
  const text=`<span class="ui-oi-name"><strong>${esc(pick(l,L))}</strong>${editable?'':`<em>×${l.qty}</em>`}</span><b class="ui-oi-price">${money(voided||l.gift?0:l.unit*l.qty)}</b>${sub?`<small>${esc(sub)}</small>`:''}${beside?'':detail}`;
  const main=selectAction?`<button type="button" class="ui-oi-main" data-action="${esc(selectAction)}"${dataAttrs({id:l.id})} aria-pressed="${selected}">${text}</button>`:`<div class="ui-oi-main">${text}</div>`;
  const end=(editable?stepper({value:l.qty,min:0,max,action:qtyAction,data:{id:l.id},label:pick(l,L),L}):'')+(actionsHtml?`<span class="ui-oi-actions">${actionsHtml}</span>`:'');
  return `<article class="ui-order-item ${selected?'selected':''} ${voided?'void':''} ${leadHtml?'with-lead':''}">${leadHtml}<div class="ui-oi-body">${main}${marks||end?`<div class="ui-oi-foot"><span class="ui-oi-marks">${beside?detail:''}${marks}</span>${end}</div>`:''}</div></article>`;
}

/** 账单明细：只列名称、份数、金额；赠送记 0，已退不列。 */
export function billLines({lines,L,thumbs=null}){
  const live=lines.map(toLineState).filter(l=>l.status!=='void');
  return `<div class="ui-bill-lines${thumbs?' thumbs':''}">${live.length?live.map(l=>`<div>${thumbs?`<i class="ui-bill-thumb" aria-hidden="true">${esc(pick(l,L)[0])}${thumbs(l)?`<img src="${esc(thumbs(l))}" alt="" onerror="this.hidden=true">`:''}</i>`:''}<span><strong>${esc(pick(l,L))}</strong>${l.gift?tag(L('赠送','Gift'),'ok'):''}${l.spec?`<small>${esc(l.spec)}</small>`:''}</span><em>×${l.qty}</em><b>${money(l.gift?0:l.unit*l.qty)}</b></div>`).join(''):`<p>${L('还没有菜品','No items yet')}</p>`}</div>`;
}
/** 账单合计。discounts / fees：[[名称, 金额]]，优惠传正数、显示减号；paid 有值时列已收和还要收。 */
export function billTotals({subtotal,discounts=[],fees=[],due,paid=0,estimated=false,L}){
  const rows=[[L('菜品小计','Subtotal'),money(subtotal)],...discounts.filter(x=>x[1]).map(([k,v])=>[k,money(-v),'ok']),...fees.filter(x=>x[1]).map(([k,v])=>[k,money(v)]),[estimated?L('预计应收','Estimated due'):L('应收','Amount due'),money(due),'total']];
  if(paid)rows.push([L('已收','Paid'),money(paid)],[L('还要收','Left to pay'),money(Math.max(0,due-paid)),'strong']);
  return keyValues(rows);
}
/** 「会员与优惠」一行。state：ready 可选、busy 试算中、locked 结账中不能改、offline 离线不能选、failed 试算失败。 */
export function dealCard({picked=[],state='ready',saved=0,action,L}){
  const text=state==='offline'?L('离线时不能选优惠','Offers unavailable offline'):state==='failed'?L('优惠没算成功，点这里重试','Could not apply offers. Tap to retry'):picked.length?picked.join(' · '):L('选择会员、优惠券或折扣','Choose member, coupon or discount');
  const usable=['ready','failed'].includes(state);
  return listRow({title:L('会员与优惠','Member & offers'),sub:state==='locked'?text+' · '+L('取消结账后才能改','cancel checkout to change'):text,icon:'tag',action,disabled:!usable,chevron:usable,tone:state==='failed'?'bad':'',trail:state==='busy'?'<span class="ui-spinner sm"></span>':saved&&state!=='failed'?`<b class="ok">${money(-saved)}</b>`:''});
}
/** 优惠券卡。c：{id,title,rule,value,valid,reason}，有 reason 就不能用。 */
export const couponCard=(c,{L,selected=false,action})=>`<button type="button" class="ui-coupon ${selected?'selected':''}" data-action="${esc(action)}"${dataAttrs({id:c.id})} aria-pressed="${selected}"${c.reason?' disabled':''}><b>${esc(c.value)}</b><span><strong>${esc(c.title)}</strong><small>${esc(c.rule)}</small><small class="${c.reason?'bad':''}">${esc(c.reason||c.valid||'')}</small></span>${selected?tag(L('已选','Applied'),'ok'):''}</button>`;

export const payMethodList=[['cash','现金','Cash','cash'],['scan','扫码','QR','qr'],['card','银行卡','Bank card','card'],['stored','储值','Stored value','wallet']];
/** 付款方式。items：[{id,label,icon,sub,reason}]，有 reason 就不能用并写明原因。 */
export const payMethods=({items,value,action,L})=>`<div class="ui-pay-methods" role="group" aria-label="${L('付款方式','Payment method')}">${items.map(m=>`<button type="button" class="${m.id===value?'active':''}" data-action="${esc(action)}"${dataAttrs({value:m.id})} aria-pressed="${m.id===value}"${m.reason?' disabled':''}>${icon(m.icon||'wallet',22)}<span><strong>${esc(m.label)}</strong>${m.reason||m.sub?`<small>${esc(m.reason||m.sub)}</small>`:''}</span></button>`).join('')}</div>`;
/** 现金实收：常用金额 + 找零。text 是正在输入的实收；键盘另放 keypad()。quickAction 的键带 data-value（分）。 */
export function cashPanel({due,text,quickAction,L}){
  const got=toFen(text),change=cashChange(got,due);
  return `<div class="ui-cash"><div class="ui-amount"><span>${L('现金实收','Cash received')}</span><b class="${text?'':'is-empty'}">¥${esc(text||'0.00')}</b></div><div class="ui-chips">${quickCash(due).map((n,i)=>`<button type="button" class="ui-chip ${got===n?'active':''}" data-action="${esc(quickAction)}" data-value="${n}" aria-pressed="${got===n}"><span>${i?money(n):L('刚好','Exact')}</span></button>`).join('')}</div>${keyValues([[L('应收','Amount due'),money(due)],change!=null?[L('找零','Change'),money(change),'strong']:text?[L('还差','Short by'),money(due-(got??0)),'warn']:[L('找零','Change'),'—']])}</div>`;
}
/** 分账。shares：[{id,name,amount,state,method}]；state：unpaid / paying / paid。 */
export const splitShares=({shares,action,selected='',L})=>`<div class="ui-shares">${shares.map((x,i)=>`<button type="button" class="${x.state} ${x.id===selected?'selected':''}" data-action="${esc(action)}"${dataAttrs({id:x.id})} aria-pressed="${x.id===selected}"${x.state==='paid'?' disabled':''}><span><strong>${esc(x.name||L(`第 ${i+1} 份`,`Share ${i+1}`))}</strong>${x.method?`<small>${esc(x.method)}</small>`:''}</span><b>${money(x.amount)}</b>${tag(...({unpaid:[L('待收','Unpaid'),'neutral'],paying:[L('收款中','Paying'),'warn'],paid:[L('已收','Paid'),'ok']})[x.state])}</button>`).join('')}</div>`;

/**
 * 出品单卡。t：{id,source,no,minutes,mark:'new'|'add',rushed,allVoid,station,lines:[{name,en,qty,spec,state,added,remake}]}。
 * 菜的 state：wait 待做 / cooking 制作中 / ready 已完成 / void 已退。10 分钟起时间标签变橙。actionsHtml 由页面给（开始、完成、有问题、知道了）。
 * lineActions(line) 返回这道菜的按钮 HTML，画在菜下一行；返回空就不占位。
 */
export function kitchenTicket(t,{L,actionsHtml='',lineActions=null,warnAt=10}){
  const under=l=>{const html=lineActions?.(l);return html?`<span class="ui-ticket-line-actions">${html}</span>`:'';};
  const words={wait:[L('待制作','To cook'),'neutral'],cooking:[L('制作中','Cooking'),'warn'],ready:[L('可上菜','Ready'),'ok'],void:[L('已退','Voided'),'bad']};
  return `<article class="ui-ticket ${t.allVoid?'void':t.mark?'fresh':''}"><header><strong>${esc(t.source)}</strong>${t.no?`<small>${esc(t.no)}</small>`:''}<span>${t.mark?tag(t.mark==='new'?L('新单','New'):L('加菜','Added'),'info'):''}${t.rushed?tag(L('催菜','Rushed')+(t.rushed>1?' ×'+t.rushed:''),'bad'):''}${t.allVoid?tag(L('已退','Voided'),'bad'):tag(`${t.minutes} ${L('分','min')}`,t.minutes>=warnAt?'warn':'neutral')}</span></header>${t.station?`<small class="ui-ticket-station">${esc(t.station)}</small>`:''}<ul>${t.lines.map(l=>`<li class="${l.state}"><em>${l.qty}</em><span><strong>${esc(pick(l,L))}</strong>${l.spec?`<small>${esc(l.spec)}</small>`:''}</span><span class="ui-ticket-marks">${l.added?tag(L('加菜','Added'),'info'):''}${l.remake?tag(L('重做','Remake')+' ×'+l.remake,'bad'):''}${l.state==='wait'?'':tag(...words[l.state])}</span>${under(l)}</li>`).join('')}</ul>${t.allVoid?`<p>${L('整单已退，不用再做','Ticket voided. Stop preparation')}</p>`:''}${actionsHtml?`<footer>${actionsHtml}</footer>`:''}</article>`;
}

const bookingStates=[['booked','待到店','Expected','neutral'],['due','快到了','Due soon','info'],['late','已迟到','Late','warn'],['seated','已入座','Seated','ok'],['cancelled','已取消','Cancelled','neutral'],['noshow','未到','No-show','bad']];
const queueStates=[['waiting','等候中','Waiting','neutral'],['called','已叫号','Called','info'],['missed','过号','Missed','warn'],['seating','入座中','Seating','info'],['seated','已入座','Seated','ok'],['cancelled','已取消','Cancelled','neutral'],['unknown','状态不明','Unconfirmed','warn']];
/** 预订行。r：{id,time,name,phone,guests,table,state,note}。 */
export const bookingRow=(r,{L,actionsHtml='',action='',selected=false})=>{const s=wordOf(bookingStates,r.state,L,'booking state');return listRow({lead:`<span class="ui-row-time">${esc(r.time)}</span>`,title:`${r.name} · ${r.guests} ${L('人','guests')}`,tags:tag(s.text,s.tone),sub:[r.table||L('未排桌','No table yet'),r.phone,r.note].filter(Boolean).join(' · '),trail:actionsHtml,action,selected,data:{id:r.id}});};
/** 候位行。q：{id,no,guests,minutes,ahead,state,phone}。 */
export const queueRow=(q,{L,actionsHtml='',action='',selected=false})=>{const s=wordOf(queueStates,q.state,L,'queue state');return listRow({lead:`<span class="ui-row-no">${esc(q.no)}</span>`,title:`${q.guests} ${L('人','guests')}`,tags:tag(s.text,s.tone),sub:[`${L('已等','Waited')} ${q.minutes} ${L('分钟','min')}`,q.state==='waiting'&&q.ahead!=null&&(q.ahead?`${L('前面','Ahead')} ${q.ahead} ${L('组','parties')}`:L('下一位','Next in line')),q.phone].filter(Boolean).join(' · '),trail:actionsHtml,action,selected,data:{id:q.id}});};

const printStates=[['waiting','排队中','Queued','neutral'],['printing','打印中','Printing','info'],['done','已打印','Printed','ok'],['failed','没打出来','Failed','bad'],['unknown','结果不明','Unconfirmed','warn']];
/** 打印队列行。j：{id,title,printer,time,copies,state,reason}。「结果不明」指已送出但没收到打印机回应。 */
export const printJobRow=(j,{L,actionsHtml=''})=>{const s=wordOf(printStates,j.state,L,'print state');return listRow({icon:'print',title:j.title+(j.copies>1?` ×${j.copies}`:''),tags:tag(s.text,s.tone),sub:[j.printer,j.time,j.reason].filter(Boolean).join(' · '),trail:actionsHtml,tone:j.state==='failed'?'bad':''});};
/** 同步状态。state：synced / syncing / pending / failed / offline；count 是待传条数；inline 只画点和文字。 */
export function syncStatus({state,count=0,time='',action='',actionLabel='',inline=false,L}){
  const word={synced:[L('已同步','Synced'),'ok','check'],syncing:[L('同步中','Syncing'),'info','sync'],pending:[L('等待上传','Waiting to upload'),'warn','sync'],failed:[L('上传失败','Upload failed'),'bad','alert'],offline:[L('离线','Offline'),'warn','offline']}[state];
  if(!word)throw Error('sync state: '+state);
  const text=word[0]+(count?` · ${count} ${L('条待传','pending')}`:'')+(time?` · ${time}`:'');
  return inline?`<span class="ui-sync ${word[1]}" role="status"><i></i>${esc(text)}</span>`:`<div class="ui-banner ${word[1]}" role="status">${icon(word[2],18)}<span>${esc(text)}</span>${action?btn({label:actionLabel,action,variant:'text',size:'sm'}):''}</div>`;
}
/** 结果页：付款成功、失败、确认中。tone：ok / bad / warn。 */
export const resultView=({tone='ok',title,amount=null,text='',actionsHtml=''})=>`<div class="ui-result ${tone}" role="status"><span>${icon({ok:'check',bad:'close',warn:'clock'}[tone],34)}</span><h2>${esc(title)}</h2>${amount!=null?`<b>${money(amount)}</b>`:''}${text?`<p>${esc(text)}</p>`:''}${actionsHtml?`<div>${actionsHtml}</div>`:''}</div>`;
/** 深色信息面板：远处也看得清的「新订单 / 您的账单 / 收款结果」。只放一件事：小标题、大标题、一行说明、动作、金额。 */
export const heroPanel=({eyebrow='',title,meta='',amount=null,foot='',actionsHtml=''})=>`<section class="ui-hero">${eyebrow?`<span class="ui-hero-eyebrow">${esc(eyebrow)}</span>`:''}<h2>${esc(title)}</h2>${meta?`<p class="ui-hero-meta">${esc(meta)}</p>`:''}${actionsHtml?`<div class="ui-hero-actions">${actionsHtml}</div>`:''}${amount!=null?`<hr><b class="ui-hero-amount">${money(amount)}</b>`:''}${foot?`<small class="ui-hero-foot">${esc(foot)}</small>`:''}</section>`;
/** 小票预览。rows：[[左, 右, 'strong'?]] 或 '-' 分隔线。 */
export const receiptPaper=({title,sub='',rows,foot=''})=>`<div class="ui-receipt"><h3>${esc(title)}</h3>${sub?`<p>${esc(sub)}</p>`:''}${rows.map(r=>r==='-'?'<hr>':`<div class="${r[2]||''}"><span>${esc(r[0])}</span><span>${esc(r[1])}</span></div>`).join('')}${foot?`<p>${esc(foot)}</p>`:''}</div>`;

/** 二维码示意图：按 value 画出固定花纹，不是真的二维码，扫不出来。 */
function qrPattern(value){
  let h=2166136261;for(const c of String(value))h=Math.imul(h^c.codePointAt(0),16777619)>>>0;
  const next=()=>{h^=h<<13;h^=h>>>17;h^=h<<5;return h>>>0;},size=25,corner=(x,y)=>(x<8&&y<8)||(x>=size-8&&y<8)||(x<8&&y>=size-8);let path='';
  for(let y=0;y<size;y++)for(let x=0;x<size;x++)if(next()%2&&!corner(x,y))path+=`M${x} ${y}h1v1h-1z`;
  const eye=(x,y)=>`M${x} ${y}h7v7h-7zM${x+1} ${y+1}v5h5v-5zM${x+2} ${y+2}h3v3h-3z`;
  return `<svg viewBox="-1 -1 ${size+2} ${size+2}" shape-rendering="crispEdges" fill-rule="evenodd" aria-hidden="true"><path d="${path+eye(0,0)+eye(size-7,0)+eye(0,size-7)}"/></svg>`;
}
const qrStates={valid:['有效','Valid','ok'],expired:['已过期','Expired','warn'],revoked:['已作废','Revoked','bad'],none:['未生成','Not generated','neutral']};
/** 二维码卡（示意图）。state：valid / expired / revoked / none；失效时码变淡，none 不画码。 */
export function qrCard({value='',title='',sub='',state='valid',actionsHtml='',L}){
  if(!qrStates[state])throw Error('qr state: '+state);const [zh,en,tone]=qrStates[state],text=L(zh,en),drawn=state!=='none';
  return `<section class="ui-qr ${state}">${title?`<h3>${esc(title)}</h3>`:''}<div class="ui-qr-code" role="img" aria-label="${esc((title?title+' · ':'')+text)}">${drawn?qrPattern(value):icon('qr',40)}${state==='valid'?'':tag(text,tone)}</div>${state==='valid'?tag(text,tone):''}${sub?`<p>${esc(sub)}</p>`:''}${drawn?`<small>${L('示意，不能扫','Sample only. Not scannable')}</small>`:''}${actionsHtml?`<footer>${actionsHtml}</footer>`:''}</section>`;
}
/** 套餐内容。groups：[{name,en,min,max,items:[{name,en,qty,extra,state}]}]。extra 是加价（分）；state 用 lineStates 的键，可不传；min / max 不传就不写规则。 */
export function comboLines({groups,L}){
  const rule=g=>g.max==null?'':g.min===g.max?L(`选 ${g.max} 份`,`Pick ${g.max}`):g.min>0?L(`选 ${g.min}–${g.max} 份`,`Pick ${g.min}–${g.max}`):L(`最多 ${g.max} 份`,`Up to ${g.max}`);
  const row=i=>{const s=i.state?wordOf(lineStates,i.state,L,'line state'):null;return `<li class="${i.state||''}"><span><strong>${esc(pick(i,L))}</strong><em>×${i.qty??1}</em></span>${s?tag(s.text,s.tone):''}${i.extra?`<b>+${money(i.extra)}</b>`:''}</li>`;};
  return `<div class="ui-combo">${groups.map(g=>`<section><h4>${esc(pick(g,L))}${rule(g)?`<small>${rule(g)}</small>`:''}</h4>${g.items?.length?`<ul>${g.items.map(row).join('')}</ul>`:`<p>${L('还没有菜','No items yet')}</p>`}</section>`).join('')}</div>`;
}
/** 二维码示意图（只有码，不带卡片）。text 只决定花纹；size 是边长 px，窄处自动缩小；label 写在下面。state：ready / expired。不是真的付款码。 */
export function qrCode({text='',size=200,label='',state='ready',L=zh=>zh}){
  if(!['ready','expired'].includes(state))throw Error('qr code state: '+state);
  const sample=L('示例','Sample'),expired=L('已过期','Expired'),off=state==='expired',side=Math.max(96,Number(size)||200);
  return `<div class="ui-qr ui-qr-plain ${state}"><div class="ui-qr-code" style="width:min(${side}px,100%)" role="img" aria-label="${esc([label,sample,off&&expired].filter(Boolean).join(' · '))}">${qrPattern(text)}${off?tag(expired,'warn'):tag(sample)}</div>${label?`<p>${esc(label)}</p>`:''}${off?`<small>${sample}</small>`:''}</div>`;
}
const textUnits=s=>[...String(s)].reduce((n,c)=>n+(c.codePointAt(0)>0x2e7f?2:1),1);
/**
 * 柱状图，一组数据。items：[{label,value,text}]，text 是显示用的文字（金额要传，组件不换算）；value 可为负。
 * 放得下就每根柱都写文字，放不下只写选中的那根（没选就写最高的）；下方标签同样按宽度抽稀。
 * tone：primary / info / ok / warn / bad。selected：传数字是第几根（从 0 起），传字符串是 label。action 可不传；传了每根柱可点，data-id 是第几根。
 */
export function barChart({items=[],label='',tone='primary',selected=null,action='',L=zh=>zh}){
  if(!['primary','info','ok','warn','bad'].includes(tone))throw Error('chart tone: '+tone);
  const values=items.map(i=>Number(i.value)||0),n=items.length;
  const caption=label?`<figcaption>${esc(label)}</figcaption>`:'';
  if(!values.some(Boolean))return `<figure class="ui-chart">${caption}<p class="ui-chart-empty">${L('暂无数据','No data yet')}</p></figure>`;
  const hi=Math.max(0,...values),lo=Math.min(0,...values),pct=v=>+(v*100).toFixed(2),up=v=>pct((v-lo)/(hi-lo)),mid=i=>pct((i+.5)/n);
  const text=i=>String(items[i].text||''),read=i=>`${items[i].label} ${text(i)||values[i]}`;
  const picked=selected==null?-1:typeof selected==='number'?(items[selected]?selected:-1):items.findIndex(i=>String(i.label)===selected),key=picked>=0?picked:values.indexOf(Math.max(...values));
  const fit=units=>units<=29?'fit-s':units<=60?'fit-m':units<=100?'fit-l':'fit-no',widest=get=>Math.max(...items.map((_,i)=>textUnits(get(i)))),axis=widest(i=>items[i].label),step=Math.ceil(n*axis/29);
  const bars=items.map((_,i)=>{const v=values[i],body=`${v?`<i class="${v<0?'neg':''}" style="bottom:${up(Math.min(v,0))}%;height:${pct(Math.abs(v)/(hi-lo))}%"></i>`:''}${text(i)?`<b style="bottom:${up(Math.max(v,0))}%">${esc(text(i))}</b>`:''}`,cls=i===picked?'selected':'';
    return action?`<button type="button" class="${cls}" data-action="${esc(action)}" data-id="${i}" aria-pressed="${i===picked}" aria-label="${esc(read(i))}" title="${esc(read(i))}">${body}</button>`:`<span class="${cls}" title="${esc(read(i))}">${body}</span>`;}).join('');
  return `<figure class="ui-chart ${tone} ${picked>=0?'has-selected':''} text-${fit(n*widest(text))} axis-${fit(n*axis)}">${caption}<div class="ui-chart-key" aria-hidden="true">${text(key)?`<b style="left:${mid(key)}%;transform:translateX(-${mid(key)}%)">${esc(text(key))}</b>`:''}</div><div class="ui-chart-plot"${action?'':' aria-hidden="true"'}><hr style="bottom:${up(0)}%" aria-hidden="true">${bars}</div><div class="ui-chart-axis" aria-hidden="true">${items.map((x,i)=>`<span class="${i%step?'more':''}" style="left:${mid(i)}%;--p:-${mid(i)}%">${esc(x.label)}</span>`).join('')}</div>${action?'':`<ul class="sr-only">${items.map((_,i)=>`<li>${esc(read(i))}</li>`).join('')}</ul>`}</figure>`;
}
