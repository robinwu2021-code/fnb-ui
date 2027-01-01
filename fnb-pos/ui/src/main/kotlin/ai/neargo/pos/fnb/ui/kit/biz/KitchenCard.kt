package ai.neargo.pos.fnb.ui.kit.biz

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
import ai.neargo.pos.feature.dine.DineFloorRules
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.feature.dine.KitchenMark
import ai.neargo.pos.feature.dine.KitchenPart
import ai.neargo.pos.feature.dine.KitchenParts
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.OrderLine
import ai.neargo.pos.feature.dine.R as DineR
import ai.neargo.pos.feature.dine.TicketRef
import ai.neargo.pos.feature.dine.takeoutShortNo
import ai.neargo.pos.fnb.ui.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 这个件里还没能换成设计令牌的两样，脚手架没有同值的，先照原值留着，等人定（换哪个、或请脚手架加）：
 * - 「新来的」那种蓝 [FreshBlue]：框、标签的字、标签的底（12% 透明）都用它。脚手架只有同一种蓝的 10% 淡底 Pos.colors.infoT，
 *   没有不透明的；色调 Tone 里也没有「信息蓝」这一种，所以标签不能直接用 PosTag
 * - 菜名的字 [dishStyle]：正文放大到 18sp、行高 24sp。最接近的文字角色是「对话框标题 18」，但它是中等字重、行高 27sp
 */
private val FreshBlue = Color(0xFF2E90FA)

/** 等到这么多分钟，时间标签变橙色 */
private const val SLOW_MIN = 10

/**
 * 一张票现在的样子里，票本身看不出来、要看板告诉它的：
 * - [menu] 查菜名、规格口味
 * - [waited] 等了几分钟，到 10 分钟那个标签变橙色
 * - [mark] 还没人看过的变动，有就画蓝框：新单、加菜另在桌号旁边标出来，有菜退了只有框。null＝都看过了
 * - [added] 这次加的菜（菜品行 id），那几行行尾标「加菜」
 * - [parts] 套餐的菜品行 → 归这一站做的几样：有就一样一行、下面写同一份套餐还有什么；没有照旧写套餐名
 * - [remaking] 菜品行 → 正在重做的份数（不拆的菜用；拆开的套餐看每一样自己的）
 * - [busy] 有事正在送出，按钮先不给按
 */
internal class KitchenLook(
    val menu: List<Dish>, val waited: Int, val mark: KitchenMark? = null, val added: Set<String> = emptySet(),
    val parts: Map<String, List<KitchenPart>> = emptyMap(), val remaking: Map<String, Int> = emptyMap(), val busy: Boolean = false,
)

/**
 * 这一站的人能做的事，整块看板共用一份。票下面那一排按钮：
 * - 左边一颗看权限：[canRemake] 能报出品问题就给「出品問題」；不能、但 [canShort] 能报缺货，而且还有没动手的菜，给「缺貨」。外送单两个都不给
 * - 「開始製作」：还有没动手的菜才有；「完成」一直有
 * - 整张退掉的票没有这一排，只有「知道了」（[ack]）
 */
internal class KitchenActions(
    val canRemake: Boolean, val canShort: Boolean,
    val start: (KitchenTicket) -> Unit, val done: (KitchenTicket) -> Unit,
    val trouble: (KitchenTicket) -> Unit, val short: (KitchenTicket) -> Unit, val ack: (KitchenTicket) -> Unit,
)

/**
 * 厨房票（U6）：看板上的一张单，从上到下是哪一桌和等了多久、一道一道的菜、能做的事。
 * - [t] 这张单。有菜被催的标红色「催菜」；整张退掉的画红框、标「已退」，只剩一句「不用做」和「知道了」
 * - [look] 见 [KitchenLook]；[on] 见 [KitchenActions]
 */
