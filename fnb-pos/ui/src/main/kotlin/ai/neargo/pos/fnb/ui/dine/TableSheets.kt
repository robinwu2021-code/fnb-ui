package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.TableSheet
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** A3 桌单上弹出来的几张：更多、改人数、备注、退菜、缺货、转台、拼桌、撤回整批 */
@Composable
internal fun TableSheets(s: TableScene) {
    val ui by s.c.ui.collectAsState(); val close = { s.c.sheet(null) }
    when (val sheet = ui.sheet) {
        TableSheet.More -> MoreSheet(s, close)
        TableSheet.Clean -> PosSheet(close, title = stringResource(R.string.fnb_dine_table_no, s.c.tableId)) {
            PosText(stringResource(R.string.fnb_dine_clean_leaving), TextRole.SecondarySub)
            PosButton(stringResource(R.string.fnb_dine_cleaned), { s.c.clean {} }, Modifier.fillMaxWidth(), loading = s.busy)
        }
        is TableSheet.People -> PeopleSheet(s, sheet, close)
        is TableSheet.Note -> NoteSheet(s, sheet, close)
        is TableSheet.Void -> VoidSheet(s, sheet, close)
        is TableSheet.Short -> ShortSheet(s, sheet, close)
        TableSheet.Move, TableSheet.Join -> PickTableSheet(s, sheet == TableSheet.Move, close)
        TableSheet.Recall -> RecallSheet(s, close)
        is TableSheet.CancelStop -> PosSheet(close, title = stringResource(R.string.fnb_dine_cancel_stop)) {
            PosText(stringResource(sheet.why.text), TextRole.SecondarySub)
            PosButton(stringResource(PosR.string.pos_got_it), close, Modifier.fillMaxWidth())
        }
        null -> Unit
    }
}

@Composable
private fun name(s: TableScene, l: OrderLine) = "${DineFloorRules.lineName(s.b.menu, l)} ×${l.pick.qty}"

@Composable
private fun PeopleSheet(s: TableScene, sheet: TableSheet.People, close: () -> Unit) = PosSheet(close, title = stringResource(R.string.fnb_dine_set_people)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        QuantityStepper(sheet.n, s.c::setPeople, min = 1, max = 12, large = true); PosText(stringResource(R.string.fnb_dine_people_unit), TextRole.SecondarySub)
    }
    PosButton(stringResource(R.string.fnb_dine_save), s.c::savePeople, Modifier.fillMaxWidth(), loading = s.busy)
}

@Composable
private fun NoteSheet(s: TableScene, sheet: TableSheet.Note, close: () -> Unit) = PosSheet(close, title = stringResource(R.string.fnb_dine_order_note)) {
    PosTextField(sheet.text, s.c::noteText, hint = stringResource(R.string.fnb_dine_note_hint))
    PosButton(stringResource(R.string.fnb_dine_save), s.c::saveNote, Modifier.fillMaxWidth(), loading = s.busy)
}

/** 原因送给服务端存档，固定繁体；画面照语言写 */
private val VOID_REASONS = listOf("上錯" to R.string.fnb_dine_why_wrong, "顧客不要" to R.string.fnb_dine_why_unwanted, "缺貨" to R.string.fnb_dine_why_out, "等太久" to R.string.fnb_dine_why_slow)

