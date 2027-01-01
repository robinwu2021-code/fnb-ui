package ai.neargo.pos.fnb

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 示范资料走一遍餐饮：开桌、点菜、送厨、结帐、收现金 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class DineDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    private fun table(state: String) = hasContentDescription(" $state", substring = true)
    private fun tapTable(state: String) {
        ui.waitUntil("等「$state」的桌", WAIT_MS) { ui.onAllNodes(table(state)).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(table(state)).onFirst().performClick()
    }

    @Test fun `桌台页`() { tapTable("用餐中"); ui.waitFor("加菜"); ui.shot("dine-floor") }

    @Test fun `开桌点菜送厨`() {
        tapTable("空桌"); ui.waitFor("開桌並點菜"); ui.shot("dine-open"); ui.tap("開桌並點菜")
        ui.waitFor("點左邊的菜加進來"); ui.shot("dine-menu")
        ui.tap("炸醬麵"); ui.waitFor("加入 NT$150"); ui.shot("dine-options"); ui.tap("加入 NT$150")
        ui.waitFor("未送出 1"); ui.shot("dine-picked"); ui.tap("送廚 1 道")
        ui.waitFor("結帳"); ui.waitFor("炸醬麵"); ui.shot("dine-sent")
    }

    @Test fun `结帐收现金后桌子变成待清台`() {
        ui.toManage(); ui.openShift(); ui.activity.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage(); ui.tap("桌台")
        tapTable("要結帳"); ui.waitFor("加菜"); ui.tap("結帳"); ui.waitFor("發起結帳"); ui.shot("dine-bill"); ui.tap("發起結帳")
        // 确认框是问过服务端才出来的，只看一眼会漏掉它
        ui.waitUntil("等确认框或帐单", WAIT_MS) { ui.shows("仍要結帳") || ui.shows("OS0001") }; if (ui.shows("仍要結帳")) ui.tap("仍要結帳")
        ui.waitFor("OS0001"); ui.shot("dine-settling"); ui.tap("收款 NT$418")
        ui.waitFor("收款方式"); ui.waitFor("炸醬麵 ×2"); ui.shot("dine-pay"); ui.pickCash(); ui.tap("剛好"); ui.tap("確認收現金 NT$418")
        ui.waitFor("完成"); ui.waitFor("炸醬麵 ×2"); ui.shot("dine-paid"); ui.tap("完成")
        ui.waitFor("桌台"); ui.waitUntil("2 號桌待清台", WAIT_MS) { ui.onAllNodes(hasContentDescription("2 待清台")).fetchSemanticsNodes().isNotEmpty() }; ui.waitFor("已清台"); ui.shot("dine-after-pay")
    }

    @Test fun `套餐只有外带不能点 才写外带`() {
        ui.waitFor("外帶 6"); ui.tap("外帶 6"); ui.waitFor("外帶點餐"); ui.tap("外帶點餐"); ui.waitFor("套餐"); ui.tap("套餐")
        ui.waitFor("外帶不能點這道"); assertFalse(ui.shows("暫時不能點"))
    }
}
