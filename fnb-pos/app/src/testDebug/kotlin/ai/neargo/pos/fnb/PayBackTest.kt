package ai.neargo.pos.fnb

import ai.neargo.pos.fnb.ui.sale.CheckoutDesk
import ai.neargo.pos.fnb.ui.sale.PayStep
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 付款页按返回：从哪一页来收的就回哪一页，那张帐单还在；只有从管理进来的快捷收款回管理 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class PayBackTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val desk get() = GlobalContext.get().get<CheckoutDesk>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    private fun systemBack() { ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle() }
    /** 页头左上角的返回箭头：没有字，是画面上第一个能按的东西 */
    private fun arrowBack() { ui.onAllNodes(hasClickAction()).onFirst().performClick(); ui.waitForIdle() }

    /** 2 號桌发起结帐，按收款进付款页 */
    private fun tableToPay() {
        val table = hasContentDescription(" 要結帳", substring = true)
        ui.waitUntil("等要结帐的桌", WAIT_MS) { ui.onAllNodes(table).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(table).onFirst().performClick(); ui.waitFor("加菜"); ui.tap("結帳"); ui.waitFor("發起結帳"); ui.tap("發起結帳")
        ui.waitUntil("等确认框或帐单", WAIT_MS) { ui.shows("仍要結帳") || ui.shows("OS0001") }; if (ui.shows("仍要結帳")) ui.tap("仍要結帳")
        ui.waitFor("OS0001"); ui.tap("收款 NT$418"); ui.waitFor("收款方式")
    }

    private fun onTheCheck() {
        ui.waitFor("取消結帳"); assertTrue("还是那张帐单", ui.shows("OS0001") && ui.shows("收款 NT$418"))
        assertFalse("没有去管理", ui.shows("換人／登出"))
    }

    @Test fun `从桌单进付款页按系统返回回到那张桌单`() { tableToPay(); systemBack(); onTheCheck() }

    @Test fun `从桌单进付款页按返回箭头回到那张桌单`() {
        tableToPay(); arrowBack(); onTheCheck()
        // 回去再按收款还是接得上，没有被上一趟卡住
        ui.tap("收款 NT$418"); ui.waitFor("收款方式"); ui.waitFor("炸醬麵 ×2")
    }

    @Test fun `收款码还在等时返回也回桌单，再按收款回到那张码`() {
        tableToPay(); ui.tap("顯示收款碼"); ui.tap("收款 NT$418")
        ui.await("码出来了") { desk.ui.value.step is PayStep.Show }
        val shown = desk.ui.value.step
        systemBack(); onTheCheck(); assertTrue("码还在等，没有因为返回断掉", desk.holding)
        // 码 1 秒后自己付掉，可能就付在这两步之间：那时帐单页已经回桌单等清台，没有「收款」可按
        runCatching { ui.onAllNodesWithText("收款 NT$418").onLast().performClick() }
        ui.await("回到那张码，或已经结清") { ui.shows("不收了") || ui.shows("完成") || ui.shows("清台") }
        assertTrue("是原来那张码或它已经付了", desk.ui.value.step === shown || desk.ui.value.step is PayStep.Paid)
    }

    /** 示范的码 1 秒后自己付掉。付在回到帐单之后：帐单页要自己重读、回桌单等清台，不能还留着「收款」 */
    @Test fun `回到帐单后码才付掉，帐单自己回桌单等清台`() {
        tableToPay(); ui.tap("顯示收款碼"); ui.tap("收款 NT$418")
        ui.await("码出来了") { desk.ui.value.step is PayStep.Show }
        systemBack(); ui.await("付了") { desk.ui.value.step is PayStep.Paid }
        ui.await("帐单页走了") { !ui.shows("取消結帳") }; ui.waitFor("清台"); assertFalse(ui.shows("收款 NT$418"))
    }

    /** 补收一按，脚手架就把右边那张收起来、清单重读，所以回来看到的是清单，那一张标着「結帳中」 */
    @Test fun `没结的帐单补收按返回回到订单的没结帐单`() {
        ui.waitFor("訂單"); ui.tap("訂單"); ui.waitFor("餐飲訂單"); ui.tap("沒結的帳單"); ui.waitForLoad()
        ui.tapPart("8 號桌 · #A011"); ui.waitFor("作廢帳單")
        fun atUnpaid() { ui.waitFor("6、7 號桌 · #A006"); assertFalse("没有去管理、桌台", ui.shows("換人／登出") || ui.shows("加菜")) }
        // 补收要先确认一次应收
        ui.tap("補收"); ui.tap("確認結帳 NT$470"); ui.waitFor("收款方式"); systemBack(); atUnpaid()
        ui.tapPart("8 號桌 · #A011"); ui.tap("繼續收款"); ui.waitFor("收款方式"); ui.tap("回帳單"); atUnpaid()
    }

    @Test fun `从管理进来的快捷收款返回仍回管理`() {
        ui.openSale(); systemBack(); ui.waitFor("換人／登出")
        ui.openSale(); arrowBack(); ui.waitFor("換人／登出")
    }
}
