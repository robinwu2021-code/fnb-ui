package ai.neargo.pos.fnb.ui.dine.floor

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.DineReopened
import ai.neargo.pos.feature.dine.DineTable
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.PrepaidFloorController
import ai.neargo.pos.feature.dine.PrepaidFloorUi
import ai.neargo.pos.feature.dine.PrepaidTaps
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.feature.dine.TablesController
import ai.neargo.pos.feature.dine.TablesUi
import ai.neargo.pos.core.common.value
import ai.neargo.pos.core.ui.planWriteLock
import ai.neargo.pos.core.common.Feature
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.biz.TableCard
import ai.neargo.pos.fnb.ui.dine.DineLinks
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.FloorTab
import ai.neargo.pos.fnb.ui.kit.biz.MissingNotice
import ai.neargo.pos.fnb.ui.dine.guarded
import ai.neargo.pos.fnb.ui.dine.menu.PrepaidMenu
import ai.neargo.pos.fnb.ui.dine.takeout.PrepaidPane
import ai.neargo.pos.fnb.ui.dine.takeout.TakeoutPane
import ai.neargo.pos.fnb.ui.kit.biz.word
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberStaffName
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject

/** A1 桌台：左边一格一张桌，右边是选中那张桌的桌单。外带、先付单在同一页切换 */
@Composable
internal fun FloorScreen(nav: DineNav, links: DineLinks) {
    val notify = rememberNotify(); val staff = rememberStaffName()
    val c = rememberController { TablesController(get(), it, notify, staff) }.guarded()
    val pre = rememberController { PrepaidFloorController(get(), it) }
    val prepaid by pre.state.collectAsState()
    val load by c.load.collectAsState()
    ReloadOnResume { c.reload(); pre.refresh() }
    LiveBoard { c.show(it); pre.refresh() }
    // 先付用餐中的桌没有桌单，看板不一定标得出来
    val b = load.value?.let { x -> if (prepaid.dining.isEmpty()) x else x.copy(prepaid = x.prepaid + prepaid.dining) }
    // 点空桌、右边的按钮、预订的「現場客人」都要走这里：先付门店不开桌，直接去先付点菜
    val taps = PrepaidTaps(prepaid.mode, { nav.go(DineStep.PrepaidMenu, it) }, { t -> prepaid.bills.firstOrNull { it.tableId == t }?.let { nav.open(DineStep.Prepaid, it.batchNo) } ?: nav.select(t) })
    val side = @Composable {
        when (nav.tab) {
            FloorTab.TABLES -> if (b != null) FloorSide(nav, c, b, links, taps) else SideHint(R.string.fnb_dine_pick_table, "grid")
            FloorTab.TAKEOUT -> SideHint(R.string.fnb_dine_to_hint, "receipt")
            else -> SideHint(R.string.fnb_dine_ord_pick, "receipt")
        }
    }
    WideWorkbench(side = side, summary = { if (nav.table != null) side() }) {
        LoadPane(load, { c.reload() }) {
            if (b != null) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
                FloorTabs(nav, b, prepaid)
                when (nav.tab) {
                    FloorTab.TAKEOUT -> TakeoutPane(nav, c, b)
                    FloorTab.PREPAID -> PrepaidPane(nav, prepaid, pre::refresh)
                    else -> TablesPane(nav, c, b, prepaid, taps)
                }
            }
        }
    }
    if (b != null) FloorSheets(nav, c, b, taps)
}

@Composable
private fun FloorTabs(nav: DineNav, b: DineBoard, prepaid: PrepaidFloorUi) {
    val names = listOf(stringResource(R.string.fnb_dine_tables), stringResource(R.string.fnb_dine_takeout_n, b.openTakeouts.size)) +
        if (prepaid.shown || nav.tab == FloorTab.PREPAID) listOf(stringResource(R.string.fnb_dine_prepaid_n, prepaid.bills.size)) else emptyList()
    val seated = b.tables.mapNotNull { t -> b.seated(t.id)?.let { t.id to it } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
        SegmentedControl(names, nav.tab.coerceAtMost(names.lastIndex), { nav.tab = it }, Modifier.weight(1f))
        PosText(stringResource(R.string.fnb_dine_in_use, seated.size, b.tables.size, seated.filter { (id, o) -> o.main(id) == id }.sumOf { it.second.people }), TextRole.SecondarySub, maxLines = 1)
        WorkButton(nav, b)
    }
}

@Composable
private fun TablesPane(nav: DineNav, c: TablesController, b: DineBoard, prepaid: PrepaidFloorUi, taps: PrepaidTaps) {
    val ui by c.ui.collectAsState()
    FloorNotices(c, b)
    if (b.tables.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_tables_none), icon = "grid")
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
        PosTextField(ui.keyword, c::keyword, Modifier.width(220.dp), hint = stringResource(R.string.fnb_dine_find_table), leadingIcon = "search")
        if (ui.keyword.isBlank() && b.areas.size > 1) SegmentedControl(b.areas, b.areas.indexOf(b.areaOr(ui.area)).coerceAtLeast(0), { c.area(b.areas[it]) }, Modifier.weight(1f))
    }
    StateFilters(c, b, ui, prepaid.shown || b.prepaid.isNotEmpty())
    val shown = c.shown(b, ui)
    if (shown.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_no_table), icon = "grid")
    val checkout = koinInject<DineCheckout>(); val offline by checkout.offline.collectAsState()
    val reopened by koinInject<DineReopened>().tables.collectAsState()
    LazyVerticalGrid(GridCells.Adaptive(136.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
        items(shown, key = DineTable::id) { t ->
            val tile = androidx.compose.runtime.remember(b, t, offline, reopened) { c.tile(b, t).let { it.copy(reopened = t.id in reopened && !it.pendingSync) } }
            TableCard(tile, t.id == nav.table) {
                nav.select(t.id)
                // 空桌、待清台、已预订要先问一句；用餐中的右边直接看
                c.tap(t, b, taps) { }
            }
        }
    }
}

@Composable
private fun StateFilters(c: TablesController, b: DineBoard, ui: TablesUi, withPrepaid: Boolean) {
    val pool = c.pool(b, ui)
    val states = listOf<TableState?>(null) + TableState.entries.filter { it != TableState.Prepaid || withPrepaid }
    PosChipRow(states.map { s -> "${s?.word() ?: stringResource(R.string.fnb_dine_all)} ${pool.count { s == null || b.state(it) == s }}" }, states.indexOf(ui.filter), { c.filter(states[it]) })
}

@Composable
private fun FloorNotices(c: TablesController, b: DineBoard) {
    LockNotice(planWriteLock(Feature.FNB_TABLES))
    MissingNotice(b, DinePart.Reservations)
    val reopen = koinInject<DineReopened>(); val tables by reopen.tables.collectAsState()
    LaunchedEffect(b) { reopen.seen(b) }
    if (tables.isNotEmpty()) PosNotice(stringResource(R.string.fnb_dine_reopened, tables.keys.joinToString("、")), tone = Tone.Warn, icon = "back", actionText = stringResource(PosR.string.pos_got_it), onAction = reopen::dismiss)
}
