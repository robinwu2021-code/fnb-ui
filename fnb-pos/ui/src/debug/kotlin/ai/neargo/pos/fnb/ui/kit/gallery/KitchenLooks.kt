package ai.neargo.pos.fnb.ui.kit.gallery

import ai.neargo.pos.core.designsystem.components.PosCard
import ai.neargo.pos.feature.dine.KitchenMark
import ai.neargo.pos.feature.dine.KitchenPart
import ai.neargo.pos.feature.dine.KitchenTicket
import ai.neargo.pos.feature.dine.LineState
import ai.neargo.pos.feature.dine.TicketRef
import ai.neargo.pos.fnb.ui.kit.biz.KitchenActions
import ai.neargo.pos.fnb.ui.kit.biz.KitchenCard
import ai.neargo.pos.fnb.ui.kit.biz.KitchenDish
import ai.neargo.pos.fnb.ui.kit.biz.KitchenLook
import androidx.compose.ui.unit.dp

internal val kitchenScreens = listOf(
    // 看板上每张票至少 250dp 宽
    KitGalleryScreen(BIZ, "厨房票", "kitchen-card") { Looks(250.dp, ticketStates + ticketSources) },
    KitGalleryScreen(BIZ, "厨房票的菜和按钮", "kitchen-dish") { Looks(250.dp, dishes + ticketLines + ticketButtons) },
)

internal val bizScreens get() = tableScreens + kitchenScreens

private fun actions(remake: Boolean = true, short: Boolean = true) = KitchenActions(remake, short, {}, {}, {}, {}, {})

private fun look(waited: Int = 4, mark: KitchenMark? = null, added: Set<String> = emptySet(), busy: Boolean = false) =
    KitchenLook(Fake.menu, waited, mark, added, busy = busy)

private fun ticket(name: String, t: KitchenTicket, look: KitchenLook = look(), on: KitchenActions = actions()) =
    Look(name) { KitchenCard(t, look, on) }

private val void = Fake.two.map { it.copy(state = LineState.Void) }

private val ticketStates = listOf(
    ticket("平常", Fake.ticket(Fake.two)),
    ticket("新单：蓝框", Fake.ticket(Fake.two), look(mark = KitchenMark.New)),
    ticket("加菜：蓝框，加的那道也标", Fake.ticket(Fake.two + Fake.line("k3", Fake.RICE)), look(mark = KitchenMark.Add, added = setOf("k3"))),
    ticket("有菜退了还没看：只有蓝框", Fake.ticket(listOf(Fake.two[0], void[1])), look(mark = KitchenMark.Void)),
    ticket("有菜被催", Fake.ticket(listOf(Fake.two[0].copy(rush = 2), Fake.two[1]))),
    ticket("等了 10 分钟以上", Fake.ticket(Fake.two), look(waited = 14)),
    ticket("整张退掉：红框", Fake.ticket(void)),
)

private val ticketSources = listOf(
    ticket("外带单", Fake.ticket(Fake.two, TicketRef.Takeout("T20261231A023"), "外帶 A023")),
    ticket("外送单：不能报问题、缺货", Fake.ticket(Fake.two, TicketRef.Delivery("FP-8812"), "foodpanda FP-8812")),
    ticket("先付内用的单", Fake.ticket(Fake.two, TicketRef.Prepaid("B0012"), "先付 A05")),
)

private fun dish(name: String, show: @androidx.compose.runtime.Composable () -> Unit) = Look(name) { PosCard { show() } }

private val dishes = listOf(
    dish("一道菜") { KitchenDish("滷肉飯 ×1", "") },
    dish("有口味、备注") { KitchenDish("紅燒牛肉麵 ×2", "小辣 · 不要香菜") },
    dish("制作中") { KitchenDish("滷肉飯 ×1", "", cooking = true) },
    dish("这次加的") { KitchenDish("滷肉飯 ×1", "", fresh = true) },
    dish("要重做 1 份") { KitchenDish("滷肉飯 ×2", "", redo = 1) },
    dish("已退：划线变灰") { KitchenDish("滷肉飯 ×1", "少飯", void = true) },
    dish("几个标签一起") { KitchenDish("紅燒牛肉麵 ×2", "小辣", cooking = true, fresh = true, redo = 1) },
)

private val combo = Fake.line("c1", Fake.COMBO, 2)
private val bundle = listOf("炸雞腿", "薯條", "可樂")
private val leg = KitchenPart("p1", "炸雞腿", "去骨", 2, bundle = bundle, sets = 2)
private val fries = KitchenPart("p2", "薯條", "", 2, redo = 1, bundle = bundle, sets = 2)

private val ticketLines = listOf(
    ticket("套餐不拆：照旧写套餐名", Fake.ticket(listOf(combo))),
    ticket("套餐里这一站做一样", Fake.ticket(listOf(combo)), KitchenLook(Fake.menu, 4, parts = mapOf("c1" to listOf(leg)))),
    ticket("套餐里这一站做两样，一样在重做", Fake.ticket(listOf(combo)), KitchenLook(Fake.menu, 4, parts = mapOf("c1" to listOf(leg, fries)))),
    ticket("不拆的菜在重做", Fake.ticket(Fake.two), KitchenLook(Fake.menu, 4, remaking = mapOf("k1" to 1))),
)

private val ticketButtons = listOf(
    ticket("都动手了：没有「開始製作」", Fake.ticket(Fake.two.map { it.copy(state = LineState.Cooking) })),
    ticket("只能报缺货", Fake.ticket(Fake.two), on = actions(remake = false)),
    ticket("两种权限都没有", Fake.ticket(Fake.two), on = actions(remake = false, short = false)),
    ticket("正在送出：按钮不能按", Fake.ticket(Fake.two), look(busy = true)),
)
