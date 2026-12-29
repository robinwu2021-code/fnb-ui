// C 组的演示数据：全是编的，刷新后恢复。金额是分；手机号一律打码。
import {dishes} from '../../menu.mjs';
import {quote,refundable,refundForPicks} from './calc.mjs';

let seq=100;export const nextNo=prefix=>prefix+String(++seq).padStart(4,'0');
const dishLines=(list,status='served')=>list.map(([name,qty,more],i)=>{const d=dishes.find(x=>x.name===name)||{id:name,name,en:name,price:1000};return {id:'l'+(i+1),dishId:d.id,name:d.name,en:d.en,unit:d.price,qty,spec:'',note:'',status,refunded:0,...more};});

// —— 收款方式 ——
export const methods=[
  {id:'cash',name:'现金',en:'Cash',icon:'cash'},{id:'scan',name:'扫顾客码',en:'Scan customer code',icon:'qr'},{id:'storeqr',name:'显示收款码',en:'Show QR',icon:'qr'},
  {id:'card',name:'用手持机刷卡',en:'Card on handheld',icon:'card'},{id:'stored',name:'储值卡',en:'Stored value',icon:'wallet'},{id:'link',name:'付款连结',en:'Payment link',icon:'receipt'},{id:'other',name:'其他登记',en:'Record other',icon:'note'}
];
export const methodName=(id,ctx)=>{const m=methods.find(x=>x.id===id);return m?ctx.L(m.name,m.en):id;};

// —— 会员与优惠 ——
export const members=[
  {id:'M1001',name:'王女士',en:'Ms Wang',phone:'138****2046',level:['金卡','Gold'],percent:5,points:1280,balance:50000,visits:23,spent:486200,last:'2026-12-20',active:true,note:'不吃香菜',noteEn:'No coriander'},
  {id:'M1002',name:'李先生',en:'Mr Li',phone:'139****7713',level:['银卡','Silver'],percent:5,points:420,balance:6000,visits:8,spent:121500,last:'2026-12-11',active:true,note:''},
  {id:'M1003',name:'赵女士',en:'Ms Zhao',phone:'137****0958',level:['普通','Basic'],percent:5,points:60,balance:0,visits:2,spent:23800,last:'2026-10-02',active:true,note:''},
  {id:'M1004',name:'孙先生',en:'Mr Sun',phone:'136****3321',level:['银卡','Silver'],percent:5,points:0,balance:3000,visits:5,spent:60200,last:'2026-03-18',active:false,note:'本人要求停用',noteEn:'Disabled on request'}
];
export const memberLedger={
  M1001:[{id:'V1',type:'topup',amount:50000,gift:5000,time:'12-01 18:22',state:'done'},{id:'V2',type:'spend',amount:-23500,time:'12-08 12:40',state:'done'},{id:'V3',type:'spend',amount:-31500,time:'12-14 19:05',state:'done'},{id:'V4',type:'topup',amount:50000,gift:0,time:'12-20 11:58',state:'done'}],
  M1002:[{id:'V5',type:'topup',amount:10000,gift:0,time:'11-20 12:10',state:'done'},{id:'V6',type:'spend',amount:-4000,time:'12-11 12:31',state:'done'}],M1003:[],M1004:[{id:'V7',type:'topup',amount:3000,gift:0,time:'01-08 18:00',state:'done'}]
};
export const topupPlans=[{id:'p1',pay:20000,gift:0},{id:'p2',pay:50000,gift:5000},{id:'p3',pay:100000,gift:15000}];
export const coupons=[
  {id:'c1',title:'满200减10',en:'¥10 off ¥200',min:20000,off:1000,until:'2026-12-31'},
  {id:'c2',title:'满100减5（会员券）',en:'¥5 off ¥100 (member)',min:10000,off:500,until:'2027-01-15',member:true},
  {id:'c3',title:'汤羹立减8元',en:'¥8 off soups',min:0,off:800,until:'2027-01-31',alone:true},
  {id:'c4',title:'满150减20',en:'¥20 off ¥150',min:15000,off:2000,until:'2026-12-20',expired:true}
];
export const activities=[{id:'a1',title:'午市满100减5',en:'Lunch ¥5 off ¥100',min:10000,off:500}];

