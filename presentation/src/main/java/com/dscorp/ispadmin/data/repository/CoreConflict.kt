package com.dscorp.ispadmin.data.repository

import com.google.gson.JsonParser
import retrofit2.Response

/** The Core refused the change (HTTP 409); [message] is the Core's own text, ready to show. */
class CoreConflictException(message: String) : Exception(message) {
    companion object {
        const val FALLBACK = "El servidor rechazó el cambio. Actualiza la pantalla y vuelve a intentar."
    }
}

/** Like the repository's plain success check, but a 409 throws [CoreConflictException] with the Core's message. */
internal fun <T> Response<T>.successOrCoreConflict(): T {
    if (isSuccessful) return body() ?: throw Exception("Error")
    if (code() == 409) throw CoreConflictException(coreMessage() ?: CoreConflictException.FALLBACK)
    throw Exception("Error")
}

private fun Response<*>.coreMessage(): String? = runCatching { errorBody()?.string() }.getOrNull()
    ?.let { body -> runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() }
    ?.get("message")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
