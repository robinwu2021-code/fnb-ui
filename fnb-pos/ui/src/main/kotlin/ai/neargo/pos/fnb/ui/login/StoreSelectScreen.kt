package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.designsystem.components.ErrorState
import ai.neargo.pos.core.designsystem.components.OptionCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.currentRoleNames
import ai.neargo.pos.core.ui.loadError
import ai.neargo.pos.core.ui.localizedRoleName
import ai.neargo.pos.feature.auth.account.StoreSelectController
import ai.neargo.pos.feature.auth.account.StoreSelectUi
import ai.neargo.pos.fnb.ui.kit.page.FlowHead
import ai.neargo.pos.fnb.ui.kit.page.FormPage
import ai.neargo.pos.fnb.ui.session.PadPage
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.starter.rememberController
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 选门店：点哪家就进哪家；只有一家、或用员工编号登入的直接进 */
@Composable
fun StoreSelectScreen(page: PadPage.Stores, flow: SessionFlow) {
    BackHandler(enabled = page.canBack, onBack = flow::backHome)
    val c = rememberController(page) { scope ->
        StoreSelectController(get(), get(), null, scope, onEntered = { flow.entered(it) }, onSessionMissing = flow::signOut, bindable = true)
    }
    LaunchedEffect(c) { c.load() }
    val ui by c.ui.collectAsState()
    // 从店里回来选店的给返回；刚登入的没有返回，给「改用其他帳號」
    val title = stringResource(PosR.string.ss_title)
    val head = if (page.canBack) FlowHead(title, flow::backHome)
        else FlowHead(title, action = stringResource(PosR.string.ss_switch_account), onAction = flow::signOut)
    FormPage(head) {
        when (val u = ui) {
            StoreSelectUi.Loading -> PosSkeleton(SkeletonShape.ListRows, rows = 3)
            is StoreSelectUi.Failed -> ErrorState(u.failure.loadError(), u.failure.traceId ?: Ids.traceId(), c::load)
            is StoreSelectUi.Ready -> Stores(u) { c.pick(it); c.enter() }
        }
    }
}

@Composable
private fun Stores(ui: StoreSelectUi.Ready, onPick: (String) -> Unit) {
    PosText(stringResource(if (ui.entering) PosR.string.ss_entering else PosR.string.ss_heading), TextRole.Title)
    authWord(ui.error)?.let { PosNotice(it, tone = Tone.Bad) }
    if (ui.stores.isEmpty()) PosNotice(stringResource(PosR.string.ss_none), tone = Tone.Warn)
    LazyVerticalGrid(GridCells.Adaptive(320.dp), horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        items(ui.stores, key = { it.storeNo }) { s ->
            OptionCard(
                s.name, { onPick(s.storeNo) }, icon = "store", subtitle = currentRoleNames(s.roleCodes, localizedRoleName(s.roleCode, s.role)),
                selected = s.storeNo == ui.bound?.storeNo, enabled = !ui.entering,
            )
        }
    }
}
