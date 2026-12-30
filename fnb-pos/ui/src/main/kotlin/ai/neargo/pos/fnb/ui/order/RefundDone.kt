package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.feature.orders.RefundLegKind
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.StatusCircle
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.printing.PrintSettings
import ai.neargo.pos.core.printing.Printing
import ai.neargo.pos.core.printing.SlipDoc
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.dine.of
import ai.neargo.pos.feature.orders.RefundProgress
import ai.neargo.pos.feature.orders.RefundResult
import ai.neargo.pos.feature.orders.RefundUi
import ai.neargo.pos.feature.orders.anyInPerson
import ai.neargo.pos.feature.orders.doc
import ai.neargo.pos.feature.orders.documentNo
import ai.neargo.pos.feature.orders.noteRes
import ai.neargo.pos.feature.orders.ticketRef
import ai.neargo.pos.feature.orders.titleRes
import ai.neargo.pos.feature.orders.toRefundSlip
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** 退款结果：退好了、还在处理、有失败的、结果不明；不明的只能查，不给重退 */
@Composable
internal fun RefundDone(refresh: () -> Unit, ui: RefundUi, orderNo: String, nav: OrderNav, replayed: Boolean = false) {
    val done = ui.result as? RefundResult.Done
    val progress = done?.legs?.takeIf { it.isNotEmpty() }?.let(RefundProgress::of)
    val finished = done != null && (progress == null || progress == RefundProgress.Done)
    AutoRefundSlip(done, ui, finished)
    LaunchedEffect(done != null) { if (done != null) nav.settled(orderNo) }
    WideWorkbench(side = { SidePane({ RefundDoneButtons(refresh, ui, done, finished, orderNo, nav) }) { if (done != null) RefundFacts(ui, done) } }, summary = { Column { RefundDoneButtons(refresh, ui, done, finished, orderNo, nav) } }) {
        PaneColumn(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusCircle(if (finished) Tone.Ok else if (progress == RefundProgress.Failed) Tone.Bad else Tone.Warn, icon = if (finished) "check" else if (progress == RefundProgress.Failed) "x" else "clock", size = 72.dp)
                PosText(progress?.let { stringResource(it.titleRes) } ?: stringResource(if (done != null) PosR.string.rf_done else PosR.string.rf_unconfirmed), TextRole.TitleM)
                if (done != null) BigAmount(-ui.refunded, size = AmountSize.L, color = Pos.colors.bad, rolling = false)
                PosText(stringResource(when {
                    done == null -> PosR.string.rf_unclear
                    progress == RefundProgress.Done && done.legs.anyInPerson -> PosR.string.rf_done_in_person
                    progress != null -> progress.noteRes
                    done.order.pendingSync -> PosR.string.rf_saved_local
                    else -> PosR.string.rf_done_note
                }), TextRole.Caption)
            }
            ui.error?.let { PosNotice(it, tone = Tone.Bad) }
            if (done != null && done.legs.isNotEmpty()) RefundLegs(done.legs, justSent = !replayed)
            // 上次就退好了的现金可能已经给过，别叫店员再给一次
            if (replayed && done?.legs.orEmpty().any { it.kind == RefundLegKind.Cash }) PosNotice(stringResource(R.string.fnb_dine_ord_rf_given), tone = Tone.Warn, icon = "cash")
        }
    }
}

@Composable
private fun RefundFacts(ui: RefundUi, done: RefundResult.Done) = PosCard {
    KeyValue(stringResource(PosR.string.rf_how), refundHowWord(done.how))
    KeyValue(stringResource(PosR.string.rf_reason), refundReason(ui.reason.orEmpty()))
    DocumentNumberRow(stringResource(PosR.string.order_no_refund), done.documentNo)
    if (done.order.pendingSync) KeyValue(stringResource(PosR.string.rf_sync), stringResource(PosR.string.olist_tag_sync))
}

private fun RefundResult.Done.slip(ui: RefundUi, s: PrintSettings): SlipDoc = toRefundSlip(order, ui.refunded, ui.reason.orEmpty(), ui.approverCode, ui.sel).doc(s).copy(ticket = ticketRef())

/** 店里设了退款后出退款单：各笔都退好才出，同一张只自动印一次 */
@Composable
private fun AutoRefundSlip(done: RefundResult.Done?, ui: RefundUi, finished: Boolean) {
    val printing = koinInject<Printing>(); val notify = rememberNotify()
    LaunchedEffect(done?.refundNo, finished) {
        if (done != null && finished && printing.settings.value.auto.refund) printing.print(done.slip(ui, printing.settings.value), "refund:${done.refundNo}").let { if (!it.ok) notify(it.word) }
    }
}

@Composable
private fun RefundDoneButtons(refresh: () -> Unit, ui: RefundUi, done: RefundResult.Done?, finished: Boolean, orderNo: String, nav: OrderNav) {
    val printing = koinInject<Printing>(); val scope = rememberCoroutineScope(); val notify = rememberNotify()
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        val half = Modifier.weight(1f)
        when {
            done == null -> PosButton(stringResource(PosR.string.rf_query), { nav.ask(orderNo) }, half)
            !finished -> PosButton(stringResource(PosR.string.rf_refresh), refresh, half, kind = ButtonKind.Secondary, icon = "refresh", loading = ui.busy)
            else -> PosButton(stringResource(PosR.string.rf_print), { scope.launch { notify(printing.print(done.slip(ui, printing.settings.value)).word) } }, half, kind = ButtonKind.Secondary, icon = "print")
        }
        PosButton(stringResource(PosR.string.rf_to_order), nav::back, half, kind = if (done != null) ButtonKind.Primary else ButtonKind.Secondary)
    }
}
