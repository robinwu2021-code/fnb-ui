package ai.neargo.pos.fnb

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 首页的版面与连线状态 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class HomeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { stopKoin(); TestApp.server.web.shutdown(); TestApp.reset() }

    @Test fun `宽屏左右两栏`() {
        ui.enterStore(); ui.waitFor("王老闆")
        val main = ui.onNodeWithText("我的權限").getUnclippedBoundsInRoot()
        val side = ui.onNodeWithText("換人／登出").getUnclippedBoundsInRoot()
        assertTrue("侧栏在右边：$main $side", side.left > main.right && side.left > 900.dp)
        ui.waitFor("可以"); ui.shot("home-1280")
    }

    @Test fun `宽屏我的 PIN 菜单留在右边`() {
        ui.enterStore(); ui.tap("我的 PIN"); ui.waitFor("目前無法讀取員工 PIN 設定")
        assertTrue("菜单还在", ui.shows("換人／登出"))
        assertFalse("内容换成 PIN", ui.shows("我的權限"))
        ui.shot("home-pin-1280")
    }

    @Test @Config(qualifiers = "zh-rTW-w800dp-h1280dp-port-xhdpi") fun `窄屏菜单一页 PIN 一页`() {
        ui.enterStore()
        assertFalse("窄屏管理首页只有菜单", ui.shows("我的權限"))
        ui.shot("home-800")
        ui.tap("我的 PIN"); ui.waitFor("目前無法讀取員工 PIN 設定")
        assertFalse("PIN 那一页没有菜单", ui.shows("換人／登出"))
        ui.shot("home-pin-800")
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitFor("換人／登出")
    }

    @Test fun `正式接线有班次和日结入口没有示范字样`() { ui.enterStore(); ui.waitFor("交班與錢箱"); ui.waitFor("日結"); assertFalse(ui.shows("示範資料")) }

    @Test fun `断网和恢复会跟着变`() {
        ui.waitFor("在線")
        TestApp.network.set(false); ui.waitFor("離線")
        TestApp.network.set(true); ui.waitFor("在線")
    }

    @Test fun `有网但服务没回应不算在线`() {
        ui.waitFor("在線")
        TestApp.reachable = false
        TestApp.network.set(false); ui.waitFor("離線")
        TestApp.network.set(true); ui.waitFor("服務暫不可用")
    }
}
