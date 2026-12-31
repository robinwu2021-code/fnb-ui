package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.feature.dine.GiftDay
import ai.neargo.pos.feature.dine.GiftLogController
import ai.neargo.pos.feature.dine.GiftLogRepository
import ai.neargo.pos.feature.dine.GiftRecord
import ai.neargo.pos.feature.dine.GiftRules
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.printer.agent.where
import ai.neargo.pos.fnb.ui.dine.regroup.GiftDetail
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import java.time.LocalDate
import java.time.ZoneId
import org.koin.compose.koinInject

/** C14 贈菜紀錄：一天送了什么、免掉多少、谁送的，只读；[first] 从日报点进来看那一天 */
@Composable
fun GiftLogScreen(first: LocalDate?, onBack: () -> Unit) {
    val repo = koinInject<GiftLogRepository>()
    val c = rememberController { GiftLogController(repo, it, first) }
    if (rememberOnline()) ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val day by c.day.collectAsState(); val cal by c.calendar.collectAsState(); val open by c.open.collectAsState(); val s = load.value
    val stop = booksStop(load, DineR.string.dine_gift_offline, DineR.string.dine_gift_denied)
    ListDetailPage(
        PageHead(stringResource(DineR.string.dine_gift_log), onBack), load, { c.reload() }, stop = stop,
        side = { if (stop == null && s != null) GiftSide(s, open, repo::money) }, buttons = {},
    ) {
        BooksDay(day, cal?.today, c::day)
        if (s == null) return@ListDetailPage
        if (s.items.isEmpty()) return@ListDetailPage EmptyState(stringResource(DineR.string.dine_gift_empty), icon = "heart")
        ListCard(s.items) { g, divider -> GiftRow(g, s.calendar.zone, repo::money, divider) { c.open(g) } }
    }
}

/** 右边：这一天的合计，点开了哪一笔就接着写那一笔 */
@Composable
private fun GiftSide(s: GiftDay, open: GiftRecord?, money: (Long, String) -> String) {
    if (s.items.isNotEmpty()) GiftTotals(s, money)
    if (open == null) return
    PosCard {
        PosText(open.heading(), TextRole.RowTitle)
        GiftDetail(open, s.calendar.zone, money)
    }
}

@Composable
private fun GiftRecord.dish() = name.ifEmpty { stringResource(DineR.string.dine_gift_dish) }

@Composable
private fun GiftRecord.where(): String? = tables.takeIf { it.isNotEmpty() }?.let { stringResource(DineR.string.dine_record_title_table_only, it.joinToString("、")) }

@Composable
private fun GiftRecord.heading() = listOfNotNull(where(), dish()).joinToString(" · ")

@Composable
private fun GiftTotals(s: GiftDay, one: (Long, String) -> String) = PosCard {
    val live = GiftRules.live(s.items); val money = { m: Map<String, Long> -> m.entries.joinToString("、") { one(it.value, it.key) } }
    KeyValue(stringResource(DineR.string.dine_gift_total), stringResource(DineR.string.dine_gift_count, live.size, GiftRules.qty(live)), num = true)
    if (live.isEmpty()) return@PosCard
    val costs = GiftRules.costs(live); val left = live.count { it.costMinor == null }
    KeyValue(stringResource(DineR.string.dine_gift_waived), money(GiftRules.sums(live)), num = true)
    KeyValue(stringResource(DineR.string.dine_gift_cost), if (costs.isEmpty()) stringResource(DineR.string.dine_gift_cost_none) else money(costs), num = true)
    if (costs.isNotEmpty() && left > 0) PosText(stringResource(DineR.string.dine_gift_cost_left, left), TextRole.Caption)
}

@Composable
private fun GiftRow(g: GiftRecord, zone: ZoneId, money: (Long, String) -> String, divider: Boolean, onOpen: () -> Unit) {
    val undone = g.revoked != null
    PosListItem("${g.dish()} ×${GiftRules.plain(g.qty)}", struck = undone, divider = divider, onClick = onOpen,
        subtitle = listOfNotNull(g.where(), g.at?.let { GiftRules.time(it, zone) }, g.by?.ifEmpty { stringResource(DineR.string.dine_record_no_name) }, g.reason.ifBlank { null }).joinToString(" · "),
        trailing = { if (undone) TrailingTags(listOf(TagSpec(stringResource(DineR.string.dine_gift_revoked)))) else TrailingAmount(money(g.minor, g.currency)) })
}
