# 简账 v1 — M2 离线语音记账实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在 M1 账本基础上接入完全离线的语音记账：点麦克风说话，自动拆出金额、分类、备注填入记一笔表单；支持“语音直接入账”开关、撤销提示与待分类通知；无网络、无音频文件留存。

**Architecture:** `voice/` 放三个可独立测试的部分：sherpa-onnx/SenseVoice 识别引擎封装、录音与端点检测（`EndpointTracker` + 能量 VAD 降级）、纯 Kotlin 文本解析器（中文数字/金额/分类关键词/备注）。`VoiceInputController` 用状态机串起录音→识别→解析，`AddEditViewModel` 负责回填或调用 `VoiceSaveUseCase` 直接入账；`AppRoot` 负责 Snackbar 撤销，`PendingNotificationManager` 负责待分类通知的发出与取消。

**Tech Stack:** M1 全部技术栈 + sherpa-onnx Android AAR（Apache-2.0）+ SenseVoice-Small int8 中文模型（随 APK 打包）+ 能量端点检测（silero-VAD 作为后续可选增强，不阻塞本阶段）+ Android `AudioRecord` + `NotificationManagerCompat` + `ActivityResultContracts.RequestPermission`。

**Spec:** `docs/规划方案.md`（v4，3.2.4、3.3、3.7、4.1、4.2、4.7、7.4、10）、`docs/APP功能梳理.md`（4.1、4.2、4.3、4.4、4.5、7）、`prototype/`（记一笔弹层语音卡片与设置项）。

## Global Constraints

- 前置条件：M1 已完成并通过其验收（`docs/superpowers/plans/2026-12-28-jianzhang-m1-core-ledger.md`）。
- 沿用 M1 的包名、SDK、Java 17、金额分、日期 epochMillis、`source = VOICE`、`txnType = PAYMENT`、`refundedCents = 0`、`merchant = null` 等约束。
- 本阶段新增权限**仅** `RECORD_AUDIO` 与 `POST_NOTIFICATIONS`；仍然**不添加** `INTERNET`、无障碍、通知监听、前台服务、悬浮窗等任何权限。
- 语音识别完全离线：sherpa-onnx（Apache-2.0，Android AAR）+ SenseVoice-Small（int8，约 230MB，放 `assets`）；端点检测 v1 采用能量法（静音约 900ms 自动结束），不引入额外 VAD 模型；不使用系统语音引擎、不联网。
- 不保存录音文件；音频只以 16kHz 单声道 PCM16 `ShortArray` 存在于内存；单次录音最长 60 秒；点击结束或静音约 900ms 自动结束（手动点击始终可用）。
- 采用非流式识别，不做“边识别边出字”；引擎/VAD 首次使用时懒加载并显示加载态；加载失败不阻塞手动记账。
- 语音记录：`source = VOICE`、备注/标题取解析结果（`note` 可为 null）、分类未命中可为 null（待分类）；不写任何记忆规则，`category_rules` 仍然为空。
- “语音直接入账”默认关闭；开启后仅金额解析成功才保存；Snackbar 提示约 5 秒并带“撤销”；撤销与在待分类中选择分类都必须取消对应待分类通知。
- 语音卡片仅在新记录时显示；编辑记录不显示语音卡片。
- 每个任务结束时运行指定测试并提交，提交信息照抄本计划。

## Review Focus

- **只说金额 / 不说金额**：输入“25”只解析金额、分类未命中 → 直接入账时进待分类并发通知、备注为空显示“未填写备注”；输入“午饭”或空白没有金额 → 不保存并提示重试。
- **中文数字口语**：“二十五块八”“三十二块五”“一百二”“十二块三角”“五毛”“一块五”“壹佰贰拾”必须得到正确分值，不能差 10 倍或忽略零/两/角分。
- **静音与长说**：一直不说话不提前结束（到 60 秒自动结束）；说话中短暂停顿未满 900ms 不截断；音量很小（低于能量阈值）但用户手动点结束时仍应尝试识别并回填/提示失败。
- **权限与生命周期**：拒绝麦克风权限后不崩溃、手动记账照常；录音中退出弹层、切到后台或旋转屏幕必须停止录音并释放 `AudioRecord`；录音中重复点麦克风只执行“结束录音”而非再次开始。
- **通知与撤销**：无通知权限时直接入账仍生效、不崩溃、待分类提示条仍可见；撤销 5 秒后不能再撤销；撤销已取消的通知不会残留；在待分类中给语音记录选分类后对应通知必须消失。
- **模型加载失败 / 资源缺失**：模型文件缺失、加载抛错或内存不足时语音卡片显示可重试错误，不能崩掉页面，手动记账与其余功能正常。

---

### Task 1: 语音资源接入、权限与离线识别引擎封装

**Files:**
- Create: `app/libs/sherpa-onnx.aar`（或按官方文档拆成 jar + jniLibs，记录在 `docs/voice-assets.md`）、`app/src/main/assets/sensevoice-small-int8/`（模型与 tokens，文件清单见下）、`app/src/main/java/com/jianji/ledger/voice/SpeechRecognizer.kt`、`voice/OfflineVoiceEngine.kt`、`voice/VoiceAssets.kt`
- Modify: `app/build.gradle.kts`（sherpa-onnx 依赖、assets 不压缩配置）、`app/src/main/AndroidManifest.xml`（仅新增 `RECORD_AUDIO`、`POST_NOTIFICATIONS`）、`AppContainer.kt`（提供 `speechRecognizer: SpeechRecognizer`）
- Create: `docs/voice-assets.md`、`app/src/androidTest/java/com/jianji/ledger/voice/OfflineVoiceEngineTest.kt`

**Interfaces:**
- Consumes: M1 的 `AppContainer`、`JianZhangApp`
- Produces:
  - `interface SpeechRecognizer { suspend fun transcribe(samples: ShortArray, sampleRate: Int): String }`
  - `sealed interface VoiceEngineState { data object Unloaded : VoiceEngineState; data object Loading : VoiceEngineState; data object Ready : VoiceEngineState; data class Failed(val message: String) : VoiceEngineState }`
  - `class OfflineVoiceEngine(private val context: Context) : SpeechRecognizer, Closeable { val state: StateFlow<VoiceEngineState>; suspend fun ensureLoaded(): Boolean; override suspend fun transcribe(samples: ShortArray, sampleRate: Int): String; override fun close() }`
  - `object VoiceAssets { const val SAMPLE_RATE = 16000; const val MODEL_ASSET_DIR = "sensevoice-small-int8"; fun requiredFiles(): List<String> }`

- [ ] **Step 1: 写失败测试**