@Composable
internal fun KitchenCard(t: KitchenTicket, look: KitchenLook, on: KitchenActions) {
    val frame = when { t.allVoid -> Pos.colors.bad; look.mark != null -> FreshBlue; else -> null }
    PosCard(if (frame != null) Modifier.border(2.dp, frame, PosShapes.card) else Modifier) {
        KitchenHead(t, look)
        t.lines.forEach { KitchenLine(it, look) }
        if (!t.allVoid) return@PosCard KitchenButtons(t, look.busy, on)
        PosText(stringResource(DineR.string.dine_kds_void_note), TextRole.Caption)
        PosButton(stringResource(DineR.string.dine_kds_ack), { on.ack(t) }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
    }
}

@Composable
private fun KitchenHead(t: KitchenTicket, look: KitchenLook) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PosText(t.word(), TextRole.CardTitle, modifier = Modifier.weight(1f))
        when (look.mark) {
            KitchenMark.New -> FreshTag(stringResource(DineR.string.dine_kds_new))
            KitchenMark.Add -> FreshTag(stringResource(DineR.string.dine_kds_add))
            KitchenMark.Void, null -> Unit
        }
        TrailingTags(listOfNotNull(
            if (t.rushed) TagSpec(stringResource(R.string.fnb_dine_rush), Tone.Bad) else null,
            if (t.allVoid) TagSpec(stringResource(R.string.fnb_dine_ln_void), Tone.Bad)
            else TagSpec(stringResource(R.string.fnb_dine_min_n, look.waited), if (look.waited >= SLOW_MIN) Tone.Warn else Tone.Neutral),
        ))
    }

/** 单从哪来；桌号、外带号后端没给全的照它写的 */
@Composable
internal fun KitchenTicket.word(): String = when (val r = ref) {
    is TicketRef.Table -> stringResource(R.string.fnb_dine_table_no, r.tableId)
    is TicketRef.Takeout -> stringResource(R.string.fnb_dine_takeout) + " " + takeoutShortNo(r.no)
    else -> source
}

/** 「新單」「加菜」的蓝色标签，形状和 PosTag 一样 */
@Composable
private fun FreshTag(text: String) = Box(
    Modifier.height(20.dp).background(FreshBlue.copy(alpha = .12f), PosShapes.pill).padding(horizontal = 8.dp),
    contentAlignment = Alignment.Center,
) {
    LocalizedText(text, style = TextRole.Badge.style, color = FreshBlue, maxLines = 1)
}

/** 一道菜；套餐只写归这一站的那几样，同一份套餐的其余菜用小字写在下面 */
@Composable
private fun KitchenLine(l: OrderLine, look: KitchenLook) {
    val parts = KitchenParts.shown(l, look.parts[l.id]); val void = l.state == LineState.Void
    val cooking = l.state == LineState.Cooking; val fresh = l.id in look.added
    if (parts.isEmpty()) {
        val name = "${DineFloorRules.lineName(look.menu, l)} ×${l.pick.qty}"; val redo = if (void) 0 else look.remaking[l.id] ?: 0
        return KitchenDish(name, DineRules.optionText(look.menu, l.pick), void, cooking, redo, fresh)
    }
    parts.forEach { p -> KitchenDish("${p.title} ×${p.qty}", KitchenParts.note(p, l), void, cooking, if (void) 0 else p.redo, fresh) }
    ComboNote(l, parts)
}

/**
 * 票上的一行菜：[text] 菜名和份数，[note] 规格口味和备注（空的不占位置）。字比别页大一级，站着也看得到。
 * [void] 已退：划线、变灰；[cooking] 已经在做，标「製作中」；[fresh] 这次加的，标「加菜」；[redo] 大于 0＝有几份要重做
 */
@Composable
internal fun KitchenDish(
    text: String, note: String, void: Boolean = false, cooking: Boolean = false, redo: Int = 0, fresh: Boolean = false,
) = Column(Modifier.padding(vertical = 3.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val color = if (void) Pos.colors.sub else Pos.colors.ink
        LocalizedText(text, Modifier.weight(1f, fill = false), style = dishStyle(void), color = color)
        if (cooking) PosTag(stringResource(R.string.fnb_dine_ln_cooking), tone = Tone.Warn)
        if (fresh) FreshTag(stringResource(DineR.string.dine_kds_add))
        if (redo > 0) PosTag(stringResource(DineR.string.dine_kds_remake_n, redo), tone = Tone.Bad)
    }
    if (note.isNotBlank()) PosText(note, TextRole.SecondarySub)
}

