// B8 口味（#manage?tab=flavors，不加价）、B9 加料（加价）、B10 套餐。规格（价格和库存）在「规格」页和菜品编辑里。
import {btn,iconButton,tag,banner,card,list,listRow,stateView,field,formGrid,money,toFen,fenToInput,esc,segmentedControl,comboLines} from '../../components/index.mjs';
import {setup,markDirty,comboProblems,comboPrice} from './data.mjs';
import {page,nameOf,dishOf,form,formFoot,fail,checks,switchRow,future,uid} from './kit.mjs';

const dishItems=ctx=>ctx.data.dishes.filter(d=>d.category!=='套餐').map(d=>[d.id,nameOf(ctx,d)]);
const usedBy=(ctx,key,id)=>ctx.data.dishes.filter(d=>d[key].includes(id));
const assign=(ctx,key,id,ids)=>{for(const d of ctx.data.dishes){const on=ids.includes(d.id);if(on&&!d[key].includes(id))d[key].push(id);if(!on)d[key]=d[key].filter(x=>x!==id);}};
const sel={flavor:'f1',addon:'a1',combo:'c1'};
const pickCur=(arr,key)=>arr.find(x=>x.id===sel[key])||arr[0];
const twoPane=(left,right)=>`<div class="kitchen-menus"><section>${left}</section><section class="kitchen-detail">${right}</section></div>`;
const inUseText=(ctx,ds)=>ds.map(d=>nameOf(ctx,d)).join(ctx.L('、',', '));

// —— 口味 ——
let draft=null;                                             // 正在编辑的选项（抽屉里增删排序用）
const flavorRule=({L},f)=>(f.must?L('必选','Required'):L('可不选','Optional'))+' · '+(f.max===1?L('单选','Single'):L(`最多选 ${f.max} 个`,`Up to ${f.max}`));
function flavors(ctx,{empty}){
  const {L}=ctx;
  if(empty||!setup.flavors.length)return stateView({title:L('还没有口味','No flavors yet'),text:L('口味不加价，例如辣度、忌口。要加价的请用「加料」。','Flavors are free, such as spice level. Use add-ons for extra charges.'),actionsHtml:btn({label:L('新增口味','Add flavor'),variant:'primary',action:'kitchen-flavor-edit'})});
  const f=pickCur(setup.flavors,'flavor'),uses=usedBy(ctx,'flavorIds',f.id);
  return banner({text:L('口味不加价。大份小份请用「规格」，加蛋这类要加钱的请用「加料」。','Flavors are free. Use sizes for portions and add-ons for paid extras.')})+twoPane(list(setup.flavors.map(x=>listRow({title:nameOf(ctx,x),tags:x.off?tag(L('已停用','Disabled')):x.must?tag(L('必选','Required'),'info'):'',sub:x.options.map(o=>L(...o)).join(L('、',', ')),action:'kitchen-view-flavor',data:{id:x.id},selected:x.id===f.id}))),
    `<div class="kitchen-h-row"><h2>${esc(nameOf(ctx,f))}</h2>${btn({label:L('编辑','Edit'),size:'sm',action:'kitchen-flavor-edit',data:{id:f.id}})}${btn({label:f.off?L('启用','Enable'):L('停用','Disable'),size:'sm',action:'kitchen-flavor-off',data:{id:f.id}})}${btn({label:L('删除','Delete'),size:'sm',variant:'danger',action:'kitchen-flavor-del',data:{id:f.id}})}</div><p class="kitchen-note">${flavorRule(ctx,f)}</p>${list(f.options.map((o,i)=>listRow({title:L(...o),tags:i===f.def?tag(L('预设','Default'),'ok'):''})))}<h3 class="kitchen-h">${L('用在这些菜','Used by')} · ${uses.length}</h3><p class="kitchen-note">${esc(inUseText(ctx,uses)||L('还没有菜使用','Not used yet'))}</p>`);
}
function flavorDrawer(ctx){
  const {L}=ctx,f=draft;
  ctx.drawer({title:f.id?L('编辑口味','Edit flavor'):L('新增口味','Add flavor'),width:460,footer:formFoot(ctx),body:form('kitchen-flavor',formGrid(field({label:L('名称','Name'),name:'name',value:f.name,placeholder:L('例如 辣度','e.g. Spice level'),required:true})+field({label:L('英文名称','English name'),name:'en',value:f.en}))+switchRow({name:'must',label:L('顾客一定要选','Guest must choose'),checked:f.must})+field({label:L('最多选几个','Maximum choices'),name:'max',type:'number',value:f.max,attrs:'min="1" step="1"',hint:L('填 1 就是单选','1 means single choice')})
    +`<h3 class="kitchen-h">${L('选项','Options')}</h3>${f.options.length?list(f.options.map((o,i)=>listRow({title:L(...o),tags:i===f.def?tag(L('预设','Default'),'ok'):'',trail:(i===f.def?'':btn({label:L('设为预设','Set default'),size:'sm',variant:'text',action:'kitchen-flavor-opt',data:{do:'def',i}}))+iconButton({icon:'trash',label:L('删除选项','Remove')+' · '+L(...o),action:'kitchen-flavor-opt',data:{do:'del',i}})}))):`<p class="kitchen-note">${L('还没有选项','No options yet')}</p>`}<div class="kitchen-add">${field({label:L('新选项','New option'),name:'opt',id:'kitchen-opt',placeholder:L('例如 微辣','e.g. Mild')})}${btn({label:L('加入','Add'),action:'kitchen-flavor-opt',data:{do:'add'}})}</div>`
    +checks({name:'use',label:L('哪些菜要选','Dishes'),values:f.use,items:dishItems(ctx)}))});
}
const keepDraft=()=>{const el=document.querySelector('#kitchen-form'),v=new FormData(el);Object.assign(draft,{name:v.get('name'),en:v.get('en'),must:!!v.get('must'),max:v.get('max'),use:v.getAll('use[]')});return v;};

