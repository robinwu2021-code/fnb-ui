package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.auth.PermissionSource
import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.printing.blockReason
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.LocalStoreActions
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.dine.l
import ai.neargo.pos.feature.orders.Order
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.RefundController
import ai.neargo.pos.feature.orders.RefundStep
import ai.neargo.pos.feature.orders.RefundUi
import ai.neargo.pos.feature.orders.goodsText
import ai.neargo.pos.feature.orders.hintRes
import ai.neargo.pos.feature.orders.lineBlock
import ai.neargo.pos.feature.orders.payWord
import ai.neargo.pos.feature.orders.refundHow
import ai.neargo.pos.feature.orders.retailLines
import ai.neargo.pos.feature.orders.terminalCard
import ai.neargo.pos.feature.orders.voidOnly
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.fnb.ui.staff.LocalGate
import ai.neargo.pos.starter.rememberController
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

/** 先看这张单有没有不知道结果的退款：有就接着处理那一笔，没有才能新退。进来时定下，途中不换 */
@Composable
internal fun RefundScreen(orderNo: String, nav: OrderNav) {
    val pendings = koinInject<PendingRefunds>()
    var resuming by rememberSaveable(orderNo) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(orderNo) {
        if (resuming != null) return@LaunchedEffect
        val x = pendings.find(orderNo)?.takeIf { it.unsure }
        if (x?.unified == false) nav.ask(orderNo) else resuming = x != null
    }
    when (resuming) { null -> PosSkeleton(SkeletonShape.Detail); true -> RefundResume(orderNo, nav); false -> RefundForm(orderNo, nav) }
}

/** C7 退款：左边选退什么，右边看退多少、为什么、送出；送出后整页换成结果 */
@Composable
private fun RefundForm(orderNo: String, nav: OrderNav) {
    val gate = LocalGate.current; val net = koinInject<NetworkStatus>()
    val c = rememberController(orderNo) { RefundController(get(), orderNo, it, gate, false, get()) { net.online.value } }
    LaunchedEffect(orderNo) { c.load() }
    val ui by c.ui.collectAsState()
    val back = { if (ui.step == RefundStep.Result || !c.back()) nav.back() }
    BackHandler(onBack = back)
    if (ui.step == RefundStep.Result) return RefundDone(c::refreshProgress, ui, orderNo, nav)
    val o = ui.order
    val load: Load<*> = if (o != null) Load.Ready(o) else if (ui.error != null) Load.Failed(AppFailure(FailureKind.Unknown, "order")) else Load.Loading
    ListDetailPage(
        PageHead(stringResource(PosR.string.rf_title) + (o?.let { " · #${it.short}" } ?: ""), back), load, { c.load() },
        side = { if (o != null) if (ui.step == RefundStep.Pick) RefundAmount(c, ui, o) else RefundConfirm(c, ui, o) },
        buttons = { if (o != null) RefundButtons(c, ui, o) },
    ) { if (o != null) RefundItems(c, ui, o) }
}

@Composable
private fun RefundItems(c: RefundController, ui: RefundUi, o: Order) {
    val pick = ui.step == RefundStep.Pick
    PosText(stringResource(PosR.string.rf_refundable, o.displayNo, o.refundable.format()), TextRole.Caption)
    if (o.voidOnly) PosNotice(stringResource(PosR.string.order_void_only), tone = Tone.Warn, icon = "lock")
    PosCard(padding = CardPadding.List) {
        o.items.forEachIndexed { i, x ->
            val max = c.maxOf(i); val block = o.lineBlock(i)?.takeIf { max > 0 }
            PosListItem(goodsText(x.name), divider = i < o.items.lastIndex, hint = block, hintTone = block?.let { Tone.Warn },
                subtitle = if (x.price.isNegative) stringResource(PosR.string.rf_discount_line) else if (block != null) x.amount.format() else stringResource(PosR.string.rf_line_left, x.price.format(), max),
                trailing = {
                    when {
                        x.price.isNegative -> PosTag(x.amount.format())
                        max == 0 -> PosTag(stringResource(PosR.string.rf_line_all_done))
                        block != null -> PosTag(stringResource(PosR.string.rf_line_by_amount), tone = Tone.Warn)
                        o.voidOnly || !pick -> PosTag("× ${if (pick) max else ui.sel[i] ?: 0}")
                        else -> QuantityStepper(ui.sel[i] ?: 0, { q -> c.setQty(i, q) }, max = max)
                    }
                })
        }
    }
    if (pick && !o.voidOnly && !o.refundable.isZero) Row { PosChip(stringResource(PosR.string.rf_select_all), false, c::selectAll) }
}