// —— 订单 ——
export const orderTypes=[['dinein','堂食','Dine-in'],['prepaid','先付','Prepaid'],['takeout','外带','Takeout'],['delivery','外送','Delivery']];
function closed({id,type='dinein',place,placeEn=place,guests=2,time,items,pay=[['scan',1]],refunds=[],invoice='none',by=['林晓','Lin Xiao']}){
  const lines=dishLines(items),bill=quote(lines);let left=bill.due;
  const payments=pay.map(([method,part],i)=>{const amount=i===pay.length-1?left:Math.round(bill.due*part);left-=amount;return {id:id+'-P'+(i+1),method,amount,time};});
  return {id,type,place,placeEn,guests,time,lines,bill,payments,refunds,invoice,by,done:true};
}
export const orders=[
  closed({id:'D1228-0031',place:'B03',guests:4,time:'12:46',items:[['宫保鸡丁',1],['水煮鱼',1],['米饭',4]],pay:[['cash',.4],['scan',1]],invoice:'issued'}),
  closed({id:'D1228-0028',place:'C01',time:'12:21',items:[['麻婆豆腐',1],['小炒黄牛肉',1],['米饭',2]]}),
  closed({id:'D1228-0026',type:'prepaid',place:'A08',time:'12:12',items:[['酸菜鱼',1],['米饭',2]],pay:[['card',1]]}),
  closed({id:'T1228-0012',type:'takeout',place:'外带 T12',placeEn:'Takeout T12',guests:1,time:'12:05',items:[['宫保鸡丁',1],['米饭',1]]}),
  closed({id:'W1228-0007',type:'delivery',place:'外送 W07',placeEn:'Delivery W07',guests:1,time:'11:52',items:[['小炒黄牛肉',1],['夫妻肺片',1]],pay:[['platform',1]]}),
  closed({id:'D1228-0019',place:'A05',guests:3,time:'11:40',items:[['水煮鱼',1],['夫妻肺片',1],['米饭',3]],pay:[['cash',1]]})
];
{const o=orders[1],amount=refundForPicks(o,{l3:1});o.lines[2].refunded=1;o.refunds.push({id:'R1228-0002',order:o.id,amount,time:'12:35',reason:['少上菜','Missing item'],by:['周岚','Zhou Lan'],state:'done',legs:[{payment:o.payments[0].id,method:'scan',amount,state:'done'}],picks:{l3:1}});}
{const o=orders[5],amount=refundable(o);o.lines.forEach(l=>l.refunded=l.qty);o.refunds.push({id:'R1228-0001',order:o.id,amount,time:'11:58',reason:['顾客不满意','Guest unhappy'],by:['陈明','Chen Ming'],state:'done',legs:[{payment:o.payments[0].id,method:'cash',amount,state:'done'}],picks:{}});}
/** 进行中但不在桌上的单：先付待付款、外带、外送。桌上的由页面从 ctx.data 取。 */
export const openOrders=[
  {id:'T1228-0015',type:'takeout',place:'外带 T15',placeEn:'Takeout T15',guests:1,time:'12:58',lines:dishLines([['酸菜鱼',1],['米饭',1]],'cooking'),payments:[],refunds:[],by:['林晓','Lin Xiao']},
  {id:'W1228-0009',type:'delivery',place:'外送 W09',placeEn:'Delivery W09',guests:1,time:'12:55',lines:dishLines([['麻婆豆腐',1],['米饭',2]],'cooking'),payments:[],refunds:[],by:['平台','Platform'],platform:true}
];
for(const o of openOrders){o.bill=quote(o.lines);if(o.platform)o.payments.push({id:o.id+'-P1',method:'platform',amount:o.bill.due,time:o.time});}
export const payState=o=>{
  if(o.voided)return ['已作废','Voided','neutral'];if(o.unsure)return ['待确认','Unconfirmed','warn'];
  const paid=o.payments.reduce((n,p)=>n+p.amount,0),live=o.refunds.filter(r=>r.state!=='failed'&&r.state!=='rejected'),back=live.reduce((n,r)=>n+r.amount,0);
  if(!paid)return ['待付款','Unpaid','warn'];
  return back>=paid?['已退款','Refunded','neutral']:back?['部分退款','Part refunded','info']:['已付款','Paid','ok'];
};
export const findOrder=id=>[...orders,...openOrders].find(o=>o.id===id);

