package ai.neargo.pos.fnb.ui.staff

import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingSwitch
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** 我的 PIN：本人设定或更新；能管这项开关的人多一个「啟用」 */
@Composable
fun MyPinPane(onSaved: () -> Unit) {
    val toast = LocalToastState.current; val done = stringResource(PosR.string.app_staff_pin_saved)
    val c = rememberController { scope -> MyPinController(get(), get(), get(), scope) { toast?.ok(done); onSaved() } }
    LaunchedEffect(c) { c.load() }
    val ui by c.ui.collectAsState()
    Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        val st = ui.status
        if (st?.canManagePolicy == true) PosCard(padding = CardPadding.List) {
            val can = !ui.busy && (st.available || st.enabled)
            PosListItem(
                stringResource(PosR.string.pin_enable), subtitle = stringResource(PosR.string.pin_enable_sub), icon = "lock", divider = false,
                trailing = { TrailingSwitch(st.enabled, enabled = can) }, onClick = if (can) ({ c.setEnabled(!st.enabled) }) else null,
            )
        } else if (st?.available == true && !st.enabled) PosNotice(stringResource(PosR.string.pin_not_enabled), tone = Tone.Warn)
        ui.error?.let { PosNotice(it, tone = Tone.Bad, actionText = stringResource(PosR.string.pos_retry).takeIf { st == null }, onAction = { c.load() }) }
        if (ui.editable) PinForm(ui, c)
    }
}

@Composable
private fun PinForm(ui: MyPinUi, c: MyPinController) {
    val changing = ui.status?.configured == true
    val action = stringResource(if (changing) PosR.string.pin_change_pin else PosR.string.pin_set_pin)
    GroupTitle(action)
    if (changing) PinField(stringResource(PosR.string.pin_old), ui.old, c::editOld)
    PinField(stringResource(PosR.string.pin_new), ui.new, c::editNew)
    PinField(stringResource(PosR.string.pin_new_again), ui.again, c::editAgain)
    PosButton(action, c::save, Modifier.fillMaxWidth(), enabled = ui.canSave, loading = ui.busy)
}

@Composable
private fun PinField(label: String, value: String, onChange: (String) -> Unit) =
    PosTextField(value, onChange, Modifier.fillMaxWidth(), label = label, keyboard = KeyboardType.NumberPassword, visual = PasswordVisualTransformation())
