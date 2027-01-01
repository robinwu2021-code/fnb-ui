package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.sale.UnsurePage
import ai.neargo.pos.feature.shift.ShiftStore
import ai.neargo.pos.fnb.ui.kit.LocalGate
import ai.neargo.pos.glue.takesCashAt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** C3、C4 收款。状态都在 [CheckoutDesk]，这里只照它现在那一步画 */
@Composable
fun CheckoutScreen(
    openShift: () -> Unit,
    /** 餐饮的一笔不收了，「回帳單」：回它来的那一页 */ toBill: () -> Unit,
    /** 餐饮的一笔收完：回餐饮 */ toDine: () -> Unit,
) {
    val desk = koinInject<CheckoutDesk>()
    val me by koinInject<StaffSession>().current.collectAsState()
    val online by koinInject<NetworkStatus>().online.collectAsState()
    val staff = me ?: return
    LaunchedEffect(desk, staff.id) { desk.enter(staff.id, staff.name) }
    val ui by desk.ui.collectAsState()
    val unsure = rememberUnsurePage(desk.unsure, online)
    val codes = rememberLeftQrs(desk, ui.step.bill.takeIf { ui.step !is PayStep.Paid })
    CompositionLocalProvider(LocalBill provides ui.step.bill) { when (val s = ui.step) {
        PayStep.Amount -> AmountPane(desk, ui, online) { LeftQrStrips(codes); unsure?.let { UnsureStrips(it) } }
        is PayStep.Choose -> ChooseStep(desk, s, ui.chosen, unsure, codes, PayScene(koinInject(), online, rememberShiftState(online), LocalGate.current, openShift, toBill))
        is PayStep.Scan -> ScanStep(desk, s, codes.paid)
        is PayStep.Show -> ShowPane(desk, s, online) { LeftQrStrips(codes) }
        is PayStep.Paid -> PaidPane(desk, s, toDine)
        is PayStep.Closing -> ProcessingPane(s.bill.total)
    } }
    // 收下一笔时处理前面没记上的那笔
    val target = unsure?.desk?.ui?.collectAsState()?.value?.target
    if ((ui.step == PayStep.Amount || ui.step is PayStep.Choose) && unsure?.mine == null && target != null) MissedDialog(unsure, target)
}

/** 有一笔结果不明挡着，就先处理它，看不到收款方式 */
@Composable
private fun ChooseStep(desk: CheckoutDesk, s: PayStep.Choose, chosen: PadMethod?, unsure: UnsurePage?, codes: LeftQrs, scene: PayScene) {
    val cash by s.cash.ui.collectAsState()
    val mine = unsure?.mine?.takeIf { !cash.busy }
    val next = cash.askNext
    val done = codes.paid?.takeIf { !cash.busy }
    when {
        done != null -> LeftPaidPane(done) { desk.finishLeft(done) }
        mine != null -> UnsurePane(unsure, mine, s.bill.total, desk::nextCustomer)
        next != null -> AskNextPane(s.cash, next, s.bill.total)
        else -> MethodPane(desk, s, chosen, scene) { LeftQrStrips(codes); unsure?.let { UnsureStrips(it) } }
    }
}

/** 扫码途中查到这一单先前那张收款码已付：不再扫，回去按「完成」 */
@Composable
private fun ScanStep(desk: CheckoutDesk, s: PayStep.Scan, paid: ai.neargo.pos.feature.sale.ShownQr?) {
    LaunchedEffect(paid) { if (paid != null) desk.leaveScan() }
    ScanPane(desk, s)
}

/** 有没有开班：要是本人在这家店开的，收的现金才算得进去。班次没装、问不到就不知道 */
@Composable
private fun rememberShiftState(online: Boolean): ShiftState {
    val koin = getKoin(); val stores = koinInject<StoreScope>()
    val store = remember(koin) { koin.getOrNull<ShiftStore>() } ?: return ShiftState.Unknown
    return produceState(ShiftState.Loading, store, online) {
        value = when (val r = store.sync()) {
            is AppResult.Ok -> if (r.value.takesCashAt(stores.storeNo)) ShiftState.Open else ShiftState.None
            is AppResult.Err -> if (store.current().takesCashAt(stores.storeNo)) ShiftState.Open else ShiftState.Unknown
        }
    }.value
}

private val PayStep.bill: Bill? get() = when (this) {
    is PayStep.Choose -> bill
    is PayStep.Scan -> from.bill
    is PayStep.Show -> from.bill
    is PayStep.Closing -> bill
    is PayStep.Paid -> bill
    PayStep.Amount -> null
}
