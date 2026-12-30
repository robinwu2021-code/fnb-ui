package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ChoiceFlow
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosKeypad
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.hardware.CashDrawer
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.core.ui.rememberVerdict
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.shift.CashIoController
import ai.neargo.pos.feature.shift.CashIoUi
import ai.neargo.pos.feature.shift.CashKind
import ai.neargo.pos.feature.shift.CashMovement
import ai.neargo.pos.core.access.ShiftActions
import ai.neargo.pos.feature.shift.reasonText
import ai.neargo.pos.feature.shift.signedText
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.getKoin

/** 现金进出：左边记一笔，右边是这一班记过的 */
@Composable
internal fun CashIoPane(c: CashIoController, online: Boolean) {
    val ui by c.ui.collectAsState()
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(1f).fillMaxHeight()) { EntryForm(c, ui, online) }
        PaneColumn(Modifier.weight(1f).fillMaxHeight()) {
            GroupTitle(stringResource(PosR.string.sh_io_records))
            if (ui.records.isEmpty()) PosNotice(stringResource(PosR.string.sh_none_word))
            else ListCard(ui.records) { m, divider -> RecordRow(m, divider = divider) }
            if (rememberDrawer() != null) PosCard(padding = CardPadding.List) {
                PosListItem(stringResource(PosR.string.sh_io_open_drawer), icon = "cash", divider = false, onClick = c::openDrawer)
            }
        }
    }
}

@Composable
private fun rememberDrawer(): CashDrawer? { val koin = getKoin(); return remember(koin) { koin.getOrNull<CashDrawer>() } }

@Composable
private fun EntryForm(c: CashIoController, ui: CashIoUi, online: Boolean) {
    // 取钱另有权限；没有就先灰掉，不要填完按了才说不行
    val allowed = ui.kind == CashKind.In || rememberSlot(ShiftActions.CashOut).enabled
    SegmentedControl(CashKind.entries.map { it.label }, ui.kind.ordinal, { c.kind(CashKind.entries[it]) }, Modifier.fillMaxWidth())
    PosCard { BigAmount(ui.amount, Modifier.align(Alignment.CenterHorizontally), color = if (ui.amount.isZero) Pos.colors.sub else null, rolling = false) }
    ChoiceFlow { ui.reasons.forEach { r -> PosChip(reasonText(r), ui.reason == r, { c.reason(r) }) } }
    LockNotice(rememberVerdict(ShiftActions.CashOut).word?.takeIf { ui.kind == CashKind.Out })
    PosKeypad(c::key)
    PosButton(
        stringResource(PosR.string.rf_step_confirm), c::confirm, Modifier.fillMaxWidth(), enabled = ui.canConfirm && online && allowed,
        loading = ui.saving, loadingText = stringResource(PosR.string.sh_io_saving),
    )
}

@Composable
private fun RecordRow(m: CashMovement, divider: Boolean) = PosListItem(
    reasonText(m.reason), subtitle = listOfNotNull(m.docNo, TaiwanTime.hhmm(m.atMs), m.by).joinToString(" · "), divider = divider,
    trailing = { TrailingAmount(m.signed.signedText(), tone = if (m.kind == CashKind.In) Tone.Ok else Tone.Bad) },
)
