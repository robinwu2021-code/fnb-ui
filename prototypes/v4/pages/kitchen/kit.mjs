// 本目录页面共用：演示状态切换、离线锁定、常用小件。
import {btn,banner,stateView,skeleton,tag,listRow,esc} from '../../components/index.mjs';
import {setup} from './data.mjs';

const demo={};
/** 最近画的页面：离线或只读时，非「查看」动作一律不执行。 */
export const current={id:'',ro:false};
export const setDemo=(id,v)=>{demo[id]=v;};
export const stateOf=(ctx,id)=>demo[id]&&demo[id]!=='normal'?demo[id]:ctx.online===false?'offline':'normal';
const common=[['normal','正常','Normal'],['empty','空','Empty'],['loading','读取中','Loading'],['error','读取失败','Load failed'],['offline','离线','Offline'],['denied','无权限','No permission']];
export const demoSelect=({L},id,states=[])=>`<label class="kitchen-demo"><span>${L('演示状态','Demo state')}</span><select data-input="kitchen-demo-state" data-page="${id}">${[...common,...states].map(([v,a,b])=>`<option value="${v}" ${(demo[id]||'normal')===v?'selected':''}>${esc(L(a,b))}</option>`).join('')}</select></label>`;
/** 只读时停用「查看」以外的按钮和输入。动作名以 kitchen-view- 开头的算查看。 */
const readOnly=/data-(?:action|input)="(?:kitchen-view-[^"]*|kitchen-demo-state|page-open|admin-tab)"/;
export const lock=html=>html.replace(/<(button|input|select|textarea)\b[^>]*>/g,t=>readOnly.test(t)||/\sdisabled/.test(t)?t:t.replace(/>$/,' disabled>'));

/**
 * 页面定义。body(ctx,v)：v.state 是当前状态，v.empty 表示要画空状态，v.ro 表示只能看。
 * offline：'lock' 只能看（默认）；'open' 页面自己处理。states：本页特有状态 [[键, 中, 英]]。
 */
export function page({id,title,body,head,states=[],shape='rows',offline='lock',readonlyStates=[],...rest}){
  return {route:id,title,...rest,
    head:ctx=>{const st=stateOf(ctx,id),html=['loading','error','denied'].includes(st)?'':head?.(ctx,st)||'';return (st==='offline'&&offline==='lock'||readonlyStates.includes(st)?lock(html):html)+demoSelect(ctx,id,states);},
    render(ctx){
      const {L}=ctx,state=stateOf(ctx,id),off=state==='offline';
      current.id=id;current.ro=['loading','error','denied'].includes(state)||off&&offline==='lock'||readonlyStates.includes(state);
      const again=btn({label:L('重试','Retry'),variant:'primary',action:'kitchen-view-retry',data:{page:id}});
      if(state==='loading')return skeleton({count:shape==='cards'?8:6,shape,L});
      if(state==='error')return stateView({kind:'error',title:L('没读到资料','Could not load'),text:L('网络或服务出了问题，资料没有变。','Network or service issue. Nothing was changed.'),actionsHtml:again});
      if(state==='denied')return stateView({kind:'denied',title:L('你没有这一页的权限','No access to this page'),text:L('要用的话，请店长在「员工与权限」里打开。','Ask a manager to grant access in Staff & roles.')});
      const html=body(ctx,{state,empty:state==='empty',ro:current.ro,off});
      return off?banner({tone:'warn',icon:'offline',text:offline==='lock'?L('离线中，只能看。连上网后才能改。','Offline. View only until reconnected.'):L('离线中，改动先存在本机，连上网后自动补送。','Offline. Changes are saved here and sent once reconnected.')})+(offline==='lock'?lock(html):html):current.ro?lock(html):html;
    }};
}
/** 离线、无权限时拦住会改资料的动作（抽屉里的按钮也走这里）。 */
export const guarded=map=>Object.fromEntries(Object.entries(map||{}).map(([name,fn])=>[name,/^kitchen-(view-|demo-)/.test(name)?fn:(value,ctx,el)=>current.ro?ctx.toast('现在只能看，不能改','View only right now'):fn(value,ctx,el)]));

export const future=({L},text)=>banner({tone:'info',icon:'clock',text:L('以后开放','Coming later')+' · '+(text||L('正式版还没有这项，这里先看样子，改了不影响点餐。','Not in the live version yet. Preview only; ordering is not affected.'))});
export const futureTag=({L})=>tag(L('以后开放','Coming later'),'info');
export const nameOf=(ctx,x)=>x?ctx.L(x.name,x.en||x.name):'';
export const dishOf=(ctx,id)=>ctx.data.dishes.find(d=>d.id===id);
export const stationName=(ctx,id)=>nameOf(ctx,setup.stations.find(s=>s.id===id));
export const uid=()=>globalThis.crypto.randomUUID();
export const form=(name,body,data='')=>`<form id="kitchen-form" class="kitchen-form" data-form="${name}" ${data} novalidate>${body}<p class="kitchen-error" role="alert"></p></form>`;
/** 抽屉里的错误写在表单底部，不关抽屉。 */
export const fail=(el,ctx,zh,en)=>{const p=el.querySelector('.kitchen-error');if(p){p.textContent=ctx.L(zh,en);p.scrollIntoView({block:'nearest'});}};
export const formFoot=({L},label)=>btn({label:L('取消','Cancel'),action:'kitchen-view-close'})+btn({label:label||L('保存','Save'),variant:'primary',submit:true,form:'kitchen-form'});
/** 开关行：表单里用，name 有值代表打开。 */
export const switchRow=({name,label,sub='',checked=false,disabled=false})=>`<label class="kitchen-switch"><span><strong>${esc(label)}</strong>${sub?`<small>${esc(sub)}</small>`:''}</span><input type="checkbox" role="switch" name="${name}" value="1" ${checked?'checked':''} ${disabled?'disabled':''}></label>`;
export const radios=({name,label,value,items,disabled=[]})=>`<fieldset class="kitchen-radios"><legend>${esc(label)}</legend>${items.map(([v,t,s])=>`<label><input type="radio" name="${name}" value="${esc(v)}" ${v===value?'checked':''} ${disabled.includes(v)?'disabled':''}><span>${esc(t)}${s?`<small>${esc(s)}</small>`:''}</span></label>`).join('')}</fieldset>`;
export const checks=({name,label,values,items,empty=''})=>`<fieldset class="kitchen-checks"><legend>${esc(label)}</legend>${items.length?items.map(([v,t,s])=>`<label><input type="checkbox" name="${name}[]" value="${esc(v)}" ${values.includes(v)?'checked':''}><span>${esc(t)}${s?`<small>${esc(s)}</small>`:''}</span></label>`).join(''):`<small>${esc(empty)}</small>`}</fieldset>`;
export {listRow};
let audio;
/** 试听：浏览器里响一声；没有声音设备时不报错。 */
export function beep(times=1){try{audio??=new AudioContext();for(let i=0;i<times;i++){const o=audio.createOscillator(),g=audio.createGain(),t=audio.currentTime+i*.22;o.frequency.value=880;g.gain.setValueAtTime(.12,t);g.gain.exponentialRampToValueAtTime(.001,t+.18);o.connect(g).connect(audio.destination);o.start(t);o.stop(t+.2);}}catch{}}
export const kitActions={
  'kitchen-view-retry'(el,ctx){setDemo(el.dataset.page,'normal');ctx.render();},
  'kitchen-view-close'(el,ctx){ctx.closeDrawer();}
};
export const kitInputs={'kitchen-demo-state'(v,ctx,el){setDemo(el.dataset.page,v);ctx.render();}};
