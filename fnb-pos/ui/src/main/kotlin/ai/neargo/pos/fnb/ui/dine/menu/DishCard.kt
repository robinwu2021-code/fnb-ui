package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.core.designsystem.components.CountBadge
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.posClickable
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosShapes
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 菜单一格：首字色块、菜名、价钱、还剩几份；已点的加框和份数。服务端没有菜的照片，先用首字 */
@Composable
internal fun DishCard(d: Dish, picked: Int, takeoutBars: Boolean, onClick: () -> Unit) {
    val free = !d.soldOut && !d.counterOnly
    val hue = (d.id.hashCode() and 0x7fffffff) % 360f
    Column(
        Modifier.fillMaxWidth().alpha(if (free) 1f else .5f).clip(PosShapes.card).background(Pos.colors.surface)
            .border(if (picked > 0) 2.dp else 1.dp, if (picked > 0) Pos.colors.ink else Pos.colors.hair, PosShapes.card).posClickable(enabled = free, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp).background(Pos.colors.tileBg(hue)), contentAlignment = Alignment.Center) {
            PosText(d.name.take(1), TextRole.AmountM)
            if (picked > 0) CountBadge(picked, Modifier.align(Alignment.TopEnd).padding(6.dp), color = Pos.colors.ink)
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PosText(d.name, TextRole.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PosText(dishSub(d, takeoutBars), TextRole.Caption, tone = if (d.soldOut) TextTone.Bad else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PosText(if (d.sku.isNotEmpty()) stringResource(R.string.fnb_dine_from, d.fromPrice.format()) else d.price.format(), TextRole.Num)
            }
        }
    }
}

@Composable
private fun dishSub(d: Dish, takeoutBars: Boolean): String = when {
    d.soldOut -> stringResource(R.string.fnb_dine_soldout)
    d.counterOnly -> stringResource(if (takeoutBars) R.string.fnb_dine_counter_only else R.string.fnb_dine_barred)
    d.left != null -> stringResource(R.string.fnb_dine_left_n, d.left ?: 0)
    d.hasOptions -> stringResource(R.string.fnb_dine_has_options)
    else -> d.desc.orEmpty().ifBlank { d.category }
}
