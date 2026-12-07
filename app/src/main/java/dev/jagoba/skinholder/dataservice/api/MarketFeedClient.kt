package dev.jagoba.skinholder.dataservice.api

import com.google.gson.stream.MalformedJsonException
import dev.jagoba.skinholder.dataservice.MarketFeedLimitException
import java.io.EOFException
import java.io.IOException
import java.io.InputStreamReader
import java.io.InterruptedIOException
import java.io.Reader
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer

internal const val MAX_FEED_DECOMPRESSED_BYTES = 32L * 1024 * 1024

internal fun marketClientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
    .callTimeout(30, TimeUnit.SECONDS)

internal class MarketFeedClient(
    private val client: Call.Factory,
    private val maxDecompressedBytes: Long = MAX_FEED_DECOMPRESSED_BYTES,
) {

    suspend fun <T> download(url: String, read: (Reader) -> T): T = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) = continuation.resumeWith(
                    runCatching {
                        response.use {
                            if (!it.isSuccessful) throw MarketHttpException(it.code)
                            val body = it.body
                            if (body.contentLength() > maxDecompressedBytes) {
                                throw MarketFeedLimitException("Feed exceeds $maxDecompressedBytes bytes")
                            }
                            val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
                            val bounded = BoundedSource(body.source(), maxDecompressedBytes).buffer()
                            InputStreamReader(bounded.inputStream(), charset).use(read)
                        }
                    },
                )
            },
        )
    }
}

private class BoundedSource(delegate: Source, private val maxBytes: Long) : ForwardingSource(delegate) {
    private var totalBytes = 0L

    override fun read(sink: Buffer, byteCount: Long): Long {
        val remaining = maxBytes - totalBytes
        val limit = if (remaining < Long.MAX_VALUE) remaining + 1 else Long.MAX_VALUE
        val read = super.read(sink, minOf(byteCount, limit))
        if (read > 0L) {
            totalBytes += read
            if (totalBytes > maxBytes) throw MarketFeedLimitException("Feed exceeds $maxBytes bytes")
        }
        return read
    }
}

internal class MarketHttpException(val code: Int) : IOException("HTTP $code")

internal fun marketFailureLog(source: String, error: Throwable): String {
    val (category, httpCode) = when (error) {
        is MarketHttpException -> "http" to error.code.toString()

        is InterruptedIOException -> "timeout" to "none"

        is MalformedJsonException, is EOFException, is IllegalStateException, is MarketFeedLimitException ->
            "json" to "none"

        is IOException -> "network" to "none"

        else -> "json" to "none"
    }
    return marketFailureLog(source, category, httpCode)
}

internal fun marketFailureLog(source: String, category: String, httpCode: String = "none"): String =
    "$source unavailable (category=$category, http=$httpCode)"

internal suspend fun <T> retryBuffDownload(pause: suspend () -> Unit, download: suspend () -> T): T = try {
    download()
} catch (e: IOException) {
    val shouldRetry = when (e) {
        is MarketHttpException -> e.code in 500..599
        is MalformedJsonException, is EOFException, is MarketFeedLimitException -> false
        else -> true
    }
    if (!shouldRetry) throw e
    pause()
    download()
}
