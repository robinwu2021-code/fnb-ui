// B 组：厨房与餐饮设定。独立路由的页面在 pages；就地改的旧管理页在 manageViews，由 workbenches/admin.mjs 画在 #manage?tab=…。
import {guarded,kitActions,kitInputs} from './kit.mjs';
import {boardPages,boardActions,boardForms} from './board.mjs';
import {soldoutPage,soldoutActions,soldoutInputs,soldoutForms} from './soldout.mjs';
import {homeActions} from './home.mjs';
import {dishesActions,dishesInputs} from './dishes.mjs';
import {publishPage,menusActions,menusInputs,menusForms} from './menus.mjs';
import {optionPages,optionActions,optionForms} from './options.mjs';
import {stationPages,stationActions,stationForms} from './stations.mjs';
import {qrPage,floorActions,floorForms} from './floor.mjs';
import {hoursPage,rulesActions,rulesForms} from './rules.mjs';
import {noticePages,noticeActions,noticeForms} from './notices.mjs';

export default {
  id:'kitchen',title:['厨房与餐饮设定','Kitchen & dining setup'],css:['kitchen.css'],
  pages:[...boardPages,soldoutPage,publishPage,...optionPages,...stationPages,qrPage,hoursPage,...noticePages],
  actions:guarded({...kitActions,...boardActions,...soldoutActions,...homeActions,...dishesActions,...menusActions,...optionActions,...stationActions,...floorActions,...rulesActions,...noticeActions}),
  inputs:guarded({...kitInputs,...soldoutInputs,...dishesInputs,...menusInputs}),
  forms:guarded({...boardForms,...soldoutForms,...menusForms,...optionForms,...stationForms,...floorForms,...rulesForms,...noticeForms})
};
