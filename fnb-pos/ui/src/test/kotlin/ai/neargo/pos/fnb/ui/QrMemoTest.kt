package ai.neargo.pos.fnb.ui

import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.sale.StoreQr
import ai.neargo.pos.fnb.ui.sale.QrMemo
import ai.neargo.pos.fnb.ui.sale.ShownQr
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QrMemoTest {
    private var disk: String? = null
    private fun memo() = QrMemo({ disk }, { disk = it }, { 1_000 })

    @Test fun `重开后还没结果的和收到了还没看的都在`() = runBlocking {
        memo().run { shown(StoreQr("P1", "", 0, "S1"), Money(350)); shown(StoreQr("P2", "", 0, "S1"), Money(200)); paid(left.value.first()) }
        val again = memo().also { it.load() }.left.value
        assertEquals(setOf("P2" to false, "P1" to true), again.map { it.payOrderNo to it.paid }.toSet())
        memo().run { settled("P1"); settled("P2"); assertTrue(left.value.isEmpty()) }
    }

    @Test fun `旧存档四栏也读得回来`() = assertEquals(ShownQr("P1", "S1", 350, 9), ShownQr.of("P1|S1|350|9"))
}
