package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.BoardHolder
import ai.neargo.pos.feature.dine.DineApprove
import ai.neargo.pos.fnb.ui.kit.LocalGate
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineDevice
import ai.neargo.pos.feature.dine.TableGuard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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

/** 打折、免服务费要店长当场授权 */
@Composable
internal fun rememberApprove(): DineApprove { val gate = LocalGate.current; return { action, label, detail, bind, ok -> gate.guard(action, detail, bind, label, ok) } }

@Composable
internal fun canStartCheckout(): Boolean = rememberAccess().offers(DineActions.StartCheckout)
