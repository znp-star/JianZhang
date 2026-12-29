# 简账 v1 — M3 应用更新与交付实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为 v1 加上唯一联网能力——检查更新 / 下载 APK / 调起系统安装器——并完成签名、回归、真机验收与交付说明，产出可发布的 v1.0.0。

**Architecture:** 联网代码全部集中在 `update/`：`GitHubReleaseClient`（HTTPS 拉取最新 Release JSON）→ `ReleaseParser`/`VersionComparator` → `UpdateViewModel` 状态机 → `ApkDownloader`（写 `cacheDir/updates`）→ `ApkVerifier`（校验包名/版本）→ `ApkInstaller`（FileProvider + 系统安装器）。设置页追加“关于与更新”分组；`AppRoot` 启动时按 `autoCheckUpdate` 触发静默检查。其余模块没有任何网络调用。

**Tech Stack:** M1/M2 全部技术栈 + `HttpURLConnection`（不引入 OkHttp 等网络库）+ AndroidX Core `FileProvider` + `PackageManager` + `NotificationManagerCompat`（更新提示复用，可选）。

**Spec:** `docs/规划方案.md`（v4，3.7、3.8、4.1、4.5、4.6、10）、`docs/APP功能梳理.md`（7、8）、`prototype/`（关于与更新交互）。

## Global Constraints

- 前置条件：M1、M2 已完成并通过各自验收。
- 本阶段新增权限仅限 `INTERNET`、`REQUEST_INSTALL_PACKAGES`；已有 `RECORD_AUDIO`、`POST_NOTIFICATIONS`；不申请 `ACCESS_NETWORK_STATE`；仍然**不添加**无障碍、通知监听、前台服务、悬浮窗等任何权限。Manifest 最终权限集合固定为：`RECORD_AUDIO`、`POST_NOTIFICATIONS`、`INTERNET`、`REQUEST_INSTALL_PACKAGES`。
- 联网只允许在 `update/` 包内使用 HTTPS 访问 GitHub Releases API 与 Release 资产 URL；只接受 `https://`；不携带任何账本、语音、设置、设备标识或使用数据；不引入统计/崩溃上报/广告/云同步/账号 SDK。
- 自动检查更新默认开启（`autoCheckUpdate` 已在 M1 DataStore 中），关闭后启动**不发起任何网络请求**；自动检查失败静默，手动检查失败提示“无法连接更新服务，请检查网络”。
- 更新流程：检查 → 新版本弹窗（版本号 / 更新内容 / 包大小 / 来源）→ 下载（进度、可取消）→ 校验 → “下载完成 / 安装更新” → 未授权“安装未知应用”时引导系统设置 → 调起系统安装器由用户确认；任何失败不得影响本地功能。
- 发布签名固定且不提交到仓库：`keystore.properties` / `*.jks` / `*.keystore` 加入 `.gitignore`；未配置签名时 `assembleRelease` 明确失败，不静默回退 debug 签名。
- GitHub 仓库地址在构建配置中固定：默认占位 `https://api.github.com/repos/znp-star/JianZhang/releases/latest`（Provider 的 origin 仓库），可在 `app/build.gradle.kts` 通过 `buildConfigField("String", "UPDATE_API_URL", ...)` 覆盖；Release 资产取文件名以 `.apk` 结尾的 asset，可选同名 `.apk.sha256` 文件。
- 版本号：`versionCode = 1`、`versionName = "1.0.0"`（M1 已设置），更新测试使用“当前 1.0.0、远端 v1.1.0”样例。
- 每个任务结束时运行指定测试并提交，提交信息照抄本计划。

## Review Focus

- **更新源异常输入**：Release JSON 缺 `tag_name`/无 `.apk` 资产/资产 URL 不是 `https://`、非 JSON/HTML 错误页、超时，必须返回失败提示且不崩溃、不下载任意 URL。
- **版本比较**：`v1.0.10` 比 `v1.0.2` 新，`1.0.0` 与 `v1.0.0` 相等不提示更新，非法版本字符串不得误判为有新版本。
- **下载与取消**：下载中取消必须停止协程、删除临时 `.part` 文件、不留下半成品；磁盘写入失败/字节数与 Release 声明不符/校验失败要提示并允许重试。
- **安装权限与签名**：未允许“安装未知应用”时不直接抛错崩溃，要引导到系统设置；下载的 APK 包名或版本不符必须拒绝安装；覆盖升级必须使用同一发布签名（debug 安装无法升级到 release，需在验收中说明）。
- **断网/关闭自动检查**：飞行模式下启动、手动检查、下载均不崩溃；关闭自动检查后启动不得发出任何请求；除 `update/` 外任何源代码不得出现 `HttpURLConnection/URL/OkHttp` 等网络调用。
- **回退与残留**：关闭更新弹窗、下载完成选择“稍后安装”、覆盖安装失败后再次检查更新，状态与缓存文件清理正确，不重复安装旧包。

---

