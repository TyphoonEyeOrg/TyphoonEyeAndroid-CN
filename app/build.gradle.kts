import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

val versionProperties = Properties().apply {
    val file = rootProject.file("version.properties")
    if (file.exists()) file.inputStream().use(::load)
}

/** local.properties 优先，其次环境变量，最后默认值。 */
fun config(name: String, default: String = "", vararg aliases: String): String =
    sequenceOf(name, *aliases).mapNotNull { key ->
        localProperties.getProperty(key)?.takeIf(String::isNotBlank)
            ?: System.getenv(key)?.takeIf(String::isNotBlank)
    }.firstOrNull() ?: default

fun String.asBuildConfigLiteral(): String =
    "\"" + replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "") + "\""

android {
    namespace = "seamain.org.typhooneyecn"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "seamain.org.typhooneyecn"
        minSdk = 29
        targetSdk = 37
        versionCode = config("VERSION_CODE", versionProperties.getProperty("VERSION_CODE", "1")).toInt()
        versionName = config("VERSION_NAME", versionProperties.getProperty("VERSION_NAME", "1.0.0"))

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // ---- 数据源（均为中国大陆服务，可选；不配置时进入演示 / 离线缓存模式）----
        buildConfigField("String", "JUHE_KEY", config("JUHE_KEY", "", "JUHE_API_KEY").asBuildConfigLiteral())
        buildConfigField("String", "QWEATHER_API_KEY", config("QWEATHER_API_KEY").asBuildConfigLiteral())
        buildConfigField("String", "QWEATHER_KID", config("QWEATHER_KID", "", "QWEATHER_PUBLIC_ID").asBuildConfigLiteral())
        buildConfigField("String", "QWEATHER_PROJECT_ID", config("QWEATHER_PROJECT_ID").asBuildConfigLiteral())
        buildConfigField(
            "String",
            "QWEATHER_PRIVATE_KEY",
            config("QWEATHER_PRIVATE_KEY", "", "QWEATHER_PROJECT_KEY").asBuildConfigLiteral()
        )
        buildConfigField(
            "String",
            "QWEATHER_HOST",
            config("QWEATHER_HOST", "https://devapi.qweather.com/").asBuildConfigLiteral()
        )

        // ---- 地图：高德栅格瓦片（GCJ-02），可选 Web 服务 Key ----
        buildConfigField("String", "AMAP_KEY", config("AMAP_KEY").asBuildConfigLiteral())
        // 底图审图号，例如「GS(2025)xxxx号」。以地图服务商当年公布的为准，留空则不显示。
        buildConfigField("String", "MAP_REVIEW_NO", config("MAP_REVIEW_NO").asBuildConfigLiteral())

        // ---- 合规信息（上架国内应用商店前请填写）----
        // APP 备案号，例如「粤ICP备2026000000号-1A」。留空则「关于」页不显示。
        buildConfigField("String", "ICP_FILING_NO", config("ICP_FILING_NO").asBuildConfigLiteral())
        // 个人信息处理者（开发者）名称与联系方式，写入隐私政策。
        buildConfigField("String", "DEVELOPER_NAME", config("DEVELOPER_NAME", "台风眼开发者").asBuildConfigLiteral())
        buildConfigField("String", "CONTACT_EMAIL", config("CONTACT_EMAIL").asBuildConfigLiteral())
        // 隐私政策版本：修改政策内容后递增，已同意旧版本的用户会被要求重新确认。
        buildConfigField("int", "PRIVACY_POLICY_VERSION", "1")
        buildConfigField("String", "PRIVACY_POLICY_DATE", config("PRIVACY_POLICY_DATE", "2026年11月7日").asBuildConfigLiteral())
    }

    signingConfigs {
        create("release") {
            val storePath = config("RELEASE_STORE_FILE")
            val keystore = if (storePath.isNotBlank()) rootProject.file(storePath) else rootProject.file("release.keystore")
            if (keystore.exists()) {
                storeFile = keystore
                storePassword = config("RELEASE_STORE_PASSWORD")
                keyAlias = config("RELEASE_KEY_ALIAS")
                keyPassword = config("RELEASE_KEY_PASSWORD")
            } else {
                initWith(getByName("debug"))
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            optimization {
                // 全量优化。模板里的 packageScope（仅 androidx / kotlin）会让 R8 把部分 kotlin 类
                // 重打包到不可访问的包里，release 包启动即崩溃（IllegalAccessError）。
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
    dependenciesInfo {
        // 国内商店不需要 Google Play 依赖元数据
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.miuix)
    implementation(libs.miuix.icons)

    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.eddsa)
    implementation(libs.maplibre.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.json:json:20231013")
    testImplementation("org.mockito:mockito-core:5.24.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.4.0")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
