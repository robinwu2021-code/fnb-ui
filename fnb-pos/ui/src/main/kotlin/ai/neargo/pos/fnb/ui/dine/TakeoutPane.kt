package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.PREPAID_NOT_OPENED
import ai.neargo.pos.feature.dine.PREPAID_SHOWN_HOURS
import ai.neargo.pos.feature.dine.PostpaidFloorController
import ai.neargo.pos.feature.dine.PostpaidRules
import ai.neargo.pos.feature.dine.PrepaidBill
import ai.neargo.pos.feature.dine.PrepaidFloorUi
import ai.neargo.pos.feature.dine.PrepaidMode
import ai.neargo.pos.feature.dine.PrepaidStage
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.TablesController
import ai.neargo.pos.feature.dine.TakeoutRow
import ai.neargo.pos.feature.dine.takeoutShortNo
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** A14 外带清单：全部／待收；先吃后收的点进单子，其他的开打包、取餐抽屉 */
@Composable
internal fun TakeoutPane(nav: DineNav, c: TablesController, b: DineBoard) {
    val pc = rememberController { PostpaidFloorController(get(), it) }
    val floor by pc.state.collectAsState()
    ReloadOnResume { pc.refresh() }
    LiveBoard { pc.refresh() }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val rows = PostpaidRules.rows(b.openTakeouts, floor.due); val due = rows.filter { it.due != null }
    val shown = if (filter == 1) due else rows
    PaneColumn(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
            PosChipRow(listOf(stringResource(DineR.string.dine_postpaid_filter_all, rows.size), stringResource(DineR.string.dine_postpaid_filter_due, due.size)), filter, { filter = it }, Modifier.weight(1f))
            PosButton(stringResource(R.string.fnb_dine_takeout_new), { nav.go(DineStep.Menu, null) }, icon = "plus")
        }
        if (b.takeoutsFailed) PosNotice(stringResource(DineR.string.dine_postpaid_takeouts_failed), tone = Tone.Warn)
        if (floor.failed) PosNotice(stringResource(DineR.string.dine_postpaid_due_failed), tone = Tone.Warn, actionText = stringResource(DineR.string.dine_postpaid_retry), onAction = pc::refresh)
        if (shown.isNotEmpty()) PosCard(padding = CardPadding.List) {
            shown.forEachIndexed { i, r -> TakeoutLine(b, r, i < shown.lastIndex) { if (r.postpaid) nav.open(DineStep.Postpaid, r.no) else r.takeout?.let(c::tapTakeout) } }
        } else if (!b.takeoutsFailed && !floor.failed) EmptyState(stringResource(if (filter == 1) DineR.string.dine_postpaid_due_empty else DineR.string.dine_postpaid_empty), icon = "hold")
    }
}

@Composable
private fun TakeoutLine(b: DineBoard, r: TakeoutRow, divider: Boolean, onClick: () -> Unit) {
    val dishes = r.takeout?.let { x -> x.summary ?: x.lines.filter { it.live }.joinToString("、") { "${it.name ?: DineRules.dishName(b.menu, it.pick.dishId)}×${it.pick.qty}" } }
    PosListItem(
        listOfNotNull(stringResource(DineR.string.dine_postpaid_title, takeoutShortNo(r.no)), r.partyName).joinToString(" · "),
        subtitle = listOfNotNull(r.at, dishes).filter { it.isNotBlank() }.joinToString(" · "), icon = "hold", divider = divider,
        hint = r.due?.let { d -> d.owed?.let { stringResource(DineR.string.dine_postpaid_owed_amount, it.format()) } ?: stringResource(DineR.string.dine_postpaid_amount_unknown) }, hintTone = if (r.due != null) Tone.Warn else null,
        onClick = onClick, trailing = { TrailingTags(listOf(rowTag(r))) },
    )
}

@Composable
private fun rowTag(r: TakeoutRow): TagSpec {
    val t = r.takeout
    return when {
        r.due?.settling == true -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_settling), Tone.Warn)
        r.due?.pickedUp == true -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_gone), Tone.Bad)
        t == null -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_waiting), Tone.Warn)
        t.ready -> TagSpec(stringResource(if (t.calls > 0) DineR.string.dine_postpaid_tag_called else DineR.string.dine_postpaid_tag_ready), Tone.Ok)
        else -> TagSpec(stringResource(if (t.toPack) DineR.string.dine_postpaid_tag_pack else DineR.string.dine_postpaid_tag_cooking), Tone.Warn)
    }
}

/** A13 先付单清单：待付款在前 */
@Composable
internal fun PrepaidPane(nav: DineNav, p: PrepaidFloorUi, retry: () -> Unit) = PaneColumn(Modifier.fillMaxSize()) {
    if (p.failed) PosNotice(stringResource(R.string.fnb_dine_pre_failed), tone = Tone.Warn, actionText = stringResource(R.string.fnb_dine_reload), onAction = retry)
    if (p.mode == PrepaidMode.Closed) PosNotice(PREPAID_NOT_OPENED, tone = Tone.Warn, icon = "lock")
    if (p.bills.isEmpty()) { if (!p.failed) EmptyState(stringResource(R.string.fnb_dine_pre_empty), icon = "note"); return@PaneColumn }
    PosCard(padding = CardPadding.List) {
        p.bills.forEachIndexed { i, x ->
            PosListItem(billTitle(x), subtitle = listOfNotNull(x.at.ifBlank { null }, x.amount?.format()).joinToString(" · "), divider = i < p.bills.lastIndex, onClick = { nav.open(DineStep.Prepaid, x.batchNo) }, trailing = { TrailingTags(listOf(billTag(x, x.stage))) })
        }
    }
    PosText(stringResource(R.string.fnb_dine_pre_hours, PREPAID_SHOWN_HOURS.toInt()), TextRole.Caption, modifier = Modifier.fillMaxWidth())
}

@Composable
internal fun billTitle(b: PrepaidBill): String {
    val who = b.tableId?.let { stringResource(R.string.fnb_dine_table_no, it) } ?: if (b.takeout) listOfNotNull(stringResource(R.string.fnb_dine_takeout), b.partyName).joinToString(" ") else stringResource(R.string.fnb_dine_pre_scan)
    return "$who · ${b.shortNo}"
}

/** 付清后全退了钱的，不再标「已付清」 */
@Composable
internal fun billTag(b: PrepaidBill, stage: PrepaidStage): TagSpec = if (b.allRefunded) TagSpec(stringResource(DineR.string.dine_prepaid_refunded), Tone.Bad) else when (stage) {
    PrepaidStage.Checking -> TagSpec(stringResource(R.string.fnb_dine_pre_checking), Tone.Warn)
    PrepaidStage.Unpaid -> TagSpec(stringResource(R.string.fnb_dine_pre_unpaid), Tone.Warn)
    PrepaidStage.Sending -> TagSpec(stringResource(R.string.fnb_dine_pre_sending), Tone.Warn)
    PrepaidStage.Paid -> TagSpec(stringResource(R.string.fnb_dine_paid), Tone.Ok)
    PrepaidStage.Closed -> TagSpec(stringResource(R.string.fnb_dine_pre_closed), Tone.Bad)
}