```kotlin
// androidTest OfflineVoiceEngineTest.kt（真机 / 模拟器运行）
@RunWith(AndroidJUnit4::class)
class OfflineVoiceEngineTest {
    @Test fun loadsBundledModelAndHandlesSilence() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = OfflineVoiceEngine(ctx)
        try {
            assertTrue("模型应能加载", engine.ensureLoaded())
            assertEquals(VoiceEngineState.Ready, engine.state.value)
            val result = engine.transcribe(ShortArray(16_000), 16_000) // 1 秒静音
            assertNotNull(result)
        } finally { engine.close() }
    }
    @Test fun missingOrEmptySamplesFailSafely() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val engine = OfflineVoiceEngine(ctx)
        try {
            engine.ensureLoaded()
            assertFailsWith<IllegalArgumentException> { engine.transcribe(ShortArray(0), 16_000) }
        } finally { engine.close() }
    }
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.voice.OfflineVoiceEngineTest"`
Expected: FAIL（`OfflineVoiceEngine` 不存在 / 模型资源缺失）

- [ ] **Step 3: 加入资源、权限与引擎封装**

- **资源获取**：从 sherpa-onnx 官方 Releases 获取 Android AAR（记录版本号、下载 URL、SHA-256 到 `docs/voice-assets.md`；许可证 Apache-2.0）；从官方 SenseVoice-Small 模型发布获取 int8 中文模型（包含 `model.int8.onnx`、`tokens.txt` 等所需文件，许可证与来源记录同文档）；将模型放入 `app/src/main/assets/sensevoice-small-int8/`。若 README 说明 assets 会被压缩，`androidResources { noCompress += listOf("onnx", "txt") }`；若 sherpa-onnx 需要文件路径，首次加载时把 assets 复制到 `context.filesDir/sensevoice-small-int8/`（存在则跳过），再加载。**本阶段不引入 silero-vad 模型**：端点检测用能量法（Task 3），silero-VAD 作为后续可选增强。
- **Manifest**：只新增 `<uses-permission android:name="android.permission.RECORD_AUDIO" />` 与 `<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />`；不添加任何其他权限。
- **Gradle**：把 sherpa-onnx AAR 放入 `app/libs/`，`implementation(files("libs/sherpa-onnx.aar"))`（若官方包结构不同按 `docs/voice-assets.md` 记录的拆分方式接入）。
- **`OfflineVoiceEngine`**：使用互斥锁/单飞协程保证 `ensureLoaded()` 只加载一次；`Unloaded→Loading→Ready` 或 `Failed("语音模型加载失败，请重试")`；`transcribe` 前自动 `ensureLoaded()`，未就绪或 `samples.isEmpty()` 抛 `IllegalArgumentException`；`transcribe` 在 `Dispatchers.Default`/IO 执行并返回识别文本（识别为空返回 `""`）；`close()` 释放 native 资源；`JianZhangApp`/`AppContainer` 持有单例 `OfflineVoiceEngine`。
- `docs/voice-assets.md` 写清文件清单、版本、来源 URL、SHA-256、许可证、约 230MB 体积说明。

- [ ] **Step 4: 运行测试与构建**

Run: `.\gradlew.bat :app:assembleDebug`（确认 APK 生成）→ 真机/模拟器：`.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.voice.OfflineVoiceEngineTest"`
Expected: 构建成功；模型可加载、静音识别不崩溃、空样本抛参数异常。

- [ ] **Step 5: 提交**

```bash
git add app/build.gradle.kts app/libs app/src/main/assets app/src/main/AndroidManifest.xml app/src/main/java/com/jianji/ledger/voice/SpeechRecognizer.kt app/src/main/java/com/jianji/ledger/voice/OfflineVoiceEngine.kt app/src/main/java/com/jianji/ledger/voice/VoiceAssets.kt app/src/main/java/com/jianji/ledger/AppContainer.kt docs/voice-assets.md app/src/androidTest/java/com/jianji/ledger/voice/OfflineVoiceEngineTest.kt
git commit -m "feat: bundle offline SenseVoice engine and add voice permissions"
```

---

### Task 2: 语音文本解析器（中文数字、金额、分类、备注）

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/voice/ChineseNumberParser.kt`、`voice/VoiceCategoryKeywords.kt`、`voice/VoiceParser.kt`
- Test: `app/src/test/java/com/jianji/ledger/voice/ChineseNumberParserTest.kt`、`VoiceCategoryKeywordsTest.kt`、`VoiceParserTest.kt`

**Interfaces:**
- Consumes: M1 `Category`（仅 `builtinKey` 用作文本匹配目标）
- Produces:
  - `data class VoiceParseResult(val amountCents: Int, val categoryBuiltinKey: String?, val note: String?)`（`note` 为去掉金额片段后的剩余文本，空白归一化为 null）
  - `object ChineseNumberParser { fun parseInteger(text: String): Int? }`：支持 零〇一二两三四五六七八九十百千万亿 + 大写 零壹贰叁肆伍陆柒捌玖拾佰仟萬；支持口语“一百二”=120、“两百五”=250、“一万二”=12000、“十二”=12、“十”=10、“一百零五”=105、“两千三百”=2300；非法/含未知字符返回 null
  - `object VoiceCategoryKeywords { val KEYWORDS: Map<String, List<String>>; fun match(text: String): String? }`：返回 `builtinKey`，最长关键词优先；关键词按《规划方案》3.1.7 内置分类表并补充口语词：food（午饭、早饭、晚饭、早餐、午餐、晚餐、夜宵、外卖、奶茶、咖啡、瑞幸、星巴克、蜜雪冰城、肯德基、麦当劳、食堂、餐厅、饭、面、火锅、烧烤、水果、超市？**超市归 daily**）、transport（打车、滴滴、地铁、公交、高铁、火车、机票、加油、停车、哈啰）、shopping（京东、淘宝、天猫、拼多多、抖音商城、唯品会、购物、衣服、鞋）、daily（超市、便利店、屈臣氏、名创优品、盒马、山姆、日用品、理发？**理发归 other**）、housing（房租、水电、电费、水费、燃气、物业、宽带）、entertainment（电影、猫眼、淘票票、腾讯视频、爱奇艺、哔哩哔哩、游戏、KTV）、medical（医院、药房、药店、挂号、体检、买药、看病）、social（礼品、礼物、花店、蛋糕、红包？**红包为转账类不参与语音消费分类，不列入**）、other（以上都不命中返回 null，不强行归“其他”）
  - `object VoiceParser { fun parse(rawText: String, zone: ZoneId = ZoneId.systemDefault()): VoiceParseResult? }`：识别不到正金额返回 null；金额为 0/负数/超过 Int 分上限返回 null

- [ ] **Step 1: 写失败测试**

```kotlin
// ChineseNumberParserTest.kt
@Test fun parsesStandardAndColloquialIntegers() {
    mapOf("二十五" to 25, "三十二" to 32, "一百二" to 120, "一百零五" to 105, "两千三百" to 2300, "十" to 10, "十二" to 12, "两" to 2, "一万二" to 12000, "壹佰贰拾" to 120).forEach { (k, v) -> assertEquals(k, v, ChineseNumberParser.parseInteger(k)) }
    listOf("", "abc", "十十", "百", "一百零零").forEach { assertNull(it, ChineseNumberParser.parseInteger(it)) }
}

