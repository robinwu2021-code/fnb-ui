package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.dine.BoardHolder
import ai.neargo.pos.feature.dine.DineApprove
import ai.neargo.pos.feature.dine.of
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.staff.LocalGate
import ai.neargo.pos.core.access.offers
import androidx.compose.ui.platform.LocalContext
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineCheckout
import ai.neargo.pos.feature.dine.DineDevice
import ai.neargo.pos.feature.dine.DinePart
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.TableGuard
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 进页、从别页回来都重读一次；已有资料时不闪 */
@Composable
internal fun ReloadOnResume(key: Any? = Unit, load: () -> Unit) = LifecycleResumeEffect(key) { load(); onPauseOrDispose { } }

@Composable
internal fun rememberOnline(): Boolean = koinInject<NetworkStatus>().online.collectAsState().value

/** 现在登入的人的名字；开桌记在他名下 */
@Composable
internal fun rememberStaffName(): () -> String { val s = koinInject<StaffSession>(); return { s.current.value?.name.orEmpty() } }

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChipFlow(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

@Composable
internal fun SmallChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) = PosChip(text, selected, { if (enabled) onClick() }, size = PosSize.S, struck = !enabled)

/** 抽屉里内容太长时自己捲，下面的按钮不会被挤出去 */
@Composable
internal fun SheetScroll(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }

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

/** 控制器给的多语言提示 */
@Composable
internal fun rememberSay(): (ai.neargo.pos.feature.dine.DineText) -> Unit { val notify = rememberNotify(); val res = LocalContext.current.resources; return { notify(it.of(res)) } }

/** 打折、免服务费要店长当场授权 */
@Composable
internal fun rememberApprove(): DineApprove { val gate = LocalGate.current; return { action, label, detail, bind, ok -> gate.guard(action, detail, bind, label, ok) } }

@Composable
internal fun canStartCheckout(): Boolean = rememberAccess().offers(DineActions.StartCheckout)
