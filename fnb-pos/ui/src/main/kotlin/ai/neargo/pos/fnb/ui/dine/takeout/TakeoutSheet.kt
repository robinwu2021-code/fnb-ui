package ai.neargo.pos.fnb.ui.dine.takeout

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.ui.OnScan
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.Takeout
import ai.neargo.pos.feature.dine.TakeoutController
import ai.neargo.pos.feature.dine.TakeoutRepository
import ai.neargo.pos.feature.dine.callLabel
import ai.neargo.pos.feature.dine.takeoutLock
import ai.neargo.pos.feature.dine.takeoutShortNo
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** 店员代下的外带单的取餐码，好告诉客人；没有码、读不到、没有核销权限都是 null。只放在画面上，不存 */
@Composable
internal fun rememberPickupCode(no: String, show: Boolean): String? {
    val repo = koinInject<TakeoutRepository>()
    val see = show && rememberAccess().offers(CommonActions.PickupVerify)
    var code by remember(no) { mutableStateOf<String?>(null) }
    LaunchedEffect(no, see) {
        code = null
        // 刚收完款时码可能还没出来，多读几次
        if (see) for (i in 1..CODE_TRIES) { code = (repo.pickupCode(no) as? AppResult.Ok)?.value; if (code != null || i == CODE_TRIES) break; delay(CODE_RETRY_MS) }
    }
    return code
}
private const val CODE_TRIES = 5
private const val CODE_RETRY_MS = 3000L

/** A14 外带：待打包 → 确认打包；可取餐 → 输入或扫 6 位取餐码，对了才交餐 */
@Composable
internal fun TakeoutSheet(t: Takeout, onClose: () -> Unit, onChanged: () -> Unit) {
    val notify = rememberNotify(); val repo = koinInject<TakeoutRepository>(); val online = rememberOnline(); val access = rememberAccess()
    val c = rememberController(t.no) { TakeoutController(t.no, get(), it, notify, onChanged, onClose) }
    val ui by c.ui.collectAsState()
    val lock = takeoutLock(t, access, online); val calling = t.ready && repo.canCall
    if (t.ready) OnScan { c.scanned(it) }
    val code = rememberPickupCode(t.no, t.byStaff)
    PosSheet(c::close, title = stringResource(if (t.ready) R.string.fnb_dine_to_pick else R.string.fnb_dine_to_pack)) {
        val wide = Modifier.fillMaxWidth()
        PosText(if (calling) callLabel(t.callName, t.callNo ?: takeoutShortNo(t.no)) else takeoutShortNo(t.no), TextRole.AmountL, align = TextAlign.Center, modifier = wide)
        t.summary?.takeIf { it.isNotBlank() }?.let { PosText(it, TextRole.SecondarySub, align = TextAlign.Center, modifier = wide) }
        code?.let { KeyValue(stringResource(DineR.string.dine_postpaid_code), it, num = true) }
        LockNotice(lock)
        if (!t.ready) return@PosSheet PosButton(stringResource(R.string.fnb_dine_to_packed), { c.pack() }, wide, enabled = lock == null, loading = ui.busy)
        ui.stop?.let { PosNotice(it.hint, tone = Tone.Warn, icon = "alert") }
        PosTextField(ui.code, c::code, label = stringResource(DineR.string.dine_postpaid_code), hint = stringResource(DineR.string.dine_postpaid_code_hint), keyboard = KeyboardType.Number, error = ui.error, enabled = lock == null)
        repo.demoCode(t.no)?.let { PosText(stringResource(R.string.fnb_dine_to_demo, it), TextRole.Caption) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (repo.canCall && access.offers(CommonActions.PickupReceive)) PosButton(stringResource(R.string.fnb_dine_to_call), c::call, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = online && !ui.busy, loading = ui.calling)
            PosButton(stringResource(R.string.fnb_dine_to_given), c::handOver, Modifier.weight(1f), enabled = lock == null, loading = ui.busy)
        }
    }
}
