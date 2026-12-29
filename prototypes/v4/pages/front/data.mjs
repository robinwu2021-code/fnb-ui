// 堂食前台演示数据：刷新后恢复。文字写 [中, 英]；金额是分；手机号打码。
import {addItem} from '../../model.mjs';
import {makeOrder} from './rules.mjs';
export const clock=(plus=0)=>new Date(Date.now()+plus*60000).toTimeString().slice(0,5);
let serial=100;
export const nextNo=()=>++serial;

// —— 桌台与桌单 ——
const mildFull='标准 / Regular · 微辣 / Mild';
/** 各桌的演示单：[菜名, 份数, 状态, 其他字段]。 */
const seeds={
  A03:[['宫保鸡丁',1,'new',{spec:mildFull}],['米饭',4,'new'],['小炒黄牛肉',1,'ready',{batch:1}],['酸菜鱼',1,'cooking',{batch:1,rushed:1}],['蒜蓉西兰花',1,'sent',{batch:1,short:true}],['麻婆豆腐',1,'sent',{batch:2}],['番茄蛋汤',1,'hold',{batch:2,later:true}],['夫妻肺片',1,'served',{batch:1}],['酸梅汤',2,'served',{batch:1,gift:true,giftReason:['老客人','Regular guest']}],['拍黄瓜',1,'void',{batch:1,reason:['客人不要','Guest changed mind']}]],
  A02:[['麻婆豆腐',2,'served'],['米饭',2,'served'],['鲜榨橙汁',2,'ready']],
  B02:[['水煮鱼',1,'served',{spec:mildFull}],['拍黄瓜',1,'served'],['米饭',4,'served']],
  V01:[['小炒黄牛肉',2,'cooking',{voidPending:true,id:'V01-beef'}],['宫保鸡丁',1,'served',{spec:mildFull}],['米饭',6,'sent']],
  C03:[['酸梅汤',1,'new']],
  C02:[['酸菜鱼',1,'served'],['米饭',3,'served'],['酸梅汤',3,'served']]
};
export function seedOrders(tables,dishes){
  const orders=Object.fromEntries(tables.map(t=>[t.id,makeOrder(t.id,t.guests||t.seats)]));
  for(const [id,rows] of Object.entries(seeds)){
    if(!orders[id])continue;const {lines}=orders[id];
    for(const [name,qty,status,more={}] of rows){const d=dishes.find(x=>x.name===name);if(!d)continue;const {spec='',...rest}=more;addItem(lines,d,{qty,spec});Object.assign(lines.at(-1),{status,batch:status==='new'?0:1},rest);}
    orders[id].batch=Math.max(0,...lines.map(l=>l.batch||0));
  }
  if(orders.V01){orders.V01.lines.push({id:'V01-bass',dishId:'w1',name:'清蒸鲈鱼',en:'Steamed bass',qty:1,unit:12800,spec:'0.86 kg',note:'',status:'cooking',batch:1,weighed:true});orders.V01.batch=1;}
  if(orders.A02){orders.A02.paid=true;orders.A02.paidRecords=[{id:'PAY-A02-1',label:'本桌账单',en:'Table bill',amount:9870,method:'扫码 / QR',time:'12:05'}];}
  if(orders.A03)orders.A03.paidRecords=[{id:'DEMO-001',label:'上一笔已结清（示例）',en:'Earlier settled bill (sample)',amount:8000,method:'扫码 / QR',time:'12:10'}];
  if(orders.C03)orders.C03.prepay=true;
  return orders;
}

// —— 原因 ——
export const reasons={
  void:[['unwanted','客人不要','Guest changed mind'],['slow','上菜太慢','Too slow'],['quality','菜有问题','Dish problem'],['wrong','点错了','Ordered by mistake'],['other','其他','Other']],
  gift:[['regular','老客人','Regular guest'],['treat','招待','On the house'],['slow','上菜太慢','Slow service'],['dish','菜有问题','Dish problem'],['other','其他','Other']],
  release:[['left','没付钱就离开','Left without paying'],['later','稍后回来付','Will pay later'],['lost','联系不上客人','Cannot reach guest'],['other','其他','Other']],
  move:[['asked','客人要求','Guest request'],['seats','座位不够','Not enough seats'],['broken','桌椅有问题','Table problem'],['other','其他','Other']],
  merge:[['together','一起来的','Same party'],['pay','客人要一起结','Paying together'],['other','其他','Other']],
  split:[['apart','客人要分开结','Paying separately'],['moved','坐到另一桌','Moved seats'],['other','其他','Other']],
  writeoff:[['noshow','客人没来拿','Not collected'],['lost','联系不上客人','Cannot reach guest'],['walked','拿了没付钱','Left without paying'],['other','其他','Other']],
  reject:[['busy','太忙，做不过来','Too busy'],['soldout','菜卖完了','Sold out'],['closed','快打烊了','Closing soon'],['other','其他','Other']]
};
export const reasonOf=(kind,key,other='')=>{const r=reasons[kind].find(x=>x[0]===key);return !r?null:key==='other'?(other.trim()?[other.trim(),other.trim()]:null):[r[1],r[2]];};

