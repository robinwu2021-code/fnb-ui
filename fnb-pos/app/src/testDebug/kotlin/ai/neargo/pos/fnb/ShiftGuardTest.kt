package ai.neargo.pos.fnb

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 班次页被挡下来的时候：批次没结成、断网、没有权限，还有窄屏 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class ShiftGuardTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    @Test fun `刷卡批次没结成班还在再按一次就好`() {
        DemoTestApp.batch.failTimes = 1
        ui.openShift(); ui.countExact(); ui.closeShift()
        ui.waitFor("請重試"); ui.shot("shift-batch-failed"); ui.enabled("交班結帳")
        ui.closeShift(); ui.waitFor("班次已結帳")
    }

    @Test fun `断网不能交班连回来就可以`() {
        ui.openShift(); ui.countExact(); ui.enabled("交班結帳")
        DemoTestApp.network.set(false); ui.waitFor("離線"); ui.disabled("交班結帳"); ui.shot("shift-offline")
        DemoTestApp.network.set(true); ui.waitFor("在線"); ui.waitFor("× 5"); ui.enabled("交班結帳")
    }

    @Test fun `收银员没有日结入口也不能取钱但能存`() {
        ui.toManage(); ui.tap("換人／登出"); ui.waitFor("換人或登出？"); ui.tap("換人／登出"); ui.waitFor("更多工作"); ui.toManage(); ui.waitFor("示範收銀")
        ui.waitFor("交班與錢箱"); assertTrue("收银员看不到日结", ui.onAllNodesWithText("日結").fetchSemanticsNodes().isEmpty())
        ui.openShift(); ui.cashIoTab(); ui.tap("從錢箱取出"); ui.pad("100"); ui.tap("雜支"); ui.waitFor("目前帳號沒有使用權限"); ui.disabled("確認"); ui.shot("shift-cashier-out")
        ui.tap("存入錢箱"); ui.tap("零錢補充"); ui.enabled("確認"); ui.tap("確認"); ui.waitFor("NT$5,350")
    }

    @Test @Config(qualifiers = "zh-rTW-w800dp-h1280dp-port-xhdpi") fun `窄屏数字和交班在底部报表看得到现金对帐`() {
        ui.openShift(); ui.shot("shift-800")
        val keys = ui.onNodeWithText("NT$1,000").getUnclippedBoundsInRoot(); val go = ui.onNodeWithText("交班結帳").getUnclippedBoundsInRoot()
        assertTrue("交班在下面：$keys $go", go.top > keys.bottom)
        ui.countExact(); ui.closeShift(); ui.waitFor("班次已結帳"); ui.waitFor("錢箱應有"); ui.waitFor("日結"); ui.shot("shift-report-800")
    }
}
