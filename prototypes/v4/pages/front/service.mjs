// A16 扫码入桌（弹窗）、A17 服务提醒（弹窗）、A6 退菜申请列表（页）、A18 纪录（页）。
import {btn,banner,tag,tabs,chips,list,listRow,card,splitView,keyValues,stateView,toggle,icon,dataTable,dateSwitcher,money,esc} from '../../components/index.mjs';
import {demoSelect,baseStates,blocked,pageState,soonTag,doButton,repaintSheet,pinView,goButton,submit,closeSheet,openSheet} from './sheet.mjs';
import {T,nameOf} from './common.mjs';
import {returns,notices,openNotices,sound,scans,logs,usage,log} from './data.mjs';
import {demo} from './demo.mjs';

// —— A16 ——
export const scanSheet={
  id:'front-scan',soon:true,width:480,title:({L},st)=>L('扫码入桌','QR join')+' · '+st.table,states:[['closed','这桌还没开桌','Table not open'],['gone','顾客已不在等','Guest left'],['plan','方案不含','Not in plan']],
  init:(ctx,{table},state)=>({table:table||ctx.data.activeTable,view:'wait',gone:state==='gone'?'s2':''}),
  block:({L})=>({emptyTitle:L('没有顾客在等','Nobody is waiting'),emptyText:L('顾客扫桌码后会出现在这里。','Guests appear here after scanning the table code.')}),
  view(ctx,st){
    const {L}=ctx,t=ctx.data.tables.find(x=>x.id===st.table),state=ctx.tableState(t);
    if(st.demo==='plan')return {body:stateView({icon:'lock',title:L('现在的方案不含扫码点餐','QR ordering is not in your plan'),text:L('开通后，顾客可以自己扫码点菜。','Upgrade to let guests order from their phones.')})};
    const nav=tabs({items:[['wait',L('等待入桌','Waiting'),scans.filter(x=>x.table===st.table&&x.state==='waiting').length],['code',L('桌码','Table code')]],value:st.view,action:'front-set',label:L('扫码入桌','QR join'),data:{key:'view'}});
    if(st.view==='code')return {body:`${nav}<div class="front-qr" role="img" aria-label="${L('桌码示意图','Sample table code')}">${icon('qr',132)}<b>${st.table}</b></div><p class="front-muted front-center">${L('示意图，不能真的扫。真实桌码由后台生成。','Sample only. Real codes are generated in the back office.')}</p>`};
    if(st.demo==='closed'||state==='idle'||state==='reserved')return {body:nav+stateView({icon:'table',title:L('这桌还没开桌','This table is not open'),text:L('先开桌，再让顾客入桌。','Seat the table first.'),actionsHtml:btn({label:L('开桌','Seat guests'),variant:'primary',action:'front-sheet',data:{sheet:'open',table:st.table}})})};
    const mine=scans.filter(x=>x.table===st.table);
    return {body:`${nav}${mine.length?list(mine.map(x=>{const gone=x.state==='gone';return listRow({icon:'user',title:x.guest,sub:L(`${x.minutes} 分钟前扫码`,`Scanned ${x.minutes} min ago`),tags:tag(...({waiting:[L('等候授权','Waiting'),'warn'],joined:[L('已同意','Joined'),'ok'],gone:[L('已不在等','Left'),'neutral']})[x.state]),trail:x.state==='waiting'?doButton({label:L('同意入桌','Approve'),name:'ok',size:'sm',variant:'primary',data:{id:x.id}}):'',disabled:gone});})):stateView({title:L('没有顾客在等','Nobody is waiting'),text:L('顾客扫桌码后会出现在这里。','Guests appear here after scanning the table code.')})}`};
  },
  do:{ok(ctx,st,el){const x=scans.find(s=>s.id===el.dataset.id);if(st.gone===x.id){x.state='gone';st.gone='';st.warn=ctx.L('这位顾客已经不在等了。','This guest is no longer waiting.');}else{x.state='joined';log(st.table,`同意入桌：${x.guest}`,`Approved to join: ${x.guest}`);ctx.toast('已同意入桌','Guest joined');}repaintSheet(ctx,st);}}
};

