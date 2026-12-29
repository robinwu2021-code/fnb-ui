package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.designsystem.components.ChoiceFlow
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosKeypad
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.sale.CashController
import ai.neargo.pos.feature.sale.CashUi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 收现金：快捷金额、键盘、找零。不够就按不了确认。放得下就左边金额、右边键盘，不用滚动 */
@Composable
internal fun CashPanel(c: CashController, ui: CashUi) = BoxWithConstraints {
    if (maxWidth >= SPLIT_AT) Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { Received(c, ui) }
        PosKeypad(c::key, Modifier.weight(1f))
    } else Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { Received(c, ui); PosKeypad(c::key) }
}

@Composable
private fun Received(c: CashController, ui: CashUi) {
    val received = ui.receivedMoney; val total = c.total
    ui.error?.let { PosNotice(it, tone = Tone.Bad) }
    PosCard {
        KeyValue(stringResource(PosR.string.pos_received), received.format(), num = true, big = true)
        if (received >= total) KeyValue(stringResource(PosR.string.pos_change), (received - total).format(), valueColor = Pos.colors.ok, num = true, big = true, topBorder = true)
        else KeyValue(stringResource(PosR.string.pos_change), stringResource(PosR.string.sale_short_by, (total - received).format()), valueColor = Pos.colors.bad, num = true, topBorder = true)
    }
    ChoiceFlow { c.quick.forEach { (label, m) -> PosChip(label, received == m, { c.pick(m) }) } }
}

private val SPLIT_AT = 600.dp
