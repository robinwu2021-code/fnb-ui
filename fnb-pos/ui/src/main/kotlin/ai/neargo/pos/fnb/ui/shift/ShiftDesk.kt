package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.common.ManagerGate
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.hardware.CashDrawer
import ai.neargo.pos.feature.shift.CashCountController
import ai.neargo.pos.feature.shift.CashIoController
import ai.neargo.pos.feature.shift.CloseShiftController
import ai.neargo.pos.feature.shift.OpenShiftController
import ai.neargo.pos.feature.shift.Shift
import ai.neargo.pos.feature.shift.ShiftCloser
import ai.neargo.pos.feature.shift.ShiftLedger
import ai.neargo.pos.feature.shift.ShiftSales
import ai.neargo.pos.feature.shift.ShiftStaff
import ai.neargo.pos.feature.shift.ShiftStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 班次页现在在做哪一步 */
enum class ShiftStep { Loading, Open, Working, Report }

/** [counted] 点过钞没有：全是 0 也可能是真的（钱箱本来就空），没动过就不算；[closing] 正在交班（先存点钞再交）；[batchError] 刷卡批次没结成的原因，班还在，可以再按一次；
 * [retry] 上次交班没交成，班还在；[lost] 班已经交了，但本机没有留下报表 */
data class ShiftDeskUi(val step: ShiftStep = ShiftStep.Loading, val counted: Boolean = false, val closing: Boolean = false, val batchError: String? = null, val retry: Boolean = false, val lost: Boolean = false)

/** 班次的资料与规则都来自脚手架 */
class ShiftSource(val store: ShiftStore, val sales: ShiftSales, val ledger: ShiftLedger, val closer: ShiftCloser, val network: NetworkStatus, val drawer: CashDrawer?, val closing: ShiftClosing)

/** 谁在用、在哪一台 */
class ShiftSeat(val staff: ShiftStaff, val device: String)

/**
 * 平板把开班、点钞、现金进出、交班放在一页。手持是四页，各有自己的控制器，进页才读一次；
 * 这里把它们接起来：记了一笔现金进出，钱箱应有和差异要跟着变，正在点的张数不能丢；按一次「交班」就先存点钞再交。
 * 点钞和交班跑在 [ShiftClosing] 的范围里：送出去之后离开这一页，也要做完、记下结果。
 */
