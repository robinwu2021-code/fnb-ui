package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.auth.SessionNavigator
import ai.neargo.pos.core.common.appScope
import ai.neargo.pos.feature.auth.staff.StaffDirectory
import ai.neargo.pos.feature.orders.StaffNames
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.bind
import org.koin.dsl.module

val sessionFlowModule = module {
    single { StoreTitle(get(), get()) }
    // 订单上的收银员：后端没给姓名、只给人员编号时，脚手架照这份「编号 → 姓名」换；没接就直接露出编号
    single { val staff = get<StaffDirectory>(); StaffNames { staff.namesByNo() } }
    single {
        SessionFlow(
            get(), get(), WhoNow(get(), get(), get(), get()), StoreEntry(get(), get(), get(), get()),
            appScope("pad-session-flow", Dispatchers.Main.immediate),
        )
    } bind SessionNavigator::class
}