@Composable
private fun VoidSheet(s: TableScene, sheet: TableSheet.Void, close: () -> Unit) = PosSheet(close, title = stringResource(R.string.fnb_dine_void)) {
    val c = s.c; val gate = LocalGate.current; val lines = s.o.lines.filter { it.returnable }
    val authorize = { run: () -> Unit -> gate.guard(DineActions.VoidDish) { run() } }
    SheetScroll {
        if (lines.isEmpty()) EmptyState(stringResource(R.string.fnb_dine_void_none), icon = "refund")
        else PosCard(padding = CardPadding.List) {
            lines.forEachIndexed { i, l -> PosListItem(name(s, l), subtitle = l.state.word(), divider = i < lines.lastIndex, onClick = { c.toggleLine(l.id) }, trailing = { TrailingCheck(l.id in sheet.sel) }) }
        }
        GroupTitle(stringResource(R.string.fnb_dine_why))
        ChipFlow { VOID_REASONS.forEach { (sent, word) -> SmallChip(stringResource(word), sheet.reason == sent) { c.reason(sent) } } }
        if (c.voidNeedsAuth()) PosNotice(stringResource(R.string.fnb_dine_void_auth), tone = Tone.Warn, icon = "lock")
        if (c.voidIsRequest()) PosNotice(stringResource(R.string.fnb_dine_void_request), icon = "info")
    }
    val can = sheet.sel.isNotEmpty() && sheet.reason != null; val ask = c.voidIsRequest()
    PosButton(stringResource(if (ask) R.string.fnb_dine_void_send else R.string.fnb_dine_void_go), { c.void { authorize(it) } }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, enabled = can, loading = s.busy)
    PosButton(stringResource(R.string.fnb_dine_void_swap), { c.void({ s.nav.go(DineStep.Menu) }) { authorize(it) } }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = can && !s.busy)
}

@Composable
private fun ShortSheet(s: TableScene, sheet: TableSheet.Short, close: () -> Unit) {
    val l = s.o.lines.firstOrNull { it.id == sheet.lineId } ?: return
    val menu = { s.nav.go(DineStep.Menu) }
    PosSheet(close, title = stringResource(R.string.fnb_dine_short_title, name(s, l))) {
        PosButton(stringResource(R.string.fnb_dine_short_swap), { s.c.settleShort(swap = true, menu) }, Modifier.fillMaxWidth(), enabled = !s.busy)
        PosButton(stringResource(R.string.fnb_dine_short_off), { s.c.settleShort(swap = false, menu) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = !s.busy)
    }
}

/** A8 转到哪张桌、再加哪张桌：都只列空桌；转台坐不下的服务端不收，不列 */
@Composable
private fun PickTableSheet(s: TableScene, move: Boolean, close: () -> Unit) = PosSheet(close, title = stringResource(if (move) R.string.fnb_dine_move_to else R.string.fnb_dine_join_which)) {
    val all = s.c.freeTables(); val people = s.o.people; val free = if (move) all.filter { it.seats >= people } else all
    if (all.isEmpty()) EmptyState(stringResource(R.string.fnb_dine_no_free), icon = "grid")
    else if (free.isEmpty()) EmptyState(stringResource(R.string.fnb_dine_move_small, people), icon = "grid")
    else SheetScroll {
        free.groupBy { it.area }.forEach { (area, tables) ->
            GroupTitle(area)
            ChipFlow { tables.forEach { t -> SmallChip(stringResource(R.string.fnb_dine_table_seats, t.id, t.seats), false) { if (!s.busy) { if (move) s.c.move(t.id) { to -> s.nav.select(to) } else s.c.join(t.id) } } } }
        }
    }
}

@Composable
private fun RecallSheet(s: TableScene, close: () -> Unit) = PosSheet(close, title = stringResource(R.string.fnb_dine_recall)) {
    val batches = DineFloorRules.openBatches(s.o)
    if (batches.isEmpty()) EmptyState(stringResource(R.string.fnb_dine_recall_none), icon = "note")
    else SheetScroll {
        batches.forEach { ls ->
            PosCard {
                PosText(stringResource(R.string.fnb_dine_sent_at, ls.first().at), TextRole.RowTitle)
                PosText(ls.map { name(s, it) }.joinToString("、"), TextRole.SecondarySub)
                PosButton(stringResource(R.string.fnb_dine_recall_go), { s.c.recall(ls) }, size = PosSize.S, kind = ButtonKind.Secondary, enabled = !s.busy)
            }
        }
    }
}
