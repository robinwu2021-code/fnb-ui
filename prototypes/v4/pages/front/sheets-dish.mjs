// A4 规格口味加料；A5 套餐选菜；A6 退菜；A7 赠送；缺货处理。
import {btn,banner,chips,stepper,resultView,money,tag,listRow,list,keyValues,stateView,specPicker,specClick,specMissing,esc} from '../../components/index.mjs';
import {submit,goButton,doButton,closeSheet,repaintSheet,pinView,sheetField} from './sheet.mjs';
import {reasonPicker,effects,block,partRow,nameOf,lineSpec,T} from './common.mjs';
import {reasonOf,log,returns,setMeals,clock,nextNo} from './data.mjs';
import * as R from './rules.mjs';
const cancelBtn=L=>btn({label:L('取消','Cancel'),action:'front-sheet-close'});
const dishOf=(ctx,id)=>ctx.data.dishes.find(d=>d.id===id);
const needReason=(ctx,st,kind)=>{const why=reasonOf(kind,st.reason,st.other);if(!why){st.reasonMissing=true;repaintSheet(ctx,st);}return why;};
const orderOf=(ctx,st)=>ctx.data.orders[st.table];
const picked=st=>Object.entries(st.picks).filter(([,n])=>n>0);

// —— A4 ——
const laterPick=(L,st)=>block(L('上菜顺序','Serving order'),chips({label:L('上菜顺序','Serving order'),action:'front-set',data:{key:'later'},value:st.later,items:[{value:'',label:L('先上 · 送出就做','First · cook now')},{value:'1',label:L('后上 · 等叫起再做','Later · on hold')}]}));
export const specSheet={
  id:'front-spec',width:480,offlineOk:true,title:({L},st)=>nameOf(st.dish,L),skip:['empty','loading','error','offline','denied'],
  states:[['missing','必选没选','Required missing'],['max','加料到上限','Add-on limit'],['fail','没加成：刚沽清','Failed: sold out']],
  init(ctx,{table,dish,line},state){
    const d=dishOf(ctx,dish),o=ctx.data.orders[table],l=o.lines.find(x=>x.id===line),own=state==='max'?null:ctx.optionsFor?.(d),plain=!d.spec&&!d.skus?.length&&!own?.flavors.length&&!own?.addons.length;
    const groups=plain?[]:R.dishGroups(d,{custom:ctx.specFor?.(d),options:own,usedOf:key=>o.lines.filter(x=>x.dishId===d.id&&x.skuKey===key&&x.id!==line).reduce((n,x)=>n+x.qty,0)});
    return {table,dish:d,line:l,groups,picked:state==='max'?{size:{regular:1},spice:{normal:1},extra:{egg:2,peanut:1}}:structuredClone(l?.picked||(state==='missing'?{}:{...R.defaultPicks(groups),...(l?R.picksFromSpec(groups,l.spec):{})})),qty:l?.qty||1,note:l?.note||'',later:l?.later?'1':'',missing:state==='missing'?specMissing(groups,{}):[]};
  },
  view(ctx,st){
    const {L}=ctx,hit=st.groups.length?R.specOf(st.dish,st.groups,st.picked):{unit:st.dish.price},left=st.dish.stock==null?99:st.dish.stock-orderOf(ctx,st).lines.filter(l=>l.dishId===st.dish.id&&l.id!==st.line?.id).reduce((n,l)=>n+l.qty,0);
    return {body:`${st.groups.length?specPicker({groups:st.groups,picked:st.picked,action:'front-pick',missing:st.missing,L}):''}${laterPick(L,st)}${sheetField('note',{label:L('菜品备注','Item note'),value:st.note,placeholder:L('例如：少油、不要葱','e.g. less oil, no scallions'),attrs:'maxlength="80"'})}<div class="front-line"><span>${L('份数','Quantity')}${left<=5?`<small>${L(`剩 ${left} 份`,`${left} left`)}</small>`:''}</span>${stepper({value:st.qty,min:1,max:left,action:'front-step',data:{key:'qty'},L})}</div>`,
      footer:cancelBtn(L)+goButton(L,st,{label:(st.line?L('保存','Save'):L('加入账单','Add to order'))+(hit?' · '+money(hit.unit*st.qty):'')})};
  },
  do:{
    pick(ctx,st,el){const next=specClick(st.groups,st.picked,el.dataset);if(next===st.picked&&el.dataset.group==='extra')ctx.toast('加料最多 3 份','Up to 3 add-ons');st.picked=next;st.missing=st.missing.filter(id=>specMissing(st.groups,next).includes(id));repaintSheet(ctx,st);},
    go(ctx,st){
      const {lines}=orderOf(ctx,st);st.missing=specMissing(st.groups,st.picked);if(st.missing.length)return repaintSheet(ctx,st);
      if(st.demo==='fail'){st.demo='normal';st.error=ctx.L('没有加进去：这道菜刚刚沽清。','Not added. This dish just sold out.');return repaintSheet(ctx,st);}
      const hit=st.groups.length?R.specOf(st.dish,st.groups,st.picked):{unit:st.dish.price,spec:'',skuKey:''},old=st.line,at=old?lines.indexOf(old):-1;
      if(at>=0)lines.splice(at,1);
      try{const l=R.addLine(lines,st.dish,{...hit,qty:st.qty,note:st.note.trim(),later:!!st.later});l.picked=st.picked;}
      catch(error){if(at>=0)lines.splice(at,0,old);st.error=error.message==='stock'?ctx.L('超过可售数量了。','Not enough stock.'):ctx.L('没有加进去。','Not added.');return repaintSheet(ctx,st);}
      closeSheet(ctx,st);ctx.render();
    }
  }
};