// —— 异常与没结的账单 ——
export const exceptionKinds={
  kitchen:['没送到厨房','Not sent to kitchen','超过 1 小时没送到厨房，先问厨房有没有在做。','Not in the kitchen for over an hour. Check with the kitchen first.'],
  shortage:['缺货没退成钱','Shortage not refunded','厨房缺货停做，但付过的钱还没退。','The dish was stopped, but the guest has not been refunded.'],
  elsewhere:['已在别处退款','Refunded elsewhere','这张单已经直接退款，厨房不会自动停。先通知厨房，再按结束。','Refunded directly. The kitchen does not stop by itself; tell them, then close this.'],
  preorder:['预点的菜没送厨房','Pre-order not sent','预约的客人到店了，预点的菜没能自动送到厨房。','The guest arrived, but the pre-ordered dishes were not sent.'],
  other:['其他异常','Other','请看这张单的明细。','See the order details.']
};
export const exceptions=[
  {id:'E1',kind:'kitchen',place:'A02',time:'11:48',lines:dishLines([['麻婆豆腐',2]])},
  {id:'E2',kind:'shortage',place:'C01',time:'12:21',order:'D1228-0028',lines:dishLines([['小炒黄牛肉',1]])},
  {id:'E3',kind:'elsewhere',place:'外带 T12',placeEn:'Takeout T12',time:'12:09',order:'T1228-0012',lines:dishLines([['宫保鸡丁',1]])},
  {id:'E4',kind:'preorder',place:'V02',time:'12:30',lines:dishLines([['水煮鱼',1],['夫妻肺片',1]])},
  {id:'E5',kind:'other',place:'外送 W07',placeEn:'Delivery W07',time:'11:55',order:'W1228-0007',lines:dishLines([['夫妻肺片',1]])}
];
/** 客人走了还没结的账单；补收走同一个结账弹窗，键以 U- 开头。 */
export const unpaidChecks=[
  {id:'U-0021',place:'B05',guests:2,date:'12-27',time:'20:48',lines:dishLines([['宫保鸡丁',1],['米饭',2]]),state:'open'},
  {id:'U-0018',place:'C02',guests:4,date:'12-27',time:'19:32',lines:dishLines([['水煮鱼',1],['夫妻肺片',1],['米饭',4]]),state:'open'}
];

// —— 班次 ——
export const shift={state:'open',id:'S1228-A',by:['林晓','Lin Xiao'],register:['1号收银台','Register 01'],opened:'10:30',closedAt:'',float:50000,cashIn:46800,cashRefund:0,sales:{cash:46800,scan:128600,card:36200,stored:12000,other:4500},count:18,moves:[{id:'mv1',kind:'in',amount:10000,reason:['补零钱','Added change'],time:'11:05',by:['林晓','Lin Xiao']},{id:'mv2',kind:'out',amount:3500,reason:['买冰块','Bought ice'],time:'12:20',by:['林晓','Lin Xiao']}],unsynced:0,counts:{},reason:''};
export const shifts=[
  {id:'S1228-0',by:['张敏','Zhang Min'],register:['2号收银台','Register 02'],time:'09:00–14:00',cash:62400,diff:0,state:'closed'},
  {id:'S1228-A',by:['林晓','Lin Xiao'],register:['1号收银台','Register 01'],time:'10:30–',cash:0,diff:0,state:'open',live:true}
];
export const cardBatches=[{id:'BT-0041',terminal:'N5 · 01',count:9,amount:86200,unsure:0,state:'open'},{id:'BT-0040',terminal:'N5 · 02',count:4,amount:31800,unsure:1,state:'open'},{id:'BT-0039',terminal:'N5 · 01',count:12,amount:105400,unsure:0,state:'settled'}];

// —— 赠菜 ——
export const gifts=[
  {id:'G1',date:'2026-12-28',time:'12:18',place:'A03',dish:['米饭','Steamed rice'],qty:2,price:600,cost:120,who:['林晓','Lin Xiao'],approver:['周岚','Zhou Lan'],reason:['上菜慢','Slow service']},
  {id:'G2',date:'2026-12-28',time:'11:50',place:'B03',dish:['酸梅汤','Plum drink'],qty:1,price:1200,cost:null,who:['张敏','Zhang Min'],approver:['陈明','Chen Ming'],reason:['老顾客','Regular guest']},
  {id:'G3',date:'2026-12-27',time:'19:20',place:'V01',dish:['红糖糍粑','Brown sugar rice cake'],qty:1,price:2200,cost:640,who:['林晓','Lin Xiao'],approver:['陈明','Chen Ming'],reason:['生日','Birthday']},
  {id:'G4',date:'2026-12-27',time:'18:42',place:'A06',dish:['米饭','Steamed rice'],qty:3,price:900,cost:180,who:['张敏','Zhang Min'],approver:['周岚','Zhou Lan'],reason:['上菜慢','Slow service']}
];

