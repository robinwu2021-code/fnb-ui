package ai.neargo.pos.fnb.ui.shift

import org.junit.Assert.assertEquals
import org.junit.Test

/** 键盘打张数 */
class TypedPiecesTest {
    private fun type(start: Int, vararg keys: String): Int {
        var fresh = true
        return keys.fold(start) { n, k -> ShiftDesk.typed(n, k, fresh).also { fresh = false } }
    }

    @Test fun `刚选中时第一个数字重打`() = assertEquals(12, type(5, "1", "2"))
    @Test fun `退格和清除`() { assertEquals(1, type(5, "1", "2", "⌫")); assertEquals(0, type(5, "1", "C")) }
    @Test fun `刚选中就退格是改旧的`() = assertEquals(1, type(12, "⌫"))
    @Test fun `太多张不再接`() = assertEquals(9999, type(0, "9", "9", "9", "9", "9"))
}
