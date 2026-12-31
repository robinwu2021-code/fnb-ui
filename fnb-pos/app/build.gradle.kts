import java.time.Duration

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
    // 每个测试类一个新进程：设置存储（DataStore）一个进程只有一份，不分开的话上一个类留下的印表机、班次会带进下一个类，
    // 而谁和谁排在同一个进程会跟着测试类的数目变，画面和结果就时好时坏
    maxParallelForks = 4
    forkEvery = 1
    // 真卡死时让任务失败，不要一直挂着
    timeout.set(Duration.ofMinutes(15))
    // 测试存的画面（PadHarness 的 shot）给 tools/screens.sh 比对用：每次先清掉，留下的就是这一遍的；
    // 算进任务的产出，结果从缓存取回时画面也跟着回来。只挂调试这一个任务，免得两个任务写同一个目录
    if (name == "testDebugUnitTest") {
        val screens = layout.buildDirectory.dir("screens")
        outputs.dir(screens)
        doFirst { screens.get().asFile.deleteRecursively() }
    }
}
