package io.github.techtsantana.kiaconnect.core.api

/**
 * Resultado de interpretar una respuesta de la API de Kia: un valor o un [ApiError].
 *
 * Los errores son valores, no excepciones: no llevan traza ni `cause`, así que no pueden arrastrar
 * el cuerpo de la respuesta hasta logcat ni hasta los informes de CI.
 */
sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>

    data class Failure(val error: ApiError) : ApiResult<Nothing>
}