// —— 退菜申请 ——  state：pending 待审 / confirming 确认中 / done 已退 / rejected 已驳回 / withdrawn 已撤回
export const returns=[
  {id:'R-1031',table:'V01',lineId:'V01-beef',name:'小炒黄牛肉',en:'Stir-fried Beef',qty:2,amount:13600,reason:['上菜太慢','Too slow'],by:['周敏','Zhou Min'],at:'12:41',state:'pending'},
  {id:'R-1030',table:'B02',name:'夫妻肺片',en:'Spicy Beef Slices',qty:1,amount:3800,reason:['菜有问题','Dish problem'],by:['周敏','Zhou Min'],at:'12:36',state:'confirming'},
  {id:'R-1028',table:'A03',name:'拍黄瓜',en:'Smashed Cucumber',qty:1,amount:1600,reason:['客人不要','Guest changed mind'],by:['林晓','Lin Xiao'],at:'12:22',state:'done',decided:['直接退，不用审核','Voided directly, no review needed']},
  {id:'R-1025',table:'C02',name:'酸菜鱼',en:'Pickled Cabbage Fish',qty:1,amount:7800,reason:['客人不要','Guest changed mind'],by:['周敏','Zhou Min'],at:'12:08',state:'rejected',decided:['店长：菜已经做好，客人同意留下','Manager: dish was ready and the guest kept it']},
  {id:'R-1021',table:'A02',name:'麻婆豆腐',en:'Mapo Tofu',qty:1,amount:2600,reason:['点错了','Ordered by mistake'],by:['周敏','Zhou Min'],at:'11:52',state:'withdrawn',decided:['申请人自己撤回','Withdrawn by requester']}];

// —— 预订 ——  day：0 今天 / 1 明天 / 2 之后；state 同 bookingRow：booked、due、late、seated、noshow、cancelled
export const bookings=[
  {id:'b1',day:0,time:'18:00',name:'陈女士',phone:'138****2216',guests:4,table:'',state:'late',note:'',late:20},
  {id:'b2',day:0,time:'18:30',name:'王先生',phone:'139****0087',guests:5,table:'A06',state:'due',note:'要儿童椅'},
  {id:'b3',day:0,time:'19:30',name:'李总',phone:'137****6620',guests:8,table:'V02',state:'booked',note:'生日，要布置'},
  {id:'b4',day:0,time:'20:00',name:'赵女士',phone:'136****3391',guests:2,table:'',state:'booked',note:''},
  {id:'b5',day:0,time:'12:00',name:'孙先生',phone:'135****7712',guests:6,table:'V01',state:'seated',note:''},
  {id:'b6',day:0,time:'11:30',name:'吴先生',phone:'133****9054',guests:4,table:'',state:'noshow',note:''},
  {id:'b7',day:0,time:'12:30',name:'郑女士',phone:'131****4408',guests:3,table:'',state:'cancelled',note:''},
  {id:'b8',day:1,time:'18:00',name:'刘女士',phone:'138****5520',guests:6,table:'A06',state:'booked',note:''},
  {id:'b9',day:1,time:'19:00',name:'黄先生',phone:'139****6643',guests:2,table:'B01',state:'booked',note:'靠窗'},
  {id:'b10',day:2,time:'18:30',date:'01-02',name:'何先生',phone:'137****1175',guests:8,table:'V02',state:'booked',note:'公司聚餐'}];

