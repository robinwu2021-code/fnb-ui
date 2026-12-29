// C12 餐饮日报、C13 经营报表、C14 赠菜纪录。
import {esc,money,btn,tag,banner,stateView,tabs,chips,card,keyValues,statStrip,dataTable,dateSwitcher,progress,list,listRow} from '../../components/index.mjs';
import {makePage,nameOf,bars} from './common.mjs';
import {daily,today,topDishes,topOn,reports,losses,gifts,methodName} from './data.mjs';
import {changeRate} from './calc.mjs';

const pair=(x,ctx)=>ctx.L(...x),yuan=n=>Math.round(n/100).toLocaleString('en-US'),days=Object.keys(daily);
const link=(route,label,params)=>btn({label,action:'page-open',data:{route,params:params?JSON.stringify(params):null}});
const payRows=(pay,ctx)=>{const total=Object.values(pay).reduce((a,b)=>a+b,0);return `<div class="cashier-stack">${Object.entries(pay).map(([k,v])=>`<div class="cashier-share"><div class="cashier-between"><span>${esc(methodName(k,ctx))}</span><b>${money(v)} <small>${total?Math.round(v/total*100):0}%</small></b></div>${progress({value:total?v/total*100:0,label:methodName(k,ctx)})}</div>`).join('')}</div>`;};

let date='';
const dailyPage=makePage({route:'cashier-daily',title:['餐饮日报','Daily report'],entry:{place:'manage'},shell:'manage',need:'reports',offline:['离线中，数字是上次连线时的。','Offline. Figures are from the last sync.'],empty:['这一天没有营业','No business this day'],
  enter({params}){date=days.includes(params.date)?params.date:today;},
  body(ctx){
    const {L}=ctx,d=daily[date],i=days.indexOf(date),before=daily[days[i+1]],isToday=date===today,rate=before&&!isToday?changeRate(d.sales,before.sales):null;
    return `<div class="cashier-between">${dateSwitcher({text:date,action:'cashier-daily-move',L,nextDisabled:i===0})}<span>${tag(...(d.closed?[L('已日结','Closed'),'ok']:isToday?[L('营业中','In business'),'info']:[L('还没日结','Not closed'),'warn']))}</span></div>
    ${isToday?banner({text:L('今天还在营业，数字会变。','Still in business. Figures will change.')}):d.closed?'':banner({tone:'warn',text:L('这一天还没日结，数字可能再变。','This day is not closed. Figures may change.'),actionHtml:btn({label:L('去日结','Close day'),action:'page-open',data:{route:'cashier-day-close'},variant:'text',size:'sm'})})}
    ${statStrip([{label:L('营业额','Sales'),value:money(d.sales),sub:rate==null?'':L('比前一天 ','vs. day before ')+(rate>0?'+':'')+rate+'%'},{label:L('单数','Orders'),value:String(d.orders)},{label:L('客数','Guests'),value:String(d.guests)},{label:L('每位平均','Per guest'),value:money(Math.round(d.sales/d.guests))}])}
    ${card({title:L('各时段营业额（元）','Sales by hour (¥)'),body:bars(ctx,{label:L('各时段营业额','Sales by hour'),items:d.hours.map((h,k)=>({label:h+':00',value:d.byHour[k],text:d.byHour[k]?yuan(d.byHour[k]):''}))})})}
    <div class="cashier-cols">${card({title:L('卖得最好的菜','Top dishes'),body:list(topOn(date).slice(0,5).map((x,k)=>listRow({title:`${k+1}. ${nameOf(x,ctx)}`,sub:`${x.qty} ${L('份','sold')}`,value:money(x.amount)})))})}${card({title:L('各种收款','By payment'),body:payRows(d.pay,ctx)})}</div>
    ${card({title:L('退款与优惠','Refunds & offers'),extra:btn({label:L('赠菜纪录','Gift log'),action:'page-open',data:{route:'cashier-gifts'},variant:'text',size:'sm'}),body:keyValues([[L('退款','Refunds'),money(-d.refunds)],[L('优惠','Offers'),money(-d.discount)],[L('日结签核','Signed off by'),d.closed?`${pair(d.by,ctx)} · ${d.at}`:L('还没签核','Not signed off')]])})}`;
  },
  actions:{'cashier-daily-move'(el,ctx){date=days[Math.min(days.length-1,Math.max(0,days.indexOf(date)-Number(el.dataset.delta)))];ctx.render();}}
});

