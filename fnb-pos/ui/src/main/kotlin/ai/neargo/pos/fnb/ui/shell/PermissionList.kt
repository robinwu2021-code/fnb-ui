package ai.neargo.pos.fnb.ui.shell

import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.core.access.Verdict
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.authActionWord
import ai.neargo.pos.core.ui.rememberVerdict
import ai.neargo.pos.core.ui.word
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 我在这家店能做什么：直接问权限那一套，和按钮的判断一致。第 2 批起首页换成桌台，这里移到员工页 */
@Composable
internal fun PermissionList() = LazyVerticalGrid(
    GridCells.Adaptive(300.dp), Modifier.fillMaxSize(),
    horizontalArrangement = Arrangement.spacedBy(PosDims.gapList), verticalArrangement = Arrangement.spacedBy(PosDims.gapList),
) {
    item(span = { GridItemSpan(maxLineSpan) }) { GroupTitle(stringResource(PosR.string.staff_my_perms)) }
    items(CommonActions.all + AdminActions.all, key = { it.key }) { PermissionRow(it) }
}

@Composable
private fun PermissionRow(action: PosAction) {
    val verdict = rememberVerdict(action)
    val (text, tone) = when (verdict) {
        Verdict.Allowed -> PosR.string.staff_st_yes to Tone.Ok
        is Verdict.NeedApproval -> PosR.string.staff_st_auth to Tone.Warn
        is Verdict.Denied, is Verdict.ReadOnly -> PosR.string.staff_st_no to Tone.Neutral
    }
    PosCard(padding = CardPadding.List) {
        PosListItem(authActionWord(action.title), subtitle = verdict.word, divider = false, trailing = { PosTag(stringResource(text), tone = tone) })
    }
}
