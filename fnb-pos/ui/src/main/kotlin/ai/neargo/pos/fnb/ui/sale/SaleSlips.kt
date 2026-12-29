package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.printing.DocKind
import ai.neargo.pos.core.printing.OnPrinterDown
import ai.neargo.pos.core.printing.PrintOutcome
import ai.neargo.pos.core.printing.PrinterRegistry
import ai.neargo.pos.core.printing.Printing
import ai.neargo.pos.core.printing.blocksPayment
import ai.neargo.pos.feature.sale.PaidOrder
import ai.neargo.pos.feature.sale.autoPrintKey
import ai.neargo.pos.feature.sale.receiptDoc
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 收款后小票印得怎么样 */
sealed interface SlipState {
    data object None : SlipState
    data object NoPrinter : SlipState
    data object Printing : SlipState
    data object Sent : SlipState
    data class Failed(val outcome: PrintOutcome) : SlipState
    /** 可能已经印出来了：去打印队列核对，这里不重印 */
    data object Unsure : SlipState
}

/** 收款成功后的小票。钱已经收了，印不出来只提示，不影响收款结果 */
class SaleSlips(private val printing: Printing, private val registry: PrinterRegistry, private val scope: CoroutineScope) {
    private val state = MutableStateFlow<SlipState>(SlipState.None)
    val slip: StateFlow<SlipState> = state.asStateFlow()

    private fun hasPrinter() = registry.printers.value.any { it.verified && it.accepts(DocKind.Receipt) }

    /** 店里设了「印表机不可用时暂停收款」，而现在印不了 */
    suspend fun blocksPayment(): Boolean = printing.settings.value.let { it.onPrinterDown == OnPrinterDown.Block && it.blocksPayment(printing.check(DocKind.Receipt)) }

    /** 刚收好：照门店设定自动出一张 */
    fun paid(o: PaidOrder) {
        state.value = if (hasPrinter()) SlipState.None else SlipState.NoPrinter
        if (state.value == SlipState.None && printing.settings.value.auto.receipt) send(o, again = false)
    }

    /** 按「小票」：没印成的重印同一张，印过的再出一张（不再弹钱箱） */
    fun print(o: PaidOrder) {
        when (state.value) {
            SlipState.None, is SlipState.Failed -> send(o, again = false)
            SlipState.Sent -> send(o, again = true)
            else -> Unit
        }
    }

    private fun send(o: PaidOrder, again: Boolean) {
        state.value = SlipState.Printing
        scope.launch {
            val doc = o.receiptDoc(printing.settings.value)
            val r = if (again) printing.print(doc.copy(openDrawer = false)) else printing.print(doc, o.autoPrintKey())
            state.value = when (r) { is PrintOutcome.Printed -> SlipState.Sent; is PrintOutcome.Failed -> SlipState.Failed(r); is PrintOutcome.Unsure -> SlipState.Unsure }
        }
    }
}
