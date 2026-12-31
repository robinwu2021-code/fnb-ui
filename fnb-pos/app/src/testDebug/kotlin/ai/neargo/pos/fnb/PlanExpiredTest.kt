package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.StorePlanRules
import ai.neargo.pos.core.common.StorePlans
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 服务端说点餐、桌台到期：不能再加菜、开桌，说清楚为什么；已开的桌照样结帐收款。画面停着时到期、续订也马上跟着变 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class PlanExpiredTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { StorePlans.flag(emptySet()); stopKoin(); DemoTestApp.reset() }

    private fun expire(vararg codes: String) { ui.runOnUiThread { StorePlans.flag(codes.toSet()) }; ui.waitForIdle() }
    private fun tapTable(state: String) {
        val m: SemanticsMatcher = hasContentDescription(" $state", substring = true)
        ui.waitUntil("等「$state」的桌", WAIT_MS) { ui.onAllNodes(m).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(m).onFirst().performClick()
    }
    private fun button(text: String) = ui.onAllNodes(hasText(text) and hasClickAction()).onLast()

    @Test fun `点餐到期 桌单上不能加菜 照样能去结帐`() {
        tapTable("要結帳"); ui.waitFor("加菜"); button("加菜").assertIsEnabled()
        expire("FNB_ORDERING"); ui.waitFor(WHY); button("加菜").assertIsNotEnabled(); ui.shot("plan-table")
        button("結帳").assertIsEnabled(); expire(); assertFalse(ui.shows(WHY)); button("加菜").assertIsEnabled()
    }

    @Test fun `点餐到期 结帐页不能加菜 照样发起结帐收款`() {
        tapTable("要結帳"); ui.waitFor("加菜"); ui.tap("結帳"); ui.waitFor("發起結帳")
        expire("FNB_ORDERING", "FNB_TABLES"); ui.waitFor(WHY); button("加菜").assertIsNotEnabled(); ui.shot("plan-check")
        // 「仍要結帳」的确认框是问过服务端才出来的，只看一眼会漏掉它，然后一直等不到收款
        ui.tap("發起結帳"); ui.waitUntil("等确认框或收款", WAIT_MS) { ui.shows("仍要結帳") || ui.shows("收款 NT$418") }
        if (ui.shows("仍要結帳")) ui.tap("仍要結帳")
        ui.waitFor("收款 NT$418"); button("收款 NT$418").assertIsEnabled()
    }

    @Test fun `点餐到期 正在点的菜送不出去`() {
        tapTable("用餐中"); ui.tap("加菜"); ui.waitFor("點左邊的菜加進來"); ui.tap("炸醬麵"); ui.waitFor("加入 NT$150"); ui.tap("加入 NT$150"); ui.waitFor("送廚 1 道")
        expire("FNB_ORDERING"); ui.waitFor(WHY); button("送廚 1 道").assertIsNotEnabled()
    }

    @Test fun `桌台到期 不能开桌也不能给订位开桌`() {
        tapTable("空桌"); ui.waitFor("開桌並點菜"); button("開桌並點菜").assertIsEnabled()
        expire("FNB_TABLES"); ui.waitFor(WHY); button("開桌並點菜").assertIsNotEnabled(); ui.shot("plan-open")
        expire(); ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle()
        tapTable("已預訂"); ui.waitFor("先給現場客人"); expire("FNB_TABLES"); ui.waitFor(WHY)
        listOf("客人到了，開桌", "沒有來", "先給現場客人").forEach { button(it).assertIsNotEnabled() }
    }

    private companion object { const val WHY = StorePlanRules.EXPIRED_READ_ONLY }
}
