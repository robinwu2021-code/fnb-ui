package ai.neargo.pos.fnb

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/**
 * 画面上不露出人员编号（联调 P-9）：后端只给编号、没给姓名的地方，照本机名册换成姓名。
 * 假服务端的名册有两个人：M1 王老闆（登入的人）、M2 林店員。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class StaffNameTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server
    private val back get() = server.refunds
    private val drawer get() = server.drawer

    @After fun down() { forgetSales(); stopKoin(); server.web.shutdown(); TestApp.reset() }

    private fun orders(page: String) { ui.tap("訂單"); ui.waitFor("餐飲訂單"); ui.onAllNodesWithText(page).onFirst().performClick() }
    /** 退过一笔，退款人只有编号 [by] */
    private fun refunded(by: String) {
        back.refunder = """"operatorNo":"$by""""; back.done += FakeRefunds.Refund("SRF1", back.bills[0], "k1", 20_000, "商品瑕疵")
    }

    @Test fun `收款单的收银员只有编号时写姓名`() {
        back.cashierNo = "M2"; ui.enterStore(); orders("收款單")
        ui.waitFor("滷肉飯便當"); ui.onAllNodes(hasText("滷肉飯便當", substring = true)).onFirst().performClick()
        ui.waitFor("收銀員"); ui.waitFor("林店員"); assertFalse("不露出编号", ui.shows("M2"))
    }

    @Test fun `日结上别人开的班写姓名`() {
        drawer.shift = null
        drawer.closed += FakeDrawer.Shift("CS-9", 100_000, 0).apply { counted = 100_000; expected = 100_000; by = "M2" }
        ui.enterStore()
        ui.waitUntil("等「日結」能按", WAIT_MS) { ui.onAllNodes(hasText("日結") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        ui.tap("日結"); ui.waitFor("確認日結"); ui.waitFor("林店員"); assertFalse("不露出编号", ui.shows("· M2"))
    }

    @Test fun `退款单的退款人只有编号时写姓名`() {
        refunded("M2"); ui.enterStore(); orders("退款單"); ui.waitFor("林店員"); assertFalse("不露出编号", ui.shows("M2"))
    }

    /** 店主用登录帐号做的退款，后端记的是帐号编号（MLG…），名册里没有这种编号：换不了，照原样 */
    @Test fun `名册里没有的编号照原样`() { refunded("MLG0001"); ui.enterStore(); orders("退款單"); ui.waitFor("MLG0001") }
}