@Composable
private fun dishStyle(void: Boolean): TextStyle =
    TextRole.Body.style.copy(fontSize = 18.sp, lineHeight = 24.sp, textDecoration = if (void) TextDecoration.LineThrough else null)

/** 同一份套餐的其余菜用小字写在下面 */
@Composable
private fun ComboNote(l: OrderLine, parts: List<KitchenPart>) {
    val sets = parts.firstNotNullOfOrNull { it.sets } ?: l.pick.qty; val rest = KitchenParts.rest(parts).joinToString(" · ")
    val many = parts.size > 1
    val head = if (sets > 1) stringResource(if (many) DineR.string.dine_kds_same_n else DineR.string.dine_kds_set_n, sets)
        else stringResource(if (many) DineR.string.dine_kds_same else DineR.string.dine_kds_set)
    val with = if (many) DineR.string.dine_kds_same_rest else DineR.string.dine_kds_set_rest
    PosText(if (rest.isEmpty()) head else stringResource(with, head, rest), TextRole.Caption)
}

@Composable
private fun KitchenButtons(t: KitchenTicket, busy: Boolean, on: KitchenActions) {
    val can = !busy; val ours = t.ref !is TicketRef.Delivery; val second = ButtonKind.Secondary
    val trouble = stringResource(DineR.string.dine_kds_trouble); val short = stringResource(R.string.fnb_dine_ln_short)
    val lead: (@Composable () -> Unit)? =
        if (ours && on.canRemake) ({ PosButton(trouble, { on.trouble(t) }, kind = second, enabled = can) })
        else if (ours && on.canShort && t.hasWaiting) ({ PosButton(short, { on.short(t) }, kind = second, enabled = can) })
        else null
    LeadRow(Modifier.fillMaxWidth().padding(top = 6.dp), 8.dp, lead) {
        val half = Modifier.weight(1f)
        if (t.hasWaiting) PosButton(stringResource(R.string.fnb_dine_kds_start), { on.start(t) }, half, kind = second, enabled = can)
        PosButton(stringResource(R.string.fnb_dine_kds_done), { on.done(t) }, half, enabled = can)
    }
}

/**
 * 一排按钮：[lead] 照字的宽度放前面，[rest] 平分剩下的。
 * 字长、卡窄，一排放不下每颗完整的字时（英文「Start」「Done」就被截成「Star」「Don」），[lead] 自己占一行、[rest] 另起一行。
 */
@Composable
private fun LeadRow(modifier: Modifier, gap: Dp, lead: (@Composable () -> Unit)?, rest: @Composable RowScope.() -> Unit) =
    Layout({ lead?.invoke(); Row(horizontalArrangement = Arrangement.spacedBy(gap), content = rest) }, modifier) { ms, c ->
        val space = gap.roundToPx(); val wide = Constraints.fixedWidth(c.maxWidth); val restM = ms.last()
        val leadM = ms.first().takeIf { ms.size > 1 }
            ?: return@Layout restM.measure(wide).let { p -> layout(p.width, p.height) { p.placeRelative(0, 0) } }
        val fits = leadM.maxIntrinsicWidth(c.maxHeight) + space + restM.maxIntrinsicWidth(c.maxHeight) <= c.maxWidth
        val a = leadM.measure(if (fits) Constraints() else wide)
        val b = restM.measure(if (fits) Constraints.fixedWidth(c.maxWidth - a.width - space) else wide)
        if (fits) layout(c.maxWidth, maxOf(a.height, b.height)) { a.placeRelative(0, 0); b.placeRelative(a.width + space, 0) }
        else layout(c.maxWidth, a.height + space + b.height) { a.placeRelative(0, 0); b.placeRelative(0, a.height + space) }
    }