// —— A5 ——
export const setMeal={
  id:'front-set-meal',soon:true,width:860,offlineOk:true,title:({L},st)=>nameOf(st.dish,L)+' · '+L('选菜','Choose dishes'),skip:['empty','offline','denied'],
  states:[['picked','已选完','Complete'],['extra','换菜加价','Paid swap'],['short','有一道沽清','One sold out'],['stopped','套餐停售','Set unavailable']],
  init(ctx,{table,dish,line},state){
    const d=dishOf(ctx,dish),l=ctx.data.orders[table].lines.find(x=>x.id===line),full={main:['1','5'],cold:['8'],staple:['9'],drink:['12','13']};
    return {table,dish:d,line:l,meal:setMeals[dish]||setMeals['15'],picks:structuredClone(l?.combo||(state==='picked'?full:state==='extra'?{...full,main:['1','2'],cold:['7']}:state==='short'?{main:['1'],cold:['8']}:{})),tastes:structuredClone(l?.tastes||{}),note:l?.note||'',missing:state==='short'?['main']:[]};
  },
  view(ctx,st){
    const {L}=ctx,r=R.setMealStatus(st.meal,st.picks),stopped=st.demo==='stopped'||r.stopped;
    if(stopped)return {body:stateView({icon:'lock',title:L('这个套餐现在不卖','This set is unavailable'),text:L('有一组菜已经不够选。可以改点单品。','One group no longer has enough dishes. Order items separately.')}),footer:btn({label:L('知道了','Got it'),variant:'primary',action:'front-sheet-close'})};
    const groups=st.meal.groups.map(g=>{const mine=st.picks[g.id]||[],bad=st.missing.includes(g.id);return `<section class="front-block"><h3>${esc(nameOf(g,L))}<small class="${bad?'front-bad':''}">${L(`选 ${g.pick} 道，已选 ${mine.length}`,`Pick ${g.pick}, ${mine.length} chosen`)}</small></h3><div class="front-seats">${g.options.map(o=>{const d=dishOf(ctx,o.id),on=mine.includes(o.id);return d?`<button type="button" class="front-seat ${on?'selected':''}" data-action="front-do" data-name="dish" data-group="${g.id}" data-id="${o.id}" aria-pressed="${on}"${o.off?' disabled':''}><strong class="front-dish">${esc(nameOf(d,L))}</strong><small>${o.off?L('沽清','Sold out'):o.price?L('加','Add')+' '+money(o.price):L('不加价','Included')}</small></button>`:'';}).join('')}</div></section>`;}).join('');
    const chosen=st.meal.groups.flatMap(g=>(st.picks[g.id]||[]).map(id=>({g,o:g.options.find(o=>o.id===id),d:dishOf(ctx,id)}))).filter(x=>x.d);
    return {body:`${st.demo==='short'?banner({tone:'warn',text:L('酸菜鱼刚刚沽清，请在主菜里换一道。','Pickled cabbage fish just sold out. Choose another main.')}):''}<div class="front-two wide-left"><div>${groups}</div><section class="front-bill"><h3>${L('已选','Chosen')}<small>${chosen.length}</small></h3>${chosen.length?list(chosen.map(({o,d})=>`<div class="front-chosen">${listRow({title:nameOf(d,L),value:o.price?'+'+money(o.price):''})}${o.taste?chips({label:nameOf(d,L)+' · '+L('口味','Taste'),action:'front-do',data:{name:'taste',id:d.id},value:st.tastes[d.id]||'normal',items:st.meal.taste.map(([value,a,b])=>({value,label:L(a,b)}))}):''}</div>`)):`<p class="front-muted">${L('左边选菜，这里看结果','Choose on the left')}</p>`}${sheetField('note',{label:L('备注','Note'),value:st.note,attrs:'maxlength="80"'})}${keyValues([[L('套餐价','Set price'),money(st.dish.price)],[L('换菜加价','Extras'),money(r.extra)],[L('合计','Total'),money(st.dish.price+r.extra),'total']])}</section></div>`,
      footer:cancelBtn(L)+goButton(L,st,{label:r.left?L(`还差 ${r.left} 道`,`${r.left} more to choose`):(st.line?L('保存','Save'):L('加入账单','Add to order'))+' · '+money(st.dish.price+r.extra)})};
  },
  do:{
    dish(ctx,st,el){const next=R.setMealPick(st.meal,st.picks,el.dataset.group,el.dataset.id);if(next===st.picks)ctx.toast('这组选满了，先取消一道','This group is full. Remove one first');st.picks=next;st.missing=st.missing.filter(id=>R.setMealStatus(st.meal,next).missing.includes(id));repaintSheet(ctx,st);},
    taste(ctx,st,el){st.tastes[el.dataset.id]=el.dataset.value;repaintSheet(ctx,st);},
    go(ctx,st){
      const r=R.setMealStatus(st.meal,st.picks);if(r.left){st.missing=r.missing;return repaintSheet(ctx,st);}
      const {lines}=orderOf(ctx,st),chosen=st.meal.groups.flatMap(g=>(st.picks[g.id]||[]).map(id=>({d:dishOf(ctx,id),taste:g.options.find(o=>o.id===id).taste&&st.meal.taste.find(x=>x[0]===st.tastes[id]&&x[0]!=='normal')})));
      const spec=chosen.map(({d,taste})=>`${d.name}${taste?'（'+taste[1]+'）':''} / ${d.en}${taste?' ('+taste[2]+')':''}`).join(' · '),old=st.line,at=old?lines.indexOf(old):-1;if(at>=0)lines.splice(at,1);
      try{const l=R.addLine(lines,st.dish,{unit:st.dish.price+r.extra,spec,note:st.note.trim(),qty:old?.qty||1});Object.assign(l,{combo:st.picks,tastes:st.tastes});}catch{if(at>=0)lines.splice(at,0,old);st.error=ctx.L('套餐份数不够了。','Not enough sets left.');return repaintSheet(ctx,st);}
      closeSheet(ctx,st);ctx.render();
    }
  }
};

