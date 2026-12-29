package ai.neargo.pos.fnb.ui.staff

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.OptionCard
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosTopBar
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TopBarAction
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.localizedRoleName
import ai.neargo.pos.feature.auth.login.StaffLoginController
import ai.neargo.pos.feature.auth.login.StaffLoginUi
import ai.neargo.pos.feature.auth.staff.StaffDirectory
import ai.neargo.pos.feature.auth.staff.StaffMember
import ai.neargo.pos.feature.auth.staff.roleLabel
import ai.neargo.pos.feature.auth.staff.shownRole
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.starter.rememberController
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** 离线换人：左边选人（或右边直接按编号），右边输入 PIN。一恢复连线就改用帐号登入 */
@Composable
fun StaffSwitchScreen(flow: SessionFlow, status: @Composable () -> Unit) {
    val storeNo = koinInject<StoreScope>().storeNo.orEmpty()
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler { picked = null }
    val c = rememberController(storeNo) { scope -> StaffLoginController(get(), storeNo, scope) }
    LaunchedEffect(c) { c.load() }
    val ui by c.ui.collectAsState()
    Column(Modifier.fillMaxSize().background(Pos.colors.bg).safeDrawingPadding()) {
        PosTopBar(stringResource(PosR.string.pos_choose_your_account), actions = listOf(TopBarAction.content("") { status() }))
        Row(Modifier.weight(1f).padding(PosDims.gap), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
            Column(Modifier.weight(1f)) { StaffList(ui, picked, c::load) { picked = it } }
            PosCard(Modifier.weight(1f).widthIn(max = 420.dp).fillMaxHeight()) { Keys(storeNo, picked, { picked = it }, flow::staffPassed) }
        }
    }
}

@Composable
private fun StaffList(ui: StaffLoginUi, picked: String?, onRetry: () -> Unit, onPick: (String) -> Unit) = when (ui) {
    StaffLoginUi.Loading -> PosSkeleton(SkeletonShape.ListRows)
    is StaffLoginUi.Failed -> EmptyState(ui.message, icon = "alert", actionText = stringResource(PosR.string.pos_retry).takeIf { ui.canRetry }, onAction = onRetry)
    is StaffLoginUi.Ready -> LazyVerticalGrid(
        GridCells.Adaptive(220.dp), horizontalArrangement = Arrangement.spacedBy(PosDims.gapList), verticalArrangement = Arrangement.spacedBy(PosDims.gapList),
    ) { items(ui.staff, key = { it.id }) { StaffCard(it, it.id == picked) { onPick(it.id) } } }
}

@Composable
private fun StaffCard(m: StaffMember, selected: Boolean, onClick: () -> Unit) =
    OptionCard(m.name, onClick, icon = "user", subtitle = "${localizedRoleName(m.shownRole, m.roleLabel)} · ${m.no}", selected = selected)

@Composable
private fun Keys(storeNo: String, picked: String?, onPick: (String) -> Unit, onPassed: () -> Unit) {
    val directory = koinInject<StaffDirectory>(); val scope = rememberCoroutineScope()
    val toast = LocalToastState.current; val unlocked = stringResource(PosR.string.app_pin_unlocked)
    var unlocking by remember(picked) { mutableStateOf(false) }
    when {
        picked == null -> NumberPane(storeNo) { onPick(it.id) }
        unlocking -> UnlockPane(picked) { scope.launch { directory.unlock(picked); unlocking = false; toast?.ok(unlocked) } }
        else -> PinPane(picked, { unlocking = true }, onPassed)
    }
}
