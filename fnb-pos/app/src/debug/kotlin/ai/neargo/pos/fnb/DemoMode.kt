package ai.neargo.pos.fnb

import ai.neargo.pos.core.auth.AuthState
import ai.neargo.pos.core.auth.PermContext
import ai.neargo.pos.core.auth.PermContextApi
import ai.neargo.pos.core.auth.SessionManager
import ai.neargo.pos.core.backend.CashMethodMoney
import ai.neargo.pos.core.backend.CashShiftApi
import ai.neargo.pos.core.backend.fake.FakeBackend
import ai.neargo.pos.core.common.AppResult
import ai.neargo.pos.core.common.PaymentLabels
import ai.neargo.pos.core.common.PermCodes
import ai.neargo.pos.core.model.Money
import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.auth.StaffRosterBinding
import ai.neargo.pos.feature.auth.account.AccountSession
import ai.neargo.pos.feature.auth.account.StoreAccess
import ai.neargo.pos.feature.auth.staff.StaffRole
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.feature.shift.ShiftOperator
import ai.neargo.pos.feature.shift.ShiftSales
import ai.neargo.pos.feature.shift.ShiftStaff
import ai.neargo.pos.feature.shift.ShiftTotals
import ai.neargo.pos.fnb.ui.sale.PadPay
import ai.neargo.pos.fnb.ui.session.PadPage
import ai.neargo.pos.fnb.ui.session.SessionFlow
import ai.neargo.pos.testkit.demoBackend
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.Koin
import org.koin.core.scope.Scope
import org.koin.dsl.module

/**
 * 示范模式（-PposDemo=true）：打开就在店里，不用帐号。登出会换下一位：店长 → 收银员 → 店长，好看不同权限的样子。
 * 班次照后端的规则跑，但只在内存里，重开应用就没了；营业数字是固定的。
 */
internal object DemoMode {
    /** 假后端。要先装，[wiring] 才盖得过它里面的班次接口；写在 includes 里顺序会反过来 */
    val backend = demoBackend

    val wiring = module {
        single<StaffRosterBinding> { StaffRosterBinding { true } }
        single<PermContextApi> { val staff = get<StaffSession>(); PermContextApi { AppResult.Ok(permsOf(staff.current.value?.role, it)) } }
        single<ShiftOperator> { val s = get<StaffSession>(); ShiftOperator { s.current.value?.let { ShiftStaff(it.id, it.name, it.role.name) } } }
        single<ShiftSales> { ShiftSales { AppResult.Ok(DemoSales.totals) } }
        single<CashShiftApi> { demoShifts() }
        // 假接口能扫顾客付款码；正式的要刷卡机
        single { PadPay(scan = true) }
    }

    private fun Scope.demoShifts(): CashShiftApi = get<FakeBackend>().cashShifts.also { api ->
        val staff = get<StaffSession>()
        api.actor = { staff.current.value?.id ?: "demo" }
        api.canOthers = { staff.current.value?.role == StaffRole.Owner }
        api.canDayEnd = { staff.current.value?.role == StaffRole.Owner }
        api.cash = { _, _, _ -> DemoSales.CASH_IN * 100 to DemoSales.CASH_BACK * 100 }
        api.money = { _, _, _ -> DemoSales.rows to DemoSales.DISCOUNT * 100 }
        api.sold = { _, _, _ -> DemoSales.ORDERS to CashMethodMoney("CARD") }
    }

    private fun permsOf(role: StaffRole?, store: String) =
        if (role == StaffRole.Owner) PermContext(store, setOf("*"), owner = true, storeName = STORE)
        else PermContext(store, setOf(PermCodes.ORDER_CREATE, PermCodes.ORDER_VIEW, PermCodes.CASH_RECEIVE, PermCodes.SHIFT_OWN, PermCodes.CASH_DRAWER), storeName = STORE)

    fun start(koin: Koin) {
        val flow = koin.get<SessionFlow>(); val stores = koin.get<StoreScope>(); val sessions = koin.get<SessionManager>(); val staff = koin.get<StaffSession>()
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            // 重开时会读回上次的登入，和下面抢着跑会停在登入页：先登出，每次都从店长开始
            flow.page.first { it != PadPage.Starting }
            flow.signOut(); flow.page.first { it is PadPage.Login }
            var turn = 0
            while (true) {
                flow.page.first { it is PadPage.Login || it is PadPage.Stores }
                val (id, name, role, code) = PEOPLE[turn++ % PEOPLE.size]
                flow.signedIn(AccountSession("demo", id, STORE, role, identityNo = id, roleCode = code, roleCodes = listOf(code)))
                sessions.state.first { (it as? AuthState.SignedIn)?.data?.operator?.userId == id }
                flow.page.first { it is PadPage.Stores }
                stores.set(STORE_NO, STORE_NO)
                flow.entered(StoreAccess(STORE_NO, STORE, role, code))
                flow.page.first { it == PadPage.Home }
                staff.current.value?.let { staff.signIn(it.copy(name = name)) }
            }
        }
    }

    private const val STORE = "示範餐廳"
    /** 示范模式下脚手架固定用这个门店号取权限，要一样，不然权限一直「确认中」 */
    private const val STORE_NO = "demo"

    private data class Person(val id: String, val name: String, val role: String, val code: String)
    private val PEOPLE = listOf(Person("demo-owner", "示範店長", "店長", "OWNER"), Person("demo-cashier", "示範收銀", "收銀員", "FNB_CASHIER"))
}

/** 固定的营业数字，几处对得上：现金 3,450 退 200，刷卡 1,860，扫码 720 */
private object DemoSales {
    const val CASH_IN = 3450L
    const val CASH_BACK = 200L
    const val DISCOUNT = 120L
    const val ORDERS = 18L
    private const val CARD = 1860L
    private const val SCAN = 720L

    val rows = listOf(
        CashMethodMoney("CASH", 11, CASH_IN * 100, CASH_BACK * 100, refundedCount = 1),
        CashMethodMoney("CARD", 4, CARD * 100), CashMethodMoney("TWQR", 3, SCAN * 100),
    )
    val totals = ShiftTotals(
        Money(CASH_IN - CASH_BACK), Money(CARD), 4, ORDERS.toInt(), Money(CASH_IN - CASH_BACK + CARD + SCAN), 0,
        byMethod = listOf(PaymentLabels.CASH to Money(CASH_IN - CASH_BACK), PaymentLabels.CARD_READER to Money(CARD), PaymentLabels.TWQR to Money(SCAN)),
        refunds = Money(CASH_BACK), refundCount = 1, discounts = Money(DISCOUNT), cashRefunds = Money(CASH_BACK),
    )
}
