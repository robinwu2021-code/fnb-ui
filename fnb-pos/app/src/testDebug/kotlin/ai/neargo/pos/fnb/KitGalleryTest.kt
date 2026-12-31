package ai.neargo.pos.fnb

import ai.neargo.pos.fnb.ui.kit.gallery.kitGalleryScreens
import android.app.Application
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 组件页（只在调试包）：每一屏都打得开，并存成图 `kit-…`。以后改了 kit 的组件，截图比对会指出是哪一屏的哪种样子变了。
 * 不起应用的接线：组件页只摆写死的假资料，用不到登入和后端。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "zh-rTW-w1280dp-h800dp-land-xhdpi")
class KitGalleryTest {
    @get:Rule val ui = createAndroidComposeRule<KitGalleryActivity>()

    @Test fun `每一屏都打得开 存成图`() {
        kitGalleryScreens.forEach { s ->
            // 分组、屏名排在最上面一行，画面里再出现同样的字也是它们在前
            ui.onAllNodesWithText(s.group).onFirst().performClick()
            ui.onAllNodesWithText(s.name).onFirst().performScrollTo().performClick()
            ui.shot("kit-${s.id}")
        }
    }

    @Test fun `每一屏的图名不重复 分组里的屏名也不重复`() {
        val all = kitGalleryScreens
        assertTrue("组件页一屏都没有", all.isNotEmpty())
        assertEquals("图名重复了", all.size, all.map { it.id }.toSet().size)
        assertEquals("同一组里屏名重复了", all.size, all.map { it.group to it.name }.toSet().size)
    }
}
