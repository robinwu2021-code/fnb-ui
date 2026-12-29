export const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
import {money} from './rules.mjs';
export {money};
import {button} from './controls.mjs';
import {btn} from './base.mjs';
import {orderItem} from './business.mjs';
export {button,searchField,segmentedControl,layoutToggle,orderToolbar} from './controls.mjs';
export function names(d,s){const first=s.lang==='en'?d.en:d.name,second=s.lang==='en'?d.name:d.en;return `<strong>${esc(first)}</strong>${s.names==='bi'?`<small>${esc(second)}</small>`:''}`;}
// 无图菜品的首字色块，按分类取色
const hues={招牌:12,凉菜:145,热菜:24,主食:42,汤羹:190,饮品:265,套餐:215,甜品:335};
// 用首字代替餐具图标的风格
const initialStyles=['pocket','neargo'];
export function dishCard(d,s,L,qty){const unavailable=d.stock===0||!!d.timed,near=s.style==='neargo',flag=near&&s.photos==='on'&&unavailable;return `<article class="dish ${qty?'picked':''} ${unavailable?'unavailable':''}"><button type="button" class="dish-hit" data-action="add" data-id="${d.id}" ${unavailable?'disabled':''} aria-label="${esc((s.lang==='en'?d.en:d.name)+' '+L('加一份','Add one'))}">${s.photos==='on'?`<span class="photo"${initialStyles.includes(s.style)?` style="--h:${hues[d.category]??215}"`:''}>${d.image?`<img src="${esc(d.image)}" loading="lazy" alt="" onerror="this.hidden=true">`:''}${initialStyles.includes(s.style)?`<span class="photo-fallback photo-initial" aria-hidden="true">${esc((s.lang==='en'?d.en:d.name)[0])}</span>`:`<span class="photo-fallback" aria-hidden="true"><svg viewBox="0 0 64 64" width="44" height="44" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="33" cy="32" r="18"/><circle cx="33" cy="32" r="12"/><path d="M6 14v16c0 5 6 5 6 0V14M9 14v38M57 14v38M57 14c-7 8-7 18 0 18"/></svg></span>`}${flag?`<span class="photo-flag">${d.stock===0?L('售罄','Sold out'):L('限时供应','Limited hours')}</span>`:''}${qty?`<b class="badge">${qty}</b>`:''}</span>`:''}<span class="dish-info"><span class="dish-name">${names(d,s)}</span><span class="tags">${d.set?L('套餐 · 选菜','Set · Choose items'):d.spec?L('可选规格','Options'):d.tags.map(x=>({辣:L('辣','Spicy'),素:L('素食','Vegetarian'),招牌:L('招牌','Signature'),新品:L('新品','New')})[x]||x).join(' · ')||(near?'':L('门店现制','Made to order'))}</span><span class="dish-bottom"><b>${money(d.price)}${d.spec?`<small> ${L('起','from')}</small>`:''}</b><small class="${unavailable?'danger':''}">${flag?'':d.stock===0?L('已沽清','Sold out'):d.timed?L('限时供应','Limited hours'):d.stock!=null&&d.stock<=5?L('仅剩','Only')+' '+d.stock:near?'':L('有货','Available')}</small></span></span></button>${s.photos==='off'&&qty?`<b class="badge">${qty}</b>`:''}</article>`;}
export function specText(value,s){return String(value||'').split(' · ').map(part=>{const pair=part.split(' / ');return pair.length===2?pair[s.lang==='en'?1:0]:s.lang==='en'?({'大份':'Large','微辣':'Mild','标准':'Regular','正常':'Normal','不辣':'No spice'})[part]||part:part;}).join(' · ');}
/** 点餐页和结账弹窗的点单行：把订单数据交给 orderItem。batch 为真时，还没上的菜行首有勾选框。 */
export function orderLine(l,s,L,selected,batch){
  const first=s.lang==='en'?l.en:l.name,sent=['sent','rush'].includes(l.status);
  return orderItem({...l,spec:specText(l.spec,s)},{L,selected,qtyAction:'qty',sub:s.names==='bi'?(s.lang==='en'?l.name:l.en):'',
    leadHtml:batch&&sent?`<label class="line-check"><input type="checkbox" data-line-select="${esc(l.id)}" ${selected?'checked':''}><span class="sr-only">${esc(first)}</span></label>`:'',
    actionsHtml:sent?btn({label:L('催菜','Rush'),action:'rush',size:'sm',data:{id:l.id}})+btn({label:L('上菜','Serve'),action:'served',size:'sm',data:{id:l.id}}):''});
}
