package ai.neargo.pos.fnb

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest

/** 假服务端里没有门店订单的一笔扫码收款 [NO]（500 元）。退款照 `outRefundNo` 去重；渠道明细一开始查不到退款。不是真后端 */
class FakeSinglePay {
    /** outRefundNo → 退了多少（分） */
    val refunds = linkedMapOf<String, Long>()
    val sent = mutableListOf<String>()

    @Synchronized fun reply(path: String, r: RecordedRequest): MockResponse? = when {
        path == "/biz/payment/order" && r.requestUrl!!.queryParameter("payOrderNo") == NO -> ok(detail())
        path == "/biz/payment/refund" -> {
            val b = Json.parseToJsonElement(r.body.peek().readUtf8()).jsonObject; val key = b["outRefundNo"]!!.jsonPrimitive.content
            sent += key; refunds.getOrPut(key) { b["amountMinor"]!!.jsonPrimitive.content.toLong() }; ok("""{"payRefundNo":"PR-${refunds.keys.indexOf(key) + 1}"}""")
        }
        else -> null
    }

    private fun detail(): String {
        val rows = refunds.entries.mapIndexed { i, (out, minor) -> """{"payRefundNo":"PR-${i + 1}","outRefundNo":"$out","amountMinor":$minor,"status":"SUCCEEDED","createdAt":$AT,"succeededAt":$AT}""" }
        return """{"row":{"payOrderNo":"$NO","status":"SUCCEEDED","amountMinor":50000,"paidMinor":50000,"refundedMinor":${refunds.values.sum()},"currency":"TWD","source":"POS_QR","channel":"NEWEBPAY","paymentMethod":"TWQR","subject":"訂金","createdAt":$AT,"succeededAt":$AT},"refunds":[${rows.joinToString(",")}]}"""
    }
    private fun ok(data: String) = MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":0,"msg":"ok","data":$data}""")

    companion object { const val NO = "PO900001"; private val AT = System.currentTimeMillis() - 60_000 }
}
