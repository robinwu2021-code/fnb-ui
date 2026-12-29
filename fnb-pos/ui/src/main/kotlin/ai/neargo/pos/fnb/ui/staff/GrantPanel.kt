package ai.neargo.pos.fnb.ui.staff

import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.theme.PosShapes
import ai.neargo.pos.feature.auth.perm.GateOverlay
import ai.neargo.pos.feature.auth.perm.PermissionGateController
import ai.neargo.pos.feature.auth.perm.PermissionGateHost
import ai.neargo.pos.feature.auth.perm.rememberPermissionGate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** 有权限限制的操作都从这里走：`LocalGate.current.guard(动作) { 做 }`，要授权时会自己弹出面板 */
val LocalGate = staticCompositionLocalOf<PermissionGateController> { error("GrantPanelHost missing") }

/** 店长授权在手持上是整页，平板上放进置中的面板；后面的画面留着但点不到 */
@Composable
fun GrantPanelHost(gate: PermissionGateController = rememberPermissionGate(), content: @Composable () -> Unit) {
    val toast = LocalToastState.current
    val overlay by gate.overlay.collectAsState()
    val host = @Composable { PermissionGateHost(gate) { toast?.show(it) } }
    CompositionLocalProvider(LocalGate provides gate) {
        Box(Modifier.fillMaxSize()) {
            content()
            if (overlay is GateOverlay.Authorize) Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).pointerInput(Unit) { detectTapGestures { } }.safeDrawingPadding().imePadding(),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.padding(16.dp).sizeIn(maxWidth = 480.dp, maxHeight = 720.dp).clip(PosShapes.card)) { host() } } else host()
        }
    }
}
