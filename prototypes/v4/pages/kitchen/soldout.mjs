// B3 沽清与限量。取代原来的「库存盘点」页；改完点餐页马上变。
import {btn,tag,list,listRow,searchField,chips,stateView,field,banner,stepper,statStrip,esc} from '../../components/index.mjs';
import {setup,soldState,sellOut,restoreDish,setLeft} from './data.mjs';
import {page,stateOf,nameOf,dishOf,form,formFoot,fail,radios} from './kit.mjs';

const view={q:'',tab:'all'};
const words={on:['供应中','On sale','ok'],limited:['限量','Limited','warn'],out:['已沽清','Sold out','bad']};
const skuName=k=>k.choices.map(c=>c.label).join(' / ');
/** 离线时先记在待补送里。 */
const queue=(ctx,d)=>{if(stateOf(ctx,'kitchen-soldout')==='offline'&&!setup.soldoutQueue.includes(d.id))setup.soldoutQueue.push(d.id);};
function body(ctx,{empty,off}){
  const {L}=ctx,ds=empty?[]:ctx.data.dishes.filter(d=>!d.off),count=k=>ds.filter(d=>soldState(d)===k).length;
  if(!ds.length)return stateView({title:L('还没有菜品','No dishes yet'),text:L('先到「菜品」新增，再回来设沽清。','Add dishes first.'),actionsHtml:btn({label:L('去菜品','Go to dishes'),variant:'primary',action:'kitchen-view-tab',data:{tab:'products'}})});
  const q=view.q.trim().toLowerCase(),rows=ds.filter(d=>(view.tab==='all'||soldState(d)===view.tab)&&(!q||[d.name,d.en,d.id].some(x=>x.toLowerCase().includes(q)))).sort((a,b)=>(soldState(b)==='out')-(soldState(a)==='out'));
  if(!off&&setup.soldoutQueue.length)setup.soldoutQueue=[];
  return `<div class="kitchen-bar">${searchField({id:'kitchen-sold-q',value:view.q,label:L('搜索菜名或编号','Search dishes'),input:'kitchen-view-sold-q'})}${chips({label:L('供应状态','Availability'),value:view.tab,action:'kitchen-view-sold-tab',items:[{value:'all',label:L('全部','All'),count:ds.length},...Object.entries(words).map(([k,[a,b]])=>({value:k,label:L(a,b),count:count(k)}))]})}</div>
  ${rows.length?list(rows.map(d=>{const st=soldState(d),[a,b,tone]=words[st],wait=setup.soldoutQueue.includes(d.id);
    return listRow({title:nameOf(ctx,d),tags:tag(st==='limited'?L(`剩 ${d.stock} 份`,`${d.stock} left`):L(a,b),tone)+(wait?tag(L('待补送','To sync'),'warn'):''),sub:st==='out'?(d.soldUntil==='manual'?L('一直沽清，要手动恢复','Until restored manually'):L('沽清到今天打烊，明天自动恢复','Sold out today; restored tomorrow')):d.skus?.length?d.skus.map(k=>`${skuName(k)} ${k.stock}`).join(' · '):st==='limited'?L('卖到 0 自动沽清','Sells out at 0'):d.stock==null?L('不限量','Unlimited'):L(`库存 ${d.stock}`,`Stock ${d.stock}`),
      trail:st==='out'?btn({label:L('恢复供应','Restore'),variant:'primary',size:'sm',action:'kitchen-sold-on',data:{id:d.id}}):(st==='limited'&&!d.skus?.length?stepper({value:d.stock,min:0,max:9999,action:'kitchen-sold-step',data:{id:d.id},label:nameOf(ctx,d),L}):'')+btn({label:L('设剩几份','Set left'),size:'sm',action:'kitchen-sold-left',data:{id:d.id}})+btn({label:L('沽清','Sell out'),size:'sm',variant:'danger',action:'kitchen-sold-off',data:{id:d.id}})});})):stateView({icon:'search',title:L('没有符合的菜','No matching dishes'),actionsHtml:btn({label:L('清空条件','Clear'),action:'kitchen-view-sold-reset'})})}`;
}
export const soldoutPage=page({id:'kitchen-soldout',title:['沽清与限量','Sold out & limits'],entry:[{place:'order-more'},{place:'messages'}],body,offline:'open'});
export const soldoutActions={
  'kitchen-view-sold-tab'(el,ctx){view.tab=el.dataset.value;ctx.render();},
  'kitchen-view-sold-reset'(el,ctx){Object.assign(view,{q:'',tab:'all'});ctx.render();},
  'kitchen-sold-off'(el,ctx){const {L}=ctx,d=dishOf(ctx,el.dataset.id);ctx.drawer({title:L('沽清','Sell out')+' · '+nameOf(ctx,d),footer:formFoot(ctx,L('沽清','Sell out')),body:form('kitchen-sold-off',radios({name:'until',label:L('到什么时候','Until'),value:'today',items:[['today',L('今天打烊','Closing today'),L('明天自动恢复','Restored tomorrow')],['manual',L('一直沽清','Until restored'),L('要手动恢复，例如过季的菜','For seasonal dishes')]]})+banner({text:L('已经送厨的不受影响，厨房照做。','Tickets already sent are not affected.')}),`data-id="${esc(d.id)}"`)});},
  'kitchen-sold-on'(el,ctx){const d=dishOf(ctx,el.dataset.id);restoreDish(d);queue(ctx,d);ctx.render();ctx.toast('已恢复供应','Back on sale');},
  'kitchen-sold-step'(el,ctx){const d=dishOf(ctx,el.dataset.id);setLeft(d,d.stock+Number(el.dataset.delta));queue(ctx,d);ctx.render();},
  'kitchen-sold-left'(el,ctx){
    const {L}=ctx,d=dishOf(ctx,el.dataset.id);
    const inputs=d.skus?.length?d.skus.map((k,i)=>field({label:skuName(k),name:'sku_'+i,type:'number',value:k.stock,unit:L('份','pcs'),attrs:'min="0" step="1"'})).join(''):field({label:L('还能卖几份','Portions left'),name:'left',type:'number',value:d.stock??20,unit:L('份','pcs'),attrs:'min="0" step="1"',hint:L('填 0 就是沽清','0 means sold out')});
    ctx.drawer({title:L('设剩几份','Set portions left')+' · '+nameOf(ctx,d),footer:(d.limited?btn({label:L('改回不限','Remove limit'),action:'kitchen-sold-unlimit',data:{id:d.id}}):'')+formFoot(ctx),body:form('kitchen-sold-left',inputs,`data-id="${esc(d.id)}"`)});
  },
  'kitchen-sold-unlimit'(el,ctx){const d=dishOf(ctx,el.dataset.id);d.limited=false;if(!d.skus?.length)d.stock=null;queue(ctx,d);ctx.closeDrawer();ctx.render();}
};
export const soldoutInputs={'kitchen-view-sold-q'(v,ctx){view.q=v;ctx.render();}};
export const soldoutForms={
  'kitchen-sold-off'(v,ctx,el){const d=dishOf(ctx,el.dataset.id);sellOut(d,v.until);queue(ctx,d);ctx.closeDrawer();ctx.render();ctx.toast('已沽清，点餐页马上点不到','Sold out. Ordering is updated');},
  'kitchen-sold-left'(v,ctx,el){
    const d=dishOf(ctx,el.dataset.id),nums=d.skus?.length?d.skus.map((_,i)=>v['sku_'+i]):[v.left];
    if(nums.some(n=>String(n).trim()===''||!Number.isInteger(Number(n))||Number(n)<0||Number(n)>9999))return fail(el,ctx,'份数要填 0 到 9999 的整数','Enter a whole number from 0 to 9999');
    d.skus?.forEach((k,i)=>{k.stock=Number(nums[i]);delete k.before;});setLeft(d,nums.reduce((n,x)=>n+Number(x),0));queue(ctx,d);ctx.closeDrawer();ctx.render();ctx.toast('已保存','Saved');
  }
};
