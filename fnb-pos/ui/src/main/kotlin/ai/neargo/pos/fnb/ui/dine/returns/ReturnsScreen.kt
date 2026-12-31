package ai.neargo.pos.fnb.ui.dine.returns

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.DineReturn
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RefundStage
import ai.neargo.pos.feature.dine.ReturnRefund
import ai.neargo.pos.feature.dine.ReturnRules
import ai.neargo.pos.feature.dine.ReturnState
import ai.neargo.pos.feature.dine.ReturnsController
import ai.neargo.pos.feature.dine.ReturnsUi
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.feature.printer.agent.where
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.canReview
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.biz.MissingNotice
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

private class ReturnScene(val c: ReturnsController, val b: DineBoard, val ui: ReturnsUi, val review: Boolean, val busy: Boolean, val tables: ClosedTables)

/** A6 退菜申請：左边清单，右边看这一笔、同意或驳回。同意了帐单才减；厨房缺货停做的也在这里 */
@Composable
internal fun ReturnsScreen(nav: DineNav) {
    val notify = rememberNotify(); val say = rememberSay(); val review by rememberUpdatedState(canReview())
    val c = rememberController { ReturnsController(get(), it, notify, null, { review }, say) }
    ReloadOnResume { c.refresh() }
    LiveBoard(c::show)
    val ui by c.ui.collectAsState(); val load by c.load.collectAsState(); val busy by c.busy.collectAsState()
    val tables = rememberClosedTables(load.value?.returns?.map { it.no })
    val s = load.value?.let { ReturnScene(c, it, ui, review, busy, tables) }; val open = s?.let { c.opened(it.b, ui) }
    ListDetailPage(
        PageHead(stringResource(R.string.fnb_dine_returns), nav::floor), load, { c.refresh() },
        side = { if (s != null && open != null) ReturnDetail(s, open) else SideHint(R.string.fnb_dine_returns_hint) },
        buttons = { if (s != null && open != null) ReturnButtons(s, open) },
    ) { if (s != null) ReturnList(s) }
}

@Composable
private fun ReturnList(s: ReturnScene) {
    val c = s.c; val ui = s.ui
    SegmentedControl(listOf(stringResource(R.string.fnb_dine_ret_wait, s.b.returns.size), stringResource(R.string.fnb_dine_handled)), ui.tab, c::tab)
    MissingNotice(s.b, DinePart.Returns)
    val list = c.list(s.b, ui)
    if (ui.tab == 1 && ui.historyFailed && ui.history == null) return EmptyState(stringResource(R.string.fnb_dine_log_failed), icon = "refund", actionText = stringResource(R.string.fnb_dine_reload), onAction = { c.refresh() })
    if (list.isEmpty()) return if (DinePart.Returns in s.b.missing) Unit else EmptyState(stringResource(if (ui.tab == 0) R.string.fnb_dine_ret_none else R.string.fnb_dine_log_none), icon = "refund")
    ListCard(list) { r, divider ->
        PosListItem(
            r.text, subtitle = listOf(r.where(s.tables), if (r.customer) stringResource(R.string.fnb_dine_ret_by_guest) else "", r.why(), r.at).filter { it.isNotBlank() }.joinToString(" · "),
            divider = divider, leading = { IconAvatar("refund", initial = r.tableId) }, onClick = { c.open(r.no) },
            trailing = { TrailingTags(listOf(r.word())) },
        )
    }
}

@Composable
private fun DineReturn.where(tables: ClosedTables): String = when {
    writtenOff && tableId == null -> stringResource(DineR.string.dine_return_takeout)
    tableId != null -> stringResource(R.string.fnb_dine_table_no, tableId.orEmpty())
    refund == null -> tables.name(checkNo) ?: stringResource(R.string.fnb_dine_ret_closed)
    checkNo.isBlank() -> stringResource(R.string.fnb_dine_ret_prepaid)
    else -> tables.name(checkNo) ?: stringResource(R.string.fnb_dine_ret_settled)
}

@Composable
private fun DineReturn.why(): String = when {
    refunded -> stringResource(DineR.string.dine_return_refunded)
    writtenOff -> stringResource(DineR.string.dine_return_written)
    otherOrigin -> listOf(stringResource(DineR.string.dine_return_other), reason).filter { it.isNotBlank() }.joinToString(" · ")
    else -> reason
}

@Composable
private fun DineReturn.word(): TagSpec {
    val stage = refund?.stage
    return when {
        state == ReturnState.Pending -> TagSpec(stringResource(R.string.fnb_dine_ret_pending), Tone.Warn)
        state == ReturnState.Rejected -> TagSpec(stringResource(R.string.fnb_dine_ret_rejected), Tone.Bad)
        state == ReturnState.Cancelled -> TagSpec(stringResource(R.string.fnb_dine_ret_cancelled))
        stage == RefundStage.Failed -> TagSpec(stringResource(R.string.fnb_dine_ret_refund_failed), Tone.Bad)
        stage == RefundStage.Done -> TagSpec(stringResource(R.string.fnb_dine_ret_refunded), Tone.Ok)
        stage != null || state == ReturnState.Confirming -> TagSpec(stringResource(R.string.fnb_dine_ret_doing), Tone.Warn)
        else -> TagSpec(stringResource(R.string.fnb_dine_ret_done), Tone.Ok)
    }
}

