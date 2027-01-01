package ai.neargo.pos.fnb

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** 假服务端的班次、钱箱、日结。规则照脚手架注释写（80201 已有没交的班、80203 还有班没交不能日结），不是真后端 */
class FakeDrawer(private val till: FakeTill, private val refunds: FakeRefunds, private val prefix: String = "CS") {
    class Entry(val no: String, val kind: String, val minor: Long, val reason: String)
    class Shift(val no: String, val opening: Long, val from: Long, val backFrom: Long = 0) {
        val entries = mutableListOf<Entry>(); var counted: Long? = null; var expected = 0L; var why: String? = null
        /** 谁开的班，人员编号；后端的班次、日结只给编号，不给姓名 */
        var by = "M1"
    }

    /** 预设已经开好班；要验「没开班」的设成 null */
    @Volatile var shift: Shift? = Shift("CS-0", 200_000, 0)
    val closed = mutableListOf<Shift>()
    /** 问不到有没有开班 */
    @Volatile var down = false
    @Volatile var dayClosed = false
    /** 交班时：Ok 正常；Lost 交成了但回应丢了；Dropped 没交成、也没有回应；Down 接口坏了。已交的班再交只回原来的结果（真后端也是） */
    enum class Close { Ok, Lost, Dropped, Down }
    @Volatile var close = Close.Ok
    @Volatile var closeSlowMs = 0L
    private val day = LocalDate.now(ZoneOffset.ofHours(8)).toString()
    private val now get() = OffsetDateTime.now(ZoneOffset.ofHours(8)).toString()

    /** 不归班次管的路径回 null */
    @Synchronized fun reply(path: String, r: RecordedRequest): MockResponse? {
        if (!(path.startsWith("/biz/cash-") || path.startsWith("/biz/day-close"))) return null
        if (down) return MockResponse().setResponseCode(500).setBody("""{"code":500,"msg":"down"}""")
        val b = r.body.peek().readUtf8().takeIf { it.isNotBlank() }?.let { Json.parseToJsonElement(it) as? JsonObject }
        fun str(k: String) = b?.get(k)?.jsonPrimitive?.content
        fun num(k: String) = str(k)!!.toLong()
        return when (path) {
            "/biz/cash-shift/current" -> ok(shift?.let(::view) ?: "null")
            "/biz/cash-shift/open" -> if (shift != null) no(80201) else if (dayClosed) no(80202) else Shift("$prefix-${closed.size + 1}", num("openingMinor"), till.orders.values.sumOf { it.paid }, refunds.cashBack).let { shift = it; ok(view(it)) }
            "/biz/cash-shift/close" -> if (close == Close.Dropped) drop() else if (close == Close.Down) MockResponse().setResponseCode(500).setBody("""{"code":500,"msg":"down"}""") else closed.firstOrNull { it.no == str("shiftNo") }?.let { if (close == Close.Lost) drop() else ok(view(it)) } ?: shift?.let { s -> s.expected = expected(s); s.counted = num("countedMinor"); s.why = str("reason"); closed += s; shift = null; if (close == Close.Lost) drop() else ok(view(s)).setBodyDelay(closeSlowMs, java.util.concurrent.TimeUnit.MILLISECONDS) } ?: no(10409)
            "/biz/cash-shift/get" -> (closed + listOfNotNull(shift)).firstOrNull { it.no == r.requestUrl!!.queryParameter("shiftNo") }?.let { ok(view(it)) } ?: no(10404)
            "/biz/cash-shift/list" -> ok((closed + listOfNotNull(shift)).joinToString(",", "[", "]", transform = ::view))
            "/biz/cash-entry/create" -> shift?.let { s -> Entry("CE-${s.entries.size + 1}", str("kind")!!, num("amountMinor"), str("reasonCode")!!).let { s.entries += it; ok(entry(s, it)) } } ?: no(10409)
            "/biz/cash-entry/list" -> ok(shift?.let { s -> s.entries.joinToString(",", "[", "]") { entry(s, it) } } ?: "[]")
            "/biz/cash-count/create" -> ok("""{"countNo":"CC-1","shiftNo":"${shift!!.no}","purpose":"SPOT","countedMinor":${num("countedMinor")},"expectedMinor":${expected(shift!!)}}""")
            "/biz/day-close/create" -> if (shift != null) no(80203) else { dayClosed = true; ok(dayView()) }
            "/biz/day-close/get" -> ok(dayView())
            else -> null
        }
    }

    /** 这一班收的现金：开班之后记上的。[Shift.from] 开班之前已经收了多少 */
    private fun cash(s: Shift) = till.orders.values.sumOf { it.paid } - s.from
    private fun moved(s: Shift, kind: String) = s.entries.filter { it.kind == kind }.sumOf { it.minor }
    /** 这一班退出去的现金：没开班时退的不算进任何一班 */
    private fun back(s: Shift) = refunds.cashBack - s.backFrom
    fun expected(s: Shift) = s.opening + cash(s) - back(s) + moved(s, "PAY_IN") - moved(s, "PAY_OUT")

    private fun view(s: Shift): String {
        val c = s.counted; val e = if (c == null) expected(s) else s.expected
        return """{"shiftNo":"${s.no}","status":"${if (c == null) "OPEN" else "CLOSED"}","businessDate":"$day","cashierNo":"${s.by}","currency":"TWD","openedAt":"$now","openingMinor":${s.opening},""" +
            """"cashSaleMinor":${cash(s)},"cashRefundMinor":${back(s)},"payInMinor":${moved(s, "PAY_IN")},"payOutMinor":${moved(s, "PAY_OUT")},"expectedMinor":$e,"discountMinor":0,"orderCount":${till.records.size},""" +
            """"moneyByMethod":[{"method":"CASH","collectedCount":${till.records.size},"collectedMinor":${cash(s)}}]""" +
            (c?.let { ""","closedAt":"$now","countedMinor":$it,"varianceMinor":${it - e},"varianceReason":${s.why?.let { w -> "\"$w\"" }}""" } ?: "") + "}"
    }
    private fun entry(s: Shift, e: Entry) = """{"entryNo":"${e.no}","shiftNo":"${s.no}","kind":"${e.kind}","amountMinor":${e.minor},"reasonCode":"${e.reason}","occurredAt":"$now"}"""
    private fun dayView(): String {
        val all = closed + listOfNotNull(shift)
        return """{"businessDate":"$day","status":"${if (dayClosed) "CLOSED" else "OPEN"}",${if (dayClosed) """"closeNo":"DC-1","closedAt":"$now",""" else ""}"currency":"TWD","shiftCount":${all.size},"openShiftCount":${if (shift == null) 0 else 1},""" +
            """"openingMinor":${all.sumOf { it.opening }},"cashSaleMinor":${all.sumOf(::cash)},"expectedMinor":${closed.sumOf { it.expected }},"countedMinor":${closed.sumOf { it.counted!! }},"varianceMinor":${closed.sumOf { it.counted!! - it.expected }},"shifts":[${all.joinToString(",", transform = ::view)}]}"""
    }

    private fun ok(data: String) = MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":0,"msg":"ok","data":$data}""")
    private fun drop() = MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.DISCONNECT_AFTER_REQUEST)
    private fun no(code: Int) = MockResponse().setHeader("Content-Type", "application/json").setBody("""{"code":$code,"msg":"refused"}""")
}
