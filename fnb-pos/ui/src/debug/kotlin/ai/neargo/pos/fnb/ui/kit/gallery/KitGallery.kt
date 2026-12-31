package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.fnb.ui.kit.page.BoardGrid
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 组件页的一屏：在哪一组、叫什么；[id] 给截图当文件名 */
class KitGalleryScreen internal constructor(val group: String, val name: String, val id: String, internal val body: @Composable () -> Unit)

/** 组件页有哪几屏，照画面上的顺序。测试照这张表一屏一屏截图，这里加一屏就多一张图 */
val kitGalleryScreens: List<KitGalleryScreen> get() = bizScreens + partScreens + pageScreens + flowScreens

/**
 * 组件页，只在调试包里：ui/kit 的页面骨架、小件和业务件，每种样子摆一格、写上名字。
 * 改了组件来这里看是哪种样子变了；组件多了一种样子，就在它那一屏加一格（[Look]）。
 * 最上面左边选分组，右边选这一组里的哪一屏。画面上的说明直接写中文，只给开发的人看，不进字串资源。
 */
@Composable
fun KitGallery() {
    val all = kitGalleryScreens; val groups = all.map { it.group }.distinct()
    var group by rememberSaveable { mutableIntStateOf(0) }; var at by rememberSaveable { mutableIntStateOf(0) }
    val screens = all.filter { it.group == groups[group] }
    Column(Modifier.fillMaxSize().background(Pos.colors.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = PosDims.gap, end = PosDims.gap, top = PosDims.gap),
            horizontalArrangement = Arrangement.spacedBy(PosDims.gap), verticalAlignment = Alignment.CenterVertically,
        ) {
            SegmentedControl(groups, group, { group = it; at = 0 }, Modifier.width(300.dp))
            PosChipRow(screens.map { it.name }, at, { at = it }, Modifier.weight(1f))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { screens[at].body() }
    }
}

/** 一格：一种样子的名字和画法 */
internal class Look(val name: String, val show: @Composable () -> Unit)

/** 一屏的格子：每格至少 [minWidth] 宽，放得下几列就几列；宽度取这个件在页面上实际的宽 */
@Composable
internal fun Looks(minWidth: Dp, looks: List<Look>) = Box(Modifier.fillMaxSize().padding(PosDims.gap)) {
    BoardGrid(looks, { it.name }, minWidth, "", "grid") { l ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { PosText(l.name, TextRole.Caption); l.show() }
    }
}

/** 骨架里的一个位置，写上它是哪个参数 */
@Composable
internal fun Slot(name: String, modifier: Modifier = Modifier) = PosCard(modifier) { PosText(name, TextRole.BodySub) }

/** 骨架里会捲的那一段：摆几块，看得出是清单 */
@Composable
internal fun Slots(name: String, n: Int) = repeat(n) { Slot("$name ${it + 1}") }
