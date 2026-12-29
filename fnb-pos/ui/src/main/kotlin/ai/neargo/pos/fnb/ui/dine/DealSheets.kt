package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SearchField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.components.TrailingSwitch
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.ui.OnScan
import ai.neargo.pos.core.ui.SettleBenefitSource
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ai.neargo.pos.core.common.AppResult
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 写进授权纪录的动作名，给店长看，固定繁体 */
private const val OFF_LABEL = "整單折扣"

/** F21、F23 建折扣控制器用；没开（[DineCaps.checkDeal]）回 null。[what] 写进授权纪录（「5 號桌」） */
@Composable
internal fun rememberDeals(what: String, notify: (String) -> Unit, approve: DineApprove): ((suspend (Deal) -> AppResult<DineQuote>) -> DealController)? {
    if (!koinInject<DineRepository>().caps.checkDeal) return null
    val scope = rememberCoroutineScope()
    val koin = getKoin()
    val memory = koinInject<DineCheckMemory>()
    val online by rememberUpdatedState(rememberOnline())
    val canOff by rememberUpdatedState(rememberAccess().allows(DineActions.Discount))
    val ask by rememberUpdatedState(approve)
    val res = LocalContext.current.resources
    return remember(what) {
        { quote -> DealController(scope, notify, { notify(it.of(res)) }, { online }, koin.getOrNull<SettleBenefitSource>(), quote, { canOff }, { detail, bind, ok -> ask(DineActions.Discount, OFF_LABEL, detail, bind, ok) }, what, memory.deals) }
    }
}

/** 送掉的不算在菜钱里，另写一行 */
@Composable
internal fun GiftedRow(gift: Money) { if (!gift.isZero) KeyValue(stringResource(DineR.string.dine_gift_bill), gift.format()) }

@Composable
private fun offText(m: ManualOff): String =
    if (m.kind == OffKind.Amount) stringResource(DineR.string.dine_deal_off_amount, Money(m.value.toLong()).format()) else percentText(m.value)

@Composable
private fun percentText(v: Int) = stringResource(DineR.string.dine_deal_off_percent, "${if (v % 10 == 0) v / 10 else v}", "${100 - v}")

@Composable
private fun rowText(d: BillDiscount, manual: ManualOff?): String = when (d.kind) {
    DEAL_ACTIVITY -> stringResource(DineR.string.dine_deal_row_activity, d.name)
    DEAL_COUPON -> stringResource(DineR.string.dine_deal_row_coupon, d.name)
    DEAL_MANUAL -> stringResource(DineR.string.dine_deal_row_off, d.name) + if (manual?.kind == OffKind.Percent) "（${offText(manual)}）" else ""
    else -> d.name
}

@Composable
internal fun DiscountRows(list: List<BillDiscount>, manual: ManualOff? = null) =
    list.forEach { KeyValue(rowText(it, manual), minus(it.amount), valueColor = Pos.colors.ok, num = true) }

/** 整桌的服务费、茶位费：试算只给合计，照门店设定拆得开才分两行 */
@Composable
internal fun tableFees(b: DineBoard, o: TableOrder, q: DineQuote): FeeRows {
    val service = DineRules.serviceFee(b.settings, q.goods); val tea = DineRules.teaFee(b.settings, o)
    return if (service + tea != q.fee) listOf(stringResource(DineR.string.dine_deal_fees) to q.fee)
    else listOf(stringResource(DineR.string.dine_deal_service, "${b.settings.serviceRate}") to service, stringResource(DineR.string.dine_deal_tea, "${o.people}") to tea)
}

/** 菜钱、各项优惠、费用、应收，全部用试算的 */
@Composable
internal fun DealRows(q: DineQuote, manual: ManualOff?, fees: FeeRows, dueLabel: String = stringResource(DineR.string.dine_deal_due)) {
    KeyValue(stringResource(DineR.string.dine_deal_goods), q.goods.format())
    GiftedRow(q.gift)
    DiscountRows(q.discounts, manual)
    fees.filter { !it.second.isZero }.forEach { (name, amount) -> KeyValue(name, amount.format()) }
    KeyValue(dueLabel, q.due.format(), big = true, topBorder = true)
}

