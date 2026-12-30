package ai.neargo.pos.fnb

import ai.neargo.pos.core.common.PlanLang
import ai.neargo.pos.core.common.PlanText
import ai.neargo.pos.core.designsystem.PosStrings
import ai.neargo.pos.fnb.device.deviceWiring
import ai.neargo.pos.fnb.device.followStoreName
import ai.neargo.pos.fnb.device.printWiring
import ai.neargo.pos.fnb.ui.dine.dineUiModule
import ai.neargo.pos.fnb.ui.print.PadActions
import ai.neargo.pos.fnb.ui.sale.checkoutModule
import ai.neargo.pos.fnb.ui.shift.shiftClosingModule
import ai.neargo.pos.fnb.ui.session.sessionFlowModule
import ai.neargo.pos.runtime.PosRuntime
import ai.neargo.pos.starter.Account
import ai.neargo.pos.starter.Base
import ai.neargo.pos.starter.Benefits
import ai.neargo.pos.starter.Dine
import ai.neargo.pos.starter.Invoice
import ai.neargo.pos.starter.Offline
import ai.neargo.pos.starter.Order
import ai.neargo.pos.starter.PosConfig
import ai.neargo.pos.starter.Print
import ai.neargo.pos.starter.Sale
import ai.neargo.pos.starter.Shift
import android.app.Application
import android.content.res.Resources
import org.koin.core.module.Module
import org.koin.dsl.module

/** 平板 = 脚手架的能力包 + 平板页面 + 平板特殊业务。能力包按安装顺序启动，先后不能乱。 */
open class FnbPosApp : Application() {
    /** 示范模式：假资料、不连后端。只有调试包能开 */
    internal open val demo: Boolean = BuildConfig.DEMO
    /** 测试用来换掉个别接口 */
    protected open val extra: Module = module { }

    override fun onCreate() {
        super.onCreate()
        followSystemLanguage(resources)
        val demo = demo
        val koin = PosRuntime.start(this) {
            this.demo = demo
            install(Base(padConfig()))
            install(Account)
            // 平板没有自带打印机，都是外接的
            install(Print(BuildConfig.VERSION_NAME))
            actions(PadActions)
            // 刷卡、到帐播报还没定，先不接
            install(Sale(card = false))
            install(Order)
            install(Shift)
            // 断网收款还没定，先不开；待同步、断网换人、补写都靠它
            install(Offline(checkoutReady = false))
            install(Invoice)
            install(Benefits)
            install(Dine())
            bind(deviceWiring)
            bind(printWiring)
            bind(sessionFlowModule)
            bind(checkoutModule); bind(shiftClosingModule)
            bind(dineUiModule)
            if (demo) { bind(DemoMode.backend); bind(DemoMode.wiring) }
            bind(extra)
        }.koin
        followStoreName(koin)
        if (demo) DemoMode.start(koin)
    }
}

/** 画面以外拼的文字（错误提示、方案名）和请求头都跟着系统语言。换语言时画面会重建，再调一次 */
internal fun followSystemLanguage(resources: Resources) {
    PlanText.lang = PlanLang.of(resources.configuration.locales[0])
    PosStrings.resources = resources
}

private fun padConfig() = PosConfig(
    apiBaseUrl = BuildConfig.API_BASE_URL, production = !BuildConfig.DEBUG, appCode = "fnb-pos",
    clientHeaders = mapOf(
        "X-App-Id" to "neargo-fnb-pos", "X-App-Platform" to "android",
        "X-App-Version" to BuildConfig.VERSION_NAME, "X-App-Build" to BuildConfig.VERSION_CODE.toString(),
    ),
    language = { { PlanText.lang.tag } },
)
