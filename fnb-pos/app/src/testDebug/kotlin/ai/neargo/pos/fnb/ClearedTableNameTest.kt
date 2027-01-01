package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.feature.dine.ClosedTablesRepository
import ai.neargo.pos.feature.dine.DayCalendar
import ai.neargo.pos.feature.dine.TableUsage
import ai.neargo.pos.feature.dine.TableUsageRepository
import ai.neargo.pos.feature.dine.UsagePage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 示范店，但照真后端的样子：清过台的桌单上已经没有桌号（示范资料本来会给「9 號桌」）。
 * 桌号只剩桌台使用纪录里有；[denied] 是没有权限查全店使用纪录的人。
 */
class ClearedApp : DemoTestApp() {
    override val extra = module {
        includes(super.extra)
        single<ClosedTablesRepository> { NoTables }
        single<TableUsageRepository> { Usage }
    }

    object NoTables : ClosedTablesRepository { override suspend fun closed() = AppResult.Ok(mapOf("CK-2" to emptyList<String>())) }
    object Usage : TableUsageRepository {
        @Volatile var denied = false
        @Volatile var asked = 0
        override suspend fun calendar() = AppResult.Ok(DayCalendar(LocalDate.now(), 240))
        override suspend fun tables() = emptyList<String>()
        override suspend fun page(table: String?, from: Instant?, to: Instant?, page: Int): AppResult<UsagePage> {
            asked++
            if (denied) return AppResult.Err(AppFailure(FailureKind.Forbidden, "no"))
            val sat = TableUsage("9|CK-2", "9", false, "CK-2", 2, 4, Instant.now(), Instant.now(), "CLEARED")
            return AppResult.Ok(UsagePage(listOf(sat), 1))
        }
    }
}

/** 餐饮订单的清单：清过台的桌从使用纪录补桌名，不再都叫「已結帳的桌」（联调 P-8） */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = ClearedApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class ClearedTableNameTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset(); ClearedApp.Usage.denied = false; ClearedApp.Usage.asked = 0 }

    private fun done() {
        ui.waitFor("訂單"); ui.tap("訂單"); ui.waitFor("餐飲訂單"); ui.waitForLoad()
        ui.onAllNodesWithText("已完成", substring = true).onFirst().performClick()
    }

    @Test fun `清过台的桌写桌名 点开也是 照桌名找得到 退菜带出这一张`() {
        done(); ui.waitFor("9 號桌"); assertFalse("不再叫已結帳的桌", ui.shows("已結帳的桌"))
        ui.onNode(hasSetTextAction()).performTextInput("9 號"); ui.waitForIdle(); assertTrue("照补上的桌名找得到", ui.shows("9 號桌"))
        ui.tapPart("9 號桌"); ui.waitFor("付款後退菜")
        assertEquals("清单一行、右边标题一行", 2, ui.onAllNodesWithText("9 號桌").fetchSemanticsNodes().size)
        ui.tap("付款後退菜"); ui.waitFor("送出退菜申請"); ui.waitFor("9 號桌")
    }

    @Test fun `读不到使用纪录的照旧写已結帳的桌`() {
        ClearedApp.Usage.denied = true
        done(); ui.waitFor("已結帳的桌"); ui.await("问过使用纪录了") { ClearedApp.Usage.asked > 0 }; ui.waitForIdle()
        assertFalse(ui.shows("9 號桌"))
    }
}
