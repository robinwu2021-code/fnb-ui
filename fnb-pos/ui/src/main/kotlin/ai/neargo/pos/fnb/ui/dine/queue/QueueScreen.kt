package ai.neargo.pos.fnb.ui.dine.queue

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineQueueController
import ai.neargo.pos.feature.dine.DineQueueRepository
import ai.neargo.pos.feature.dine.QueueBoard
import ai.neargo.pos.feature.dine.QueueRules
import ai.neargo.pos.feature.dine.QueueSheet
import ai.neargo.pos.feature.dine.QueueState
import ai.neargo.pos.feature.dine.QueueTicket
import ai.neargo.pos.feature.dine.QueueUi
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.core.common.value
import ai.neargo.pos.core.ui.rememberPlanRevision
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberStaffName
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.cancel
import org.koin.compose.koinInject

private class QueueScene(val c: DineQueueController, val b: QueueBoard, val ui: QueueUi, val blocked: String?, val busy: Boolean, val order: (String) -> Unit)

/** A12 候位：左边在等的几组，右边取号，或处理点开的那张号。叫号后选一张坐得下的空桌入座，直接开桌点菜 */
@Composable
internal fun QueueScreen(nav: DineNav) {
    val notify = rememberNotify(); val staff = rememberStaffName(); val net = koinInject<NetworkStatus>(); val repo = koinInject<DineQueueRepository>()
    val c = rememberController { DineQueueController(get(), get(), it, notify, staff) { net.online.value } }
    val online = rememberOnline(); val access = rememberAccess()
    c.canWrite = repo.writeAction?.let(access::allows) ?: true
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, online) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { if (online) c.poll() else c.refresh() } }
    val ui by c.ui.collectAsState(); val load by c.load.collectAsState(); val busy by c.busy.collectAsState(); val stale by c.stale.collectAsState()
    rememberPlanRevision()
    val blocked = if (online) c.blocked() else DineQueueController.OFFLINE
    val s = load.value?.let { QueueScene(c, it, ui, blocked, busy) { id -> nav.go(DineStep.Menu, id) } }
    ListDetailPage(
        PageHead(stringResource(R.string.fnb_dine_queue), nav::floor), load, { c.reload() },
        side = { if (s != null) QueueSide(s) }, buttons = { if (s != null) QueueButtons(s) },
    ) {
        if (s == null) return@ListDetailPage
        if (blocked != null) PosNotice(blocked, tone = Tone.Warn, icon = if (online) "lock" else "wifix")
        else if (stale) PosNotice(stringResource(R.string.fnb_dine_q_stale), tone = Tone.Warn)
        QueueList(s)
    }
}

@Composable
private fun QueueList(s: QueueScene) {
    val c = s.c; val b = s.b
    val groups = if (c.short) listOf(R.string.fnb_dine_q_g12, R.string.fnb_dine_q_g34, R.string.fnb_dine_q_g58, R.string.fnb_dine_q_g9) else listOf(R.string.fnb_dine_q_g12, R.string.fnb_dine_q_g34, R.string.fnb_dine_q_g5)
    PosChipRow(listOf(stringResource(R.string.fnb_dine_all) + " ${c.shown(b, 0).size}") + groups.mapIndexed { i, g -> stringResource(g) + " ${c.shown(b, i + 1).size}" }, s.ui.filter, c::filter)
    val list = c.shown(b, s.ui.filter)
    if (list.isEmpty()) EmptyState(stringResource(R.string.fnb_dine_q_none), icon = "clock") else TicketCard(s, list)
    val done = b.tickets.filter { !it.active }
    if (done.isEmpty()) return
    GroupTitle(stringResource(R.string.fnb_dine_q_done, done.size))
    TicketCard(s, done)
}

@Composable
private fun TicketCard(s: QueueScene, list: List<QueueTicket>) = ListCard(list) { t, divider ->
    val sub = when (t.state) {
        QueueState.Waiting -> s.c.ahead(s.b, t).let { if (it == 0) stringResource(R.string.fnb_dine_q_next) else stringResource(R.string.fnb_dine_q_ahead, it) }
        QueueState.Called -> t.lastAt.ifBlank { t.calledAt }.takeIf { it.isNotBlank() }?.let { stringResource(R.string.fnb_dine_q_called_at, it) }
        else -> null
    }
    PosListItem(
        stringResource(R.string.fnb_dine_people_n, t.people), subtitle = sub, divider = divider, onClick = { s.c.open(t) },
        leading = { PosText(t.short ?: t.code, TextRole.CardTitle, modifier = Modifier.widthIn(min = 56.dp)) }, trailing = { TrailingTags(listOf(t.tag())) },
    )
}

@Composable
private fun QueueTicket.tag(): TagSpec = when (state) {
    QueueState.Waiting -> TagSpec(stringResource(R.string.fnb_dine_q_waiting))
    QueueState.Called -> TagSpec(if (calls > 1) stringResource(R.string.fnb_dine_q_calls, calls) else stringResource(R.string.fnb_dine_q_called), Tone.Warn)
    QueueState.Seating -> TagSpec(stringResource(R.string.fnb_dine_q_seating), Tone.Warn)
    QueueState.Seated -> TagSpec(stringResource(R.string.fnb_dine_q_seated), Tone.Ok)
    QueueState.NoShow -> TagSpec(stringResource(R.string.fnb_dine_q_noshow), Tone.Bad)
    QueueState.Cancelled -> TagSpec(stringResource(R.string.fnb_dine_q_cancelled))
    QueueState.Unknown -> TagSpec(stringResource(R.string.fnb_dine_q_unknown), Tone.Warn)
}

