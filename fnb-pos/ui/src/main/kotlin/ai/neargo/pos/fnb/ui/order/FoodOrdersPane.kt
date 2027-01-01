package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.dine.Delivery
import ai.neargo.pos.feature.dine.FoodOrder
import ai.neargo.pos.feature.dine.FoodOrderKind
import ai.neargo.pos.feature.dine.FoodOrderTarget
import ai.neargo.pos.feature.dine.FoodOrders
import ai.neargo.pos.feature.dine.FoodOrdersController
import ai.neargo.pos.feature.dine.FoodOrdersUi
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.Takeout
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.FloorTab
import ai.neargo.pos.fnb.ui.dine.returns.rememberClearedTables
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.biz.dineWord
import ai.neargo.pos.fnb.ui.kit.biz.words
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 餐飲訂單：内用、先付、外带放在一起看，点开看明细，再去各自的页处理 */
@Composable
internal fun FoodOrdersPane(nav: OrderNav, toDine: ToDine) {
    val notify = rememberNotify()
    val c = rememberController { FoodOrdersController(get(), get(), get(), get(), it, notify) }
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val o = load.value
    val open = o?.let { all -> (all.open + all.done).firstOrNull { it.no == nav.picked } }
    val cleared = o?.done?.mapNotNull { it.cleared }.orEmpty(); val tables = rememberClearedTables(cleared)
    val names = cleared.mapNotNull { no -> tables.name(no)?.let { no to it } }.toMap()
    ListDetailPage(
        null, load, { c.reload() }, orderTabs(nav), bar = { FoodHead(c, ui, o) },
        side = open?.let { x -> { FoodSide(x, names, nav, toDine) } }, empty = { OrderHint(R.string.fnb_dine_ord_pick) },
    ) { if (o != null) FoodList(c.shown(o, ui, names), names, ui, o, c) { nav.picked = it.no } }
}

/** 已结帐、清过台的桌单号：清台后桌单上没有桌号，脚手架的标题只剩「已結帳的桌」；还有桌号的、不是桌单的为 null */
private val FoodOrder.cleared: String? get() = (target as? FoodOrderTarget.Paid)?.bill?.takeIf { it.title == title }?.checkNo

/** [names] 从使用纪录补到的桌名，有就写桌名 */
@Composable
private fun FoodOrder.heading(names: Map<String, String>) = names[cleared] ?: dineWord(title)

/** 脚手架照它自己的标题找，补上的桌名它不知道：照桌名找得到的也列，顺序照原来的 */
private fun FoodOrdersController.shown(o: FoodOrders, ui: FoodOrdersUi, names: Map<String, String>): List<FoodOrder> {
    val hit = shown(o, ui); val kw = ui.query.trim()
    if (ui.tab != 1 || kw.isEmpty() || names.isEmpty()) return hit
    fun named(x: FoodOrder) = (ui.kind == null || x.kind == ui.kind) && names[x.cleared]?.contains(kw, true) == true
    return o.done.filter { it in hit || named(it) }
}

@Composable
private fun FoodHead(c: FoodOrdersController, ui: FoodOrdersUi, o: FoodOrders?) {
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
        PosTextField(ui.query, c::query, Modifier.weight(1f), hint = stringResource(R.string.fnb_dine_ord_find), leadingIcon = "search")
        SegmentedControl(listOf(stringResource(R.string.fnb_dine_ord_open, o?.open?.size ?: 0), stringResource(R.string.fnb_dine_ord_done, o?.done?.size ?: 0)), ui.tab, c::tab, Modifier.weight(1f))
    }
    // 外送首版没开，不列
    val kinds = listOf(null, FoodOrderKind.DineIn, FoodOrderKind.Prepaid, FoodOrderKind.Takeout)
    PosChipRow(kinds.map { it.word() }, kinds.indexOf(ui.kind).coerceAtLeast(0), { c.kind(kinds[it]) })
}

