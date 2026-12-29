package ai.neargo.pos.fnb.ui.staff

import ai.neargo.pos.core.designsystem.components.PinDots
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosKeypad
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.shake
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.auth.login.PinController
import ai.neargo.pos.feature.auth.login.StaffNoController
import ai.neargo.pos.feature.auth.login.VerifyIdentityController
import ai.neargo.pos.feature.auth.login.VerifyMode
import ai.neargo.pos.feature.auth.staff.StaffDirectory
import ai.neargo.pos.feature.auth.staff.StaffMember
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.koin.compose.koinInject

/** 还没选人时：直接输入员工编号 */
@Composable
internal fun NumberPane(storeNo: String, onFound: (StaffMember) -> Unit) {
    val c = rememberController(storeNo) { scope -> StaffNoController(get(), storeNo, scope, onFound) }
    val ui by c.ui.collectAsState()
    DigitPane(Digits(stringResource(PosR.string.pin_no_enter), ui.no.length, StaffNoController.LENGTH, ui.error), c::key)
}

/** 输入本人的 PIN；锁住时请店长解锁，离线锁住的只能等连线 */
@Composable
internal fun PinPane(staffId: String, onUnlock: () -> Unit, onPassed: () -> Unit) {
    val c = rememberController(staffId) { scope -> PinController(get(), get(), staffId, scope, { onPassed() }) }
    LaunchedEffect(c) { c.refresh() }
    val ui by c.ui.collectAsState()
    val title = ui.member?.let { stringResource(PosR.string.pin_who, it.name, it.no) }.orEmpty()
    val locked = ui.lockedMinutes
    if (locked == null) DigitPane(Digits(title, ui.pin.length, PinController.LENGTH, ui.error, ui.shakes), c::key)
    else Pane(title) {
        PosNotice(if (locked < 0) StaffDirectory.LOCKED_UNTIL_ONLINE_TEXT.text else stringResource(PosR.string.pin_locked, locked.toString()), tone = Tone.Warn, icon = "lock")
        PosButton(stringResource(PosR.string.pin_unlock), onUnlock, Modifier.fillMaxWidth())
    }
}

/** 店长输入自己的 PIN，替员工解锁 */
@Composable
internal fun UnlockPane(staffId: String, onUnlocked: () -> Unit) {
    val directory = koinInject<StaffDirectory>()
    val c = rememberController(staffId) { scope -> VerifyIdentityController(VerifyMode.Manager, staffId, directory, get(), scope, onUnlocked) }
    val ui by c.ui.collectAsState()
    DigitPane(Digits(stringResource(PosR.string.pin_manager_pin), ui.code.length, c.length, ui.error, ui.shakes, stringResource(PosR.string.pin_need_manager)), c::key)
}

private class Digits(val title: String, val filled: Int, val length: Int, val error: String?, val shakes: Int = 0, val note: String? = null)

@Composable
private fun DigitPane(d: Digits, onKey: (String) -> Unit) = Pane(d.title) {
    d.note?.let { PosText(it, TextRole.SecondarySub, align = TextAlign.Center) }
    val spoken = stringResource(PosR.string.pin_typed_of, d.filled.toString(), d.length.toString())
    PinDots(d.filled, Modifier.shake(d.shakes).semantics { contentDescription = spoken }, d.length, error = d.error != null)
    // 没有错误也占一行，按键不会跳
    PosText(d.error ?: " ", TextRole.SecondarySub, tone = TextTone.Bad, align = TextAlign.Center)
    PosKeypad(onKey)
}

@Composable
private fun Pane(title: String, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
) { PosText(title, TextRole.TitleS, align = TextAlign.Center); content() }
