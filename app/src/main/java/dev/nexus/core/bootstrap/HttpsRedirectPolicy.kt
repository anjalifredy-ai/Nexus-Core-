package dev.nexus.core.bootstrap

import java.net.URL

/**
 * Restricts every initial and redirected download URL to an authenticated HTTPS
 * endpoint. Relative Location headers are resolved against the current URL.
 */
internal object HttpsRedirectPolicy {
    fun validate(value: String): String {
        val parsed = URL(value)
        require(parsed.protocol.equals("https", ignoreCase = true)) {
            "Only HTTPS downloads are allowed"
        }
        require(parsed.host.isNotBlank()) { "Download URL has no host" }
        require(parsed.userInfo == null) { "Credentials are not allowed in download URLs" }
        require(parsed.port == -1 || parsed.port in 1..65535) { "Invalid download URL port" }
        return parsed.toExternalForm()
    }

    fun resolve(currentUrl: String, location: String): String {
        require(location.isNotBlank()) { "Redirect Location is empty" }
        val resolved = URL(URL(validate(currentUrl)), location)
        return validate(resolved.toExternalForm())
    }
}
