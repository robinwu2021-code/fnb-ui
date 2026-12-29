package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.hardware.ScanHub
import android.os.SystemClock
import android.view.KeyCharacterMap
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 示范模式：扫顾客付款码。正式接口要刷卡机，这里只验画面和「不会多扣」 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class CheckoutScanTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val pays get() = DemoTestApp.scans

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    private fun scanPage() { ui.toMethods("350"); ui.press("掃顧客付款碼"); ui.press("收款 NT$350"); ui.waitFor("請掃顧客的付款碼") }

    /** 扫描枪：很快打一串字，最后按回车 */
    private fun gun(code: String) = ui.runOnUiThread {
        var at = SystemClock.uptimeMillis()
        val keys = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(code.toCharArray())!!.toList().filter { it.action == KeyEvent.ACTION_DOWN }.map { it.keyCode } + KeyEvent.KEYCODE_ENTER
        keys.forEach { k -> at += 5; ui.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, k, 0)); ui.activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_UP, k, 0)) }
    }

    @Test fun `扫描枪扫一次收一笔连扫也只送一次`() {
        scanPage(); ui.shot("sale-scan"); gun("281234567890123456"); gun("281234567890123456"); ui.waitFor("收款成功"); ui.shot("sale-scan-paid"); assertEquals(listOf("281234567890123456"), pays.map { it.first })
    }

    @Test fun `处理中扫到别的码不理`() {
        scanPage(); val hub = GlobalContext.get().get<ScanHub>()
        ui.runOnUiThread { hub.emit("281111111111111111") }; ui.waitFor("正在確認付款"); ui.runOnUiThread { hub.emit("282222222222222222") }
        ui.waitFor("收款成功"); assertEquals(1, pays.size)
    }

    @Test fun `逾时后只能查用原来的码和键`() {
        DemoTestApp.scanFail = AppResult.Err(AppFailure(FailureKind.Timeout, "timeout")); scanPage(); gun("281234567890123456")
        ui.waitFor("收款結果不明"); ui.shot("sale-scan-unknown"); gun("289999999999999999"); ui.waitForIdle(); assertEquals("别的码不收", 1, pays.size)
        assertFalse(ui.shows("換一種"))
        DemoTestApp.scanFail = null; ui.press("查詢結果"); ui.waitFor("收款成功")
        assertEquals(2, pays.size); assertEquals("同一个码、同一把键", 1, pays.distinct().size)
    }

    @Test fun `明确失败可以换方式`() { scanPage(); gun("281234567890120000"); ui.waitFor("沒有收到錢"); ui.shot("sale-scan-failed"); ui.press("換一種方式"); ui.waitFor("收款方式") }

    @Test fun `没开班不能收现金开了班可以`() {
        ui.toMethods("350"); ui.waitFor("還沒開班，不能收現金"); ui.shot("sale-no-shift"); ui.press("去開班"); ui.waitFor("開始營業"); ui.pad("2000"); ui.tap("開始營業"); ui.waitFor("NT$5,250")
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.waitFor("輸入實收"); ui.press("現金"); ui.waitFor("找零"); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款成功")
    }

    @Test fun `收银员没有电子收款权限只能收现金`() {
        ui.toManage(); ui.tap("換人／登出"); ui.waitFor("換人或登出？"); ui.tap("換人／登出"); ui.waitFor("更多工作"); ui.toManage(); ui.waitFor("示範收銀")
        ui.toMethods("100"); ui.waitFor("沒有權限"); ui.shot("sale-cashier")
    }
}
