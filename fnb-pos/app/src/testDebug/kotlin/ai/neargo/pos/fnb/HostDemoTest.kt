package ai.neargo.pos.fnb

import ai.neargo.pos.feature.printer.agent.HostDesk
import ai.neargo.pos.feature.printer.agent.MissGroup
import ai.neargo.pos.feature.printer.agent.MissedTicket
import ai.neargo.pos.feature.printer.agent.TicketFace
import ai.neargo.pos.feature.printer.agent.FakePrintDesk
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 厨房列印主機：服务端是假的，打印机走真的 TCP */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi", sdk = [32])
class HostDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val paper = PaperServer()
    private val desk get() = GlobalContext.get().get<FakePrintDesk>()

    @After fun down() { stopKoin(); paper.close(); DemoTestApp.reset() }

    private fun ticket(no: String, g: MissGroup, vararg can: String) = MissedTicket(no, g, "KITCHEN", null, 1, System.currentTimeMillis(), can.toSet())

    @Test fun `试印过才能设成主机设好就看状态`() {
        ui.openPrint("廚房列印主機"); ui.waitFor("這台平板"); ui.waitFor("先加一台打印機"); ui.disabled("設為列印主機"); ui.shot("host-setup")
        ui.tap("加打印機"); ui.waitFor("例如 熱廚打印機"); ui.fill(0, "熱廚"); ui.fill(1, paper.address); ui.tap("試印一張"); ui.waitFor("已送出一張試印"); ui.shot("host-try")
        assertEquals(1, paper.slips.size)
        ui.tap("印好了"); ui.waitFor("試印正常"); ui.enabled("設為列印主機"); ui.tap("設為列印主機")
        ui.waitFor("最近列印"); ui.waitFor("熱廚"); ui.shot("host-status")
        assertEquals(1, desk.made.size)
    }

    @Test fun `沒印出來的单照服务端给的动作处理`() {
        ui.toManage()
        desk.tickets[ticket("J1", MissGroup.Unsure, "CONFIRM")] = TicketFace("KITCHEN", "5", false, listOf("牛肉麵" to "1"))
        desk.tickets[ticket("J2", MissGroup.Stale, "CANCEL", "RELEASE")] = TicketFace("KITCHEN", "8", false, listOf("炒青菜" to "2"))
        desk.tickets[ticket("J3", MissGroup.Failed, "REPRINT")] = TicketFace("KITCHEN", null, true, listOf("紅茶" to "1"))
        ui.openPrint("沒印出來的單"); ui.waitFor("5 號桌"); ui.waitFor("炒青菜 ×2"); ui.shot("host-missed")
        ui.tap("印出來了"); ui.waitFor("打印機會接著印"); assertTrue(desk.tickets.keys.none { it.jobNo == "J1" })
        ui.tap("不印"); ui.waitFor("不印這張？"); ui.tap("不印"); ui.waitFor("不印了"); assertTrue(desk.tickets.keys.none { it.jobNo == "J2" })
        ui.tap("補印"); ui.waitFor("票上會印「補打」"); ui.disabled("補印"); ui.tap("換了打印機"); ui.shot("host-reprint"); ui.tap("補印"); ui.waitFor("等著印 1")
    }

    @Test fun `已有别台在印先说清楚那台会停`() {
        ui.toManage()
        desk.host = ai.neargo.pos.core.printagent.AgentInfo("AG0", "櫃台舊機", "ANDROID", "ACTIVE", 1, lastSeenAt = System.currentTimeMillis())
        ui.openPrint("廚房列印主機"); ui.waitFor("現在的列印主機是「櫃台舊機」"); ui.shot("host-takeover")
        assertTrue(GlobalContext.get().get<HostDesk>().vault.config.value == null)
    }
}
