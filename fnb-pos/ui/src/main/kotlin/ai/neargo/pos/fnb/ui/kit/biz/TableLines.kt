package ai.neargo.pos.fnb.ui.kit.biz

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.ui.LineRow
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRounds
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.RoundGroup
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.word
import ai.neargo.pos.fnb.ui.kit.ListCard
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** 「A03＋A05」：拼桌的几张都写出来 */
@Composable
internal fun tableTitle(id: String, o: TableOrder?): String = (listOf(id) + o?.tables.orEmpty().filter { it != id }).joinToString("＋")

/**
 * 一道菜右边的状态标签。先看要人处理的，再看做到哪一步，只写一个：
 * 缺货（红）、退菜申请中（橙）、催过几次（橙）；没有这些就写状态：等叫、待制作、已上（灰），制作中（橙），可上菜（绿），已退（红）
 */
@Composable
internal fun OrderLine.tag(): TagSpec = when {
    short -> TagSpec(stringResource(R.string.fnb_dine_ln_short), Tone.Bad)
    returning -> TagSpec(stringResource(R.string.fnb_dine_ln_returning), Tone.Warn)
    rushed -> TagSpec(stringResource(R.string.fnb_dine_ln_rushed, rush), Tone.Warn)
    else -> TagSpec(state.word(), state.tone)
}

private val LineState.tone get() = when (this) {
    LineState.Cooking -> Tone.Warn
    LineState.Ready -> Tone.Ok
    LineState.Void -> Tone.Bad
    LineState.Held, LineState.Wait, LineState.Served -> Tone.Neutral
}

/** 菜名下面的灰字：规格口味；没有的话，晚点的菜写几点加的 */
@Composable
internal fun lineSub(menu: List<Dish>, o: TableOrder, l: OrderLine): String? = DineRules.optionText(menu, l.pick)
    .ifBlank { if (l.at.isNotBlank() && l.at != o.openedAt) stringResource(R.string.fnb_dine_added_at, l.at) else "" }.ifBlank { null }

/** 桌单上能做的事。页面接到自己的控制器，这个件不认控制器 */
internal class TableLineActions(
    /** 开始勾选、全选、勾或取消一道（菜的 id） */
    val startPick: () -> Unit, val pickAll: () -> Unit, val togglePick: (String) -> Unit,
    /** 整轮叫起；叫起后改回等叫 */
    val fireRound: (RoundGroup) -> Unit, val holdRound: (RoundGroup) -> Unit,
    /** 缺货的菜去处理；赠送的看是谁送的（赠送单号） */
    val openShort: (OrderLine) -> Unit, val openGift: (String) -> Unit,
)

/**
 * 桌单行（U4）：一桌的菜，照先上后上分组，每组一张清单卡。
 * - [menu] 查菜名、规格、价钱；[o] 这桌的单。没有菜时写「还没点菜」，菜没读到或有一轮不知道送成没有就留白（页面另有提示）
 * - [picking] null＝平常的样子，一行见 [TableLineRow]；不是 null＝正在勾选要催、要上、要叫起的菜，里面是勾了的，一行见 [TableLinePick]
 * - [busy] 有事正在送出：轮次头上的「叫起」「等叫」先收起来。结帐中的单本来就不给
 */
@Composable
internal fun TableLines(menu: List<Dish>, o: TableOrder, picking: List<String>?, busy: Boolean, on: TableLineActions) {
    if (o.lines.isEmpty()) {
        if (!o.linesMissing && !o.unsettled) EmptyState(stringResource(R.string.fnb_dine_no_dish), icon = "note")
        return
    }
    if (o.lines.any { it.pickable }) PickHead(picking?.size, if (picking != null) on.pickAll else on.startPick)
    if (picking != null) return ListCard(o.lines) { l, divider -> TableLinePick(menu, l, l.id in picking, divider) { on.togglePick(l.id) } }
    DineRounds.groups(o).forEach { g ->
        g.round?.let { RoundHead(it.seq, g.act(locked = busy || o.settling)) { if (g.canFire) on.fireRound(g) else on.holdRound(g) } }
        ListCard(g.lines.flatMap { it.parts() }) { l, divider -> TableLineRow(menu, o, l, divider, on.tap(o, l)) }
    }
}

/** 清单最上面那一行：平常写「菜品」和「催菜・上菜」；勾选中（[picked] 不是 null）写选了几道和「全选」。没有能选的菜时整行不出现 */
@Composable
internal fun PickHead(picked: Int?, onAction: () -> Unit) = GroupTitle(
    if (picked != null) stringResource(R.string.fnb_dine_picked_n, picked) else stringResource(R.string.fnb_dine_dishes),
    actionText = stringResource(if (picked != null) R.string.fnb_dine_pick_all else R.string.fnb_dine_pick_start), onAction = onAction,
)

/** 轮次头右边能按的：整轮叫起，或叫起后改回等叫 */
internal enum class RoundAct { Fire, Hold }

private fun RoundGroup.act(locked: Boolean): RoundAct? = when {
    locked -> null
    canFire -> RoundAct.Fire
    canHold -> RoundAct.Hold
    else -> null
}

/** 轮次头：「第 N 輪」，[act] 是右边能按的那一个，null＝不能按。没排轮次的那一组不写头 */
@Composable
internal fun RoundHead(seq: Int, act: RoundAct?, onAct: () -> Unit) = GroupTitle(
    stringResource(R.string.fnb_dine_round_n, seq),
    actionText = act?.let { stringResource(if (it == RoundAct.Fire) R.string.fnb_dine_round_fire else R.string.fnb_dine_round_hold) },
    onAction = onAct,
)

/**
 * 平常的一行：菜名 ×数量、说明（[lineSub]）、状态标签（[tag]）、金额。照这道菜自己变：
 * - 已退的划线（缺货停做的不划，还等人处理）；已退、整行赠送的金额写 0
 * - 整行赠送的在菜名下面写「贈送」
 * - [onClick] 有就能点，[TableLines] 里只给缺货的（去处理）和赠送的（看是谁送的）
 */
@Composable
internal fun TableLineRow(menu: List<Dish>, o: TableOrder, l: OrderLine, divider: Boolean, onClick: (() -> Unit)? = null) = LineRow(
    DineFloorRules.lineName(menu, l), qty = l.pick.qty, sub = lineSub(menu, o, l), badge = l.tag(), strike = !l.live && !l.short,
    divider = divider, tags = if (l.gift && l.live) listOf(stringResource(R.string.fnb_dine_gift)) else emptyList(),
    onClick = onClick, amount = if (l.billable) DineRules.lineAmount(menu, l) else Money.ZERO,
)

/** 勾选时的一行：菜名 ×数量，下面写状态；能选的右边有勾（[checked]），不能选的（已上、已退、状态不认得）灰掉 */
@Composable
internal fun TableLinePick(menu: List<Dish>, l: OrderLine, checked: Boolean, divider: Boolean, onToggle: () -> Unit) = PosListItem(
    "${DineFloorRules.lineName(menu, l)} ×${l.pick.qty}", subtitle = l.tag().text, divider = divider, enabled = l.pickable,
    onClick = onToggle.takeIf { l.pickable }, trailing = if (l.pickable) ({ TrailingCheck(checked) }) else null,
)

/** 缺货的要处理（付清了就不用）；赠送的看是谁送的 */
private fun TableLineActions.tap(o: TableOrder, l: OrderLine): (() -> Unit)? {
    val no = l.gifts.firstOrNull()?.no
    return if (l.short && !o.paid) ({ openShort(l) }) else if (no != null && l.live) ({ openGift(no) }) else null
}
