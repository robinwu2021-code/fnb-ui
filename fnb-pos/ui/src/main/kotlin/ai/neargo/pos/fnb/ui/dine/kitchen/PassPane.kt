package ai.neargo.pos.fnb.ui.dine.kitchen

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.fnb.ui.dine.floor.tableTitle
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.compose.foundation.background
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.PassController
import ai.neargo.pos.feature.dine.PassItem
import ai.neargo.pos.feature.dine.PassUi
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.feature.printer.line
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

/** B2 待上菜：全店做好、还没端上桌的菜。依桌一张卡一张桌；依時間点得最早的在前 */
@Composable
internal fun PassPane(top: @Composable () -> Unit) {
    val notify = rememberNotify()
    val c = rememberController { PassController(get(), it, notify) }
    ReloadOnResume { c.reload() }
    LiveBoard(c::show)
    val ui by c.ui.collectAsState(); val load by c.load.collectAsState(); val busy by c.busy.collectAsState()
    val b = load.value; val lock = rememberTaskLock(); val n = b?.let { c.picked(it, ui).size } ?: 0
    Column(Modifier.fillMaxSize().background(Pos.colors.bg).padding(PosDims.gap), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
            top()
            SegmentedControl(listOf(stringResource(R.string.fnb_dine_pass_table), stringResource(R.string.fnb_dine_pass_time)), if (ui.byTime) 1 else 0, { c.byTime(it == 1) }, Modifier.width(240.dp))
            Spacer(Modifier.weight(1f))
            PosButton(stringResource(R.string.fnb_dine_serve_n, n), c::serve, enabled = n > 0 && lock == null, loading = busy)
        }
        LockNotice(lock)
        Box(Modifier.weight(1f)) { LoadPane(load, { c.reload() }) { if (b != null) PassBody(c, b, ui) } }
    }
}

@Composable
private fun PassBody(c: PassController, b: DineBoard, ui: PassUi) = Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
    if ((b.orders.values + b.paidOrders.values).any { it.linesMissing }) PosNotice(stringResource(R.string.fnb_dine_pass_partly), tone = Tone.Warn)
    // 先付单照整张单上菜，不在这一页勾；不说一声会以为没有菜要上
    if (b.prepaid.isNotEmpty()) PosNotice(stringResource(R.string.fnb_dine_pass_prepaid), icon = "info")
    val items = c.items(b); val left = items.count { it.line.id in ui.failed }
    if (left > 0) PosNotice(stringResource(R.string.fnb_dine_pass_left, left), tone = Tone.Bad)
    if (items.isEmpty()) return@Column EmptyState(stringResource(R.string.fnb_dine_pass_none), icon = "check")
    if (ui.byTime) return@Column PaneColumn(Modifier.fillMaxSize()) {
        ListCard(items) { x, divider -> PassRow(b, x, ui, divider, true) { c.toggle(x.line.id) } }
    }
    LazyVerticalStaggeredGrid(StaggeredGridCells.Adaptive(300.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalItemSpacing = PosDims.gap) {
        items(c.groups(b), key = { it.first }) { (id, list) -> PassTable(c, b, ui, id, list) }
    }
}

@Composable
private fun PassTable(c: PassController, b: DineBoard, ui: PassUi, id: String, list: List<PassItem>) = PosCard(padding = CardPadding.List) {
    val ids = list.map { it.line.id }; val all = ui.picked.containsAll(ids)
    PosListItem("${tableTitle(id, b.seated(id))} · ${list.size}", icon = "grid", trailing = {
        PosButton(stringResource(if (all) R.string.fnb_dine_pick_none else R.string.fnb_dine_pick_all), { c.toggleAll(ids) }, size = PosSize.S, kind = ButtonKind.Secondary)
    })
    list.forEachIndexed { i, x -> PassRow(b, x, ui, i < list.lastIndex, false) { c.toggle(x.line.id) } }
}

@Composable
private fun PassRow(b: DineBoard, x: PassItem, ui: PassUi, divider: Boolean, showTable: Boolean, onClick: () -> Unit) {
    val fail = ui.failed[x.line.id]
    PosListItem(
        "${DineFloorRules.lineName(b.menu, x.line)} ×${x.line.pick.qty}", hint = fail, hintTone = if (fail != null) Tone.Bad else null, divider = divider, onClick = onClick,
        subtitle = listOfNotNull(
            if (showTable) tableTitle(x.tableId, b.seated(x.tableId)) else null, x.minutes?.let { stringResource(R.string.fnb_dine_pass_min, it) }, DineRules.optionText(b.menu, x.line.pick).ifBlank { null },
        ).joinToString(" · ").ifBlank { null },
        trailing = { TrailingCheck(x.line.id in ui.picked) },
    )
}

/** 上菜现在不能做的原因：断线，或没有出品权限 */
@Composable
internal fun rememberTaskLock(): String? = when {
    !rememberOnline() -> stringResource(R.string.fnb_dine_task_offline)
    !rememberAccess().allows(CommonActions.PickupReceive) -> stringResource(R.string.fnb_dine_task_denied)
    else -> null
}
