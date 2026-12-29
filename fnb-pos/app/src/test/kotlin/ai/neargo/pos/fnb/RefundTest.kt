package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.PermCodes
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.printing.PrintSettingsStore
import ai.neargo.pos.core.printing.TextLayout
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.doc
import ai.neargo.pos.feature.orders.RefundResult
import ai.neargo.pos.feature.orders.toRefundSlip
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.fnb.FakeRefunds.Mode
import ai.neargo.pos.fnb.ui.order.PadOrders
import ai.neargo.pos.fnb.ui.order.RefundMemo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/** 收款单退款，正式接线、假的服务端：同一笔不会退两次，换人换店都查得到，也串不到别家店 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class RefundTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val koin get() = GlobalContext.get()
    private val back get() = TestApp.server.refunds
    private val drawer get() = TestApp.server.drawer

    @After fun down() {
        // 存档一个进程共用，别留给下一个测试
        runBlocking { val m = koin.get<RefundMemo>(); listOf("S1", "S2").forEach { s -> m.of(s).forEach { m.settled(s, it.orderNo) } } }
        forgetSales(); stopKoin(); TestApp.server.web.shutdown(); TestApp.reset()
    }

    private fun part(text: String) { ui.waitFor(text); val n = ui.onAllNodes(hasText(text, substring = true)).onFirst(); runCatching { n.performScrollTo() }; n.performClick() }
    private fun orders(page: String) { ui.tap("訂單"); ui.waitFor("餐飲訂單"); ui.onAllNodesWithText(page).onFirst().performClick() }
    private fun bill(title: String) { orders("收款單"); part(title); ui.waitFor("付款方式") }
    /** 停在确认页，原因已选 */
    private fun toConfirm(yuan: String) { ui.await("明细读好，可以退") { ui.onAllNodesWithText("退款").fetchSemanticsNodes().isNotEmpty() }; ui.press("退款"); ui.waitFor("可退"); ui.fill(0, yuan); ui.press("下一步"); ui.waitFor("確認退款"); ui.tap("商品瑕疵") }
    private fun send() = ui.press("確認退款")
    private fun loseIt(title: String, yuan: String, how: Mode = Mode.Lost) { bill(title); toConfirm(yuan); back.mode = how; send(); ui.await("送出了") { back.keys.isNotEmpty() }; ui.waitFor("不會重複退款"); back.mode = Mode.Ok }
    private fun shown(no: String) = ui.await("明细换成 $no") { ui.onAllNodesWithText(no).fetchSemanticsNodes().isNotEmpty() }
    private fun leave() { ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle() }
    private fun go(store: String) { ui.toManage(); ui.tap("切換門店"); ui.tap("測試餐廳 · $store"); ui.toManage(); ui.waitFor(store) }

    @Test fun `退一部分再退一部分不能超过可退的`() {
        ui.enterStore(); bill("滷肉飯便當"); toConfirm("200"); send(); ui.waitFor("NT$200"); ui.await("退了") { back.done.size == 1 }
        ui.waitFor("列印退款單"); ui.shot("rf-done"); ui.press("回訂單"); ui.waitFor("NT$300")
        toConfirm("999"); ui.waitFor("NT$300"); send(); ui.await("又退了") { back.done.size == 2 }
        assertEquals(listOf(20_000L, 30_000L), back.done.map { it.minor })
        ui.waitFor("列印退款單"); ui.press("回訂單"); ui.waitFor("已退款"); ui.waitForIdle(); assertFalse("退完了不能再退", ui.onAllNodesWithText("退款").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `只输金额收的单 在快捷支付里看得到也退得了`() {
        ui.enterStore(); orders("收款單"); ui.waitFor("滷肉飯便當"); assertFalse(ui.shows("#1003"))
        part("快捷支付"); part("#1003"); ui.waitFor("付款方式"); ui.shot("rf-quick"); toConfirm("40"); send(); ui.await("退了") { back.done.size == 1 }
        assertEquals("OS1003" to 4_000L, back.done.single().let { it.bill.no to it.minor })
        // 退完回来还在快捷支付
        ui.waitFor("列印退款單"); ui.press("回訂單"); ui.waitFor("#1003")
    }

    @Test fun `连点两次只退一笔`() {
        ui.enterStore(); bill("滷肉飯便當"); toConfirm("200"); back.slowMs = 800
        val b = ui.onAllNodesWithText("確認退款").onLast(); b.performClick(); runCatching { ui.onAllNodesWithText("確認退款").onLast().performClick() }
        ui.waitFor("列印退款單"); assertEquals(1, back.keys.size); assertEquals(1, back.done.size)
    }

    @Test fun `没收到结果离开再进来只能接着处理那一笔`() {
        ui.enterStore(); loseIt("滷肉飯便當", "200"); assertEquals(1, back.done.size)
        leave(); ui.waitFor("查詢退款狀態"); ui.shot("rf-order-unsure"); ui.press("查詢退款狀態"); ui.waitFor("上次送出後沒有收到結果"); ui.waitFor("NT$200"); ui.shot("rf-unsure")
        assertFalse("不能另外填金额", ui.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty())
        ui.press("再送一次"); ui.waitFor("這筆上次就退好了"); ui.shot("rf-replayed")
        assertEquals("还是那一笔", 1, back.done.size); assertEquals("键没换", 1, back.keys.distinct().size)
        ui.press("回訂單"); ui.waitFor("NT$300"); ui.waitFor("退款"); assertFalse(ui.shows("查詢退款狀態"))
    }

    @Test fun `真的没退到的再送一次才退`() {
        ui.enterStore(); loseIt("珍珠奶茶", "100", Mode.Dropped); assertEquals(0, back.done.size)
        leave(); ui.press("查詢退款狀態"); back.mode = Mode.Dropped; ui.press("再送一次"); ui.waitFor("還是沒有收到結果"); back.mode = Mode.Ok
        ui.press("再送一次"); ui.waitFor("列印退款單"); assertFalse(ui.shows("這筆上次就退好了")); assertEquals(1, back.done.size); assertEquals(1, back.keys.distinct().size)
    }

    @Test fun `服务端出错也算不知道结果`() {
        ui.enterStore(); bill("滷肉飯便當"); toConfirm("200"); back.mode = Mode.Broken; send(); ui.await("送出了") { back.keys.size == 1 }; ui.waitFor("失敗"); back.mode = Mode.Ok
        // 退回去改金额：服务端已经退了 200，不能再送一笔 100
        leave(); ui.retype(0, "100"); ui.press("下一步"); ui.waitFor("確認退款"); send(); ui.waitFor("先不要再退"); assertEquals(1, back.done.size); assertEquals(1, back.keys.size)
    }

    @Test fun `换店看不到上一家的换回来和换人都还在`() {
        ui.enterStore(); loseIt("滷肉飯便當", "200"); leave()
        go("信義店"); orders("退款單"); ui.waitFor("這段日期沒有退款"); ui.shot("rf-other-store"); assertFalse(ui.shows("待確認"))
        orders("收款單"); ui.waitFor("信義的咖啡"); assertFalse(ui.shows("滷肉飯便當"))
        assertTrue("拿甲店的单号也退不了", runBlocking { koin.get<PadOrders>().refundStoreOrder("OS1001", Money(50), "其他", "k-other-store") } is AppResult.Err); assertEquals(1, back.done.size)
        go("西門店"); orders("退款單"); part("1001"); ui.waitFor("上次送出後沒有收到結果")
        ui.runOnUiThread { koin.get<SessionFlow>().signOut() }; ui.waitFor("員工登入"); ui.tap("手機號碼"); ui.enterStore()
        orders("退款單"); ui.waitFor("待確認"); part("待確認"); ui.waitFor("上次送出後沒有收到結果"); ui.press("再送一次"); ui.waitFor("這筆上次就退好了"); assertEquals(1, back.done.size)
    }

    @Test fun `重开应用还记得`() {
        ui.enterStore(); loseIt("滷肉飯便當", "200")
        // 进程重开：内存里的都没了，只剩存档
        val again = RefundMemo(koin.get<SettingsRepository>()); val pend = PendingRefunds()
        val orders = PadOrders(koin.get(), again, pend, koin.get())
        runBlocking {
            orders.restore(); assertEquals(Money(200), pend.items.value.single().request.amount)
            assertTrue("不能另外退一笔", orders.refundStoreOrder("OS1001", Money(100), "其他", "k-new-one") is AppResult.Err)
            val r = orders.resend(orders.unsure("OS1001")!!) as AppResult.Ok; assertTrue(r.value.replayed); assertEquals(null, orders.unsure("OS1001"))
        }
        assertEquals(1, back.done.size); assertEquals(1, back.keys.distinct().size)
    }

    @Test fun `退现金和原路退要的权限分开看`() {
        TestApp.server.perms = """"owner":false,"perms":["${PermCodes.ORDER_VIEW}","${PermCodes.CASH_REFUND}"]"""
        ui.enterStore(); bill("滷肉飯便當"); ui.waitFor("退款"); assertTrue(ui.onAllNodesWithText("退款").fetchSemanticsNodes().isNotEmpty())
        part("珍珠奶茶"); shown("#1002"); ui.waitForIdle(); assertFalse("只能退现金的人不能原路退", ui.onAllNodesWithText("退款").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `只能原路退的人不能退现金`() {
        TestApp.server.perms = """"owner":false,"perms":["${PermCodes.ORDER_VIEW}","${PermCodes.PAY_REFUND}"]"""
        ui.enterStore(); bill("珍珠奶茶"); shown("#1002"); ui.await("能退") { ui.onAllNodesWithText("退款").fetchSemanticsNodes().isNotEmpty() }
        part("滷肉飯便當"); shown("#1001"); ui.waitForIdle(); assertFalse(ui.onAllNodesWithText("退款").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `退的现金从本班钱箱应有扣掉`() {
        ui.enterStore(); bill("滷肉飯便當"); toConfirm("200"); send(); ui.waitFor("列印退款單"); assertEquals(180_000L, drawer.expected(drawer.shift!!))
        ui.toManage(); ui.tap("交班與錢箱"); ui.waitFor("NT$1,800"); ui.shot("rf-shift")
    }

    @Test fun `没开班照脚手架规则不挡退现金`() {
        drawer.shift = null; ui.enterStore(); bill("滷肉飯便當"); toConfirm("200"); send(); ui.waitFor("列印退款單"); assertEquals(1, back.done.size)
    }

    @Test fun `退款单印现在这家店的抬头`() {
        ui.enterStore(); go("信義店"); val prints = koin.get<PrintSettingsStore>(); ui.await("抬头换好") { prints.settings.value.layout.header == "信義店" }
        bill("信義的咖啡"); toConfirm("50"); send(); ui.waitFor("列印退款單"); assertEquals("OS2001", back.done.single().bill.no)
        // 和「列印退款單」同一个版面、同一份设定
        val o = (runBlocking { koin.get<PadOrders>().get("OS2001") } as AppResult.Ok).value
        val text = TextLayout.plain(RefundResult.Done("SRF1", "退現金", 0, o).toRefundSlip(o, Money(50), "商品瑕疵", "1001", emptyMap()).doc(prints.settings.value)).joinToString("\n")
        assertTrue(text, "信義店" in text); assertFalse("西門店" in text)
    }
}
