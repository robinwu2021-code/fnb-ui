package ai.neargo.pos.fnb


import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/** 直向没有右栏：桌号、已选的菜、备注也要看得到 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = StagedDineApp::class, qualifiers = "zh-rTW-w800dp-h1280dp-port-xhdpi")
class MenuPortraitTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset(); StagedDine.reset() }

    @Test fun `直向点菜看得到桌号和已选`() {
        ui.tapTable("5 用餐中"); ui.waitFor("加菜"); ui.tap("加菜"); ui.pickNoodle()
        ui.tap("看已選 1"); ui.waitFor("未送出 1"); ui.waitFor("整單備註"); ui.shot("dine-port-picks")
        ui.minus(); ui.waitFor("點左邊的菜加進來"); ui.sysBack(); ui.waitFor("更多工作")
        assertTrue(StagedDine.sent.isEmpty()); assertFalse(ui.shows("點了沒送廚"))
    }
}
