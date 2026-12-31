package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.page.PageTabs
import androidx.annotation.StringRes
import androidx.compose.runtime.key
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.fnb.ui.R
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

/** C6–C8 訂單：餐饮订单、收款单、付款后退菜、退款单、异常、没结的帐单。[toDine] 去桌台那边的页；[toPay] 翻到收款 */
@Composable
fun OrdersScreen(nav: OrderNav, toDine: ToDine, toPay: () -> Unit) {
    val refunding = nav.refunding; val asking = nav.asking
    DisposableEffect(nav) { onDispose { nav.left() } }
    BackHandler(enabled = refunding == null && (asking != null || nav.picked != null)) { if (asking != null) nav.back() else nav.picked = null }
    when {
        refunding != null -> key(refunding) { RefundScreen(refunding, nav) }
        asking != null -> key(asking) { RefundQueryScreen(asking.first, asking.second, nav) }
        else -> when (nav.page) {
            OrderPage.Food -> FoodOrdersPane(nav, toDine)
            OrderPage.Store -> StoreOrdersPane(nav)
            OrderPage.PaidReturn -> PaidReturnPane(nav, toDine)
            OrderPage.Refunds -> RefundListPane(nav)
            OrderPage.Exceptions -> ExceptionsPane(nav, toDine)
            OrderPage.Unpaid -> UnpaidPane(nav, toDine, toPay)
        }
    }
}

/** 看得到的几页：处理不了的也能看，没开的不列 */
@Composable
private fun orderPages(): List<OrderPage> {
    val caps = koinInject<DineRepository>().caps; val access = rememberAccess()
    return buildList {
        add(OrderPage.Food); add(OrderPage.Store)
        if (caps.returnReview && access.offers(WorkActions.DineDesk)) add(OrderPage.PaidReturn)
        add(OrderPage.Refunds)
        if (caps.orderException) add(OrderPage.Exceptions)
        if (caps.checkCancel || caps.release) add(OrderPage.Unpaid)
    }
}

@Composable
private fun OrderPage.word() = stringResource(when (this) {
    OrderPage.Food -> R.string.fnb_dine_ord_food
    OrderPage.Store -> R.string.fnb_dine_ord_store
    OrderPage.PaidReturn -> R.string.fnb_dine_ord_return
    OrderPage.Refunds -> PosR.string.olist_entry_refunds
    OrderPage.Exceptions -> R.string.fnb_dine_ord_exceptions
    OrderPage.Unpaid -> R.string.fnb_dine_ord_unpaid
})

/** 订单几页最上面那一排切换 */
@Composable
internal fun orderTabs(nav: OrderNav): PageTabs {
    val pages = orderPages()
    return PageTabs(pages.map { it.word() }, pages.indexOf(nav.page).coerceAtLeast(0)) { nav.go(pages[it]) }
}

/** 右栏还没点开订单时的一句话 */
@Composable
internal fun OrderHint(@StringRes text: Int) = SideHint(text, "receipt")
