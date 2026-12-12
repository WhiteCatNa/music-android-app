package com.example.freemusic.data.repository

import android.util.Log
import com.example.freemusic.domain.model.AppError
import com.example.freemusic.domain.model.Outcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

private const val CATALOG_TIMEOUT_MS = 8_000L

internal suspend fun <T> catalogRequest(dispatcher: CoroutineDispatcher, block: suspend () -> T): Outcome<T> = withContext(dispatcher) {
    try {
        // 连接和读取超时无法约束 DNS 与多地址重试的总等待时间。只限制曲库查询，音频下载独立处理。
        withTimeoutOrNull(CATALOG_TIMEOUT_MS) { Outcome.Success(block()) }
            ?: Outcome.Failure(AppError.Timeout)
    } catch (error: SocketTimeoutException) {
        Log.w("MusicCatalog", "曲库请求超时", error)
        Outcome.Failure(AppError.Timeout)
    } catch (error: IOException) {
        Log.w("MusicCatalog", "曲库请求网络失败", error)
        Outcome.Failure(AppError.Network)
    } catch (error: HttpException) {
        Log.w("MusicCatalog", "曲库返回 HTTP ${error.code()}", error)
        Outcome.Failure(AppError.Server(error.code()))
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.e("MusicCatalog", "曲库请求失败", error)
        Outcome.Failure(AppError.Unknown(error))
    }
}
