package ai.neargo.pos.fnb.ui.dine.kitchen

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.fnb.ui.dine.MissingNotice
import ai.neargo.pos.fnb.ui.dine.canReview
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.compose.foundation.background
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.catalog.CatalogActions
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineChime
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.DineRealtime
import ai.neargo.pos.feature.dine.KitchenAlertRules
import ai.neargo.pos.feature.dine.KitchenAlerts
import ai.neargo.pos.feature.dine.KitchenController
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.KitchenUi
import ai.neargo.pos.feature.dine.LineMark
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.SilentDineChime
import ai.neargo.pos.feature.dine.TicketRef
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.feature.dine.l
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 出品看板这一页要用到的 */
internal class KitchenScene(
    val c: KitchenController, val b: DineBoard, val ui: KitchenUi, val busy: Boolean, val marks: Map<String, LineMark>,
    /** 停做、重做要的权限 */ val canShort: Boolean, val canRemake: Boolean, val ack: (KitchenTicket) -> Unit,
)

/** 厨房：B1 出品看板、B2 待上菜，同一页上面切换 */
@Composable
fun KitchenScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val top = @Composable { SegmentedControl(listOf(stringResource(R.string.fnb_dine_kds), stringResource(R.string.fnb_dine_pass)), tab, { tab = it }, Modifier.width(240.dp)) }
    if (tab == 0) KitchenPane(top) else PassPane(top)
}

/**
 * B1 出品看板：这一站还没做完的单，点得最早的在前。新单、加菜、整张退掉会响一声，30 秒没看再响一次；
 * 整张退掉的要按「知道了」才消失。
 */
@Composable
private fun KitchenPane(top: @Composable () -> Unit) {
    val notify = rememberNotify(); val alerts = koinInject<KitchenAlerts>()
    val c = rememberController { scope -> KitchenController(get(), scope, notify) { st, ids -> alerts.ack(st, ids); scope.launch { alerts.save() } } }
    ReloadOnResume { c.reload() }
    LiveBoard(c::show)
    val ui by c.ui.collectAsState(); val load by c.load.collectAsState(); val busy by c.busy.collectAsState(); val alert by alerts.state.collectAsState()
    val board = rememberCompared(c, alerts, load.value); val list = if (board == null) emptyList() else alert?.tickets(board, ui.station).orEmpty()
    val marks = alert?.marks(ui.station).orEmpty(); val grid = rememberLazyStaggeredGridState()
    KitchenSeen(alerts, ui, list, marks, grid)
    val s = board?.let { KitchenScene(c, it, ui, busy, marks, it.caps.returnReview && canReview(), canRemake(), rememberAck(alerts, ui.station)) }
    Column(Modifier.fillMaxSize().background(Pos.colors.bg).padding(PosDims.gap), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
            top()
            if (board != null && board.stations.isNotEmpty()) Stations(c, alerts, board, ui, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            SoundButton(alerts)
        }
        SoundNotice(alerts)
        Box(Modifier.weight(1f)) {
            LoadPane(if (load.value != null && board == null) Load.Loading else load, { c.reload() }) { if (s != null) KitchenGrid(s, list, grid) }
            NewStrip(list, marks, grid, Modifier.align(Alignment.BottomCenter))
        }
    }
    if (s != null) KitchenSheets(s)
}

/** 比对过的看板才上画面：退单收起过没有、哪张是新的，一次画对 */
@Composable
private fun rememberCompared(c: KitchenController, alerts: KitchenAlerts, read: DineBoard?): DineBoard? {
    val live = koinInject<DineRealtime>(); val ring = rememberRing(alerts)
    var b by remember { mutableStateOf<DineBoard?>(null) }
    LaunchedEffect(read) {
        val now = read ?: return@LaunchedEffect
        val rung = alerts.apply(live.store().orEmpty(), now)
        c.ensureStation(now, alerts.state.value?.local?.station)
        b = now
        if (c.ui.value.station in rung) ring()
        c.loadRemaking()
    }
    return b
}

