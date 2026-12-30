package ai.neargo.pos.fnb.ui.dine.notices

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.IconAvatar
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineNotice
import ai.neargo.pos.feature.dine.DineNotices
import ai.neargo.pos.feature.dine.DineRealtime
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.NoticeDay
import ai.neargo.pos.feature.dine.NoticeKind
import ai.neargo.pos.feature.dine.NoticeRules
import ai.neargo.pos.feature.dine.NoticeText
import ai.neargo.pos.feature.dine.NoticesController
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.PageColumn
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberStaffName
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private class NoticeScene(val c: NoticesController, val nav: DineNav, val day: NoticeDay, val online: Boolean, val busy: String?, val toErrors: (() -> Unit)?)

/** A17 服務提醒：菜好了、结帐有变化、缺货、退菜待审。能当场处理的直接按，其他点进那张桌 */
@Composable
internal fun NoticeScreen(nav: DineNav, toErrors: (() -> Unit)?) {
    val notify = rememberNotify(); val staff = rememberStaffName(); val net = koinInject<NetworkStatus>(); val checkout = koinInject<DineCheckout>()
    val notices = koinInject<DineNotices>(); val live = koinInject<DineRealtime>(); val scope = rememberCoroutineScope()
    val c = rememberController { NoticesController(get(), notices, it, notify, staff, { net.online.value }, checkout::tablePaidOffline) }
    // 断网进来也要看得到今天已有的提醒
    ReloadOnResume { live.store()?.let { s -> scope.launch { notices.open(s) } } }
    LiveBoard { }
    val saved by notices.day.collectAsState(); val failure by live.failure.collectAsState(); val busy by c.busy.collectAsState(); val online = rememberOnline()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val day = saved?.takeIf { it.storeNo == live.store() }; val rows = remember(day) { NoticeRules.rows(day?.items.orEmpty()) }
    WideWorkbench(side = { SideHint(R.string.fnb_dine_nt_hint, "bell") }, summary = { }) {
        PageColumn(stringResource(R.string.fnb_dine_notices), nav::floor) {
            SegmentedControl(listOf(stringResource(R.string.fnb_dine_nt_open, rows.size), stringResource(R.string.fnb_dine_handled)), tab, { tab = it })
            if (!online) PosNotice(stringResource(R.string.fnb_dine_nt_offline), tone = Tone.Warn, icon = "wifix")
            else if (failure != null) PosNotice(stringResource(if (failure?.kind == FailureKind.Forbidden) R.string.fnb_dine_nt_denied else R.string.fnb_dine_nt_failed), tone = Tone.Warn)
            val s = day?.let { NoticeScene(c, nav, it, online, busy, toErrors) }
            PaneColumn(Modifier.fillMaxSize()) { if (tab == 1) DoneNotices(day) else OpenNotices(s, rows) }
        }
    }
}

@Composable
private fun OpenNotices(s: NoticeScene?, rows: List<List<DineNotice>>) {
    if (s == null || rows.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_nt_none), icon = "bell")
    ListCard(rows) { row, divider ->
        val n = row.first(); val open = s.open(row)
        PosListItem(n.words(), subtitle = NoticeText.sub(row), divider = divider, leading = { IconAvatar(NoticeText.icon(n.kind)) }, onClick = open, trailing = { NoticeAction(s, row, open) })
    }
}

/** 点一行去哪；结帐完成的桌已经没有单，不进桌 */
private fun NoticeScene.open(row: List<DineNotice>): (() -> Unit)? {
    val n = row.first()
    return when (n.kind) {
        NoticeKind.Settled, NoticeKind.Join, NoticeKind.Call -> null
        NoticeKind.Return -> ({ nav.go(DineStep.Returns) })
        NoticeKind.Exception -> toErrors?.let { go -> { c.done(day.storeNo, row); go() } }
        else -> ({ if (n.kind != NoticeKind.Ready && !n.kind.standing) c.done(day.storeNo, row); nav.select(n.tableId) })
    }
}

@Composable
private fun NoticeAction(s: NoticeScene, row: List<DineNotice>, open: (() -> Unit)?) {
    val n = row.first(); val c = s.c; val store = s.day.storeNo; val on = s.online && s.busy == null; val done = { c.done(store, row) }
    val word = when (n.kind) {
        NoticeKind.Ready -> R.string.fnb_dine_nt_served
        NoticeKind.Settled -> R.string.fnb_dine_nt_ok
        NoticeKind.Join -> R.string.fnb_dine_nt_let_in
        NoticeKind.Call -> R.string.fnb_dine_handled
        NoticeKind.Exception -> if (s.toErrors != null) R.string.fnb_dine_nt_go else R.string.fnb_dine_handled
        NoticeKind.Return -> R.string.fnb_dine_see
        else -> R.string.fnb_dine_nt_table
    }
    val go: () -> Unit = when (n.kind) { NoticeKind.Ready -> ({ c.serve(store, row) }); NoticeKind.Join -> ({ c.join(store, n) }); else -> open ?: done }
    if (n.kind == NoticeKind.Join && !rememberAccess().allows(CommonActions.PickupVerify)) return
    val write = n.kind == NoticeKind.Ready || n.kind == NoticeKind.Join
    PosButton(stringResource(word), go, size = PosSize.S, kind = if (write) ButtonKind.Primary else ButtonKind.Secondary, enabled = !write || on, loading = write && s.busy == (if (n.kind == NoticeKind.Ready) n.check else n.key))
}

@Composable
private fun DoneNotices(day: NoticeDay?) {
    val done = remember(day) { day?.items.orEmpty().filter { !it.open }.sortedByDescending { it.doneAt } }
    if (done.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_nt_none_done), icon = "bell")
    val auto = stringResource(R.string.fnb_dine_nt_auto)
    ListCard(done) { n, divider -> PosListItem(listOf(n.words(), n.text).filter { it.isNotBlank() }.joinToString(" · "), subtitle = "${TaiwanTime.hhmm(n.doneAt ?: n.at)} · ${n.doneBy ?: auto}", divider = divider) }
}

@Composable
private fun DineNotice.words(): String {
    val what = stringResource(when (kind) {
        NoticeKind.Ready -> R.string.fnb_dine_nt_ready
        NoticeKind.Settling -> R.string.fnb_dine_st_settling
        NoticeKind.SettleCancelled -> R.string.fnb_dine_nt_settle_off
        NoticeKind.Settled -> R.string.fnb_dine_nt_settled
        NoticeKind.Join -> R.string.fnb_dine_nt_join
        NoticeKind.Short -> R.string.fnb_dine_nt_short
        NoticeKind.Return -> R.string.fnb_dine_nt_return
        NoticeKind.Call -> R.string.fnb_dine_nt_call
        NoticeKind.Exception -> R.string.fnb_dine_nt_exception
    })
    return if (tableId.isBlank()) what else stringResource(R.string.fnb_dine_table_no, tableId) + " " + what
}
