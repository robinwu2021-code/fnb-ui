package ai.neargo.pos.fnb.ui.order

import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingAmount
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.AmountSize
import ai.neargo.pos.core.ui.BigAmount
import ai.neargo.pos.core.ui.DocumentNumberRow
import ai.neargo.pos.feature.dine.l
import ai.neargo.pos.feature.orders.RefundLegView
import ai.neargo.pos.feature.orders.StoreRefundState
import ai.neargo.pos.feature.orders.cashToReturn
import ai.neargo.pos.feature.orders.payWord
import ai.neargo.pos.feature.orders.refundHowRes
import ai.neargo.pos.feature.orders.refundReasonRes
import ai.neargo.pos.feature.printer.icon
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.ListCard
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

/** 退款事实卡上的一行。[no] 是单号：缩写着写，点一下看全号；[num] 用数字的字体 */
internal class RefundFact(val label: String, val text: String, val no: Boolean = false, val num: Boolean = false)

/**
 * 退款事实卡：退完、查进度、接着退，这三页左边都是这一张。[amount] 给了就先写退多少（红色的负数），
 * 下面一行一件事，照 [facts] 的先后排，null 的不画。三页要写哪几件、谁先谁后本来就不一样，由各页自己列。
 */
@Composable
internal fun RefundFacts(amount: Money? = null, facts: List<RefundFact?>) = PosCard {
    amount?.let { BigAmount(-it, size = AmountSize.M, rolling = false, color = Pos.colors.bad) }
    facts.filterNotNull().forEach { f -> if (f.no) DocumentNumberRow(f.label, f.text) else KeyValue(f.label, f.text, num = f.num) }
}

/** 各笔退款：每一笔现在到哪；要从钱箱拿钱的合计写在最下面 */
@Composable
internal fun RefundLegs(legs: List<RefundLegView>, justSent: Boolean) {
    GroupTitle(stringResource(PosR.string.rf_legs))
    ListCard(legs) { l, divider ->
        PosListItem(payWord(l.name), subtitle = l.state, subtitleMaxLines = 4, icon = l.kind?.icon ?: "refund", divider = divider, trailing = { TrailingAmount(l.amount.format()) })
    }
    val cash = legs.cashToReturn()
    if (justSent && !cash.isZero) PosNotice(stringResource(PosR.string.rf_take_cash, cash.format()), tone = Tone.Warn, icon = "cash")
    // 这版平板不刷卡，刷卡那一笔要拿到有刷卡机的机器退
    if (legs.any { it.needsTerminal }) PosNotice(stringResource(R.string.fnb_dine_ord_terminal), tone = Tone.Warn, icon = "card")
}
