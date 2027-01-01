package ai.neargo.pos.fnb.ui.kit.biz

import ai.neargo.pos.fnb.ui.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DineWordsTest {
    @Test fun `桌卡的字都认得 金额原样`() {
        assertEquals(R.string.fnb_dine_tile_seats to listOf("4"), dineMatch("4 人桌"))
        assertEquals(R.string.fnb_dine_tile_people_min to listOf("2", "35"), dineMatch("2 人 · 35 分"))
        assertEquals(R.string.fnb_dine_tile_people to listOf("6"), dineMatch("6 人"))
        assertEquals(R.string.fnb_dine_tile_reserved to listOf("18:30"), dineMatch("預訂 18:30"))
        assertEquals(R.string.fnb_dine_tile_joined to listOf("A3"), dineMatch("拼 A3 號桌"))
        assertEquals(R.string.fnb_dine_tile_settled to emptyList<String>(), dineMatch("已付清"))
        assertEquals("拼桌不能当成一般的桌号", R.string.fnb_dine_ord_table_name to listOf("A3"), dineMatch("A3 號桌"))
        assertEquals(R.string.fnb_dine_tile_takeout to listOf("MTV1"), dineMatch("外帶 MTV1"))
        assertNull(dineMatch("NT\$460"))
    }

    @Test fun `没分出品站的几种说法都认得`() {
        assertEquals("BeefNoodle, Tea", noStation("BeefNoodle, Tea 還沒分配出品站，沒有送廚。請先到出品站設定分配"))
        assertEquals("牛肉面", noStation("牛肉面 还没分配出品站，没有送厨。请先在出品站设置里分配，再送单。"))
        assertEquals("牛肉麵", noStation("牛肉麵 has no kitchen station. The order was not sent. Assign a station first, then send again."))
        assertNull(noStation("牛肉麵 現在點不了：已沽清或停售"))
    }
}
