package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.access.allows
import ai.neargo.pos.core.common.NetworkStatus
import ai.neargo.pos.core.designsystem.components.EmptyState
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosNotice
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingCheck
import ai.neargo.pos.core.designsystem.theme.CardPadding
import ai.neargo.pos.core.ui.rememberAccess
import ai.neargo.pos.feature.dine.DineActions
import ai.neargo.pos.feature.dine.DineBoard
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.LineBlock
import ai.neargo.pos.feature.dine.LiveBoard
import ai.neargo.pos.feature.dine.OFFLINE_HINT
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.RegroupController
import ai.neargo.pos.feature.dine.RegroupGate
import ai.neargo.pos.feature.dine.RegroupKind
import ai.neargo.pos.feature.dine.RegroupMiss
import ai.neargo.pos.feature.dine.RegroupRules
import ai.neargo.pos.feature.dine.RegroupUi
import ai.neargo.pos.feature.dine.RegroupWhy
import ai.neargo.pos.feature.dine.TableOrder
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.feature.dine.o
import ai.neargo.pos.feature.dine.of
import ai.neargo.pos.feature.dine.ready
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.print.rememberNotify
import ai.neargo.pos.fnb.ui.staff.LocalGate
import ai.neargo.pos.starter.rememberController
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import org.koin.compose.koinInject

/** 贈送、併台、拆單三页共用的资料 */
internal class RegroupScene(val c: RegroupController, val b: DineBoard, val o: TableOrder, val ui: RegroupUi) {
    val picks: Map<String, Int> get() = c.picks(ui)
    val target: String? get() = c.target(ui)
}

/** 一页的文字：[go] 按钮写什么，[unsure] 结果不明时怎么说 */
internal class RegroupText(val title: String, val unsure: String, val go: @Composable (RegroupScene) -> String)

/** 做完、取消都回这张桌。别人改过桌单会先提醒；结果不明时只能再查，不能换内容重送 */
@Composable
internal fun RegroupPage(nav: DineNav, table: String, kind: RegroupKind, text: RegroupText, side: @Composable (RegroupScene) -> Unit, main: @Composable (RegroupScene) -> Unit) {
    val c = rememberRegroup(nav, table, kind)
    ReloadOnResume(table) { c.reload() }
    LiveBoard(c::show)
    val ui by c.ui.collectAsState(); val load by c.load.collectAsState(); val busy by c.busy.collectAsState()
    val b = load.ready; val o = b?.orders?.get(table)
    val s = if (b != null && o != null) RegroupScene(c, b, o, ui) else null
    val stop = if (s != null && kind == RegroupKind.Merge) RegroupRules.stop(s.b, table, s.o) else null
    val ready = s != null && !s.o.settling && !s.o.linesMissing && stop == null
    DinePage(text.title, { nav.select(table) }, load, { c.reload() }, side = { if (s != null && ready) side(s) }, buttons = {
        if (s != null && ready) PosButton(if (ui.unsure) stringResource(DineR.string.dine_regroup_recheck) else text.go(s), c::submit, Modifier.fillMaxWidth(), enabled = rememberOnline(), loading = busy)
    }) {
        RegroupNotices(c, s)
        if (s == null) EmptyState(stringResource(R.string.fnb_dine_table_gone), icon = "grid") else if (ready || stop != null) main(s)
    }
    if (ui.unsureOpen) PosSheet(c::closeUnsure, title = text.title) {
        PosNotice(text.unsure, tone = Tone.Warn, icon = "clock")
        PosButton(stringResource(DineR.string.dine_regroup_recheck), c::submit, Modifier.fillMaxWidth(), loading = busy)
    }
}

@Composable
private fun RegroupNotices(c: RegroupController, s: RegroupScene?) {
    if (!rememberOnline()) PosNotice(OFFLINE_HINT, tone = Tone.Warn, icon = "wifix")
    if (s == null) return
    if (s.ui.stale) PosNotice(stringResource(DineR.string.dine_regroup_stale), tone = Tone.Warn, icon = "refresh")
    if (s.o.settling) PosNotice(stringResource(R.string.fnb_dine_settling_note), tone = Tone.Warn, icon = "lock")
    else if (s.o.linesMissing) PosNotice(stringResource(R.string.fnb_dine_lines_missing), tone = Tone.Warn, actionText = stringResource(R.string.fnb_dine_reload), onAction = { c.reload() })
}

