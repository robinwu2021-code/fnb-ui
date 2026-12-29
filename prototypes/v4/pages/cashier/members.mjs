// C15 会员、C16 储值与充值、C17 优惠活动与券核销。
import {esc,money,btn,tag,banner,stateView,tabs,chips,card,list,listRow,splitView,keyValues,statStrip,searchField,field,formGrid,payMethods,resultView,toFen} from '../../components/index.mjs';
import {makePage,can,demo,sceneOf,approve,nameOf,revealSide,now,qr} from './common.mjs';
import {members,memberLedger,topupPlans,promos,promoStates,vouchers,orders,shift,nextNo,today} from './data.mjs';

const pair=(x,ctx)=>ctx.L(...x),phoneOf=(m,ctx)=>can('phone')?m.phone:ctx.L('无权看电话','Phone hidden');

// —— C15 ——
const mb={q:'',id:'',filter:'all',error:{},edit:''};
function memberForm(ctx,m=null,values={}){
  const {L}=ctx,v={name:m?.name||'',phone:'',note:m?.note||'',...values};mb.edit=m?.id||'';
  ctx.drawer({title:m?L('改会员资料','Edit member'):L('新增会员','New member'),onClose:()=>{mb.error={};},body:`<form id="cashier-member" data-form="cashier-member-save"><div class="cashier-stack">${banner({tone:'neutral',text:L('演示：请不要填真实的姓名和手机号。','Demo only. Do not enter real names or numbers.')})}${formGrid(field({label:L('称呼','Name'),name:'name',value:v.name,required:true,error:mb.error.name,wide:true,attrs:'maxlength="20" autocomplete="off"'})+field({label:L('手机号','Phone'),name:'phone',type:'tel',value:v.phone,error:mb.error.phone,wide:true,placeholder:m?m.phone:L('11 位，如 13800000000','11 digits, e.g. 13800000000'),hint:m?L('不改就留空','Leave blank to keep'):'',attrs:'autocomplete="off"'})+field({label:L('备注','Note'),name:'note',type:'textarea',value:v.note,wide:true,attrs:'maxlength="60"'}))}</div></form>`,footer:btn({label:L('保存','Save'),submit:true,form:'cashier-member',variant:'primary'})});
}
const membersPage=makePage({route:'cashier-members',title:['会员','Members'],entry:{place:'manage'},back:'manage',fill:true,offline:['离线中，只能看已经读到的会员，不能改。','Offline. View only.'],empty:['还没有会员','No members yet','建一位会员，结账时就能用。','Create one to use at checkout.'],
  emptyActions:ctx=>btn({label:ctx.L('新增会员','New member'),action:'cashier-member-new',variant:'primary'}),
  head:ctx=>btn({label:ctx.L('新增会员','New member'),icon:'plus',action:'cashier-member-new',variant:'primary',disabled:!ctx.online||sceneOf('cashier-members')==='offline'||!can('memberEdit')}),
  enter(ctx){if(ctx.params.id)mb.id=ctx.params.id;if(ctx.params.new)setTimeout(()=>memberForm(ctx));},
  body(ctx,{offline}){
    const {L}=ctx,q=mb.q.trim().toLowerCase(),rows=members.filter(m=>(mb.filter==='all'||(mb.filter==='off'?!m.active:m.balance>0))&&(!q||[m.name,m.en,m.phone.slice(-4),m.id].some(x=>x.toLowerCase().includes(q)))),m=rows.find(x=>x.id===mb.id)||rows[0];
    const main=`<div class="cashier-stack">${searchField({id:'cashier-members-q',input:'cashier-members-q',value:mb.q,label:L('姓名、手机末四位或会员号','Name, last 4 digits or member no.')})}${chips({label:L('筛选','Filter'),action:'cashier-members-filter',value:mb.filter,items:[{value:'all',label:L('全部','All'),count:members.length},{value:'balance',label:L('有储值','With balance'),count:members.filter(x=>x.balance>0).length},{value:'off',label:L('已停用','Disabled'),count:members.filter(x=>!x.active).length}]})}${card({flush:true,body:rows.length?list(rows.map(x=>listRow({icon:'user',title:nameOf(x,ctx),tags:tag(pair(x.level,ctx))+(x.active?'':tag(L('已停用','Disabled'),'bad')),sub:`${phoneOf(x,ctx)} · ${x.id}`,value:money(x.balance),action:'cashier-members-pick',data:{id:x.id},selected:m?.id===x.id}))):stateView({icon:'user',title:L('找不到这位会员','No member found'),text:L('核对末四位，或新增一位。','Check the last 4 digits, or create one.')})})}</div>`;
    if(!m)return splitView({main,side:stateView({title:L('选一位会员','Choose a member')})});
    const used=orders.filter(o=>o.lines.length).slice(0,m.visits>3?3:1);
    return splitView({main,label:L('会员详情','Member details'),side:`<div class="cashier-stack"><div class="cashier-between"><h2>${esc(nameOf(m,ctx))}</h2><span>${tag(pair(m.level,ctx))} ${m.active?'':tag(L('已停用','Disabled'),'bad')}</span></div>${keyValues([[L('会员号','Member no.'),m.id],[L('手机号','Phone'),phoneOf(m,ctx)],[L('来过','Visits'),m.visits+L(' 次','')],[L('累计消费','Total spent'),money(m.spent)],[L('上次来','Last visit'),m.last],...(m.note?[[L('备注','Note'),L(m.note,m.noteEn||m.note)]]:[])])}${card({title:L('储值','Stored value'),extra:btn({label:L('储值与充值','Open'),action:'page-open',data:{route:'cashier-stored',params:JSON.stringify({member:m.id})},variant:'text',size:'sm'}),body:`<b class="cashier-big">${money(m.balance)}</b>`})}${card({title:L('点数','Points'),extra:btn({label:L('调点数','Adjust'),action:'cashier-points',data:{id:m.id},variant:'text',size:'sm',disabled:offline||!m.active}),body:`<b class="cashier-big">${m.points}</b>`})}${card({title:L('最近消费','Recent orders'),body:list(used.map(o=>listRow({title:`${ctx.L(o.place,o.placeEn)} · ${o.time}`,sub:o.id,value:money(o.bill.due)})))})}</div>`,
      sideFoot:btn({label:m.active?L('停用','Disable'):L('恢复','Enable'),variant:m.active?'danger':'',action:'cashier-member-toggle',data:{id:m.id},size:'lg',disabled:offline||!can('memberEdit')})+btn({label:L('改资料','Edit'),action:'cashier-member-edit',data:{id:m.id},variant:'primary',size:'lg',disabled:offline||!can('memberEdit')})});
  },
  actions:{
    'cashier-member-new':(_,ctx)=>memberForm(ctx),'cashier-member-edit':(el,ctx)=>memberForm(ctx,members.find(m=>m.id===el.dataset.id)),
    'cashier-members-filter'(el,ctx){mb.filter=el.dataset.value;ctx.render();},'cashier-members-pick'(el,ctx){mb.id=el.dataset.id;ctx.render();revealSide();},
    async 'cashier-member-toggle'(el,ctx){const m=members.find(x=>x.id===el.dataset.id),{L}=ctx;if(m.active&&!await ctx.confirm({title:L('停用这位会员？','Disable this member?'),text:L('停用后不能享优惠，也不能用储值；余额保留。','No offers or stored value while disabled. The balance is kept.'),ok:L('停用','Disable'),danger:true}))return;m.active=!m.active;ctx.render();},
    'cashier-points'(el,ctx){const {L}=ctx,m=members.find(x=>x.id===el.dataset.id);ctx.drawer({title:L('调点数','Adjust points'),body:`<form id="cashier-points" data-form="cashier-points"><input type="hidden" name="id" value="${m.id}">${formGrid(field({label:L('加或减多少（减写负数）','Change (use − to deduct)'),name:'delta',required:true,wide:true,attrs:'inputmode="numeric" autocomplete="off"',hint:L('现在 ','Now ')+m.points})+field({label:L('原因','Reason'),name:'reason',required:true,wide:true}))}</form>`,footer:btn({label:L('确定','Confirm'),submit:true,form:'cashier-points',variant:'primary'})});}
  },
  inputs:{'cashier-members-q'(v,ctx){mb.q=v;ctx.render();}},
  forms:{
    'cashier-member-save'(v,ctx){
      const {L}=ctx,m=members.find(x=>x.id===mb.edit),phone=v.phone.replace(/\s/g,'');mb.error={};
      if(!v.name.trim())mb.error.name=L('请填称呼','Enter a name');
      if((!m||phone)&&!/^1\d{10}$/.test(phone))mb.error.phone=L('手机号要 11 位数字','Use 11 digits');
      const masked=phone?phone.slice(0,3)+'****'+phone.slice(-4):m?.phone;
      if(!mb.error.phone&&members.some(x=>x!==m&&x.phone===masked))mb.error.phone=L('这个号码已经是会员','Already a member');
      if(Object.keys(mb.error).length)return memberForm(ctx,m,v);
      if(m)Object.assign(m,{name:v.name.trim(),en:v.name.trim()===m.name?m.en:v.name.trim(),phone:masked,note:v.note,noteEn:v.note});
      else{const id='M'+(1000+members.length+1);members.unshift({id,name:v.name.trim(),en:v.name.trim(),phone:masked,level:['普通','Basic'],percent:5,points:0,balance:0,visits:0,spent:0,last:'—',active:true,note:v.note});memberLedger[id]=[];mb.id=id;mb.q='';}
      demo.scenes['cashier-members']='normal';ctx.closeDrawer();ctx.toast('已保存','Saved');ctx.render();
    },
    async 'cashier-points'(v,ctx){const m=members.find(x=>x.id===v.id),n=Number(v.delta.replace('−','-'));if(!Number.isInteger(n)||!n||m.points+n<0)return ctx.toast('点数不对，不能扣到负数','Invalid; points cannot go negative');ctx.closeDrawer();if(!can('points')&&!await approve(ctx,ctx.L(`调整点数 ${n>0?'+':''}${n}`,`Adjust points by ${n>0?'+':''}${n}`)))return;m.points+=n;ctx.toast('点数已调整','Points updated');ctx.render();}
  }
});