// —— 加料 ——
function addons(ctx,{empty}){
  const {L}=ctx,note=future(ctx);
  if(empty||!setup.addons.length)return note+stateView({title:L('还没有加料','No add-ons yet'),text:L('加料要加价，例如加蛋、加芝士。','Add-ons cost extra, such as an egg or cheese.'),actionsHtml:btn({label:L('新增加料','Add add-on'),variant:'primary',action:'kitchen-addon-edit'})});
  return note+(setup.policy.pay==='pre'?banner({text:L('先付后吃目前不能点要加价的加料','Paid add-ons are not available with pay-first yet')}):'')+list(setup.addons.map(a=>{const u=usedBy(ctx,'addonIds',a.id);return listRow({title:nameOf(ctx,a),tags:a.off?tag(L('已停用','Disabled')):'',sub:inUseText(ctx,u)||L('还没有菜使用','Not used yet'),value:'+'+money(a.price),trail:btn({label:L('编辑','Edit'),size:'sm',action:'kitchen-addon-edit',data:{id:a.id}})+btn({label:a.off?L('启用','Enable'):L('停用','Disable'),size:'sm',action:'kitchen-addon-off',data:{id:a.id}})});}));
}

// —— 套餐 ——
const comboGroups=(ctx,c)=>c.groups.map(g=>({name:g.name,en:g.en,min:g.pick,max:g.pick,items:g.items.map(([id,extra])=>{const d=dishOf(ctx,id);return d?{name:d.name+(d.off?'（已下架）':''),en:d.en+(d.off?' (delisted)':''),qty:1,extra}:null;}).filter(Boolean)}));
function combos(ctx,{state,empty}){
  const {L}=ctx,note=future(ctx),dishes=ctx.data.dishes;
  if(empty||!setup.combos.length)return note+stateView({title:L('还没有套餐','No combos yet'),text:L('选一道菜做成套餐，再加分组。','Turn a dish into a combo, then add groups.'),actionsHtml:btn({label:L('新增套餐','Add combo'),variant:'primary',action:'kitchen-combo-edit'})});
  const c=pickCur(setup.combos,'combo'),bad=comboProblems(c,dishes);if(state==='off')bad.push([`「${c.groups[0]?.name||''}」里有菜已下架（演示）`,`"${c.groups[0]?.en||''}" contains a delisted dish (demo)`]);
  const right=`<div class="kitchen-h-row"><h2>${esc(nameOf(ctx,c))}</h2>${btn({label:L('名称与价格','Name & price'),size:'sm',action:'kitchen-combo-edit',data:{id:c.id}})}${btn({label:L('删除','Delete'),size:'sm',variant:'danger',action:'kitchen-combo-del',data:{id:c.id}})}</div>${bad.map(x=>banner({tone:'warn',text:L(...x)})).join('')}<p class="kitchen-note">${c.mode==='fixed'?L('固定价','Fixed price'):L('按菜加总','Sum of dishes')} · ${c.mode==='sum'?L('最低 ','from '):''}${money(comboPrice(c,dishes))}</p>
  ${c.groups.map(g=>`<div class="kitchen-combo-group">${comboLines({L,groups:comboGroups(ctx,{groups:[g]})})}${btn({label:L('改这一组','Edit group'),size:'sm',action:'kitchen-combo-group',data:{id:g.id}})}</div>`).join('')||`<p class="kitchen-none">${L('至少要有一组，例如主食、饮料','Add at least one group, such as mains or drinks')}</p>`}${btn({label:L('新增一组','Add group'),icon:'plus',action:'kitchen-combo-group'})}<p class="kitchen-note">${L('改完要到「发布菜单」发布才会换上。','Publish the menu to apply changes.')}</p>`;
  return note+twoPane(list(setup.combos.map(x=>{const n=comboProblems(x,dishes).length;return listRow({title:nameOf(ctx,x),tags:n?tag(L('不完整','Incomplete'),'warn'):'',sub:x.groups.map(g=>nameOf(ctx,g)).join(L('、',', ')),value:money(comboPrice(x,dishes)),action:'kitchen-view-combo',data:{id:x.id},selected:x.id===c.id});})),right);
}
export const optionPages=[
  page({id:'kitchen-addons',title:['加料','Add-ons'],body:addons,head:({L})=>btn({label:L('新增加料','Add add-on'),variant:'primary',icon:'plus',action:'kitchen-addon-edit'})}),
  page({id:'kitchen-combos',title:['套餐','Combos'],body:combos,states:[['off','菜已下架','Delisted dish']],head:({L})=>btn({label:L('新增套餐','Add combo'),variant:'primary',icon:'plus',action:'kitchen-combo-edit'})})];
