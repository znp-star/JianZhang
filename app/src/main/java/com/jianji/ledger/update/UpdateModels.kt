package com.jianji.ledger.update

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int = 0,
    val notes: String,
    val apkSizeBytes: Long,
    val downloadUrl: String,
    val releaseUrl: String,
    val sha256: String? = null,
)

sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

fun interface ReleaseFetcher {
    suspend fun fetchLatestReleaseJson(): String
}

interface UpdateChecker {
    suspend fun check(currentVersionName: String): UpdateCheckResult
}
