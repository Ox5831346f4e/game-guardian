package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit

sealed class DownloadResult {
    data class Success(val content: String, val sizeBytes: Long, val suggestedName: String) : DownloadResult()
    data class Failure(val reason: String) : DownloadResult()
}

object HttpsUrlValidator {
    const val MAX_SCRIPT_BYTES: Long = 512L * 1024L // 512 KB cap

    fun validate(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "URL cannot be empty."
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return "Malformed URL syntax."
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return "Only HTTPS URLs are permitted for script downloads."
        }
        val host = uri.host?.lowercase()?.trim()
        if (host.isNullOrEmpty()) {
            return "URL must include a valid hostname."
        }
        if (isDisallowedHostLiteral(host)) {
            return "Local or private network hosts are blocked."
        }
        return null
    }

    fun isDisallowedHostLiteral(host: String): Boolean {
        val h = host.lowercase().removePrefix("[").removeSuffix("]")
        if (h == "localhost" || h.endsWith(".localhost") || h == "0.0.0.0" || h == "::1") {
            return true
        }
        // Check literal IPv4 ranges without triggering DNS lookups
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            if (a == 127 || a == 10 || a == 0) return true
            if (a == 192 && b == 168) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
        }
        return false
    }

    fun isDisallowedAddress(address: InetAddress): Boolean {
        return address.isLoopbackAddress ||
            address.isSiteLocalAddress ||
            address.isLinkLocalAddress ||
            address.isAnyLocalAddress ||
            address.isMulticastAddress
    }

    fun extractSuggestedFileName(rawUrl: String): String {
        return try {
            val path = URI(rawUrl.trim()).path.orEmpty()
            val segment = path.substringAfterLast('/').trim()
            val cleaned = segment.replace(Regex("[^A-Za-z0-9._-]"), "_")
            when {
                cleaned.isBlank() -> "remote_script.lua"
                cleaned.endsWith(".lua", ignoreCase = true) -> cleaned
                else -> "$cleaned.lua"
            }
        } catch (_: Exception) {
            "remote_script.lua"
        }
    }
}

class HttpsScriptDownloader(
    private val client: OkHttpClient = defaultClient()
) {
    suspend fun download(rawUrl: String): DownloadResult = withContext(Dispatchers.IO) {
        val validationError = HttpsUrlValidator.validate(rawUrl)
        if (validationError != null) {
            return@withContext DownloadResult.Failure(validationError)
        }
        val cleanUrl = rawUrl.trim()

        try {
            val host = URI(cleanUrl).host
            if (host != null) {
                val resolved = InetAddress.getAllByName(host)
                if (resolved.any { HttpsUrlValidator.isDisallowedAddress(it) }) {
                    return@withContext DownloadResult.Failure("Host resolves to a restricted local/private address.")
                }
            }

            val request = Request.Builder()
                .url(cleanUrl)
                .header("Accept", "text/plain, text/x-lua, application/octet-stream, */*")
                .header("User-Agent", "X140N-Injector-Sandbox/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                val finalScheme = response.request.url.scheme
                if (!finalScheme.equals("https", ignoreCase = true)) {
                    return@withContext DownloadResult.Failure("Redirect downgraded to non-HTTPS protocol.")
                }
                if (!response.isSuccessful) {
                    return@withContext DownloadResult.Failure("HTTP ${response.code}: ${response.message.ifBlank { "Request failed" }}")
                }
                val body = response.body
                    ?: return@withContext DownloadResult.Failure("Server returned an empty response body.")

                val declaredLength = body.contentLength()
                if (declaredLength > HttpsUrlValidator.MAX_SCRIPT_BYTES) {
                    return@withContext DownloadResult.Failure("Script exceeds 512 KB maximum size limit.")
                }

                val buffer = ByteArray(8192)
                val out = ByteArrayOutputStream()
                var totalRead = 0L
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalRead += read
                        if (totalRead > HttpsUrlValidator.MAX_SCRIPT_BYTES) {
                            return@withContext DownloadResult.Failure("Download aborted: exceeded 512 KB limit.")
                        }
                        out.write(buffer, 0, read)
                    }
                }

                val text = out.toString(Charsets.UTF_8.name())
                if (text.isBlank()) {
                    return@withContext DownloadResult.Failure("Downloaded script file is empty.")
                }
                val suggestedName = HttpsUrlValidator.extractSuggestedFileName(cleanUrl)
                DownloadResult.Success(
                    content = text,
                    sizeBytes = totalRead,
                    suggestedName = suggestedName
                )
            }
        } catch (e: Exception) {
            DownloadResult.Failure(e.message ?: "HTTPS download failed.")
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.RESTRICTED_TLS))
            .build()
    }
}
