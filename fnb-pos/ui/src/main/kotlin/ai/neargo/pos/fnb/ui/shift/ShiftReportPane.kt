package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.LocalToastState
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
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.printing.Printing
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.payMethodWord
import ai.neargo.pos.feature.shift.CardSource
import ai.neargo.pos.feature.shift.MethodAmount
import ai.neargo.pos.feature.shift.ShiftReportController
import ai.neargo.pos.feature.shift.ShiftReportData
import ai.neargo.pos.feature.shift.diffText
import ai.neargo.pos.feature.shift.reasonText
import ai.neargo.pos.feature.shift.signedText
import ai.neargo.pos.core.designsystem.wide.LocalTwoPane
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.starter.rememberController
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.getKoin

/** 交班报表：左边营业额与付款方式，右边现金对帐和下一步。[onReread] 班交了但没有这一班的报表时才有：本机留着的是更早的，不能拿来充数，只能再读一次 */
@Composable
internal fun ShiftReportPane(exits: ShiftExits, onReread: (() -> Unit)? = null) {
    val toast = LocalToastState.current; val koin = getKoin()
    val canPrint = remember(koin) { koin.getOrNull<Printing>() != null }
    val c = rememberController { scope -> ShiftReportController(get(), getOrNull(), scope, { toast?.show(it) }, get()) }
    LaunchedEffect(c) { c.load() }
    val ui by c.ui.collectAsState()
    if (!ui.loaded) return PosSkeleton(SkeletonShape.Detail)
    val r = ui.report.takeIf { onReread == null }
    val dayEnd = rememberDayEndReady()
    val buttons: @Composable ColumnScope.() -> Unit = {
        if (dayEnd) PosButton(stringResource(PosR.string.sh_day_title), exits.dayEnd, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "receipt")
        if (canPrint && r != null) PosButton(stringResource(PosR.string.sh_report_print), c::print, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "print", loading = ui.printing)
        PosButton(stringResource(PosR.string.sh_done_logout), exits.signOut, Modifier.fillMaxWidth())
    }
    WideWorkbench(
        side = { SidePane(buttons) { r?.let { Heading(it); CashCheck(it) } } },
        summary = { Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap), content = buttons) },
    ) {
        PaneColumn(Modifier.fillMaxSize()) {
            if (r == null) PosNotice(stringResource(if (onReread != null) R.string.fnb_shift_lost else PosR.string.sh_report_none), tone = Tone.Warn, actionText = onReread?.let { stringResource(PosR.string.pos_retry) }, onAction = onReread ?: {}) else { if (!LocalTwoPane.current) { Heading(r); CashCheck(r) }; SalesCard(r); Methods(r); Pending(r) }
        }
    }
}

@Composable
private fun Heading(r: ShiftReportData) = PosCard {
    StatusCircle(Tone.Ok, Modifier.align(Alignment.CenterHorizontally), size = 48.dp)
    PosText(stringResource(PosR.string.sh_report_closed), TextRole.RowTitle, Modifier.align(Alignment.CenterHorizontally))
    PosText("${TaiwanTime.hhmm(r.openedAtMs)}–${r.closedAtMs?.let(TaiwanTime::hhmm) ?: "—"} · ${r.staff}", TextRole.Caption, Modifier.align(Alignment.CenterHorizontally))
}

@Composable
private fun SalesCard(r: ShiftReportData) {
    if (r.salesMissing) PosNotice(stringResource(if (r.shiftNo != null) PosR.string.sh_report_no_sales else PosR.string.sh_report_no_sales_cash), tone = Tone.Bad)
    PosCard {
        PosText(stringResource(PosR.string.sh_sales), TextRole.Caption)
        BigAmount(Money(r.salesYuan), rolling = false)
        val refunds = stringResource(PosR.string.home_refund_amount, Money(r.refundsYuan).format()) + (r.refundCount?.let { stringResource(PosR.string.sh_n_in_brackets, it) } ?: "")
        PosText(listOfNotNull(
            r.soldOrders?.takeIf { r.ownMoney }?.let { stringResource(PosR.string.shift_report_orders, it) },
            if (r.ownMoney) stringResource(PosR.string.shift_report_collected, r.orderCount) else stringResource(PosR.string.sh_report_payments, r.orderCount),
            refunds, r.discountsYuan?.let { stringResource(PosR.string.sh_report_discount, Money(it).format()) },
        ).joinToString(" · "), TextRole.Caption)
        if (r.shiftNo != null) PosText(stringResource(if (r.ownMoney) PosR.string.shift_report_own else PosR.string.shift_report_scope), TextRole.Caption)
    }
}

