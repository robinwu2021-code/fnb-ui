package ai.neargo.pos.fnb.ui.dine.takeout

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.NO_PAY_HINT
import ai.neargo.pos.feature.dine.PREPAID_OFFLINE
import ai.neargo.pos.feature.dine.PrepaidBill
import ai.neargo.pos.feature.dine.PrepaidController
import ai.neargo.pos.feature.dine.PrepaidStage
import ai.neargo.pos.feature.dine.PrepaidUi
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.minus
import ai.neargo.pos.feature.dine.prepaidLines
import ai.neargo.pos.core.common.value
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DinePay
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.menu.PrepaidMenu
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SidePage
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** 先付单这一页各块一起用的 */
private class PrepaidScene(val nav: DineNav, val c: PrepaidController, val b: PrepaidBill, val stage: PrepaidStage, val ui: PrepaidUi, val board: DineBoard?, val on: Boolean, val payable: Boolean, val pay: DinePay) {
    val menu get() = board?.menu.orEmpty()
    /** 能力还没读到时先当不能撤 */
    val staffCancel get() = board?.caps?.prepaidStaffCancel == true
    fun collect() = c.collect({ prepaidLines(menu, it) }, pay::collect)
}

/** A13 先付单：待付款 → 收款、撤单；付清后看制作进度、标已上、同桌再点一张。结果没确定时不能收也不能撤 */
@Composable
internal fun PrepaidScreen(nav: DineNav, batchNo: String, pay: DinePay) {
    val notify = rememberNotify(); val say = rememberSay(); val on = rememberOnline(); val payable = canCollect()
    val online by rememberUpdatedState(on); val payNow by rememberUpdatedState(payable)
    val canServe by rememberUpdatedState(rememberAccess().allows(CommonActions.PickupReceive))
    val c = rememberController(batchNo) { PrepaidController(get(), get(), it, notify, batchNo, { online }, { payNow }, { canServe }, say) }
    val dine = koinInject<DineRepository>(); var board by remember { mutableStateOf<DineBoard?>(null) }
    LaunchedEffect(Unit) { (dine.board() as? AppResult.Ok)?.let { board = it.value } }
    ReloadOnResume(batchNo) { c.refresh() }
    LiveBoard { board = it; c.refresh() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val paid by koinInject<DineCheckout>().prepaidPaid.collectAsState()
    val s = load.value?.let { b -> PrepaidScene(nav, c, b, c.stage(b, paid), ui, board, on, payable, pay) }
    // 点菜时按的就是收款：读到单子后先收一次
    LaunchedEffect(s?.stage, board != null) { if (nav.collect && s != null && board != null) { nav.collected(); if (s.stage == PrepaidStage.Unpaid && s.b.amount != null && payable) s.collect() } }
    // 等结果的时候自己多查几次，之后由店员按「重新查詢」
    val waiting = s?.stage == PrepaidStage.Checking || s?.stage == PrepaidStage.Sending
    LaunchedEffect(waiting) { if (waiting) repeat(10) { delay(3000); c.refresh() } }
    SidePage(s?.let { billTitle(it.b) } ?: stringResource(R.string.fnb_dine_pre), nav::floor, load, c::refresh, side = { if (s != null) PrepaidMoney(s) }, buttons = { if (s != null) PrepaidButtons(s) }) {
        if (s != null) { PrepaidNotices(s); PrepaidInfo(s); PrepaidDishes(s); if (s.stage == PrepaidStage.Paid) PrepaidKitchen(s, canServe) }
    }
    if (ui.confirmCancel) PosDialog(stringResource(R.string.fnb_dine_pre_cancel_ask), stringResource(R.string.fnb_dine_pre_cancel_body), stringResource(R.string.fnb_dine_pre_cancel), onConfirm = { c.cancel(nav::floor) }, onDismiss = c::dismissCancel)
}

@Composable
private fun PrepaidNotices(s: PrepaidScene) {
    if (!s.on) PosNotice(PREPAID_OFFLINE, tone = Tone.Warn, icon = "wifix")
    else s.ui.failed?.let { PosNotice(it, tone = Tone.Bad, actionText = stringResource(R.string.fnb_dine_reload), onAction = { s.c.refresh() }) }
    when (s.stage) {
        PrepaidStage.Unpaid -> {
            PosNotice(stringResource(if (s.b.partlyPaid) R.string.fnb_dine_pre_partly else R.string.fnb_dine_pre_wait), tone = Tone.Warn, icon = "clock")
            if (s.b.amount == null) PosNotice(stringResource(R.string.fnb_dine_pre_no_amount), tone = Tone.Bad)
            if (!s.payable) PosNotice(NO_PAY_HINT, icon = "lock")
        }
        PrepaidStage.Checking -> PosNotice(stringResource(R.string.fnb_dine_pre_checking_note), tone = Tone.Warn, icon = "clock")
        PrepaidStage.Sending -> PosNotice(stringResource(R.string.fnb_dine_pre_sending_note), tone = Tone.Warn, icon = "clock")
        PrepaidStage.Closed -> PosNotice(stringResource(R.string.fnb_dine_pre_closed_note), tone = Tone.Bad)
        PrepaidStage.Paid -> if (s.b.allRefunded) PosNotice(stringResource(DineR.string.dine_prepaid_refunded_all), icon = "refund")
    }
}

@Composable
private fun PrepaidInfo(s: PrepaidScene) = PosCard {
    val b = s.b; val code = rememberPickupCode(b.batchNo, b.takeout && b.byStaff && s.stage == PrepaidStage.Paid)
    KeyValue(stringResource(DineR.string.dine_postpaid_no), b.shortNo, tag = billTag(b, s.stage))
    code?.let { KeyValue(stringResource(DineR.string.dine_postpaid_code), it, num = true) }
    if (b.at.isNotBlank()) KeyValue(stringResource(DineR.string.dine_postpaid_ordered), b.at)
    b.partyName?.let { KeyValue(stringResource(DineR.string.dine_postpaid_name), it) }
    KeyValue(stringResource(R.string.fnb_dine_pre_from), stringResource(if (b.byStaff) R.string.fnb_dine_pre_by_staff else R.string.fnb_dine_pre_scan))
}

@Composable
private fun PrepaidDishes(s: PrepaidScene) {
    val lines = s.b.lines ?: return PosNotice(stringResource(R.string.fnb_dine_lines_missing), tone = Tone.Warn)
    if (lines.isNotEmpty()) ListCard(lines) { l, divider -> PosListItem("${l.name ?: DineRules.dishName(s.menu, l.dishId)} ×${l.qty}", subtitle = l.options.joinToString("、").ifBlank { null }, divider = divider) }
}

@Composable
private fun PrepaidKitchen(s: PrepaidScene, canServe: Boolean) {
    val k = s.ui.kitchen
    when {
        !canServe -> PosNotice(stringResource(R.string.fnb_dine_pre_no_kitchen), icon = "lock")
        k == null -> if (s.ui.kitchenFailed) PosNotice(stringResource(R.string.fnb_dine_pre_kitchen_failed), tone = Tone.Warn)
        k.unready + k.ready == 0 -> if (!s.b.allRefunded) PosNotice(stringResource(R.string.fnb_dine_pre_kitchen_none))
        else -> {
            PosCard {
                KeyValue(stringResource(R.string.fnb_dine_ln_wait), "${k.waiting}", num = true); KeyValue(stringResource(R.string.fnb_dine_ln_cooking), "${k.cooking}", num = true)
                KeyValue(stringResource(R.string.fnb_dine_ln_ready), "${k.ready}", num = true)
            }
            if (k.unready > 0) PosButton(stringResource(DineR.string.dine_prepaid_rush), s.c::rush, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = s.on && (!s.ui.working || s.ui.rushing), loading = s.ui.rushing)
        }
    }
}

@Composable
private fun PrepaidMoney(s: PrepaidScene) {
    val b = s.b; val amount = b.amount ?: return
    val owing = s.stage == PrepaidStage.Unpaid || s.stage == PrepaidStage.Checking
    PosCard {
        b.discount?.let { off -> KeyValue(stringResource(DineR.string.dine_prepaid_before_off), (amount + off).format(), num = true); KeyValue(stringResource(DineR.string.dine_prepaid_off), minus(off), valueColor = Pos.colors.ok, num = true) }
        KeyValue(stringResource(if (owing) R.string.fnb_dine_due else if (s.stage == PrepaidStage.Closed) R.string.fnb_dine_amount else R.string.fnb_dine_got), amount.format(), num = true, big = true)
        if (s.stage == PrepaidStage.Unpaid && b.partlyPaid) { KeyValue(stringResource(R.string.fnb_dine_got), b.paid?.format().orEmpty(), num = true); KeyValue(stringResource(R.string.fnb_dine_left), b.left?.format().orEmpty(), num = true) }
        b.refunded?.let { KeyValue(stringResource(DineR.string.dine_prepaid_returned), it.format(), num = true) }
    }
}

/** 付清后菜做好了，下一步按什么 */
internal enum class ReadyStep { Serve, Handover }

/** 内用按上菜；外带要先打包、核对取餐码，直接上菜服务端不收，带到外带清单去做 */
internal fun readyStep(b: PrepaidBill, ready: Int): ReadyStep? = if (ready <= 0) null else if (b.takeout) ReadyStep.Handover else ReadyStep.Serve

@Composable
private fun PrepaidButtons(s: PrepaidScene) {
    val c = s.c; val b = s.b; val ui = s.ui; val wide = Modifier.fillMaxWidth()
    when (s.stage) {
        PrepaidStage.Unpaid -> {
            if (c.cancelLock(b, s.staffCancel) == null) PosButton(stringResource(R.string.fnb_dine_pre_cancel), { c.askCancel(s.staffCancel) }, wide, kind = ButtonKind.Secondary, enabled = s.on && !ui.working)
            if (s.payable) PosButton(stringResource(R.string.fnb_sale_collect, b.left?.format().orEmpty()), s::collect, wide, enabled = s.on && b.amount != null, loading = ui.working)
        }
        PrepaidStage.Checking, PrepaidStage.Sending -> PosButton(stringResource(R.string.fnb_dine_check_again), { c.refresh() }, wide, kind = ButtonKind.Secondary, enabled = s.on)
        PrepaidStage.Paid -> {
            val ready = ui.kitchen?.ready ?: 0
            b.tableId?.let { t -> PosButton(stringResource(R.string.fnb_dine_pre_more), { s.nav.go(DineStep.PrepaidMenu, t) }, wide, kind = ButtonKind.Secondary, enabled = s.on) }
            when (readyStep(b, ready)) {
                ReadyStep.Serve -> PosButton(stringResource(R.string.fnb_dine_serve_n, ready), c::serve, wide, enabled = s.on && !ui.rushing, loading = ui.working && !ui.rushing)
                ReadyStep.Handover -> PosButton(stringResource(R.string.fnb_dine_pre_handover), s.nav::takeouts, wide)
                null -> Unit
            }
        }
        PrepaidStage.Closed -> Unit
    }
}
