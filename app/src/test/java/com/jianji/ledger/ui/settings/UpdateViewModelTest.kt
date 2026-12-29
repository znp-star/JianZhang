package com.jianji.ledger.ui.settings

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.update.ApkDownloader
import com.jianji.ledger.update.ApkIdentity
import com.jianji.ledger.update.ApkInspector
import com.jianji.ledger.update.ApkInstaller
import com.jianji.ledger.update.ApkVerifier
import com.jianji.ledger.update.StreamFetcher
import com.jianji.ledger.update.UpdateCheckResult
import com.jianji.ledger.update.UpdateChecker
import com.jianji.ledger.update.UpdateInfo
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * UpdateViewModel 状态机单测：使用真实 ApkDownloader（fake 流）与真实 ApkVerifier（fake 解析器），
 * 安装权限与安装动作通过可选回调注入，保证在 JVM/Robolectric 下稳定验证。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class UpdateViewModelTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeChecker(var result: UpdateCheckResult) : UpdateChecker {
        var calls = 0
        var lastVersionName: String? = null
        override suspend fun check(currentVersionName: String): UpdateCheckResult {
            calls++
            lastVersionName = currentVersionName
            return result
        }
    }

    private fun info(
        size: Long = 4,
        notes: String = "更新说明",
    ) = UpdateInfo(
        versionName = "1.1.0",
        versionCode = 2,
        notes = notes,
        apkSizeBytes = size,
        downloadUrl = "https://example.com/jianzhang-1.1.0.apk",
        releaseUrl = "https://example.com/releases/tag/v1.1.0",
    )

    private fun tempDir(): File = Files.createTempDirectory("jianzhang-update-vm").toFile()

    private fun newVm(
        checker: UpdateChecker,
        downloader: ApkDownloader = ApkDownloader(
            StreamFetcher { ByteArrayInputStream(ByteArray(0)) },
            UnconfinedTestDispatcher(),
        ),
        verifier: ApkVerifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }),
        cacheDir: File = tempDir(),
        ioDispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(),
        installAllowed: () -> Boolean = { true },
        installAction: (File) -> Boolean = { true },
    ) = UpdateViewModel(
        checker = checker,
        downloader = downloader,
        verifier = verifier,
        installer = ApkInstaller(app),
        cacheDir = cacheDir,
        appVersionName = "1.0.0",
        ioDispatcher = ioDispatcher,
        installAllowed = installAllowed,
        installAction = installAction,
    )

    private fun downloaderFor(payload: ByteArray, dispatcher: CoroutineDispatcher) =
        ApkDownloader(StreamFetcher { ByteArrayInputStream(payload) }, dispatcher)

    private fun awaitCondition(timeoutMs: Long = 3_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("条件在 ${timeoutMs}ms 内未满足", condition())
    }

    @Test
    fun manualCheckAvailableShowsAvailableAndDismissReturnsIdle() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val checker = FakeChecker(UpdateCheckResult.Available(info()))
        val vm = newVm(checker, ioDispatcher = UnconfinedTestDispatcher(testScheduler))

        vm.checkForUpdate()
        assertEquals(UpdateUiState.Checking, vm.state.value)
        assertEquals(0, checker.calls)

        advanceUntilIdle()
        assertEquals(UpdateUiState.Available(info()), vm.state.value)
        assertEquals(1, checker.calls)
        assertEquals("1.0.0", checker.lastVersionName)

        vm.dismissDialog()
        assertEquals(UpdateUiState.Idle, vm.state.value)
    }

    @Test
    fun manualCheckFailureMapsNetworkMessageAndKeepsFormatError() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val ioDispatcher = UnconfinedTestDispatcher(testScheduler)

        val networkVm = newVm(FakeChecker(UpdateCheckResult.Failed("x")), ioDispatcher = ioDispatcher)
        networkVm.checkForUpdate()
        advanceUntilIdle()
        assertEquals(UpdateUiState.Error("无法连接更新服务，请检查网络"), networkVm.state.value)
        networkVm.dismissDialog()
        assertEquals(UpdateUiState.Idle, networkVm.state.value)

        val formatVm = newVm(FakeChecker(UpdateCheckResult.Failed("更新信息格式异常")), ioDispatcher = ioDispatcher)
        formatVm.checkForUpdate()
        advanceUntilIdle()
        assertEquals(UpdateUiState.Error("更新信息格式异常"), formatVm.state.value)

        val upToDateVm = newVm(FakeChecker(UpdateCheckResult.UpToDate), ioDispatcher = ioDispatcher)
        upToDateVm.checkForUpdate()
        advanceUntilIdle()
        assertEquals(UpdateUiState.UpToDate, upToDateVm.state.value)
        upToDateVm.dismissDialog()
        assertEquals(UpdateUiState.Idle, upToDateVm.state.value)
    }

    @Test
    fun manualCheckDoesNotStartConcurrentDuplicate() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<UpdateCheckResult>()
        val checker = object : UpdateChecker {
            var calls = 0
            override suspend fun check(currentVersionName: String): UpdateCheckResult {
                calls++
                return gate.await()
            }
        }
        val vm = newVm(checker, ioDispatcher = UnconfinedTestDispatcher(testScheduler))

        vm.checkForUpdate()
        advanceUntilIdle()
        assertEquals(UpdateUiState.Checking, vm.state.value)
        assertEquals(1, checker.calls)

        vm.checkForUpdate()
        advanceUntilIdle()
        assertEquals(UpdateUiState.Checking, vm.state.value)
        assertEquals(1, checker.calls)

        gate.complete(UpdateCheckResult.UpToDate)
        advanceUntilIdle()
        assertEquals(UpdateUiState.UpToDate, vm.state.value)
        assertEquals(1, checker.calls)
    }

    @Test
    fun manualCheckTakesOverInFlightSilentStartupCheck() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val gate = CompletableDeferred<UpdateCheckResult>()
        val checker = object : UpdateChecker {
            var calls = 0
            override suspend fun check(currentVersionName: String): UpdateCheckResult {
                calls++
                return if (calls == 1) gate.await() else UpdateCheckResult.UpToDate
            }
        }
        val vm = newVm(checker, ioDispatcher = UnconfinedTestDispatcher(testScheduler))

        vm.checkOnStartupIfEnabled(true)
        advanceUntilIdle()
        assertEquals(UpdateUiState.Idle, vm.state.value)
        assertEquals(1, checker.calls)

        vm.checkForUpdate()
        assertEquals(UpdateUiState.Checking, vm.state.value)
        advanceUntilIdle()
        assertEquals(UpdateUiState.UpToDate, vm.state.value)
        assertEquals(2, checker.calls)
    }

    @Test
    fun autoCheckFailureIsSilentAndDisabledNeverCallsChecker() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val ioDispatcher = UnconfinedTestDispatcher(testScheduler)

        val failChecker = FakeChecker(UpdateCheckResult.Failed("x"))
        val autoVm = newVm(failChecker, ioDispatcher = ioDispatcher)
        autoVm.checkOnStartupIfEnabled(true)
        advanceUntilIdle()
        assertEquals(UpdateUiState.Idle, autoVm.state.value)
        assertEquals(1, failChecker.calls)

        val offChecker = FakeChecker(UpdateCheckResult.Available(info()))
        val offVm = newVm(offChecker, ioDispatcher = ioDispatcher)
        offVm.checkOnStartupIfEnabled(false)
        advanceUntilIdle()
        assertEquals(UpdateUiState.Idle, offVm.state.value)
        assertEquals(0, offChecker.calls)

        val availableChecker = FakeChecker(UpdateCheckResult.Available(info()))
        val autoAvailableVm = newVm(availableChecker, ioDispatcher = ioDispatcher)
        autoAvailableVm.checkOnStartupIfEnabled(true)
        advanceUntilIdle()
        assertEquals(UpdateUiState.Available(info()), autoAvailableVm.state.value)

        val upToDateChecker = FakeChecker(UpdateCheckResult.UpToDate)
        val autoUpToDateVm = newVm(upToDateChecker, ioDispatcher = ioDispatcher)
        autoUpToDateVm.checkOnStartupIfEnabled(true)
        advanceUntilIdle()
        assertEquals(UpdateUiState.Idle, autoUpToDateVm.state.value)
    }

    @Test
    fun downloadSuccessVerifiesAndInstallInvokesInstallAction() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val payload = byteArrayOf(1, 2, 3, 4)
        val update = info(size = payload.size.toLong())
        val cacheDir = tempDir()
        var installCalls = 0
        var installedApk: File? = null
        val vm = newVm(
            checker = FakeChecker(UpdateCheckResult.Available(update)),
            downloader = downloaderFor(payload, dispatcher),
            verifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }),
            cacheDir = cacheDir,
            ioDispatcher = dispatcher,
            installAllowed = { true },
            installAction = { apk ->
                installCalls++
                installedApk = apk
                true
            },
        )

        vm.checkForUpdate()
        advanceUntilIdle()
        vm.startDownload()
        advanceUntilIdle()

        val ready = vm.state.value as UpdateUiState.ReadyToInstall
        assertEquals(update, ready.info)
        val expectedApk = File(cacheDir, "jianzhang-1.1.0.apk")
        assertEquals(expectedApk, ready.apk)
        assertTrue(ready.apk.exists())
        assertArrayEquals(payload, ready.apk.readBytes())
        assertTrue(vm.canInstallUnknownSources())

        vm.installDownloaded()
        assertEquals(1, installCalls)
        assertEquals(expectedApk, installedApk)
        // 安装成功保持 ReadyToInstall，由系统安装器接管。
        assertEquals(ready, vm.state.value)

        vm.dismissDialog()
        assertEquals(UpdateUiState.Idle, vm.state.value)
    }

    @Test
    fun verificationFailureShowsVerifyError() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val payload = byteArrayOf(1, 2, 3, 4)
        val vm = newVm(
            checker = FakeChecker(UpdateCheckResult.Available(info(size = payload.size.toLong()))),
            downloader = downloaderFor(payload, dispatcher),
            verifier = ApkVerifier(ApkInspector { null }),
            ioDispatcher = dispatcher,
        )

        vm.checkForUpdate()
        vm.startDownload()
        advanceUntilIdle()
        assertEquals(UpdateUiState.Error("安装包校验失败，请重试"), vm.state.value)
    }

    @Test
    fun downloadFailureShowsFailedMessage() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val update = info(size = 100)
        val vm = newVm(
            checker = FakeChecker(UpdateCheckResult.Available(update)),
            downloader = downloaderFor(byteArrayOf(1, 2, 3), dispatcher),
            ioDispatcher = dispatcher,
        )

        vm.checkForUpdate()
        vm.startDownload()
        advanceUntilIdle()
        assertEquals(UpdateUiState.Error("下载不完整，请重试"), vm.state.value)
    }

    @Test
    fun unknownSourcesNotAllowedBlocksInstallAndKeepsReadyState() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val payload = byteArrayOf(1, 2, 3, 4)
        var installCalls = 0
        val vm = newVm(
            checker = FakeChecker(UpdateCheckResult.Available(info(size = payload.size.toLong()))),
            downloader = downloaderFor(payload, dispatcher),
            verifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }),
            ioDispatcher = dispatcher,
            installAllowed = { false },
            installAction = {
                installCalls++
                true
            },
        )

        vm.checkForUpdate()
        vm.startDownload()
        advanceUntilIdle()
        assertTrue(vm.state.value is UpdateUiState.ReadyToInstall)
        assertFalse(vm.canInstallUnknownSources())
        assertFalse(vm.installUnknownSourcesAllowed())

        vm.installDownloaded()
        assertEquals(0, installCalls)
        assertTrue(vm.state.value is UpdateUiState.ReadyToInstall)
    }

    @Test
    fun installLaunchFailureShowsInstallError() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val payload = byteArrayOf(1, 2, 3, 4)
        val vm = newVm(
            checker = FakeChecker(UpdateCheckResult.Available(info(size = payload.size.toLong()))),
            downloader = downloaderFor(payload, dispatcher),
            verifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }),
            ioDispatcher = dispatcher,
            installAllowed = { true },
            installAction = { false },
        )

        vm.checkForUpdate()
        vm.startDownload()
        advanceUntilIdle()
        assertTrue(vm.state.value is UpdateUiState.ReadyToInstall)

        vm.installDownloaded()
        assertEquals(UpdateUiState.Error("无法启动系统安装器，请检查安装权限"), vm.state.value)
    }

    @Test
    fun installDownloadedIgnoresNonReadyStates() {
        val vm = newVm(FakeChecker(UpdateCheckResult.UpToDate))
        // 非 ReadyToInstall 时调用安装不崩溃、不改变状态。
        vm.installDownloaded()
        assertEquals(UpdateUiState.Idle, vm.state.value)
    }

    @Test
    fun cancelDownloadReturnsToAvailableAndCleansPartFile() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val cacheDir = tempDir()
        val update = info(size = 100)
        val firstChunkWritten = CountDownLatch(1)
        val releaseRead = CountDownLatch(1)
        val stream = object : InputStream() {
            private var reads = 0
            override fun read(): Int = throw UnsupportedOperationException("bulk read only")
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                reads++
                return when (reads) {
                    1 -> {
                        b[off] = 7
                        1
                    }
                    2 -> {
                        firstChunkWritten.countDown()
                        releaseRead.await(3, TimeUnit.SECONDS)
                        throw CancellationException("cancelled")
                    }
                    else -> -1
                }
            }
        }
        val downloader = ApkDownloader(StreamFetcher { stream }, Dispatchers.IO)
        val vm = newVm(
            checker = FakeChecker(UpdateCheckResult.Available(update)),
            downloader = downloader,
            cacheDir = cacheDir,
            ioDispatcher = Dispatchers.IO,
        )

        vm.checkForUpdate()
        awaitCondition { vm.state.value is UpdateUiState.Available }
        vm.startDownload()
        awaitCondition { vm.state.value is UpdateUiState.Downloading }
        assertTrue(firstChunkWritten.await(3, TimeUnit.SECONDS))
        val downloading = vm.state.value as UpdateUiState.Downloading
        assertEquals(update, downloading.info)
        assertEquals(1L, downloading.downloadedBytes)
        assertEquals(100L, downloading.totalBytes)
        val part = File(cacheDir, "jianzhang-1.1.0.apk.part")
        assertTrue(part.exists())

        // 下载中不允许通过 dismissDialog 关闭。
        vm.dismissDialog()
        assertTrue(vm.state.value is UpdateUiState.Downloading)

        vm.cancelDownload()
        assertEquals(UpdateUiState.Available(update), vm.state.value)
        releaseRead.countDown()
        awaitCondition { !part.exists() }
        assertFalse(File(cacheDir, "jianzhang-1.1.0.apk").exists())

        // 取消后可以重新开始下载（下载任务已结束）。
        vm.dismissDialog()
        assertEquals(UpdateUiState.Idle, vm.state.value)
        vm.checkForUpdate()
        awaitCondition { vm.state.value is UpdateUiState.Available }
        assertEquals(UpdateUiState.Available(update), vm.state.value)
    }
}
