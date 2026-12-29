// B4 餐饮设定首页：看还缺什么，进各项设定。由 admin.mjs 画在系统管理里（#manage?tab=home）。
import {btn,banner,card,list,listRow,tag,statStrip} from '../../components/index.mjs';
import {setup,pendingCount,comboProblems,soldState} from './data.mjs';
import {page,futureTag} from './kit.mjs';

export const jobsOpen=()=>setup.jobs.filter(j=>['failed','unknown'].includes(j.state)).length;
export const unrouted=dishes=>dishes.filter(d=>!d.off&&d.category!=='套餐'&&!setup.stations.some(s=>s.on&&s.id===d.stationId));
const row=(ctx,[to,icon,zh,en,sub,note,later])=>listRow({title:ctx.L(zh,en),icon,sub,tags:(note?tag(note,'warn'):'')+(later?futureTag(ctx):''),chevron:true,action:to.startsWith('kitchen-')?'page-open':'kitchen-view-tab',data:to.startsWith('kitchen-')?{route:to}:{tab:to}});
function body(ctx,{state,empty}){
  const {L}=ctx,{dishes,tables}=ctx.data,n=pendingCount(),miss=unrouted(dishes),jobs=jobsOpen(),noQr=tables.filter(t=>!t.off&&setup.qr[t.id]?.state!=='valid').length;
  const todo=[!setup.hours.all&&!setup.hours.days.some(d=>d.open)||empty?[L('还没设营业时间，菜单不会显示，店员和顾客都点不到菜','No opening hours. The menu stays hidden'),'kitchen-hours','bad']:null,
    empty?[L('还没有供应菜单，发布后才能点菜','No menu yet. Publish one to take orders'),'menus','bad']:null,
    !empty&&miss.length?[L(`${miss.map(d=>d.name).join('、')} 还没有出品站，下单后厨房看不到`,`${miss.map(d=>d.en).join(', ')}: no station, kitchen will not see it`),'kitchen-stations','warn']:null,
    !empty&&n?[L(`${n} 项改动还没发布，现在卖的是上一版`,`${n} unpublished changes`),'kitchen-publish','warn']:null,
    !empty&&jobs?[L(`${jobs} 张厨房单没印出来`,`${jobs} kitchen tickets not printed`),'kitchen-printing','bad']:null].filter(Boolean);
  const go=(to,label)=>btn({label,variant:'text',size:'sm',action:to.startsWith('kitchen-')?'page-open':'kitchen-view-tab',data:to.startsWith('kitchen-')?{route:to}:{tab:to}});
  const plan=state==='plan'?L('方案不含','Not in plan'):'';
  const groups=[
    [L('菜单','Menu'),[['products','note','菜品','Dishes',L(`${dishes.filter(d=>!d.off).length} 道在卖`,`${dishes.filter(d=>!d.off).length} on sale`)],['menus','receipt','供应菜单','Menus',L('分类、菜品、时段、渠道','Categories, dishes, hours, channels')],['kitchen-publish','sync','发布菜单','Publish',L('改了要发布才生效','Changes take effect once published'),n?L(`${n} 项未发布`,`${n} pending`):''],['kitchen-soldout','close','沽清与限量','Sold out & limits',L(`${dishes.filter(d=>soldState(d)==='out').length} 道沽清`,`${dishes.filter(d=>soldState(d)==='out').length} sold out`)],['specs','tag','规格','Portions & sizes',L('管价格和库存','Price and stock')],['flavors','edit','口味','Flavors',L('不加价','No extra charge')],['kitchen-addons','plus','加料','Add-ons',L('加价','Extra charge'),'',true],['kitchen-combos','gift','套餐','Combos','',setup.combos.some(c=>c.dishId&&comboProblems(c,dishes).length)?L('分组不完整','Incomplete'):'',true]]],
    [L('出品','Kitchen'),[['kitchen-board','flame','出品看板','Kitchen board',''],['kitchen-stations','note','出品站','Stations',L(`${setup.stations.filter(s=>s.on).length} 站启用`,`${setup.stations.filter(s=>s.on).length} active`),miss.length?L(`${miss.length} 道菜没分站`,`${miss.length} unassigned`):''],['kitchen-printing','print','厨房列印','Kitchen printing','',jobs?L(`${jobs} 张没印出来`,`${jobs} not printed`):'']]],
    [L('桌台','Tables'),[['tables','table','桌区与桌台','Areas & tables',L(`${tables.length} 张桌`,`${tables.length} tables`)],['kitchen-qr','qr','桌码','Table QR codes','',plan||(noQr?L(`${noQr} 张没有桌码`,`${noQr} without code`):'')]]],
    [L('点餐与收费','Ordering & charges'),[['policy','edit','点餐设定','Ordering rules',setup.policy.pay==='post'?L('先吃后付','Pay after meal'):L('先付后吃','Pay first')],['fees','cash','费用','Charges','', '',true],['kitchen-hours','clock','营业时间','Opening hours',L('每周时段、公休、特殊日','Weekly hours, closures')],['kitchen-notices','bell','提醒规则','Alerts',''],['kitchen-platforms','receipt','外送平台','Delivery platforms','',plan,true]]]];
  return `${todo.length?todo.map(([text,to,tone])=>banner({text,tone,actionHtml:go(to,L('去处理','Fix'))})).join(''):banner({tone:'ok',text:L('设定都齐了，没有要处理的','All set. Nothing to fix')})}<div class="kitchen-home">${groups.map(([t,rows])=>card({title:t,body:list(rows.map(r=>row(ctx,r)))})).join('')}</div>`;
}
export const homePage=page({id:'home',title:['餐饮设定','Dining setup'],body,states:[['plan','方案不含','Not in plan']]});
export const homeActions={'kitchen-view-tab'(el,ctx){ctx.go('manage',{tab:el.dataset.tab});}};
