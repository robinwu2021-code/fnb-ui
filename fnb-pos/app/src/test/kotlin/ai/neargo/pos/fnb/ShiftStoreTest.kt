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
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.shift.ShiftLedger
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.fnb.ui.shift.ShiftClosing
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.koin.core.context.GlobalContext

/** 交班进行中、结果不明、换店、从旧版升级上来：班次不能丢，也不能混到别家店 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class ShiftStoreTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server
    private val drawer get() = server.drawer
    private val koin get() = GlobalContext.get()

    @After fun down() { forgetSales(); stopKoin(); server.web.shutdown(); TestApp.reset() }

    private fun home() { ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage() }
    private fun openPage(entry: String) { ui.waitUntil("等「$entry」能按", WAIT_MS) { ui.onAllNodes(hasText(entry) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }; ui.tap(entry) }
    private fun keys(digits: String) = digits.forEach { ui.onAllNodesWithText(it.toString()).onLast().performClick() }
    private fun closeShift() { ui.waitFor("NT$2,000"); ui.onAllNodesWithText("NT$1,000").onFirst().performScrollTo().performClick(); keys("2"); askClose() }
    private fun askClose() { ui.tap("交班結帳"); ui.waitFor("確認交班？"); ui.tap("交班結帳") }
    private fun switchTo(store: String) { ui.toManage(); openPage("切換門店"); ui.tap("測試餐廳 · $store"); ui.toManage(); ui.waitFor(store) }
    private fun put(key: String, value: String) = runBlocking { koin.get<SettingsRepository>().putString(key, value) }
    private fun kept(key: String) = runBlocking { koin.get<SettingsRepository>().getString(key) }.orEmpty()
    private fun report() = runBlocking { koin.get<ShiftLedger>().lastReport() }

    @Test fun `交班还没结果不能换店换人有结果就看报表`() {
        drawer.closeSlowMs = 3_000; ui.enterStore(); openPage("交班與錢箱"); closeShift(); ui.await("送出了") { drawer.closed.size == 1 }
        home(); ui.tap("切換門店"); ui.waitFor("正在交班，等有結果再換店、換人"); assertFalse(ui.shows("測試餐廳 · 信義店")); ui.shot("shift-hold"); ui.waitForIdle(); assertFalse("还没结果不能开新的班", ui.shows("開始營業"))
        home(); ui.tap("換人／登出"); assertFalse(ui.shows("換人或登出？"))
        ui.waitFor("班次已結帳"); assertFalse(koin.get<ShiftClosing>().busy.value); ui.shot("shift-hold-done")
        home(); openPage("切換門店"); ui.waitFor("測試餐廳 · 信義店"); assertEquals("只交一次", 1, server.count("/biz/cash-shift/close"))
    }

    @Test fun `没交成班还在能重试也能离开`() {
        drawer.close = FakeDrawer.Close.Dropped; ui.enterStore(); openPage("交班與錢箱"); closeShift()
        ui.waitFor("上次交班沒有完成"); ui.shot("shift-retry"); assertFalse(koin.get<ShiftClosing>().busy.value)
        home(); openPage("切換門店"); ui.waitFor("測試餐廳 · 信義店"); ui.tap("測試餐廳 · 西門店"); ui.toManage()
        drawer.close = FakeDrawer.Close.Ok; openPage("交班與錢箱"); ui.waitFor("上次交班沒有完成"); askClose(); ui.waitFor("班次已結帳"); assertNull(drawer.shift)
    }

    @Test fun `交成了但回应丢了报表补得回来`() {
        drawer.close = FakeDrawer.Close.Lost; ui.enterStore(); openPage("交班與錢箱"); closeShift()
        ui.waitFor("這一班已經交了，但這台平板沒有留下報表"); ui.shot("shift-lost"); assertFalse(koin.get<ShiftClosing>().busy.value)
        drawer.close = FakeDrawer.Close.Ok; ui.tap("重試"); ui.waitFor("班次已結帳"); ui.shot("shift-recovered"); assertEquals("只有一班", 1, drawer.closed.size); assertEquals(2000L, report()?.countedYuan)
        home(); openPage("交班與錢箱"); ui.waitFor("開始營業")
    }

    @Test fun `报表补不回来也能离开开新的班`() {
        drawer.close = FakeDrawer.Close.Lost; ui.enterStore(); openPage("交班與錢箱"); closeShift(); ui.waitFor("沒有留下報表"); drawer.close = FakeDrawer.Close.Down; ui.tap("重試"); ui.waitFor("沒有留下報表")
        home(); openPage("交班與錢箱"); ui.waitFor("開始營業")
    }

    @Test fun `交到一半登入结束再登入看得到结果`() {
        drawer.closeSlowMs = 1_500; ui.enterStore(); openPage("交班與錢箱"); closeShift(); ui.await("送出了") { drawer.closed.size == 1 }
        ui.runOnUiThread { koin.get<SessionFlow>().signOut() }; ui.waitFor("忘記密碼"); assertFalse("不挡登入", koin.get<ShiftClosing>().busy.value)
        ui.tap("手機號碼"); ui.enterStore(); ui.toManage(); openPage("交班與錢箱"); ui.waitFor("班次已結帳"); ui.shot("shift-after-login")
        home(); openPage("交班與錢箱"); ui.waitFor("開始營業")
    }

    @Test fun `甲店没交班换到乙店能开班换回甲店班还在`() {
        ui.enterStore(); openPage("交班與錢箱"); ui.waitFor("NT$2,000"); home(); switchTo("信義店")
        openPage("交班與錢箱"); ui.waitFor("開始營業"); keys("3000"); ui.tap("開始營業"); ui.await("乙店开好班") { server.drawer2.shift?.opening == 300_000L }; ui.waitFor("NT$3,000"); home()
        switchTo("西門店"); openPage("交班與錢箱"); ui.waitFor("NT$2,000"); assertEquals("CS-0", drawer.shift?.no); assertFalse(ui.shows("NT$3,000"))
    }

    @Test fun `甲店交班日结后乙店看不到甲店报表也能日结`() {
        ui.enterStore(); openPage("交班與錢箱"); closeShift(); ui.waitFor("班次已結帳"); ui.tap("日結"); ui.waitFor("確認日結"); ui.confirmDayEnd(); ui.waitFor("今天已日結"); home()
        assertEquals("S1", report()?.storeNo); switchTo("信義店"); assertNull("乙店没有甲店的报表", report())
        openPage("交班與錢箱"); ui.waitFor("開始營業"); assertFalse(ui.shows("班次已結帳")); home()
        openPage("日結"); ui.waitFor("確認日結"); ui.confirmDayEnd(); ui.waitFor("今天已日結"); assertTrue(server.drawer2.dayClosed); home()
        switchTo("西門店"); assertEquals("S1", report()?.storeNo)
    }

    @Test fun `升级前没交的班还在也不会跑到别家店`() {
        put("shift.current", """{"id":"old-1","staffId":"M1","staffName":"王老闆","deviceName":"T","openedAtMs":${System.currentTimeMillis()},"floatYuan":2000,"shiftNo":"CS-0","storeNo":"S1"}""")
        ui.enterStore(); switchTo("信義店"); openPage("交班與錢箱"); ui.waitFor("開始營業"); home()
        switchTo("西門店"); openPage("交班與錢箱"); ui.waitFor("NT$2,000"); assertTrue(kept("shift.current.S1").contains("CS-0")); assertEquals("", kept("shift.current"))
    }

    @Test fun `更早没上传的班要先确认是不是这家店的`() {
        drawer.shift = null
        put("shift.current", """{"id":"old-2","staffId":"M1","staffName":"王老闆","deviceName":"T","openedAtMs":${System.currentTimeMillis()},"floatYuan":2000}""")
        ui.enterStore(); openPage("交班與錢箱"); ui.waitFor("確認是這家店的班"); ui.shot("shift-old"); assertEquals("不自动上传", 0, server.count("/biz/cash-shift/open"))
        assertTrue(kept("shift.current.S1").contains("old-2"))
    }
}
