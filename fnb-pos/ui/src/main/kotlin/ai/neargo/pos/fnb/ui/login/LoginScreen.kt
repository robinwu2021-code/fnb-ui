package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.designsystem.components.LocalToastState
import ai.neargo.pos.core.designsystem.components.PasswordField
import ai.neargo.pos.core.designsystem.components.PosLinkRow
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.feature.auth.account.AccountLoginController
import ai.neargo.pos.feature.auth.account.AccountLoginUi
import ai.neargo.pos.feature.auth.account.Channel
import ai.neargo.pos.feature.auth.account.Field
import ai.neargo.pos.feature.auth.account.LoginSegment
import ai.neargo.pos.feature.auth.account.localizeAuthText
import ai.neargo.pos.feature.auth.account.storeCodeDisplay
import ai.neargo.pos.fnb.ui.kit.page.FormAction
import ai.neargo.pos.fnb.ui.kit.page.FormPage
import ai.neargo.pos.fnb.ui.session.PadPage
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType

/** 帐号登入。滑块、选身份、首次改密码都接在同一个控制器上，盖住表单，做完回来接着登入 */
@Composable
fun LoginScreen(page: PadPage.Login, flow: SessionFlow) {
    val res = LocalContext.current.resources; val toast = LocalToastState.current
    val c = rememberController(page) { scope ->
        AccountLoginController(get(), scope, { flow.signedIn(it) }, flow::locked, { toast?.show(localizeAuthText(res, it)) }, getOrNull())
    }
    LaunchedEffect(c) { page.prefill?.let(c::prefill); c.start() }
    val ui by c.ui.collectAsState()
    val captcha = ui.captcha; val change = ui.passwordChange; val identities = ui.identitySelection
    when {
        captcha != null -> CaptchaPanel(captcha, c::captchaPassed, c::captchaCancelled)
        change != null -> ChangePasswordPanel(rememberController(change) { c.passwordChangeController(change) })
        identities != null -> IdentityPanel(identities, ui.loggingIn, c::chooseIdentity, c::cancelIdentitySelection)
        else -> LoginForm(page, ui, c, flow::forgot)
    }
}

@Composable
private fun LoginForm(page: PadPage.Login, ui: AccountLoginUi, c: AccountLoginController, onForgot: () -> Unit) {
    val staff = ui.segment == LoginSegment.Employee
    val go = FormAction(stringResource(PosR.string.pos_sign_in), ui.loggingIn, stringResource(PosR.string.pos_signing_in), onClick = c::login)
    FormPage(stringResource(if (staff) PosR.string.login_title_staff else PosR.string.login_title_password), go) {
        page.notice?.let { PosNotice(it, tone = Tone.Warn) }
        if (page.expired) {
            PosNotice(stringResource(PosR.string.pos_session_expired), tone = Tone.Warn, icon = "shield")
            // 收款、退款途中断的，结果不知道：先查订单，别直接重做
            if (page.inWrite) PosNotice(stringResource(PosR.string.app_expired_in_write), tone = Tone.Bad, icon = "alert") else PosText(stringResource(PosR.string.app_expired_body), TextRole.Caption)
        }
        Segments(ui.segment, c)
        if (staff) StaffFields(ui, c) else AccountFields(ui, c)
        PasswordField(
            ui.password, c::editPassword, label = stringResource(PosR.string.pos_password), hint = stringResource(PosR.string.auth_password_hint),
            error = ui.errorAt(Field.Password),
        )
        Notices(ui, staff)
        PosLinkRow(listOf(stringResource(if (staff) PosR.string.login_link_set_or_forgot else PosR.string.login_forgot_password) to onForgot))
    }
}

@Composable
private fun Segments(selected: LoginSegment, c: AccountLoginController) {
    val all = listOf(LoginSegment.Phone to PosR.string.login_seg_phone, LoginSegment.Email to PosR.string.login_seg_email, LoginSegment.Employee to PosR.string.login_seg_employee)
        .filter { it.first != LoginSegment.Employee || c.hasEmployeeSegment }
    SegmentedControl(all.map { stringResource(it.second) }, all.indexOfFirst { it.first == selected }.coerceAtLeast(0), { c.selectSegment(all[it].first) }, Modifier.fillMaxWidth())
}

/** 门店代码由本机绑定带出，不能改 */
@Composable
private fun StaffFields(ui: AccountLoginUi, c: AccountLoginController) {
    PosTextField(
        storeCodeDisplay(ui.store?.loginCode), {}, label = stringResource(PosR.string.login_store_code_label), enabled = false, keyboard = KeyboardType.Number,
        hint = stringResource(if (ui.store == null) PosR.string.login_not_bound_placeholder else PosR.string.login_code_pending),
    )
    PosTextField(
        ui.employeeCode, c::editEmployeeCode, label = stringResource(PosR.string.login_employee_code), hint = stringResource(PosR.string.login_employee_hint),
        keyboard = KeyboardType.Number, error = ui.errorAt(Field.EmployeeCode),
    )
}

@Composable
private fun AccountFields(ui: AccountLoginUi, c: AccountLoginController) {
    val email = ui.accountChannel == Channel.Email
    PosTextField(
        ui.id, c::editId, label = stringResource(if (email) PosR.string.login_seg_email else PosR.string.login_seg_phone),
        hint = stringResource(if (email) PosR.string.auth_email_hint else PosR.string.auth_phone_hint),
        keyboard = if (email) KeyboardType.Email else KeyboardType.Phone, error = ui.errorAt(Field.Id),
    )
    if (!email) regionWord(ui.id)?.let { PosText(it, TextRole.Caption) }
}

@Composable
private fun Notices(ui: AccountLoginUi, staff: Boolean) {
    if (staff && ui.firstUseHint) PosText(stringResource(PosR.string.login_first_use), TextRole.Caption)
    if (ui.rateLimitIn > 0) PosNotice(stringResource(PosR.string.login_wait_seconds, ui.rateLimitIn.toString()), tone = Tone.Warn, icon = "clock")
    ui.errorAt(Field.None)?.let { PosNotice(it, tone = Tone.Bad) }
}

@Composable
private fun AccountLoginUi.errorAt(field: Field): String? = authWord(error.takeIf { errorField == field })
