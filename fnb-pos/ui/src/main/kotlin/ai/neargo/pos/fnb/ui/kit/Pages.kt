package ai.neargo.pos.fnb.ui.kit

import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.ErrorState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.core.ui.loadError
import ai.neargo.pos.fnb.ui.R
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 页名和返回 */
@Composable
private fun PageTitle(title: String, onBack: () -> Unit) =
    GroupTitle(title, trailing = { PosButton(stringResource(R.string.fnb_dine_back), onBack, kind = ButtonKind.Secondary, size = PosSize.S, icon = "back") })

/** 点进来、只看不做的一页：上面一行是页名和返回 */
@Composable
internal fun PageColumn(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { PageTitle(title, onBack); content() }

/**
 * 从别页点进来的一页：左边资料、右边要做的事。上面一行是页名和返回。
 * 窄屏右边那栏收到下面，只剩按钮。
 */
@Composable
internal fun SidePage(title: String, onBack: () -> Unit, load: Load<*>, retry: () -> Unit, side: @Composable ColumnScope.() -> Unit, buttons: @Composable ColumnScope.() -> Unit, main: @Composable ColumnScope.() -> Unit) =
    WideWorkbench(side = { SidePane(buttons, side) }, summary = { Column { buttons() } }) {
        PageColumn(title, onBack) { LoadPane(load, retry) { PaneColumn(Modifier.fillMaxSize(), main) } }
    }

/** 载入中画骨架、读不到给重试、没开放的说没开放；有资料才画 [content] */
@Composable
internal fun LoadPane(load: Load<*>, retry: () -> Unit, content: @Composable () -> Unit) = when (load) {
    Load.Loading -> PosSkeleton(SkeletonShape.ListRows, rows = 6)
    is Load.Failed -> if (load.failure.kind == FailureKind.Unsupported) EmptyState(stringResource(R.string.fnb_dine_not_open), icon = "lock")
        else ErrorState(load.failure.loadError(), load.failure.traceId ?: Ids.traceId(), retry)
    is Load.Ready<*> -> content()
}

/** 后端说没权限：写明找谁，不用重试 */
@Composable
internal fun Load<*>.denied(): Boolean = (this as? Load.Failed)?.failure?.kind == FailureKind.Forbidden

/** 右栏还没选东西时的一句话 */
@Composable
internal fun SideHint(@StringRes text: Int, icon: String = "grid") = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { EmptyState(stringResource(text), icon = icon) }
