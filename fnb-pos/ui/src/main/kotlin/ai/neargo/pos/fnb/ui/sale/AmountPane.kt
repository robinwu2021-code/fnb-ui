package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosKeypad
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 第一步：输入要收多少。上次留下的、还没结果的收款也在这里提醒 */
@Composable
internal fun AmountPane(desk: CheckoutDesk, ui: CheckoutUi, online: Boolean, notices: @Composable () -> Unit) = PayFrame(
    ui.amount.takeUnless { it.isZero },
    { PayButtons(PayAction(stringResource(R.string.fnb_sale_start), enabled = online && !ui.amount.isZero, busy = ui.starting, onClick = desk::start)) },
) {
    if (!online) PosNotice(stringResource(R.string.fnb_sale_offline), tone = Tone.Warn, icon = "wifix")
    if (ui.printerDown) PosNotice(stringResource(R.string.fnb_sale_printer_down), tone = Tone.Bad, icon = "print")
    notices()
    PosCard {
        PosText(stringResource(PosR.string.col_amount_hint), TextRole.SecondarySub, Modifier.align(Alignment.CenterHorizontally))
        BigAmount(ui.amount, Modifier.align(Alignment.CenterHorizontally), size = AmountSize.XL, color = if (ui.amount.isZero) Pos.colors.sub else null, rolling = false)
    }
    PosKeypad(desk::key)
}
