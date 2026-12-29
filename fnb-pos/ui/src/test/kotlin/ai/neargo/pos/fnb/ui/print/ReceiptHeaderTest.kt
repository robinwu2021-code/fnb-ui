package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.ActionRegistry
import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.access.CommonActions
import ai.neargo.pos.core.access.PrintActions
import ai.neargo.pos.core.access.TabActions
import ai.neargo.pos.core.access.WorkActions
import ai.neargo.pos.feature.sale.SaleActions
import ai.neargo.pos.core.printing.ReceiptLayout
import ai.neargo.pos.core.access.ShiftActions
import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptHeaderTest {
    private fun apply(l: ReceiptLayout, last: String? = null) = ReceiptHeader.apply(l, "西門店", last)

    @Test fun `示范店名和假统编换掉`() = apply(ReceiptLayout.DEMO).run { assertEquals("西門店", header); assertEquals("", taxId) }
    @Test fun `没填过的用店名`() = assertEquals("西門店", apply(ReceiptLayout()).header)
    @Test fun `店家改过的抬头不动`() = assertEquals("晚風小館", apply(ReceiptLayout(header = "晚風小館")).header)
    @Test fun `换店后上次自动填的跟着换`() = assertEquals("西門店", apply(ReceiptLayout(header = "信義店"), last = "信義店").header)
    @Test fun `每家店的抬头页脚统编存了读得回来`() {
        val l = ReceiptLayout(header = "晚風|小館", footer = "謝謝\n再會", taxId = "87654321", showBarcode = false)
        val back = ReceiptHeader.Kept.read(ReceiptHeader.Kept.of(l, "西門店").line())
        assertEquals(l, back.on(ReceiptLayout(showBarcode = false))); assertEquals("西門店", back.auto)
        assertEquals("没来过的店是空的", ReceiptHeader.Kept(), ReceiptHeader.Kept.read(null))
    }
    @Test fun `真的统编不动`() = assertEquals("87654321", apply(ReceiptLayout(taxId = "87654321")).taxId)
    @Test fun `全角的位址换回半角`() = assertEquals("192.168.1.60:9100", lanAddress("１９２。168．1.60：9100"))
    @Test fun `权限登记没有重复`() { ActionRegistry(listOf(CommonActions, AdminActions, WorkActions, TabActions, PrintActions, SaleActions, ShiftActions, PadActions)) }
}
