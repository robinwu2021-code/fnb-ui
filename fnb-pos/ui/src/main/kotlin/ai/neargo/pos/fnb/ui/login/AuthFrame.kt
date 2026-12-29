package ai.neargo.pos.fnb.ui.login

import ai.neargo.pos.core.designsystem.components.ActionBar
import ai.neargo.pos.core.designsystem.components.BrandMark
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTopBar
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.theme.LocalOnDark
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.text.R as PosR
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.core.designsystem.wide.WideBreak
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** 登入前的版面：左边品牌与步骤，右边表单。窄屏只留表单 */
@Composable
fun AuthFrame(status: @Composable () -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Pos.colors.surface)) {
        if (WideBreak.isTwoPane(maxWidth)) Row(Modifier.fillMaxSize()) {
            Story(status, Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.width(PanelWidth).fillMaxHeight().safeDrawingPadding()) { content() }
        } else Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 16.dp)) { status() }
            Box(Modifier.weight(1f).widthIn(max = PanelWidth)) { content() }
        }
    }
}

private val PanelWidth = 480.dp

@Composable
private fun Story(status: @Composable () -> Unit, modifier: Modifier) {
    val c = Pos.colors
    CompositionLocalProvider(LocalOnDark provides true) {
        Column(
            modifier.background(Brush.verticalGradient(listOf(c.dk1, c.dk2))).safeDrawingPadding().padding(48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BrandMark()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                PosText(stringResource(R.string.fnb_story_title), TextRole.AmountM)
                PosText(stringResource(R.string.fnb_story_sub), TextRole.BodySub)
            }
            Steps()
            status()
        }
    }
}

@Composable
private fun Steps() = Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    listOf(PosR.string.pos_sign_in, PosR.string.ss_title, R.string.fnb_step_open).forEachIndexed { i, text ->
        PosText("0${i + 1}  ${stringResource(text)}", TextRole.SecondarySub)
    }
}

/** 右边的表单：标题、栏位可卷动，主按钮固定在底部，键盘弹出时停在键盘上方 */
@Composable
internal fun AuthPanel(
    heading: String, primary: AuthAction?, sub: String? = null, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        PosTopBar("", onBack = onBack)
        Column(
            Modifier.weight(1f).widthIn(max = FormWidth).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = PosDims.pageH, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(PosDims.gap),
        ) {
            PosText(heading, TextRole.Title)
            sub?.let { PosText(it, TextRole.BodySub) }
            content()
        }
        primary?.let { a ->
            Box(Modifier.widthIn(max = FormWidth)) {
                ActionBar { PosButton(a.text, a.onClick, Modifier.fillMaxWidth(), loading = a.loading, loadingText = a.loadingText, enabled = a.enabled) }
            }
        }
    }
}

private val FormWidth = 400.dp

internal class AuthAction(val text: String, val loading: Boolean = false, val loadingText: String? = null, val enabled: Boolean = true, val onClick: () -> Unit)
