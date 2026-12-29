// 收银与运营（C1–C18）。C1–C5 在结账弹窗里（checkout.mjs），其余每页一个路由。
import {commonActions,commonInputs} from './common.mjs';
import {checkoutActions,checkoutInputs,checkoutForms} from './checkout.mjs';
import {orderPages} from './orders.mjs';
import {shiftPages} from './shift.mjs';
import {reportPages} from './reports.mjs';
import {memberPages} from './members.mjs';
import {displayPages} from './display.mjs';
export default {id:'cashier',title:['收银与运营','Checkout & operations'],css:['cashier.css'],
  actions:{...commonActions,...checkoutActions},inputs:{...commonInputs,...checkoutInputs},forms:checkoutForms,
  pages:[...orderPages,...shiftPages,...reportPages,...memberPages,...displayPages]};
