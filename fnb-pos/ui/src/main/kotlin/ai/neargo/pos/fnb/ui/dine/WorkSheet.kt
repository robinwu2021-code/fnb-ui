package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.catalog.CatalogActions
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineNotices
import ai.neargo.pos.feature.dine.DineRealtime
import ai.neargo.pos.feature.dine.NoticeRules
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 「更多工作」里的一行 */
private class Work(val title: Int, val icon: String, val n: Int = 0, val go: () -> Unit)

/** 桌台页右上角：待上菜以外、不是对某一张桌做的事都从这里进去；有没处理的写几件 */
@Composable
internal fun WorkButton(nav: DineNav, b: DineBoard) {
    var open by rememberSaveable { mutableStateOf(false) }
    val rows = works(nav, b); val n = rows.sumOf { it.n }; val word = stringResource(R.string.fnb_dine_work)
    PosButton(if (n > 0) "$word $n" else word, { open = true }, kind = ButtonKind.Secondary, size = PosSize.S, icon = "list")
    if (open) PosSheet({ open = false }, title = word) {
        PosCard(padding = CardPadding.List) {
            rows.forEachIndexed { i, w ->
                PosListItem(stringResource(w.title), icon = w.icon, divider = i < rows.lastIndex, onClick = { open = false; w.go() }, trailing = { TrailingValue(if (w.n > 0) "${w.n}" else "", chevron = true) })
            }
        }
    }
}

@Composable
private fun works(nav: DineNav, b: DineBoard): List<Work> {
    val day by koinInject<DineNotices>().day.collectAsState(); val store = koinInject<DineRealtime>().store(); val soldOut = rememberAccess().offers(CatalogActions.EditGoods)
    val all = canSeeAllUsage()
    return buildList {
        add(Work(R.string.fnb_dine_notices, "bell", NoticeRules.rows(day?.takeIf { it.storeNo == store }?.items.orEmpty()).size) { nav.go(DineStep.Notices) })
        add(Work(R.string.fnb_dine_returns, "refund", b.returns.size) { nav.go(DineStep.Returns) })
        add(Work(R.string.fnb_dine_queue, "clock") { nav.go(DineStep.Queue) })
        if (soldOut) add(Work(R.string.fnb_dine_soldout_page, "tag") { nav.go(DineStep.SoldOut) })
        if (all) add(Work(R.string.fnb_dine_usage, "grid") { nav.usage(null) })
    }
}
