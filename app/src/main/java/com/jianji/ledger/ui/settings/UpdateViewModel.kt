package com.jianji.ledger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jianji.ledger.update.ApkDownloader
import com.jianji.ledger.update.ApkInstaller
import com.jianji.ledger.update.ApkVerification
import com.jianji.ledger.update.ApkVerifier
import com.jianji.ledger.update.DownloadResult
import com.jianji.ledger.update.UpdateCheckResult
import com.jianji.ledger.update.UpdateChecker
import com.jianji.ledger.update.UpdateInfo
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 更新流程界面状态：检查 → 发现新版本 → 下载 → 校验完成 → 调起系统安装器。 */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(
        val info: UpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : UpdateUiState
    data class ReadyToInstall(val info: UpdateInfo, val apk: File) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

/**
 * 更新状态机：手动/启动静默检查、下载进度、取消、校验与调起系统安装器。
 * 安装权限判断与安装动作提供带默认值的回调，默认委托给 [ApkInstaller]，便于单测替换。
 */
class UpdateViewModel(
    private val checker: UpdateChecker,
    private val downloader: ApkDownloader,
    private val verifier: ApkVerifier,
    private val installer: ApkInstaller,
    private val cacheDir: File,
    private val appVersionName: String,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val installAllowed: () -> Boolean = { installer.canInstallUnknownSources() },
    private val installAction: (File) -> Boolean = { installer.install(it) },
) : ViewModel() {

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var checkIsSilent = false
    private var downloadJob: Job? = null

    /** 每次取消/重新下载递增，旧任务迟到的进度或结果不再写入状态。 */
    private var downloadToken = 0

    /** 手动检查：显示 Checking，失败时按文案映射为 Error（格式异常保留，其余归为网络异常）。 */
    fun checkForUpdate() {
        if (downloadJob?.isActive == true) return
        val running = checkJob
        if (running?.isActive == true) {
            if (checkIsSilent) {
                // 启动静默检查尚未结束时用户手动检查：取消旧任务并立即进入可见的检查中状态。
                running.cancel()
            } else {
                return
            }
        }
        checkIsSilent = false
        _state.value = UpdateUiState.Checking
        checkJob = viewModelScope.launch {
            val result = runCheck()
            when (result) {
                is UpdateCheckResult.Available -> _state.value = UpdateUiState.Available(result.info)
                UpdateCheckResult.UpToDate -> _state.value = UpdateUiState.UpToDate
                is UpdateCheckResult.Failed -> _state.value = UpdateUiState.Error(normalizeCheckError(result.message))
            }
        }
    }

    /** 启动自动检查：未开启直接返回（不发任何请求）；开启时静默检查，失败或无更新不打扰用户。 */
    fun checkOnStartupIfEnabled(enabled: Boolean) {
        if (!enabled) return
        if (checkJob?.isActive == true || downloadJob?.isActive == true) return
        checkIsSilent = true
        checkJob = viewModelScope.launch {
            val result = runCheck()
            _state.value = when (result) {
                is UpdateCheckResult.Available -> UpdateUiState.Available(result.info)
                UpdateCheckResult.UpToDate -> UpdateUiState.Idle
                is UpdateCheckResult.Failed -> UpdateUiState.Idle
            }
        }
    }

    private suspend fun runCheck(): UpdateCheckResult = try {
        withContext(ioDispatcher) { checker.check(appVersionName) }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        UpdateCheckResult.Failed(NETWORK_ERROR_MESSAGE)
    }

    private fun normalizeCheckError(message: String): String =
        if (message == FORMAT_ERROR_MESSAGE) FORMAT_ERROR_MESSAGE else NETWORK_ERROR_MESSAGE

    /** 仅在 Available 时启动下载；下载到 cacheDir，校验合法后进入 ReadyToInstall。 */
    fun startDownload() {
        val available = _state.value as? UpdateUiState.Available ?: return
        if (downloadJob?.isActive == true) return
        val info = available.info
        val token = ++downloadToken
        _state.value = UpdateUiState.Downloading(
            info = info,
            downloadedBytes = 0L,
            totalBytes = info.apkSizeBytes.coerceAtLeast(0L),
        )
        downloadJob = viewModelScope.launch {
            try {
                val result = downloader.download(info, cacheDir) { downloaded, _ ->
                    if (token == downloadToken) {
                        _state.value = UpdateUiState.Downloading(
                            info = info,
                            downloadedBytes = downloaded,
                            totalBytes = maxOf(info.apkSizeBytes, downloaded),
                        )
                    }
                }
                if (token != downloadToken) return@launch
                when (result) {
                    is DownloadResult.Success -> {
                        val verification = try {
                            withContext(ioDispatcher) { verifier.verify(result.file, info) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            ApkVerification.Invalid("安装包校验失败")
                        }
                        if (token != downloadToken) return@launch
                        _state.value = when (verification) {
                            ApkVerification.Valid -> UpdateUiState.ReadyToInstall(info, result.file)
                            is ApkVerification.Invalid -> UpdateUiState.Error(VERIFY_FAILED_MESSAGE)
                        }
                    }
                    DownloadResult.Cancelled -> _state.value = UpdateUiState.Available(info)
                    is DownloadResult.Failed -> _state.value = UpdateUiState.Error(
                        result.message.ifBlank { DOWNLOAD_FAILED_MESSAGE },
                    )
                }
            } catch (e: CancellationException) {
                // cancelDownload()/onCleared() 已取消任务，由取消方恢复状态。
                throw e
            } catch (_: Exception) {
                if (token == downloadToken) {
                    _state.value = UpdateUiState.Error(DOWNLOAD_FAILED_MESSAGE)
                }
            }
        }
    }

    /** 取消下载：停止协程并立即回到可重试的 Available 状态（.part 由 downloader 清理）。 */
    fun cancelDownload() {
        val current = _state.value as? UpdateUiState.Downloading ?: return
        downloadToken++
        downloadJob?.cancel()
        downloadJob = null
        _state.value = UpdateUiState.Available(current.info)
    }

    /** 仅 ReadyToInstall 生效；未授权“安装未知应用”时保持状态由界面引导授权；启动失败进入 Error。 */
    fun installDownloaded() {
        val current = _state.value as? UpdateUiState.ReadyToInstall ?: return
        if (!canInstallUnknownSources()) return
        val started = try {
            installAction(current.apk)
        } catch (_: Exception) {
            false
        }
        if (!started) {
            _state.value = UpdateUiState.Error(INSTALL_FAILED_MESSAGE)
        }
    }

    /**
     * 关闭更新弹窗：Available/UpToDate/Error/ReadyToInstall 回到 Idle；
     * Checking 与 Downloading 不在此处理（下载需明确取消）。
     */
    fun dismissDialog() {
        when (_state.value) {
            is UpdateUiState.Available,
            UpdateUiState.UpToDate,
            is UpdateUiState.Error,
            is UpdateUiState.ReadyToInstall,
            -> _state.value = UpdateUiState.Idle
            UpdateUiState.Idle,
            UpdateUiState.Checking,
            is UpdateUiState.Downloading,
            -> Unit
        }
    }

    fun openUnknownSourcesSettings() {
        runCatching { installer.openUnknownSourcesSettings() }
    }

    /** 是否已允许“安装未知应用”；界面据此决定直接安装还是弹权限引导。 */
    fun canInstallUnknownSources(): Boolean = runCatching { installAllowed() }.getOrDefault(false)

    /** 计划接口别名，与 [canInstallUnknownSources] 等价。 */
    fun installUnknownSourcesAllowed(): Boolean = canInstallUnknownSources()

    override fun onCleared() {
        downloadToken++
        checkJob?.cancel()
        downloadJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val NETWORK_ERROR_MESSAGE = "无法连接更新服务，请检查网络"
        const val FORMAT_ERROR_MESSAGE = "更新信息格式异常"
        const val VERIFY_FAILED_MESSAGE = "安装包校验失败，请重试"
        const val INSTALL_FAILED_MESSAGE = "无法启动系统安装器，请检查安装权限"
        const val DOWNLOAD_FAILED_MESSAGE = "下载失败，请检查网络或存储空间"
    }
}
