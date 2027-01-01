package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.Stat
import ai.neargo.pos.core.designsystem.components.StatStrip
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.ReceiptPaper
import ai.neargo.pos.core.ui.payMethodWord
import ai.neargo.pos.core.ui.previewLines
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.shift.DayEndController
import ai.neargo.pos.feature.shift.DayEndUi
import ai.neargo.pos.feature.shift.DayShift
import ai.neargo.pos.feature.shift.DayTotals
import ai.neargo.pos.core.access.ShiftActions
import ai.neargo.pos.feature.shift.ShiftLedger
import ai.neargo.pos.feature.shift.diffText
import ai.neargo.pos.feature.shift.readyToClose
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.page.StepColumn
import ai.neargo.pos.fnb.ui.kit.page.StepLoading
import ai.neargo.pos.fnb.ui.kit.page.StepPage
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.rememberStaffNames
import ai.neargo.pos.fnb.ui.kit.LocalGate
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 今天的班都交了、还没日结、这个人能日结：开班页和交班报表才给日结入口 */
@Composable
internal fun rememberDayEndReady(): Boolean {
    if (!rememberSlot(ShiftActions.DayEnd).enabled) return false
    val ledger = koinInject<ShiftLedger>()
    val ready by produceState(false, ledger) { value = ledger.day().getOrNull()?.readyToClose() == true }
    return ready
}

