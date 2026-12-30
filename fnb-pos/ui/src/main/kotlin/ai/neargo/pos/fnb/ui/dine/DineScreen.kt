package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DinePrepaidRepository
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.PrepaidMode
import ai.neargo.pos.feature.dine.RecordOf
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.fnb.ui.dine.check.CheckScreen
import ai.neargo.pos.fnb.ui.dine.floor.FloorScreen
import ai.neargo.pos.fnb.ui.dine.kitchen.SoldOutScreen
import ai.neargo.pos.fnb.ui.dine.menu.MenuScreen
import ai.neargo.pos.fnb.ui.dine.menu.PrepaidMenu
import ai.neargo.pos.fnb.ui.dine.notices.NoticeScreen
import ai.neargo.pos.fnb.ui.dine.queue.QueueScreen
import ai.neargo.pos.fnb.ui.dine.records.RecordKey
import ai.neargo.pos.fnb.ui.dine.records.RecordScreen
import ai.neargo.pos.fnb.ui.dine.records.UsageScreen
import ai.neargo.pos.fnb.ui.dine.records.canSeeRecords
import ai.neargo.pos.fnb.ui.dine.records.canSeeUsage
import ai.neargo.pos.fnb.ui.dine.regroup.DivideScreen
import ai.neargo.pos.fnb.ui.dine.regroup.GiftScreen
import ai.neargo.pos.fnb.ui.dine.regroup.MergeScreen
import ai.neargo.pos.fnb.ui.dine.returns.ReturnsScreen
import ai.neargo.pos.fnb.ui.dine.takeout.PostpaidScreen
import ai.neargo.pos.fnb.ui.dine.takeout.PrepaidScreen
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import org.koin.compose.koinInject

/** 餐饮：桌台、点菜、帐单、外带。[toPay] 翻到收款页；[links] 桌单能去的其他页 */
@Composable
fun DineScreen(nav: DineNav, toPay: () -> Unit, toErrors: (() -> Unit)? = null) {
    val pay = rememberDinePay(toPay)
    val links = DineLinks(
        pay, returns = { nav.go(DineStep.Returns) },
        records = if (canSeeRecords()) ({ id -> nav.log(RecordOf.Table, id, id) }) else null, usage = if (canSeeUsage()) nav::usage else null,
    )
    AfterPaid(nav)
    BackHandler(enabled = nav.step != DineStep.Floor) { if (nav.step == DineStep.Records) nav.closeLog() else if (nav.table != null && nav.batch == null) nav.select(nav.table) else nav.floor() }
    val table = nav.table; val batch = nav.batch
    when (nav.step) {
        DineStep.Menu -> DineMenu(nav, table, pay)
        DineStep.PrepaidMenu -> PrepaidMenu(nav, table)
        DineStep.Check -> if (table != null) CheckScreen(nav, table, links) else FloorScreen(nav, links)
        DineStep.Prepaid -> if (batch != null) PrepaidScreen(nav, batch, pay) else FloorScreen(nav, links)
        DineStep.Postpaid -> if (batch != null) PostpaidScreen(nav, batch, pay) else FloorScreen(nav, links)
        DineStep.Gift -> if (table != null) GiftScreen(nav, table) else FloorScreen(nav, links)
        DineStep.Merge -> if (table != null) MergeScreen(nav, table) else FloorScreen(nav, links)
        DineStep.Divide -> if (table != null) DivideScreen(nav, table) else FloorScreen(nav, links)
        DineStep.Returns -> ReturnsScreen(nav)
        DineStep.Queue -> QueueScreen(nav)
        DineStep.Notices -> NoticeScreen(nav, toErrors)
        DineStep.SoldOut -> SoldOutScreen(nav)
        DineStep.Usage -> UsageScreen(nav.usageOf, nav::floor) { nav.log(it.of, it.no, it.label) }
        DineStep.Records -> nav.record?.let { (of, no, label) -> RecordScreen(RecordKey(RecordOf.valueOf(of), no, label), nav::closeLog) }
        DineStep.Floor -> FloorScreen(nav, links)
    }
}

/** 外带要先看门店是哪一种：先建单的走 [PrepaidMenu]，其余点完直接收款 */
@Composable
private fun DineMenu(nav: DineNav, table: String?, pay: DinePay) {
    if (table != null) return MenuScreen(nav, table, onCharge = pay::collect, onPrepaid = { nav.go(DineStep.PrepaidMenu) })
    val dine = koinInject<DineRepository>(); val prepaid = koinInject<DinePrepaidRepository>()
    val first by produceState<Boolean?>(if (dine.caps.staffTakeout) true else null) {
        if (value == null) value = dine.caps.prepaidTakeout && prepaid.floor().let { it is AppResult.Ok && (it.value.mode == PrepaidMode.On || it.value.mode == PrepaidMode.Closed) }
    }
    when (first) {
        true -> PrepaidMenu(nav, null)
        // 先吃后付店的外带收款要先建零售单
        false -> MenuScreen(nav, null, onCharge = pay::collect)
        null -> Unit
    }
}

/** 收完款回来：还在等结清、先付单、外带各自回到那一页，其他回桌台 */
@Composable
private fun AfterPaid(nav: DineNav) {
    val checkout = koinInject<DineCheckout>()
    LaunchedEffect(Unit) {
        val s = checkout.consumeSettled() ?: return@LaunchedEffect
        val waiting = s.checkTableId?.takeIf { it in checkout.confirming.value }
        when {
            waiting != null -> nav.go(DineStep.Check, waiting)
            s.prepaidBatch != null -> s.prepaidBatch?.let { nav.open(DineStep.Prepaid, it) }
            s.postpaidBatch != null -> s.postpaidBatch?.let { nav.open(DineStep.Postpaid, it) }
            else -> nav.select(s.checkTableId)
        }
    }
}
