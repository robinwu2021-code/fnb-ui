// 基础组件：全部返回 HTML 字符串。
// 约定：文字参数由组件转义；名字以 Html 结尾、或叫 body / footer / lead / trail / extra 的参数是现成的 HTML，不转义。
// 点击统一写 action（data-action），附带数据写 data:{id:'A03'}（变成 data-id）。文字由调用方用 L(中, 英) 选好再传入。
import {escapeText as esc} from './controls.mjs';

const kebab=k=>k.replace(/[A-Z]/g,c=>'-'+c.toLowerCase());
/** {id:'A03',route:'x'} → ` data-id="A03" data-route="x"`；空值跳过。 */
export const dataAttrs=(data={})=>Object.entries(data).filter(([,v])=>v!=null&&v!==false).map(([k,v])=>` data-${kebab(k)}="${esc(v)}"`).join('');
const act=(action,data)=>(action?` data-action="${esc(action)}"`:'')+dataAttrs(data);
const cls=(...names)=>names.filter(Boolean).join(' ');

const paths={
  back:'M15 5l-7 7 7 7',chevron:'M9 5l7 7-7 7',down:'M5 9l7 7 7-7',close:'M6 6l12 12M18 6L6 18',plus:'M12 5v14M5 12h14',minus:'M5 12h14',check:'M5 12.5l4.5 4.5L19 7.5',
  more:'M5 12h.01M12 12h.01M19 12h.01',alert:'M12 4L2.8 19.5h18.4L12 4zM12 10v4.5M12 17h.01',info:'M12 21a9 9 0 100-18 9 9 0 000 18zM12 11v5M12 8h.01',clock:'M12 21a9 9 0 100-18 9 9 0 000 18zM12 7v5l3.5 2',
  user:'M12 12a4 4 0 100-8 4 4 0 000 8zM4.5 20c.8-4 3.8-6 7.5-6s6.7 2 7.5 6',users:'M9 11a3.5 3.5 0 100-7 3.5 3.5 0 000 7zM2.5 19c.6-3.5 3.2-5 6.5-5s5.9 1.5 6.5 5M16 4.5a3.5 3.5 0 010 6.5M18 14.3c2 .7 3.2 2.2 3.6 4.7',
  print:'M7 9V4h10v5M7 17H4v-7h16v7h-3M7 14h10v6H7z',refresh:'M20 5v5h-5M4 19v-5h5M5.5 9.5A7 7 0 0118.5 8L20 10M4 14l1.5 2a7 7 0 0013-1.5',sync:'M7 18.5a4.5 4.5 0 01-.5-9 6 6 0 0111.3 1.5A3.8 3.8 0 0117.5 18.5M12 20v-7M9.5 15.3L12 12.8l2.5 2.5',
  offline:'M3 3l18 18M5 12a10 10 0 014-2.5M2 8.5A15 15 0 016 6M19 12a10 10 0 00-3-2M22 8.5A15 15 0 0011 5M8.5 15.5a5 5 0 017 0M12 19h.01',bell:'M6 16V11a6 6 0 0112 0v5l1.5 2h-15zM10 20.5h4',lock:'M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 017 0v3',
  cash:'M3 6.5h18v11H3zM12 14.5a2.5 2.5 0 100-5 2.5 2.5 0 000 5zM6 9.5h.01M18 14.5h.01',qr:'M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2v2h-2zM18 18h2v2h-2zM18 14h2M14 20h2',card:'M3 6h18v12H3zM3 10h18M7 14.5h3',wallet:'M4 7h15v12H4zM4 7l11-3v3M15.5 13h.01',
  tag:'M4 4h8l8 8-8 8-8-8zM8 8h.01',gift:'M4 10h16v10H4zM3 7h18v3H3zM12 7v13M12 7c-5 0-5-4-2.5-4S12 7 12 7s0-4 2.5-4S17 7 12 7',note:'M6 3h9l4 4v14H6zM9 12h7M9 16h7',search:'M11 18a7 7 0 100-14 7 7 0 000 14zM20 20l-4-4',calendar:'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  table:'M4 9h16M6 9v10M18 9v10M4 9l2-4h12l2 4',flame:'M12 3c1 4 6 6 6 11a6 6 0 01-12 0c0-2 1-3.5 2-4.5 0 2 1 3 2 3 0-4 0-6 2-9.5z',receipt:'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6',split:'M12 4v5M12 9l-6 5v6M12 9l6 5v6',edit:'M4 20l1-4L16 5l3 3L8 19z',trash:'M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13',backspace:'M9 6h12v12H9l-6-6zM12 9.5l5 5M17 9.5l-5 5'
};
export const iconNames=Object.keys(paths);
export function icon(name,size=20){return `<svg class="ui-icon" viewBox="0 0 24 24" width="${size}" height="${size}" fill="none" stroke="currentColor" stroke-width="${name==='more'?3:1.7}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${paths[name]||paths.info}"/></svg>`;}

