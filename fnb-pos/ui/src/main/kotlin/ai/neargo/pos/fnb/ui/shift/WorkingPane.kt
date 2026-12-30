package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.Stat
import ai.neargo.pos.core.designsystem.components.StatStrip
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.shift.CashCountUi
import ai.neargo.pos.feature.shift.CloseShiftUi
import ai.neargo.pos.feature.shift.diffText
import ai.neargo.pos.feature.shift.shiftNotes
import ai.neargo.pos.feature.shift.signedText
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.fnb.ui.kit.SidePane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 当班中：左边做事（点钞、现金进出），右边一直是钱箱的数字和交班 */
@Composable
internal fun WorkingPane(desk: ShiftDesk, online: Boolean) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val money by desk.close.ui.collectAsState()
    val count by desk.count.ui.collectAsState()
    val ui by desk.ui.collectAsState()
    val counted = ui.counted
    val buttons: @Composable ColumnScope.() -> Unit = { CloseButtons(desk, ui, count, counted && online) }
    WideWorkbench(
        side = { SidePane(buttons) { DrawerNotices(money, ui); DrawerCard(money, count, counted) } },
        summary = { Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { DrawerNotices(money, ui); DrawerStrip(count, counted); buttons() } },
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
            SegmentedControl(listOf(stringResource(PosR.string.sh_count_title), stringResource(PosR.string.sh_io_title)), tab, { tab = it }, Modifier.fillMaxWidth())
            Box(Modifier.weight(1f)) { if (tab == 0) CountPane(desk, count, counted) else CashIoPane(desk.io, online) }
        }
    }
}

@Composable
private fun DrawerNotices(money: CloseShiftUi, ui: ShiftDeskUi) {
    money.notice?.let { PosNotice(it, tone = Tone.Warn, icon = "wifix") }
    money.shift?.let { s -> shiftNotes(s).forEach { PosNotice(it, tone = Tone.Warn, icon = "alert") } }
    if (money.salesFailed) PosNotice(stringResource(if (money.cashIncomeMissing) PosR.string.sh_orders_failed_cash else PosR.string.sh_orders_failed_sales), tone = Tone.Bad)
    if (ui.retry) PosNotice(stringResource(R.string.fnb_shift_retry), tone = Tone.Warn, icon = "alert")
    ui.batchError?.let { PosNotice(it, tone = Tone.Bad, icon = "card") }
}

@Composable
private fun DrawerCard(m: CloseShiftUi, count: CashCountUi, counted: Boolean) = PosCard {
    val s = m.shift ?: return@PosCard
    KeyValue(stringResource(PosR.string.sh_float), s.float.format(), num = true)
    KeyValue(stringResource(PosR.string.sh_cash_sales), m.cashIncome?.format() ?: "—", num = true)
    KeyValue(stringResource(PosR.string.sh_io_title), m.cashInOut.signedText(), num = true)
    KeyValue(stringResource(PosR.string.sh_expected), count.expected.format(), valueColor = Pos.colors.ink, big = true, topBorder = true)
    KeyValue(stringResource(PosR.string.sh_counted), if (counted) count.total.format() else "—", num = true, topBorder = true)
    if (counted) KeyValue(stringResource(PosR.string.sh_difference), count.diff.diffText(), valueColor = if (count.diff.isZero) Pos.colors.ok else Pos.colors.bad, num = true)
}

/** 窄屏放不下整张卡，只留三个数 */
@Composable
private fun DrawerStrip(count: CashCountUi, counted: Boolean) = StatStrip(listOf(
    Stat(stringResource(PosR.string.sh_expected), count.expected.format()),
    Stat(stringResource(PosR.string.sh_counted), if (counted) count.total.format() else "—"),
    Stat(stringResource(PosR.string.sh_difference), if (counted) count.diff.diffText() else "—", if (!counted) Tone.Neutral else if (count.diff.isZero) Tone.Ok else Tone.Bad),
))

@Composable
private fun CloseButtons(desk: ShiftDesk, ui: ShiftDeskUi, count: CashCountUi, ready: Boolean) {
    var asking by rememberSaveable { mutableStateOf(false) }
    val can = ready && count.canConfirm && !ui.closing
    if (!ui.counted) PosNotice(stringResource(PosR.string.sh_count_required), tone = Tone.Warn, icon = "alert")
    else if (count.needsReason && count.reason == null) PosNotice(stringResource(PosR.string.sh_count_why), tone = Tone.Warn, icon = "alert")
    PosButton(stringResource(PosR.string.sh_count_confirm), desk::saveCount, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = can, loading = count.saving && !ui.closing)
    PosButton(
        stringResource(PosR.string.sh_close_title), { asking = true }, Modifier.fillMaxWidth(), enabled = can,
        loading = ui.closing, loadingText = stringResource(PosR.string.sh_settling),
    )
    if (asking) PosDialog(
        stringResource(R.string.fnb_shift_ask), stringResource(R.string.fnb_shift_ask_body, count.total.format(), count.diff.diffText()),
        stringResource(PosR.string.sh_close_title), onConfirm = { asking = false; desk.finish() }, onDismiss = { asking = false }, danger = false,
    )
}
