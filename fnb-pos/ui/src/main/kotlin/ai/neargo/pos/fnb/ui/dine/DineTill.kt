package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.feature.auth.staff.StaffMember
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.OrderLog
import ai.neargo.pos.fnb.ui.sale.Bill
import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.sale.waitsFor
import ai.neargo.pos.glue.dinePaid
import ai.neargo.pos.glue.dropDineCharge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * 餐饮帐单和收款台之间的交接，全应用一份：帐单交给收款台、收到钱写回餐饮、别处取消了的单从收款台拿掉。
 * 写回放在收到钱的那一刻做，不等店员打开成功页：登出、切走页面都不会漏。
 */
class DineTill(private val desk: CheckoutDesk, private val checkout: DineCheckout, private val cart: CartStore, private val orders: OrderLog, private val network: NetworkStatus, private val scope: CoroutineScope, private val store: () -> String?) {
    private val said = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** 写回的结果，给店员看 */
    val messages: SharedFlow<String> = said.asSharedFlow()

    init {
        desk.onDinePaid = ::paid
        scope.launch { checkout.dropped.collect { no -> desk.dropped(no); if (!desk.holding) dropDineCharge(cart, no) } }
    }

    /** 去收 [c]：在线先请后端结帐，好了才进收款台。[blocked] 印表机不可用；[held] 收款台还在等别的一笔；[onReady] 可以翻到收款页了 */
    fun collect(c: DineCharge, staff: StaffMember, notify: (String) -> Unit, blocked: () -> Unit, held: () -> Unit, onReady: () -> Unit) {
        desk.enter(staff.id, staff.name)
        // 收款台还在等一笔：就是这一笔就翻回去看结果，不是就先说，不然按了没有反应
        if (desk.holding) return if (desk.ui.value.step.waitsFor(c)) onReady() else held()
        val from = store()
        scope.launch {
            // 备好时已经换店了就不接：那张帐还在原来那家店，换回去再收
            checkout.begin(c, network.online.value, notify) { ready -> if (store() == from) scope.launch { if (desk.take(ready, blocked)) onReady() } }
        }
    }

    /** 待收的还是这一笔才写回；已经换成下一桌的，那一笔由服务端照门店订单自己结清 */
    private fun paid(bill: Bill, orderNo: String) {
        if (checkout.pending.value === bill.dine) dinePaid(checkout, orders, orderNo) { said.tryEmit(it) }
    }
}
