package ai.neargo.pos.fnb.ui.kit

import androidx.compose.ui.semantics.contentDescription
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDatePickerDialog
import ai.neargo.pos.core.designsystem.components.PosIconButton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.feature.dine.DayCloseRules
import ai.neargo.pos.feature.dine.R as DineR
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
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
