// 弹窗框架：一个弹窗 = 一份定义 {id,title,width,init,view,do}，状态放在 st 里，改完重画抽屉。
// 所有弹窗都带「演示状态」选择，可以直接看到各种状态；页面也用同一套。
import {btn,stateView,banner,field,keypad,keypadPress,pinDots,skeleton,tag,esc} from '../../components/index.mjs';
import {demo} from './demo.mjs';
let current=null;
const repaint=(ctx,st)=>{if(current===st)paint(ctx,st);};

/** 每页都有的状态。 */
export const baseStates=[['normal','正常','Normal'],['empty','空','Empty'],['loading','读取中','Loading'],['error','读取失败','Load failed'],['offline','离线','Offline'],['denied','无权限','No access']];
export const demoSelect=(L,key,states,value)=>`<div class="front-demo">${field({label:L('演示状态','Demo state'),type:'select',value,options:states.map(([v,a,b])=>[v,L(a,b)]),input:'front-demo',attrs:`data-key="${esc(key)}"`})}</div>`;
export const soonTag=L=>`<span class="front-soon">${tag(L('以后开放','Coming later'),'info')}</span>`;
/** 读取中、失败、离线、无权限、空：返回占位画面；正常时返回空字符串。 */
export function blocked(L,state,{emptyTitle=L('这里还没有内容','Nothing here yet'),emptyText='',emptyActions='',deniedText=L('这个账号不能看，请找店长。','This account has no access. Ask a manager.'),offlineText=L('连线后才能操作，恢复后会自动更新。','Reconnect to continue. This page refreshes automatically.'),retry='front-demo-reset',key=''}={}){
  const again=btn({label:L('重试','Try again'),action:retry,data:{key}});
  if(state==='loading')return `<div class="front-wait">${skeleton({count:5,L})}<p>${L('正在读取…','Loading…')}</p></div>`;
  if(state==='error')return stateView({kind:'error',title:L('读取失败','Could not load'),text:L('网络或服务没有回应，数据没有丢。','No response from the service. No data was lost.'),actionsHtml:again});
  if(state==='offline')return stateView({kind:'offline',title:L('现在离线','You are offline'),text:offlineText,actionsHtml:again});
  if(state==='denied')return stateView({kind:'denied',title:L('没有权限','No access'),text:deniedText});
  if(state==='empty')return stateView({title:emptyTitle,text:emptyText,actionsHtml:emptyActions});
  return '';
}
/** 页面当前的演示状态；真离线时自动当离线。 */
export const pageState=(ctx,key)=>demo[key]&&demo[key]!=='normal'?demo[key]:ctx.online?'normal':'offline';

export function openSheet(ctx,def,params={},state='normal'){
  const st={def,demo:state,error:'',busy:false,...def.init?.(ctx,params,state),params};
  current=st;paint(ctx,st);return st;
}
/** 传 st 时只关它自己：提交途中换开了别的弹窗，就不去关。 */
export function closeSheet(ctx,st=current){if(st!==current)return;current=null;ctx.closeDrawer();}
function paint(ctx,st){
  const {L}=ctx,def=st.def,states=[...baseStates.filter(x=>!(def.skip||[]).includes(x[0])),...(def.states||[])];
  const off=!ctx.online&&!def.offlineOk?'offline':st.demo;
  const block=blocked(L,off,{key:'sheet',...def.block?.(ctx,st)}),v=block?{body:block}:def.view(ctx,st);
  const notes=block?'':(st.error?banner({tone:'bad',text:st.error}):'')+(st.warn?banner({tone:'warn',text:st.warn}):'');
  ctx.drawer({title:def.title(ctx,st),width:def.width||440,onClose:()=>{if(current===st)current=null;},
    body:`<div class="front-sheet ${def.id}">${def.soon?`<div>${soonTag(L)}</div>`:''}${notes}${v.body}${demoSelect(L,'sheet',states,st.demo)}</div>`,footer:v.footer||''});
}
/** 模拟提交：转圈 0.5 秒；演示状态是 fail / stale / unsure 时先给对应提示，再按一次就成功。 */
export function submit(ctx,st,apply){
  if(st.busy)return;st.busy=true;st.error=st.warn='';repaint(ctx,st);
  setTimeout(()=>{
    st.busy=false;const {L}=ctx,why=st.demo;
    if(['fail','stale','unsure'].includes(why)&&!st.tried){
      st.tried=true;st.unsure=why==='unsure';
      if(why==='fail')st.error=L('没有做成，请再试一次。','That did not go through. Please try again.');
      if(why==='stale')st.warn=L('这桌刚刚有变动，已重新读取，请再确认一次。','This table just changed. Data was refreshed, please confirm again.');
      if(why==='unsure')st.warn=L('已送出，还没收到结果。请按「重新确认」，不会重复处理。','Sent, but no result yet. Tap Check again. It will not be applied twice.');
      return repaint(ctx,st);
    }
    st.tried=st.unsure=false;
    try{apply();}catch(error){console.error('[front]',error);st.error=L('没有做成，请再试一次。','That did not go through. Please try again.');return repaint(ctx,st);}
  },500);
}
/** 主按钮：提交中转圈；结果不明时改成「重新确认」。 */
export const goButton=(L,st,{label,name='go',disabled=false,danger=false})=>btn({label:st.unsure?L('重新确认','Check again'):label,variant:danger?'danger':'primary',action:'front-do',data:{name},disabled,loading:st.busy});
export const doButton=(o)=>btn({...o,action:'front-do',data:{name:o.name,...o.data}});
export const setButtons=(items,{key,value,label,action='front-set'})=>({items,value,action,label,data:{key}});

