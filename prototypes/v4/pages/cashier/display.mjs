// C18 客显：副屏画面，跟着点菜和结账换。这里在主屏里画一块预览。
import {esc,money,chips,card,banner,stateView,billLines,billTotals,resultView,heroPanel,isServing} from '../../components/index.mjs';
import {dishes} from '../../menu.mjs';
import {makePage,qr,inLang} from './common.mjs';
import {liveCheck} from './checkout.mjs';
import {paidOf,leftOf} from './check.mjs';

const slides=[['欢迎光临','Welcome','慢慢看菜单，需要帮忙随时叫我们','Take your time. We are happy to help'],['冬天喝碗汤','Warm up with soup','汤羹会员日立减','Member offers on soups'],['会员储值有礼','Stored value bonus','充 ¥500 送 ¥50，请问店员','Pay ¥500, get ¥50 extra. Ask our staff']];
let slide=0,timer=null,mode='auto',table='';
const page=makePage({route:'cashier-display',title:['客显','Customer display'],entry:[{place:'manage'},{place:'checkout-more',label:['客显','Display']}],back:'manage',offline:['离线中，客显显示本机的账单，不显示收款码。','Offline. Shows local bills without a payment QR.'],empty:['没有接副屏','No second screen','接上副屏后会自动显示。','It shows automatically once connected.'],
  enter(ctx){table=ctx.params.table||ctx.data.activeTable;mode='auto';clearInterval(timer);timer=setInterval(()=>{slide=(slide+1)%slides.length;const el=document.querySelector('.cashier-screen.idle');if(el)el.innerHTML=slideHtml(ctx);},5000);},
  leave(){clearInterval(timer);timer=null;},
  body(ctx,{offline}){
    const {L,data}=ctx,live=liveCheck(ctx,table),tables=data.tables.filter(t=>!t.joinedTo&&isServing(ctx.tableState(t))||t.id===table),auto=!live?'idle':live.stage==='settled'?'done':live.check.locked?'pay':live.lines.length?'order':'idle',now=mode==='auto'?auto:mode;
    return `<div class="cashier-stack">${chips({label:L('跟着哪一桌','Follow table'),action:'cashier-display-table',value:table,items:tables.map(t=>({value:t.id,label:t.id}))})}${chips({label:L('画面','Screen'),action:'cashier-display-mode',value:mode,items:[['auto','自动跟随','Follow'],['idle','待机','Standby'],['order','点菜中','Ordering'],['pay','待付款','Awaiting payment'],['done','收款结果','Result']].map(([v,a,b])=>({value:v,label:L(a,b)}))})}</div>${card({title:L('副屏预览','Second screen preview'),body:`<div class="cashier-screen ${now}">${screen(ctx,now,live,offline)}</div>`})}<small>${L('正式版在副屏自动显示，不会出现电话、会员号等资料。','The real display runs on the second screen and never shows phone or member numbers.')}</small>`;
  },
  actions:{'cashier-display-table'(el,ctx){table=el.dataset.value;ctx.render();},'cashier-display-mode'(el,ctx){mode=el.dataset.value;ctx.render();}}
});
const slideHtml=ctx=>{const x=slides[slide];return `<div class="cashier-slide"><h2>${ctx.L(x[0],x[1])}</h2><p>${ctx.L(x[2],x[3])}</p><div class="cashier-dots" aria-hidden="true">${slides.map((_,i)=>`<i class="${i===slide?'on':''}"></i>`).join('')}</div></div>`;};
// NearGo 风格：左边账单，右边深色付款面板
const isNear=ctx=>ctx.s.style==='neargo';
function screen(ctx,now,live,offline){
  const {L}=ctx;if(now==='idle')return slideHtml(ctx);
  if(!live||!live.lines.length&&now!=='done')return stateView({title:L('这一桌还没点菜','Nothing ordered yet')});
  const {bill,lines,check}=live,left=check.locked?leftOf(check):bill.due;
  if(now==='done'&&isNear(ctx))return heroPanel({eyebrow:ctx.storeName(),title:L('付款成功','Paid'),meta:L('桌台','Table')+' '+table,amount:check.closed?paidOf(check):bill.due,foot:check.payments.some(p=>p.change)?L('找零 ','Change ')+money(check.payments.reduce((n,p)=>n+(p.change||0),0)):L('谢谢光临，欢迎再来','Thank you. See you again')});
  if(now==='done')return resultView({title:L('付款成功，谢谢光临','Paid. Thank you'),amount:check.closed?paidOf(check):bill.due,text:check.payments.some(p=>p.change)?L('找零 ','Change ')+money(check.payments.reduce((n,p)=>n+(p.change||0),0)):L('欢迎再来','See you again')});
  const names={member:L('会员优惠','Member'),coupon:L('优惠券','Coupon'),activity:L('活动','Offer'),percent:L('折扣','Discount')};
  const totals=billTotals({subtotal:bill.sub,fees:[[L('服务费','Service'),bill.service]],discounts:bill.discounts.map(([k,v])=>[names[k],v]),due:bill.due,paid:check.locked?paidOf(check):0,estimated:now==='order',L});
  if(isNear(ctx)){
    const image=l=>dishes.find(d=>d.id===l.dishId)?.image||'',say=text=>`<span class="ui-hero-status">${esc(text)}</span>`;
    return `<div class="cashier-screen-bill"><h2>${L('您点的菜','Your order')}</h2>${billLines({lines:inLang(ctx,lines),L,thumbs:image})}${totals}</div>${heroPanel({eyebrow:ctx.storeName(),title:now==='order'?L('正在点餐','Ordering'):L('您的账单','Your bill'),meta:L('单号','Order')+' #30'+table+' · '+L('桌台','Table')+' '+table,amount:left,foot:now==='order'?L('预计金额，以结账为准','Estimated. Final at checkout'):'',actionsHtml:now==='order'?'':check.attempt?.method==='storeqr'&&!offline?qr(ctx,{text:check.attempt.id,label:L('请扫码付款（示例）','Scan to pay (sample)'),state:'ready'}):say(offline?L('现在请付现金','Please pay in cash'):L('请告诉店员怎么付款','Tell our staff how to pay'))})}`;
  }
  return `<div class="cashier-screen-bill"><h2>${now==='order'?L('您点的菜','Your order'):L('请核对账单','Please check your bill')}</h2>${billLines({lines:inLang(ctx,lines),L})}</div><div class="cashier-screen-pay">${totals}${now==='pay'?`<p>${L('还要付','To pay')} <b class="cashier-big">${money(left)}</b></p>${check.attempt?.method==='storeqr'&&!offline?qr(ctx,{text:check.attempt.id,label:L('请扫码付款（示例）','Scan to pay (sample)'),state:'ready'}):offline?banner({tone:'warn',text:L('现在请付现金','Please pay in cash')}):`<p>${L('请告诉店员怎么付款','Tell our staff how you would like to pay')}</p>`}`:''}</div>`;
}
export const displayPages=[page];
