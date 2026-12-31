package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.designsystem.components.PosLinkRow
import ai.neargo.pos.core.designsystem.components.StatusCircle
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.fnb.ui.kit.page.FormAction
import ai.neargo.pos.fnb.ui.kit.page.FormPage
import ai.neargo.pos.fnb.ui.session.SessionFlow
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** 密码连错被锁：等时间到，或改用忘记密码 */
@Composable
fun LockedScreen(minutes: Int, flow: SessionFlow) {
    BackHandler { flow.login() }
    FormPage(
        stringResource(PosR.string.lock_title), FormAction(stringResource(PosR.string.lock_back)) { flow.login() },
        sub = stringResource(PosR.string.lock_message, minutes.toString()),
    ) {
        StatusCircle(Tone.Warn, icon = "lock")
        PosLinkRow(listOf(stringResource(PosR.string.lock_forgot) to flow::forgot))
    }
}
