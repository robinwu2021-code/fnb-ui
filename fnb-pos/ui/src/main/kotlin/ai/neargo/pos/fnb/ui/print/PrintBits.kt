package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.icons.PosIcon
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.fnb.ui.shift.PaneColumn
import ai.neargo.pos.core.designsystem.wide.LocalTwoPane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** 宽屏左右两栏各自捲；窄屏接成一栏，左边那栏在上 */
@Composable
internal fun TwoPanes(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    if (LocalTwoPane.current) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(1f).fillMaxHeight(), left)
        PaneColumn(Modifier.weight(1f).fillMaxHeight(), right)
    } else PaneColumn(Modifier.fillMaxSize()) { left(); right() }
}

/** 卡片里一行：左边名称、右边几个选择 */
@Composable
internal fun ChipLine(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PosText(label, TextRole.BodySub, modifier = Modifier.weight(1f))
        options.forEachIndexed { i, o -> PosChip(o, i == selected, { onSelect(i) }, size = PosSize.S) }
    }

/** 行尾：徽章加箭头 */
@Composable
internal fun TagsChevron(tags: List<TagSpec>) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    TrailingTags(tags)
    PosIcon("chev", size = 16.dp, tint = Pos.colors.dotB)
}

/** 弹层底部两个并排的按钮，主要那个在后面 */
@Composable
internal fun ButtonPair(first: String, onFirst: () -> Unit, main: String, onMain: () -> Unit, danger: Boolean = false, busy: Boolean = false) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PosButton(first, onFirst, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = !busy)
        PosButton(main, onMain, Modifier.weight(1f), kind = if (danger) ButtonKind.Danger else ButtonKind.Primary, loading = busy)
    }

/** 页面看得到的时候每 [everyMs] 做一次 */
@Composable
internal fun Every(everyMs: Long, key: Any? = Unit, block: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, key) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { block(); delay(everyMs) } } }
}

@Composable
internal fun rememberNotify(): (String) -> Unit { val toast = LocalToastState.current; return { toast?.show(it) } }

/** 中文键盘会把冒号、句点、数字打成全角，位址里换回半角。送出时才换：边打边换会让输入法丢字 */
internal fun lanAddress(typed: String): String = typed.map { c -> when (c) { '。' -> '.'; in '！'..'～' -> c - 0xFEE0; else -> c } }.joinToString("")
