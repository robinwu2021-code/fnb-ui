package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.core.ui.LocalStoreActions
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.feature.orders.OrderRepository
import ai.neargo.pos.feature.orders.PendingRefund
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.RefundResult
import ai.neargo.pos.feature.orders.RefundStep
import ai.neargo.pos.feature.orders.RefundUi
import ai.neargo.pos.feature.orders.refundHow
import ai.neargo.pos.feature.orders.refundRefusal
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.starter.rememberController
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead

/** [replayed] 服务端回的是上次那一笔：钱可能已经给过客人了；[refused] 确定没有退，可以重新来 */
data class ResumeUi(
    val unsure: PendingRefund? = null, val form: RefundUi = RefundUi(), val failure: AppFailure? = null, val busy: Boolean = false,
    val still: Boolean = false, val replayed: Boolean = false, val refused: String? = null,
)

/** 接着处理一笔不知道结果的门店订单退款：只能照原样再送，不能改金额，也不能另外退 */
class RefundResumeController(private val orders: OrderRepository, private val pendings: PendingRefunds, private val no: String, private val scope: CoroutineScope) {
    private val state = MutableStateFlow(ResumeUi())
    val ui: StateFlow<ResumeUi> = state.asStateFlow()

    fun load() = scope.launch {
        if (state.value.form.step == RefundStep.Result) return@launch
        state.update { it.copy(failure = null) }
        val x = left()
        when (val o = orders.get(no)) {
            is AppResult.Err -> state.update { it.copy(failure = o.failure) }
            is AppResult.Ok -> state.update { s -> s.copy(unsure = x, form = RefundUi(order = o.value, reason = x?.request?.reason, sel = x?.lines.orEmpty().associate { l -> o.value.items.indexOfFirst { it.orderItemId == l.orderItemId } to l.qty } - -1)) }
        }
    }

    fun resend(by: String?) {
        val x = state.value.unsure ?: return
        if (state.value.busy) return
        state.update { it.copy(busy = true, still = false) }
        scope.launch {
            when (val r = orders.refundStoreOrder(no, x.asked, x.request.reason, x.key, x.lines)) {
                is AppResult.Err -> { val open = left() != null; state.update { it.copy(busy = false, still = open, refused = if (open) null else r.failure.refundRefusal() ?: r.failure.code) } }
                is AppResult.Ok -> state.update { s ->
                    val v = r.value; val o = s.form.order!!
                    if (v.allFailed) s.copy(busy = false, refused = v.legs.first().state)
                    else s.copy(busy = false, replayed = v.replayed, form = s.form.copy(step = RefundStep.Result, refunded = v.amount, approverCode = by ?: "—",
                        result = RefundResult.Done(v.refundNo, o.refundHow.second, x.atMs, o, v.legs)))
                }
            }
        }
    }

    private suspend fun left() = pendings.find(no)?.takeIf { it.unsure }

    /** 结果页「更新進度」 */
    fun refresh() {
        val done = state.value.form.result as? RefundResult.Done ?: return
        if (state.value.form.busy) return
        state.update { it.copy(form = it.form.copy(busy = true)) }
        scope.launch {
            val r = orders.storeRefundProgress(no, done.refundNo)
            state.update { s -> s.copy(form = s.form.copy(busy = false, result = if (r is AppResult.Ok) done.copy(legs = r.value.legs) else done)) }
        }
    }
}

@Composable
internal fun RefundResume(orderNo: String, nav: OrderNav) {
    val c = rememberController(orderNo) { RefundResumeController(get(), get(), orderNo, it) }
    LaunchedEffect(orderNo) { c.load() }
    val ui by c.ui.collectAsState(); val x = ui.unsure; val f = ui.failure
    BackHandler(onBack = nav::back)
    if (ui.form.step == RefundStep.Result) return RefundDone(c::refresh, ui.form, orderNo, nav, ui.replayed)
    val load: Load<*> = if (x != null) Load.Ready(x) else if (f != null) Load.Failed(f) else Load.Loading
    ListDetailPage(
        PageHead(stringResource(PosR.string.rf_page_title), nav::back), load, { c.load() },
        side = { if (x != null) ResumeFacts(x) }, buttons = { ResumeButtons(c, ui, nav) },
    ) {
        val refused = ui.refused
        if (refused != null) PosNotice(stringResource(R.string.fnb_dine_ord_rf_none, refused), tone = Tone.Bad)
        else PosNotice(stringResource(R.string.fnb_dine_ord_rf_unsure), tone = Tone.Warn, icon = "alert")
        if (ui.still) PosNotice(stringResource(R.string.fnb_dine_ord_rf_still), tone = Tone.Warn, icon = "clock")
    }
}

@Composable
private fun ResumeFacts(x: PendingRefund) = PosCard {
    BigAmount(-x.request.amount, size = AmountSize.M, rolling = false, color = Pos.colors.bad)
    DocumentNumberRow(stringResource(PosR.string.rf_origin), x.orderNo)
    KeyValue(stringResource(R.string.fnb_dine_ord_rf_sent), TaiwanTime.dateTime(x.atMs).dropLast(3), num = true)
    KeyValue(stringResource(PosR.string.rf_reason), refundReason(x.request.reason))
}

@Composable
private fun ResumeButtons(c: RefundResumeController, ui: ResumeUi, nav: OrderNav) {
    val me by koinInject<StaffSession>().current.collectAsState(); val o = ui.form.order ?: return
    val open = o.canRefundWith(rememberAccess()) && o.refundOpen(LocalStoreActions.current)
    if (!open) PosNotice(stringResource(PosR.string.rf_not_allowed), tone = Tone.Warn, icon = "lock")
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        val half = Modifier.weight(1f)
        PosButton(stringResource(PosR.string.pos_view_order), { nav.go(OrderPage.Store, o.no) }, half, kind = ButtonKind.Secondary)
        if (ui.refused == null) PosButton(stringResource(PosR.string.rf_resend), { c.resend(me?.employeeCode) }, half, enabled = open, loading = ui.busy)
    }
}