@Composable
private fun ReturnDetail(s: ReturnScene, r: DineReturn) {
    val refund = r.refund.takeIf { !r.auto }
    PosCard {
        PosText(r.where(s.tables), TextRole.RowTitle)
        KeyValue(stringResource(R.string.fnb_dine_dishes), r.text)
        if (refund != null) refund.amount?.let { KeyValue(stringResource(if (refund.stage == RefundStage.Done) R.string.fnb_dine_ret_refunded else R.string.fnb_dine_ret_due), it.format(), num = true) }
        else if (!r.auto) ReturnRules.amount(s.b, r)?.let { KeyValue(stringResource(R.string.fnb_dine_amount), it.format(), num = true) }
        KeyValue(stringResource(R.string.fnb_dine_why), r.why())
        val by = if (r.customer) stringResource(R.string.fnb_dine_ret_guest) else if (r.auto) stringResource(DineR.string.dine_return_system) else ""
        KeyValue(stringResource(R.string.fnb_dine_ret_asked), listOf(r.at, by).filter { it.isNotBlank() }.joinToString(" · "))
        KeyValue(stringResource(R.string.fnb_dine_state), "", tag = r.word())
    }
    if (r.refunded) PosNotice(stringResource(DineR.string.dine_return_refunded_note), icon = "info")
    if (r.writtenOff) PosNotice(stringResource(DineR.string.dine_return_written_note), icon = "info")
    if (r.state == ReturnState.Pending) return PendingNotes(s, r, refund)
    if (refund == null || r.state == ReturnState.Rejected || r.state == ReturnState.Cancelled) return
    if (!refund.cash.isZero) PosNotice(stringResource(R.string.fnb_dine_ret_cash, refund.cash.format()), tone = Tone.Warn, icon = "cash")
    if (refund.terminal && refund.stage != RefundStage.Done) PosNotice(stringResource(R.string.fnb_dine_ret_terminal), tone = Tone.Warn, icon = "card")
    if (r.stalled) PosNotice(stringResource(DineR.string.dine_return_stalled), tone = Tone.Warn, icon = "clock")
    if (refund.stage == RefundStage.Failed) PosNotice(stringResource(R.string.fnb_dine_ret_failed, refund.failed.format()), tone = Tone.Bad)
}

/** 审核前要知道的：付过钱没有、厨房动手没有 */
@Composable
private fun PendingNotes(s: ReturnScene, r: DineReturn, refund: ReturnRefund?) {
    if (refund != null) PosNotice(stringResource(R.string.fnb_dine_ret_paid), tone = Tone.Warn, icon = "refund")
    if (r.shortage) PosNotice(stringResource(R.string.fnb_dine_ret_short), tone = Tone.Warn, icon = "alert")
    else if (ReturnRules.started(s.b, r)) PosNotice(stringResource(R.string.fnb_dine_ret_started), tone = Tone.Warn, icon = "alert")
    if (r.uncooked) PosNotice(stringResource(DineR.string.dine_undo_note), icon = "info")
    if (!s.review && !r.auto) PosNotice(stringResource(R.string.fnb_dine_ret_denied), icon = "lock")
    val u = s.ui.undo ?: return
    PosTextField(u.reason, s.c::undoReason, label = stringResource(DineR.string.dine_undo_reason), hint = stringResource(DineR.string.dine_undo_hint), error = if (u.missing) stringResource(DineR.string.dine_undo_missing) else null)
}

@Composable
private fun ReturnButtons(s: ReturnScene, r: DineReturn) {
    val c = s.c; val busy = s.busy; val wide = Modifier.fillMaxWidth()
    if (r.state != ReturnState.Pending) return RefundButtons(s, r)
    if (!s.review) return
    val undo = s.ui.undo
    if (r.uncooked && undo != null) return PosButton(stringResource(if (undo.reject) DineR.string.dine_undo_confirm_reject else DineR.string.dine_undo_confirm_cancel), { c.undo(r) }, wide, loading = busy)
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        val half = Modifier.weight(1f)
        if (r.uncooked) {
            if (s.b.caps.returnWithdraw) PosButton(stringResource(DineR.string.dine_undo_cancel), { c.askUndo(false) }, half, kind = ButtonKind.Secondary, enabled = !busy)
            PosButton(stringResource(DineR.string.dine_undo_reject), { c.askUndo(true) }, half, kind = ButtonKind.Secondary, enabled = !busy)
        } else if (!r.handled) PosButton(stringResource(R.string.fnb_dine_ret_no), { c.reject(r) }, half, kind = ButtonKind.Secondary, enabled = !busy)
    }
    PosButton(stringResource(R.string.fnb_dine_ret_yes), { c.approve(r) }, wide, kind = ButtonKind.Danger, loading = busy)
}

/** 同意之后：没退成的可以补退，还没结果的只能查 */
@Composable
private fun RefundButtons(s: ReturnScene, r: DineReturn) {
    val refund = r.refund.takeIf { !r.auto } ?: return
    if (r.state == ReturnState.Rejected || r.state == ReturnState.Cancelled || refund.stage == RefundStage.Done) return
    val wide = Modifier.fillMaxWidth()
    if (r.stalled && s.review) PosButton(stringResource(DineR.string.dine_return_stalled_again), { s.c.approve(r) }, wide, kind = ButtonKind.Danger, loading = s.busy)
    if (refund.stage != RefundStage.Failed) PosButton(stringResource(R.string.fnb_dine_check_again), { s.c.check(r.no) }, wide, kind = ButtonKind.Secondary, enabled = !s.busy)
    else if (s.review) PosButton(stringResource(R.string.fnb_dine_ret_retry, refund.failed.format()), { s.c.retry(r) }, wide, kind = ButtonKind.Danger, loading = s.busy)
}