@Composable
private fun RefundAmount(c: RefundController, ui: RefundUi, o: Order) {
    PosCard {
        PosText(stringResource(if (o.retailLines && ui.lines.isNotEmpty()) PosR.string.rf_estimate else PosR.string.rf_amount), TextRole.Caption)
        BigAmount(ui.amount, size = AmountSize.M, rolling = false)
    }
    if (o.unifiedRefund) PosTextField(ui.amountText, c::setAmount, label = stringResource(if (o.retailLines) PosR.string.rf_amount_retail else PosR.string.rf_amount_direct),
        hint = stringResource(PosR.string.rf_amount_max, o.refundable.format()), keyboard = KeyboardType.Number)
    if (o.amounts != null) PosText(stringResource(PosR.string.discount_refund_note), TextRole.Caption)
    ui.error?.let { PosNotice(it, tone = Tone.Bad) }
}

/** 送出前再看一次：多少、怎么退、为什么 */
@Composable
private fun RefundConfirm(c: RefundController, ui: RefundUi, o: Order) {
    PosCard {
        PosText(stringResource(PosR.string.rf_amount), TextRole.Caption)
        BigAmount(ui.amount, size = AmountSize.L, color = Pos.colors.bad, rolling = false)
        KeyValue(stringResource(PosR.string.rf_how), refundHowWord(o.refundHow.first))
    }
    if (ui.allocation.isNotEmpty()) ListCard(ui.allocation) { l, divider -> PosListItem(payWord(l.name), subtitle = l.kind?.let { stringResource(it.hintRes) }, icon = l.kind?.icon ?: "refund", divider = divider, trailing = { TrailingAmount(l.amount.format()) }) }
    GroupTitle(stringResource(PosR.string.rf_reason_required))
    ChipFlow { RefundController.REASONS.forEach { r -> SmallChip(refundReason(r), ui.reason == r) { c.reason(r) } } }
    c.blockReason?.let { PosNotice(it, tone = Tone.Bad, icon = "wifix") }
    if (o.offlineLocal && !c.blocked) PosNotice(stringResource(PosR.string.rf_offline_local), tone = Tone.Warn, icon = "upload")
    ui.error?.let { PosNotice(it, tone = Tone.Bad) }
}

@Composable
private fun RefundButtons(c: RefundController, ui: RefundUi, o: Order) {
    val access = rememberAccess(); val perms by koinInject<PermissionSource>().current.collectAsState(); val me by koinInject<StaffSession>().current.collectAsState()
    // 上一笔还没结果的只能照原样再送：可能已经退完，不看还剩多少
    val open = o.canRefundWith(access) && !o.terminalCard && (ui.unconfirmed || !o.refundable.isZero) && o.refundOpen(LocalStoreActions.current)
    if (!open) PosNotice(stringResource(PosR.string.rf_not_allowed), tone = Tone.Warn, icon = "lock")
    if (ui.step == RefundStep.Pick) return PosButton(stringResource(PosR.string.order_collect_next), c::next, Modifier.fillMaxWidth(), enabled = open && !ui.amount.isZero, loading = ui.busy)
    PosButton(stringResource(PosR.string.rf_submit), {
        if (open) c.submit(perms?.takeIf { it.staffNo == me?.id }?.employeeCode ?: me?.employeeCode)
    }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, enabled = open && (c.canSubmit || ui.busy), loading = ui.busy, loadingText = stringResource(PosR.string.rf_submitting))
}
