// B18 提醒规则、B19 外送平台。
import {btn,tag,banner,card,list,listRow,stateView,field,toggle,esc,segmentedControl} from '../../components/index.mjs';
import {setup} from './data.mjs';
import {page,stateOf,nameOf,form,formFoot,fail,checks,switchRow,future,futureTag,beep} from './kit.mjs';

const roles=[['waiter','服务员','Waiter'],['cashier','收银员','Cashier'],['supervisor','主管','Supervisor'],['manager','店长','Manager'],['kitchen','厨房','Kitchen']];
const who=({L},r)=>roles.filter(([k])=>r.to.includes(k)).map(([,a,b])=>L(a,b)).join(L('、',', '));
function notices(ctx,{state,empty}){
  const {L}=ctx,rows=empty?[]:setup.notices;
  if(!rows.length)return stateView({icon:'bell',title:L('还没有提醒规则','No alert rules'),text:L('用预设的一套开始，再按需要改。','Start with the defaults and adjust.'),actionsHtml:btn({label:L('用预设的','Use defaults'),variant:'primary',action:'kitchen-view-retry',data:{page:'kitchen-notices'}})});
  return `${state==='savefail'?banner({tone:'bad',text:L('没保存成功，规则没有变，请再试一次','Not saved. Rules are unchanged; try again')}):''}${list(rows.map(r=>listRow({title:nameOf(ctx,r),tags:(r.on==null?tag(L('没设过','Never set')):r.on?tag(L('开','On'),'ok'):tag(L('关','Off')))+(r.future?futureTag(ctx):''),sub:r.on?[who(ctx,r),r.voice&&L('会念出来','Read aloud')].filter(Boolean).join(' · '):r.on==null?L('先选通知谁，再打开','Choose who gets it first'):'',trail:btn({label:L('试听','Listen'),size:'sm',action:'kitchen-view-listen',data:{id:r.id}})+btn({label:r.on==null?L('设定','Set up'):L('改','Edit'),size:'sm',action:'kitchen-notice-edit',data:{id:r.id}})+toggle({checked:!!r.on,label:nameOf(ctx,r),action:'kitchen-notice-on',data:{id:r.id},disabled:r.on==null})})))}`;
}
function platforms(ctx,{state,empty}){
  const {L}=ctx,d=setup.delivery,busy=d.busy||state==='busy',ps=empty?setup.platforms.map(p=>({...p,linked:false})):setup.platforms,none=!ps.some(p=>p.linked);
  return `${future(ctx,L('正式版还没有接外送平台，这里先看样子。','Delivery platforms are not live yet.'))}${busy?banner({tone:'warn',text:L('正在忙碌暂停，顾客在平台上看到「暂停营业」','Paused. Customers see "temporarily closed"'),actionHtml:btn({label:L('恢复接单','Resume'),variant:'text',size:'sm',action:'kitchen-delivery',data:{id:'resume'}})}):''}
  ${card({title:L('平台','Platforms'),body:list(ps.map(p=>listRow({title:nameOf(ctx,p),tags:p.linked?busy?tag(L('忙碌暂停','Paused'),'warn'):tag(L('已连接','Linked'),'ok'):tag(L('未连接','Not linked')),sub:p.linked?L(`今天 ${p.today} 单`,`${p.today} orders today`):L('连接后，平台的单会自动进来','Orders arrive automatically once linked'),trail:btn({label:p.linked?L('断开','Unlink'):L('连接','Link'),size:'sm',variant:p.linked?'':'primary',action:'kitchen-platform',data:{id:p.id}})})))})}
  ${none?`<p class="kitchen-none">${L('连接至少一个平台后，才能设接单方式','Link a platform to set how orders are accepted')}</p>`:card({title:L('接单','Accepting orders'),body:list([listRow({title:L('自动接单','Accept automatically'),sub:L('关掉后每张单要手动接','If off, accept each order by hand'),trail:toggle({checked:d.auto,label:L('自动接单','Accept automatically'),action:'kitchen-delivery',data:{id:'auto'}})}),listRow({title:L('忙碌暂停接单','Pause when busy'),sub:L('已经接的单照做','Accepted orders continue'),trail:toggle({checked:busy,label:L('忙碌暂停接单','Pause when busy'),action:'kitchen-delivery',data:{id:'busy'}})}),listRow({title:L('预设出餐时间','Default prep time'),trail:segmentedControl({items:[10,15,20,30].map(m=>[String(m),L(`${m} 分`,`${m} min`)]),value:String(d.prep),action:'kitchen-delivery-prep',label:L('预设出餐时间','Default prep time')})})])})}`;
}
export const noticePages=[
  page({id:'kitchen-notices',title:['提醒规则','Alerts'],body:notices,states:[['savefail','保存失败','Save failed']]}),
  page({id:'kitchen-platforms',title:['外送平台','Delivery platforms'],body:platforms,states:[['busy','忙碌暂停','Paused']]})];
