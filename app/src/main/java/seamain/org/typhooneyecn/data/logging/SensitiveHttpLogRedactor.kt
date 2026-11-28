package seamain.org.typhooneyecn.data.logging

import okhttp3.logging.HttpLoggingInterceptor
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/**
 * 调试 HTTP 日志脱敏。
 *
 * [HttpLoggingInterceptor] 的 BASIC 级别会打印完整 URL。聚合数据把密钥放在 `key`
 * 查询参数里，和风天气也可能带 `key` / `token`，或把凭证放在 `Authorization`、
 * `X-QW-Api-Key` 等请求头里。这里只改写即将写入 logcat 的文本，不修改真实请求。
 *
 * 不解析 JSON body。当前 debug 级别是 BASIC，本来就不会打印 body；release 是 NONE。
 */
internal object SensitiveHttpLogRedactor {
    const val REDACTED: String = "***"

    /**
     * 归一化后的敏感名称：去掉 `_`、`-` 并转小写，因此 `api_key`、`api-key`、`apiKey`
     * 都落在 `apikey`。比较的是完整名称，`keyword`、`signal`、`sign_type` 不会命中。
     */
    private val sensitiveNames: Set<String> = setOf(
        "key",
        "token",
        "apikey",
        "accesstoken",
        "sign",
        "signature",
        "sig",
        "secret",
        "password",
        "passwd",
        "pwd",
        "jwt",
        "refreshtoken",
        "idtoken",
        "appkey",
        "appsecret",
        "apisecret",
        "secretkey",
        "accesskey",
        "privatekey",
        "sessiontoken",
        "authtoken",
        "clientsecret",
        "credential",
        "credentials",
        "cookie",
    )

    /** 查询参数里通常不会出现、但请求头里是凭证的名称。 */
    private val extraHeaderNames: Set<String> = setOf(
        "authorization",
        "proxyauthorization",
        "setcookie",
        "wwwauthenticate",
        "authentication",
        "authenticate",
    )

    /** 归一化后更长的头名称若以此结尾，也视为凭证头，例如 `xapikey`、`xqwapikey`。 */
    private val sensitiveHeaderSuffixes: List<String> = listOf(
        "apikey",
        "token",
        "secret",
        "password",
        "authorization",
        "signature",
    )

    /**
     * 交给 OkHttp [HttpLoggingInterceptor.redactHeader] 的头。匹配忽略大小写。
     * 未列入的同类头仍会由 [redact] 在写入 logger 前遮住。
     */
    val okHttpHeadersToRedact: List<String> = listOf(
        "Authorization",
        "Proxy-Authorization",
        "WWW-Authenticate",
        "Authentication",
        "Cookie",
        "Set-Cookie",
        "X-QW-Api-Key",
        "X-Api-Key",
        "Api-Key",
        "X-Auth-Token",
        "X-Access-Token",
        "X-Api-Token",
    )

    private val headerName = Regex("^[!#\$%&'*+\\-.^_`|~0-9A-Za-z]+$")
    private val urlPattern = Regex("(?:https?:)?//[^\\s]+", RegexOption.IGNORE_CASE)

    fun redact(message: String): String {
        if (message.isEmpty()) return message
        val out = StringBuilder(message.length + 8)
        var start = 0
        var index = 0
        while (index < message.length) {
            val current = message[index]
            if (current == '\n' || current == '\r') {
                out.append(redactLine(message.substring(start, index)))
                out.append(current)
                if (current == '\r' && index + 1 < message.length && message[index + 1] == '\n') {
                    index++
                    out.append('\n')
                }
                start = index + 1
            }
            index++
        }
        if (start < message.length) {
            out.append(redactLine(message.substring(start)))
        }
        return out.toString()
    }

    fun isSensitiveQueryParameter(name: String): Boolean = normalize(name) in sensitiveNames

