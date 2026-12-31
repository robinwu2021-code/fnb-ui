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

/** 分开付（C5）的页面还没做：服务端开了开关，平板也不能给一个按了会弹回桌台的入口 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class NoSplitPayTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    @Test fun `没有分开付的页面就没有入口`() {
        val table = hasContentDescription(" 要結帳", substring = true)
        ui.waitUntil("等要结帐的桌", WAIT_MS) { ui.onAllNodes(table).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(table).onFirst().performClick(); ui.waitFor("加菜")
        ui.tap("更多"); ui.waitFor("轉台"); assertFalse("更多里", ui.shows("分開付"))
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.tap("結帳"); ui.waitFor("發起結帳"); ui.tap("發起結帳"); ui.waitFor("取消結帳"); assertFalse("帐单页", ui.shows("分開付"))
    }
}
