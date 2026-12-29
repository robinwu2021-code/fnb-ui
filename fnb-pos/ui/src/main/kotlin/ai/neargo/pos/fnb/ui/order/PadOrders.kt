package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.outcomeUnknown
import ai.neargo.pos.core.designsystem.PosStrings
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.orders.OrderRepository
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.RefundLine
import ai.neargo.pos.feature.orders.RefundRequest
import ai.neargo.pos.feature.orders.RefundResult
import ai.neargo.pos.feature.orders.StoreRefund
import ai.neargo.pos.feature.orders.StoreRefundPreview
import ai.neargo.pos.fnb.ui.R
import java.util.concurrent.ConcurrentHashMap

/**
 * 包在脚手架的订单接口外面，退款规则不改，只多守一件事：上一笔退款还不知道结果时，不会变成两笔。
 * 送出前先记下请求键，有了结果才拿掉；没有结果的，再送一定用原来的键，内容不同就不送。
 */
class PadOrders(private val api: OrderRepository, private val memo: RefundMemo, private val pendings: PendingRefunds, private val stores: StoreScope) : OrderRepository by api {
    private val store get() = stores.storeNo.orEmpty()
    /** 最近一次预览的金额：按商品退时，送出去的内容里没有金额 */
    private val seen = ConcurrentHashMap<String, Money>()

    suspend fun unsure(orderNo: String): UnsureRefund? = memo.find(store, orderNo)

    /** 「待确认」清单换成这家店的：脚手架那份不分门店，重开应用就空了 */
    suspend fun restore() {
        val mine = memo.of(store)
        pendings.items.value.filter { p -> mine.none { it.orderNo == p.orderNo } }.forEach { pendings.remove(it.orderNo) }
        mine.filter { pendings.find(it.orderNo)?.key != it.key }.forEach { pendings.add(it.pending()) }
    }

    /** 查到结果了，或确定没有退出去 */
    suspend fun settled(orderNo: String) { memo.settled(store, orderNo); pendings.remove(orderNo) }

    override suspend fun previewStoreRefund(storeOrderNo: String, amount: Money?, lines: List<RefundLine>): AppResult<StoreRefundPreview> =
        api.previewStoreRefund(storeOrderNo, amount, lines).also { r -> if (r is AppResult.Ok) seen[storeOrderNo] = Money(r.value.legs.sumOf { it.amount.yuan }) }

    override suspend fun refundStoreOrder(storeOrderNo: String, amount: Money?, reason: String, requestKey: String, lines: List<RefundLine>): AppResult<StoreRefund> {
        val at = store; val old = memo.find(at, storeOrderNo)
        if (old != null && (old.asked != amount?.yuan || old.reason != reason || old.lines != lines)) return AppResult.Err(blocked())
        val x = old ?: UnsureRefund(at, storeOrderNo, requestKey, (amount ?: seen[storeOrderNo] ?: Money.ZERO).yuan, amount?.yuan, reason, System.currentTimeMillis(), lines)
        memo.put(x)
        val r = api.refundStoreOrder(storeOrderNo, amount, reason, x.key, lines)
        if (r is AppResult.Ok || r is AppResult.Err && r.failure.settles(again = old != null)) memo.settled(at, storeOrderNo)
        return r
    }

    /** 照原样再送一次：上次已经退了就回那一笔，没收到才会退 */
    suspend fun resend(x: UnsureRefund): AppResult<StoreRefund> = refundStoreOrder(x.orderNo, x.asked?.let(::Money), x.reason, x.key, x.lines)

    override suspend fun refund(no: String, req: RefundRequest, idempotencyKey: String): AppResult<RefundResult> {
        val at = store; val old = memo.find(at, no)
        if (old != null && old.key != idempotencyKey) return AppResult.Err(blocked())
        val x = old ?: UnsureRefund(at, no, idempotencyKey, req.amount.yuan, req.amount.yuan, req.reason, System.currentTimeMillis(), how = if (no.startsWith("OFR")) "退現金" else "原路退回")
        memo.put(x)
        val r = api.refund(no, req, idempotencyKey)
        when {
            r is AppResult.Ok -> when (val v = r.value) { is RefundResult.Done -> memo.settled(at, no); is RefundResult.Pending -> memo.put(x.copy(refundNo = v.refundNo)); RefundResult.Unknown -> Unit }
            r is AppResult.Err && old == null && !r.failure.outcomeUnknown -> memo.settled(at, no)
        }
        return r
    }

    private fun blocked() = AppFailure(FailureKind.Conflict, "refund_unsure",
        details = mapOf("message" to PosStrings.get(R.string.fnb_dine_ord_rf_block, "上一筆退款還沒有結果，先不要再退。請回訂單查上一筆")))

    /**
     * 第一次送就被拒绝＝没有退。再送时被拒绝，不一定说明上一次没退成（没登入、没权限、没连上都会先挡），
     * 只有服务端看过这张单、确定没有这一笔才会回的几个码才算。
     */
    private fun AppFailure.settles(again: Boolean) = if (again) code in REFUSED else !outcomeUnknown

    private companion object { val REFUSED = setOf("business_20011", "business_10400", "business_70086", "business_40037", "business_20024") }
}