@Composable
private fun rememberRing(alerts: KitchenAlerts): () -> Unit {
    val koin = getKoin(); val chime = remember { koin.getOrNull<DineChime>() ?: SilentDineChime }; val front = LocalLifecycleOwner.current.lifecycle
    return { if (alerts.state.value?.local?.muted == false && front.currentState.isAtLeast(Lifecycle.State.STARTED)) chime.play() }
}

/** 单子在画面上露出来就算看过；一直没看到的过 30 秒再响一次；「新單」标签过一阵子自己收掉 */
@Composable
private fun KitchenSeen(alerts: KitchenAlerts, ui: KitchenUi, list: List<KitchenTicket>, marks: Map<String, LineMark>, grid: LazyStaggeredGridState) {
    val ring = rememberRing(alerts)
    val unseen = list.filter { KitchenAlertRules.unseen(it, marks) }
    val shown by remember(grid) { derivedStateOf { grid.layoutInfo.visibleItemsInfo.map { it.key } } }
    val open = ui.short != null || ui.trouble != null || ui.remake != null
    val looked = if (open) emptyList() else unseen.filter { it.key in shown }.flatMap { t -> t.lines.map { it.id } }
    LaunchedEffect(ui.station, looked) { if (looked.isNotEmpty()) alerts.seen(ui.station, looked) }
    val since = unseen.flatMap { t -> t.lines.mapNotNull { l -> marks[l.id]?.takeIf { it.seenAt == null }?.at } }.maxOrNull()
    LaunchedEffect(ui.station, since) { if (since != null) { delay(REMIND_MS); ring() } }
    LaunchedEffect(ui.station, marks) {
        val oldest = marks.values.mapNotNull { it.seenAt }.minOrNull() ?: return@LaunchedEffect
        delay((oldest + KitchenAlertRules.TAG_MS - System.currentTimeMillis()).coerceIn(1_000, KitchenAlertRules.TAG_MS)); alerts.expire(ui.station)
    }
}

private const val REMIND_MS = 30_000L
internal val KitchenTicket.key: String get() = lines.first().id

@Composable
private fun canRemake(): Boolean = rememberAccess().let { it.allows(DineActions.ReviewReturns) && it.allows(CatalogActions.MoveStock) }

@Composable
private fun rememberAck(alerts: KitchenAlerts, station: String): (KitchenTicket) -> Unit {
    val scope = rememberCoroutineScope(); val notify = rememberNotify(); val res = LocalContext.current.resources
    return { t ->
        alerts.ack(station, t.lines.map { it.id }); scope.launch { alerts.save() }
        val ref = t.ref
        notify(if (ref is TicketRef.Table) res.getString(DineR.string.dine_kds_acked_table, ref.tableId) else res.getString(DineR.string.dine_kds_acked, t.source))
    }
}

/** 出品站；别的站有没看过的单，右边写几张 */
@Composable
private fun Stations(c: KitchenController, alerts: KitchenAlerts, b: DineBoard, ui: KitchenUi, modifier: Modifier) {
    val scope = rememberCoroutineScope(); val alert by alerts.state.collectAsState()
    SegmentedControl(b.stations, b.stations.indexOf(ui.station).coerceAtLeast(0), { i ->
        c.station(b.stations[i]); alerts.station(b.stations[i]); scope.launch { alerts.save(); c.loadRemaking() }
    }, modifier, counts = b.stations.map { if (it == ui.station) 0 else alert?.unseen(b, it) ?: 0 })
}

@Composable
private fun KitchenGrid(s: KitchenScene, list: List<KitchenTicket>, grid: LazyStaggeredGridState) {
    val broken = s.b.missing.any { it == DinePart.Stations || it == DinePart.Menu }
    if (broken) return Column { MissingNotice(s.b, DinePart.Stations); MissingNotice(s.b, DinePart.Menu) }
    if (list.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_kds_none), icon = "list")
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(250.dp), Modifier.fillMaxSize(), grid, contentPadding = PaddingValues(bottom = 72.dp),
        horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalItemSpacing = PosDims.gap,
    ) { items(list, key = { it.key }) { KitchenCard(s, it) } }
}