/** 按钮。variant：primary / secondary / soft / text / danger；size：sm 32、md 40、lg 48；submit 用在表单里。 */
export function btn({label,action='',variant='',size='md',icon:ic='',active=false,disabled=false,loading=false,block=false,submit=false,form='',data={},title=''}){
  return `<button type="${submit?'submit':'button'}" class="${cls('btn',variant,active&&'active','ui-btn-'+size,block&&'ui-block')}"${act(action,data)}${form?` form="${esc(form)}"`:''}${title?` title="${esc(title)}"`:''}${active?' aria-pressed="true"':''}${disabled||loading?' disabled':''}${loading?' aria-busy="true"':''}>${ic&&!loading?icon(ic,size==='lg'?20:18):''}<span>${esc(label)}</span></button>`;
}
/** 纯图标按钮；label 给读屏和悬停提示。 */
export function iconButton({icon:ic,label,action='',variant='',active=false,disabled=false,data={}}){
  return `<button type="button" class="${cls('btn icon-btn ui-icon-btn',variant,active&&'active')}"${act(action,data)} aria-label="${esc(label)}" title="${esc(label)}"${disabled?' disabled':''}>${icon(ic)}</button>`;
}
/** 状态标签。tone：neutral / info / ok / warn / bad / solid。 */
export const tag=(text,tone='neutral')=>`<span class="ui-tag ${tone}">${esc(text)}</span>`;
/** 数量角标：0 不显示，超过 99 显示 99+；dot 只画点。 */
export const countBadge=(count,{dot=false,tone='solid'}={})=>dot?`<i class="ui-count dot ${tone}"></i>`:count>0?`<b class="ui-count ${tone}">${count>99?'99+':count}</b>`:'';

/** 页内标签页。items：[[值, 文字, 数量?]]。 */
export function tabs({items,value,action,label,data={}}){
  return `<div class="ui-tabs" role="tablist" aria-label="${esc(label)}">${items.map(([v,text,count])=>`<button type="button" role="tab" class="${v===value?'active':''}" aria-selected="${v===value}"${act(action,{...data,value:v})}><span>${esc(text)}</span>${count!=null?`<small>${count}</small>`:''}</button>`).join('')}</div>`;
}
/** 选择标签：value 传字符串是单选，传数组是多选。items：[{value,label,count,dot,off}]，off 显示删除线且不能点。 */
export function chips({items,value,action,label,data={}}){
  const on=v=>Array.isArray(value)?value.includes(v):value===v;
  return `<div class="ui-chips" role="group" aria-label="${esc(label)}">${items.map(o=>`<button type="button" class="${cls('ui-chip',on(o.value)&&'active',o.off&&'off')}"${act(action,{...data,value:o.value})} aria-pressed="${on(o.value)}"${o.off?' disabled':''}>${o.dot?`<i class="table-dot ${esc(o.dot)}"></i>`:''}<span>${esc(o.label)}</span>${o.count!=null?`<small>${o.count}</small>`:''}</button>`).join('')}</div>`;
}

