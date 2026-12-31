package ai.neargo.pos.fnb.ui.kit.page

import ai.neargo.pos.core.designsystem.components.ActionBar
import ai.neargo.pos.core.designsystem.components.BrandMark
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosSkeleton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.PosTopBar
import ai.neargo.pos.core.designsystem.components.SegmentedControl
import ai.neargo.pos.core.designsystem.components.SkeletonShape
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.TopBarAction
import ai.neargo.pos.core.designsystem.theme.LocalOnDark
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.WideBreak
import ai.neargo.pos.core.designsystem.wide.WideWorkbench
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SidePane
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * 流程页：登入、选店、换人、开班交班这种「一步接一步」的页。两个骨架：
 * - [FormPage] 单栏的表单：标题、栏位、最下面一颗主按钮；
 * - [StepPage] 分步的流程：一边是这一步要做的事，另一边是摘要和按钮。
 * 各页原来不一样的地方都留成参数，没有统一。
 */

/** 流程页的几个限宽。原来各页自己写的数字，原样收在这里 */
internal object FlowWidth {
    /** 登入那几步的表单栏 */
    val Form = 400.dp
    /** 登入的右栏；嵌在别的页里的表单（我的 PIN） */
    val Panel = 480.dp
    /** 开班填备用金那一栏 */
    val Step = 560.dp
}

/**
 * 整屏流程页的顶栏：左边返回和页名，右边一个文字动作，或连线状态。
 * [onBack] 不给就没有返回；[action] 和 [status] 不会同时给。
 * 在店里的流程页（班次、日结）顶栏由外壳画，不用这个。
 */
internal class FlowHead(
    val title: String = "", val onBack: (() -> Unit)? = null,
    val action: String? = null, val onAction: () -> Unit = {}, val status: (@Composable () -> Unit)? = null,
)

@Composable
private fun FlowHeadBar(head: FlowHead) = PosTopBar(
    head.title, onBack = head.onBack, actionText = head.action, onAction = head.onAction.takeIf { head.action != null },
    actions = listOfNotNull(head.status?.let { s -> TopBarAction.content("") { s() } }),
)

/** 整屏的流程页：灰底，上面顶栏，下面内容 */
@Composable
private fun FlowScreen(head: FlowHead, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(Pos.colors.bg).safeDrawingPadding()) { FlowHeadBar(head); content() }

/** 表单最下面那颗主按钮 */
internal class FormAction(
    val text: String, val loading: Boolean = false, val loadingText: String? = null, val enabled: Boolean = true, val onClick: () -> Unit,
)

/** 宽屏左边那一栏说明：大标题、一句话、这个流程有哪几步 */
internal class FormStory(val title: String, val sub: String, val steps: List<String>)

/**
 * 表单页的外框（登入、忘记密码、被锁）：宽屏左边是深色的 [story]，右边限宽的一栏放表单；
 * 窄于 960dp 只留表单，[status]（连线状态）移到表单上面。
 */
@Composable
internal fun FormFrame(story: FormStory, status: @Composable () -> Unit, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Pos.colors.surface)) {
        if (WideBreak.isTwoPane(maxWidth)) Row(Modifier.fillMaxSize()) {
            StoryPane(story, status, Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.width(FlowWidth.Panel).fillMaxHeight().safeDrawingPadding()) { content() }
        } else Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 16.dp)) { status() }
            Box(Modifier.weight(1f).widthIn(max = FlowWidth.Panel)) { content() }
        }
    }
}

@Composable
private fun StoryPane(story: FormStory, status: @Composable () -> Unit, modifier: Modifier) {
    val c = Pos.colors
    CompositionLocalProvider(LocalOnDark provides true) {
        Column(
            modifier.background(Brush.verticalGradient(listOf(c.dk1, c.dk2))).safeDrawingPadding().padding(48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BrandMark()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                PosText(story.title, TextRole.AmountM)
                PosText(story.sub, TextRole.BodySub)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                story.steps.forEachIndexed { i, text -> PosText("0${i + 1}  $text", TextRole.SecondarySub) }
            }
            status()
        }
    }
}

/**
 * 单栏的表单页，放在 [FormFrame] 里：顶栏只有返回（[onBack] 不给就没有），
 * 下面限宽置中的一栏是 [heading]、[sub] 和栏位，放不下自己捲；
 * [primary] 固定在最下面，键盘弹出时停在键盘上方，不给就没有按钮（选身份、滑块）。
 */