// —— A6 退菜 ——
export const voidDish={
  id:'front-void',width:480,title:({L},st)=>L('退菜','Void dishes')+' · '+st.table,skip:['loading'],
  states:[['direct','没做：直接退','Not started: direct'],['review','做了：要审核','Started: review'],['unread','菜读不到','Order unreadable'],['fail','没做成','Failed'],['stale','资料已变','Data changed'],['unsure','结果不明','Result unknown']],
  init(ctx,{table,lines=''},state){const all=ctx.data.orders[table].lines.filter(R.returnable),ids=lines.split(',').filter(Boolean),hit=state==='direct'?all.filter(l=>!R.needsReview(l)).slice(0,1):state==='review'?all.filter(R.needsReview).slice(0,1):all.filter(l=>ids.includes(l.id));return {table,picks:Object.fromEntries(hit.map(l=>[l.id,l.qty])),only:ids.length>0,reason:'',other:'',done:null};},
  block:({L})=>({emptyTitle:L('没有可以退的菜','Nothing to void'),emptyText:L('还没送出的直接在账单里减掉。','Remove unsent items directly on the bill.')}),
  changed(_c,st){st.reasonMissing=false;},
  view(ctx,st){
    const {L}=ctx,o=orderOf(ctx,st),all=o.lines.filter(R.returnable),mine=picked(st).map(([id,n])=>({l:o.lines.find(x=>x.id===id),n})).filter(x=>x.l),review=mine.filter(x=>R.needsReview(x.l)),direct=mine.filter(x=>!R.needsReview(x.l));
    if(st.done)return {body:resultView({tone:st.done.review?'warn':'ok',title:st.done.review?L('已提交，等审核','Submitted for review'):L('已退菜','Voided'),text:st.done.review?L('店长或主管同意后，厨房停做，账单扣掉这道菜。','Once approved, the kitchen stops and the bill is reduced.'):L('厨房已收到，账单已扣掉。','The kitchen was told and the bill is reduced.')}),footer:(st.done.review?btn({label:L('看退菜申请','View requests'),action:'page-open',data:{route:'front-returns'}}):'')+btn({label:L('完成','Done'),variant:'primary',action:'front-sheet-close'})};
    if(st.demo==='unread')return {body:stateView({kind:'error',title:L('桌上的菜读不到','Could not read the order'),actionsHtml:btn({label:L('重试','Try again'),action:'front-demo-reset',data:{key:'sheet'}})})};
    if(o.paid)return {body:stateView({icon:'cash',title:L('这桌已经付款','Already paid'),text:L('付款后退菜要一起退钱，请到退款页办理。','Voids after payment include a refund. Use the refund page.')}),footer:btn({label:L('去退款','Refund'),variant:'primary',action:'page-open',data:{route:'cashier-refund',params:JSON.stringify({table:st.table})}})};
    if(!all.length)return {body:stateView({title:L('没有可以退的菜','Nothing to void'),text:L('还没送出的直接在账单里减掉。','Remove unsent items directly on the bill.')})};
    const qty=mine.reduce((n,x)=>n+x.n,0);
    return {body:`${list(all.map(l=>partRow(ctx,st,l)))}${direct.length?banner({tone:'ok',text:L(`${direct.map(x=>nameOf(x.l,L)).join('、')}：厨房还没做，直接退。`,`${direct.map(x=>nameOf(x.l,L)).join(', ')}: not started, voided right away.`)}):''}${review.length?banner({tone:'warn',text:L(`${review.map(x=>nameOf(x.l,L)).join('、')}：已经做了，要店长或主管审核。`,`${review.map(x=>nameOf(x.l,L)).join(', ')}: already started, needs approval.`)}):''}${reasonPicker(L,'void',st)}${keyValues([[L('账单减少','Bill reduced by'),money(mine.reduce((n,x)=>n+(x.l.gift?0:x.l.unit*x.n),0)),'strong']])}`,
      footer:cancelBtn(L)+goButton(L,st,{label:!qty?L('请选菜','Choose dishes'):review.length?L(`提交申请 · ${qty} 份`,`Request · ${qty}`):L(`退掉 ${qty} 份`,`Void ${qty}`),disabled:!qty,danger:!review.length})};
  },
  do:{go(ctx,st){const why=needReason(ctx,st,'void');if(!why)return;submit(ctx,st,()=>{
    const {lines}=orderOf(ctx,st);let review=false;
    for(const [id,n] of picked(st)){const l=lines.find(x=>x.id===id);if(!l||!R.returnable(l))continue;const need=R.needsReview(l),base={id:'R-'+(1000+nextNo()),table:st.table,name:l.name,en:l.en,qty:n,amount:l.gift?0:l.unit*n,reason:why,by:['林晓','Lin Xiao'],at:clock()};
      if(need){const p=R.takePart(lines,id,n);p.voidPending=true;review=true;returns.unshift({...base,lineId:p.id,state:'pending'});}
      else{R.voidPart(lines,id,n,why);returns.unshift({...base,state:'done',decided:['直接退，不用审核','Voided directly, no review needed']});}
      log(st.table,`${need?'申请退菜':'退菜'}：${l.name} ×${n}，${why[0]}`,`${need?'Requested void':'Voided'}: ${l.en} ×${n}, ${why[1]}`);}
    st.picks={};st.done={review};ctx.clearSelection?.();ctx.render();repaintSheet(ctx,st);
  });}}
};