const rule=id=>setup.notices.find(r=>r.id===id);
const broken=ctx=>{if(stateOf(ctx,'kitchen-notices')!=='savefail')return false;ctx.toast('没保存成功，请再试一次','Not saved. Try again');return true;};
const sample=t=>t.replace('{桌号}','A03').replace('{取餐号}','012');
export const noticeActions={
  'kitchen-notice-on'(el,ctx){if(broken(ctx))return;const r=rule(el.dataset.id);r.on=!r.on;ctx.render();},
  'kitchen-view-listen'(el,ctx){const t=sample(rule(el.dataset.id).text);beep();ctx.toast(`试听：${t}`,`Playing: ${t}`);if(typeof speechSynthesis!=='undefined'){speechSynthesis.cancel();const u=new SpeechSynthesisUtterance(t);u.lang='zh-CN';speechSynthesis.speak(u);}},
  'kitchen-notice-edit'(el,ctx){const {L}=ctx,r=rule(el.dataset.id);ctx.drawer({title:nameOf(ctx,r),footer:formFoot(ctx),body:form('kitchen-notice',(r.future?future(ctx):'')+switchRow({name:'on',label:L('打开这个提醒','Turn on'),checked:r.on??true})+checks({name:'to',label:L('通知谁','Who gets it'),values:r.to,items:roles.map(([v,a,b])=>[v,L(a,b)])})+switchRow({name:'voice',label:L('念出来','Read aloud'),checked:r.voice})+field({label:L('提醒内容','Message'),name:'text',value:r.text,hint:L('{桌号} 会换成实际桌号','{桌号} becomes the table number'),required:true,attrs:'maxlength="40"'}),`data-id="${r.id}"`)});},
  async 'kitchen-platform'(el,ctx){const {L}=ctx,p=setup.platforms.find(x=>x.id===el.dataset.id);if(p.linked&&!await ctx.confirm({title:L(`断开${p.name}？`,`Unlink ${p.en}?`),text:L('平台的新单不会再进来，已经接的单照做。','New orders stop arriving. Accepted ones continue.'),ok:L('断开','Unlink'),danger:true}))return;p.linked=!p.linked;ctx.render();ctx.toast(p.linked?'已连接（演示）':'已断开（演示）',p.linked?'Linked (demo)':'Unlinked (demo)');},
  'kitchen-delivery'(el,ctx){const d=setup.delivery;if(el.dataset.id==='auto')d.auto=!d.auto;else d.busy=el.dataset.id==='busy'&&!d.busy;ctx.render();},
  'kitchen-delivery-prep'(el,ctx){setup.delivery.prep=Number(el.dataset.value);ctx.render();}
};
export const noticeForms={'kitchen-notice'(v,ctx,el){if(broken(ctx))return;const to=v.to||[];if(v.on&&!to.length)return fail(el,ctx,'请选通知谁','Choose who gets it');if(!v.text.trim())return fail(el,ctx,'请填提醒内容','Enter a message');Object.assign(rule(el.dataset.id),{on:!!v.on,to,voice:!!v.voice,text:v.text.trim()});ctx.closeDrawer();ctx.render();ctx.toast('已保存','Saved');}};
