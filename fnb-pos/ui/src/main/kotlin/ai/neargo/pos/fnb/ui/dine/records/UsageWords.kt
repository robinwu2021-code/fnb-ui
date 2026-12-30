package ai.neargo.pos.fnb.ui.dine.records

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.TableUsage
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.flow.combine
import org.koin.compose.koinInject

@Composable
internal fun span(min: Long): String = when {
    min < 60 -> stringResource(DineR.string.dine_usage_min, min.toInt())
    min % 60 == 0L -> stringResource(DineR.string.dine_usage_hour, (min / 60).toInt())
    else -> stringResource(DineR.string.dine_usage_hour_min, (min / 60).toInt(), (min % 60).toInt())
}

@Composable
internal fun tableNames(l: List<String?>): String {
    val gone = stringResource(DineR.string.dine_usage_gone)
    return l.map { it?.let { t -> stringResource(DineR.string.dine_record_title_table_only, t) } ?: gone }.joinToString("、")
}

/** 这张桌怎么空出来的 */
@Composable
internal fun reasonShort(u: TableUsage): String = when (u.reason) {
    "CLEARED" -> stringResource(DineR.string.dine_usage_cleared)
    "MOVED" -> stringResource(when (u.to?.combine) { true -> DineR.string.dine_record_combine; false -> DineR.string.dine_record_transfer; null -> DineR.string.dine_usage_moved })
    "RELEASED" -> stringResource(DineR.string.dine_usage_released)
    "EXPIRED" -> stringResource(DineR.string.dine_usage_expired)
    "COMPENSATED" -> stringResource(if (u.prepaid) DineR.string.dine_usage_unpaid else DineR.string.dine_usage_not_opened)
    else -> u.reason ?: stringResource(DineR.string.dine_usage_ended)
}

/** 能不能看操作纪录：门店开了、有看订单的权限 */
@Composable
internal fun canSeeRecords(): Boolean = koinInject<DineRepository>().caps.tableRecord && rememberAccess().offers(CommonActions.ViewOrders)

/** 一张桌的使用纪录 */
@Composable
internal fun canSeeUsage(): Boolean = koinInject<DineRepository>().caps.tableUsage && rememberAccess().offers(CommonActions.ViewOrders)

/** 全店的使用纪录只给店长 */
@Composable
internal fun canSeeAllUsage(): Boolean = canSeeUsage() && rememberAccess().allows(DineActions.StoreRules)
