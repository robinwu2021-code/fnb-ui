package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.ui.LineRow
import ai.neargo.pos.core.access.PrintActions
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.feature.dine.CheckStage
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineQuote
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.FeeRows
import ai.neargo.pos.feature.dine.NO_CHECKOUT_HINT
import ai.neargo.pos.feature.dine.PAID_OFFLINE_HINT
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.ReturnRules
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.biz.DealCard
import ai.neargo.pos.fnb.ui.kit.biz.DealRows
import ai.neargo.pos.fnb.ui.kit.biz.DiscountRows
import ai.neargo.pos.fnb.ui.kit.biz.GiftedRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource

/** 现在能不能收、为什么不能 */
@Composable
internal fun CheckNotices(s: CheckScene) {
    if (s.pendingSync) PosNotice(PAID_OFFLINE_HINT, tone = Tone.Warn, icon = "wifix")
    else if (!s.online) PosNotice(stringResource(R.string.fnb_dine_bill_offline), tone = Tone.Warn, icon = "wifix")
    if (s.stage == CheckStage.Open && s.online) LockNotice(s.c.writeLock ?: planWriteLock(Feature.FNB_ORDERING))
    if (!s.canStart && !s.pendingSync && s.stage == CheckStage.Open) PosNotice(NO_CHECKOUT_HINT, icon = "cash")
    val failed = s.ui.failed
    when (s.stage) {
        CheckStage.Confirming -> PosNotice(stringResource(R.string.fnb_dine_confirming), tone = Tone.Warn, icon = "clock")
        CheckStage.Reopening -> PosNotice(stringResource(R.string.fnb_dine_reopening), tone = Tone.Warn, icon = "clock")
        CheckStage.Loading -> if (s.online) PosNotice(failed ?: stringResource(R.string.fnb_dine_bill_reading), tone = if (failed != null) Tone.Bad else Tone.Neutral)
        else -> failed?.let { PosNotice(it, tone = Tone.Bad, actionText = stringResource(R.string.fnb_dine_reload), onAction = { s.c.refresh() }) }
    }
    // 服务端会挡：先说清楚，免得按了才知道
    if (!s.settling && ReturnRules.of(s.b, s.c.tableId).isNotEmpty()) PosNotice(
        stringResource(R.string.fnb_dine_return_wait), tone = Tone.Warn, icon = "refund", actionText = stringResource(R.string.fnb_dine_see).takeIf { s.links.returns != null }, onAction = s.links.returns)
    if (s.stage.collectable) when {
        !s.payable -> PosNotice(s.ui.bill?.let { stringResource(R.string.fnb_dine_pay_counter_no, it.storeOrderNo) } ?: stringResource(R.string.fnb_dine_pay_counter), icon = "cash")
        !rememberAccess().offers(CommonActions.CollectCash) -> PosNotice(stringResource(R.string.fnb_dine_cash_counter), icon = "cash")
    }
}

/** 帐单明细：没退的菜，赠送的金额写 0 */
@Composable
internal fun BillLines(s: CheckScene) {
    val lines = s.o.lines.filter { it.live }.flatMap { it.parts() }; val menu = s.b.menu
    if (lines.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_no_dish), icon = "note")
    ListCard(lines) { l, divider ->
        LineRow(DineFloorRules.lineName(menu, l), qty = l.pick.qty, sub = DineRules.optionText(menu, l.pick).ifBlank { null }, divider = divider,
            tags = if (l.gift) listOf(stringResource(R.string.fnb_dine_gift)) else emptyList(), amount = if (l.billable) DineRules.lineAmount(menu, l) else Money.ZERO)
    }
}

/** 右栏：结帐单号、优惠、金额、结帐中能做的事 */
@Composable
internal fun CheckMoney(s: CheckScene) {
    val deals = s.c.deals; val o = s.o; val allGift = o.allGift && !s.settling
    s.bill?.let { PosCard { KeyValue(stringResource(R.string.fnb_dine_order_no), it.storeOrderNo, tag = TagSpec(stringResource(R.string.fnb_dine_st_settling), Tone.Warn)) } }
    if (allGift) PosNotice(stringResource(DineR.string.dine_gift_all), icon = "heart")
    val open = s.stage == CheckStage.Open && s.online && !s.pendingSync && !allGift
    if (deals != null && !allGift && s.canStart && !s.pendingSync && o.lines.any { it.live } && (s.stage == CheckStage.Open || s.ui.bill != null))
        DealCard(deals, s.online, s.ui.working, s.bill?.discounts, s.stage == CheckStage.Unpaid)
    val deal = deals?.ui?.collectAsState()?.value; val quote = deal?.quote?.takeIf { open }
    if (quote != null) PosCard { DealRows(quote, deal.deal.manual, tableFees(s.b, o, quote)) } else BillAmount(s, promised = open && deal != null)
    if (s.stage.collectable) CheckActions(s)
}

