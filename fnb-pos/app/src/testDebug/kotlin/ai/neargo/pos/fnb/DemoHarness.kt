package ai.neargo.pos.fnb

import ai.neargo.pos.feature.dine.PrepaidMode
import ai.neargo.pos.feature.dine.FakeDinePrepaidRepository
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.DinePrepaidRepository
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.sale.CartLine
import ai.neargo.pos.feature.sale.FakeOrderNumbers
import ai.neargo.pos.feature.sale.FakePaymentApi
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.PaySim
import ai.neargo.pos.feature.sale.PaymentApi
import ai.neargo.pos.core.common.ManualNetworkStatus
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.common.SecureStore
import ai.neargo.pos.feature.shift.CardBatchApi
import ai.neargo.pos.feature.shift.FakeCardBatchApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.koin.dsl.module

/** 示范模式的应用：和 -PposDemo=true 打出来的一样，只多了测试能控制的网路和刷卡批次 */
open class DemoTestApp : FnbPosApp() {
    override val demo = true
    /** 当成先付后吃的门店 */
    protected open val prepayStore get() = false
    override val extra = module {
        single<NetworkStatus> { network }
        single<SecureStore> { MemorySecure() }
        single<CardBatchApi> { batch }
        if (prepayStore) single<DinePrepaidRepository> { PrepayStore(FakeDinePrepaidRepository(menu = { (get<DineRepository>().board() as AppResult.Ok).value.menu }, delayMs = 0)) }
        single<PaymentApi> { SpyPayments(FakePaymentApi(PaySim(), FakeOrderNumbers(), delayMs = 300, qrPayMs = 1_000)) }
    }

    // 设置存储一个进程只有一份，写在先启动的那个应用的目录：查档案的测试要知道是哪里
    override fun onCreate() { if (TestApp.files == null) TestApp.files = filesDir; super.onCreate() }

    companion object {
        var network = ManualNetworkStatus()
        var batch = FakeCardBatchApi(latencyMs = 0)
        /** 送出去的付款码和幂等键 */
        val scans = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String>>()
        var scanFail: AppResult.Err? = null
        fun reset() { network = ManualNetworkStatus(); batch = FakeCardBatchApi(latencyMs = 0); scans.clear(); scanFail = null }
    }
}

/** 权限读到之前入口是灰的，等它能按 */
fun PadRule.openShiftPage() {
    toManage()
    waitUntil("等「交班與錢箱」能按", WAIT_MS) { onAllNodes(hasText("交班與錢箱") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    tap("交班與錢箱")
}

/** 按键盘。快捷金额也有「0」，键盘在它后面 */
fun PadRule.pad(digits: String) = digits.forEach { d -> onAllNodesWithText(d.toString()).onLast().performClick() }

/** 备用金 2,000 开班；这时钱箱应有 2,000 + 3,450 − 200 = 5,250 */
fun PadRule.openShift() {
    openShiftPage(); waitFor("開始營業")
    pad("2000"); tap("開始營業"); waitFor("NT$5,250")
}

fun PadRule.pieces(face: String, n: String) {
    onAllNodesWithText(face).onFirst().performScrollTo().performClick(); pad(n)
}

/** 点到刚好 5,250 */
fun PadRule.countExact() { pieces("NT$1,000", "5"); pieces("NT$100", "2"); pieces("NT$50", "1") }

fun PadRule.enabled(text: String) { waitForIdle(); onAllNodesWithText(text).onLast().assertIsEnabled() }
fun PadRule.disabled(text: String) { waitForIdle(); onAllNodesWithText(text).onLast().assertIsNotEnabled() }

/** 右栏也有「現金進出」这一行，分页在最前面 */
fun PadRule.cashIoTab() { onAllNodesWithText("現金進出").onFirst().performClick(); waitFor("本班紀錄") }

fun PadRule.closeShift() { tap("交班結帳"); waitFor("確認交班？"); tap("交班結帳") }

/** 示范资料是先吃后付，换成先付后吃的门店 */
class PrepayTestApp : DemoTestApp() { override val prepayStore get() = true }

class PrepayStore(private val repo: DinePrepaidRepository) : DinePrepaidRepository by repo {
    override suspend fun floor() = when (val r = repo.floor()) { is AppResult.Ok -> AppResult.Ok(r.value.copy(mode = PrepaidMode.On)); is AppResult.Err -> r }
    override suspend fun storePrepays() = true
}

/** 记下每次送出的扫码；[DemoTestApp.scanFail] 不为空就回它 */
class SpyPayments(private val api: PaymentApi) : PaymentApi by api {
    override suspend fun scanCode(lines: List<CartLine>, total: Money, code: String, idempotencyKey: String): AppResult<PaidOrder> {
        DemoTestApp.scans += code to idempotencyKey
        return DemoTestApp.scanFail ?: api.scanCode(lines, total, code, idempotencyKey)
    }
}

/** 骨架画面看不出来，照列表里有没有东西等 */
fun PadRule.waitForLoad(millis: Long = 1_500) { mainClock.advanceTimeBy(millis); Thread.sleep(400); waitForIdle() }

/** 清单里第一笔写着 [part] 的 */
fun PadRule.tapPart(part: String) {
    waitUntil("等「$part」", WAIT_MS) { onAllNodes(hasText(part, substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    onAllNodes(hasText(part, substring = true) and hasClickAction()).onFirst().performScrollTo().performClick(); waitForIdle()
}