### Task 1: 更新核心（版本比较、Release 解析、检查更新）

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/update/UpdateModels.kt`、`VersionComparator.kt`、`ReleaseParser.kt`、`ReleaseFetcher.kt`、`GitHubReleaseClient.kt`
- Modify: `app/build.gradle.kts`（`buildConfigField("String", "UPDATE_API_URL", "\"https://api.github.com/repos/znp-star/JianZhang/releases/latest\"")`，开启 `buildFeatures { buildConfig = true }`）
- Test: `app/src/test/java/com/jianji/ledger/update/VersionComparatorTest.kt`、`ReleaseParserTest.kt`、`GitHubReleaseClientTest.kt`

**Interfaces:**
- Consumes: M1 `AppInfo`、`AppInfo.PACKAGE_NAME`
- Produces:
  - `data class UpdateInfo(val versionName: String, val versionCode: Int = 0, val notes: String, val apkSizeBytes: Long, val downloadUrl: String, val releaseUrl: String, val sha256: String? = null)`
  - `sealed interface UpdateCheckResult { data class Available(val info: UpdateInfo) : UpdateCheckResult; data object UpToDate : UpdateCheckResult; data class Failed(val message: String) : UpdateCheckResult }`
  - `fun interface ReleaseFetcher { suspend fun fetchLatestReleaseJson(): String }`（真实实现 `HttpsReleaseFetcher(private val apiUrl: String)`：`java.net.URL(apiUrl).openConnection() as HttpsURLConnection`，`connectTimeout = 10_000`、`readTimeout = 15_000`、`instanceFollowRedirects = false`、请求头 `Accept: application/vnd.github+json`、`User-Agent: JianZhang-Android`；响应码非 200 抛 `IOException("HTTP ${code}")`；只用 GET，无请求体；URL 必须以 `https://` 开头）
  - `object VersionComparator { fun normalize(versionName: String): List<Int>?; fun isNewer(candidate: String, current: String): Boolean }`：去掉前导 `v/V`，按 `.` 拆 1–4 段数字（忽略 `-` 后的后缀），逐段数值比较，缺段补 0；任一方非法返回 `false`
  - `class ReleaseParser(private val json: Json = Json { ignoreUnknownKeys = true; isLenient = false }) { fun parse(raw: String): UpdateInfo? }`：解析 GitHub API Release JSON 的 `tag_name`、`html_url`、`body`、`assets[]`（`name`、`size`、`browser_download_url`）；取第一个 `name.endsWith(".apk")` 的资产；若存在 `name == 该文件名 + ".sha256"` 的资产则取 `download_url` 或资产内容？**简化：** 仅使用 APK 资产，`sha256 = null`；校验 `tag_name` 非空、APK 资产存在、`browser_download_url` 以 `https://` 开头、`size > 0`、`versionName = tag_name.removePrefix("v")`；任何不满足返回 null
  - `interface UpdateChecker { suspend fun check(currentVersionName: String): UpdateCheckResult }`
  - `class GitHubReleaseClient(private val fetcher: ReleaseFetcher, private val parser: ReleaseParser = ReleaseParser()) : UpdateChecker`：`fetchLatestReleaseJson` 抛异常 → `Failed("无法连接更新服务，请检查网络")`；`parser.parse` 为 null → `Failed("更新信息格式异常")`；`VersionComparator.isNewer(info.versionName, currentVersionName)` 为 false → `UpToDate`；否则 `Available(info)`

- [ ] **Step 1: 写失败测试**

```kotlin
// VersionComparatorTest.kt
@Test fun comparesSemanticVersionsNumerically() {
    assertTrue(VersionComparator.isNewer("1.1.0", "1.0.0"))
    assertTrue(VersionComparator.isNewer("v1.0.10", "1.0.2"))
    assertTrue(VersionComparator.isNewer("1.0.0.1", "1.0.0"))
    assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
    assertFalse(VersionComparator.isNewer("1.0.0", "1.1.0"))
    assertFalse(VersionComparator.isNewer("abc", "1.0.0"))
    assertFalse(VersionComparator.isNewer("1.0.0", ""))
}

// ReleaseParserTest.kt
private val releaseJson = """{"tag_name":"v1.1.0","html_url":"https://github.com/znp-star/JianZhang/releases/tag/v1.1.0","body":"新增分类拖拽\n修复若干问题","assets":[{"name":"jianzhang-v1.1.0.apk","size":230000000,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.1.0/jianzhang-v1.1.0.apk"},{"name":"README.md","size":10,"browser_download_url":"https://github.com/znp-star/JianZhang/releases/download/v1.1.0/README.md"}]}"""
@Test fun parsesLatestReleaseApkAsset() {
    val info = ReleaseParser().parse(releaseJson)!!
    assertEquals("1.1.0", info.versionName); assertEquals("新增分类拖拽\n修复若干问题", info.notes)
    assertEquals(230000000L, info.apkSizeBytes); assertTrue(info.downloadUrl.endsWith("jianzhang-v1.1.0.apk"))
    assertEquals("https://github.com/znp-star/JianZhang/releases/tag/v1.1.0", info.releaseUrl); assertNull(info.sha256)
}
@Test fun rejectsMissingApkOrNonHttpsOrBadJson() {
    assertNull(ReleaseParser().parse("""{"tag_name":"v1.1.0","assets":[]}"""))
    assertNull(ReleaseParser().parse(releaseJson.replace("https://github.com/znp-star/JianZhang/releases/download/v1.1.0/jianzhang-v1.1.0.apk", "http://example.com/a.apk")))
    assertNull(ReleaseParser().parse("<html>error</html>"))
}

// GitHubReleaseClientTest.kt
@Test fun reportsAvailableUpToDateAndFailures() = runTest {
    val client = GitHubReleaseClient(ReleaseFetcher { releaseJson })
    assertTrue(client.check("1.0.0") is UpdateCheckResult.Available)
    assertEquals(UpdateCheckResult.UpToDate, client.check("1.1.0"))
    assertEquals(UpdateCheckResult.Failed("无法连接更新服务，请检查网络"), GitHubReleaseClient(ReleaseFetcher { throw IOException("timeout") }).check("1.0.0"))
    assertEquals(UpdateCheckResult.Failed("更新信息格式异常"), GitHubReleaseClient(ReleaseFetcher { "{bad" }).check("1.0.0"))
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.update.*"`
Expected: FAIL

