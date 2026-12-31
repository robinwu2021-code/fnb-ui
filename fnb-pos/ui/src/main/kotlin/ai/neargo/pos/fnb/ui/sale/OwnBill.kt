package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.feature.sale.AbandonOutcome
import ai.neargo.pos.feature.sale.CartLine
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.PaymentApi
import ai.neargo.pos.feature.sale.StoreQr
import ai.neargo.pos.glue.putDineCharge

/** 正在收的这一笔。[dine] 从餐饮帐单、外带单来的那一笔，手输金额的为 null */
class Bill(val lines: List<CartLine>, val total: Money, val staffName: String, val dine: DineCharge? = null, val storeOrderNo: String? = null) {
    /**
     * 只装这一笔的购物车，给扫码、收款码用。脚手架收到钱时照「现在的购物车」记单再清空；
     * 共用的那份可能已经是下一位的了，所以各用各的。餐饮帐单照原单放（菜品行、门店订单、份额号），收完才对得回那张桌。
     */
    fun ownCart() = CartStore().also { if (dine != null) putDineCharge(it, dine) else it.addAmount(total, null) }
}

/** 收款台还在等的就是餐饮的 [c]：同一张门店订单，或同一张桌 */
internal fun PayStep.waitsFor(c: DineCharge): Boolean {
    val on = when (this) {
        is PayStep.Choose -> bill
        is PayStep.Scan -> from.bill
        is PayStep.Show -> from.bill
        is PayStep.Closing, is PayStep.Paid, PayStep.Amount -> null
    }?.dine ?: return false
    return on == c || c.shopOrder?.equals(on.shopOrder) == true || c.tableOf?.equals(on.tableOf) == true
}

private val DineCharge.shopOrder: String? get() = when (this) {
    is DineCharge.Table -> storeOrderNo
    is DineCharge.Split -> storeOrderNo
    is DineCharge.Prepaid -> storeOrderNo
    is DineCharge.Unpaid -> storeOrderNo
    is DineCharge.Postpaid -> storeOrderNo
    is DineCharge.TakeoutOrder -> null
}

private val DineCharge.tableOf: String? get() = when (this) { is DineCharge.Table -> tableId; is DineCharge.Split -> tableId; else -> null }

/** 送给收款接口的一律是原来那几行：[Bill.ownCart] 里的行号从头编，会和别的单撞号 */
class BillPayments(private val api: PaymentApi, private val bill: Bill) : PaymentApi by api {
    override suspend fun scanCode(lines: List<CartLine>, total: Money, code: String, idempotencyKey: String): AppResult<PaidOrder> = api.scanCode(bill.lines, total, code, idempotencyKey)
    override suspend fun storeQr(total: Money, idempotencyKey: String, lines: List<CartLine>): AppResult<StoreQr> = api.storeQr(total, idempotencyKey, bill.lines)
    override suspend fun awaitStoreQr(qr: StoreQr, lines: List<CartLine>, total: Money): AppResult<PaidOrder> = api.awaitStoreQr(qr, bill.lines, total)
    override suspend fun abandonStoreQr(qr: StoreQr, lines: List<CartLine>, total: Money): AbandonOutcome = api.abandonStoreQr(qr, bill.lines, total)
}
