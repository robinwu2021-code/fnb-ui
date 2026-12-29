package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.methodHead
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 收好了：金额、找零、小票。发票等第 6 批 */
@Composable
internal fun PaidPane(desk: CheckoutDesk, paid: PayStep.Paid, toDine: () -> Unit) {
    val order = paid.order
    val slip by desk.slips.slip.collectAsState()
    val again = stringResource(if (slip == SlipState.Sent) R.string.fnb_sale_slip_again else R.string.fnb_sale_slip)
    PayFrame(order.total, {
        PayButtons(
            PayAction(stringResource(PosR.string.pos_done)) { desk.next(); if (paid.dine) toDine() },
            PayAction(again, enabled = slip != SlipState.NoPrinter && slip != SlipState.Unsure, busy = slip == SlipState.Printing) { desk.slips.print(order) },
        )
    }) {
        SlipNotice(slip)
        ResultCard("check", Tone.Ok, stringResource(PosR.string.sale_paid_title), order.total, null)
        order.change?.takeUnless { it.isZero }?.let {
            PosCard {
                PosText(stringResource(PosR.string.pos_change), TextRole.SecondarySub, Modifier.align(Alignment.CenterHorizontally))
                BigAmount(it, Modifier.align(Alignment.CenterHorizontally), size = AmountSize.L, rolling = false)
            }
        }
        PosCard {
            KeyValue(order.methodHead(), "${order.time}  ${order.total.format()}", num = true)
            order.received?.let { KeyValue(stringResource(PosR.string.pos_received), it.format(), num = true) }
            KeyValue(stringResource(PosR.string.sale_pay_no), order.no, num = true)
            order.storeOrder?.let { KeyValue(stringResource(PosR.string.unsure_order_no), it.storeOrderNo, num = true) }
        }
    }
}

@Composable
private fun SlipNotice(s: SlipState) = when (s) {
    SlipState.None -> Unit
    SlipState.NoPrinter -> PosNotice(stringResource(R.string.fnb_sale_slip_none), icon = "print")
    SlipState.Printing -> PosNotice(stringResource(R.string.fnb_sale_slip_printing), icon = "print")
    SlipState.Sent -> PosNotice(stringResource(R.string.fnb_sale_slip_sent), tone = Tone.Ok, icon = "print")
    is SlipState.Failed -> PosNotice(s.outcome.word, tone = Tone.Bad, icon = "print")
    SlipState.Unsure -> PosNotice(stringResource(R.string.fnb_sale_slip_unsure), tone = Tone.Warn, icon = "print")
}