// —— C16 ——
const sv={plan:'p2',method:'scan',pending:null,member:''};
const storedPage=makePage({route:'cashier-stored',title:['储值与充值','Stored value'],entry:{place:'manage'},back:'cashier-members',fill:true,need:'stored',offline:'block',states:[['short','余额不足','Low balance']],empty:['还没有储值流水','No stored value activity','选一个方案充值后会列在这里。','Top up to see activity here.'],
  enter({params}){sv.pending=null;sv.member=params.member||members[0].id;},
  body(ctx,{scene}){
    const {L}=ctx,m=members.find(x=>x.id===(ctx.params.member||sv.member))||members[0],ledger=[...memberLedger[m.id]].reverse(),plan=topupPlans.find(p=>p.id===sv.plan),balance=scene==='short'?500:m.balance;
    const kind={topup:L('充值','Top-up'),spend:L('消费','Spend'),undo:L('撤销充值','Top-up reversed')};
    const rows=ledger.map(x=>listRow({icon:x.type==='spend'?'receipt':'wallet',title:kind[x.type]+(x.gift?L(`（送 ${money(x.gift)}）`,` (+${money(x.gift)} bonus)`):''),tags:x.state==='pending'?tag(L('待收款','Awaiting payment'),'warn'):x.state==='undone'?tag(L('已撤销','Reversed')):x.type==='topup'?tag(L('已入账','Credited'),'ok'):'',sub:x.time,value:(x.amount>0?'+':'')+money(x.amount+(x.gift||0)),trail:x.type==='topup'&&x.state==='done'?btn({label:L('撤销','Reverse'),action:'cashier-topup-undo',data:{id:x.id,member:m.id},variant:'text',size:'sm'}):''}));
    const main=`<div class="cashier-stack">${chips({label:L('会员','Member'),action:'cashier-stored-member',value:m.id,items:members.map(x=>({value:x.id,label:nameOf(x,ctx),off:!x.active}))})}${statStrip([{label:L('余额','Balance'),value:money(balance),tone:balance<1000?'warn':''},{label:L('会员','Member'),value:nameOf(m,ctx),sub:m.id}])}${balance<1000?banner({tone:'warn',text:L('余额不足 ¥10，结账时可能不够付。','Balance is under ¥10 and may not cover a bill.')}):''}${card({title:L('流水','Activity'),body:rows.length?list(rows):stateView({title:L('还没有流水','No activity yet')})})}</div>`;
    if(sv.pending){
      const p=sv.pending;
      return splitView({main,label:L('充值','Top-up'),side:p.state==='done'?resultView({title:L('已入账','Credited'),amount:p.pay+p.gift,text:L('余额 ','Balance ')+money(m.balance),actionsHtml:btn({label:L('完成','Done'),action:'cashier-topup-reset',variant:'primary'})}):`<div class="cashier-stack"><h2>${L('待收款','Awaiting payment')}</h2><div class="cashier-wait"><b class="cashier-big">${money(p.pay)}</b>${qr(ctx,{text:p.id,label:L('收款码（示例）','Payment QR (sample)'),state:'ready'})}<p>${L('收到钱才会入账。','Credited once paid.')}</p></div></div>`,sideFoot:p.state==='done'?'':btn({label:L('取消充值','Cancel'),action:'cashier-topup-reset',size:'lg'})+btn({label:L('模拟已付','Simulate paid'),action:'cashier-topup-paid',data:{member:m.id},variant:'primary',size:'lg'})});
    }
    const noCash=!can('cash')?L('服务员不能收现金','Servers cannot take cash'):shift.state!=='open'?L('先开班才能收现金','Open a shift first'):'';
    return splitView({main,label:L('充值','Top-up'),side:`<div class="cashier-stack"><h2>${L('充值','Top up')}</h2>${m.active?'':banner({tone:'warn',text:L('会员已停用，不能充值。','This member is disabled.')})}${list(topupPlans.map(p=>listRow({icon:'wallet',title:L('充 ','Pay ')+money(p.pay),sub:p.gift?L('送 ','Bonus ')+money(p.gift):L('不送','No bonus'),value:money(p.pay+p.gift),action:'cashier-topup-plan',data:{id:p.id},selected:p.id===sv.plan})))}${payMethods({L,value:sv.method,action:'cashier-topup-method',items:[{id:'scan',label:L('显示收款码','Show QR'),icon:'qr'},{id:'cash',label:L('现金','Cash'),icon:'cash',reason:noCash}]})}${keyValues([[L('收','Collect'),money(plan.pay)],[L('入账','Credited'),money(plan.pay+plan.gift)],[L('充值后余额','New balance'),money(m.balance+plan.pay+plan.gift),'strong']])}<small>${L('储值不能付另一笔储值。','Stored value cannot pay for a top-up.')}</small></div>`,sideFoot:btn({label:L('充值','Top up')+' '+money(plan.pay),action:'cashier-topup',data:{member:m.id},variant:'primary',size:'lg',disabled:!m.active||sv.method==='cash'&&!!noCash})});
  },
  actions:{
    'cashier-stored-member':(el,ctx)=>{sv.pending=null;ctx.go('cashier-stored',{member:el.dataset.value});},
    'cashier-topup-plan'(el,ctx){sv.plan=el.dataset.id;ctx.render();},'cashier-topup-method'(el,ctx){sv.method=el.dataset.value;ctx.render();},
    async 'cashier-topup'(el,ctx){const p=topupPlans.find(x=>x.id===sv.plan),{L}=ctx;if(sv.method==='cash'&&!await ctx.confirm({title:L('收到现金了吗？','Cash received?'),text:L(`请先收 ${money(p.pay)} 现金，再入账。`,`Collect ${money(p.pay)} in cash before crediting.`),ok:L('已收到','Received')}))return;sv.pending={id:nextNo('V'),state:'waiting',method:sv.method,...{pay:p.pay,gift:p.gift}};if(sv.method==='cash')return credit(ctx,el.dataset.member);ctx.render();},
    'cashier-topup-paid':(el,ctx)=>credit(ctx,el.dataset.member),'cashier-topup-reset'(_,ctx){sv.pending=null;ctx.render();},
    async 'cashier-topup-undo'(el,ctx){
      const m=members.find(x=>x.id===el.dataset.member),x=memberLedger[m.id].find(r=>r.id===el.dataset.id),all=x.amount+(x.gift||0),{L}=ctx;
      if(m.balance<all)return ctx.toast('这笔已经用掉一部分，余额不足，不能撤销','Part of it is spent; the balance is too low to reverse');
      if(!await ctx.confirm({title:L('撤销这笔充值？','Reverse this top-up?'),text:L(`会扣回 ${money(all)}，并退还 ${money(x.amount)}。`,`Takes back ${money(all)} and refunds ${money(x.amount)}.`),ok:L('撤销','Reverse'),danger:true}))return;
      if(!await approve(ctx,L(`撤销充值 ${money(x.amount)}`,`Reverse top-up ${money(x.amount)}`)))return;
      if(m.balance<all)return;m.balance-=all;x.state='undone';if(x.method==='cash')shift.cashRefund+=x.amount;ctx.toast('已撤销','Reversed');ctx.render();
    }
  }
});
function credit(ctx,id){const p=sv.pending,m=members.find(x=>x.id===id);if(!p||p.state==='done')return;m.balance+=p.pay+p.gift;memberLedger[m.id].push({id:p.id,type:'topup',amount:p.pay,gift:p.gift,method:p.method,time:'12-28 '+now(),state:'done'});shift.sales[p.method]=(shift.sales[p.method]||0)+p.pay;shift.count++;if(p.method==='cash')shift.cashIn+=p.pay;p.state='done';ctx.render();}

