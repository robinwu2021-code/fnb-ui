package ai.neargo.pos.fnb.ui.kit

import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.LocalTwoPane
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 一栏内容，放不下就自己捲 */
@Composable
internal fun PaneColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(PosDims.gap), content = content)

/** 右栏：上面的数字放不下就捲，按钮一直在最下面 */
@Composable
internal fun SidePane(buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(1f).fillMaxWidth(), content)
        buttons()
    }

/** 宽屏左右两栏各自捲；窄屏接成一栏，左边那栏在上 */
@Composable
internal fun TwoPanes(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    if (LocalTwoPane.current) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(1f).fillMaxHeight(), left)
        PaneColumn(Modifier.weight(1f).fillMaxHeight(), right)
    } else PaneColumn(Modifier.fillMaxSize()) { left(); right() }
}
