package ai.neargo.pos.fnb.ui.dine.takeout

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DinePay
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.canStartCheckout
import ai.neargo.pos.fnb.ui.dine.check.DealSheets
import ai.neargo.pos.fnb.ui.dine.check.rememberDeals
import ai.neargo.pos.fnb.ui.dine.rememberApprove
import ai.neargo.pos.fnb.ui.kit.SidePage
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.common.value
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** 后付外带单这一页各块一起用的 */
internal class PostpaidScene(val c: PostpaidController, val b: PostpaidBill, val ui: PostpaidUi, val on: Boolean, val pay: Boolean, val undo: Boolean, val manage: Boolean, val confirming: Boolean, val quote: DineQuote?, val collect: () -> Unit) {
    val owe get() = b.unpaid && !confirming
    val deals get() = c.deals
    val now get() = quote?.due ?: b.owed
}

/**
 * A14 后付外带单：还没收 → 收款；正在收款 → 继续收或取消；可取餐 → 交餐（没收款时先收，有售后权限可以写原因先交）；
 * 客人不来拿 → 作废。不能加菜。
 */
@Composable
internal fun PostpaidScreen(nav: DineNav, batchNo: String, pay: DinePay) {
    val notify = rememberNotify(); val say = rememberSay(); val access = rememberAccess(); val on = rememberOnline()
    val undo = canStartCheckout(); val canPay = canCollect() && undo; val manage = access.allows(DineActions.ReviewReturns)
    val online by rememberUpdatedState(on); val payNow by rememberUpdatedState(canPay); val manageNow by rememberUpdatedState(manage)
    val deal = rememberDeals("外帶 ${takeoutShortNo(batchNo)}", notify, rememberApprove())
    val c = rememberController(batchNo) { PostpaidController(get(), get(), get(), it, notify, say, batchNo, { online }, { payNow }, deal) { manageNow } }
    ReloadOnResume(batchNo) { c.refresh() }
    LiveBoard { c.refresh() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState()
    val paid by koinInject<DineCheckout>().postpaidPaid.collectAsState()
    val quote = c.deals?.ui?.collectAsState()?.value?.quote
    val s = load.value?.let { b ->
        val confirming = c.confirming(b, paid)
        PostpaidScene(c, b, ui, on, canPay, undo, manage, confirming, quote.takeIf { b.unpaid && !confirming && on && !b.settling }) { c.collect(pay::collect) }
    }
    LaunchedEffect(s?.confirming) { if (s?.confirming == true) repeat(10) { delay(3000); c.refresh() } }
    SidePage(stringResource(DineR.string.dine_postpaid_title, takeoutShortNo(batchNo)), nav::floor, load, c::refresh, side = { if (s != null) PostpaidMoney(s) }, buttons = { if (s != null) PostpaidButtons(s) }) {
        if (s != null) { PostpaidNotices(s); PostpaidInfo(s); PostpaidLines(s); PostpaidMore(s) }
    }
    if (s != null) PostpaidSheets(s, nav::floor)
    c.deals?.let { d -> DealSheets(d, true, { listOf(stringResource(DineR.string.dine_deal_packing) to it.fee) }) { c.agree(pay::collect) } }
    if (ui.confirmUndo) PosDialog(stringResource(DineR.string.dine_postpaid_undo_title), stringResource(DineR.string.dine_postpaid_undo_body), stringResource(DineR.string.dine_postpaid_undo), onConfirm = c::undo, onDismiss = c::dismissUndo, danger = false,
        dismissText = stringResource(DineR.string.dine_postpaid_back))
}

@Composable
private fun PostpaidNotices(s: PostpaidScene) {
    val b = s.b
    if (!s.on) PosNotice(OFFLINE_HINT, tone = Tone.Warn, icon = "wifix")
    else s.ui.failed?.let { PosNotice(it, tone = Tone.Bad, actionText = stringResource(DineR.string.dine_postpaid_retry), onAction = { s.c.refresh() }) }
    when {
        b.writtenOff -> PosNotice(stringResource(DineR.string.dine_postpaid_is_void), tone = Tone.Bad)
        s.confirming -> PosNotice(stringResource(DineR.string.dine_postpaid_confirming), tone = Tone.Warn, icon = "clock")
        s.owe && b.settling -> PosNotice(stringResource(DineR.string.dine_postpaid_settling_note), tone = Tone.Warn, icon = "lock")
        s.owe && b.step == PostpaidStep.Gone -> PosNotice(stringResource(DineR.string.dine_postpaid_gone_unpaid), tone = Tone.Warn)
    }
    if (s.owe && !s.pay) PosNotice(NO_PAY_HINT, icon = "lock")
}

/** 主要的那颗放最下面；欠钱时先收款，交餐、打包放上面 */
@Composable
private fun PostpaidButtons(s: PostpaidScene) {
    val b = s.b; val access = rememberAccess(); val money = s.now.format(); val debt = s.owe && s.pay
    if (s.owe && b.settling) {
        if (s.undo && s.pay) PageButton(s, DineR.string.dine_postpaid_undo, false, s.c::askUndo)
        if (s.pay) PageButton(s, DineR.string.dine_postpaid_collect_more, true, s.collect, money)
        return
    }
    if (b.step == PostpaidStep.ToPack && access.offers(CommonActions.PickupReceive)) PageButton(s, DineR.string.dine_postpaid_pack, !debt, s.c::pack)
    if (b.step == PostpaidStep.Ready && access.offers(CommonActions.PickupVerify) && !s.confirming) PageButton(s, DineR.string.dine_postpaid_pick, !debt, { s.c.open(PostpaidSheet.Pick) })
    if (debt) PageButton(s, DineR.string.dine_postpaid_collect, true, s.collect, money)
}

@Composable
private fun PageButton(s: PostpaidScene, text: Int, main: Boolean, go: () -> Unit, vararg args: Any) =
    PosButton(stringResource(text, *args), go, Modifier.fillMaxWidth(), kind = if (main) ButtonKind.Primary else ButtonKind.Secondary, enabled = s.on && !s.ui.working, loading = main && s.ui.working)
