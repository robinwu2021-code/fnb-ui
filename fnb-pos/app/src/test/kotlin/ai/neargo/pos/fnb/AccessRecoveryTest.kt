package ai.neargo.pos.fnb

import ai.neargo.pos.core.auth.PermissionSource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.After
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

/** 断网久了、权限取不到、不准用这家店：各说原因，并给得了下一步 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class AccessRecoveryTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server
    private val source get() = GlobalContext.get().get<PermissionSource>()

    @After fun down() { stopKoin(); server.web.shutdown(); TestApp.reset() }

    /** 后台改过权限，旧的作废、要重取 */
    private fun changed() = runBlocking { source.onPermissionSignal("S1", "v2", false) }

    @Test fun `断网太久 连上网先更新权限 取到才恢复`() {
        ui.enterStore(); TestApp.ahead = 73 * 3_600_000L; TestApp.network.set(false); ui.waitFor("超過 72 小時"); ui.shot("access-offline-long")
        server.contextFails = 500; TestApp.network.set(true); ui.waitFor("正在更新權限"); ui.shot("access-renewing")
        // 权限在断网时被改小了：恢复后照新的，不沿用旧的
        server.contextFails = null; server.perms = """"owner":false,"perms":["x"]"""
        TestApp.network.set(false); ui.waitFor("超過 72 小時"); TestApp.network.set(true)
        ui.await("提示收起") { !ui.shows("正在更新權限") && !ui.shows("超過 72 小時") }; ui.await("照新的权限") { !ui.shows("交班與錢箱") }
    }

    @Test fun `权限取不到说原因 按重试取到就恢复`() {
        ui.enterStore(); server.contextFails = 500; changed()
        ui.waitFor("沒有取得門店權限"); ui.shot("access-failed"); val asked = server.count("/biz/context"); ui.tap("重試"); ui.await("又问了一次") { server.count("/biz/context") > asked }; ui.waitFor("沒有取得門店權限")
        server.contextFails = null; ui.tap("重試"); ui.await("恢复了") { !ui.shows("沒有取得門店權限") }; ui.waitFor("交班與錢箱")
    }

    @Test fun `不能用这家店说原因 可以重新登入`() {
        ui.enterStore(); server.contextFails = 403; changed()
        ui.waitFor("這個帳號目前不能使用這家門店"); ui.shot("access-refused"); assertFalse(ui.shows("沒有取得門店權限"))
        ui.tap("重新登入"); ui.waitFor("員工登入"); assertTrue(source.current.value == null)
    }

    @Test fun `停在點餐設定时权限被收回 内容收掉 回到首页`() {
        ui.enterStore(); ui.tap("點餐設定"); ui.waitFor("點餐方式"); ui.waitFor("提醒規則")
        server.perms = """"owner":false,"perms":["x"]"""; changed()
        ui.await("设定的内容收掉") { !ui.shows("點餐方式") && !ui.shows("提醒規則") }
        // 不留在一张空的设定页上：回到首页，菜单上也没有这个入口了
        ui.waitFor("換人／登出"); assertFalse("没有权限的人看不到入口", ui.shows("點餐設定"))
    }

    @Test @Config(qualifiers = "ar-w1280dp-h800dp-land-xhdpi") fun `阿拉伯文也有说明`() { assertTrue(noticeIn("تعذّر الحصول على صلاحيات المتجر")) }
    @Test @Config(qualifiers = "en-w1280dp-h800dp-land-xhdpi") fun `英文也有说明`() { assertTrue(noticeIn("get store access")) }
    @Test @Config(qualifiers = "b+zh+Hans-w1280dp-h800dp-land-xhdpi") fun `简体也有说明`() { assertTrue(noticeIn("没有取得门店权限")) }

    /** 别的语言：直接用文案资源，不走登入 */
    private fun noticeIn(text: String) = listOf("app_access_failed", "app_access_not_in_store", "auth_read_only_renewing", "app_expired_in_write", "app_expired_body", "rf_resend", "rf_resend_note").all { name ->
        val id = ui.activity.resources.getIdentifier(name, "string", ui.activity.packageName); id != 0 && ui.activity.getString(id).isNotBlank() && (name != "app_access_failed" || text in ui.activity.getString(id))
    }
}
