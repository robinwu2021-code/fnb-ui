package ai.neargo.pos.fnb

import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.fnb.FakeFood.Mode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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

/** 付款后退菜没收到结果：只能照原样再送，不会变成两张 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class PaidReturnTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val settings get() = GlobalContext.get().get<SettingsRepository>()
    private val food get() = TestApp.server.food

    @After fun down() {
        runBlocking { settings.putString(KEY, "") }
        stopKoin(); TestApp.server.web.shutdown(); TestApp.reset()
    }

    private fun page(tab: String) { ui.tap("訂單"); ui.waitFor("餐飲訂單"); ui.onAllNodesWithText(tab).onFirst().performClick() }
    private fun open() { page("付款後退菜"); ui.waitFor("滷肉飯×3"); ui.onAllNodesWithText("滷肉飯×3", substring = true).onFirst().performClick() }
    private fun steppers() = ui.onAllNodes(hasContentDescription("增加")).fetchSemanticsNodes().size
    /** 退 2 份滷肉飯、原因等太久，送出后没收到结果 */
    private fun lose(how: Mode) {
        food.on = true; ui.enterStore(); open(); ui.waitFor("可退 3 份")
        repeat(2) { ui.onAllNodes(hasContentDescription("增加")).onFirst().performClick() }
        ui.tap("等太久"); food.mode = how; ui.press("送出退菜申請"); ui.await("送出了") { food.keys.isNotEmpty() }; ui.waitFor(UNSURE); food.mode = Mode.Ok
    }
    private fun locked() { ui.waitFor(UNSURE); ui.waitFor("×2"); ui.waitFor("等太久"); assertEquals("份数不能改", 0, steppers()); assertFalse("没选的菜不列", ui.onAllNodesWithText("燙青菜").fetchSemanticsNodes().isNotEmpty()); assertFalse(ui.shows("送出退菜申請")) }

    @Test fun `没收到结果就锁住 离开再进来照原样再送只有一张`() {
        lose(Mode.Lost); locked(); ui.shot("return-unsure"); assertEquals(1, food.returns.size)
        page("收款單"); open(); locked()
        ui.press("再送一次"); ui.await("有结果了") { !ui.shows(UNSURE) }
        assertEquals("还是那一张", 1, food.returns.size); assertEquals("键没换", 1, food.keys.distinct().size); assertEquals(mapOf("L1" to 2), food.returns.single().lines)
        open(); ui.waitFor("可退 1 份"); assertTrue("可以再退别的", steppers() > 0)
    }

    @Test fun `真的没送到的再送才建 还是没回应就继续锁住`() {
        lose(Mode.Dropped); assertEquals(0, food.returns.size)
        food.mode = Mode.Dropped; val n = food.keys.size; ui.press("再送一次"); ui.await("又送了") { food.keys.size > n }; locked()
        food.mode = Mode.Ok; ui.press("再送一次"); ui.await("建好了") { food.returns.size == 1 }; ui.await("有结果了") { !ui.shows(UNSURE) }
        assertEquals(1, food.keys.distinct().size)
    }

    @Test fun `换店看不到 换回来还在`() {
        lose(Mode.Lost); assertTrue("存在本机", "\"billId\":\"C1\"" in runBlocking { settings.getString(KEY) }.orEmpty())
        go("信義店"); page("付款後退菜"); ui.waitFor("沒有"); assertFalse(ui.shows("滷肉飯")); go("西門店"); open(); locked()
        ui.press("再送一次"); ui.await("有结果了") { !ui.shows(UNSURE) }; assertEquals(1, food.returns.size)
    }

    private fun go(store: String) { ui.toManage(); ui.tap("切換門店"); ui.tap("測試餐廳 · $store"); ui.toManage(); ui.waitFor(store) }

    private companion object { const val KEY = "dine_pending_paid_returns"; const val UNSURE = "上一次的退菜申請不確定有沒有送到" }
}
