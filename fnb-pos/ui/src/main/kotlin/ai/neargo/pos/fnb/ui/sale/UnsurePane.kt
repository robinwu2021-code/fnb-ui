package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.payMethodWord
import ai.neargo.pos.feature.sale.CartStore
import ai.neargo.pos.feature.sale.CashController
import ai.neargo.pos.feature.sale.CheckoutApi
import ai.neargo.pos.feature.sale.PayMethod
import ai.neargo.pos.feature.sale.UnsureCollect
import ai.neargo.pos.feature.sale.UnsureDesk
import ai.neargo.pos.feature.sale.UnsurePage
import ai.neargo.pos.feature.sale.UnsureState
import ai.neargo.pos.feature.sale.UnsureTie
import ai.neargo.pos.feature.sale.UnsureView
import ai.neargo.pos.feature.sale.word
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/**
 * 送出过、不知道记上没有的现金。画面开着又有连线就自动去查。挡不挡这一单，照手持的判断
 * （同一次结帐一律挡；重开应用后只剩内容一样的，查清之前也挡）。
 */
@Composable
internal fun rememberUnsurePage(desk: UnsureDesk?, online: Boolean): UnsurePage? {
    val unsure = koinInject<CheckoutApi>().unsure ?: return null
    val network = koinInject<ai.neargo.pos.core.common.NetworkStatus>()
    LaunchedEffect(unsure) { unsure.watch(network.online) }
    val views by unsure.views.collectAsState()
    val cart by koinInject<CartStore>().state.collectAsState()
    val ties = views.map { it to unsure.tie(it.collect, cart) }
    val (mine, tie) = ties.firstOrNull { (v, t) -> v.state != UnsureState.Resend && v.state != UnsureState.Voided && (t == UnsureTie.Same || t == UnsureTie.Changed) }
        ?: ties.firstOrNull { (v, t) -> v.open && t == UnsureTie.Lookalike } ?: (null to UnsureTie.None)
    return desk?.let { UnsurePage(it, views, mine, tie, online) }
}

/** 挡住这一单的那笔：还没查到、已经记上、没有记上 */
@Composable
internal fun UnsurePane(p: UnsurePage, v: UnsureView, total: Money, onNext: () -> Unit) {
    val busy by p.desk.ui.collectAsState()
    val c = v.collect
    when {
        v.open -> UnknownPane(total, busy = v.state == UnsureState.Checking, canQuery = p.online, note = stringResource(PosR.string.unsure_wait).takeIf { !p.online }, onNext = onNext, onQuery = p.desk::recheck)
        v.state == UnsureState.Recorded -> PayFrame(total, { PayButtons(PayAction(stringResource(PosR.string.unsure_done)) { p.desk.finish(v) }) }) {
            ResultCard("check", Tone.Ok, stringResource(PosR.string.unsure_done_title), c.amount, stringResource(PosR.string.unsure_done_body, c.time()))
            Facts(c)
        }
        else -> PayFrame(total, {
            PayButtons(
                PayAction(stringResource(PosR.string.unsure_record, c.amount.format()), enabled = p.online, busy = busy.busy, busyText = stringResource(PosR.string.unsure_recording)) { p.desk.record(v) },
                PayAction(stringResource(PosR.string.unsure_not_paid), enabled = p.online && !busy.busy) { p.desk.notPaid(v) },
            )
        }) {
            ResultCard("alert", Tone.Warn, stringResource(PosR.string.unsure_missing_title), c.amount, stringResource(PosR.string.unsure_missing_body))
            busy.error?.let { PosNotice(it, tone = Tone.Bad) }
            Facts(c)
        }
    }
}

/** 刚记上一笔一模一样的：问是不是下一位 */
@Composable
internal fun AskNextPane(c: CashController, last: UnsureView, total: Money) = PayFrame(total, {
    PayButtons(PayAction(stringResource(PosR.string.unsure_ask_next), onClick = c::nextCustomer), PayAction(stringResource(PosR.string.unsure_ask_same), onClick = c::sameCustomer))
}) {
    ResultCard("user", Tone.Warn, stringResource(PosR.string.unsure_ask_title), last.collect.amount, stringResource(PosR.string.unsure_ask_body, last.collect.time(), last.collect.word()))
    Facts(last.collect)
}

/** 收下一笔时，前面还没结果的提醒 */
@Composable
internal fun UnsureStrips(p: UnsurePage) = p.views.forEach { v ->
    val known = v.state == UnsureState.Recorded || v.state == UnsureState.Voided
    val text = when (v.state) {
        UnsureState.Recorded -> PosR.string.unsure_strip_recorded
        UnsureState.Voided -> PosR.string.unsure_strip_voided
        UnsureState.Missing -> PosR.string.unsure_strip_missing
        else -> if (v.collect.restored && v.state != UnsureState.Failed) PosR.string.unsure_strip_restored else PosR.string.unsure_strip
    }
    val act = when { known -> PosR.string.pos_got_it; v.state == UnsureState.Missing -> PosR.string.unsure_handle; else -> PosR.string.unsure_check }
    PosNotice(
        stringResource(text, v.collect.time(), v.collect.word(), v.collect.amount.format()), tone = if (v.state == UnsureState.Recorded) Tone.Ok else Tone.Warn, actionText = stringResource(act),
        onAction = { if (known) p.desk.hide(v) else if (v.state == UnsureState.Missing) p.desk.open(v) else p.desk.recheck() },
    )
}

@Composable
private fun Facts(c: UnsureCollect) = PosCard {
    KeyValue(stringResource(PosR.string.unsure_order_no), c.storeOrderNo, num = true)
    c.receivedYuan?.let { KeyValue(stringResource(PosR.string.unsure_received_change), "${Money(it).format()} / ${(Money(it) - c.amount).format()}", num = true) }
}

/** 不是今天的带上日期 */
private fun UnsureCollect.time() = if (TaiwanTime.date(atMs) == TaiwanTime.date(System.currentTimeMillis())) TaiwanTime.hhmm(atMs) else TaiwanTime.dateTime(atMs).substring(5, 16)
private fun UnsureCollect.word() = via?.let { payMethodWord(it.label) } ?: PayMethod.Cash.word