// —— 候位 ——
export const queue=[
  {id:'q1',no:'A12',guests:2,minutes:18,state:'called',phone:'138****0126',calls:1},
  {id:'q2',no:'A13',guests:2,minutes:11,state:'waiting',phone:'139****2208',calls:0},
  {id:'q3',no:'B05',guests:4,minutes:9,state:'waiting',phone:'136****7731',calls:0},
  {id:'q4',no:'C02',guests:6,minutes:6,state:'waiting',phone:'',calls:0},
  {id:'q5',no:'A11',guests:2,minutes:26,state:'missed',phone:'137****4419',calls:3},
  {id:'q6',no:'B04',guests:3,minutes:21,state:'seating',phone:'135****8020',calls:1},
  {id:'q7',no:'B03',guests:4,minutes:30,state:'seated',phone:'',calls:1,table:'V01'},
  {id:'q8',no:'A10',guests:1,minutes:34,state:'cancelled',phone:'',calls:0},
  {id:'q9',no:'C01',guests:5,minutes:28,state:'unknown',phone:'139****6018',calls:2}];
export const queueGroup=n=>n<=2?'A':n<=4?'B':'C';
export function addParty(guests,phone=''){const g=queueGroup(guests),last=Math.max(0,...queue.filter(q=>q.no[0]===g).map(q=>Number(q.no.slice(1)))),q={id:'q'+nextNo(),no:g+String(last+1).padStart(2,'0'),guests,minutes:0,state:'waiting',phone,calls:0};queue.push(q);return q;}
/** 前面还有几组：同一组别里、更早取号、还在等的。 */
export const aheadOf=q=>queue.slice(0,queue.indexOf(q)).filter(x=>x.no[0]===q.no[0]&&x.state==='waiting').length;

// —— 先付单 ——  stage：confirming 确认中 / unpaid 待付款 / sending 送厨中 / paid 已付清 / cancelled 已撤单 / refunded 已退款
const line=(name,en,qty,unit,status='',spec='')=>({id:'x'+nextNo(),name,en,qty,unit,status,spec});
export const prepaidStages=[['confirming','确认中','Confirming','warn'],['unpaid','待付款','Awaiting payment','warn'],['sending','送厨中','Sending','info'],['paid','已付清','Paid','ok'],['cancelled','已撤单','Cancelled','neutral'],['refunded','已退款','Refunded','neutral']];
export const prepaid=[
  {no:'P-1042',table:'C03',stage:'paid',at:'12:12',method:['扫码','QR'],lines:[line('水煮鱼','Sichuan Boiled Fish',1,8800,'cooking'),line('米饭','Steamed Rice',3,300,'served')]},
  {no:'P-1047',table:'C03',stage:'unpaid',at:'12:38',lines:[line('酸梅汤','Sour Plum Drink',3,1200)]},
  {no:'P-1046',table:'C03',stage:'sending',at:'12:36',method:['扫码','QR'],lines:[line('拍黄瓜','Smashed Cucumber',1,1600)]},
  {no:'P-1045',table:'C03',stage:'confirming',at:'12:35',method:['扫码','QR'],lines:[line('番茄蛋汤','Tomato Egg Soup',1,1800)]},
  {no:'P-1044',table:'C03',stage:'cancelled',at:'12:30',lines:[line('麻婆豆腐','Mapo Tofu',1,2600)]},
  {no:'P-1040',table:'C03',stage:'refunded',at:'12:05',method:['现金','Cash'],lines:[line('鲜榨橙汁','Fresh Orange Juice',1,1800,'void')]}];

// —— 外带 ——  state：cooking 制作中 / pack 待打包 / ready 可取餐 / gone 已取走 / void 已作废；pay：paid / due
export const takeoutStates=[['cooking','制作中','Cooking','warn'],['pack','待打包','To pack','info'],['ready','可取餐','Ready','ok'],['gone','已取走','Collected','neutral'],['void','已作废','Voided','bad']];
export const takeouts=[
  {id:'t1',no:'W021',name:'王小姐',at:'12:20',state:'pack',pay:'due',calls:0,staff:true,code:'',lines:[line('宫保鸡丁','Kung Pao Chicken',1,4800,'ready'),line('米饭','Steamed Rice',2,300,'ready')]},
  {id:'t2',no:'W022',name:'',at:'12:28',state:'cooking',pay:'paid',calls:0,code:'482913',lines:[line('水煮鱼','Sichuan Boiled Fish',1,8800,'cooking'),line('酸梅汤','Sour Plum Drink',2,1200,'ready')]},
  {id:'t3',no:'W019',name:'张先生',at:'12:06',state:'ready',pay:'paid',calls:1,code:'730155',lines:[line('麻婆豆腐','Mapo Tofu',2,2600,'ready')]},
  {id:'t4',no:'W020',name:'刘女士',at:'12:15',state:'ready',pay:'due',calls:0,staff:true,code:'',lines:[line('酸菜鱼','Pickled Cabbage Fish',1,7800,'ready')]},
  {id:'t5',no:'W017',name:'',at:'11:48',state:'gone',pay:'paid',calls:2,code:'118204',lines:[line('夫妻肺片','Spicy Beef Slices',1,3800,'served')]},
  {id:'t6',no:'W016',name:'马先生',at:'11:40',state:'void',pay:'due',calls:3,staff:true,code:'',reason:['客人没来拿','Not collected'],lines:[line('米饭','Steamed Rice',4,300,'void')]}];
