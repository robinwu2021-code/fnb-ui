package ai.neargo.pos.fnb.ui.dine.records

import ai.neargo.pos.core.common.Load
import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosChipRow
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RecordOf
import ai.neargo.pos.feature.dine.TableUsage
import ai.neargo.pos.feature.dine.TableUsageController
import ai.neargo.pos.feature.dine.UsageList
import ai.neargo.pos.feature.dine.UsageMove
import ai.neargo.pos.feature.dine.UsageRules
import ai.neargo.pos.feature.dine.UsageUi
import ai.neargo.pos.feature.dine.d
import ai.neargo.pos.feature.dine.l
import ai.neargo.pos.core.common.value
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.DayNav
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.MoreButton
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.dayLabel
import ai.neargo.pos.fnb.ui.kit.denied
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.combine

/** 桌台使用紀錄：[only] 只看这张桌，null＝全店按营业日看。点一笔右边看几点坐、几点走、换到哪 */
@Composable
internal fun UsageScreen(only: String?, onBack: () -> Unit, onLog: (RecordKey) -> Unit) {
    val notify = rememberNotify()
    val c = rememberController(only ?: "") { TableUsageController(get(), it, notify, only) }
    val online = rememberOnline()
    if (online) ReloadOnResume(only) { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState()
    val s = load.value; val open = ui.open
    val hint = @Composable { SideHint(R.string.fnb_dine_usage_hint, "clock") }
    val side = @Composable { if (open != null && s != null) SidePane({ }) { UsageDetail(open, s.calendar.zone, onLog) } else hint() }
    val all = stringResource(DineR.string.dine_usage_title)
    val title = if (only != null) stringResource(DineR.string.dine_usage_title_table, only) else all
    ListDetailPage(
        PageHead(title, onBack), load, { c.reload() }, bar = { if (only == null) UsageFilter(c, ui) }, stop = usageStop(online, load),
        side = side.takeIf { open != null }, empty = hint,
    ) { if (s != null) UsageList(c, s, ui, only, busy) }
}

/** 没网、不能看的时候整页只写这一句；看得了回 null */
@Composable
private fun usageStop(online: Boolean, load: Load<*>): (@Composable ColumnScope.() -> Unit)? = when {
    !online -> ({ EmptyState(stringResource(DineR.string.dine_usage_offline), icon = "wifix") })
    load.denied() -> ({ PosNotice(stringResource(DineR.string.dine_usage_denied), icon = "lock") })
    else -> null
}

@Composable
private fun UsageFilter(c: TableUsageController, ui: UsageUi) {
    val cal by c.calendar.collectAsState(); val day = ui.day ?: return; val today = cal?.today ?: return
    DayNav(day, today, c::day)
    if (ui.tables.isEmpty()) return
    val all = listOf<String?>(null) + ui.tables
    PosChipRow(all.map { it ?: stringResource(DineR.string.dine_usage_all) }, all.indexOf(ui.table).coerceAtLeast(0), { c.table(all[it]) })
}

@Composable
private fun UsageList(c: TableUsageController, s: UsageList, ui: UsageUi, only: String?, busy: Boolean) {
    if (s.items.isEmpty()) return EmptyState(stringResource(if (only != null) DineR.string.dine_usage_empty_table else DineR.string.dine_usage_empty), icon = "grid")
    val zone = s.calendar.zone; val today = s.calendar.today
    if (only == null) UsageCard(s.items, ui.day ?: today, zone, true, c::open)
    else s.items.groupBy { it.start.atZone(zone).toLocalDate() }.forEach { (d, l) ->
        GroupTitle(dayLabel(d, today))
        UsageCard(l, d, zone, false, c::open)
    }
    if (s.more) MoreButton(busy, c::more)
}

@Composable
private fun UsageCard(items: List<TableUsage>, day: LocalDate, zone: ZoneId, showTable: Boolean, onOpen: (TableUsage) -> Unit) = ListCard(items) { u, divider ->
    val using = u.end == null; val time = UsageRules.span(u, day, zone) + if (using) stringResource(DineR.string.dine_usage_now) else ""
    val sat = span(UsageRules.minutes(u, Instant.now()))
    val sub = listOfNotNull(
        time.takeIf { showTable }, stringResource(if (u.prepaid) DineR.string.dine_usage_prepaid else DineR.string.dine_usage_postpaid), u.guests(),
        if (using) stringResource(DineR.string.dine_usage_so_far, sat) else sat, u.from?.let { u.cameFrom(it) }, u.to?.let { u.wentTo(it) },
    ).joinToString(" · ")
    PosListItem(if (showTable) tableNames(listOf(u.table)) else time, subtitle = sub, subtitleMaxLines = 3, divider = divider, onClick = { onOpen(u) }, trailing = {
        TrailingTags(listOf(if (using) TagSpec(stringResource(DineR.string.dine_usage_using), Tone.Ok) else TagSpec(reasonShort(u))))
    })
}

@Composable
private fun TableUsage.guests(): String? = people?.let { stringResource(DineR.string.dine_usage_people, it) } ?: seats?.let { stringResource(DineR.string.dine_usage_seats, it) }

@Composable
private fun TableUsage.cameFrom(m: UsageMove): String = moved(m, DineR.string.dine_usage_from)

@Composable
private fun TableUsage.wentTo(m: UsageMove): String = moved(m, DineR.string.dine_usage_to)

@Composable
private fun TableUsage.moved(m: UsageMove, word: Int): String {
    val o = UsageRules.others(this, m)
    return if (o.isEmpty()) stringResource(DineR.string.dine_record_combine) else stringResource(if (m.combine) DineR.string.dine_usage_with else word, tableNames(o))
}

@Composable
private fun UsageDetail(u: TableUsage, zone: ZoneId, onLog: (RecordKey) -> Unit) {
    PosCard {
        PosText(tableNames(listOf(u.table)), TextRole.RowTitle)
        KeyValue(stringResource(DineR.string.dine_usage_pay), stringResource(if (u.prepaid) DineR.string.dine_usage_prepaid_long else DineR.string.dine_usage_postpaid_long))
        u.people?.let { KeyValue(stringResource(DineR.string.dine_usage_guests), stringResource(DineR.string.dine_usage_people, it), num = true) }
        u.seats?.let { KeyValue(stringResource(DineR.string.dine_usage_seat), stringResource(DineR.string.dine_usage_seats, it), num = true) }
        KeyValue(stringResource(DineR.string.dine_usage_start), UsageRules.time(u.start, zone), num = true)
        KeyValue(stringResource(DineR.string.dine_usage_end), u.end?.let { UsageRules.time(it, zone) } ?: stringResource(DineR.string.dine_usage_still), num = true)
        KeyValue(stringResource(if (u.end == null) DineR.string.dine_usage_sat_so_far else DineR.string.dine_usage_sat), span(UsageRules.minutes(u, Instant.now())), num = true)
        if (u.end != null) KeyValue(stringResource(DineR.string.dine_usage_why), reasonShort(u))
        u.from?.let { KeyValue(u.cameFrom(it), it.by(zone)) }
        u.to?.let { KeyValue(u.wentTo(it), it.by(zone)) }
    }
    val no = u.source ?: return
    if (canSeeRecords()) PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(DineR.string.dine_record_title), icon = "list", divider = false, onClick = { onLog(RecordKey(if (u.prepaid) RecordOf.Prepaid else RecordOf.Check, no, u.table.orEmpty())) })
    }
}

/** 谁换的；以前的纪录可能不知道是谁 */
@Composable
private fun UsageMove.by(zone: ZoneId): String = listOfNotNull(at?.let { UsageRules.time(it, zone) }, by?.ifEmpty { stringResource(DineR.string.dine_record_no_name) }).joinToString(" · ")