- [ ] **Step 3: 实现更新核心**

按 Interfaces 实现。`HttpsReleaseFetcher` 必须校验 URL 以 `https://` 开头，否则抛 `IllegalArgumentException("仅支持 HTTPS")`；响应流用 `use` 读取 UTF-8 并在 `Dispatchers.IO` 执行（`withContext`）；不重定向到非 HTTPS（`instanceFollowRedirects=false`，非 200 直接失败）。`GitHubReleaseClient.check` 捕获除 `CancellationException` 外的所有异常转成上述失败文案。`VersionComparator.normalize` 对每段要求纯数字且段数 1..4，否则返回 null。`ReleaseParser` 的 `notes` 用 `body.orEmpty()`。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.update.*" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/build.gradle.kts app/src/main/java/com/jianji/ledger/update app/src/test/java/com/jianji/ledger/update
git commit -m "feat: add update core with GitHub release parsing and version checks"
```

---

### Task 2: APK 下载、校验与系统安装器

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/update/ApkDownloader.kt`、`ApkVerifier.kt`、`ApkInstaller.kt`、`app/src/main/res/xml/file_paths.xml`
- Modify: `app/src/main/AndroidManifest.xml`（新增 `INTERNET`、`REQUEST_INSTALL_PACKAGES`；新增 `FileProvider`）、`AppContainer.kt`（暴露 `update` 相关依赖）
- Test: `app/src/test/java/com/jianji/ledger/update/ApkDownloaderTest.kt`、`ApkVerifierTest.kt`、`ApkInstallerTest.kt`

**Interfaces:**
- Consumes: Task 1 `UpdateInfo`、M1 `AppInfo`、`MoneyFormat`
- Produces:
  - `sealed interface DownloadResult { data class Success(val file: File) : DownloadResult; data object Cancelled : DownloadResult; data class Failed(val message: String) : DownloadResult }`
  - `fun interface StreamFetcher { fun open(url: String): InputStream }`；`class UrlStreamFetcher : StreamFetcher`（`HttpsURLConnection`，仅 `https://`，connect 10s/read 15s，响应非 200 抛 `IOException`，不跟随到 http）
  - `class ApkDownloader(private val fetcher: StreamFetcher, private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) { suspend fun download(info: UpdateInfo, targetDir: File, onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit): DownloadResult }`：目标文件名 `jianzhang-${info.versionName}.apk`；先写 `.part` 临时文件，流式复制并回调进度（8KB 缓冲）；遇到协程取消/线程中断时删除 `.part` 并返回 `Cancelled`；`downloadedBytes <= 0` 或 `info.apkSizeBytes > 0 && downloadedBytes != apkSizeBytes` 删除文件返回 `Failed("下载不完整，请重试")`；成功后 `renameTo` 目标文件；写文件失败返回 `Failed("下载失败，请检查网络或存储空间")`
  - `data class ApkIdentity(val packageName: String, val versionCode: Long, val versionName: String)`
  - `fun interface ApkInspector { fun inspect(apk: File): ApkIdentity? }`；`class PackageManagerApkInspector(context: Context) : ApkInspector`：`PackageManager.getPackageArchiveInfo(apk.absolutePath, 0)` 读取 `packageName`、`longVersionCode`、`versionName`
  - `sealed interface ApkVerification { data object Valid : ApkVerification; data class Invalid(val message: String) : ApkVerification }`
  - `class ApkVerifier(private val inspector: ApkInspector, private val expectedPackage: String = AppInfo.PACKAGE_NAME) { fun verify(apk: File, expected: UpdateInfo): ApkVerification }`：文件不存在/为空 → `Invalid("安装包无效")`；inspect 返回 null → `Invalid("安装包校验失败")`；包名不一致 → `Invalid("安装包校验失败")`；`versionName != expected.versionName` → `Invalid("安装包版本不一致")`；否则 `Valid`
  - `class ApkInstaller(private val context: Context) { fun canInstallUnknownSources(): Boolean; fun openUnknownSourcesSettings(); fun buildInstallIntent(apk: File): Intent; fun install(apk: File): Boolean }`：`canInstallUnknownSources()` 在 API 26+ 用 `packageManager.canRequestPackageInstalls()`；`buildInstallIntent` 用 `FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)`，`Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)`；`openUnknownSourcesSettings()` 打开 `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` + `Uri.parse("package:${context.packageName}")`；`install` 调 `context.startActivity(buildInstallIntent(apk))`，失败返回 false 并捕获 `ActivityNotFoundException/SecurityException`
  - `file_paths.xml`：`<cache-path name="updates" path="updates/" />`；Manifest `provider`：`android:name="androidx.core.content.FileProvider"`、`android:authorities="${applicationId}.fileprovider"`、`android:exported="false"`、`android:grantUriPermissions="true"`，meta-data `android.support.FILE_PROVIDER_PATHS = @xml/file_paths`

