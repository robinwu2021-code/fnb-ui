package ai.neargo.pos.fnb

import kotlinx.coroutines.CompletableDeferred
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 点到一半离开点菜页：没送出的菜留着；不带到别桌、别人、下一桌客人 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = StagedDineApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class MenuKeepTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset(); StagedDine.reset() }

    /** 5 号桌点一道，不送 */
    private fun pickAt5() { open("5"); ui.pickNoodle(); ui.waitFor("未送出 1") }
    private fun open(table: String) { ui.tapTable("$table 用餐中"); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("返回") }

    @Test fun `按返回再进来 菜还在 桌单上也说得出来`() {
        pickAt5(); ui.tap("返回"); ui.waitFor("還有 1 道點了沒送廚"); ui.shot("dine-unsent")
        ui.tap("加菜"); ui.waitFor("未送出 1"); ui.waitFor("上次沒送出的菜還在"); ui.shot("dine-kept")
        ui.tapWhenOn("送廚 1 道"); ui.waitFor("結帳")
        assertEquals(1, StagedDine.sent.size); assertFalse("送出了就不再提", ui.shows("點了沒送廚"))
        ui.tap("加菜"); ui.waitFor("點左邊的菜加進來")
    }

    @Test fun `系统返回 切分页 菜都还在`() {
        pickAt5(); ui.sysBack(); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("未送出 1")
        ui.tap("廚房"); ui.waitFor("出品看板"); ui.tap("桌台"); ui.waitFor("未送出 1")
    }

    @Test fun `不要了可以一次清掉`() {
        pickAt5(); ui.tap("返回"); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("上次沒送出的菜還在"); ui.tap("清掉")
        ui.waitFor("點左邊的菜加進來"); ui.tap("返回"); ui.waitFor("加菜"); assertFalse(ui.shows("點了沒送廚"))
    }

    @Test fun `不带到别的桌`() {
        pickAt5(); ui.tap("返回"); ui.waitFor("加菜"); ui.tapTable(" 要結帳"); ui.waitForIdle(); assertFalse(ui.shows("點了沒送廚"))
        ui.tap("加菜"); ui.waitFor("點左邊的菜加進來"); assertFalse(ui.shows("未送出 1"))
    }

    @Test fun `换了人看不到 换回来还在`() {
        pickAt5(); ui.toManage(); ui.tap("換人／登出"); ui.waitFor("下一位"); ui.tap("換人／登出"); ui.waitFor("更多工作")
        ui.toManage(); ui.waitFor("示範收銀"); ui.tap("桌台")
        ui.sysBack(); ui.tapTable("5 用餐中"); ui.waitFor("加菜"); assertFalse(ui.shows("點了沒送廚")); ui.tap("加菜"); ui.waitFor("點左邊的菜加進來")
        ui.toManage(); ui.tap("換人／登出"); ui.waitFor("下一位"); ui.tap("換人／登出"); ui.waitFor("更多工作")
        ui.toManage(); ui.waitFor("示範店長"); ui.tap("桌台")
        ui.sysBack(); ui.tapTable("5 用餐中"); ui.waitFor("還有 1 道點了沒送廚")
    }

    @Test fun `同一张桌换了客人就清掉`() {
        pickAt5(); ui.tap("返回"); ui.waitFor("還有 1 道點了沒送廚")
        StagedDine.edit = { b -> b.copy(orders = b.orders.mapValues { (id, o) -> if (id == "5") o.copy(checkNo = "CK-NEW") else o }) }
        ui.await("桌单上不再提") { !ui.shows("點了沒送廚") }; ui.tap("加菜"); ui.waitFor("點左邊的菜加進來")
        assertFalse(ui.shows("未送出 1")); assertTrue(StagedDine.sent.isEmpty())
    }

    @Test fun `送到一半切走 送成了就不留 也不会再送一次`() {
        pickAt5(); StagedDine.gate = CompletableDeferred(); ui.tap("送廚 1 道"); ui.await("送出去了") { StagedDine.sent.size == 1 }
        ui.tap("廚房"); ui.waitFor("出品看板"); StagedDine.gate!!.complete(Unit); ui.waitForIdle(); ui.waitFor("出品看板")
        ui.tap("桌台"); ui.waitFor("點左邊的菜加進來"); assertEquals(1, StagedDine.sent.size)
    }
}
