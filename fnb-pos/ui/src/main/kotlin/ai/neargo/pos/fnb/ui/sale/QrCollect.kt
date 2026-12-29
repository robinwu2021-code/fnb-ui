package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.feature.sale.QrPhase
import ai.neargo.pos.feature.sale.StoreQr
import ai.neargo.pos.feature.sale.StoreQrController
import ai.neargo.pos.feature.sale.StoreQrUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

/** 收款码现在到哪一步；[Unknown] 不知道付了没有：先查，要走得自己选「仍要離開」 */
enum class QrStage { Making, Waiting, Confirming, Checking, Unknown, Failed }

/**
 * 显示收款码。出码、等付款、离开前查清楚，都由脚手架的 [StoreQrController] 管；没查清就离开的，由 [ShownQrs] 接着查。
 * 这里只把它的状态换成平板画面的几步，并且各笔用自己的购物车（[cart]），不碰下一位的。
 */
class QrCollect(val bill: Bill, deps: PayDeps, outside: CoroutineScope, onPaid: (String) -> Unit, private val onLeft: () -> Unit) {
    private val notPaid = MutableStateFlow(false)
    private var closed = false
    /** 离开时整个停掉 */
    private val scope = CoroutineScope(outside.coroutineContext + SupervisorJob(outside.coroutineContext[Job]))
    val cart = bill.ownCart()
    private val c = StoreQrController(cart, BillPayments(deps.payments, bill), deps.orders, deps.shown, scope, bill.staffName, paymentSpeech = deps.speech) { closed = true; onPaid(it) }
    val ui: StateFlow<StoreQrUi> = c.ui
    private val stageState = MutableStateFlow(QrStage.Making)
    val stage: StateFlow<QrStage> = stageState.asStateFlow()

    init {
        scope.launch { combine(c.ui, notPaid, ::stageOf).collect { stageState.value = it } }
        c.start()
    }

    private fun stageOf(u: StoreQrUi, clear: Boolean): QrStage = when {
        clear -> QrStage.Failed
        u.unsure -> QrStage.Unknown
        else -> when (u.phase) {
            QrPhase.Loading -> QrStage.Making
            QrPhase.Showing -> QrStage.Waiting
            QrPhase.Confirming -> QrStage.Confirming
            QrPhase.Checking -> QrStage.Checking
            QrPhase.Expired, QrPhase.Failed -> QrStage.Failed
        }
    }

    /** 「不收了，換一種」：旧码查清没付才离开；其实付了就按已收；说不准就留在这里 */
    fun leave() {
        // 刚查清没付：控制器停在「查询中」等着离开，不用再查
        if (notPaid.value) return left()
        if (stage.value == QrStage.Failed || stage.value == QrStage.Waiting) c.leave(::left)
    }

    /** 「查詢結果」 */
    fun query() { if (stage.value == QrStage.Unknown) c.leave { notPaid.value = true } }

    /** 「再收一次」：上一张码确定没收到才产生新的 */
    fun again() { if (stage.value != QrStage.Failed) return else if (notPaid.value) { notPaid.value = false; c.start() } else c.renew() }

    /** 「仍要離開」：店员看过提醒还是要走，旧码在背景接着查 */
    fun leaveAnyway() { if (stage.value == QrStage.Unknown) { c.stop(); left() } }

    /** 登入结束、「先收下一位」：旧码在背景接着查，不动新的单。回还没结果的那张码 */
    fun drop(): StoreQr? {
        // 已经收到了，只差记单：让它记完
        if (closed || stage.value == QrStage.Confirming) return null
        closed = true
        val open = ui.value.qr?.takeIf { stage.value != QrStage.Failed }
        c.stop(); scope.cancel()
        return open
    }

    private fun left() { closed = true; onLeft(); scope.cancel() }
}