// —— A17 ——
export const noticeSheet={
  id:'front-notices',width:460,offlineOk:true,title:({L})=>L('服务提醒','Service alerts'),skip:['offline'],states:[['muted','声音关闭','Muted'],['broken','断线','Disconnected']],
  init:(_c,_p,state)=>{if(state==='muted')sound.on=false;return {view:'open'};},
  block:({L})=>({emptyTitle:L('没有新提醒','No alerts'),emptyText:L('上菜、缺货、退菜和顾客呼叫会出现在这里。','Ready dishes, shortages, voids and guest calls appear here.')}),
  view(ctx,st){
    const {L}=ctx,done=st.view==='done',rows=notices.filter(n=>(n.state==='done')===done),broken=st.demo==='broken'||!ctx.online;
    return {body:`${broken?banner({tone:'bad',icon:'offline',text:L('提醒断线了，正在重连。恢复后会补上漏掉的。','Alerts disconnected. Missed alerts appear after reconnecting.')}):''}<div class="front-line"><span>${L('提醒声音','Alert sound')}<small>${sound.on?L('开','On'):L('已关，只显示不出声','Off, display only')}</small></span>${toggle({checked:sound.on,label:L('提醒声音','Alert sound'),action:'front-do',data:{name:'sound'}})}</div>${tabs({items:[['open',L('未处理','Open'),openNotices()],['done',L('已处理','Handled'),notices.length-openNotices()]],value:st.view,action:'front-set',label:L('提醒','Alerts'),data:{key:'view'}})}${rows.length?list(rows.map(n=>`<div class="front-notice">${listRow({icon:n.icon,title:(n.table?n.table+' · ':'')+T(n.text,L),sub:[n.at,n.by&&L(`${n.by[0]} 处理`,`by ${n.by[1]}`)].filter(Boolean).join(' · '),tags:(n.state==='doing'?tag(L('处理中','In progress'),'info'):'')+(n.soon?soonTag(L):'')})}${done?'':`<div class="front-actions">${n.go?doButton({label:L('去处理','Go'),name:'go',size:'sm',variant:'primary',data:{id:n.id}}):''}${doButton({label:L('标为已处理','Mark handled'),name:'done',size:'sm',data:{id:n.id}})}</div>`}</div>`)):stateView({icon:'bell',title:done?L('还没有处理过的提醒','Nothing handled yet'):L('都处理完了','All handled')})}`,footer:ctx.entries('messages')};
  },
  do:{
    sound(ctx,st){sound.on=!sound.on;repaintSheet(ctx,st);},
    done(ctx,st,el){const n=notices.find(x=>x.id===el.dataset.id);n.state='done';n.by=['林晓','Lin Xiao'];ctx.render();repaintSheet(ctx,st);},
    go(ctx,st,el){const n=notices.find(x=>x.id===el.dataset.id);n.state='doing';n.by=['林晓','Lin Xiao'];closeSheet(ctx,st);({table:()=>ctx.openTables(n.table),order:()=>ctx.openOrder(n.table),returns:()=>ctx.go('front-returns'),scan:()=>{ctx.render();openSheet(ctx,scanSheet,{table:n.table});}})[n.go]();}
  }
};

