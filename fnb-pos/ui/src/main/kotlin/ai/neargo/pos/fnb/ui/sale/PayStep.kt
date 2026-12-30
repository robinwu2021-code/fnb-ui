package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.CashController
import ai.neargo.pos.feature.sale.CheckoutApi
import ai.neargo.pos.feature.sale.NearPaySpeech
import ai.neargo.pos.feature.sale.OrderLog
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.ShownQrs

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