class ShiftDesk(
    private val source: ShiftSource, private val seat: ShiftSeat, private val draft: CountDraft, gate: ManagerGate, private val scope: CoroutineScope,
    private val say: (String) -> Unit, private val saved: () -> Unit,
) {
    private val state = MutableStateFlow(ShiftDeskUi())
    private val closing = source.closing
    private var turn: ShiftClosing.Turn? = null
    private var missing: Shift? = null
    val ui: StateFlow<ShiftDeskUi> = state.asStateFlow()

    val open = OpenShiftController(source.store, seat.staff, seat.device, scope) { load() }
    val close = CloseShiftController(source.store, source.sales, closing.scope, source.ledger, source.closer, ::failed, ::batchFailed) { closed() }
    val count = CashCountController(source.store, source.sales, source.ledger, closing.scope, ::counted, notify = ::failed)
    val io = CashIoController(source.store, source.ledger, gate, { seat.staff.name }, source.drawer, scope, say, online = { source.network.online.value })

    init {
        scope.launch { io.ui.collectMoves { refresh() } }
        // 上一次打开这一页时按下的交班还在做：等它有结果再重读
        scope.launch { closing.busy.collect { on -> val was = state.value.closing; state.update { it.copy(closing = on) }; if (was && !on) load() } }
    }

    /** 进页、网路变了、开好班都从这里重来 */
    fun load() {
        if (state.value.step == ShiftStep.Report) return
        scope.launch {
            close.load().join()
            val shift = close.ui.value.shift
            if (shift != null) { readCount(); io.load().join() } else open.load()
            // 读的时候刚好交成了，已经在看报表
            if (state.value.step == ShiftStep.Report) return@launch
            val last = closing.open(seat.staff.id).takeIf { !closing.busy.value }
            when {
                shift != null -> state.update { it.copy(step = ShiftStep.Working, retry = last?.id == shift.id && it.batchError == null && close.ui.value.notice == null) }
                last != null -> gone(last)
                // 服务端可能已经收下，等这一次交班有结果，不要先给「开班」
                closing.busy.value -> state.update { it.copy(step = ShiftStep.Loading) }
                else -> state.update { it.copy(step = ShiftStep.Open) }
            }
        }
    }

    /** 上次开始交的那一班已经不在了：交成了。有报表就看报表，没有也要说清楚 */
    private suspend fun gone(shift: Shift) {
        // 登入刚结束又进来：上一次可能还在路上，等它做完
        closing.settled(shift.id)
        val kept = source.ledger.lastReport()?.shiftId == shift.id || source.ledger.recoverReport(shift, source.closer)
        draft.clear(); missing = shift.takeUnless { kept }
        state.value = ShiftDeskUi(ShiftStep.Report, lost = !kept)
    }

    /** 报表没补回来，再读一次 */
    fun reread() { missing?.let { s -> scope.launch { state.update { it.copy(step = ShiftStep.Loading) }; gone(s) } } }

    /** 结果让店员看到了，下次进来不用再提 */
    fun seen() { scope.launch { closing.seen(seat.staff.id) } }

    private suspend fun refresh() { close.load().join(); readCount() }

    private suspend fun readCount() {
        count.load().join()
        // 控制器重读时会换回上次存的，把这次动过的放回去
        draft.pieces.forEach(count::set)
        draft.reason?.let { if (count.ui.value.reason != it) count.reason(it) }
        state.update { it.copy(counted = draft.pieces.isNotEmpty() || close.ui.value.count != null) }
    }

    fun setPieces(denom: Int, n: Int) {
        if (state.value.closing) return
        draft.pieces[denom] = n.coerceIn(0, MAX_PIECES); count.set(denom, n)
        state.update { it.copy(counted = true) }
    }

    fun why(r: String) { count.reason(r); draft.reason = count.ui.value.reason }

    /** 班中点钞：只留一笔纪录，不交班 */
    fun saveCount() { if (!state.value.closing) count.confirm() }

    fun finish() {
        if (state.value.closing || !state.value.counted || !count.ui.value.canConfirm || count.ui.value.shift == null) return
        val shift = close.ui.value.shift ?: return
        state.update { it.copy(closing = true, batchError = null, retry = false) }
        closing.scope.launch {
            turn = closing.begin(shift, seat.staff.id)
            count.confirm()
            // 一步都没送出去就放手，不能一直挡着换店换人
            if (!count.ui.value.saving && !close.ui.value.closing) letGo()
        }
    }

    private fun counted() {
        if (state.value.closing) close.close() else { saved(); close.load() }
    }

    /** 点钞、交班没成，或交成了但小票没印好，都从这里说；班还在不在，放手之后重读才知道 */
    private fun failed(why: String) { say(why); letGo() }
    private fun batchFailed(why: String) { state.update { it.copy(batchError = why) }; letGo() }

    private fun closed() {
        draft.clear()
        state.value = ShiftDeskUi(ShiftStep.Report)
        letGo()
    }

    private fun letGo() { turn?.let(closing::end); turn = null }

    companion object {
        const val MAX_PIECES = 9999

        /** 键盘改张数：刚选中这个面额时第一个数字是重打，不接在旧的后面 */
        fun typed(now: Int, key: String, fresh: Boolean): Int = when {
            key == "C" -> 0
            key == "⌫" -> now / 10
            !key.all(Char::isDigit) -> now
            fresh -> key.toInt()
            else -> (now * 10 + key.toInt()).takeIf { it <= MAX_PIECES } ?: now
        }
    }
}

/** 现金进出记好没有回调，看纪录多了没有。第一次读到的不算 */
private suspend fun StateFlow<ai.neargo.pos.feature.shift.CashIoUi>.collectMoves(added: suspend () -> Unit) {
    var known: Int? = null
    collect { u ->
        if (!u.loaded) return@collect
        val before = known; known = u.records.size
        if (before != null && u.records.size > before) added()
    }
}
