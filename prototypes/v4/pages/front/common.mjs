// front 页面共用的小块：原因、选桌、影响说明、双语取词。
import {chips,stepper,segmentedControl,tag,money,icon,tableStateText,esc,listRow} from '../../components/index.mjs';
import {specText} from '../../components/ui.mjs';
import {sheetField} from './sheet.mjs';
import {reasons} from './data.mjs';
import {targetStop} from './rules.mjs';

export const nameOf=(x,L)=>L(x.name,x.en||x.name);
export const T=(pair,L)=>pair?L(...pair):'';
export const lineSpec=(l,ctx)=>specText(l.spec,ctx.s);
/** 原因：选「其他」时出现输入框；没选就提交时标红。 */
export function reasonPicker(L,kind,st){
  return `<section class="front-block"><h3>${L('原因','Reason')}${st.reasonMissing?`<small class="front-bad" role="alert">${L('请选择或填写原因','Choose or enter a reason')}</small>`:''}</h3>${chips({label:L('原因','Reason'),action:'front-set',data:{key:'reason'},value:st.reason||'',items:reasons[kind].map(([value,a,b])=>({value,label:L(a,b)}))})}${st.reason==='other'?sheetField('other',{label:L('写下原因','Write the reason'),value:st.other||'',attrs:'maxlength="64"'}):''}</section>`;
}
export const effects=items=>`<ul class="front-effects">${items.filter(Boolean).map(t=>`<li>${icon('info',16)}<span>${esc(t)}</span></li>`).join('')}</ul>`;
export const block=(title,body,extra='')=>`<section class="front-block"><h3>${esc(title)}${extra}</h3>${body}</section>`;

/**
 * 选桌：按区域列出，或看平面图。stopOf(桌) 返回不能选的原因文字，空＝可以选；noteOf 返回提醒文字。
 * 选中写进 st.to，视图写进 st.pickView。
 */
export function tablePick(ctx,st,{from='',list=ctx.data.tables,stopOf,noteOf=()=>''}){
  const {L}=ctx,rows=list.filter(t=>t.id!==from),plan=st.pickView==='plan';
  const cell=(t,style='')=>{const stop=stopOf(t),note=stop||noteOf(t),state=ctx.tableState(t);return `<button type="button" class="front-seat ${state} ${st.to===t.id?'selected':''}" ${style} data-action="front-set" data-key="to" data-value="${esc(t.id)}" aria-pressed="${st.to===t.id}"${stop?' disabled':''}><strong>${esc(t.id)}</strong><span>${t.seats} ${L('座','seats')}</span><small>${esc(note||tableStateText(state,L))}</small></button>`;};
  const areas=ctx.data.tableAreas.filter(([key])=>key!=='all'&&rows.some(t=>t.area===key));
  return `<div class="front-pick"><div class="front-pick-head">${segmentedControl({items:[['list',L('列表','List')],['plan',L('平面图','Floor plan')]],value:plan?'plan':'list',action:'front-pick-view',label:L('选桌方式','Table view')})}</div>${areas.map(([key,a,b])=>`<section><h4>${L(a,b)}</h4><div class="${plan?'front-plan':'front-seats'}">${rows.filter(t=>t.area===key).map(t=>cell(t,plan?`style="left:${(t.x/900*100).toFixed(1)}%;top:${(t.y/460*100).toFixed(1)}%"`:'')).join('')}</div></section>`).join('')}</div>`;
}
/** 空桌可选，已预订的可选但提醒，其余写明原因。 */
export const emptyOnly=(ctx,L)=>t=>({'':'',busy:L('有人在用','In use'),cleaning:L('待清台','To clean')})[targetStop(ctx.tableState(t))];
export const bookedNote=(ctx,L)=>t=>ctx.tableState(t)==='reserved'?L(`${t.reservation} 有预订`,`Booked ${t.reservation}`):'';

/** 选份数的菜品行。why：不能选的原因文字。 */
export function partRow(ctx,st,l,{why='',max=l.qty}={}){
  const {L}=ctx,n=st.picks[l.id]||0;
  return listRow({title:nameOf(l,L),sub:[lineSpec(l,ctx),L(`共 ${l.qty} 份`,`${l.qty} total`),money(l.unit*l.qty),why].filter(Boolean).join(' · '),disabled:!!why,tags:l.weighed?tag(L('秤重 · 只能整道','Weighed · whole dish'),'neutral'):'',
    trail:why?'':l.weighed?stepper({value:n?1:0,max:1,action:'front-part',data:{id:l.id,whole:l.qty},label:nameOf(l,L),L}):stepper({value:n,max,action:'front-part',data:{id:l.id},label:nameOf(l,L),L})});
}
export const kv=(k,v)=>`<div class="front-kv"><span>${esc(k)}</span><b>${v}</b></div>`;