// —— A6 列表 ——
const returnStates={pending:['待审','Pending','warn'],confirming:['确认中','Confirming','info'],done:['已退','Voided','ok'],rejected:['已驳回','Rejected','bad'],withdrawn:['已撤回','Withdrawn','neutral']};
const lineFor=(ctx,r)=>ctx.data.orders[r.table]?.lines.find(l=>l.id===r.lineId);
export const decideSheet={
  id:'front-decide',title:({L},st)=>({ok:L('同意退菜','Approve void'),no:L('驳回退菜','Reject void'),undo:L('撤回申请','Withdraw request')})[st.kind],skip:['empty','loading'],states:[['pin','要店长密码','Needs PIN'],['badpin','密码错','Wrong PIN'],['stale','资料已变','Data changed'],['fail','没做成','Failed']],
  init:(_c,{id,kind},state)=>({r:returns.find(x=>x.id===id),kind,step:['pin','badpin'].includes(state)?'pin':'',note:''}),
  view(ctx,st){const {L}=ctx,r=st.r;if(st.step==='pin')return {body:pinView(L,st),footer:doButton({label:L('返回','Back'),name:'back'})};
    return {body:`${keyValues([[L('桌号','Table'),r.table],[L('菜品','Dish'),`${nameOf(r,L)} ×${r.qty}`],[L('原因','Reason'),T(r.reason,L)],[L('账单减少','Bill reduced by'),money(r.amount),'strong']])}<p>${({ok:L('同意后厨房停做，账单扣掉这道菜，不能再改回来。','The kitchen stops and the bill is reduced. This cannot be undone.'),no:L('驳回后这道菜照常收钱。','The dish stays on the bill.'),undo:L('撤回后这道菜照常做、照常收钱。','The dish continues as usual.')})[st.kind]}</p>`,footer:btn({label:L('取消','Cancel'),action:'front-sheet-close'})+goButton(L,st,{label:({ok:L('同意退菜','Approve'),no:L('驳回','Reject'),undo:L('撤回','Withdraw')})[st.kind],danger:st.kind!=='undo'})};},
  approved(ctx,st){submit(ctx,st,()=>finish(ctx,st));},
  do:{go(ctx,st){if(st.kind==='ok'){st.step='pin';return repaintSheet(ctx,st);}submit(ctx,st,()=>finish(ctx,st));},back(ctx,st){st.step='';repaintSheet(ctx,st);}}
};
function finish(ctx,st){
  const {r,kind}=st,l=lineFor(ctx,r);closeSheet(ctx,st);
  if(kind==='ok'){r.state='confirming';ctx.render();ctx.toast('已同意，等厨房确认停做','Approved. Waiting for the kitchen');
    setTimeout(()=>{const line=lineFor(ctx,r);if(line){line.status='void';line.reason=r.reason;delete line.voidPending;}r.state='done';r.decided=['店长已同意','Approved by manager'];log(r.table,`同意退菜：${r.name} ×${r.qty}`,`Void approved: ${r.en} ×${r.qty}`);ctx.render();},1200);return;}
  if(l)delete l.voidPending;r.state=kind==='no'?'rejected':'withdrawn';r.decided=kind==='no'?['店长：不同意退','Manager declined']:['申请人自己撤回','Withdrawn by requester'];log(r.table,`${kind==='no'?'驳回':'撤回'}退菜：${r.name}`,`Void ${kind==='no'?'rejected':'withdrawn'}: ${r.en}`);ctx.render();ctx.toast(kind==='no'?'已驳回':'已撤回',kind==='no'?'Rejected':'Withdrawn');
}
let retTab='open',retId='R-1031';
const retStates=[...baseStates,['noreview','没有审批权限','Cannot approve']];
export const returnsPage={
  route:'front-returns',states:retStates,title:['退菜申请','Void requests'],entry:{place:'manage'},shell:'full',back:'tables',fill:true,
  head:ctx=>demoSelect(ctx.L,'front-returns',retStates,demo['front-returns']||'normal'),
  render(ctx){
    const {L}=ctx,state=pageState(ctx,'front-returns'),wait=returns.filter(r=>['pending','confirming'].includes(r.state)),rows=retTab==='open'?wait:returns.filter(r=>!['pending','confirming'].includes(r.state));
    const stop=blocked(L,state==='offline'?'normal':state,{key:'front-returns',emptyTitle:L('没有退菜申请','No void requests'),emptyText:L('做了的菜要退，会在这里等审核。','Voids of started dishes wait here for approval.')});if(stop)return stop;
    const r=rows.find(x=>x.id===retId)||rows[0],off=state==='offline',can=state!=='noreview';
    const main=`<div class="front-stack">${off?banner({tone:'warn',icon:'offline',text:L('离线：只能看，不能审核。','Offline: view only.')}):''}${tabs({items:[['open',L('待审','Pending'),wait.length],['done',L('已处理','Handled'),returns.length-wait.length]],value:retTab,action:'front-returns-tab',label:L('退菜申请','Void requests')})}${card({flush:true,body:rows.length?list(rows.map(x=>listRow({lead:`<span class="ui-row-no">${x.table}</span>`,title:`${nameOf(x,L)} ×${x.qty}`,sub:`${T(x.reason,L)} · ${T(x.by,L)} · ${x.at}`,tags:tag(L(returnStates[x.state][0],returnStates[x.state][1]),returnStates[x.state][2]),value:money(x.amount),action:'front-returns-pick',data:{id:x.id},selected:x===r}))):stateView({title:retTab==='open'?L('没有待审的退菜','Nothing pending'):L('还没有处理过的','Nothing handled yet')})})}</div>`;
    const side=r?`<div class="front-stack"><div class="front-title"><h2>${r.table}</h2>${tag(L(returnStates[r.state][0],returnStates[r.state][1]),returnStates[r.state][2])}</div>${keyValues([[L('菜品','Dish'),`${nameOf(r,L)} ×${r.qty}`],[L('原因','Reason'),T(r.reason,L)],[L('申请人','Requested by'),T(r.by,L)],[L('时间','Time'),r.at],[L('单号','No.'),r.id],[L('账单减少','Bill reduced by'),money(r.amount),'total']])}${r.decided?banner({text:T(r.decided,L)}):''}${r.state==='confirming'?banner({tone:'info',icon:'clock',text:L('已同意，等厨房停做。系统会自己继续，不用再按。','Approved. Waiting for the kitchen to stop.')}):''}${r.state==='pending'&&!can?banner({tone:'warn',icon:'lock',text:L('这个账号不能审核，请找店长或主管。自己提的可以撤回。','This account cannot approve. Ask a manager. You may withdraw your own.')}):''}<div>${btn({label:L('看这桌的单','Open table order'),size:'sm',action:'front-open-order',data:{table:r.table}})}</div></div>`:stateView({title:L('选一笔看详情','Select a request')});
    const act=(kind,label,variant='')=>btn({label,variant,disabled:off,action:'front-sheet',data:{sheet:'decide',id:r.id,kind}});
    return splitView({main,side,label:L('退菜详情','Void details'),sideFoot:r?.state==='pending'?act('undo',L('撤回','Withdraw'))+(can?act('no',L('驳回','Reject'),'danger')+act('ok',L('同意','Approve'),'primary'):''):''});
  },
  actions:{'front-returns-tab'(el,ctx){retTab=el.dataset.value;ctx.render();},'front-returns-pick'(el,ctx){retId=el.dataset.id;ctx.render();}}
};

