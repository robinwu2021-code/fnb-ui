package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.auth.SessionNavigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.bind
import org.koin.dsl.module

val sessionFlowModule = module {
    single { StoreTitle(get(), get()) }
    single {
        SessionFlow(
            get(), get(), WhoNow(get(), get(), get(), get()), StoreEntry(get(), get(), get(), get()),
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
    } bind SessionNavigator::class
}
