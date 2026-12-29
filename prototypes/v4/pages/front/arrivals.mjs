// A11 预订、A12 候位。左列表右详情；弹窗：新增／改期、选桌入座、取号。
import {btn,banner,tabs,list,card,splitView,keyValues,stateView,bookingRow,queueRow,formGrid,stepper,chips,esc} from '../../components/index.mjs';
import {demoSelect,baseStates,blocked,pageState,soonTag,submit,goButton,closeSheet,repaintSheet,sheetField} from './sheet.mjs';
import {tablePick,emptyOnly,bookedNote,block} from './common.mjs';
import {bookings,queue,addParty,aheadOf,queueGroup,log,nextNo} from './data.mjs';
import {demo} from './demo.mjs';
const cancelBtn=L=>btn({label:L('取消','Cancel'),action:'front-sheet-close'});
const tableOf=(ctx,id)=>ctx.data.tables.find(t=>t.id===id);
const waiting=b=>['booked','due','late'].includes(b.state);
export const todayBookings=()=>bookings.filter(b=>b.day===0&&waiting(b)).sort((a,b)=>a.time.localeCompare(b.time));
export const waitingParties=()=>queue.filter(q=>['waiting','called'].includes(q.state)).length;

/** 入座：预订或候位选好桌，直接开桌去点菜。 */
export const seatSheet={
  id:'front-seat-party',width:560,title:({L},st)=>L('选桌入座','Choose a table')+' · '+st.name,skip:['loading'],states:[['taken','桌子刚被开走','Table just taken'],['fail','没做成','Failed']],
  init(ctx,{booking,party}){const b=bookings.find(x=>x.id===booking),q=queue.find(x=>x.id===party);const free=b?.table&&['idle','reserved'].includes(ctx.tableState(tableOf(ctx,b.table)));return {b,q,name:b?b.name:q.no,guests:(b||q).guests,to:free?b.table:'',pickView:'list'};},
  block:({L})=>({emptyTitle:L('现在没有空桌','No free tables'),emptyText:L('客人先放进候位，有桌再叫。','Add the party to the waitlist.')}),
  view(ctx,st){const {L}=ctx,t=st.to&&tableOf(ctx,st.to),stop=emptyOnly(ctx,L);
    return {body:`${banner({text:L(`${st.guests} 人，适合 ${st.guests} 座以上的桌`,`Party of ${st.guests}`)})}${ctx.data.tables.some(x=>!stop(x))?tablePick(ctx,st,{stopOf:stop,noteOf:x=>x.id===st.b?.table?L('预留给这组','Held for this party'):bookedNote(ctx,L)(x)||(x.seats<st.guests?L('座位不够','Too small'):'')}):stateView({icon:'table',title:L('现在没有空桌','No free tables')})}${t&&t.seats<st.guests?banner({tone:'warn',text:L('座位不够，开桌后可以再拼一张。','Too small. You can join another table after seating.')}):''}`,footer:cancelBtn(L)+goButton(L,st,{label:st.to?L(`入座 ${st.to}`,`Seat at ${st.to}`):L('请选一张桌','Choose a table'),disabled:!st.to})};},
  do:{go(ctx,st){if(st.q)st.q.state='seating';submit(ctx,st,()=>{
    if(st.demo==='taken'){st.demo='normal';if(st.q)st.q.state='called';st.error=ctx.L(`${st.to} 刚刚被开走了，请换一张。`,`${st.to} was just taken. Choose another.`);st.to='';return repaintSheet(ctx,st);}
    const t=tableOf(ctx,st.to),o=ctx.data.orders[t.id];for(const b of bookings)if(b!==st.b&&waiting(b)&&b.day===0&&b.table===t.id)b.table='';
    if(st.b?.table&&st.b.table!==t.id){const old=tableOf(ctx,st.b.table);if(old?.status==='reserved')Object.assign(old,{status:'idle',reservation:'',guestName:''});}
    Object.assign(t,{status:'dining',minutes:0,reservation:'',guestName:'',paid:0});o.guests=st.guests;const who=st.b||st.q;who.state='seated';who.table=t.id;log(t.id,`${st.name} 入座，${st.guests} 人`,`${st.name} seated, ${st.guests} guests`);closeSheet(ctx,st);ctx.openOrder(t.id);});}}
};
const slots=['17:30','18:00','18:30','19:00','19:30','20:00','20:30'];
export const bookingSheet={
  id:'front-booking',soon:true,offlineOk:true,width:560,title:({L},st)=>st.b?L('改预订','Edit booking')+' · '+st.b.name:L('新增预订','New booking'),skip:['empty','loading','offline'],
  states:[['conflict','时段冲突','Time conflict'],['notable','没有空桌','No table'],['fail','没做成','Failed']],
  init(_c,{booking},state){const b=bookings.find(x=>x.id===booking);return {b,day:String(b?.day??0),time:b?.time||(state==='conflict'?'18:30':'19:00'),guests:b?.guests||4,name:b?.name||'',phone:'',note:b?.note||'',to:b?.table||(state==='conflict'?'A06':''),pickView:'list'};},
  changed(_c,st){st.missing=false;},
  view(ctx,st){
    const {L}=ctx,clash=bookings.find(b=>b!==st.b&&waiting(b)&&String(b.day)===st.day&&b.table&&b.table===st.to&&Math.abs(mins(b.time)-mins(st.time))<120),none=st.demo==='notable';
    st.clash=clash;
    return {body:`${!ctx.online?banner({tone:'warn',icon:'offline',text:L('离线：先存成草稿，连线后自动送出。','Offline: saved as a draft and sent once online.')}):''}${block(L('日期','Date'),chips({label:L('日期','Date'),action:'front-set',data:{key:'day'},value:st.day,items:[['0',L('今天','Today')],['1',L('明天','Tomorrow')],['2',L('1 月 2 日','Jan 2')]].map(([value,label])=>({value,label}))}))}${block(L('时间','Time'),chips({label:L('时间','Time'),action:'front-set',data:{key:'time'},value:st.time,items:slots.map(x=>({value:x,label:x}))}))}<div class="front-line"><span>${L('人数','Guests')}</span>${stepper({value:st.guests,min:1,max:30,action:'front-step',data:{key:'guests'},L})}</div>${formGrid(sheetField('name',{label:L('称呼','Name'),value:st.name,required:true,error:st.missing?L('请填称呼','Enter a name'):''})+sheetField('phone',{label:L('手机','Phone'),type:'tel',value:st.phone,placeholder:st.b?.phone||L('选填','Optional')})+sheetField('note',{label:L('备注','Note'),value:st.note,wide:true,placeholder:L('例如：儿童椅、靠窗','e.g. high chair, window')}))}${clash?banner({tone:'bad',text:L(`${st.to} 在 ${clash.time} 已有预订（${clash.name}），请换时间或换桌。`,`${st.to} is already booked at ${clash.time}. Change time or table.`)}):''}${block(L('留哪张桌','Table'),none?banner({tone:'warn',text:L('这个时间没有空桌，可以先不排桌，到店再排。','No free table at this time. Save without a table and assign on arrival.')}):`${btn({label:L('先不排桌','Assign later'),size:'sm',active:!st.to,action:'front-set',data:{key:'to',value:''}})}${tablePick(ctx,st,{stopOf:t=>t.seats<st.guests?L('座位不够','Too small'):''})}`)}`,
      footer:cancelBtn(L)+goButton(L,st,{label:ctx.online?L('保存预订','Save booking'):L('存成草稿','Save draft'),disabled:!!clash})};
  },
  do:{go(ctx,st){if(!st.name.trim()){st.missing=true;return repaintSheet(ctx,st);}submit(ctx,st,()=>{
    const b=st.b||{id:'b'+nextNo(),state:'booked'},old=tableOf(ctx,b.table);if(old?.status==='reserved'&&b.day===0&&b.table!==st.to)Object.assign(old,{status:'idle',reservation:'',guestName:''});
    Object.assign(b,{day:Number(st.day),time:st.time,guests:st.guests,name:st.name.trim(),phone:st.phone?st.phone.slice(0,3)+'****'+st.phone.slice(-4):b.phone||'',note:st.note.trim(),table:st.to,state:b.state==='late'?'booked':b.state,draft:!ctx.online});if(b.day===2)b.date='01-02';
    if(!st.b)bookings.push(b);const t=tableOf(ctx,st.to);if(t&&b.day===0&&ctx.tableState(t)==='idle')Object.assign(t,{status:'reserved',reservation:b.time,guestName:b.name});
    bookId=b.id;bookDay=String(b.day);closeSheet(ctx,st);ctx.render();ctx.toast(b.draft?'已存成草稿，连线后送出':'预订已保存',b.draft?'Draft saved, sent once online':'Booking saved');});}}
};
const mins=t=>Number(t.slice(0,2))*60+Number(t.slice(3));

