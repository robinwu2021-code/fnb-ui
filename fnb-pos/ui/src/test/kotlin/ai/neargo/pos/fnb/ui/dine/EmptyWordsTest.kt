package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.fnb.ui.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** 没有东西可列时，说清楚是没找到还是本来就没有 */
class EmptyWordsTest {
    @Test fun `有搜寻字才说找不到`() {
        assertEquals(R.string.fnb_dine_no_match, noDishWord("牛"))
        assertEquals(R.string.fnb_dine_menu_empty, noDishWord(" "))
    }

    @Test fun `一张桌都没建和筛选没结果是两句话`() {
        assertEquals(R.string.fnb_dine_floor_empty, noTableWord(built = 0))
        assertEquals(R.string.fnb_dine_no_table, noTableWord(built = 3))
    }
}
