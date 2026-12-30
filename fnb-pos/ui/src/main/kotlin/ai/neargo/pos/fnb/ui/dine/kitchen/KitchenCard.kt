package ai.neargo.pos.fnb.ui.dine.kitchen

import ai.neargo.pos.feature.dine.takeoutShortNo
import ai.neargo.pos.core.designsystem.components.ButtonKind
import ai.neargo.pos.core.designsystem.components.LocalizedText
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.core.designsystem.components.PosTag
import ai.neargo.pos.core.designsystem.components.PosText
import ai.neargo.pos.core.designsystem.components.TagSpec
import ai.neargo.pos.core.designsystem.components.TextRole
import ai.neargo.pos.core.designsystem.components.Tone
import ai.neargo.pos.core.designsystem.components.TrailingTags
import ai.neargo.pos.core.designsystem.theme.Pos
import ai.neargo.pos.core.designsystem.theme.PosShapes
import ai.neargo.pos.feature.dine.Delivery
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.KitchenAlertRules
import ai.neargo.pos.feature.dine.KitchenMark
import ai.neargo.pos.feature.dine.KitchenPart
import ai.neargo.pos.feature.dine.KitchenParts
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.Takeout
import ai.neargo.pos.feature.dine.TicketRef
import ai.neargo.pos.feature.dine.b
import ai.neargo.pos.feature.dine.tableId
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val FreshBlue = Color(0xFF2E90FA)

/** 看板上的一张单：哪一桌、等了几分钟、几道菜。整张退掉的只剩「知道了」 */
@Composable
internal fun KitchenCard(s: KitchenScene, t: KitchenTicket) {
    val mark = KitchenAlertRules.mark(t, s.marks); val added = if (mark == KitchenMark.Add) KitchenAlertRules.recent(t, s.marks) else emptySet()
    val frame = when { t.allVoid -> Pos.colors.bad; mark != null -> FreshBlue; else -> null }
    PosCard(if (frame != null) Modifier.border(2.dp, frame, PosShapes.card) else Modifier) {
        KitchenHead(s, t, mark)
        t.lines.forEach { KitchenLine(s, it, it.id in added) }
        if (!t.allVoid) return@PosCard KitchenButtons(s, t)
        PosText(stringResource(DineR.string.dine_kds_void_note), TextRole.Caption)
        PosButton(stringResource(DineR.string.dine_kds_ack), { s.ack(t) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
    }
}

@Composable
private fun KitchenHead(s: KitchenScene, t: KitchenTicket, mark: KitchenMark?) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    val m = DineRules.minutesSince(t.at, s.b.nowMin)
    PosText(t.word(), TextRole.CardTitle, modifier = Modifier.weight(1f))
    if (mark == KitchenMark.New || mark == KitchenMark.Add) FreshTag(stringResource(if (mark == KitchenMark.New) DineR.string.dine_kds_new else DineR.string.dine_kds_add))
    TrailingTags(listOfNotNull(
        if (t.rushed) TagSpec(stringResource(R.string.fnb_dine_rush), Tone.Bad) else null,
        if (t.allVoid) TagSpec(stringResource(R.string.fnb_dine_ln_void), Tone.Bad) else TagSpec(stringResource(R.string.fnb_dine_min_n, m), if (m >= SLOW_MIN) Tone.Warn else Tone.Neutral),
    ))
}

private const val SLOW_MIN = 10

/** 单从哪来；桌号、外带号后端没给全的照它写的 */
@Composable
internal fun KitchenTicket.word(): String = when (val r = ref) {
    is TicketRef.Table -> stringResource(R.string.fnb_dine_table_no, r.tableId)
    is TicketRef.Takeout -> stringResource(R.string.fnb_dine_takeout) + " " + takeoutShortNo(r.no)
    else -> source
}

@Composable
private fun FreshTag(text: String) = Box(Modifier.height(20.dp).background(FreshBlue.copy(alpha = .12f), PosShapes.pill).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
    LocalizedText(text, style = Pos.type.badge, color = FreshBlue, maxLines = 1)
}

/** 一道菜；套餐只写归这一站的那几样。字比别页大一级，站着也看得到 */
@Composable
private fun KitchenLine(s: KitchenScene, l: OrderLine, fresh: Boolean) {
    val parts = KitchenParts.shown(l, s.ui.parts[l.id]); val void = l.state == LineState.Void
    if (parts.isEmpty()) {
        val opt = DineRules.optionText(s.b.menu, l.pick); val redo = if (void) 0 else s.ui.remaking[l.id] ?: 0
        return KitchenDish("${DineFloorRules.lineName(s.b.menu, l)} ×${l.pick.qty}", opt, void, l.state == LineState.Cooking, redo, fresh)
    }
    parts.forEach { p -> KitchenDish("${p.title} ×${p.qty}", KitchenParts.note(p, l), void, l.state == LineState.Cooking, if (void) 0 else p.redo, fresh) }
    ComboNote(l, parts)
}

@Composable
private fun KitchenDish(text: String, note: String, void: Boolean, cooking: Boolean, redo: Int, fresh: Boolean) = Column(Modifier.padding(vertical = 3.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LocalizedText(
            text, Modifier.weight(1f, fill = false), style = Pos.type.body.copy(fontSize = 18.sp, lineHeight = 24.sp, textDecoration = if (void) TextDecoration.LineThrough else null),
            color = if (void) Pos.colors.sub else Pos.colors.ink,
        )
        if (cooking) PosTag(stringResource(R.string.fnb_dine_ln_cooking), tone = Tone.Warn)
        if (fresh) FreshTag(stringResource(DineR.string.dine_kds_add))
        if (redo > 0) PosTag(stringResource(DineR.string.dine_kds_remake_n, redo), tone = Tone.Bad)
    }
    if (note.isNotBlank()) PosText(note, TextRole.SecondarySub)
}

/** 同一份套餐的其余菜用小字写在下面 */
@Composable
private fun ComboNote(l: OrderLine, parts: List<KitchenPart>) {
    val sets = parts.firstNotNullOfOrNull { it.sets } ?: l.pick.qty; val rest = KitchenParts.rest(parts).joinToString(" · "); val many = parts.size > 1
    val head = if (sets > 1) stringResource(if (many) DineR.string.dine_kds_same_n else DineR.string.dine_kds_set_n, sets) else stringResource(if (many) DineR.string.dine_kds_same else DineR.string.dine_kds_set)
    PosText(if (rest.isEmpty()) head else stringResource(if (many) DineR.string.dine_kds_same_rest else DineR.string.dine_kds_set_rest, head, rest), TextRole.Caption)
}

@Composable
private fun KitchenButtons(s: KitchenScene, t: KitchenTicket) = Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val c = s.c; val on = !s.busy; val half = Modifier.weight(1f); val ours = t.ref !is TicketRef.Delivery
    if (ours && s.canRemake) PosButton(stringResource(DineR.string.dine_kds_trouble), { c.troubleSheet(t) }, kind = ButtonKind.Secondary, enabled = on)
    else if (ours && s.canShort && t.hasWaiting) PosButton(stringResource(R.string.fnb_dine_ln_short), { c.shortSheet(t) }, kind = ButtonKind.Secondary, enabled = on)
    if (t.hasWaiting) PosButton(stringResource(R.string.fnb_dine_kds_start), { c.start(t) }, half, kind = ButtonKind.Secondary, enabled = on)
    PosButton(stringResource(R.string.fnb_dine_kds_done), { c.done(t) }, half, enabled = on)
}
