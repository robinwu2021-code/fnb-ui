package ai.neargo.pos.fnb

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 示范资料走一遍訂單和帳務：餐饮订单、收款单退款、付款后退菜、退款单、异常、没结的帐单、日结、日报、赠菜、待同步 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class OrdersDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    private fun orders(page: String) { ui.waitFor("訂單"); ui.tap("訂單"); ui.waitFor("餐飲訂單"); ui.tap(page) }
    private fun books(page: String) { ui.toManage(); ui.waitFor(page); ui.onNodeWithText(page).performScrollTo(); ui.tap(page) }

    @Test fun `餐饮订单`() { orders("餐飲訂單"); ui.waitFor("左邊點一張單，看明細"); ui.waitForLoad(); ui.shot("ord-food"); ui.tapPart("9 號桌"); ui.waitFor("去這張桌"); ui.shot("ord-food-open"); ui.tap("去這張桌"); ui.waitFor("加菜") }
    @Test fun `收款单`() { orders("收款單"); ui.waitForLoad(); ui.shot("ord-store"); ui.tapPart("鮮乳 936ml"); ui.waitForLoad(); ui.shot("ord-store-open"); ui.waitFor("付款方式") }
    @Test fun `收款单退款`() {
        orders("收款單"); ui.waitForLoad(); ui.tapPart("鮮乳 936ml"); ui.waitFor("補印"); ui.tap("退款"); ui.waitFor("全選"); ui.shot("ord-refund-pick")
        ui.tap("全選"); ui.tap("下一步"); ui.waitFor("確認退款"); ui.tap("商品瑕疵"); ui.shot("ord-refund-confirm"); ui.tap("確認退款"); ui.waitFor("回訂單"); ui.waitForLoad(); ui.shot("ord-refund-done")
        assertTrue(ui.shows("退款完成") || ui.shows("已退款"))
    }
    @Test fun `付款后退菜`() { orders("付款後退菜"); ui.tapPart("牛肉麵×2"); ui.waitFor("可退 2 份"); ui.tap("上錯"); ui.onAllNodesWithContentDescription("增加").onFirst().performClick(); ui.waitForIdle(); ui.shot("ord-return"); ui.tap("送出退菜申請"); ui.waitFor("待審") }
    @Test fun `退款单`() { orders("退款單"); ui.waitFor("改日期"); ui.tapPart("衛生紙"); ui.waitFor("退款完成"); ui.waitForLoad(); ui.shot("ord-refunds") }
    @Test fun `订单异常`() { orders("訂單異常"); ui.waitFor("左邊點一筆，看怎麼處理"); ui.waitForLoad(); ui.shot("ord-exc"); ui.tapPart("沒送到廚房"); ui.waitForLoad(); ui.shot("ord-exc-open") }
    @Test fun `没结的帐单`() { orders("沒結的帳單"); ui.waitForLoad(); ui.shot("ord-unpaid"); ui.tapPart("沒結帳"); ui.waitFor("作廢帳單"); ui.waitForLoad(); ui.shot("ord-unpaid-open"); ui.tap("作廢帳單"); ui.waitFor("作廢這張帳單？") }
    @Test fun `餐饮日结`() { books("餐飲日結"); ui.waitFor("實收"); ui.waitForLoad(); ui.shot("book-day"); ui.tap("去收款"); ui.waitFor("P032") }
    @Test fun `餐饮日报`() { books("餐飲日報"); ui.waitFor("點單"); ui.waitForLoad(); ui.shot("book-report"); ui.tapPart("贈送"); ui.waitFor("贈菜紀錄"); ui.waitForLoad(); ui.shot("book-gifts-day") }
    @Test fun `赠菜纪录`() { books("贈菜紀錄"); ui.waitForLoad(); ui.shot("book-gifts") }
    @Test fun `离线与待同步`() { books("離線與待同步"); ui.waitFor("立即同步"); ui.waitForLoad(); ui.shot("book-sync") }
}
