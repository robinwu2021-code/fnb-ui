package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SideHint
import androidx.compose.runtime.key
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.fnb.ui.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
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

/** 上面一排切换，左边清单，右边点开的那一张；[head] 是搜寻和筛选，不跟着清单捲 */
@Composable
internal fun OrderFrame(nav: OrderNav, load: Load<*>, retry: () -> Unit, side: (@Composable () -> Unit)?, hint: Int, head: @Composable ColumnScope.() -> Unit = {}, list: @Composable ColumnScope.() -> Unit) {
    val pages = orderPages()
    WideWorkbench(side = { if (side != null) side() else SideHint(hint, "receipt") }, summary = { side?.invoke() }) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
            SegmentedControl(pages.map { it.word() }, pages.indexOf(nav.page).coerceAtLeast(0), { nav.go(pages[it]) })
            head()
            LoadPane(load, retry) { PaneColumn(Modifier.fillMaxSize(), list) }
        }
    }
}
