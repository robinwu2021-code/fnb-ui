package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.CashController
import ai.neargo.pos.feature.sale.CheckoutApi
import ai.neargo.pos.feature.sale.NearPaySpeech
import ai.neargo.pos.feature.sale.OrderLog
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.SaleController
import ai.neargo.pos.feature.sale.SaleUi
import ai.neargo.pos.feature.sale.ShownQr
import ai.neargo.pos.feature.sale.ShownQrs
import ai.neargo.pos.feature.sale.UnsureDesk
import ai.neargo.pos.glue.takeDineCharge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/** 收款要用的脚手架能力 */
class PayDeps(val cart: CartStore, val checkout: CheckoutApi, val payments: PadPayments, val orders: OrderLog, val network: NetworkStatus, val speech: NearPaySpeech, val shown: ShownQrs, val store: () -> String? = { null })

sealed interface PayStep {
    /** 输入要收多少 */
    data object Amount : PayStep
    /** 选收款方式；现金也在这一步收 */
    class Choose(val bill: Bill, val cash: CashController) : PayStep
    /** 从 [from] 来，不收了就回到那里，打好的实收还在 */
    class Scan(val from: Choose, val c: ScanCollect) : PayStep
    class Show(val from: Choose, val c: QrCollect) : PayStep
    class Paid(val order: PaidOrder, val bill: Bill? = null) : PayStep { val dine get() = bill?.dine != null }
    /** 上一位的现金已经送出去、人却登出了：等它回来才换下一位 */
    class Closing(val bill: Bill) : PayStep
}

/** [printerDown] 店里设了印表机不可用就不收款 */
data class CheckoutUi(
    val step: PayStep = PayStep.Amount, val digits: String = "", val chosen: PadMethod? = null,
    val starting: Boolean = false, val printerDown: Boolean = false,
) {
    val amount get() = Money(digits.toLongOrNull() ?: 0)
}

/**
 * 平板收一笔款：输入金额（或从餐饮帐单来）→ 选方式 → 收 → 结果。全应用一份：转屏、切走再回来、换语言，都还在原来那一步，
 * 正在等的付款也不会断。
 */
class CheckoutDesk(private val deps: PayDeps, val slips: SaleSlips, private val scope: CoroutineScope) {
    private val state = MutableStateFlow(CheckoutUi())
    val ui: StateFlow<CheckoutUi> = state.asStateFlow()
    private var staff: Pair<String, String>? = null
    /** 手上的单是哪家店的 */
    private var store: String? = null
    /** 换一单就换一个：晚到的结果凭它知道画面还是不是自己的 */
    private var turn = Any()
    /** 等上一位的现金有结果时，先记着谁要用 */
    private var waiting: Pair<String, String>? = null
    /** 结果不明的那笔怎么处理；没有记录的接口（示范）为 null */
    var unsure: UnsureDesk? = null; private set

    /** 没查清就离开的收款码 */
    val codes = LeftCodes(deps.shown, deps.orders, scope)

    /** 餐饮的一笔收到了：写回餐饮。登出后才查到的也会叫 */
    var onDinePaid: (Bill, String) -> Unit = { _, _ -> }

    /** 正在等付款、或钱收到一半：不能换人、换店 */
    val holding: Boolean get() = when (val s = state.value.step) {
        is PayStep.Choose -> s.cash.ui.value.busy
        is PayStep.Scan, is PayStep.Show, is PayStep.Closing -> true
        else -> false
    }

    /** 进页。换了人或换了店就从头开始，不接着收上一位、上一家店的 */
    fun enter(id: String, name: String) {
        if (state.value.step is PayStep.Closing) { waiting = id to name; return }
        val here = deps.store()
        if (staff?.first == id && store == here || holding) return
        staff = id to name; store = here
        unsure = deps.checkout.unsure?.let { UnsureDesk(it, deps.cart, deps.checkout, deps.orders, scope, name, { foundPaid(it) }) { reset() } }
        reset()
    }

    fun key(k: String) = state.update { if (it.step != PayStep.Amount || it.starting) it else it.copy(digits = SaleController.keypad(it.digits, k, SaleUi.MAX_AMOUNT_DIGITS), printerDown = false) }

    /** 「開始收款」：金额定下来，去选方式 */
    fun start() {
        val u = state.value
        if (u.step != PayStep.Amount || u.starting || u.amount.yuan <= 0) return
        state.update { it.copy(starting = true, printerDown = false) }
        scope.launch {
            val down = slips.blocksPayment()
            if (state.value.starting) state.update { it.copy(starting = false, printerDown = down, step = if (down) PayStep.Amount else choose(it.amount), chosen = null) }
        }
    }

    /** 收餐饮的一笔；先叫过 [enter]。回 false＝没接：上一笔还没有结果，或印表机不可用（[blocked]） */
    suspend fun take(c: DineCharge, blocked: () -> Unit): Boolean {
        if (holding || staff == null) return false
        if (slips.blocksPayment()) { blocked(); return false }
        if (holding || deps.store() != store || !takeDineCharge(deps.cart, c)) return false
        turn = Any(); state.value = CheckoutUi(chooseNow(c))
        return true
    }

    /** 这张餐饮单取消、作废了：还没开始收的就不收了 */
    fun dropped(storeOrderNo: String) {
        val bill = (state.value.step as? PayStep.Choose)?.bill ?: return
        if (!holding && bill.storeOrderNo == storeOrderNo) reset()
    }

    private fun choose(amount: Money): PayStep.Choose { deps.cart.clear(); deps.cart.addAmount(amount, null); return chooseNow(null) }

