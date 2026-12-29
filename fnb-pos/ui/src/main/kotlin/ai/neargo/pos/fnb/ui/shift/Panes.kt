package ai.neargo.pos.fnb.ui.shift

import ai.neargo.pos.core.designsystem.theme.PosDims
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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

/** 两栏并排时各占一半高度全满 */
internal val halfPane = Modifier.fillMaxHeight()
