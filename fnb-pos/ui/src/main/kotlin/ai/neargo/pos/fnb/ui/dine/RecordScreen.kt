package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RecordActor
import ai.neargo.pos.feature.dine.RecordOf
import ai.neargo.pos.feature.dine.TableRecord
import ai.neargo.pos.feature.dine.TableRecordController
import ai.neargo.pos.feature.dine.TableRecordState
import ai.neargo.pos.feature.dine.Takeout
import ai.neargo.pos.feature.dine.of
import ai.neargo.pos.feature.dine.ready
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 看哪一张单的操作纪录 */
data class RecordKey(val of: RecordOf, val no: String, val label: String)

/** A18 整桌操作紀錄：从开桌到收款，最新的在前，只读 */
@Composable
internal fun RecordScreen(key: RecordKey, onBack: () -> Unit) {
    val notify = rememberNotify()
    val c = rememberController(key) { TableRecordController(get(), it, notify, key.of, key.no) }
    val online = rememberOnline()
    if (online) ReloadOnResume(key) { c.reload() }
    val load by c.load.collectAsState(); val busy by c.busy.collectAsState()
    WideWorkbench(side = { FloorHint(R.string.fnb_dine_log_hint, "list") }, summary = { }) {
        PageColumn(key.title(), onBack) {
            if (!online) return@PageColumn EmptyState(stringResource(DineR.string.dine_record_offline), icon = "wifix")
            LoadPane(load, { c.reload() }) { load.ready?.let { s -> PaneColumn(Modifier.fillMaxSize()) { RecordList(s, busy, c::more) } } }
        }
    }
}

@Composable
private fun RecordKey.title(): String = when {
    label.isBlank() -> stringResource(DineR.string.dine_record_title)
    of == RecordOf.Check -> stringResource(DineR.string.dine_record_title_old, label)
    of == RecordOf.Takeout -> stringResource(DineR.string.dine_record_title_takeout, label)
    else -> stringResource(DineR.string.dine_record_title_table, label)
}

@Composable
private fun RecordList(s: TableRecordState, busy: Boolean, more: () -> Unit) {
    val items = s.items
    if (items.isNullOrEmpty()) return EmptyState(stringResource(if (items == null) DineR.string.dine_record_gone else DineR.string.dine_record_empty), icon = "list")
    val now = System.currentTimeMillis()
    PosCard(padding = CardPadding.List) { items.forEachIndexed { i, r -> RecordRow(r, now, i < items.lastIndex) } }
    if (s.more) PosButton(stringResource(DineR.string.dine_record_more), more, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, loading = busy)
}

@Composable
private fun RecordRow(r: TableRecord, now: Long, divider: Boolean) {
    val unnamed = stringResource(DineR.string.dine_record_item)
    val sub = listOfNotNull(
        r.moved(), r.items.takeIf { it.isNotEmpty() }?.joinToString("、") { (n, q) -> "${n ?: unnamed} ×$q" }, r.reason?.let { stringResource(DineR.string.dine_record_reason, it) },
    ).joinToString("\n")
    PosListItem(
        r.label?.let { stringResource(it) } ?: r.action, subtitle = sub.ifBlank { null }, subtitleMaxLines = 12, divider = divider,
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                r.amount?.let { PosText(it.format(), TextRole.Body) }
                PosText(listOf(r.time(now), r.who()).filter { it.isNotBlank() }.joinToString(" · "), TextRole.Caption)
            }
        },
    )
}

/** 换桌、并台写从哪到哪；清台就是这张桌，不是从哪里移来 */
@Composable
private fun TableRecord.moved(): String? {
    val a = from; val b = to
    return when {
        a != null && b != null -> stringResource(DineR.string.dine_record_from_to, a, b)
        a != null && action == "CLEAN_TABLE" -> stringResource(DineR.string.dine_record_title_table_only, a)
        a != null -> stringResource(DineR.string.dine_record_from, a)
        b != null -> stringResource(DineR.string.dine_record_title_table_only, b)
        else -> null
    }
}

@Composable
private fun TableRecord.who(): String = when (actor) {
    RecordActor.Staff -> name.ifEmpty { stringResource(DineR.string.dine_record_no_name) }
    RecordActor.Customer -> stringResource(DineR.string.dine_record_customer)
    RecordActor.System -> stringResource(DineR.string.dine_record_system)
    null -> ""
}
