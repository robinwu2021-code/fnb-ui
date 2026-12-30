package ai.neargo.pos.fnb.ui.dine.floor

import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp

/** 桌台一格：桌号、状态、人数和用餐时间，有要处理的事再加标签。底色照状态，选中的加粗框 */
@Composable
internal fun TableCard(t: TableTile, selected: Boolean, onClick: () -> Unit) {
    val state = t.state.word()
    val bg = if (t.state == TableState.Free) Pos.colors.surface else if (t.state == TableState.Cleaning) Pos.colors.fill else if (t.state == TableState.Dining || t.state == TableState.Prepaid) Pos.colors.infoT else toneBg(t.state.tone)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 118.dp).clip(PosShapes.card).background(bg)
            .border(if (selected) 2.dp else 1.dp, if (selected) Pos.colors.ink else Pos.colors.hair, PosShapes.card)
            .posClickable(onClick = onClick).clearAndSetSemantics { contentDescription = "${t.table.id} $state"; this.onClick { onClick(); true } }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PosText(t.table.id, TextRole.AmountXS, modifier = Modifier.weight(1f, fill = false), maxLines = 1)
            PosText(state, TextRole.Caption, maxLines = 1)
        }
        PosText(dineWord(t.line2), TextRole.Caption, maxLines = 1)
        // 空桌、待清台、先付用餐中第三行只是把状态再写一次
        if (t.state !in SAME_WORD) t.line3?.let { PosText(dineWord(it), TextRole.RowTitle, maxLines = 1) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (t.pendingSync) PosTag(stringResource(R.string.fnb_dine_tag_sync), tone = Tone.Warn)
            if (t.reopened) PosTag(stringResource(R.string.fnb_dine_tag_reopened), tone = Tone.Warn)
            if (t.unsettled) PosTag(stringResource(R.string.fnb_dine_tag_unsettled), tone = Tone.Warn)
            if (t.ready > 0) PosTag(stringResource(R.string.fnb_dine_tag_ready, t.ready), tone = Tone.Ok)
        }
    }
}

private val SAME_WORD = setOf(TableState.Free, TableState.Cleaning, TableState.Prepaid)
