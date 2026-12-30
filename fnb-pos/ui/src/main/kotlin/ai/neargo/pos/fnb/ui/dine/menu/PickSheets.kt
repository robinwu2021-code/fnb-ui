package ai.neargo.pos.fnb.ui.dine.menu

import ai.neargo.pos.core.designsystem.components.ChipFlow
import ai.neargo.pos.core.designsystem.components.GroupTitle
import ai.neargo.pos.core.designsystem.components.PosButton
import ai.neargo.pos.core.designsystem.components.PosListItem
import ai.neargo.pos.core.designsystem.components.PosSheet
import ai.neargo.pos.core.designsystem.components.PosTextField
import ai.neargo.pos.core.designsystem.components.QuantityStepper
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.feature.dine.Dish
import ai.neargo.pos.feature.dine.DineRules
import ai.neargo.pos.feature.dine.DishOption
import ai.neargo.pos.feature.dine.DishOptionGroup
import ai.neargo.pos.feature.dine.OptionKey
import ai.neargo.pos.feature.dine.PickSheet
import ai.neargo.pos.fnb.ui.R
import ai.neargo.pos.fnb.ui.kit.SheetScroll
import ai.neargo.pos.fnb.ui.kit.SmallChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** A4 选规格、加料、口味；套餐选菜；改备注和轮次 */
@Composable
internal fun PickSheets(s: PickScene) {
    when (val sheet = s.ui.sheet) {
        is PickSheet.Options -> s.b.dish(sheet.dishId)?.let { OptionsSheet(s, it, sheet) }
        is PickSheet.Combo -> s.b.dish(sheet.dishId)?.let { ComboSheet(s, it, sheet) }
        is PickSheet.Note -> PickNoteSheet(s, sheet)
        null -> Unit
    }
}

@Composable
private fun OptionsSheet(s: PickScene, d: Dish, x: PickSheet.Options) = PosSheet(s.c::closeSheet, title = d.name) {
    val c = s.c
    SheetScroll {
        if (d.sku.isNotEmpty()) {
            GroupTitle(stringResource(R.string.fnb_dine_spec))
            ChipFlow {
                d.sku.forEach { k ->
                    val left = k.left?.let { " · " + if (it == 0) stringResource(R.string.fnb_dine_soldout) else stringResource(R.string.fnb_dine_left_n, it) }.orEmpty()
                    SmallChip("${k.name} ${k.price.format()}$left", x.sku == k.name && k.left != 0, enabled = k.left != 0) { c.sku(k.name) }
                }
            }
        }
        if (d.addOns.isNotEmpty()) {
            GroupTitle(stringResource(R.string.fnb_dine_addon))
            ChipFlow { d.addOns.forEach { a -> SmallChip("${a.name} +${a.price.yuan}", x.addOns.any { it.name == a.name }) { c.toggleAddOn(a) } } }
        }
        Flavours(d, x.flavour, c::flavour)
        DineRules.groupsOf(d, x.sku).forEach { g -> OptionGroup(g, x.chosen) { id, n -> c.option(g, id, n) } }
        if (d.notes.isNotEmpty()) {
            GroupTitle(stringResource(R.string.fnb_dine_note))
            ChipFlow { d.notes.forEach { n -> SmallChip(n, n in x.notes) { c.toggleNote(n) } } }
        }
    }
    AddRow(x.qty, c::qty, c.optionUnit(x) * x.qty, c::addOptions)
}

@Composable
private fun ComboSheet(s: PickScene, d: Dish, x: PickSheet.Combo) = PosSheet(s.c::closeSheet, title = d.name) {
    val c = s.c
    SheetScroll {
        d.combo.forEach { g ->
            GroupTitle(g.name)
            ChipFlow {
                g.options.forEach { (id, extra) ->
                    val dish = s.b.dish(id); val off = dish == null || dish.soldOut
                    SmallChip((dish?.name ?: id) + if (!extra.isZero) " +${extra.yuan}" else "", !off && x.picks[g.name] == id, enabled = !off) { c.comboPick(g.name, id) }
                }
            }
        }
        Flavours(d, x.flavour, c::flavour)
    }
    AddRow(x.qty, c::qty, (d.price + c.comboExtra(x)) * x.qty, c::addCombo)
}

@Composable
private fun Flavours(d: Dish, chosen: String?, pick: (String) -> Unit) {
    if (d.flavours.isEmpty()) return
    GroupTitle(stringResource(R.string.fnb_dine_flavour))
    ChipFlow { d.flavours.forEach { f -> SmallChip(f, chosen == f) { pick(f) } } }
}

@Composable
private fun AddRow(qty: Int, onQty: (Int) -> Unit, amount: Money, add: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    QuantityStepper(qty, onQty, min = 1)
    PosButton(stringResource(R.string.fnb_dine_put_in, amount.format()), add, Modifier.weight(1f))
}

@Composable
private fun PickNoteSheet(s: PickScene, x: PickSheet.Note) = PosSheet(s.c::closeSheet, title = s.ui.picks.getOrNull(x.index)?.let { DineRules.dishName(s.b.menu, it.dishId) } ?: stringResource(R.string.fnb_dine_note)) {
    val c = s.c
    s.rounds?.let { rounds ->
        GroupTitle(stringResource(R.string.fnb_dine_round_when))
        ChipFlow {
            SmallChip(stringResource(R.string.fnb_dine_round_now), x.round == null) { c.sheetRound(null) }
            rounds.forEach { r -> SmallChip(stringResource(R.string.fnb_dine_round_n, r.seq), x.round == r.no) { c.sheetRound(r.no) } }
        }
    }
    if (s.b.caps.sendNote) PosTextField(x.text, c::noteText, hint = stringResource(R.string.fnb_dine_dish_note_hint))
    PosButton(stringResource(R.string.fnb_dine_save), c::saveNote, Modifier.fillMaxWidth())
}

/** 一个选项组：每项只能选一份的用标签；可以选好几份的用加减 */
@Composable
private fun OptionGroup(g: DishOptionGroup, chosen: Map<OptionKey, Int>, onChange: (String, Int) -> Unit) {
    val rule = when {
        g.min == 1 && g.max == 1 -> stringResource(R.string.fnb_dine_must)
        g.min > 0 && g.min == g.max -> stringResource(R.string.fnb_dine_must_n, g.min)
        g.min > 0 -> stringResource(R.string.fnb_dine_must_range, g.min, g.max)
        // 上限比选项还多，等于不限
        g.max >= g.options.sumOf { it.max } -> null
        else -> stringResource(R.string.fnb_dine_at_most, g.max)
    }
    GroupTitle(listOfNotNull(g.name, rule).joinToString(" · "))
    val label = { o: DishOption -> o.name + if (!o.price.isZero) " +${o.price.yuan}" else "" }
    // 组内最多一份时，每项当然也只能一份
    val (single, multi) = g.options.partition { it.off || it.max <= 1 || g.max <= 1 }
    if (single.isNotEmpty()) ChipFlow {
        single.forEach { o -> val on = (chosen[OptionKey(g.id, o.id)] ?: 0) > 0; SmallChip(label(o), on && !o.off, enabled = !o.off) { onChange(o.id, if (on) 0 else 1) } }
    }
    if (multi.isNotEmpty()) Column {
        multi.forEachIndexed { i, o -> PosListItem(label(o), divider = i < multi.lastIndex, trailing = { QuantityStepper(chosen[OptionKey(g.id, o.id)] ?: 0, { onChange(o.id, it) }, max = o.max) }) }
    }
}