export const linesTotal=lines=>lines.reduce((n,l)=>n+l.unit*l.qty,0);
export const newLine=line;

// —— 外送 ——  state：new 待接单 / cooking 制作中 / ready 待取餐 / picked 已取餐 / rejected 已拒单
export const deliveryStates=[['new','待接单','New','warn'],['cooking','制作中','Cooking','info'],['ready','待取餐','Awaiting courier','ok'],['picked','已取餐','Picked up','neutral'],['rejected','已拒单','Rejected','bad']];
export const deliveries=[
  {id:'d1',no:'#208',platform:['平台甲','Platform A'],at:'12:40',minutes:2,state:'new',eta:'13:05',note:'少辣，不要香菜',lines:[line('宫保鸡丁','Kung Pao Chicken',1,4800),line('米饭','Steamed Rice',2,300)]},
  {id:'d2',no:'#207',platform:['平台乙','Platform B'],at:'12:34',minutes:8,state:'new',late:true,eta:'12:58',note:'',lines:[line('麻婆豆腐','Mapo Tofu',1,2600)]},
  {id:'d3',no:'#205',platform:['平台甲','Platform A'],at:'12:18',minutes:24,state:'cooking',late:true,eta:'12:40',note:'',lines:[line('水煮鱼','Sichuan Boiled Fish',1,8800)]},
  {id:'d4',no:'#204',platform:['平台甲','Platform A'],at:'12:10',minutes:32,state:'ready',eta:'12:42',courier:'骑手 159****3370',note:'',lines:[line('夫妻肺片','Spicy Beef Slices',1,3800),line('米饭','Steamed Rice',1,300)]},
  {id:'d5',no:'#201',platform:['平台乙','Platform B'],at:'11:42',minutes:0,state:'picked',eta:'12:05',note:'',lines:[line('酸菜鱼','Pickled Cabbage Fish',1,7800)]},
  {id:'d6',no:'#199',platform:['平台乙','Platform B'],at:'11:35',minutes:0,state:'rejected',reason:['菜卖完了','Sold out'],eta:'',note:'',lines:[line('担担面','Dan Dan Noodles',2,2200)]}];

// —— 扫码入桌 ——  state：waiting 等候授权 / joined 已同意 / gone 已不在等
export const scans=[{id:'s1',table:'A03',guest:'138****9021',minutes:1,state:'waiting'},{id:'s2',table:'A03',guest:'微信用户 · 小雨',minutes:3,state:'waiting'},{id:'s3',table:'A03',guest:'139****4470',minutes:12,state:'joined'},{id:'s4',table:'B05',guest:'136****2087',minutes:2,state:'waiting'}];

// —— 服务提醒 ——  state：open 未处理 / doing 处理中 / done 已处理
export const notices=[
  {id:'n1',icon:'bell',table:'B02',text:['顾客要结账','Guest asked for the bill'],at:'12:44',state:'open',go:'table',soon:true},
  {id:'n2',icon:'flame',table:'A03',text:['小炒黄牛肉做好了，等上菜','Stir-fried beef is ready to serve'],at:'12:43',state:'open',go:'order'},
  {id:'n3',icon:'note',table:'V01',text:['有一笔退菜等审核','A void request needs review'],at:'12:41',state:'open',go:'returns'},
  {id:'n4',icon:'alert',table:'A03',text:['蒜蓉西兰花缺货，要换菜或退掉','Garlic broccoli is out. Swap or void it'],at:'12:39',state:'doing',by:['周敏','Zhou Min'],go:'order'},
  {id:'n5',icon:'qr',table:'A03',text:['2 位顾客等待入桌','2 guests waiting to join'],at:'12:38',state:'open',go:'scan',soon:true},
  {id:'n6',icon:'print',table:'',text:['厨房打印机缺纸，已恢复','Kitchen printer out of paper, now fixed'],at:'12:20',state:'done',by:['系统','System']},
  {id:'n7',icon:'user',table:'C02',text:['顾客呼叫服务员','Guest called for service'],at:'12:15',state:'done',by:['林晓','Lin Xiao'],soon:true}];
