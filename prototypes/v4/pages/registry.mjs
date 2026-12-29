// 页面注册：三个目录各自导出页面，这里统一加载、检查。约定见 README.md。
export const moduleIds=['front','kitchen','cashier'];
/** 入口可以放的位置；都是现有页面里已有的地方，不新增常驻导航栏。 */
export const entryPlaces=['manage','order-more','table-more','checkout-more','printer','messages','shift'];
const isPair=x=>Array.isArray(x)&&x.length===2&&x.every(t=>typeof t==='string'&&t.trim());
const entriesOf=page=>page.entry==null?[]:[].concat(page.entry);

/** 检查一个目录导出的内容，返回问题列表（空数组 = 合格）。 */
export function checkModule(mod,id){
  if(!mod||typeof mod!=='object')return [`${id}: index.mjs 没有 default 导出`];
  const bad=[],named=(kind,map,where)=>{for(const [key,fn] of Object.entries(map||{})){if(!key.startsWith(id+'-'))bad.push(`${where}: ${kind}「${key}」要以 ${id}- 开头`);if(typeof fn!=='function')bad.push(`${where}: ${kind}「${key}」不是函数`);}};
  if(mod.id!==id)bad.push(`${id}: id 应为 '${id}'`);
  if(!isPair(mod.title))bad.push(`${id}: title 要写 [中, 英]`);
  if(!Array.isArray(mod.pages))return [...bad,`${id}: pages 不是数组`];
  for(const kind of ['actions','inputs','forms'])named(kind,mod[kind],id);
  const seen=new Set();
  for(const page of mod.pages){
    const where=`${id}/${page?.route}`;
    if(!new RegExp(`^${id}-[a-z0-9]+(-[a-z0-9]+)*$`).test(page?.route||'')){bad.push(`${where}: 路由要写成 ${id}-xxx（小写、短横线）`);continue;}
    if(seen.has(page.route))bad.push(`${where}: 路由重复`);seen.add(page.route);
    if(!isPair(page.title))bad.push(`${where}: title 要写 [中, 英]`);
    if(typeof page.render!=='function')bad.push(`${where}: 缺 render`);
    if(page.shell&&!['manage','full'].includes(page.shell))bad.push(`${where}: shell 只能是 manage 或 full`);
    for(const kind of ['actions','inputs','forms'])named(kind,page[kind],where);
    for(const e of entriesOf(page)){
      if(!entryPlaces.includes(e.place))bad.push(`${where}: 入口位置「${e.place}」不存在`);
      if(e.label&&!isPair(e.label))bad.push(`${where}: 入口 label 要写 [中, 英]`);
    }
  }
  return bad;
}

/** mods：[{id, mod?, error?}]。一个目录出错只停用它自己，其他目录照常。 */
export function createRegistry(mods){
  const modules=new Map(),pages=new Map(),problems=[];
  for(const {id,mod,error} of mods){
    const bad=error?[`${id}: ${error.message||error}`]:checkModule(mod,id);
    if(bad.length){problems.push(...bad);continue;}
    modules.set(id,mod);
    for(const page of mod.pages)pages.set(page.route,{shell:'manage',back:page.shell==='full'?'manage':'',...page,moduleId:id});
  }
  const owner=name=>moduleIds.find(id=>String(name).startsWith(id+'-'))||'';
  const handler=(kind,name)=>{const mod=modules.get(owner(name));if(!mod)return null;return mod[kind]?.[name]||mod.pages.find(p=>p[kind]?.[name])?.[kind][name]||null;};
  return {
    problems,modules:[...modules.values()],pages:[...pages.values()],
    page:route=>pages.get(route)||null,
    /** 路由属于哪个目录（页面没加载成功也能认出来）；不属于任何目录返回空字符串。 */
    owner,handler,
    /** 某个位置的入口，按目录顺序：[{route,label,group,when}]。 */
    entries:place=>[...pages.values()].flatMap(p=>entriesOf(p).filter(e=>e.place===place).map(e=>({route:p.route,label:e.label||p.title,group:e.group||p.moduleId,when:e.when||null}))),
    /** 系统管理导航：entry.group 是现有组名就加到那一组末尾，否则归到本目录的新组。返回新数组，不改原来的。 */
    managementGroups(base){
      const groups=base.map(([key,a,b,items])=>[key,a,b,[...items]]);
      for(const e of this.entries('manage')){
        let group=groups.find(g=>g[0]===e.group);
        if(!group){const mod=modules.get(e.group)||modules.get(owner(e.route));group=groups.find(g=>g[0]===mod.id);if(!group){group=[mod.id,...mod.title,[]];groups.push(group);}}
        group[3].push([e.route,...e.label,'page-open']);
      }
      return groups;
    }
  };
}
/** 逐个动态加载；语法错误或缺文件只记到 problems。 */
export async function loadRegistry(load=id=>import(`./${id}/index.mjs`)){
  return createRegistry(await Promise.all(moduleIds.map(async id=>{try{return {id,mod:(await load(id)).default};}catch(error){return {id,error};}})));
}
/** 「#front-split?table=A03」→ {route:'front-split',params:{table:'A03'}} */
export function parseHash(hash){const [route,query='']=String(hash).replace(/^#/,'').split('?');return {route,params:Object.fromEntries(new URLSearchParams(query))};}
export function toHash(route,params={}){const q=new URLSearchParams(Object.entries(params).filter(([,v])=>v!=null&&v!=='')).toString();return route+(q?'?'+q:'');}
