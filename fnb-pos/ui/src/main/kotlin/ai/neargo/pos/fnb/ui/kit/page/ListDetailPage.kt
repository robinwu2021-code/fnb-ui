package ai.neargo.pos.fnb.ui.kit.page

import ai.neargo.pos.core.common.Load
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SidePane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

/** 页头：页名和返回；[actions] 是排在返回前面的几个动作，没有就不给 */
internal class PageHead(val title: String, val onBack: () -> Unit, val actions: (@Composable RowScope.() -> Unit)? = null)

/** 页头下面的一排分页 */
internal class PageTabs(val labels: List<String>, val selected: Int, val onSelect: (Int) -> Unit)

/** 页头那一行：左边页名，右边动作和返回 */
@Composable
internal fun PageHeadBar(head: PageHead) = GroupTitle(head.title, trailing = {
    val actions = head.actions ?: return@GroupTitle BackButton(head.onBack)
    Row(horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically) {
        actions()
        BackButton(head.onBack)
    }
})

@Composable
private fun BackButton(onBack: () -> Unit) =
    PosButton(stringResource(R.string.fnb_dine_back), onBack, kind = ButtonKind.Secondary, size = PosSize.S, icon = "back")

/**
 * 清单页：左边清单，右边是点开的那一笔，或这一页要做的事。
 * 左边从上到下：[head] 页头、[tabs] 分页、[bar] 搜寻和筛选（不跟着清单捲）、清单。
 * 清单的位置跟着 [load] 走：读取中画骨架、读不到给重试、没开放的说没开放，有资料才画 [list]。
 * [stop] 这一页现在看不了（没网、没权限）：给了就只画它，[bar] 和清单都不画。
 *
 * 右栏两种用法：
 * - 给 [buttons]：[side] 是上面的资料，放不下自己捲，[buttons] 一直在最下面；窄屏右栏收到下面，只剩 [buttons]。
 * - 不给 [buttons]：[side] 自己排整栏，还没点开（null）就画 [empty]；窄屏点开了才把整栏收到下面。
 */
@Composable
internal fun ListDetailPage(
    head: PageHead?,
    load: Load<*> = Load.Ready(Unit),
    retry: () -> Unit = {},
    tabs: PageTabs? = null,
    bar: @Composable ColumnScope.() -> Unit = {},
    stop: (@Composable ColumnScope.() -> Unit)? = null,
    side: (@Composable () -> Unit)? = null,
    buttons: (@Composable ColumnScope.() -> Unit)? = null,
    empty: @Composable () -> Unit = {},
    list: @Composable ColumnScope.() -> Unit,
) = WideWorkbench(side = { DetailSide(side, buttons, empty) }, summary = { NarrowSide(side, buttons) }) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        if (head != null) PageHeadBar(head)
        if (tabs != null) SegmentedControl(tabs.labels, tabs.selected, tabs.onSelect)
        if (stop != null) return@Column stop()
        bar()
        LoadPane(load, retry) { PaneColumn(Modifier.fillMaxSize(), list) }
    }
}

/** 宽屏的右栏 */
@Composable
private fun DetailSide(side: (@Composable () -> Unit)?, buttons: (@Composable ColumnScope.() -> Unit)?, empty: @Composable () -> Unit) {
    if (buttons != null) SidePane(buttons) { side?.invoke() }
    else if (side != null) side()
    else empty()
}

/** 窄屏收到下面的那一块 */
@Composable
private fun NarrowSide(side: (@Composable () -> Unit)?, buttons: (@Composable ColumnScope.() -> Unit)?) {
    if (buttons != null) Column { buttons() } else side?.invoke()
}
