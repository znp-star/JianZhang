# 离线语音资源清单（M2）

本文档记录简账 v1（M2）随 APK 打包的离线语音识别资源：版本、来源 URL、文件清单、SHA-256、许可证与体积。
语音识别完全离线，不依赖系统语音引擎、不联网；v1 的端点检测使用能量法（Task 3 实现），**不引入 silero-VAD 模型**。

## 1. 运行时：sherpa-onnx Android AAR

| 项目 | 值 |
| --- | --- |
| 版本 | `v2.0.4`（官方最新 release） |
| 来源 URL | https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-2.0.4.aar |
| 发布页 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4 |
| 本地路径 | `app/libs/sherpa-onnx.aar` |
| 字节大小 | 58,117,176 bytes（约 55.42 MiB） |
| SHA-256 | `1a0408dd0b315e20c2f7a340476c56e5581e923f44e0dc38e9f7750640905efc` |
| 校验来源 | 与 release 附件 `checksum.txt` 中的 `sherpa-onnx-2.0.4.aar` 一致 |
| 许可证 | Apache-2.0（sherpa-onnx / k2-fsa） |
| 接入方式 | Gradle `implementation(files("libs/sherpa-onnx.aar"))`（官方以 GitHub Release 直发 AAR，Maven Central 未检索到官方 `com.k2fsa.*` 坐标；第三方 `com.bihe0832.android:lib-sherpa-onnx` 未使用） |
| minSdk | AAR manifest 声明 `minSdkVersion=21`，低于本项目 `minSdk=29` |

AAR 内容（解压核对）：

- `classes.jar`：Kotlin/Java API，包名 `com.k2fsa.sherpa.onnx`。
- `jni/<abi>/`：包含 `arm64-v8a`、`armeabi-v7a`、`x86`、`x86_64` 四个 ABI，每个 ABI 含
  `libonnxruntime.so`、`libsherpa-onnx-c-api.so`、`libsherpa-onnx-cxx-api.so`、`libsherpa-onnx-jni.so`。
- 项目中通过 `OfflineRecognizer` 的 `companion object { init { System.loadLibrary("sherpa-onnx-jni") } }` 自动加载 native 库，无需额外 `jniLibs` 或手写 `System.loadLibrary`。

### 实际使用的 API（以 AAR 内 `classes.jar` 的 `javap` 结果为准）

- `com.k2fsa.sherpa.onnx.OfflineRecognizer(assetManager: AssetManager?, config: OfflineRecognizerConfig)`：
  本项目传 `assetManager = null`，全部使用内部存储绝对路径（`newFromFile` 路径），首次加载前把 assets 复制到 `filesDir/sensevoice-small-int8/`。
- `OfflineRecognizerConfig`：
  - `featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80)`
  - `modelConfig = OfflineModelConfig(senseVoice = OfflineSenseVoiceModelConfig(model = <model.int8.onnx 绝对路径>, language = "zh", useInverseTextNormalization = true), tokens = <tokens.txt 绝对路径>, numThreads = 2, provider = "cpu", debug = false)`
  - `decodingMethod = "greedy_search"`
- 非流式识别流程：`createStream()` → `stream.acceptWaveform(FloatArray, sampleRate)`（PCM16 转 `[-1, 1]` float）→ `recognizer.decode(stream)` → `recognizer.getResult(stream).text` → `stream.release()`。
- 释放：`recognizer.release()`（`OfflineVoiceEngine.close()` 调用，幂等）。

## 2. 模型：SenseVoice-Small int8（中文/多语种，非流式）

来源：k2-fsa/sherpa-onnx 官方维护的转换仓库 `csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17`（由官方 `FunAudioLLM/SenseVoiceSmall` 转换并导出 ONNX int8）：

- 仓库页：https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17
- 下载基址：`https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/main/`
- 本地目录：`app/src/main/assets/sensevoice-small-int8/`

