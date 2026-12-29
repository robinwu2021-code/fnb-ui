package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.ui.LineRow
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRounds
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.RoundGroup
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource

/** 「A03 ＋ A05」：拼桌的几张都写出来 */
@Composable
internal fun tableTitle(id: String, o: TableOrder?): String = (listOf(id) + o?.tables.orEmpty().filter { it != id }).joinToString("＋")

@Composable
internal fun OrderLine.tag(): TagSpec = when {
    short -> TagSpec(stringResource(R.string.fnb_dine_ln_short), Tone.Bad)
    returning -> TagSpec(stringResource(R.string.fnb_dine_ln_returning), Tone.Warn)
    rushed -> TagSpec(stringResource(R.string.fnb_dine_ln_rushed, rush), Tone.Warn)
    else -> TagSpec(state.word(), when (state) { LineState.Cooking -> Tone.Warn; LineState.Ready -> Tone.Ok; LineState.Void -> Tone.Bad; else -> Tone.Neutral })
}

/** 桌上的菜，照先上后上分组；按「催菜・上菜」之后换成可以勾选 */
@Composable
internal fun TableLines(s: TableScene) {
    val ui by s.c.ui.collectAsState(); val o = s.o; val picking = ui.picking
    if (o.lines.isEmpty()) {
        if (!o.linesMissing && !o.unsettled) EmptyState(stringResource(R.string.fnb_dine_no_dish), icon = "note")
        return
    }
    if (o.lines.any { it.pickable }) GroupTitle(
        if (picking != null) stringResource(R.string.fnb_dine_picked_n, picking.size) else stringResource(R.string.fnb_dine_dishes),
        actionText = stringResource(if (picking != null) R.string.fnb_dine_pick_all else R.string.fnb_dine_pick_start), onAction = if (picking != null) s.c::pickAll else s.c::startPick,
    )
    if (picking != null) return PickLines(s, picking)
    DineRounds.groups(o).forEach { g -> RoundHead(s, g); LineCard(s, g.lines.flatMap { it.parts() }) }
}

@Composable
private fun RoundHead(s: TableScene, g: RoundGroup) {
    val r = g.round ?: return
    val act = when { s.busy || s.o.settling -> null; g.canFire -> R.string.fnb_dine_round_fire; g.canHold -> R.string.fnb_dine_round_hold; else -> null }
    GroupTitle(stringResource(R.string.fnb_dine_round_n, r.seq), actionText = act?.let { stringResource(it) }, onAction = { if (g.canFire) s.c.fireRound(g) else s.c.holdRound(g) })
}

@Composable
private fun PickLines(s: TableScene, picking: List<String>) = PosCard(padding = CardPadding.List) {
    s.o.lines.forEachIndexed { i, l ->
        PosListItem(
            "${DineFloorRules.lineName(s.b.menu, l)} ×${l.pick.qty}", subtitle = l.tag().text, divider = i < s.o.lines.lastIndex, enabled = l.pickable,
            onClick = { s.c.togglePick(l.id) }.takeIf { l.pickable }, trailing = if (l.pickable) ({ TrailingCheck(l.id in picking) }) else null,
        )
    }
}

@Composable
private fun LineCard(s: TableScene, lines: List<OrderLine>) = PosCard(padding = CardPadding.List) {
    lines.forEachIndexed { i, l ->
        LineRow(
            DineFloorRules.lineName(s.b.menu, l), qty = l.pick.qty, sub = lineSub(s.b, s.o, l), badge = l.tag(), strike = !l.live && !l.short, divider = i < lines.lastIndex,
            tags = if (l.gift && l.live) listOf(stringResource(R.string.fnb_dine_gift)) else emptyList(),
            onClick = s.tap(l), amount = if (l.billable) DineRules.lineAmount(s.b.menu, l) else Money.ZERO,
        )
    }
}

/** 缺货的要处理；赠送的看是谁送的 */
private fun TableScene.tap(l: OrderLine): (() -> Unit)? {
    val no = l.gifts.firstOrNull()?.no
    return if (l.short && !o.paid) ({ c.openShort(l) }) else if (no != null && l.live) ({ gift.open(no) }) else null
}

/** 规格口味；没有的话，晚点的菜写几点加的 */
@Composable
internal fun lineSub(b: DineBoard, o: TableOrder, l: OrderLine): String? =
    DineRules.optionText(b.menu, l.pick).ifBlank { if (l.at.isNotBlank() && l.at != o.openedAt) stringResource(R.string.fnb_dine_added_at, l.at) else "" }.ifBlank { null }
