package ai.neargo.pos.fnb.ui.dine.floor

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.feature.dine.PrepaidTaps
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.TablesController
import ai.neargo.pos.feature.dine.TablesSheet
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.menu.PrepaidMenu
import ai.neargo.pos.fnb.ui.dine.takeout.TakeoutSheet
import ai.neargo.pos.fnb.ui.kit.ButtonPair
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.SmallChip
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

/** A2 点空桌开桌、待清台清台、已预订到店；外带单打包、交餐 */
@Composable
internal fun FloorSheets(nav: DineNav, c: TablesController, b: DineBoard, taps: PrepaidTaps) {
    val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState()
    when (val s = ui.sheet) {
        is TablesSheet.Open -> OpenSheet(nav, c, b, s, busy)
        is TablesSheet.Clean -> CleanSheet(s.tableId, s.leaving, busy, c::close, b.cleaning[s.tableId]) { c.clean() }
        is TablesSheet.Reservation -> ReservedSheet(nav, c, b, s, busy, taps)
        is TablesSheet.Call -> b.takeouts.firstOrNull { it.no == s.no }?.let { TakeoutSheet(it, c::close) { c.reload() } }
        null -> Unit
    }
}

/**
 * 清台确认，桌台页和桌单共用。[leaving] 客人刚走、钱已经收了；不是的话是点了「待清台」的桌。
 * [paidAt] 什么时候收的款，知道才写一行。
 */
@Composable
internal fun CleanSheet(
    tableId: String, leaving: Boolean, busy: Boolean, onClose: () -> Unit, paidAt: String? = null, onClean: () -> Unit,
) = PosSheet(onClose, title = stringResource(R.string.fnb_dine_table_no, tableId)) {
    paidAt?.takeIf { it.isNotBlank() }?.let { KeyValue(stringResource(R.string.fnb_dine_paid_at), it, num = true) }
    PosText(stringResource(if (leaving) R.string.fnb_dine_clean_leaving else R.string.fnb_dine_clean_note), TextRole.SecondarySub)
    PosButton(stringResource(R.string.fnb_dine_cleaned), onClean, Modifier.fillMaxWidth(), loading = busy)
}

@Composable
private fun OpenSheet(nav: DineNav, c: TablesController, b: DineBoard, s: TablesSheet.Open, busy: Boolean) = PosSheet(c::close, title = stringResource(R.string.fnb_dine_open_title, s.tableId)) {
    val lock = planWriteLock(Feature.FNB_TABLES)
    LockNotice(lock)
    val seats = b.tables.firstOrNull { it.id == s.tableId }?.seats ?: 0
    PeopleStepper(s.people, c::people)
    ChipFlow { (1..8).forEach { n -> SmallChip("$n", n == s.people) { c.people(n) } } }
    if (seats in 1 until s.people) PosNotice(stringResource(R.string.fnb_dine_over_seats, seats), tone = Tone.Warn, icon = "alert")
    if (s.maybePrepay) {
        PosNotice(stringResource(R.string.fnb_dine_maybe_prepay), tone = Tone.Warn)
        PosButton(stringResource(R.string.fnb_dine_prepay_order), { c.close(); nav.go(DineStep.PrepaidMenu, s.tableId) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
    }
    PosButton(stringResource(R.string.fnb_dine_open_go), { c.open { nav.go(DineStep.Menu, it) } }, Modifier.fillMaxWidth(), enabled = lock == null, loading = busy)
}

@Composable
private fun ReservedSheet(nav: DineNav, c: TablesController, b: DineBoard, s: TablesSheet.Reservation, busy: Boolean, taps: PrepaidTaps) {
    val r = b.reservations.firstOrNull { it.id == s.id } ?: return
    PosSheet(c::close, title = stringResource(R.string.fnb_dine_reserved_title, r.tableId)) {
        val lock = planWriteLock(Feature.FNB_TABLES)
        LockNotice(lock)
        KeyValue(stringResource(R.string.fnb_dine_reserved_time), r.time, num = true)
        KeyValue(stringResource(R.string.fnb_dine_reserved_who), listOf(r.name, r.phone).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "—" })
        KeyValue(stringResource(R.string.fnb_dine_people), "${r.people}", num = true)
        if (r.note.isNotBlank()) KeyValue(stringResource(R.string.fnb_dine_note), r.note)
        PosButton(stringResource(R.string.fnb_dine_arrive), { c.arrive { nav.go(DineStep.Menu, it) } }, Modifier.fillMaxWidth(), enabled = lock == null, loading = busy)
        ButtonPair(stringResource(R.string.fnb_dine_no_show), c::noShow, stringResource(R.string.fnb_dine_walk_in), { c.walkIn(r.tableId, taps) }, busy = busy, enabled = lock == null)
    }
}

/** 几位；开桌、改人数都用 */
@Composable
internal fun PeopleStepper(n: Int, onChange: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        QuantityStepper(n, onChange, min = 1, max = 12, large = true)
        PosText(stringResource(R.string.fnb_dine_people_unit), TextRole.SecondarySub)
    }
