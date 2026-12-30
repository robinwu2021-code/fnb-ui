package ai.neargo.pos.fnb.ui.dine.takeout

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*
import ai.neargo.pos.fnb.ui.dine.check.DealCard
import ai.neargo.pos.fnb.ui.dine.check.DealRows
import ai.neargo.pos.fnb.ui.dine.check.DiscountRows
import ai.neargo.pos.fnb.ui.kit.ListCard

import ai.neargo.pos.core.common.value
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

@Composable
private fun billTag(b: PostpaidBill): TagSpec = when {
    b.writtenOff -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_void), Tone.Bad)
    b.unpaid && b.settling -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_settling), Tone.Warn)
    b.step == PostpaidStep.Gone -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_gone), if (b.unpaid) Tone.Bad else Tone.Neutral)
    b.step == PostpaidStep.Ready -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_ready), Tone.Ok)
    else -> TagSpec(stringResource(if (b.step == PostpaidStep.ToPack) DineR.string.dine_postpaid_tag_pack else DineR.string.dine_postpaid_tag_cooking), Tone.Warn)
}

@Composable
internal fun PostpaidInfo(s: PostpaidScene) = PosCard {
    val b = s.b
    // 后付外带都是店员代下的
    val code = rememberPickupCode(b.batchNo, !b.writtenOff && b.step != PostpaidStep.Gone)
    KeyValue(stringResource(DineR.string.dine_postpaid_no), takeoutShortNo(b.batchNo), tag = billTag(b))
    b.partyName?.let { KeyValue(stringResource(DineR.string.dine_postpaid_name), it) }
    code?.let { KeyValue(stringResource(DineR.string.dine_postpaid_code), it, num = true) }
    if (b.at.isNotBlank()) KeyValue(stringResource(DineR.string.dine_postpaid_ordered), b.at)
    KeyValue(stringResource(DineR.string.dine_postpaid_method), stringResource(DineR.string.dine_postpaid_method_later))
    b.release?.let { r ->
        KeyValue(stringResource(DineR.string.dine_postpaid_release_at), listOf(r.at, r.by).filter { it.isNotBlank() }.joinToString(" · "))
        if (r.reason.isNotBlank()) KeyValue(stringResource(DineR.string.dine_postpaid_reason), r.reason)
    }
}

@Composable
internal fun PostpaidLines(s: PostpaidScene) {
    val b = s.b; val lines = b.lines.filter { it.state != LineState.Void }
    if (lines.isNotEmpty()) ListCard(lines) { l, divider ->
        // 只剩打包，菜都做好了
        val tag = if (b.step == PostpaidStep.Gone) null else lineTag(if (b.step == PostpaidStep.ToPack) LineState.Ready else l.state, b.step == PostpaidStep.Ready)
        PosListItem("${l.name} ×${l.qty}", subtitle = l.options.ifBlank { null }, divider = divider,
            trailing = { l.amount?.let { TrailingAmount(it.format(), tags = listOfNotNull(tag)) } ?: tag?.let { TrailingTags(listOf(it)) } })
    }
}

@Composable
internal fun PostpaidMore(s: PostpaidScene) {
    if (s.owe && !s.b.settling && s.manage) PosCard(padding = CardPadding.List) {
        PosListItem(stringResource(DineR.string.dine_postpaid_void), subtitle = stringResource(DineR.string.dine_postpaid_void_sub), icon = "x", divider = false, enabled = s.on && !s.ui.working, onClick = { s.c.open(PostpaidSheet.Void) })
    }
}

@Composable
internal fun PostpaidMoney(s: PostpaidScene) {
    val b = s.b; val got = koinInject<DineCheckout>().postpaidGot(b.batchNo); val deals = s.deals
    if (deals != null && s.owe && s.pay) DealCard(deals, s.on, s.ui.working, b.discounts.takeIf { b.settling }, s.undo)
    val q = s.quote
    if (q != null && deals != null) {
        val manual = deals.ui.collectAsState().value.deal.manual
        return PosCard { DealRows(q, manual, listOf(stringResource(DineR.string.dine_deal_packing) to q.fee), stringResource(DineR.string.dine_deal_owed)) }
    }
    val (label, amount) = when {
        s.owe -> DineR.string.dine_postpaid_owed to b.owed
        got != null && !b.writtenOff -> DineR.string.dine_postpaid_got to got
        // 收了多少只有收款的那台知道；这里写下单时的金额
        else -> DineR.string.dine_postpaid_order_amount to b.total
    }
    amount?.let { PosCard { if (s.owe && b.settling) DiscountRows(b.discounts); KeyValue(stringResource(label), it.format(), big = true) } }
}

@Composable
private fun lineTag(s: LineState, ready: Boolean): TagSpec = when {
    ready || s == LineState.Ready || s == LineState.Served -> TagSpec(stringResource(if (ready) DineR.string.dine_postpaid_tag_ready else DineR.string.dine_postpaid_line_done), Tone.Ok)
    s == LineState.Cooking -> TagSpec(stringResource(DineR.string.dine_postpaid_tag_cooking), Tone.Warn)
    else -> TagSpec(stringResource(DineR.string.dine_postpaid_line_wait))
}
