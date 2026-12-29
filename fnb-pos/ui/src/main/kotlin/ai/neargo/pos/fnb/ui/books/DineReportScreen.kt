package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.feature.dine.DAY_CLOSE_REACH
import ai.neargo.pos.feature.dine.DayCloseRepository
import ai.neargo.pos.feature.dine.DayReport
import ai.neargo.pos.feature.dine.DineReportController
import ai.neargo.pos.feature.dine.Load
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.ReportPage
import ai.neargo.pos.feature.dine.ReportRules
import ai.neargo.pos.feature.dine.ready
import ai.neargo.pos.feature.shift.net
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.dine.DayNav
import ai.neargo.pos.fnb.ui.dine.DinePage
import ai.neargo.pos.fnb.ui.dine.ReloadOnResume
import ai.neargo.pos.fnb.ui.dine.denied
import ai.neargo.pos.fnb.ui.dine.rememberOnline
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject

/** C12 餐飲日報：一天一份，只看不改；数字和日結同一份。[onClose] 去日結处理，[onGifts] 看那一天送了什么 */
@Composable
fun DineReportScreen(onBack: () -> Unit, onClose: (Int) -> Unit, onGifts: ((LocalDate) -> Unit)?) {
    val repo = koinInject<DayCloseRepository>(); val online = rememberOnline()
    val c = rememberController { DineReportController(repo, it) }
    if (online) ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val day by c.day.collectAsState(); val cal by c.calendar.collectAsState(); val cur by c.currency.collectAsState()
    val p = load.ready; val r = p?.let { it.reports.getOrNull(cur) ?: it.reports.first() }; val money = { v: Long -> repo.money(v, r?.currency ?: repo.currency) }
    val empty = p != null && r != null && ReportRules.signed(r) != true && p.reports.all(ReportRules::empty)
    BooksPage(stringResource(DineR.string.dine_report_title), onBack, load, { c.reload() }, BooksWords(DineR.string.dine_report_offline, DineR.string.dine_report_denied), day, cal?.today, c::day,
        side = { if (p != null && r != null && !empty) ReportMoney(p, r, money) }) {
        if (p == null || r == null) return@BooksPage
        if (p.reports.size > 1) SegmentedControl(p.reports.map { currencyWord(it.currency) }, p.reports.indexOf(r), c::pick)
        if (empty) EmptyState(stringResource(DineR.string.dine_report_empty), icon = "receipt") else ReportBody(p, r, money, repo.caps.dayClose, onClose, onGifts)
    }
}

/** 日报、赠菜纪录共用：换日期、没网、不能看 */
internal class BooksWords(val offline: Int, val denied: Int)

@Composable
internal fun BooksPage(title: String, onBack: () -> Unit, load: Load<*>, retry: () -> Unit, words: BooksWords, day: LocalDate?, today: LocalDate?, onDay: (LocalDate) -> Unit, side: @Composable ColumnScope.() -> Unit, main: @Composable ColumnScope.() -> Unit) {
    val online = rememberOnline(); val denied = load.denied(); val shown = online && !denied
    DinePage(title, onBack, if (shown) load else Load.Ready(Unit), retry, side = { if (shown) side() }, buttons = {}) {
        if (!online) return@DinePage EmptyState(stringResource(words.offline), icon = "wifix")
        if (denied) return@DinePage PosNotice(stringResource(words.denied), icon = "lock")
        if (day != null && today != null) DayNav(day, today, onDay)
        main()
    }
}

@Composable
private fun ReportMoney(p: ReportPage, r: DayReport, money: (Long) -> String) {
    val signed = ReportRules.signed(r)
    PosCard {
        KeyValue(stringResource(DineR.string.dine_day_sheet_net), money(r.net), big = true, num = true)
        DayMoney(r, money, stringResource(DineR.string.dine_report_owed))
    }
    if (r.late != 0L) PosCard {
        KeyValue(stringResource(DineR.string.dine_day_late), money(r.late), num = true)
        PosText(stringResource(DineR.string.dine_report_late_note), TextRole.Caption)
    }
    if (p.today) PosNotice(stringResource(DineR.string.dine_report_live), icon = "clock", tone = Tone.Warn)
    else if (signed == false) PosNotice(stringResource(DineR.string.dine_report_open), icon = "clock", tone = Tone.Warn)
}

@Composable
private fun ReportBody(p: ReportPage, r: DayReport, money: (Long) -> String, canClose: Boolean, onClose: (Int) -> Unit, onGifts: ((LocalDate) -> Unit)?) {
    GroupTitle(stringResource(DineR.string.dine_report_orders))
    PosCard {
        KeyValue(stringResource(DineR.string.dine_report_sent), stringResource(DineR.string.dine_report_times, r.orders), num = true)
        ReportRules.quantities(r).takeIf { it.isNotEmpty() }?.let { q -> KeyValue(stringResource(DineR.string.dine_report_dishes), q.map { (u, n) -> quantity(u, n) }.joinToString("、"), num = true) }
        KeyValue(stringResource(DineR.string.dine_report_returns), stringResource(DineR.string.dine_report_slips, r.returns), num = true)
        // 次数、份数不分币别，免得两边各看一次加起来
        if (p.reports.size > 1) PosText(stringResource(DineR.string.dine_report_all_currencies), TextRole.Caption)
    }
    r.gifts?.let { g ->
        val line = stringResource(DineR.string.dine_report_gift_line, g.count, money(g.minor)); val go = onGifts?.takeIf { g.count > 0 }
        PosCard(padding = CardPadding.List) { PosListItem(stringResource(DineR.string.dine_report_gifts), divider = false, onClick = go?.let { { it(p.date) } }, trailing = { TrailingValue(line, chevron = go != null) }) }
    }
    if (ReportRules.signed(r) == true) {
        GroupTitle(stringResource(DineR.string.dine_day_close))
        PosCard {
            KeyValue(stringResource(DineR.string.dine_report_time), r.closing?.signed?.get(r.currency).orEmpty(), num = true)
            r.closing?.by?.get(r.currency)?.let { KeyValue(stringResource(DineR.string.dine_report_by), it.ifEmpty { stringResource(DineR.string.dine_record_no_name) }) }
        }
        PosText(stringResource(DineR.string.dine_day_final), TextRole.Caption)
    } else if (r.issues.isNotEmpty() && canClose) {
        val go = !p.today && p.ago <= DAY_CLOSE_REACH
        PosCard(padding = CardPadding.List) {
            PosListItem(stringResource(DineR.string.dine_report_left, r.issues.size), divider = false, onClick = if (go) ({ onClose(p.ago.toInt()) }) else null,
                subtitle = stringResource(when { go -> DineR.string.dine_report_go; p.today -> DineR.string.dine_report_later; else -> R.string.fnb_day_elsewhere }))
        }
    }
}

@Composable
private fun quantity(unit: String, n: BigDecimal): String {
    val v = n.stripTrailingZeros().toPlainString()
    return if (unit == "EA") stringResource(DineR.string.dine_report_portions, v) else if (unit == "UNKNOWN") v else "$v $unit"
}