/** C11 钱箱日结：左边各班与付款方式，右边合计、还差什么、确认。餐饮日结（C10）是另一件事，第 8 批做 */
@Composable
fun DayEndScreen(onCloseShift: () -> Unit) {
    val net = koinInject<NetworkStatus>(); val staff = koinInject<StaffSession>()
    val gate = LocalGate.current; val toast = LocalToastState.current
    val online by net.online.collectAsState()
    val c = rememberController { scope ->
        DayEndController(get(), get(), gate, getOrNull(), { staff.current.value?.name }, scope, { toast?.show(it) }, sync = getOrNull(), online = { net.online.value })
    }
    LaunchedEffect(c, online) { c.load() }
    val ui by c.ui.collectAsState()
    var preview by remember { mutableStateOf(false) }
    // 结了当天就不能再开班、收现金，误按一次现金就停了：先问一次
    var asking by rememberSaveable { mutableStateOf(false) }
    val t = ui.totals
    if (!ui.loaded || t == null) return StepLoading()
    val buttons: @Composable ColumnScope.() -> Unit = {
        PosButton(stringResource(PosR.string.sh_day_preview), { preview = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "receipt")
        if (ui.record == null) PosButton(
            stringResource(PosR.string.sh_day_confirm), { asking = true }, Modifier.fillMaxWidth(), enabled = ui.canConfirm,
            loading = ui.saving || ui.syncing != null, loadingText = stringResource(PosR.string.sh_day_closing),
        )
    }
    StepPage(side = { Blockers(ui, c, onCloseShift); Totals(t) }, buttons = buttons, narrow = { Blockers(ui, c, onCloseShift) }) {
        StepColumn { Sales(t); Shifts(t, ui); ByMethod(t) }
    }
    if (asking) PosDialog(
        stringResource(R.string.fnb_day_end_ask), stringResource(R.string.fnb_day_end_ask_body, ui.date),
        stringResource(PosR.string.sh_day_confirm), danger = false,
        onConfirm = { asking = false; c.confirm() }, onDismiss = { asking = false },
    )
    if (preview) c.slip()?.let { doc ->
        PosSheet(onDismiss = { preview = false }, title = stringResource(PosR.string.sh_day_preview_title)) { ReceiptPaper(remember(doc) { doc.previewLines() }) }
    }
}

/** 已日结就说明是谁、几点；还不能日结就说差什么 */
@Composable
private fun Blockers(ui: DayEndUi, c: DayEndController, onCloseShift: () -> Unit) {
    val rec = ui.record; val name = rememberStaffNames()
    if (rec != null) {
        PosNotice(stringResource(PosR.string.sh_day_done_today) + "\n" + stringResource(PosR.string.sh_day_record, TaiwanTime.hhmm(rec.atMs), name(rec.by).ifEmpty { "—" }, rec.docNo), tone = Tone.Ok, icon = "check")
        return
    }
    val open = ui.totals?.openShifts ?: 0; val retry = stringResource(PosR.string.after_sale_retry)
    ui.offlineReason?.let { PosNotice(stringResource(PosR.string.sh_offline_reason, it), tone = Tone.Warn, icon = "wifix") }
    ui.dayFailed?.let { PosNotice(it, tone = Tone.Bad, actionText = retry, onAction = { c.load() }) }
    if (ui.noPermission) PosNotice(stringResource(PosR.string.sh_day_view_only), tone = Tone.Warn, icon = "lock")
    if (open > 0) PosNotice(stringResource(PosR.string.sh_day_open_shifts, open), tone = Tone.Warn, icon = "clock", actionText = stringResource(PosR.string.sh_day_go_close), onAction = onCloseShift)
    if (ui.pendingSync > 0) PosNotice(stringResource(if (ui.syncBlocks) PosR.string.sh_day_sync_pending else PosR.string.sh_day_sync_first, ui.pendingSync), tone = Tone.Warn, icon = "upload")
    if (ui.salesFailed) PosNotice(stringResource(PosR.string.sh_orders_failed), tone = Tone.Bad, actionText = retry, onAction = { c.load() })
}

@Composable
private fun Sales(t: DayTotals) = StatStrip(listOf(
    Stat(stringResource(PosR.string.sh_sales), t.sales.format()), Stat(stringResource(PosR.string.sh_orders_n), "${t.orders}"),
    Stat(stringResource(PosR.string.sh_average), t.average.format()),
))

@Composable
private fun Shifts(t: DayTotals, ui: DayEndUi) {
    GroupTitle(stringResource(PosR.string.sh_shifts))
    when {
        t.cash == null -> PosNotice(stringResource(if (ui.offlineReason != null) PosR.string.sh_day_offline_shifts else PosR.string.sh_day_shifts_failed))
        t.shifts.isEmpty() -> PosNotice(stringResource(PosR.string.sh_day_no_shifts))
        // 别人开的班，脚手架只有人员编号：照名册写姓名
        else -> { val name = rememberStaffNames(); ListCard(t.shifts) { s, divider -> ShiftRow(s, name(s.cashier), divider) } }
    }
}

@Composable
private fun ShiftRow(s: DayShift, cashier: String, divider: Boolean) {
    val until = s.closedAtMs?.let(TaiwanTime::hhmm) ?: stringResource(PosR.string.sh_in_progress)
    val gap = s.varianceYuan?.takeIf { it != 0L }?.let { Money(it).diffText() } ?: if (s.open) "—" else stringResource(PosR.string.sh_none_word)
    val tag = if (s.open) TagSpec(stringResource(PosR.string.sh_not_closed), Tone.Warn) else TagSpec(stringResource(PosR.string.sh_closed), Tone.Ok)
    PosListItem(
        "${TaiwanTime.hhmm(s.openedAtMs)}–$until · $cashier", subtitle = stringResource(PosR.string.sh_day_shift_sub, gap),
        icon = if (s.open) "clock" else "check", divider = divider, trailing = { TrailingAmount(Money(s.cashIncomeYuan).format(), tags = listOf(tag)) },
    )
}

@Composable
private fun ByMethod(t: DayTotals) {
    if (t.byMethod.isEmpty()) return
    GroupTitle(stringResource(PosR.string.pos_payment_method))
    PosCard { t.byMethod.forEach { (m, a) -> KeyValue(payMethodWord(m), a.format(), num = true) } }
}

@Composable
private fun Totals(t: DayTotals) = PosCard {
    val none = stringResource(PosR.string.sh_none_word)
    KeyValue(t.refundCount?.let { stringResource(PosR.string.home_refund_count, it) } ?: stringResource(PosR.string.act_refund), t.refunds.format(), num = true)
    t.discounts?.let { KeyValue(stringResource(PosR.string.sh_discounts), it.format(), num = true) }
    KeyValue(stringResource(PosR.string.sh_day_diff_total), if (t.diff.isZero) none else t.diff.diffText(), valueColor = if (t.diff.isZero) Pos.colors.ink else Pos.colors.bad, num = true)
    if (!t.unassigned.isZero) KeyValue(stringResource(PosR.string.sh_unassigned), t.unassigned.format(), num = true)
    KeyValue(stringResource(PosR.string.sh_batch_title), t.batchText)
}
