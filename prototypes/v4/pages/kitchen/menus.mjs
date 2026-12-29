// B6 供应菜单（#manage?tab=menus）、B7 发布菜单（kitchen-publish）。改的都是草稿，发布后点餐页才换。
import {btn,iconButton,tag,tabs,chips,banner,card,list,listRow,stateView,toggle,field,formGrid,money,esc,splitView,segmentedControl} from '../../components/index.mjs';
import {setup,menuChanges,menuItems,pendingChanges,pendingCount,publishSteps,publishStep,overnight,slotProblem} from './data.mjs';
import {page,stateOf,nameOf,dishOf,form,formFoot,fail,checks,uid,switchRow} from './kit.mjs';
import {unrouted} from './home.mjs';

const view={id:'daily',tab:'items',cat:''};
const srcs=[['staff','店员点餐','Staff'],['qr','顾客扫码','Guest QR'],['platform','外送平台','Platforms']],fuls=[['dine','堂食','Dine-in'],['takeout','外带','Takeout'],['delivery','外送','Delivery']];
export const dayNames=[['日','Sun'],['一','Mon'],['二','Tue'],['三','Wed'],['四','Thu'],['五','Fri'],['六','Sat']];
const cur=()=>setup.menus.find(m=>m.id===view.id)||setup.menus[0];
const timeText=({L},m)=>m.time.all?L('营业时间内都供应','During opening hours'):`${m.time.days.length===7?L('每天','Daily'):m.time.days.map(d=>L('周'+dayNames[d][0],dayNames[d][1])).join(L('、',', '))} ${m.time.from}–${overnight([m.time.from,m.time.to])?L('隔天 ','next day '):''}${m.time.to}`;
const names=(ctx,keys,all)=>all.filter(([k])=>keys.includes(k)).map(([,a,b])=>ctx.L(a,b)).join(ctx.L('、',', '))||ctx.L('没有','None');
/** 现在能不能点：停用、空、没发布、时段外、供应中。 */
export function menuStatus(m,now=new Date()){
  if(m.off)return ['已停用','Disabled','neutral'];
  if(!menuItems(m).length&&!m.live)return ['空菜单','Empty','warn'];
  if(!m.live)return ['还没发布','Unpublished','warn'];
  if(!m.live.time.all){
    const t=now.getHours()*60+now.getMinutes(),mins=x=>{const [h,i]=x.split(':');return h*60+ +i;},{from,to,days}=m.live.time,a=mins(from),b=mins(to),day=now.getDay();
    const on=b>a?days.includes(day)&&t>=a&&t<b:days.includes(day)&&t>=a||days.includes((day+6)%7)&&t<b;
    if(!on)return ['时段外','Outside hours','neutral'];
  }
  return ['供应中','Serving','ok'];
}
function body(ctx,{state,empty}){
  const {L}=ctx,{dishes,categories}=ctx.data;
  if(empty)return stateView({title:L('还没有供应菜单','No menus yet'),text:L('建一份菜单，放进菜品，发布后就能点。','Create a menu, add dishes, then publish.'),actionsHtml:btn({label:L('新增菜单','New menu'),variant:'primary',action:'kitchen-menu-edit'})});
  const m=cur(),ch=menuChanges(m),en=categories.map(c=>c),catText=c=>{const x=en.find(y=>y[0]===c);return x?L(x[0],x[1]):c;};
  const left=list(setup.menus.map(x=>{const [a,b,tone]=menuStatus(x);return listRow({title:nameOf(ctx,x),tags:tag(L(a,b),tone)+(menuChanges(x).length?tag(L('有改动','Changed'),'warn'):''),sub:`${L(`${menuItems(x).length} 道菜`,`${menuItems(x).length} dishes`)} · ${timeText(ctx,x)}`,action:'kitchen-view-menu',data:{id:x.id},selected:x.id===m.id});}));
  const note=m.off?banner({text:L('已停用，顾客和店员都看不到这份菜单','Disabled. Hidden from guests and staff')}):ch.length?banner({tone:'warn',text:L(`${ch.map(x=>x[0]).join('、')}，还没发布。${m.live?`现在用的是 ${m.at} 的版本`:'发布后才能点'}`,`${ch.map(x=>x[1]).join(', ')} — not published. ${m.live?`Live version: ${m.at}`:'Not orderable until published'}`),actionHtml:btn({label:L('去发布','Publish'),variant:'text',size:'sm',action:'page-open',data:{route:'kitchen-publish'}})}):m.live?banner({tone:'ok',text:L(`已是最新，${m.at} 发布`,`Up to date · ${m.at}`)}):'';
  const cats=[...m.order],cat=cats.includes(view.cat)?view.cat:cats[0],inCat=m.items.map(id=>dishes.find(d=>d.id===id)).filter(d=>d?.category===cat);
  const mv=(action,id,i,n,label)=>iconButton({icon:'back',label:label+' · '+L('上移','Move up'),action,data:{id,delta:-1},disabled:i===0})+iconButton({icon:'chevron',label:label+' · '+L('下移','Move down'),action,data:{id,delta:1},disabled:i===n-1});
  const items=`<div class="kitchen-two"><section>${`<div class="kitchen-h-row"><h3 class="kitchen-h">${L('分类','Categories')}</h3>${btn({label:L('新增分类','Add category'),size:'sm',icon:'plus',action:'kitchen-cat-new'})}</div>`}${list(cats.map((c,i)=>`<div class="kitchen-pick ${c===cat?'selected':''}">${listRow({title:catText(c),sub:L(`${m.items.filter(id=>dishes.find(d=>d.id===id)?.category===c).length} 道菜`,`${m.items.filter(id=>dishes.find(d=>d.id===id)?.category===c).length} dishes`),action:'kitchen-view-menu-cat',data:{id:c},selected:c===cat})}<span class="kitchen-move">${mv('kitchen-cat-move',c,i,cats.length,catText(c))}</span></div>`))}</section><section><div class="kitchen-h-row"><h3 class="kitchen-h">${esc(catText(cat)||'')}</h3>${btn({label:L('选菜品','Choose dishes'),size:'sm',icon:'plus',action:'kitchen-menu-dishes'})}</div>${inCat.length?list(inCat.map((d,i)=>listRow({title:nameOf(ctx,d),tags:(d.off?tag(L('已下架','Delisted'),'neutral'):'')+(d.stock===0?tag(L('已沽清','Sold out'),'bad'):''),sub:money(d.price),trail:`<span class="kitchen-move">${mv('kitchen-menu-move',d.id,i,inCat.length,nameOf(ctx,d))}</span>`+toggle({checked:!m.hidden.includes(d.id),label:L('在这份菜单供应','On this menu')+' · '+nameOf(ctx,d),action:'kitchen-menu-hide',data:{id:d.id}})}))):stateView({title:L('这个分类还没有菜','No dishes in this category'),text:L('空分类不会显示给顾客。','Empty categories are hidden from guests.')})}</section></div>`;
  const time=form('kitchen-menu-time',switchRow({name:'all',label:L('营业时间内都供应','During all opening hours'),sub:L('关掉后可以只在某几天、某段时间供应','Turn off to limit days and hours'),checked:m.time.all})+checks({name:'days',label:L('星期几','Days'),values:m.time.days.map(String),items:[1,2,3,4,5,6,0].map(d=>[String(d),L('周'+dayNames[d][0],dayNames[d][1])])})+formGrid(field({label:L('开始','From'),name:'from',type:'time',value:m.time.from})+field({label:L('结束','To'),name:'to',type:'time',value:m.time.to,hint:L('比开始早就是供应到隔天','Earlier than start means next day')})))+btn({label:L('保存','Save'),variant:'primary',submit:true,form:'kitchen-form'});
  const where=form('kitchen-menu-where',checks({name:'src',label:L('谁可以点','Who can order'),values:m.src,items:srcs.map(([v,a,b])=>[v,L(a,b)])})+checks({name:'ful',label:L('用餐方式','Service type'),values:m.ful,items:fuls.map(([v,a,b])=>[v,L(a,b)])}))+btn({label:L('保存','Save'),variant:'primary',submit:true,form:'kitchen-form'});
  return `<div class="kitchen-menus"><section>${left}</section><section class="kitchen-detail"><div class="kitchen-h-row"><h2>${esc(nameOf(ctx,m))}</h2>${btn({label:L('改名','Rename'),size:'sm',action:'kitchen-menu-edit',data:{id:m.id}})}${m.off?btn({label:L('重新启用','Enable'),size:'sm',variant:'primary',action:'kitchen-menu-off',data:{id:m.id}}):btn({label:L('停用','Disable'),size:'sm',variant:'danger',action:'kitchen-menu-off',data:{id:m.id}})}</div>${note}<small>${esc(timeText(ctx,m))} · ${esc(names(ctx,m.src,srcs))} · ${esc(names(ctx,m.ful,fuls))}</small>${tabs({label:L('菜单设定','Menu settings'),value:view.tab,action:'kitchen-view-menu-tab',items:[['items',L('分类与菜品','Categories & dishes')],['time',L('供应时间','Hours')],['where',L('在哪里能点','Channels')]]})}${view.tab==='items'?items:view.tab==='time'?time:where}</section></div>`;
}
export const menusPage=page({id:'menus',title:['供应菜单','Menus'],body,head:({L})=>btn({label:L('新增菜单','New menu'),action:'kitchen-menu-edit'})+btn({label:L('发布','Publish')+(pendingCount()?' · '+pendingCount():''),variant:'primary',action:'page-open',data:{route:'kitchen-publish'}})});

