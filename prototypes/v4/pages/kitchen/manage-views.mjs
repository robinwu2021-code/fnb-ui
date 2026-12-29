// 就地改的旧管理页，键就是系统管理导航里的 tab。admin.mjs 直接用，不经过页面注册。
import {homePage} from './home.mjs';
import {dishesPage} from './dishes.mjs';
import {menusPage} from './menus.mjs';
import {flavorsPage} from './options.mjs';
import {floorPage} from './floor.mjs';
import {policyPage,feesPage} from './rules.mjs';
export const manageViews={home:homePage,products:dishesPage,menus:menusPage,flavors:flavorsPage,tables:floorPage,policy:policyPage,fees:feesPage};