/** 帐单上的「會員與優惠」一行。[settled] 正在收款：列出用了什么、不能改；[canCancel] 还能取消结帐才说怎么改 */
@Composable
internal fun DealCard(c: DealController, on: Boolean, working: Boolean, settled: List<BillDiscount>? = null, canCancel: Boolean = false,
    /** 先付点菜：还没照现在的菜试算过 */ unpriced: Boolean = false,
    /** 可以带会员、用券 */ withMember: Boolean = true, onOpen: () -> Unit = c::open) {
    val ui by c.ui.collectAsState()
    val d = ui.deal
    val pick = stringResource(if (withMember) DineR.string.dine_deal_pick else DineR.string.dine_deal_pick_basic)
    val text = when {
        settled != null -> {
            val used = settled.map { rowText(it, null) }.joinToString("、").ifEmpty { stringResource(DineR.string.dine_deal_none) }
            if (canCancel) stringResource(DineR.string.dine_deal_locked, used) else used
        }
        !on -> stringResource(DineR.string.dine_deal_offline)
        unpriced -> listOfNotNull(d.member?.title, d.coupon?.title, d.manual?.let { offText(it) }, if (d.activityMode == "AUTO") stringResource(DineR.string.dine_deal_prepaid_auto) else null)
            .joinToString(" · ").ifEmpty { pick }
        else -> listOfNotNull(d.member?.title, ui.quote?.discounts?.filter { it.kind == DEAL_ACTIVITY }?.joinToString("、") { it.name }?.ifEmpty { null }, d.coupon?.title, d.manual?.let { offText(it) })
            .joinToString(" · ").ifEmpty { pick }
    }
    PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(DineR.string.dine_deal_title), icon = "tag", subtitle = text, divider = false, enabled = on && settled == null && !working, onClick = onOpen,
            trailing = { TrailingValue(if (ui.busy && settled == null) stringResource(DineR.string.dine_deal_loading) else "", chevron = settled == null) })
    }
    if (settled == null && on && (!unpriced || ui.memberRefused)) ui.failed?.let {
        if (ui.memberRefused) PosNotice(it, tone = Tone.Bad, actionText = stringResource(ai.neargo.pos.core.text.R.string.sb_without_member), onAction = c::clearMember)
        else PosNotice(it, tone = Tone.Bad, actionText = stringResource(DineR.string.dine_deal_retry), onAction = c::retry)
    }
}

/** 三张抽屉：会员与优惠、整单折扣、确认应收。[fees] 照试算列费用；[onAgree] 确认结帐 */
@Composable
internal fun DealSheets(c: DealController, takeout: Boolean, fees: @Composable (DineQuote) -> FeeRows,
    /** 先付点菜：按下去是下单 */ prepaid: Boolean = false, /** 可以带会员、用券 */ withMember: Boolean = true, onAgree: () -> Unit) {
    val ui by c.ui.collectAsState()
    when (ui.sheet ?: return) {
        DealSheet.Benefits -> BenefitsSheet(c, ui, if (prepaid) DineR.string.dine_deal_prepaid_note else if (takeout) DineR.string.dine_deal_note_takeout else DineR.string.dine_deal_note_table, withMember)
        DealSheet.Discount -> DiscountSheet(c, ui, prepaid)
        DealSheet.Trial -> TrialSheet(c, ui, fees, prepaid, onAgree)
    }
}

@Composable
private fun BenefitsSheet(c: DealController, ui: DealUi, @StringRes note: Int, withMember: Boolean) = PosSheet(c::close, title = stringResource(DineR.string.dine_deal_title), titleAction = stringResource(DineR.string.dine_deal_close)) {
    if (withMember && ui.deal.member == null) OnScan(exclusive = true) { c.find(it) }
    SheetScroll {
        if (withMember) DealMember(c, ui)
        DealActivities(c, ui)
        GroupTitle(stringResource(if (withMember) DineR.string.dine_deal_coupon_or_off else DineR.string.dine_deal_off))
        PosCard(padding = CardPadding.List) { if (withMember) DealCoupons(c, ui); DealOffRow(c, ui) }
    }
    PosText(stringResource(note), TextRole.Caption)
    PosButton(ui.quote?.let { stringResource(DineR.string.dine_deal_done, it.due.format()) } ?: stringResource(DineR.string.dine_deal_done_plain), c::close, Modifier.fillMaxWidth(), loading = ui.busy)
}

