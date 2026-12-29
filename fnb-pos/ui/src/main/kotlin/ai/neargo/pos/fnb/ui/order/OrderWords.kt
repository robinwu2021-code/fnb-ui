package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.dine.l
import ai.neargo.pos.feature.orders.RefundLegView
import ai.neargo.pos.feature.orders.StoreRefundState
import ai.neargo.pos.feature.orders.cashToReturn
import ai.neargo.pos.feature.orders.payWord
import ai.neargo.pos.feature.orders.refundHowRes
import ai.neargo.pos.feature.orders.refundReasonRes
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** 退款状态标签；退一部分与全退分开写 */
@Composable
internal fun refundTag(s: StoreRefundState, partial: Boolean) = when (s) {
    StoreRefundState.Failed -> TagSpec(stringResource(PosR.string.word_refund_failed), Tone.Bad)
    StoreRefundState.Terminal -> TagSpec(stringResource(PosR.string.olist_tag_refund_terminal), Tone.Warn)
    StoreRefundState.ToConfirm -> TagSpec(stringResource(PosR.string.olist_tag_refund_confirm), Tone.Warn)
    StoreRefundState.Processing -> TagSpec(stringResource(PosR.string.olist_tag_refunding), Tone.Warn)
    StoreRefundState.Done -> TagSpec(stringResource(if (partial) PosR.string.word_pay_partial_refunded else PosR.string.word_pay_refunded), Tone.Ok)
}

/** 怎么退：资料里存的是繁体短名，显示时才换 */
@Composable
internal fun refundHowWord(how: String): String = refundHowRes(how)?.let { stringResource(it) } ?: how

/** 退款原因：选项存繁体（送后端、印在退款单上） */
@Composable
internal fun refundReason(reason: String): String = refundReasonRes(reason)?.let { stringResource(it) } ?: reason

/** 各笔退款：每一笔现在到哪；要从钱箱拿钱的合计写在最下面 */
@Composable
internal fun RefundLegs(legs: List<RefundLegView>, justSent: Boolean) {
    GroupTitle(stringResource(PosR.string.rf_legs))
    PosCard(padding = CardPadding.List) {
        legs.forEachIndexed { i, l ->
            PosListItem(payWord(l.name), subtitle = l.state, subtitleMaxLines = 4, icon = l.kind?.icon ?: "refund", divider = i < legs.lastIndex, trailing = { TrailingAmount(l.amount.format()) })
        }
    }
    val cash = legs.cashToReturn()
    if (justSent && !cash.isZero) PosNotice(stringResource(PosR.string.rf_take_cash, cash.format()), tone = Tone.Warn, icon = "cash")
    // 这版平板不刷卡，刷卡那一笔要拿到有刷卡机的机器退
    if (legs.any { it.needsTerminal }) PosNotice(stringResource(R.string.fnb_dine_ord_terminal), tone = Tone.Warn, icon = "card")
}
