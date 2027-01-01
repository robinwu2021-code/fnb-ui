package ai.neargo.pos.fnb.ui.shell

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

/** 店里的几页。[Dine] 桌台、点菜、帐单、外带；[Main] 是管理：人员、班次、列印的入口 */
enum class HomePage { Dine, Kitchen, Orders, Main, Sale, Pin, Shift, DayEnd, Print, DineSetup, Books }

/** 上面一排切换的几页：能点餐的先看桌台，其他人直接到管理 */
@Composable
internal fun homeTabs(): List<HomePage> = buildList {
    if (rememberSlot(WorkActions.DineDesk).shown) { add(HomePage.Dine); add(HomePage.Kitchen) }
    if (rememberSlot(CommonActions.ViewOrders).shown) add(HomePage.Orders)
    add(HomePage.Main)
}

@Composable
internal fun HomePage.tab(): String = stringResource(when (this) { HomePage.Dine -> R.string.fnb_dine_tables; HomePage.Kitchen -> R.string.fnb_dine_kitchen; HomePage.Orders -> R.string.fnb_dine_orders; else -> R.string.fnb_dine_manage })

/**
 * 按返回去哪。上面一排的页回第一页；从管理进去的页回管理。
 * 收款页回它的来处 [payFrom]：从桌单、先付单、外带单、没结的帐单来收的，回去还是那一张；来处已经不在上面一排（权限收回了）就回管理。
 * 开班、日结是收款半路去的（[paying]）就回收款。
 */
internal fun HomePage.backTo(tabs: List<HomePage>, payFrom: HomePage, paying: Boolean): HomePage = when {
    this == HomePage.Sale -> payFrom.takeIf { it in tabs } ?: HomePage.Main
    this in tabs -> tabs.first()
    paying -> HomePage.Sale
    else -> HomePage.Main
}

internal val HomePage.shift get() = this == HomePage.Shift || this == HomePage.DayEnd
internal val HomePage.money get() = this == HomePage.Sale || shift

@Composable
internal fun HomePage.title(): String? = when (this) {
    HomePage.Dine, HomePage.Kitchen, HomePage.Orders, HomePage.Main, HomePage.Books -> null
    HomePage.DineSetup -> stringResource(R.string.fnb_dine_setup)
    HomePage.Sale -> stringResource(R.string.fnb_sale_title)
    HomePage.Pin -> stringResource(PosR.string.pin_mine)
    HomePage.Shift -> stringResource(R.string.fnb_shift_title)
    HomePage.DayEnd -> stringResource(PosR.string.sh_day_title)
    HomePage.Print -> stringResource(R.string.fnb_print_title)
}
