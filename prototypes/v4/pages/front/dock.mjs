// A3 桌单侧栏。由 workbenches/order.mjs 调用；位置和 L1–L6 不变，这里只画内容。
import {btn,banner,tag,orderItem,tableStateText} from '../../components/index.mjs';
import {button,esc,money,specText} from '../../components/ui.mjs';
import {orderTotals,unsentQty,lockReason,recallable} from './rules.mjs';
import {blocked} from './sheet.mjs';

export const dockStates=[['busy','别的设备在操作','Another device editing'],['partial','批量没全做成','Partly failed'],['sending','送厨中','Sending'],['sendfail','部分没送成','Partly sent']];
/** 点餐页侧栏的临时状态：选中的行、没全做成的提示、送厨中。 */
export const dockState={selection:new Set(),notice:'',busy:false};
const sum=ls=>ls.reduce((n,l)=>n+l.qty,0);
/** 可以选中一起操作的行：送出后、没退掉的。 */
export const selectable=l=>!['new','void'].includes(l.status);
const rank={ready:0,cooking:1,sent:2,served:3,void:4};

function lineHtml(l,{L,s,table,selection,locked}){
  const pick=selectable(l)&&!locked,draft=l.status==='new'&&!l.pendingSync,sheet=(name,label,variant='')=>btn({label,size:'sm',variant,action:'front-sheet',data:{sheet:name,table,lines:l.id,line:l.id,dish:l.dishId}});
  const actions=locked&&l.status!=='ready'?'':draft?sheet(l.combo?'set-meal':'spec',L('改','Edit'),'text'):l.short?sheet('short',L('换一道或退掉','Swap or void')):l.voidPending?btn({label:L('看申请','View request'),size:'sm',variant:'text',action:'page-open',data:{route:'front-returns'}}):l.status==='ready'?btn({label:L('上菜','Serve'),size:'sm',action:'front-line-act',data:{name:'serve',id:l.id}}):l.status==='hold'?btn({label:L('叫起','Fire'),size:'sm',action:'front-line-act',data:{name:'fire',id:l.id}}):'';
  const reason=l.status==='void'&&l.reason?L(...[].concat(l.reason,l.reason).slice(0,2)):'';
  return orderItem({...l,spec:specText(l.spec,s),note:[l.note,l.status==='new'&&l.later?L('后上，等叫起','On hold after sending'):'',reason].filter(Boolean).join(' · ')},{L,sub:s.names==='bi'?(s.lang==='en'?l.name:l.en):'',qtyAction:locked?'':'qty',selectAction:pick?'front-line-pick':'',selected:selection.has(l.id),actionsHtml:actions});
}
/** 选中几道后的操作条：不适用的按钮停用。 */
function pickBar(lines,{L,table,busy}){
  const has=(...st)=>lines.some(l=>st.includes(l.status)&&!l.voidPending&&!l.short),ids=lines.map(l=>l.id).join(','),act=(name,label,on)=>btn({label,size:'sm',disabled:!on||busy,action:'front-line-act',data:{name}}),sheet=(name,label,on)=>btn({label,size:'sm',disabled:!on||busy,action:'front-sheet',data:{sheet:name,table,lines:ids}});
  return `<div class="front-pickbar" role="group" aria-label="${L('选中菜品的操作','Actions for selected dishes')}"><div><b>${L(`已选 ${lines.length} 道`,`${lines.length} selected`)}</b>${btn({label:L('全选','All'),size:'sm',variant:'text',action:'front-line-all'})}${btn({label:L('取消','Clear'),size:'sm',variant:'text',action:'front-line-none'})}</div><div>${act('rush',L('催菜','Rush'),has('sent','cooking'))}${act('serve',L('上菜','Serve'),has('sent','cooking','ready'))}${act('hold',L('等叫','Hold'),has('sent'))}${act('fire',L('叫起','Fire'),has('hold'))}${sheet('void',L('退菜','Void'),lines.some(l=>!l.voidPending))}${sheet('gift',L('赠送','Gift'),lines.some(l=>!l.gift&&!l.voidPending))}${sheet('split',L('拆到别桌','Split'),lines.some(l=>!l.gift&&!l.voidPending&&!l.weighed))}</div></div>`;
}
/** 「更多」里的项目：桌台页和点餐页共用。 */
export function tableMenu(o,state,{L,table}){
  const lock=lockReason(state,o),batch=recallable(o),live=o.lines.some(l=>l.status!=='void');
  const item=(sheet,label,icon,disabled=false,danger=false)=>({label,icon,disabled,danger,action:'front-sheet',data:{sheet,table}});
  const page=(route,label,icon,params={table})=>({label,icon,action:'page-open',data:{route,params:JSON.stringify(params)}});
  if(state==='prepaid')return [page('front-prepaid',L('先付单','Prepaid orders'),'receipt'),item('guests',L('改人数','Change guests'),'users'),item('move',L('转台','Move table'),'table'),page('front-records',L('本桌纪录','Table log'),'clock'),item('clean',L('客人离开、清台','Guests left, clean'),'check')];
  return [item('guests',L('改人数','Change guests'),'users',!!lock),item('move',L('转台','Move table'),'table',!!lock),item('join',L('拼桌','Join tables'),'plus',!!lock),item('merge',L('并台','Merge bills'),'users',!!lock),item('split',L('拆单','Split bill'),'split',!!lock||!live),
    item('void',L('退菜','Void dishes'),'trash',!!lock&&lock!=='paid'||!live),item('gift',L('赠送','Gift'),'gift',!!lock||!live),{label:batch.length?L(`撤回上一批 · ${sum(batch)} 份`,`Recall last batch · ${sum(batch)}`):L('撤回上一批（已开始做）','Recall last batch (started)'),icon:'refresh',action:'front-recall',data:{table},disabled:!!lock||!batch.length},
    state==='dining'||state==='bill'?{label:state==='bill'?L('取消待结账 · 以后开放','Undo bill request · Later'):L('顾客要结账 · 以后开放','Guest asks for bill · Later'),icon:'cash',action:'front-ask-bill',data:{table},disabled:!!lock||!live}:null,
    page('front-returns',L('退菜申请','Void requests'),'note',{}),item('scan',L('扫码入桌 · 以后开放','QR join · Later'),'qr'),page('front-records',L('本桌纪录','Table log'),'clock'),live?item('release',L('客人离开、放台','Release table'),'back',lock==='paid',true):item('cancel',L('取消开桌','Cancel seating'),'close',false,true)].filter(Boolean);
}
export const menuGrid=items=>`<div class="action-list">${items.map(i=>btn({label:i.label,icon:i.icon,action:i.action,data:i.data,disabled:i.disabled,variant:i.danger?'danger':''})).join('')}</div>`;