// —— C17 ——
const pr={tab:'promos',id:'',filter:'all',code:'',hit:null,error:''};
const promosPage=makePage({route:'cashier-promos',title:['优惠活动与券核销','Offers & coupons'],entry:{place:'manage'},back:'manage',fill:true,offline:['离线中，不能改活动，也不能核销券。','Offline. Offers and redemption are unavailable.'],empty:['还没有活动','No offers yet','新增一个活动，结账时就能选。','Create one to use at checkout.'],
  head:ctx=>btn({label:ctx.L('新增活动','New offer'),icon:'plus',action:'cashier-promo-new',variant:'primary',disabled:!can('promoEdit')||!ctx.online||sceneOf('cashier-promos')==='offline'}),
  enter({params}){pr.tab=params.tab==='redeem'?'redeem':'promos';pr.hit=null;pr.error='';},
  body(ctx,{offline}){
    const {L}=ctx,top=tabs({label:L('优惠','Offers'),action:'cashier-promo-tab',value:pr.tab,items:[['promos',L('活动','Offers'),promos.length],['redeem',L('券核销','Redeem coupon')]]});
    if(pr.tab==='redeem'){
      const v=pr.hit,say=v&&({ok:[L('可以用','Valid'),'ok',L('有效到 ','Valid until ')+v.until],used:[L('已经用过','Already used'),'bad',v.usedAt||''],expired:[L('已过期','Expired'),'bad',L('到期日 ','Expired on ')+v.until]})[v.state];
      return splitView({main:`<div class="cashier-stack">${top}${card({title:L('输入券码或用扫码枪','Enter or scan a code'),body:`<form id="cashier-redeem" data-form="cashier-redeem"><div class="cashier-stack">${field({label:L('券码','Coupon code'),name:'code',id:'cashier-code',value:pr.code,placeholder:'DEMO-1001',error:pr.error,disabled:offline,attrs:'autocomplete="off"'})}${btn({label:L('查券','Look up'),submit:true,variant:'primary',disabled:offline})}</div></form><small>${L('演示券码：DEMO-1001 可用、DEMO-1002 已用、DEMO-1003 过期','Demo codes: DEMO-1001 valid, 1002 used, 1003 expired')}</small>`})}</div>`,side:v?`<div class="cashier-stack"><h2>${esc(pair(v.title,ctx))}</h2><span>${tag(say[0],say[1])}</span>${keyValues([[L('券码','Code'),v.code],[L('说明','Details'),say[2]]])}</div>`:stateView({icon:'tag',title:L('先查一张券','Look up a coupon')}),sideFoot:v?.state==='ok'?btn({label:L('确认核销','Redeem'),variant:'primary',size:'lg',action:'cashier-redeem-ok',disabled:offline||!can('redeem')}):'',label:L('券','Coupon')});
    }
    const rows=promos.filter(p=>pr.filter==='all'||p.state===pr.filter),p=rows.find(x=>x.id===pr.id)||rows[0],st=x=>tag(L(...promoStates[x.state]),promoStates[x.state][2]);
    const rule=x=>x.min?L(`满 ${money(x.min)} 减 ${money(x.off)}`,`${money(x.off)} off over ${money(x.min)}`):L(`减 ${money(x.off)}`,`${money(x.off)} off`);
    return splitView({label:L('活动详情','Offer details'),main:`<div class="cashier-stack">${top}${chips({label:L('状态','Status'),action:'cashier-promo-filter',value:pr.filter,items:[{value:'all',label:L('全部','All')},...Object.entries(promoStates).map(([v,[a,b]])=>({value:v,label:L(a,b),count:promos.filter(x=>x.state===v).length}))]})}${card({flush:true,body:rows.length?list(rows.map(x=>listRow({icon:'tag',title:pair(x.title,ctx),tags:st(x),sub:`${x.from} – ${x.to}`,action:'cashier-promo-pick',data:{id:x.id},selected:p?.id===x.id}))):stateView({title:L('没有这种状态的活动','No offers in this status')})})}</div>`,
      side:p?`<div class="cashier-stack"><h2>${esc(pair(p.title,ctx))}</h2><span>${st(p)}</span>${keyValues([[L('规则','Rule'),rule(p)],[L('开始','From'),p.from],[L('结束','To'),p.to],[L('用过','Used'),p.used+L(' 次',' times')],[L('一共减了','Total discount'),money(p.saved)]])}${can('promoEdit')?'':`<small>${L('只有主管和店长能改活动。','Only supervisors and managers can change offers.')}</small>`}</div>`:stateView({title:L('选一个活动','Choose an offer')}),
      sideFoot:p&&p.state!=='ended'?btn({label:p.state==='off'?L('重新启用','Enable'):L('停用','Disable'),variant:p.state==='off'?'primary':'danger',size:'lg',action:'cashier-promo-toggle',data:{id:p.id},disabled:offline||!can('promoEdit')}):''});
  },
  actions:{
    'cashier-promo-tab'(el,ctx){pr.tab=el.dataset.value;ctx.render();},'cashier-promo-filter'(el,ctx){pr.filter=el.dataset.value;ctx.render();},'cashier-promo-pick'(el,ctx){pr.id=el.dataset.id;ctx.render();revealSide();},
    async 'cashier-promo-toggle'(el,ctx){const p=promos.find(x=>x.id===el.dataset.id),{L}=ctx;if(p.state!=='off'&&!await ctx.confirm({title:L('停用这个活动？','Disable this offer?'),text:L('已经用它结过的账不变。','Settled bills are not affected.'),ok:L('停用','Disable'),danger:true}))return;p.state=p.state!=='off'?'off':p.from>today?'soon':'live';ctx.render();},
    'cashier-promo-new':(_,ctx)=>promoForm(ctx),
    async 'cashier-redeem-ok'(_,ctx){if(!await ctx.confirm({title:ctx.L('核销这张券？','Redeem this coupon?'),text:ctx.L('核销后不能再用。','It cannot be used again.'),ok:ctx.L('核销','Redeem')}))return;Object.assign(pr.hit,{state:'used',usedAt:'12-28 '+now()});ctx.toast('已核销（演示）','Redeemed (demo)');ctx.render();}
  },
  forms:{
    'cashier-redeem'(v,ctx){pr.code=v.code.trim().toUpperCase();pr.hit=vouchers.find(x=>x.code===pr.code)||null;pr.error=pr.hit?'':ctx.L('没有这张券，请核对券码','No such coupon. Check the code');ctx.render();},
    'cashier-promo-save'(v,ctx){const {L}=ctx,min=toFen(v.min),off=toFen(v.off),err=!v.title.trim()?{title:L('请填名称','Enter a name')}:min==null?{min:L('金额不对','Invalid amount')}:!off||min&&off>min?{off:L('减的金额要大于 0，且不超过门槛','Must be above 0 and within the minimum')}:!v.from||!v.to||v.to<v.from?{to:L('结束不能早于开始','End date is before the start')}:null;if(err)return promoForm(ctx,v,err);const id=nextNo('a');promos.unshift({id,title:[v.title.trim(),v.title.trim()],from:v.from,to:v.to,min,off,state:v.from>today?'soon':v.to<today?'ended':'live',used:0,saved:0});pr.id=id;pr.filter='all';pr.tab='promos';demo.scenes['cashier-promos']='normal';ctx.closeDrawer();ctx.toast('已新增','Created');ctx.render();}
  }
});
function promoForm(ctx,v={from:today,to:'2027-01-31'},err={}){const {L}=ctx;ctx.drawer({title:L('新增活动','New offer'),body:`<form id="cashier-promo" data-form="cashier-promo-save" novalidate>${formGrid(field({label:L('名称','Name'),name:'title',value:v.title||'',error:err.title,required:true,wide:true,attrs:'maxlength="24"'})+field({label:L('满多少','Minimum'),name:'min',value:v.min||'100',unit:'¥',error:err.min,attrs:'inputmode="decimal"'})+field({label:L('减多少','Discount'),name:'off',value:v.off||'5',unit:'¥',error:err.off,attrs:'inputmode="decimal"'})+field({label:L('开始','From'),name:'from',type:'date',value:v.from})+field({label:L('结束','To'),name:'to',type:'date',value:v.to,error:err.to}))}</form>`,footer:btn({label:L('保存','Save'),submit:true,form:'cashier-promo',variant:'primary'})});}
export const memberPages=[membersPage,storedPage,promosPage];
