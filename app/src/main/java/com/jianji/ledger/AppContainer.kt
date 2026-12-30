package com.jianji.ledger

import android.os.Build
import android.content.Context
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.ExpenseRepository
import com.jianji.ledger.data.NoopPendingNotifier
import com.jianji.ledger.data.PendingNotificationManager
import com.jianji.ledger.data.PendingNotifier
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.backup.BackupService
import com.jianji.ledger.data.backup.BackupValidator
import com.jianji.ledger.data.backup.RoomBackupStore
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.update.ApkDownloader
import com.jianji.ledger.update.ApkInspector
import com.jianji.ledger.update.ApkInstaller
import com.jianji.ledger.update.ApkVerifier
import com.jianji.ledger.update.GitHubReleaseClient
import com.jianji.ledger.update.HttpsReleaseFetcher
import com.jianji.ledger.update.PackageManagerApkInspector
import com.jianji.ledger.update.ReleaseFetcher
import com.jianji.ledger.update.UpdateChecker
import com.jianji.ledger.update.UrlStreamFetcher
import com.jianji.ledger.voice.NoopSpeechRecognizer
import com.jianji.ledger.voice.OfflineVoiceEngine
import com.jianji.ledger.voice.SpeechRecognizer
import java.io.File

class AppContainer internal constructor(
    val database: AppDatabase,
    val settingsRepository: SettingsRepository,
    val speechRecognizer: SpeechRecognizer = NoopSpeechRecognizer,
    val pendingNotifier: PendingNotifier = NoopPendingNotifier,
    private val appContext: Context,
) {
    val categoryRepository: CategoryRepository = CategoryRepository(database)
    val expenseRepository: ExpenseRepository = ExpenseRepository(database)
    val roomBackupStore: RoomBackupStore = RoomBackupStore(database)
    val backupService: BackupService = BackupService(
        store = roomBackupStore,
        settingsStore = settingsRepository,
        validator = BackupValidator(),
    )

    // 更新模块（唯一联网能力）：检查、下载、校验、调起系统安装器。
    val releaseFetcher: ReleaseFetcher = HttpsReleaseFetcher(BuildConfig.UPDATE_API_URL)
    val updateChecker: UpdateChecker = GitHubReleaseClient(
        releaseFetcher,
        deviceAbis = Build.SUPPORTED_ABIS.toList(),
    )
    val apkDownloader: ApkDownloader = ApkDownloader(UrlStreamFetcher())
    val apkInspector: ApkInspector = PackageManagerApkInspector(appContext)
    val apkVerifier: ApkVerifier = ApkVerifier(apkInspector)
    val apkInstaller: ApkInstaller = ApkInstaller(appContext)

    /** 更新安装包缓存目录，与 file_paths.xml 的 cache-path `updates/` 对应。 */
    val updateCacheDir: File get() = File(appContext.cacheDir, "updates")

    /** 首次语音输入前加载离线模型；非 OfflineVoiceEngine（如测试 Noop）直接视为就绪。 */
    suspend fun ensureVoiceReady(): Boolean =
        (speechRecognizer as? OfflineVoiceEngine)?.ensureLoaded() ?: true

    constructor(context: Context) : this(
        database = AppDatabase.create(context.applicationContext),
        settingsRepository = SettingsRepository.create(context.applicationContext),
        // 构造轻量，模型加载由 OfflineVoiceEngine.ensureLoaded() 在首次语音输入时触发。
        speechRecognizer = OfflineVoiceEngine(context.applicationContext ?: context),
        pendingNotifier = PendingNotificationManager(context.applicationContext ?: context),
        appContext = context.applicationContext ?: context,
    )
}
