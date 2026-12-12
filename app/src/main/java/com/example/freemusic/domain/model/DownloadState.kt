package com.example.freemusic.domain.model

enum class DownloadStatus {
    NOT_DOWNLOADED,
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
}

data class DownloadState(
    val trackId: String,
    val status: DownloadStatus = DownloadStatus.NOT_DOWNLOADED,
    val progressPercent: Int = 0,
    val localPath: String? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
) {
    val isPlayableOffline: Boolean
        get() = status == DownloadStatus.COMPLETED && !localPath.isNullOrBlank()
}

/** [com.example.freemusic.domain.repository.DownloadRepository.enqueue] 的结果，用于给 UI 明确反馈。 */
sealed interface DownloadRequestResult {
    data object Failed : DownloadRequestResult

    data object Enqueued : DownloadRequestResult

    data object AlreadyDownloaded : DownloadRequestResult

    data object NotAllowed : DownloadRequestResult

    data object InsufficientStorage : DownloadRequestResult
}
