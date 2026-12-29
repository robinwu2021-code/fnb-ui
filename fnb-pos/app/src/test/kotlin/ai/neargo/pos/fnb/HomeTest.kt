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

    @Test @Config(qualifiers = "zh-rTW-w800dp-h1280dp-port-xhdpi") fun `窄屏侧栏收到底部`() {
        ui.enterStore()
        val main = ui.onNodeWithText("我的權限").getUnclippedBoundsInRoot()
        val side = ui.onNodeWithText("換人／登出").getUnclippedBoundsInRoot()
        assertTrue("侧栏在下面：$main $side", side.top > main.bottom)
        ui.shot("home-800")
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
