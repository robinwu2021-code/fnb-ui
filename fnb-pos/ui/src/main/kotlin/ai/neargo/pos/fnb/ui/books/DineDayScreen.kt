package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DayCloseController
import ai.neargo.pos.feature.dine.DayCloseRepository
import ai.neargo.pos.feature.dine.DayCloseRules
import ai.neargo.pos.feature.dine.DayCloseUi
import ai.neargo.pos.feature.dine.DayGo
import ai.neargo.pos.feature.dine.DayIssue
import ai.neargo.pos.feature.dine.DayPage
import ai.neargo.pos.feature.dine.DayReport
import ai.neargo.pos.feature.dine.DaySheet
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineCaps
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.core.common.value
import ai.neargo.pos.feature.orders.due
import ai.neargo.pos.feature.shift.net
import ai.neargo.pos.fnb.ui.kit.page.ListDetailPage
import ai.neargo.pos.fnb.ui.kit.page.PageHead
import ai.neargo.pos.fnb.ui.kit.rememberNotify
import ai.neargo.pos.fnb.ui.kit.rememberSay
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** 日结页要用的一整组 */
internal class DayScene(val c: DayCloseController, val ui: DayCloseUi, val p: DayPage, val r: DayReport, val money: (Long) -> String, val busy: Boolean, val canSign: Boolean, val caps: DineCaps, val onGo: (DayGo, DayIssue) -> Unit) {
    val done = p.signed(r.currency)
    val open = !p.today && !done
    val issues = p.closes[r.currency]?.blocking ?: r.issues
    fun goOf(i: DayIssue) = DayCloseRules.go(i, caps)
}

/** C10 餐飲日結：先选哪一天，左边把事情处理完、确认没收的，右边看数字、关帐。[ago] 先看几天前的 */
@Composable
fun DineDayScreen(going: DayGoing, onBack: () -> Unit, ago: Int = 1) {
    val repo = koinInject<DayCloseRepository>(); val net = koinInject<NetworkStatus>(); val scope = rememberCoroutineScope(); val notify = rememberNotify(); val say = rememberSay()
    val allowed = rememberAccess().allows(DineActions.CloseDay); val can by rememberUpdatedState(allowed)
    val c = rememberController { DayCloseController(repo, it, notify, say, { net.online.value }, ago) { can } }
    ReloadOnResume { c.reload() }
    val load by c.load.collectAsState(); val ui by c.ui.collectAsState(); val busy by c.busy.collectAsState()
    val p = load.value; val r = if (p == null) null else c.report()
    val s = if (p == null || r == null) null else DayScene(c, ui, p, r, { repo.money(it, r.currency) }, busy, allowed, repo.caps) { g, i ->
        if (g == DayGo.Recheck) c.reload() else scope.launch { going.go(g, i, if (g == DayGo.Table) repo.tableOf(i) else null) }
    }
    ListDetailPage(
        PageHead(stringResource(DineR.string.dine_day_title), onBack), load, { c.reload() },
        side = { if (s != null) DayFacts(s) }, buttons = { if (s != null) DayButtons(s) },
    ) {
        DayHead(c, ui, p, r)
        if (s != null) DayWork(s)
    }
    if (s != null) DayAsk(s)
}

/** 日期跟着读到的营业日走，免得过了午夜标错 */
@Composable
private fun DayHead(c: DayCloseController, ui: DayCloseUi, p: DayPage?, r: DayReport?) {
    val today = p?.calendar?.today
    SegmentedControl(listOf(DineR.string.dine_day_today, DineR.string.dine_day_yesterday, DineR.string.dine_day_before).mapIndexed { i, s ->
        stringResource(s, today?.minusDays(i.toLong())?.let(DayCloseRules::day).orEmpty()).trim()
    }, ui.ago, c::day)
    if (p != null && r != null && p.currencies.size > 1)
        SegmentedControl(p.currencies.map { if (p.signed(it)) stringResource(DineR.string.dine_day_currency_signed, currencyWord(it)) else currencyWord(it) }, p.currencies.indexOf(r.currency), { c.pick(p.currencies[it]) })
}

@Composable
internal fun currencyWord(code: String) = when (code) { "TWD" -> stringResource(DineR.string.dine_day_twd); "USD" -> stringResource(DineR.string.dine_day_usd); else -> code }

