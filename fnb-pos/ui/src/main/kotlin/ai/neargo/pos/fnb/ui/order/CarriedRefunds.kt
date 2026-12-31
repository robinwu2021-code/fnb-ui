package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.orders.PendingRefund
import ai.neargo.pos.feature.orders.PendingRefundStore
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.RefundLine
import ai.neargo.pos.feature.orders.RefundRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 旧版平板自己记的「没有结果的退款」，第一次读待确认清单时搬进脚手架那一份，请求键照旧。
 *
 * 搬在「读」里面：读不完就算读不到，脚手架读不到就不送退款，所以不会漏看旧的又退一笔。
 * 一笔一笔搬，放好了才从旧的拿掉；中途被关掉，下次接着搬，同一个键只会有一笔。看不懂的留在旧的那里，不丢掉。
 */
class CarriedRefunds(
    private val store: PendingRefundStore, private val old: suspend () -> String?, private val keep: suspend (String) -> Unit,
) : PendingRefundStore by store {
    constructor(store: PendingRefundStore, settings: SettingsRepository) : this(store, { settings.getString(OLD_KEY) }, { settings.putString(OLD_KEY, it) })

    override suspend fun read(): String? { carry(); return store.read() }

    private suspend fun carry() {
        val rows = old()?.let { readable { Json.parseToJsonElement(it).jsonArray } }.orEmpty()
        val to = PendingRefunds(store); var left: List<JsonElement> = rows
        rows.forEach { row ->
            val p = readable { row.refund() } ?: return@forEach
            to.add(p)
            left = left - row
            keep(JsonArray(left).toString())
        }
    }

    /** 旧资料看不懂就当没有：不是这个格式、缺栏位、数字读不出来。里面不挂起，接不到取消 */
    private inline fun <T> readable(read: () -> T): T? = try { read() } catch (e: IllegalArgumentException) { null }
        catch (e: NullPointerException) { null } catch (e: IndexOutOfBoundsException) { null }

    /** 旧的格式：how 有值＝单独退一笔收款，不走门店订单 */
    private fun JsonElement.refund(): PendingRefund {
        val o = jsonObject
        fun str(k: String) = o[k]?.jsonPrimitive?.contentOrNull
        val how = str("how")
        return PendingRefund(
            orderNo = str("no")!!, key = str("key")!!, request = RefundRequest(emptyMap(), Money(str("yuan")!!.toLong()), str("reason").orEmpty(), ""),
            how = how ?: SPLIT, atMs = str("at")!!.toLong(), refundNo = str("refundNo"), unified = how == null,
            asked = str("asked")?.takeIf { how == null }?.let { Money(it.toLong()) },
            lines = o["lines"]!!.jsonArray.map { l -> l.jsonPrimitive.content.split("x").let { RefundLine(it[0].toLong(), it[1].toInt()) } }, storeNo = str("store")!!,
        )
    }

    private companion object {
        const val OLD_KEY = "pad_unsure_refund"
        /** 脚手架的短名，显示时换成四种语言 */
        const val SPLIT = "依付款方式退回"
    }
}
