package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.network.FailureMapper
import ai.neargo.pos.core.model.Money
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

/** 空店、点不了的菜，平板怎么说 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = StagedDineApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class DineEmptyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset(); StagedDine.reset() }

    private fun menuAt5() { ui.tapTable("5 用餐中"); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("返回") }

    @Test fun `一张桌都没建 不说成筛选没结果`() {
        StagedDine.edit = { it.copy(tables = emptyList(), orders = emptyMap(), zones = emptyList()) }
        ui.waitFor("這家店還沒有桌台"); assertFalse(ui.shows("沒有符合的桌台")); ui.shot("dine-no-tables")
    }
    @Test fun `有桌但筛不到 照旧说没有符合的`() { ui.waitFor("搜尋桌號"); ui.fill(0, "ZZ"); ui.waitFor("沒有符合的桌台") }

    @Test fun `菜单是空的 不说成搜不到`() {
        StagedDine.edit = { it.copy(menu = emptyList(), categories = emptyList()) }
        menuAt5(); ui.waitFor("現在沒有可以點的菜"); assertFalse(ui.shows("找不到這道菜")); ui.shot("dine-no-menu")
    }
    @Test fun `有菜但搜不到 照旧说找不到`() { menuAt5(); ui.waitFor("炸醬麵"); ui.fill(0, "QQQ"); ui.waitFor("找不到這道菜") }
    @Test fun `分类空了 叫人选别的分类`() {
        menuAt5(); ui.waitFor("炸醬麵"); StagedDine.edit = { b -> b.copy(menu = b.menu.filter { it.category != "麵食" }) }
        ui.sysBack(); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("這個分類現在沒有菜"); assertFalse(ui.shows("找不到這道菜"))
    }

    @Test fun `内用点不了的菜 不说外带`() {
        StagedDine.edit = { b -> b.copy(menu = b.menu.map { if (it.name == "炸醬麵") it.copy(counterOnly = true) else it }) }
        menuAt5(); ui.waitFor("炸醬麵"); ui.waitFor("暫時不能點"); assertFalse(ui.shows("外帶不能點這道")); ui.shot("dine-barred")
    }

    @Test fun `没分出品站 说明要在手持上设 菜还在`() {
        val said = "炸醬麵 还没分配出品站，没有送厨。请先在出品站设置里分配，再送单。"
        val why = AppFailure(FailureKind.Validation, "business_80131", details = mapOf(FailureMapper.SERVER_MSG to said))
        StagedDine.refuse = AppResult.Err(why)
        menuAt5(); ui.pickNoodle(); ui.tap("送廚 1 道"); ui.waitFor("炸醬麵 還沒分出品站"); ui.waitFor("手持")
        ui.waitFor("未送出 1"); ui.shot("dine-no-station")
    }

    @Test fun `点了没送的菜下架 名字价钱还在 说得出来也拿得掉`() {
        menuAt5(); ui.pickNoodle(); ui.waitFor("未送出 1")
        StagedDine.edit = { b -> b.copy(menu = b.menu.filter { it.name != "炸醬麵" }) }
        ui.sysBack(); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("有 1 道現在點不了"); ui.shot("dine-pick-gone")
        assertTrue(ui.shows("炸醬麵")); assertTrue(ui.shows("NT$150")); assertFalse("不能变成 0 元", ui.shows("NT$0"))
        assertEquals("左边菜单上不出现", 1, ui.countOf("炸醬麵"))
        ui.minus(); ui.waitFor("點左邊的菜加進來")
    }

    @Test fun `下架后还留在菜单里但没有价钱的 也照最后的价钱写`() {
        menuAt5(); ui.pickNoodle(); ui.waitFor("未送出 1")
        StagedDine.edit = { b -> b.copy(menu = b.menu.map { if (it.name == "炸醬麵") it.copy(off = true, price = Money.ZERO) else it }) }
        ui.sysBack(); ui.waitFor("加菜"); ui.tap("加菜"); ui.waitFor("有 1 道現在點不了")
        assertTrue(ui.shows("NT$150")); assertFalse("不能变成 0 元", ui.shows("NT$0")); assertEquals(1, ui.countOf("炸醬麵"))
    }
}