// —— B7 ——
let run=0;
function publish(ctx,{state,empty}){
  const {L}=ctx,p=setup.pub,ch=empty?{stations:[],options:[],combos:[],menus:[]}:pendingChanges(),n=Object.values(ch).reduce((a,x)=>a+x.length,0),busy=p.status==='running',miss=unrouted(ctx.data.dishes);
  const word=k=>p.failed===k?[L('没发布成功','Failed'),'bad']:busy&&p.step===k?[L('发布中','Publishing'),'info']:p.done.includes(k)?[L('已发布','Published'),'ok']:ch[k].length?[p.failed?L('还没发','Not sent'):p.status==='scheduled'?L('已排定','Scheduled'):L('待发布','Pending'),'warn']:[L('没有改动','No changes'),'neutral'];
  const later=p.status==='scheduled';
  return `${p.failed?banner({tone:'bad',text:L(p.why[0],p.why[1])}):later?banner({tone:'info',icon:'clock',text:L(`已排定 ${p.at} 换上，之前照旧菜单卖`,`Scheduled for ${p.at}. The current menu stays until then`),actionHtml:btn({label:L('取消排定','Cancel'),variant:'text',size:'sm',action:'kitchen-publish-cancel'})}):!n&&p.status==='done'?banner({tone:'ok',text:L('发布好了，点餐页已经换上','Published. Ordering is up to date')}):!n?banner({tone:'ok',text:L('没有要发布的改动','Nothing to publish')}):''}
  ${card({title:L('这次会发布','Included changes'),body:list(publishSteps.map(([k,a,b])=>{const [t,tone]=word(k);return listRow({title:L(a,b),sub:ch[k].map(x=>L(x[0],x[1])).join(L('、',', ')),trail:(busy&&p.step===k?'<span class="ui-spinner sm"></span>':'')+tag(t,tone)});}))})}
  ${card({title:L('什么时候换上','When'),body:segmentedControl({items:[['now',L('现在','Now')],['later',L('排定时间','Schedule')]],value:p.when,action:'kitchen-publish-when',label:L('什么时候换上','When')})+(p.when==='later'?`<div class="kitchen-when">${field({label:L('换上的时间','Switch at'),id:'kitchen-pub-at',type:'datetime-local',value:'2026-12-29T05:00',input:'kitchen-publish-at'})}</div>`:`<p class="kitchen-note">${L('马上换上；已经下的单不变。','Takes effect immediately. Existing orders are unchanged.')}</p>`)})}
  ${miss.length&&!empty?banner({tone:'warn',text:L(`${miss.map(d=>d.name).join('、')} 还没有出品站，下单后厨房看不到`,`${miss.map(d=>d.en).join(', ')}: no station assigned`),actionHtml:btn({label:L('去分站','Assign'),variant:'text',size:'sm',action:'page-open',data:{route:'kitchen-stations'}})}):''}
  <div class="kitchen-actions">${btn({label:busy?L('发布中…','Publishing…'):p.failed?L('从没成功的接着发','Retry from failed step'):p.when==='later'?L('排定发布','Schedule'):L('发布','Publish')+(n?' · '+n:''),variant:'primary',size:'lg',action:'kitchen-publish-go',disabled:!n||later,loading:busy})}</div>`;
}
export const publishPage=page({id:'kitchen-publish',title:['发布菜单','Publish menu'],body:publish,states:[['partial','部分失败','Partial failure']]});
const stamp=()=>{const d=new Date(),f=x=>String(x).padStart(2,'0');return `${f(d.getMonth()+1)}-${f(d.getDate())} ${f(d.getHours())}:${f(d.getMinutes())}`;};
async function runPublish(ctx){
  const p=setup.pub,mine=++run,{dishes,categories}=ctx.data,forced=stateOf(ctx,'kitchen-publish')==='partial'&&!p.failed;
  Object.assign(p,{status:'running',failed:'',why:null,done:p.failed?p.done:[]});
  for(const [k] of publishSteps){
    if(p.done.includes(k)||!pendingChanges()[k].length)continue;
    p.step=k;ctx.render();await new Promise(r=>setTimeout(r,500));if(mine!==run||p!==setup.pub)return;
    try{publishStep(k,{dishes,cats:categories,stamp:stamp(),forceFail:forced&&k==='menus'});p.done.push(k);}
    catch(e){const combo=String(e.message).startsWith('combo:')&&e.message.slice(6);Object.assign(p,{status:'failed',failed:k,why:combo?[`「${combo}」没发布成功：套餐内容不完整。先补好，或把它从菜单拿掉`,`"${combo}" is incomplete. Fix it or remove it from the menu`]:['网络断了，供应菜单没发布成功。前面成功的不用重发','Connection lost while publishing menus. Finished steps are kept']});ctx.render();return;}
  }
  Object.assign(p,{status:'done',step:''});ctx.render();ctx.toast('已发布','Published');
}
const move=(arr,x,delta,same=()=>true)=>{const i=arr.indexOf(x);let j=i+delta;while(j>=0&&j<arr.length&&!same(arr[j]))j+=delta;if(i<0||j<0||j>=arr.length)return;[arr[i],arr[j]]=[arr[j],arr[i]];};
/** 草稿改了，之前「已发布」的结果就不再作数。 */
const touched=()=>{if(['done','failed'].includes(setup.pub.status))Object.assign(setup.pub,{status:'idle',failed:'',done:[]});};
export const menusActions={
  'kitchen-view-menu'(el,ctx){view.id=el.dataset.id;view.cat='';ctx.render();},
  'kitchen-view-menu-tab'(el,ctx){view.tab=el.dataset.value;ctx.render();},
  'kitchen-view-menu-cat'(el,ctx){view.cat=el.dataset.id;ctx.render();},
  'kitchen-menu-edit'(el,ctx){const {L}=ctx,m=setup.menus.find(x=>x.id===el.dataset.id);ctx.drawer({title:m?L('改名','Rename'):L('新增菜单','New menu'),footer:formFoot(ctx),body:form('kitchen-menu-edit',field({label:L('名称','Name'),name:'name',value:m?.name||'',placeholder:L('例如 早餐、宵夜','e.g. Breakfast'),required:true})+field({label:L('英文名称','English name'),name:'en',value:m?.en||''}),`data-id="${m?.id||''}"`)});},
  async 'kitchen-menu-off'(el,ctx){const {L}=ctx,m=setup.menus.find(x=>x.id===el.dataset.id);if(!m.off&&!await ctx.confirm({title:L(`停用「${m.name}」？`,`Disable "${m.en||m.name}"?`),text:L('停用后顾客和店员都看不到这份菜单。之后可以重新启用，再发布一次就能点。','Guests and staff will not see it. Enable and publish again to restore.'),ok:L('停用','Disable'),danger:true}))return;m.off=!m.off;if(!m.off)m.live=null;touched();ctx.render();ctx.toast(m.off?'已停用':'已启用，发布后才能点',m.off?'Disabled':'Enabled. Publish to take orders');},
  'kitchen-menu-dishes'(el,ctx){const {L}=ctx,m=cur();ctx.drawer({title:L('选这份菜单的菜品','Dishes on this menu'),footer:formFoot(ctx),body:form('kitchen-menu-dishes',m.order.map(c=>checks({name:'items',label:c,values:m.items,items:ctx.data.dishes.filter(d=>d.category===c).map(d=>[d.id,nameOf(ctx,d),money(d.price)]),empty:L('这个分类还没有菜品','No dishes')})).join(''))});},
  'kitchen-menu-hide'(el,ctx){const m=cur(),id=el.dataset.id;m.hidden=m.hidden.includes(id)?m.hidden.filter(x=>x!==id):[...m.hidden,id];touched();ctx.render();},
  'kitchen-menu-move'(el,ctx){const m=cur(),d=dishOf(ctx,el.dataset.id);move(m.items,d.id,Number(el.dataset.delta),id=>dishOf(ctx,id)?.category===d.category);touched();ctx.render();},
  'kitchen-cat-move'(el,ctx){move(cur().order,el.dataset.id,Number(el.dataset.delta));touched();ctx.render();},
  'kitchen-cat-new'(el,ctx){const {L}=ctx;ctx.drawer({title:L('新增分类','Add category'),footer:formFoot(ctx),body:form('kitchen-cat-new',field({label:L('分类名称','Category name'),name:'name',required:true})+field({label:L('英文名称','English name'),name:'en',required:true}))});},
  'kitchen-publish-when'(el,ctx){setup.pub.when=el.dataset.value;ctx.render();},
  'kitchen-publish-go'(el,ctx){const p=setup.pub;if(p.when==='later'){p.status='scheduled';ctx.render();ctx.toast('已排定','Scheduled');return;}return runPublish(ctx);},
  'kitchen-publish-cancel'(el,ctx){Object.assign(setup.pub,{status:'idle',when:'now'});ctx.render();}
};
export const menusInputs={'kitchen-publish-at'(v){if(v)setup.pub.at=v.slice(5).replace('T',' ');}};
export const menusForms={
  'kitchen-menu-edit'(v,ctx,el){const name=v.name.trim(),id=el.dataset.id;if(!name)return fail(el,ctx,'请填名称','Enter a name');if(setup.menus.some(m=>m.id!==id&&m.name===name))return fail(el,ctx,`已经有「${name}」了`,'This name is taken');
    if(id)Object.assign(setup.menus.find(m=>m.id===id),{name,en:v.en.trim()});else{const m={id:uid(),name,en:v.en.trim(),items:[],hidden:[],order:ctx.data.categories.map(c=>c[0]).filter(c=>c!=='热销'),time:{all:true,days:[1,2,3,4,5,6,0],from:'11:00',to:'22:00'},src:['staff'],ful:['dine'],off:false,live:null,at:''};setup.menus.push(m);view.id=m.id;view.tab='items';}touched();ctx.closeDrawer();ctx.render();},
  'kitchen-menu-dishes'(v,ctx){const m=cur(),ids=v.items||[];m.items=[...m.items.filter(x=>ids.includes(x)),...ids.filter(x=>!m.items.includes(x))];m.hidden=m.hidden.filter(x=>m.items.includes(x));touched();ctx.closeDrawer();ctx.render();},
  'kitchen-menu-time'(v,ctx,el){const all=!!v.all,days=(v.days||[]).map(Number);if(!all){if(!days.length)return fail(el,ctx,'至少选一天','Pick at least one day');const bad=slotProblem([[v.from,v.to]]);if(bad)return fail(el,ctx,...bad);}cur().time={all,days:all?cur().time.days:days,from:v.from||cur().time.from,to:v.to||cur().time.to};touched();ctx.render();ctx.toast('已保存，发布后才生效','Saved. Publish to apply');},
  'kitchen-menu-where'(v,ctx,el){if(!v.src?.length||!v.ful?.length)return fail(el,ctx,'两边都至少选一个','Pick at least one in each group');Object.assign(cur(),{src:v.src,ful:v.ful});touched();ctx.render();ctx.toast('已保存，发布后才生效','Saved. Publish to apply');},
  'kitchen-cat-new'(v,ctx,el){const name=v.name.trim(),en=v.en.trim();if(!name||!en)return fail(el,ctx,'中英文名称都要填','Enter both names');if(ctx.data.categories.some(c=>c[0]===name))return fail(el,ctx,`已经有「${name}」了`,'This name is taken');ctx.data.categories.push([name,en]);for(const m of setup.menus)if(!m.order.includes(name))m.order.push(name);view.cat=name;touched();ctx.closeDrawer();ctx.render();}
};
