package io.legado.app.domain.model

import java.util.Locale

/**
 * 书源的站点标识，用来识别“地址写法不同、实际是同一个站点”的书源版本。
 *
 * - 域名地址只看域名：忽略协议、端口、路径和开头的 `www.`，
 *   `https://a.com`、`http://a.com:8080/x`、`https://www.a.com/` 视为同一站点。
 * - IP 地址看 IP + 端口：未写端口时按协议默认端口（http 80、https 443）补齐。
 *   localhost、内网主机名这类不含点的地址也按此规则比较。
 * - 不是 `scheme://host` 形式的地址（本地书源等自定义主键）没有站点标识，返回 null。
 */
object SourceSiteKey {

    fun of(sourceUrl: String): String? {
        val trimmed = sourceUrl.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = trimmed.substring(0, schemeEnd).lowercase(Locale.ROOT)
        // 去掉路径、查询串、片段和登录信息，只留主机与端口
        val authority = trimmed.substring(schemeEnd + 3)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
        val rawHost: String
        val portText: String?
        if (authority.startsWith("[")) {
            // IPv6 字面量带方括号，端口在右括号之后
            val bracketEnd = authority.indexOf(']')
            if (bracketEnd <= 1) return null
            rawHost = authority.substring(0, bracketEnd + 1)
            portText = authority.substring(bracketEnd + 1).removePrefix(":").ifEmpty { null }
        } else {
            val colon = authority.lastIndexOf(':')
            if (colon < 0) {
                rawHost = authority
                portText = null
            } else {
                rawHost = authority.substring(0, colon)
                portText = authority.substring(colon + 1)
            }
        }
        val host = rawHost.lowercase(Locale.ROOT).removeSuffix(".")
        if (host.isEmpty()) return null
        // 未写端口，或只带了一个冒号（https://a.com:/），都按协议默认端口算
        val port = if (portText.isNullOrEmpty()) {
            defaultPort(scheme)
        } else {
            portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        }
        return if (isAddressLike(host)) {
            "address://$host:${port ?: "?"}"
        } else {
            "domain://" + host.removePrefix("www.")
        }
    }

    private fun defaultPort(scheme: String): Int? = when (scheme) {
        "http", "ws" -> 80
        "https", "wss" -> 443
        else -> null
    }

    /** IPv4 字面量、带方括号的 IPv6、以及不含点的主机名，都按“地址 + 端口”识别 */
    private fun isAddressLike(host: String): Boolean {
        if (host.startsWith("[")) return true
        if (!host.contains('.')) return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all { it in '0'..'9' } && part.toInt() <= 255
        }
    }
}
