// B13 桌区与桌（#manage?tab=tables）、B14 桌码。摆位只在 B13 编辑时能拖，营业中的平面图不能拖。
import {btn,iconButton,tag,tabs,chips,banner,list,listRow,stateView,field,formGrid,toggle,esc,tableStateText,qrCard} from '../../components/index.mjs';
import {setup,hooks,tableCodes,inUse} from './data.mjs';
import {page,form,formFoot,fail,uid,current} from './kit.mjs';

const W=900,H=460,MX=744,MY=332,STEP=10;
const view={area:'hall',mode:'list',qrArea:'all'};
let plan=null;                                               // 摆位草稿：{sel, pos:{桌号:{x,y}}}
const areasOf=ctx=>ctx.data.tableAreas.filter(a=>a[0]!=='all'),areaText=({L},a)=>a?L(a[1],a[2]||a[1]):'';
const busy=(ctx,t)=>inUse(ctx.tableState(t));
const curArea=ctx=>areasOf(ctx).find(a=>a[0]===view.area)||areasOf(ctx)[0];
const clamp=(n,max)=>Math.min(max,Math.max(0,Math.round(n/STEP)*STEP));
const overlap=(a,b)=>Math.abs(a.x-b.x)<140&&Math.abs(a.y-b.y)<96;
function floor(ctx,{empty}){
  const {L}=ctx,areas=empty?[]:areasOf(ctx);
  if(!areas.length)return stateView({icon:'table',title:L('还没有桌区','No areas yet'),text:L('先加一个桌区，例如大厅、包间，再加桌。','Add an area such as Main hall, then tables.'),actionsHtml:btn({label:L('新增桌区','Add area'),variant:'primary',action:'kitchen-area-edit'})});
  const a=curArea(ctx),ts=ctx.data.tables.filter(t=>t.area===a[0]);
  const rail=chips({label:L('桌区','Areas'),value:a[0],action:'kitchen-view-area',items:areas.map(x=>({value:x[0],label:areaText(ctx,x),count:ctx.data.tables.filter(t=>t.area===x[0]).length}))});
  const head=`<div class="kitchen-h-row"><h2>${esc(areaText(ctx,a))}</h2>${btn({label:L('改名','Rename'),size:'sm',action:'kitchen-area-edit',data:{id:a[0]}})}${btn({label:L('删除桌区','Delete area'),size:'sm',variant:'danger',action:'kitchen-area-del',data:{id:a[0]}})}</div>`;
  const rows=ts.length?list(ts.map(t=>{const b=busy(ctx,t);return listRow({lead:`<span class="ui-row-no">${esc(t.id)}</span>`,title:L(`${t.seats} 人座`,`${t.seats} seats`),tags:t.off?tag(L('已停用','Disabled')):b?tag(tableStateText(ctx.tableState(t),L),'info'):'',sub:b?L('有客人或预订时不能停用、删除','Cannot be disabled or deleted while in use'):'',trail:btn({label:L('编辑','Edit'),size:'sm',action:'kitchen-table-edit',data:{id:t.id}})+btn({label:t.off?L('启用','Enable'):L('停用','Disable'),size:'sm',action:'kitchen-table-off',data:{id:t.id}})+btn({label:L('删除','Delete'),size:'sm',variant:'danger',action:'kitchen-table-del',data:{id:t.id}})});})):stateView({icon:'table',title:L('这个桌区还没有桌','No tables in this area'),actionsHtml:btn({label:L('新增桌','Add tables'),variant:'primary',action:'kitchen-table-add'})});
  return `${rail}${head}${tabs({label:L('显示方式','View'),value:view.mode,action:'kitchen-view-floor-mode',items:[['list',L('列表','List')],['plan',L('摆位置','Floor plan')]]})}${view.mode==='list'?rows:planView(ctx,ts)}`;
}
function planView(ctx,ts){
  const {L}=ctx,edit=!!plan,pos=t=>plan?.pos[t.id]||t,sel=ts.find(t=>t.id===plan?.sel)||ts[0],hits=new Set(ts.filter(t=>ts.some(o=>o!==t&&overlap(pos(t),pos(o)))).map(t=>t.id));
  const nudge=[['左','Left',-1,0,'←'],['右','Right',1,0,'→'],['上','Up',0,-1,'↑'],['下','Down',0,1,'↓']];
  return `<div class="kitchen-bar">${edit?`${sel?`<b>${esc(sel.id)}</b><span class="kitchen-nudge">${nudge.map(([a,b,x,y,s])=>`<button type="button" class="btn" data-action="kitchen-plan-nudge" data-x="${x}" data-y="${y}" aria-label="${esc(sel.id)} ${L('往'+a+'移','move '+b)}">${s}</button>`).join('')}</span>`:''}<span class="kitchen-push"></span>${btn({label:L('取消','Cancel'),action:'kitchen-plan-cancel'})}${btn({label:L('保存摆位','Save layout'),variant:'primary',action:'kitchen-plan-save'})}`:`<small>${L('营业中看到的平面图就是这个样子','This is the floor plan staff will see')}</small><span class="kitchen-push"></span>${btn({label:L('编辑摆位','Edit layout'),icon:'edit',action:'kitchen-plan-edit',disabled:!ts.length})}`}</div>
  ${edit?banner({text:L('拖动桌子摆位，或选中后按方向键一格一格移。没保存前别人看不到。','Drag tables, or select one and use the arrows. Unsaved changes are private.')}):''}${hits.size?banner({tone:'warn',text:L(`${[...hits].join('、')} 重叠了，请分开`,`${[...hits].join(', ')} overlap`)}):''}
  <div class="kitchen-floor-scroll" data-scroll="kitchen-floor"><div class="kitchen-floor ${edit?'editing':''}" style="width:${W}px;height:${H}px">${ts.map(t=>{const p=pos(t);return `<button type="button" class="kitchen-spot ${edit&&t===sel?'selected':''} ${t.off?'off':''} ${hits.has(t.id)?'hit':''}" style="left:${p.x}px;top:${p.y}px" data-action="kitchen-plan-pick" data-id="${esc(t.id)}" ${edit?'data-drag="1"':''}><strong>${esc(t.id)}</strong><small>${L(`${t.seats} 人`,`${t.seats} seats`)}${t.off?' · '+L('停用','Off'):''}</small></button>`;}).join('')}</div></div>`;
}
/** 拖动要用指针事件，data-action 做不到，所以只在这里绑一次；没进编辑时没有 data-drag，不会动。 */
let drag=null,dragCtx=null;
if(typeof document!=='undefined'){
  document.addEventListener('pointerdown',e=>{const el=e.target.closest?.('[data-drag]');if(!el||!plan||current.ro)return;const p=plan.pos[el.dataset.id];drag={el,id:el.dataset.id,x:p.x,y:p.y,sx:e.clientX,sy:e.clientY,moved:false};el.setPointerCapture(e.pointerId);});
  document.addEventListener('pointermove',e=>{if(!drag)return;const x=clamp(drag.x+e.clientX-drag.sx,MX),y=clamp(drag.y+e.clientY-drag.sy,MY);if(!drag.moved&&Math.hypot(e.clientX-drag.sx,e.clientY-drag.sy)<5)return;drag.moved=true;plan.pos[drag.id]={x,y};drag.el.style.left=x+'px';drag.el.style.top=y+'px';});
  const end=()=>{if(!drag)return;const {moved,id}=drag;drag=null;if(moved&&plan){plan.sel=id;dragCtx?.render();}};
  document.addEventListener('pointerup',end);document.addEventListener('pointercancel',end);
}
export const floorPage=page({id:'tables',title:['桌区与桌台','Areas & tables'],body:floor,head:({L})=>btn({label:L('新增桌区','Add area'),action:'kitchen-area-edit'})+btn({label:L('新增桌','Add tables'),variant:'primary',icon:'plus',action:'kitchen-table-add'})});

