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

/** debug 构建仍使用该占位，方便本地预览；release 构建见到它会失败。 */
val developerNamePlaceholder = "台风眼开发者"

val developerName = config("DEVELOPER_NAME", developerNamePlaceholder)
val contactEmail = config("CONTACT_EMAIL")
val icpFilingNo = config("ICP_FILING_NO")
val mapReviewNo = config("MAP_REVIEW_NO")

val releaseStoreFileProperty = config("RELEASE_STORE_FILE")
val releaseStorePassword = config("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = config("RELEASE_KEY_ALIAS")
val releaseKeyPassword = config("RELEASE_KEY_PASSWORD")
val releaseStoreFile = if (releaseStoreFileProperty.isNotBlank()) {
    rootProject.file(releaseStoreFileProperty)
} else {
    rootProject.file("release.keystore")
}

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
        // 底图审图号，例如「GS(2025)xxxx号」。debug 可留空；release 必须填写。
        buildConfigField("String", "MAP_REVIEW_NO", mapReviewNo.asBuildConfigLiteral())

        // ---- 合规信息（上架国内应用商店前请填写；release 构建会强制检查）----
        // APP 备案号，例如「粤ICP备2026000000号-1A」。debug 留空则「关于」页不显示。
        buildConfigField("String", "ICP_FILING_NO", icpFilingNo.asBuildConfigLiteral())
        // 个人信息处理者（开发者）名称与联系方式，写入隐私政策。
        buildConfigField("String", "DEVELOPER_NAME", developerName.asBuildConfigLiteral())
        buildConfigField("String", "CONTACT_EMAIL", contactEmail.asBuildConfigLiteral())
        // 隐私政策版本：修改政策内容后递增，已同意旧版本的用户会被要求重新确认。
        // 保持 2（2026年11月28日）：该版本已在 main 上递增，这里只补权限说明，不再加一版。
        buildConfigField("int", "PRIVACY_POLICY_VERSION", "2")
        buildConfigField("String", "PRIVACY_POLICY_DATE", config("PRIVACY_POLICY_DATE", "2026年11月28日").asBuildConfigLiteral())
    }

    signingConfigs {
        create("release") {
            // 缺密钥库或口令时不要 initWith(debug)。debug 签名的 release 包不能上架，
            // 也无法给同一个包名续更新。缺项由 checkReleaseSigning 在打包任务执行时失败，
            // 配置阶段不抛错，debug 构建不受影响。
            if (releaseStoreFile.isFile &&
                releaseStorePassword.isNotBlank() &&
                releaseKeyAlias.isNotBlank() &&
                releaseKeyPassword.isNotBlank()
            ) {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // 只有四项都齐时才挂上 release 签名。缺项时不要指向 debug，也不要留下
            // 空的 SigningConfig，否则 signingReport 会在读取 storeFile 时直接崩掉。
            // 缺项仍然由 checkReleaseSigning 在打包任务执行时失败。
            if (releaseStoreFile.isFile &&
                releaseStorePassword.isNotBlank() &&
                releaseKeyAlias.isNotBlank() &&
                releaseKeyPassword.isNotBlank()
            ) {
                signingConfig = signingConfigs.getByName("release")
            }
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

val configuredDeveloperName = developerName
val configuredContactEmail = contactEmail
val configuredIcpFilingNo = icpFilingNo
val configuredMapReviewNo = mapReviewNo
val configuredDeveloperPlaceholder = developerNamePlaceholder

tasks.register<CheckReleaseStoreListingTask>("checkReleaseStoreListing") {
    group = "verification"
    description = "Release 打包前确认开发者名称、联系邮箱、备案号和地图审图号已配置。"
    // 闭包里同名属性会遮蔽上面的变量，所以这里用另外的名字传入。
    developerName.set(configuredDeveloperName)
    contactEmail.set(configuredContactEmail)
    icpFilingNo.set(configuredIcpFilingNo)
    mapReviewNo.set(configuredMapReviewNo)
    developerNamePlaceholder.set(configuredDeveloperPlaceholder)
}

tasks.register<CheckReleaseSigningTask>("checkReleaseSigning") {
    group = "verification"
    description = "Release 打包前确认密钥库、库口令、密钥别名和密钥口令已配置。"
    storeFilePath.set(releaseStoreFile.absolutePath)
    storeFileFromProperty.set(releaseStoreFileProperty.isNotBlank())
    configuredStoreFile.set(releaseStoreFileProperty)
    storePasswordConfigured.set(releaseStorePassword.isNotBlank())
    keyAliasConfigured.set(releaseKeyAlias.isNotBlank())
    keyPasswordConfigured.set(releaseKeyPassword.isNotBlank())
}

// 只挂在会产出可安装或可上架 release 产物的任务上。
// 不要用 name.contains("Release")：lintRelease、testReleaseUnitTest、
// processReleaseManifestForPackage 等也会匹配，未填上架信息时会被一并标红。
val releasePackagingTaskNames = setOf(
    "assembleRelease",
    "bundleRelease",
    "installRelease",
    "packageRelease",
    "packageReleaseBundle",
    "packageReleaseUniversalApk",
    "signReleaseBundle",
    "makeApkFromBundleForRelease",
    // 只有已经挂上 signingConfig 时 AGP 才会注册它。缺项时这个任务不存在。
    "validateSigningRelease",
)

tasks.configureEach {
    if (name in releasePackagingTaskNames) {
        dependsOn("checkReleaseStoreListing", "checkReleaseSigning")
    }
}

// 权限说明单测只读 debug 打进包里的 manifest，不依赖 release 打包任务。
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    if (name != "testDebugUnitTest") return@configureEach
    dependsOn("processDebugManifestForPackage")
    systemProperty("typhoon.rootDir", rootProject.projectDir.absolutePath)
}
