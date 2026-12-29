package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.PermCodes
import ai.neargo.pos.core.printing.PrintQueue
import ai.neargo.pos.core.printing.PrintSettingsStore
import ai.neargo.pos.core.printing.PrinterRegistry
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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

/** 正式模式的接线，配一台走真 TCP 的假网口印表机 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class LanPrintTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val paper = PaperServer()
    private val koin get() = GlobalContext.get()

    @After fun down() { stopKoin(); paper.close(); TestApp.server.web.shutdown(); TestApp.reset() }

    private fun addPrinter() {
        // 清单会存下来，几个测试共用一份存档，先清掉上一个留的
        ui.enterStore(); koin.get<PrinterRegistry>().run { printers.value.forEach { remove(it.id) } }
        ui.openPrint(); ui.waitFor("沒有可用的印表機"); ui.shot("print-none")
        ui.tap("印表機"); ui.waitFor("尚未設定印表機"); ui.tap("新增印表機"); ui.waitFor("IP 位址")
        ui.fill(0, "300.1.1.1"); ui.tap("新增"); ui.waitFor("IP 位址格式不對")
        ui.retype(0, paper.address.replace(':', '：')); ui.tap("新增"); ui.waitFor("待試印")
    }

    @Test fun `新增网口印表机试印过才拿来出单`() {
        addPrinter()
        val registry = koin.get<PrinterRegistry>()
        assertFalse("没试印不能当预设", registry.printers.value.single().isDefault)
        ui.tap("測試列印"); ui.waitFor("測試頁已出紙"); ui.shot("print-confirm")
        assertEquals(1, paper.slips.size)
        ui.tap("確認出紙"); ui.waitFor("預設"); assertTrue(registry.printers.value.single().run { isDefault && verified }); ui.shot("print-printers")
        val slip = paper.slips.single()
        assertTrue("有切纸指令", (0 until slip.size - 1).any { slip[it] == 0x1D.toByte() && slip[it + 1] == 'V'.code.toByte() })
    }

    @Test fun `缺纸就进队列补了纸重印只出一张`() {
        addPrinter(); ui.tap("測試列印"); ui.waitFor("測試頁已出紙"); ui.tap("確認出紙"); ui.waitFor("預設")
        paper.noPaper = true
        ui.tap("小票版面"); ui.tap("列印測試"); ui.waitFor("印表機缺紙"); assertEquals(1, paper.slips.size)
        ui.tap("打印佇列"); ui.waitFor("失敗"); ui.shot("print-queue-failed")
        paper.noPaper = false; ui.tap("全部重試"); ui.waitFor("已全部重印"); assertEquals(2, paper.slips.size)
        assertEquals(0, koin.get<PrintQueue>().failedCount)
    }

    @Test fun `换店看不到也印不了上一家的单 换回来还在`() {
        addPrinter(); ui.tap("測試列印"); ui.waitFor("測試頁已出紙"); ui.tap("確認出紙"); ui.waitFor("預設")
        val queue = koin.get<PrintQueue>(); paper.noPaper = true; ui.tap("小票版面"); ui.tap("列印測試"); ui.waitFor("印表機缺紙"); val before = paper.slips.size; paper.noPaper = false
        fun go(store: String) { ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.toManage(); ui.tap("切換門店"); ui.tap("測試餐廳 · $store"); ui.toManage(); ui.waitFor(store) }
        go("信義店"); ui.await("队列换成信义的") { queue.jobs.value.isEmpty() }; assertEquals(0, queue.failedCount); ui.openPrint("打印佇列"); ui.waitForIdle(); ui.shot("print-queue-other-store")
        ui.waitFor("沒有列印紀錄"); assertEquals(0, runBlocking { queue.retryAll() }); assertEquals("没有印出上一家的单", before, paper.slips.size)
        go("西門店"); ui.await("西门的回来了") { queue.failedCount == 1 }; ui.openPrint("打印佇列"); ui.waitFor("失敗"); ui.tap("全部重試"); ui.waitFor("已全部重印"); assertEquals(before + 1, paper.slips.size)
    }

    @Test fun `关掉印表机自检和清单都变异常`() {
        addPrinter(); ui.tap("設備自檢"); ui.waitFor("待試印"); ui.waitFor("需要處理")
        paper.close(); ui.tap("重新檢測"); ui.waitFor("項不可用"); ui.waitFor("離線"); ui.shot("print-check-bad")
    }

    @Test fun `小票抬头是自己的店名不是示范店`() {
        ui.enterStore(); ui.openPrint("小票版面"); ui.waitFor("西門店")
        val l = koin.get<PrintSettingsStore>().settings.value.layout
        assertEquals("西門店", l.header); assertEquals("", l.taxId)
        assertFalse(ui.shows("鄰角")); assertFalse(ui.shows("12345678"))
    }

    @Test fun `换店不会印上一家的抬头页脚统编换回来还在`() {
        val prints = koin.get<PrintSettingsStore>(); fun now() = prints.settings.value.layout
        fun go(store: String) { ui.tap("切換門店"); ui.tap("測試餐廳 · $store"); ui.toManage(); ui.waitFor(store) }
        ui.enterStore(); ui.await("店名填好") { now().header == "西門店" }
        prints.update { it.copy(copies = 2, layout = it.layout.copy(header = "晚風小館", footer = "西門專用", taxId = "87654321")) }
        go("信義店"); ui.await("换成信义的") { now().header == "信義店" }
        assertEquals("", now().taxId); assertFalse(now().footer == "西門專用"); assertEquals("份数是这台机器的", 2, prints.settings.value.copies)
        prints.update { it.copy(layout = it.layout.copy(footer = "信義專用")) }
        go("西門店"); ui.await("西门的还在") { now().header == "晚風小館" }; assertEquals("西門專用", now().footer); assertEquals("87654321", now().taxId)
        go("信義店"); ui.await("信义的还在") { now().footer == "信義專用" }; assertEquals("信義店", now().header)
        // 设定一个进程共用，还原给别的测试
        go("西門店"); ui.await("回来") { now().header == "晚風小館" }; prints.update { it.copy(copies = 1, layout = it.layout.copy(header = "西門店", taxId = "", footer = "謝謝光臨，歡迎再來")) }
    }

    @Test fun `只能看列印纪录的人只有漏单那页`() {
        TestApp.server.perms = """"owner":false,"perms":["${PermCodes.PRINT_READ}"]"""
        ui.enterStore(); ui.tap("列印與周邊"); ui.waitFor("沒印出來的單"); ui.waitFor("讀取失敗")
        assertFalse(ui.shows("打印設定")); assertFalse(ui.shows("打印佇列")); assertFalse(ui.shows("廚房列印主機"))
    }

    @Test fun `没有任何打印权限就没有入口`() {
        TestApp.server.perms = """"owner":false,"perms":["${PermCodes.ORDER_VIEW}"]"""
        ui.enterStore(); assertFalse(ui.shows("列印與周邊"))
    }
}
