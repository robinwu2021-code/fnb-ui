package ai.neargo.pos.fnb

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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** 正式接线的班次，走真的 HTTP、假的服务端：和收款接在一起 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class ShiftRealTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server
    private val drawer get() = server.drawer

    @After fun down() { forgetSales(); stopKoin(); server.web.shutdown(); TestApp.reset() }

    private fun keys(digits: String) = digits.forEach { ui.onAllNodesWithText(it.toString()).onLast().performClick() }
    private fun home() { ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage() }
    private fun openPage(entry: String) { ui.waitUntil("等「$entry」能按", WAIT_MS) { ui.onAllNodes(hasText(entry) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }; ui.tap(entry) }
    private fun pieces(face: String, n: String) { ui.onAllNodesWithText(face).onFirst().performScrollTo().performClick(); keys(n) }

    @Test fun `开班收现金交班日结接得起来`() {
        drawer.shift = null; ui.enterStore(); openPage("交班與錢箱"); ui.waitFor("開始營業"); keys("2000"); ui.tap("開始營業"); ui.await("服务端开好班") { drawer.shift?.opening == 200_000L }
        ui.waitFor("NT$2,000"); home()
        ui.openSale(); ui.type("350"); ui.tap("開始收款"); ui.waitFor("收款方式"); ui.pickCash(); ui.type("350"); ui.press("確認收現金 NT$350"); ui.waitFor("收款成功"); ui.press("完成"); home()
        openPage("交班與錢箱"); ui.waitFor("NT$2,350"); ui.shot("real-shift")
        pieces("NT$1,000", "2"); pieces("NT$100", "3"); pieces("NT$50", "1"); ui.tap("交班結帳"); ui.waitFor("確認交班？"); ui.tap("交班結帳"); ui.waitFor("班次已結帳"); ui.shot("real-report")
        assertNull(drawer.shift); assertEquals(235_000L, drawer.closed.single().counted); assertEquals("没有短少", 235_000L, drawer.closed.single().expected)
        assertNotNull("开班要带设备号", server.seen.first { it.path == "/biz/cash-shift/open" }.getHeader("X-Device-Id"))
        ui.tap("日結"); ui.waitFor("確認日結"); ui.confirmDayEnd(); ui.waitFor("今天已日結"); assertTrue(drawer.dayClosed); ui.shot("real-day")
    }

    @Test fun `已经在别处开好的班打开就看得到`() { ui.enterStore(); openPage("交班與錢箱"); ui.waitFor("NT$2,000"); ui.waitFor("點鈔對帳"); assertEquals(0, server.count("/biz/cash-shift/open")) }

    @Test fun `还有班没交不能日结`() { ui.enterStore(); openPage("日結"); ui.waitFor("確認日結"); ui.onAllNodesWithText("確認日結").onLast().assertIsNotEnabled(); assertEquals(0, server.count("/biz/day-close/create")) }

    /** 结了当天就不能再开班、收现金：按一下只问，不结 */
    @Test fun `按日结先问一次，取消不结，确认才结`() {
        drawer.shift = null; ui.enterStore(); openPage("日結"); ui.waitFor("確認日結"); ui.tap("確認日結")
        ui.waitFor("確認日結？"); ui.waitFor("當天不能再開班，也不能再收現金")
        assertTrue("写明结的是哪一天", ui.shows(LocalDate.now(ZoneOffset.ofHours(8)).toString()))
        assertEquals("只是问，还没结", 0, server.count("/biz/day-close/create")); ui.shotDialog("day-end-ask")
        ui.tap("取消"); ui.waitForIdle(); assertFalse("框收起来了", ui.shows("確認日結？"))
        assertEquals("取消不结", 0, server.count("/biz/day-close/create")); assertFalse(drawer.dayClosed)
        ui.onAllNodesWithText("確認日結").onLast().assertIsEnabled()
        ui.confirmDayEnd(); ui.waitFor("今天已日結"); assertTrue(drawer.dayClosed)
        assertEquals("确认后才结，只结一次", 1, server.count("/biz/day-close/create"))
    }

    @Test fun `断网不能交班连回来可以`() {
        ui.enterStore(); openPage("交班與錢箱"); ui.waitFor("NT$2,000"); pieces("NT$1,000", "2"); ui.onAllNodesWithText("交班結帳").onLast().assertIsEnabled()
        TestApp.network.set(false); ui.waitFor("離線"); ui.waitForIdle(); ui.onAllNodesWithText("交班結帳").onLast().assertIsNotEnabled()
        TestApp.network.set(true); ui.waitUntil("又能交班", WAIT_MS) { runCatching { ui.onAllNodesWithText("交班結帳").onLast().assertIsEnabled() }.isSuccess }
    }
}