@Composable
private fun QueueSide(s: QueueScene) = when (val x = s.ui.sheet) {
    is QueueSheet.New -> IssuePane(s, x)
    is QueueSheet.Ticket -> s.c.current(s.b, x)?.let { TicketPane(s, it, x) } ?: SideHint(R.string.fnb_dine_q_hint, "clock")
    null -> SideHint(R.string.fnb_dine_q_hint, "clock")
}

@Composable
private fun IssuePane(s: QueueScene, x: QueueSheet.New) {
    GroupTitle(stringResource(R.string.fnb_dine_q_issue))
    PosCard {
        PosListItem(stringResource(R.string.fnb_dine_people), divider = false, trailing = { QuantityStepper(x.people, s.c::people, min = 1, max = DineQueueController.MAX_PEOPLE, large = true) })
        PosTextField(x.phone, s.c::phone, label = stringResource(R.string.fnb_dine_q_phone), hint = "0912 345 678", keyboard = KeyboardType.Phone, error = x.error)
    }
    PosText(stringResource(R.string.fnb_dine_q_ahead, s.b.tickets.count { it.state == QueueState.Waiting }), TextRole.Caption)
}

@Composable
private fun TicketPane(s: QueueScene, t: QueueTicket, x: QueueSheet.Ticket) {
    PosCard {
        PosText(t.short ?: t.code, TextRole.AmountM)
        KeyValue(stringResource(R.string.fnb_dine_people), stringResource(R.string.fnb_dine_people_n, t.people), num = true)
        KeyValue(stringResource(R.string.fnb_dine_state), "", tag = t.tag())
        t.lastAt.ifBlank { t.calledAt }.takeIf { it.isNotBlank() }?.let { KeyValue(stringResource(R.string.fnb_dine_q_last), it, num = true) }
    }
    if (!t.active) return
    if (x.unsure || t.state == QueueState.Seating) return PosNotice(stringResource(R.string.fnb_dine_q_unsure), tone = Tone.Warn, icon = "clock")
    if (t.state == QueueState.Waiting) PosText(stringResource(R.string.fnb_dine_q_call_first), TextRole.Caption) else SeatPick(s, t, x)
    val can = s.blocked == null && !s.busy
    PosCard(padding = CardPadding.List) {
        // 后端只收叫过号的过号
        if (t.state == QueueState.Called) PosListItem(stringResource(R.string.fnb_dine_q_noshow), icon = "clock", enabled = can, onClick = s.c::noShow)
        PosListItem(stringResource(R.string.fnb_dine_q_cancel), icon = "x", divider = false, enabled = can, onClick = s.c::cancel)
    }
}

@Composable
private fun SeatPick(s: QueueScene, t: QueueTicket, x: QueueSheet.Ticket) {
    val tables by s.c.tables.collectAsState()
    GroupTitle(stringResource(R.string.fnb_dine_q_which))
    LoadPane(tables, { s.c.reloadTables() }) {
        val free = tables.value?.let { QueueRules.seatOptions(it, t.people) }.orEmpty()
        if (free.isEmpty()) PosText(stringResource(R.string.fnb_dine_q_full), TextRole.SecondarySub)
        else ChipFlow { free.forEach { o -> SmallChip(stringResource(R.string.fnb_dine_table_seats, o.id, o.seats), x.table == o.id) { s.c.pickTable(o.id) } } }
    }
}

/** 点开一张号时是对这张做的事，没点开就是取号、叫下一组 */
@Composable
private fun QueueButtons(s: QueueScene) {
    val c = s.c; val x = s.ui.sheet; val can = s.blocked == null
    val t = (x as? QueueSheet.Ticket)?.let { c.current(s.b, it) }?.takeIf { it.active }
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        val half = Modifier.weight(1f)
        when {
            x is QueueSheet.New -> {
                PosButton(stringResource(R.string.fnb_dine_pick_cancel), c::close, half, kind = ButtonKind.Secondary)
                PosButton(stringResource(R.string.fnb_dine_q_issue), c::issue, half, enabled = can, loading = s.busy)
            }
            t == null -> {
                PosButton(stringResource(R.string.fnb_dine_q_issue), c::openNew, half, kind = ButtonKind.Secondary, enabled = can && !s.busy)
                PosButton(stringResource(R.string.fnb_dine_q_call_next), c::callNext, half, enabled = can && s.b.tickets.any { it.state == QueueState.Waiting }, loading = s.busy)
            }
            (x as QueueSheet.Ticket).unsure || t.state == QueueState.Seating -> PosButton(stringResource(R.string.fnb_dine_q_confirm), { c.recover(s.order) }, half, enabled = can, loading = s.busy)
            t.state == QueueState.Waiting -> PosButton(stringResource(R.string.fnb_dine_q_call), c::call, half, enabled = can, loading = s.busy)
            else -> {
                if (c.short) PosButton(stringResource(R.string.fnb_dine_q_again), c::callAgain, half, kind = ButtonKind.Secondary, enabled = can && !s.busy)
                PosButton(stringResource(R.string.fnb_dine_q_seat), { c.seat(s.order) }, half, enabled = can && x.table != null, loading = s.busy)
            }
        }
    }
}
