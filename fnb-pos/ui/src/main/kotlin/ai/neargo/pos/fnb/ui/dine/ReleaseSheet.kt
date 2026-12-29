package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/*
 * F02「客人走了、放台」：钱没收先把桌子空出来，帐单留在 F40「沒結的帳單」，之后补收或作废。只有先吃后付的桌。
 * 服务端要求厨房的菜都已上或已退、退菜都定案、没有在结帐；不符合一律只回冲突，所以能看出来的先在这里说清楚。
 */

/** 放台时挡住的事各自去哪处理 */
internal class ReleaseGo(val bill: () -> Unit, val returns: () -> Unit, val void: () -> Unit, val serve: (List<String>) -> Unit, val reload: () -> Unit, val done: () -> Unit)

@Composable
internal fun ReleaseSheet(c: ReleaseController, b: DineBoard, tableId: String, canClean: Boolean, go: ReleaseGo) {
    val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState()
    if (!ui.open) return
    ui.done?.let { return ReleaseDoneSheet(c, it, canClean, busy, go.done) }
    if (ui.unsure) return PosSheet(c::close, title = stringResource(DineR.string.dine_release_unsure_title, tableId)) {
        PosNotice(stringResource(DineR.string.dine_release_unsure), tone = Tone.Warn, icon = "clock")
        PosButton(stringResource(DineR.string.dine_release_recheck), c::confirm, Modifier.fillMaxWidth(), loading = busy)
    }
    val o = b.orders[tableId] ?: return
    val stops = ReleaseRules.stops(b, tableId, o)
    PosSheet(c::close, title = stringResource(if (stops.isEmpty()) DineR.string.dine_release_entry else DineR.string.dine_release_stop_title)) {
        if (ui.stale) PosNotice(stringResource(DineR.string.dine_release_stale), tone = Tone.Warn, icon = "refresh")
        if (stops.isEmpty()) ReleaseConfirm(c, ui, b, o, tableId, busy) else {
            PosText(stringResource(DineR.string.dine_release_stop_note, tableId), TextRole.SecondarySub)
            SheetScroll { Column { stops.forEachIndexed { i, s -> StopRow(b, s, i < stops.lastIndex, busy, go) } } }
            if (stops.any { it.kind == ReleaseStopKind.Ready }) PosNotice(stringResource(DineR.string.dine_release_ready_warn), tone = Tone.Warn, icon = "alert", actionText = stringResource(DineR.string.dine_release_go_void), onAction = go.void)
        }
    }
}

@Composable
private fun ReleaseDoneSheet(c: ReleaseController, d: ReleaseDone, canClean: Boolean, busy: Boolean, onDone: () -> Unit) {
    val leave = { if (!busy) { c.close(); onDone() } }
    PosSheet(leave, title = stringResource(DineR.string.dine_release_done_title, d.tables.joinToString("、"))) {
        d.owed?.let { PosNotice(stringResource(DineR.string.dine_release_done_owed, it.format()), icon = "receipt") }
        if (canClean && d.toClean.isNotEmpty()) {
            PosText(stringResource(DineR.string.dine_release_done_clean), TextRole.SecondarySub)
            PosButton(stringResource(DineR.string.dine_release_clean), { c.clean(onDone) }, Modifier.fillMaxWidth(), loading = busy)
        }
        PosButton(stringResource(DineR.string.dine_release_later), leave, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, enabled = !busy)
    }
}

@Composable
private fun ReleaseConfirm(c: ReleaseController, ui: ReleaseUi, b: DineBoard, o: TableOrder, tableId: String, busy: Boolean) {
    ReleaseRules.owed(b, o)?.let { KeyValue(stringResource(if (b.settings.feesKnown) DineR.string.dine_release_owed else DineR.string.dine_release_owed_sub), it.format(), big = true) }
    PosNotice(stringResource(DineR.string.dine_release_not_free), icon = "info")
    val effects = listOf(stringResource(DineR.string.dine_release_effect_table, o.tables.ifEmpty { listOf(tableId) }.joinToString("、")), stringResource(DineR.string.dine_release_effect_cart), stringResource(DineR.string.dine_release_effect_phone))
    PosText(effects.joinToString("\n") { "・$it" }, TextRole.SecondarySub)
    GroupTitle(stringResource(DineR.string.dine_release_reason))
    ChipFlow { ReleaseReason.entries.forEach { r -> SmallChip(stringResource(r.label), ui.reason == r) { c.reason(r) } } }
    val missing = if (ui.missing) stringResource(DineR.string.dine_release_reason_missing) else null
    if (ui.reason == ReleaseReason.Other) PosTextField(ui.other, c::other, hint = stringResource(DineR.string.dine_release_reason_hint), error = missing)
    else missing?.let { PosNotice(it, tone = Tone.Bad) }
    PosButton(stringResource(DineR.string.dine_release_confirm), c::confirm, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, loading = busy)
}

@Composable
private fun StopRow(b: DineBoard, s: ReleaseStop, divider: Boolean, busy: Boolean, to: ReleaseGo) {
    val names = s.lines.joinToString("、") { "${DineFloorRules.lineName(b.menu, it)} ×${it.pick.qty}" }.ifBlank { null }
    val n = s.lines.size
    val (icon, title) = when (s.kind) {
        ReleaseStopKind.Settling -> "receipt" to stringResource(DineR.string.dine_release_stop_settling)
        ReleaseStopKind.Returns -> "refund" to stringResource(DineR.string.dine_release_stop_returns)
        ReleaseStopKind.LinesMissing -> "alert" to stringResource(DineR.string.dine_release_stop_lines)
        ReleaseStopKind.Cooking -> "note" to stringResource(DineR.string.dine_release_stop_cooking, n)
        ReleaseStopKind.Ready -> "check" to stringResource(DineR.string.dine_release_stop_ready, n)
    }
    val (label, go) = when (s.kind) {
        ReleaseStopKind.Settling -> stringResource(DineR.string.dine_release_go_bill) to to.bill
        ReleaseStopKind.Returns -> stringResource(DineR.string.dine_release_go_returns) to to.returns
        ReleaseStopKind.LinesMissing -> stringResource(DineR.string.dine_release_go_reload) to to.reload
        ReleaseStopKind.Cooking -> stringResource(DineR.string.dine_release_go_void) to to.void
        ReleaseStopKind.Ready -> stringResource(DineR.string.dine_release_go_serve) to { to.serve(s.lines.map { it.id }) }
    }
    PosListItem(title, subtitle = if (s.kind == ReleaseStopKind.Settling) stringResource(DineR.string.dine_release_stop_settling_sub) else names, divider = divider,
        leading = { IconAvatar(icon) }, trailing = { PosButton(label, go, size = PosSize.S, enabled = !busy) })
}