@Composable
private fun rememberRegroup(nav: DineNav, table: String, kind: RegroupKind): RegroupController {
    val notify = rememberNotify(); val say = rememberSay(); val staff = rememberStaffName(); val net = koinInject<NetworkStatus>()
    val gate = if (kind == RegroupKind.Gift) rememberGiftGate() else rememberMergeGate(kind)
    return rememberController(table, kind) { scope -> RegroupController(get(), scope, notify, table, kind, gate, { net.online.value }, staff) { said -> say(said); nav.select(table) } }.guarded()
}

/** 赠送、撤销要「改价」权限，没有的请店长当场授权 */
@Composable
internal fun rememberGiftGate(): RegroupGate {
    val able by rememberUpdatedState(rememberAccess().allows(DineActions.Discount)); val ask by rememberUpdatedState(rememberApprove())
    val label = stringResource(DineR.string.dine_gift_title)
    return remember(label) { RegroupGate({ !able }) { detail, ok -> ask(DineActions.Discount, label, detail, null) { ok(it?.grantNo) } } }
}

/** 併台、拆單后端不收授权单：没权限的要有权限的人自己登入来做 */
@Composable
private fun rememberMergeGate(kind: RegroupKind): RegroupGate {
    val able by rememberUpdatedState(rememberAccess().allows(DineActions.MergeTables)); val gate by rememberUpdatedState(LocalGate.current)
    val label = stringResource(if (kind == RegroupKind.Merge) DineR.string.dine_merge_title else DineR.string.dine_split_title)
    return remember(label) { RegroupGate({ !able }, { !able }) { _, ok -> gate.guard(DineActions.MergeTables, label = label) { ok(null) } } }
}

/** 选份数；论斤的只能整道 */
@Composable
internal fun RegroupLines(s: RegroupScene, blocked: @Composable (LineBlock) -> String) {
    val parts = s.o.lines.filter { it.live }.flatMap { it.parts() }
    if (parts.isEmpty()) return EmptyState(stringResource(R.string.fnb_dine_no_dish), icon = "note")
    PosCard(padding = CardPadding.List) {
        parts.forEachIndexed { i, l ->
            val stop = RegroupRules.block(s.c.kind, l); val last = i == parts.lastIndex
            if (stop != null) PosListItem("${DineFloorRules.lineName(s.b.menu, l)} ×${l.pick.qty}", subtitle = blocked(stop), enabled = false, divider = !last)
            else RegroupLine(s, l, last)
        }
    }
}

@Composable
private fun RegroupLine(s: RegroupScene, l: OrderLine, last: Boolean) {
    val n = s.picks[l.id] ?: 0
    val much = if (l.weighed) stringResource(DineR.string.dine_regroup_whole) else stringResource(DineR.string.dine_regroup_portions, l.pick.qty)
    PosListItem(
        DineFloorRules.lineName(s.b.menu, l), divider = !last,
        subtitle = listOfNotNull(DineRules.optionText(s.b.menu, l.pick).ifBlank { null }, much, DineRules.lineAmount(s.b.menu, l)?.format()).joinToString(" · "),
        onClick = if (l.weighed) ({ s.c.pick(l.id, 1 - n) }) else null,
        trailing = { if (l.weighed) TrailingCheck(n > 0) else QuantityStepper(n, { s.c.pick(l.id, it) }, max = l.pick.qty) },
    )
}

@Composable
internal fun Miss(s: RegroupScene, m: RegroupMiss, text: Int) { if (s.ui.miss == m) PosNotice(stringResource(text), tone = Tone.Bad) }

/** 为什么要这样做；三页都要写 */
@Composable
internal fun RegroupWhyPart(s: RegroupScene) {
    WhyField(RegroupWhy.of(s.c.kind), s.ui.why, s.ui.other, s.ui.miss == RegroupMiss.Why, s.c::why, s.c::other)
    if (s.c.needsManager) PosNotice(stringResource(if (s.c.ownAccountOnly) DineR.string.dine_regroup_own_account else DineR.string.dine_regroup_manager), tone = Tone.Warn, icon = "lock")
}

@Composable
internal fun WhyField(all: List<RegroupWhy>, why: RegroupWhy?, other: String, missing: Boolean, onWhy: (RegroupWhy) -> Unit, onOther: (String) -> Unit, title: Int = DineR.string.dine_gift_why) {
    GroupTitle(stringResource(title))
    ChipFlow { all.forEach { SmallChip(stringResource(it.label), why == it) { onWhy(it) } } }
    val error = if (missing) stringResource(DineR.string.dine_regroup_why_missing) else null
    if (why == RegroupWhy.Other) PosTextField(other, onOther, hint = stringResource(DineR.string.dine_regroup_why_hint), error = error) else error?.let { PosNotice(it, tone = Tone.Bad) }
}
