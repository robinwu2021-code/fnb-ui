package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosKeypad
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.feature.shift.OpenShiftController
import ai.neargo.pos.feature.shift.OpenShiftUi
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SidePane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 开班：左边填备用金，右边是谁、哪一台和「開始營業」 */
@Composable
internal fun OpenShiftPane(c: OpenShiftController, seat: ShiftSeat, online: Boolean, onDayEnd: () -> Unit) {
    val ui by c.ui.collectAsState()
    val go = @Composable {
        PosButton(
            stringResource(PosR.string.sh_open_go), c::open, Modifier.fillMaxWidth(), enabled = ui.float != null && online,
            loading = ui.opening, loadingText = stringResource(PosR.string.sh_opening),
        )
    }
    WideWorkbench(side = { SidePane({ go() }) { OpenInfo(seat, ui, onDayEnd) } }, summary = { go() }) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            PaneColumn(Modifier.widthIn(max = 560.dp)) { FloatCard(ui, c::pick); PosKeypad(c::key) }
        }
    }
}

@Composable
private fun FloatCard(ui: OpenShiftUi, onPick: (Money) -> Unit) = PosCard {
    val float = ui.float
    PosText(stringResource(PosR.string.sh_open_float), TextRole.Caption)
    BigAmount(float ?: Money(0), color = if (float == null) Pos.colors.sub else null, rolling = false)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OpenShiftController.FLOATS.forEach { m -> PosChip(m.plain(), float == m, { onPick(m) }) } }
    val note = when {
        float == null -> stringResource(PosR.string.sh_open_float_need)
        float.isZero -> stringResource(PosR.string.sh_open_float_zero, float.format())
        else -> stringResource(PosR.string.sh_open_float_note)
    }
    PosText(note, TextRole.Caption, tone = if (float == null) TextTone.Warn else null)
    // 没开成的原因放在金额旁边，窄屏右栏收起时也看得到
    ui.error?.let { PosNotice(it, tone = if (ui.offline) Tone.Warn else Tone.Bad, icon = if (ui.offline) "wifix" else "alert") }
}

@Composable
private fun OpenInfo(seat: ShiftSeat, ui: OpenShiftUi, onDayEnd: () -> Unit) {
    PosCard(padding = CardPadding.List) {
        PosListItem(seat.staff.name, subtitle = "${seat.staff.role} · ${seat.device}", leading = { IconAvatar("user", size = 38.dp, circle = true) }, divider = false)
    }
    if (!ui.opening && rememberDayEndReady()) PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(PosR.string.sh_day_entry_open), subtitle = stringResource(PosR.string.sh_day_entry_open_sub), icon = "receipt", divider = false, onClick = onDayEnd)
    }
}