| 文件 | 大小（bytes） | SHA-256 | 来源 | 说明 |
| --- | ---: | --- | --- | --- |
| `model.int8.onnx` | 239,233,841 | `c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51` | `.../resolve/main/model.int8.onnx` | 必需；int8 量化 ONNX 模型，与 HuggingFace LFS 元数据 `oid` 一致 |
| `tokens.txt` | 315,894 | `f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc` | `.../resolve/main/tokens.txt` | 必需；词表 |
| `LICENSE` | 71 | `221c6df10b0931a5629adad671ea48fb7747e034c414b6d2bfa275bc3dd4ea17` | `.../resolve/main/LICENSE` | 模型仓库原始许可证说明（指向 FunASR License） |
| **合计** | **239,549,806** | — | — | 约 228.5 MiB（≈239.5 MB），即计划中“约 230MB”的模型体积 |

未下载仓库中的 `model.onnx`（fp32，937,617,178 bytes）与 `test_wavs/`，不随 APK 打包。

### 运行时行为

- `OfflineVoiceEngine` 在 `ensureLoaded()` 时校验并复制 `VoiceAssets.requiredFiles()`（`model.int8.onnx`、`tokens.txt`）到
  `context.filesDir/sensevoice-small-int8/`；目标文件已存在且长度与 assets 内文件一致时跳过复制。`LICENSE` 仅随 assets 保留，不复制。
- `app/build.gradle.kts` 配置 `androidResources { noCompress += listOf("onnx", "txt") }`，模型与词表以未压缩方式存入 APK。
- 引擎状态：`Unloaded → Loading → Ready` 或 `Failed("语音模型加载失败，请重试")`；失败后再次调用 `ensureLoaded()` 可重试。
- 加载/复制在 IO 调度器执行，转写在 Default 调度器执行；`close()` 释放 native 资源。

### 许可证与署名

- **模型权重**：SenseVoiceSmall 由阿里巴巴集团 FunAudioLLM / FunASR 团队发布，适用
  [FunASR Model Open Source License Agreement v1.1 及 SenseVoiceSmall 商用说明](https://github.com/QwenAudio/SenseVoice/blob/main/MODEL_LICENSE.md)：
  允许商用、修改与分发（含 ONNX / int8 转换权重），要求注明出处与作者并保留 SenseVoiceSmall 模型名称。
- 建议署名（应用内“关于/许可证”或交付说明中保留）：

  > SenseVoiceSmall by FunAudioLLM / FunASR, Alibaba Group.
  > [Original model](https://huggingface.co/FunAudioLLM/SenseVoiceSmall) ·
  > [FunASR Model License v1.1 and SenseVoiceSmall clarification](https://github.com/QwenAudio/SenseVoice/blob/main/MODEL_LICENSE.md)

- **ONNX 转换与运行时**：由 k2-fsa/sherpa-onnx（Apache-2.0）提供转换脚本与运行时；模型文件来自上述 HuggingFace 仓库，`tokens.txt` 随转换仓库分发。

## 3. 体积说明

- 模型资源合计 239,549,806 bytes（约 228.5 MiB）。
- 当前 debug APK（含 sherpa-onnx AAR 全部四个 ABI 的 native 库 + 未压缩模型）实测约 454,848,295 bytes（约 433.8 MiB，2026-12-29 M2 验收构建）。
  其中官方 AAR 的四个 ABI native 库解压后合计约 156 MB，模型约 239 MB；计划中“约 230MB 级别”仅指模型资源体积。
  后续如需压缩安装包，可在 `build.gradle.kts` 通过 `abiFilters` 仅保留 `arm64-v8a`（真机）/`x86_64`（模拟器），本任务未做该裁剪。

## 4. 校验方法

```powershell
Get-FileHash app/libs/sherpa-onnx.aar -Algorithm SHA256
Get-FileHash app/src/main/assets/sensevoice-small-int8/model.int8.onnx -Algorithm SHA256
Get-FileHash app/src/main/assets/sensevoice-small-int8/tokens.txt -Algorithm SHA256
```

核对结果应与上表一致。
