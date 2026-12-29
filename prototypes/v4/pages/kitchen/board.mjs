// B1 出品看板、B2 待上菜。都直接改桌单里的菜品行，点餐页和桌台页会跟着变。
import {btn,iconButton,tabs,tag,banner,stateView,kitchenTicket,card,list,listRow,splitView,segmentedControl,field,formGrid,esc} from '../../components/index.mjs';
import {setup,sources,boardColumns,findLine,takeQty,setLine,minutesSince,sellOut,timers} from './data.mjs';
import {page,nameOf,stationName,form,formFoot,fail,radios,switchRow,beep,uid} from './kit.mjs';

const ticketState={sent:'wait',cooking:'cooking',ready:'ready',void:'void'};
const srcName=(ctx,t)=>ctx.L(t.source,t.en||t.source);
const all=ctx=>sources(ctx.data.orders,ctx.data.dishes);
const stationTabs=(ctx,rows)=>{const n=id=>boardColumns(rows,{station:id});const count=id=>{const c=n(id);return c.wait.length+c.cooking.length;};return [['all',ctx.L('全部','All'),count('all')],...setup.stations.filter(s=>s.on&&s.type!=='pack').map(s=>[s.id,nameOf(ctx,s),count(s.id)])];};

function lineButtons(ctx,l){
  const {L}=ctx,b=(to,label,variant='')=>btn({label,size:'sm',variant,action:'kitchen-line',data:{id:l.id,to}});
  const trouble=iconButton({icon:'alert',label:L('有问题','Report a problem')+' · '+nameOf(ctx,l),action:'kitchen-trouble',data:{id:l.id}});
  return l.status==='sent'?trouble+b('cooking',L('开始','Start'),'primary'):l.status==='cooking'?trouble+b('ready',L('完成','Done'),'primary'):l.status==='ready'?b('cooking',L('撤回','Undo')):'';
}
function ticket(ctx,t,col,station){
  const {L}=ctx,ids=t.lines.filter(l=>l.status===(col==='wait'?'sent':'cooking')).map(l=>l.id);
  const lines=t.lines.map(l=>({...l,state:ticketState[l.status],spec:[l.combo&&L(`${l.combo[0]} · 只列本站的菜`,`${l.combo[1]} · this station only`),station==='all'&&stationName(ctx,l.stationId),l.spec,l.note].filter(Boolean).join(' · ')}));
  const actionsHtml=t.allVoid?btn({label:L('知道了，收起','Got it'),size:'sm',action:'kitchen-ack',data:{id:t.id}}):ids.length>1&&col!=='done'?btn({label:col==='wait'?L('全部开始','Start all'):L('全部完成','All done'),size:'sm',action:'kitchen-lines',data:{ids:ids.join(','),to:col==='wait'?'cooking':'ready'}}):'';
  const minutes=minutesSince(col==='done'?t.readyAt:t.at);
  return `<div class="kitchen-ticket" data-ticket="${esc(t.id)}" data-kind="${t.allVoid?'void':t.mark||''}">${kitchenTicket({id:t.id,source:srcName(ctx,t),no:t.no,minutes,mark:col==='wait'?t.mark:'',rushed:col==='done'?0:Math.max(0,...t.lines.map(l=>l.rushed||0)),allVoid:t.allVoid,lines},{L,warnAt:col==='done'?setup.board.passLateMin:setup.board.lateMin,actionsHtml,lineActions:l=>lineButtons(ctx,l)})}</div>`;
}
function board(ctx,{state,empty}){
  const {L}=ctx,station=setup.stations.some(s=>s.id===ctx.params.station&&s.on)?ctx.params.station:'all';
  let rows=empty?[]:all(ctx);
  if(state==='busy')rows=[...rows,...Array.from({length:14},(_,i)=>({id:'busy'+i,source:'D'+String(i+1).padStart(2,'0'),no:'#11'+(10+i),at:Date.now()-(i+3)*60000,lines:[{id:'bz'+i,name:i%2?'水煮鱼':'麻婆豆腐',en:i%2?'Sichuan Boiled Fish':'Mapo Tofu',qty:1+i%3,status:i%3?'sent':'cooking',stationId:'hot',readyAt:0,raw:{}}]}))];
  const c=boardColumns(rows,{station}),muted=setup.board.muted||state==='muted';
  const notes=[muted?banner({tone:'warn',icon:'bell',text:L('提示音已关，来新单不会响','Sound is off. New tickets are silent'),actionHtml:btn({label:L('打开','Turn on'),variant:'text',size:'sm',action:'kitchen-view-mute'})}):'',
    state==='volume'?banner({tone:'warn',icon:'bell',text:L('这台平板音量太小，来新单可能听不到，请调大','Tablet volume is too low to hear new tickets')}):''].join('');
  const late=[...c.wait,...c.cooking].filter(t=>!t.allVoid&&minutesSince(t.at)>=setup.board.lateMin).length;
  const col=(key,title,items,none)=>`<section class="kitchen-col" aria-label="${esc(title)}"><header><h2>${esc(title)}</h2><b>${items.reduce((n,t)=>n+t.lines.filter(l=>l.status!=='void').length,0)}</b></header><div data-scroll="kitchen-${key}-${station}">${items.length?items.map(t=>ticket(ctx,t,key,station)).join(''):`<p class="kitchen-none">${esc(none)}</p>`}</div></section>`;
  const nothing=!c.wait.length&&!c.cooking.length&&!c.done.length;
  if(typeof requestAnimationFrame==='function')requestAnimationFrame(()=>strip(ctx));
  return `<div class="kitchen-bar">${tabs({label:L('出品站','Station'),action:'kitchen-view-station',value:station,items:stationTabs(ctx,rows)})}${late?tag(L(`超时 ${late} 张`,`${late} late`),'warn'):''}</div>${notes}${nothing?stateView({icon:'check',title:L('没有要做的菜','Nothing to cook'),text:L('新单会自动出现，并响一声。','New tickets appear here with a chime.')}):`<div class="kitchen-cols">${col('wait',L('待制作','To cook'),c.wait,L('没有等着做的菜','Nothing waiting'))}${col('cooking',L('制作中','Cooking'),c.cooking,L('没有正在做的菜','Nothing cooking'))}${col('done',L('最近完成','Just finished'),c.done,L('还没有做好的菜','Nothing finished yet'))}</div>`}<button type="button" class="kitchen-strip" data-action="kitchen-view-jump" hidden></button>`;
}
/** 看板底部长条：有新单、加菜、退单在画面外时才出现。 */
function strip(ctx){
  const el=document.querySelector('.kitchen-strip');if(!el)return;
  const counts={new:0,add:0,void:0};
  for(const t of document.querySelectorAll('.kitchen-ticket[data-kind]:not([data-kind=""])')){const a=t.getBoundingClientRect(),b=t.parentElement.getBoundingClientRect(),low=Math.min(b.bottom,innerHeight-60);if(a.top>low-40||a.bottom<b.top+20)counts[t.dataset.kind]++;}
  const {L}=ctx,text=[counts.new&&L(`${counts.new} 张新单`,`${counts.new} new`),counts.add&&L(`${counts.add} 张加菜`,`${counts.add} added`),counts.void&&L(`${counts.void} 张已退`,`${counts.void} voided`)].filter(Boolean).join(' · ');
  el.hidden=!text;el.textContent=text?text+' · '+L('点这里看','Tap to view'):'';
}
let tick=0;
const boardPage=page({id:'kitchen-board',title:['出品看板','Kitchen board'],shell:'full',back:'manage',fill:true,entry:[{place:'messages'},{place:'table-more'}],shape:'cards',
  states:[['busy','很忙','Busy'],['muted','静音','Muted'],['volume','音量太小','Low volume']],
  head:({L})=>btn({label:L('来一张新单','Add test ticket'),action:'kitchen-test-ticket',size:'sm'})+iconButton({icon:'bell',label:setup.board.muted?L('打开提示音','Turn sound on'):L('关掉提示音','Mute'),active:!setup.board.muted,action:'kitchen-view-mute'})+iconButton({icon:'clock',label:L('看板设定','Board settings'),action:'kitchen-board-setup'}),
  body:board,
  enter(ctx){let n=0;clearInterval(tick);tick=setInterval(()=>{if(document.hidden)return;if(++n%20===0&&!document.querySelector('dialog[open]')&&!document.activeElement?.closest?.('select'))ctx.render();else strip(ctx);},1500);},
  leave(){clearInterval(tick);}
});

