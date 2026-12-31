package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.designsystem.components.OptionCard
import ai.neargo.pos.core.designsystem.components.PasswordField
import ai.neargo.pos.core.designsystem.components.PosLinkRow
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.core.ui.PuzzleImages
import ai.neargo.pos.core.ui.RoleNames
import ai.neargo.pos.core.ui.SlideCaptcha
import ai.neargo.pos.core.ui.currentRoleNames
import ai.neargo.pos.core.ui.localizedRoleName
import ai.neargo.pos.feature.auth.account.CaptchaChallenge
import ai.neargo.pos.feature.auth.account.CaptchaController
import ai.neargo.pos.feature.auth.account.CaptchaRequest
import ai.neargo.pos.feature.auth.account.ChangeInitialPasswordController
import ai.neargo.pos.feature.auth.account.IdentitySelection
import ai.neargo.pos.feature.auth.account.LoginIdentity
import ai.neargo.pos.fnb.ui.kit.page.FormAction
import ai.neargo.pos.fnb.ui.kit.page.FormPage
import ai.neargo.pos.starter.rememberController
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource

/** 滑块验证。通过后接着做原来那一步；返回＝取消那一步 */
@Composable
internal fun CaptchaPanel(request: CaptchaRequest, onPass: (String) -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    val c = rememberController(request) { scope -> CaptchaController(get(), request, scope, onPass) }
    LaunchedEffect(c) { c.load() }
    val ui by c.ui.collectAsState()
    val images = remember(ui.challenge) { ui.challenge?.let(::puzzleOf) }
    FormPage(stringResource(PosR.string.cap_heading), primary = null, sub = stringResource(PosR.string.cap_title), onBack = onCancel) {
        SlideCaptcha(images, ui.state, c::release)
        authWord(ui.error)?.let { PosNotice(it, tone = Tone.Warn, actionText = stringResource(PosR.string.pos_retry), onAction = { c.load() }) }
        PosLinkRow(listOf(stringResource(PosR.string.cap_another) to { c.load() }))
    }
}

private fun puzzleOf(ch: CaptchaChallenge): PuzzleImages? {
    val back = ch.backgroundImage; val piece = ch.templateImage
    return if (back != null && piece != null) PuzzleImages.fromBase64(back, piece) else ch.gapFraction?.let { PuzzleImages.sketch(it) }
}

/** 一个帐号有几个身份时先选；按下就进 */
@Composable
internal fun IdentityPanel(selection: IdentitySelection, busy: Boolean, onPick: (LoginIdentity) -> Unit, onCancel: () -> Unit) {
    BackHandler(enabled = !busy, onBack = onCancel)
    FormPage(stringResource(PosR.string.pos_which_identity_will_you_use), primary = null, onBack = if (busy) null else onCancel) {
        selection.identities.forEach { who ->
            val role = currentRoleNames(who.roleCodes, localizedRoleName(who.roleCode, who.role))
            OptionCard(
                who.merchantName.ifBlank { role }, { onPick(who) }, subtitle = role.takeIf { who.merchantName.isNotBlank() }, enabled = !busy,
                icon = if (RoleNames.isOwner(who.roleCode)) "store" else "user",
            )
        }
        if (busy) PosText(stringResource(PosR.string.pos_signing_in), TextRole.Caption)
    }
}

/** 用临时密码登入的人，先设自己的密码 */
@Composable
internal fun ChangePasswordPanel(c: ChangeInitialPasswordController) {
    val ui by c.ui.collectAsState()
    BackHandler(enabled = !ui.saving, onBack = c::cancel)
    val sub = c.employeeCode?.let { stringResource(PosR.string.chg_sub_emp, it) } ?: stringResource(PosR.string.chg_sub)
    val go = FormAction(stringResource(PosR.string.chg_submit), ui.saving, stringResource(PosR.string.chg_saving), onClick = c::submit)
    FormPage(stringResource(PosR.string.chg_title), go, sub, onBack = if (ui.saving) null else c::cancel) {
        PosNotice(stringResource(PosR.string.chg_note), icon = "lock")
        PasswordField(ui.newPassword, c::editNew, label = stringResource(PosR.string.chg_new), hint = stringResource(PosR.string.chg_new_hint))
        PasswordField(ui.confirm, c::editConfirm, label = stringResource(PosR.string.chg_again), error = authWord(ui.error))
        PosText(stringResource(PosR.string.chg_forgot_note), TextRole.Caption)
    }
}