/** 输入框。type 可用 text / number / tel / password / date / time / select / textarea；input 是 data-input 名（即时处理）。 */
export function field({label,name='',id='',type='text',value='',placeholder='',hint='',error='',unit='',options=[],required=false,disabled=false,readonly=false,input='',wide=false,attrs=''}){
  const common=`${name?` name="${esc(name)}"`:''}${id?` id="${esc(id)}"`:''}${input?` data-input="${esc(input)}"`:''}${required?' required':''}${disabled?' disabled':''}${error?' aria-invalid="true"':''} ${attrs}`;
  const control=type==='select'?`<select${common}>${options.map(([v,t])=>`<option value="${esc(v)}"${String(v)===String(value)?' selected':''}>${esc(t)}</option>`).join('')}</select>`
    :type==='textarea'?`<textarea${common} placeholder="${esc(placeholder)}"${readonly?' readonly':''}>${esc(value)}</textarea>`
    :`<input type="${esc(type)}" value="${esc(value)}" placeholder="${esc(placeholder)}"${common}${readonly?' readonly':''}>`;
  return `<label class="${cls('ui-field',wide&&'wide',error&&'error',disabled&&'disabled')}"><span class="ui-field-label">${esc(label)}${required?'<i aria-hidden="true">*</i>':''}</span><span class="ui-field-box">${control}${unit?`<em>${esc(unit)}</em>`:''}</span>${error?`<small class="ui-field-error" role="alert">${esc(error)}</small>`:hint?`<small>${esc(hint)}</small>`:''}</label>`;
}
/** 表单格子：宽时两列，窄时一列；field 里 wide:true 占整行。 */
export const formGrid=body=>`<div class="ui-form-grid">${body}</div>`;

/** 数字键盘：每个键带 data-key，配 keypadPress() 算新值。mode：amount / number / pin。 */
export function keypad({action,mode='amount',L,disabled=false,data={}}){
  const keys=['1','2','3','4','5','6','7','8','9',mode==='amount'?'.':'clear','0','back'];
  const names={back:L('删除一位','Backspace'),clear:L('清空','Clear')};
  return `<div class="ui-keypad" role="group" aria-label="${L('数字键盘','Number pad')}">${keys.map(k=>`<button type="button"${act(action,{...data,key:k})}${names[k]?` aria-label="${names[k]}"`:''}${disabled?' disabled':''} class="${names[k]?'fn':''}">${k==='back'?icon('backspace',22):k==='clear'?names.clear:k}</button>`).join('')}</div>`;
}
/** PIN 圆点：不显示数字。 */
export function pinDots({filled,length=4,error='',L}){
  return `<div class="ui-pin ${error?'error':''}"><div role="img" aria-label="${L(`已输入 ${filled} 位，共 ${length} 位`,`${filled} of ${length} digits entered`)}">${Array.from({length},(_,i)=>`<i class="${i<filled?'on':''}"></i>`).join('')}</div>${error?`<small role="alert">${esc(error)}</small>`:''}</div>`;
}
/** 金额显示：text 是正在输入的字串；空时显示占位。 */
export const amountDisplay=({label,text,placeholder='0.00',tone=''})=>`<div class="ui-amount ${tone}"><span>${esc(label)}</span><b class="${text?'':'is-empty'}">¥${esc(text||placeholder)}</b></div>`;

/** 步进器：两个键带 data-delta=±1。 */
export function stepper({value,action,min=0,max=Infinity,disabled=false,data={},L,label=L('数量','Quantity')}){
  const key=(delta,ic,text,off)=>`<button type="button"${act(action,{...data,delta})} aria-label="${esc(label)} · ${text}"${disabled||off?' disabled':''}>${icon(ic,18)}</button>`;
  return `<span class="ui-stepper">${key(-1,'minus',L('减少','Decrease'),value<=min)}<b aria-live="polite">${value}</b>${key(1,'plus',L('增加','Increase'),value>=max)}</span>`;
}
/** 开关。 */
export const toggle=({checked,label,action,disabled=false,data={}})=>`<button type="button" role="switch" class="ui-switch" aria-checked="${!!checked}" aria-label="${esc(label)}"${act(action,data)}${disabled?' disabled':''}></button>`;
/** 勾选 / 单选：原生控件，配表单或 data-input。 */
export const choice=({label,name,value='1',checked=false,type='checkbox',sub='',disabled=false,input=''})=>`<label class="ui-choice ${disabled?'disabled':''}"><input type="${type}" name="${esc(name)}" value="${esc(value)}"${checked?' checked':''}${disabled?' disabled':''}${input?` data-input="${esc(input)}"`:''}><span>${esc(label)}${sub?`<small>${esc(sub)}</small>`:''}</span></label>`;