// —— 日报与报表 ——
export const today='2026-12-28',yesterday='2026-12-27';
const hours=['11','12','13','17','18','19','20','21'];
export const daily={
  [today]:{sales:789700,orders:56,guests:140,refunds:15000,discount:8600,byHour:[163400,398900,227400,0,0,0,0,0],pay:{cash:109200,scan:440600,card:223400,stored:12000,other:4500},closed:false},
  [yesterday]:{sales:863400,orders:61,guests:158,refunds:12800,discount:31500,byHour:[61200,158300,74200,48100,176500,201300,109400,34400],pay:{cash:142300,scan:486100,card:170800,stored:52200,other:12000},closed:false},
  '2026-12-26':{sales:917200,orders:66,guests:171,refunds:0,discount:28400,byHour:[58200,171000,69800,51200,189400,226800,118600,32200],pay:{cash:150200,scan:512600,card:186400,stored:58000,other:10000},closed:true,by:['陈明','Chen Ming'],at:'12-27 04:12'},
  '2026-12-25':{sales:1184600,orders:79,guests:213,refunds:8800,discount:52700,byHour:[72300,183400,96200,88700,241900,268400,171500,62200],pay:{cash:188600,scan:684900,card:221100,stored:76000,other:14000},closed:true,by:['周岚','Zhou Lan'],at:'12-26 04:08'}
};
for(const d of Object.values(daily))d.hours=hours;
export const topDishes=[['水煮鱼',18],['宫保鸡丁',26],['小炒黄牛肉',14],['酸菜鱼',12],['麻婆豆腐',21],['米饭',96]].map(([name,qty])=>{const d=dishes.find(x=>x.name===name);return {name,en:d?.en||name,qty,amount:qty*(d?.price||0)};}).sort((a,b)=>b.amount-a.amount);
/** 某一天的排行：按当天营业额缩放昨天的份数（演示）。 */
export const topOn=date=>topDishes.map(d=>{const qty=Math.max(1,Math.round(d.qty*daily[date].sales/daily[yesterday].sales));return {...d,qty,amount:d.amount/d.qty*qty};}).sort((a,b)=>b.amount-a.amount);
/** 刚收完的一单记进今天的日报。 */
export function addToToday(due,guests,payments,bucket,hour){const d=daily[today],i=hours.indexOf(hour);d.sales+=due;d.orders++;d.guests+=guests;d.byHour[i<0?2:i]+=due;for(const p of payments)d.pay[bucket(p.method)]=(d.pay[bucket(p.method)]||0)+p.amount;}
export const reports={
  day:{labels:hours.map(h=>h+':00'),values:daily[yesterday].byHour,before:817200},
  week:{labels:['12-21','12-22','12-23','12-24','12-25','12-26','12-27'],values:[742100,698300,711900,1036200,1184600,917200,863400],before:5786000},
  month:{labels:['第1周','第2周','第3周','第4周'],labelsEn:['Week 1','Week 2','Week 3','Week 4'],values:[4986200,5204900,5786000,6153700],before:20814000}
};
export const losses=[{kind:['退菜','Voided dishes'],count:7,amount:38600},{kind:['赠送','Gifts'],count:9,amount:21400},{kind:['缺货退款','Shortage refunds'],count:2,amount:13600},{kind:['作废账单','Voided bills'],count:1,amount:9450}];

// —— 餐饮日结 ——
export const dayIssues=[
  {id:'i1',kind:['桌台还没结','Open tables'],title:['V01 · 客人还没结帐','V01 · Not settled'],go:'tables',table:'V01'},
  {id:'i2',kind:['没结的账单','Unsettled bills'],title:['B05 · 客人已离开','B05 · Guests left'],go:'cashier-exceptions',params:{tab:'unpaid'}},
  {id:'i3',kind:['退菜待审','Voids to review'],title:['A02 · 麻婆豆腐 ×1','A02 · Mapo tofu ×1'],go:'front-returns'},
  {id:'i4',kind:['订单异常','Order issues'],title:['没送到厨房 · 1 件','Not sent to kitchen · 1'],go:'cashier-exceptions'},
  {id:'i5',kind:['外带待收款','Unpaid takeout'],title:['外带 T31 · 待收款','Takeout T31 · Unpaid'],go:'front-takeout'}
].map(i=>({...i,done:false,carry:null}));

// —— 活动与券 ——
export const promoStates={soon:['未开始','Scheduled','info'],live:['进行中','Live','ok'],ended:['已结束','Ended','neutral'],off:['停用','Disabled','warn']};
export const promos=[
  {id:'a1',title:['午市满100减5','Lunch ¥5 off ¥100'],from:'2026-12-01',to:'2026-12-31',min:10000,off:500,state:'live',used:214,saved:107000},
  {id:'a2',title:['新年满300减30','New Year ¥30 off ¥300'],from:'2027-01-01',to:'2027-01-07',min:30000,off:3000,state:'soon',used:0,saved:0},
  {id:'a3',title:['冬至汤羹减8元','Solstice ¥8 off soups'],from:'2026-12-20',to:'2026-12-22',min:0,off:800,state:'ended',used:58,saved:46400},
  {id:'a4',title:['会员日满200减15','Member day ¥15 off ¥200'],from:'2026-12-01',to:'2026-12-31',min:20000,off:1500,state:'off',used:32,saved:48000}
];
/** 核销用的示例券码。 */
export const vouchers=[
  {code:'DEMO-1001',title:['满200减10','¥10 off ¥200'],state:'ok',until:'2026-12-31'},
  {code:'DEMO-1002',title:['满100减5','¥5 off ¥100'],state:'used',until:'2026-12-31',usedAt:'12-26 12:33'},
  {code:'DEMO-1003',title:['满150减20','¥20 off ¥150'],state:'expired',until:'2026-12-20'}
];
