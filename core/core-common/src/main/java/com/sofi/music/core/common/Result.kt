package com.sofi.music.core.common

sealed interface Result<out T> {
    data class Success<T>(val data: T) : Result<T>
    data class Error(val exception: Throwable) : Result<Nothing>
    data object Loading : Result<Nothing>
}

fun <T> Result<T>.getOrNull(): T? = when (this) {
    is Result.Success -> data
    else -> null
}

fun <T> Result<T>.getOrThrow(): T = when (this) {
    is Result.Success -> data
    is Result.Error -> throw exception
    is Result.Loading -> throw IllegalStateException("Result is still loading")
}

suspend fun <T> safeApiCall(call: suspend () -> T): Result<T> {
    return try {
        Result.Success(call())
    } catch (e: Exception) {
        Result.Error(e)
    }
}

/**
 * Synchronous result wrapper — the single replacement for the try/catch
 * boilerplate repeated across providers (DRY).
 */
inline fun <T> resultOf(block: () -> T): Result<T> =
    try {
        Result.Success(block())
    } catch (e: Exception) {
        Result.Error(e)
    }

/** Parse ISO-8601 / RFC-3339 timestamps from provider APIs; null on failure. */
fun String?.toInstantOrNull(): java.time.Instant? = this?.let {
    runCatching { java.time.OffsetDateTime.parse(it).toInstant() }.getOrNull()
}
