package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.PermCodes
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.sale.SettingsUnsureStore
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** 右下的按钮不在可滚动的区里，滚不了就直接按 */
fun PadRule.press(text: String) { waitFor(text); val n = onAllNodesWithText(text).onLast(); try { n.performScrollTo() } catch (_: AssertionError) { }; n.performClick() }
fun PadRule.can(text: String) = onAllNodesWithText(text).onLast().assertIsEnabled()
fun PadRule.cannot(text: String) = onAllNodesWithText(text).onLast().assertIsNotEnabled()

/** 本机设置一个进程共用：没结果的收款、班次、日结要清掉，不然下一个测试会接着处理 */
fun forgetSales() = runBlocking {
    val settings = GlobalContext.get().get<SettingsRepository>()
    val day = LocalDate.now(ZoneOffset.ofHours(8))
    val shifts = listOf("shift.current", "shift.report.last", "shift.closed", "shift.dayclose", "pad_shift_closing").flatMap { k -> listOf(k, "$k.S1", "$k.S2", "$k.$day", "$k.S1.$day", "$k.S2.$day", "$k.S1.M1", "$k.S2.M1") }
    (listOf(SettingsUnsureStore.COLLECTS, SettingsUnsureStore.CREATES, SettingsUnsureStore.QRS, "pad_shown_qr") + shifts).forEach { settings.putString(it, "") }
}

/** 选现金。有没有开班问到之前是灰的 */
fun PadRule.pickCash() { waitUntil("等「現金」能选", 6_000) { if (shows("確認收現金")) true else { runCatching { press("現金") }; false } } }

