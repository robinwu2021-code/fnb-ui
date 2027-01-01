package ai.neargo.pos.fnb.ui.dine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 点不了的菜、阿拉伯文的左右：几种语言的说法都要对 */
class EmptyWordsTest {
    private val langs = listOf("values", "values-en", "values-ar", "values-b+zh+Hans")
    private fun words(dir: String) = File("src/main/res/$dir/dine_strings.xml").readText()
    private fun word(dir: String, key: String) = Regex("name=\"$key\">(.*?)</string>").find(words(dir))!!.groupValues[1]

    @Test fun `不能点的菜不说是外带的关系`() {
        val takeaway = listOf("外帶", "外带", "takeaway", "سفري")
        langs.forEach { d -> assertFalse(d, takeaway.any { it in word(d, "fnb_dine_barred") }) }
    }

    @Test fun `阿拉伯文左右是反的，不叫人看左边`() = assertTrue(Regex("اليسار|اليمين").find(words("values-ar")) == null)
}