// —— B2 ——
let by='table';
const passView={undo:[]};
function pass(ctx,{state,empty}){
  const {L}=ctx,late=setup.board.passLateMin,rows=empty?[]:all(ctx);
  const flat=rows.flatMap(t=>t.lines.map(l=>({...l,t})));
  const ready=flat.filter(l=>l.status==='ready').sort((a,b)=>a.readyAt-b.readyAt),doing=flat.filter(l=>['sent','cooking'].includes(l.status)&&!l.short);
  const wait=l=>state==='late'?minutesSince(l.readyAt)+late:minutesSince(l.readyAt);
  const groups=new Map();for(const l of ready){const k=by==='table'?l.t.id:l.name;if(!groups.has(k))groups.set(k,[]);groups.get(k).push(l);}
  const spec=l=>[l.spec,l.note].filter(Boolean).join(' · ');
  const cards=[...groups.values()].map(ls=>{const m=Math.max(...ls.map(wait)),t=ls[0].t,takeout=t.kind==='takeout';
    return card({title:by==='table'?srcName(ctx,t):nameOf(ctx,ls[0]),extra:`<span class="kitchen-tags">${by==='table'&&takeout?tag(L('外带可取','Takeout ready'),'ok'):''}${tag(L(`等了 ${m} 分`,`Waited ${m} min`),m>=late?'warn':'neutral')}</span>`,
      body:list(ls.map(l=>listRow({title:(by==='table'?nameOf(ctx,l):srcName(ctx,l.t))+' ×'+l.qty,sub:spec(l),tags:l.rushed?tag(L('催菜','Rushed')+' '+l.rushed,'bad'):'',trail:btn({label:by==='table'&&takeout?L('已装袋','Bagged'):L('上菜','Serve'),variant:'primary',size:'sm',action:'kitchen-serve',data:{ids:l.id}})})))+(ls.length>1?`<div class="kitchen-card-foot">${btn({label:L(`全部上 · ${ls.length} 道`,`Serve all · ${ls.length}`),action:'kitchen-serve',data:{ids:ls.map(l=>l.id).join(',')},block:true})}</div>`:'')});});
  const main=cards.length?`<div class="kitchen-pass-grid">${cards.join('')}</div>`:stateView({icon:'check',title:L('没有等着上的菜','Nothing waiting to be served'),text:L('厨房按「完成」后会出现在这里。','Dishes appear once the kitchen marks them done.')});
  const recent=flat.filter(l=>l.status==='served'&&l.servedAt).sort((a,b)=>b.servedAt-a.servedAt).slice(0,5);
  const side=`<h3 class="kitchen-h">${L('还在做','Still cooking')} · ${doing.length}</h3>${doing.length?list(doing.sort((a,b)=>a.at-b.at).slice(0,12).map(l=>listRow({title:`${srcName(ctx,l.t)} · ${nameOf(ctx,l)} ×${l.qty}`,sub:(l.status==='sent'?L('待制作','To cook'):L('制作中','Cooking'))+' · '+minutesSince(l.at)+L(' 分',' min'),tags:l.rushed?tag(L('催菜','Rushed')+' '+l.rushed,'bad'):'',trail:btn({label:L('催菜','Rush'),size:'sm',action:'kitchen-rush',data:{id:l.id}})}))):`<p class="kitchen-none">${L('厨房没有在做的菜','Kitchen is clear')}</p>`}<h3 class="kitchen-h">${L('刚上的菜','Just served')}</h3>${recent.length?list(recent.map(l=>listRow({title:`${srcName(ctx,l.t)} · ${nameOf(ctx,l)} ×${l.qty}`,trail:btn({label:L('撤回','Undo'),size:'sm',action:'kitchen-unserve',data:{id:l.id}})}))):`<p class="kitchen-none">${L('上错了可以在这里撤回','Undo a mistaken serve here')}</p>`}`;
  return splitView({main:`<div class="kitchen-bar">${segmentedControl({items:[['table',L('按桌','By table')],['dish',L('按菜','By dish')]],value:by,action:'kitchen-view-pass-by',label:L('排列方式','Group by')})}<small>${L(`${ready.length} 道可上`,`${ready.length} ready`)}</small></div>${main}`,side,label:L('还在做和刚上的菜','Cooking and just served')});
}
const passPage=page({id:'kitchen-pass',title:['待上菜','Ready to serve'],shell:'full',back:'tables',fill:true,entry:[{place:'table-more'},{place:'order-more'},{place:'messages'}],body:pass,states:[['late','超时','Late']]});

