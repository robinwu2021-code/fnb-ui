package ai.neargo.pos.fnb.ui.dine

import androidx.compose.ui.semantics.contentDescription
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDatePickerDialog
import ai.neargo.pos.core.designsystem.components.PosIconButton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.feature.dine.DayCloseRules
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** 从餐饮里点进来、只看不做的一页：上面一行是页名和返回 */
@Composable
internal fun PageColumn(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
    GroupTitle(title, trailing = { PosButton(stringResource(R.string.fnb_dine_back), onBack, kind = ButtonKind.Secondary, size = PosSize.S, icon = "back") })
    content()
}

@Composable
internal fun dayLabel(day: LocalDate, today: LocalDate): String = DayCloseRules.day(day).let {
    when (day) { today -> stringResource(DineR.string.dine_day_today, it); today.minusDays(1) -> stringResource(DineR.string.dine_day_yesterday, it); else -> it }
}

/** 前一天、后一天，点中间挑日期；不能看今天以后 */
@Composable
internal fun DayNav(day: LocalDate, today: LocalDate, onDay: (LocalDate) -> Unit) {
    var pick by remember { mutableStateOf(false) }
    PosCard(padding = CardPadding.List) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DayArrow("back", stringResource(DineR.string.dine_nav_prev), true) { onDay(day.minusDays(1)) }
            PosText(dayLabel(day, today), TextRole.Body, Modifier.weight(1f).heightIn(min = 48.dp).clickable { pick = true }.padding(vertical = 12.dp), align = TextAlign.Center)
            DayArrow("chev", stringResource(DineR.string.dine_nav_next), day < today) { onDay(day.plusDays(1)) }
        }
    }
    if (pick) PosDatePickerDialog(day, { onDay(minOf(it, today)) }) { pick = false }
}

@Composable
private fun DayArrow(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) =
    PosIconButton(icon, onClick, Modifier.semantics { contentDescription = label }, enabled = enabled)
