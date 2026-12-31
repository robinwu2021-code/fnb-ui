package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.access.PrintActions
import ai.neargo.pos.core.access.AdminActions
import ai.neargo.pos.core.access.PosAction
import ai.neargo.pos.core.access.Slot
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.rememberSlot
import ai.neargo.pos.core.ui.rememberVerdict
import ai.neargo.pos.core.ui.word
import ai.neargo.pos.feature.printer.PrinterController
import ai.neargo.pos.feature.printer.agent.PrintWatch
import ai.neargo.pos.fnb.ui.kit.Every
import ai.neargo.pos.fnb.ui.kit.page.MenuEntry
import ai.neargo.pos.fnb.ui.kit.page.MenuMark
import ai.neargo.pos.fnb.ui.kit.page.MenuNarrow
import ai.neargo.pos.fnb.ui.kit.page.MenuPage
import ai.neargo.pos.starter.rememberController
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 打印的几页，各自的权限不同，没权限的不列 */
internal enum class PrintPage(val action: PosAction, @StringRes val title: Int, val icon: String) {
    Settings(AdminActions.Settings, PosR.string.pos_printer_settings, "gear"),
    Printers(AdminActions.Settings, PosR.string.prt_printers, "print"),
    Queue(PadActions.PrintQueue, PosR.string.prt_queue, "list"),
    Routing(AdminActions.Settings, PosR.string.prt_routing, "swap"),
    Layout(AdminActions.Settings, PosR.string.pos_receipt_layout, "receipt"),
    Peripherals(AdminActions.Settings, PosR.string.pos_peripherals, "cash"),
    Host(PrintActions.ManagePrinters, PosR.string.pa_x_group, "store"),
    Missed(PrintActions.View, PosR.string.pa_x_missed_title, "alert"),
    Check(AdminActions.Settings, PosR.string.pos_device_check, "check"),
}

/** 打印与周边：右边选页，左边做事；窄屏选页收到底部 */
@Composable
fun PrintScreen() {
    var picked by rememberSaveable { mutableStateOf<PrintPage?>(null) }
    val c = rememberController { scope -> PrinterController(get(), get(), get(), scope) }
    val pages = PrintPage.entries.filter { rememberSlot(it.action).shown }
    val page = picked?.takeIf { it in pages } ?: pages.firstOrNull() ?: return
    // 每换一页重查一次状态，拔掉的马上看得到
    LaunchedEffect(c, page) { c.refresh() }
    val go: (PrintPage) -> Unit = { picked = it }
    val menu = pages.map { p -> MenuEntry(stringResource(p.title), p.icon) { waiting(p, c) } }
    MenuPage(menu, pages.indexOf(page), { go(pages[it]) }, MenuMark.Fill, MenuNarrow.Tabs, scroll = true) {
        if (rememberSlot(page.action) == Slot.Blocked) PosNotice(rememberVerdict(page.action).word.orEmpty(), tone = Tone.Warn, icon = "lock")
        else PageContent(page, c, go)
    }
}

@Composable
private fun PageContent(page: PrintPage, c: PrinterController, go: (PrintPage) -> Unit) = when (page) {
    PrintPage.Settings -> PrintSettingsPane(c) { go(PrintPage.Printers) }
    PrintPage.Printers -> PrintersPane(c)
    PrintPage.Queue -> QueuePane(c)
    PrintPage.Routing -> RoutingPane(c)
    PrintPage.Layout -> ReceiptLayoutPane()
    PrintPage.Peripherals -> PeripheralsPane(c) { go(PrintPage.Printers) }
    PrintPage.Host -> HostPane { go(PrintPage.Missed) }
    PrintPage.Missed -> MissedPane { go(PrintPage.Host) }
    PrintPage.Check -> DeviceCheckPane()
}

/** 这一页有几张等着处理：排队中的、厨房没印出来的；其他页没有数字 */
@Composable
private fun waiting(page: PrintPage, c: PrinterController): Int = when (page) {
    PrintPage.Queue -> c.ui.collectAsState().value.pending
    PrintPage.Missed -> rememberMissed()
    else -> 0
}

/** 厨房没印出来的张数，半分钟问一次 */
@Composable
private fun rememberMissed(): Int {
    val watch = koinInject<PrintWatch>()
    var n by remember { mutableIntStateOf(0) }
    Every(30_000) { n = watch.count() }
    return n
}