let bookDay='0',bookId='b1';
const bookStates=[...baseStates,['nophone','无权看电话','Phone hidden'],['drafts','有未送出草稿','Unsent drafts']];
export const bookingsPage={
  route:'front-bookings',states:bookStates,title:['预订','Bookings'],entry:{place:'manage'},shell:'full',back:'tables',fill:true,
  enter({params}){const b=bookings.find(x=>x.table===params.table&&x.day===0&&waiting(x));if(b){bookId=b.id;bookDay='0';}},
  head:ctx=>soonTag(ctx.L)+demoSelect(ctx.L,'front-bookings',bookStates,demo['front-bookings']||'normal')+btn({label:ctx.L('新增预订','New booking'),variant:'primary',icon:'plus',action:'front-sheet',data:{sheet:'booking'}}),
  render(ctx){
    const {L}=ctx,state=pageState(ctx,'front-bookings'),stop=blocked(L,state==='offline'?'normal':state,{key:'front-bookings',emptyTitle:L('没有预订','No bookings'),emptyText:L('客人打电话来订位时，点「新增预订」。','Use New booking when a guest calls.')});if(stop)return stop;
    if(ctx.online&&state!=='drafts')for(const x of bookings)x.draft=false;
    const count=d=>bookings.filter(b=>String(b.day)===d&&waiting(b)).length,order={late:0,due:1,booked:1,seated:3,noshow:4,cancelled:5},rows=bookings.filter(b=>String(b.day)===bookDay).sort((a,b)=>order[a.state]-order[b.state]||a.time.localeCompare(b.time)),b=rows.find(x=>x.id===bookId)||rows[0],hide=state==='nophone',off=state==='offline',drafts=state==='drafts'?1:bookings.filter(x=>x.draft).length;
    const shown=x=>({...x,time:x.date?`${x.date} ${x.time}`:x.time,phone:hide?L('电话不可见','Phone hidden'):x.phone,note:[x.note,x.draft?L('草稿，未送出','Draft, not sent'):''].filter(Boolean).join(' · ')});
    const main=`<div class="front-stack">${off?banner({tone:'warn',icon:'offline',text:L('离线：可以看和写草稿，入座要连线。','Offline: view and draft only. Seating needs a connection.')}):''}${drafts?banner({tone:'warn',icon:'sync',text:L(`有 ${drafts} 笔预订草稿还没送出，连线后自动送。`,`${drafts} draft bookings not sent yet.`)}):''}${tabs({items:[['0',L('今天','Today'),count('0')],['1',L('明天','Tomorrow'),count('1')],['2',L('之后','Later'),count('2')]],value:bookDay,action:'front-bookings-day',label:L('日期','Date')})}${card({flush:true,body:rows.length?list(rows.map(x=>bookingRow(shown(x),{L,action:'front-bookings-pick',selected:x===b}))):stateView({icon:'calendar',title:L('这天没有预订','No bookings this day')})})}</div>`;
    const v=b&&shown(b),live=b&&waiting(b);
    const side=b?`<div class="front-stack"><div class="front-title"><h2>${esc(b.name)}</h2><b>${b.guests} ${L('人','guests')}</b></div>${b.state==='late'?banner({tone:'warn',text:L(`过了预订时间 ${b.late||20} 分钟，还没到。`,`${b.late||20} minutes past the booking time.`)}):''}${keyValues([[L('时间','Time'),v.time],[L('桌台','Table'),b.table||L('到店再排','On arrival')],[L('手机','Phone'),v.phone||'—'],[L('备注','Note'),b.note||'—']])}${live?`<div class="front-actions">${btn({label:L('改期或改资料','Edit'),size:'sm',icon:'edit',action:'front-sheet',data:{sheet:'booking',booking:b.id}})}${btn({label:L('标为未到','No-show'),size:'sm',disabled:b.state!=='late',title:b.state==='late'?'':L('过了预订时间 15 分钟才能标','Available 15 minutes after the booking time'),action:'front-bookings-mark',data:{id:b.id,to:'noshow'}})}${btn({label:L('取消预订','Cancel booking'),size:'sm',variant:'danger',action:'front-bookings-mark',data:{id:b.id,to:'cancelled'}})}</div>`:''}</div>`:stateView({title:L('选一笔看详情','Select a booking')});
    return splitView({main,side,label:L('预订详情','Booking details'),sideFoot:live&&b.day===0?btn({label:L('到店入座','Seat now'),variant:'primary',size:'lg',disabled:off,action:'front-sheet',data:{sheet:'seat',booking:b.id}}):b?.state==='seated'?btn({label:L(`看 ${b.table}`,`Open ${b.table}`),action:'front-open-table',data:{table:b.table}}):''});
  },
  actions:{
    'front-bookings-day'(el,ctx){bookDay=el.dataset.value;ctx.render();},'front-bookings-pick'(el,ctx){bookId=el.dataset.id;ctx.render();},
    async 'front-bookings-mark'(el,ctx){const {L}=ctx,b=bookings.find(x=>x.id===el.dataset.id),no=el.dataset.to==='noshow';if(!await ctx.confirm({title:no?L(`把 ${b.name} 标为未到？`,`Mark ${b.name} as no-show?`):L(`取消 ${b.name} 的预订？`,`Cancel ${b.name}'s booking?`),text:b.table?L(`${b.table} 会空出来。`,`${b.table} is released.`):'',ok:no?L('标为未到','No-show'):L('取消预订','Cancel booking'),cancel:L('返回','Back'),danger:true}))return;b.state=el.dataset.to;const t=tableOf(ctx,b.table);if(t?.status==='reserved'&&b.day===0)Object.assign(t,{status:'idle',reservation:'',guestName:''});ctx.render();ctx.toast(no?'已标为未到':'已取消预订',no?'Marked as no-show':'Booking cancelled');}
  }
};