// —— 有问题：缺货、重做 ——
const troubleReasons=[['客人说不对','Wrong dish'],['口味不对','Taste issue'],['掉落或打翻','Dropped'],['没做熟','Undercooked']];
let trouble='short';
function troubleDrawer(ctx,id,kind=trouble){
  trouble=kind;const hit=findLine(id,ctx.data.orders);if(!hit)return;const {L}=ctx,l=hit.raw,short=kind==='short';
  ctx.drawer({title:L('哪里有问题','What went wrong')+' · '+nameOf(ctx,l),footer:formFoot(ctx,short?L('停做并通知桌边','Stop & notify'):L('重做','Remake')),
    body:segmentedControl({items:[['short',L('缺货','Out of stock')],['remake',L('重做','Remake')]],value:kind,action:'kitchen-trouble-kind',label:L('问题','Problem')}).replaceAll('data-value',`data-id="${esc(id)}" data-value`)+form('kitchen-trouble',field({label:L('几份','Portions'),name:'qty',type:'number',value:l.qty,attrs:`min="1" max="${l.qty}" step="1"`,hint:L(`这行共 ${l.qty} 份`,`${l.qty} on this line`)})
      +(short?switchRow({name:'soldout',label:L('这道菜先沽清','Mark sold out'),sub:L('其他桌也点不到，明天自动恢复','Hidden from other tables; restored tomorrow'),checked:true}):radios({name:'reason',label:L('原因','Reason'),value:troubleReasons[0][0],items:troubleReasons.map(([a,b])=>[a,L(a,b)])}))
      +(short&&(hit.owner.paid||hit.owner.kind==='prepaid')?banner({tone:'warn',text:L('这张单已经付过钱。停做后要到「退款」里处理，顾客才会收到钱。','This ticket is prepaid. Refund it separately after stopping.')}):''),`data-id="${esc(id)}"`)});
}
function change(ctx,ids,to){let n=0;for(const id of ids){const hit=findLine(id,ctx.data.orders);if(hit&&setLine(hit.raw,to))n++;}return n;}

