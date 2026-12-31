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
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineDevice
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.TableGuard
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import ai.neargo.pos.fnb.ui.kit.biz.MissingNotice as bizMissingNotice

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

/*
 * 临时：提示条挪到 kit/biz 了。点菜页（dine/menu/MenuScreen.kt）还照旧名字引用，那个包这一轮归点餐改版的会话、这边不能改，
 * 所以原来的名字先留一份转过去。MenuScreen 的 import 换成 ai.neargo.pos.fnb.ui.kit.biz.MissingNotice 之后，删掉这一个。
 */
@Composable
internal fun MissingNotice(b: DineBoard, part: DinePart) = bizMissingNotice(b, part)

/** 打折、免服务费要店长当场授权 */
@Composable
internal fun rememberApprove(): DineApprove { val gate = LocalGate.current; return { action, label, detail, bind, ok -> gate.guard(action, detail, bind, label, ok) } }

@Composable
internal fun canStartCheckout(): Boolean = rememberAccess().offers(DineActions.StartCheckout)
