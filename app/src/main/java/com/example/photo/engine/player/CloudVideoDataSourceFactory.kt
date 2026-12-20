package com.example.photo.engine.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.example.photo.engine.cloud.CloudMediaAuthRegistry
import com.example.photo.engine.cloud.CloudVideoStreamResolution
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dynamic Media3 `ResolvingDataSource.Factory` wrapper for Google Drive & Google Photos streams.
 *
 * Right before ExoPlayer opens or retries any HTTP stream, this resolver:
 * 1. Fetches a fresh OAuth `accessToken` (invalidating & silently refreshing if expired or forced).
 * 2. Checks whether Google Photos `baseUrl` is >= 45 minutes old (or if a 401/403/404 occurred),
 *    fetching a new `baseUrl=dv` URI and persisting it before handing the resolved `DataSpec` to
 *    `DefaultHttpDataSource`.
 */
@OptIn(UnstableApi::class)
class CloudVideoDataSourceFactory(
    private val ownerSubId: String,
    private val cloudMediaId: Long = 0L,
    private val upstreamFactory: DataSource.Factory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(20_000)
        .setReadTimeoutMs(30_000),
    private val streamResolver: (
        cloudMediaId: Long,
        ownerSubId: String,
        currentUri: Uri,
        forceRefresh: Boolean
    ) -> CloudVideoStreamResolution = CloudMediaAuthRegistry::resolveCloudVideoStream
) {
    private val forceRefreshNext = AtomicBoolean(false)

    fun requestForceRefresh() {
        forceRefreshNext.set(true)
    }

    fun buildResolvingFactory(): DataSource.Factory {
        val resolver = ResolvingDataSource.Resolver { dataSpec: DataSpec ->
            val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") {
                return@Resolver dataSpec
            }
            val shouldForce = forceRefreshNext.getAndSet(false)
            val resolved = runCatching {
                streamResolver(cloudMediaId, ownerSubId, dataSpec.uri, shouldForce)
            }.getOrElse {
                CloudVideoStreamResolution(dataSpec.uri, CloudMediaAuthRegistry.resolveToken(ownerSubId))
            }
            val updatedHeaders = buildAuthorizedHeaders(
                existingHeaders = dataSpec.httpRequestHeaders,
                accessToken = resolved.accessToken,
                uri = resolved.uri
            )
            dataSpec.buildUpon()
                .setUri(resolved.uri)
                .setHttpRequestHeaders(updatedHeaders)
                .build()
        }
        return ResolvingDataSource.Factory(upstreamFactory, resolver)
    }

    companion object {
        const val PROACTIVE_BASE_URL_REFRESH_MS = 45L * 60L * 1000L

        fun shouldProactivelyRefreshBaseUrl(
            baseUrlFetchedAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean = baseUrlFetchedAtMs <= 0L || (nowMs - baseUrlFetchedAtMs) >= PROACTIVE_BASE_URL_REFRESH_MS

        fun shouldAttachBearerHeader(uri: Uri): Boolean =
            shouldAttachBearerHeader(uri.toString())

        fun shouldAttachBearerHeader(rawUrl: String): Boolean {
            val parsed = runCatching { java.net.URI(rawUrl) }.getOrNull() ?: return false
            val scheme = parsed.scheme?.lowercase().orEmpty()
            if (scheme != "http" && scheme != "https") return false
            val host = parsed.host?.lowercase().orEmpty()
            return host.endsWith("googleapis.com") ||
                host.endsWith("googleusercontent.com") ||
                host.endsWith("google.com")
        }

        fun buildAuthorizedHeaders(
            existingHeaders: Map<String, String>,
            accessToken: String?,
            uri: Uri
        ): Map<String, String> =
            buildAuthorizedHeaders(existingHeaders, accessToken, uri.toString())

        fun buildAuthorizedHeaders(
            existingHeaders: Map<String, String>,
            accessToken: String?,
            urlString: String
        ): Map<String, String> {
            val cleanToken = accessToken?.trim().orEmpty()
            if (cleanToken.isBlank() || !shouldAttachBearerHeader(urlString)) {
                return existingHeaders
            }
            val merged = LinkedHashMap<String, String>(existingHeaders.size + 1)
            for ((k, v) in existingHeaders) {
                if (!k.equals("Authorization", ignoreCase = true)) {
                    merged[k] = v
                }
            }
            merged["Authorization"] = "Bearer $cleanToken"
            return merged
        }

        fun isRecoverableCloudPlaybackError(error: PlaybackException): Boolean {
            var cause: Throwable? = error.cause
            var depth = 0
            while (cause != null && depth < 6) {
                if (cause is HttpDataSource.InvalidResponseCodeException) {
                    return cause.responseCode in setOf(401, 403, 404, 410, 416)
                }
                cause = cause.cause
                depth++
            }
            return when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> true
                else -> false
            }
        }
    }
}
