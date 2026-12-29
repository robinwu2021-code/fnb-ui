package ai.neargo.pos.fnb

import ai.neargo.pos.core.auth.PinHasher
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/** 只回第 1 批用到的接口；格式照脚手架的解码写。资料都是编的 */
class FakeServer : Dispatcher() {
    val web = MockWebServer().also { it.dispatcher = this }
    val seen = CopyOnWriteArrayList<RecordedRequest>()
    @Volatile var stores = listOf("S1" to "西門店", "S2" to "信義店")
    @Volatile var perms = """"owner":true,"perms":["*"]"""
    @Volatile var expired = false
    /** 只有这个接口回登入失效 */
    @Volatile var expiredOn: String? = null
    /** 取权限的接口：null 正常；500 出错；403 不准用这家店 */
    @Volatile var contextFails: Int? = null
    val till = FakeTill()
    val refunds = FakeRefunds()
    val food = FakeFood()
    val single = FakeSinglePay()
    /** 西門店的钱箱；[drawer2] 信義店的，还没开班 */
    val drawer = FakeDrawer(till, refunds)
    val drawer2 = FakeDrawer(till, refunds, "CT").also { it.shift = null }
    @Volatile var loginError: String? = null
    @Volatile var mustChange = false

    fun count(path: String) = seen.count { it.path!!.substringBefore('?') == path }

    override fun dispatch(request: RecordedRequest): MockResponse {
        seen += request
        val path = request.path!!.substringBefore('?')
        if ((expired || path == expiredOn) && request.getHeader("Authorization") != null) return MockResponse().setResponseCode(401).setBody("""{"code":10401,"msg":"expired"}""")
        contextFails?.takeIf { path == "/biz/context" }?.let { return MockResponse().setResponseCode(it).setBody("""{"code":10$it,"msg":"no"}""") }
        (food.reply(path, request) ?: single.reply(path, request) ?: till.reply(path, request))?.let { return it }
        (if (request.getHeader("X-Store-No") == "S2") drawer2 else drawer).reply(path, request)?.let { return it }
        refunds.reply(path, request)?.let { return it }
        val body = when (path) {
            "/common/app/version" -> ok("{}")
            "/biz/auth/identities" -> loginError ?: ok("""{"ticket":"T","mustChangePassword":$mustChange,"identities":[{"identityNo":"I1","type":"OWNER","merchantName":"測試餐廳"}]}""")
            "/biz/auth/identities/enter" -> ok("""{"token":"$TOKEN"}""")
            "/biz/stores/mine" -> ok("""[{"entity":{"entityNo":"E1"},"stores":[${stores.joinToString { (no, name) -> """{"storeNo":"$no","name":"$name"}""" }}]}]""")
            "/biz/store/context" -> ok("""{"storeNo":"${request.requestUrl!!.queryParameter("storeNo") ?: request.getHeader("X-Store-No")}","entityNo":"E1"}""")
            // 真后端的 /biz/context 没有店名
            "/biz/context" -> ok("""{"currentStoreNo":"${request.getHeader("X-Store-No")}",$perms,"staffNo":"M1","employeeCode":"1001","displayName":"王老闆","loginCode":"$STORE_CODE","pinEnabled":true}""")
            "/biz/devices/current/store" -> ok("""{"storeNo":"${Regex(""""storeNo":"(\w+)"""").find(request.body.peek().readUtf8())!!.groupValues[1]}","storeName":"西門店","loginCode":"$STORE_CODE","deviceToken":"$DEVICE_TOKEN"}""")
            "/biz/store/staff-roster" -> ok("""{"rosterVersion":"1","pinEnabled":true,"staff":[${person("M1", "1001", "王老闆", true)},${person("M2", "1002", "林店員", false)}]}""")
            // 本班营业额：查得到、没有别的渠道的单
            "/biz/payment/orders" -> ok("""{"items":[],"total":0}""")
            "/biz/order/money-summary" -> ok("""{"money":[{"method":"CASH","currency":"TWD","collectedCount":${till.records.size},"collectedMinor":${till.orders.values.sumOf { it.paid }},"refundedMinor":0,"refundedCount":0,"orderKind":"STORE"}],"sold":[{"currency":"TWD","count":${till.records.size},"discountMinor":0}]}""")
            else -> return MockResponse().setResponseCode(404).setBody("""{"code":404,"msg":"none"}""")
        }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
    }

    private fun ok(data: String) = """{"code":0,"msg":"ok","data":$data}"""

    private fun person(no: String, code: String, name: String, owner: Boolean): String {
        val (iter, salt, hash) = VERIFIER.split('$')
        fun b64(hex: String) = Base64.getEncoder().encodeToString(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
        return """{"staffNo":"$no","employeeCode":"$code","name":"$name","owner":$owner,"pinSet":true,"permissions":["order:create"],""" +
            """"pinAlgo":"PBKDF2-SHA256","pinIterations":"$iter","pinSalt":"${b64(salt)}","pinHash":"${b64(hash)}"}"""
    }

    companion object {
        const val TOKEN = "session-token-for-test"
        const val DEVICE_TOKEN = "device-token-for-test"
        const val STORE_CODE = "20260001"
        const val PHONE = "0912000111"
        const val SECRET = "Test-only-1"
        const val PIN = "5279"
        private val VERIFIER = PinHasher.hash(PIN)
    }
}
