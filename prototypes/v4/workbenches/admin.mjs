import {generateSkus,validateSkus,parseOptions} from '../sku.mjs';
import {skuTable,readSkuRows} from '../components/sku-editor.mjs';
import {managementNavigation,productEditor,managementGroups} from '../components/management.mjs?v=3.4.1';
import {button,esc,money} from '../components/ui.mjs';
import {btn,banner} from '../components/index.mjs';
import {parseHash} from '../pages/registry.mjs';
import {manageViews} from '../pages/kitchen/manage-views.mjs';
import {failImage} from '../pages/kitchen/dishes.mjs';
import {current} from '../pages/kitchen/kit.mjs';
import {setup,setupSnapshot,replaceSetup,prepareDishes,isOrderable,markDirty,hooks} from '../pages/kitchen/data.mjs';
export const adminRoutes=['login','register','stores','manage','system'];
const invalid=(field,zh,en=zh)=>Object.assign(Error(zh),{field,en});
/** 弹窗表单的检查；抛出的错误带 field，指出是哪一格。桌、菜单、沽清在 pages/kitchen 各自检查。 */
export function validateEntry(kind,v){
 const text=k=>String(v[k]||'').trim();
 if(kind==='spec'&&!text('name'))throw invalid('name','请输入名称','Enter a name');
 if(kind==='product'){for(const k of ['name','en'])if(!text(k))throw invalid(k,'请填写中英文菜品名','Enter both names');if(!/^\d+(\.\d{1,2})?$/.test(text('price'))||Number(v.price)>99999)throw invalid('price','价格须为0至99999，最多两位小数','Price: 0 to 99999, two decimals at most');if(!Number.isInteger(Number(v.stock))||Number(v.stock)<0)throw invalid('stock','库存须为非负整数','Stock must be a whole number');}
 return true;
}
/** 把菜品放进勾选的供应菜单（只改草稿，发布后点餐页才换）。原本就在里面的不动位置。 */
export function syncProductMenus(menus,productId,ids){for(const m of menus){const on=ids.includes(m.id);if(on&&!m.items.includes(productId))m.items.push(productId);if(!on)m.items=m.items.filter(x=>x!==productId);}}
export function createAdmin({tables,tableAreas,dishes,cats,L,show,dismiss,render,toast,go,onTable,onStore,display,pageCtx,groups=managementGroups}){
 prepareDishes(dishes,cats);hooks.onTable=onTable;
 let openGroups=['store','catalog','kitchen'];let tab='home',systemTab='general',registering=false,selectedStore='nanshan',formKind='',editId='',logged=false;
 const storeList=[{id:'nanshan',name:'南山小馆 · 总店',en:'Nanshan · Main',address:'南山区示例路 18 号',code:'NS001'},{id:'harbour',name:'南山小馆 · 海岸店',en:'Nanshan · Harbour',address:'海岸区示例路 26 号',code:'NS002'}];
 const settings={name:'南山小馆',receipt:'谢谢惠顾，欢迎再次光临',service:5,round:'分',autoPrint:false};
 const snapshots=new Map();const seed=()=>({tables:structuredClone(tables),areas:structuredClone(tableAreas),dishes:structuredClone(dishes),cats:structuredClone(cats),setup:setupSnapshot(),settings:structuredClone(settings)});const initial=seed();
 const value=(v)=>esc(v);const field=(name,label,type='text',val='',extra='')=>`<label class="admin-field"><span>${label}</span><input name="${name}" type="${type}" value="${value(val)}" ${extra} required></label>`;
 const select=(name,label,options,selected='')=>`<label class="admin-field"><span>${label}</span><select name="${name}">${options.map(([v,t])=>`<option value="${value(v)}" ${v===selected?'selected':''}>${value(t)}</option>`).join('')}</select></label>`;
 const title=()=>L('系统管理','System management');
 let shown='';
 /** 换页后让左侧选中的那一项露出来（导航比较长）。 */
 const sidebar=active=>{if(active!==shown){shown=active;setTimeout(()=>document.querySelector('.management-nav [aria-current]')?.scrollIntoView({block:'nearest'}));}return managementNavigation({L,active,open:openGroups,groups});};
 const reveal=id=>{const group=groups.find(g=>g[3].some(x=>x[0]===id));if(group&&!openGroups.includes(group[0]))openGroups.push(group[0]);};
 function table(head,rows){return `<div class="admin-table-scroll"><table class="admin-table"><thead><tr>${head.map(x=>`<th>${x}</th>`).join('')}</tr></thead><tbody>${rows.length?rows.join(''):`<tr><td colspan="${head.length}">${L('暂无记录，请新建','No records. Create one to start.')}</td></tr>`}</tbody></table></div>`;}
 const row=cells=>`<tr>${cells.map(x=>`<td>${x}</td>`).join('')}</tr>`;
 const action=(label,a,id,variant='text')=>button(label,'admin-'+a,variant,`data-id="${value(id)}"`);
 function auth(route){registering=route==='register';return `<main class="auth-workspace"><section class="auth-story"><span class="brand-symbol">N</span><small>RESTAURANT POS / 4.0</small><h1>${L('从开店到每一笔好生意','From opening day to every order')}</h1><p>${L('统一管理桌台、菜单与菜品，让前台操作更从容。','Manage tables, menus and dishes in one workspace.')}</p><div class="auth-steps">01 ${L('登录','Sign in')}　02 ${L('选择门店','Choose store')}　03 ${L('开始营业','Start service')}</div></section><section class="auth-card"><div class="admin-title"><div><small>${L('演示环境 · 不连接真实账号服务','Demo · No live authentication')}</small><h2>${registering?L('注册商户账号','Create merchant account'):L('欢迎回来','Welcome back')}</h2></div></div><form id="admin-auth">${registering?field('merchant',L('商户名称','Merchant name')):''}${field('email',L('演示邮箱','Demo email'),'email','demo@example.com')}${field('password',L('演示密码（勿输入真实密码）','Demo password (do not use a real password)'),'password','', 'minlength="8" autocomplete="off"')}${registering?field('confirm',L('确认密码','Confirm password'),'password','','minlength="8" autocomplete="off"'):''}<p class="admin-inline-error" role="alert"></p><button class="btn primary admin-submit" type="submit">${registering?L('注册并选择门店','Register & choose store'):L('登录并选择门店','Sign in & choose store')}</button></form><div class="admin-between">${button(registering?L('已有账号，去登录','Already registered? Sign in'):L('注册商户账号','Create an account'),'admin-auth-route','text')}${button(L('直接体验','Try demo'),'admin-demo','text')}</div><small>${L('仅验证表单格式，不发送、保存密码或创建真实账号。','Form validation only. Passwords are not saved or sent; no real account is created.')}</small></section></main>`;}
 function stores(){return `<main class="store-workspace"><div class="admin-title"><div><small>${L('工作空间','Workspace')}</small><h1>${L('选择门店','Choose a store')}</h1><p>${L('每家门店拥有独立的演示配置和账单；切店会保留当前会话数据。','Each store has separate demo configuration and orders, retained during this session.')}</p></div>${button(L('退出演示账号','Sign out'),'admin-logout')}</div><div class="store-cards">${storeList.map(st=>`<article><span class="tag">${st.code}</span><h2>${L(st.name,st.en)}</h2><p>${value(st.address)}</p><div class="key-value"><span>${L('权限','Access')}</span><b>${L('管理员 · 演示','Admin · Demo')}</b></div>${button(st.id===selectedStore?L('进入当前门店','Enter current store'):L('进入门店','Enter store'),'admin-enter','primary',`data-id="${st.id}"`)}</article>`).join('')}</div></main>`;}
 const specsTable=()=>table([L('规格组','Option group'),L('选项与加价','Values & surcharge'),L('选择方式','Selection'),L('使用的菜品','Used by')],setup.specs.map(sp=>row([value(L(sp.name,sp.en)),value(sp.values),L('单选 · 必选','Single · Required'),dishes.filter(d=>d.specIds?.includes(sp.id)).length])));
 /** 就地改的页面要的 ctx：优先用外壳的（知道是否离线、有没有账单），没有时用最小的一份。 */
 const small={L,online:true,toast,render,data:{tables,tableAreas,dishes,categories:cats,orders:{}},tableState:t=>t.status};
 const viewCtx=()=>pageCtx?.()||small;
 const frame=(active,eyebrow,name,head,body)=>`<main class="admin-workspace" data-page-root>${sidebar(active)}<section class="admin-panel" data-scroll="panel:${active}"><div class="admin-title"><div><small>${eyebrow}</small><h1>${name}</h1></div>${head?`<div class="page-actions">${head}</div>`:''}</div>${body}</section></main>`;
 const known=id=>id==='specs'||!!manageViews[id];
 /** 打开管理页，地址写成 #manage?tab=…，刷新和返回都能回到同一页。 */
 function openTab(id){tab=id;reveal(id);go('manage');history.replaceState(null,'','#manage?tab='+id);}
 function manage(){
  const want=parseHash(location.hash).params.tab;if(known(want)&&want!==tab){tab=want;reveal(tab);}
  const eyebrow=`${value(storeList.find(st=>st.id===selectedStore)?.code)} · ${title()}`,view=manageViews[tab];
  if(view){const ctx=viewCtx(),body=view.render(ctx);return frame(tab,eyebrow,L(...view.title),view.head(ctx),`<div class="page-body" data-scroll="page:${tab}">${body}</div>`);}
  current.id='specs';current.ro=false;
  return frame('specs',eyebrow,L('规格组','Option groups'),btn({label:L('新增规格组','Add option group'),variant:'primary',icon:'plus',action:'admin-create',data:{kind:'spec'}}),banner({text:L('规格管价格和库存，例如份量、杯型。不加价的用「口味」，要加价的小料用「加料」。','Options control price and stock, such as portion or cup size. Use flavors for free choices and add-ons for paid extras.')})+specsTable());
 }
 function system(){return `<main class="admin-workspace">${sidebar(systemTab)}<section class="admin-panel"><div class="admin-title"><div><small>${L('系统管理 / 系统配置','System management / Configuration')}</small><h1>${L('系统设置','System settings')}</h1></div>${button(L('界面显示设置','Display preferences'),'settings')}</div>${systemTab==='general'?`<form id="admin-system-form" class="admin-form-grid">${field('name',L('门店简称','Store display name'),'text',settings.name)}${field('receipt',L('小票页脚','Receipt footer'),'text',settings.receipt)}<div class="admin-wide admin-hint">${L('营业时段、公休在「营业时间」里设。','Set hours and closures under Opening hours.')}</div><button type="submit" class="btn primary">${L('保存门店设置','Save store settings')}</button></form>`:systemTab==='payments'?`<div class="admin-setting-cards"><article><h3>${L('收款渠道','Payment channels')}</h3><p>${L('现金 · 扫码 · 银行卡 · 储值卡','Cash · QR · Bank card · Stored value')}</p><span class="tag">${L('仅预览，未开通支付','Preview only · Not connected')}</span></article></div>`:table([L('角色','Role'),L('能力','Capabilities')],[row([L('收银员','Cashier'),L('桌台、点餐、结账','Tables, ordering, checkout')]),row([L('店长','Manager'),L('门店配置、菜品、库存','Store configuration, dishes, inventory')]),row([L('管理员（当前演示）','Admin (demo)'),L('全部原型入口；未实现生产权限校验','All prototype pages; production authorization not implemented')])])}</section></main>`;}
 function openForm(kind,id=''){
  formKind=kind;editId=id;
  if(kind==='product'){
   const product=dishes.find(d=>d.id===id);
   show(id?L('编辑菜品','Edit dish'):L('新增菜品','Add dish'),productEditor({product,categories:cats,specs:setup.specs,menus:setup.menus.filter(m=>!m.off),stations:setup.stations.filter(s=>s.on&&s.type!=='pack'),flavors:setup.flavors.filter(f=>!f.off),addons:setup.addons.filter(x=>!x.off),L}),button(L('取消','Cancel'),'dismiss')+`<button class="btn primary" type="submit" form="admin-form">${L('保存菜品','Save dish')}</button>`);
   document.querySelector('#modal').classList.add('product-editor-modal');document.querySelector('#admin-form').dataset.defaultStock=product?.skus?.[0]?.stock??product?.stock??99;return;
  }
  show(L('新增规格组','Add option group'),`<form id="admin-form" class="admin-form-grid" novalidate>${field('name',L('规格组名称','Option group name'))+field('en',L('英文名称','English name'))+field('values',L('选项与加价（元）','Options & surcharge (CNY)'),'text','标准:0,大份:20')}<small class="admin-wide">${L('逗号分隔，如 标准:0,大份:20。菜品选中此组后按选项加价。','Comma separated, e.g. Regular:0,Large:20. Applied to linked dishes.')}</small><p class="admin-inline-error admin-wide" role="alert"></p><button class="btn primary admin-wide" type="submit">${L('保存','Save')}</button></form>`);
 }
 /** 菜品存进共用资料；出品站、口味、加料、菜单的改动记为「待发布」。 */
 function saveProduct(form,f,v){
  if(form.dataset.pendingUpload==='true')throw Error('图片处理中，请稍后保存');
  const old=dishes.find(d=>d.id===editId),ids=f.getAll('specIds'),base=Math.round(Number(v.price)*100),raw=readSkuRows(form),expected=generateSkus(setup.specs,ids,base,Number(v.stock));
  if(expected.length!==raw.length||expected.some((r,i)=>r.key!==raw[i].key))throw Error('请重新选择规格组生成SKU');
  const skus=ids.length?validateSkus(raw):[],stock=skus.length?skus.reduce((n,r)=>n+r.stock,0):Number(v.stock),productId=editId||crypto.randomUUID();
  const data={name:v.name.trim(),en:v.en.trim(),category:v.category,price:skus.length?Math.min(...skus.map(r=>r.price)):base,stock,basePrice:base,spec:ids.length>0||!!v.legacySpec,specId:'',specIds:ids,skus,image:v.imageData||v.image,tags:old?.tags||[],hot:old?.hot??true,timed:old?.timed??false,stationId:v.stationId||'',flavorIds:f.getAll('flavorIds'),addonIds:f.getAll('addonIds'),off:!v.listed,limited:stock>0&&stock<=10};
  const same=(a,b)=>JSON.stringify([...(a||[])].sort())===JSON.stringify([...b].sort());
  if((old?.stationId||'')!==data.stationId)markDirty('stations',`${data.name} 的出品站`,`${data.en} station`);
  if(!same(old?.flavorIds,data.flavorIds)||!same(old?.addonIds,data.addonIds))markDirty('options',`${data.name} 的口味与加料`,`${data.en} flavors & add-ons`);
  if(old)Object.assign(old,data);else dishes.push({id:productId,...data});
  // 停用的菜单不在弹窗里，保持原样
  syncProductMenus(setup.menus.filter(m=>!m.off),productId,f.getAll('menuIds'));
 }
 function saveSpec(v){
  if(setup.specs.some(sp=>sp.name===v.name.trim()))throw invalid('name','规格组名称已存在','This name is taken');
  const pairs=v.values.split(',').map(x=>x.trim().split(':'));if(pairs.some(x=>x.length!==2||!x[0]||!/^\d+(\.\d{1,2})?$/.test(x[1])))throw invalid('values','规格格式应为 名称:加价，逗号分隔','Use name:surcharge, separated by commas');
  parseOptions({values:v.values});setup.specs.push({id:crypto.randomUUID(),name:v.name.trim(),en:v.en.trim(),values:v.values,required:true});
 }
 function submit(e){if(e.target.getAttribute('id')==='admin-auth'){e.preventDefault();const v=Object.fromEntries(new FormData(e.target));if(registering&&v.password!==v.confirm){e.target.querySelector('[role=alert]').textContent=L('两次密码不一致','Passwords do not match');return true;}logged=true;e.target.reset();go('stores');return true;}if(e.target.getAttribute('id')==='admin-system-form'){e.preventDefault();Object.assign(settings,Object.fromEntries(new FormData(e.target)));storeList.find(st=>st.id===selectedStore).name=settings.name;render();toast('门店显示配置已保存（会话）','Store display settings saved for this session');return true;}if(e.target.getAttribute('id')!=='admin-form')return false;e.preventDefault();
  if(current.ro){toast('现在只能看，不能改','View only right now');return true;}
  const form=e.target,f=new FormData(form),v=Object.fromEntries(f),kind=formKind;form.querySelectorAll('[aria-invalid]').forEach(x=>x.removeAttribute('aria-invalid'));
  try{validateEntry(kind,v);kind==='product'?saveProduct(form,f,v):saveSpec(v);dismiss();render();kind==='product'?toast('菜品已保存。菜单、出品站、口味的改动要发布才换上','Dish saved. Publish to apply menu, station and flavor changes'):toast('规格组已保存','Option group saved');}
  catch(err){form.querySelector('[role=alert]').textContent=L(err.message,err.en||err.message);const bad=err.field&&form.elements[err.field];if(bad){bad.setAttribute('aria-invalid','true');bad.focus();}}
  return true;}
 function click(target){const a=target.dataset.action,id=target.dataset.id;if(!a?.startsWith('admin-'))return false;switch(a){case'admin-group':{const key=target.dataset.group;openGroups=openGroups.includes(key)?openGroups.filter(x=>x!==key):[...openGroups,key];render();break;}case'admin-tab':openTab(id);break;case'admin-system-tab':systemTab=id;reveal(id);go('system');break;case'admin-create':openForm(target.dataset.kind);break;case'admin-edit-product':openForm('product',id);break;case'admin-auth-route':go(registering?'login':'register');break;case'admin-demo':logged=true;go('stores');break;case'admin-login':go('login');break;case'admin-logout':logged=false;go('login');break;case'admin-stores':go('stores');break;case'admin-system':reveal(systemTab);go('system');break;case'admin-manage':openTab(tab);break;case'admin-enter':if(id!==selectedStore){snapshots.set(selectedStore,seed());const target=snapshots.get(id)||structuredClone(initial);tables.splice(0,tables.length,...target.tables);tableAreas.splice(0,tableAreas.length,...target.areas);dishes.splice(0,dishes.length,...target.dishes);cats.splice(0,cats.length,...target.cats);replaceSetup(target.setup);Object.assign(settings,target.settings);onStore(id);selectedStore=id;}go('tables');break;}
 return true;}
 function input(e){const t=e.target,form=t.closest('.product-editor');if(!form)return;
  t.removeAttribute('aria-invalid');
  // 演示「图片失败」：选了图也当作上传不成功，原来的图和其他资料都保留
  if(t.name==='imageFile'&&failImage.on&&form.id==='admin-form'){t.value='';const p=form.querySelector('[data-media-status]');p.textContent=L('图片没传上去，请再选一次。菜品可以先保存，图片之后再补。','Upload failed. Choose it again, or save the dish now and add the image later.');p.setAttribute('role','alert');return;}
  if(t.matches('[data-sku-price],[data-sku-stock]')){t.dataset.manual='true';if(t.matches('[data-sku-stock]'))form.querySelector('[name="stock"]').value=readSkuRows(form).reduce((n,r)=>n+(Number.isFinite(r.stock)?r.stock:0),0);return;}if(t.name==='stock'&&!form.querySelector('[name="specIds"]:checked'))form.dataset.defaultStock=t.value;if(t.name==='price'&&form.querySelector('[name="specIds"]:checked'))change(e);}
 function change(e){const form=e.target.closest('#admin-form,#gallery-product-form');if(!form)return false;const t=e.target;if(t.matches('[data-sku-price],[data-sku-stock]'))return true;if(!t.matches('[name="specIds"],[name="price"],[name="stock"],[data-sku-price],[data-sku-stock]'))return false;try{const ids=[...form.querySelectorAll('[name="specIds"]:checked')].map(x=>x.value),customGroups=form.id==='gallery-product-form'?[{id:'size',values:'标准:0,大份:20'},{id:'temperature',values:'冷:0,热:0'}]:setup.specs;if((t.name==='stock'&&!ids.length)||!form.dataset.defaultStock)form.dataset.defaultStock=form.querySelector('[name="stock"]').value;const previous=readSkuRows(form).map(r=>({...r,price:r.manualPrice?r.price:undefined,stock:r.manualStock?r.stock:undefined})),base=Math.round(Number(form.querySelector('[name="price"]').value)*100),stock=Number(form.dataset.defaultStock),rows=generateSkus(customGroups,ids,base,stock,previous);form.querySelector('[data-sku-editor]').innerHTML=skuTable(rows,L);const field=form.querySelector('[name="stock"]');field.readOnly=!!rows.length;field.value=rows.length?rows.reduce((n,r)=>n+r.stock,0):stock;form.querySelector('[role="alert"]').textContent='';}catch(err){form.querySelector('[role="alert"]').textContent=err.message;}return true;}
 return {sidebar,reveal,input,change,receiptFooter:()=>settings.receipt,render:route=>route==='login'||route==='register'?auth(route):route==='stores'?stores():route==='system'?system():manage(),click,submit,storeName:()=>L(storeList.find(st=>st.id===selectedStore).name,storeList.find(st=>st.id===selectedStore).en),specFor:d=>setup.specs.find(sp=>sp.id===d.specId),
  /** 点餐页用：这道菜能不能点；要问的口味（不加价）和能加的料（加价）。 */
  available:d=>isOrderable(d),optionsFor:d=>({flavors:setup.flavors.filter(f=>!f.off&&d.flavorIds?.includes(f.id)),addons:setup.addons.filter(x=>!x.off&&d.addonIds?.includes(x.id))})};
}
