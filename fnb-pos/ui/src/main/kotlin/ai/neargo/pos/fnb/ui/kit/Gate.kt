package ai.neargo.pos.fnb.ui.kit

import ai.neargo.pos.feature.auth.perm.PermissionGateController
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 有权限限制的操作都从这里走：`LocalGate.current.guard(动作) { 做 }`，要授权时会自己弹出面板。
 * 面板本身在 `staff/GrantPanel.kt` 的 `GrantPanelHost`，由它把闸门放进来；各页只认这个名字。
 */
val LocalGate = staticCompositionLocalOf<PermissionGateController> { error("GrantPanelHost missing") }
