package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.TaiwanTime
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.sale.AbandonOutcome
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.print.rememberNotify
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.feature.sale.ShownQrs
import androidx.compose.runtime.key
import ai.neargo.pos.feature.sale.ShownQr as LeftQr

/** 离开画面时还不知道付了没有的收款码。[mine] 收的就是眼前这一单 */
internal class LeftQrs(val all: List<LeftQr>, val mine: LeftQr?) { val paid get() = mine?.takeIf { it.paid } }

/** 收款页开着、有连线就自动接着查。换了店要重读：只看这家店的 */
@Composable
internal fun rememberLeftQrs(desk: CheckoutDesk, bill: Bill?): LeftQrs {
    val book = koinInject<ShownQrs>(); val network = koinInject<NetworkStatus>(); val stores = koinInject<StoreScope>()
    LaunchedEffect(book, stores.storeNo) { book.watch(network.online) }
    val all by book.left.collectAsState()
    return LeftQrs(all, bill?.let { desk.codes.mine(it, all) })
}

/** 提醒条，只提醒不挡收下一位。[skip] 已经另外画出来的那张 */
@Composable
internal fun LeftQrStrips(p: LeftQrs, skip: LeftQr? = null) {
    p.all.filter { it != skip }.forEach { key(it.id) { LeftQrStrip(it) } }
    OldQrStrips()
}

@Composable
private fun LeftQrStrip(q: LeftQr) {
    val book = koinInject<ShownQrs>(); val scope = rememberCoroutineScope(); val notify = rememberNotify()
    var asking by remember { mutableStateOf(false) }
    val at = TaiwanTime.hhmm(q.atMs); val amount = q.amount.format()
    val unpaid = stringResource(R.string.fnb_sale_left_unpaid); val still = stringResource(R.string.fnb_sale_left_still)
    if (q.paid) return PosNotice(stringResource(R.string.fnb_sale_left_paid, at, amount), tone = Tone.Ok, icon = "check", actionText = stringResource(PosR.string.pos_got_it), onAction = { scope.launch { book.closed(q.id) } })
    PosNotice(
        stringResource(R.string.fnb_sale_left_qr, at, amount), tone = Tone.Warn, icon = "qr", actionText = stringResource(if (asking) R.string.fnb_sale_querying else R.string.fnb_sale_query),
        // 收到了的不用另外说：这一条自己会变
        onAction = {
            if (!asking) { asking = true; scope.launch { book.check(); asking = false; val now = book.left.value.find { it.id == q.id }; if (now == null) notify(unpaid) else if (!now.paid) notify(still) } }
        },
    )
}

/** 眼前这一单，离开之后顾客其实付了：不能再收，只能「完成」 */
@Composable
internal fun LeftPaidPane(q: LeftQr, onDone: () -> Unit) = PayFrame(q.amount, { PayButtons(PayAction(stringResource(PosR.string.unsure_done), onClick = onDone)) }) {
    ResultCard("check", Tone.Ok, stringResource(PosR.string.unsure_done_title), q.amount, stringResource(PosR.string.left_qr_paid, TaiwanTime.hhmm(q.atMs), q.amount.format()))
}

/** 升级前平板自己记下的（[QrMemo]），提醒完就没有了 */
@Composable
private fun OldQrStrips() {
    val memo = koinInject<QrMemo>(); val stores = koinInject<StoreScope>()
    val left by memo.left.collectAsState()
    LaunchedEffect(memo) { memo.load() }
    left.filter { it.storeNo.isEmpty() || it.storeNo == stores.storeNo }.forEach { OldQrStrip(it) }
}

@Composable
private fun OldQrStrip(q: ShownQr) {
    val api = koinInject<PadPayments>(); val memo = koinInject<QrMemo>()
    val scope = rememberCoroutineScope(); val notify = rememberNotify()
    var asking by remember(q.payOrderNo) { mutableStateOf(false) }
    val at = TaiwanTime.hhmm(q.atMs); val unpaid = stringResource(R.string.fnb_sale_left_unpaid); val still = stringResource(R.string.fnb_sale_left_still)
    if (q.paid) return PosNotice(stringResource(R.string.fnb_sale_left_paid, at, q.amount.format()), tone = Tone.Ok, icon = "check", actionText = stringResource(PosR.string.pos_got_it), onAction = { scope.launch { memo.settled(q.payOrderNo) } })
    PosNotice(
        stringResource(R.string.fnb_sale_left_qr, at, q.amount.format()), tone = Tone.Warn, icon = "qr",
        actionText = stringResource(if (asking) R.string.fnb_sale_querying else R.string.fnb_sale_query),
        // 收到了的不用另外说：这一条自己会变
        onAction = {
            if (!asking) { asking = true; scope.launch { val r = api.check(q); asking = false; if (r is AbandonOutcome.Cancelled) notify(unpaid) else if (r is AbandonOutcome.Unconfirmed) notify(still) } }
        },
    )
}
