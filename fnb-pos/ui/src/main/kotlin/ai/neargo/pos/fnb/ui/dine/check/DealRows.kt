package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.core.ui.rememberOnline
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.designsystem.components.KeyValue
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.ui.SettleBenefitSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
internal fun offText(m: ManualOff): String =
    if (m.kind == OffKind.Amount) stringResource(DineR.string.dine_deal_off_amount, Money(m.value.toLong()).format()) else percentText(m.value)

@Composable
internal fun percentText(v: Int) = stringResource(DineR.string.dine_deal_off_percent, "${if (v % 10 == 0) v / 10 else v}", "${100 - v}")

@Composable
internal fun rowText(d: BillDiscount, manual: ManualOff?): String = when (d.kind) {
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