- [ ] **Step 1: 写失败测试**

```kotlin
// ApkDownloaderTest.kt
@Test fun downloadsToPartThenRenamesAndReportsProgress() = runTest {
    val bytes = ByteArray(10_000) { it.toByte() }
    val dir = createTempDir()
    val info = UpdateInfo("1.1.0", notes = "", apkSizeBytes = 10_000, downloadUrl = "https://example.com/a.apk", releaseUrl = "https://example.com")
    val progress = mutableListOf<Long>()
    val result = ApkDownloader(StreamFetcher { ByteArrayInputStream(bytes) }, UnconfinedTestDispatcher(testScheduler)).download(info, dir) { d, _ -> progress += d }
    val file = (result as DownloadResult.Success).file
    assertEquals("jianzhang-1.1.0.apk", file.name); assertArrayEquals(bytes, file.readBytes())
    assertEquals(10_000L, progress.last()); assertFalse(File(dir, "jianzhang-1.1.0.apk.part").exists())
}
@Test fun incompleteOrCancelledDownloadCleansUp() = runTest {
    val dir = createTempDir()
    val info = UpdateInfo("1.1.0", notes = "", apkSizeBytes = 100, downloadUrl = "https://example.com/a.apk", releaseUrl = "")
    val short = ApkDownloader(StreamFetcher { ByteArrayInputStream(ByteArray(10)) }, UnconfinedTestDispatcher(testScheduler)).download(info, dir) { _, _ -> }
    assertEquals(DownloadResult.Failed("下载不完整，请重试"), short)
    assertTrue(dir.listFiles()!!.isEmpty())
    val job = launch { ApkDownloader(StreamFetcher { object : InputStream() { override fun read(): Int = 1 } }, StandardTestDispatcher(testScheduler)).download(info, dir) { _, _ -> } }
    // 取消测试：用 fetch 抛 CancellationException 或 job.cancelAndJoin 后断言 .part 不存在
    job.cancelAndJoin(); assertTrue(dir.listFiles()!!.none { it.name.endsWith(".part") })
}

// ApkVerifierTest.kt
@Test fun verifiesPackageNameAndVersion() {
    val info = UpdateInfo("1.1.0", notes = "", apkSizeBytes = 1, downloadUrl = "https://e/a.apk", releaseUrl = "")
    val f = File.createTempFile("ok", ".apk"); f.writeBytes(byteArrayOf(1))
    assertEquals(ApkVerification.Valid, ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }).verify(f, info))
    assertEquals(ApkVerification.Invalid("安装包校验失败"), ApkVerifier(ApkInspector { ApkIdentity("com.other", 2, "1.1.0") }).verify(f, info))
    assertEquals(ApkVerification.Invalid("安装包版本不一致"), ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.2.0") }).verify(f, info))
    assertEquals(ApkVerification.Invalid("安装包校验失败"), ApkVerifier(ApkInspector { null }).verify(f, info))
    assertEquals(ApkVerification.Invalid("安装包无效"), ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }).verify(File(f.parentFile, "missing.apk"), info))
}

// ApkInstallerTest.kt（Robolectric）
@Test fun buildsInstallIntentWithFileProviderUriAndFlags() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
    val apk = File(dir, "a.apk").apply { writeBytes(byteArrayOf(1)) }
    val intent = ApkInstaller(ctx).buildInstallIntent(apk)
    assertEquals(Intent.ACTION_VIEW, intent.action)
    assertEquals("application/vnd.android.package-archive", intent.type)
    assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    assertEquals("content", intent.data!!.scheme)
    assertEquals("com.jianji.ledger.fileprovider", intent.data!!.authority)
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.update.*"`
Expected: FAIL

- [ ] **Step 3: 实现下载、校验与安装**

- Manifest 只新增 `INTERNET`、`REQUEST_INSTALL_PACKAGES` 以及上述 FileProvider；`INTERNET` 没有其他使用方。
- `ApkDownloader`：使用 `coroutineContext.ensureActive()` 与 `outputStream.use` 保证取消/失败清理 `.part`；`StreamFetcher.open` 返回流用 `use` 关闭；目标目录不存在先 `mkdirs()`。
- `ApkInstaller`：`context` 在 `buildInstallIntent` 中调用 `FileProvider.getUriForFile`；`install()` 启动 Activity 失败返回 false 并清空错误提示由 ViewModel 处理。
- `AppContainer` 增加 `updateChecker`、`apkDownloader`、`apkVerifier`、`apkInstaller` 的构造/提供（Task 3 使用）。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.update.*" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/update/ApkDownloader.kt app/src/main/java/com/jianji/ledger/update/ApkVerifier.kt app/src/main/java/com/jianji/ledger/update/ApkInstaller.kt app/src/main/res/xml/file_paths.xml app/src/main/AndroidManifest.xml app/src/main/java/com/jianji/ledger/AppContainer.kt app/src/test/java/com/jianji/ledger/update
git commit -m "feat: add APK download, verification and system installer support"
```

---

### Task 3: 更新状态机、设置页“关于与更新”与启动自动检查

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/settings/UpdateViewModel.kt`、`UpdateSection.kt`
- Modify: `ui/settings/SettingsScreen.kt`（在版本行前加入“关于与更新”分组）、`ui/AppRoot.kt`（构造并触发启动检查，持有更新弹窗）、`MainActivity.kt`（如需绑定），`AppContainer.kt`
- Test: `app/src/test/java/com/jianji/ledger/ui/settings/UpdateViewModelTest.kt`、`app/src/androidTest/java/com/jianji/ledger/ui/UpdateSectionTest.kt`

