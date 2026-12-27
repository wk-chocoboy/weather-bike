package fr.bikeweather

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import okhttp3.ResponseBody
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Limite après décompression, même en l’absence de Content-Length.
internal fun ResponseBody.boundedText(limit: Long): String {
    if (contentLength() > limit || source().request(limit + 1)) throw IOException("Response too large")
    return source().readUtf8()
}

internal suspend fun Call.readJson(limit: Long): String = suspendCancellableCoroutine { result ->
    result.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = result.resumeWithException(e)

        override fun onResponse(call: Call, response: Response) {
            val text = try {
                response.use {
                    if (it.code != 200) throw Unavailable(it.code)
                    it.body?.boundedText(limit) ?: throw IOException()
                }
            } catch (e: IOException) {
                result.resumeWithException(e)
                return
            }
            result.resume(text)
        }
    })
}
