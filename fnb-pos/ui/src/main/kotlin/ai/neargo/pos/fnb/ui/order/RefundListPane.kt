package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.DateRangeField
import ai.neargo.pos.core.designsystem.components.DateRanges
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.ErrorState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.core.ui.loadError
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.orders.Order
import ai.neargo.pos.feature.orders.PayState
import ai.neargo.pos.feature.orders.RefundFilter
import ai.neargo.pos.feature.orders.RefundSlip
import ai.neargo.pos.feature.orders.RefundTarget
import ai.neargo.pos.feature.orders.RefundsController
import ai.neargo.pos.feature.orders.RefundsUi
import ai.neargo.pos.feature.orders.StoreRefundController
import ai.neargo.pos.feature.orders.StoreRefundState
import ai.neargo.pos.feature.orders.failedAmount
import ai.neargo.pos.feature.orders.headline
import ai.neargo.pos.feature.orders.payWord
import ai.neargo.pos.feature.orders.res
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.printer.tone
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.rememberStaffNames
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import java.time.LocalDate

/** 退款單：一段日期里的每一次退款；右边看各笔退到哪。[OrderNav.picked] 存「订单号|退款单号」 */
@Composable
internal fun RefundListPane(nav: OrderNav) {
    val c = rememberController { RefundsController(get(), get(), it) }
    ReloadOnResume { c.load() }
    val ui by c.ui.collectAsState(); val list = ui.list; val f = ui.failure
    val load: Load<*> = if (list != null) Load.Ready(list) else if (f != null) Load.Failed(f) else Load.Loading
    var dates by remember { mutableStateOf(false) }
    val picked = nav.picked?.split("|")
    ListDetailPage(
        null, load, { c.load() }, orderTabs(nav), bar = { RefundBar(c, ui) { dates = true } },
        side = picked?.let { p -> { key(nav.picked) { RefundSide(p[0], p.getOrNull(1)?.takeIf { it.isNotEmpty() }, nav) } } },
        empty = { OrderHint(R.string.fnb_dine_ord_pick) },
    ) { RefundRows(c, ui) { t -> nav.open(t) } }
    if (dates) RefundDates(ui, c) { dates = false }
}

/** 看哪一种、哪一段日期 */
@Composable
private fun RefundBar(c: RefundsController, ui: RefundsUi, onDates: () -> Unit) {
    PosChipRow(RefundFilter.entries.map { stringResource(it.res) }, ui.filter.ordinal, { c.filter(RefundFilter.entries[it]) })
    val range = if (ui.byRefundDay) PosR.string.rf_list_range_refund else PosR.string.rf_list_range
    val change = stringResource(PosR.string.rf_list_change)
    GroupTitle(stringResource(range, ui.from.short(), ui.to.short()), actionText = change, onAction = onDates)
}

private fun LocalDate.short() = toString().drop(5)

private fun OrderNav.open(t: RefundTarget) = when (t) {
    is RefundTarget.Detail -> picked = "${t.orderNo}|${t.refundNo.orEmpty()}"
    // 没有退款单号＝还没有定论的那一笔
    is RefundTarget.Status -> ask(t.orderNo, t.refundNo)
    is RefundTarget.Order -> go(OrderPage.Store, t.orderNo)
}

private val RefundFilter.res get() = when (this) {
    RefundFilter.All -> PosR.string.word_all
    RefundFilter.Todo -> PosR.string.rf_filter_todo
    RefundFilter.Processing -> PosR.string.word_refund_processing
    RefundFilter.Done -> PosR.string.word_pay_refunded
}

@Composable
private fun RefundRows(c: RefundsController, ui: RefundsUi, onOpen: (RefundTarget) -> Unit) {
    if (ui.failure != null || ui.list?.missing == true) PosNotice(stringResource(PosR.string.rf_list_missing), tone = Tone.Warn, icon = "alert", actionText = stringResource(PosR.string.pos_retry), onAction = { c.load(refresh = true) })
    if (ui.list?.incomplete == true) PosNotice(stringResource(if (ui.byRefundDay) PosR.string.rf_list_too_many_refund else PosR.string.rf_list_too_many), tone = Tone.Warn, icon = "alert")
    val waiting = ui.shownPending; val rows = ui.shown; val slips = ui.shownSlips; val n = waiting.size + rows.size + slips.size
    if (n == 0) return EmptyState(stringResource(PosR.string.rf_list_empty), icon = "refund")
    // 后端没给退款人姓名时只有人员编号：照名册写姓名
    val name = rememberStaffNames()
    PosCard(padding = CardPadding.List) {
        waiting.forEachIndexed { i, p ->
            PosListItem(refundHowWord(p.how), subtitle = "#${p.orderNo.takeLast(4)} · ${stamp(p.atMs)}", icon = "refund", divider = i + 1 < n, onClick = { onOpen(RefundTarget.Status(p.orderNo, null)) },
                trailing = { TrailingAmount(p.request.amount.format(), tags = listOf(refundTag(StoreRefundState.ToConfirm, false))) })
        }
        rows.forEachIndexed { i, r ->
            val tag = refundTag(r.state, r.order.payState == PayState.PartialRefunded)
            PosListItem(r.order.headline, subtitle = "#${r.order.short} · ${stamp(r.order.atMs)}", icon = "refund", hint = r.reason, hintTone = Tone.Bad, divider = waiting.size + i + 1 < n, onClick = { onOpen(r.target) },
                trailing = { r.amount?.let { TrailingAmount(it.format(), tags = listOf(tag)) } ?: TrailingTags(listOf(tag)) })
        }
        slips.forEachIndexed { i, r ->
            RefundSlipRow(r, r.operator?.let(name), waiting.size + rows.size + i + 1 < n, r.target?.let { t -> { onOpen(t) } })
        }
    }
    if (ui.list?.slips != null) PosText(stringResource(PosR.string.rf_list_not_all), TextRole.Caption)
}

