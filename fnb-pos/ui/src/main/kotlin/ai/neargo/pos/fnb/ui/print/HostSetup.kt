package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.ui.ReloadOnResume
import ai.neargo.pos.core.designsystem.components.TagChevron
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosDialog
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosSize
import ai.neargo.pos.core.printagent.PrinterHealth
import ai.neargo.pos.feature.printer.agent.HostDesk
import ai.neargo.pos.feature.printer.agent.HostPhone
import ai.neargo.pos.feature.printer.agent.HostPrinter
import ai.neargo.pos.feature.printer.agent.HostSetupController
import ai.neargo.pos.feature.printer.agent.SetupUi
import ai.neargo.pos.feature.printer.agent.W
import ai.neargo.pos.feature.printer.agent.healthTag
import ai.neargo.pos.feature.printer.agent.shownName
import ai.neargo.pos.feature.printer.agent.told
import ai.neargo.pos.fnb.ui.kit.TwoPanes
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.koin.compose.koinInject

/** K07：每台都试印过才能登记；已有别台在印，要先说清楚那台会停 */
@Composable
internal fun HostSetup(c: HostSetupController) {
    val d = koinInject<HostDesk>()
    val ui by c.ui.collectAsState(); val wifi by d.phone.wifi.collectAsState()
    val start = rememberStart(c)
    // 从系统设定回来重看一次
    ReloadOnResume(c) { c.load() }
    val failed = ui.failed
    when {
        failed != null -> PosNotice(failed.told(), tone = Tone.Bad, icon = "alert", actionText = W.reload, onAction = { c.load() })
        ui.loading -> PosSkeleton(SkeletonShape.ListRows)
        else -> TwoPanes(left = { Intro(ui, wifi); KitchenPrinters(ui, c) }) {
            GroupTitle(W.phone)
            ThisDevice(d.phone)
            ui.need?.let { PosText(it, TextRole.Caption) }
            PosButton(if (ui.host != null) W.takeOver else W.setupTitle, { if (ui.host != null) c.ask {} else start() }, Modifier.fillMaxWidth(), enabled = ui.need == null, loading = ui.busy)
        }
    }
    HostPrinterSheet(c.editor)
    if (ui.confirm) PosDialog(W.takeOverQ, W.takeOverBody(ui.host?.shownName() ?: W.otherPhone), W.takeOver, onConfirm = { c.cancel(); start() }, onDismiss = c::cancel, danger = false)
}

/** 先要通知权限：没有的话缺纸、连不上时响不了。不给也照样能设 */
@Composable
private fun rememberStart(c: HostSetupController): () -> Unit {
    val go = { c.go {} }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { go() }
    return { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else go() }
}

@Composable
private fun Intro(ui: SetupUi, wifi: Boolean) {
    val host = ui.host
    if (host != null) PosNotice(W.swapNote(host.shownName() ?: W.otherPhone), tone = Tone.Warn, icon = "swap") else PosNotice(W.setupNote, icon = "info")
    if (!wifi) PosNotice(W.noWifi, tone = Tone.Bad, icon = "wifix")
}

@Composable
private fun KitchenPrinters(ui: SetupUi, c: HostSetupController) {
    GroupTitle(W.printers)
    PosCard(padding = CardPadding.List) {
        ui.printers.forEachIndexed { i, p ->
            PosListItem(
                p.name, subtitle = p.address?.takeIf { it != p.name }, icon = "print", onClick = { c.editor.open(i, fixed = ui.host != null && !ui.canAdd) },
                divider = i < ui.printers.lastIndex || ui.canAdd, trailing = { TagChevron(listOf(setupTag(p))) },
            )
        }
        if (ui.canAdd) PosListItem(W.add, icon = "plus", onClick = { c.editor.open(-1) }, divider = false)
    }
    ui.names?.let { PosText(W.namesHint(it), TextRole.Caption) }
}

private fun setupTag(p: HostPrinter) = when {
    p.health != null && p.health != PrinterHealth.Ready -> healthTag(p.health)
    p.tested -> TagSpec(W.tested, Tone.Ok)
    else -> TagSpec(W.untested, Tone.Warn)
}

/** 省电、自启动两项：不设的话锁屏或重开机后可能停印 */
@Composable
private fun ThisDevice(phone: HostPhone) {
    var battery by remember { mutableStateOf(true) }; var auto by remember { mutableStateOf(true) }
    ReloadOnResume(phone) { battery = phone.batteryFree(); auto = phone.autoStarted() }
    PosCard(padding = CardPadding.List) {
        DeviceRow("clock", W.battery, W.batterySub, battery, true, phone::openBattery)
        DeviceRow("refresh", W.auto, W.autoSub, auto, false, phone::openAutoStart)
    }
}

@Composable
private fun DeviceRow(icon: String, title: String, sub: String, done: Boolean, divider: Boolean, go: () -> Unit) = PosListItem(
    title, subtitle = sub, icon = icon, onClick = if (done) null else go, divider = divider,
    trailing = { if (done) TrailingTags(listOf(TagSpec(W.done, Tone.Ok))) else PosButton(W.goSet, go, kind = ButtonKind.Secondary, size = PosSize.S) },
)