/** 从首页打开收款，权限读到之前入口是灰的 */
fun PadRule.openSale() {
    toManage()
    waitUntil("等「收款」能按", 6_000) { onAllNodes(hasText("收款") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    tap("收款"); waitFor("輸入收款金額")
}
fun PadRule.type(digits: String) = digits.forEach { d -> press(d.toString()) }
fun PadRule.toMethodsBlocked(digits: String) { openSale(); type(digits); tap("開始收款") }
fun PadRule.toMethods(digits: String) { openSale(); type(digits); tap("開始收款"); waitFor("收款方式") }

/** 正式接线、假服务端：收现金 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class CheckoutCashTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server
    private val till get() = server.till

    @After fun down() { forgetSales(); stopKoin(); server.web.shutdown(); TestApp.reset() }

    private fun cash(digits: String) { ui.enterStore(); ui.toMethods(digits); ui.pickCash() }
    private fun posts() = server.seen.count { it.method == "POST" && it.path == "/biz/payment/offline-records" }

    @Test fun `现金收一笔有找零`() {
        cash("350"); ui.shot("sale-cash-empty"); ui.type("500"); ui.waitFor("NT$150"); ui.shot("sale-cash")
        ui.press("確認收現金 NT$350"); ui.waitFor("收款成功"); ui.waitFor("NT$150"); ui.shot("sale-paid")
        assertEquals("记一笔", 1, till.records.size); assertEquals("付清", 35_000L, till.orders.values.single().paid)
        ui.press("完成"); ui.waitFor("輸入收款金額"); ui.cannot("開始收款")
    }

    @Test fun `没开班不能收现金收款码可以`() {
        server.drawer.shift = null; ui.enterStore(); ui.toMethods("350"); ui.waitFor("還沒開班，不能收現金"); ui.shot("sale-no-shift-real")
        ui.onAllNodesWithText("現金").onFirst().performClick(); ui.waitForIdle(); assertFalse(ui.shows("確認收現金")); assertEquals(0, posts())
        ui.press("顯示收款碼"); ui.can("收款 NT$350")
    }

    @Test fun `别家店没交的班不算这家开了班`() {
        ui.enterStore(); ui.openSale(); ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage()
        ui.tap("切換門店"); ui.tap("測試餐廳 · 信義店"); ui.toManage(); ui.waitFor("信義店"); ui.toMethods("350"); ui.waitFor("還沒開班，不能收現金")
    }

    @Test fun `问不到有没有开班只提醒不挡`() { server.drawer.down = true; cash("350"); ui.waitFor("未歸班現金"); ui.shot("sale-shift-unknown") }

    @Test fun `收得不够不能确认`() { cash("350"); ui.type("300"); ui.waitFor("不足 NT$50"); ui.cannot("確認收現金 NT$350") }

    @Test fun `连按只收一笔`() {
        till.slowMs = 400; cash("200"); ui.type("200")
        val b = ui.onAllNodesWithText("確認收現金 NT$200").onLast(); b.performClick(); runCatching { b.performClick(); b.performClick() }
        ui.waitFor("收款成功"); assertEquals(1, posts()); assertEquals(1, till.orders.size)
    }

    @Test fun `回应丢了显示结果不明只能查查到就不用再收`() {
        till.cash = FakeTill.Cash.Lost; till.canAsk = false; cash("350"); ui.type("500"); ui.press("確認收現金 NT$350")
        ui.waitFor("收款結果不明"); ui.waitFor("這一筆不能再收"); ui.shot("sale-unknown")
        assertFalse("不能再收", ui.shows("確認收現金")); assertFalse("不能换方式", ui.shows("收款方式"))
        val sent = posts(); till.canAsk = true
        ui.waitUntil("查得到结果", 20_000) { if (ui.shows("查詢結果")) runCatching { ui.onAllNodesWithText("查詢結果").onLast().performClick() }; ui.shows("已經記上了，不用再收") }
        ui.shot("sale-recorded"); ui.press("完成"); ui.waitFor("收款成功")
        assertEquals("没有重送", sent, posts()); assertEquals(1, till.records.size)
    }

    @Test fun `离开再回来结果不明还挡着`() {
        till.cash = FakeTill.Cash.Lost; till.canAsk = false; cash("350"); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款結果不明")
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage(); ui.tap("收款")
        ui.waitFor("收款結果不明"); assertFalse(ui.shows("確認收現金"))
    }

    @Test fun `先收下一位同金额也能收前面那笔还在提醒查到后不动新的单`() {
        till.cash = FakeTill.Cash.Lost; till.canAsk = false; cash("350"); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款結果不明"); ui.shot("sale-unknown-next")
        ui.press("先收下一位"); ui.waitFor("輸入收款金額"); ui.waitFor("NT$350"); ui.shot("sale-next-strip"); till.cash = FakeTill.Cash.Ok
        ui.type("350"); ui.tap("開始收款"); ui.waitFor("收款方式"); assertFalse(ui.shows("收款結果不明"))
        till.canAsk = true; ui.waitUntil("查到了", 20_000) { ui.shows("已經記上了") }; assertTrue("新的单还在", ui.shows("收款方式"))
        ui.pickCash(); ui.type("500"); ui.press("確認收現金 NT$350"); ui.waitFor("收款成功"); ui.waitFor("NT$150")
        assertEquals("各记各的", 2, till.records.size); assertEquals(2, till.orders.size)
    }

    @Test fun `先收下一位之后查到没记上还能补记`() {
        till.cash = FakeTill.Cash.Dropped; till.canAsk = false; cash("350"); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款結果不明"); ui.press("先收下一位")
        ui.waitFor("輸入收款金額"); till.cash = FakeTill.Cash.Ok; till.canAsk = true; ui.waitUntil("要处理", 20_000) { ui.shows("處理") }; ui.tap("處理"); ui.press("記上這筆 NT$350")
        ui.await("补记好") { till.records.size == 1 }; assertEquals("还是原来那张单", 35_000L, till.orders.values.single().paid); ui.waitFor("已經記上了"); ui.waitFor("輸入收款金額")
    }

    @Test fun `换了人之后同金额的一样挡着查到已记上要说出来`() {
        till.cash = FakeTill.Cash.Lost; till.canAsk = false; cash("350"); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款結果不明")
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage(); ui.tap("換人／登出"); ui.waitFor("下一位"); ui.tap("換人／登出")
        ui.tap("手機號碼"); ui.enterStore(); ui.toMethodsBlocked("350"); ui.waitFor("收款結果不明"); assertFalse(ui.shows("收款方式"))
        till.canAsk = true; till.cash = FakeTill.Cash.Ok; ui.waitUntil("查到了", 20_000) { ui.shows("已經記上了，不用再收") }; ui.shot("sale-recorded-strip")
        assertTrue(ui.shows("收款方式")); assertEquals(1, till.records.size)
        // 再收一笔一样的现金，会先问是不是下一位
        ui.pickCash(); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("這位是下一位顧客嗎"); assertEquals(1, till.records.size)
    }

    @Test fun `查到没记上就补记原来那张单`() {
        till.cash = FakeTill.Cash.Dropped; cash("350"); ui.type("350"); ui.press("確認收現金 NT$350")
        ui.waitFor("剛才沒有記上"); ui.shot("sale-missing"); till.cash = FakeTill.Cash.Ok
        ui.press("記上這筆 NT$350"); ui.waitFor("收款成功")
        assertEquals("还是同一张单", 1, till.orders.size); assertEquals(1, till.records.size)
    }

    @Test fun `转屏打好的金额和选的方式都在`() {
        cash("350"); ui.type("500"); ui.waitFor("NT$150")
        ui.runOnUiThread { ui.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        RuntimeEnvironment.setQualifiers("zh-rTW-w800dp-h1280dp-port-xhdpi"); ui.waitForIdle()
        assertEquals(Configuration.ORIENTATION_PORTRAIT, ui.activity.resources.configuration.orientation)
        ui.waitFor("NT$150"); ui.shot("sale-800"); ui.can("確認收現金 NT$350")
        ui.activityRule.scenario.recreate(); ui.waitFor("NT$150"); ui.can("確認收現金 NT$350")
    }

    @Test fun `断网不能收连回来就可以`() {
        cash("350"); ui.type("350"); ui.can("確認收現金 NT$350")
        TestApp.network.set(false); ui.waitFor("離線中，不能收款"); ui.waitFor("先選收款方式"); ui.cannot("先選收款方式"); ui.shot("sale-offline")
        TestApp.network.set(true); ui.waitFor("確認收現金 NT$350"); ui.can("確認收現金 NT$350"); assertEquals(0, posts())
    }

    @Test fun `收现金途中登入失效提醒先查订单不是说没收到`() {
        cash("350"); ui.type("350"); server.expiredOn = "/biz/payment/offline-records"; ui.press("確認收現金 NT$350")
        ui.waitFor("登入已過期"); ui.waitFor("請先查訂單"); ui.shot("sale-expired")
    }

    @Test fun `没有收款权限看不到入口`() {
        server.perms = """"owner":false,"perms":["${PermCodes.ORDER_CREATE}"]"""
        ui.enterStore(); ui.waitFor("不可以"); assertFalse(ui.onAllNodes(hasText("收款") and hasClickAction()).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `只有电子收款权限不能收现金`() {
        server.perms = """"owner":false,"perms":["${PermCodes.PAY_COLLECT}"]"""
        ui.enterStore(); ui.toMethods("100"); ui.waitFor("沒有權限"); ui.shot("sale-no-cash")
        ui.onAllNodesWithText("現金").onFirst().performClick(); ui.waitForIdle(); assertFalse(ui.shows("確認收現金"))
        assertFalse("没有终端就不显示", ui.shows("掃顧客付款碼")); assertTrue(ui.shows("還沒接刷卡機"))
    }

    @Test fun `令牌还是上一位的不能收款开着的收款页也会退出`() {
        ui.enterStore(); ui.openSale(); val staff = GlobalContext.get().get<StaffSession>()
        ui.runOnUiThread { staff.signIn(staff.current.value!!.copy(id = "M2", no = "1002", name = "林店員")) }
        ui.waitFor("重新登入"); ui.toManage(); ui.shot("sale-relogin"); ui.tap("收款"); ui.waitForIdle(); assertFalse(ui.shows("輸入收款金額"))
    }
}