export const boardPages=[boardPage,passPage];
export const boardActions={
  'kitchen-view-station'(el,ctx){ctx.go('kitchen-board',{station:el.dataset.value==='all'?'':el.dataset.value});},
  'kitchen-view-mute'(el,ctx){setup.board.muted=!setup.board.muted;if(!setup.board.muted)beep();ctx.render();},
  'kitchen-view-jump'(){const t=[...document.querySelectorAll('.kitchen-ticket[data-kind]:not([data-kind=""])')].find(t=>{const a=t.getBoundingClientRect(),b=t.parentElement.getBoundingClientRect();return a.top>Math.min(b.bottom,innerHeight-60)-40||a.bottom<b.top+20;});t?.scrollIntoView({block:'start'});},
  'kitchen-line'(el,ctx){if(!change(ctx,[el.dataset.id],el.dataset.to))ctx.toast('这道菜刚被改过，请再看一次','This dish just changed. Check again');ctx.render();},
  'kitchen-lines'(el,ctx){change(ctx,el.dataset.ids.split(','),el.dataset.to);ctx.render();},
  'kitchen-ack'(el,ctx){all(ctx).find(t=>t.id===el.dataset.id)?.lines.forEach(l=>{if(l.status==='void')l.raw.acked=true;});ctx.render();},
  'kitchen-trouble'(el,ctx){troubleDrawer(ctx,el.dataset.id);},
  'kitchen-trouble-kind'(el,ctx){troubleDrawer(ctx,el.dataset.id,el.dataset.value);},
  'kitchen-test-ticket'(el,ctx){
    const n=setup.tickets.length+20;setup.tickets.push({id:uid(),source:'D'+n,kind:'table',no:'#10'+n,at:Date.now(),mark:'new',lines:[{id:uid(),name:'水煮鱼',en:'Sichuan Boiled Fish',qty:1,spec:'微辣',status:'sent'},{id:uid(),name:'拍黄瓜',en:'Cucumber Salad',qty:1,status:'sent'}]});
    if(!setup.board.muted)beep(2);ctx.render();
  },
  'kitchen-board-setup'(el,ctx){const {L}=ctx,b=setup.board;ctx.drawer({title:L('看板设定','Board settings'),footer:formFoot(ctx),body:form('kitchen-board-setup',formGrid(field({label:L('多久没做好算超时','Late after'),name:'lateMin',type:'number',value:b.lateMin,unit:L('分钟','min'),attrs:'min="1" max="120" step="1"',hint:L('默认 10 分钟','Default 10 minutes')})+field({label:L('做好多久没上算超时','Unserved after'),name:'passLateMin',type:'number',value:b.passLateMin,unit:L('分钟','min'),attrs:'min="1" max="60" step="1"',hint:L('「待上菜」用这个','Used by Ready to serve')}))+switchRow({name:'sound',label:L('来新单时响一声','Chime on new tickets'),checked:!b.muted}))});},
  'kitchen-view-pass-by'(el,ctx){by=el.dataset.value;ctx.render();},
  'kitchen-serve'(el,ctx){const n=change(ctx,el.dataset.ids.split(','),'served');ctx.render();ctx.toast(`已上 ${n} 道`,`${n} served`);},
  'kitchen-unserve'(el,ctx){change(ctx,[el.dataset.id],'ready');ctx.render();ctx.toast('已撤回，放回待上菜','Moved back to ready');},
  'kitchen-rush'(el,ctx){const hit=findLine(el.dataset.id,ctx.data.orders);if(!hit)return;hit.raw.rushed=(hit.raw.rushed||0)+1;ctx.render();ctx.toast('已催厨房','Kitchen notified');}
};
export const boardForms={
  'kitchen-board-setup'(v,ctx,el){const a=Number(v.lateMin),b=Number(v.passLateMin);if(!Number.isInteger(a)||a<1||a>120||!Number.isInteger(b)||b<1||b>60)return fail(el,ctx,'分钟要填整数：第一项 1–120，第二项 1–60','Enter whole minutes: 1–120 and 1–60');Object.assign(setup.board,{lateMin:a,passLateMin:b,muted:!v.sound});ctx.closeDrawer();ctx.render();ctx.toast('已保存','Saved');},
  'kitchen-trouble'(v,ctx,el){
    const hit=findLine(el.dataset.id,ctx.data.orders),qty=Number(v.qty);if(!hit){ctx.closeDrawer();return;}
    if(!Number.isInteger(qty)||qty<1||qty>hit.raw.qty)return fail(el,ctx,`份数要在 1 到 ${hit.raw.qty} 之间`,`Enter 1 to ${hit.raw.qty}`);
    const part=takeQty(hit,qty);
    if(trouble==='short'){part.short=true;if(v.soldout){const d=ctx.data.dishes.find(d=>d.id===part.dishId||d.name===part.name);if(d)sellOut(d);}}
    else{part.remake=(part.remake||0)+qty;part.remakeReason=v.reason;part.status='sent';timers.set(part.id,{at:Date.now(),fresh:false});}
    ctx.closeDrawer();ctx.render();trouble==='short'?ctx.toast('已停做，并通知桌边','Stopped. The table was notified'):ctx.toast('已标重做','Marked for remake');trouble='short';
  }
};
