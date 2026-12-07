package dev.jagoba.skinholder.dataservice.repository

import kotlinx.coroutines.CancellationException

internal inline fun <T> requestResult(request: () -> T): Result<T> = try {
    Result.success(request())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
