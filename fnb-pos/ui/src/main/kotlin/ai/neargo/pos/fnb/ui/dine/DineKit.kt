package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.BoardHolder
import ai.neargo.pos.feature.dine.DineApprove
import ai.neargo.pos.fnb.ui.staff.LocalGate
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineDevice
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.TableGuard
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 有一种收款权限就能收；服务员不能，结帐只能发起 */
@Composable
internal fun canCollect(): Boolean = rememberAccess().allows(WorkActions.Collect)

@Composable
internal fun canReview(): Boolean = rememberAccess().allows(DineActions.ReviewReturns)

/** 管一张桌的页面都要接：别台开的桌断网时只读、离线收过款的桌不能再改 */
@Composable
internal fun <T : BoardHolder<*>> T.guarded(): T {
    val koin = getKoin(); val net = koinInject<NetworkStatus>(); val checkout = koinInject<DineCheckout>()
    val guard = remember(this) { TableGuard({ net.online.value }).also { tableGuard = it; paidOffline = checkout::tablePaidOffline } }
    LaunchedEffect(guard) { guard.device = koin.getOrNull<DineDevice>()?.id() }
    return this
}

/** 看板有一部分没读到：说清楚是哪一部分，别当成没有 */
@Composable
internal fun MissingNotice(b: DineBoard, part: DinePart) {
    if (part in b.missing) PosNotice(stringResource(R.string.fnb_dine_missing, part.label), tone = Tone.Warn, icon = "wifix")
}

@Composable
internal fun TableState.word(): String = stringResource(when (this) {
    TableState.Free -> R.string.fnb_dine_st_free
    TableState.Dining -> R.string.fnb_dine_st_dining
    TableState.Bill -> R.string.fnb_dine_st_bill
    TableState.Settling -> R.string.fnb_dine_st_settling
    TableState.Reserved -> R.string.fnb_dine_st_reserved
    TableState.Cleaning -> R.string.fnb_dine_st_cleaning
    TableState.Prepaid -> R.string.fnb_dine_st_prepaid
})

internal val TableState.tone: Tone get() = when (this) {
    TableState.Free, TableState.Cleaning -> Tone.Neutral
    TableState.Dining, TableState.Reserved, TableState.Prepaid -> Tone.Ok
    TableState.Bill, TableState.Settling -> Tone.Warn
}

@Composable
internal fun LineState.word(): String = stringResource(when (this) {
    LineState.Held -> R.string.fnb_dine_ln_held
    LineState.Wait -> R.string.fnb_dine_ln_wait
    LineState.Cooking -> R.string.fnb_dine_ln_cooking
    LineState.Ready -> R.string.fnb_dine_ln_ready
    LineState.Served -> R.string.fnb_dine_ln_served
    LineState.Void -> R.string.fnb_dine_ln_void
})

/** 打折、免服务费要店长当场授权 */
@Composable
internal fun rememberApprove(): DineApprove { val gate = LocalGate.current; return { action, label, detail, bind, ok -> gate.guard(action, detail, bind, label, ok) } }

@Composable
internal fun canStartCheckout(): Boolean = rememberAccess().offers(DineActions.StartCheckout)
