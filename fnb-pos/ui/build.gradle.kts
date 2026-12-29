plugins { id("neargo.android.compose") }
android { namespace = "ai.neargo.pos.fnb.ui" }
dependencies {
    api("ai.neargo.pos.scaffold:design-core")
    api("ai.neargo.pos.scaffold:design-wide")
    api("ai.neargo.pos.scaffold:foundation-network")
    api("ai.neargo.pos.scaffold:starter-account")
    api("ai.neargo.pos.scaffold:starter-shift")
    api("ai.neargo.pos.scaffold:starter-print")
    api("ai.neargo.pos.scaffold:starter-sale")
    api("ai.neargo.pos.scaffold:starter-order")
    api("ai.neargo.pos.scaffold:starter-offline")
    api("ai.neargo.pos.scaffold:starter-invoice")
    api("ai.neargo.pos.scaffold:starter-benefits")
    api("ai.neargo.pos.scaffold:starter-dine")
    api("ai.neargo.pos.scaffold:biz-ui-dine")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
