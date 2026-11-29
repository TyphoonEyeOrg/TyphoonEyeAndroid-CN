package seamain.org.typhooneyecn

import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import seamain.org.typhooneyecn.data.logging.SensitiveHttpLogRedactor
import seamain.org.typhooneyecn.data.logging.debugHttpLoggingLevel
import seamain.org.typhooneyecn.data.logging.redactingHttpLoggingInterceptor

class SensitiveHttpLogRedactorTest {

    @Test
    fun queryNameMatchingIsCaseInsensitiveAndIgnoresSeparators() {
        listOf(
            "key", "KEY", "Key",
            "token", "Token",
            "apikey", "apiKey", "api_key", "api-key", "API_KEY",
            "access_token", "access-token", "Access_Token",
            "sign", "SIGN",
            "signature", "sig",
            "secret", "password", "passwd", "pwd",
            "jwt", "refresh_token", "id_token",
            "appkey", "app_key", "appSecret", "app_secret",
            "api_secret", "secret_key", "access_key",
            "private_key", "session_token", "auth_token",
            "client_secret", "credential", "credentials", "cookie",
        ).forEach { name ->
            assertTrue(name, SensitiveHttpLogRedactor.isSensitiveQueryParameter(name))
        }
    }

    @Test
    fun lookalikeQueryNamesAreNotSensitive() {
        listOf(
            "keyword", "keyboard", "monkey", "keys",
            "signal", "sign_type", "signed",
            "tokenType", "tfid", "city", "basin", "year", "dtype", "stormid",
        ).forEach { name ->
            assertFalse(name, SensitiveHttpLogRedactor.isSensitiveQueryParameter(name))
        }
    }

    @Test
    fun headerNamesCoverAuthorizationAndQWeatherKey() {
        listOf(
            "Authorization", "authorization", "AuThOrIzAtIoN",
            "Proxy-Authorization",
            "Cookie", "Set-Cookie",
            "X-QW-Api-Key", "x-qw-api-key",
            "X-Api-Key", "Api-Key", "X-Auth-Token", "X-Access-Token",
            "WWW-Authenticate",
        ).forEach { name ->
            assertTrue(name, SensitiveHttpLogRedactor.isSensitiveHeader(name))
        }
        listOf("Content-Type", "User-Agent", "Accept", "Retry-After", "Location").forEach { name ->
            assertFalse(name, SensitiveHttpLogRedactor.isSensitiveHeader(name))
        }
    }

    @Test
    fun juheKeyQueryIsMaskedAndOtherParamsStay() {
        val secret = "juhe-test-key-0123456789"
        val line = "--> GET https://apis.juhe.cn/fapigw/typhoon/detail?key=$secret&tfid=202401 http/1.1"
        assertEquals(
            "--> GET https://apis.juhe.cn/fapigw/typhoon/detail?key=***&tfid=202401 http/1.1",
            SensitiveHttpLogRedactor.redact(line),
        )
    }

    @Test
    fun responseLineMasksTokenButKeepsBasin() {
        val secret = "qweather-token-987654"
        val line =
            "<-- 200 OK https://devapi.qweather.com/v7/tropical/storm-list?token=$secret&basin=NP (42ms, 10-byte body)"
        assertEquals(
            "<-- 200 OK https://devapi.qweather.com/v7/tropical/storm-list?token=***&basin=NP (42ms, 10-byte body)",
            SensitiveHttpLogRedactor.redact(line),
        )
    }

    @Test
    fun everySensitiveQueryValueIsReplaced() {
        val secret = "super-secret-value"
        listOf(
            "key", "KEY", "token", "apikey", "api_key", "api-key", "apiKey",
            "access_token", "access-token", "sign", "SIGN", "signature",
            "password", "client_secret", "app_key",
        ).forEach { name ->
            val redacted = SensitiveHttpLogRedactor.redact(
                "https://example.com/path?city=beijing&$name=$secret&tfid=1"
            )
            assertFalse(redacted, redacted.contains(secret))
            assertTrue(redacted, redacted.contains("$name=***"))
            assertTrue(redacted, redacted.contains("city=beijing"))
            assertTrue(redacted, redacted.contains("tfid=1"))
        }
    }

    @Test
    fun lookalikeQueryValuesStayVisible() {
        val url =
            "https://example.com/search?keyword=typhoon&keyboard=1&monkey=2&signal=3&sign_type=RSA2&keys=4&tokenType=hint"
        assertEquals(url, SensitiveHttpLogRedactor.redact(url))
    }