    private fun chooseNow(dine: DineCharge?): PayStep.Choose {
        val name = staff?.second.orEmpty(); val s = deps.cart.state.value
        // 离线收现金还没定，不接离线单：断网时控制器会说「請連線後確認現金收款」
        val bill = Bill(s.lines, s.total, name, dine, s.existingOrder?.storeOrderNo)
        return PayStep.Choose(bill, CashController(deps.cart, deps.checkout, deps.orders, scope, name, network = deps.network, onPaid = whenPaid(bill)))
    }

    fun pick(m: PadMethod) { if (!holding) state.update { if (it.step is PayStep.Choose) it.copy(chosen = m) else it } }

    /** 选了扫码或收款码之后按「收款」 */
    fun go() {
        val u = state.value; val s = u.step as? PayStep.Choose ?: return
        if (holding) return
        when (u.chosen) {
            PadMethod.Cash -> s.cash.confirm()
            PadMethod.Scan -> move(PayStep.Scan(s, ScanCollect(s.bill, deps, scope, whenPaid(s.bill))))
            PadMethod.Show -> move(PayStep.Show(s, QrCollect(s.bill, deps, scope, whenPaid(s.bill)) { move(s) }))
            PadMethod.Card, null -> Unit
        }
    }

    /** 不扫了，换一种 */
    fun leaveScan() { (state.value.step as? PayStep.Scan)?.takeIf { it.c.free }?.let { move(it.from) } }

    /** 改金额；餐饮的一笔是回去看帐单 */
    fun toAmount() {
        if (state.value.step !is PayStep.Choose || holding) return
        deps.cart.clear(); state.update { it.copy(step = PayStep.Amount, chosen = null) }
    }

    /** 收好了，下一笔 */
    fun next() { if (state.value.step is PayStep.Paid) reset() }

    /** 「先收下一位」：结果不明的那笔先放着，提醒还在；之后查到什么都不动新的单 */
    fun nextCustomer() {
        when (val s = state.value.step) {
            is PayStep.Show -> if (s.c.stage.value == QrStage.Unknown) { reset(); drop(s.c) }
            is PayStep.Choose -> if (!holding) scope.launch { deps.checkout.unsure?.setAside(deps.cart.state.value); if (state.value.step === s) reset() }
            else -> Unit
        }
    }

    /** 「仍要離開」：回到选方式，这一单还在；旧码接着查 */
    fun leaveAnyway() {
        val c = (state.value.step as? PayStep.Show)?.c ?: return
        val id = c.ui.value.qr?.id ?: return
        if (c.stage.value == QrStage.Unknown) { keep(c, id); c.leaveAnyway() }
    }

    /** 离开后查到这一单已付，店员按「完成」 */
    fun finishLeft(q: ShownQr) {
        val bill = (state.value.step as? PayStep.Choose)?.bill ?: return
        if (!holding) scope.launch { codes.finish(q, bill)?.let { paid(it, bill); if (bill.dine != null) onDinePaid(bill, it) } }
    }

    private fun drop(c: QrCollect) { c.drop()?.let { keep(c, it.id) } }

    private fun keep(c: QrCollect, id: String) = codes.keep(c, id) { no, listed ->
        if (c.bill.dine != null) onDinePaid(c.bill, no)
        // 没有提醒条可按，又还停在这一单：直接到结果，免得再收一次
        if (!listed && !holding && (state.value.step as? PayStep.Choose)?.bill === c.bill) paid(no, c.bill)
    }

    /** 登入结束。等到一半的收款码在背景查；送出去的现金要等它回来，它记单时用的是共用的购物车 */
    fun signedOut() {
        val s = state.value.step
        staff = null; unsure = null; waiting = null; turn = Any()
        (s as? PayStep.Show)?.c?.let(::drop)
        if (s is PayStep.Closing) return
        if (s !is PayStep.Choose || !s.cash.ui.value.busy) return reset()
        state.value = CheckoutUi(PayStep.Closing(s.bill))
        scope.launch {
            // 核对完到送出之间会闪一下不忙，让一步再看
            while (s.cash.ui.value.busy) { s.cash.ui.first { !it.busy }; yield() }
            reset(); waiting?.let { (id, name) -> waiting = null; enter(id, name) }
        }
    }

    private fun reset() {
        if (state.value.step !is PayStep.Paid && state.value.step != PayStep.Amount) deps.cart.clear()
        turn = Any(); state.value = CheckoutUi()
    }
    private fun move(to: PayStep) = state.update { it.copy(step = to) }

    /** 画面还停在这一单才跳到结果。不是了就只记订单；登出时购物车已清空，补回原来的商品 */
    private fun whenPaid(bill: Bill): (String) -> Unit {
        val mine = turn
        return { no ->
            if (turn === mine) paid(no, bill) else deps.orders.find(no)?.takeIf { it.lines.isEmpty() }?.let { deps.orders.add(it.copy(lines = bill.lines)) }
            if (bill.dine != null) onDinePaid(bill, no)
        }
    }

    /** 结果不明的那笔查到已付：正在收的就是它时，也要写回餐饮 */
    private fun foundPaid(no: String) {
        val bill = (state.value.step as? PayStep.Choose)?.bill
        paid(no, bill)
        if (bill?.dine != null) onDinePaid(bill, no)
    }

    private fun paid(no: String, bill: Bill?) {
        val order = deps.orders.find(no) ?: return reset()
        deps.cart.clear()
        state.value = CheckoutUi(PayStep.Paid(order, bill))
        slips.paid(order)
    }
}