/** 店长授权：四位密码。演示：0000 表示密码错，其他都通过。 */
export const pinView=(L,st)=>`<div class="front-pin"><p>${L('请店长输入密码','Manager, enter your PIN')}</p>${pinDots({filled:(st.pin||'').length,error:st.pinError||'',L})}${keypad({action:'front-pin',mode:'pin',L,disabled:st.busy})}<small>${L('演示：0000 会提示密码错，其他四位都通过。请不要输入真实密码。','Demo: 0000 fails, any other four digits pass. Do not enter a real PIN.')}</small></div>`;

const put=(ctx,key,el)=>{const st=current;if(!st||st.busy)return;st[key]=el.dataset.value;repaint(ctx,st);};
export const sheetActions={
  'front-sheet-close'(_,ctx){current=null;ctx.closeDrawer();},
  /** data-key、data-value：直接写进 st */
  'front-set'(el,ctx){const st=current;if(!st||st.busy)return;st[el.dataset.key]=el.dataset.value;st.error=st.warn='';st.def.changed?.(ctx,st,el.dataset.key);repaint(ctx,st);},
  /** 步进：data-key 是字段名；有 data-id 时改 st[key][id] */
  'front-step'(el,ctx){const st=current;if(!st||st.busy)return;const {key,id,delta}=el.dataset,d=Number(delta);if(id)st[key]={...st[key],[id]:(st[key][id]||0)+d};else st[key]+=d;st.error=st.warn='';repaint(ctx,st);},
  // 组件只带 data-value 的几个：选桌视图、付款方式、外带付款时间
  'front-pick-view'(el,ctx){put(ctx,'pickView',el);},'front-pay-method'(el,ctx){put(ctx,'method',el);},'front-takeout-pay'(el,ctx){put(ctx,'pay',el);},
  /** 选份数：data-whole 是秤重菜的整份数量 */
  'front-part'(el,ctx){const st=current;if(!st||st.busy)return;const {id,delta,whole}=el.dataset,d=Number(delta);st.picks={...st.picks,[id]:whole?(d>0?Number(whole):0):(st.picks[id]||0)+d};st.error=st.warn='';repaint(ctx,st);},
  'front-do'(el,ctx){const st=current;if(!st||st.busy)return;return st.def.do[el.dataset.name](ctx,st,el);},
  /** specPicker 等组件只带自己的 data，统一转给 do.pick */
  'front-pick'(el,ctx){const st=current;if(!st||st.busy)return;return st.def.do.pick(ctx,st,el);},
  'front-pin'(el,ctx){
    const st=current;if(!st||st.busy)return;st.pinError='';st.pin=keypadPress(st.pin||'',el.dataset.key,{mode:'pin'});
    if(st.pin.length===4){const wrong=st.pin==='0000'||st.demo==='badpin';st.pin='';if(wrong){st.demo=st.demo==='badpin'?'normal':st.demo;st.pinError=ctx.L('密码不对，请再输入一次','Wrong PIN. Please try again');}else{st.step='';return st.def.approved(ctx,st);}}
    repaint(ctx,st);
  },
  'front-demo-reset'(el,ctx){if(el.dataset.key==='sheet'&&current){current.demo='normal';return repaint(ctx,current);}if(el.dataset.key)demo[el.dataset.key]='normal';else for(const k of Object.keys(demo))delete demo[k];ctx.render();}
};
export const sheetInputs={
  'front-field'(value,_ctx,el){if(current)current[el.dataset.key]=value;},
  'front-demo'(value,ctx,el){
    const key=el.dataset.key;
    if(key!=='sheet'){demo[key]=value;return ctx.render();}
    const st=current;if(!st)return;const keep=st.params;Object.assign(st,{demo:value,error:'',warn:'',tried:false,unsure:false,step:'',pin:'',pinError:''},st.def.init?.(ctx,keep,value));repaint(ctx,st);
  }
};
export const repaintSheet=(ctx,st)=>repaint(ctx,st);
/** 一个即时存进 st 的输入框。 */
export const sheetField=(key,o)=>field({...o,id:'front-f-'+key,input:'front-field',attrs:`data-key="${key}" ${o.attrs||''}`});
