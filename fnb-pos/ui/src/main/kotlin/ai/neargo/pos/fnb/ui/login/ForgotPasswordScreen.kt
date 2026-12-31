package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PasswordField
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TextTone
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.components.posClickable
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.auth.account.Channel
import ai.neargo.pos.feature.auth.account.Field
import ai.neargo.pos.feature.auth.account.ForgotPasswordController
import ai.neargo.pos.feature.auth.account.ForgotPasswordUi
import ai.neargo.pos.feature.auth.account.localizeAuthText
import ai.neargo.pos.fnb.ui.kit.page.FormAction
import ai.neargo.pos.fnb.ui.kit.page.FormPage
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.starter.rememberController
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** 忘记密码、第一次设密码。设好之后带着帐号回登入页 */
@Composable
fun ForgotPasswordScreen(flow: SessionFlow) {
    val res = LocalContext.current.resources; val toast = LocalToastState.current
    val saved = stringResource(PosR.string.app_password_set)
    BackHandler { flow.login() }
    val c = rememberController { scope ->
        ForgotPasswordController(get(), scope, { _, id -> toast?.ok(saved); flow.login(id) }, { toast?.show(localizeAuthText(res, it)) })
    }
    val ui by c.ui.collectAsState()
    val captcha = ui.captcha
    if (captcha != null) CaptchaPanel(captcha, c::captchaPassed, c::captchaCancelled) else ForgotForm(ui, c) { flow.login() }
}

@Composable
private fun ForgotForm(ui: ForgotPasswordUi, c: ForgotPasswordController, onBack: () -> Unit) {
    val go = FormAction(stringResource(PosR.string.fp_submit), ui.saving, stringResource(PosR.string.chg_saving), onClick = c::submit)
    FormPage(stringResource(PosR.string.fp_heading), go, stringResource(PosR.string.fp_intro), onBack) {
        PosTextField(
            ui.id, c::editId, label = stringResource(PosR.string.pos_phone_or_email), hint = stringResource(PosR.string.auth_phone_or_email_hint),
            keyboard = KeyboardType.Email, error = ui.errorAt(Field.Id),
        )
        if (ui.channel == Channel.Phone) regionWord(ui.id)?.let { PosText(it, TextRole.Caption) }
        PosTextField(
            ui.code, c::editCode, label = stringResource(PosR.string.fp_code), hint = stringResource(PosR.string.fp_code_hint), keyboard = KeyboardType.Number,
            verificationCode = true, error = ui.errorAt(Field.Code), suffix = { SendCode(ui, c::sendCode) },
        )
        PasswordField(ui.password, c::editPassword, label = stringResource(PosR.string.fp_new), hint = stringResource(PosR.string.fp_new_hint), error = ui.errorAt(Field.Password))
        PosListItem(stringResource(PosR.string.fp_agree), onClick = c::toggleAgree, divider = false, trailing = { TrailingCheck(ui.agreed) }, titleMaxLines = 3)
        if (ui.rateLimitIn > 0) PosNotice(stringResource(PosR.string.login_wait_seconds, ui.rateLimitIn.toString()), tone = Tone.Warn, icon = "clock")
        ui.errorAt(Field.None)?.let { PosNotice(it, tone = Tone.Bad) }
        PosNotice(stringResource(PosR.string.fp_logout_note), icon = "shield")
    }
}

@Composable
private fun SendCode(ui: ForgotPasswordUi, onSend: () -> Unit) = PosText(
    when {
        ui.resendIn > 0 -> stringResource(PosR.string.fp_resend_in, ui.resendIn.toString())
        ui.rateLimitIn > 0 -> stringResource(PosR.string.fp_wait_in, ui.rateLimitIn.toString())
        ui.sending -> stringResource(PosR.string.fp_sending)
        else -> stringResource(PosR.string.fp_get_code)
    },
    TextRole.SecondarySub, Modifier.posClickable(enabled = ui.canSend, scale = false, onClick = onSend).padding(horizontal = 4.dp, vertical = 10.dp),
    tone = if (ui.canSend) TextTone.Pri else null,
)

@Composable
private fun ForgotPasswordUi.errorAt(field: Field): String? = authWord(error.takeIf { errorField == field })
