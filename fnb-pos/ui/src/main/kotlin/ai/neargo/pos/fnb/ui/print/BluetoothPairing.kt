package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingSpinner
import ai.neargo.pos.core.designsystem.components.TrailingValue
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.printer.BluetoothPrinterScanner
import ai.neargo.pos.feature.printer.BtAsk
import ai.neargo.pos.feature.printer.BtPairController
import ai.neargo.pos.feature.printer.BtState
import ai.neargo.pos.fnb.ui.kit.ButtonPair
import ai.neargo.pos.starter.rememberController
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 蓝牙：没开、要权限、搜寻中、清单、配对中、失败，规则在脚手架的 BtPairController */
@Composable
internal fun BluetoothPairing(onAdded: (String) -> Unit) {
    val scanner = koinInject<BluetoothPrinterScanner>()
    val bt = rememberController { scope -> BtPairController(scanner, get(), scope) }
    val state by bt.state.collectAsState()
    LaunchedEffect(bt) { bt.start() }
    DisposableEffect(bt) { onDispose { bt.stop() } }
    // 从系统设定回来重看一次
    ReloadOnResume(state) { if (state == BtState.NoPermission || state == BtState.Off) bt.start() }
    SystemPrompts(bt)
    when (val s = state) {
        BtState.Off -> {
            PosNotice(stringResource(PosR.string.prw_e_bt_off), tone = Tone.Warn, icon = "alert")
            PosButton(stringResource(PosR.string.prt_bt_on), bt::requestEnable, Modifier.fillMaxWidth())
        }
        BtState.NoPermission -> NoPermission(bt, scanner.systemPrompts)
        BtState.Scanning -> PosListItem(stringResource(PosR.string.prt_bt_search), subtitle = stringResource(PosR.string.prt_bt_power), trailing = { TrailingSpinner() }, divider = false)
        is BtState.Devices -> Devices(s, bt, onAdded)
        is BtState.Pairing -> PosListItem(stringResource(PosR.string.prt_bt_pairing, s.device.name), subtitle = stringResource(PosR.string.prt_bt_code), trailing = { TrailingSpinner() }, divider = false)
        is BtState.Failed -> {
            PosNotice(stringResource(PosR.string.prt_bt_fail, s.device.name), tone = Tone.Bad, icon = "alert")
            PosText(stringResource(PosR.string.prt_bt_restart), TextRole.Caption)
            ButtonPair(stringResource(PosR.string.prt_bt_again), bt::start, stringResource(PosR.string.termp_retry), { bt.retry(onAdded) })
        }
    }
}

/** 系统的权限、开启蓝牙对话框 */
@Composable
private fun SystemPrompts(bt: BtPairController) {
    val ask by bt.ask.collectAsState()
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { bt.onAskResult() }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { bt.onAskResult() }
    LaunchedEffect(ask) {
        when (val a = ask) {
            is BtAsk.Permissions -> permissions.launch(a.names.toTypedArray())
            BtAsk.Enable -> try { enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } catch (e: ActivityNotFoundException) { bt.onAskResult() }
            null -> Unit
        }
    }
}

@Composable
private fun NoPermission(bt: BtPairController, real: Boolean) {
    val context = LocalContext.current
    PosNotice(stringResource(PosR.string.prw_e_perm), icon = "shield")
    PosButton(stringResource(PosR.string.prt_allow), bt::requestPermission, Modifier.fillMaxWidth())
    if (real) PosButton(stringResource(PosR.string.prt_bt_system), { context.openAppSettings() }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
}

/** 系统设定里这个应用的那一页；这台机器没有那一页就不动 */
private fun Context.openAppSettings() {
    val page = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
    try { startActivity(page) } catch (e: ActivityNotFoundException) { /* 没有这一页 */ }
}

@Composable
private fun Devices(s: BtState.Devices, bt: BtPairController, onAdded: (String) -> Unit) {
    if (s.list.isEmpty()) return EmptyState(stringResource(PosR.string.prt_bt_none), icon = "print", actionText = stringResource(PosR.string.prt_bt_again), onAction = bt::start)
    val paired = stringResource(PosR.string.prt_bt_paired)
    PosText(stringResource(PosR.string.prt_bt_near), TextRole.Caption)
    PosCard(padding = CardPadding.List) {
        s.list.forEachIndexed { i, d ->
            PosListItem(d.name, subtitle = d.address + if (d.paired) paired else "", icon = "qr", onClick = { bt.pair(d, onAdded) }, trailing = { TrailingValue("", chevron = true) }, divider = i < s.list.lastIndex || s.searching)
        }
        if (s.searching) PosListItem(stringResource(PosR.string.prt_bt_more), trailing = { TrailingSpinner() }, divider = false)
    }
}