private fun stamp(ms: Long) = TaiwanTime.dateTime(ms).substring(5, 16)

@Composable
private fun RefundSlipRow(r: RefundSlip, who: String?, divider: Boolean, onClick: (() -> Unit)?) {
    val how = r.legs.map { payWord(it.name) }.distinct().joinToString("＋").ifEmpty { stringResource(PosR.string.pos_refund) }
    PosListItem(how, icon = r.legs.firstNotNullOfOrNull { it.kind }?.icon ?: "refund", divider = divider, onClick = onClick,
        subtitle = listOfNotNull("#${(r.orderNo ?: r.payNo ?: r.refundNo).takeLast(4)}", stamp(r.atMs), who).joinToString(" · "), hint = r.reason, hintTone = Tone.Bad,
        trailing = { TrailingAmount(r.shownAmount.format(), tags = listOf(refundTag(r.state, false))) })
}

@Composable
private fun RefundDates(ui: RefundsUi, c: RefundsController, onClose: () -> Unit) {
    var a by remember { mutableStateOf<LocalDate?>(ui.from) }; var b by remember { mutableStateOf<LocalDate?>(ui.to) }
    PosSheet(onClose, title = stringResource(if (ui.byRefundDay) PosR.string.rf_list_dates_refund else PosR.string.rf_list_dates)) {
        DateRangeField(a, b, c.today, { x, y -> a = x; b = y })
        PosButton(stringResource(PosR.string.pos_done), { val x = a; val y = b; if (x != null && y != null) { onClose(); c.dates(x, y) } }, Modifier.fillMaxWidth(), enabled = DateRanges.validate(a, b, c.today) == null)
    }
}

/** 一次退款：退多少、各笔到哪、原来那张单 */
@Composable
private fun RefundSide(orderNo: String, refundNo: String?, nav: OrderNav) {
    val c = rememberController(orderNo, refundNo.orEmpty()) { StoreRefundController(get(), orderNo, it, refundNo) }
    LaunchedEffect(orderNo, refundNo) { c.load() }
    val ui by c.ui.collectAsState(); val o = ui.order; val r = ui.refund; val f = ui.failure
    if (o == null) return if (f != null) ErrorState(f.loadError(), f.traceId ?: Ids.traceId(), { c.load() }) else PosSkeleton(SkeletonShape.Detail)
    SidePane({ PosButton(stringResource(PosR.string.pos_view_order), { nav.go(OrderPage.Store, orderNo) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary) }) {
        // 没有这次的明细、也没退过钱：不写 0，也不标已退款
        if (r != null || !o.refundedTotal.isZero) PosCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ui.amount?.let { BigAmount(it, size = AmountSize.M, rolling = false) }
                refundTag(ui.state, o.payState == PayState.PartialRefunded).let { PosTag(it.text, tone = it.tone) }
            }
            r?.failedAmount?.takeIf { it != r.amount }?.let { PosText(stringResource(PosR.string.rf_detail_part_failed, r.amount.format(), it.format()), TextRole.Caption) }
        }
        if (r == null) PosNotice(stringResource(PosR.string.rf_detail_none), tone = Tone.Warn, icon = "alert", actionText = stringResource(PosR.string.pos_retry), onAction = { c.load() })
        else RefundLegs(r.legs, justSent = false)
        PosCard {
            r?.refundNo?.takeIf { it.isNotBlank() }?.let { DocumentNumberRow(stringResource(PosR.string.order_no_refund), it) }
            KeyValue(stringResource(PosR.string.rf_detail_order), "#${o.short}")
            KeyValue(stringResource(PosR.string.rf_detail_checkout), stamp(o.atMs), num = true)
            if (!o.refundedTotal.isZero) KeyValue(stringResource(PosR.string.rf_detail_total), o.refundedTotal.format(), num = true)
        }
    }
}
