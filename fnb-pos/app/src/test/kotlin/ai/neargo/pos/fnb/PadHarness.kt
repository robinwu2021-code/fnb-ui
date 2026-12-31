package ai.neargo.pos.fnb

import ai.neargo.pos.core.auth.PermissionSource
import ai.neargo.pos.core.common.ManualNetworkStatus
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.common.SecureStore
import ai.neargo.pos.core.common.TimeSource
import ai.neargo.pos.core.network.ApiConfig
import ai.neargo.pos.core.network.MerchantGatewayStatus
import ai.neargo.pos.core.network.StoreScope
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.koin.dsl.module
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** 单测机没有系统密钥库，用内存代替；其余接线和正式的一样 */
class MemorySecure : SecureStore {
    val map = ConcurrentHashMap<String, String>()
    override suspend fun put(key: String, value: String) { map[key] = value }
    override suspend fun get(key: String) = map[key]
    override suspend fun remove(key: String) { map.remove(key) }
}

/** 网路、服务端、时间由测试控制 */
class TestApp : FnbPosApp() {
    override val extra = module {
        single<NetworkStatus> { network }
        single<SecureStore> { secure }
        single { val scope = get<StoreScope>(); ApiConfig(server.web.url("/").toString().trimEnd('/'), scopeHeaders = scope::headers) }
        single { MerchantGatewayStatus(network) { reachable } }
        single { PermissionSource(get(), get(), TimeSource { System.currentTimeMillis() + ahead }) }
    }
    override fun onCreate() { if (files == null) files = filesDir; super.onCreate() }

    companion object {
        /** 设置存储在一个进程里只有一份，一直写在第一次启动的那个目录 */
        var files: File? = null
        var network = ManualNetworkStatus(); var reachable = true; var secure = MemorySecure(); var ahead = 0L
        var server = FakeServer()
        fun reset() { network = ManualNetworkStatus(); reachable = true; secure = MemorySecure(); ahead = 0L; server = FakeServer() }
    }
}

typealias PadRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

fun PadRule.shows(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
fun PadRule.waitFor(text: String) = try { waitUntil(6_000) { shows(text) } } catch (e: ComposeTimeoutException) {
    throw AssertionError("等不到「$text」，画面上是：" + onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text) }.joinToString(), e)
}
/** 等画面以外的事。一定要顺便推动主线程：Robolectric 只在碰画面时才跑主线程上排着的工作，只看服务端会等到超时 */
fun PadRule.await(what: String, done: () -> Boolean) = waitUntil(what, 6_000) { waitForIdle(); done() }
/** 在捲动的清单里就先捲到看得见 */
fun PadRule.tap(text: String) { waitFor(text); val n = onAllNodesWithText(text).onLast(); try { n.performScrollTo() } catch (_: AssertionError) { }; n.performClick() }
fun PadRule.keys(digits: String) = digits.forEach { d -> onAllNodesWithText(d.toString()).onFirst().performClick() }

/** 按栏位顺序填 */
fun PadRule.fill(index: Int, text: String) = onAllNodes(hasSetTextAction())[index].performTextInput(text)

/** 清掉重填 */
fun PadRule.retype(index: Int, text: String) = onAllNodes(hasSetTextAction())[index].performTextReplacement(text)

fun PadRule.signIn() {
    waitFor("密碼登入"); fill(0, FakeServer.PHONE); fill(1, FakeServer.SECRET); tap("登入")
}
fun PadRule.enterStore() { signIn(); tap("測試餐廳 · 西門店"); toManage() }

/** 能点餐的人进店先看桌台，人员、班次、列印在「管理」 */
fun PadRule.toManage() {
    waitUntil("等「管理」", 6_000) { shows("我的權限") || onAllNodesWithText("管理").fetchSemanticsNodes().isNotEmpty() }
    if (!shows("我的權限")) tap("管理")
    waitFor("我的權限")
}

/** 把现在的画面存成图，给 tools/screens.sh 比对。不限哪个 Activity：组件页用的是调试包自己的那一个 */
fun <A : ComponentActivity> AndroidComposeTestRule<ActivityScenarioRule<A>, A>.shot(name: String) {
    waitForIdle()
    runOnUiThread {
        val v = activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
