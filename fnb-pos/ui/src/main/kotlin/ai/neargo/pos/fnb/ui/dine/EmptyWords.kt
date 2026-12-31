package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.fnb.ui.R

/** 菜单这一格没有菜时说什么：搜寻才会「找不到」；没搜寻就是现在没有菜可点（没发布、不在供应时间、打烊） */
internal fun noDishWord(keyword: String): Int = if (keyword.isBlank()) R.string.fnb_dine_menu_empty else R.string.fnb_dine_no_match

/** 桌台页没有桌时说什么：[built] 是店里一共建了几张 */
internal fun noTableWord(built: Int): Int = if (built == 0) R.string.fnb_dine_floor_empty else R.string.fnb_dine_no_table
