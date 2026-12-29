package ai.neargo.pos.fnb.ui

import ai.neargo.pos.core.designsystem.wide.WideBreak
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WideBreakTest {
    @Test fun `960 起分两栏`() { assertFalse(WideBreak.isTwoPane(959.dp)); assertTrue(WideBreak.isTwoPane(960.dp)) }
    @Test fun `1190 起侧栏放宽`() { assertEquals(340.dp, WideBreak.sideWidth(1189.dp)); assertEquals(350.dp, WideBreak.sideWidth(1190.dp)) }
}