**Interfaces:**
- Consumes: Task 1/2、M1 `SettingsRepository`、`MoneyFormat`
- Produces:
  - `sealed interface UpdateUiState { data object Idle; data object Checking; data object UpToDate; data class Available(val info: UpdateInfo) : UpdateUiState; data class Downloading(val info: UpdateInfo, val downloadedBytes: Long, val totalBytes: Long) : UpdateUiState; data class ReadyToInstall(val info: UpdateInfo, val apk: File) : UpdateUiState; data class Error(val message: String) : UpdateUiState }`
  - `class UpdateViewModel(private val checker: UpdateChecker, private val downloader: ApkDownloader, private val verifier: ApkVerifier, private val installer: ApkInstaller, private val cacheDir: File, private val appVersionName: String, private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) { val state: StateFlow<UpdateUiState>; fun checkForUpdate(); fun checkOnStartupIfEnabled(enabled: Boolean); fun startDownload(); fun cancelDownload(); fun installDownloaded(); fun dismissDialog(); fun openUnknownSourcesSettings(); fun installUnknownSourcesAllowed(): Boolean }`：手动检查失败 `Error("无法连接更新服务，请检查网络")` / `Error("更新信息格式异常")`；自动检查失败静默回 `Idle`；无新版本 `UpToDate`；`dismissDialog()` 仅处理 `Available`/`Error`/`UpToDate` 回 `Idle`（下载中不允许关闭或先取消）；`startDownload()` 在 `Available` 状态启动协程，下载到 `File(cacheDir, "updates")`，进度回调按 `totalBytes = max(info.apkSizeBytes, downloadedBytes)` 更新 `Downloading`；取消 `cancelDownload()` 取消任务、状态回 `Available(info)`；下载完成调 `verifier.verify`，合法 → `ReadyToInstall`，非法 → `Error("安装包校验失败，请重试")`；`installDownloaded()`：非 `ReadyToInstall` 直接返回；`!installer.canInstallUnknownSources()` 时保持 `ReadyToInstall` 并由 UI 弹权限引导（`installUnknownSourcesAllowed()` 供 UI 判断），否则 `installer.install(apk)` 成功保持状态/失败 `Error("无法启动系统安装器，请检查安装权限")`
  - `@Composable fun UpdateSection(autoCheckUpdate: Boolean, currentVersion: String, onAutoCheckUpdateChange: (Boolean) -> Unit, onCheckForUpdate: () -> Unit)`：自动检查更新开关行 + “检查更新”行（副标题“当前版本 v$currentVersion · 通过 GitHub Releases 分发”）、页面版本行“简账 v$currentVersion · 数据仅存本机”
  - `SettingsScreen` 新签名：`fun SettingsScreen(viewModel: SettingsViewModel, updateViewModel: UpdateViewModel, appVersionName: String, onOpenCategoryManage: () -> Unit, onOpenPrivacy: () -> Unit)`（M1 测试若有调用需同步更新）。
  - `AppRoot`：创建/持有 `UpdateViewModel`；`LaunchedEffect(Unit) { updateViewModel.checkOnStartupIfEnabled(settings.autoCheckUpdate) }`（settings 首次加载稳定后只触发一次；若关闭则直接返回，不创建任何协程/网络请求）；按 `UpdateUiState` 显示弹窗：`Available` → 标题“发现新版本 v${info.versionName}”、正文更新说明按行拆分、`安装包约 ${formatSize(info.apkSizeBytes)} · 来自 GitHub Releases`、按钮“稍后 / 立即更新”；`Downloading` → 标题“正在下载 vX”、进度百分比 `"xx% · 正在下载安装包（约 ${formatSize(info.apkSizeBytes)}）"`、`LinearProgressIndicator(progress)`、按钮“取消”；`ReadyToInstall` → 标题“下载完成”、正文“100% · 安装包已下载完成，可以安装了”、按钮“稍后安装 / 安装更新”；点击“安装更新”时若 `!installer.canInstallUnknownSources()` 改为弹窗“需要允许“安装未知应用”才能完成更新”+“去设置 / 取消”，否则调 `installDownloaded()`；`Error` 显示 Snackbar/对话框文案；`UpToDate` 显示 Snackbar“已是最新版本”；弹窗关闭调用 `dismissDialog()`。`formatSize(bytes)`：< 1MB 显示 KB，否则 1 位小数 MB（如 `230.0 MB`）。

- [ ] **Step 1: 写失败测试**

