package ai.neargo.pos.fnb.ui.dine.regroup

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LineBlock
import ai.neargo.pos.feature.dine.MergeStop
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RegroupKind
import ai.neargo.pos.feature.dine.RegroupMiss
import ai.neargo.pos.feature.dine.RegroupRules
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.SmallChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** A7 贈送：菜照做，帐单不算钱 */
@Composable
internal fun GiftScreen(nav: DineNav, table: String) = RegroupPage(nav, table, RegroupKind.Gift, RegroupText(
    stringResource(DineR.string.dine_gift_page, table), stringResource(DineR.string.dine_gift_unsure),
) { s ->
    val n = s.picks.values.sum(); val worth = RegroupRules.amount(s.b, s.o, s.picks)
    if (n == 0) stringResource(DineR.string.dine_gift_title) else if (worth == null) stringResource(DineR.string.dine_gift_go_count, n) else stringResource(DineR.string.dine_gift_go, n, worth.format())
}, side = { s ->
    RegroupWhyPart(s)
    PosNotice(stringResource(DineR.string.dine_gift_note), icon = "info")
}) { s ->
    Miss(s, RegroupMiss.Pick, DineR.string.dine_gift_pick)
    RegroupLines(s) { stringResource(if (it == LineBlock.Gifted) DineR.string.dine_gift_already else DineR.string.dine_gift_returning) }
}

/** A9 併台：把别桌的菜和人并到这桌 */
@Composable
internal fun MergeScreen(nav: DineNav, table: String) = RegroupPage(nav, table, RegroupKind.Merge, RegroupText(
    stringResource(DineR.string.dine_merge_page, table), stringResource(DineR.string.dine_merge_unsure),
) { s -> s.target?.let { stringResource(DineR.string.dine_merge_go, it) } ?: stringResource(DineR.string.dine_merge_title) }, side = { MergeSide(it) }) { MergeFrom(it) }

@Composable
private fun MergeFrom(s: RegroupScene) {
    RegroupRules.stop(s.b, s.c.tableId, s.o)?.let { return PosNotice(stringResource(DineR.string.dine_merge_self, s.c.tableId, stringResource(it.label)), tone = Tone.Warn, icon = "alert") }
    val all = RegroupRules.sources(s.b, s.c.tableId)
    if (all.isEmpty()) return EmptyState(stringResource(DineR.string.dine_merge_none), icon = "grid")
    Miss(s, RegroupMiss.To, DineR.string.dine_merge_pick)
    GroupTitle(stringResource(DineR.string.dine_merge_from))
    ListCard(all) { (id, x, stop), divider -> MergeRow(s, id, x, stop, divider) }
}

@Composable
private fun MergeRow(s: RegroupScene, id: String, x: TableOrder, stop: MergeStop?, divider: Boolean) = PosListItem(
    stringResource(R.string.fnb_dine_table_no, id), leading = { IconAvatar("grid") }, divider = divider, enabled = stop == null,
    subtitle = stop?.let { stringResource(it.label) } ?: stringResource(DineR.string.dine_merge_row, x.people, x.lines.count { it.live }),
    onClick = if (stop == null) ({ s.c.to(id) }) else null,
    trailing = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (DineRules.priced(s.b, x)) TrailingAmount(DineRules.subtotal(s.b.menu, x).format())
            if (stop == null) TrailingCheck(id == s.target)
        }
    },
)

@Composable
private fun MergeSide(s: RegroupScene) {
    val from = s.target; val x = from?.let { s.b.orders[it] } ?: return SideHint(R.string.fnb_dine_merge_hint)
    val o = s.o; val table = s.c.tableId
    GroupTitle(stringResource(DineR.string.dine_merge_after))
    PosCard {
        KeyValue(stringResource(DineR.string.dine_merge_people), stringResource(DineR.string.dine_merge_people_sum, o.people, x.people, o.people + x.people), num = true)
        if (DineRules.priced(s.b, o) && DineRules.priced(s.b, x)) {
            val a = DineRules.subtotal(s.b.menu, o); val z = DineRules.subtotal(s.b.menu, x)
            KeyValue(stringResource(DineR.string.dine_merge_goods, table), a.format(), num = true)
            KeyValue(stringResource(DineR.string.dine_merge_goods, from), z.format(), num = true)
            KeyValue(stringResource(DineR.string.dine_merge_total), (a + z).format(), num = true, big = true, topBorder = true)
        }
    }
    val effects = listOf(stringResource(DineR.string.dine_merge_effect_table, from), stringResource(DineR.string.dine_merge_effect_cart, from), stringResource(DineR.string.dine_merge_effect_deal), stringResource(DineR.string.dine_merge_effect_undo))
    PosText(effects.joinToString("\n") { "・$it" }, TextRole.SecondarySub)
    RegroupWhyPart(s)
}

/** A10 拆單：按份拆到另一桌，或拆到一张空桌 */
@Composable
internal fun DivideScreen(nav: DineNav, table: String) = RegroupPage(nav, table, RegroupKind.Split, RegroupText(
    stringResource(DineR.string.dine_split_page, table), stringResource(DineR.string.dine_split_unsure),
) { s ->
    val n = s.picks.values.sum(); val to = s.target
    if (n == 0 || to == null) stringResource(DineR.string.dine_split_title) else stringResource(DineR.string.dine_split_go, n, to)
}, side = { DivideSide(it) }) { s ->
    GroupTitle(stringResource(DineR.string.dine_split_which))
    Miss(s, RegroupMiss.Pick, DineR.string.dine_split_pick); Miss(s, RegroupMiss.Everything, DineR.string.dine_split_all)
    RegroupLines(s) { stringResource(when (it) { LineBlock.Gifted -> DineR.string.dine_split_gifted; LineBlock.Returning -> DineR.string.dine_split_returning; LineBlock.Weighed -> DineR.string.dine_split_weighed }) }
}

@Composable
private fun DivideSide(s: RegroupScene) {
    val open = RegroupRules.targets(s.b, s.c.tableId); val free = RegroupRules.free(s.b)
    if (open.isNotEmpty()) {
        GroupTitle(stringResource(DineR.string.dine_split_open))
        ChipFlow { open.forEach { (id, x) -> SmallChip(stringResource(DineR.string.dine_split_open_chip, id, x.people), s.target == id) { s.c.to(id) } } }
    }
    if (free.isNotEmpty()) {
        GroupTitle(stringResource(DineR.string.dine_split_free))
        ChipFlow { free.forEach { t -> SmallChip(stringResource(DineR.string.dine_split_free_chip, t.id, t.seats), s.target == t.id) { s.c.to(t.id) } } }
    }
    if (open.isEmpty() && free.isEmpty()) PosNotice(stringResource(DineR.string.dine_split_no_table), icon = "grid")
    Miss(s, RegroupMiss.To, DineR.string.dine_split_to)
    DivideAmount(s)
    RegroupWhyPart(s)
    PosNotice(stringResource(DineR.string.dine_split_kitchen), icon = "info")
}

@Composable
private fun DivideAmount(s: RegroupScene) {
    val to = s.target ?: return; val moved = RegroupRules.amount(s.b, s.o, s.picks) ?: return
    if (s.picks.isEmpty() || !DineRules.priced(s.b, s.o)) return
    PosCard {
        KeyValue(stringResource(DineR.string.dine_split_more, to), moved.format(), num = true)
        KeyValue(stringResource(DineR.string.dine_split_left, s.c.tableId), (DineRules.subtotal(s.b.menu, s.o) - moved).format(), num = true)
        PosText(stringResource(DineR.string.dine_split_odd, s.c.tableId), TextRole.Caption)
    }
}
