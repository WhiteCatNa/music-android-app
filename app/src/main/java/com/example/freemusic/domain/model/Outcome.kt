package com.example.freemusic.domain.model

sealed interface AppError {
    data object Network : AppError

    data object Timeout : AppError

    /** 未配置在线曲库，此时 App 只能使用内置示例曲库。 */
    data object CatalogNotConfigured : AppError

    data class Server(val code: Int) : AppError

    data class Unknown(val cause: Throwable? = null) : AppError
}

sealed interface Outcome<out T> {
    data class Success<T>(val data: T) : Outcome<T>

    data class Failure(val error: AppError) : Outcome<Nothing>
}

inline fun <T, R> Outcome<T>.map(transform: (T) -> R): Outcome<R> = when (this) {
    is Outcome.Success -> Outcome.Success(transform(data))
    is Outcome.Failure -> this
}

fun <T> Outcome<T>.getOrNull(): T? = (this as? Outcome.Success)?.data

fun <T> Outcome<T>.getOrElse(fallback: T): T = getOrNull() ?: fallback
