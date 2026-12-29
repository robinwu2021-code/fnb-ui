package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.OrderLog
import ai.neargo.pos.feature.sale.QrTie
import ai.neargo.pos.feature.sale.ShownQr
import ai.neargo.pos.feature.sale.ShownQrs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 没查清就离开的收款码，各是哪一笔的。查和存都在脚手架的 [ShownQrs]；它靠购物车的行号认是不是同一单，
 * 平板每一笔的行号都从头编，会认错，所以手输金额的用帐单本身来认，餐饮的认门店订单。
 */
class LeftCodes(val book: ShownQrs, private val orders: OrderLog, private val scope: CoroutineScope) {
    private class Kept(val bill: Bill, val cart: CartStore)

    private val kept = ConcurrentHashMap<String, Kept>()

    /** 记下 [c] 的码。之后查到已付叫 [onPaid]；第二个参数：提醒条还在不在（分开付的一份，脚手架查到就收起） */
    fun keep(c: QrCollect, id: String, onPaid: (String, Boolean) -> Unit) {
        kept[id] = Kept(c.bill, c.cart)
        scope.launch {
            var waited = 0L
            while (orders.find(id) == null) {
                if (waited > SETTLE_MS && !listed(id)) return@launch
                delay(TICK_MS); waited += TICK_MS
            }
            onPaid(id, listed(id))
        }
    }

    private fun listed(id: String) = book.left.value.any { it.id == id }

    /** [all] 里收的就是 [bill] 的那张；已付的优先 */
    fun mine(bill: Bill, all: List<ShownQr>): ShownQr? {
        val cart = bill.storeOrderNo?.let { bill.ownCart().state.value }
        return all.filter { kept[it.id]?.bill === bill || cart != null && book.tie(it, cart) == QrTie.Same }.let { l -> l.firstOrNull { it.paid } ?: l.firstOrNull() }
    }

    /** 店员按「完成」。回单号；已经不是同一笔回 null */
    suspend fun finish(q: ShownQr, bill: Bill): String? =
        book.finish(q, kept[q.id]?.takeIf { it.bill === bill }?.cart ?: bill.ownCart(), bill.staffName)?.also { kept.remove(it) }

    private companion object { const val TICK_MS = 500L; const val SETTLE_MS = 30_000L }
}
