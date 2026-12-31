package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.dine.DineCharge
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 把一笔餐饮交去收款 */
internal fun interface DinePay { fun collect(c: DineCharge) }

/** [toPay] 翻到收款页 */
@Composable
internal fun rememberDinePay(toPay: () -> Unit): DinePay {
    val till = koinInject<DineTill>(); val staff = koinInject<StaffSession>(); val notify = rememberNotify()
    val noPrinter = stringResource(R.string.fnb_sale_printer_down); val held = stringResource(R.string.fnb_sale_hold)
    return DinePay { c -> staff.current.value?.let { till.collect(c, it, notify, { notify(noPrinter) }, { notify(held) }, toPay) } }
}

/** 收到钱写回餐饮的结果，在哪一页都要看得到 */
@Composable
fun DineTillMessages() {
    val till = koinInject<DineTill>(); val toast = LocalToastState.current
    LaunchedEffect(till) { till.messages.collect { toast?.show(it) } }
}

/** 从桌单去别的页：贈送、併台、拆單、操作紀錄…… 没有权限或门店没开的为 null，入口就不出现 */
internal class DineLinks(val pay: DinePay, val returns: (() -> Unit)? = null, val records: ((String) -> Unit)? = null, val usage: ((String) -> Unit)? = null)