/** 发起结帐后应收只用服务端的；没发起时照门店费用设定预估，设定读不到只列小计 */
@Composable
private fun BillAmount(s: CheckScene, promised: Boolean) = PosCard {
    val b = s.b; val o = s.o; val bill = s.bill; val known = DineRules.priced(b, o); val fees = b.settings.feesKnown
    if (bill == null && !known) return@PosCard PosText(stringResource(R.string.fnb_dine_price_later), TextRole.SecondarySub)
    val sub = DineRules.subtotal(b.menu, o)
    if (known) KeyValue(stringResource(R.string.fnb_dine_goods), sub.format(), num = true, big = bill == null && !fees)
    if (bill == null && !fees) return@PosCard PosText(stringResource(R.string.fnb_dine_fees_later), TextRole.SecondarySub)
    GiftedRow(DineRules.gifted(b.menu, o))
    bill?.let { DiscountRows(it.discounts) }
    val service = DineRules.serviceFee(b.settings, sub); val tea = DineRules.teaFee(b.settings, o)
    if (fees && !service.isZero) KeyValue(stringResource(R.string.fnb_dine_service, b.settings.serviceRate), service.format(), num = true)
    if (fees && !tea.isZero) KeyValue(stringResource(R.string.fnb_dine_tea), tea.format(), num = true)
    if (!fees && known && bill != null) DineRules.otherFees(sub, bill).takeIf { !it.isZero }?.let { KeyValue(stringResource(DineR.string.dine_deal_fees), it.format(), num = true) }
    KeyValue(stringResource(if (bill == null && promised) R.string.fnb_dine_before_deal else R.string.fnb_dine_due), (bill?.due ?: DineRules.total(b, o)).format(), num = true, big = true, topBorder = true)
    bill?.takeIf { it.paid?.isZero == false }?.let { KeyValue(stringResource(R.string.fnb_dine_got), it.paid?.format().orEmpty(), num = true); KeyValue(stringResource(R.string.fnb_dine_left), it.left.format(), num = true) }
}

/** 没有权限的不列，离线的停用；收过钱要先退款，不给取消 */
@Composable
private fun CheckActions(s: CheckScene) {
    val c = s.c; val ui = s.ui; val unpaid = s.stage == CheckStage.Unpaid; val cancel = unpaid && s.canStart
    val print = rememberAccess().allows(PrintActions.Submit)
    if (unpaid && !cancel) PosText(stringResource(R.string.fnb_dine_no_undo), TextRole.SecondarySub)
    if (print || cancel) PosCard(padding = CardPadding.List) {
        if (print) PosListItem(stringResource(R.string.fnb_dine_prebill), icon = "print", divider = cancel, subtitle = if (ui.printing) stringResource(R.string.fnb_dine_sending) else null,
            enabled = s.online && !ui.printing, hint = ui.printError, hintTone = Tone.Bad, onClick = c::printPreBill)
        if (cancel) PosListItem(stringResource(R.string.fnb_dine_undo), icon = "refund", subtitle = stringResource(R.string.fnb_dine_undo_sub), divider = false, enabled = s.online && !ui.working, onClick = c::askCancel)
    }
}

/** 整桌的服务费、茶位费：试算只给合计，照门店设定拆得开才分两行 */
@Composable
internal fun tableFees(b: DineBoard, o: TableOrder, q: DineQuote): FeeRows {
    val service = DineRules.serviceFee(b.settings, q.goods); val tea = DineRules.teaFee(b.settings, o)
    return if (service + tea != q.fee) listOf(stringResource(DineR.string.dine_deal_fees) to q.fee)
    else listOf(stringResource(DineR.string.dine_deal_service, "${b.settings.serviceRate}") to service, stringResource(DineR.string.dine_deal_tea, "${o.people}") to tea)
}