    @Test
    fun encodedSecretValueAndEncodedNameDoNotLeak() {
        val redacted = SensitiveHttpLogRedactor.redact(
            "https://example.com/p?key=abc%26def%3Dgh&api%5Fkey=encoded-name-secret&city=a%20b"
        )
        assertEquals(
            "https://example.com/p?key=***&api%5Fkey=***&city=a%20b",
            redacted,
        )
        assertFalse(redacted.contains("abc"))
        assertFalse(redacted.contains("def"))
        assertFalse(redacted.contains("encoded-name-secret"))
    }

    @Test
    fun emptySensitiveValueIsStillMasked() {
        assertEquals(
            "https://example.com/a?key=***&tfid=1",
            SensitiveHttpLogRedactor.redact("https://example.com/a?key=&tfid=1"),
        )
    }

    @Test
    fun pathSegmentNamedKeyIsNotAQueryParam() {
        val url = "https://example.com/key/not-a-query-secret?city=shanghai"
        assertEquals(url, SensitiveHttpLogRedactor.redact(url))
    }

    @Test
    fun fragmentIsPreserved() {
        assertEquals(
            "https://example.com/a?key=***&x=1#section",
            SensitiveHttpLogRedactor.redact("https://example.com/a?key=SECRET&x=1#section"),
        )
    }

    @Test
    fun brokenPercentEncodingDoesNotThrow() {
        val redacted = SensitiveHttpLogRedactor.redact("https://example.com/a?key%=abc&city=sh")
        assertFalse(redacted.contains("abc"))
        assertTrue(redacted.contains("city=sh"))
    }

    @Test
    fun authorizationAndApiKeyHeadersAreMasked() {
        val jwt = "eyJhbGciOiJFZERTQSJ9.payload.signature"
        val apiKey = "qweather-api-key-should-not-leak"
        val message = """
            Authorization: Bearer $jwt
            X-QW-Api-Key: $apiKey
            authorization: Bearer $jwt
            Proxy-Authorization: Basic dXNlcjpwYXNz
            Cookie: session=$apiKey
            Set-Cookie: session=$apiKey; Path=/
            Content-Type: application/json
            User-Agent: TyphoonEyeCN/1.0 (Android)
            Accept: application/json
        """.trimIndent()
        val redacted = SensitiveHttpLogRedactor.redact(message)
        assertFalse(redacted.contains(jwt))
        assertFalse(redacted.contains(apiKey))
        assertFalse(redacted.contains("dXNlcjpwYXNz"))
        assertTrue(redacted.contains("Authorization: ***"))
        assertTrue(redacted.contains("X-QW-Api-Key: ***"))
        assertTrue(redacted.contains("authorization: ***"))
        assertTrue(redacted.contains("Proxy-Authorization: ***"))
        assertTrue(redacted.contains("Cookie: ***"))
        assertTrue(redacted.contains("Set-Cookie: ***"))
        assertTrue(redacted.contains("Content-Type: application/json"))
        assertTrue(redacted.contains("User-Agent: TyphoonEyeCN/1.0 (Android)"))
        assertTrue(redacted.contains("Accept: application/json"))
    }

    @Test
    fun locationHeaderKeepsTheUrlButMasksItsKey() {
        val secret = "redirect-key-should-not-leak"
        assertEquals(
            "Location: https://apis.juhe.cn/fapigw/typhoon/active?key=***&dtype=json",
            SensitiveHttpLogRedactor.redact(
                "Location: https://apis.juhe.cn/fapigw/typhoon/active?key=$secret&dtype=json"
            ),
        )
    }

    @Test
    fun protocolRelativeUrlInsideHeaderIsMasked() {
        assertEquals(
            "Location: //apis.juhe.cn/fapigw/typhoon/active?key=***&dtype=json",
            SensitiveHttpLogRedactor.redact(
                "Location: //apis.juhe.cn/fapigw/typhoon/active?key=SECRET&dtype=json"
            ),
        )
    }

    @Test
    fun plainTextAndJsonFieldsAreLeftIntact() {
        val text = "台风路径刷新失败: timeout"
        assertEquals(text, SensitiveHttpLogRedactor.redact(text))
        val json = """{"key":"json-field-not-a-query-param","city":"beijing"}"""
        assertEquals(json, SensitiveHttpLogRedactor.redact(json))
        assertEquals("", SensitiveHttpLogRedactor.redact(""))
    }