@Composable
private fun Methods(r: ShiftReportData) {
    if (r.byMethod.isEmpty() && r.recharge == null) return
    PosCard {
        r.byMethod.forEach { MethodRow(it) }
        r.recharge?.let { MethodRow(it); PosText(stringResource(PosR.string.shift_report_recharge_note), TextRole.Caption) }
        if (r.ownMoney && r.lateCashYuan != 0L) PosText(stringResource(PosR.string.shift_report_late_note), TextRole.Caption)
        val b = r.batch
        if (b != null) KeyValue(stringResource(PosR.string.sh_batch_title), stringResource(PosR.string.sh_report_batch, b.batchNo, b.count), topBorder = true)
        else if (r.cardCount > 0) PosText(stringResource(PosR.string.sh_report_card_auto, r.cardCount), TextRole.Caption)
    }
}

@Composable
private fun MethodRow(m: MethodAmount) {
    val name = when (m.name) {
        CardSource.TERMINAL -> stringResource(PosR.string.shift_report_card_terminal)
        CardSource.EXTERNAL -> stringResource(PosR.string.shift_report_card_external)
        RECHARGE -> stringResource(PosR.string.sh_recharge)
        else -> payMethodWord(m.name)
    }
    KeyValue(name, Money(m.yuan).format(), num = true)
    val d = m.detail ?: return
    PosText(listOfNotNull(
        stringResource(PosR.string.shift_report_method_in, Money(d.collectedYuan).format(), d.collectedCount),
        if (d.refundedCount > 0) stringResource(PosR.string.shift_report_method_out, Money(d.refundedYuan).format(), d.refundedCount) else null,
        if (d.returnedYuan != 0L) stringResource(PosR.string.shift_report_method_returned, Money(d.returnedYuan).format()) else null,
    ).joinToString(" · "), TextRole.Caption)
}

/** 有才显示：还没传上去的离线单、还没核对的刷卡 */
@Composable
private fun Pending(r: ShiftReportData) {
    if (r.offlineCount > 0) PosNotice(
        stringResource(PosR.string.sh_offline_waiting) + " " + stringResource(PosR.string.sh_n_amount, r.offlineCount, Money(r.offlineYuan).format()), tone = Tone.Warn, icon = "upload",
    )
    if (r.reviewCount > 0) PosNotice(stringResource(PosR.string.sh_report_review, r.reviewCount, Money(r.reviewYuan).format()), tone = Tone.Warn, icon = "card")
}

@Composable
private fun CashCheck(r: ShiftReportData) = PosCard {
    KeyValue(stringResource(PosR.string.sh_float), Money(r.floatYuan).format(), num = true)
    KeyValue(stringResource(PosR.string.sh_cash_sales), Money(r.cashIncomeYuan).format(), num = true)
    KeyValue(stringResource(PosR.string.sh_io_title), Money(r.cashInOutYuan).signedText(), num = true)
    KeyValue(stringResource(PosR.string.sh_expected), r.expectedCash.format(), num = true, topBorder = true)
    val counted = r.counted; val diff = r.diff
    if (counted != null && diff != null) {
        KeyValue(stringResource(PosR.string.sh_count), counted.format(), num = true)
        KeyValue(stringResource(PosR.string.sh_difference), diff.diffText(), valueColor = if (diff.isZero) Pos.colors.ok else Pos.colors.bad, num = true)
        if (r.countReason.isNotEmpty()) KeyValue(stringResource(PosR.string.sh_report_why), reasonText(r.countReason))
    } else PosText(stringResource(PosR.string.sh_report_not_counted), TextRole.Caption)
    if (r.lateCashYuan != 0L) KeyValue(stringResource(PosR.string.sh_report_late), Money(r.lateCashYuan).signedText(), num = true)
}

/** 脚手架里充值这一行的名字，用来认，不直接显示 */
private const val RECHARGE = "儲值充值"
