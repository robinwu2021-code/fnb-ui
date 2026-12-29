package ai.neargo.pos.fnb.ui.sale

import ai.neargo.pos.core.network.StoreScope
import ai.neargo.pos.core.auth.SessionCleanup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.qualifier.named
import org.koin.dsl.module

val checkoutModule = module {
    single { PadPay() }
    single { QrMemo(get()) }
    single { PadPayments(get(), get()) }
    single {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val stores = get<StoreScope>()
        CheckoutDesk(PayDeps(get(), get(), get(), get(), get(), get(), get()) { stores.storeNo }, SaleSlips(get(), get(), scope), scope)
    }
    single<SessionCleanup>(named("pad.checkout")) { val desk = get<CheckoutDesk>(); SessionCleanup { desk.signedOut() } }
}