```kotlin
// UpdateViewModelTest.kt（测试辅助：FakeChecker(result) 记录 calls；FakeInstaller(canInstall) 记录 installs；
// newVm(checker, downloader = ApkDownloader(StreamFetcher { ByteArrayInputStream(ByteArray(0)) }, UnconfinedTestDispatcher(testScheduler)),
//        verifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }), installer = FakeInstaller(true),
//        cacheDir = Files.createTempDirectory("upd").toFile(), dispatcher = UnconfinedTestDispatcher(testScheduler)) =
//     UpdateViewModel(checker, downloader, verifier, installer, cacheDir, "1.0.0", dispatcher)）
@Test fun manualCheckShowsAvailableOrErrorAndAutoFailureIsSilent() = runTest {
    val info = UpdateInfo("1.1.0", notes = "更新说明", apkSizeBytes = 100, downloadUrl = "https://e/a.apk", releaseUrl = "https://e")
    val vm = newVm(checker = FakeChecker(UpdateCheckResult.Available(info)), dispatcher = StandardTestDispatcher(testScheduler))
    vm.checkForUpdate(); advanceUntilIdle()
    assertEquals(info, (vm.state.value as UpdateUiState.Available).info)
    vm.dismissDialog(); assertEquals(UpdateUiState.Idle, vm.state.value)
    val failVm = newVm(checker = FakeChecker(UpdateCheckResult.Failed("x")), dispatcher = StandardTestDispatcher(testScheduler))
    failVm.checkForUpdate(); advanceUntilIdle(); assertEquals(UpdateUiState.Error("无法连接更新服务，请检查网络"), failVm.state.value)
    val autoVm = newVm(checker = FakeChecker(UpdateCheckResult.Failed("x")), dispatcher = StandardTestDispatcher(testScheduler))
    autoVm.checkOnStartupIfEnabled(true); advanceUntilIdle(); assertEquals(UpdateUiState.Idle, autoVm.state.value)
    val offVm = newVm(checker = FakeChecker(UpdateCheckResult.Available(info)), dispatcher = StandardTestDispatcher(testScheduler))
    offVm.checkOnStartupIfEnabled(false); advanceUntilIdle(); assertEquals(0, (offVm.checker as FakeChecker).calls)
}
@Test fun downloadProgressVerifiesAndInstalls() = runTest {
    val dir = createTempDir(); val info = UpdateInfo("1.1.0", notes = "", apkSizeBytes = 4, downloadUrl = "https://e/a.apk", releaseUrl = "")
    val apk = File(dir, "jianzhang-1.1.0.apk").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
    val install = FakeInstaller(canInstall = true)
    val vm = newVm(checker = FakeChecker(UpdateCheckResult.Available(info)), downloader = ApkDownloader(StreamFetcher { ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)) }, UnconfinedTestDispatcher(testScheduler)), verifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }), installer = install, cacheDir = dir, dispatcher = UnconfinedTestDispatcher(testScheduler))
    vm.checkForUpdate(); vm.startDownload(); advanceUntilIdle()
    val ready = vm.state.value as UpdateUiState.ReadyToInstall
    assertEquals("1.1.0", ready.info.versionName); assertTrue(ready.apk.exists())
    vm.installDownloaded(); assertEquals(1, install.installs)
}
@Test fun verificationFailureShowsErrorAndUnknownSourcesBlocksInstall() = runTest {
    val info = UpdateInfo("1.1.0", notes = "", apkSizeBytes = 4, downloadUrl = "https://e/a.apk", releaseUrl = "")
    val badVerifyVm = newVm(checker = FakeChecker(UpdateCheckResult.Available(info)), downloader = ApkDownloader(StreamFetcher { ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)) }, UnconfinedTestDispatcher(testScheduler)), verifier = ApkVerifier(ApkInspector { null }), installer = FakeInstaller(true), dispatcher = UnconfinedTestDispatcher(testScheduler))
    badVerifyVm.checkForUpdate(); badVerifyVm.startDownload(); advanceUntilIdle()
    assertEquals(UpdateUiState.Error("安装包校验失败，请重试"), badVerifyVm.state.value)
    val install = FakeInstaller(canInstall = false)
    val vm = newVm(checker = FakeChecker(UpdateCheckResult.Available(info)), downloader = ApkDownloader(StreamFetcher { ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)) }, UnconfinedTestDispatcher(testScheduler)), verifier = ApkVerifier(ApkInspector { ApkIdentity("com.jianji.ledger", 2, "1.1.0") }), installer = install, dispatcher = UnconfinedTestDispatcher(testScheduler))
    vm.checkForUpdate(); vm.startDownload(); advanceUntilIdle()
    assertTrue(vm.state.value is UpdateUiState.ReadyToInstall); assertFalse(vm.installUnknownSourcesAllowed())
    vm.installDownloaded(); assertEquals(0, install.installs); assertTrue(vm.state.value is UpdateUiState.ReadyToInstall)
}

// androidTest UpdateSectionTest.kt
@Test fun aboutSectionShowsVersionAndActions() {
    var checked = false; var auto = true
    composeRule.setContent { UpdateSection(autoCheckUpdate = auto, currentVersion = "1.0.0", onAutoCheckUpdateChange = { auto = it }, onCheckForUpdate = { checked = true }) }
    composeRule.onNodeWithText("关于与更新").assertExists()
    composeRule.onNodeWithText("当前版本 v1.0.0", substring = true).assertExists()
    composeRule.onNodeWithText("检查更新").performClick(); assertTrue(checked)
    composeRule.onNodeWithText("自动检查更新").assertExists()
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.settings.UpdateViewModelTest"`；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.UpdateSectionTest"`
Expected: FAIL

- [ ] **Step 3: 实现更新状态机与 UI**

