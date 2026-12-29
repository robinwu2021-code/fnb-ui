// B5 菜品列表（#manage?tab=products）。编辑弹窗是 components/management.mjs 的 productEditor，保存在 admin.mjs。
import {btn,tag,chips,searchField,stateView,toggle,banner,money,esc,moreMenu} from '../../components/index.mjs';
import {setup,soldState,isOrderable,menuItems} from './data.mjs';
import {page,nameOf,stationName,dishOf} from './kit.mjs';

const view={q:'',tab:'all',cat:'all'};
export const failImage={on:false};
/** 这道菜现在有什么问题：[[键, 中, 英, 色调]]。 */
export function dishIssues(d,stations=setup.stations,menus=setup.menus){
  const out=[];
  if(d.off)return [['off','已下架','Delisted','neutral']];
  if(soldState(d)==='out')out.push(['out','已沽清','Sold out','bad']);
  if(d.category!=='套餐'&&!stations.some(s=>s.on&&s.id===d.stationId))out.push(['station','没有出品站','No station','warn']);
  if(!menus.some(m=>!m.off&&menuItems(m).includes(d.id)))out.push(['menu','没放进供应菜单','Not on a menu','warn']);
  else if(!isOrderable(d,menus))out.push(['publish','等发布','Unpublished','warn']);
  return out;
}
const filters=[['all','全部','All'],['on','上架','Listed'],['off','下架','Delisted'],['out','沽清','Sold out'],['station','缺出品站','No station'],['menu','没进菜单','Not on menu']];
const match=(d,k)=>k==='all'||(k==='on'?!d.off:dishIssues(d).some(i=>i[0]===k));
function body(ctx,{state,empty}){
  const {L}=ctx,{categories}=ctx.data,all=empty?[]:ctx.data.dishes;failImage.on=state==='image';
  if(!all.length)return stateView({title:L('还没有菜品','No dishes yet'),text:L('先加第一道菜，再放进供应菜单。','Add your first dish, then put it on a menu.'),actionsHtml:btn({label:L('新增菜品','Add dish'),variant:'primary',action:'admin-create',data:{kind:'product'}})});
  const q=view.q.trim().toLowerCase(),rows=all.filter(d=>match(d,view.tab)&&(view.cat==='all'||d.category===view.cat)&&(!q||[d.name,d.en,d.id].some(x=>x.toLowerCase().includes(q))));
  const catName=c=>{const x=categories.find(y=>y[0]===c);return x?L(x[0],x[1]):c;};
  return `${state==='image'?banner({tone:'warn',text:L('演示：现在选图片会上传失败，菜品照样能保存。','Demo: image upload will fail. The dish can still be saved.')}):''}<div class="kitchen-bar">${searchField({id:'kitchen-dish-q',value:view.q,label:L('搜索菜名、英文或编号','Search name or number'),input:'kitchen-view-dish-q'})}<label class="kitchen-demo"><span>${L('分类','Category')}</span><select data-input="kitchen-view-dish-cat"><option value="all">${L('全部分类','All categories')}</option>${categories.filter(c=>c[0]!=='热销').map(c=>`<option value="${esc(c[0])}" ${view.cat===c[0]?'selected':''}>${esc(L(c[0],c[1]))}</option>`).join('')}</select></label></div>
  ${chips({label:L('筛选','Filter'),value:view.tab,action:'kitchen-view-dish-tab',items:filters.map(([v,a,b])=>({value:v,label:L(a,b),count:all.filter(d=>match(d,v)).length}))})}
  ${rows.length?`<div class="ui-table-scroll" tabindex="0" role="region" aria-label="${L('菜品','Dishes')}"><table class="ui-table kitchen-dishes"><thead><tr><th>${L('菜品','Dish')}</th><th>${L('分类','Category')}</th><th class="right">${L('价格','Price')}</th><th>${L('出品站','Station')}</th><th>${L('状态','Status')}</th><th>${L('上架','Listed')}</th><th></th></tr></thead><tbody>${rows.map(d=>{const is=dishIssues(d);return `<tr><td><strong>${esc(nameOf(ctx,d))}</strong><small>${esc([d.skus?.length?L(`${d.skus.length} 种规格`,`${d.skus.length} sizes`):'',d.flavorIds.length?L(`${d.flavorIds.length} 组口味`,`${d.flavorIds.length} flavors`):'',d.addonIds.length?L(`${d.addonIds.length} 种加料`,`${d.addonIds.length} add-ons`):''].filter(Boolean).join(' · ')||L('单一规格','Single size'))}</small></td><td>${esc(catName(d.category))}</td><td class="right">${money(d.price)}${d.skus?.length?L(' 起','+'):''}</td><td>${esc(d.category==='套餐'?L('按里面的菜分','By contents'):stationName(ctx,d.stationId)||'—')}</td><td><span class="kitchen-tags">${is.length?is.map(i=>tag(L(i[1],i[2]),i[3])).join(''):tag(L('在卖','On sale'),'ok')}</span></td><td>${toggle({checked:!d.off,label:L('上架','Listed')+' · '+nameOf(ctx,d),action:'kitchen-dish-off',data:{id:d.id}})}</td><td class="right">${btn({label:L('编辑','Edit'),variant:'text',size:'sm',action:'admin-edit-product',data:{id:d.id}})}</td></tr>`;}).join('')}</tbody></table></div>`:stateView({icon:'search',title:L('没有符合的菜','No matching dishes'),actionsHtml:btn({label:L('清空条件','Clear'),action:'kitchen-view-dish-reset'})})}`;
}
export const dishesPage=page({id:'products',title:['菜品','Dishes'],body,states:[['image','图片失败','Image failure']],head:({L})=>btn({label:L('新增菜品','Add dish'),variant:'primary',icon:'plus',action:'admin-create',data:{kind:'product'}})});
export const dishesActions={
  'kitchen-view-dish-tab'(el,ctx){view.tab=el.dataset.value;ctx.render();},
  'kitchen-view-dish-reset'(el,ctx){Object.assign(view,{q:'',tab:'all',cat:'all'});ctx.render();},
  async 'kitchen-dish-off'(el,ctx){const d=dishOf(ctx,el.dataset.id);if(!d.off&&!await ctx.confirm({title:ctx.L(`下架「${d.name}」？`,`Delist "${d.en}"?`),text:ctx.L('顾客和店员马上点不到。已经送厨的照做。','It disappears from ordering right away. Sent tickets continue.'),ok:ctx.L('下架','Delist'),danger:true}))return;d.off=!d.off;ctx.render();ctx.toast(d.off?'已下架':'已上架',d.off?'Delisted':'Listed');}
};
export const dishesInputs={'kitchen-view-dish-q'(v,ctx){view.q=v;ctx.render();},'kitchen-view-dish-cat'(v,ctx){view.cat=v;ctx.render();}};
