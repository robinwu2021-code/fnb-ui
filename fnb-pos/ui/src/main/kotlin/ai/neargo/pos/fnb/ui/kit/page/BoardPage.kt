package ai.neargo.pos.fnb.ui.kit.page

import ai.neargo.pos.core.common.Load
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.fnb.ui.kit.LoadPane
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 看板：上面一行页头或筛选，下面整页多列卡片，没有侧栏（出品看板、待上菜）。
 * [bar] 页头那一行，里面的东西自己排；[notice] 页头下面的提示，没有就不占位置；
 * [over] 盖在看板上面的（新单提示条），在里面自己定位置。
 * 读取中画骨架、读不到给重试（[LoadPane]），读到了才画 [board]；多列卡片用 [BoardGrid]。
 */
@Composable
internal fun BoardPage(
    load: Load<*>, retry: () -> Unit, bar: @Composable RowScope.() -> Unit,
    notice: @Composable ColumnScope.() -> Unit = {}, over: @Composable BoxScope.() -> Unit = {},
    board: @Composable () -> Unit,
) = Column(Modifier.fillMaxSize().background(Pos.colors.bg).padding(PosDims.gap), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
    val gap = Arrangement.spacedBy(PosDims.gap)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically, content = bar)
    notice()
    Box(Modifier.weight(1f)) {
        LoadPane(load, retry, board)
        over()
    }
}

/**
 * 看板上的多列卡片：每列至少 [minWidth] 宽，放得下几列就几列，各卡高度不一样。
 * 一张都没有时写 [empty]。[bottomSpace] 最下面多留的空位，给盖在上面的东西。
 */
@Composable
internal fun <T> BoardGrid(
    list: List<T>, key: (T) -> Any, minWidth: Dp, empty: String, emptyIcon: String,
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(), bottomSpace: Dp = 0.dp,
    card: @Composable (T) -> Unit,
) {
    if (list.isEmpty()) return EmptyState(empty, icon = emptyIcon)
    LazyVerticalStaggeredGrid(
        StaggeredGridCells.Adaptive(minWidth), Modifier.fillMaxSize(), state, contentPadding = PaddingValues(bottom = bottomSpace),
        horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalItemSpacing = PosDims.gap,
    ) { items(list, key = key) { card(it) } }
}
