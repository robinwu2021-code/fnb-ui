package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.access.PrintActions
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.ErrorState
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.printing.DocKind
import ai.neargo.pos.core.printing.PrinterRegistry
import ai.neargo.pos.core.printing.Printing
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.core.ui.LocalStoreActions
import ai.neargo.pos.core.ui.loadError
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.orders.Order
import ai.neargo.pos.feature.orders.OrderRepository
import ai.neargo.pos.feature.orders.OrderStatus
import ai.neargo.pos.feature.orders.PayState
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.StoreRefund
import ai.neargo.pos.feature.orders.goodsText
import ai.neargo.pos.feature.orders.methodRes
import ai.neargo.pos.feature.orders.reprintDoc
import ai.neargo.pos.feature.orders.res
import ai.neargo.pos.feature.orders.terminalCard
import ai.neargo.pos.feature.orders.withRefunded
import ai.neargo.pos.feature.printer.tone
import ai.neargo.pos.feature.sale.note
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.shift.SidePane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private sealed interface ShownOrder {
    data object Loading : ShownOrder
    data class Failed(val failure: AppFailure) : ShownOrder
    data class Ready(val order: Order, val refund: StoreRefund?) : ShownOrder
}

/** 一张收款单的明细。[onChanged] 状态变了，清单要重读 */
@Composable
internal fun StoreOrderSide(no: String, nav: OrderNav, onChanged: () -> Unit) {
    val repo = koinInject<OrderRepository>(); val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<ShownOrder>(ShownOrder.Loading) }
    val load: () -> Unit = {
        scope.launch {
            state = when (val r = repo.get(no)) {
                is AppResult.Err -> ShownOrder.Failed(r.failure)
                is AppResult.Ok -> ShownOrder.Ready(repo.withRefunded(r.value), r.value.takeIf { it.unifiedRefund && it.refundable != it.total }?.let { repo.storeRefundProgress(it.no, null).getOrNull() })
            }
        }
    }
    LaunchedEffect(no) { load() }
    when (val s = state) {
        ShownOrder.Loading -> PosSkeleton(SkeletonShape.Detail)
        is ShownOrder.Failed -> ErrorState(s.failure.loadError(), s.failure.traceId ?: Ids.traceId(), load)
        is ShownOrder.Ready -> SidePane({ StoreOrderButtons(s.order, nav) { load(); onChanged() } }) { StoreOrderDetail(s.order, s.refund) }
    }
}

@Composable
private fun StoreOrderDetail(o: Order, refund: StoreRefund?) {
    PosCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BigAmount(o.total, size = AmountSize.M, rolling = false)
            PosTag(stringResource(o.payState.res), tone = o.payState.tone)
        }
        DocumentNumberRow(stringResource(R.string.fnb_dine_ord_no), o.displayNo)
        KeyValue(stringResource(R.string.fnb_dine_ord_time), TaiwanTime.dateTime(o.atMs).dropLast(3), num = true)
        KeyValue(stringResource(PosR.string.pos_payment_method), stringResource(o.methodRes))
        o.received?.let { KeyValue(stringResource(PosR.string.pos_received), it.format(), num = true); KeyValue(stringResource(PosR.string.pos_change), (it - o.total).format(), num = true) }
        if (o.staff.isNotBlank()) KeyValue(stringResource(PosR.string.pos_cashier), o.staff)
        o.note?.takeIf { it.isNotBlank() }?.let { KeyValue(stringResource(PosR.string.pos_note), it) }
    }
    if (o.status == OrderStatus.Unknown) PosNotice(stringResource(PosR.string.order_unknown_note), tone = Tone.Warn, icon = "clock")
    if (o.pendingSync) PosNotice(stringResource(PosR.string.order_pending_sync), tone = Tone.Warn, icon = "upload")
    StoreOrderItems(o)
    if (refund != null) RefundLegs(refund.legs, justSent = false)
    if (!o.refundedTotal.isZero) PosCard {
        KeyValue(stringResource(PosR.string.rf_detail_total), o.refundedTotal.format(), num = true)
        KeyValue(stringResource(PosR.string.order_refundable_left), o.refundable.format(), num = true)
    }
}

/** 买了什么；有优惠的单，每行是优惠前的金额，下面列到应收 */
@Composable
private fun StoreOrderItems(o: Order) {
    PosCard(padding = CardPadding.List) {
        o.items.forEachIndexed { i, x ->
            val back = x.refundedQty ?: x.refunded
            PosListItem(goodsText(x.name), subtitle = "${x.price.format()} × ${x.qty}".let { if (back > 0) stringResource(PosR.string.order_line_refunded, it, back) else it },
                divider = i < o.items.lastIndex, trailing = { TrailingAmount(x.amount.format(), negative = x.price.isNegative) })
        }
    }
    val a = o.amounts ?: return
    PosCard {
        KeyValue(stringResource(PosR.string.discount_goods_total), a.goods.format(), num = true)
        a.discounts.forEach { KeyValue(it.name ?: stringResource(if (it.manual) PosR.string.discount_manual else PosR.string.discount_off), "−" + it.amount.format(), num = true) }
        KeyValue(stringResource(PosR.string.discount_payable), o.total.format(), num = true, topBorder = true)
    }
}

/** 能做什么：补印、退款；餐饮店里收的钱照菜退 */
@Composable
private fun StoreOrderButtons(o: Order, nav: OrderNav, reload: () -> Unit) {
    val access = rememberAccess(); val actions = LocalStoreActions.current
    if (o.payState == PayState.ToConfirm || o.payState == PayState.Unpaid) return PosButton(stringResource(PosR.string.rf_check_again), reload, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "refresh")
    // 刷卡单要在刷卡机上退，这版平板没有
    val full = !o.terminalCard && o.canRefundWith(access) && o.refundOpen(actions) && !o.refundable.isZero && !o.noReceipt
    val to = o.refundOrderNo ?: o.no; val pendings = koinInject<PendingRefunds>()
    val unsure by produceState(false, o) { value = pendings.find(to)?.unsure == true }
    val dish = o.dishReturn && access.offers(WorkActions.DineDesk)
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        if (canReprint()) ReprintButton(o, Modifier.weight(1f))
        when {
            unsure -> PosButton(stringResource(PosR.string.rf_query), { nav.refund(to) }, Modifier.weight(1f), icon = "refund")
            dish -> PosButton(stringResource(R.string.fnb_dine_ord_return), { nav.go(OrderPage.PaidReturn) }, Modifier.weight(1f), kind = ButtonKind.Secondary, icon = "refund")
            full -> PosButton(stringResource(PosR.string.pos_refund), { nav.refund(to) }, Modifier.weight(1f), kind = ButtonKind.Danger, icon = "refund")
        }
    }
}

@Composable
private fun canReprint(): Boolean {
    val printers by koinInject<PrinterRegistry>().printers.collectAsState()
    return rememberAccess().offers(PrintActions.Reprint) && printers.any { it.verified && it.accepts(DocKind.Receipt) }
}

@Composable
private fun ReprintButton(o: Order, modifier: Modifier) {
    val printing = koinInject<Printing>(); val scope = rememberCoroutineScope(); val notify = rememberNotify(); var busy by remember { mutableStateOf(false) }
    PosButton(stringResource(PosR.string.pos_reprint), {
        busy = true
        scope.launch { try { notify(printing.print(o.reprintDoc(printing.settings.value).copy(openDrawer = false)).word) } finally { busy = false } }
    }, modifier, kind = ButtonKind.Secondary, icon = "print", loading = busy)
}