// —— A18 ——
let recTab='log',recDay=0,recWho='all',recTable='';
const whoNames={staff:['店员','Staff','info'],guest:['顾客','Guest','ok'],system:['系统','System','neutral']};
export const recordsPage={
  route:'front-records',states:baseStates,title:['桌台纪录','Table log'],entry:{place:'manage'},shell:'full',back:'tables',
  enter({params}){recTable=params.table||'';recDay=0;},
  head:ctx=>demoSelect(ctx.L,'front-records',baseStates,demo['front-records']||'normal'),
  render(ctx){
    const {L,data}=ctx,state=pageState(ctx,'front-records'),stop=blocked(L,state,{key:'front-records',emptyTitle:L('这天没有纪录','No records this day')});
    const bar=`<div class="front-toolbar">${tabs({items:[['log',L('操作纪录','Activity')],['usage',L('使用纪录','Usage')]],value:recTab,action:'front-records-tab',label:L('纪录类型','Log type')})}${dateSwitcher({text:recDay===0?L('今天','Today'):L('昨天','Yesterday'),action:'front-records-day',L,nextDisabled:recDay===0})}<label class="front-select"><span class="sr-only">${L('桌号','Table')}</span><select data-input="front-records-table"><option value="">${L('全部桌台','All tables')}</option>${data.tables.map(t=>`<option ${t.id===recTable?'selected':''}>${t.id}</option>`).join('')}</select></label>${recTab==='log'?chips({items:[{value:'all',label:L('全部','All')},...Object.entries(whoNames).map(([value,[a,b]])=>({value,label:L(a,b)}))],value:recWho,action:'front-records-who',label:L('操作人','Actor')}):''}</div>`;
    if(stop)return bar+stop;
    const hit=x=>x.day===recDay&&(!recTable||x.table===recTable);
    if(recTab==='log'){const rows=logs.filter(x=>hit(x)&&(recWho==='all'||x.who===recWho));return bar+card({body:rows.length?`<ol class="front-log">${rows.map(x=>`<li><time>${x.at}</time><b>${x.table}</b><span>${esc(T(x.text,L))}<small>${esc(T(x.name,L))}</small></span>${tag(L(...whoNames[x.who].slice(0,2)),whoNames[x.who][2])}</li>`).join('')}</ol>`:stateView({icon:'clock',title:L('没有符合的纪录','No matching records')})});}
    const rows=usage.filter(hit),word={using:[L('使用中','In use'),'info'],left:[L('已离开','Left'),'neutral']};
    return bar+dataTable({label:L('桌台使用纪录','Table usage'),empty:L('这天没有使用纪录','No usage this day'),rows,cols:[{key:'table',label:L('桌号','Table')},{key:'guests',label:L('人数','Guests'),align:'right'},{key:'from',label:L('开桌','Seated')},{key:'to',label:L('离开','Left'),cell:x=>x.to||'—'},{key:'minutes',label:L('用时（分钟）','Minutes'),align:'right'},{key:'state',label:L('状态','Status'),cell:x=>x.state==='moved'?tag(L(`换到 ${x.movedTo}`,`Moved to ${x.movedTo}`),'warn'):tag(...word[x.state])}]});
  },
  inputs:{'front-records-table'(v,ctx){recTable=v;ctx.render();}},
  actions:{'front-records-tab'(el,ctx){recTab=el.dataset.value;ctx.render();},'front-records-day'(el,ctx){recDay=Math.min(0,Math.max(-1,recDay+Number(el.dataset.delta)));ctx.render();},'front-records-who'(el,ctx){recWho=el.dataset.value;ctx.render();}}
};