// —— A12 ——
export const partySheet={
  id:'front-party',title:({L})=>L('取号','Add party'),skip:['empty','loading'],states:[['fail','没做成','Failed']],init:()=>({guests:2,phone:''}),
  view(ctx,st){const {L}=ctx,g=queueGroup(st.guests),n=queue.filter(q=>q.no[0]===g&&q.state==='waiting').length;return {body:`${chips({label:L('人数','Guests'),action:'front-set',data:{key:'guests'},value:String(st.guests),items:Array.from({length:8},(_,i)=>({value:String(i+1),label:String(i+1)}))})}<div class="front-line"><span>${L('人数','Guests')}</span>${stepper({value:st.guests,min:1,max:30,action:'front-step',data:{key:'guests'},L})}</div>${sheetField('phone',{label:L('手机（选填）','Phone (optional)'),type:'tel',value:st.phone})}${banner({text:L(`排在 ${g} 组，前面还有 ${n} 组`,`Group ${g}, ${n} parties ahead`)})}`,footer:cancelBtn(L)+goButton(L,st,{label:L('取号并打印','Add & print')})};},
  changed(_c,st){st.guests=Number(st.guests);},
  do:{go(ctx,st){submit(ctx,st,()=>{const q=addParty(st.guests,st.phone?st.phone.slice(0,3)+'****'+st.phone.slice(-4):'');queueId=q.id;queueTab='all';closeSheet(ctx,st);ctx.render();ctx.toast(`已取号 ${q.no}`,`Added ${q.no}`);});}}
};
let queueTab='all',queueId='q1';
const queueStates=[...baseStates,['callfail','叫号失败','Call failed']];
export const queuePage={
  route:'front-queue',states:queueStates,title:['候位','Waitlist'],entry:{place:'manage'},shell:'full',back:'tables',fill:true,
  head:ctx=>demoSelect(ctx.L,'front-queue',queueStates,demo['front-queue']||'normal')+btn({label:ctx.L('取号','Add party'),variant:'primary',icon:'plus',action:'front-sheet',data:{sheet:'party'}}),
  render(ctx){
    const {L}=ctx,state=pageState(ctx,'front-queue'),stop=blocked(L,state==='offline'?'normal':state,{key:'front-queue',emptyTitle:L('没有人在等','Nobody waiting'),emptyText:L('满座时点「取号」。','Use Add party when full.')});if(stop)return stop;
    const active=q=>['waiting','called','missed','seating','unknown'].includes(q.state),names={A:L('小桌 1–2 人','Small 1–2'),B:L('中桌 3–4 人','Medium 3–4'),C:L('大桌 5 人以上','Large 5+')},rows=queue.filter(q=>queueTab==='done'?!active(q):active(q)&&(queueTab==='all'||q.no[0]===queueTab)),q=rows.find(x=>x.id===queueId)||rows[0],off=state==='offline',cnt=g=>queue.filter(x=>active(x)&&(!g||x.no[0]===g)).length;
    const row=x=>queueRow({...x,ahead:aheadOf(x)},{L,action:'front-queue-pick',selected:x===q});
    const main=`<div class="front-stack">${off?banner({tone:'warn',icon:'offline',text:L('离线：可以看，叫号和入座要连线。','Offline: view only.')}):''}${state==='callfail'?banner({tone:'bad',text:L('叫号没有成功：喇叭没回应。请口头叫号，或再叫一次。','Call failed: the speaker did not respond. Call out loud or try again.')}):''}${tabs({items:[['all',L('全部','All'),cnt()],...['A','B','C'].map(g=>[g,names[g],cnt(g)]),['done',L('已结束','Finished'),queue.length-cnt()]],value:queueTab,action:'front-queue-tab',label:L('分组','Group')})}${rows.length?(queueTab==='all'?['A','B','C']:[null]).map(g=>{const part=g?rows.filter(x=>x.no[0]===g):rows;return part.length?card({title:g?names[g]:'',flush:true,body:list(part.map(row))}):'';}).join(''):card({body:stateView({icon:'users',title:L('这组没有人在等','Nobody in this group')})})}</div>`;
    const can=q&&active(q),call=q&&(q.state==='waiting'?L('叫号','Call'):L('再叫一次','Call again'));
    const side=q?`<div class="front-stack"><div class="front-title"><h2 class="front-number">${q.no}</h2><b>${q.guests} ${L('人','guests')}</b></div>${keyValues([[L('已等','Waited'),`${q.minutes} ${L('分钟','min')}`],[L('前面','Ahead'),q.state==='waiting'?`${aheadOf(q)} ${L('组','parties')}`:'—'],[L('叫过','Called'),`${q.calls} ${L('次','times')}`],[L('手机','Phone'),q.phone||'—'],...(q.table?[[L('桌台','Table'),q.table]]:[])])}${q.state==='unknown'?banner({tone:'warn',text:L('上次操作没收到结果。先刷新，再决定要不要重做。','No result from the last action. Refresh before retrying.'),actionHtml:btn({label:L('刷新','Refresh'),size:'sm',variant:'text',action:'front-queue-set',data:{id:q.id,to:'called'}})}):''}${q.state==='seating'?banner({icon:'clock',text:L('正在安排入座','Seating in progress')}):''}${can?`<div class="front-actions">${q.state==='missed'?btn({label:L('恢复排队','Restore'),size:'sm',action:'front-queue-set',data:{id:q.id,to:'waiting'},disabled:off}):q.state==='called'?btn({label:L('过号','Missed'),size:'sm',action:'front-queue-set',data:{id:q.id,to:'missed'},disabled:off}):''}${btn({label:L('取消候位','Cancel'),size:'sm',variant:'danger',action:'front-queue-cancel',data:{id:q.id},disabled:off})}</div>`:''}</div>`:stateView({title:L('选一组看详情','Select a party')});
    return splitView({main,side,label:L('候位详情','Party details'),sideFoot:can&&q.state!=='unknown'?(q.state==='seating'?'':btn({label:call,size:'lg',disabled:off,action:'front-queue-call',data:{id:q.id}}))+btn({label:L('选桌入座','Seat'),size:'lg',variant:'primary',disabled:off,action:'front-sheet',data:{sheet:'seat',party:q.id}}):''});
  },
  actions:{
    'front-queue-tab'(el,ctx){queueTab=el.dataset.value;ctx.render();},'front-queue-pick'(el,ctx){queueId=el.dataset.id;ctx.render();},
    'front-queue-call'(el,ctx){const q=queue.find(x=>x.id===el.dataset.id);if(demo['front-queue']==='callfail'){ctx.toast('叫号没有成功，请再试一次','Call failed. Please try again');return;}q.state='called';q.calls++;ctx.render();ctx.toast(`已叫 ${q.no}`,`Called ${q.no}`);},
    'front-queue-set'(el,ctx){queue.find(x=>x.id===el.dataset.id).state=el.dataset.to;ctx.render();},
    async 'front-queue-cancel'(el,ctx){const {L}=ctx,q=queue.find(x=>x.id===el.dataset.id);if(await ctx.confirm({title:L(`取消 ${q.no}？`,`Cancel ${q.no}?`),text:L('号码作废，要排得重新取号。','The number is void. A new one is needed.'),ok:L('取消候位','Cancel party'),cancel:L('返回','Back'),danger:true})){q.state='cancelled';ctx.render();}}
  }
};