@Composable
private fun DayFacts(s: DayScene) {
    val r = s.r; val money = s.money
    PosCard {
        KeyValue(stringResource(DineR.string.dine_day_net, r.orders), money(r.net), big = true, num = true)
        DayMoney(r, money, stringResource(if (s.p.today) DineR.string.dine_day_owed_today else DineR.string.dine_day_owed))
        r.gifts?.takeIf { it.count > 0 }?.let { KeyValue(stringResource(DineR.string.dine_day_gifts, it.count), money(it.minor), num = true) }
        if (r.late != 0L) KeyValue(stringResource(DineR.string.dine_day_late), money(r.late), num = true)
        if (s.caps.dayPos) PosTotal(s)
        DayState(s)
    }
    if (s.done) PosText(stringResource(DineR.string.dine_day_final), TextRole.Caption)
    if (s.done && !s.p.allSigned) PosNotice(stringResource(DineR.string.dine_day_other_left), icon = "info")
}

/** 日結、日報共用的几行金额 */
@Composable
internal fun DayMoney(r: DayReport, money: (Long) -> String, owed: String) {
    KeyValue(stringResource(DineR.string.dine_day_collected), money(r.collected), num = true)
    KeyValue(stringResource(DineR.string.dine_day_refunded), money(-r.refunded), num = true)
    if (r.lateRefunded != 0L) KeyValue(stringResource(DineR.string.dine_day_late_refund), money(-r.lateRefunded), num = true)
    if (r.uncollected != 0L) KeyValue(owed, money(r.uncollected), valueColor = Pos.colors.warn, num = true)
    if (r.writtenOff != 0L) KeyValue(stringResource(DineR.string.dine_day_written_off), money(r.writtenOff), num = true)
}

/** 收银另收的，不算在餐饮里；旧服务端没给就不写 */
@Composable
private fun PosTotal(s: DayScene) {
    val pos = s.r.pos
    if (pos == null) { if (s.r.posFailed) KeyValue(stringResource(DineR.string.dine_day_pos), stringResource(if (s.done) DineR.string.dine_day_pos_unsaved else DineR.string.dine_day_pos_failed)) }
    else if (!pos.none) KeyValue(stringResource(DineR.string.dine_day_pos_n, pos.count), s.money(pos.net), num = true)
}

@Composable
private fun DayState(s: DayScene) {
    val word = stringResource(DineR.string.dine_day_state)
    when {
        s.done -> KeyValue(word, s.p.signature(s.r.currency, stringResource(DineR.string.dine_record_no_name)), tag = TagSpec(stringResource(if (s.p.allSigned) DineR.string.dine_day_state_closed else DineR.string.dine_day_state_signed), Tone.Ok))
        s.p.today -> KeyValue(word, "", tag = TagSpec(stringResource(DineR.string.dine_day_state_today), Tone.Neutral))
        s.p.known(s.r.currency) -> KeyValue(word, "", tag = TagSpec(stringResource(DineR.string.dine_day_state_open), Tone.Warn))
    }
}

@Composable
private fun DayButtons(s: DayScene) {
    if (!s.open) return
    if (s.canSign) PosButton(stringResource(DineR.string.dine_day_close), s.c::ask, Modifier.fillMaxWidth(), enabled = rememberOnline() && !s.busy && s.c.ready())
    else PosNotice(stringResource(DineR.string.dine_day_view_only), icon = "lock")
}

/** 关帐前再看一次；结果不明时只能重新确认 */
@Composable
private fun DayAsk(s: DayScene) {
    val sheet = s.ui.sheet ?: return; val r = s.r; val due = DayCloseRules.due(r); val old = DayCloseRules.older(r)
    PosSheet(s.c::dismiss, title = stringResource(DineR.string.dine_day_sheet, DayCloseRules.day(s.p.date))) {
        if (sheet == DaySheet.Unsure) {
            PosNotice(stringResource(DineR.string.dine_day_unsure), tone = Tone.Warn, icon = "clock")
            PosButton(stringResource(DineR.string.dine_day_recheck), s.c::confirm, Modifier.fillMaxWidth(), loading = s.busy)
            return@PosSheet
        }
        KeyValue(stringResource(DineR.string.dine_day_sheet_net), s.money(r.net), big = true, num = true)
        if (due.isNotEmpty()) KeyValue(stringResource(DineR.string.dine_day_sheet_owed, due.size), s.money(r.uncollected), valueColor = Pos.colors.warn, num = true)
        if (old.isNotEmpty()) KeyValue(stringResource(DineR.string.dine_day_sheet_older, old.size), if (old.all { it.minor != null }) s.money(old.sumOf { it.minor ?: 0 }) else "", num = true)
        PosNotice(stringResource(DineR.string.dine_day_final), icon = "info")
        PosButton(stringResource(DineR.string.dine_day_confirm), s.c::confirm, Modifier.fillMaxWidth(), loading = s.busy)
    }
}
