package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.common.Load
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.fnb.ui.kit.PageColumn
import ai.neargo.pos.fnb.ui.kit.page.BoardGrid
import ai.neargo.pos.fnb.ui.kit.page.BoardPage
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.MenuCard
import ai.neargo.pos.fnb.ui.kit.page.MenuEntry
import ai.neargo.pos.fnb.ui.kit.page.MenuPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.fnb.ui.kit.page.PageHeadBar
import ai.neargo.pos.fnb.ui.kit.page.PageTabs
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal const val PAGE = "骨架"

/** 骨架一屏只摆一个，照真的页面那样占满；灰字是它的参数名，看得出哪一块放哪里 */
internal val pageScreens = listOf(
    KitGalleryScreen(PAGE, "页头", "page-head") { Looks(400.dp, headLooks) },
    KitGalleryScreen(PAGE, "清单页：资料加按钮", "page-list-buttons") { ListWithButtons() },
    KitGalleryScreen(PAGE, "清单页：点开一笔", "page-list-open") { ListWithSide(open = true) },
    KitGalleryScreen(PAGE, "清单页：还没点开", "page-list-closed") { ListWithSide(open = false) },
    KitGalleryScreen(PAGE, "清单页：看不了、读取中", "page-list-stop") { Narrow(620.dp, "给了 stop" to { ListStopped() }, "读取中" to { ListLoading() }) },
    KitGalleryScreen(PAGE, "清单页：窄屏", "page-list-narrow") {
        Narrow(620.dp, "给 buttons 的：只剩按钮" to { ListWithButtons() }, "点开了的：整栏收到下面" to { ListWithSide(open = true) })
    },
    KitGalleryScreen(PAGE, "菜单页", "page-menu") { MenuByList() },
    KitGalleryScreen(PAGE, "菜单页：菜单自己画", "page-menu-own") { MenuByHand() },
    KitGalleryScreen(PAGE, "菜单页：窄屏", "page-menu-narrow") {
        Narrow(620.dp, "收清单的：菜单变一排标签" to { MenuByList() }, "菜单自己画的：整张接在下面" to { MenuByHand() })
    },
    KitGalleryScreen(PAGE, "看板", "page-board") { Board(8) },
    KitGalleryScreen(PAGE, "看板：读取中、没有卡片", "page-board-empty") {
        Narrow(620.dp, "读取中" to { Board(0, Load.Loading) }, "没有卡片" to { Board(0) })
    },
)

/** 把骨架关在窄的框里：骨架照自己拿到的宽度分级，不看整个屏幕，所以这样就是窄屏的样子 */
@Composable
internal fun Narrow(width: androidx.compose.ui.unit.Dp, vararg shows: Pair<String, @Composable () -> Unit>) =
    Row(Modifier.fillMaxSize().padding(PosDims.gap), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        shows.forEach { (name, show) ->
            Column(Modifier.width(width).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PosText(name, TextRole.Caption)
                Box(Modifier.weight(1f).fillMaxWidth().border(1.dp, Pos.colors.hair)) { show() }
            }
        }
    }

private val headActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
    PosButton("actions", {}, kind = ButtonKind.Secondary, size = PosSize.S)
}

private val headLooks = listOf(
    Look("页头：只有返回") { PageHeadBar(PageHead("頁名", {})) },
    Look("页头：返回前面有动作") { PageHeadBar(PageHead("頁名", {}, headActions)) },
    Look("只看不做的一页：页头加内容") { Box(Modifier.height(220.dp)) { PageColumn("頁名", {}) { Slots("content", 2) } } },
)

private val tabs = PageTabs(listOf("tabs 一", "tabs 二", "tabs 三"), 0) {}

@Composable
private fun ListWithButtons() = ListDetailPage(
    PageHead("清單頁", {}), bar = { Slot("bar：搜寻和筛选，不跟着捲") },
    side = { Slots("side：上面的资料", 3) }, buttons = { Slot("buttons：一直在最下面") },
) { Slots("list：清单", 9) }

@Composable
private fun ListWithSide(open: Boolean) = ListDetailPage(
    PageHead("清單頁", {}, headActions), tabs = tabs, bar = { Slot("bar：搜寻和筛选，不跟着捲") },
    side = if (open) ({ Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { Slots("side：点开的那一笔，自己排整栏", 4) } }) else null,
    empty = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Slot("empty：还没点开") } },
) { Slots("list：清单", 9) }

@Composable
private fun ListStopped() = ListDetailPage(
    PageHead("清單頁", {}), tabs = tabs, bar = { Slot("bar：不画") },
    stop = { PosNotice("stop：這一頁現在看不了", tone = Tone.Warn, icon = "wifix") },
) { Slots("list：不画", 3) }

@Composable
private fun ListLoading() = ListDetailPage(PageHead("清單頁", {}), Load.Loading, bar = { Slot("bar：照画") }) { Slots("list：不画", 3) }

private val entries = listOf(
    MenuEntry("第一頁", "grid"), MenuEntry("第二頁（有數字）", "note") { 3 }, MenuEntry("第三頁", "lock"), MenuEntry("沒有圖示的一項"),
)

@Composable
private fun MenuByList() = MenuPage(entries, 1, {}) {
    Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { Slots("content：现在这一页", 3) }
}

@Composable
private fun MenuByHand() = MenuPage(menu = { MenuCard { Slots("menu：各项各有去处", 5) } }, inside = true) {
    Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { Slots("content", 3) }
}

@Composable
private fun Board(cards: Int, load: Load<*> = Load.Ready(Unit)) = BoardPage(
    load, {}, bar = { Slot("bar：页头或筛选，自己排", Modifier.weight(1f)); PosButton("bar", {}, kind = ButtonKind.Secondary, size = PosSize.S) },
    notice = { PosNotice("notice：页头下面的提示，没有就不占位置", tone = Tone.Warn) },
    over = { Slot("over：盖在看板上面", Modifier.align(Alignment.BottomCenter).width(320.dp)) },
) {
    BoardGrid((1..cards).toList(), { it }, 250.dp, "empty：一张都没有时写的字", "list", bottomSpace = 72.dp) { n ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Slots("card $n", 1 + n % 3) }
    }
}
