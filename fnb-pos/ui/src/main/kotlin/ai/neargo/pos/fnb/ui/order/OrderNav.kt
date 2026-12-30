package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.feature.dine.l
import ai.neargo.pos.fnb.ui.dine.DineNav
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first

/** 「訂單」里的几页 */
enum class OrderPage { Food, Store, PaidReturn, Refunds, Exceptions, Unpaid }

/** 现在看哪一页、点开了哪一张、正在退哪一张；转屏、去收款再回来都还在 */
@Stable
class OrderNav(page: OrderPage = OrderPage.Food) {
    var page by mutableStateOf(page); private set
    /** 点开的那一张：餐饮单、收款单的单号，付款后退菜的批次号 */
    var picked by mutableStateOf<String?>(null)
    /** 正在退这张收款单 */
    var refunding by mutableStateOf<String?>(null); private set
    /** 查这张单的退款结果；第二个是退款单号，结果不明时没有 */
    var asking by mutableStateOf<Pair<String, String?>?>(null); private set

    /** 正在退、正在查的那一笔已经有结果：离开再回来直接看那张订单，不再停在旧的退款页 */
    private var settled by mutableStateOf<String?>(null)
    fun settled(no: String) { settled = no }
    /** 离开「訂單」时 */
    fun left() { settled?.let { go(OrderPage.Store, it) } }

    /** 收款單看的是「快捷支付」（只输金额收的） */
    var quick by mutableStateOf(false); private set

    fun quick(on: Boolean) { if (quick != on) { quick = on; picked = null } }
    fun go(to: OrderPage, no: String? = null) { page = to; picked = no; refunding = null; asking = null; settled = null }
    fun refund(no: String) { asking = null; refunding = no; settled = null }
    fun ask(no: String, refundNo: String? = null) { refunding = null; asking = no to refundNo; settled = null }
    fun back() { refunding = null; asking = null; settled = null }

    companion object {
        val Saver = listSaver<OrderNav, String?>({ val done = it.settled; val quick = "1".takeIf { _ -> it.quick }
            if (done != null) listOf(OrderPage.Store.name, done, null, null, null, quick) else listOf(it.page.name, it.picked, it.refunding, it.asking?.first, it.asking?.second, quick) }) { l ->
            OrderNav(OrderPage.valueOf(l[0]!!)).also { n -> n.picked = l[1]; n.refunding = l[2]; n.asking = l[3]?.let { it to l[4] }; n.quick = l[5] != null }
        }
    }
}

@Composable
fun rememberOrderNav(): OrderNav = rememberSaveable(saver = OrderNav.Saver) { OrderNav() }

/** 从订单、日结去餐饮的某一页 */
fun interface ToDine { fun go(move: DineNav.() -> Unit) }