// VoiceParserTest.kt
@Test fun parsesSpecExamplesWithCategoryAndNote() {
    assertEquals(VoiceParseResult(2500, "food", "午饭"), VoiceParser.parse("午饭 25"))
    assertEquals(VoiceParseResult(3250, "transport", "打车"), VoiceParser.parse("打车三十二块五"))
    assertEquals(VoiceParseResult(8630, "daily", "超市"), VoiceParser.parse("超市 86.3"))
}
@Test fun parsesSpokenMoneyUnits() {
    assertEquals(2580, VoiceParser.parse("二十五块八")!!.amountCents)
    assertEquals(3250, VoiceParser.parse("三十二块五")!!.amountCents)
    assertEquals(12000, VoiceParser.parse("一百二")!!.amountCents)
    assertEquals(1230, VoiceParser.parse("十二块三角")!!.amountCents)
    assertEquals(50, VoiceParser.parse("五毛")!!.amountCents)
    assertEquals(150, VoiceParser.parse("一块五")!!.amountCents)
    assertEquals(2500, VoiceParser.parse("25元")!!.amountCents)
    assertEquals("午饭", VoiceParser.parse("午饭花了25块钱")!!.note)
    assertEquals("午饭", VoiceParser.parse("午饭 ¥25")!!.note)
}
@Test fun handlesMissingCategoryAndRejectsInvalid() {
    assertEquals(VoiceParseResult(2500, null, null), VoiceParser.parse("25"))
    assertNull(VoiceParser.parse(""))
    assertNull(VoiceParser.parse("午饭"))
    assertNull(VoiceParser.parse("0元"))
    assertNull(VoiceParser.parse("今天天气不错"))
}