export const flavorsPage=page({id:'flavors',title:['口味','Flavors'],body:flavors,head:({L})=>btn({label:L('新增口味','Add flavor'),variant:'primary',icon:'plus',action:'kitchen-flavor-edit'})});

const dirtyOpt=(what,x)=>markDirty('options',`${what}：${x.name}`,`${x.en||x.name}`),dirtyCombo=c=>markDirty('combos',c.name,c.en||c.name);
const curCombo=()=>pickCur(setup.combos,'combo');
export const optionActions={
  'kitchen-view-flavor'(el,ctx){sel.flavor=el.dataset.id;ctx.render();},
  'kitchen-view-combo'(el,ctx){sel.combo=el.dataset.id;ctx.render();},
  'kitchen-flavor-edit'(el,ctx){const f=setup.flavors.find(x=>x.id===el.dataset.id);draft=f?{...structuredClone(f),use:usedBy(ctx,'flavorIds',f.id).map(d=>d.id)}:{id:'',name:'',en:'',must:false,max:1,off:false,options:[],def:-1,use:[]};flavorDrawer(ctx);},
  'kitchen-flavor-opt'(el,ctx){
    const v=keepDraft(),{do:what,i}=el.dataset,n=Number(i);
    if(what==='add'){const t=v.get('opt').trim();if(!t)return ctx.toast('先填选项名称','Enter an option name');if(draft.options.some(o=>o[0]===t))return ctx.toast('选项不能重名','Option already exists');draft.options.push([t,t]);}
    if(what==='del'){draft.options.splice(n,1);draft.def=draft.def===n?-1:draft.def>n?draft.def-1:draft.def;}
    if(what==='def')draft.def=n;
    flavorDrawer(ctx);if(what==='add')document.querySelector('#kitchen-opt')?.focus();
  },
  'kitchen-flavor-off'(el,ctx){const f=setup.flavors.find(x=>x.id===el.dataset.id);f.off=!f.off;dirtyOpt('口味',f);ctx.render();ctx.toast('已保存，发布后换上','Saved. Publish to apply');},
  async 'kitchen-flavor-del'(el,ctx){const {L}=ctx,f=setup.flavors.find(x=>x.id===el.dataset.id),u=usedBy(ctx,'flavorIds',f.id);if(u.length){ctx.toast(`还有 ${u.length} 道菜在用，不能删。可以先停用`,`Used by ${u.length} dishes. Disable it instead`);return;}if(!await ctx.confirm({title:L(`删除「${f.name}」？`,`Delete "${f.en||f.name}"?`),ok:L('删除','Delete'),danger:true}))return;setup.flavors.splice(setup.flavors.indexOf(f),1);dirtyOpt('删除口味',f);ctx.render();},
  'kitchen-addon-edit'(el,ctx){const {L}=ctx,a=setup.addons.find(x=>x.id===el.dataset.id);ctx.drawer({title:a?L('编辑加料','Edit add-on'):L('新增加料','Add add-on'),footer:formFoot(ctx),body:form('kitchen-addon',formGrid(field({label:L('名称','Name'),name:'name',value:a?.name||'',placeholder:L('例如 加蛋','e.g. Extra egg'),required:true})+field({label:L('英文名称','English name'),name:'en',value:a?.en||''}))+field({label:L('加价','Extra charge'),name:'price',type:'text',value:a?fenToInput(a.price):'',unit:L('元','CNY'),required:true,attrs:'inputmode="decimal"'})+checks({name:'use',label:L('哪些菜可以加','Dishes'),values:a?usedBy(ctx,'addonIds',a.id).map(d=>d.id):[],items:dishItems(ctx)}),`data-id="${a?.id||''}"`)});},
  'kitchen-addon-off'(el,ctx){const a=setup.addons.find(x=>x.id===el.dataset.id);a.off=!a.off;dirtyOpt('加料',a);ctx.render();},
  'kitchen-combo-edit'(el,ctx){const {L}=ctx,c=setup.combos.find(x=>x.id===el.dataset.id);ctx.drawer({title:c?L('名称与价格','Name & price'):L('新增套餐','Add combo'),footer:formFoot(ctx),body:form('kitchen-combo',field({label:L('名称','Name'),name:'name',value:c?.name||'',required:true})+field({label:L('英文名称','English name'),name:'en',value:c?.en||''})+field({label:L('价格怎么算','Pricing'),name:'mode',type:'select',value:c?.mode||'fixed',options:[['fixed',L('固定价，换菜另外补差价','Fixed, plus upgrade charges')],['sum',L('按选的菜加总','Sum of chosen dishes')]]})+field({label:L('固定价','Fixed price'),name:'price',type:'text',value:c?.price?fenToInput(c.price):'',unit:L('元','CNY'),attrs:'inputmode="decimal"',hint:L('选「加总」时不用填','Not needed for sum pricing')}),`data-id="${c?.id||''}"`)});},
  async 'kitchen-combo-del'(el,ctx){const {L}=ctx,c=setup.combos.find(x=>x.id===el.dataset.id);if(c.dishId){ctx.toast('这个套餐还是在卖的菜品，先到「菜品」下架','This combo is a live dish. Delist it first');if(!dishOf(ctx,c.dishId)?.off)return;}if(!await ctx.confirm({title:L(`删除「${c.name}」？`,`Delete "${c.en||c.name}"?`),ok:L('删除','Delete'),danger:true}))return;setup.combos.splice(setup.combos.indexOf(c),1);dirtyCombo(c);ctx.render();},
  'kitchen-combo-group'(el,ctx){
    const {L}=ctx,g=curCombo().groups.find(x=>x.id===el.dataset.id),has=new Map(g?.items||[]);
    ctx.drawer({title:g?L('改这一组','Edit group'):L('新增一组','Add group'),width:480,footer:(g?btn({label:L('删除这一组','Delete group'),variant:'danger',action:'kitchen-combo-group-del',data:{id:g.id}}):'')+formFoot(ctx),
      body:form('kitchen-combo-group',formGrid(field({label:L('名称','Name'),name:'name',value:g?.name||'',placeholder:L('例如 主食、饮料','e.g. Mains, drinks'),required:true})+field({label:L('英文名称','English name'),name:'en',value:g?.en||''}))+field({label:L('要选几道','How many to pick'),name:'pick',type:'number',value:g?.pick||1,attrs:'min="1" max="20" step="1"'})
        +`<fieldset class="kitchen-checks"><legend>${L('有哪些菜可以选 · 选它要补多少（元）','Choices · upgrade charge (CNY)')}</legend>${dishItems(ctx).map(([id,t])=>`<div class="kitchen-choice"><label><input type="checkbox" name="items[]" value="${esc(id)}" ${has.has(id)?'checked':''}><span>${esc(t)}</span></label><input class="kitchen-extra" type="text" inputmode="decimal" name="x_${esc(id)}" value="${has.get(id)?fenToInput(has.get(id)):''}" placeholder="0" aria-label="${esc(t)} ${L('补差价','upgrade charge')}"></div>`).join('')}</fieldset>`,`data-id="${g?.id||''}"`)});
  },
  async 'kitchen-combo-group-del'(el,ctx){const c=curCombo();if(!await ctx.confirm({title:ctx.L('删除这一组？','Delete this group?'),ok:ctx.L('删除','Delete'),danger:true}))return;c.groups=c.groups.filter(g=>g.id!==el.dataset.id);dirtyCombo(c);ctx.closeDrawer();ctx.render();}
};
export const optionForms={
  'kitchen-flavor'(v,ctx,el){
    keepDraft();const f=draft,name=f.name.trim(),max=Number(f.max);
    if(!name)return fail(el,ctx,'请填名称','Enter a name');if(setup.flavors.some(x=>x.id!==f.id&&x.name===name))return fail(el,ctx,`已经有「${name}」了`,'This name is taken');
    if(!f.options.length)return fail(el,ctx,'至少加一个选项','Add at least one option');if(!Number.isInteger(max)||max<1||max>f.options.length)return fail(el,ctx,'最多选几个不能超过选项的数量','Maximum cannot exceed the number of options');
    const id=f.id||uid(),next={id,name,en:f.en.trim(),must:f.must,max,off:f.off,options:f.options,def:f.def},old=setup.flavors.find(x=>x.id===id);
    old?Object.assign(old,next):setup.flavors.push(next);assign(ctx,'flavorIds',id,f.use);sel.flavor=id;dirtyOpt('口味',next);ctx.closeDrawer();ctx.render();ctx.toast('已保存，发布后换上','Saved. Publish to apply');
  },
  'kitchen-addon'(v,ctx,el){const name=v.name.trim(),price=toFen(v.price),id=el.dataset.id||uid();if(!name)return fail(el,ctx,'请填名称','Enter a name');if(setup.addons.some(x=>x.id!==id&&x.name===name))return fail(el,ctx,`已经有「${name}」了`,'This name is taken');if(!price)return fail(el,ctx,'请填加价，要大于 0，最多两位小数。不加价的请用「口味」','Enter a charge above 0. Use flavors for free options');
    const old=setup.addons.find(x=>x.id===id),next={id,name,en:v.en.trim(),price,off:old?.off||false};old?Object.assign(old,next):setup.addons.push(next);assign(ctx,'addonIds',id,v.use||[]);dirtyOpt('加料',next);ctx.closeDrawer();ctx.render();ctx.toast('已保存，发布后换上','Saved. Publish to apply');},
  'kitchen-combo'(v,ctx,el){const name=v.name.trim(),price=toFen(v.price),id=el.dataset.id||uid(),old=setup.combos.find(x=>x.id===id);if(!name)return fail(el,ctx,'请填名称','Enter a name');if(setup.combos.some(x=>x.id!==id&&x.name===name))return fail(el,ctx,`已经有「${name}」了`,'This name is taken');if(v.mode==='fixed'&&!price)return fail(el,ctx,'请填固定价，最多两位小数','Enter a fixed price');
    const next={name,en:v.en.trim(),mode:v.mode,price:price||0};old?Object.assign(old,next):setup.combos.push({id,dishId:'',groups:[],...next});sel.combo=id;dirtyCombo(next);ctx.closeDrawer();ctx.render();},
  'kitchen-combo-group'(v,ctx,el){const c=curCombo(),name=v.name.trim(),pick=Number(v.pick),ids=v.items||[],extra=ids.map(id=>v['x_'+id].trim()===''?0:toFen(v['x_'+id]));if(!name)return fail(el,ctx,'请填名称','Enter a name');if(!Number.isInteger(pick)||pick<1)return fail(el,ctx,'要选几道要填正整数','Enter a whole number');if(ids.length<pick)return fail(el,ctx,`这一组要选 ${pick} 道，至少勾 ${pick} 道菜`,`Tick at least ${pick} dishes`);if(extra.some(x=>x==null))return fail(el,ctx,'补差价要填 0 以上的金额，最多两位小数','Charges must be 0 or more');
    const id=el.dataset.id||uid(),next={id,name,en:v.en.trim(),pick,items:ids.map((x,i)=>[x,extra[i]])},old=c.groups.find(g=>g.id===id);old?Object.assign(old,next):c.groups.push(next);dirtyCombo(c);ctx.closeDrawer();ctx.render();}
};
