package ai.neargo.pos.fnb.ui.kit

import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChip
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.feature.dine.R as DineR
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 弹层底部两个并排的按钮，主要那个在后面 */
@Composable
internal fun ButtonPair(first: String, onFirst: () -> Unit, main: String, onMain: () -> Unit, danger: Boolean = false, busy: Boolean = false, enabled: Boolean = true) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PosButton(first, onFirst, Modifier.weight(1f), kind = ButtonKind.Secondary, enabled = enabled && !busy)
        PosButton(main, onMain, Modifier.weight(1f), kind = if (danger) ButtonKind.Danger else ButtonKind.Primary, enabled = enabled, loading = busy)
    }

/** 卡片里一行：左边名称、右边几个选择 */
@Composable
internal fun ChipLine(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PosText(label, TextRole.BodySub, modifier = Modifier.weight(1f))
        options.forEachIndexed { i, o -> PosChip(o, i == selected, { onSelect(i) }, size = PosSize.S) }
    }

@Composable
internal fun SmallChip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) = PosChip(text, selected, { if (enabled) onClick() }, size = PosSize.S, struck = !enabled)

/** 抽屉里内容太长时自己捲，下面的按钮不会被挤出去 */
@Composable
internal fun SheetScroll(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }

/** 一张清单卡：一行一笔，最后一行不画分隔线 */
@Composable
internal fun <T> ListCard(items: List<T>, row: @Composable (item: T, divider: Boolean) -> Unit) =
    PosCard(padding = CardPadding.List) { items.forEachIndexed { i, x -> row(x, i < items.lastIndex) } }

/** 还有更早的：接着往下读 */
@Composable
internal fun MoreButton(loading: Boolean, onMore: () -> Unit) =
    PosButton(stringResource(DineR.string.dine_record_more), onMore, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary, loading = loading)

/** 现在不能改的原因；可以改就不出现 */
@Composable
internal fun LockNotice(reason: String?) { reason?.let { PosNotice(it, tone = Tone.Warn, icon = "lock") } }

/** 送出去了、不知道成没成：只能照原样再确认，不给换内容重送 */
@Composable
internal fun UnsureCheck(text: String, button: String, busy: Boolean, enabled: Boolean = true, onAgain: () -> Unit) {
    PosNotice(text, tone = Tone.Warn, icon = "clock")
    PosButton(button, onAgain, Modifier.fillMaxWidth(), enabled = enabled, loading = busy)
}

/** 「其他」要自己写的那一格 */
internal class WhyOther(val text: String, @param:StringRes val hint: Int, val onChange: (String) -> Unit)

/** 选原因。[missing] 没选或没写就按了送出；选了「其他」才给 [other]，提醒写在那一格下面 */
@Composable
internal fun <T> WhyField(@StringRes title: Int, all: List<T>, picked: T?, word: (T) -> Int, onPick: (T) -> Unit, other: WhyOther?, @StringRes missing: Int?) {
    GroupTitle(stringResource(title))
    ChipFlow { all.forEach { w -> SmallChip(stringResource(word(w)), picked == w) { onPick(w) } } }
    val error = missing?.let { stringResource(it) }
    if (other != null) PosTextField(other.text, other.onChange, hint = stringResource(other.hint), error = error) else error?.let { PosNotice(it, tone = Tone.Bad) }
}
