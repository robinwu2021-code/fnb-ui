package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.ui.CatalogSwitch
import ai.neargo.pos.feature.dine.DayCloseRules
import ai.neargo.pos.feature.dine.DayGo
import ai.neargo.pos.feature.dine.DayIssue
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.orders.due
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.rememberOnline
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** 日结左边：要先处理的、还没收的、补收和退前几天的 */
@Composable
internal fun DayWork(s: DayScene) {
    val r = s.r; val due = DayCloseRules.due(r); val old = DayCloseRules.older(r); val issues = if (s.open) s.issues else emptyList()
    if (!rememberOnline()) PosNotice(stringResource(R.string.fnb_day_offline), tone = Tone.Warn, icon = "wifix")
    if (s.ui.stale && !s.done) PosNotice(stringResource(DineR.string.dine_day_stale), tone = Tone.Warn, icon = "refresh")
    if (s.p.today) PosNotice(stringResource(DineR.string.dine_day_wait, DayCloseRules.endOf(s.p.date, s.p.calendar.cutover)), icon = "clock")
    else s.ui.ends?.takeIf { !s.done }?.let { PosNotice(stringResource(DineR.string.dine_day_wait, it), tone = Tone.Warn, icon = "clock") }
    if (issues.isNotEmpty()) {
        GroupTitle(stringResource(DineR.string.dine_day_issues, issues.size))
        PosCard(padding = CardPadding.List) { issues.forEachIndexed { i, x -> IssueRow(s, x, i < issues.lastIndex) } }
    }
    if (due.isNotEmpty()) DueRows(s, due, ack = s.open && s.canSign && issues.isEmpty())
    if (old.isNotEmpty()) {
        MoneyRows(s, stringResource(DineR.string.dine_day_older, old.size), old, canGo = !s.done)
        if (s.open) PosText(stringResource(DineR.string.dine_day_older_note), TextRole.Caption)
    }
    if (r.lateItems.isNotEmpty()) MoneyRows(s, stringResource(DineR.string.dine_day_late_list, r.lateItems.size), r.lateItems, canGo = false)
    if (r.lateRefunds.isNotEmpty()) MoneyRows(s, stringResource(DineR.string.dine_day_late_refund_list, r.lateRefunds.size), r.lateRefunds, canGo = true)
    if (issues.isEmpty() && due.isEmpty() && old.isEmpty() && r.lateItems.isEmpty() && r.lateRefunds.isEmpty()) EmptyState(stringResource(if (s.open) R.string.fnb_day_clear else R.string.fnb_day_nothing), icon = "check")
}

/** 当天没收的；前面都处理完了才让确认「還沒收到，先關帳」 */
@Composable
private fun DueRows(s: DayScene, due: List<DayIssue>, ack: Boolean) {
    GroupTitle(stringResource(if (s.p.today) DineR.string.dine_day_unpaid_today else DineR.string.dine_day_unpaid, due.size))
    PosCard(padding = CardPadding.List) {
        due.forEachIndexed { i, x -> MoneyRow(s, x, ack || i < due.lastIndex, canGo = !s.done) }
        if (ack) CatalogSwitch(stringResource(DineR.string.dine_day_ack), s.ui.ack, s.c::ack, sub = stringResource(DineR.string.dine_day_ack_sub), divider = false, enabled = !s.busy)
    }
}

@Composable
private fun MoneyRows(s: DayScene, title: String, list: List<DayIssue>, canGo: Boolean) {
    GroupTitle(title)
    PosCard(padding = CardPadding.List) { list.forEachIndexed { i, x -> MoneyRow(s, x, i < list.lastIndex, canGo) } }
}

@Composable
private fun MoneyRow(s: DayScene, i: DayIssue, divider: Boolean, canGo: Boolean) {
    val title = i.table?.let { stringResource(DineR.string.dine_day_from_table, it) }
        ?: stringResource(if (i.batchNo != null && i.checkNo == null) DineR.string.dine_day_takeout else DineR.string.dine_day_check, (i.checkNo ?: i.batchNo ?: i.ref).takeLast(6))
    val go = if (canGo) s.goOf(i) else DayGo.None
    PosListItem(title, subtitle = i.date?.takeIf { it != s.r.date }?.let(DayCloseRules::day), divider = divider, onClick = if (go == DayGo.None) null else ({ s.onGo(go, i) }),
        trailing = { TrailingAmount(i.minor?.let(s.money) ?: stringResource(DineR.string.dine_day_amount_unknown)) })
}

@Composable
private fun IssueRow(s: DayScene, i: DayIssue, divider: Boolean) {
    val go = s.goOf(i); val word = i.goWord(go); val table = i.table; val atTable = i.reason == "TABLE_OPEN" || i.reason == "TABLE_SETTLING"
    val sub = listOfNotNull(i.date?.let(DayCloseRules::day), i.ref.takeIf { it.isNotBlank() && table == null }, table?.takeIf { !atTable }?.let { stringResource(DineR.string.dine_day_at_table, it) }, i.minor?.let(s.money)).joinToString(" · ")
    PosListItem(i.title(), subtitle = sub, divider = divider, icon = if (atTable) "grid" else "alert", hint = if (word == null) stringResource(R.string.fnb_day_elsewhere) else null,
        trailing = word?.let { w -> { PosButton(stringResource(w), { s.onGo(go, i) }, size = PosSize.S, enabled = !s.busy) } })
}

@Composable
private fun DayIssue.title(): String {
    val at = table
    return when (reason) {
        "TABLE_OPEN" -> if (at != null) stringResource(DineR.string.dine_day_i_table, at) else stringResource(DineR.string.dine_day_i_table_any)
        "TABLE_SETTLING" -> if (at != null) stringResource(DineR.string.dine_day_i_settling, at) else stringResource(DineR.string.dine_day_i_settling_any)
        "PICKUP_SETTLING" -> stringResource(DineR.string.dine_day_i_pickup)
        "PREPAY_UNPAID" -> stringResource(DineR.string.dine_day_i_prepay, ref.takeLast(6))
        "PAYMENT_UNCONFIRMED" -> stringResource(DineR.string.dine_day_i_payment)
        "RETURN_PENDING" -> stringResource(DineR.string.dine_day_i_return)
        "REFUND_UNFINISHED" -> stringResource(DineR.string.dine_day_i_refund)
        "ORDER_PENDING" -> stringResource(DineR.string.dine_day_i_order)
        else -> stringResource(if (handleAt == "ORDER_EXCEPTION") DineR.string.dine_day_i_exception else DineR.string.dine_day_i_case)
    }
}

private fun DayIssue.goWord(go: DayGo): Int? = when (go) {
    DayGo.Table -> DineR.string.dine_day_go_bill
    DayGo.Postpaid -> DineR.string.dine_day_go_look
    DayGo.Prepaid -> if (reason == "PREPAY_UNPAID") DineR.string.dine_day_go_collect else DineR.string.dine_day_go_look
    DayGo.Returns -> if (reason == "RETURN_PENDING") DineR.string.dine_day_go_review else DineR.string.dine_day_go_look
    DayGo.Exceptions, DayGo.Unpaid -> DineR.string.dine_day_go_handle
    DayGo.Recheck -> DineR.string.dine_day_go_recheck
    DayGo.None -> null
}
