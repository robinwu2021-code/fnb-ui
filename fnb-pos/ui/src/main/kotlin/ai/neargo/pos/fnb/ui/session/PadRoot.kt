package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.access.AccessControl
import ai.neargo.pos.core.designsystem.components.BrandMark
import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosToastHost
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.rememberToastState
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.hardware.ScanHub
import ai.neargo.pos.core.ui.AccessFrame
import ai.neargo.pos.core.ui.LocalAccess
import ai.neargo.pos.core.ui.LocalScanSource
import ai.neargo.pos.core.ui.LocalSignInAgain
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.login.AuthFrame
import ai.neargo.pos.fnb.ui.login.ForgotPasswordScreen
import ai.neargo.pos.fnb.ui.login.LockedScreen
import ai.neargo.pos.fnb.ui.login.LoginScreen
import ai.neargo.pos.fnb.ui.login.StoreSelectScreen
import ai.neargo.pos.fnb.ui.shell.HomeScreen
import ai.neargo.pos.fnb.ui.staff.GrantPanelHost
import ai.neargo.pos.fnb.ui.staff.StaffSwitchScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject

/** 整个应用的画面：按 [SessionFlow] 现在的那一步显示。[status] 是连线状态，登入前后都看得到 */
@Composable
fun PadRoot(status: @Composable () -> Unit, demo: Boolean = false, flow: SessionFlow = koinInject(), access: AccessControl = koinInject()) {
    LaunchedEffect(flow) { flow.start() }
    val page by flow.page.collectAsState()
    val toast = rememberToastState()
    CompositionLocalProvider(LocalToastState provides toast, LocalAccess provides access, LocalScanSource provides koinInject<ScanHub>()) {
        Box(Modifier.fillMaxSize()) {
            when (val p = page) {
                PadPage.Starting -> Starting()
                is PadPage.Login -> AuthFrame(status) { LoginScreen(p, flow) }
                is PadPage.Locked -> AuthFrame(status) { LockedScreen(p.minutes, flow) }
                PadPage.Forgot -> AuthFrame(status) { ForgotPasswordScreen(flow) }
                is PadPage.Stores -> StoreSelectScreen(p, flow)
                PadPage.Staff -> StaffSwitchScreen(flow, status)
                PadPage.Home -> InStore(access, flow::signOut) { HomeScreen(flow, status) }
            }
            // 示范模式的数字都是假的，每一页都要看得出来
            if (demo) PosTag(stringResource(R.string.fnb_demo), Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(8.dp), tone = Tone.Warn)
            // 不铺满，免得盖住右栏最下面的按钮
            PosToastHost(toast, Modifier.align(Alignment.BottomCenter).widthIn(max = 460.dp))
        }
    }
}

/** 进店之后都包着：只能查看、权限没取到、不能用这家店的提示（带重试或重新登入），和请店长授权的面板 */
@Composable
private fun InStore(access: AccessControl, signOut: () -> Unit, content: @Composable () -> Unit) {
    val now by access.changes.collectAsState()
    CompositionLocalProvider(LocalSignInAgain provides signOut) { GrantPanelHost { AccessFrame(now) { Box(it) { content() } } } }
}

@Composable
private fun Starting() = Box(Modifier.fillMaxSize().background(Pos.colors.surface), contentAlignment = Alignment.Center) { BrandMark(onLight = true) }
