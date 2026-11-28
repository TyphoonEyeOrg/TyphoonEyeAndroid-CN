package seamain.org.typhooneyecn

import android.content.Context
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import seamain.org.typhooneyecn.data.api.JuheTyphoonApi
import seamain.org.typhooneyecn.data.api.QWeatherAuthInterceptor
import seamain.org.typhooneyecn.data.api.QWeatherTyphoonApi
import seamain.org.typhooneyecn.data.api.QWeatherWarningApi
import seamain.org.typhooneyecn.data.local.TyphoonLocalDataSource
import seamain.org.typhooneyecn.data.location.LocationProvider
import seamain.org.typhooneyecn.data.logging.debugHttpLoggingLevel
import seamain.org.typhooneyecn.data.logging.redactingHttpLoggingInterceptor
import seamain.org.typhooneyecn.data.preferences.UserPreferencesRepository
import seamain.org.typhooneyecn.data.repository.DefaultTyphoonRepository
import seamain.org.typhooneyecn.data.repository.DefaultWarningRepository
import seamain.org.typhooneyecn.data.sync.FeedSyncStore
import seamain.org.typhooneyecn.data.sync.SharedPrefsFeedSyncStore
import seamain.org.typhooneyecn.domain.repository.TyphoonRepository
import seamain.org.typhooneyecn.domain.repository.WarningRepository
import seamain.org.typhooneyecn.domain.util.WallClock
import seamain.org.typhooneyecn.live.TyphoonAlertNotifier
import seamain.org.typhooneyecn.live.TyphoonLiveNotifier
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Manual dependency graph (replaces the reference app's Hilt modules).
 *
 * Everything that touches the network, location or notifications is lazy, so nothing
 * runs before the user has accepted the privacy policy.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    val preferences = UserPreferencesRepository(appContext)

    val syncStore: FeedSyncStore by lazy { SharedPrefsFeedSyncStore(appContext) }

    val localDataSource by lazy {
        TyphoonLocalDataSource(File(appContext.filesDir, "cache/typhoons.json"), json)
    }

    private val qWeatherAuth by lazy {
        QWeatherAuthInterceptor(
            apiKey = BuildConfig.QWEATHER_API_KEY,
            kid = BuildConfig.QWEATHER_KID,
            projectId = BuildConfig.QWEATHER_PROJECT_ID,
            privateKeyPem = BuildConfig.QWEATHER_PRIVATE_KEY
        )
    }

    /** True when at least one live data source is configured at build time. */
    val hasLiveDataSource: Boolean
        get() = BuildConfig.JUHE_KEY.isNotBlank() || qWeatherAuth.hasCredentials

    val hasOfficialWarnings: Boolean
        get() = qWeatherAuth.hasCredentials

    // DEBUG 仍是 BASIC（请求行和响应行）。key / token 等查询参数，以及 Authorization、
    // X-QW-Api-Key 这类头，在写入 logcat 前打码。release 保持 NONE。
    private val logging by lazy {
        redactingHttpLoggingInterceptor(level = debugHttpLoggingLevel(BuildConfig.DEBUG))
    }

    private fun baseClient(): OkHttpClient.Builder = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "TyphoonEyeCN/${BuildConfig.VERSION_NAME} (Android)")
                    .build()
            )
        }

    private val juheRetrofit by lazy {
        Retrofit.Builder()
            .baseUrl("https://apis.juhe.cn/")
            .client(baseClient().addInterceptor(logging).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    private val qWeatherRetrofit by lazy {
        val host = BuildConfig.QWEATHER_HOST.ifBlank { "https://devapi.qweather.com/" }
            .let { if (it.endsWith("/")) it else "$it/" }
        Retrofit.Builder()
            .baseUrl(host)
            .client(baseClient().addInterceptor(qWeatherAuth).addInterceptor(logging).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    val typhoonRepository: TyphoonRepository by lazy {
        DefaultTyphoonRepository(
            juheApi = juheRetrofit.create(JuheTyphoonApi::class.java),
            qWeatherApi = qWeatherRetrofit.create(QWeatherTyphoonApi::class.java),
            juheKey = BuildConfig.JUHE_KEY,
            qWeatherAuth = qWeatherAuth,
            localDataSource = localDataSource,
            syncStore = syncStore,
            clock = WallClock.System
        )
    }

    val warningRepository: WarningRepository by lazy {
        DefaultWarningRepository(
            warningApi = qWeatherRetrofit.create(QWeatherWarningApi::class.java),
            qWeatherAuth = qWeatherAuth
        )
    }

    val locationProvider by lazy { LocationProvider(appContext) }

    val liveNotifier by lazy { TyphoonLiveNotifier(appContext) }

    val alertNotifier by lazy { TyphoonAlertNotifier(appContext, preferences) }
}