@Composable
private fun FoodOrderKind?.word() = stringResource(when (this) {
    null -> PosR.string.word_all
    FoodOrderKind.DineIn -> R.string.fnb_dine_ord_dinein
    FoodOrderKind.Prepaid -> R.string.fnb_dine_ord_prepaid
    FoodOrderKind.Takeout -> R.string.fnb_dine_ord_takeout
    FoodOrderKind.Delivery -> R.string.fnb_dine_ord_delivery
})

@Composable
private fun FoodList(
    list: List<FoodOrder>, names: Map<String, String>, ui: FoodOrdersUi, o: FoodOrders, c: FoodOrdersController,
    onOpen: (FoodOrder) -> Unit,
) {
    // 有一部分读不到时照样列其他的，但要说清楚不完整
    if (o.prepaidFailed || ui.tab == 0 && o.takeoutsFailed || ui.tab == 1 && o.doneFailed)
        PosNotice(stringResource(R.string.fnb_dine_ord_partial), tone = Tone.Warn, actionText = stringResource(PosR.string.pos_retry), onAction = { c.reload() })
    if (list.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_ord_none), icon = "receipt")
    ListCard(list) { x, divider ->
        PosListItem(x.heading(names), subtitle = listOf(x.kind.word(), x.at, x.text).filter { it.isNotBlank() }.joinToString(" · "), divider = divider, onClick = { onOpen(x) },
            trailing = { TrailingAmount(x.amount?.format()?.let { if (x.done) stringResource(R.string.fnb_dine_ord_at_order, it) else it }.orEmpty(), tags = listOf(x.state())) })
    }
}

@Composable
private fun FoodOrder.state() = if (refunded) TagSpec(stringResource(DineR.string.dine_prepaid_refunded), Tone.Bad) else tag.words()

@Composable
private fun FoodSide(x: FoodOrder, names: Map<String, String>, nav: OrderNav, toDine: ToDine) = SidePane({ FoodButtons(x, nav, toDine) }) {
    PosCard {
        PosText(x.heading(names), TextRole.RowTitle)
        KeyValue(stringResource(R.string.fnb_dine_ord_state), "", tag = x.state())
        if (x.no.isNotBlank()) DocumentNumberRow(stringResource(R.string.fnb_dine_ord_no), x.no)
        if (x.at.isNotBlank()) KeyValue(stringResource(R.string.fnb_dine_ord_time), x.at, num = true)
        x.amount?.let { KeyValue(stringResource(if (x.done) R.string.fnb_dine_ord_goods_done else R.string.fnb_dine_ord_goods), it.format(), num = true) }
        if (x.done && x.amount != null) PosText(stringResource(R.string.fnb_dine_ord_goods_note), TextRole.SecondarySub)
    }
    if (x.text.isNotBlank()) PosCard { PosText(x.text, TextRole.Body) }
    else PosNotice(stringResource(R.string.fnb_dine_ord_no_dishes), tone = Tone.Warn)
}

@Composable
private fun FoodButtons(x: FoodOrder, nav: OrderNav, toDine: ToDine) {
    val see = stringResource(R.string.fnb_dine_ord_see)
    when (val t = x.target) {
        is FoodOrderTarget.Table -> PosButton(stringResource(R.string.fnb_dine_ord_table), { toDine.go { select(t.tableId) } }, Modifier.fillMaxWidth())
        is FoodOrderTarget.Prepaid -> PosButton(see, { toDine.go { open(DineStep.Prepaid, t.batchNo) } }, Modifier.fillMaxWidth())
        is FoodOrderTarget.Postpaid -> PosButton(see, { toDine.go { open(DineStep.Postpaid, t.batchNo) } }, Modifier.fillMaxWidth())
        is FoodOrderTarget.Pickup -> PosButton(see, { toDine.go { select(null); tab = FloorTab.TAKEOUT } }, Modifier.fillMaxWidth())
        // 付过钱的内用、先付单，要退就按菜退
        is FoodOrderTarget.Paid -> if (rememberAccess().offers(WorkActions.DineDesk) && !x.refunded)
            PosButton(stringResource(R.string.fnb_dine_ord_return), { nav.go(OrderPage.PaidReturn, t.bill.id) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, icon = "refund")
        is FoodOrderTarget.Delivery -> Unit
    }
}
