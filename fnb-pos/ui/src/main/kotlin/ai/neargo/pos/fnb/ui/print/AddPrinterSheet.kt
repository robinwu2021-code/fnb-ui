package ai.neargo.pos.fnb.ui.print

import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.printer.PrinterController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** 新增印表机：网口填 IP，蓝牙搜寻配对。平板多半接网口，放前面 */
@Composable
internal fun AddPrinterSheet(c: PrinterController, onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val done: (String) -> Unit = { onAdded(it); onDismiss() }
    PosSheet(onDismiss, title = stringResource(PosR.string.auth_do_new_printer)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SegmentedControl(listOf(stringResource(PosR.string.prw_c_lan), stringResource(PosR.string.prw_c_bt)), tab, { tab = it }, Modifier.fillMaxWidth())
            if (tab == 0) LanForm(c, done) else BluetoothPairing(done)
        }
    }
}

@Composable
private fun LanForm(c: PrinterController, onAdded: (String) -> Unit) {
    var ip by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    PosTextField(
        ip, { ip = it; error = null }, Modifier.fillMaxWidth(), label = stringResource(PosR.string.prt_ip), hint = "192.168.1.60", error = error, keyboard = KeyboardType.Uri,
        suffix = { if (':' !in lanAddress(ip)) PosText(":9100", TextRole.Caption) },
    )
    PosButton(stringResource(PosR.string.prt_add), { val (word, ok) = c.addLan(lanAddress(ip)); if (ok) onAdded(word) else error = word }, Modifier.fillMaxWidth(), enabled = ip.isNotBlank())
}
