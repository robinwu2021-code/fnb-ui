package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.orders.PendingRefund
import ai.neargo.pos.feature.orders.RefundLine
import ai.neargo.pos.feature.orders.RefundRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 送出去、还不知道结果的一笔退款。[key] 是当时的请求键：服务端认得它，同一个键再送不会多退。
 * [yuan] 给店员看的金额；[asked] 送出去的金额，按商品退时没有。[how] 有值＝不走门店订单、单独退一笔收款的那种。
 */
data class UnsureRefund(
    val storeNo: String, val orderNo: String, val key: String, val yuan: Long, val asked: Long?, val reason: String, val atMs: Long,
    val lines: List<RefundLine> = emptyList(), val how: String? = null, val refundNo: String? = null,
) {
    val amount get() = Money(yuan)
    val at: String get() = TaiwanTime.dateTime(atMs).dropLast(3)

    fun pending() = PendingRefund(orderNo, key, RefundRequest(emptyMap(), amount, reason, ""), how ?: SPLIT, atMs, refundNo)

    fun json() = JsonObject(mapOf(
        "store" to JsonPrimitive(storeNo), "no" to JsonPrimitive(orderNo), "key" to JsonPrimitive(key), "yuan" to JsonPrimitive(yuan),
        "asked" to (asked?.let { JsonPrimitive(it) } ?: JsonNull), "reason" to JsonPrimitive(reason), "at" to JsonPrimitive(atMs),
        "lines" to JsonArray(lines.map { JsonPrimitive("${it.orderItemId}x${it.qty}") }),
        "how" to JsonPrimitive(how), "refundNo" to JsonPrimitive(refundNo),
    ))

    companion object {
        /** 脚手架的短名，显示时换成四种语言 */
        private const val SPLIT = "依付款方式退回"

        fun of(o: JsonObject): UnsureRefund {
            fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull
            return UnsureRefund(
                str("store")!!, str("no")!!, str("key")!!, str("yuan")!!.toLong(), str("asked")?.toLong(), str("reason").orEmpty(), str("at")!!.toLong(),
                o["lines"]!!.jsonArray.map { l -> l.jsonPrimitive.content.split("x").let { RefundLine(it[0].toLong(), it[1].toInt()) } }, str("how"), str("refundNo"),
            )
        }
    }
}

/**
 * 写在本机：离开页面、登出、换人、换店、应用被关掉，都还知道哪几笔退款没有结果，并记着是哪家店的。
 * 脚手架只记在内存里（05 清单）。没有期限：不知道结果的退款要有人处理，不能自己消失。
 */
class RefundMemo(private val read: suspend () -> String?, private val write: suspend (String) -> Unit) {
    constructor(settings: SettingsRepository) : this({ settings.getString(KEY) }, { settings.putString(KEY, it) })

    private val state = MutableStateFlow<List<UnsureRefund>>(emptyList())
    val left: StateFlow<List<UnsureRefund>> = state.asStateFlow()
    private val lock = Mutex()
    private var loaded = false

    suspend fun of(storeNo: String): List<UnsureRefund> = lock.withLock { fill(); state.value.filter { it.storeNo == storeNo } }
    suspend fun find(storeNo: String, orderNo: String) = of(storeNo).firstOrNull { it.orderNo == orderNo }
    suspend fun put(x: UnsureRefund) = change { l -> l.filterNot { it.storeNo == x.storeNo && it.orderNo == x.orderNo } + x }
    suspend fun settled(storeNo: String, orderNo: String) = change { l -> l.filterNot { it.storeNo == storeNo && it.orderNo == orderNo } }

    private suspend fun fill() {
        if (loaded) return
        state.value = read()?.let { t -> runCatching { Json.parseToJsonElement(t).jsonArray.map { UnsureRefund.of(it.jsonObject) } }.getOrNull() }.orEmpty()
        loaded = true
    }

    private suspend fun change(by: (List<UnsureRefund>) -> List<UnsureRefund>) = lock.withLock {
        fill()
        val next = by(state.value)
        if (next != state.value) { write(JsonArray(next.map { it.json() }).toString()); state.value = next }
    }

    private companion object { const val KEY = "pad_unsure_refund" }
}
