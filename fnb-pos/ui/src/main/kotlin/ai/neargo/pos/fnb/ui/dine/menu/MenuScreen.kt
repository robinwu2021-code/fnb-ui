package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.SearchField
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.DineRounds
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.DishPick
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.dine.MenuPickController
import ai.neargo.pos.core.common.value
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.canCollect
import ai.neargo.pos.fnb.ui.dine.guarded
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.PageColumn
import ai.neargo.pos.fnb.ui.kit.biz.MissingNotice
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject

/**
 * 点好之后按哪颗。桌上加菜是送厨，外带是收款；先付店、后付外带换成自己的（[go]）。
 * [lock] 现在不能按的原因；[top] 已选上面、[tail] 已选下面多放的东西。
 */
internal class MenuSubmit(
    val title: String, val label: @Composable (Money, List<DishPick>) -> String, val lock: String?, val busy: Boolean, val plain: Boolean = false,
    /** 正在下单：这时离开就不留已选，免得又下一次 */ val placing: Boolean = false,
    val top: (@Composable () -> Unit)? = null, val tail: (@Composable (List<DishPick>) -> Unit)? = null, val go: (List<DishPick>, note: String) -> Unit,
)

/** A4 点菜：左边菜单，右边已选和桌上的菜。[tableId] 为 null 是外带 */
@Composable
internal fun MenuScreen(nav: DineNav, tableId: String?, submit: MenuSubmit? = null, onCharge: (DineCharge) -> Unit, onPrepaid: () -> Unit = {}) {
    val pay by rememberUpdatedState(canCollect()); val drafts = koinInject<MenuDrafts>()
    val placing by rememberUpdatedState(submit?.placing == true)
    DisposableEffect(tableId) { onDispose { if (placing) drafts.forget(tableId) } }
    val draft = rememberMenuDraft(tableId, submit?.plain == true) { pay }; val c = draft.c.guarded()
    ReloadOnResume(tableId) { draft.reload() }
    LiveBoard(draft::show)
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState()
    val b = load.value?.let(c::shown)
    val checking by draft.checking.collectAsState()
    LaunchedEffect(b != null) { b?.let(c::ensureCategory) }
    // 留着的那一份再打开时，原来的分类可能已经没有了
    LaunchedEffect(draft, checking) {
        if (!checking) c.board?.categories?.let { if (it.isNotEmpty() && ui.category !in it) c.category(it.first()) }
    }
    val prepay = submit == null && tableId != null && b?.orders?.get(tableId)?.prepay == true
    LaunchedEffect(prepay) { if (prepay) onPrepaid() }
    val s = b?.let { PickScene(nav, draft, it, ui, busy || submit?.busy == true, submit, pay, checking && rememberOnline()) }
    val back = { if (draft.open) nav.select(tableId) }
    val send = { s?.let { x -> submit?.go?.invoke(ui.picks, ui.note.trim()) ?: x.c.send(back, onCharge) }; Unit }
    WideWorkbench(side = { if (s != null) PickSide(s, send) }, summary = { if (s != null) PickSummary(s, send) }) {
        // 读不到时右边的「返回」还没出来，要另外给一颗
        if (load is Load.Failed) PageColumn(submit?.title ?: stringResource(R.string.fnb_dine_menu), { leaveMenu(nav, tableId) }) { LoadPane(load, { c.reload() }) { } }
        else LoadPane(load, { c.reload() }) { if (s != null) MenuPane(s) }
    }
    if (s != null) PickSheets(s)
}

/** 不点了：桌上加菜回那张桌，外带回清单 */
internal fun leaveMenu(nav: DineNav, tableId: String?) = if (tableId == null) nav.floor() else nav.select(tableId)

/** 点菜页几块一起用的 */
internal class PickScene(
    val nav: DineNav, val draft: MenuDraft, val b: DineBoard, val ui: ai.neargo.pos.feature.dine.PickUi,
    val busy: Boolean, val submit: MenuSubmit?, val canPay: Boolean,
    /** 上次留下来的菜，还没确认桌上是同一组客人 */ val checking: Boolean,
) {
    val c get() = draft.c
    val table get() = c.tableId
    val order get() = table?.let { b.orders[it] }
    /** 能排先上后上的轮次；不能排的为 null */
    val rounds get() = if (submit == null && DineRounds.usable(b, table)) DineRounds.open(order) else null
}

@Composable
private fun MenuPane(s: PickScene) = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
    val c = s.c; val b = s.b; val ui = s.ui
    SearchField(ui.keyword, c::keyword, hint = stringResource(R.string.fnb_dine_find_dish))
    if (ui.keyword.isBlank()) PosChipRow(b.categories, b.categories.indexOf(ui.category), { c.category(b.categories[it]) })
    MissingNotice(b, DinePart.Menu)
    if (DinePart.SoldOut in b.missing) PosNotice(stringResource(R.string.fnb_dine_soldout_missing), tone = Tone.Warn)
    val menu = b.menu.filter { it.id !in s.draft.gone }; val list = DineRules.menuList(menu, ui.category, ui.keyword)
    if (list.isEmpty()) return@Column NoDish(menu.all { it.off }, DinePart.Menu in b.missing, ui.keyword.isNotBlank())
    val count = ui.picks.groupBy { it.dishId }.mapValues { (_, l) -> l.sumOf { it.qty } }
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
        items(list, key = Dish::id) { d -> DishCard(d, count[d.id] ?: 0, c.takeoutBars(d)) { c.pick(d) } }
    }
}

/** 没有菜单、搜不到、这一类没菜是三回事。没有菜单的原因平板分不出来，只说在哪里设；没读到的上面已经说了 */
@Composable
private fun NoDish(empty: Boolean, unread: Boolean, searching: Boolean) = when {
    unread -> Unit
    empty -> EmptyState(stringResource(R.string.fnb_dine_menu_empty), icon = "note")
    searching -> EmptyState(stringResource(R.string.fnb_dine_no_match), icon = "search")
    else -> EmptyState(stringResource(R.string.fnb_dine_cat_empty), icon = "note")
}

/** 只是外带不能点（内用可以）；没库存、选项读不全的两边都不能点 */
private fun MenuPickController.takeoutBars(d: Dish) = d.counterOnly && board?.dish(d.id)?.counterOnly == false
