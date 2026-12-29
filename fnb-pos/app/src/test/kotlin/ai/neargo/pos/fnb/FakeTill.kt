package ai.neargo.pos.fnb

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** 假服务端的收款部分：建单、记现金、出码、查单。规则照脚手架注释写，不是真后端 */
class FakeTill {
    class Order(val no: String, val total: Long) { @Volatile var paid = 0L; @Volatile var cancelled = false }

    val orders = ConcurrentHashMap<String, Order>()
    /** 幂等键 → 记录号 */
    val records = ConcurrentHashMap<String, String>()
    private val byKey = ConcurrentHashMap<String, Order>()
    private val count = AtomicInteger()

    /** 记现金时：Ok 正常；Lost 记上了但回应丢了；Dropped 没记上、也没有回应 */
    enum class Cash { Ok, Lost, Dropped }
    @Volatile var cash = Cash.Ok
    /** 查单、查现金有没有记上的接口能不能用 */
    @Volatile var canAsk = true
    /** 收款码的状态；null＝查单接口不通 */
    @Volatile var qr: String? = "PENDING"
    @Volatile var slowMs = 0L
    @Volatile var qrSlowMs = 0L
    val voids = AtomicInteger()

    /** 不归收款管的路径回 null */
    fun reply(path: String, r: RecordedRequest): MockResponse? = when (path) {
        "/biz/store-orders" -> json(order(created(r)))
        "/biz/store-order" -> if (!canAsk) drop() else orders[r.requestUrl!!.queryParameter("storeOrderNo")]?.let { json(order(it)) } ?: gone()
        "/biz/store-order/cancel" -> { orders[r.body.peek().readUtf8().field("storeOrderNo")]?.cancelled = true; json("{}") }
        "/biz/payment/offline-records" -> if (r.method == "GET") json("""{"items":[${records.values.joinToString { """{"recordNo":"$it"}""" }}]}""") else record(r)
        "/biz/offline-record/outcome" -> if (!canAsk) drop() else json(outcome(r.requestUrl!!.queryParameter("idempotencyKey")!!, r.requestUrl!!.queryParameter("storeOrderNo")))
        "/biz/store-orders/collections" -> json("""{"payOrderNo":"PAY-1","checkoutUrl":"https://pay.example.test/PAY-1"}""")
        "/biz/payment/order" -> qr?.let { json("""{"row":{"payOrderNo":"PAY-1","status":"$it","paidMinor":"${orders.values.first().total}","currency":"TWD"}}""").setBodyDelay(qrSlowMs, java.util.concurrent.TimeUnit.MILLISECONDS) } ?: drop()
        "/biz/payment/link/void" -> { voids.incrementAndGet(); qr = "CLOSED"; json("""{"status":"VOIDED"}""") }
        else -> null
    }

    private fun created(r: RecordedRequest): Order {
        val body = r.body.peek().readUtf8()
        return byKey.getOrPut(body.field("clientOrderNo") ?: r.getHeader("Idempotency-Key")!!) {
            val total = Regex(""""(?:unitPriceMinor|amountMinor)":\s*"?(\d+)""").find(body)!!.groupValues[1].toLong()
            Order("SO-${count.incrementAndGet()}", total).also { orders[it.no] = it }
        }
    }

    private fun record(r: RecordedRequest): MockResponse {
        val body = r.body.peek().readUtf8(); val key = r.getHeader("Idempotency-Key")!!
        if (cash == Cash.Dropped) return drop()
        val no = records.getOrPut(key) { orders[body.field("orderNo")]?.let { it.paid = body.field("amountMinor")!!.toLong() }; "CR-${records.size + 1}" }
        if (cash == Cash.Lost) return drop()
        return json("""{"recordNo":"$no","status":"RECORDED"}""").setBodyDelay(slowMs, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    private fun outcome(key: String, no: String?): String {
        val o = orders[no]
        return """{"state":"${if (records.containsKey(key)) "RECORDED" else "NOT_RECORDED"}","order":{"status":"${o?.status()}"}}"""
    }

    private fun Order.status() = when { cancelled -> "CANCELLED"; paid >= total -> "PAID"; else -> "AWAITING_PAYMENT" }
    private fun order(o: Order) = """{"storeOrderNo":"${o.no}","status":"${o.status()}","totalMinor":${o.total},"paidMinor":${o.paid},"lines":[]}"""
    private fun json(data: String) = MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":0,"msg":"ok","data":$data}""")
    /** 收到请求就断线：App 不知道做了没有 */
    private fun drop() = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
    private fun gone() = MockResponse().setResponseCode(404).setBody("""{"code":404,"msg":"none"}""")
    private fun String.field(k: String) = (Json.parseToJsonElement(this) as JsonObject)[k]?.jsonPrimitive?.content
}