    fun isSensitiveHeader(name: String): Boolean {
        if (isSensitiveQueryParameter(name) || isExtraHeader(name)) return true
        val normalized = normalize(name)
        if (sensitiveHeaderSuffixes.any { suffix ->
                normalized.length > suffix.length && normalized.endsWith(suffix)
            }
        ) {
            return true
        }
        return name.split('-', '_').any { segment ->
            segment.isNotEmpty() && (isSensitiveQueryParameter(segment) || isExtraHeader(segment))
        }
    }

    private fun redactLine(line: String): String = redactHeaderLine(line) ?: redactUrls(line)

    /**
     * OkHttp 每个头单独一行，格式为 `Name: value`。
     * 返回 null 表示这行不是头（例如带 `https://` 的请求行），交给 URL 改写。
     */
    private fun redactHeaderLine(line: String): String? {
        val colon = line.indexOf(':')
        if (colon <= 0) return null
        val name = line.substring(0, colon)
        if (!headerName.matches(name)) return null
        val remainder = line.substring(colon + 1)
        val valueStart = remainder.indexOfFirst { !it.isWhitespace() }.let { found ->
            if (found < 0) remainder.length else found
        }
        val leading = remainder.substring(0, valueStart)
        val value = remainder.substring(valueStart)
        val schemeLine = value.startsWith("//") &&
            (name.equals("http", ignoreCase = true) || name.equals("https", ignoreCase = true))
        if (schemeLine) return null
        return if (isSensitiveHeader(name)) {
            "$name:$leading$REDACTED"
        } else {
            "$name:$leading${redactUrls(value)}"
        }
    }

    private fun redactUrls(text: String): String =
        urlPattern.replace(text) { match -> redactUrl(match.value) }

    private fun redactUrl(url: String): String {
        val queryStart = url.indexOf('?')
        if (queryStart < 0 || queryStart == url.lastIndex) return url
        val fragmentStart = url.indexOf('#', queryStart + 1)
        val queryEnd = if (fragmentStart >= 0) fragmentStart else url.length
        val query = url.substring(queryStart + 1, queryEnd)
        if (query.isEmpty()) return url
        val redacted = query.split('&').joinToString("&", transform = ::redactQueryComponent)
        return url.substring(0, queryStart + 1) + redacted + url.substring(queryEnd)
    }

    private fun redactQueryComponent(component: String): String {
        val separator = component.indexOf('=')
        if (separator < 0) return component
        val rawName = component.substring(0, separator)
        if (!isSensitiveQueryParameter(decodeQueryName(rawName))) return component
        return "$rawName=$REDACTED"
    }

    private fun decodeQueryName(rawName: String): String =
        try {
            URLDecoder.decode(rawName, StandardCharsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            rawName
        }

    private fun isExtraHeader(name: String): Boolean = normalize(name) in extraHeaderNames

    private fun normalize(name: String): String = buildString(name.length) {
        for (char in name) {
            if (char.isLetterOrDigit()) append(char.lowercaseChar())
        }
    }
}

/** 在默认平台 logger（Android 上为 logcat）之前打码。 */
internal class RedactingHttpLogger(
    private val delegate: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT,
) : HttpLoggingInterceptor.Logger {
    override fun log(message: String) {
        delegate.log(SensitiveHttpLogRedactor.redact(message))
    }
}

/** debug 保持 BASIC，只是请求行里的密钥会被打码；release 不打印。 */
internal fun debugHttpLoggingLevel(debug: Boolean): HttpLoggingInterceptor.Level =
    if (debug) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE

internal fun redactingHttpLoggingInterceptor(
    level: HttpLoggingInterceptor.Level,
    delegate: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT,
): HttpLoggingInterceptor =
    HttpLoggingInterceptor(RedactingHttpLogger(delegate)).apply {
        this.level = level
        for (name in SensitiveHttpLogRedactor.okHttpHeadersToRedact) {
            redactHeader(name)
        }
    }
