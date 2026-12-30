package ai.neargo.pos.fnb.ui.dine.takeout

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.PrepaidBill
import ai.neargo.pos.feature.dine.PrepaidStage
import ai.neargo.pos.fnb.ui.dine.DineNav
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.dine.FloorTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 先付单的菜做好后，内用和外带走不同的下一步 */
class PrepaidReadyTest {
    private fun bill(table: String?) = PrepaidBill("B1", PrepaidStage.Paid, 1, "OS1", Money(50), "12:00", true, table, takeout = table == null)

    @Test fun `内用做好了按上菜`() = assertEquals(ReadyStep.Serve, readyStep(bill("A1"), 1))
    @Test fun `外带做好了去打包交餐 不直接上菜`() = assertEquals(ReadyStep.Handover, readyStep(bill(null), 1))
    @Test fun `还没做好时没有下一步`() { assertNull(readyStep(bill("A1"), 0)); assertNull(readyStep(bill(null), 0)) }
    @Test fun `去打包交餐会落在外带清单`() {
        val nav = DineNav(DineStep.Prepaid, batch = "B1").also { it.takeouts() }
        assertEquals(DineStep.Floor to FloorTab.TAKEOUT, nav.step to nav.tab); assertNull(nav.batch)
    }
}
