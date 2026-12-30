package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SearchField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.components.TrailingSwitch
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.ui.OnScan
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun BenefitsSheet(c: DealController, ui: DealUi, @StringRes note: Int, withMember: Boolean) = PosSheet(c::close, title = stringResource(DineR.string.dine_deal_title), titleAction = stringResource(DineR.string.dine_deal_close)) {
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
    ListCard(rows) { (a, why, on), divider ->
        PosListItem(a.title, subtitle = listOf(a.summary, why).filter { it.isNotBlank() }.joinToString(" · "), divider = divider, enabled = !ui.busy, onClick = { c.activity(a.no) }, trailing = { TrailingSwitch(on) })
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
