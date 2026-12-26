package app.siansa.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URLDecoder

/** A server address split into a clean base URL and any login written into it (user:pass@host). */
data class ServerAddress(val url: String, val user: String?, val password: String?)

class AddressException(message: String) : Exception(message)

/**
 * Accepts what people paste: no scheme, a login in the address, a trailing slash,
 * or Navidrome's web address (…/app/#/album/…). Throws [AddressException] with a readable reason.
 */
fun parseAddress(raw: String): ServerAddress {
    var text = raw.trim()
    if (text.isEmpty()) return ServerAddress("", null, null)
    if (!text.startsWith("http://", true) && !text.startsWith("https://", true)) text = "http://$text"
    val schemeEnd = text.indexOf("://") + 3
    val scheme = text.substring(0, schemeEnd).lowercase()
    var rest = text.substring(schemeEnd).substringBefore('#').substringBefore('?')

    // A login sits before the last '@' of the host part, so passwords may contain ':' '/' or '@'.
    var user: String? = null
    var password: String? = null
    val at = rest.lastIndexOf('@')
    if (at >= 0) {
        val credentials = rest.substring(0, at)
        rest = rest.substring(at + 1)
        val colon = credentials.indexOf(':')
        user = decode(if (colon >= 0) credentials.substring(0, colon) else credentials)
        password = if (colon >= 0) decode(credentials.substring(colon + 1)) else ""
    }

    var path = rest.substringAfter('/', "").trimEnd('/')
    val host = rest.substringBefore('/')
    if (path == "app" || path.endsWith("/app")) path = path.removeSuffix("app").trimEnd('/')
    val url = scheme + host + if (path.isNotEmpty()) "/$path" else ""

    val parsed = url.toHttpUrlOrNull()
        ?: throw AddressException(
            "\"$host\" isn't a valid server address. Use the form 192.168.1.10:4533, with the port as a number."
        )
    if (parsed.host.isBlank()) throw AddressException("The address is missing a server name or IP")
    return ServerAddress(url, user?.takeIf { it.isNotEmpty() }, password)
}

private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
