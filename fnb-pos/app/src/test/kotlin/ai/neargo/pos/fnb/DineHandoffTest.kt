package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.fnb.ui.dine.DineTill
import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.sale.PadMethod
import ai.neargo.pos.fnb.ui.sale.PayStep
import ai.neargo.pos.fnb.ui.sale.QrStage
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.core.network.StoreScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 餐饮单收到钱一定记回餐饮，取消了的单一定从收款台拿掉，不管店员这时在哪一页、登出了没有 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class DineHandoffTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val till get() = TestApp.server.till
    private val koin get() = GlobalContext.get()
    private val desk get() = koin.get<CheckoutDesk>()
    private val dine get() = koin.get<DineCheckout>()
    private val cart get() = koin.get<CartStore>()
    private val choose get() = desk.ui.value.step as? PayStep.Choose

    @After fun down() { forgetSales(); stopKoin(); TestApp.server.web.shutdown(); TestApp.reset() }

    private fun unpaid(n: Int, yuan: Long) = DineCharge.Unpaid("CK-$n", Money(yuan), "A$n", "OS-$n").also { order("OS-$n", yuan) }
    private fun order(no: String, yuan: Long) { till.orders[no] = FakeTill.Order(no, yuan * 100) }

    /** 把 [c] 交给收款台，停在选方式 */
    private fun hand(c: DineCharge) {
        koin.get<DineTill>()
        var ok: Boolean? = null
        ui.runOnUiThread { desk.enter("M1", "店员"); dine.start(c); ok = runBlocking { desk.take(c) {} } }
        assertEquals("收款台接了", true, ok); assertNotNull(choose)
    }
    private fun payCash(yuan: Long) {
        ui.runOnUiThread { desk.pick(PadMethod.Cash); yuan.toString().forEach { choose!!.cash.key(it.toString()) } }
        ui.await("可以确认") { choose?.cash?.ui?.value?.receivedMoney == Money(yuan) }; ui.runOnUiThread { desk.go() }
    }

    @Test fun `收现金后记回餐饮`() {
        ui.enterStore(); hand(unpaid(1, 350)); payCash(350)
        ui.await("记回了") { "CK-1" in dine.unpaidPaid.value }
        assertNull(dine.pending.value); assertTrue((desk.ui.value.step as PayStep.Paid).dine)
        assertEquals("钱记在餐饮那张门店订单上，没有另建一张", setOf("OS-1"), till.orders.keys.toSet())
    }

    @Test fun `先付单和后付外带收到钱也记回`() {
        ui.enterStore(); order("OS-7", 90); order("OS-8", 120)
        hand(DineCharge.Prepaid("B7", "A7", Money(90), "A7", "OS-7")); payCash(90); ui.await("先付记回") { "B7" in dine.prepaidPaid.value }
        ui.runOnUiThread { desk.next() }
        hand(DineCharge.Postpaid("B8", Money(120), "外帶 8", "OS-8")); payCash(120); ui.await("外带记回") { "B8" in dine.postpaidPaid.value }
        assertEquals(Money(120), dine.postpaidGot("B8"))
    }

    @Test fun `现金送出途中登出也记回`() {
        ui.enterStore(); till.slowMs = 1_500; hand(unpaid(1, 350)); payCash(350)
        ui.await("送出了") { till.records.size == 1 }; ui.runOnUiThread { desk.signedOut() }
        assertFalse("CK-1" in dine.unpaidPaid.value)
        ui.await("登出后记回") { "CK-1" in dine.unpaidPaid.value }
    }

    @Test fun `收款码等到一半登出后来付了也记回`() {
        ui.enterStore(); hand(unpaid(1, 350)); ui.runOnUiThread { desk.pick(PadMethod.Show); desk.go() }
        ui.await("码出来了") { (desk.ui.value.step as? PayStep.Show)?.c?.stage?.value == QrStage.Waiting }
        ui.runOnUiThread { desk.signedOut() }; till.qr = "SUCCEEDED"
        ui.await("登出后记回") { "CK-1" in dine.unpaidPaid.value }
    }

    @Test fun `码还在等时再按收款回到那张码，别桌的说清楚`() {
        ui.enterStore(); val a1 = unpaid(1, 350); hand(a1); ui.runOnUiThread { desk.pick(PadMethod.Show); desk.go() }
        ui.await("码出来了") { (desk.ui.value.step as? PayStep.Show)?.c?.stage?.value == QrStage.Waiting }
        val me = koin.get<StaffSession>().current.value!!; val shown = desk.ui.value.step; var opened = 0; var held = 0
        ui.runOnUiThread { desk.enter(me.id, me.name); koin.get<DineTill>().collect(a1, me, {}, {}, { held++ }) { opened++ } }
        ui.waitForIdle()
        assertEquals("同一笔翻回收款页", 1 to 0, opened to held); assertEquals("还是原来那张码", shown, desk.ui.value.step)
        ui.runOnUiThread { koin.get<DineTill>().collect(unpaid(2, 200), me, {}, {}, { held++ }) { opened++ } }; ui.waitForIdle()
        assertEquals("别桌先告诉店员上一笔没结束", 1 to 1, opened to held); assertEquals(shown, desk.ui.value.step)
    }

    @Test fun `晚到的上一桌不记在下一桌头上`() {
        ui.enterStore(); till.slowMs = 1_500; hand(unpaid(1, 350)); payCash(350)
        ui.await("送出了") { till.records.size == 1 }
        val next = unpaid(2, 200); ui.runOnUiThread { desk.signedOut(); dine.start(next) }
        ui.await("上一桌有结果") { desk.ui.value.step !is PayStep.Closing }; ui.waitForIdle()
        assertTrue("下一桌还没收", "CK-2" !in dine.unpaidPaid.value); assertEquals(next, dine.pending.value)
    }

    @Test fun `别处取消了的单从收款台拿掉，别张不动`() {
        ui.enterStore(); hand(unpaid(1, 350)); ui.runOnUiThread { dine.drop("OS-9") }; ui.waitForIdle(); assertNotNull(choose)
        ui.runOnUiThread { dine.drop("OS-1") }
        ui.await("拿掉了") { desk.ui.value.step == PayStep.Amount }
        assertNull(dine.pending.value); assertNull(cart.state.value.existingOrder); assertTrue(cart.state.value.lines.isEmpty())
    }

    private fun toStore(name: String) {
        ui.toManage(); ui.tap("切換門店"); ui.tap("測試餐廳 · $name"); ui.toManage(); ui.waitFor(name)
    }

    @Test fun `换店后收款页不留甲店的帐`() {
        ui.enterStore(); hand(unpaid(1, 350)); toStore("信義店"); ui.tap("收款"); ui.waitFor("開始收款")
        assertFalse("乙店看不到甲店的帐", ui.shows("NT$350")); assertEquals(PayStep.Amount, desk.ui.value.step)
        assertNull(cart.state.value.existingOrder); assertTrue(cart.state.value.lines.isEmpty())
    }

    @Test fun `送去结帐途中换店不带进乙店`() {
        ui.enterStore(); val a1 = unpaid(1, 350); val gate = CompletableDeferred<Unit>(); var opened = false
        val slow = object : DineRepository by koin.get<DineRepository>() { override suspend fun checkout(charge: DineCharge): AppResult<DineCharge> { gate.await(); return AppResult.Ok(charge) } }
        val scope = CoroutineScope(Dispatchers.Main.immediate)
        val handing = DineTill(desk, DineCheckout(slow, scope), cart, koin.get(), koin.get(), scope) { koin.get<StoreScope>().storeNo }
        val me = koin.get<StaffSession>().current.value!!
        ui.runOnUiThread { handing.collect(a1, me, {}, {}, {}) { opened = true } }
        toStore("信義店"); ui.runOnUiThread { gate.complete(Unit) }; ui.waitForIdle()
        assertFalse("不翻到收款页", opened); assertEquals(PayStep.Amount, desk.ui.value.step); assertTrue(cart.state.value.lines.isEmpty())
        toStore("西門店"); ui.runOnUiThread { handing.collect(a1, me, {}, {}, {}) { opened = true } }
        ui.await("换回来照样能收") { opened }; assertNotNull(choose)
    }
}
