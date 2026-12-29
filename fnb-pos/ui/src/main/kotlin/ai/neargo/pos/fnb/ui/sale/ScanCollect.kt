package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.feature.sale.ScanPayController
import ai.neargo.pos.feature.sale.ScanPayUi
import ai.neargo.pos.feature.sale.ScanPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/**
 * 扫顾客付款码。扣款由脚手架的 [ScanPayController] 做；它逾时也说「請再試一次」，再扫一个码就是另一笔。
 * 这里逾时后不收新的码，只能拿原来那个码、原来那把键去问，不会多扣。
 */
class ScanCollect(bill: Bill, deps: PayDeps, scope: CoroutineScope, onPaid: (String) -> Unit) {
    private val c = ScanPayController(bill.ownCart(), BillPayments(deps.payments, bill), deps.orders, scope, bill.staffName, onPaid)
    val ui: StateFlow<ScanPayUi> = c.ui
    val unsure: StateFlow<Boolean> = deps.payments.scanUnsure
    private var last: String? = null

    /** 能不能离开、能不能再扫 */
    val free get() = c.canLeave && !(ui.value.phase == ScanPhase.Failed && unsure.value)

    fun scanned(code: String) {
        if (!free) return
        last = code; c.scanned(code)
    }

    /** 「查詢結果」：同一个码、同一把键重送，付过的回原来那笔 */
    fun query() { last?.let(c::scanned) }
}
