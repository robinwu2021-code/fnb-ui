package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.orders.MemoryPendingRefundStore
import ai.neargo.pos.feature.orders.PendingRefund
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.RefundRequest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 旧版记着的退款搬到脚手架那份：不丢、不变两笔、键不变 */
class CarriedRefundsTest {
    private val store = MemoryPendingRefundStore()
    private var here = "S1"
    private var old: String? = "[$AMOUNT,$LINES,$SINGLE]"
    /** 第几次写旧的那份时断电 */
    private var dieAt = 0

    private fun open() = PendingRefunds(CarriedRefunds(store, { old }, { if (--dieAt == 0) error("killed"); old = it })) { here }
    private fun PendingRefunds.one(no: String): PendingRefund? = runBlocking { find(no) }

    @Test fun `按金额、按项目、单独一笔收款的都照原样搬`() {
        val a = open().one("OS1")!!; assertEquals("key-amount", a.key); assertTrue(a.unified && a.unsure); assertEquals(Money(200), a.asked); assertEquals("商品瑕疵", a.request.reason); assertEquals(1_700_000_000_000L, a.atMs)
        here = "S2"
        val b = open().one("OS2")!!; assertNull("按项目退没有送金额", b.asked); assertEquals(Money(90), b.request.amount); assertEquals(listOf(7L to 2, 9L to 1), b.lines.map { it.orderItemId to it.qty })
        val c = open().one("PO3")!!; assertFalse(c.unified); assertNull(c.asked); assertEquals("RF9", c.refundNo); assertEquals("原路退回", c.how)
        assertEquals("旧的清空", "[]", old)
    }

    @Test fun `别家店的看不到`() { assertNull(open().one("OS2")); here = "S2"; assertNull(open().one("OS1")) }

    @Test fun `再开几次还是一笔，查清楚的不会回来`() = runBlocking {
        val p = open(); p.remove(p.find("OS1")!!)
        repeat(3) { assertTrue(open().refresh().isEmpty()) }; here = "S2"; assertEquals(2, open().refresh().size)
    }

    @Test fun `搬到一半被关掉，下次接着搬`() = runBlocking {
        (1..3).forEach { at ->
            store.value = null; old = "[$AMOUNT,$LINES,$SINGLE]"; dieAt = at; here = "S1"
            // 没搬完就算读不到：脚手架读不到就不会送出退款
            assertTrue(runCatching { open().claim(PendingRefund("OS2", "key-new", RefundRequest(emptyMap(), Money(1), "其他", ""), "", 1)) }.isFailure)
            dieAt = 0
            assertEquals("第 $at 次断", listOf("key-amount"), open().refresh().map { it.key }); here = "S2"; assertEquals(setOf("key-lines", "key-single"), open().refresh().map { it.key }.toSet()); assertEquals(2, open().refresh().size)
        }
    }

    @Test fun `看不懂的那笔留着，其余照搬`() { old = """[{"no":"OS8"},$AMOUNT]"""; assertEquals("key-amount", open().one("OS1")?.key); assertEquals("""[{"no":"OS8"}]""", old) }

    @Test fun `没有旧资料不写任何东西`() { old = null; assertNull(open().one("OS1")); assertNull(old); assertNull(store.value) }

    private companion object {
        const val AMOUNT = """{"store":"S1","no":"OS1","key":"key-amount","yuan":200,"asked":200,"reason":"商品瑕疵","at":1700000000000,"lines":[],"how":null,"refundNo":null}"""
        const val LINES = """{"store":"S2","no":"OS2","key":"key-lines","yuan":90,"asked":null,"reason":"其他","at":1,"lines":["7x2","9x1"],"how":null,"refundNo":null}"""
        const val SINGLE = """{"store":"S2","no":"PO3","key":"key-single","yuan":50,"asked":50,"reason":"其他","at":2,"lines":[],"how":"原路退回","refundNo":"RF9"}"""
    }
}
