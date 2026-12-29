package ai.neargo.pos.fnb

import org.koin.core.Koin
import org.koin.dsl.module

/** 正式包没有示范模式 */
internal object DemoMode {
    val backend = module { }
    val wiring = module { }
    fun start(koin: Koin) = Unit
}
