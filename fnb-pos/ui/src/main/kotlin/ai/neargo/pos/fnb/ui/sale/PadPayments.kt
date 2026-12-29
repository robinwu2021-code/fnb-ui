package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.outcomeUnknown
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.sale.AbandonOutcome
import ai.neargo.pos.feature.sale.CartLine
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.PaymentApi
import ai.neargo.pos.feature.sale.StoreQr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 包在脚手架的收款接口外面，收款本身不改，只多记扫码的结果是不是不明（[ScanCollect] 靠它挡住再扫一次）。
 * 出示过的收款码现在由脚手架的 `ShownQrs` 记；[check] 只用来查升级前留在 [QrMemo] 里的。
 */
class PadPayments(private val api: PaymentApi, private val memo: QrMemo) : PaymentApi by api {
    private val unsure = MutableStateFlow(false)
    /** 最近一次扫码送出去了、但不知道收到没有 */
    val scanUnsure: StateFlow<Boolean> = unsure.asStateFlow()

    override suspend fun scanCode(lines: List<CartLine>, total: Money, code: String, idempotencyKey: String): AppResult<PaidOrder> =
        api.scanCode(lines, total, code, idempotencyKey).also { r ->
            // 查的时候没连上（请求没送出去）说明不了上一次：照旧不明
            unsure.value = r is AppResult.Err && (r.failure.outcomeUnknown || unsure.value && r.failure.code == NOT_SENT)
        }

    /**
     * 查一张升级前留下的旧码。没付的先作废，免得之后又有人付；收到了留在 [QrMemo] 告诉店员；还查不到就照旧提醒。
     * 重开过应用的，脚手架已经不认得这张码，只能看付了没有，作废不了。
     */
    suspend fun check(q: ShownQr, lines: List<CartLine> = emptyList()): AbandonOutcome {
        val qr = StoreQr(q.payOrderNo, "", 0, q.storeNo)
        val r = api.abandonStoreQr(qr, lines, q.amount).let { if (it is AbandonOutcome.NothingToCancel) ask(qr, lines, q.amount) else it }
        if (r is AbandonOutcome.Paid) memo.paid(q) else if (r is AbandonOutcome.Cancelled) memo.settled(q.payOrderNo)
        return r
    }

    private suspend fun ask(qr: StoreQr, lines: List<CartLine>, total: Money): AbandonOutcome {
        val r = withTimeoutOrNull(ASK_MS) { api.awaitStoreQr(qr, lines, total) }
        return when { r is AppResult.Ok -> AbandonOutcome.Paid(r.value); r is AppResult.Err && r.failure.reason == NOT_PAID -> AbandonOutcome.Cancelled; else -> AbandonOutcome.Unconfirmed }
    }

    private companion object { const val ASK_MS = 5_000L; const val NOT_SENT = "offline_not_sent"; const val NOT_PAID = "PAY_FAILED" }
}