// —— B14 桌码 ——
const qrState=t=>setup.qr[t.id]?.state||'none';
function qr(ctx,{state,empty}){
  const {L}=ctx;
  if(state==='plan')return stateView({kind:'denied',title:L('方案不含扫码点餐','QR ordering is not in your plan'),text:L('升级方案后，顾客可以扫桌码看菜单、点菜。','Upgrade so guests can scan, browse and order.'),actionsHtml:btn({label:L('联系客服','Contact support'),action:'kitchen-view-plan'})});
  const ts=empty?[]:ctx.data.tables.filter(t=>!t.off&&(view.qrArea==='all'||t.area===view.qrArea)),none=empty?0:ctx.data.tables.filter(t=>!t.off&&qrState(t)==='none').length;
  if(empty)return stateView({icon:'qr',title:L('还没有桌','No tables yet'),text:L('先到「桌区与桌台」加桌，再生成桌码。','Add tables first, then generate codes.'),actionsHtml:btn({label:L('去加桌','Add tables'),variant:'primary',action:'kitchen-view-tab',data:{tab:'tables'}})});
  return `${none?banner({tone:'warn',text:L(`${none} 张桌还没有桌码，顾客不能扫码点餐`,`${none} tables have no code`),actionHtml:btn({label:L('全部生成','Generate all'),variant:'text',size:'sm',action:'kitchen-qr-all'})}):''}${chips({label:L('桌区','Areas'),value:view.qrArea,action:'kitchen-view-qr-area',items:[{value:'all',label:L('全部','All')},...areasOf(ctx).map(a=>({value:a[0],label:areaText(ctx,a)}))]})}<div class="kitchen-qr-grid">${ts.map(t=>{const s=qrState(t),q=setup.qr[t.id],b=(label,what,variant='')=>btn({label,size:'sm',variant,action:'kitchen-qr',data:{id:t.id,do:what}});return qrCard({L,value:t.id+(q?.at||'')+(q?.n||''),title:L(`${t.id} 号桌`,`Table ${t.id}`),sub:s==='none'?'':s==='revoked'?L(`${q.at} 作废，顾客扫了不能点餐`,`Revoked ${q.at}`):L(`${q.at} 生成`,`Issued ${q.at}`),state:s,actionsHtml:s==='valid'?b(L('列印','Print'),'print','primary')+b(L('更换','Replace'),'replace')+b(L('作废','Revoke'),'revoke','danger'):b(s==='none'?L('生成','Generate'):L('重新生成','Regenerate'),'make','primary')});}).join('')}</div>`;
}
export const qrPage=page({id:'kitchen-qr',title:['桌码','Table QR codes'],body:qr,states:[['plan','方案不含','Not in plan']],shape:'cards',head:({L})=>btn({label:L('列印全部有效的','Print all valid'),icon:'print',action:'kitchen-qr-print-all'})});

