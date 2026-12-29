plugins { id("neargo.pos.app") }   // 父插件：版本、构建规则、基础能力（starter-base）都由它带
// 能力包一批一批装，这里选了之后还要在 FnbPosApp 里 install
pos { use("account", "shift", "print", "sale", "order", "offline", "invoice", "benefits", "dine") }

// 缺省是测试环境，和 Pocket 同一套；-PapiBaseUrl=https://… 覆盖
val apiBaseUrl = providers.gradleProperty("apiBaseUrl").orNull

// 示范模式：-PposDemo=true，资料全是假的、不连后端，另装成一个应用，不碰真登录的资料。正式包永远关着
val posDemo = providers.gradleProperty("posDemo").orNull == "true"

android {
    namespace = "ai.neargo.pos.fnb"
    defaultConfig {
        applicationId = "ai.neargo.pos.fnb"
        versionCode = providers.gradleProperty("versionCode").getOrElse("1").toInt()
        versionName = providers.gradleProperty("versionName").getOrElse("0.1.0")
        buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl ?: "https://tw.neargo.ai/shop-api-v2-beauty"}\"")
    }
    buildTypes {
        getByName("debug") {
            buildConfigField("boolean", "DEMO", "$posDemo")
            if (posDemo) applicationIdSuffix = ".demo"
        }
        // 正式包一定要指定地址；没指定就连不上，不会误连测试环境
        getByName("release") {
            buildConfigField("boolean", "DEMO", "false")
            buildConfigField("String", "API_BASE_URL", "\"${apiBaseUrl ?: "https://not-configured.invalid"}\"")
        }
    }
    buildFeatures { buildConfig = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
dependencies {
    implementation(project(":ui"))
    debugImplementation("ai.neargo.pos.scaffold:testkit-biz")   // 假后端，只进调试包
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
tasks.withType<Test>().configureEach {
    jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED")
    maxParallelForks = 4   // 每个测试类一个进程，互不影响
}
