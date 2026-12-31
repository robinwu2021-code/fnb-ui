package ai.neargo.pos.fnb.ui.dine.check

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.feature.dine.BillDiscount
import ai.neargo.pos.feature.dine.Deal
import ai.neargo.pos.feature.dine.DealController
import ai.neargo.pos.feature.dine.DineApprove
import ai.neargo.pos.feature.dine.DineQuote
import ai.neargo.pos.feature.dine.FeeRows
import androidx.compose.runtime.Composable
import ai.neargo.pos.fnb.ui.kit.biz.DealCard as bizDealCard
import ai.neargo.pos.fnb.ui.kit.biz.DealSheets as bizDealSheets
import ai.neargo.pos.fnb.ui.kit.biz.rememberDeals as bizRememberDeals

/*
 * 临时：优惠件挪到 kit/biz 了。先付点菜（dine/menu/PrepaidMenu.kt）还照旧名字引用这三个，那个包这一轮归点餐改版的会话、这边不能改，
 * 所以原来的名字先留一份转过去。PrepaidMenu 的三行 import 换成 ai.neargo.pos.fnb.ui.kit.biz 之后，删掉这个文件。
 */

@Composable
internal fun rememberDeals(
    what: String, notify: (String) -> Unit, approve: DineApprove,
): ((suspend (Deal) -> AppResult<DineQuote>) -> DealController)? = bizRememberDeals(what, notify, approve)

@Composable
internal fun DealCard(
    c: DealController, on: Boolean, working: Boolean, settled: List<BillDiscount>? = null, canCancel: Boolean = false,
    unpriced: Boolean = false, withMember: Boolean = true, onOpen: () -> Unit = c::open,
) = bizDealCard(c, on, working, settled, canCancel, unpriced, withMember, onOpen)

@Composable
internal fun DealSheets(
    c: DealController, takeout: Boolean, fees: @Composable (DineQuote) -> FeeRows,
    prepaid: Boolean = false, withMember: Boolean = true, onAgree: () -> Unit,
) = bizDealSheets(c, takeout, fees, prepaid, withMember, onAgree)
