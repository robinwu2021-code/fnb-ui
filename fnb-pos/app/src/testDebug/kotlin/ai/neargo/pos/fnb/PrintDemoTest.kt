package ai.neargo.pos.fnb

import ai.neargo.pos.core.printing.FakePrinterPorts
import ai.neargo.pos.core.printing.JobStatus
import ai.neargo.pos.core.printing.PrintQueue
import ai.neargo.pos.core.printing.PrintSettingsStore
import ai.neargo.pos.core.printing.PrinterPorts
import ai.neargo.pos.core.printing.SlipDoc
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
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

/** 示范模式的四台模拟印表机：内建、蓝牙（离线）、网口、标签机 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class PrintDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val koin get() = GlobalContext.get()
    private val queue get() = koin.get<PrintQueue>()
    private fun port(id: String) = (koin.get<PrinterPorts>() as FakePrinterPorts).sim.getValue(id)

    @After fun down() { stopKoin(); DemoTestApp.reset() }

    @Test fun `改份数和抬头马上照新的印`() {
        ui.openPrint(); ui.waitFor("自動出單"); ui.shot("print-settings"); ui.tap("3")
        ui.tap("小票版面"); ui.waitFor("示範餐廳"); ui.retype(0, "晚風小館"); ui.tap("列印測試"); ui.waitFor("已送出"); ui.shot("print-layout")
        assertEquals(3, koin.get<PrintSettingsStore>().settings.value.copies)
        val doc = queue.jobs.value.first().doc as SlipDoc
        assertEquals(3, doc.copies); assertTrue(doc.toString().contains("晚風小館"))
    }

    @Test fun `结果不明的全部重试也不碰回答后才算数`() {
        ui.openPrint("小票版面"); ui.waitFor("列印測試"); port("builtin").interruptNext = true
        ui.tap("列印測試"); ui.waitFor("可能已印出"); ui.tap("打印佇列"); ui.waitFor("核對"); ui.shot("print-queue-unknown")
        ui.waitFor("重開應用後"); assertFalse("没落库就不能说会保留", ui.shows("7 天"))
        assertFalse("没有失败的就没有全部重试", ui.shows("全部重試"))
        ui.tap("核對"); ui.waitFor("這張印出來了嗎？"); ui.shot("print-check"); ui.tap("印出來了"); ui.waitFor("已記為印出")
        assertTrue(queue.jobs.value.single().status is JobStatus.Done); assertEquals("一张都没有多印", 0, port("builtin").printed.size)
    }

    @Test fun `回答没印出来才再印一张`() {
        ui.openPrint("小票版面"); ui.waitFor("列印測試"); port("builtin").interruptNext = true
        ui.tap("列印測試"); ui.waitFor("可能已印出"); ui.tap("打印佇列"); ui.tap("核對"); ui.tap("沒印出來，重印"); ui.waitFor("已重印")
        assertEquals(1, port("builtin").printed.size)
    }

    @Test fun `单据改走另一台`() {
        ui.openPrint("打印路由"); ui.waitFor("交班報表"); ui.shot("print-routing"); ui.tap("交班報表"); ui.waitFor("從哪台印"); ui.tap("XP-80C"); ui.waitFor("改由")
        ui.tap("打印設定"); ui.tap("打印路由"); ui.waitFor("XP-80C · 80 mm")
    }

    @Test fun `离线的那台说得清楚移除后不见`() {
        ui.openPrint("印表機"); ui.waitFor("離線"); ui.tap("SP-58B"); ui.waitFor("重新連線"); ui.shot("print-offline")
        ui.tap("重新連線"); ui.waitFor("仍無法連線")
        ui.tap("移除"); ui.waitFor("移除 SP-58B？"); ui.tap("移除"); ui.waitFor("已移除"); assertFalse(ui.shows("00:1B:44:11:3A:B7"))
    }

    @Test fun `蓝牙搜到配对后加进清单`() {
        ui.openPrint("印表機"); ui.tap("新增印表機"); ui.tap("藍牙"); ui.waitFor("XP-P323B"); ui.shot("print-bluetooth"); ui.tap("XP-P323B"); ui.waitFor("已配對並新增")
        ui.waitFor("待試印"); ui.tap("測試列印"); ui.waitFor("測試頁已出紙"); ui.tap("確認出紙"); ui.waitFor("已確認出紙")
    }

    @Test fun `周边能开钱箱印标签`() {
        ui.openPrint("周邊設備"); ui.waitFor("標籤機"); ui.tap("開錢箱測試"); ui.waitFor("錢箱已開啟"); ui.shot("print-peripherals")
        ui.tap("測試列印"); ui.waitFor("標籤機正在印樣張"); assertEquals(1, port("bt-tsc200").printed.size)
    }

    @Test fun `交班后自动出报表报表页能再印也能手动开钱箱`() {
        ui.openShift(); ui.cashIoTab(); ui.waitFor("開錢箱"); ui.shot("shift-drawer")
        ui.tap("點鈔對帳"); ui.countExact(); ui.closeShift(); ui.waitFor("班次已結帳")
        assertEquals("自动出一张", 1, queue.jobs.value.count { it.key?.startsWith("report:") == true })
        ui.waitFor("列印報表"); ui.shot("shift-report-print")
    }

    @Test @Config(qualifiers = "zh-rTW-w800dp-h1280dp-port-xhdpi") fun `窄屏选页在底部`() {
        ui.openPrint("印表機"); ui.waitFor("SP-58B")
        val list = ui.onAllNodesWithText("SP-58B").onLast().getUnclippedBoundsInRoot(); val tabs = ui.onAllNodesWithText("打印佇列").onLast().getUnclippedBoundsInRoot()
        assertTrue(tabs.top > list.bottom); ui.shot("print-800")
    }

    @Test fun `收银员没有入口`() {
        ui.toManage(); ui.tap("換人／登出"); ui.waitFor("換人或登出？"); ui.tap("換人／登出"); ui.waitFor("更多工作"); ui.toManage(); ui.waitFor("示範收銀"); ui.waitFor("交班與錢箱")
        assertFalse(ui.shows("列印與周邊"))
    }
}
