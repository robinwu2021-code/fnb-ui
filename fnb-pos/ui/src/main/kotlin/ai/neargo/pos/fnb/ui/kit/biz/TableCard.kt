package ai.neargo.pos.fnb.ui.kit.biz

import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.posClickable
import ai.neargo.pos.core.designsystem.components.toneBg
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosShapes
import ai.neargo.pos.feature.dine.TableState
import ai.neargo.pos.feature.dine.TableTile
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.dineWord
import ai.neargo.pos.fnb.ui.dine.tone
import ai.neargo.pos.fnb.ui.dine.word
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp

/**
 * 桌台格（U1）：桌号、状态、人数和用餐时间，有要处理的事再加标签。样子只由这两样决定：
 * - [t] 这张桌的资料。状态定底色（[fill]）和右上角的字；[TableTile.line2] 是人数那一行；[TableTile.line3] 是金额那一行，
 *   空桌、待清台、先付用餐中不写（只是把状态再写一次）；底下的标签见 [marks]
 * - [selected] 右边正在看的这一张：框加粗、换成深色
 *
 * 大小只有一档：宽度跟着格子走，最矮 118dp。
 */
@Composable
internal fun TableCard(t: TableTile, selected: Boolean, onClick: () -> Unit) {
    val state = t.state.word()
    Column(
        Modifier.fillMaxWidth().heightIn(min = 118.dp).clip(PosShapes.card).background(t.state.fill())
            .border(if (selected) 2.dp else 1.dp, if (selected) Pos.colors.ink else Pos.colors.hair, PosShapes.card)
            .posClickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = "${t.table.id} $state"; this.onClick { onClick(); true } }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PosText(t.table.id, TextRole.AmountXS, modifier = Modifier.weight(1f, fill = false), maxLines = 1)
            PosText(state, TextRole.Caption, maxLines = 1)
        }
        PosText(dineWord(t.line2), TextRole.Caption, maxLines = 1)
        if (t.state !in SAME_WORD) t.line3?.let { PosText(dineWord(it), TextRole.RowTitle, maxLines = 1) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { t.marks().forEach { PosTag(it.text, tone = it.tone) } }
    }
}

/** 底色四种：空桌白、待清台灰、有人在吃（用餐中、先付用餐中）淡蓝，其余照状态的色调（待结帐、结帐中淡橙，已预订淡绿） */
@Composable
private fun TableState.fill(): Color = when (this) {
    TableState.Free -> Pos.colors.surface
    TableState.Cleaning -> Pos.colors.fill
    TableState.Dining, TableState.Prepaid -> Pos.colors.infoT
    TableState.Bill, TableState.Settling, TableState.Reserved -> toneBg(tone)
}

/** 要处理的事，可以同时有几样，照这个顺序排：待同步、结帐被取消、点菜没确定送成、几道菜做好待上 */
@Composable
private fun TableTile.marks(): List<TagSpec> = listOfNotNull(
    if (pendingSync) TagSpec(stringResource(R.string.fnb_dine_tag_sync), Tone.Warn) else null,
    if (reopened) TagSpec(stringResource(R.string.fnb_dine_tag_reopened), Tone.Warn) else null,
    if (unsettled) TagSpec(stringResource(R.string.fnb_dine_tag_unsettled), Tone.Warn) else null,
    if (ready > 0) TagSpec(stringResource(R.string.fnb_dine_tag_ready, ready), Tone.Ok) else null,
)

/** 第三行只是把状态再写一次的 */
private val SAME_WORD = setOf(TableState.Free, TableState.Cleaning, TableState.Prepaid)
