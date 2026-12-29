package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.feature.sale.PayMethod

/** 平板的收款方式。不能用的也列着，写原因；没有刷卡终端时不列「掃顧客付款碼」，见 [PadPay.methods] */
enum class PadMethod(val pay: PayMethod, val need: PosAction) {
    Cash(PayMethod.Cash, CommonActions.CollectCash),
    /** 扫顾客手机上的付款码 */
    Scan(PayMethod.CustomerQr, CommonActions.CollectElectronic),
    /** 平板显示收款码，顾客自己扫 */
    Show(PayMethod.StoreQr, CommonActions.CollectElectronic),
    Card(PayMethod.Card, CommonActions.CollectElectronic),
}

/**
 * 这台能收什么，由应用决定。
 * [scan] 扫顾客付款码：脚手架正式接口只走刷卡终端，没有终端就不显示。[card] 刷卡还没定。
 */
class PadPay(val scan: Boolean = false, val card: Boolean = false) {
    val methods get() = PadMethod.entries.filter { it != PadMethod.Scan || scan }
}

/** 本人有没有开班。[Unknown] 没装班次、或问不到 */
enum class ShiftState { Loading, Open, None, Unknown }

/** 为什么不能用这个方式 */
enum class MethodBlock { Offline, NoPermission, NoShift, NoCard, Checking }

/** 挡住的原因，先说最根本的；null＝可以用 */
fun PadMethod.blockedBy(pay: PadPay, online: Boolean, allowed: Boolean, shift: ShiftState): MethodBlock? = when {
    this == PadMethod.Card && !pay.card -> MethodBlock.NoCard
    !allowed -> MethodBlock.NoPermission
    !online -> MethodBlock.Offline
    this == PadMethod.Cash && shift == ShiftState.None -> MethodBlock.NoShift
    this == PadMethod.Cash && shift == ShiftState.Loading -> MethodBlock.Checking
    else -> null
}
