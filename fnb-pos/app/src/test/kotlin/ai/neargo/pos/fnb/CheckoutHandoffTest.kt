package ai.neargo.pos.fnb

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.OrderLog
import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.sale.PayStep
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 上一位的付款还没结果就登出，下一位已经在收新的一单：晚到的结果只能记在原来那张单上 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class CheckoutHandoffTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val till get() = TestApp.server.till
    private val desk get() = GlobalContext.get().get<CheckoutDesk>()
    private val cart get() = GlobalContext.get().get<CartStore>()
    private val log get() = GlobalContext.get().get<OrderLog>()

    @After fun down() { forgetSales(); stopKoin(); TestApp.server.web.shutdown(); TestApp.reset() }

    private fun bill(yuan: String) { yuan.forEach { desk.key(it.toString()) }; desk.start() }
    private fun billOf(yuan: Long) = (desk.ui.value.step as? PayStep.Choose)?.bill?.total == Money(yuan)

    @Test fun `收款码等到一半登出旧码付了不动下一位的单`() {
        ui.enterStore(); ui.toMethods("350"); ui.press("顯示收款碼"); ui.press("收款 NT$350"); ui.waitFor("請顧客用手機掃描付款")
        till.qr = null; ui.waitForIdle(); val before = TestApp.server.seen.size
        till.qrSlowMs = 1_500; till.qr = "SUCCEEDED"
        ui.runOnUiThread { desk.signedOut(); desk.enter("M9", "下一位"); bill("200") }
        ui.await("下一位开好单") { billOf(200) }
        ui.await("旧码查到已付") { log.all().any { it.total == Money(350) } }
        ui.waitForIdle()
        assertTrue(TestApp.server.seen.size > before)
        assertEquals("下一位的单还在", Money(200), cart.state.value.total); assertTrue(billOf(200))
        assertEquals("旧单记的是旧单的内容", Money(350), log.all().single().lines.single().unitPrice)
    }

    @Test fun `现金送出途中登出回来的结果不动下一位的单`() {
        ui.enterStore(); ui.toMethods("350"); ui.pickCash(); ui.type("350"); till.slowMs = 1_500; ui.press("確認收現金 NT$350")
        ui.await("送出了") { till.records.size == 1 }
        ui.runOnUiThread { desk.signedOut(); desk.enter("M9", "下一位"); bill("200") }
        ui.await("旧单记好") { log.all().any { it.total == Money(350) } }
        ui.waitForIdle(); ui.runOnUiThread { if (!billOf(200)) bill("200") }
        ui.await("下一位开好单") { billOf(200) }
        assertEquals(Money(200), cart.state.value.total); assertEquals("旧单记的是旧单的内容", Money(350), log.all().single().lines.single().unitPrice)
    }
}
