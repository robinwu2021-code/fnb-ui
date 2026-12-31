package ai.neargo.pos.fnb.ui.session

import ai.neargo.pos.core.auth.SessionNavigator
import ai.neargo.pos.core.common.appScope
import kotlinx.coroutines.Dispatchers
import org.koin.dsl.bind
import org.koin.dsl.module

val sessionFlowModule = module {
    single { StoreTitle(get(), get()) }
    single {
        SessionFlow(
            get(), get(), WhoNow(get(), get(), get(), get()), StoreEntry(get(), get(), get(), get()),
            appScope("pad-session-flow", Dispatchers.Main.immediate),
        )
    } bind SessionNavigator::class
}
