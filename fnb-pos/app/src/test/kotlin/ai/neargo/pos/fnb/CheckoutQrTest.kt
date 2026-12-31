package ai.neargo.pos.fnb

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 正式接线、假服务端：平板显示收款码，顾客自己扫 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class CheckoutQrTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val till get() = TestApp.server.till

    @After fun down() { forgetSales(); stopKoin(); TestApp.server.web.shutdown(); TestApp.reset() }

    private fun show() { ui.enterStore(); ui.toMethods("350"); ui.press("顯示收款碼"); ui.press("收款 NT$350"); ui.waitFor("請顧客用手機掃描付款") }

    @Test fun `顾客扫了就完成`() {
        show(); ui.shot("sale-qr"); till.qr = "SUCCEEDED"; ui.waitFor("收款成功"); ui.shot("sale-qr-paid"); assertEquals(1, till.orders.size)
    }

    @Test fun `不收了要先作废旧码才能换一种`() {
        show(); ui.press("不收了，換一種"); ui.waitFor("收款方式"); assertEquals(1, till.voids.get())
        ui.pickCash(); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款成功")
    }

    @Test fun `不收了但查不到就是结果不明不能换方式`() {
        show(); till.qr = null; ui.press("不收了，換一種"); ui.waitFor("收款結果不明"); ui.shot("sale-qr-unknown")
        assertFalse(ui.shows("收款方式")); assertFalse(ui.shows("再收一次")); assertEquals(0, till.voids.get())
        till.qr = "PENDING"; ui.press("查詢結果"); ui.waitFor("沒有收到錢"); ui.shot("sale-failed"); ui.press("換一種方式"); ui.waitFor("收款方式")
    }

    @Test fun `不收了其实已经付了就当已收`() { show(); till.qr = "SUCCEEDED"; ui.press("不收了，換一種"); ui.waitFor("收款成功"); assertEquals(0, till.voids.get()) }

    @Test fun `等付款时不能换人离开再回来码还在`() {
        show(); ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage()
        ui.tap("換人／登出"); ui.waitFor("請顧客用手機掃描付款"); assertFalse(ui.shows("下一位"))
    }

    @Test fun `登入失效后没结果的收款码还有提醒`() {
        show(); till.qr = null; TestApp.server.expired = true
        ui.waitFor("登入已過期"); TestApp.server.expired = false; ui.tap("手機號碼"); ui.enterStore(); ui.openSale()
        ui.waitFor("還不知道顧客付了沒有"); ui.shot("sale-left-qr")
        till.qr = "SUCCEEDED"; ui.tap("查詢結果"); ui.waitFor("已經收到 NT$350"); ui.tap("知道了"); ui.waitUntil("看过就收起", WAIT_MS) { !ui.shows("已經收到 NT$350") }
    }

    @Test fun `先收下一位旧码留着提醒查到收到了不动新的单`() {
        show(); till.qr = null; ui.press("不收了，換一種"); ui.waitFor("收款結果不明"); ui.shot("sale-qr-unknown-next"); ui.press("先收下一位"); ui.waitFor("還不知道顧客付了沒有")
        ui.type("200"); ui.tap("開始收款"); ui.waitFor("收款方式"); till.qr = "SUCCEEDED"; ui.pickCash(); ui.type("200"); ui.press("確認收現金 NT$200"); ui.waitFor("收款成功"); ui.press("完成")
        // 背景可能已经自己查到了，没查到就按一下
        ui.waitUntil("查到收到了", 10_000) { if (ui.shows("查詢結果")) runCatching { ui.tap("查詢結果") }; ui.shows("已經收到 NT$350") }; ui.shot("sale-left-paid"); assertEquals("没有作废收到的码", 0, till.voids.get()); assertEquals(1, till.records.size)
    }

    @Test fun `先收下一位之后查到没付旧码要作废`() {
        show(); till.qr = null; ui.press("不收了，換一種"); ui.waitFor("收款結果不明"); ui.press("先收下一位"); ui.waitFor("還不知道顧客付了沒有")
        till.qr = "PENDING"; ui.tap("查詢結果"); ui.waitUntil("提醒收起", WAIT_MS) { !ui.shows("還不知道顧客付了沒有") }; assertEquals(1, till.voids.get())
    }

    private fun unknown() { show(); till.qr = null; ui.press("不收了，換一種"); ui.waitFor("收款結果不明") }

    @Test fun `仍要离开回到这一单查到已付就不能再收`() {
        unknown(); ui.shot("sale-qr-leave"); ui.press("仍要離開"); ui.waitFor("收款方式"); ui.waitFor("還不知道顧客付了沒有"); ui.pickCash(); ui.type("350"); ui.can("確認收現金 NT$350"); ui.shot("sale-qr-left-cash")
        till.qr = "SUCCEEDED"; ui.waitUntil("查到已付", 20_000) { if (ui.shows("查詢結果")) runCatching { ui.tap("查詢結果") }; ui.shows("不用再收") }
        ui.shot("sale-qr-left-done"); assertFalse("现金也停用", ui.shows("確認收現金")); assertFalse(ui.shows("收款方式"))
        ui.press("完成"); ui.waitFor("收款成功"); ui.press("完成"); ui.waitFor("輸入收款金額"); assertFalse("提醒收起", ui.shows("已經收到 NT$350")); assertEquals(0, till.records.size); assertEquals(1, till.orders.size)
    }

    @Test fun `仍要离开后查到没付照常收`() {
        unknown(); ui.press("仍要離開"); ui.waitFor("收款方式"); till.qr = "PENDING"; ui.waitUntil("提醒收起", 20_000) { if (ui.shows("查詢結果")) runCatching { ui.tap("查詢結果") }; !ui.shows("還不知道顧客付了沒有") }
        ui.pickCash(); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款成功"); assertEquals(1, till.voids.get()); assertEquals(1, till.records.size)
    }

    @Test fun `同金额的下一位不会被旧码挡住`() {
        unknown(); ui.press("先收下一位"); ui.waitFor("還不知道顧客付了沒有"); ui.type("350"); ui.tap("開始收款"); ui.waitFor("收款方式"); till.qr = "SUCCEEDED"
        ui.waitUntil("查到已付", 20_000) { if (ui.shows("查詢結果")) runCatching { ui.tap("查詢結果") }; ui.shows("已經收到 NT$350") }
        assertTrue("下一位照常收", ui.shows("收款方式")); ui.pickCash(); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款成功"); assertEquals(1, till.records.size)
    }

    @Test fun `升级前留下的旧码还会提醒`() {
        kotlinx.coroutines.runBlocking { org.koin.core.context.GlobalContext.get().get<ai.neargo.pos.core.storage.SettingsRepository>().putString("pad_shown_qr", "PAY-OLD|S1|120|${System.currentTimeMillis()}") }
        ui.enterStore(); ui.openSale(); ui.waitFor("還不知道顧客付了沒有"); ui.waitFor("NT$120")
    }
}
