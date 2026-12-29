// 右侧抽屉和确认框：用原生 <dialog>，自带焦点圈定、Esc 关闭和关闭后焦点返回。普通弹窗沿用外壳的 show()。
import {btn,iconButton,overlayFrame} from './base.mjs';
import {escapeText as esc} from './controls.mjs';
const outside=(el,e)=>{const r=el.getBoundingClientRect();return e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom;};
export function createOverlays({L}){
  let drawerEl,confirmEl,answer=null;
  // close 事件是异步的：刚关又开时，它会在新内容写入之后才到，所以先结算上一次，迟到的事件不处理。
  const settleDrawer=()=>{const done=drawerEl.onCloseOnce;drawerEl.onCloseOnce=null;done?.();};
  const settleConfirm=()=>{const done=answer;answer=null;done?.(confirmEl.returnValue==='yes');};
  const drawer=({title,body,footer='',width=420,onClose=null})=>{
    if(!drawerEl){
      drawerEl=document.createElement('dialog');drawerEl.id='ui-drawer';drawerEl.className='ui-drawer';document.body.append(drawerEl);
      drawerEl.addEventListener('click',e=>{if(e.target.closest('[data-overlay-close]')||(e.target===drawerEl&&outside(drawerEl,e)))drawerEl.close();});
      drawerEl.addEventListener('close',()=>{if(drawerEl.open)return;drawerEl.innerHTML='';settleDrawer();});
    }
    if(!drawerEl.open)settleDrawer();
    const top=drawerEl.open?drawerEl.querySelector('.ui-overlay-body')?.scrollTop||0:0;
    drawerEl.style.setProperty('--drawer-width',width+'px');drawerEl.setAttribute('aria-label',title);drawerEl.onCloseOnce=onClose;
    drawerEl.innerHTML=overlayFrame({title,body,footer,closeHtml:iconButton({icon:'close',label:L('关闭','Close'),data:{overlayClose:1}})});
    if(!drawerEl.open)drawerEl.showModal();
    drawerEl.querySelector('.ui-overlay-body').scrollTop=top;
  };
  /** 返回 Promise<boolean>；关闭、Esc、点外面都算取消。 */
  const confirm=({title,text='',bodyHtml='',ok=L('确定','Confirm'),cancel=L('取消','Cancel'),danger=false})=>{
    if(!confirmEl){
      confirmEl=document.createElement('dialog');confirmEl.id='ui-confirm';confirmEl.className='ui-confirm';document.body.append(confirmEl);
      confirmEl.addEventListener('click',e=>{const b=e.target.closest('[data-confirm]');if(b)confirmEl.close(b.dataset.confirm);else if(e.target===confirmEl&&outside(confirmEl,e))confirmEl.close('no');});
      confirmEl.addEventListener('close',()=>{if(!confirmEl.open)settleConfirm();});
    }
    if(confirmEl.open)answer?.(false);else settleConfirm();
    answer=null;confirmEl.returnValue='no';confirmEl.setAttribute('aria-label',title);
    confirmEl.innerHTML=overlayFrame({title,body:(text?`<p>${esc(text)}</p>`:'')+bodyHtml,footer:btn({label:cancel,data:{confirm:'no'}})+btn({label:ok,variant:danger?'danger':'primary',data:{confirm:'yes'}})});
    return new Promise(resolve=>{answer=resolve;if(!confirmEl.open)confirmEl.showModal();});
  };
  return {drawer,confirm,closeDrawer:()=>drawerEl?.open&&drawerEl.close(),closeAll(){if(drawerEl?.open)drawerEl.close();if(confirmEl?.open)confirmEl.close('no');},drawerOpen:()=>!!drawerEl?.open};
}
