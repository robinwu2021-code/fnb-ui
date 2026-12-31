package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.common.AppFailure
import ai.neargo.pos.core.common.FailureKind
import ai.neargo.pos.core.common.Load
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.theme.PosDims
import ai.neargo.pos.core.designsystem.wide.LocalTwoPane
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.ReleaseReason
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.ButtonPair
import ai.neargo.pos.fnb.ui.kit.ChipLine
import ai.neargo.pos.fnb.ui.kit.DayNav
import ai.neargo.pos.fnb.ui.kit.ListCard
import ai.neargo.pos.fnb.ui.kit.LoadPane
import ai.neargo.pos.fnb.ui.kit.LockNotice
import ai.neargo.pos.fnb.ui.kit.MoreButton
import ai.neargo.pos.fnb.ui.kit.PaneColumn
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.SideHint
import ai.neargo.pos.fnb.ui.kit.SidePane
import ai.neargo.pos.fnb.ui.kit.SmallChip
import ai.neargo.pos.fnb.ui.kit.TwoPanes
import ai.neargo.pos.fnb.ui.kit.UnsureCheck
import ai.neargo.pos.fnb.ui.kit.WhyField
import ai.neargo.pos.fnb.ui.kit.WhyOther
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private const val PART = "小件"

internal val partScreens = listOf(
    // 这些小件多半用在抽屉和右栏里，照右栏的宽度摆
    KitGalleryScreen(PART, "按钮和选择", "parts-buttons") { Looks(340.dp, buttonPairs + chips + asks) },
    KitGalleryScreen(PART, "原因、日期、清单", "parts-why") { Looks(340.dp, whys + days + lists) },
    KitGalleryScreen(PART, "读取状态", "parts-load") { Looks(400.dp, loads) },
    KitGalleryScreen(PART, "分栏和捲动", "parts-panes") { Looks(400.dp, scrolls + panes) },
)

/** 好几样叠在一起的，中间留页面上平常的间距 */
private fun stack(name: String, show: @Composable () -> Unit) = Look(name) {
    Column(verticalArrangement = Arrangement.spacedBy(PosDims.gapList)) { show() }
}

private val buttonPairs = listOf(
    Look("两颗按钮：平常") { ButtonPair("取消", {}, "確定", {}) },
    Look("两颗按钮：危险的事") { ButtonPair("取消", {}, "退菜", {}, danger = true) },
    Look("两颗按钮：送出中") { ButtonPair("取消", {}, "確定", {}, busy = true) },
    Look("两颗按钮：不能按") { ButtonPair("取消", {}, "確定", {}, enabled = false) },
    Look("还有更早的：平常") { MoreButton(false) {} },
    Look("还有更早的：读取中") { MoreButton(true) {} },
)

private val chips = listOf(
    Look("卡片里一行选择") { PosCard { ChipLine("送單後列印", listOf("不印", "印一張", "印兩張"), 1) {} } },
    Look("小标签：没选") { SmallChip("打翻了", false) {} },
    Look("小标签：选中") { SmallChip("打翻了", true) {} },
    Look("小标签：不能选") { SmallChip("打翻了", false, enabled = false) {} },
)

private val asks = listOf(
    Look("不能改的原因") { LockNotice("結帳中，不能改菜") },
    stack("结果不明，只能再确认") { UnsureCheck("送出去了，還不知道成沒成", "再確認一次", busy = false) {} },
    stack("结果不明：确认中") { UnsureCheck("送出去了，還不知道成沒成", "再確認一次", busy = true) {} },
    stack("结果不明：现在不能确认") { UnsureCheck("送出去了，還不知道成沒成", "再確認一次", busy = false, enabled = false) {} },
)

private fun why(name: String, picked: ReleaseReason?, other: String? = null, missing: Boolean = false) = stack(name) {
    val o = other?.let { WhyOther(it, DineR.string.dine_release_reason_hint) {} }
    val miss = DineR.string.dine_release_reason_missing.takeIf { missing }
    WhyField(DineR.string.dine_release_reason, ReleaseReason.entries, picked, { it.label }, {}, o, miss)
}

private val whys = listOf(
    why("选原因：还没选", null),
    why("选原因：选了", ReleaseReason.entries.first()),
    why("选原因：没选就送出", null, missing = true),
    why("选原因：选了「其他」", ReleaseReason.Other, other = "客人臨時有事"),
    why("选原因：「其他」没写就送出", ReleaseReason.Other, other = "", missing = true),
)

private val today: LocalDate = LocalDate.of(2026, 12, 31)

private val days = listOf(
    Look("日期：今天，不能再往后") { DayNav(today, today) {} },
    Look("日期：昨天") { DayNav(today.minusDays(1), today) {} },
    Look("日期：更早") { DayNav(today.minusDays(9), today) {} },
)

private val lists = listOf(
    Look("清单卡：最后一行没有分隔线") { ListCard(listOf("第一筆", "第二筆", "第三筆")) { x, divider -> PosListItem(x, divider = divider) } },
)

private val scrolls = listOf(
    Look("抽屉里太长的内容：最高 460dp，自己捲") { SheetScroll { Slots("内容", 12) } },
)

private val failed = AppFailure(FailureKind.Network, "transport_error", traceId = "T-0000-GALLERY")

private val loads = listOf(
    Look("读取中") { LoadPane(Load.Loading, {}) {} },
    Look("读不到：给重试") { LoadPane(Load.Failed(failed), {}) {} },
    Look("还没开放") { LoadPane(Load.Failed(failed.copy(kind = FailureKind.Unsupported)), {}) {} },
    Look("有资料：画内容") { LoadPane(Load.Ready(Unit), {}) { Slot("content") } },
    boxed("右栏还没选东西", 200.dp) { SideHint(R.string.fnb_dine_pick_table) },
)

/** 要占满高度的件：给一个固定高的框 */
private fun boxed(name: String, height: Dp, show: @Composable () -> Unit) =
    Look(name) { Box(Modifier.fillMaxWidth().height(height)) { show() } }

private val panes = listOf(
    boxed("一栏：放不下自己捲", 200.dp) { PaneColumn { Slots("内容", 6) } },
    boxed("右栏：按钮一直在最下面", 260.dp) { SidePane({ Slot("buttons") }) { Slots("content", 6) } },
    boxed("两栏：宽屏左右各自捲", 200.dp) { TwoPanesAt(true) },
    boxed("两栏：窄屏接成一栏", 320.dp) { TwoPanesAt(false) },
)

@Composable
private fun TwoPanesAt(wide: Boolean) = CompositionLocalProvider(LocalTwoPane provides wide) {
    TwoPanes({ PosText("left", TextRole.Caption); Slots("左", 2) }, { PosText("right", TextRole.Caption); Slots("右", 2) })
}
