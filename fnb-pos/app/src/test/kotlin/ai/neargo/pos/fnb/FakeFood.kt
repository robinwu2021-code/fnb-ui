package ai.neargo.pos.fnb

import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import java.time.Instant

/**
 * 假服务端的付款后退菜：西門店一张已结帐的桌（A3，滷肉飯 3、燙青菜 1）。同键重送回同一张，菜被占住后不能再退（10409）。
 * [on] 打开才接餐饮接口，别的测试照旧。不是真后端。
 */
class FakeFood {
    class Return(val no: String, val key: String, val lines: Map<String, Int>, val reason: String)

    @Volatile var on = false
    val returns = mutableListOf<Return>()
    /** 每一次送出申请用的键 */
    val keys = mutableListOf<String>()
    /** Ok 正常；Lost 建好了但回应丢了；Dropped 没建、也没有回应 */
    enum class Mode { Ok, Lost, Dropped }
    @Volatile var mode = Mode.Ok
    @Volatile var slowMs = 0L
    /** 单子已经过了今天、昨天，清单里没有 */
    @Volatile var gone = false

    @Synchronized fun reply(path: String, r: RecordedRequest): MockResponse? {
        if (!on) return null
        if (path == "/biz/store/end-sessions") return MockResponse().setResponseCode(403).setBody("""{"code":10403,"msg":"no"}""")
        if (!path.startsWith("/biz/x/food/")) return null
        val b = r.body.peek().readUtf8().takeIf { it.startsWith("{") }?.let { Json.parseToJsonElement(it).jsonObject }
        fun str(k: String) = b?.get(k)?.jsonPrimitive?.contentOrNull
        val mine = r.getHeader("X-Store-No") == "S1"
        return when (path.removePrefix("/biz/x/food/")) {
            "batch/list" -> page(if (mine && !gone && str("status") == "ACCEPTED") listOf(BATCH) else emptyList())
            "batch/get" -> ok(BATCH)
            "check/list" -> page(if (mine && !gone && str("status") == "CLOSED") listOf("""{"checkNo":"C1","status":"CLOSED"}""") else emptyList())
            "check/line/list" -> ok("""{"lines":[{"foodLineNo":"L1","batchNo":"B1","name":"滷肉飯","qty":3},{"foodLineNo":"L2","batchNo":"B1","name":"燙青菜","qty":1}]}""")
            "return/list" -> page(if (mine && str("status") == null) returns.map(::view) else emptyList())
            "return/create" -> create(r.getHeader("Idempotency-Key")!!, b!!.getValue("lines").jsonArray.associate { l -> l.jsonObject.let { it["foodLineNo"]!!.jsonPrimitive.content to it["qty"]!!.jsonPrimitive.content.toInt() } }, str("reason").orEmpty())
            else -> null
        }
    }

    private fun create(key: String, lines: Map<String, Int>, reason: String): MockResponse {
        keys += key
        if (mode == Mode.Dropped) return drop()
        val old = returns.firstOrNull { it.key == key }
        if (old == null && lines.any { (id, n) -> n > QTY.getValue(id) - returns.sumOf { it.lines[id] ?: 0 } }) return json("""{"code":10409,"msg":"taken"}""")
        val x = old ?: Return("RT-${returns.size + 1}", key, lines, reason).also { returns += it }
        return if (mode == Mode.Lost) drop() else ok("""{"returnNo":"${x.no}"}""").setBodyDelay(slowMs, TimeUnit.MILLISECONDS)
    }

    private fun view(x: Return) = """{"returnNo":"${x.no}","batchNo":"B1","checkNo":"C1","status":"PENDING","reason":"${x.reason}","origin":"STAFF","lines":[${x.lines.entries.joinToString { (id, n) -> """{"foodLineNo":"$id","qty":$n}""" }}]}"""
    private fun page(rows: List<String>) = ok("""{"records":[${rows.joinToString(",")}],"total":${rows.size}}""")
    private fun ok(data: String) = json("""{"code":0,"msg":"ok","data":$data}""")
    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    private fun drop() = MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)

    private companion object {
        val QTY = mapOf("L1" to 3, "L2" to 1)
        val BATCH = """{"batchNo":"B1","version":7,"status":"ACCEPTED","payMode":"POSTPAY","fulfillment":"DINE_IN","orderSource":"WAITER","originalCheckNo":"C1","currentCheckNos":[],""" +
            """"acceptedAt":"${Instant.now().minusSeconds(600)}","quotedAmountMinor":19000,"items":[{"title":"滷肉飯","quantity":3},{"title":"燙青菜","quantity":1}]}"""
    }
}
