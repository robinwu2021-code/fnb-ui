package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.fnb.ui.order.PadOrders
import ai.neargo.pos.fnb.ui.order.RefundMemo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

val dineUiModule = module {
    single { RefundMemo(get()) }
    single { PadOrders(get(), get(), get(), get()) }
    single { val stores = get<StoreScope>(); DineTill(get(), get(), get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { stores.storeNo } }
}