- `UpdateViewModel` 内部持有 `checkJob`/`downloadJob`；调用 `viewModelScope`；`cancelDownload()` 取消并回 `Available`；`dismissDialog()` 不处理 `Downloading`/`ReadyToInstall`（或先取消下载）；`installDownloaded()` 使用注入的 `installer`（可测试）；`cacheDir` 传 `File(context.cacheDir, "updates")`，目录不存在时 `mkdirs()`。
- `UpdateSection` 视觉与原型“关于与更新”分组一致：分组标题“关于与更新”，开关行“自动检查更新 / 启动时在后台检查新版本并提示”，行按钮“检查更新 / 当前版本 v1.0.0 · 通过 GitHub Releases 分发”。
- `SettingsScreen`：在隐私卡后加 `关于与更新`（调用 `UpdateSection`），版本行替换为 `简账 v${appVersionName} · 数据仅存本机`；`autoCheckUpdate` 来自 `SettingsViewModel.settings`，切换调 `setAutoCheckUpdate`；`检查更新` 调 `updateViewModel.checkForUpdate()`。
- `AppRoot`：把 Settings tab 传入 `updateViewModel` 与 `BuildConfig.VERSION_NAME`；在 `AppRoot` 顶层放更新弹窗 composable（`UpdateDialogs`）；`LaunchedEffect` 启动检查**仅在设置首次加载完成后执行一次**（可用 `rememberSaveable { mutableStateOf(false) }` 标记已执行）；`autoCheckUpdate=false` 时不调用；关闭自动检查不影响手动检查；更新弹窗在任意 tab 上显示。
- `AppContainer` 暴露 `updateChecker`（`GitHubReleaseClient(HttpsReleaseFetcher(BuildConfig.UPDATE_API_URL))`）、`apkDownloader`（`ApkDownloader(UrlStreamFetcher())`）、`apkVerifier`（`ApkVerifier(PackageManagerApkInspector(context))`）、`apkInstaller`（`ApkInstaller(context)`）。
- `MainActivity` 无需改动 `INTERNET` 相关代码；确保 `BuildConfig` 生成（Task 1 已开 `buildConfig = true`）。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.settings.UpdateViewModelTest" :app:assembleDebug`；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.UpdateSectionTest"`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/settings/UpdateViewModel.kt app/src/main/java/com/jianji/ledger/ui/settings/UpdateSection.kt app/src/main/java/com/jianji/ledger/ui/settings/SettingsScreen.kt app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/main/java/com/jianji/ledger/AppContainer.kt app/src/test/java/com/jianji/ledger/ui/settings/UpdateViewModelTest.kt app/src/androidTest/java/com/jianji/ledger/ui/UpdateSectionTest.kt
git commit -m "feat: add update dialogs, settings update section and startup check"
```

---

### Task 4: 网络边界与权限清单验证

**Files:**
- Create: `app/src/test/java/com/jianji/ledger/update/NetworkBoundaryTest.kt`
- Modify: `docs/规划方案.md`（如实现中更新 API/权限细节有变则同步；当前应与 4.5/4.6 一致）
- Test: `NetworkBoundaryTest.kt` + Manifest 检查

**Interfaces:**
- Consumes: M1–M3 全部源码与 `app/src/main/AndroidManifest.xml`
- Produces: 可自动重复的“唯一联网用途 + 无自动记账权限”校验测试

- [ ] **Step 1: 写失败测试**

```kotlin
// NetworkBoundaryTest.kt（普通 JVM 测试；工作目录为 app/）
@Test fun onlyUpdatePackageReferencesNetworkApis() {
    val sourceRoot = File("src/main/java")
    val offenders = sourceRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }
        .filter { f -> Regex("HttpURLConnection|HttpsURLConnection|java\\.net\\.URL\\b|OkHttp|Retrofit|URLConnection").containsMatchIn(f.readText()) }
        .map { it.relativeTo(sourceRoot).invariantSeparatorsPath }
        .toList()
    assertTrue("只有 update/ 可发起网络调用，实际: $offenders", offenders.all { it.startsWith("com/jianji/ledger/update/") })
}
@Test fun manifestDeclaresOnlyAllowedPermissions() {
    val manifest = File("src/main/AndroidManifest.xml").readText()
    val permissions = Regex("uses-permission[^>]*android:name=\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toSet()
    assertEquals(setOf("android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS", "android.permission.INTERNET", "android.permission.REQUEST_INSTALL_PACKAGES"), permissions)
    assertFalse(manifest.contains("BIND_ACCESSIBILITY_SERVICE")); assertFalse(manifest.contains("BIND_NOTIFICATION_LISTENER_SERVICE")); assertFalse(manifest.contains("FOREGROUND_SERVICE")); assertFalse(manifest.contains("SYSTEM_ALERT_WINDOW"))
}
@Test fun onlyUpdateBuildConfigCarriesGitHubUrl() {
    val gradle = File("build.gradle.kts").readText()
    assertEquals(1, Regex("github\\.com|api\\.github\\.com").findAll(gradle).count())
}
```

- [ ] **Step 2: 运行确认失败（或先核对现状再补测试）**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.update.NetworkBoundaryTest"`
Expected: 若源码/Manifest 尚有偏差则 FAIL；修正后再满足。

- [ ] **Step 3: 修正边界**

