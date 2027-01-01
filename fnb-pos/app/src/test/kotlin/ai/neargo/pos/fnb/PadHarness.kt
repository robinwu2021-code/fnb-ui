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
import android.os.Looper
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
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

/** 等画面上出现某样东西最多等多久。几个测试进程同时跑、机器忙的时候 6 秒不够，会偶尔超时；等到了就马上往下走，放宽不拖慢 */
const val WAIT_MS = 20_000L
/**
 * 在测试线程上等一件读写本机设置的事。测试线程就是主线程，而 DataStore 会把排在前面的写入放回它原来的线程跑：
 * 应用里正好有一笔排在主线程上时，直接 runBlocking 会两边互等，整个测试进程卡死不动。所以放到别的线程做，这边边等边让主线程干活。
 */
fun <T> offMain(block: suspend () -> T): T {
    val job = CoroutineScope(Dispatchers.IO).async { block() }
    val end = System.currentTimeMillis() + WAIT_MS
    while (!job.isCompleted) {
        check(System.currentTimeMillis() < end) { "等了 ${WAIT_MS / 1000} 秒，本机设置还没读写完" }
        shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(2)
    }
    return runBlocking { job.await() }
}

/** 截图前等画面停下来最多等多久 */
private const val SETTLE_MS = 3_000L

fun PadRule.shows(text: String) = onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
fun PadRule.waitFor(text: String) = try { waitUntil(WAIT_MS) { shows(text) } } catch (e: ComposeTimeoutException) {
    throw AssertionError("等不到「$text」，画面上是：" + onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text) }.joinToString(), e)
}
/** 等画面以外的事。一定要顺便推动主线程：Robolectric 只在碰画面时才跑主线程上排着的工作，只看服务端会等到超时 */
fun PadRule.await(what: String, done: () -> Boolean) = waitUntil(what, WAIT_MS) { waitForIdle(); done() }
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

/** 能点餐的人进店先看桌台，人员、班次、列印在「管理」。窄屏的管理页只有菜单、没有「我的權限」，所以认菜单上的「換人／登出」 */
fun PadRule.toManage() {
    waitUntil("等「管理」", WAIT_MS) { shows("換人／登出") || onAllNodesWithText("管理").fetchSemanticsNodes().isNotEmpty() }
    if (!shows("換人／登出")) tap("管理")
    waitFor("換人／登出")
}

/**
 * 把现在的画面存成图，给 tools/screens.sh 比对。不限哪个 Activity：组件页用的是调试包自己的那一个。
 * 开页后才读回来的东西（「日結」按钮、「更多工作」的数量）不归 Compose 的空闲管，只等空闲会时有时无：
 * 连着三张一样才算画面停了，再存。要拍的就是「过一会会自己变掉」的那一刻时传 [settle] = false，马上拍。
 */
fun <A : ComponentActivity> AndroidComposeTestRule<ActivityScenarioRule<A>, A>.shot(name: String, settle: Boolean = true) {
    var last = frame(); var same = 0; val end = System.currentTimeMillis() + SETTLE_MS
    while (settle && same < 2 && System.currentTimeMillis() < end) {
        Thread.sleep(40); val next = frame()
        same = if (next.pixels().contentEquals(last.pixels())) same + 1 else 0; last = next
    }
    File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { last.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** 对话框是另一个窗口，[shot] 拍不到：把最上面那个对话框单独存成一张，只有框本身 */
fun PadRule.shotDialog(name: String) {
    waitForIdle()
    val box = runOnUiThread<Bitmap> {
        val v = checkNotNull(ShadowDialog.getLatestDialog()?.window) { "没有打开的对话框" }.decorView
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }
    File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { box.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

/** 日结要按两次：页上的「確認日結」只打开确认框，框里那一颗才结 */
fun PadRule.confirmDayEnd() { tap("確認日結"); waitFor("確認日結？"); tap("確認日結") }

private fun <A : ComponentActivity> AndroidComposeTestRule<ActivityScenarioRule<A>, A>.frame(): Bitmap {
    waitForIdle()
    return runOnUiThread<Bitmap> {
        val v = activity.window.decorView
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }
}

private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
