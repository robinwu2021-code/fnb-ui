package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.ErrorState
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.Ids
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.ui.loadError
import ai.neargo.pos.feature.dine.Load
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.fnb.ui.shift.SidePane
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ai.neargo.pos.core.designsystem.wide.WideWorkbench

/** 载入中画骨架、读不到给重试、没开放的说没开放；有资料才画 [content] */
@Composable
internal fun LoadPane(load: Load<*>, retry: () -> Unit, content: @Composable () -> Unit) = when (load) {
    Load.Loading -> PosSkeleton(SkeletonShape.ListRows, rows = 6)
    is Load.Failed -> if (load.failure.kind == FailureKind.Unsupported) EmptyState(stringResource(R.string.fnb_dine_not_open), icon = "lock")
        else ErrorState(load.failure.loadError(), load.failure.traceId ?: Ids.traceId(), retry)
    is Load.Ready<*> -> content()
}

/**
 * 餐饮里从别页点进来的一页：左边资料、右边要做的事。上面一行是「回到哪里」和页名。
 * 窄屏右边那栏收到下面，只剩按钮。
 */
@Composable
internal fun DinePage(title: String, onBack: () -> Unit, load: Load<*>, retry: () -> Unit, side: @Composable ColumnScope.() -> Unit, buttons: @Composable ColumnScope.() -> Unit, main: @Composable ColumnScope.() -> Unit) =
    WideWorkbench(side = { SidePane(buttons, side) }, summary = { Column { buttons() } }) {
        Column(Modifier.fillMaxSize(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(PosDims.gap)) {
            GroupTitle(title, trailing = { PosButton(stringResource(R.string.fnb_dine_back), onBack, kind = ButtonKind.Secondary, size = ai.neargo.pos.core.designsystem.theme.PosSize.S, icon = "back") })
            LoadPane(load, retry) { PaneColumn(Modifier.fillMaxSize(), main) }
        }
    }
