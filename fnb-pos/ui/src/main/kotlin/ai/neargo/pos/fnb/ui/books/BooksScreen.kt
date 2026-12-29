package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.ui.allowPage
import ai.neargo.pos.feature.dine.l
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.LocalDate

/** 管理里的帐务几页 */
enum class BooksAt { Day, Report, Gifts, Sync }

/** 现在看哪一页、哪一天；去处理完再回来还在同一天 */
@Stable
class BooksNav(at: BooksAt = BooksAt.Day) {
    var at by mutableStateOf(at); private set
    /** 日结先看几天前的，0 今天、1 昨天 */
    var ago by mutableIntStateOf(1); private set
    /** 赠菜纪录先看哪一天，null 今天 */
    var gifts by mutableStateOf<LocalDate?>(null); private set
    /** 从日报点进来的，返回到日报 */
    var fromReport by mutableStateOf(false); private set

    fun open(to: BooksAt) { at = to; ago = 1; gifts = null; fromReport = false }
    fun closeDay(days: Int) { open(BooksAt.Day); ago = days; fromReport = true }
    fun giftsOf(day: LocalDate) { open(BooksAt.Gifts); gifts = day; fromReport = true }

    companion object {
        val Saver = listSaver<BooksNav, String?>({ listOf(it.at.name, it.ago.toString(), it.gifts?.toString(), it.fromReport.toString()) }) { l ->
            BooksNav(BooksAt.valueOf(l[0]!!)).also { n -> n.ago = l[1]!!.toInt(); n.gifts = l[2]?.let(LocalDate::parse); n.fromReport = l[3].toBoolean() }
        }
    }
}

@Composable
fun rememberBooksNav(): BooksNav = rememberSaveable(saver = BooksNav.Saver) { BooksNav() }

/** 帐务：餐饮日结、日报、赠菜纪录、离线与待同步 */
@Composable
fun BooksScreen(nav: BooksNav, going: DayGoing, onBack: () -> Unit) {
    val back = { if (nav.fromReport) nav.open(BooksAt.Report) else onBack() }
    BackHandler(onBack = back)
    if (nav.at == BooksAt.Sync) return SyncScreen(back)
    if (!allowPage(CommonActions.ViewOrders)) return
    when (nav.at) {
        BooksAt.Day -> DineDayScreen(going, back, nav.ago)
        BooksAt.Report -> DineReportScreen(back, nav::closeDay, if (canSeeGifts()) nav::giftsOf else null)
        BooksAt.Gifts -> GiftLogScreen(nav.gifts, back)
        BooksAt.Sync -> Unit
    }
}
