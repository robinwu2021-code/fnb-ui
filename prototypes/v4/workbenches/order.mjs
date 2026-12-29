import {systemManagementButton} from '../components/controls.mjs?v=3.5';
import {uploadProductImage,removeProductImage,previewProductUrl} from '../components/product-media.mjs';
import {createAdmin,adminRoutes} from './admin.mjs?v=3.4.1';
import {componentGallery} from '../components/gallery.mjs?v=3.6';
import {libraryAction,libraryInput} from '../components/gallery-library.mjs';
import {managementGroups} from '../components/management.mjs?v=3.4.1';
import {createOverlays} from '../components/overlays.mjs';
import {isServing,toLineState} from '../components/rules.mjs';
import {btn} from '../components/base.mjs';
import {tableStateText} from '../components/business.mjs';
import {makeOrder,orderTotals,liveLines,addLine,sendLines,syncLines,lockReason,mainTable,joinedTables,settleTable} from '../pages/front/rules.mjs';
import {seedOrders,openNotices,log} from '../pages/front/data.mjs';
import {demo} from '../pages/front/demo.mjs';
import {dockHtml,dockState,dockStates,tableMenu,menuGrid} from '../pages/front/dock.mjs';
import {blocked,demoSelect,baseStates} from '../pages/front/sheet.mjs';
import {loadRegistry,parseHash} from '../pages/registry.mjs';
import {createPageHost,installPageStyles} from '../pages/host.mjs';
import {appHeader,appFooter} from '../components/chrome.mjs';
import {tables,tableAreas,renderTables,tableState} from './tables.mjs?v=3.6';
import {dishes} from '../menu.mjs';
import {changeQuantity,normalizeSettings,layoutConfig,defaults,serviceLabel,dealCuts} from '../model.mjs';
import {esc,money,button,names,dishCard,orderLine,orderToolbar} from '../components/ui.mjs';
import {groups} from '../settings/options.mjs?v=3.5';
import {localizer} from '../i18n/index.mjs';
const app=document.querySelector('#app'),modal=document.querySelector('#modal'),root=document.documentElement;
const read=(key,fallback)=>{try{return JSON.parse(localStorage.getItem(key))||fallback;}catch{return fallback;}};
const savedSettings=read('pos-v4-settings',{});
let s=normalizeSettings(savedSettings.compactRevision? savedSettings : {...savedSettings,scale:'standard',density:'compact'});
// 字体统一成 Pocket 的 GlobalOne UI：以前存过设置的浏览器换一次，之后自己改的照旧保留
if(!savedSettings.fontRevision)s.font=defaults.font;
if(['right','bottom'].includes(s.picture))s.picture=s.picture==='right'?'left':'top';
let settingsOpen=false,settingsTab=0,payment='cash';
// 新页面：pages/{front,kitchen,cashier}，由注册表加载；某个目录出错只影响它自己
const registry=await loadRegistry();installPageStyles(registry);for(const p of registry.problems)console.error('[pages]',p);
const ownRoute=()=>{const route=parseHash(location.hash).route;return adminRoutes.includes(route)||registry.owner(route)?route:'';};
const initialWorkspace=()=>ownRoute()?ownRoute():location.hash==='#order'?'order':location.hash==='#tables'?'tables':location.hash==='#components'||document.body.dataset.page==='components'?'components':'order';
let workspace=initialWorkspace(),selectedTable='A03',tableArea='all',tableFilter='all',tableQuery='',tableView='grid',gallerySection='foundations';
let orders=seedOrders(tables,dishes),active='A03';
let category='热销',query='',filter='all',online=true,fees=false,mobileOpen=false,currentModal='',lastFocus=null;
const L=localizer(()=>s.lang);
const order=()=>orders[active],tableOf=id=>tables.find(t=>t.id===id),stateOf=id=>tableOf(id)?tableState(tableOf(id),orders):'idle',mainId=id=>mainTable(tables,tableOf(id))?.id||id;
const {selection}=dockState;
/** 换当前桌：拼桌的副桌跳到主桌，并清掉选中的行。 */
function setActive(id){id=mainId(id);if(id!==active){selection.clear();dockState.notice='';}active=id;}
/** 这桌现在不能加菜、改菜的原因；空＝可以。 */
function stopReason(){const st=stateOf(active),why=lockReason(st,order());return !isServing(st)?['先开桌，再点菜','Seat the table first']:why==='paying'?['结账中，菜单已锁住','Locked during checkout']:why==='paid'?['这桌已付清，加点请另开一单','Already paid. Open a new bill']:demo.dock==='busy'?['别的设备正在改这桌','Another device is editing this table']:null;}
const allowed=()=>{const why=stopReason();if(why)toast(...why);return !why;};
/** 送厨：在线时转圈半秒；离线时排队。 */
function sendNow(){
 if(dockState.busy||!allowed())return;const o=order(),id=active;
 if(!online){const n=sendLines(o,{online});if(n)log(id,`送厨排队 ${n} 份`,`Queued ${n} items`);refreshOrder();toast('已存在本机，连线后自动送厨','Saved here. Sent once online');return;}
 dockState.busy=true;refreshOrder();setTimeout(()=>{dockState.busy=false;const n=sendLines(o,{online});if(n)log(id,`送厨 ${n} 份`,`Sent ${n} items`);refreshOrder();toast(online?`已送厨 ${n} 份（演示）`:'已存在本机，连线后自动送厨',online?`Sent ${n} items (demo)`:'Saved here. Sent once online');},450);
}
function setOnline(value){
 if(value===online){render();return;}
 online=value;let n=0;if(online)for(const o of Object.values(orders))n+=syncLines(o);
 render();toast(...(!online?['已改成离线（演示）','Offline (demo)']:n?[`已连线，补送 ${n} 份到厨房`,`Back online, sent ${n} queued items`]:['已连线','Online']));
}
const cats=[['热销','Popular'],['招牌','Signature'],['凉菜','Cold'],['热菜','Hot'],['主食','Staples'],['汤羹','Soups'],['饮品','Drinks'],['套餐','Sets'],['甜品','Desserts']];
let timer;
function toast(zh,en){const el=document.querySelector('#toast');el.textContent=L(zh,en);if(el.showPopover){el.popover='manual';if(el.matches(':popover-open'))el.hidePopover();el.showPopover();}el.classList.add('show');clearTimeout(timer);timer=setTimeout(()=>el.classList.remove('show'),3500);}
function saveSettings(){try{localStorage.setItem('pos-v4-settings',JSON.stringify({...s,compactRevision:1,fontRevision:1}));}catch{toast('显示设置无法保存；本次会话仍有效','Settings could not be saved; active for this session');}}
function applySettings(){for(const [k,v] of Object.entries(s))root.dataset[k]=v;root.lang=s.lang==='en'?'en':'zh-CN';document.title=host.owns(workspace)?`POS 4.0 · ${host.title(workspace)||L('页面','Page')}`:adminRoutes.includes(workspace)?L('POS 4.0 · 门店管理','POS 4.0 · Administration'):workspace==='components'?L('POS 4.0 · UI组件','POS 4.0 · UI Components'):workspace==='tables'?L('POS 4.0 · 桌台','POS 4.0 · Tables'):L('POS 4.0 · 点餐','POS 4.0 · Order');root.dataset.workspace=workspace;}
const navOn=key=>host.owns(workspace)?host.highlight(workspace)===key:key==='manage'?adminRoutes.includes(workspace):workspace===key;
function navigation(){return `<nav class="work-nav" aria-label="${L('工作台','Workbenches')}">${button(L('桌台','Tables'),'table-workspace',navOn('tables')?'active':'')}${button(L('点餐','Order'),'home',navOn('order')?'active':'')}${systemManagementButton(L,navOn('manage'))}${button(L('组件','Components'),'components',workspace==='components'?'active':'')}</nav>`;}
function categories(){return `<nav class="categories" aria-label="${L('菜单分类','Menu categories')}">${cats.map(([name,en])=>{const qty=liveLines(order()).filter(l=>{const d=dishes.find(x=>x.id===l.dishId);return name==='热销'?d?.hot:d?.category===name;}).reduce((n,l)=>n+l.qty,0);return `<button type="button" class="${category===name?'active':''}" data-action="category" data-value="${name}" aria-current="${category===name}"><span>${L(name,en)}</span>${qty?`<small>${qty}</small>`:''}</button>`;}).join('')}</nav>`;}
function matching(){return dishes.filter(d=>{const term=query.trim().toLowerCase();if(!admin.available(d))return false;const catMatch=category==='热销'?d.hot:category==='招牌'?d.tags.includes('招牌'):d.category===category;return (term?[d.name,d.en,d.id].some(x=>x.toLowerCase().includes(term)):catMatch)&&(filter==='all'||filter==='spicy'&&d.tags.includes('辣')||filter==='veg'&&(d.tags.includes('素')||['米饭','番茄蛋汤','鲜榨橙汁','酸梅汤','红糖糍粑'].includes(d.name)));});}
function menu(){
 const o=order(),state=demo.menu||'normal',why=stopReason(),stop=blocked(L,state==='offline'?'normal':state,{key:'menu',emptyTitle:L('菜单还没发布','No menu published'),emptyText:L('到「餐饮设定」发布菜单后，这里就能点菜。','Publish a menu in Dining setup to start ordering.'),deniedText:L('这个账号不能点菜，请找店长。','This account cannot take orders. Ask a manager.')}),ds=stop?[]:matching();
 const says=why?`<div class="front-menu-says"><div class="ui-banner warn" role="status"><span>${L(...why)}</span></div></div>`:'';
 return `<section class="menu-panel" aria-label="${L('菜品菜单','Dish menu')}"><div class="menu-heading"><h1>${L('点餐','Order')} <small>${active} · ${o.guests} ${L('人 / 堂食','guests / Dine-in')}</small></h1><div class="menu-heading-actions">${button(L('切换桌台','Switch table'),'tables','text')}</div></div>${orderToolbar({query,filter,picture:s.picture,L})}${says}${stop?'':`<div class="menu-caption"><small>${ds.length} ${online?L('道菜 · 点击加菜','dishes · Tap to add'):L('道菜 · 离线，余量是上次更新的','dishes · Offline, stock may be outdated')}</small></div>`}<div class="menu-scroll">${stop||`<div class="dish-grid ${why?'front-menu-locked':''}">${ds.map(d=>dishCard({...d,set:d.category==='套餐'&&!d.spec},s,L,liveLines(o).filter(l=>l.dishId===d.id).reduce((n,l)=>n+l.qty,0))).join('')}</div>${!ds.length?`<div class="empty"><strong>${L('没有找到菜品','No dishes found')}</strong><p>${L('试试其他分类或清空筛选','Try another category or clear filters')}</p>${button(L('清空筛选','Clear filters'),'reset-query')}</div>`:''}`}</div></section>`;
}
function amounts(t){return `<div class="fees"><div><span>${L('菜品小计','Subtotal')}</span><b>${money(t.sub)}</b></div><div><span>${serviceLabel(L)}</span><b>${money(t.service)}</b></div>${order().member?`<div><span>${L('会员95折（演示）','Member 5% off (demo)')}</span><b>−${money(Math.round(t.sub*.05))}</b></div>`:''}${dealCuts(t.sub,order().deal,order().coupon).map(([k,v])=>`<div><span>${k==='percent'?L(`整单减 ${order().deal.percent}%`,`${order().deal.percent}% off whole bill`):L('优惠券','Coupon')}</span><b>−${money(v)}</b></div>`).join('')}${order().activity?`<div><span>${L('午市活动 · 满100减5','Lunch offer · ¥5 off ¥100')}${t.sub<10000?' · '+L('未达门槛','Below minimum'):''}</span><b>−${money(t.sub>=10000?500:0)}</b></div>`:''}${order().coupon?`<div><span>${L('满200减10券','¥10 off ¥200')}${t.sub<20000?' · '+L('未达门槛','Below minimum'):''}</span><b>−${money(t.sub>=20000?1000:0)}</b></div>`:''}</div>`;}
function dock(){
 const st=stateOf(active),o=order();
 if(!isServing(st))return `<aside class="dock ${mobileOpen?'mobile-open':''}" aria-label="${L('桌单','Table order')}"><div class="dock-header"><div class="dock-top"><h2>${active}</h2><span class="tag">${tableStateText(st,L)}</span><span class="push"></span>${button('×','close-cart','icon-btn mobile-close',`aria-label="${L('关闭账单','Close order')}"`)}</div></div><div class="cart-lines"><div class="empty"><strong>${st==='cleaning'?L('这桌还没清台','This table needs cleaning'):L('这桌还没开桌','This table is not seated')}</strong><small>${L('开桌后就能点菜','Seat guests to start ordering')}</small></div></div><footer class="order-footer"><div class="order-actions">${btn({label:L('切换桌台','Switch table'),size:'lg',action:'tables'})}${btn({label:st==='cleaning'?L('清台','Clean'):L('开桌','Seat guests'),variant:'primary',size:'lg',action:'front-sheet',data:{sheet:st==='cleaning'?'clean':'open',table:active}})}</div></footer></aside>`;
 return dockHtml({L,s,online,table:active,order:o,state:st,joined:joinedTables(tables,active).map(t=>t.id),selection,mobileOpen,fees,feesHtml:fees?amounts(orderTotals(o)):'',demo:demo.dock,notice:dockState.notice,busy:dockState.busy});
}
function render(){
 for(const o of Object.values(orders))for(const l of o.lines)if(l.status==='queued'||l.status==='rush')Object.assign(l,toLineState(l));
 if(!orders[active])active=tables.find(t=>isServing(tableState(t,orders)))?.id||tables[0].id;
 host.sync(host.owns(workspace)?location.hash:'');
 const scrollers='.menu-scroll,.cart-lines,.categories,.table-grid-scroll,.table-detail-scroll,.management-nav,[data-scroll]',scrollKey=el=>el.dataset.scroll||el.className,scrolls={};for(const el of app.querySelectorAll(scrollers))scrolls[scrollKey(el)]=el.scrollTop;
 const focused=document.activeElement?.id&&document.activeElement.closest?.('[data-page-root],.gallery-demo')?document.activeElement:null,caret=focused?[focused.id,focused.selectionStart,focused.selectionEnd]:null;
 applySettings();root.classList.toggle('settings-open',settingsOpen);
 const config=layoutConfig(s.layout),left=config.dock==='left',catPosition=config.category;
 app.innerHTML=`<div class="app-shell">${appHeader({L,s,settingsOpen,navigation,storeName:admin.storeName(),notices:openNotices()})}${!online?`<div class="banner">${L('离线：可以点菜，送厨会排队，连线后自动补送。','Offline: orders are queued and sent once online.')}</div>`:''}${host.owns(workspace)?host.render(workspace):adminRoutes.includes(workspace)?admin.render(workspace):workspace==='components'?componentGallery({s,L,dishes,section:gallerySection}):workspace==='tables'?renderTables({L,orders,selected:selectedTable,area:tableArea,status:tableFilter,query:tableQuery,view:tableView,demo:demo.tables||'normal',moreHtml:host.entries('table-more',{table:selectedTable})}):`<main class="workbench" style="grid-template-areas:'${left?'dock catalog':'catalog dock'}';grid-template-columns:${left?'var(--dock-width) minmax(0,1fr)':'minmax(0,1fr) var(--dock-width)'}"><section class="catalog cat-${catPosition}" aria-label="${L('分类与菜品','Categories and dishes')}">${categories()}${menu()}</section>${dock()}</main><div class="bottom-cart"><div><small>${active} · ${orderTotals(order()).qty} ${L('份已点','items')}</small><strong>${money(orderTotals(order()).due)}</strong></div>${button(L('购物车','Cart'),'open-cart','primary')}</div>`}<div class="bottom-nav ${s.navigation==='top'?'mobile-worknav':''}">${navigation()}</div>${appFooter({L,online})}</div>`;
 for(const el of app.querySelectorAll(scrollers))if(scrolls[scrollKey(el)])el.scrollTop=scrolls[scrollKey(el)];
 if(caret){const el=document.getElementById(caret[0]);if(el){el.focus({preventScroll:true});try{el.setSelectionRange(caret[1],caret[2]);}catch{}}}
}
function show(title,body,footer=''){modal.classList.remove('checkout-modal','product-editor-modal');modal.setAttribute('aria-label',title);lastFocus=document.activeElement;modal.innerHTML=`<div class="modal-header"><h2>${title}</h2>${button('×','dismiss','icon-btn',`aria-label="${L('关闭','Close')}"`)}</div><div class="modal-body">${body}</div>${footer?`<div class="modal-footer">${footer}</div>`:''}`;if(!modal.open)modal.showModal();}
function dismiss(){modal.close();currentModal='';lastFocus?.isConnected&&lastFocus.focus();}
function settings(){
 const settingsScroll=document.querySelector('.settings-scroll')?.scrollTop||0;
 settingsOpen=true;render();let panel=document.querySelector('#display-panel');if(!panel){panel=document.createElement('aside');panel.id='display-panel';document.body.append(panel);}panel.setAttribute('aria-label',L('显示设置','Display settings'));
 const fields=groups[settingsTab][2],shapeOpen=panel.querySelector('.shape-settings')?.open;
 const field=([key,a,b,options])=>`<fieldset class="setting-options"><legend>${L(a,b)}</legend><div>${options.map(([v,x,y])=>`<button type="button" data-action="set-option" data-key="${key}" data-value="${v}" class="${s[key]===v?'active':''}" aria-pressed="${s[key]===v}">${L(x,y)}</button>`).join('')}</div></fieldset>`;
 const shapes=fields.filter(([key])=>['frame','button'].includes(key));
 panel.innerHTML=`<div class="panel-heading"><h2>${L('显示设置','Display settings')}</h2>${button('×','close-settings','icon-btn',`aria-label="${L('关闭显示设置','Close display settings')}"`)}</div><small>${L('即时生效 · 自动保存','Live preview · Auto-save')}</small><div class="settings-tabs">${groups.map(([a,b],i)=>button(L(a,b),'settings-tab',i===settingsTab?'active':'',`data-value="${i}" aria-pressed="${i===settingsTab}"`)).join('')}</div><div class="settings-scroll">${fields.filter(([key])=>!['frame','button'].includes(key)).map(field).join('')}${shapes.length?`<details class="shape-settings" ${shapeOpen?'open':''}><summary>${L('形状微调','Shape details')}</summary>${shapes.map(field).join('')}</details>`:''}${settingsTab===1?`<p class="setting-note">${L('图文左右 / 上下排列在点餐搜索行右侧切换。','Switch horizontal / vertical cards at the right of the order search row.')}</p>`:''}</div><div class="panel-footer">${button(L('恢复默认','Reset'),'reset-settings')}${button(L('完成','Done'),'close-settings','primary')}</div>`;
 panel.querySelector('.settings-scroll').scrollTop=settingsScroll;
}
function closeSettings(){settingsOpen=false;document.querySelector('#display-panel')?.remove();render();}
function refreshOrder(){render();if(currentModal==='checkout')checkout();else if(currentModal==='benefits')benefits();}
function quick(){
 currentModal='quick';const o=order(),st=stateOf(active),lock=lockReason(st,o)?'disabled':'';
 show(L('更多操作','More actions')+' · '+active,`${isServing(st)?menuGrid(tableMenu(o,st,{L,table:active})):''}<h3 style="margin:18px 0 10px">${L('账单','Bill')}</h3><div class="action-list">${button(o.member?L('解绑会员','Unlink member'):L('绑定演示会员','Link demo member'),'member','',lock)}${button(L('整单备注','Order note'),'note','',lock)}${button(L('切换桌台','Switch table'),'tables')}${button(L('优惠券','Coupon'),'coupon','',lock)}${button(L('平台券','Platform voucher'),'platform','',lock)}${host.entries('order-more',{table:active})}</div>${demoSelect((a,b)=>a==='演示状态'?L('菜单演示状态','Menu demo state'):L(a,b),'menu',baseStates,demo.menu||'normal')}${demoSelect((a,b)=>a==='演示状态'?L('桌单演示状态','Order demo state'):L(a,b),'dock',[...baseStates.filter(x=>['normal','loading','error','denied'].includes(x[0])),...dockStates],demo.dock||'normal')}<p class="setting-note">${L('原型仅模拟本地订单，不连接实际支付、厨房或会员系统。','Local prototype; not connected to live payment, kitchen or membership services.')}</p>`);
}
function tablePicker(){
 currentModal='tables';const rows=tables.filter(t=>!t.off&&!t.joinedTo&&isServing(tableState(t,orders)));
 show(L('切换桌台','Switch table'),`<p class="setting-note">${L('选用餐中的桌继续点菜；空桌请到桌台页开桌。','Choose a dining table. Seat empty tables on the Tables page.')}</p><div class="table-choices">${rows.map(t=>{const o=orders[t.id],n=orderTotals(o);return `<button type="button" data-action="select-table" data-id="${t.id}" class="${active===t.id?'active':''}"><b>${t.id}</b><small>${tableStateText(stateOf(t.id),L)}${o.paid?' · '+L('已付清','Paid'):''}</small><small>${o.guests} ${L('人','guests')} · ${n.qty} ${L('份','items')}</small><strong>${o.paid?'':money(n.due)}</strong></button>`;}).join('')}</div>`,button(L('去桌台页','Open tables'),'table-workspace'));
}
function benefitCards(){const o=order();return `<div class="benefit-cards">${button(`<span>${L('会员优惠','Member')}</span><strong>${o.member?L('95折已启用','5% off applied'):L('绑定享95折','Apply 5% off')}</strong>`,'member',o.member?'active':'')}${button(`<span>${L('优惠券','Coupon')}</span><strong>${o.coupon?L('满200减10 · 已选','¥10 off ¥200 · On'):L('满200减10','¥10 off ¥200')}</strong>`,'coupon',o.coupon?'active':'')}${button(`<span>${L('储值卡 · 演示','Stored value · Demo')}</span><strong>${L('余额','Balance')} ¥500.00</strong>`,'stored-card',payment==='stored'?'active':'')}${button(`<span>${L('午市活动 · 演示','Lunch offer · Demo')}</span><strong>${o.activity?L('满100减5 · 已选','¥5 off ¥100 · On'):L('满100减5','¥5 off ¥100')}</strong>`,'activity',o.activity?'active':'')}</div>`;}
function benefits(){currentModal='benefits';show(L('优惠与会员资产','Benefits & membership'),benefitCards()+`<p class="notice">${L('优惠为本地演示，可叠加；储值卡仅预览抵扣，不扣除真实余额。','Local demo discounts may stack. Stored-value preview does not debit a real balance.')}</p>`,button(L('完成','Done'),'dismiss','primary'));}
function settledRecords(o){return `<section class="settled-section"><h3>${L('已结清记录','Settled bills')} <small>${o.paidRecords.length}</small></h3>${o.paidRecords.length?o.paidRecords.map(r=>`<div class="settled-row"><div><strong>${L(r.label,r.en)}</strong><small>${r.id} · ${r.time} · ${s.lang==='zh'?'扫码':'QR'}</small></div><b>${money(r.amount)}</b><span class="tag">${L('已结清','Settled')}</span></div>`).join(''):`<small>${L('暂无已结清记录','No settled bills')}</small>`}<small>${L('历史已结清金额独立展示，不计入本次应收。','Historical payments are separate from the current amount due.')}</small></section>`;}
function checkout(){
 // 收银会话做好结账后，在 pages/cashier 注册 cashier-checkout-open，这里就改开它；没注册时仍用下面的旧弹窗
 if(registry.handler('actions','cashier-checkout-open')){currentModal='';host.click({dataset:{action:'cashier-checkout-open',table:active}});modal.classList.add('checkout-modal');return;}
 currentModal='checkout';const o=order(),t=orderTotals(o),fresh=o.lines.filter(l=>['new','queued'].includes(l.status)),sent=o.lines.filter(l=>!['new','queued'].includes(l.status)),pending=fresh.length>0;
 const group=(label,lines)=>`<div class="bill-group-heading"><h3>${label}</h3><small>${lines.reduce((n,l)=>n+l.qty,0)} ${L('份','items')} · ${money(lines.reduce((n,l)=>n+l.unit*l.qty,0))}</small></div>${lines.map(l=>orderLine(l,s,L,false,false)).join('')||`<p class="bill-empty">${L('暂无菜品','No items')}</p>`}`;
 show(L('账单与结账','Bill & checkout'),`<div class="checkout-context"><strong>${active} · ${o.guests} ${L('人 · 堂食','guests · Dine-in')}</strong><small>#30${active} · ${t.qty} ${L('份菜品','items')}</small></div><div class="checkout-grid"><section class="checkout-items"><div class="checkout-title"><h3>${L('本次账单','Current unpaid bill')}</h3>${button(L('继续加菜','Add dishes'),'add-more','text')}</div><div class="checkout-lines">${group(L('未送出','Not sent'),fresh)}${group(L('已送厨','Sent'),sent)}</div>${settledRecords(o)}</section><section class="checkout-summary"><section class="benefits-section"><h3>${L('优惠与资产','Benefits & assets')}</h3>${benefitCards()}<div class="checkout-minor-actions">${button(L('整单备注','Order note'),'note','text')}${button(L('平台券','Voucher'),'platform','text')}${button(L('小票预览','Receipt'),'receipt','text')}${host.entries('checkout-more',{table:active},{variant:'text'})}</div></section><section class="amount-section"><h3>${L('金额明细','Bill breakdown')}</h3>${amounts(t)}<div class="checkout-due"><span>${L('本次应收','Amount due')}</span><b>${money(t.due)}</b></div>${payment==='stored'?`<div class="key-value stored-preview"><span>${L('储值卡拟抵扣','Stored-value preview')}</span><b>${money(Math.min(t.due,50000))}</b></div><div class="key-value"><span>${L('剩余需其他方式支付','Remaining balance')}</span><b>${money(Math.max(0,t.due-50000))}</b></div>`:''}</section><section class="payment-section"><h3>${L('收款方式','Payment method')}</h3><div class="payment-methods">${[['cash','现金','Cash'],['scan','扫码','QR'],['card','银行卡','Bank card'],['stored','储值卡','Stored value']].map(([v,a,b])=>button(L(a,b),'payment',payment===v?'active':'',`data-value="${v}" aria-pressed="${payment===v}"`)).join('')}</div><small>${L('原型演示，不执行真实收款或储值扣款。','Prototype only. No payment or stored-value debit.')}</small></section></section></div>`,button(L('返回点餐','Back to order'),'add-more','checkout-back')+button(L('送厨','Send')+' · '+fresh.reduce((n,l)=>n+l.qty,0),'checkout-send','checkout-send',pending?'':'disabled')+button(L('结账核对','Review payment')+' '+money(t.due),'payment-review','primary checkout-confirm',pending||!o.lines.length?'disabled':''));
 modal.classList.add('checkout-modal');
}
function setValue(key,value){s=normalizeSettings({...s,[key]:value});saveSettings();render();}
function handleAction(e){const target=e.target.closest('[data-action]');if(!target||target.disabled)return;if(target.dataset.action==='product-remove-image'){removeProductImage(target,L);return;}if(admin.click(target)||host.click(target)||libraryAction(target,host.ctx))return;const a=target.dataset.action,id=target.dataset.id;if(target.closest('.gallery-demo')&&a!=='card-layout'){toast('组件交互演示，不修改订单','Component demo; orders remain unchanged');return;}try{switch(a){case'settings':settingsOpen?closeSettings():settings();break;
case'components':workspace='components';location.hash='components';render();break;
case'close-settings':closeSettings();break;
case'settings-tab':settingsTab=Number(target.dataset.value);document.querySelector('.settings-scroll')?.scrollTo(0,0);settings();break;
case'set-option':setValue(target.dataset.key,target.dataset.value);settings();document.querySelector(`[data-key="${target.dataset.key}"][data-value="${target.dataset.value}"]`)?.focus({preventScroll:true});break;
case'card-layout':setValue('picture',target.dataset.value);break;
case'add-more':if(modal.open)dismiss();mobileOpen=false;workspace='order';location.hash='order';render();document.querySelector('#query')?.focus();break;
case'messages':host.click({dataset:{action:'front-sheet',sheet:'notices'}});break;
case'printer':show(L('打印状态 · 演示','Printer status · Demo'),`<div class="key-value"><span>${L('前台小票机','Receipt printer')}</span><b>${L('就绪','Ready')}</b></div><div class="key-value"><span>${L('厨房打印机','Kitchen printer')}</span><b>${L('就绪','Ready')}</b></div><p class="setting-note">${L('状态为示例数据，未连接真实设备。','Sample status; no physical devices connected.')}</p>`,host.entries('printer')+button(L('预览当前小票','Preview receipt'),'receipt'));break;
case'cash-drawer':toast('钱箱演示入口，未连接硬件','Demo cash drawer; no hardware connected');break;
case'help':show(L('点餐帮助','Ordering help'),`<p>${L('点击菜品加菜；有规格时先选规格。购物车内加减待下单菜品，送厨后核对结账。显示侧栏可即时切换风格与布局。','Tap dishes to add, choose options where available. Adjust pending items, send to kitchen, then review checkout. Use the display panel for live layout changes.')}</p>`);break;
case'payment':payment=target.dataset.value;checkout();break;case'stored-card':payment=payment==='stored'?'cash':'stored';refreshOrder();break;case'activity':order().activity=!order().activity;refreshOrder();break;
case'checkout-send':sendNow();break;
case'payment-review':if(order().lines.some(l=>['new','queued'].includes(l.status))||!order().lines.length){toast('请先送厨后核对结账','Send pending items before reviewing payment');break;}show(L('模拟收款核对','Demo payment review'),`<h2>${money(orderTotals(order()).due)}</h2><p>${({cash:L('现金','Cash'),scan:L('扫码','QR code'),card:L('银行卡','Bank card'),stored:L('储值卡（仅预览）','Stored value (preview only)')})[payment]}</p><p>${L('未执行扣款或关单。实际收款功能将在后续版本接入。','No charge or order closure performed. Actual payments will be connected in a later release.')}</p>`,button(L('返回结账','Back to checkout'),'checkout','primary'));break;
case'receipt':show(L('小票预览 · 非正式凭证','Receipt preview · Demo'),`<h3>${L('南山小馆','Nanshan Bistro')} · ${active}</h3>${liveLines(order()).map(l=>`<div class="key-value"><span>${esc(s.lang==='en'?l.en:l.name)} ×${l.qty}${l.gift?' · '+L('赠送','Gift'):''}</span><b>${money(l.gift?0:l.unit*l.qty)}</b></div>`).join('')}${amounts(orderTotals(order()))}<p class="setting-note">${esc(admin.receiptFooter())}</p><div class="checkout-due"><span>${L('应收','Total')}</span><b>${money(orderTotals(order()).due)}</b></div>`,button(L('返回账单','Back to bill'),'checkout'));break;case'dismiss':dismiss();break;case'language':setValue('lang',s.lang==='zh'?'en':'zh');if(settingsOpen)settings();break;case'category':category=target.dataset.value;query='';render();break;case'filter':filter=target.dataset.value;render();break;case'clear-query':query='';render();document.querySelector('#query')?.focus();break;case'reset-query':query='';filter='all';render();break;case'add':{const d=dishes.find(x=>x.id===id);if(d.timed||d.stock===0||!allowed())return;const opt=admin.optionsFor(d),ask=d.spec||d.skus?.length||opt.flavors.some(f=>f.must);if(d.category==='套餐'||ask)host.click({dataset:{action:'front-sheet',sheet:d.category==='套餐'&&!d.spec&&!d.skus?.length?'set-meal':'spec',table:active,dish:d.id}});else{addLine(order().lines,d);render();}break;}case'qty':{if(!allowed())return;const l=order().lines.find(x=>x.id===id);changeQuantity(order().lines,id,Number(target.dataset.delta),dishes.find(d=>d.id===l.dishId));refreshOrder();break;}case'send':sendNow();break;case'fees':fees=!fees;render();break;case'quick':case'more':quick();break;case'member':order().member=!order().member;if(!['checkout','benefits'].includes(currentModal)&&modal.open)dismiss();refreshOrder();toast('演示会员状态已更新','Demo membership updated');break;case'coupon':if(order().coupon){order().coupon=false;if(!['checkout','benefits'].includes(currentModal)&&modal.open)dismiss();refreshOrder();}else if(orderTotals(order()).sub>=20000){order().coupon=true;if(!['checkout','benefits'].includes(currentModal)&&modal.open)dismiss();refreshOrder();toast('已使用演示满200减10券','Demo ¥10 off ¥200 coupon applied');}else toast('菜品小计未满200，优惠券不可用','Coupon requires a ¥200 food subtotal');break;case'platform':show(L('平台券','Platform voucher'),`<div class="notice">${L('平台验券为后续功能，本页未核销任何券。','Platform validation is planned. No voucher has been redeemed.')}</div>`,button(L('返回','Back'),'quick'));break;case'note':currentModal='note';show(L('整单备注','Order note'),`<label>${L('备注内容','Notes')}<textarea id="order-note" class="field-input" maxlength="120">${esc(order().note)}</textarea></label>`,button(L('保存备注','Save note'),'save-note','primary'));break;case'save-note':order().note=document.querySelector('#order-note').value.trim();dismiss();render();break;case'table-workspace':if(modal.open)dismiss();mobileOpen=false;workspace='tables';selectedTable=active;location.hash='tables';render();break;
case'inspect-table':selectedTable=selectedTable===id?'':id;render();if(selectedTable&&matchMedia('(max-width:700px)').matches)document.querySelector('.table-detail')?.scrollIntoView({block:'nearest',behavior:'smooth'});break;
case'table-view':tableView=target.dataset.value;render();break;
case'gallery-font':setValue('font',target.dataset.value);break;
case'table-status':tableFilter=target.dataset.value;render();break;
case'table-area':tableArea=target.dataset.value;if(tableArea!=='all'&&tables.find(t=>t.id===selectedTable)?.area!==tableArea)selectedTable='';render();break;
case'table-reset':tableArea='all';tableFilter='all';tableQuery='';render();break;
case'table-order':setActive(selectedTable);workspace='order';location.hash='order';render();break;
case'table-checkout':setActive(selectedTable);checkout();break;
case'table-note':setActive(selectedTable);show(L('整单备注','Order note'),`<textarea id="order-note" class="field-input" maxlength="120">${esc(order().note)}</textarea>`,button(L('保存备注','Save note'),'save-note','primary'));break;
case'table-benefits':setActive(selectedTable);benefits();break;
case'tables':tablePicker();break;case'select-table':setActive(id);dismiss();render();break;case'clear':show(L('清空未送出的菜？','Clear unsent items?'),`<p>${L('只清除未送出的菜，已送厨和待同步的保留。','Only unsent draft items will be removed. Sent and queued items remain.')}</p>`,button(L('取消','Cancel'),'dismiss')+button(L('确认清空','Clear drafts'),'confirm-clear','danger'));break;case'confirm-clear':order().lines=order().lines.filter(l=>l.status!=='new'||l.pendingSync);dismiss();render();break;case'checkout':checkout();break;case'rush':case'served':host.click({dataset:{action:'front-line-act',name:a==='rush'?'rush':'serve',id}});refreshOrder();break;case'open-cart':mobileOpen=true;render();break;case'close-cart':mobileOpen=false;render();break;case'reset-settings':s={...defaults};saveSettings();render();settings();break;case'future':if(registry.entries('shift').length){openRoute(registry.entries('shift')[0].route);break;}show(L('后续页面','Planned workspace'),`<p>${L('当前先完成点餐页，订单与班次工作台将在后续版本提供。','This prototype focuses on ordering. This workspace will follow in a later release.')}</p>`,button(L('返回点餐','Back to ordering'),'dismiss','primary'));break;case'home':workspace='order';location.hash='order';render();break;}}catch(err){toast(err.message==='stock'?'已超过可售数量':'此操作暂不可执行',err.message==='stock'?'Available stock exceeded':'This action is not available');}}
document.addEventListener('click',handleAction);
document.addEventListener('submit',e=>{if(e.target.getAttribute('id')==='gallery-product-form'){e.preventDefault();return;}if(host.submit(e)||admin.submit(e))return;if(e.target.id==='spec-form')e.preventDefault();});
document.addEventListener('change',e=>{if(e.target.name==='imageFile'){uploadProductImage(e,L);return;}if(admin.change(e))return;if(e.target.dataset.setting){const key=e.target.dataset.setting;setValue(key,e.target.value);settings();modal.querySelector(`[data-setting="${key}"]`)?.focus();}if(e.target.dataset.demo){if(e.target.dataset.demo==='network')setOnline(e.target.value==='online');}});
function searchInput(e){if(e.target.id==='table-query'&&!e.isComposing){tableQuery=e.target.value;const pos=e.target.selectionStart;render();const input=document.querySelector('#table-query');input.focus();input.setSelectionRange(pos,pos);return;}if(e.target.id!=='query'||e.isComposing)return;query=e.target.value;const pos=e.target.selectionStart;render();const el=document.querySelector('#query');el.focus();el.setSelectionRange(pos,pos);}
document.addEventListener('input',searchInput);document.addEventListener('compositionend',e=>{if(['query','table-query'].includes(e.target.id))searchInput(e);});
let hostStore='nanshan';const storeOrders=new Map();
/** 换到任意页面；关掉还开着的弹窗和抽屉。hash 可带参数，如 front-split?table=A03 */
function openRoute(hash){if(modal.open)dismiss();overlays.closeAll();mobileOpen=false;const {route}=parseHash(hash);if(['components','tables','order',...adminRoutes].includes(route)||registry.owner(route)){workspace=route;location.hash=hash;render();}else console.warn('[pages] 没有这个页面：',hash);}
function goAdmin(route){workspace=route;location.hash=route;render();}
const overlays=createOverlays({L}),navGroups=registry.managementGroups(managementGroups);
const admin=createAdmin({groups:navGroups,pageCtx:()=>host.ctx,tables,tableAreas,dishes,cats,L,show,dismiss,render,toast,go:goAdmin,onViewTable:id=>{selectedTable=id;tableArea='all';tableFilter='all';tableQuery='';},onTable:t=>{orders[t.id]=makeOrder(t.id,t.seats);},onStore:id=>{storeOrders.set(hostStore,{orders,active});const saved=storeOrders.get(id);orders=saved?.orders||Object.fromEntries(tables.map(t=>[t.id,makeOrder(t.id,t.seats)]));active=saved?.active||tables[0].id;selectedTable=active;tableArea='all';category='热销';query='';hostStore=id;}});
const host=createPageHost({registry,sidebar:route=>admin.sidebar(route),onEnter:route=>admin.reveal(route),base:{
 L,render,toast,show,dismiss,drawer:overlays.drawer,closeDrawer:overlays.closeDrawer,confirm:overlays.confirm,openRoute,
 get s(){return s;},get online(){return online;},storeName:()=>admin.storeName(),
 /** 共用演示数据：直接用这里的，不要自己 import tables.mjs（查询串不同会变成另一份） */
 data:{tables,tableAreas,dishes,categories:cats,get orders(){return orders;},get activeTable(){return active;},get selectedTable(){return selectedTable;}},
 tableState:t=>tableState(t,orders),billOf:id=>orderTotals(orders[mainId(id)]),
 /** 堂食用：规格组、发起结账、收完款、改网络、清掉选中的行 */
 specFor:d=>admin.specFor(d),optionsFor:d=>admin.optionsFor(d),checkout(id){setActive(id);checkout();},settleTable:(id,opts)=>{const r=settleTable(tables,orders,mainId(id),opts);log(mainId(id),'收完款','Payment collected');render();return r;},setOnline,clearSelection(){selection.clear();},
 openOrder(id){setActive(id);selectedTable=active;openRoute('order');},openTables(id){if(id){selectedTable=id;tableArea='all';tableFilter='all';tableQuery='';}openRoute('tables');}
}});
modal.addEventListener('close',()=>{currentModal='';});modal.addEventListener('click',e=>{if(e.target===modal){const r=modal.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)dismiss();}});
render();

window.addEventListener('hashchange',()=>{const next=ownRoute()?ownRoute():location.hash==='#tables'?'tables':location.hash==='#components'?'components':'order';if(next!==workspace){overlays.closeAll();if(modal.open&&(registry.owner(next)||registry.owner(workspace)))dismiss();}workspace=next;render();});

document.addEventListener('click',e=>{const a=e.target.closest('[data-gallery-anchor]');if(a){e.preventDefault();gallerySection=a.dataset.galleryAnchor;render();}});

window.addEventListener('storage',e=>{if(e.key==='pos-v4-settings'){s=normalizeSettings(read('pos-v4-settings',{}));render();if(settingsOpen)settings();}});

document.addEventListener('compositionend',e=>{host.input(e)||libraryInput(e,host.ctx);});
document.addEventListener('input',e=>{if(host.input(e)||libraryInput(e,host.ctx))return;admin.input(e);previewProductUrl(e,L);});
