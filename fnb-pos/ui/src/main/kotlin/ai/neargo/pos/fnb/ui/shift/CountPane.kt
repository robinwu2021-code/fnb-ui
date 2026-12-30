package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.designsystem.components.ChoiceFlow
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosKeypad
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.posClickable
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosShapes
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.shift.CashCount
import ai.neargo.pos.feature.shift.CashCountUi
import ai.neargo.pos.feature.shift.reasonText
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** 点钞：左边选面额，右边键盘打张数。手持是一格一格加减，平板有位置放键盘 */
@Composable
internal fun CountPane(desk: ShiftDesk, ui: CashCountUi, counted: Boolean) {
    var denom by rememberSaveable { mutableIntStateOf(CashCount.DENOMS.first()) }
    var fresh by rememberSaveable { mutableStateOf(true) }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(1.1f).fillMaxHeight()) {
            PosCard(padding = CardPadding.List) {
                CashCount.DENOMS.forEach { d -> DenomRow(d, ui.pieces[d] ?: 0, d == denom) { denom = d; fresh = true } }
            }
        }
        PaneColumn(Modifier.weight(1f).fillMaxHeight()) {
            PosKeypad({ k -> desk.setPieces(denom, ShiftDesk.typed(ui.pieces[denom] ?: 0, k, fresh)); fresh = false })
            if (ui.needsReason && counted) {
                GroupTitle(stringResource(PosR.string.sh_count_why))
                ChoiceFlow { CashCount.REASONS.forEach { r -> PosChip(reasonText(r), ui.reason == r, { desk.why(r) }) } }
            }
        }
    }
}

@Composable
private fun DenomRow(denom: Int, pieces: Int, chosen: Boolean, onPick: () -> Unit) {
    val face = Money(denom.toLong())
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).background(if (chosen) Pos.colors.fill else Pos.colors.surface, PosShapes.keypad)
            .posClickable(onClick = onPick).semantics { selected = chosen }.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PosText(face.format(), TextRole.RowTitle, Modifier.weight(1f))
        PosText("× $pieces", if (chosen) TextRole.RowTitle else TextRole.SecondarySub, Modifier.weight(.7f), align = TextAlign.End)
        PosText((face * pieces).format(), TextRole.SecondarySub, Modifier.weight(1f), align = TextAlign.End)
    }
}