export const openNotices=()=>notices.filter(n=>n.state!=='done').length;
export const sound={on:true};

// —— 纪录 ——  who：staff 店员 / guest 顾客 / system 系统；day：0 今天，-1 昨天
export const logs=[
  {day:0,at:'12:41',table:'V01',who:'staff',name:['周敏','Zhou Min'],text:['申请退菜：小炒黄牛肉 ×2','Requested void: Stir-fried beef ×2']},
  {day:0,at:'12:38',table:'A03',who:'guest',name:['扫码顾客','Scan guest'],text:['申请入桌','Asked to join the table']},
  {day:0,at:'12:35',table:'A03',who:'staff',name:['周敏','Zhou Min'],text:['送厨 2 份','Sent 2 items']},
  {day:0,at:'12:30',table:'A03',who:'system',name:['系统','System'],text:['厨房报缺货：蒜蓉西兰花','Kitchen reported out of stock: Garlic broccoli']},
  {day:0,at:'12:22',table:'A03',who:'staff',name:['林晓','Lin Xiao'],text:['退菜：拍黄瓜 ×1，客人不要','Voided: Smashed cucumber ×1, guest changed mind']},
  {day:0,at:'12:14',table:'A03',who:'staff',name:['周敏','Zhou Min'],text:['开桌，4 人','Seated 4 guests']},
  {day:0,at:'12:05',table:'A02',who:'staff',name:['林晓','Lin Xiao'],text:['收款 ¥98.70，扫码','Collected ¥98.70 by QR']},
  {day:0,at:'11:58',table:'C03',who:'staff',name:['周敏','Zhou Min'],text:['从 C01 转台过来','Moved here from C01']},
  {day:-1,at:'20:46',table:'A03',who:'staff',name:['林晓','Lin Xiao'],text:['清台','Table cleaned']},
  {day:-1,at:'19:02',table:'V02',who:'system',name:['系统','System'],text:['预订超时，标为未到','Booking expired, marked as no-show']}];
export function log(table,zh,en){logs.unshift({day:0,at:clock(),table,who:'staff',name:['林晓','Lin Xiao'],text:[zh,en]});}
export const usage=[
  {id:'u1',day:0,table:'A03',guests:4,from:'12:14',to:'',minutes:32,state:'using'},
  {id:'u2',day:0,table:'V01',guests:6,from:'12:00',to:'',minutes:46,state:'using'},
  {id:'u3',day:0,table:'C01',guests:3,from:'11:40',to:'11:58',minutes:18,state:'moved',movedTo:'C03'},
  {id:'u4',day:0,table:'A05',guests:4,from:'11:20',to:'12:24',minutes:64,state:'left'},
  {id:'u5',day:0,table:'A03',guests:2,from:'11:02',to:'12:10',minutes:68,state:'left'},
  {id:'u6',day:-1,table:'A03',guests:4,from:'19:20',to:'20:44',minutes:84,state:'left'},
  {id:'u7',day:-1,table:'B02',guests:2,from:'18:32',to:'19:40',minutes:68,state:'left'}];

// —— 套餐 ——  每组选几道；price 是换菜加价；taste：可选口味
const taste=[['normal','正常','Normal'],['mild','微辣','Mild'],['none','不辣','No spice']];
export const setMeals={'15':{taste,groups:[
  {id:'main',name:'主菜',en:'Mains',pick:2,options:[{id:'1',taste:true},{id:'5',taste:true},{id:'3'},{id:'2',taste:true,price:2000},{id:'6',off:true}]},
  {id:'cold',name:'凉菜',en:'Cold dish',pick:1,options:[{id:'8'},{id:'4'},{id:'7',price:800}]},
  {id:'staple',name:'主食',en:'Staples',pick:1,options:[{id:'9'},{id:'10',off:true}]},
  {id:'drink',name:'汤和饮品',en:'Soups & drinks',pick:2,options:[{id:'12'},{id:'13',price:300},{id:'11'}]}]}};
