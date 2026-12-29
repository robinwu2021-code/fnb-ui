// C 组各页共用：角色与权限、演示状态切换、主管授权、焦点保持。
import * as ui from '../../components/index.mjs';
import {esc,btn,stateView,skeleton,banner,chips,keypad,keypadPress,pinDots,tag,card} from '../../components/index.mjs';

export const pad2=n=>String(n).padStart(2,'0');
/** 演示时钟：打开页面时是 13:05，往后照走，和演示单的时间对得上。ago：几分钟前。 */
const loaded=Date.now();
export const now=(ago=0)=>{const m=13*60+5+Math.floor((Date.now()-loaded)/60000)-ago;return `${pad2(Math.floor(m/60)%24)}:${pad2(m%60)}`;};
/** 规格里「标准 / Regular」这种写法按当前语言取一边。 */
export const specLabel=(ctx,text)=>String(text||'').split(' · ').map(p=>{const pair=p.split(' / ');return pair.length===2?ctx.L(...pair):p;}).join(' · ');
export const inLang=(ctx,lines)=>lines.map(l=>({...l,spec:specLabel(ctx,l.spec)}));
/** 已经付过的桌单：付清了还在坐，或先付桌（没付的加点还是「未送出」，由先付单收）。 */
export const paidAlready=o=>!!o.paid||!!o.prepay&&o.lines.length>0&&!o.lines.some(l=>l.status==='new');
/** 正在用餐、有点菜的桌；拼到别桌的副桌不重复算。unpaidOnly：付清了还在坐的不算。 */
export const busyTables=(ctx,unpaidOnly=true)=>ctx.data.tables.filter(t=>!t.joinedTo&&ui.isServing(ctx.tableState(t))&&ctx.data.orders[t.id]?.lines.length&&!(unpaidOnly&&paidAlready(ctx.data.orders[t.id])));
export const nameOf=(x,ctx)=>ctx.L(x.name,x.en||x.name);

// —— 角色 ——
export const roles=[['server','服务员','Server'],['cashier','收银','Cashier'],['lead','主管','Supervisor'],['manager','店长','Manager']];
const all=['server','cashier','lead','manager'],desk=all.slice(1),lead=all.slice(2);
/** 谁能做什么。approve：给别人授权（折扣、退款、作废）。 */
const perms={cash:desk,refund:desk,shift:desk,handle:desk,stored:desk,redeem:desk,memberEdit:desk,phone:desk,approve:lead,dayClose:lead,reports:lead,points:lead,promoEdit:lead};
export const demo={role:'cashier',scenes:{}};
export const can=what=>perms[what].includes(demo.role);
export const roleName=(ctx,key=demo.role)=>{const r=roles.find(x=>x[0]===key);return ctx.L(r[1],r[2]);};
export const sceneOf=route=>demo.scenes[route]||'normal';
export const isOffline=(ctx,route)=>!ctx.online||sceneOf(route)==='offline';

const pick=({label,input,value,items,data=''})=>`<label class="cashier-pick"><span>${esc(label)}</span><select data-input="${input}"${data}>${items.map(([v,t])=>`<option value="${esc(v)}"${v===value?' selected':''}>${esc(t)}</option>`).join('')}</select></label>`;
const common=[['normal','正常','Normal'],['empty','空','Empty'],['loading','读取中','Loading'],['error','读取失败','Load failed'],['offline','离线','Offline'],['denied','没有权限','No access']];
/** 右上角两个下拉：演示状态、角色。只为看原型，正式版没有。 */
export const demoTools=(ctx,route,states=[],base=common)=>`<div class="cashier-demo">${pick({label:ctx.L('演示状态','Demo state'),input:'cashier-demo-scene',value:sceneOf(route),data:` data-route="${esc(route)}" id="cashier-scene-${esc(route)}"`,items:[...base,...states].map(([v,a,b])=>[v,ctx.L(a,b)])})}${pick({label:ctx.L('角色','Role'),input:'cashier-demo-role',value:demo.role,data:` id="cashier-role-${esc(route)}"`,items:roles.map(([v,a,b])=>[v,ctx.L(a,b)])})}</div>`;

export const loadError=(ctx,text='')=>stateView({kind:'error',title:ctx.L('没读到资料','Could not load'),text:text||ctx.L('请检查网络后再试。','Check the network and try again.'),actionsHtml:btn({label:ctx.L('重试','Retry'),action:'cashier-retry',variant:'primary'})});
export const denied=(ctx,text='')=>stateView({kind:'denied',title:ctx.L('没有权限','No access'),text:text||ctx.L(`「${roleName(ctx)}」不能看这一页，请找主管或店长。`,`${roleName(ctx)} cannot open this page. Ask a supervisor or manager.`)});
export const offlineView=(ctx,text='')=>stateView({kind:'offline',title:ctx.L('现在离线','You are offline'),text:text||ctx.L('这一页要连线才能用，连线后会自动更新。','This page needs a connection. It refreshes when back online.'),actionsHtml:btn({label:ctx.L('重试','Retry'),action:'cashier-retry'})});
export const soonTag=ctx=>tag(ctx.L('以后开放','Coming later'),'info');

