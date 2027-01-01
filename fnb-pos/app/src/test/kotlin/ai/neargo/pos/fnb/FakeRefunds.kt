package ai.neargo.pos.fnb

import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy

/**
 * 假服务端的门店订单与退款。规则照 ai-shop `StoreOrderRefundServiceImpl` 写：退款号由门店、单号、请求键决定，同键重送回同一笔，
 * 同键内容不同 10409，超过可退 70086，别家店的单 10404。不是真后端。
 */
class FakeRefunds {
    class Bill(val no: String, val store: String, val title: String, val minor: Long, val cash: Boolean, /** 只输金额收的 */ val quick: Boolean = false)
    class Refund(val no: String, val bill: Bill, val key: String, val minor: Long, val reason: String)

    val bills = listOf(
        Bill("OS1001", "S1", "滷肉飯便當", 50_000, true), Bill("OS1002", "S1", "珍珠奶茶", 30_000, false), Bill("OS2001", "S2", "信義的咖啡", 20_000, true),
        Bill("OS1003", "S1", "訂金", 10_000, true, quick = true),
    )
    val done = mutableListOf<Refund>()
    /** 收款的人只给人员编号、没有姓名（没填过姓名的员工，真后端就是这样）；null＝不带收款人 */
    @Volatile var cashierNo: String? = null
    /** 退款单上的退款人，照原样塞进回应 */
    @Volatile var refunder = """"operatorName":"王老闆""""
    /** Ok 正常；Lost 退了但回应丢了；Dropped 没退、也没有回应；Broken 退了但回 500 */
    enum class Mode { Ok, Lost, Dropped, Broken }
    @Volatile var mode = Mode.Ok
    @Volatile var slowMs = 0L
    /** 每一次送出退款用的键 */
    val keys = mutableListOf<String>()
    val cashBack get() = synchronized(this) { done.filter { it.bill.cash }.sumOf { it.minor } }

    @Synchronized fun reply(path: String, r: RecordedRequest): MockResponse? {
        val store = r.getHeader("X-Store-No"); val url = r.requestUrl!!
        val b = r.body.peek().readUtf8().takeIf { it.startsWith("{") }?.let { Json.parseToJsonElement(it).jsonObject }
        fun str(k: String) = b?.get(k)?.jsonPrimitive?.contentOrNull
        fun bill(no: String?) = bills.firstOrNull { it.no == no && it.store == store }
        return when (path) {
            "/biz/order" -> ok("""{"items":[${bills.filter { it.store == store && it.quick == (url.queryParameter("orderKind") == "QUICK_PAY") }.joinToString(transform = ::row)}],"total":2}""")
            "/biz/order/full" -> bill(url.queryParameter("subOrderNo"))?.let { ok(full(it)) } ?: no(10404)
            "/biz/store-orders/refunds/preview" -> bill(str("storeOrderNo"))?.let { ok(preview(it, str("amountMinor")?.toLong())) } ?: no(10404)
            "/biz/store-orders/refunds" -> bill(str("storeOrderNo"))?.let { refund(it, str("requestKey")!!, str("amountMinor")?.toLong(), str("reason").orEmpty()) } ?: no(10404)
            "/biz/store-orders/refund" -> done.lastOrNull { it.bill.no == url.queryParameter("storeOrderNo") && it.no == (url.queryParameter("refundNo") ?: it.no) }?.let { ok(result(it, true)) } ?: no(10404)
            "/biz/store-order/refund/list" -> ok("""{"items":[${done.filter { it.bill.store == store }.joinToString(transform = ::slip)}],"total":${done.size}}""")
            else -> null
        }
    }

    fun back(b: Bill) = done.filter { it.bill === b }.sumOf { it.minor }
    private fun left(b: Bill) = b.minor - back(b)

