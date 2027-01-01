package ai.neargo.pos.fnb

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 示范模式下把班次走一遍：脚手架的规则一行没改，只有平板的接法和画面是自己的 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class ShiftDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    @Test fun `开班到日结走得完`() {
        ui.waitFor("示範資料"); ui.toManage(); ui.shot("demo-home")
        ui.openShiftPage(); ui.waitFor("開始營業"); ui.disabled("開始營業"); ui.shot("shift-open")
        ui.pad("2000"); ui.tap("開始營業"); ui.waitFor("NT$5,250")
        ui.disabled("交班結帳"); ui.waitFor("還沒點鈔")
        ui.countExact(); ui.shot("shift-count"); ui.closeShift()
        ui.waitFor("班次已結帳"); ui.waitFor("NT$5,830"); ui.waitFor("日結"); ui.shot("shift-report")
        ui.tap("日結"); ui.waitFor("確認日結"); ui.shot("day-end")
        ui.confirmDayEnd(); ui.waitFor("今天已日結"); ui.shot("day-end-done")
    }

    @Test fun `记了现金进出应有金额跟着变且点到一半的张数还在`() {
        ui.openShift(); ui.countExact()
        ui.cashIoTab(); ui.waitFor("本班紀錄"); ui.pad("300"); ui.tap("零錢補充"); ui.shot("shift-cash-io"); ui.tap("確認")
        ui.waitFor("NT$5,550")
        ui.tap("點鈔對帳"); ui.waitFor("× 5"); ui.waitFor("× 2")
        ui.waitFor("−NT$300")
        ui.waitFor("請說明原因"); ui.disabled("交班結帳")
        ui.tap("待查"); ui.enabled("交班結帳"); ui.shot("shift-diff")
    }

    @Test fun `班中点钞只留纪录离开再回来还在`() {
        ui.openShift(); ui.countExact(); ui.tap("確認點鈔"); ui.waitFor("已記錄")
        ui.activity.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.toManage(); ui.openShiftPage(); ui.waitFor("× 5"); ui.enabled("交班結帳")
    }

    @Test fun `点到一半回首页或画面重建张数都还在`() {
        ui.openShift(); ui.countExact()
        ui.activity.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.toManage(); ui.openShiftPage(); ui.waitFor("× 5"); ui.enabled("交班結帳")
        ui.activityRule.scenario.recreate()
        ui.waitFor("× 5"); ui.enabled("交班結帳"); ui.closeShift(); ui.waitFor("班次已結帳")
    }
}