/**
 * 建一页，统一画好空、读取中、读取失败、离线、没有权限。
 * need：看这页要的权限；offline：block 整页不能用，或一段说明文字 [中,英]（页面照画，顶上放横幅）；
 * empty：[标题中,标题英,说明中,说明英]；body(ctx,{scene,offline}) 画正常内容。
 */
export function makePage({states=[],need='',offline='block',empty=null,emptyActions,head,body,shell='full',...rest}){
  const {route}=rest;
  return {shell,...rest,
    head:ctx=>(head&&!['loading','error','denied'].includes(sceneOf(route))?head(ctx):'')+demoTools(ctx,route,states),
    render(ctx){
      const scene=sceneOf(route),off=isOffline(ctx,route),box=html=>card({body:html});
      if(scene==='loading')return box(skeleton({count:6,L:ctx.L}));
      if(scene==='error')return box(loadError(ctx));
      if(scene==='denied'||(need&&!can(need)))return box(denied(ctx));
      if(off&&offline==='block')return box(offlineView(ctx));
      if(scene==='empty'&&empty)return box(stateView({title:ctx.L(empty[0],empty[1]),text:empty[2]?ctx.L(empty[2],empty[3]):'',actionsHtml:emptyActions?.(ctx)||''}));
      return (off?banner({tone:'warn',icon:'offline',text:ctx.L(...offline)}):'')+body(ctx,{scene,offline:off});
    }};
}

/** 重画后把焦点放回原来的键或输入框（整块换掉时焦点会丢）。 */
export function keepFocus(paint){
  const a=document.activeElement,id=a?.id,data=a?.dataset?.action?{...a.dataset}:null,caret=id?[a.selectionStart,a.selectionEnd]:null;
  paint();
  const same=el=>Object.entries(data).every(([k,v])=>el.dataset[k]===v);
  const el=id?document.getElementById(id):data?[...document.querySelectorAll(`[data-action="${data.action}"]`)].filter(same).at(-1):null;
  if(!el||el===document.activeElement)return;
  el.focus({preventScroll:true});if(caret?.[0]!=null)try{el.setSelectionRange(...caret);}catch{}
}
/** 窄屏时左列表右详情变成上下排，选完把详情滚进来。 */
export const revealSide=()=>{if(matchMedia('(max-width:950px)').matches)document.querySelector('.ui-split-side')?.scrollIntoView({block:'start',behavior:'smooth'});};

// —— 主管授权 ——
const approvers=[{id:'lead',name:'周岚',en:'Zhou Lan'},{id:'manager',name:'陈明',en:'Chen Ming'}];
let pin=null;
function drawPin(ctx){
  const {L}=ctx;
  keepFocus(()=>ctx.drawer({title:L('需要授权','Approval needed'),onClose:()=>{const done=pin?.resolve;pin=null;done?.(null);},
    body:`<div class="cashier-stack"><p>${esc(pin.text)}</p>${chips({label:L('谁来授权','Approver'),action:'cashier-pin-who',value:pin.who,items:approvers.map(a=>({value:a.id,label:`${nameOf(a,ctx)} · ${roleName(ctx,a.id)}`}))})}${pinDots({filled:pin.code.length,error:pin.error?L('密码不对，请再输一次','Wrong PIN. Try again'):'',L})}${keypad({mode:'pin',action:'cashier-pin-key',L})}<small>${L('演示：任意 4 位都通过，0000 会失败。','Demo: any 4 digits pass; 0000 fails.')}</small></div>`}));
}
/** 主管、店长自己做就直接通过；其他角色弹出密码。返回授权人名字，取消返回 null。 */
export function approve(ctx,text){
  if(can('approve'))return Promise.resolve(roleName(ctx));
  return new Promise(resolve=>{pin={text,who:'lead',code:'',error:false,resolve};drawPin(ctx);});
}
export const commonActions={
  'cashier-retry'(_,ctx){demo.scenes[ctx.route]='normal';ctx.toast('已重新读取','Reloaded');ctx.render();},
  'cashier-pin-who'(el,ctx){if(!pin)return;pin.who=el.dataset.value;drawPin(ctx);},
  'cashier-pin-key'(el,ctx){
    if(!pin)return;pin.error=false;pin.code=keypadPress(pin.code,el.dataset.key,{mode:'pin'});
    if(pin.code.length<4)return drawPin(ctx);
    if(pin.code==='0000'){pin.code='';pin.error=true;return drawPin(ctx);}
    const done=pin.resolve,who=nameOf(approvers.find(a=>a.id===pin.who),ctx);pin=null;ctx.closeDrawer();done(who);
  }
};
export const commonInputs={
  'cashier-demo-scene'(value,ctx,el){demo.scenes[el.dataset.route]=value;ctx.render();demo.after?.(ctx);},
  'cashier-demo-role'(value,ctx){demo.role=value;ctx.render();demo.after?.(ctx);}
};

/** 二维码、柱状图由组件库提供；还没加好时先用文字代替，不各做一套。 */
export const qr=(ctx,opts)=>ui.qrCode?ui.qrCode({L:ctx.L,...opts}):`<div class="cashier-qr-text">${esc(opts.label)}<small>${ctx.L('二维码示意','QR placeholder')}</small></div>`;
export const bars=(ctx,opts)=>ui.barChart?ui.barChart({L:ctx.L,...opts}):ui.keyValues(opts.items.map(i=>[i.label,i.text||String(i.value)]));
