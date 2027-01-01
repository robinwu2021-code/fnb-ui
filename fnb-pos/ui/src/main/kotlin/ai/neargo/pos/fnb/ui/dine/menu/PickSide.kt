package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.ui.LineRow
import ai.neargo.pos.core.ui.rememberPlanRevision
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.biz.lineSub
import ai.neargo.pos.fnb.ui.kit.biz.tableTitle
import ai.neargo.pos.fnb.ui.kit.biz.tag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 右栏：没送出的在上（可以改数量），桌上已经有的在下，送厨或收款一直在最下面 */
@Composable
internal fun PickSide(s: PickScene, send: () -> Unit) = SidePane({ PickButtons(s, send) }) {
    PosText(pickTitle(s), TextRole.AmountM)
    PickBody(s)
}

@Composable
private fun pickTitle(s: PickScene) =
    s.submit?.title ?: s.table?.let { tableTitle(it, s.order) } ?: stringResource(R.string.fnb_dine_takeout_new)

@Composable
private fun PickBody(s: PickScene) {
    PickNotices(s)
    s.submit?.top?.invoke()
    RoundChips(s)
    if (s.ui.picks.isEmpty()) PosCard { EmptyState(stringResource(R.string.fnb_dine_pick_first), icon = "note") } else {
        GroupTitle(stringResource(R.string.fnb_dine_unsent_n, s.c.count()))
        PosCard(padding = CardPadding.List) { s.ui.picks.forEachIndexed { i, p -> PickRow(s, i, p) } }
        if (s.b.caps.sendNote && s.table != null) PosTextField(s.ui.note, s.c::orderNote, label = stringResource(R.string.fnb_dine_order_note), hint = stringResource(R.string.fnb_dine_note_hint))
        s.submit?.tail?.invoke(s.ui.picks)
        if (!s.c.pack().isZero) PosCard { KeyValue(stringResource(R.string.fnb_dine_pack_fee), s.c.pack().format(), num = true) }
    }
    SentLines(s)
}

@Composable
private fun PickNotices(s: PickScene) {
    rememberPlanRevision()
    val kept = s.draft.left.isNotEmpty() && s.draft.left == s.ui.picks
    if (kept) PosNotice(stringResource(R.string.fnb_dine_kept), icon = "note", actionText = stringResource(R.string.fnb_dine_kept_clear), onAction = s.draft::clear)
    s.ui.picks.count(s.b::barred).let { if (it > 0) PosNotice(stringResource(R.string.fnb_dine_pick_barred_n, it), tone = Tone.Warn) }
    LockNotice(s.submit?.lock ?: s.c.planLock)
    if (s.submit == null && s.order?.settling == true) PosNotice(stringResource(R.string.fnb_dine_settling_note), tone = Tone.Warn, icon = "lock")
    if (s.submit == null && s.table == null && !s.canPay) PosNotice(stringResource(R.string.fnb_dine_no_pay), icon = "lock")
}

/** 先上后上：接下来点的菜排到哪一轮 */
@Composable
private fun RoundChips(s: PickScene) {
    val rounds = s.rounds ?: return
    ChipFlow {
        SmallChip(stringResource(R.string.fnb_dine_round_now), s.c.round == null) { s.c.round(null) }
        rounds.forEach { r -> SmallChip(stringResource(R.string.fnb_dine_round_n, r.seq), s.c.round == r.no) { s.c.round(r.no) } }
        SmallChip(stringResource(R.string.fnb_dine_round_add), false) { if (!s.busy) s.c.addRound() }
    }
}

@Composable
private fun PickRow(s: PickScene, i: Int, p: DishPick) {
    val round = s.order?.rounds?.firstOrNull { it.no == p.round }?.let { stringResource(R.string.fnb_dine_round_n, it.seq) }
    val barred = if (s.b.barred(p)) stringResource(R.string.fnb_dine_pick_barred) else null
    val sub = listOfNotNull(barred, round, DineRules.optionText(s.b.menu, p).ifBlank { null }).joinToString(" · ").ifBlank { null }
    val editable = s.b.caps.sendNote || s.rounds != null
    LineRow(
        DineRules.dishName(s.b.menu, p.dishId), sub = sub ?: if (editable) stringResource(R.string.fnb_dine_add_note) else null, divider = i < s.ui.picks.lastIndex,
        amount = DineRules.amount(s.b.menu, p), onClick = if (editable) ({ s.c.openNote(i) }) else null, stepper = { QuantityStepper(p.qty, { q -> s.c.setQty(i, q) }) },
    )
}

/** 桌上已经送出的，只给看；要催菜、退菜回桌单 */
@Composable
private fun SentLines(s: PickScene) {
    val o = s.order ?: return; val lines = o.lines.filter { it.live }
    if (lines.isEmpty()) return
    GroupTitle(stringResource(R.string.fnb_dine_sent_n, lines.sumOf { it.pick.qty }))
    ListCard(lines) { l, divider -> LineRow(DineFloorRules.lineName(s.b.menu, l), qty = l.pick.qty, sub = lineSub(s.b.menu, o, l), badge = l.tag(), divider = divider) }
}

@Composable
private fun PickButtons(s: PickScene, send: () -> Unit) {
    rememberPlanRevision()
    val count = s.c.count(); val takeout = s.table == null
    val blocked = s.submit?.let { it.lock != null } ?: (takeout && !s.canPay || s.order?.settling == true)
    val label = s.submit?.label?.invoke(s.c.amount(), s.ui.picks) ?: if (takeout) stringResource(R.string.fnb_sale_collect, (s.c.amount() + s.c.pack()).format()) else stringResource(R.string.fnb_dine_send_n, count)
    if (count > 0 && !takeout) KeyValue(stringResource(R.string.fnb_dine_unsent_amount), s.c.amount().format(), num = true, big = true)
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PosButton(stringResource(R.string.fnb_dine_back), { leaveMenu(s.nav, s.table) }, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = !s.busy)
        val can = count > 0 && !blocked && !s.checking && s.c.planLock == null
        PosButton(label, send, Modifier.weight(1.6f), enabled = can, loading = s.busy)
    }
}

/** 窄屏没有右栏：桌号、份数和送出，已选的菜、轮次、备注按一下从下面拉出来 */
@Composable
internal fun PickSummary(s: PickScene, send: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(PosDims.gap)) {
    var open by rememberSaveable { mutableStateOf(false) }
    PickNotices(s)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PosText(pickTitle(s), TextRole.AmountM, modifier = Modifier.weight(1f), maxLines = 1)
        PosButton(stringResource(R.string.fnb_dine_see_picks, s.c.count()), { open = true }, kind = ButtonKind.Secondary, size = PosSize.S)
    }
    PickButtons(s, send)
    // 改备注是另一个抽屉，先让开
    if (open && s.ui.sheet == null) PosSheet({ open = false }, title = pickTitle(s)) { SheetScroll { PickBody(s) } }
}
