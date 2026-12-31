package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import androidx.compose.runtime.key
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.dine.of
import ai.neargo.pos.feature.orders.Order
import ai.neargo.pos.feature.orders.OrdersController
import ai.neargo.pos.feature.orders.OrdersLoad
import ai.neargo.pos.feature.orders.OrdersUi
import ai.neargo.pos.feature.orders.PayEntryGroup
import ai.neargo.pos.feature.orders.PayState
import ai.neargo.pos.feature.orders.StoreRefundState
import ai.neargo.pos.feature.orders.headline
import ai.neargo.pos.feature.orders.methodRes
import ai.neargo.pos.feature.orders.res
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.feature.printer.tone
import ai.neargo.pos.feature.shift.net
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.first

/** 收款單：门店收过钱、等付款的单，点开看明细、补印、退款。只输金额收的单在「快捷支付」那一页 */
@Composable
internal fun StoreOrdersPane(nav: OrderNav) {
    val c = rememberController { OrdersController(get(), it) }
    val pay = rememberAccess().allows(CommonActions.ViewPayments)
    ReloadOnResume { c.load() }
    LaunchedEffect(nav.quick) { c.quick(nav.quick) }
    val ui by c.ui.collectAsState(); val picked = nav.picked
    ListDetailPage(
        null, ui.load.asLoad(), { c.load() }, orderTabs(nav), bar = { StoreOrderBar(nav, ui, c, pay) },
        side = picked?.let { no -> { key(no) { StoreOrderSide(no, nav) { c.load() } } } },
        empty = { OrderHint(R.string.fnb_dine_ord_pick) },
    ) { StoreOrderList(ui, c, picked) { nav.picked = it } }
}

/** 收款单还是快捷支付、搜寻、按付款方式筛 */
@Composable
private fun StoreOrderBar(nav: OrderNav, ui: OrdersUi, c: OrdersController, pay: Boolean) {
    val kinds = listOf(stringResource(PosR.string.olist_tab_store), stringResource(PosR.string.olist_tab_quick))
    SegmentedControl(kinds, if (nav.quick) 1 else 0, { nav.quick(it == 1) })
    val find = stringResource(PosR.string.olist_search_hint)
    PosTextField(ui.filter.text, c::text, Modifier.fillMaxWidth(), hint = find, leadingIcon = "search")
    if (!pay) return
    val chips = ui.chips().filter { it.first != PayEntryGroup.Card }
    val words = chips.map { (g, _) -> stringResource(g?.res ?: PosR.string.word_all) }
    PosChipRow(words, chips.indexOfFirst { it.first == ui.entry }.coerceAtLeast(0), { c.entry(chips[it].first) })
}

private fun OrdersLoad.asLoad(): Load<List<Order>> = when (this) {
    OrdersLoad.Loading -> Load.Loading
    is OrdersLoad.Failed -> Load.Failed(failure)
    is OrdersLoad.Ready -> Load.Ready(orders)
}

@Composable
private fun StoreOrderList(ui: OrdersUi, c: OrdersController, picked: String?, onOpen: (String) -> Unit) {
    if (!rememberOnline()) PosNotice(stringResource(PosR.string.olist_offline), tone = Tone.Warn, icon = "wifix")
    ui.totals?.let { t ->
        PosText(if (t.returned.isZero) stringResource(PosR.string.olist_total, t.collected.format()) else stringResource(PosR.string.olist_total_net, t.collected.format(), t.returned.format(), t.net.format()), TextRole.Caption)
    }
    if (ui.incomplete) PosNotice(stringResource(PosR.string.olist_incomplete), tone = Tone.Warn, icon = "alert", actionText = stringResource(PosR.string.pos_retry), onAction = { c.load() })
    if (ui.groups.isEmpty()) return EmptyState(ui.emptyMessage, icon = "list")
    ui.groups.forEach { (day, list) ->
        GroupTitle(dayWord(day))
        ListCard(list) { o, divider -> StoreOrderRow(o, divider) { onOpen(o.no) } }
    }
}

/** 清单按日分组，组名在资料里是繁体 */
@Composable
private fun dayWord(day: String): String = when (day) { "今天" -> stringResource(PosR.string.word_day_today); "昨天" -> stringResource(PosR.string.word_day_yesterday); else -> day }

@Composable
private fun StoreOrderRow(o: Order, divider: Boolean, onClick: () -> Unit) {
    val tags = buildList {
        if (o.payState != PayState.Paid) add(TagSpec(stringResource(o.payState.res), o.payState.tone))
        StoreRefundState.of(o)?.takeIf { it.open }?.let { add(refundTag(it, false)) }
        if (o.pendingSync) add(TagSpec(stringResource(PosR.string.olist_tag_sync), Tone.Warn))
    }
    PosListItem(o.headline, subtitle = "#${o.short} · ${TaiwanTime.hhmm(o.atMs)} · ${stringResource(o.methodRes)}", icon = o.payEntries.firstOrNull()?.group?.icon ?: "receipt",
        divider = divider, onClick = onClick, trailing = { TrailingAmount(o.total.format(), tags = tags) })
}
