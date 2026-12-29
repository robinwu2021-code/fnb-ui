package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.common.AuthLog
import ai.neargo.pos.core.common.DocNumbers
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.localizedRoleName
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.auth.staff.roleLabel
import ai.neargo.pos.feature.auth.staff.shownRole
import ai.neargo.pos.feature.shift.ReviewNotes
import ai.neargo.pos.feature.shift.ShiftCloser
import ai.neargo.pos.feature.shift.ShiftStaff
import ai.neargo.pos.feature.shift.UnavailableCardBatchApi
import ai.neargo.pos.fnb.ui.staff.LocalGate
import ai.neargo.pos.starter.rememberController
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject
import org.koin.core.Koin

/** 从班次页能去的地方 */
class ShiftExits(val dayEnd: () -> Unit, val signOut: () -> Unit)

/** C9 交班与钱箱：没开班时开班，开班后点钞、现金进出、交班，交完看报表。都在这一页里 */
@Composable
fun ShiftScreen(draft: CountDraft, exits: ShiftExits) {
    val me by koinInject<StaffSession>().current.collectAsState()
    val online by koinInject<NetworkStatus>().online.collectAsState()
    val staff = me?.let { ShiftStaff(it.id, it.name, localizedRoleName(it.shownRole, it.roleLabel)) } ?: return
    val gate = LocalGate.current; val toast = LocalToastState.current
    val saved by rememberUpdatedState(stringResource(PosR.string.sh_recorded))
    val seat = ShiftSeat(staff, Build.MODEL)
    val desk = rememberController(staff.id, draft) { scope -> ShiftDesk(shiftSource(), seat, draft, gate, scope, { toast?.show(it) }) { toast?.ok(saved) } }
    // 连回来就重新对一次
    LaunchedEffect(desk, online) { desk.load() }
    val ui by desk.ui.collectAsState()
    when (ui.step) {
        ShiftStep.Loading -> PosSkeleton(SkeletonShape.Detail)
        ShiftStep.Open -> OpenShiftPane(desk.open, seat, online, exits.dayEnd)
        ShiftStep.Working -> WorkingPane(desk, online)
        ShiftStep.Report -> { LaunchedEffect(desk) { desk.seen() }; ShiftReportPane(exits, desk::reread.takeIf { ui.lost }) }
    }
}

/** 打印、钱箱、单据号还没装时当作没有，装了那一批自己就接上 */
private fun Koin.shiftSource(): ShiftSource {
    val net = get<NetworkStatus>()
    val closer = ShiftCloser(
        get(), get(), get(), getOrNull() ?: UnavailableCardBatchApi, getOrNull(), reviews = getOrNull(), numbers = getOrNull<DocNumbers>(),
        online = { net.online.value }, flush = getOrNull(), notes = getOrNull<ReviewNotes>() ?: ReviewNotes(), log = getOrNull<AuthLog>(),
    )
    return ShiftSource(get(), get(), get(), closer, net, getOrNull(), get())
}
