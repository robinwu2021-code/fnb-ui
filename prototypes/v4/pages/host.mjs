// 页面外壳：把注册的页面画进现有框架，并转发点击、输入和表单。由 workbenches/order.mjs 调用，页面会话不用改这里。
import {btn,iconButton,stateView} from '../components/base.mjs';
import {escapeText as esc} from '../components/controls.mjs';
import {parseHash,toHash} from './registry.mjs';

/** 三个目录的样式插在 pocket.css 之前，组件风格仍能覆盖。 */
export function installPageStyles(registry,doc=document){
  const last=doc.querySelector('[data-last-style]');
  for(const mod of registry.modules)for(const file of mod.css||[]){const link=doc.createElement('link');link.rel='stylesheet';link.href=new URL(`./${mod.id}/${file}`,import.meta.url).href;link.dataset.page=mod.id;last?last.before(link):doc.head.append(link);}
}
/**
 * base：外壳给页面用的能力（L、render、toast、show、drawer、confirm…），原样放进 ctx。
 * sidebar(route)：系统管理左侧导航的 HTML；onEnter(route)：换页时调用一次。
 */
export function createPageHost({registry,base,sidebar,onEnter=()=>{}}){
  let current='',params={};
  const L=base.L;
  const ctx=Object.create(null,{...Object.getOwnPropertyDescriptors(base),
    params:{enumerable:true,get:()=>params},route:{enumerable:true,get:()=>current},
    go:{enumerable:true,value:go},entries:{enumerable:true,value:entryButtons},
    store:{enumerable:true,value:null,writable:true}});
  /** 本机存储：键自动加 pos-v4-<目录>- 前缀；坏数据和写入失败都不抛错。 */
  const storeFor=id=>({
    get(key,fallback=null){try{const v=localStorage.getItem(`pos-v4-${id}-${key}`);return v==null?fallback:JSON.parse(v);}catch{return fallback;}},
    set(key,value){try{localStorage.setItem(`pos-v4-${id}-${key}`,JSON.stringify(value));return true;}catch{return false;}},
    remove(key){try{localStorage.removeItem(`pos-v4-${id}-${key}`);}catch{}}
  });
  const stores=new Map();
  const ctxFor=name=>{const id=registry.owner(name);if(!stores.has(id))stores.set(id,storeFor(id));const own=Object.create(ctx);own.store=stores.get(id);return own;};
  function go(route,next={}){base.openRoute(toHash(route,next));}
  function report(error,name){console.error(`[pages] ${name}`,error);base.toast('页面出错了，详情看控制台','Page error. See console');}
  /** 处理函数的参数顺序统一：值（按钮、输入值或表单对象）、ctx、元素。 */
  async function run(name,fn,value,el){try{await fn(value,ctxFor(name),el);}catch(error){report(error,name);}return true;}

  /** 某个位置的入口按钮；params 会带到目标页（例如 {table:'A03'}）。没有入口时返回空字符串。 */
  function entryButtons(place,next={},{variant='',size='md'}={}){
    return registry.entries(place).filter(e=>!e.when||e.when(next,ctxFor(e.route))).map(e=>btn({label:L(...e.label),action:'page-open',variant,size,data:{route:e.route,params:Object.keys(next).length?JSON.stringify(next):null}})).join('');
  }
  /** 每次重画前调用：换页时先 leave 旧页，再 enter 新页。 */
  function sync(hash){
    const next=parseHash(hash),route=registry.owner(next.route)?next.route:'';
    params=route?next.params:{};
    if(route===current)return;
    const old=registry.page(current),page=registry.page(route),before=current;current=route;
    try{old?.leave?.(ctxFor(before));}catch(error){report(error,before);}
    if(route)onEnter(route);
    try{page?.enter?.(ctxFor(route));}catch(error){report(error,route);}
  }
  function render(route){
    const page=registry.page(route);let body,head='';
    if(!page)body=stateView({kind:'error',title:L('页面打不开','Page unavailable'),text:L('地址不对，或这个页面没有加载成功。','The address is wrong or the page failed to load.'),actionsHtml:btn({label:L('返回系统管理','Back to management'),action:'admin-manage',variant:'primary'})});
    else try{const own=ctxFor(route);head=page.head?.(own)||'';body=page.render(own);}catch(error){console.error(`[pages] ${route}`,error);body=stateView({kind:'error',title:L('这个页面出错了','This page hit an error'),text:String(error.message||error)});}
    const mod=registry.modules.find(m=>m.id===page?.moduleId),title=page?L(...page.title):L('页面','Page'),group=mod?L(...mod.title):'';
    const inner=`<div class="page-body ${esc(route)} ${page?.fill?'fill':''}" data-scroll="page:${esc(route)}">${body}</div>`;
    if(page?.shell==='full')return `<main class="page-full" data-page-root><header class="page-head">${page.back?iconButton({icon:'back',label:L('返回','Back'),action:'page-back'}):''}<div><small>${esc(group)}</small><h1>${esc(title)}</h1></div>${head?`<div class="page-actions">${head}</div>`:''}</header>${inner}</main>`;
    return `<main class="admin-workspace" data-page-root>${sidebar(route)}<section class="admin-panel" data-scroll="panel:${esc(route)}"><div class="admin-title"><div><small>${esc(group)}</small><h1>${esc(title)}</h1></div>${head?`<div class="page-actions">${head}</div>`:''}</div>${inner}</section></main>`;
  }
  /** 点击：处理了返回 true。 */
  function click(target){
    const name=target.dataset.action;
    if(name==='page-open'){go(target.dataset.route||target.dataset.id,target.dataset.params?JSON.parse(target.dataset.params):{});return true;}
    if(name==='page-back'){base.openRoute(registry.page(current)?.back||'manage');return true;}
    const fn=registry.handler('actions',name);if(fn){run(name,fn,target);return true;}
    if(registry.owner(name)){console.warn(`[pages] 没有处理函数：${name}`);return true;}
    return false;
  }
  /** 带 data-input 的控件：勾选传 true/false，其余传字串；中文输入法选字期间不触发。 */
  function input(e){
    const el=e.target.closest?.('[data-input]');if(!el||e.isComposing)return false;
    const fn=registry.handler('inputs',el.dataset.input);if(!fn)return false;
    run(el.dataset.input,fn,el.type==='checkbox'?el.checked:el.value,el);return true;
  }
  /** 带 data-form 的表单：自动取消默认提交，把字段打包成对象；name 以 [] 结尾的一定是数组（键去掉 []）。 */
  function submit(e){
    const name=e.target.dataset?.form,fn=name&&registry.handler('forms',name);if(!fn)return false;
    e.preventDefault();const f=new FormData(e.target),values={};
    for(const key of new Set(f.keys())){if(key.endsWith('[]'))values[key.slice(0,-2)]=f.getAll(key);else values[key]=f.get(key);}
    run(name,fn,values,e.target);return true;
  }
  const highlight=route=>{const page=registry.page(route);return page?.shell==='full'&&['tables','order'].includes(page.back)?page.back:'manage';};
  return {sync,render,click,input,submit,entries:entryButtons,highlight,ctx,owns:route=>!!registry.owner(route),title:route=>{const p=registry.page(route);return p?L(...p.title):'';}};
}
