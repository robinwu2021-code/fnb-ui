package ai.neargo.pos.fnb.ui.dine

import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.feature.auth.staff.StaffSession
import ai.neargo.pos.fnb.ui.dine.menu.MenuDrafts
import ai.neargo.pos.core.storage.SettingsRepository
import ai.neargo.pos.feature.orders.PendingRefunds
import ai.neargo.pos.feature.orders.SettingsPendingRefundStore
import ai.neargo.pos.fnb.ui.order.CarriedRefunds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

val dineUiModule = module {
    // 盖掉脚手架那份，只多做一件事：旧版平板记着的退款先搬进来
    single { val stores = get<StoreScope>(); PendingRefunds(CarriedRefunds(SettingsPendingRefundStore(get()), get<SettingsRepository>())) { stores.storeNo } }
    single { val stores = get<StoreScope>(); val staff = get<StaffSession>(); MenuDrafts(get()) { staff.current.value?.let { "${stores.storeNo}/${it.id}" } } }
    single { val stores = get<StoreScope>(); DineTill(get(), get(), get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { stores.storeNo } }
}