检查并确保：`HttpsReleaseFetcher`、`UrlStreamFetcher` 是唯一使用 `java.net` 网络 API 的文件（`GitHubReleaseClient` 通过 `ReleaseFetcher`，不直接引用 URL）；`UpdateInfo.downloadUrl` 只接受 `https://`；Manifest 权限恰好为 4 项（`RECORD_AUDIO`、`POST_NOTIFICATIONS`、`INTERNET`、`REQUEST_INSTALL_PACKAGES`）；无其他模块发起网络请求（如 Robolectric 等测试依赖仅存在于 test 配置）。`UpdateViewModel` 在 `autoCheckUpdate=false` 时不调用 checker（Task 3 测试已覆盖）。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.update.NetworkBoundaryTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/test/java/com/jianji/ledger/update/NetworkBoundaryTest.kt app/src/main app/build.gradle.kts docs/规划方案.md
git commit -m "test: enforce update-only network boundary and minimal permissions"
```

---

### Task 5: 签名配置、发布构建、交付文档与最终真机验收

**Files:**
- Modify: `.gitignore`（追加 `keystore.properties`、`*.jks`、`*.keystore`）、`app/build.gradle.kts`（release signingConfig 从根目录 `keystore.properties` 读取：`storeFile/storePassword/keyAlias/keyPassword`，四者缺失时抛出 `GradleException("缺少发布签名配置 keystore.properties")`；`release` 使用该 signingConfig 且 `isMinifyEnabled = false`；版本号确认 `versionCode = 1`、`versionName = "1.0.0"`）
- Create: `docs/交付说明-v1.md`（安装、权限说明、日常使用、语音、备份与恢复、更新流程与签名、已知限制、后续自动记账说明、排障）
- Test: 全量单元测试、instrumented 测试、`assembleRelease`、`apksigner verify`、真机手动验收清单

**Interfaces:**
- Consumes: Task 1–4 全部
- Produces: 已签名的 `app/build/outputs/apk/release/app-release.apk`、交付文档、可交付 v1.0.0

- [ ] **Step 1: 更新 `.gitignore` 与签名配置**

`.gitignore` 追加：
```
# 发布签名（不提交）
keystore.properties
*.jks
*.keystore
```
`app/build.gradle.kts` 中读取 `rootProject.file("keystore.properties")` 并用 `Properties` 加载；缺失时 `release` 构建抛 `GradleException`；不要让 debug 构建依赖它。在 `docs/交付说明-v1.md` 写明 keystore 生成命令（`keytool -genkeypair -keystore jianzhang-release.jks -alias jianzhang -keyalg RSA -keysize 2048 -validity 10000`）与 `keystore.properties` 字段，keystore 放仓库外（如 `C:\Users\76650\keys\`），并说明丢失签名将无法覆盖升级。

- [ ] **Step 2: 全量自动化检查与发布构建**

Run: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部 PASS。
模拟器/真机在线时：Run: `.\gradlew.bat :app:connectedDebugAndroidTest`
Expected: 全部 PASS。
配置好 `keystore.properties` 后：Run: `.\gradlew.bat :app:assembleRelease`
Expected: 生成 `app/build/outputs/apk/release/app-release.apk`；未配置时按预期失败并提示缺少发布签名配置。
校验：`apksigner verify --verbose app/build/outputs/apk/release/app-release.apk`（Android SDK build-tools 下）→ `Verifies`；`aapt dump permissions app/build/outputs/apk/release/app-release.apk` → 仅 `RECORD_AUDIO`、`POST_NOTIFICATIONS`、`INTERNET`、`REQUEST_INSTALL_PACKAGES`（与 `NetworkBoundaryTest` 一致）。

- [ ] **Step 3: 小米 14 真机最终验收（先卸载旧 debug 包再装 release）**

1. 安装 release APK：首次启动无崩溃，首页/统计/搜索/设置/自动记账占位页正常；底部导航 5 位置显示正常。
2. 飞行模式下完成：手动记一笔、编辑日期、左滑删除、语音“午饭 25”回填、打开“语音直接入账”说“随便买点 25”直接入账并撤销、统计页明细不可删除、搜索、分类管理、CSV 导出、JSON 备份恢复。
3. 关闭“自动检查更新”后启动（抓包或系统流量统计）确认无网络请求；开启后启动可检查更新且失败时静默。
4. 手动“检查更新”：指向一个真实可达的测试 Release（若已有）验证发现新版本 → 更新说明/大小/来源 → 下载进度与取消 → 下载完成 → 安装权限引导（首次）→ 系统安装器确认；覆盖安装同签名 release 成功；断网时提示“无法连接更新服务，请检查网络”。
5. 确认设置隐私说明与关于与更新文案、版本号 `v1.0.0` 正确；确认无无障碍/通知使用权/前台服务/悬浮窗权限。
6. 记录 APK 体积（约 230MB 级别）、模型首次加载与识别耗时。

- [ ] **Step 4: 编写交付文档并提交**

`docs/交付说明-v1.md` 至少包含：交付物（APK 路径/版本/签名要求）、安装步骤、权限说明（每项用途与拒绝影响）、v1 功能与限制（无自动记账/无收入预算/无云同步）、更新发布流程（创建 GitHub Release、上传 APK 与文件名约定、`versionCode`/`versionName` 递增）、备份恢复说明、常见问题（语音模型加载失败、麦克风权限、安装未知应用、更新失败、数据清除）、后续 v1.x 自动记账说明。

```bash
git add .gitignore app/build.gradle.kts docs/交付说明-v1.md
git commit -m "chore: add release signing config, delivery guide and finalize v1.0.0"
```

**M3 完成定义：** 全部自动化测试通过；Manifest 权限与 `NetworkBoundaryTest` 一致且只有更新模块联网；关闭自动检查不发起网络请求；签名 release APK 构建并通过 `apksigner verify`；小米 14 真机最终验收清单全部通过；交付说明已提交。