@Composable
private fun DealMember(c: DealController, ui: DealUi) {
    val m = ui.deal.member
    GroupTitle(stringResource(DineR.string.dine_deal_member))
    if (m == null) {
        SearchField(ui.keyword, c::keyword, hint = stringResource(DineR.string.dine_deal_member_hint), actionText = stringResource(DineR.string.dine_deal_member_find), onAction = { c.find() })
        ui.memberError?.let { PosNotice(it, tone = Tone.Warn) }
    } else PosCard(padding = CardPadding.List) {
        PosListItem(m.title, subtitle = m.summary.ifBlank { null }, icon = "user", divider = false, enabled = !ui.busy, onClick = c::clearMember, trailing = { TrailingValue(stringResource(DineR.string.dine_deal_remove)) })
    }
}

/** 用上了的（含刚拿掉的）可以开关；自动没带的也能点，用不上时说原因 */
@Composable
private fun DealActivities(c: DealController, ui: DealUi) {
    val d = ui.deal; val idle = ui.running.filter { r -> d.seen.none { it.no == r.no } }
    GroupTitle(stringResource(DineR.string.dine_deal_activity))
    if (d.seen.isEmpty() && idle.isEmpty()) return PosText(stringResource(DineR.string.dine_deal_activity_none), TextRole.Caption)
    val auto = if (d.activityMode == "AUTO") stringResource(DineR.string.dine_deal_activity_auto) else ""
    val rows = d.seen.map { Triple(it, auto, it.no !in d.dropped) } + idle.map { Triple(it, stringResource(DineR.string.dine_deal_activity_below), false) }
    PosCard(padding = CardPadding.List) {
        rows.forEachIndexed { i, (a, why, on) ->
            PosListItem(a.title, subtitle = listOf(a.summary, why).filter { it.isNotBlank() }.joinToString(" · "), divider = i < rows.lastIndex, enabled = !ui.busy, onClick = { c.activity(a.no) }, trailing = { TrailingSwitch(on) })
        }
    }
}

@Composable
private fun DealCoupons(c: DealController, ui: DealUi) {
    val d = ui.deal; val m = d.member; val coupons = ui.coupons; val error = ui.couponError
    val why = when {
        d.manual != null -> DineR.string.dine_deal_coupon_has_off
        m == null -> DineR.string.dine_deal_coupon_need_member
        error != null -> return PosNotice(error, tone = Tone.Bad, actionText = stringResource(DineR.string.dine_deal_retry), onAction = { c.loadCoupons(m.no) })
        coupons == null -> DineR.string.dine_deal_loading
        coupons.isEmpty() -> DineR.string.dine_deal_coupon_none
        else -> null
    }
    if (why != null) return PosListItem(stringResource(DineR.string.dine_deal_coupon), subtitle = stringResource(why), icon = "tag", enabled = false)
    coupons.orEmpty().forEach { x -> PosListItem(x.title, subtitle = x.summary.ifBlank { null }, icon = "tag", enabled = !ui.busy, onClick = { c.coupon(x) }, trailing = { TrailingCheck(d.coupon?.no == x.no) }) }
}

@Composable
private fun DealOffRow(c: DealController, ui: DealUi) {
    val d = ui.deal; val off = d.manual; val free = !ui.busy
    PosListItem(stringResource(DineR.string.dine_deal_off), icon = "cash", divider = false, enabled = free && d.coupon == null, onClick = c::openOff,
        subtitle = if (d.coupon != null) stringResource(DineR.string.dine_deal_off_has_coupon) else if (off == null) stringResource(DineR.string.dine_deal_off_sub) else stringResource(DineR.string.dine_deal_off_line, offText(off), off.reason),
        trailing = {
            if (off == null) TrailingValue("", chevron = d.coupon == null)
            else PosText(stringResource(DineR.string.dine_deal_remove), TextRole.Caption, tone = TextTone.Bad, modifier = Modifier.clickable(enabled = free, onClick = c::removeOff).padding(horizontal = 6.dp, vertical = 12.dp))
        })
}