/** 白卡片。 */
export const card=({title='',extra='',body,flush=false})=>`<section class="ui-card ${flush?'flush':''}">${title||extra?`<header><h3>${esc(title)}</h3>${extra}</header>`:''}${body}</section>`;
/** 列表行：有 action 就是整行可点的按钮（此时 trail 只能放文字和标签，不能放按钮）。 */
export function listRow({title,sub='',icon:ic='',lead='',tags='',trail='',value='',action='',data={},selected=false,disabled=false,chevron=false,tone=''}){
  const el=action?'button':'div';
  return `<${el} class="${cls('ui-row',selected&&'selected',disabled&&'disabled',tone)}"${action?` type="button"${act(action,data)}${disabled?' disabled':''}${selected?' aria-pressed="true"':''}`:''}>${lead||(ic?`<span class="ui-row-icon">${icon(ic)}</span>`:'')}<span class="ui-row-text"><span class="ui-row-title"><strong>${esc(title)}</strong>${tags}</span>${sub?`<small>${esc(sub)}</small>`:''}</span>${value?`<b class="ui-row-value">${esc(value)}</b>`:''}${trail?`<span class="ui-row-trail">${trail}</span>`:''}${chevron?icon('chevron',16):''}</${el}>`;
}
export const list=rows=>`<div class="ui-list">${rows.join('')}</div>`;

/** 表格。cols：[{key,label,align:'right',cell:(row)=>HTML}]，没有 cell 时取 row[key] 并转义；rowKey 有值且给了 action 时在行尾放「查看」。 */
export function dataTable({cols,rows,label,action='',actionLabel='',rowKey='id',selected='',foot=null,empty=''}){
  const cell=(c,row)=>c.cell?c.cell(row):esc(row[c.key]);
  const align=c=>c.align==='right'?' class="right"':'';
  return `<div class="ui-table-scroll" tabindex="0" role="region" aria-label="${esc(label)}"><table class="ui-table"><thead><tr>${cols.map(c=>`<th${align(c)}>${esc(c.label)}</th>`).join('')}${action?'<th></th>':''}</tr></thead><tbody>${rows.length?rows.map(row=>`<tr class="${selected&&row[rowKey]===selected?'selected':''}">${cols.map(c=>`<td${align(c)}>${cell(c,row)}</td>`).join('')}${action?`<td class="right">${btn({label:actionLabel,action,variant:'text',size:'sm',data:{id:row[rowKey]}})}</td>`:''}</tr>`).join(''):`<tr><td class="ui-table-empty" colspan="${cols.length+(action?1:0)}">${esc(empty)}</td></tr>`}</tbody>${foot&&rows.length?`<tfoot><tr>${cols.map(c=>`<td${align(c)}>${esc(foot[c.key]??'')}</td>`).join('')}${action?'<td></td>':''}</tr></tfoot>`:''}</table></div>`;
}
/** 键值行。rows：[[名称, 值, 色调?]]，色调 ok / warn / bad / total。 */
export const keyValues=rows=>`<dl class="ui-kv">${rows.map(([k,v,tone=''])=>`<div class="${tone}"><dt>${esc(k)}</dt><dd>${esc(v)}</dd></div>`).join('')}</dl>`;
/** 统计条。items：[{label,value,sub,tone}]。 */
export const statStrip=items=>`<div class="ui-stats">${items.map(i=>`<div class="${i.tone||''}"><span>${esc(i.label)}</span><b>${esc(i.value)}</b>${i.sub?`<small>${esc(i.sub)}</small>`:''}</div>`).join('')}</div>`;
/** 步骤条：current 从 0 起。 */
export const steps=({items,current})=>`<ol class="ui-steps">${items.map((t,i)=>`<li class="${i<current?'done':i===current?'current':''}"${i===current?' aria-current="step"':''}><i>${i<current?icon('check',14):i+1}</i><span>${esc(t)}</span></li>`).join('')}</ol>`;
/** 时间线。items：[{title,time,sub,tone}]。 */
export const timeline=items=>`<ol class="ui-timeline">${items.map(i=>`<li class="${i.tone||''}"><strong>${esc(i.title)}</strong><time>${esc(i.time)}</time>${i.sub?`<small>${esc(i.sub)}</small>`:''}</li>`).join('')}</ol>`;
/** 进度条：0–100。 */
export const progress=({value,label,tone=''})=>`<div class="ui-progress ${tone}" role="progressbar" aria-label="${esc(label)}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(value)}"><i style="width:${Math.max(0,Math.min(100,value))}%"></i></div>`;
/** 日期切换：前一天 / 当前文字 / 后一天，键带 data-delta。 */
export const dateSwitcher=({text,action,L,nextDisabled=false,data={}})=>`<div class="ui-date">${iconButton({icon:'back',label:L('前一天','Previous day'),action,data:{...data,delta:-1}})}<b>${esc(text)}</b>${iconButton({icon:'chevron',label:L('后一天','Next day'),action,data:{...data,delta:1},disabled:nextDisabled})}</div>`;
/** 「更多」菜单：原生 details，items：[{label,action,data,icon,disabled,danger}]。 */
export const moreMenu=({items,label})=>`<details class="ui-menu"><summary class="btn icon-btn" aria-label="${esc(label)}" title="${esc(label)}">${icon('more')}</summary><div>${items.map(i=>`<button type="button" class="${i.danger?'danger':''}"${act(i.action,i.data)}${i.disabled?' disabled':''}>${i.icon?icon(i.icon,18):''}<span>${esc(i.label)}</span></button>`).join('')}</div></details>`;

