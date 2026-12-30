package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.*

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource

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