@Composable
private fun DiscountSheet(c: DealController, ui: DealUi, prepaid: Boolean) = PosSheet(c::close, title = stringResource(DineR.string.dine_deal_off), titleAction = stringResource(DineR.string.dine_deal_back), onTitleAction = c::back) {
    val d = ui.draft; val percent = d.kind == OffKind.Percent
    SegmentedControl(listOf(stringResource(DineR.string.dine_deal_kind_amount), stringResource(DineR.string.dine_deal_kind_percent)), if (percent) 1 else 0, { c.offKind(if (it == 1) OffKind.Percent else OffKind.Amount) })
    SheetScroll {
        val error = d.error?.of(LocalContext.current.resources)
        if (percent) {
            ChipFlow { listOf(95, 90, 85, 80, 70).forEach { v -> SmallChip(percentText(v), d.value == "$v") { c.offValue("$v") } } }
            PosTextField(d.value, c::offValue, label = stringResource(DineR.string.dine_deal_percent), hint = stringResource(DineR.string.dine_deal_percent_hint), keyboard = KeyboardType.Number, error = error,
                suffix = { PosText("%", TextRole.Caption) })
        } else PosTextField(d.value, c::offValue, label = stringResource(DineR.string.dine_deal_amount), hint = "0", prefix = "NT$", keyboard = KeyboardType.Number, error = error)
        GroupTitle(stringResource(DineR.string.dine_deal_why))
        ChipFlow { OffReason.entries.forEach { r -> SmallChip(stringResource(r.label), d.why == r) { c.why(r) } } }
        val missing = if (d.missing) stringResource(DineR.string.dine_deal_why_missing) else null
        if (d.why == OffReason.Other) PosTextField(d.other, c::other, hint = stringResource(DineR.string.dine_deal_why_hint), error = missing)
        else missing?.let { PosNotice(it, tone = Tone.Bad) }
        d.preview?.let { q ->
            PosCard {
                KeyValue(stringResource(DineR.string.dine_deal_off_got), minus(Money(q.discounts.filter { it.kind == DEAL_MANUAL }.sumOf { it.amount.yuan })), valueColor = Pos.colors.ok, num = true)
                KeyValue(stringResource(DineR.string.dine_deal_due), q.due.format(), big = true)
            }
        }
        if (!rememberAccess().allows(DineActions.Discount)) PosNotice(stringResource(if (prepaid) DineR.string.dine_deal_prepaid_manager else DineR.string.dine_deal_off_need_manager), tone = Tone.Warn, icon = "lock")
    }
    PosButton(stringResource(DineR.string.dine_deal_apply), c::applyOff, Modifier.fillMaxWidth(), loading = ui.busy)
}

@Composable
private fun TrialSheet(c: DealController, ui: DealUi, fees: @Composable (DineQuote) -> FeeRows, prepaid: Boolean, onAgree: () -> Unit) {
    val q = ui.quote ?: return
    PosSheet(c::close, title = stringResource(if (ui.old != null) DineR.string.dine_deal_trial_changed else DineR.string.dine_deal_trial), titleAction = stringResource(DineR.string.dine_deal_close)) {
        ui.old?.let { PosNotice(stringResource(if (prepaid) DineR.string.dine_deal_prepaid_changed else DineR.string.dine_deal_trial_changed_note, it.format(), q.due.format()), tone = Tone.Warn, icon = "info") }
        PosCard { DealRows(q, ui.deal.manual, fees(q)) }
        val need = c.needsGrant
        if (need) PosNotice(stringResource(if (ui.granted) DineR.string.dine_deal_grant_ok else if (ui.expired) DineR.string.dine_deal_grant_expired else DineR.string.dine_deal_grant_ask), tone = Tone.Warn, icon = "lock")
        PosButton(stringResource(if (need && !ui.granted) DineR.string.dine_deal_go_manager else if (prepaid) DineR.string.dine_deal_prepaid_go else DineR.string.dine_deal_go, q.due.format()), onAgree, Modifier.fillMaxWidth(), loading = ui.busy)
    }
}
