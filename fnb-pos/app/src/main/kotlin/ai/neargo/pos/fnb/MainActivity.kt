package ai.neargo.pos.fnb

import ai.neargo.pos.core.designsystem.LanguageActivity
import ai.neargo.pos.core.designsystem.theme.PosTheme
import ai.neargo.pos.core.network.MerchantGatewayStatus
import ai.neargo.pos.device.scan.ScannerBridge
import ai.neargo.pos.fnb.ui.session.PadRoot
import ai.neargo.pos.fnb.ui.shell.ConnectionTag
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import org.koin.compose.KoinContext
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext

@Suppress("DEPRECATION") // KoinContext：见下
class MainActivity : LanguageActivity() {
    /** 扫描头的广播和外接扫描枪，只在前台收 */
    private val scanner by lazy { GlobalContext.get().get<ScannerBridge>() }

    override fun onResume() { super.onResume(); scanner.start(this) }
    override fun onPause() { scanner.stop(this); super.onPause() }
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = scanner.onKey(event) || super.dispatchKeyEvent(event)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        followSystemLanguage(resources)
        enableEdgeToEdge()
        setContent {
            // 明确给目前这一份容器，不靠 Koin 自己的缓存：同一进程重启容器（测试）后不会拿到旧的
            KoinContext(GlobalContext.get()) { PosTheme {
                val gateway = koinInject<MerchantGatewayStatus>()
                val owner = LocalLifecycleOwner.current
                // 只在前台检查；离开前台就停，回来立刻重查
                LaunchedEffect(gateway, owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { gateway.observe() } }
                val connection by gateway.state.collectAsStateWithLifecycle()
                PadRoot(status = { ConnectionTag(connection) }, demo = (application as FnbPosApp).demo)
            } }
        }
    }
}
