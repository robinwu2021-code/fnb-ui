package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.page.FormFrame
import ai.neargo.pos.fnb.ui.kit.page.FormStory
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** 登入前的版面：左边品牌与步骤，右边表单。窄屏只留表单。怎么排在 [FormFrame]，这里只给字 */
@Composable
fun AuthFrame(status: @Composable () -> Unit, content: @Composable () -> Unit) {
    val steps = listOf(PosR.string.pos_sign_in, PosR.string.ss_title, R.string.fnb_step_open).map { stringResource(it) }
    FormFrame(FormStory(stringResource(R.string.fnb_story_title), stringResource(R.string.fnb_story_sub), steps), status, content)
}