const rp={tab:'sales',range:'week'};
const reportsPage=makePage({route:'cashier-reports',title:['经营报表','Business reports'],entry:{place:'manage'},shell:'manage',need:'reports',offline:['离线中，数字是上次连线时的。','Offline. Figures are from the last sync.'],states:[['plan','方案不含','Not in plan']],empty:['这段时间没有营业','No sales in this period'],
  body(ctx,{scene}){
    const {L,s}=ctx,r=reports[rp.range],total=r.values.reduce((a,b)=>a+b,0),labels=s.lang==='en'&&r.labelsEn||r.labels,rate=changeRate(total,r.before),scale=total/reports.day.values.reduce((a,b)=>a+b,0);
    const head=`<div class="cashier-between">${tabs({label:L('报表','Reports'),action:'cashier-reports-tab',value:rp.tab,items:[['sales',L('营业','Sales')],['rank',L('排行','Ranking')],['loss',L('损耗','Losses')],['more',L('进阶','Advanced')],['pay',L('收款','Payments')]]})}${chips({label:L('时段','Period'),action:'cashier-reports-range',value:rp.range,items:[['day','昨天','Yesterday'],['week','最近7天','Last 7 days'],['month','最近4周','Last 4 weeks']].map(([v,a,b])=>({value:v,label:L(a,b)}))})}</div>`;
    const locked=card({body:stateView({icon:'lock',title:L('目前的方案不含这一项','Not included in your plan'),text:L('进阶报表有时段对比、回头客和毛利。升级方案后就能看。','Advanced reports include comparisons, returning guests and margins. Upgrade to view.')})});
    if(scene==='plan')return head+locked;
    const views={
      sales:()=>statStrip([{label:L('营业额','Sales'),value:money(total),sub:L('比上一期 ','vs. previous ')+(rate>0?'+':'')+rate+'%'},{label:L('单数','Orders'),value:String(Math.round(61*scale))},{label:L('每单平均','Per order'),value:money(Math.round(total/Math.round(61*scale)))}])+card({title:L('营业额（元）','Sales (¥)'),body:bars(ctx,{label:L('营业额','Sales'),items:labels.map((label,i)=>({label,value:r.values[i],text:yuan(r.values[i])}))})}),
      rank:()=>dataTable({label:L('菜品排行','Dish ranking'),rows:topDishes.map((x,i)=>({id:i,no:i+1,name:nameOf(x,ctx),qty:Math.round(x.qty*scale),amount:Math.round(x.amount*scale)})),cols:[{key:'no',label:'#'},{key:'name',label:L('菜品','Dish')},{key:'qty',label:L('份数','Sold'),align:'right'},{key:'amount',label:L('金额','Amount'),align:'right',cell:x=>money(x.amount)}]}),
      loss:()=>dataTable({label:L('损耗','Losses'),rows:losses.map((x,i)=>({id:i,kind:pair(x.kind,ctx),count:Math.max(1,Math.round(x.count*scale/7)),amount:Math.round(x.amount*scale/7)})),cols:[{key:'kind',label:L('项目','Item')},{key:'count',label:L('次数','Count'),align:'right'},{key:'amount',label:L('金额','Amount'),align:'right',cell:x=>money(x.amount)}]})+`<div>${link('cashier-gifts',L('看赠菜纪录','Gift log'))}</div>`,
      more:()=>locked,
      pay:()=>card({title:L('各种收款','By payment'),body:payRows(Object.fromEntries(Object.entries(daily[days[1]].pay).map(([k,v])=>[k,Math.round(v*scale)])),ctx)})
    };
    return head+views[rp.tab]();
  },
  actions:{'cashier-reports-tab'(el,ctx){rp.tab=el.dataset.value;ctx.render();},'cashier-reports-range'(el,ctx){rp.range=el.dataset.value;ctx.render();}}
});

const gf={date:'all',who:'all',dish:'all'};
const giftsPage=makePage({route:'cashier-gifts',title:['赠菜纪录','Gift log'],entry:{place:'manage'},shell:'manage',need:'reports',offline:['离线中，只有已经读到的纪录。','Offline. Showing records already loaded.'],empty:['没有赠菜纪录','No gifts recorded'],
  body(ctx){
    const {L}=ctx,uniq=f=>[...new Set(gifts.map(f))],rows=gifts.filter(g=>(gf.date==='all'||g.date===gf.date)&&(gf.who==='all'||g.who[0]===gf.who)&&(gf.dish==='all'||g.dish[0]===gf.dish));
    const filter=(key,label,items)=>chips({label,action:'cashier-gifts-filter',data:{key},value:gf[key],items:[{value:'all',label:L('全部','All')+' · '+label},...items]});
    const cost=rows.reduce((n,g)=>n+(g.cost||0),0),unknown=rows.filter(g=>g.cost==null).length;
    return `${filter('date',L('日期','Date'),uniq(g=>g.date).map(v=>({value:v,label:v})))}${filter('who',L('谁送的','Given by'),uniq(g=>g.who[0]).map(v=>({value:v,label:pair(gifts.find(g=>g.who[0]===v).who,ctx)})))}${filter('dish',L('菜品','Dish'),uniq(g=>g.dish[0]).map(v=>({value:v,label:pair(gifts.find(g=>g.dish[0]===v).dish,ctx)})))}
    ${statStrip([{label:L('赠送','Gifts'),value:rows.reduce((n,g)=>n+g.qty,0)+L(' 份','')},{label:L('按售价','At menu price'),value:money(rows.reduce((n,g)=>n+g.price,0))},{label:L('按成本','At cost'),value:money(cost),sub:unknown?L(`${unknown} 笔成本未知，没算进去`,`${unknown} without cost, excluded`):''}])}
    ${dataTable({label:L('赠菜纪录','Gift log'),rows,empty:L('这个条件下没有纪录','No records match'),cols:[{key:'date',label:L('日期','Date'),cell:g=>esc(g.date.slice(5)+' '+g.time)},{key:'place',label:L('桌','Table')},{key:'dish',label:L('菜品','Dish'),cell:g=>esc(pair(g.dish,ctx)+' ×'+g.qty)},{key:'price',label:L('售价','Price'),align:'right',cell:g=>money(g.price)},{key:'cost',label:L('成本','Cost'),align:'right',cell:g=>g.cost==null?tag(L('未知','Unknown'),'warn'):money(g.cost)},{key:'who',label:L('谁送的','Given by'),cell:g=>esc(pair(g.who,ctx))},{key:'approver',label:L('授权','Approved by'),cell:g=>esc(pair(g.approver,ctx))},{key:'reason',label:L('原因','Reason'),cell:g=>esc(pair(g.reason,ctx))}]})}`;
  },
  actions:{'cashier-gifts-filter'(el,ctx){gf[el.dataset.key]=el.dataset.value;ctx.render();}}
});
export const reportPages=[dailyPage,reportsPage,giftsPage];