/** o 是主桌的单；demo 是演示状态；notice 是批量操作没全做成的提示。 */
export function dockHtml({L,s,online,table,order:o,state,joined,selection,mobileOpen,fees,feesHtml,demo='normal',notice='',busy=false}){
  const t=orderTotals(o),lock=demo==='busy'?'busy':lockReason(state,o),drafts=o.lines.filter(l=>l.status==='new'),held=o.lines.filter(l=>l.status==='hold'),sent=o.lines.filter(l=>!['new','hold'].includes(l.status)).sort((a,b)=>rank[a.status]-rank[b.status]),count=unsentQty(o),waiting=sum(drafts)-count,chosen=o.lines.filter(l=>selection.has(l.id)&&selectable(l)),sending=busy||demo==='sending';
  const env={L,s,table,selection,locked:!!lock||sending};
  const block=blocked(L,['loading','error','denied'].includes(demo)?demo:'normal',{key:'dock',deniedText:L('这个账号只能看自己开的桌。','This account can only see its own tables.')});
  const head=`<div class="dock-header"><div class="dock-top"><h2>${esc(table)}</h2><span class="tag">${tableStateText(state,L)}</span>${o.paid?tag(L('已付清','Paid'),'ok'):''}<span class="push"></span>${button(L('加菜','Add'),'add-more','text',lock?'disabled':'')}${button('···','more','icon-btn',`aria-label="${L('更多操作','More actions')}"`)}${button('×','close-cart','icon-btn mobile-close',`aria-label="${L('关闭账单','Close order')}"`)}</div><span class="dock-meta">${o.guests} ${L('人 · 堂食 · 单号','guests · Dine-in · Order')} #30${esc(table)}${joined.length?' · '+L('拼','Joined')+' '+esc(joined.join('、')):''}${o.member?' · '+L('会员已绑定','Member linked'):''}${o.note?' · '+esc(o.note):''}</span></div>`;
  if(block)return `<aside class="dock ${mobileOpen?'mobile-open':''}" aria-label="${L('桌单','Table order')}">${head}<div class="cart-lines">${block}</div></aside>`;
  const say=[lock==='paying'&&banner({tone:'warn',icon:'lock',text:L('结账中，菜单和账单都锁住了。要改先取消结账。','Checkout in progress. The bill is locked.')}),lock==='paid'&&banner({tone:'ok',text:L('已付清，客人还在用餐。加点请另开一单。','Paid in full. New items need a new bill.')}),lock==='busy'&&banner({tone:'warn',icon:'lock',text:L('2 号收银台正在改这桌，等它改完就能操作。','Register 02 is editing this table.'),actionHtml:btn({label:L('刷新','Refresh'),size:'sm',variant:'text',action:'front-demo-reset',data:{key:'dock'}})}),
    !online&&banner({tone:'warn',icon:'offline',text:L('离线：可以点菜，送厨会排队，连线后自动补送。','Offline: orders are queued and sent once online.')}),demo==='sendfail'&&banner({tone:'bad',text:L('有 1 道没送成：刚刚沽清。其余已送厨。','1 dish was not sent: just sold out. The rest went through.'),actionHtml:btn({label:L('知道了','OK'),size:'sm',variant:'text',action:'front-demo-reset',data:{key:'dock'}})}),
    (notice||demo==='partial')&&banner({tone:'warn',text:notice||L('催了 2 道，1 道没催成：已经做好了','Rushed 2, 1 skipped: already cooked'),actionHtml:btn({label:L('知道了','OK'),size:'sm',variant:'text',action:'front-notice-clear'})})].filter(Boolean).join('');
  const empty=!o.lines.length,allServed=!empty&&!drafts.length&&o.lines.filter(l=>l.status!=='void').every(l=>l.status==='served');
  const group=(title,rows,extra='')=>rows.length?`<div class="group-title"><span>${title} · ${sum(rows.filter(l=>l.status!=='void'))} ${L('份','pcs')}</span>${extra}</div>${rows.map(l=>lineHtml(l,env)).join('')}`:'';
  const pre=o.prepay;
  return `<aside class="dock ${mobileOpen?'mobile-open':''}" aria-label="${L('桌单','Table order')}">${head}<div class="cart-shortcuts">${button(L('会员','Member'),'member',o.member?'active':'',lock?'disabled':'')}${button(L('优惠券','Coupon'),'coupon',o.coupon?'active':'',lock?'disabled':'')}${button(L('备注','Note'),'note','',lock?'disabled':'')}${pre?btn({label:L('先付单','Orders'),action:'page-open',data:{route:'front-prepaid',params:JSON.stringify({table})}}):btn({label:L('转台','Move'),action:'front-sheet',disabled:!!lock,data:{sheet:'move',table}})}</div>
  <div class="cart-lines">${say?`<div class="front-says">${say}</div>`:''}${empty?`<div class="empty"><strong>${pre?L('点好菜先付款，再送厨','Order, pay, then send'):L('这桌还没点菜','No dishes yet')}</strong><small>${L('从菜单选择第一道菜','Pick the first dish from the menu')}</small></div>`:''}${group(waiting&&!count?L('未送出 · 排队中','Not sent · Queued'):L('未送出','Not sent'),drafts,count&&!lock?button(L('清空','Clear'),'clear','text'):'')}${group(L('等叫','On hold'),held,lock||sending?'':btn({label:L('整轮叫起','Fire all'),size:'sm',variant:'text',action:'front-line-act',data:{name:'fire-all'}}))}${group(allServed?L('全部上完','All served'):L('已送厨','Sent'),sent)}</div>
  ${chosen.length?pickBar(chosen,{L,table,busy:sending}):''}<footer class="order-footer"><div class="total-row"><div>${button((lock?L('应收','Total'):L('预计应收','Estimated'))+' · '+L('明细','Details')+(fees?' −':' +'),'fees')}<small>${t.qty} ${L('份','pcs')}${t.discount?' · −'+money(t.discount):''}</small></div><b class="amount">${money(o.paid?0:t.due)}</b></div>${lock?'':`<div class="discount-strip"><span>${L('优惠','Savings')} −${money(t.discount)}</span>${button(o.coupon?L('已用券 · 取消','Coupon · Remove'):L('满200减10','¥10 off ¥200'),'coupon','text')}</div>`}${fees?feesHtml:''}<div class="order-actions">${pre?btn({label:L('先付单','Orders'),action:'page-open',size:'lg',data:{route:'front-prepaid',params:JSON.stringify({table})}})+btn({label:L('去付款','Go to payment')+(count?' · '+count:''),variant:'primary',size:'lg',action:'front-sheet',disabled:!count||!online,data:{sheet:'prepaid-pay',table}}):o.paid?btn({label:L('本桌纪录','Table log'),size:'lg',action:'page-open',data:{route:'front-records',params:JSON.stringify({table})}})+btn({label:L('清台','Clean'),variant:'primary',size:'lg',action:'front-sheet',data:{sheet:'clean',table}})
    :btn({label:(online?L('送厨','Send'):L('排队送厨','Queue'))+(count?' · '+count:''),action:'send',size:'lg',disabled:!count||!!lock,loading:sending})+`${button(lock==='paying'?L('继续收款','Resume payment'):L('结账','Checkout'),'checkout','primary checkout-action',!t.qty||lock==='busy'?'disabled':'')}`}</div></footer></aside>`;
}
