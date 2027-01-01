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

/** 先付后吃的门店：点空桌不开桌，直接到先付点菜，下单后是待收款的先付单 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = PrepayTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class PrepayStoreTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    @Test fun `空桌直接先付点菜 下单后去收款`() {
        val free = hasContentDescription(" 空桌", substring = true)
        ui.waitUntil("等空桌", WAIT_MS) { ui.onAllNodes(free).fetchSemanticsNodes().isNotEmpty() }
        ui.waitFor("先付單 3"); ui.onAllNodes(free).onFirst().performClick()
        ui.waitFor("點左邊的菜加進來"); assertFalse("先付店不该是送厨", ui.shows("送廚 0 道"))
        ui.tap("炸醬麵"); ui.waitFor("加入 NT$150"); ui.tap("加入 NT$150")
        ui.waitFor("下單 NT$150"); ui.tap("下單 NT$150"); ui.waitFor("收款 NT$150"); ui.shot("dine-prepay")
    }

    @Test fun `先付点到一半退出来 菜还在 下单后就不留`() {
        ui.tapTable(" 空桌"); ui.pickNoodle(); ui.waitFor("下單 NT$150"); ui.tap("返回"); ui.waitFor("更多工作")
        ui.tapTable(" 空桌"); ui.waitFor("上次沒送出的菜還在"); ui.tapWhenOn("下單 NT$150"); ui.waitFor("收款 NT$150")
        ui.sysBack(); ui.waitFor("更多工作"); ui.tap("桌台"); ui.tapTable(" 空桌"); ui.waitFor("點左邊的菜加進來")
    }
}
