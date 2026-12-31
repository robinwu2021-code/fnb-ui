package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.fnb.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 没有东西可列时，说清楚是没找到还是本来就没有 */
class EmptyWordsTest {
    private val langs = listOf("values", "values-en", "values-ar", "values-b+zh+Hans")
    private fun words(dir: String) = File("src/main/res/$dir/dine_strings.xml").readText()
    private fun word(dir: String, key: String) = Regex("name=\"$key\">(.*?)</string>").find(words(dir))!!.groupValues[1]

    @Test fun `有搜寻字才说找不到`() {
        assertEquals(R.string.fnb_dine_no_match, noDishWord("牛"))
        assertEquals(R.string.fnb_dine_menu_empty, noDishWord(" "))
    }

    @Test fun `一张桌都没建和筛选没结果是两句话`() {
        assertEquals(R.string.fnb_dine_floor_empty, noTableWord(built = 0))
        assertEquals(R.string.fnb_dine_no_table, noTableWord(built = 3))
    }

    @Test fun `不能点的菜不说是外带的关系`() {
        val takeaway = listOf("外帶", "外带", "takeaway", "سفري")
        langs.forEach { d -> assertFalse(d, takeaway.any { it in word(d, "fnb_dine_counter_only") }) }
    }

    @Test fun `阿拉伯文左右是反的，不叫人看左边`() = assertTrue(Regex("اليسار|اليمين").find(words("values-ar")) == null)
}