    @Test
    fun multilineRedactionKeepsTheTrailingNewline() {
        val secret = "line-secret"
        val message = "Authorization: Bearer $secret\nAccept: application/json\n"
        assertEquals(
            "Authorization: ***\nAccept: application/json\n",
            SensitiveHttpLogRedactor.redact(message),
        )
    }

    @Test
    fun redactingTwiceIsStable() {
        val once = SensitiveHttpLogRedactor.redact(
            "https://apis.juhe.cn/fapigw/typhoon/active?key=SECRET&dtype=json"
        )
        assertEquals(once, SensitiveHttpLogRedactor.redact(once))
    }

    @Test
    fun debugLogsAtBasicAndReleaseLogsNothing() {
        assertEquals(HttpLoggingInterceptor.Level.BASIC, debugHttpLoggingLevel(debug = true))
        assertEquals(HttpLoggingInterceptor.Level.NONE, debugHttpLoggingLevel(debug = false))
    }

    @Test
    fun basicInterceptorRedactsJuheKeyOnRequestAndResponseLines() {
        val secret = "juhe-test-key-0123456789"
        val logs = captureLogs(
            level = debugHttpLoggingLevel(debug = true),
            request = Request.Builder()
                .url("https://apis.juhe.cn/fapigw/typhoon/detail?key=$secret&tfid=202401")
                .build(),
        )
        val text = logs.joinToString("\n")
        assertFalse(text, text.contains(secret))
        assertTrue(text, logs.any { it.contains("--> GET ") && it.contains("key=***") && it.contains("tfid=202401") })
        assertTrue(text, logs.any { it.contains("<-- 200 OK ") && it.contains("key=***") && it.contains("tfid=202401") })
        assertFalse(text, text.contains("Authorization"))
    }

    @Test
    fun headersLevelMasksAuthorizationAndQWeatherKey() {
        val querySecret = "query-key-should-not-leak"
        val jwt = "eyJhbGciOiJFZERTQSJ9.payload.signature"
        val apiKey = "qweather-api-key-should-not-leak"
        val logs = captureLogs(
            level = HttpLoggingInterceptor.Level.HEADERS,
            request = Request.Builder()
                .url("https://devapi.qweather.com/v7/tropical/storm-list?key=$querySecret&basin=NP&year=2026")
                .header("Authorization", "Bearer $jwt")
                .header("X-QW-Api-Key", apiKey)
                .header("User-Agent", "TyphoonEyeCN/1.0 (Android)")
                .header("Accept", "application/json")
                .build(),
            responseHeaders = Headers.headersOf(
                "Content-Type", "application/json",
                "Set-Cookie", "session=$apiKey; Path=/",
            ),
        )
        val text = logs.joinToString("\n")
        assertFalse(text, text.contains(querySecret))
        assertFalse(text, text.contains(jwt))
        assertFalse(text, text.contains(apiKey))
        assertTrue(text, logs.contains("Authorization: ***"))
        assertTrue(text, logs.contains("X-QW-Api-Key: ***"))
        assertTrue(text, logs.contains("User-Agent: TyphoonEyeCN/1.0 (Android)"))
        assertTrue(text, logs.contains("Accept: application/json"))
        assertTrue(text, logs.contains("Set-Cookie: ***"))
        assertTrue(text, logs.contains("Content-Type: application/json"))
        assertTrue(text, text.contains("basin=NP"))
        assertTrue(text, text.contains("year=2026"))
        assertTrue(text, text.contains("key=***"))
    }

    @Test
    fun noneLevelDoesNotLogTheRequest() {
        val secret = "release-must-not-log-this-key"
        val logs = captureLogs(
            level = debugHttpLoggingLevel(debug = false),
            request = Request.Builder()
                .url("https://apis.juhe.cn/fapigw/typhoon/active?key=$secret")
                .header("Authorization", "Bearer $secret")
                .build(),
        )
        assertTrue(logs.isEmpty())
    }

    private fun captureLogs(
        level: HttpLoggingInterceptor.Level,
        request: Request,
        responseHeaders: Headers = Headers.headersOf(),
    ): List<String> {
        val logs = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(
                redactingHttpLoggingInterceptor(
                    level = level,
                    delegate = HttpLoggingInterceptor.Logger { logs += it },
                )
            )
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .headers(responseHeaders)
                    .body("{\"ok\":true}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        try {
            client.newCall(request).execute().close()
        } finally {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
        return logs
    }
}
