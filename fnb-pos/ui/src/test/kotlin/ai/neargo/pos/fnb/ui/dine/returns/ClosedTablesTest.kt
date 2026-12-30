package ai.neargo.pos.fnb.ui.dine.returns

import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.feature.dine.ClosedTablesRepository
import ai.neargo.pos.feature.dine.DayCalendar
import ai.neargo.pos.feature.dine.TableUsage
import ai.neargo.pos.feature.dine.TableUsageRepository
import ai.neargo.pos.feature.dine.UsagePage
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** 退菜清单上的桌号：清台后桌单上没有桌号了，要从使用纪录补 */
class ClosedTablesTest {
    private val now = Instant.parse("2026-12-29T02:00:00Z")
    private fun use(no: String, table: String?, reason: String? = "CLEARED", prepaid: Boolean = false) = TableUsage("$table|$no", table, prepaid, no, 2, 4, now, null, reason)
    private fun closed(m: Map<String, List<String>>) = object : ClosedTablesRepository { override suspend fun closed() = AppResult.Ok(m) }
    private class Uses(private val pages: List<List<TableUsage>>) : TableUsageRepository {
        val asked = mutableListOf<Int>()
        override suspend fun calendar() = AppResult.Ok(DayCalendar(LocalDate.of(2026, 12, 29), 240))
        override suspend fun tables() = emptyList<String>()
        override suspend fun page(table: String?, from: Instant?, to: Instant?, page: Int): AppResult<UsagePage> {
            asked += page; return AppResult.Ok(UsagePage(pages.getOrElse(page - 1) { emptyList() }, pages.sumOf { it.size }.toLong()))
        }
    }

    @Test fun `清过台的从使用纪录补 换走的那桌不算 拼的两桌都写`() = runBlocking {
        val uses = Uses(listOf(listOf(use("CK1", "A5"), use("CK1", "A3", "MOVED")), listOf(use("CK2", "B1"), use("CK2", "B2"), use("P1", "A9", prepaid = true), use("CK3", null))))
        assertEquals(mapOf("CK1" to listOf("A5"), "CK2" to listOf("B1", "B2")), closedTables(closed(mapOf("CK1" to emptyList())), uses, now))
        assertEquals(listOf(1, 2), uses.asked)
    }

    @Test fun `还没清台的以桌单为准`() = runBlocking {
        assertEquals(mapOf("CK1" to listOf("A7")), closedTables(closed(mapOf("CK1" to listOf("A7"))), Uses(listOf(listOf(use("CK1", "A5")))), now))
    }
}