// VoiceCategoryKeywordsTest.kt
@Test fun longestKeywordWinsAndMappingMatchesSpec() {
    assertEquals("food", VoiceCategoryKeywords.match("午饭"))
    assertEquals("food", VoiceCategoryKeywords.match("美团外卖"))
    assertEquals("daily", VoiceCategoryKeywords.match("超市"))
    assertEquals("transport", VoiceCategoryKeywords.match("打车"))
    assertEquals("housing", VoiceCategoryKeywords.match("房租"))
    assertEquals("entertainment", VoiceCategoryKeywords.match("电影票"))
    assertEquals("medical", VoiceCategoryKeywords.match("买药"))
    assertNull(VoiceCategoryKeywords.match("随便买点东西"))
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.*"`
Expected: FAIL（类不存在）

- [ ] **Step 3: 实现解析器**

- `ChineseNumberParser`：状态机按位解析（万/亿分段、千/百/十位、零作占位）；口语省略末位（“一百二”=120）仅在“百/千/万”之后直接跟单个数字时补零；异常模式（连续单位、开头“百”、缺数字）返回 null。
- `VoiceParser` 金额匹配（按优先级）：
  1. 阿拉伯数字 + 可选单位：`(\d+(?:\.\d{1,2})?)\s*(元|块|圆|块钱)?`（带 `¥/￥` 或带单位或句子独立金额；无单位纯数字也接受，如“午饭 25”）；
  2. 中文数字口语金额：`([中文数字]+)\s*(?:块钱|块|元|圆)?`，后接 `([零一二两三四五六七八九\d])\s*(?:毛|角)?` 表示角，后接 `([零一二两三四五六七八九\d])\s*分?` 表示分；不带单位时按元（整数部分）×100；`五毛`、`五角`=50 分；末尾 `分` 只表示分（如“五分”=5 分？按口语仅当带“分”时按分，单独数字仍按元）；
  3. 金额 token 从原文移除后得到备注：压缩连续空白、去掉首尾空白与单独标点（保留中文/英文/数字），若为空返回 null；**分类关键词保留在备注中**（“午饭 25”→备注“午饭”，“打车三十二块五”→备注“打车”）；若原文只有金额（如“25”），备注为 null；对于“午饭花了25块钱”，去掉填充词“花了/用了/花掉/共/一共”后保留“午饭”。
- `VoiceCategoryKeywords`：按原文字符串查找关键词，遍历所有命中取最长（同样长度取 `KEYWORDS` 声明顺序靠前者）；`VoiceParser` 用原文（去除空白）匹配得到 `categoryBuiltinKey`。
- 无 `context`、无 Android 依赖，纯 JVM 可测。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.*"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/voice/ChineseNumberParser.kt app/src/main/java/com/jianji/ledger/voice/VoiceCategoryKeywords.kt app/src/main/java/com/jianji/ledger/voice/VoiceParser.kt app/src/test/java/com/jianji/ledger/voice
git commit -m "feat: add offline voice text parser for amounts, categories and notes"
```

---

### Task 3: 录音与端点检测（VAD / 能量降级）

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/voice/AudioSource.kt`、`voice/AndroidAudioRecorder.kt`、`voice/EndpointTracker.kt`、`voice/EnergyVadGate.kt`
- Test: `app/src/test/java/com/jianji/ledger/voice/EndpointTrackerTest.kt`、`EnergyVadGateTest.kt`

**Interfaces:**
- Consumes: `VoiceAssets.SAMPLE_RATE`
- Produces:
  - `interface AudioSource { fun start(onFrame: (ShortArray) -> Unit, onError: (Throwable) -> Unit); fun stop(); fun release() }`
  - `class AndroidAudioRecorder : AudioSource`：`AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, CHANNEL_IN_MONO, ENCODING_PCM_16BIT, ...)`，30ms/帧（480 samples）回调；`start()` 若 `AudioRecord` 初始化失败或 `RECORD_AUDIO` 未授权抛 `SecurityException/IllegalStateException` 供调用方转成错误提示；`stop()` 停止并释放；不写文件
  - `sealed interface EndpointAction { data object Continue : EndpointAction; data object StopSilence : EndpointAction; data object StopMaxDuration : EndpointAction }`
  - `class EndpointTracker(frameMillis: Int = 30, silenceAfterSpeechMs: Int = 900, maxDurationMs: Int = 60_000, speechThreshold: Float = 0.02f)`：`fun onFrame(rms: Float): EndpointAction`（rms 归一化 0..1）；`fun reset()`；`val elapsedMs: Long`；`val hasSpeech: Boolean`
  - `class EnergyVadGate(private val tracker: EndpointTracker = EndpointTracker()) { fun onFrame(samples: ShortArray): EndpointAction; fun reset() }`：把 PCM16 转归一化 rms 后交给 `EndpointTracker`

- [ ] **Step 1: 写失败测试**

```kotlin
// EndpointTrackerTest.kt
@Test fun silenceEndsOnlyAfterSpeechAnd900msSilence() {
    val t = EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900)
    repeat(10) { assertEquals(EndpointAction.Continue, t.onFrame(0.5f)) } // 300ms 说话
    assertEquals(EndpointAction.Continue, t.onFrame(0.0f))
    repeat(29) { assertEquals(EndpointAction.Continue, t.onFrame(0.0f)) } // 共 900ms 静音之前
    assertEquals(EndpointAction.StopSilence, t.onFrame(0.0f))
}
@Test fun pureSilenceDoesNotStopBeforeMaxDuration() {
    val t = EndpointTracker(frameMillis = 30, maxDurationMs = 60_000)
    repeat(1999) { assertEquals(EndpointAction.Continue, t.onFrame(0.0f)) }
    assertEquals(EndpointAction.StopMaxDuration, t.onFrame(0.0f))
}
@Test fun continuousSpeechStopsAt60Seconds() {
    val t = EndpointTracker(frameMillis = 30, maxDurationMs = 60_000)
    repeat(1999) { assertEquals(EndpointAction.Continue, t.onFrame(0.5f)) }
    assertEquals(EndpointAction.StopMaxDuration, t.onFrame(0.5f))
    assertTrue(t.hasSpeech)
}
@Test fun shortPauseBelowThresholdDoesNotEnd() {
    val t = EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900, speechThreshold = 0.02f)
    t.onFrame(0.5f); repeat(10) { t.onFrame(0.0f) }; t.onFrame(0.5f); repeat(29) { assertEquals(EndpointAction.Continue, t.onFrame(0.0f)) }
    assertEquals(EndpointAction.StopSilence, t.onFrame(0.0f))
}

// EnergyVadGateTest.kt
@Test fun loudFramesCountAsSpeechAndSilenceAfterEnds() {
    val g = EnergyVadGate(EndpointTracker(frameMillis = 30, silenceAfterSpeechMs = 900))
    val loud = ShortArray(480) { 10_000 }
    val silent = ShortArray(480)
    repeat(5) { assertEquals(EndpointAction.Continue, g.onFrame(loud)) }
    repeat(29) { assertEquals(EndpointAction.Continue, g.onFrame(silent)) }
    assertEquals(EndpointAction.StopSilence, g.onFrame(silent))
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.EndpointTrackerTest" --tests "com.jianji.ledger.voice.EnergyVadGateTest"`
Expected: FAIL

- [ ] **Step 3: 实现录音与端点检测**

- `EndpointTracker`：每帧累加 `elapsedMs`；`rms >= speechThreshold` 时 `hasSpeech = true` 且静音计时清零；`hasSpeech` 后连续静音累计 ≥ `silenceAfterSpeechMs` 返回 `StopSilence`（在最后一帧返回，不再先返回 Continue）；任意帧达到 `maxDurationMs` 返回 `StopMaxDuration`；“静音但从未说话”只在达到 60 秒时返回 `StopMaxDuration`。测试里第 1 帧 30ms 说话，之后第 30 个静音帧累计 900ms → StopSilence（注意实现按“先判断静音累计>=阈值”保证测试通过）。
- `EnergyVadGate`：`rms = sqrt(mean(sample/32768.0)^2)` 归一化；帧内样本长度取实际值。
- `AndroidAudioRecorder`：单线程读取循环 + `AtomicBoolean recording`；读取长度 480；权限/初始化失败抛出；`release` 幂等；不落盘。
- 本任务不接 silero-VAD（由 Task 1 引擎 / 后续可附加）；以 `EnergyVadGate` 作为默认回声/端点检测实现，满足“VAD 失败降级”的最低可用路径；若接入 silero 模型，保持 `EnergyVadGate` 为降级路径且不得影响本任务测试。**实现决定：** v1 的端点检测固定使用 `EnergyVadGate`，不引入额外 VAD 模型，避免再增加体积与失败点；在 `docs/规划方案.md` 4.7 的“silero-VAD 可选”由本计划落地为纯能量检测。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.EndpointTrackerTest" --tests "com.jianji.ledger.voice.EnergyVadGateTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/voice/AudioSource.kt app/src/main/java/com/jianji/ledger/voice/AndroidAudioRecorder.kt app/src/main/java/com/jianji/ledger/voice/EndpointTracker.kt app/src/main/java/com/jianji/ledger/voice/EnergyVadGate.kt app/src/test/java/com/jianji/ledger/voice/EndpointTrackerTest.kt app/src/test/java/com/jianji/ledger/voice/EnergyVadGateTest.kt
git commit -m "feat: add PCM recording and energy-based endpoint detection"
```

---

### Task 4: 语音输入状态机与记一笔弹层语音卡片

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/voice/VoiceInputController.kt`、`ui/voice/VoiceInputCard.kt`
- Modify: `ui/add/AddEditViewModel.kt`、`AddEditSheet.kt`、`AppContainer.kt`
- Test: `app/src/test/java/com/jianji/ledger/voice/VoiceInputControllerTest.kt`、`ui/add/AddEditViewModelVoiceTest.kt`

**Interfaces:**
- Consumes: Task 1–3、M1 `AddEditViewModel` / `AddEditSheet` / `AppContainer` / `ExpenseDraft`
- Produces:
  - `sealed interface VoiceInputState { data object Idle; data object Loading; data class Recording(val elapsedMs: Long, val amplitude: Float); data object Transcribing; data class Error(val message: String) }`
  - `class VoiceInputController(private val recognizer: SpeechRecognizer, private val recorderFactory: () -> AudioSource, private val endpointFactory: () -> EnergyVadGate, private val scope: CoroutineScope, private val sampleRate: Int = VoiceAssets.SAMPLE_RATE) { val state: StateFlow<VoiceInputState>; var onParsed: ((String) -> Unit)? ; var onError: ((String) -> Unit)?; fun onMicTap(); fun toggleRecording() = onMicTap(); fun cancel(); fun release() }`：状态流转 `Idle→Loading(ensureLoaded)→Recording→Transcribing→Idle`；录音中再次点按 = 结束录音并转写；`onParsed` 收到识别原文；识别空串/异常转 `Error("没听清，请再试一次")`/`Error("语音识别失败，请重试")`；模型加载失败 `Error("语音模型加载失败，请重试")`；`cancel()` 停止录音并复位；`release()` 停止并释放
  - `AddEditViewModel` 新增依赖 `speechRecognizer: SpeechRecognizer = NoopSpeechRecognizer`、`ensureVoiceReady: suspend () -> Boolean = { true }`、`parser: (String) -> VoiceParseResult? = { VoiceParser.parse(it) }`（新增参数均带默认值，M1 四参调用保持可用；`NoopSpeechRecognizer` 定义在 `voice/SpeechRecognizer.kt`，`transcribe` 返回空串）与成员：`val voiceState: StateFlow<VoiceInputState>`、`val voiceUiVisible: StateFlow<Boolean>`（仅新记录）、`fun onMicTap()`、`fun onVoicePermissionDenied()`、`fun onVoiceRecognized(rawText: String)`、`fun cancelVoice()`；`onVoiceRecognized` 调 `VoiceParser.parse(rawText)`：失败 → 设错误事件文案“没拆出金额，请再说一次”；成功 → 更新 `draft.amountText = MoneyFormat.formatCents(cents)`（去掉逗号）、`draft.categoryId = categories.firstOrNull { it.builtinKey == result.categoryBuiltinKey }?.id`、`draft.note = result.note ?: draft.note`、`draft.source = ExpenseSource.VOICE`；保存后 `source` 保持 VOICE（新增走 `expenseRepository.addVoice`？M1 `addManual` 只写 MANUAL；在 Task 5 之前编辑保存可先用 `expenseRepository.addManual` 并在 `validateDraft` 中保持 draft.source，但 **M2 完成后**新增 VOICE 记录必须写 `source = VOICE`：修改 `AddEditViewModel.save` 根据 `draft.source == VOICE` 调 `expenseRepository.addVoice(...)`（分类来自 draft，M1 addVoice 支持 categoryId 非空））

- [ ] **Step 1: 写失败测试**

```kotlin
// VoiceInputControllerTest.kt
class FakeRecognizer(var text: String = "午饭 25", var fail: Throwable? = null) : SpeechRecognizer { override suspend fun transcribe(samples: ShortArray, sampleRate: Int) = fail?.let { throw it } ?: text }
class FakeAudioSource : AudioSource { var onFrame: ((ShortArray) -> Unit)? = null; var stopped = 0; override fun start(onFrame: (ShortArray) -> Unit, onError: (Throwable) -> Unit) { this.onFrame = onFrame }; override fun stop() { stopped++ }; override fun release() { stopped++ } }
@Test fun tapStartsRecordingThenTapStopsAndEmitsParsedText() = runTest {
    val recog = FakeRecognizer(); val src = FakeAudioSource(); var parsed: String? = null; var error: String? = null
    val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this)
    c.onParsed = { parsed = it }; c.onError = { error = it }
    c.onMicTap(); runCurrent(); assertTrue(c.state.value is VoiceInputState.Recording)
    c.onMicTap(); advanceUntilIdle()
    assertEquals("午饭 25", parsed); assertNull(error); assertEquals(1, src.stopped); assertEquals(VoiceInputState.Idle, c.state.value)
}
@Test fun recognitionFailureReportsChineseErrorAndReturnsToIdle() = runTest {
    val recog = FakeRecognizer(fail = IllegalStateException("boom")); val src = FakeAudioSource(); var error: String? = null
    val c = VoiceInputController(recog, { src }, { EnergyVadGate() }, this); c.onError = { error = it }
    c.onMicTap(); advanceUntilIdle(); c.onMicTap(); advanceUntilIdle()
    assertEquals("语音识别失败，请重试", error); assertEquals(VoiceInputState.Idle, c.state.value)
}
```

```kotlin
// AddEditViewModelVoiceTest.kt（Robolectric + in-memory Room + DataStore）
// 约定：AddEditViewModel 新增参数均带默认值（speechRecognizer 默认 NoopSpeechRecognizer；ensureVoiceReady 默认 { true }；
// parser 默认 VoiceParser.parse；Task 5 的 voiceSaveUseCaseFactory 默认 null 仅由容器/测试注入），因此 M1 的四参构造调用保持可用。
private fun newVm() = AddEditViewModel(expenseRepo, categoryRepo, settingsRepo, speechRecognizer = SpeechRecognizer { _, _ -> "" })
@Test fun recognizedTextPrefillsDraftAsVoiceRecord() = runTest {
    val vm = newVm()
    vm.startNew(now = Instant.parse("2026-12-25T08:34:00Z"))
    vm.onVoiceRecognized("打车三十二块五")
    val d = vm.draft.value!!
    assertEquals("32.50", d.amountText); assertEquals(transportId, d.categoryId); assertEquals("打车", d.note); assertEquals(ExpenseSource.VOICE, d.source)
    assertEquals(null, vm.save(Instant.parse("2026-12-25T08:34:00Z")))
    val saved = expenseRepo.observeAll().first().first()
    assertEquals(ExpenseSource.VOICE, saved.source); assertEquals(3250, saved.amountCents); assertEquals(transportId, saved.categoryId)
}
@Test fun noAmountShowsRetryMessageAndKeepsDraft() = runTest {
    val vm = newVm(); vm.startNew(); vm.onVoiceRecognized("今天天气不错")
    assertEquals("没拆出金额，请再说一次", vm.errorMessage.value); assertEquals("", vm.draft.value!!.amountText)
}
@Test fun voiceParsedUnknownCategoryLeavesCategoryUnselected() = runTest {
    val vm = newVm(); vm.startNew(); vm.onVoiceRecognized("随便买点 25")
    assertEquals("25.00", vm.draft.value!!.amountText); assertNull(vm.draft.value!!.categoryId); assertEquals(ExpenseSource.VOICE, vm.draft.value!!.source)
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.VoiceInputControllerTest" --tests "com.jianji.ledger.ui.add.AddEditViewModelVoiceTest"`
Expected: FAIL

- [ ] **Step 3: 实现状态机与语音卡片**

- `VoiceInputController`：构造时创建 `scope` 内部状态；`onMicTap()` 逻辑：
  - `Idle`：切 `Loading`，`ensureLoaded`（`SpeechRecognizer` 可能不是 `OfflineVoiceEngine`，通过额外 `ensureReady: suspend () -> Boolean = { true }` 参数注入，OfflineVoiceEngine 的 `ensureLoaded` 传入）→ 失败 `Error("语音模型加载失败，请重试")`；成功创建 `AudioSource` + `EnergyVadGate`，`src.start(onFrame = { gate.onFrame(it) ... 更新 amplitude/elapsed；EndpointAction.Stop* → finishRecording() }, onError = { ... Error("录音失败，请检查麦克风权限") })`，状态 `Recording(elapsed, amplitude)`。`Recording`：停止录音进入 `Transcribing`，合并 `ShortArray` 调 `recognizer.transcribe(samples, sampleRate)`，成功且非空 `onParsed`，空串 `Error("没听清，请再试一次")`，失败 `Error("语音识别失败，请重试")`；结束状态回 `Idle`。`cancel()` 停止并复位；`release()` 取消协程并释放。所有异常捕获，不崩溃。
  - 注意 `EnergyVadGate` 每 30ms 一帧，60 秒 ≈ 2000 帧 × 480 samples；`ShortArray` 拼接用 `ArrayList<ShortArray>` + 总长度分配，避免 O(n²)。
- `VoiceInputCard(state, onMicTap, onPermissionDenied, modifier)`：样式按原型 `.voice-box`：深蓝到靛蓝渐变圆角卡；左侧标题“点一下，说一句就记好”、副文案根据状态变化（Idle“点右侧麦克风，自动拆出金额和分类”；Loading“正在准备离线语音模型…”；Recording“正在听… <已录秒数>”；Transcribing“识别中…”；Error 显示错误文案）；右侧白色圆形麦克风按钮（`IconButton`/`FilledIconButton`，`contentDescription = "语音输入"`，Recording 时高亮/脉冲）；Error 状态下可再次点击重试；Idle/Loading/Recording/Transcribing 可点击逻辑由 `onMicTap` 处理（Loading/Transcribing 时忽略重复点击）。仅在 `voiceUiVisible` 为 true 时在 `AddEditSheet` 中显示（备注与日期之间或按原型位于日期与保存按钮之间）。
- `AddEditSheet` 接入：点击麦克风前检查 `ContextCompat.checkSelfPermission(RECORD_AUDIO) == GRANTED`；未授权时用 `rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission())` 申请，拒绝/未授权回调 `viewModel.onVoicePermissionDenied()` 显示错误文案“需要麦克风权限才能语音记账”，**手动输入不受影响**；授权后调用 `viewModel.onMicTap()`；`DisposableEffect` 在弹层关闭/离开组合时 `viewModel.cancelVoice()`。
- `AddEditViewModel`：新增构造参数 `speechRecognizer: SpeechRecognizer`、`ensureVoiceReady: suspend () -> Boolean`（默认 `{ true }`）、`parser: (String) -> VoiceParseResult? = { VoiceParser.parse(it) }`；保留 M1 原有函数签名（可给新增参数默认值/次构造以不破坏 M1 测试）；`expenseUiVisible = editingId == null`；`save()` 对新记录当 `draft.source == VOICE` 时调用 `expenseRepository.addVoice(amountCents, categoryId, occurredAt, note)`，渲染/编辑手动记录仍用 `addManual`；`commonNotes` 记住逻辑不变（语音保存的备注若为非空也记住，原型行为）。
- `AppContainer` 提供 `speechRecognizer` 单例（Task 1 已建）并传给 `AddEditViewModel` 工厂。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.VoiceInputControllerTest" --tests "com.jianji.ledger.ui.add.AddEditViewModelVoiceTest" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/voice/VoiceInputController.kt app/src/main/java/com/jianji/ledger/ui/voice/VoiceInputCard.kt app/src/main/java/com/jianji/ledger/ui/add/AddEditViewModel.kt app/src/main/java/com/jianji/ledger/ui/add/AddEditSheet.kt app/src/main/java/com/jianji/ledger/AppContainer.kt app/src/test/java/com/jianji/ledger/voice/VoiceInputControllerTest.kt app/src/test/java/com/jianji/ledger/ui/add/AddEditViewModelVoiceTest.kt
git commit -m "feat: add voice input state machine and voice card in add sheet"
```

---

### Task 5: 语音直接入账、撤销 Snackbar 与待分类通知

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/voice/VoiceSaveUseCase.kt`、`data/PendingNotifier.kt`、`data/PendingNotificationManager.kt`
- Modify: `AddEditViewModel.kt`、`AddEditSheet.kt`、`AppRoot.kt`、`MainActivity.kt`、`ui/settings/SettingsScreen.kt`、`ui/pending/PendingPickerSheet.kt`（M1 `PendingPickerViewModel` 接入通知取消）、`AppContainer.kt`、`JianZhangApp.kt`（创建通知渠道）
- Test: `app/src/test/java/com/jianji/ledger/voice/VoiceSaveUseCaseTest.kt`、`app/src/test/java/com/jianji/ledger/data/PendingNotificationManagerTest.kt`（Robolectric）、`app/src/test/java/com/jianji/ledger/ui/add/AddEditViewModelDirectSaveTest.kt`

**Interfaces:**
- Consumes: Task 4、M1 `ExpenseRepository`、`CategoryRepository`、`SettingsRepository`、`PendingPickerViewModel`
- Produces:
  - `interface PendingNotifier { fun notifyPending(expenseId: Long, amountCents: Int, note: String?); fun cancelPending(expenseId: Long) }`
  - `class PendingNotificationManager(private val context: Context) : PendingNotifier`：`const val CHANNEL_ID = "pending_category"`；`ensureChannel()`（`IMPORTANCE_DEFAULT`，名称“待分类提醒”）；`notifyPending` 用 `NotificationManagerCompat`，`tag = expenseId.toString()`、`id = expenseId.toInt()`，通知标题“有一笔待分类”，正文 `note.isNullOrBlank()` 时“记了一笔 ¥xx，点此选分类”，否则“记了一笔 ¥xx · 「note」，点此选分类”（金额 `MoneyFormat.formatYuan(amountCents)`）；`PendingIntent` 指向 `MainActivity` 并带 `EXTRA_PENDING_EXPENSE_ID = "pending_expense_id"`（`FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`）；`cancelPending` 调 `NotificationManagerCompat.from(context).cancel(tag, id)`；无通知权限时不抛异常（`notify` 前检查 `areNotificationsEnabled()`，或捕获 `SecurityException`）
  - `data class VoiceSaveOutcome(val expenseId: Long, val amountCents: Int, val categoryId: Long?, val note: String?, val categoryName: String?)`
  - `class VoiceSaveUseCase(private val expenses: ExpenseRepository, private val categories: CategoryRepository, private val notifier: PendingNotifier, private val zone: ZoneId = ZoneId.systemDefault()) { suspend fun saveDirect(result: VoiceParseResult, now: Instant): VoiceSaveOutcome; suspend fun undo(outcome: VoiceSaveOutcome) }`：`categoryId = categories.firstOrNull { it.builtinKey == result.categoryBuiltinKey }?.id`；`occurredAt = DateTimeUtils.newRecordOccurredAt(DateTimeUtils.localDateOf(now.toEpochMilli(), zone), now, zone)`；`expenses.addVoice(result.amountCents, categoryId, occurredAt, result.note)`；若 `categoryId == null` 调 `notifier.notifyPending(id, amountCents, note)`；`undo` 调 `expenses.delete(id)`，若 `categoryId == null` 调 `notifier.cancelPending(id)`
  - `AddEditViewModel` 新增：`val directSaveOutcome: StateFlow<VoiceSaveOutcome?>`、`fun consumeDirectSaveOutcome()`、`fun undoDirectSave()`；`onVoiceRecognized(rawText)` 末尾：若 `settingsRepository` 当前 `directVoiceSave == true` 且解析成功，则在协程中调 `VoiceSaveUseCase.saveDirect`，设 `directSaveOutcome`（估值或注入 `voiceSaveUseCase` 工厂）；若解析失败则 `errorMessage = "没拆出金额，请再说一次"`；`directVoiceSave == false` 时保持 Task 4 回填。`SettingsScreen` 打开“语音直接入账”开关时若 API 33+ 且未授权 `POST_NOTIFICATIONS`，先通过 `RequestPermission` 申请（拒绝也允许打开，只是不弹系统通知）。
  - `MainActivity` 新增 `val pendingFromIntent = MutableStateFlow<Long?>(null)`，`onCreate`/`onNewIntent` 读取 `EXTRA_PENDING_EXPENSE_ID`；`AppRoot(container, pendingExpenseId: Long?, onPendingConsumed: () -> Unit)` 打开待分类弹层并定位该记录。
  - `AppRoot` 增加应用级 `SnackbarHostState` 与 `LaunchedEffect(outcome)`：关闭记一笔弹层后 `withTimeoutOrNull(5000) { snackbarHostState.showSnackbar("已记一笔：${note ?: "未填写备注"} ${MoneyFormat.formatYuan(amountCents)} · ${categoryName ?: "待分类"}", actionLabel = "撤销", duration = SnackbarDuration.Indefinite) }`；返回 `ActionPerformed` 时调用 `viewModel.undoDirectSave()`；超时 `currentSnackbarData?.dismiss()`。

- [ ] **Step 1: 写失败测试**

```kotlin
// VoiceSaveUseCaseTest.kt（fake PendingNotifier + in-memory Room）
@Test fun saveDirectWithKnownCategoryDoesNotNotifyAndUndoDeletes() = runTest {
    val notifier = FakePendingNotifier(); val useCase = VoiceSaveUseCase(expenseRepo, categoryRepo, notifier)
    val out = useCase.saveDirect(VoiceParseResult(2500, "food", "午饭"), Instant.parse("2026-12-25T08:34:00Z"))
    assertEquals(foodId, out.categoryId); assertEquals("餐饮", out.categoryName); assertEquals(2500, out.amountCents)
    val saved = expenseRepo.getById(out.expenseId)!!; assertEquals(ExpenseSource.VOICE, saved.source); assertEquals("午饭", saved.note)
    assertEquals(1, notifier.events.size); assertEquals("cancel-pending", notifier.events.first().first)
    useCase.undo(out); assertNull(expenseRepo.getById(out.expenseId))
}
@Test fun unknownCategoryCreatesPendingRecordNotifiesAndUndoCancels() = runTest {
    val notifier = FakePendingNotifier(); val useCase = VoiceSaveUseCase(expenseRepo, categoryRepo, notifier)
    val out = useCase.saveDirect(VoiceParseResult(2500, null, null), Instant.parse("2026-12-25T08:34:00Z"))
    assertNull(out.categoryId); assertEquals("待分类", out.categoryName)
    val saved = expenseRepo.getById(out.expenseId)!!; assertNull(saved.categoryId); assertNull(saved.note)
    assertEquals(listOf("notify-pending:${out.expenseId}:2500:null"), notifier.events)
    useCase.undo(out); assertEquals("cancel-pending:${out.expenseId}", notifier.events.last())
}
@Test fun assigningPendingVoiceRecordCancelsNotificationAndWritesNoRule() = runTest {
    val notifier = FakePendingNotifier(); val useCase = VoiceSaveUseCase(expenseRepo, categoryRepo, notifier)
    val out = useCase.saveDirect(VoiceParseResult(2500, null, "午饭"), Instant.parse("2026-12-25T08:34:00Z"))
    val picker = PendingPickerViewModel(expenseRepo, categoryRepo, notifier)
    picker.assign(out.expenseId, foodId); advanceUntilIdle()
    assertEquals(foodId, expenseRepo.getById(out.expenseId)!!.categoryId)
    assertEquals("cancel-pending:${out.expenseId}", notifier.events.last())
    assertEquals(0, db.categoryRuleDao().getAll().size)
}
```

```kotlin
// PendingNotificationManagerTest.kt（Robolectric）
@Test fun notifyAndCancelUseRecordIdAsTagAndId() {
    val ctx = ApplicationProvider.getApplicationContext<Context>()
    val mgr = PendingNotificationManager(ctx); mgr.ensureChannel()
    mgr.notifyPending(42L, 2500, "午饭")
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val n = nm.activeNotifications.single { it.tag == "42" && it.id == 42 }.notification
    assertEquals("有一笔待分类", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    assertTrue(n.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("¥25.00"))
    mgr.cancelPending(42L)
    assertTrue(nm.activeNotifications.none { it.tag == "42" && it.id == 42 })
}
```

```kotlin
// AddEditViewModelDirectSaveTest.kt（Robolectric）
@Test fun directSaveOnSavesImmediatelyWhenEnabledAndParsed() = runTest {
    val vm = newVm(directVoiceSave = true, recognizer = FakeRecognizer("午饭 25"))
    vm.startNew(now = Instant.parse("2026-12-25T08:34:00Z"))
    vm.onMicTap(); advanceUntilIdle(); vm.onMicTap(); advanceUntilIdle()
    val outcome = vm.directSaveOutcome.value!!
    assertEquals(2500, expenseRepo.getById(outcome.expenseId)!!.amountCents)
    assertEquals("午饭", expenseRepo.getById(outcome.expenseId)!!.note)
    vm.undoDirectSave(); assertNull(expenseRepo.getById(outcome.expenseId))
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.VoiceSaveUseCaseTest" --tests "com.jianji.ledger.data.PendingNotificationManagerTest" --tests "com.jianji.ledger.ui.add.AddEditViewModelDirectSaveTest"`
Expected: FAIL

- [ ] **Step 3: 实现直接入账、撤销与通知**

- `VoiceSaveUseCase`、`PendingNotifier`、`PendingNotificationManager` 按 Interfaces 实现；`JianZhangApp.onCreate` 调 `PendingNotificationManager(this).ensureChannel()`；`AppContainer` 暴露 `pendingNotifier`。
- `AddEditViewModel`：
  - `onVoiceRecognized(raw)` 解析成功时构造 `VoiceParseResult`；若 `directVoiceSave` 开启：调 `voiceSaveUseCase.saveDirect(result, now)`，写入 `_directSaveOutcome`，清空错误；不填 draft；若未开启：按 Task 4 回填 draft。
  - `undoDirectSave()`：取当前 outcome，在协程 `voiceSaveUseCase.undo(outcome)` 后清空 outcome。
  - `PendingPickerViewModel` 构造新增 `notifier: PendingNotifier? = null`；`assign(expenseId, categoryId)` 成功后调 `notifier?.cancelPending(expenseId)`（M1 测试可不传）。
  - `AppRoot`：持有 `AddEditViewModel` 与 `SnackbarHostState`；监听 `directSaveOutcome`，非空时 `addSheet = null`、显示上述 Snackbar，`ActionPerformed` 调 `undoDirectSave`；待分类通知点击 `pendingExpenseId` → 打开 `PendingPickerSheet` 并定位（`PendingPickerViewModel` 支持 `focusId: Long?` 仅排序该笔靠前即可）；`PendingPickerSheet` 分配后刷新。
  - `MainActivity`：处理 `Intent` extra，`onNewIntent` 更新 `pendingFromIntent`；`AppRoot` 消费后清空。
  - `SettingsScreen`：语音直接入账开关开启前在 API 33+ 请求 `POST_NOTIFICATIONS`（拒绝仍开启，不阻塞）。
- 变更 `data/PendingNotificationManager` 必须在 `AndroidManifest.xml` 中已有 `POST_NOTIFICATIONS`（Task 1 已加）；不添加其他权限。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.voice.VoiceSaveUseCaseTest" --tests "com.jianji.ledger.data.PendingNotificationManagerTest" --tests "com.jianji.ledger.ui.add.AddEditViewModelDirectSaveTest" :app:assembleDebug`
Expected: PASS / 构建成功（注意 Robolectric 对通知权限默认可用；若 `areNotificationsEnabled` 在 Robolectric 下需要 shadow，按测试环境适配，不改生产逻辑）

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/voice/VoiceSaveUseCase.kt app/src/main/java/com/jianji/ledger/data/PendingNotifier.kt app/src/main/java/com/jianji/ledger/data/PendingNotificationManager.kt app/src/main/java/com/jianji/ledger/ui/add app/src/main/java/com/jianji/ledger/ui/pending app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/main/java/com/jianji/ledger/MainActivity.kt app/src/main/java/com/jianji/ledger/ui/settings/SettingsScreen.kt app/src/main/java/com/jianji/ledger/AppContainer.kt app/src/main/java/com/jianji/ledger/JianZhangApp.kt app/src/test/java/com/jianji/ledger/voice/VoiceSaveUseCaseTest.kt app/src/test/java/com/jianji/ledger/data/PendingNotificationManagerTest.kt app/src/test/java/com/jianji/ledger/ui/add/AddEditViewModelDirectSaveTest.kt
git commit -m "feat: add voice direct save with undo snackbar and pending notifications"
```

---

### Task 6: M2 集成回归、真机语音验收与文档同步

**Files:**
- Modify: 本阶段检查出的缺陷；`docs/规划方案.md`/`docs/APP功能梳理.md` 中语音解析备注规则（分类关键词保留在备注内）与“能量端点检测为默认、silero-VAD 可选”的同步说明；`prototype/README.md` 如有差异同步
- Test: 全部单元测试 + 构建 + 小米 14 真机手动清单

**Interfaces:**
- Consumes: Task 1–5 全部
- Produces: 可交付的 v1 语音版 APK，M2 验收通过记录

- [ ] **Step 1: 全量自动化检查**

Run: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
Expected: 全部 PASS，APK 生成。
模拟器/真机在线时：Run: `.\gradlew.bat :app:connectedDebugAndroidTest`
Expected: 全部 PASS（含 `OfflineVoiceEngineTest`）。

- [ ] **Step 2: Manifest 权限核对**

Run: `aapt dump permissions app/build/outputs/apk/debug/app-debug.apk`（或解包 merged manifest）。
Expected: 恰好包含 `android.permission.RECORD_AUDIO`、`android.permission.POST_NOTIFICATIONS`；**不含** `INTERNET`、`BIND_ACCESSIBILITY_SERVICE`、`BIND_NOTIFICATION_LISTENER_SERVICE`、`FOREGROUND_SERVICE*`、`SYSTEM_ALERT_WINDOW`。

- [ ] **Step 3: 小米 14 真机手动验收**

1. 安装 debug APK，确认体积约 230MB 级别；备份字体/布局无异常。
2. 首次点麦克风：弹出麦克风权限请求；拒绝后提示“需要麦克风权限才能语音记账”，手动记一笔仍可用；再次授权后正常。
3. 飞行模式下点麦克风：显示“正在准备离线语音模型…”随后“正在听…”，说“午饭 25”后结束 → 表单金额 `25.00`、分类餐饮、备注“午饭”、日期今天；点“保存修改/保存”成功，记录来源显示“语音”。
4. 分别说“打车三十二块五”（32.50 + 交通 + 打车）、“超市 86.3”（86.30 + 日用 + 超市）、“随便买点 25”（25.00，未选分类）；编辑已保存的语音记录改分类，确认 `category_rules` 仍为空（无记忆规则）。
5. 开启“语音直接入账”：关闭时首谈“午饭 25”仍回填表单；开启后说“随便买点 25”→ 直接保存为待分类、弹出“已记一笔…”且约 5 秒内点“撤销”能删除记录并取消通知（通知栏对应待分类通知消失）；不点撤销则记录保留且首页待分类提示条显示 +1；在待分类弹层选分类后通知消失。
6. 拒绝通知权限后再测直接入账：记录仍保存、应用不崩、首页待分类提示条可见（无系统通知）。
7. 录音中关闭弹层/切后台/旋转屏幕：录音停止、无 ANR、日志无异常；连续快速点麦克风不重复录音；静音 60 秒自动结束并提示未听清/重试。
8. 检查 `adb shell run-as com.jianji.ledger ls files`：无音频文件残留。
9. 记录模型加载耗时、识别耗时与内存峰值到交付记录（若明显不可接受，先反馈再决定是否调优）。

- [ ] **Step 4: 文档同步并提交**

在 `docs/规划方案.md` 3.3、4.7 与 `docs/APP功能梳理.md` 4.2 把备注规则写为“去掉金额片段后的剩余文字（保留分类关键词），如‘午饭 25’→备注‘午饭’”；把 VAD 描述更新为“v1 采用能量端点检测（静音约 900ms 自动结束）；silero-VAD 作为后续可选增强”。确保与实现一致。

```bash
git add app docs prototype/README.md
git commit -m "test: complete M2 offline voice acceptance and sync docs"
```

**M2 完成定义：** 全部自动化测试通过；Manifest 仅新增麦克风与通知权限；小米 14 真机语音回填、直接入账、撤销、待分类通知与权限拒绝场景全部通过；无音频文件留存；APK 可离线使用语音记账。
