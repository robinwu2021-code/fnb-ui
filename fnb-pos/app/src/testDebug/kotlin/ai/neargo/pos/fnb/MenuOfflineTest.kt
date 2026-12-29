package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineRepository
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 看着桌台时断网，再进点菜：菜单读不到，也要退得回来 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = DemoTestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class MenuOfflineTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @After fun down() { forgetSales(); stopKoin(); DemoTestApp.reset() }

    @Test fun `菜单读不到时还能返回桌台`() {
        val dining = hasContentDescription(" 用餐中", substring = true)
        ui.waitUntil("等用餐中的桌", 6_000) { ui.onAllNodes(dining).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(dining).onFirst().performClick(); ui.waitFor("加菜")
        val koin = GlobalContext.get(); val old = koin.get<DineRepository>()
        koin.loadModules(listOf(module { single<DineRepository> { NoBoard(old) } }))
        ui.tap("加菜"); ui.waitFor("沒有連上網路")
        // 实时看板过一会会自己补上资料，要趁还读不到时看
        assertTrue("读不到时也要有返回", ui.shows("返回") && ui.shows("沒有連上網路")); ui.shot("dine-menu-offline")
        koin.loadModules(listOf(module { single<DineRepository> { old } })); ui.tap("返回"); ui.waitFor("加菜")
    }

    @Test fun `离线时沽清不能按 也不说会先生效`() {
        ui.waitFor("更多工作")
        ui.onAllNodes(hasText("更多工作", substring = true)).onFirst().performClick(); ui.waitFor("候位"); ui.tap("沽清"); ui.waitFor("按一下菜名就沽清")
        DemoTestApp.network.set(false); ui.waitFor("離線中不能沽清")
        ui.tap("酸梅湯"); ui.waitForLoad()
        assertTrue("离线点了不该沽清", ui.shows("今天已沽清 1"))
    }
}

private class NoBoard(repo: DineRepository) : DineRepository by repo {
    override suspend fun board(): AppResult<DineBoard> = AppResult.Err(AppFailure(FailureKind.Network, "transport_error"))
}
