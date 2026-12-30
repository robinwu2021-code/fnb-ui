package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.WhyField
import ai.neargo.pos.fnb.ui.kit.WhyOther
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType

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
        WhyField(DineR.string.dine_deal_why, OffReason.entries, d.why, { it.label }, c::why,
            WhyOther(d.other, DineR.string.dine_deal_why_hint, c::other).takeIf { d.why == OffReason.Other }, DineR.string.dine_deal_why_missing.takeIf { d.missing })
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
