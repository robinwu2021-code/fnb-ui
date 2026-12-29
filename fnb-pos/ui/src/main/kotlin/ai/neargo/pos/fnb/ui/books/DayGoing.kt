package ai.neargo.pos.fnb.ui.books

import ai.neargo.pos.feature.dine.DayGo
import ai.neargo.pos.feature.dine.DayIssue
import ai.neargo.pos.fnb.ui.dine.DineStep
import ai.neargo.pos.fnb.ui.order.OrderNav
import ai.neargo.pos.fnb.ui.order.OrderPage
import ai.neargo.pos.fnb.ui.order.ToDine

/** 日结里「去处理」：桌单、先付、外带在餐饮那边，异常、没结的帐单在「訂單」 */
class DayGoing(private val orders: OrderNav, private val toDine: ToDine, private val toOrders: () -> Unit) {
    fun go(to: DayGo, i: DayIssue, table: String?) {
        val no = i.batchNo ?: i.ref
        when (to) {
            // 桌子对不到就到桌台页自己找
            DayGo.Table -> toDine.go { select(table) }
            DayGo.Prepaid -> toDine.go { open(DineStep.Prepaid, no) }
            DayGo.Postpaid -> toDine.go { open(DineStep.Postpaid, no) }
            DayGo.Returns -> toDine.go { go(DineStep.Returns) }
            DayGo.Exceptions -> { orders.go(OrderPage.Exceptions); toOrders() }
            DayGo.Unpaid -> { orders.go(OrderPage.Unpaid); toOrders() }
            DayGo.Recheck, DayGo.None -> Unit
        }
    }
}