/** 占位状态。kind：empty / loading / error / offline / denied；actionsHtml 放按钮。 */
export function stateView({kind='empty',title,text='',actionsHtml='',icon:ic=''}){
  if(kind==='loading')return `<div class="ui-state is-loading" role="status"><span class="ui-spinner"></span><strong>${esc(title)}</strong>${text?`<p>${esc(text)}</p>`:''}</div>`;
  const name=ic||{empty:'note',error:'alert',offline:'offline',denied:'lock'}[kind];
  return `<div class="ui-state is-${kind}" role="${kind==='error'?'alert':'status'}"><span class="ui-state-icon">${icon(name,24)}</span><strong>${esc(title)}</strong>${text?`<p>${esc(text)}</p>`:''}${actionsHtml?`<div>${actionsHtml}</div>`:''}</div>`;
}
/** 骨架屏：shape 为 rows 或 cards。 */
export const skeleton=({count=3,shape='rows',L})=>`<div class="ui-skeleton ${shape}" role="status" aria-label="${L('正在加载','Loading')}">${'<i></i>'.repeat(count)}</div>`;
/** 横幅。tone：info / ok / warn / bad / neutral；actionHtml 放一个文字按钮。 */
export const banner=({text,tone='info',icon:ic='',actionHtml=''})=>`<div class="ui-banner ${tone}" role="${tone==='bad'?'alert':'status'}">${icon(ic||{ok:'check',warn:'alert',bad:'alert'}[tone]||'info',18)}<span>${esc(text)}</span>${actionHtml}</div>`;
/** 浮动提示的外观（真正弹出用 ctx.toast）。 */
export const toastView=({text,tone=''})=>`<div class="ui-toast ${tone}">${tone?icon(tone==='bad'?'alert':'check',18):''}<span>${esc(text)}</span></div>`;

/** 弹窗内层：标题 + 可滚动内容 + 固定底部。弹出用 ctx.show / ctx.drawer / ctx.confirm。 */
export const overlayFrame=({title,body,footer='',closeHtml=''})=>`<header class="ui-overlay-head"><h2>${esc(title)}</h2>${closeHtml}</header><div class="ui-overlay-body">${body}</div>${footer?`<footer class="ui-overlay-foot">${footer}</footer>`:''}`;
/** 主区 + 右侧栏（宽度同点餐账单栏）；950 以下上下排。sideFoot 固定在右栏底部。 */
export const splitView=({main,side,sideFoot='',label=''})=>`<div class="ui-split"><section class="ui-split-main">${main}</section><aside class="ui-split-side"${label?` aria-label="${esc(label)}"`:''}><div class="ui-split-scroll" data-scroll="split-side">${side}</div>${sideFoot?`<footer>${sideFoot}</footer>`:''}</aside></div>`;