const savePositions=ctx=>{try{localStorage.setItem('pos-v4-table-positions',JSON.stringify(Object.fromEntries(ctx.data.tables.map(t=>[t.id,{x:t.x,y:t.y}]))));}catch{ctx.toast('摆位没存到本机，这次打开期间仍有效','Layout kept for this session only');}};
const tableById=(ctx,id)=>ctx.data.tables.find(t=>t.id===id);
const today=()=>{const d=new Date();return String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0');};
const makeQr=t=>{setup.qr[t.id]={state:'valid',at:today(),n:(setup.qr[t.id]?.n||0)+1};};
export const floorActions={
  'kitchen-view-area'(el,ctx){if(plan&&el.dataset.value!==view.area){ctx.toast('先保存或取消摆位','Save or cancel the layout first');return;}view.area=el.dataset.value;ctx.render();},
  'kitchen-view-floor-mode'(el,ctx){plan=null;view.mode=el.dataset.value;ctx.render();},
  'kitchen-plan-edit'(el,ctx){const ts=ctx.data.tables.filter(t=>t.area===curArea(ctx)[0]);plan={sel:ts[0]?.id,pos:Object.fromEntries(ts.map(t=>[t.id,{x:t.x,y:t.y}]))};dragCtx=ctx;ctx.render();},
  'kitchen-plan-pick'(el,ctx){if(!plan)return;plan.sel=el.dataset.id;ctx.render();},
  'kitchen-plan-nudge'(el,ctx){const p=plan.pos[plan.sel];p.x=clamp(p.x+el.dataset.x*STEP,MX);p.y=clamp(p.y+el.dataset.y*STEP,MY);ctx.render();},
  'kitchen-plan-cancel'(el,ctx){plan=null;ctx.render();},
  'kitchen-plan-save'(el,ctx){for(const [id,p] of Object.entries(plan.pos))Object.assign(tableById(ctx,id)||{},p);plan=null;savePositions(ctx);ctx.render();ctx.toast('摆位已保存，桌台页跟着换','Layout saved');},
  'kitchen-area-edit'(el,ctx){const {L}=ctx,a=areasOf(ctx).find(x=>x[0]===el.dataset.id);ctx.drawer({title:a?L('改桌区名称','Rename area'):L('新增桌区','Add area'),footer:formFoot(ctx),body:form('kitchen-area',field({label:L('名称','Name'),name:'name',value:a?.[1]||'',placeholder:L('例如 二楼、包间','e.g. Upstairs'),required:true})+field({label:L('英文名称','English name'),name:'en',value:a?.[2]||''}),`data-id="${esc(a?.[0]||'')}"`)});},
  async 'kitchen-area-del'(el,ctx){const {L}=ctx,all=ctx.data.tableAreas,i=all.findIndex(a=>a[0]===el.dataset.id),n=ctx.data.tables.filter(t=>t.area===el.dataset.id).length;if(n){ctx.toast(`里面还有 ${n} 张桌，先移走或删除`,`Move or delete its ${n} tables first`);return;}if(areasOf(ctx).length===1){ctx.toast('至少要留一个桌区','Keep at least one area');return;}if(!await ctx.confirm({title:L(`删除「${all[i][1]}」？`,`Delete "${all[i][2]}"?`),ok:L('删除','Delete'),danger:true}))return;all.splice(i,1);ctx.render();},
  'kitchen-table-add'(el,ctx){const {L}=ctx,a=curArea(ctx);if(!a){ctx.toast('先加一个桌区','Add an area first');return;}ctx.drawer({title:L('新增桌','Add tables'),footer:formFoot(ctx,L('新增','Add')),body:form('kitchen-table-add',field({label:L('桌区','Area'),name:'area',type:'select',value:a[0],options:areasOf(ctx).map(x=>[x[0],areaText(ctx,x)])})+formGrid(field({label:L('桌号开头','Prefix'),name:'prefix',value:'D',hint:L('字母，可以不填','Letters, optional')})+field({label:L('从几号开始','Start at'),name:'start',type:'number',value:1,attrs:'min="1" max="999" step="1"'})+field({label:L('加几张','How many'),name:'count',type:'number',value:4,attrs:'min="1" max="30" step="1"'})+field({label:L('每张几人','Seats each'),name:'seats',type:'number',value:4,attrs:'min="1" max="30" step="1"'})))});},
  'kitchen-table-edit'(el,ctx){const {L}=ctx,t=tableById(ctx,el.dataset.id),b=busy(ctx,t);ctx.drawer({title:L(`${t.id} 号桌`,`Table ${t.id}`),footer:formFoot(ctx),body:form('kitchen-table',(b?banner({tone:'warn',text:L('这张桌在用，只能改座位数','In use. Only the seat count can change')}):'')+field({label:L('座位数','Seats'),name:'seats',type:'number',value:t.seats,attrs:'min="1" max="30" step="1"'})+field({label:L('桌区','Area'),name:'area',type:'select',value:t.area,disabled:b,options:areasOf(ctx).map(x=>[x[0],areaText(ctx,x)])}),`data-id="${esc(t.id)}"`)});},
  'kitchen-table-off'(el,ctx){const t=tableById(ctx,el.dataset.id);if(!t.off&&busy(ctx,t)){ctx.toast(`${t.id} 号桌在用，不能停用`,`Table ${t.id} is in use`);return;}t.off=!t.off;ctx.render();},
  async 'kitchen-table-del'(el,ctx){const {L}=ctx,t=tableById(ctx,el.dataset.id);if(busy(ctx,t)){ctx.toast(`${t.id} 号桌在用，不能删除`,`Table ${t.id} is in use`);return;}if(!await ctx.confirm({title:L(`删除 ${t.id} 号桌？`,`Delete table ${t.id}?`),text:L('桌码也会失效。用餐纪录会保留。','Its QR code stops working. Dining records are kept.'),ok:L('删除','Delete'),danger:true}))return;ctx.data.tables.splice(ctx.data.tables.indexOf(t),1);delete ctx.data.orders[t.id];delete setup.qr[t.id];ctx.render();},
  'kitchen-view-qr-area'(el,ctx){view.qrArea=el.dataset.value;ctx.render();},
  'kitchen-view-plan'(el,ctx){ctx.toast('演示：这里会打开客服','Demo: opens support');},
  'kitchen-qr-all'(el,ctx){for(const t of ctx.data.tables)if(!t.off&&qrState(t)==='none')makeQr(t);ctx.render();ctx.toast('已全部生成，记得列印贴上','Generated. Remember to print them');},
  'kitchen-qr-print-all'(el,ctx){const n=ctx.data.tables.filter(t=>!t.off&&qrState(t)==='valid').length;n?ctx.toast(`${n} 张桌贴已送去列印（演示）`,`${n} table stickers sent (demo)`):ctx.toast('没有有效的桌码','No valid codes');},
  async 'kitchen-qr'(el,ctx){const {L}=ctx,t=tableById(ctx,el.dataset.id),what=el.dataset.do;
    if(what==='print'){ctx.toast(`${t.id} 号桌的桌贴已送去列印（演示）`,`Sticker for ${t.id} sent (demo)`);return;}
    if(what==='replace'&&!await ctx.confirm({title:L(`更换 ${t.id} 号桌的桌码？`,`Replace the code for ${t.id}?`),text:L('旧桌贴马上失效，已扫码的顾客要重新扫。要重新列印贴上。','The old sticker stops working at once. Print and attach the new one.'),ok:L('更换','Replace'),danger:true}))return;
    if(what==='revoke'){if(!await ctx.confirm({title:L(`作废 ${t.id} 号桌的桌码？`,`Revoke the code for ${t.id}?`),text:L('顾客扫了不能点餐，已送出的菜不受影响。','Guests can no longer order with it. Sent dishes are not affected.'),ok:L('作废','Revoke'),danger:true}))return;Object.assign(setup.qr[t.id],{state:'revoked',at:today()});}else makeQr(t);
    ctx.render();ctx.toast(what==='revoke'?'已作废':'已生成，记得列印贴上',what==='revoke'?'Revoked':'Generated. Print and attach it');}
};
const seatsOk=n=>Number.isInteger(n)&&n>=1&&n<=30;
export const floorForms={
  'kitchen-area'(v,ctx,el){const name=v.name.trim(),id=el.dataset.id,all=ctx.data.tableAreas;if(!name)return fail(el,ctx,'请填名称','Enter a name');if(all.some(a=>a[0]!==id&&a[1]===name))return fail(el,ctx,'已经有这个桌区','This area exists');if(id){const a=all.find(a=>a[0]===id);a[1]=name;a[2]=v.en.trim()||name;}else{const key=uid();all.push([key,name,v.en.trim()||name]);view.area=key;}ctx.closeDrawer();ctx.render();},
  'kitchen-table-add'(v,ctx,el){
    const start=Number(v.start),count=Number(v.count),seats=Number(v.seats),prefix=v.prefix.trim();
    if(!/^[A-Za-z]{0,3}$/.test(prefix))return fail(el,ctx,'桌号开头只能填最多 3 个字母','Prefix: up to 3 letters');if(!Number.isInteger(start)||start<1||start>999)return fail(el,ctx,'从几号开始要填 1 到 999','Start must be 1 to 999');if(!Number.isInteger(count)||count<1||count>30)return fail(el,ctx,'一次加 1 到 30 张','Add 1 to 30 at a time');if(!seatsOk(seats))return fail(el,ctx,'座位数要填 1 到 30','Seats must be 1 to 30');
    const codes=tableCodes(prefix,start,count),dup=codes.filter(c=>ctx.data.tables.some(t=>t.id.toUpperCase()===c));if(dup.length)return fail(el,ctx,`${dup.join('、')} 已经有了，请换个号码`,`${dup.join(', ')} already exist`);
    const had=ctx.data.tables.filter(t=>t.area===v.area).length;codes.forEach((id,i)=>{const n=had+i,t={id,area:v.area,seats,status:'idle',minutes:0,reservation:'',paid:0,x:Math.min(MX,20+(n%5)*180),y:Math.min(MY,20+Math.floor(n/5)%4*104)};ctx.data.tables.push(t);hooks.onTable(t);});
    view.area=v.area;ctx.closeDrawer();ctx.render();ctx.toast(`已新增 ${count} 张桌`,`${count} tables added`);
  },
  'kitchen-table'(v,ctx,el){const t=tableById(ctx,el.dataset.id),n=Number(v.seats);if(!seatsOk(n))return fail(el,ctx,'座位数要填 1 到 30','Seats must be 1 to 30');t.seats=n;if(v.area)t.area=v.area;ctx.closeDrawer();ctx.render();ctx.toast('已保存','Saved');}
};
