package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.RegroupKind
import ai.neargo.pos.feature.dine.ReleaseRules
import ai.neargo.pos.feature.dine.TableSheet
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource

/** 「更多」的一行 */
private class More(val title: Int, val icon: String, val sub: Int? = null, val value: String? = null, val go: () -> Unit)

/** 这张桌还能做什么；服务端没开的、现在做不了的不列 */
@Composable
internal fun MoreSheet(s: TableScene, close: () -> Unit) {
    PosSheet(close, title = tableTitle(s.c.tableId, s.o)) {
        SheetScroll {
            MoreGroup(R.string.fnb_dine_dishes, dishRows(s))
            MoreGroup(R.string.fnb_dine_table, tableRows(s))
            MoreGroup(R.string.fnb_dine_more_other, otherRows(s, close))
        }
    }
}

@Composable
private fun MoreGroup(title: Int, rows: List<More>) {
    if (rows.isEmpty()) return
    GroupTitle(stringResource(title))
    PosCard(padding = CardPadding.List) {
        rows.forEachIndexed { i, r ->
            PosListItem(stringResource(r.title), subtitle = r.sub?.let { stringResource(it) }, icon = r.icon, divider = i < rows.lastIndex, onClick = r.go, trailing = { TrailingValue(r.value.orEmpty(), chevron = true) })
        }
    }
}

private fun dishRows(s: TableScene): List<More> = if (!s.editable) emptyList() else buildList {
    val c = s.c; val b = s.b
    if (s.o.lines.any { it.returnable }) add(More(R.string.fnb_dine_void, "refund") { c.sheet(TableSheet.Void()) })
    if (b.caps.gift && s.o.lines.any { it.live }) add(More(R.string.fnb_dine_gift, "heart", R.string.fnb_dine_gift_sub) { c.regroup(RegroupKind.Gift) { s.nav.go(DineStep.Gift) } })
    if (DineFloorRules.openBatches(s.o).isNotEmpty()) add(More(R.string.fnb_dine_recall, "back", R.string.fnb_dine_recall_sub) { c.sheet(TableSheet.Recall) })
}

@Composable
private fun tableRows(s: TableScene): List<More> {
    val gate = LocalGate.current; val c = s.c; val b = s.b; val o = s.o
    if (!s.editable) return emptyList()
    val regroup = { kind: RegroupKind, step: DineStep -> gate.guard(DineActions.MergeTables) { c.regroup(kind) { s.nav.go(step) } } }
    return buildList {
        if (b.caps.people) add(More(R.string.fnb_dine_set_people, "user", value = "${o.people}") { c.sheet(TableSheet.People(o.people)) })
        if (b.caps.note) add(More(R.string.fnb_dine_order_note, "note", value = o.note) { c.sheet(TableSheet.Note(o.note)) })
        add(More(R.string.fnb_dine_move, "swap") { c.sheet(TableSheet.Move) })
        add(More(R.string.fnb_dine_join, "grid", R.string.fnb_dine_join_sub) { c.sheet(TableSheet.Join) })
        if (b.caps.merge) add(More(R.string.fnb_dine_merge, "link", R.string.fnb_dine_merge_sub) { regroup(RegroupKind.Merge, DineStep.Merge) })
        if (b.caps.split) add(More(R.string.fnb_dine_divide, "copy", R.string.fnb_dine_divide_sub) { regroup(RegroupKind.Split, DineStep.Divide) })
    }
}

@Composable
private fun otherRows(s: TableScene, close: () -> Unit): List<More> {
    val c = s.c; val b = s.b; val o = s.o; val id = c.tableId
    val cancel = !o.settling && !o.paid && (o.lines.isEmpty() && !o.linesMissing || ReleaseRules.allReturned(b, id, o))
    return buildList {
        if (!o.settling && !o.paid && b.caps.askBill) add(More(if (o.billAsked) R.string.fnb_dine_ask_off else R.string.fnb_dine_ask_bill, "receipt", go = c::askBill))
        s.links.records?.let { add(More(R.string.fnb_dine_records, "list") { close(); it(id) }) }
        s.links.usage?.let { add(More(R.string.fnb_dine_usage, "clock") { close(); it(id) }) }
        if (!o.paid && !s.pendingSync && ReleaseRules.offered(b, id, o)) add(More(R.string.fnb_dine_release, "logout", R.string.fnb_dine_release_sub) { close(); s.release.open() })
        if (cancel) add(More(R.string.fnb_dine_cancel_table, "trash") { c.cancelTable { s.nav.select(id) } })
    }
}
