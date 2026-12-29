package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.offers
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.sync.SyncQueue
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.feature.dine.DineRepository
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.sale.R as SaleR
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import org.koin.compose.getKoin
import org.koin.compose.koinInject

/** 管理里的帐务入口：看得到订单的人才有；同步每个人都能看 */
@Composable
fun BooksMenu(onOpen: (BooksAt) -> Unit) {
    val koin = getKoin(); val see = rememberSlot(CommonActions.ViewOrders).shown; val day = koinInject<DineRepository>().caps.dayClose
    if (see) {
        if (day) PosListItem(stringResource(DineR.string.dine_day_title), icon = "receipt", onClick = { onOpen(BooksAt.Day) })
        PosListItem(stringResource(DineR.string.dine_report_title), icon = "list", onClick = { onOpen(BooksAt.Report) })
        if (canSeeGifts()) PosListItem(stringResource(DineR.string.dine_gift_log), icon = "heart", onClick = { onOpen(BooksAt.Gifts) })
    }
    val left = remember(koin) { koin.getOrNull<SyncQueue>()?.summary }?.collectAsState()?.value?.outstanding ?: 0
    PosListItem(stringResource(SaleR.string.sl_sync_title), icon = "upload", onClick = { onOpen(BooksAt.Sync) }, trailing = { if (left > 0) PosTag("$left", tone = Tone.Warn) })
}

/** 看得到贈菜紀錄：要能看订单 */
@Composable
internal fun canSeeGifts(): Boolean = koinInject<DineRepository>().caps.gift && rememberAccess().offers(CommonActions.ViewOrders)
