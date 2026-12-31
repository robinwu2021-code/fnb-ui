package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.fnb.ui.kit.page.FlowHead
import ai.neargo.pos.fnb.ui.kit.page.FlowWidth
import ai.neargo.pos.fnb.ui.kit.page.FormAction
import ai.neargo.pos.fnb.ui.kit.page.FormColumn
import ai.neargo.pos.fnb.ui.kit.page.FormFrame
import ai.neargo.pos.fnb.ui.kit.page.FormPage
import ai.neargo.pos.fnb.ui.kit.page.FormStory
import ai.neargo.pos.fnb.ui.kit.page.PageTabs
import ai.neargo.pos.fnb.ui.kit.page.StepColumn
import ai.neargo.pos.fnb.ui.kit.page.StepColumns
import ai.neargo.pos.fnb.ui.kit.page.StepLoading
import ai.neargo.pos.fnb.ui.kit.page.StepPage
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * 流程页的两种骨架（kit/page/FlowPage.kt）：表单页（登入那几步）、分步页（开班、当班、交班）。
 * 宽屏、窄屏各一屏，整屏铺开、嵌在别的页里、读取中这几种用法摆在窄屏那几屏里。写法同 PageLooks.kt。
 */
internal val flowScreens = listOf(
    KitGalleryScreen(PAGE, "表单页", "page-form") { FormWide() },
    KitGalleryScreen(PAGE, "表单页：窄屏、整屏、嵌在页里", "page-form-narrow") {
        Narrow(
            400.dp, "FormFrame 窄屏：只留表单，status 移到上面" to { FormWide() },
            "FormPage(head)：整屏铺开，不放进 FormFrame" to { FormWhole() }, "FormColumn：嵌在别的页里，限宽靠左" to { FormInside() },
        )
    },
    KitGalleryScreen(PAGE, "分步页", "page-step") { StepWide() },
    KitGalleryScreen(PAGE, "分步页：窄屏", "page-step-narrow") {
        Narrow(620.dp, "右栏收起：主区下面只剩 narrow 和 buttons" to { StepWide() }, "StepColumns：窄屏也不接成一栏" to { StepTwoColumns() })
    },
    KitGalleryScreen(PAGE, "分步页：整屏、读取中", "page-step-whole") {
        Narrow(620.dp, "StepPage(head, card)：自己带顶栏，左右对半" to { StepWhole() }, "StepLoading：还在读" to { StepLoading() })
    },
)

private val status: @Composable () -> Unit = { PosText("status：连线状态", TextRole.Caption) }

@Composable
private fun FormWide() = FormFrame(FormStory("story.title", "story.sub：一句話", listOf("steps 一", "steps 二", "steps 三")), status) {
    FormPage("heading", FormAction("primary：固定在最下面") {}, sub = "sub：一句說明", onBack = {}) { Slots("content：栏位", 3) }
}

@Composable
private fun FormWhole() = FormPage(FlowHead("FlowHead.title", onBack = {}, action = "action")) { Slots("content：不限宽、不捲", 3) }

@Composable
private fun FormInside() = FormColumn(280.dp) { Slots("content：栏位", 2); PosButton("按钮跟着栏位一起捲", {}) }

private val stepTabs = PageTabs(listOf("tabs 一", "tabs 二"), 0) {}

@Composable
private fun StepWide() = StepPage(
    side = { Slots("side：摘要，放不下自己捲", 3) }, buttons = { Slot("buttons：一直在右栏最下面") },
    narrow = { Slot("narrow：窄屏才画，接在主区下面") }, tabs = stepTabs,
) { StepColumn(FlowWidth.Step) { Slots("main：StepColumn(width) 限宽置中", 4) } }

@Composable
private fun StepTwoColumns() = StepPage(side = { Slot("side：不画") }, buttons = { Slot("buttons") }) {
    StepColumns(left = { Slots("left", 3) }, right = { Slots("right", 3) })
}

@Composable
private fun StepWhole() = StepPage(
    FlowHead("FlowHead.title", status = status),
    card = { PosText("card：做这一步的卡，内容置中", TextRole.BodySub); PosButton("card 里的按钮", {}) },
) { StepColumn { Slots("main：StepColumn 占满这一边", 4) } }
