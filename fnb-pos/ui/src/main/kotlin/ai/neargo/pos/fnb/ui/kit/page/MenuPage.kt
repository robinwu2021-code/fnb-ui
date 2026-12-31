package ai.neargo.pos.fnb.ui.kit.page

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.TagChevron
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 菜单上的一项。[count] 大于 0 时在右边标数字；
 * 它在画那一行时才读，窄屏菜单收成一排标签时不读（半分钟问一次的那种不会白问）。
 */
internal class MenuEntry(val title: String, val icon: String? = null, val count: (@Composable () -> Int)? = null)

/**
 * 菜单页：一栏菜单、一栏内容，在几页之间选，是清单页的一种。
 * 宽屏菜单在右栏，现在这一页垫底色；窄于 960dp 时右栏收起，菜单收成内容下面的一排标签，只有名称。
 * 现在是哪一页由各页自己记，这里只收 [selected]。
 */
@Composable
internal fun MenuPage(items: List<MenuEntry>, selected: Int, onSelect: (Int) -> Unit, content: @Composable () -> Unit) {
    val card = @Composable { MenuCard { MenuRows(items, selected, onSelect) } }
    val tabs = @Composable { PosChipRow(items.map { it.title }, selected, onSelect) }
    MenuPage(card, tabs, content)
}

/**
 * 菜单页，菜单自己画：各项各有去处、不是在几页之间选的用这个（管理首页）。
 * 窄屏右栏收起，[narrow] 接在内容下面，不给就是同一张菜单。
 */
@Composable
internal fun MenuPage(menu: @Composable () -> Unit, narrow: @Composable () -> Unit = menu, content: @Composable () -> Unit) =
    WideWorkbench(side = menu, summary = narrow, main = content)

/**
 * 菜单那一栏：一张清单卡，里面一行一项，项目多、放不下时自己捲。
 * 它会占满给它的高度，窄屏整张接在内容下面会把内容挤掉（管理首页现在就是这样）。
 */
@Composable
internal fun MenuCard(rows: @Composable ColumnScope.() -> Unit) =
    PaneColumn(Modifier.fillMaxSize()) { PosCard(padding = CardPadding.List, content = rows) }

@Composable
private fun MenuRows(items: List<MenuEntry>, selected: Int, onSelect: (Int) -> Unit) =
    items.forEachIndexed { i, x -> MenuRow(x, i == selected, i < items.lastIndex) { onSelect(i) } }

@Composable
private fun MenuRow(item: MenuEntry, picked: Boolean, divider: Boolean, onClick: () -> Unit) {
    val n = item.count?.invoke() ?: 0
    val count: (@Composable () -> Unit)? = if (n > 0) ({ TagChevron(listOf(TagSpec("$n", Tone.Warn))) }) else null
    val fill = if (picked) Modifier.background(Pos.colors.fill) else Modifier
    PosListItem(item.title, fill, icon = item.icon, onClick = onClick, divider = divider, trailing = count)
}