// —— A7 赠送 ——
const giftText={gifted:['已经赠送','Already gifted'],returning:['退菜待审，处理完才能送','Void pending']};
export const giftDish={
  id:'front-gift',width:480,title:({L},st)=>L('赠送','Gift')+' · '+st.table,skip:['loading'],
  states:[['pin','要店长授权','Needs approval'],['badpin','授权失败','Approval failed'],['given','已赠','Gifted'],['revoked','已撤销','Undone'],['fail','没做成','Failed'],['unsure','结果不明','Result unknown']],
  init(ctx,{table,lines=''},state){const o=ctx.data.orders[table],ids=lines.split(','),hit=o.lines.filter(l=>l.status!=='new'&&!R.partBlock(l,'gift')&&(ids.includes(l.id)||['pin','badpin'].includes(state)&&!ids[0]));return {table,picks:Object.fromEntries(hit.slice(0,ids[0]?99:1).map(l=>[l.id,l.qty])),reason:['pin','badpin'].includes(state)?'regular':'',other:'',step:['pin','badpin'].includes(state)?'pin':'',done:state==='given'?'given':state==='revoked'?'revoked':''};},
  block:({L})=>({emptyTitle:L('桌上没有可以赠送的菜','Nothing to gift')}),
  changed(_c,st){st.reasonMissing=false;},
  view(ctx,st){
    const {L}=ctx,o=orderOf(ctx,st),lines=R.liveLines(o).filter(l=>l.status!=='new'),gifts=lines.filter(l=>l.gift),free=picked(st).reduce((n,[id,q])=>n+(o.lines.find(l=>l.id===id)?.unit||0)*q,0),qty=picked(st).reduce((n,x)=>n+x[1],0),locked=!!R.lockReason(ctx.tableState(ctx.data.tables.find(t=>t.id===st.table)),o);
    if(st.done)return {body:resultView({title:st.done==='given'?L('已赠送，不计入账单','Gifted, off the bill'):L('已撤销，这道要收钱','Undone, now charged'),text:L('菜照常做、照常上。','The kitchen continues as usual.')}),footer:doButton({label:L('继续赠送','Gift more'),name:'again'})+btn({label:L('完成','Done'),variant:'primary',action:'front-sheet-close'})};
    if(st.step==='pin')return {body:`${banner({text:st.undo?L('撤销赠送要店长授权','Undoing a gift needs approval'):L(`赠送 ${qty} 份，免 ${money(free)}`,`Gift ${qty}, waive ${money(free)}`)})}${pinView(L,st)}`,footer:doButton({label:L('返回','Back'),name:'back'})};
    if(!lines.length)return {body:stateView({title:L('桌上没有可以赠送的菜','Nothing to gift')})};
    return {body:`${locked?banner({tone:'warn',text:L('结账中不能赠送或撤销，要改请先取消结账。','Cannot change gifts during checkout.')}):''}${list(lines.filter(l=>!l.gift).map(l=>{const b=locked?'':R.partBlock(l,'gift');return partRow(ctx,st,l,{why:locked?L('已锁单','Locked'):b?L(...giftText[b]):''});}))}${gifts.length?block(L('已赠送','Gifted'),list(gifts.map(l=>listRow({title:`${nameOf(l,L)} ×${l.qty}`,sub:[T(l.giftReason,L),L(`撤销后要收 ${money(l.unit*l.qty)}`,`${money(l.unit*l.qty)} if undone`)].filter(Boolean).join(' · '),tags:tag(L('赠送','Gift'),'ok'),trail:doButton({label:L('撤销','Undo'),name:'undo',size:'sm',disabled:locked,data:{id:l.id}})})))):''}${effects([L('送的菜照常做、照常上，不收钱，也不算服务费','Gifted dishes are cooked and served but not charged')])}${reasonPicker(L,'gift',st)}`,
      footer:cancelBtn(L)+goButton(L,st,{label:qty?L(`赠送 ${qty} 份，免 ${money(free)}`,`Gift ${qty}, waive ${money(free)}`):L('请选要送几份','Choose quantities'),disabled:!qty||locked})};
  },
  approved(ctx,st){submit(ctx,st,()=>{const {lines}=orderOf(ctx,st);
    if(st.undo){const l=lines.find(x=>x.id===st.undo);delete l.gift;delete l.giftReason;log(st.table,`撤销赠送：${l.name} ×${l.qty}`,`Gift undone: ${l.en} ×${l.qty}`);st.undo='';st.done='revoked';}
    else{const why=reasonOf('gift',st.reason,st.other);for(const [id,n] of picked(st)){const l=R.giftPart(lines,id,n,why);log(st.table,`赠送：${l.name} ×${n}，${why[0]}`,`Gifted: ${l.en} ×${n}, ${why[1]}`);}st.picks={};st.done='given';}
    ctx.clearSelection?.();ctx.render();repaintSheet(ctx,st);});},
  do:{go(ctx,st){if(!needReason(ctx,st,'gift'))return;st.step='pin';repaintSheet(ctx,st);},undo(ctx,st,el){st.undo=el.dataset.id;st.step='pin';repaintSheet(ctx,st);},back(ctx,st){st.step='';st.undo='';repaintSheet(ctx,st);},again(ctx,st){st.done='';repaintSheet(ctx,st);}}
};

