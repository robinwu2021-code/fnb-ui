package ai.neargo.pos.fnb

import ai.neargo.pos.core.access.Approval
import ai.neargo.pos.core.access.Need
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.core.auth.PermissionSource
import ai.neargo.pos.core.common.PermCodes
import ai.neargo.pos.core.designsystem.theme.PosTheme
import ai.neargo.pos.fnb.ui.staff.GrantPanelHost
import ai.neargo.pos.fnb.ui.staff.LocalGate
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 进店之后：换人、离线 PIN、只能查看、店长授权 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class StaffSwitchTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server

    @After fun down() { stopKoin(); server.web.shutdown(); TestApp.reset() }

    @Test fun `在线换人就是登出`() { ui.enterStore(); ui.tap("換人／登出"); ui.waitFor("下一位"); ui.shot("switch"); ui.tap("換人／登出"); ui.waitFor("從開店到每一筆好生意") }

    @Test fun `离线换人要输自己的 PIN，恢复连线后要用自己的帐号`() {
        ui.enterStore(); ui.waitFor("王老闆")
        ui.await("离线资料存好了") { TestApp.secure.map.values.any { "1002" in it || "林店員" in it } }
        TestApp.network.set(false); ui.waitFor("離線")
        ui.tap("換人／登出"); ui.waitFor("PIN 才能使用"); ui.tap("換人／登出")
        ui.waitFor("林店員"); ui.shot("staff-pick")
        ui.tap("王老闆"); ui.waitFor("編號 1001"); ui.keys("9876"); ui.waitFor("PIN 錯誤"); ui.shot("staff-pin-wrong")
        ui.keys(FakeServer.PIN); ui.toManage()
    }

    @Test fun `离线换人页一恢复连线就回登入页`() {
        ui.enterStore(); ui.waitFor("王老闆"); TestApp.network.set(false); ui.waitFor("離線")
        ui.tap("換人／登出"); ui.waitFor("PIN 才能使用"); ui.tap("換人／登出"); ui.waitFor("請選擇你的帳號")
        TestApp.network.set(true); ui.waitFor("從開店到每一筆好生意")
    }

    @Test fun `离线超过 72 小时只能查看`() {
        ui.enterStore(); ui.waitFor("可以")
        TestApp.ahead = PermissionSource.OFFLINE_MAX_MS + 60_000
        TestApp.network.set(false); ui.waitFor("離線超過 72 小時"); ui.shot("read-only")
    }

    @Test fun `没权限的操作弹出店长授权`() {
        server.perms = """"owner":false,"perms":["${PermCodes.ORDER_CREATE}"]"""
        ui.enterStore(); ui.waitFor("不可以")
        val action = PosAction("test.reprice", "改價", Need.Code(PermCodes.ORDER_REPRICE), approval = Approval.Online(PermCodes.ORDER_REPRICE))
        var done = false
        ui.runOnUiThread { ui.activity.setContent { PosTheme { GrantPanelHost { val gate = LocalGate.current; LaunchedEffect(Unit) { gate.guard(action) { done = true } } } } } }
        ui.waitFor("店長授權"); ui.shot("grant"); assertFalse("没授权就不能做", done)
    }
}