    private fun refund(b: Bill, key: String, asked: Long?, reason: String): MockResponse {
        keys += key
        if (mode == Mode.Dropped) return drop()
        val old = done.firstOrNull { it.bill === b && it.key == key }
        if (old != null && (old.minor != (asked ?: old.minor) || old.reason != reason)) return no(10409)
        val minor = asked ?: left(b)
        if (old == null && (minor > left(b) || left(b) == 0L)) return no(70086)
        val x = old ?: Refund("SRF${done.size + 1}", b, key, minor, reason).also { done += it }
        return when (mode) { Mode.Lost -> drop(); Mode.Broken -> MockResponse().setResponseCode(500).setBody("""{"code":500,"msg":"down"}"""); else -> ok(result(x, old != null)).setBodyDelay(slowMs, TimeUnit.MILLISECONDS) }
    }

    private fun kind(b: Bill) = if (b.cash) "CASH" else "COLLECT"
    private fun way(b: Bill) = if (b.cash) "CASH" else "TWQR"
    private fun state(b: Bill) = when (back(b)) { 0L -> "PAID"; b.minor -> "REFUNDED"; else -> "PARTIALLY_REFUNDED" }
    private fun row(b: Bill) = """{"storeOrderNo":"${b.no}","orderNo":"${b.no}","payAmount":${b.minor},"orderKind":"${if (b.quick) "QUICK_PAY" else "NORMAL"}","payState":"${state(b)}","itemSummary":"${b.title}","itemCount":1,"paymentMethods":["${way(b)}"],"checkoutAt":$NOW,"refundedMinor":${back(b)}}"""
    private fun full(b: Bill) = """{"payState":"${state(b)}","source":{"caller":"RETAIL"},"order":{"orderNo":"${b.no}","status":"COMPLETED","paidAt":$NOW,"amount":{"payableMinor":${b.minor},"paidMinor":${b.minor}},""" +
        """"items":[{"title":"${b.title}","price":${b.minor},"qty":1,"amount":${b.minor}}]},"payments":[{"payOrderNo":"PAY-${b.no}","paymentMethod":"${way(b)}","channel":"${if (b.cash) "OFFLINE" else "NEWEBPAY"}","amountMinor":${b.minor},"at":$NOW,"payEntry":"${if (b.cash) "CASH" else "SCAN_CUSTOMER"}","refundRoute":"${if (b.cash) "OFFLINE" else "ORIGINAL"}"${cashierNo?.let { ""","operatorNo":"$it"""" } ?: ""}}]}"""
    private fun preview(b: Bill, asked: Long?): String {
        val m = asked ?: left(b)
        return """{"storeOrderNo":"${b.no}","currency":"TWD","refundableMinor":${left(b)},"legs":[${if (m == 0L) "" else """{"kind":"${kind(b)}","paymentMethod":"${way(b)}","amountMinor":$m}"""}],"lines":[]}"""
    }
    private fun result(x: Refund, replayed: Boolean) = """{"refundNo":"${x.no}","storeOrderNo":"${x.bill.no}","amountMinor":${x.minor},"currency":"TWD","replayed":$replayed,"legs":[{"kind":"${kind(x.bill)}","paymentMethod":"${way(x.bill)}","amountMinor":${x.minor},"outcome":"SUCCEEDED","refundNo":"${x.no}-1"}]}"""
    private fun slip(x: Refund) = """{"refundNo":"${x.no}","origin":"STORE","storeOrderNo":"${x.bill.no}","amountMinor":${x.minor},"state":"SUCCEEDED",$refunder,"requestedAt":$NOW,"finishedAt":$NOW,"legs":[{"kind":"${kind(x.bill)}","paymentMethod":"${way(x.bill)}","amountMinor":${x.minor},"state":"SUCCEEDED"}]}"""

    private fun ok(data: String) = MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":0,"msg":"ok","data":$data}""")
    private fun no(code: Int) = MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":$code,"msg":"refused"}""")
    private fun drop() = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
    private companion object { val NOW = System.currentTimeMillis() - 60_000 }
}
