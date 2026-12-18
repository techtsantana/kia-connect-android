package io.github.techtsantana.kiaconnect.data.net

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/**
 * enqueue + suspendCancellableCoroutine; la cancelación llama a call.cancel(). Lanza IOException.
 *
 * El [Callback] solo reanuda la corrutina: ni lee el cuerpo ni lanza, porque OkHttp registra en logcat la
 * excepción que salga de `onResponse` (S2 d). Si la corrutina ya estaba cancelada, la respuesta se cierra.
 */
internal suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, value, _ -> value.close() }
            }
        },
    )
}
