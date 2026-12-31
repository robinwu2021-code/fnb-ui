package ai.neargo.pos.fnb

import org.koin.core.context.GlobalContext
import kotlinx.coroutines.runBlocking
import java.util.UUID
import ai.neargo.pos.core.storage.SettingsRepository
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/** 从登入到进店整条路：真的接线，假的服务端 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class SignInTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val server get() = TestApp.server

    @After fun down() { stopKoin(); server.web.shutdown(); TestApp.reset() }

    @Test fun `登入、选店、进店，请求带着令牌和门店，设备只绑一次`() {
        ui.waitFor("從開店到每一筆好生意"); ui.shot("login")
        ui.signIn(); ui.waitFor("信義店"); ui.shot("stores")
        ui.tap("測試餐廳 · 西門店"); ui.toManage(); ui.waitFor("王老闆")
        ui.await("名册拉到了") { server.count("/biz/store/staff-roster") > 0 }
        val context = server.seen.first { it.path!!.startsWith("/biz/context") }
        assertEquals("Bearer ${FakeServer.TOKEN}", context.getHeader("Authorization")); assertEquals("S1", context.getHeader("X-Store-No"))
        ui.await("设备密钥存好了") { TestApp.secure.map.values.any { FakeServer.DEVICE_TOKEN in it } }
        assertEquals("进店和拉名册同时要绑，只绑一次", 1, server.count("/biz/devices/current/store"))
        val device = server.seen.first { it.path == "/biz/devices/current/store" }.getHeader("X-Device-Id")
        assertEquals("名册用同一个设备号", device, server.seen.first { it.path!!.startsWith("/biz/store/staff-roster") }.getHeader("X-Device-Id"))
    }

    @Test fun `令牌、密码、设备密钥只进加密存储，不落在普通文件里`() {
        ui.enterStore()
        ui.await("设备密钥存好了") { TestApp.secure.map.values.any { FakeServer.DEVICE_TOKEN in it } }
        assertTrue(TestApp.secure.map.values.any { FakeServer.TOKEN in it })
        // 设定没变就不会重写档案，而前一个测试的档案可能已经清掉：写一笔新的，让整份重新落盘
        runBlocking { GlobalContext.get().get<SettingsRepository>().putString("test_probe", UUID.randomUUID().toString()) }
        fun plain() = TestApp.files!!.walkTopDown().filter { it.isFile }.toList()
        ui.await("门店设置写进普通文件了") { plain().any { "S1" in it.readText(Charsets.ISO_8859_1) } }
        val files = plain()
        listOf(FakeServer.TOKEN, FakeServer.DEVICE_TOKEN, FakeServer.SECRET).forEach { secret ->
            assertEquals(emptyList<String>(), files.filter { secret in it.readText(Charsets.ISO_8859_1) }.map { it.name })
        }
        assertFalse("密码哪里都不留", TestApp.secure.map.values.any { FakeServer.SECRET in it })
    }

    @Test fun `只有一家店就直接进`() { server.stores = listOf("S1" to "西門店"); ui.signIn(); ui.toManage() }

    @Test fun `帐号密码不对留在登入页`() {
        server.loginError = """{"code":10456,"msg":"bad"}"""
        ui.signIn(); ui.await("有错误提示") { ui.shows("密碼") && ui.shows("錯誤") || ui.shows("不正確") || ui.shows("不對") }
        ui.shot("login-error"); assertTrue(ui.shows("密碼登入"))
    }

    @Test fun `临时密码登入要先改密码`() {
        server.mustChange = true
        ui.signIn(); ui.waitFor("設定新密碼"); ui.shot("change-password")
        assertEquals("还没进去，不能要令牌", 0, server.count("/biz/auth/identities/enter"))
    }

    @Test fun `忘记密码可以去可以回`() { ui.tap("忘記密碼"); ui.waitUntil(WAIT_MS) { ui.shows("驗證碼") }; ui.shot("forgot") }

    @Test fun `令牌失效回到登入页并说明原因`() {
        ui.enterStore()
        server.expired = true
        TestApp.network.set(false); TestApp.network.set(true)
        // 后台请求可能先碰到失效，已经被带回登入页就不用再按
        ui.await("还在店里或已被带走") { ui.shows("切換門店") || ui.shows("登入已過期") }
        runCatching { ui.onAllNodesWithText("切換門店").onLast().performScrollTo().performClick() }
        ui.waitFor("登入已過期"); // 后台心跳也是 POST，脚手架分不出来，两种说明都可能（05 清单）
        ui.await("有说明") { ui.shows("登入後可以繼續使用") || ui.shows("請先查訂單") }; ui.shot("login-expired")
        assertFalse("令牌清掉了", TestApp.secure.map.values.any { FakeServer.TOKEN in it })
    }
}