// —— A3 缺货处理 ——
export const shortDish={
  id:'front-short',title:({L},st)=>L('缺货处理','Out of stock')+' · '+st.table,skip:['empty','loading'],states:[['paid','已付款，要走退菜','Paid, use refund'],['fail','没做成','Failed']],
  init:(_c,{table,lines})=>({table,line:lines,to:''}),
  view(ctx,st){
    const {L,data}=ctx,o=orderOf(ctx,st),l=o.lines.find(x=>x.id===st.line&&x.short);
    if(!l)return {body:stateView({icon:'check',title:L('这道菜已经处理好了','Already handled')}),footer:btn({label:L('知道了','Got it'),variant:'primary',action:'front-sheet-close'})};
    if(o.paid||st.demo==='paid')return {body:stateView({icon:'lock',title:L('这桌已经付款','Already paid'),text:L('换菜或退掉都要走退菜退款。','Use a void with refund instead.')}),footer:btn({label:L('去退菜','Void'),variant:'primary',action:'front-sheet',data:{sheet:'void',table:st.table,lines:l.id}})};
    const similar=data.dishes.filter(d=>d.id!==l.dishId&&d.stock!==0&&!d.timed&&!d.spec&&d.price<=l.unit*2).sort((a,b)=>Math.abs(a.price-l.unit)-Math.abs(b.price-l.unit)).slice(0,6);
    return {body:`${banner({tone:'bad',text:L(`厨房没有 ${l.name} 了（×${l.qty}）`,`The kitchen is out of ${l.en} (×${l.qty})`)})}${block(L('换一道','Swap for'),`<div class="front-seats">${similar.map(d=>{const diff=(d.price-l.unit)*l.qty;return `<button type="button" class="front-seat ${st.to===d.id?'selected':''}" data-action="front-set" data-key="to" data-value="${d.id}" aria-pressed="${st.to===d.id}"><strong class="front-dish">${esc(nameOf(d,L))}</strong><small>${money(d.price)}${diff?` · ${diff>0?'+':''}${money(diff)}`:''}</small></button>`;}).join('')}</div>`)}`,footer:doButton({label:L('退掉这道','Void it'),name:'drop',disabled:st.busy})+goButton(L,st,{label:L('换菜并送厨','Swap & send'),disabled:!st.to})};
  },
  do:{
    go(ctx,st){submit(ctx,st,()=>{const {lines}=orderOf(ctx,st),l=R.voidPart(lines,st.line,lines.find(x=>x.id===st.line).qty,['缺货','Out of stock']),d=dishOf(ctx,st.to);const n=R.addLine(lines,d,{qty:l.qty});n.status=ctx.online?'sent':'new';if(!ctx.online)n.pendingSync=true;log(st.table,`缺货换菜：${l.name} → ${d.name}`,`Swapped: ${l.en} → ${d.en}`);closeSheet(ctx,st);ctx.render();ctx.toast('已换菜，厨房收到了','Swapped and sent');});},
    drop(ctx,st){submit(ctx,st,()=>{const {lines}=orderOf(ctx,st),l=R.voidPart(lines,st.line,lines.find(x=>x.id===st.line).qty,['缺货','Out of stock']);log(st.table,`缺货退掉：${l.name} ×${l.qty}`,`Voided, out of stock: ${l.en} ×${l.qty}`);closeSheet(ctx,st);ctx.render();ctx.toast('已退掉，账单已扣','Voided and removed from bill');});}
  }
};
