package ai.neargo.pos.fnb

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 示范资料走一遍桌台以外的餐饮页：厨房、待上菜、退菜、候位、沽清、赠送、并台、拆单、设定 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class DineWorkDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    private fun work(item: String) { ui.waitFor("更多工作"); ui.onNodeWithText("更多工作", substring = true).performClick(); ui.waitFor(item); ui.tap(item) }
    private fun dining(more: String) {
        val table = hasContentDescription("5 用餐中", substring = true)
        ui.waitUntil("5 號桌", WAIT_MS) { ui.onAllNodes(table).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(table).onFirst().performClick(); ui.waitFor("加菜"); ui.tap("更多"); ui.waitFor("轉台")
        ui.onNodeWithText(more).performScrollTo(); ui.waitForIdle(); ui.tap(more)
    }

    @Test fun `出品看板与待上菜`() {
        ui.waitFor("更多工作"); ui.tap("廚房"); ui.waitFor("出品看板"); ui.waitFor("開始"); ui.shot("dine-kitchen")
        ui.tap("待上菜"); ui.waitFor("全選"); ui.shot("dine-pass")
    }
    /** 这几个字在画面上每一处都整颗看得到：没有被截掉、也没有挤成两行只露一行 */
    private fun whole(vararg words: String) = words.forEach { w ->
        val nodes = ui.onAllNodesWithText(w, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("画面上有「$w」", nodes.isNotEmpty())
        nodes.forEach { n ->
            val laid = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!(laid)
            // 只许一行的字放不下时，排版只留第一行、后面的字不画：看这一行是不是把字都装下了
            val l = laid.single(); val shown = l.getLineEnd(l.lineCount - 1, visibleEnd = true)
            assertTrue("「$w」被截了，只画出 $shown 个字", !l.multiParagraph.didExceedMaxLines && shown == w.length)
        }
    }

    /** 英文、阿拉伯文的字比中文宽：票上的按钮一排放不下就分两行，不能截成「Star」「Don」 */
    @Test @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi") fun `英文厨房票的按钮不截字`() {
        ui.waitFor("Kitchen"); ui.tap("Kitchen"); ui.waitFor("Start"); ui.shot("dine-kitchen-en"); whole("Problem", "Start", "Done")
    }
    @Test @Config(qualifiers = "ar-w1280dp-h800dp-land-xhdpi") fun `阿拉伯文厨房票的按钮不截字`() {
        ui.waitFor("المطبخ"); ui.tap("المطبخ"); ui.waitFor("بدء"); ui.shot("dine-kitchen-ar"); whole("مشكلة", "بدء", "تم")
    }
    @Test fun `繁体厨房票的按钮还是一排`() {
        ui.waitFor("更多工作"); ui.tap("廚房"); ui.waitFor("開始"); whole("有問題", "開始", "完成")
        fun all(w: String) = ui.onAllNodesWithText(w).fetchSemanticsNodes().map { it.boundsInRoot }
        val done = all("完成")
        all("有問題").forEach { lead -> assertTrue("「有問題」和「完成」同一排：$lead $done", done.any { it.top == lead.top && it.left > lead.right }) }
    }
    @Test fun `退菜申请`() { work("退菜申請"); ui.waitFor("待審"); ui.shot("dine-returns") }
    @Test fun `候位取号叫号`() {
        work("候位"); ui.waitFor("叫下一組"); ui.shot("dine-queue"); ui.tap("取號"); ui.waitFor("手機（選填"); ui.shot("dine-queue-new")
    }
    @Test fun `沽清`() { work("沽清"); ui.waitFor("按一下菜名就沽清"); ui.tap("酸梅湯"); ui.waitFor("今天已沽清 2"); ui.shot("dine-soldout") }
    @Test fun `服务提醒`() { work("服務提醒"); ui.waitFor("待處理"); ui.shot("dine-notices") }
    @Test fun `使用纪录`() { work("桌台使用紀錄"); ui.waitFor("左邊點一筆"); ui.waitForLoad(); ui.shot("dine-usage") }
    @Test fun `赠送`() { dining("贈送"); ui.waitFor("老客人"); ui.shot("dine-gift") }
    @Test fun `并台`() { dining("併台"); ui.waitFor("左邊選要併過來的桌"); ui.shot("dine-merge") }
    @Test fun `拆单`() { dining("拆單"); ui.waitFor("拆到"); ui.shot("dine-divide") }
    @Test fun `操作纪录`() { dining("操作紀錄"); ui.waitFor("最新的在最上面"); ui.waitForLoad(); ui.shot("dine-records") }
    @Test fun `点餐设定三页`() {
        ui.toManage(); ui.tap("點餐設定"); ui.waitFor("內用付款"); ui.shot("dine-policy")
        ui.tap("提醒規則"); ui.waitFor("哪些事要提醒"); ui.shot("dine-rules"); ui.tap("桌碼"); ui.waitFor("更換後要馬上列印"); ui.shot("dine-qr")
    }
    @Test @Config(qualifiers = "zh-rTW-w800dp-h1280dp-port-xhdpi") fun `点餐设定窄屏选页在底部`() {
        ui.toManage(); ui.tap("點餐設定"); ui.waitFor("內用付款")
        val body = ui.onNodeWithText("內用付款").getUnclippedBoundsInRoot()
        val tabs = ui.onNodeWithText("提醒規則").getUnclippedBoundsInRoot()
        assertTrue("选页在内容下面：$body $tabs", tabs.top > body.bottom)
        ui.tap("提醒規則"); ui.waitFor("哪些事要提醒"); ui.shot("dine-setup-800")
    }
}
