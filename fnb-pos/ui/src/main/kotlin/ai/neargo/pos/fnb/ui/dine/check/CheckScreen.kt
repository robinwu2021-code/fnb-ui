package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.CheckController
import ai.neargo.pos.feature.dine.CheckStage
import ai.neargo.pos.feature.dine.CheckUi
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.feature.dine.paidTable
import ai.neargo.pos.core.common.value
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineLinks
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DinePay
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.DineTill
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.canStartCheckout
import ai.neargo.pos.fnb.ui.dine.guarded
import ai.neargo.pos.fnb.ui.dine.rememberApprove
import ai.neargo.pos.fnb.ui.kit.SidePage
import ai.neargo.pos.fnb.ui.kit.biz.DealSheets
import ai.neargo.pos.fnb.ui.kit.biz.rememberDeals
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** 帐单页各块一起用的。[pendingSync] 离线收过款、还没同步 */
internal class CheckScene(
    val nav: DineNav, val c: CheckController, val b: DineBoard, val o: TableOrder, val ui: CheckUi, val stage: CheckStage,
    val online: Boolean, val pay: DinePay, val payable: Boolean, val canStart: Boolean, val pendingSync: Boolean, val links: DineLinks,
) {
    /** 结帐已经发起：金额只看服务端的 */
    val settling get() = stage != CheckStage.Open && stage != CheckStage.Settled
    val bill get() = ui.bill?.takeIf { settling }
}

/** C1 帐单与结帐：未结帐 → 发起结帐；结帐中 → 收款、分开付、取消；收了一部分 → 继续收；收齐还没结清 → 等确认，不能再收 */
@Composable
internal fun CheckScreen(nav: DineNav, tableId: String, links: DineLinks) {
    val s = rememberCheck(nav, tableId, links)
    val c = s.c; val load by c.load.collectAsState(); val x = s.scene
    SidePage(stringResource(R.string.fnb_dine_bill_of, tableId), { nav.select(tableId) }, load, c::refresh, side = { if (x != null) CheckMoney(x) }, buttons = { if (x != null) CheckButtons(x) }) {
        if (x != null) { CheckNotices(x); BillLines(x) }
        else EmptyState(stringResource(R.string.fnb_dine_bill_gone), icon = "check", actionText = stringResource(R.string.fnb_dine_back), onAction = { nav.select(tableId) })
    }
    if (x != null) CheckDialogs(x)
}

private class CheckState(val c: CheckController, val scene: CheckScene?)

@Composable
private fun rememberCheck(nav: DineNav, tableId: String, links: DineLinks): CheckState {
    val notify = rememberNotify(); val on = rememberOnline(); val payable = canCollect(); val canStart = canStartCheckout()
    val online by rememberUpdatedState(on); val payNow by rememberUpdatedState(payable); val startNow by rememberUpdatedState(canStart)
    val cash by rememberUpdatedState(rememberAccess().offers(CommonActions.CollectCash))
    val deal = rememberDeals(stringResource(R.string.fnb_dine_table_no, tableId), notify, rememberApprove())
    val c = rememberController(tableId) { CheckController(get(), get(), get(), it, notify, tableId, { online }, { payNow }, get(), get(), { startNow }, { cash }, deal) }.guarded()
    ReloadOnResume(tableId) { c.refresh() }
    // 收款码还在等时可以回到这一页：钱到了、写回餐饮有了结果就重读，不然还停在「結帳中」、还能再按收款
    val till = koinInject<DineTill>(); LaunchedEffect(till, c) { till.messages.collect { c.refresh() } }
    val ui by c.ui.collectAsState(); val load by c.load.collectAsState(); val checkout = koinInject<DineCheckout>()
    val confirming by checkout.confirming.collectAsState(); val offline by checkout.offline.collectAsState()
    val b = load.value; val o = b?.orders?.get(tableId); val stage = c.stage(b, ui, tableId in confirming)
    LaunchedEffect(on) { if (on && b != null) c.refresh() }
    // 收款后等结清：在这页时自动查几次，再不行由店员按「重新查詢」
    LaunchedEffect(stage == CheckStage.Confirming) { if (stage == CheckStage.Confirming) repeat(5) { delay(2000); c.refresh() } }
    // 结清了就回桌台，右边直接是「清台」
    val gone = ui.closed || b != null && stage == CheckStage.Settled
    LaunchedEffect(gone) { if (gone) nav.select(tableId) }
    val scene = if (b == null || o == null || stage == CheckStage.Settled) null else CheckScene(nav, c, b, o, ui, stage, on, links.pay, payable, canStart, offline.paidTable(tableId), links)
    return CheckState(c, scene)
}

@Composable
private fun ColumnScope.CheckButtons(s: CheckScene) {
    val c = s.c; val ui = s.ui; val wide = Modifier.fillMaxWidth()
    if (s.pendingSync) return
    when (s.stage) {
        CheckStage.Open -> {
            PosButton(stringResource(R.string.fnb_dine_add), { c.add { s.nav.go(DineStep.Menu) } }, wide, kind = ButtonKind.Secondary, enabled = c.writeLock == null && planWriteLock(Feature.FNB_ORDERING) == null && !ui.working)
            // 断网不能发起结帐；离线收现金还没定，不开
            if (s.canStart) PosButton(stringResource(if (s.o.allGift) DineR.string.dine_gift_checkout else R.string.fnb_dine_start), { c.start() }, wide, enabled = s.online, loading = ui.working)
        }
        CheckStage.Unpaid, CheckStage.Partial -> if (s.payable) {
            if (ui.plan != null) PosNotice(stringResource(R.string.fnb_dine_split_elsewhere), wide, tone = Tone.Warn)
            else PosButton(stringResource(R.string.fnb_sale_collect, ui.bill?.left?.format().orEmpty()), { c.collect(s.pay::collect) }, wide, enabled = s.online, loading = ui.working)
        }
        CheckStage.Confirming, CheckStage.Reopening, CheckStage.Loading -> PosButton(stringResource(R.string.fnb_dine_check_again), { c.refresh() }, wide, kind = ButtonKind.Secondary, enabled = s.online)
        CheckStage.Settled -> Unit
    }
}

@Composable
private fun CheckDialogs(s: CheckScene) {
    val c = s.c
    c.deals?.let { d -> DealSheets(d, false, { tableFees(s.b, s.o, it) }, onAgree = c::agree) }
    if (s.ui.confirmBill) PosDialog(
        stringResource(R.string.fnb_dine_unserved), stringResource(R.string.fnb_dine_unserved_body), stringResource(R.string.fnb_dine_unserved_go),
        onConfirm = { c.start(confirmed = true) }, onDismiss = c::dismissStart, danger = false,
    )
    if (s.ui.confirmCancel) PosDialog(
        stringResource(R.string.fnb_dine_undo_ask), stringResource(R.string.fnb_dine_undo_body), stringResource(R.string.fnb_dine_undo),
        onConfirm = { c.cancel { s.nav.select(c.tableId) } }, onDismiss = c::dismissCancel, danger = false,
    )
}
