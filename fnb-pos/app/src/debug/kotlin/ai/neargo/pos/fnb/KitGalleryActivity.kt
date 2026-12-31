package ai.neargo.pos.fnb

import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosTheme
import ai.neargo.pos.fnb.ui.kit.gallery.KitGallery
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier

/**
 * 组件页的入口，只在调试包里（正式包没有这个类，清单里也没有登记）。应用里还没有入口，用 adb 打开：
 * `adb shell am start -n ai.neargo.pos.fnb/ai.neargo.pos.fnb.KitGalleryActivity`（示范包斜线前面的包名多一段 `.demo`）。
 * 不登入、不连后端，摆的都是写死的假资料。
 */
class KitGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PosTheme { Box(Modifier.fillMaxSize().background(Pos.colors.bg).safeDrawingPadding()) { KitGallery() } } }
    }
}
