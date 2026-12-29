package ai.neargo.pos.fnb.ui.order

import org.koin.compose.koinInject
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import ai.neargo.pos.feature.orders.ChannelRefund
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.StatusCircle
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.feature.dine.Load
import ai.neargo.pos.feature.orders.ChannelRefundState
import ai.neargo.pos.feature.orders.RefundQueryPhase
import ai.neargo.pos.feature.orders.RefundStatusController
import ai.neargo.pos.feature.orders.RefundStatusUi
import ai.neargo.pos.fnb.ui.dine.DinePage
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 查一笔退款现在到哪。结果不明的：渠道收到了就补记，没收到才能重新退 */
@Composable
internal fun RefundQueryScreen(orderNo: String, refundNo: String?, nav: OrderNav) {
    val c = rememberController(orderNo) { RefundStatusController(get(), get<PadOrders>(), get(), orderNo, refundNo, it) }
    val orders = koinInject<PadOrders>()
    LaunchedEffect(orderNo) { orders.restore(); c.start() }
    val ui by c.ui.collectAsState()
    // 查到结果、补记好了：本机不用再记着
    val known = refundNo == null && ui.order != null && !ui.isPending && (ui.record != null || ui.recorded != null)
    LaunchedEffect(known) { if (known) orders.settled(orderNo) }
    DinePage(stringResource(PosR.string.rf_page_title), nav::back, Load.Ready(Unit), { c.start() }, side = { RefundQueryFacts(ui, orderNo) }, buttons = { RefundQueryButtons(c, ui, orderNo, nav) }) {
        when (val p = ui.phase) {
            RefundQueryPhase.Querying -> { PosSkeleton(SkeletonShape.Detail); PosText(stringResource(PosR.string.rf_querying_note), TextRole.Caption) }
            is RefundQueryPhase.Done -> RefundQueryResult(c, ui, p.result)
            is RefundQueryPhase.Unknown -> {
                PosNotice(p.message, tone = Tone.Warn, icon = "clock")
                if (ui.isPending) PosNotice(stringResource(PosR.string.rf_unclear), tone = Tone.Warn, icon = "alert")
            }
        }
        ui.error?.let { PosNotice(it, tone = Tone.Bad) }
    }
}

@Composable
private fun RefundQueryFacts(ui: RefundStatusUi, orderNo: String) = PosCard {
    BigAmount(-ui.amount, size = AmountSize.M, rolling = false, color = Pos.colors.bad)
    ui.refundNo?.takeIf { it.isNotBlank() }?.let { DocumentNumberRow(stringResource(PosR.string.order_no_refund), it) }
    DocumentNumberRow(stringResource(PosR.string.rf_origin), orderNo)
    if (ui.how.isNotEmpty()) KeyValue(stringResource(PosR.string.rf_how), refundHowWord(ui.how))
}

@Composable
private fun RefundQueryResult(c: RefundStatusController, ui: RefundStatusUi, r: ChannelRefund) {
    val bad = r.state == ChannelRefundState.NotReceived
    PosCard {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusCircle(if (bad) Tone.Bad else Tone.Ok, icon = if (bad) "x" else "check", size = 56.dp)
            Column {
                PosText(stringResource(r.state.label), TextRole.RowTitle)
                PosText(if (bad) stringResource(PosR.string.rf_not_out) else stringResource(PosR.string.rf_checked_at, TaiwanTime.hhmm(r.atMs)), TextRole.Caption)
            }
        }
    }
    when {
        ui.recorded != null -> PosNotice(stringResource(PosR.string.rf_in_records), tone = Tone.Ok, icon = "check")
        ui.isPending && !bad -> PosNotice(stringResource(PosR.string.rf_already), tone = Tone.Ok, icon = "shield")
        c.canRetryRefund -> PosNotice(stringResource(PosR.string.rf_can_resubmit), icon = "shield")
        ui.isPending -> PosNotice(stringResource(PosR.string.refund_check_original), icon = "shield")
    }
}

@Composable
private fun RefundQueryButtons(c: RefundStatusController, ui: RefundStatusUi, orderNo: String, nav: OrderNav) {
    val notify = rememberNotify(); val orders = koinInject<PadOrders>(); val scope = rememberCoroutineScope(); val order = { nav.go(OrderPage.Store, orderNo) }
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        val half = Modifier.weight(1f)
        when {
            ui.recorded != null -> PosButton(stringResource(PosR.string.rf_to_order), order, half)
            c.canRecord || ui.isPending && ui.busy -> PosButton(stringResource(PosR.string.rf_record), { c.record(notify) }, half, loading = ui.busy, loadingText = stringResource(PosR.string.rf_recording))
            c.canRetryRefund -> {
                PosButton(stringResource(PosR.string.rf_give_up), { scope.launch { orders.settled(orderNo); c.dropPending(); order() } }, half, kind = ButtonKind.Secondary)
                PosButton(stringResource(PosR.string.rf_again), { scope.launch { orders.settled(orderNo); c.dropPending { nav.refund(it) } } }, half)
            }
            ui.phase is RefundQueryPhase.Querying -> Unit
            else -> {
                PosButton(stringResource(PosR.string.pos_view_order), order, half, kind = ButtonKind.Secondary)
                PosButton(stringResource(PosR.string.rf_check_again), c::retry, half)
            }
        }
    }
}