@Composable
internal fun FormPage(
    heading: String, primary: FormAction?, sub: String? = null, onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        FlowHeadBar(FlowHead(onBack = onBack))
        Column(
            Modifier.weight(1f).widthIn(max = FlowWidth.Form).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = PosDims.pageH, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(PosDims.gap),
        ) {
            PosText(heading, TextRole.Title)
            sub?.let { PosText(it, TextRole.BodySub) }
            content()
        }
        primary?.let { a -> Box(Modifier.widthIn(max = FlowWidth.Form)) { ActionBar { FormButton(a) } } }
    }
}

@Composable
private fun FormButton(a: FormAction) =
    PosButton(a.text, a.onClick, Modifier.fillMaxWidth(), loading = a.loading, loadingText = a.loadingText, enabled = a.enabled)

/**
 * 单栏页的另一种，整屏铺开（选门店）：不放进 [FormFrame]，灰底，顶栏有页名；
 * 内容不限宽、不捲（里面是自己会捲的格子），标题、读取中、读不到都由内容自己画。
 */
@Composable
internal fun FormPage(head: FlowHead, content: @Composable ColumnScope.() -> Unit) = FlowScreen(head) {
    val pad = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
    Column(pad, verticalArrangement = Arrangement.spacedBy(PosDims.gap), content = content)
}

/** 嵌在别的页里的表单栏（我的 PIN）：限宽、靠左，放不下自己捲；按钮跟在栏位后面一起捲，不固定在底部 */
@Composable
internal fun FormColumn(width: Dp = FlowWidth.Panel, content: @Composable ColumnScope.() -> Unit) =
    PaneColumn(Modifier.widthIn(max = width), content)

/**
 * 分步的流程页（开班、当班、交班报表、日结）：主区是这一步要做的事 [main]，
 * 右栏上面是摘要 [side]（放不下自己捲），[buttons] 一直在右栏最下面。
 * 窄于 960dp 右栏收起：主区下面只剩 [narrow] 和 [buttons]，[side] 不画；少不了的摘要由各页放进 [narrow] 或主区。
 * [tabs] 这一步里再分几件事（点钞、现金进出）：一排分页占满主区的宽，[main] 在它下面。
 * [main] 里用 [StepColumn]、[StepColumns] 排。顶栏由外壳画。
 */
@Composable
internal fun StepPage(
    side: @Composable ColumnScope.() -> Unit,
    buttons: @Composable ColumnScope.() -> Unit,
    narrow: @Composable ColumnScope.() -> Unit = {},
    tabs: PageTabs? = null,
    main: @Composable () -> Unit,
) = WideWorkbench(
    side = { SidePane(buttons, side) },
    summary = { Column(verticalArrangement = Arrangement.spacedBy(PosDims.gap)) { narrow(); buttons() } },
) {
    if (tabs == null) main() else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        SegmentedControl(tabs.labels, tabs.selected, tabs.onSelect, Modifier.fillMaxWidth())
        Box(Modifier.weight(1f)) { main() }
    }
}

/**
 * 分步流程页的另一种，整屏（离线换人）：自己带顶栏，左边 [main] 是要选的，右边一张卡 [card] 做这一步。
 * 左右对半，窄屏也不收；卡里的内容置中，放不下自己捲。没有固定在底部的按钮。
 */
@Composable
internal fun StepPage(head: FlowHead, card: @Composable ColumnScope.() -> Unit, main: @Composable () -> Unit) = FlowScreen(head) {
    Row(Modifier.weight(1f).padding(PosDims.gap), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        Column(Modifier.weight(1f)) { main() }
        PosCard(Modifier.weight(1f).fillMaxHeight()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), content = card,
            )
        }
    }
}

/** 流程页还在读：整页画骨架，不画两栏 */
@Composable
internal fun StepLoading() = PosSkeleton(SkeletonShape.Detail)

/** 这一步的内容排成一栏，放不下自己捲。[width] 给了就限宽、置中（开班），不给就占满主区 */
@Composable
internal fun StepColumn(width: Dp? = null, content: @Composable ColumnScope.() -> Unit) {
    if (width == null) PaneColumn(Modifier.fillMaxSize(), content)
    else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { PaneColumn(Modifier.widthIn(max = width), content) }
}

/** 这一步分左右两栏，各自捲；窄屏也不接成一栏（kit 的 TwoPanes 会接）。[leftWeight] 是左栏对右栏的宽度比 */
@Composable
internal fun StepColumns(leftWeight: Float = 1f, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) =
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PosDims.gap)) {
        PaneColumn(Modifier.weight(leftWeight).fillMaxHeight(), left)
        PaneColumn(Modifier.weight(1f).fillMaxHeight(), right)
    }
