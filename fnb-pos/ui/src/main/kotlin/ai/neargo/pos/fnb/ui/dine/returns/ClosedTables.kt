package ai.neargo.pos.fnb.ui.dine.returns

import ai.neargo.pos.feature.dine.TableUsageRepository
import java.time.Duration
import java.time.Instant
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.feature.dine.ClosedTablesRepository
import ai.neargo.pos.fnb.ui.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 今天已结帐的桌单坐哪几张桌：退菜的清单只写「已結帳的桌」，靠它写出桌号。[key] 变了重读；读不到就照旧写 */
@Composable
internal fun rememberClosedTables(key: Any?): ClosedTables {
    val source = koinInject<ClosedTablesRepository>(); val usage = koinInject<TableUsageRepository>()
    val tables by produceState(emptyMap<String, List<String>>(), source, usage, key) { value = closedTables(source, usage) }
    return ClosedTables(tables)
}

/** 桌单上的桌号清台后就没了，清过的从桌台使用纪录找；换过桌的以最后坐的那桌为准 */
internal suspend fun closedTables(source: ClosedTablesRepository, usage: TableUsageRepository, now: Instant = Instant.now()): Map<String, List<String>> {
    val out = mutableMapOf<String, List<String>>()
    val since = now.minus(Duration.ofHours(LOOK_BACK_HOURS))
    var page = 1; var seen = 0
    do {
        val p = (usage.page(null, since, null, page) as? AppResult.Ok)?.value ?: break
        // 新的在前：同一张单先看到的就是最后坐的那桌
        p.items.forEach { u -> val no = u.source; val t = u.table; if (no != null && t != null && !u.prepaid && u.reason != "MOVED") out.merge(no, listOf(t)) { a, b -> (a + b).distinct() } }
        seen += p.items.size
    } while (p.items.isNotEmpty() && seen < p.total && ++page <= MAX_PAGES)
    (source.closed() as? AppResult.Ok)?.value?.forEach { (no, t) -> if (t.isNotEmpty()) out[no] = t }
    return out
}

/** 清单看今天和凌晨的前一个营业日 */
private const val LOOK_BACK_HOURS = 36L
private const val MAX_PAGES = 5

internal class ClosedTables(private val tables: Map<String, List<String>>) {
    /** 「A3 號桌」；不知道是哪桌时 null */
    @Composable
    fun name(checkNo: String?): String? = tables[checkNo]?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.fnb_dine_ord_table_name, it.joinToString("、")) }
}
