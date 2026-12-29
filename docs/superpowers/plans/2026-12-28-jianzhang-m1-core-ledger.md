# 简账 v1 — M1 本地账本核心实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 交付可安装的 Android 基础账本 APK：手动记一笔、编辑（日期只到天）、左滑删除（统计页明细不可删）、待分类、月度首页、统计页、日期视图、账单搜索、分类管理、CSV/JSON 备份恢复、设置、自动记账占位页。

**Architecture:** 单模块（`:app`）Kotlin + Jetpack Compose + Material 3 + Room + DataStore，包名 `com.jianji.ledger`。纯函数层（domain）承载统计/趋势/搜索/日期金额逻辑；Room + Repository 承载持久化；Compose 屏幕通过 ViewModel/状态持有类连接。`MainActivity` 只有一个 Activity，`AppRoot` 用 `MainTab` 状态 + 全屏 overlay 管理页面（不引入 Navigation Compose）。

**Tech Stack:** Kotlin、AGP 9.3.1、Gradle 9.6.1、compileSdk/targetSdk 37、minSdk 29、Compose Material 3、Room（KSP）、DataStore Preferences、kotlinx.serialization JSON、JUnit4、Robolectric、Compose UI Test。

**Spec:** `docs/规划方案.md`（v4，第 1–7、10 章）、`docs/APP功能梳理.md`（v1 规划版）、`prototype/`（交互基线）。

## Global Constraints

- 包名 `com.jianji.ledger`，应用名“简账”，数据库名 `jianzhang.db`，备份 `schemaVersion = 1`。
- `compileSdk = 37`、`targetSdk = 37`、`minSdk = 29`、Java source/target 17；构建用 Gradle 9.6.1 + AGP 9.3.1（探针工程已验证）。
- Kotlin / Compose / Room / DataStore / KSP 版本在 `gradle/libs.versions.toml` 中选择与 AGP 9.3.1、compileSdk 37 兼容的当前稳定版并固定，不降级 AGP。
- 金额一律 `Int` 分；时间一律 `Long` epochMillis + 设备时区；日期选择只到天，编辑日期保留原时间部分，新记录时间部分取保存时刻。
- v1 只写 `source = MANUAL / VOICE`（M1 只产生 `MANUAL`）、`txnType = PAYMENT`、`refundedCents = 0`、`merchant = null`、`app = null`、`orderNo = null`。
- 不实现、不声明、不预留任何无障碍/通知监听/前台服务/悬浮窗代码或权限；M1 不申请任何运行时权限，Manifest 不加 `INTERNET`。
- 文案全部简体中文，照抄本计划给出的用户可见字符串；颜色/圆角取 `prototype/style.css` 的 token 与 5.1 口径。
- 不引入 Navigation Compose、Hilt、自动记账相关依赖；依赖最小化。
- 每个任务结束时运行指定测试并提交，提交信息照抄本计划。

## Review Focus

- **空备注提交**：只填金额和分类保存后，记录标题显示“未填写备注”，不应崩溃或产生空标题行；编辑时把备注清空也应保存为 `null` 并显示“未填写备注”。
- **金额输入边界**：输入 `0`、`-1`、`12.345`、`.`、`1e3`、超大数、全角数字必须判定为非法金额，不能写入错误的分值。
- **跨月/跨年日期编辑**：把 12 月 31 日的记录改到 1 月 1 日或去年日期后，首页分组、月历、占比、趋势、搜索结果必须按新日期归位，原记录的时分不变。
- **删除误触与缺口**：左滑距离不足时不得删除，滑动松手不得误触打开编辑；左滑后红色删除层必须铺满记录行圆角，静止状态不得透出红色。
- **备份异常输入**：损坏 JSON、`schemaVersion=2`、自动来源记录、`refundedCents > amountCents`、不存在的 `categoryId`、空分类名/重名/超过 8 字必须拒绝恢复且现有账本完全不变。

---

### Task 1: 工程脚手架与构建基线

**Files:**
- Create: `settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`app/src/main/AndroidManifest.xml`、`app/src/main/res/values/strings.xml`、`app/src/main/java/com/jianji/ledger/AppInfo.kt`、`app/src/main/java/com/jianji/ledger/MainActivity.kt`、`app/src/test/java/com/jianji/ledger/AppInfoTest.kt`
- Create: Gradle Wrapper（`gradlew`、`gradlew.bat`、`gradle/wrapper/*`，版本 9.6.1）

**Interfaces:**
- Consumes: 无
- Produces: 可构建的 `:app` 模块；`AppInfo.PACKAGE_NAME = "com.jianji.ledger"`、`AppInfo.APP_NAME = "简账"`、`AppInfo.DATABASE_NAME = "jianzhang.db"`、`AppInfo.BACKUP_SCHEMA_VERSION = 1`

- [ ] **Step 1: 写失败测试**

```kotlin
// app/src/test/java/com/jianji/ledger/AppInfoTest.kt
class AppInfoTest {
    @Test fun packageAndSchemaConstantsMatchSpec() {
        assertEquals("com.jianji.ledger", AppInfo.PACKAGE_NAME)
        assertEquals("简账", AppInfo.APP_NAME)
        assertEquals("jianzhang.db", AppInfo.DATABASE_NAME)
        assertEquals(1, AppInfo.BACKUP_SCHEMA_VERSION)
    }
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.AppInfoTest"`
Expected: FAIL（工程尚未创建）

- [ ] **Step 3: 创建工程文件与 `AppInfo`**

`app/build.gradle.kts` 固定：`namespace = "com.jianji.ledger"`、`applicationId = "com.jianji.ledger"`、`compileSdk = 37`、`minSdk = 29`、`targetSdk = 37`、`versionCode = 1`、`versionName = "1.0.0"`、`buildFeatures { compose = true }`、编译选项 Java 17；依赖：Compose BOM + `activity-compose` + `lifecycle-runtime-compose` + `lifecycle-viewmodel-compose` + `material3` + `material-icons-extended`、Room `runtime/ktx/compiler(ksp)`、`datastore-preferences`、`kotlinx-serialization-json`、`kotlinx-coroutines-android`；测试：JUnit4、Robolectric、`kotlinx-coroutines-test`、`androidx.test:core`，`androidTestImplementation` 使用 Compose `ui-test-junit4`，`debugImplementation` 使用 `ui-test-manifest`。Manifest 仅声明 `MainActivity`（LAUNCHER），不声明任何权限，`android:allowBackup="false"`。`strings.xml` 写 `app_name = 简账`。Gradle 9.6.1 可用本机 `C:\Users\76650\.gradle\wrapper\dists\gradle-9.6.1-bin\4ticwg1pgcbps2hj28r8so764\gradle-9.6.1\bin\gradle.bat` 执行 `wrapper --gradle-version 9.6.1` 生成；根目录 `local.properties` 写 `sdk.dir=C\:\\Users\\76650\\AppData\\Local\\Android\\Sdk`（已被 `.gitignore` 忽略）。

`AppInfo.kt`：

```kotlin
package com.jianji.ledger

object AppInfo {
    const val PACKAGE_NAME = "com.jianji.ledger"
    const val APP_NAME = "简账"
    const val DATABASE_NAME = "jianzhang.db"
    const val BACKUP_SCHEMA_VERSION = 1
}
```

`MainActivity.kt` 暂时 `setContent { Text("简账") }`（Task 6 替换为 `AppRoot`）。

- [ ] **Step 4: 运行测试与构建确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.AppInfoTest" :app:assembleDebug`
Expected: 测试 PASS，生成 `app/build/outputs/apk/debug/app-debug.apk`

- [ ] **Step 5: 提交**

```bash
git add settings.gradle.kts build.gradle.kts gradle.properties gradle gradlew gradlew.bat app/build.gradle.kts app/src/main app/src/test
git commit -m "chore: scaffold Android project for JianZhang"
```

---

### Task 2: 领域模型与日期/金额工具

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/domain/Models.kt`、`domain/DateTimeUtils.kt`、`domain/MoneyFormat.kt`
- Test: `app/src/test/java/com/jianji/ledger/domain/DateTimeUtilsTest.kt`、`MoneyFormatTest.kt`

**Interfaces:**
- Consumes: 无
- Produces:
  - `enum class ExpenseSource(val storageValue: String, val label: String)`：`MANUAL("MANUAL","手动")`、`VOICE("VOICE","语音")`、`AUTO_ACCESSIBILITY("AUTO_ACCESSIBILITY","无障碍")`、`AUTO_NOTIFICATION("AUTO_NOTIFICATION","通知")`
  - `enum class TxnType(val storageValue: String, val label: String)`：`PAYMENT("PAYMENT","消费")`、`TRANSFER`、`GROUP_AA`、`RED_PACKET`
  - `enum class ThemeSetting { LIGHT, DARK, SYSTEM }`；`enum class ThemePreset(val storageValue: String) { INDIGO("indigo"), VIOLET("violet"), CORAL("coral"), GOLD("gold") }`
  - `data class Category(val id: Long, val builtinKey: String?, val name: String, val colorHex: String, val sortOrder: Int, val createdAt: Long)`
  - `data class Expense(val id: Long, val amountCents: Int, val refundedCents: Int = 0, val merchant: String? = null, val categoryId: Long?, val occurredAt: Long, val note: String?, val source: ExpenseSource, val txnType: TxnType = TxnType.PAYMENT, val app: String? = null, val orderNo: String? = null, val createdAt: Long)`
  - `data class AppSettings(val themeSetting: ThemeSetting = ThemeSetting.LIGHT, val themePreset: ThemePreset = ThemePreset.INDIGO, val commonCategoryCount: Int = 6, val commonNotes: List<String> = emptyList(), val searchEnabled: Boolean = true, val directVoiceSave: Boolean = false, val autoCheckUpdate: Boolean = true, val onboardingCompleted: Boolean = false)`
  - `object MoneyFormat { fun parseYuanToCents(raw: String): Int?; fun formatCents(cents: Int): String; fun formatYuan(cents: Int): String }`
  - `object DateTimeUtils { fun newRecordOccurredAt(selectedDate: LocalDate, now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): Long; fun replaceDateKeepingTime(occurredAt: Long, newDate: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long; fun localDateOf(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate; fun yearMonthOf(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): YearMonth; fun datePickerMillisToLocalDate(millis: Long): LocalDate; fun localDateToDatePickerMillis(date: LocalDate): Long }`

- [ ] **Step 1: 写失败测试**

```kotlin
// MoneyFormatTest.kt
@Test fun parsesValidYuanAmounts() {
    assertEquals(2500, MoneyFormat.parseYuanToCents("25"))
    assertEquals(2550, MoneyFormat.parseYuanToCents("25.5"))
    assertEquals(3250, MoneyFormat.parseYuanToCents(" ￥32.50 "))
    assertEquals(120000, MoneyFormat.parseYuanToCents("1,200"))
}
@Test fun rejectsInvalidAmounts() {
    listOf("", "0", "-1", "12.345", ".", "1e3", "abc", "99999999999").forEach {
        assertNull("应拒绝: $it", MoneyFormat.parseYuanToCents(it))
    }
}
@Test fun formatsWithGroupingAndTwoDecimals() {
    assertEquals("1,234.56", MoneyFormat.formatCents(123456))
    assertEquals("¥1,234.56", MoneyFormat.formatYuan(123456))
}

// DateTimeUtilsTest.kt
private val zone = ZoneId.of("Asia/Shanghai")
@Test fun newRecordUsesSelectedDateAndCurrentClock() {
    val now = Instant.parse("2026-12-25T08:34:00Z") // 北京时间 16:34
    val t = DateTimeUtils.newRecordOccurredAt(LocalDate.of(2026, 11, 28), now, zone)
    assertEquals(LocalDate.of(2026, 11, 28), DateTimeUtils.localDateOf(t, zone))
    assertEquals(LocalTime.of(16, 34), Instant.ofEpochMilli(t).atZone(zone).toLocalTime())
}
@Test fun editingDateKeepsOriginalTime() {
    val original = LocalDateTime.of(2026, 12, 25, 8, 12).atZone(zone).toInstant().toEpochMilli()
    val updated = DateTimeUtils.replaceDateKeepingTime(original, LocalDate.of(2027, 1, 3), zone)
    assertEquals(LocalDateTime.of(2027, 1, 3, 8, 12), Instant.ofEpochMilli(updated).atZone(zone).toLocalDateTime())
}
@Test fun datePickerMillisRoundTripsUtcDate() {
    val d = LocalDate.of(2026, 12, 25)
    assertEquals(d, DateTimeUtils.datePickerMillisToLocalDate(DateTimeUtils.localDateToDatePickerMillis(d)))
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.domain.*"`
Expected: FAIL（类不存在/编译失败）

- [ ] **Step 3: 实现模型与工具**

`parseYuanToCents`：trim → 去掉 `¥/￥/逗号/空格` → 正则 `^\d+(\.\d{1,2})?$` → `BigDecimal` 转分（`movePointRight(2).intValueExact()`）并校验 `> 0` 且不超过 `Int.MAX_VALUE`，非法返回 null。`formatCents` 用 `DecimalFormat("#,##0.00")` + `Locale.US`。`DateTimeUtils` 用 `java.time` 上述签名实现；`datePickerMillis*` 固定按 UTC 日期转换（Material3 DatePicker 的约定）。所有时间函数显式接收 `zone: ZoneId = ZoneId.systemDefault()`。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.domain.*"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/domain app/src/test/java/com/jianji/ledger/domain
git commit -m "feat: add domain models, money and date utilities"
```

---

### Task 3: 统计、趋势与搜索纯函数

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/domain/StatsCalculator.kt`、`domain/ExpenseSearch.kt`
- Test: `app/src/test/java/com/jianji/ledger/domain/StatsCalculatorTest.kt`、`ExpenseSearchTest.kt`

**Interfaces:**
- Consumes: Task 2 的 `Expense`、`Category`
- Produces:
  - `data class CategorySpend(val categoryId: Long?, val name: String, val colorHex: String, val amountCents: Int, val count: Int)`
  - `data class MonthSummary(val totalCents: Int, val pendingCents: Int, val pendingCount: Int, val spends: List<CategorySpend>)`
  - `enum class TrendPeriod { WEEK, MONTH, YEAR }`；`data class TrendPoint(val label: String, val name: String, val amountCents: Int)`；`data class TrendSeries(val period: TrendPeriod, val subtitle: String, val points: List<TrendPoint>)`
  - `fun summarizeMonth(expenses: List<Expense>, categories: List<Category>): MonthSummary`（调用方传入已按月过滤的记录；净额 `max(0, amountCents - refundedCents)`；待分类用 `categoryId=null`、名称“待分类”、颜色 `#F97316`；`spends` 按金额降序、同额按名称排序，只含净额 > 0 项）
  - `fun trendSeries(period: TrendPeriod, today: LocalDate, viewedMonth: YearMonth, expenses: List<Expense>, zone: ZoneId = ZoneId.systemDefault()): TrendSeries`
  - `fun searchExpenses(expenses: List<Expense>, categories: List<Category>, rawQuery: String, zone: ZoneId = ZoneId.systemDefault()): List<Expense>`

- [ ] **Step 1: 写失败测试**

```kotlin
// StatsCalculatorTest.kt（fixture: zone=Asia/Shanghai, 2026-12）
@Test fun monthSummaryIncludesPendingAndSortsByAmountDesc() {
    val s = summarizeMonth(listOf(exp(1, 2500, foodId, "2026-12-02T10:00+08:00"), exp(2, 1000, null, "2026-12-03T10:00+08:00"), exp(3, 500, foodId, "2026-12-04T10:00+08:00")), cats)
    assertEquals(4000, s.totalCents)
    assertEquals(1000, s.pendingCents); assertEquals(1, s.pendingCount)
    assertEquals(listOf("餐饮" to 3000, "待分类" to 1000), s.spends.map { it.name to it.amountCents })
    assertEquals("#F97316", s.spends.first { it.categoryId == null }.colorHex)
}
@Test fun weekTrendHas8NaturalWeeksEndingThisWeek() {
    val series = trendSeries(TrendPeriod.WEEK, LocalDate.of(2026, 12, 25), YearMonth.of(2026, 12), listOf(exp(1, 700, foodId, "2026-12-24T10:00+08:00"), exp(2, 400, foodId, "2026-12-20T10:00+08:00")), zone)
    assertEquals(8, series.points.size)
    assertEquals("11/2", series.points.first().label)
    assertEquals("12/21", series.points.last().label)
    assertEquals(700, series.points.last().amountCents)
    assertEquals(400, series.points[6].amountCents)
}
@Test fun monthTrendEndsAtViewedMonthAndYearTrendUsesCurrentYear() {
    val m = trendSeries(TrendPeriod.MONTH, LocalDate.of(2026, 12, 25), YearMonth.of(2026, 3), emptyList(), zone)
    assertEquals(listOf("10月", "11月", "12月", "1月", "2月", "3月"), m.points.map { it.label })
    val y = trendSeries(TrendPeriod.YEAR, LocalDate.of(2026, 3, 1), YearMonth.of(2025, 1), emptyList(), zone)
    assertEquals(listOf("2024", "2025", "2026"), y.points.map { it.label })
}

// ExpenseSearchTest.kt
@Test fun searchesAllSupportedFields() {
    val list = listOf(exp(1, 20000, null, "2026-12-24T12:00+08:00", note = "房东张 房租", source = VOICE), exp(2, 1990, foodId, "2026-12-25T08:12+08:00", note = "瑞幸咖啡"))
    assertEquals(listOf(1L), searchExpenses(list, cats, "房东张", zone).map { it.id })
    assertEquals(listOf(1L), searchExpenses(list, cats, "待分类", zone).map { it.id })
    assertEquals(listOf(1L), searchExpenses(list, cats, "200", zone).map { it.id })
    assertEquals(listOf(1L), searchExpenses(list, cats, "12月24日", zone).map { it.id })
    assertEquals(listOf(1L), searchExpenses(list, cats, "语音", zone).map { it.id })
    assertEquals(listOf(2L), searchExpenses(list, cats, "餐饮", zone).map { it.id })
    assertEquals(emptyList<Long>(), searchExpenses(list, cats, "不存在", zone).map { it.id })
    assertEquals(emptyList<Long>(), searchExpenses(list, cats, "   ", zone).map { it.id })
}
@Test fun resultsAreNewestFirst() {
    val list = listOf(exp(1, 100, foodId, "2026-12-01T10:00+08:00", note = "a"), exp(2, 100, foodId, "2026-12-05T10:00+08:00", note = "a"))
    assertEquals(listOf(2L, 1L), searchExpenses(list, cats, "a", zone).map { it.id })
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.domain.*"`
Expected: FAIL（StatsCalculator / ExpenseSearch 不存在）

- [ ] **Step 3: 实现纯函数**

趋势规则：`WEEK` 以 `today` 所在周的周一为最后一周起点，向前 8 个自然周，`label = "M/d"`、`name = "M月d日当周"`、`subtitle = "最近 8 周"`；`MONTH` 以 `viewedMonth` 为最后一个月向前 6 个自然月，`label = "M月"`、`name = "yyyy年M月"`、`subtitle = "最近 6 个月"`；`YEAR` 固定 `today.year-2..today.year`，`label/name = "yyyy"`/`"yyyy年"`，`subtitle = "最近 3 年"`。聚合按 `occurredAt` 转本地日期/月份/年份，净额 `max(0, amountCents - refundedCents)`。搜索：trim 后为空返回空；数值查询去掉 `¥￥元,，空格` 后匹配 `formatCents(net)` 或 `formatCents(amountCents)` 的子串；非数值查询小写后匹配 `note`、分类名（待分类时匹配“待分类”）、来源 `label`、`yyyy-MM-dd` 与 `M月d日`；结果按 `occurredAt` 降序、同时间按 `id` 降序。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.domain.*"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/domain/StatsCalculator.kt app/src/main/java/com/jianji/ledger/domain/ExpenseSearch.kt app/src/test/java/com/jianji/ledger/domain/StatsCalculatorTest.kt app/src/test/java/com/jianji/ledger/domain/ExpenseSearchTest.kt
git commit -m "feat: add month summary, trend and search calculators"
```

---

### Task 4: Room 数据库、实体与内置分类

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/data/local/CategoryEntity.kt`、`ExpenseEntity.kt`、`CategoryRuleEntity.kt`、`CaptureLogEntity.kt`、`CategoryDao.kt`、`ExpenseDao.kt`、`CategoryRuleDao.kt`、`AppDatabase.kt`、`data/BuiltinCategories.kt`
- Test: `app/src/test/java/com/jianji/ledger/data/local/AppDatabaseTest.kt`

**Interfaces:**
- Consumes: Task 2 领域模型
- Produces:
  - 实体列名与《规划方案》4.3 一致：`categories(id, builtinKey, name, color, sortOrder, createdAt)`、`expenses(id, amountCents, refundedCents, merchant, categoryId, occurredAt, note, source, txnType, app, orderNo, createdAt)`、`category_rules(...)`、`capture_logs(...)`（后两张空表预留）
  - `@Database(entities = [CategoryEntity::class, ExpenseEntity::class, CategoryRuleEntity::class, CaptureLogEntity::class], version = 1, exportSchema = true) abstract class AppDatabase : RoomDatabase()`：`abstract fun categoryDao(): CategoryDao`、`abstract fun expenseDao(): ExpenseDao`、`abstract fun categoryRuleDao(): CategoryRuleDao`；`companion object { fun create(context: Context): AppDatabase }`
  - `CategoryDao.observeAll(): Flow<List<CategoryEntity>>`、`getAll()`、`getById(id)`、`getByBuiltinKey(key)`、`insert(entity): Long`、`update(entity)`、`delete(entity)`、`updateSortOrder(id, sortOrder)`、`deleteById(id)`
  - `ExpenseDao.observeAll(): Flow<List<ExpenseEntity>>`、`getById(id)`、`insert(entity): Long`、`update(entity)`、`deleteById(id)`、`assignCategory(id, categoryId)`、`moveCategory(oldId, newId)`、`deleteAll()`
  - `CategoryRuleDao.deleteByCategory(categoryId)`、`deleteAll()`；`BuiltinCategories.ALL` 为 9 个内置分类（键顺序：food, transport, shopping, daily, housing, entertainment, medical, social, other；名称：餐饮、交通、购物、日用、居住、娱乐、医疗、人情、其他；颜色依次 `#FF8A4C,#3B9EF6,#A78BFA,#2BC7D6,#6774FF,#F472B6,#F43F5E,#F4B63F,#94A3B8`）

- [ ] **Step 1: 写失败测试**

```kotlin
// AppDatabaseTest.kt（Robolectric @RunWith(RobolectricTestRunner::class)）
@Test fun seedsNineBuiltinCategoriesInOrder() = runTest {
    val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    val cats = db.categoryDao().getAll()
    assertEquals(listOf("餐饮","交通","购物","日用","居住","娱乐","医疗","人情","其他"), cats.map { it.name })
    assertEquals(listOf("food","transport","shopping","daily","housing","entertainment","medical","social","other"), cats.map { it.builtinKey })
    assertEquals("#6774FF", cats.first { it.builtinKey == "housing" }.color)
    db.close()
}
@Test fun createsReservedEmptyTablesAndUniqueOrderNoIndex() = runTest {
    val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
    val tableNames = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type='table'").use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList() }
    assertTrue(tableNames.containsAll(listOf("category_rules", "capture_logs")))
    assertEquals(0, db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM category_rules").use { it.moveToFirst(); it.getInt(0) })
    val first = db.categoryDao().getByBuiltinKey("food")!!
    assertEquals(1L, db.expenseDao().insert(ExpenseEntity(amountCents = 100, refundedCents = 0, merchant = null, categoryId = first.id, occurredAt = 1L, note = null, source = "MANUAL", txnType = "PAYMENT", app = null, orderNo = null, createdAt = 1L)))
    assertEquals(2L, db.expenseDao().insert(ExpenseEntity(amountCents = 200, refundedCents = 0, merchant = null, categoryId = first.id, occurredAt = 2L, note = null, source = "MANUAL", txnType = "PAYMENT", app = null, orderNo = null, createdAt = 2L)))
    db.close()
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.data.local.AppDatabaseTest"`
Expected: FAIL（类和表不存在）

- [ ] **Step 3: 实现实体、DAO 与数据库**

- `CategoryEntity` 表名 `categories`，唯一索引 `builtinKey`（SQLite 允许 NULL 重复）与 `name`；`ExpenseEntity` 表名 `expenses`，外键 `categoryId → categories.id` `ON DELETE SET NULL`，索引 `occurredAt`、`categoryId`、`orderNo(unique=true)`（v1 `orderNo` 恒为 NULL，SQLite 唯一索引允许多个 NULL，等价于规划中的“非空单号唯一”）；`CategoryRuleEntity` 表名 `category_rules` 唯一索引 `(matchType, matchKey)`；`CaptureLogEntity` 表名 `capture_logs` 列名按规划 4.3。
- `AppDatabase.create(context)` 用 `Room.databaseBuilder(context, AppDatabase::class.java, AppInfo.DATABASE_NAME).addCallback(...)`；在 `Callback.onCreate(db: SupportSQLiteDatabase)` 中用参数化 SQL 插入 `BuiltinCategories.ALL`（每项 `builtinKey,name,color,sortOrder,createdAt`，`createdAt = System.currentTimeMillis()`）。测试用 `inMemoryDatabaseBuilder` 时不依赖 `create()`，但 `DatabaseCallback` 的 seed 逻辑应抽成 `BuiltinCategories.seed(db: SupportSQLiteDatabase)` 供两者复用；测试里 `inMemoryDatabaseBuilder(...).addCallback(AppDatabase.seedCallback()).build()`。`exportSchema = true` 并按 Room Gradle 插件/`ksp` 参数输出到 `app/schemas/`，提交 schema JSON。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.data.local.AppDatabaseTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/data app/src/test/java/com/jianji/ledger/data/local app/schemas
git commit -m "feat: add Room schema with builtin categories and reserved tables"
```

---

### Task 5: 仓库层（分类、记录、偏好与常用备注）

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/data/CategoryRules.kt`、`CategoryRepository.kt`、`ExpenseRepository.kt`、`CommonNotes.kt`、`SettingsRepository.kt`、`RestorableSettingsStore.kt`
- Test: `app/src/test/java/com/jianji/ledger/data/CategoryRepositoryTest.kt`、`ExpenseRepositoryTest.kt`、`SettingsRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 4 的 DAO/实体、Task 2 的领域模型、`AppSettings`、`DateTimeUtils`
- Produces:
  - `interface RestorableSettingsStore { suspend fun currentSettings(): AppSettings; suspend fun replaceSettingsForRestore(settings: AppSettings) }`（`SettingsRepository` 实现；Task 12 备份恢复使用）
  - `sealed interface CategoryOpResult { data class Success(val id: Long? = null) : CategoryOpResult; data class Error(val message: String) : CategoryOpResult }`
  - `object CategoryRules { const val MAX_NAME_LENGTH = 8; const val RESERVED_PENDING_NAME = "待分类"; val CUSTOM_COLORS = listOf("#FF8A4C","#3B9EF6","#A78BFA","#2BC7D6","#F472B6","#F43F5E","#F4B63F","#94A3B8","#8B5CF6"); fun validateName(rawName: String, existing: List<Category>, excludeId: Long? = null): String?; fun moveItem(list: List<Long>, from: Int, to: Int): List<Long> }`
  - `class CategoryRepository(db: AppDatabase)`：`observeAll(): Flow<List<Category>>`、`suspend fun createCustom(name: String, colorHex: String): CategoryOpResult`、`suspend fun rename(id: Long, newName: String): CategoryOpResult`、`suspend fun deleteCustom(id: Long): CategoryOpResult`、`suspend fun reorder(orderedIds: List<Long>)`
  - `class ExpenseRepository(db: AppDatabase)`：`observeAll(): Flow<List<Expense>>`、`suspend fun getById(id: Long): Expense?`、`suspend fun addManual(amountCents: Int, categoryId: Long, occurredAt: Long, note: String?): Long`、`suspend fun addVoice(amountCents: Int, categoryId: Long?, occurredAt: Long, note: String?): Long`、`suspend fun update(id: Long, amountCents: Int, categoryId: Long, occurredAt: Long, note: String?)`、`suspend fun assignCategory(id: Long, categoryId: Long)`、`suspend fun delete(id: Long)`
  - `object CommonNotes { const val MAX = 10; fun add(notes: List<String>, rawText: String): List<String>; fun removeAt(notes: List<String>, index: Int): List<String> }`
  - `class SettingsRepository(dataStore: DataStore<Preferences>)`：`val settings: Flow<AppSettings>`、`suspend fun setThemeSetting(v: ThemeSetting)`、`setThemePreset(v: ThemePreset)`、`setCommonCategoryCount(n: Int)`、`setSearchEnabled(v: Boolean)`、`setDirectVoiceSave(v: Boolean)`、`setAutoCheckUpdate(v: Boolean)`、`setOnboardingCompleted(v: Boolean)`、`rememberCommonNote(text: String)`、`deleteCommonNote(index: Int)`、`suspend fun replaceSettingsForRestore(settings: AppSettings)`；`companion object { fun create(context: Context): SettingsRepository; val PREFERENCES_NAME = "settings" }`

- [ ] **Step 1: 写失败测试**

```kotlin
// CategoryRepositoryTest.kt（Robolectric + in-memory Room）
@Test fun validateNameMessagesMatchSpec() {
    val existing = listOf(Category(1, "food", "餐饮", "#FF8A4C", 0, 1))
    assertEquals("请输入分类名称", CategoryRules.validateName("  ", existing))
    assertEquals("分类名称最多 8 个字", CategoryRules.validateName("一二三四五六七八九", existing))
    assertEquals("“待分类”是系统项，不能用作分类名", CategoryRules.validateName("待分类", existing))
    assertEquals("已有同名分类「餐饮」", CategoryRules.validateName("餐饮", existing))
    assertNull(CategoryRules.validateName(" 餐饮 ", existing, excludeId = 1))
}
@Test fun renameBuiltinKeepsBuiltinKeyAndDeleteCustomMigratesToOther() = runTest {
    val repo = CategoryRepository(db)
    assertEquals(CategoryOpResult.Success(), repo.rename(foodId, "吃饭"))
    assertEquals("吃饭", repo.observeAll().first().first { it.builtinKey == "food" }.name)
    val customId = (repo.createCustom("咖啡", "#8B5CF6") as CategoryOpResult.Success).id!!
    val e = ExpenseRepository(db).addManual(1200, customId, 1_700_000_000_000, "拿铁")
    assertEquals(CategoryOpResult.Success(), repo.deleteCustom(customId))
    assertEquals(otherId, ExpenseRepository(db).getById(e)!!.categoryId)
    assertTrue(repo.observeAll().first().none { it.id == customId })
}
@Test fun createCustomPlacesNewCategoryFirst() = runTest {
    val repo = CategoryRepository(db)
    val id = (repo.createCustom("咖啡", "#8B5CF6") as CategoryOpResult.Success).id!!
    assertEquals(id, repo.observeAll().first().first().id)
    assertEquals(listOf(3L, 2L, 1L), CategoryRules.moveItem(listOf(1L, 2L, 3L), 2, 0))
}

// ExpenseRepositoryTest.kt
@Test fun addManualRejectsNonPositiveAndAddVoiceAllowsPending() = runTest {
    val repo = ExpenseRepository(db)
    assertFailsWith<IllegalArgumentException> { repo.addManual(0, foodId, 1_000, null) }
    val id = repo.addVoice(2500, null, 1_000, "  午饭 25  ")
    val saved = repo.getById(id)!!
    assertEquals(null, saved.categoryId); assertEquals("午饭 25", saved.note); assertEquals(ExpenseSource.VOICE, saved.source)
    assertNull(repo.getById(repo.addManual(100, foodId, 1_000, "   "))!!.note)
}
@Test fun updateAndAssignCategoryAndDeleteWork() = runTest {
    val repo = ExpenseRepository(db)
    val id = repo.addManual(100, foodId, 1_000, null)
    repo.update(id, 250, otherId, 2_000, "改")
    repo.assignCategory(id, foodId)
    assertEquals(listOf(250, foodId, 2_000L, "改"), repo.getById(id)!!.let { listOf(it.amountCents, it.categoryId, it.occurredAt, it.note) })
    repo.delete(id); assertNull(repo.getById(id))
}

// SettingsRepositoryTest.kt
@Test fun defaultsAndCommonNotesLimit() = runTest {
    val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { tmpFile }))
    val s = repo.settings.first()
    assertEquals(AppSettings(), s)
    (1..12).forEach { repo.rememberCommonNote("备注$it") }
    repo.rememberCommonNote("备注12")
    val notes = repo.settings.first().commonNotes
    assertEquals(10, notes.size); assertEquals("备注12", notes.first()); assertEquals("备注3", notes.last())
    assertEquals(listOf("b", "c"), CommonNotes.removeAt(listOf("a", "b", "c"), 0))
}
@Test fun settingsPersistValues() = runTest {
    val repo = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { tmpFile }))
    repo.setThemePreset(ThemePreset.CORAL); repo.setCommonCategoryCount(9); repo.setSearchEnabled(false); repo.setDirectVoiceSave(true); repo.setAutoCheckUpdate(false)
    val s = repo.settings.first()
    assertEquals(ThemePreset.CORAL, s.themePreset); assertEquals(9, s.commonCategoryCount); assertFalse(s.searchEnabled); assertTrue(s.directVoiceSave); assertFalse(s.autoCheckUpdate)
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.data.*"`
Expected: FAIL

- [ ] **Step 3: 实现仓库层**

- `CategoryRepository`：`createCustom` 校验名称（`CategoryRules.validateName`，错误返回 `Error(message)`）与颜色 ∈ `CUSTOM_COLORS`；新分类 `sortOrder = (minOfOrNull { it.sortOrder } ?: 0) - 1` 使其排最前，`builtinKey = null`。`rename` 校验后保留 `builtinKey/color/sortOrder`。`deleteCustom` 只允许 `builtinKey == null` 且非“其他”；在 `db.withTransaction` 中取 `other = getByBuiltinKey("other")`，`expenseDao.moveCategory(id, other.id)`、`categoryRuleDao.deleteByCategory(id)`、`categoryDao.deleteById(id)`；内置分类返回 `Error("内置分类不可删除")`。`reorder(orderedIds)` 只接受与当前分类 id 集合完全一致且不重复的列表，事务内按索引写 `sortOrder = index`。
- `ExpenseRepository`：实体映射扩展；`addManual` 要求 `amountCents > 0`、`categoryId` 存在（否则 `IllegalArgumentException`），`source = MANUAL`、`txnType = PAYMENT`、`refundedCents = 0`、`merchant = null`、`app = null`、`orderNo = null`；`addVoice` 允许 `categoryId = null`、`source = VOICE`；`note` 经 `trim().takeIf { it.isNotEmpty() }` 归一；`update` 只改 `amountCents/categoryId/occurredAt/note`，不改 source/txnType 等；`createdAt = System.currentTimeMillis()`。
- `SettingsRepository`：DataStore 键 `theme_setting`（`name()` 小写）、`theme_preset`、`common_category_count`、`common_notes`（JSON 数组字符串）、`search_enabled`、`direct_voice_save`、`auto_check_update`、`onboarding_completed`；默认值取 `AppSettings()`；`setCommonCategoryCount` 要求 `3..99`，否则 `require` 抛错；`replaceSettingsForRestore` 用一次 `edit` 写全部键（`commonNotes` 上限 10）。`SettingsRepository` 实现 `RestorableSettingsStore`（`data/RestorableSettingsStore.kt`，本任务创建）。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.data.*"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/data app/src/test/java/com/jianji/ledger/data
git commit -m "feat: add repositories for categories, expenses and settings"
```

---

### Task 6: 应用容器、主题、导航壳与自动记账占位页

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/JianZhangApp.kt`、`AppContainer.kt`、`ui/theme/Theme.kt`、`ui/AppBottomBar.kt`、`ui/AppRoot.kt`、`ui/auto/AutoPlaceholderScreen.kt`
- Modify: `app/src/main/AndroidManifest.xml`（`android:name=".JianZhangApp"`）、`MainActivity.kt`
- Test: `app/src/test/java/com/jianji/ledger/ui/theme/ThemeTokensTest.kt`、`app/src/androidTest/java/com/jianji/ledger/ui/AppShellTest.kt`

**Interfaces:**
- Consumes: Task 1–5
- Produces:
  - `class JianZhangApp : Application { lateinit var container: AppContainer }`；`class AppContainer(context: Context)`：`val database: AppDatabase`、`val settingsRepository: SettingsRepository`、`val categoryRepository: CategoryRepository`、`val expenseRepository: ExpenseRepository`
  - `enum class MainTab { HOME, AUTO, STATS, SETTINGS }`；`sealed interface AppOverlay { data object Search : AppOverlay; data class DateView(val month: YearMonth) : AppOverlay }`
  - `@Composable fun AppRoot(container: AppContainer)`；`@Composable fun AppBottomBar(selected: MainTab, onSelect: (MainTab) -> Unit, onAdd: () -> Unit)`
  - `@Composable fun AutoPlaceholderScreen(onAdd: () -> Unit)`
  - `object ThemeTokens { val presets: Map<ThemePreset, PresetColors>; val presetPrimaryHex: Map<ThemePreset, String>; fun primaryHex(preset: ThemePreset): String }`，四套主色依次 `#6774FF / #7C5CFF / #F0644B / #D9B767`
  - `@Composable fun JianZhangTheme(settings: AppSettings, content: @Composable () -> Unit)`

- [ ] **Step 1: 写失败测试**

```kotlin
// ThemeTokensTest.kt
@Test fun presetsUseSpecColors() {
    assertEquals("#6774FF", ThemeTokens.primaryHex(ThemePreset.INDIGO))
    assertEquals("#7C5CFF", ThemeTokens.primaryHex(ThemePreset.VIOLET))
    assertEquals("#F0644B", ThemeTokens.primaryHex(ThemePreset.CORAL))
    assertEquals("#D9B767", ThemeTokens.primaryHex(ThemePreset.GOLD))
}

// app/src/androidTest/java/com/jianji/ledger/ui/AppShellTest.kt
@get:Rule val composeRule = createComposeRule()
@Test fun bottomBarShowsFiveSlotsAndAutoPlaceholderExplainsScope() {
    var selected: MainTab? = null; var added = false
    composeRule.setContent { AppBottomBar(selected = MainTab.HOME, onSelect = { selected = it }, onAdd = { added = true }) }
    composeRule.onNodeWithText("月度").assertExists(); composeRule.onNodeWithText("自动记账").assertExists()
    composeRule.onNodeWithText("统计").assertExists(); composeRule.onNodeWithText("设置").assertExists()
    composeRule.onNodeWithContentDescription("记一笔").performClick(); assertTrue(added)
    composeRule.onNodeWithText("统计").performClick(); assertEquals(MainTab.STATS, selected)
}
@Test fun autoPlaceholderShowsNotOpenYetCopy() {
    composeRule.setContent { AutoPlaceholderScreen(onAdd = {}) }
    composeRule.onNodeWithText("自动记账将在后续版本开放").assertExists()
    composeRule.onNodeWithText("暂未开放").assertExists()
    composeRule.onNodeWithText("只做手动记一笔与离线语音记一笔", substring = true).assertExists()
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.theme.ThemeTokensTest"`（编译失败）；有模拟器时再运行 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.AppShellTest"`
Expected: FAIL

- [ ] **Step 3: 实现容器、主题与壳**

- `AppContainer` 持有单例 `AppDatabase.create(context)`、`SettingsRepository.create(context)`、`CategoryRepository`、`ExpenseRepository`；`JianZhangApp.onCreate` 初始化；`AppContainer` 可在测试中替换（`internal constructor` 或传依赖）。
- `Theme.kt`：`JianZhangTheme` 从 `settings.themeSetting/themePreset` 决定 `darkTheme`（`SYSTEM` 用 `isSystemInDarkTheme()`），按 4 预设 × 深/浅生成 `lightColorScheme/darkColorScheme`（主色取 `ThemeTokens.primaryHex`，背景/卡片/文字用 `prototype/style.css` 的 `--bg/--surface/--ink/--primary` 值）；CompositionLocal `LocalAppSettings` 可省，直接主题即可。
- `AppBottomBar`：`Row(Modifier.fillMaxWidth().height(64.dp))` 5 等宽槽位：月度（`Icons.Outlined.GridView`）、自动记账（`Icons.Outlined.Bolt`）、居中 `FilledIconButton` 44.dp（contentDescription `"记一笔"`，`Icons.Default.Add`，上浮 12.dp）、统计（`Icons.Outlined.BarChart`）、设置（`Icons.Outlined.Tune`）；选中项用 `primary` 高亮胶囊背景，未选 `onSurfaceVariant`。
- `AppRoot`：`val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())`；`JianZhangTheme(settings)` 内 `Scaffold(bottomBar = { if (overlay == null) AppBottomBar(...) })`；`when (tab)`：`AUTO -> AutoPlaceholderScreen(onAdd = { openAddSheet() })`，其余暂显示居中文本“月度/统计/设置”（后续任务替换）；`overlay` 为 `Search`/`DateView` 时全屏显示占位并在后续任务替换，`BackHandler` 关闭 overlay；`openAddSheet` 在 M1 Task 8 接入。
- `AutoPlaceholderScreen` 文案严格按原型占位页：标题“自动记账”、副标题“后续版本提供”、状态“暂未开放”、主标题“自动记账将在后续版本开放”、正文“当前版本只做手动记一笔与离线语音记一笔：不读取微信、支付宝或其他应用的页面与通知，也不需要无障碍、通知使用权等权限。账本、分类、统计、搜索、备份与更新均可正常使用。”、按钮“记一笔”；下方“当前版本支持”三条列表（手动记一笔 / 离线语音记一笔 / 月度首页、统计、账单搜索、分类管理、CSV / JSON 备份恢复）。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.theme.ThemeTokensTest" :app:assembleDebug`
Expected: PASS / 构建成功；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.AppShellTest"` PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/JianZhangApp.kt app/src/main/java/com/jianji/ledger/AppContainer.kt app/src/main/java/com/jianji/ledger/MainActivity.kt app/src/main/java/com/jianji/ledger/ui app/src/main/AndroidManifest.xml app/src/test/java/com/jianji/ledger/ui app/src/androidTest
git commit -m "feat: add app container, theme, navigation shell and auto-booking placeholder"
```

---

### Task 7: 左滑删除组件与月度首页

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/components/SwipeDeleteContainer.kt`、`RecordRow.kt`、`ui/home/HomeViewData.kt`、`HomeViewModel.kt`、`HomeScreen.kt`
- Modify: `AppRoot.kt`（`MainTab.HOME` 渲染 `HomeScreen`，接入 onSearch/onAdd/onOpenStats/onEdit/onPickPending）
- Test: `app/src/test/java/com/jianji/ledger/ui/home/HomeViewDataTest.kt`、`app/src/androidTest/java/com/jianji/ledger/ui/SwipeDeleteContainerTest.kt`

**Interfaces:**
- Consumes: Task 2/3/5 模型与仓库
- Produces:
  - `data class ExpenseView(val expense: Expense, val categoryName: String, val categoryColorHex: String, val title: String)`（`title = expense.note ?: "未填写备注"`；待分类名称“待分类”、颜色 `#F97316`）
  - `data class ExpenseDayGroup(val date: LocalDate, val subtotalCents: Int, val items: List<ExpenseView>)`
  - `sealed interface HomeFilter { data object All : HomeFilter; data object Pending : HomeFilter; data class Category(val categoryId: Long) : HomeFilter }`
  - `data class HomeViewData(val month: YearMonth, val summary: MonthSummary, val pending: List<Expense>, val groups: List<ExpenseDayGroup>, val totalCount: Int, val filter: HomeFilter)`
  - `fun buildHomeViewData(expenses: List<Expense>, categories: List<Category>, month: YearMonth, filter: HomeFilter = HomeFilter.All, zone: ZoneId = ZoneId.systemDefault()): HomeViewData`（`summary` 始终按整月统计；`filter` 只过滤 `groups`：`All` 不过滤、`Pending` 仅待分类、`Category(id)` 仅该分类；`groups` 按日期倒序，天小计为净额；`pending` 为整月待分类记录按时间倒序）
  - `fun monthBounds(expenses: List<Expense>, today: YearMonth, zone: ZoneId = ZoneId.systemDefault()): ClosedRange<YearMonth>`（上限 `today`，下限为最早记录月份与 `today` 的较小值；无记录时为 `today..today`）
  - `@Composable fun SwipeDeleteContainer(enabled: Boolean = true, onDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit)`：`enabled=false` 时直接渲染 content 且不存在删除节点；`enabled=true` 时静止状态不显示删除按钮，左滑位移最多 76.dp，滑开露出红色 `Row` + `Icon(Delete)` + 文本“删除”（`contentDescription = "删除"`），点击触发 `onDelete`，滑开后再点内容区只收起
  - `@Composable fun RecordRow(view: ExpenseView, swipeDeleteEnabled: Boolean, onClick: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier, showDate: Boolean = false)`（`showDate=true` 时在“分类名 · HH:mm”后追加 ` · M月d日`）
  - `class HomeViewModel(expenseRepository: ExpenseRepository, categoryRepository: CategoryRepository, settingsRepository: SettingsRepository, zone: ZoneId = ZoneId.systemDefault())`：`val uiState: StateFlow<HomeViewData?>`、`fun previousMonth()`、`fun nextMonth()`、`fun setFilter(filter: HomeFilter)`、`fun deleteExpense(id: Long)`；`@Composable fun HomeScreen(viewModel: HomeViewModel, searchEnabled: Boolean, onSearch: () -> Unit, onAdd: () -> Unit, onOpenStats: () -> Unit, onEdit: (Long) -> Unit, onPickPending: () -> Unit, onClearFilter: () -> Unit = { viewModel.setFilter(HomeFilter.All) })`

- [ ] **Step 1: 写失败测试**

```kotlin
// HomeViewDataTest.kt（Asia/Shanghai，2026-12）
@Test fun groupsByDayNewestFirstAndKeepsWholeMonthSummaryWhenFiltering() {
    val data = buildHomeViewData(listOf(exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"), exp(2, 500, transportId, "2026-12-24T09:00+08:00", null), exp(3, 1000, null, "2026-12-24T12:00+08:00", "红包")), cats, YearMonth.of(2026, 12), HomeFilter.All, zone)
    assertEquals(listOf("2026-12-25", "2026-12-24"), data.groups.map { it.date.toString() })
    assertEquals(3500, data.summary.totalCents); assertEquals(1, data.pending.size); assertEquals(3, data.totalCount)
    assertEquals("未填写备注", data.groups[1].items.first { it.expense.id == 2L }.title)
    val filtered = buildHomeViewData(listOf(exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"), exp(3, 1000, null, "2026-12-24T12:00+08:00", "红包")), cats, YearMonth.of(2026, 12), HomeFilter.Category(foodId), zone)
    assertEquals(1, filtered.groups.size); assertEquals(2500, filtered.summary.totalCents)
    val pending = buildHomeViewData(listOf(exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"), exp(3, 1000, null, "2026-12-24T12:00+08:00", "红包")), cats, YearMonth.of(2026, 12), HomeFilter.Pending, zone)
    assertEquals(listOf(3L), pending.groups.flatMap { it.items }.map { it.expense.id }); assertEquals(3500, pending.summary.totalCents)
}
@Test fun monthBoundsStopAtCurrentMonthAndEarliestExpense() {
    val b = monthBounds(listOf(exp(1, 100, foodId, "2026-10-02T10:00+08:00", "a")), YearMonth.of(2026, 12), zone)
    assertEquals(YearMonth.of(2026, 10), b.start); assertEquals(YearMonth.of(2026, 12), b.endInclusive)
}

// androidTest SwipeDeleteContainerTest.kt
@Test fun swipeLeftRevealsDeleteAndClickFiresCallback() {
    var deleted = false
    composeRule.setContent { SwipeDeleteContainer(onDelete = { deleted = true }) { Text("瑞幸咖啡", Modifier.fillMaxWidth().height(56.dp).testTag("row_content")) } }
    composeRule.onNodeWithContentDescription("删除").assertDoesNotExist()
    composeRule.onNodeWithTag("row_content").performTouchInput { swipeLeft() }
    composeRule.onNodeWithContentDescription("删除").assertExists().performClick()
    assertTrue(deleted)
}
@Test fun disabledSwipeHasNoDeleteNode() {
    composeRule.setContent { SwipeDeleteContainer(enabled = false, onDelete = {}) { Text("统计明细行", Modifier.fillMaxWidth().height(56.dp).testTag("row_content")) } }
    composeRule.onNodeWithTag("row_content").performTouchInput { swipeLeft() }
    composeRule.onNodeWithContentDescription("删除").assertDoesNotExist()
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.home.HomeViewDataTest"`（编译失败）；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.SwipeDeleteContainerTest"`
Expected: FAIL

- [ ] **Step 3: 实现首页与左滑组件**

- `SwipeDeleteContainer`：用 `pointerInput(enabled)` + `detectHorizontalDragGestures` 或 `anchoredDraggable` 维护 `offsetX ∈ [-76.dp, 0]`；拖动超过一半松手吸附到 `-76.dp`，否则回 0；仅 `open` 或拖动中渲染红色删除层（静止不渲染任何红色背景，避免圆角透红）；红色底宽 `92.dp`（左侧多 16.dp 垫在内容圆角下方），右侧圆角 `12.dp`，图标与“删除”居中在右侧 76.dp 区域；内容区圆角 `12.dp`、背景 `surface`。`enabled=false` 直接 `content()`；滑动超过阈值后抑制本次点击。可给 `SwipeDeleteContainer` 加 `testTag("record_row_${id}")` 由 `RecordRow` 传入。
- `RecordRow`：分类图标色块（9.dp 圆角）+ 标题（单行省略）+ “分类名 · HH:mm”+ 右对齐金额 `MoneyFormat.formatYuan(amountCents)`；待分类整行背景用浅琥珀色；包裹在 `SwipeDeleteContainer(enabled = swipeDeleteEnabled, ...)`。
- `HomeViewModel`：`combine(expenseRepository.observeAll(), categoryRepository.observeAll(), settingsRepository.settings, selectedMonth, filterState, todayFlow)` 生成 `HomeViewData`；`previousMonth/nextMonth` 按 `monthBounds` 约束并清空筛选（`HomeFilter.All`）；`setFilter(filter)` 更新筛选；`deleteExpense` 调 `expenseRepository.delete`。`searchEnabled` 由 `AppRoot` 从 settings 读取后传给 `HomeScreen`。
- `HomeScreen`：顶部品牌“简账”+ 搜索 `IconButton`（`searchEnabled` 为 true 才显示，contentDescription `"搜索账单"`）；总支出卡（月份左右箭头 + 中间月份文字按钮“2026年12月”带日历图标 → `onOpenStats`；大号 `MoneyFormat.formatYuan(summary.totalCents)`；说明文字：`pendingCents > 0` 时“含待分类 ¥xxx · 只统计本月支出”，否则“只统计本月支出记录”；单个“消费”chip 显示总额）；待分类提示条（“N 笔待分类 · ¥xxx”、标题列表、按钮“去分类” → `onPickPending`）；明细卡（标题“明细 N 笔”+ 筛选 chip + “统计 ›” → `onOpenStats`）；按天分组显示 `RecordRow(swipeDeleteEnabled = true)`；空状态“这个月还没有记录”/筛选空态“这个分类还没有记录”+“清除筛选”。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.home.HomeViewDataTest"`；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.SwipeDeleteContainerTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/components app/src/main/java/com/jianji/ledger/ui/home app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/test/java/com/jianji/ledger/ui/home app/src/androidTest/java/com/jianji/ledger/ui/SwipeDeleteContainerTest.kt
git commit -m "feat: add monthly home screen and swipe-to-delete record row"
```

---

### Task 8: 记一笔 / 编辑记录弹层与待分类选择

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/add/ExpenseDraft.kt`、`AddEditViewModel.kt`、`AddEditSheet.kt`、`NewCategoryDialog.kt`、`ui/pending/PendingPickerSheet.kt`
- Modify: `AppRoot.kt`（打开记一笔 / 编辑弹层、待分类弹层；`HomeScreen` 回调接入）
- Test: `app/src/test/java/com/jianji/ledger/ui/add/ExpenseDraftTest.kt`

**Interfaces:**
- Consumes: Task 2/5、`CategoryRepository.createCustom`、`CommonNotes`
- Produces:
  - `data class ExpenseDraft(val amountText: String = "", val categoryId: Long? = null, val note: String = "", val date: LocalDate, val editingId: Long? = null, val source: ExpenseSource = ExpenseSource.MANUAL)`
  - `sealed interface DraftValidation { data class Valid(val input: DraftInput) : DraftValidation; data class Invalid(val message: String) : DraftValidation }`；`data class DraftInput(val amountCents: Int, val categoryId: Long, val occurredAt: Long, val note: String?)`
  - `fun validateDraft(draft: ExpenseDraft, now: Instant, original: Expense?, zone: ZoneId = ZoneId.systemDefault()): DraftValidation`：金额非法/为空 → `Invalid("请输入正确的金额")`；未选分类 → `Invalid("请选择一个分类")`；日期合法恒真；`occurredAt`：新增用 `DateTimeUtils.newRecordOccurredAt(draft.date, now, zone)`，编辑用 `DateTimeUtils.replaceDateKeepingTime(original!!.occurredAt, draft.date, zone)`；`note = draft.note.trim().takeIf { it.isNotEmpty() }`
  - `fun expenseToDraft(expense: Expense, zone: ZoneId = ZoneId.systemDefault()): ExpenseDraft`（日期取 `DateTimeUtils.localDateOf(expense.occurredAt, zone)`，`amountText` 用 `MoneyFormat.formatCents(expense.amountCents)` 去掉千分位逗号）
  - `class AddEditViewModel(expenseRepository, categoryRepository, settingsRepository, zone = ZoneId.systemDefault())`：`val draft: StateFlow<ExpenseDraft?>`、`val categories: StateFlow<List<Category>>`、`val commonNotes: StateFlow<List<String>>`、`val commonCategoryCount: StateFlow<Int>`、`fun startNew(now: Instant = Instant.now())`、`fun startEdit(id: Long)`、`fun onAmountChange(String)`、`fun onCategorySelect(Long)`、`fun onNoteChange(String)`、`fun onDateSelect(LocalDate)`、`fun save(now: Instant = Instant.now()): String?`（返回 null 表示成功，否则错误文案）；`@Composable fun AddEditSheet(viewModel: AddEditViewModel, onDismiss: () -> Unit, onSaved: () -> Unit)`
  - `@Composable fun NewCategoryDialog(onDismiss: () -> Unit, onCreate: (name: String, colorHex: String) -> String?)`（颜色 9 色：`CategoryRules.CUSTOM_COLORS`；返回错误文案或 null 表示成功）
  - `@Composable fun PendingPickerSheet(viewModel: PendingPickerViewModel, onDismiss: () -> Unit, onEdit: (Long) -> Unit)`；`class PendingPickerViewModel(expenseRepository, categoryRepository)`：`val pending: StateFlow<List<Expense>>`、`val categories: StateFlow<List<Category>>`、`fun assign(expenseId: Long, categoryId: Long)`（只更新该记录，不写任何规则）

- [ ] **Step 1: 写失败测试**

```kotlin
// ExpenseDraftTest.kt
private val zone = ZoneId.of("Asia/Shanghai"); private val now = Instant.parse("2026-12-25T08:34:00Z")
@Test fun validationMessagesAndNormalization() {
    val base = ExpenseDraft(amountText = "", categoryId = null, date = LocalDate.of(2026, 12, 25))
    assertEquals(DraftValidation.Invalid("请输入正确的金额"), validateDraft(base, now, null, zone))
    assertEquals(DraftValidation.Invalid("请输入正确的金额"), validateDraft(base.copy(amountText = "0"), now, null, zone))
    assertEquals(DraftValidation.Invalid("请选择一个分类"), validateDraft(base.copy(amountText = "25"), now, null, zone))
    val ok = validateDraft(base.copy(amountText = "25.5", categoryId = 7L, note = "  午饭  "), now, null, zone) as DraftValidation.Valid
    assertEquals(DraftInput(2550, 7L, DateTimeUtils.newRecordOccurredAt(LocalDate.of(2026, 12, 25), now, zone), "午饭"), ok.input)
}
@Test fun editingKeepsOriginalTimeAndConvertsBackToDraft() {
    val original = Expense(id = 3, amountCents = 2550, categoryId = 7L, occurredAt = LocalDateTime.of(2026, 12, 25, 8, 12).atZone(zone).toInstant().toEpochMilli(), note = "午饭", source = ExpenseSource.MANUAL, createdAt = 1L)
    val draft = expenseToDraft(original, zone)
    assertEquals("25.50", draft.amountText); assertEquals(LocalDate.of(2026, 12, 25), draft.date); assertEquals(3L, draft.editingId)
    val input = (validateDraft(draft.copy(date = LocalDate.of(2027, 1, 2), note = "  "), now, original, zone) as DraftValidation.Valid).input
    assertEquals(LocalDateTime.of(2027, 1, 2, 8, 12), Instant.ofEpochMilli(input.occurredAt).atZone(zone).toLocalDateTime())
    assertNull(input.note)
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.add.ExpenseDraftTest"`
Expected: FAIL

- [ ] **Step 3: 实现弹层与状态**

- `AddEditViewModel`：`startNew` 初始 `ExpenseDraft(date = 今天本地日期, source = MANUAL)`；`startEdit` 加载记录并转 draft（保留 source；仅 MANUAL/VOICE 记录可编辑）；`save` 调 `validateDraft`，成功则新增调 `expenseRepository.addManual(...)`、编辑调 `expenseRepository.update(...)`，若 `note != null` 调 `settingsRepository.rememberCommonNote(note)`，返回 null；失败返回错误文案。
- `AddEditSheet`：`ModalBottomSheet`；标题“记一笔”/“编辑记录”，编辑时副标题“修改后保存”；金额输入框（`KeyboardType.Decimal`，prefix `¥`，过滤非法字符只允许数字与一个小数点最多两位）；分类标签网格（显示前 `min(commonCategoryCount, categories.size)` 个，其余在展开后显示；按钮“更多 N 个”/“收起 2 个”？文案严格“更多 N 个”/“收起”；点击更多只切换展开状态，不重建输入；“＋ 新建”打开 `NewCategoryDialog`，创建成功后自动选中新分类并保持已填金额/备注/日期）；常用备注 chips（点击填备注、`combinedClickable(onLongClick = { onDeleteNote(index) })` 删除；编辑记录时也显示）；备注输入框占位“备注（选填）”；日期字段标签“日期”+ 只读输入框显示 `yyyy/MM/dd`，点击弹 Material3 `DatePickerDialog`，确认后 `onDateSelect`（不显示时分秒）；来源/类型标签（编辑时：`source.label` + “消费”）；保存按钮“保存”/“保存修改”。底部 `safeDrawingPadding`。
- `NewCategoryDialog`：`AlertDialog`/自定义弹窗，标题“新建分类”，名称输入 `maxlength 8`、占位“分类名称（最多 8 个字）”，颜色圆点 9 个可选，按钮“取消 / 创建并选中”；创建调 `CategoryRepository.createCustom`，错误通过 `onCreate` 返回并显示，成功后关闭并选中。
- `PendingPickerSheet`：`ModalBottomSheet`；标题“给这笔选分类”，副标题“选完只归到这笔记录，不写记忆规则”；逐条显示待分类记录（标题、日期、金额）+ 分类网格；点击分类调 `assign`；空状态“没有待分类的记录”；关闭按钮“稍后再说”。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.add.ExpenseDraftTest" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/add app/src/main/java/com/jianji/ledger/ui/pending app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/test/java/com/jianji/ledger/ui/add
git commit -m "feat: add manual add/edit expense sheet and pending category picker"
```

---

### Task 9: 统计页与日期视图

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/stats/StatsUiState.kt`、`StatsViewModel.kt`、`StatsScreen.kt`、`ui/dateview/DateViewScreen.kt`
- Modify: `AppRoot.kt`（`MainTab.STATS` 渲染 `StatsScreen`；`AppOverlay.DateView` 渲染 `DateViewScreen`）
- Test: `app/src/test/java/com/jianji/ledger/ui/stats/StatsUiStateTest.kt`

**Interfaces:**
- Consumes: Task 3 `StatsCalculator/trendSeries`、Task 7 `RecordRow/ExpenseView/monthBounds`
- Produces:
  - `data class CalendarDay(val date: LocalDate, val totalCents: Int, val hasRecords: Boolean, val isToday: Boolean)`；`data class StatsUiState(val month: YearMonth, val monthTotalCents: Int, val activeDays: Int, val calendarDays: List<CalendarDay>, val selectedDate: LocalDate, val selectedViews: List<ExpenseView>, val summary: MonthSummary, val trend: TrendSeries)`
  - `fun buildStatsUiState(expenses: List<Expense>, categories: List<Category>, month: YearMonth, selectedDate: LocalDate, period: TrendPeriod, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): StatsUiState`（`calendarDays` 为当月 1 号到月末，前导空白由 UI 处理；`selectedDate` 不在当月时回退到 `today`（当月）或当月最后一条有记录日期；`selectedViews` 当天按时间倒序；`trend` 调 `trendSeries(period, today, month, expenses, zone)`）
  - `class StatsViewModel(expenseRepository, categoryRepository, zone = ZoneId.systemDefault())`：`val uiState: StateFlow<StatsUiState?>`、`fun previousMonth()`、`fun nextMonth()`、`fun selectDay(date: LocalDate)`、`fun setPeriod(period: TrendPeriod)`、`fun deleteExpense(id: Long)`（仅日期视图使用）
  - `@Composable fun StatsScreen(viewModel: StatsViewModel, onSelectFilter: (HomeFilter) -> Unit, onOpenDateView: (YearMonth) -> Unit, onEdit: (Long) -> Unit)`（点分类图例 / 条形回调 `onSelectFilter(HomeFilter.Category(id))`，点待分类图例回调 `onSelectFilter(HomeFilter.Pending)`；`AppRoot` 收到后设置 `HomeViewModel.setFilter(...)` 并切回 `MainTab.HOME`）
  - `@Composable fun DateViewScreen(month: YearMonth, viewModel: StatsViewModel, onClose: () -> Unit, onEdit: (Long) -> Unit)`（独立日期视图：当天明细 `RecordRow(swipeDeleteEnabled = true)`，左滑删除后弹确认框）

- [ ] **Step 1: 写失败测试**

```kotlin
// StatsUiStateTest.kt（Asia/Shanghai，today=2026-12-25）
@Test fun buildsCalendarDaysAndSelectedDayNewestFirst() {
    val s = buildStatsUiState(listOf(exp(1, 2500, foodId, "2026-12-25T08:12+08:00", "早餐"), exp(2, 500, transportId, "2026-12-25T09:00+08:00", null), exp(3, 700, foodId, "2026-12-24T12:00+08:00", "午饭")), cats, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 25), TrendPeriod.MONTH, LocalDate.of(2026, 12, 25), zone)
    assertEquals(31, s.calendarDays.size)
    assertEquals(3000, s.monthTotalCents); assertEquals(2, s.activeDays)
    assertTrue(s.calendarDays.first { it.date.dayOfMonth == 25 }.isToday)
    assertEquals(listOf(2L, 1L), s.selectedViews.map { it.expense.id })
    assertEquals(3200L, s.calendarDays.first { it.date.dayOfMonth == 24 }.totalCents)
    assertEquals(3000, s.summary.totalCents); assertEquals(6, s.trend.points.size)
}
@Test fun selectedDateOutsideMonthFallsBackToTodayOrLatestRecordDay() {
    val e = listOf(exp(1, 2500, foodId, "2026-11-10T08:00+08:00", "a"))
    val a = buildStatsUiState(e, cats, YearMonth.of(2026, 11), LocalDate.of(2026, 12, 25), TrendPeriod.MONTH, LocalDate.of(2026, 12, 25), zone)
    assertEquals(LocalDate.of(2026, 11, 10), a.selectedDate) // 非当前月：回退到该月最后一条有记录日期
    val b = buildStatsUiState(emptyList(), cats, YearMonth.of(2026, 12), LocalDate.of(2026, 11, 30), TrendPeriod.MONTH, LocalDate.of(2026, 12, 25), zone)
    assertEquals(LocalDate.of(2026, 12, 25), b.selectedDate) // 当前月：回退到今天
    val c = buildStatsUiState(emptyList(), cats, YearMonth.of(2026, 10), LocalDate.of(2026, 12, 25), TrendPeriod.MONTH, LocalDate.of(2026, 12, 25), zone)
    assertEquals(LocalDate.of(2026, 10, 1), c.selectedDate) // 非当前月且无记录：当月 1 号
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.stats.StatsUiStateTest"`
Expected: FAIL

- [ ] **Step 3: 实现统计页与日期视图**

- `StatsViewModel`：`combine(expenses, categories, selectedMonth, selectedDate, trendPeriod, todayFlow)` → `StatsUiState`；月份范围复用 `monthBounds` 限制上限当前月；`selectDay` 更新所选日期；`deleteExpense` 删除并刷新。
- `StatsScreen`：页头“统计”+ 副标题“YYYY年M月 · 日历、支出占比与消费趋势”+ 右侧文字按钮“日期视图”（`onOpenDateView(month)`）。月历卡：标题“YYYY年M月”、副标题“合计 ¥x,xxx.xx · N 天有支出”、左右月切换箭头；星期表头 一…日；7 列网格（前导空白占位）；单元格显示日期 + 短金额（≥1000 用整数千分位，≥100 取整，否则 1 位小数或整数；原型 `shortAmount` 规则）；选中日期实心主色、今天描边；热力背景按 `total/max` 设透明度；点击日期 `selectDay`。选中日期明细卡：标题 `dateLabel(selectedDate)`（今天加“今天 · ”）+“N 笔”+ 汇总金额；记录行 `RecordRow(swipeDeleteEnabled = false)`（**不传删除回调，不显示删除图标、不响应左滑**）；无记录“这一天没有支出记录”。支出占比卡：标题“支出占比 N 项”；用 `Canvas` 画环形图（按 `summary.spends` 颜色与比例，中心显示 `spends.size` 与“项支出”）；右侧/下方前 4 项图例（名称、金额、百分比，点击回调 `onBackToHomeWithCategory(categoryId)`，待分类传 `null`）；超过 4 项显示“展开全部 / 收起”切换；底部提示“点分类图例查看该分类明细”。消费趋势卡：标题“消费趋势 最近 N 周/个月/年”+ 分段按钮 周/月/年；`Canvas` 画 3 条参考线、平滑折线（可用简单折线或 Catmull-Rom 转贝塞尔近似，行为由测试不约束）、渐变面积、圆点；最高点琥珀色 `#F59E0B`、最低点深主色；底部“最高 … / 最低 … / 点圆点看金额”；点击圆点切换气泡显示金额。全部数值来自 `StatsUiState`。
- `DateViewScreen`：页头返回箭头 + 标题“日期视图”+ 副标题“按天查看支出，点日期看当天明细”；复用月历卡与选中日期明细，但 `RecordRow(swipeDeleteEnabled = true, onDelete = { showDeleteDialog = expense })`，删除前 `AlertDialog` 确认“删除这笔记录？<标题> · ¥x，删除后不可恢复。”按钮“取消 / 删除”；删除后调 `viewModel.deleteExpense(id)`。顶部/内容滚动，`BackHandler { onClose() }`。
- `AppRoot`：Home 筛选跳转：`StatsScreen(onSelectFilter = { filter -> homeViewModel.setFilter(filter); tab = MainTab.HOME })`；日期视图 overlay 共享 `StatsViewModel`（或新建同参数实例）打开 `DateViewScreen(month, ...)`；`HomeScreen` 的筛选 chip 清除时用 `{ homeViewModel.setFilter(HomeFilter.All) }`。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.stats.StatsUiStateTest" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/stats app/src/main/java/com/jianji/ledger/ui/dateview app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/test/java/com/jianji/ledger/ui/stats
git commit -m "feat: add stats screen with calendar, spending share, trend and date view"
```

---

### Task 10: 账单搜索

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/search/SearchViewModel.kt`、`SearchScreen.kt`
- Modify: `AppRoot.kt`（`AppOverlay.Search` 渲染 `SearchScreen`）
- Test: `app/src/test/java/com/jianji/ledger/ui/search/SearchViewModelTest.kt`

**Interfaces:**
- Consumes: Task 3 `searchExpenses`、Task 5 仓库、Task 7 `RecordRow`
- Produces:
  - `data class SearchUiState(val query: String, val results: List<ExpenseView>, val hasSearched: Boolean)`；`class SearchViewModel(expenseRepository, categoryRepository, zone = ZoneId.systemDefault())`：`val uiState: StateFlow<SearchUiState>`、`fun onQueryChange(value: String)`、`fun clearQuery()`；`ExpenseView` 的构建复用 `toExpenseView(expense, categories)`（把 Task 7 的映射函数抽到 `ui/components/ExpenseView.kt` 供首页/搜索共用）
  - `@Composable fun SearchScreen(viewModel: SearchViewModel, onClose: () -> Unit, onEdit: (Long) -> Unit, onDelete: (Long) -> Unit)`：空查询显示标题“搜索全部账单”、说明“可以搜备注、分类、金额或日期”、示例 chips `餐饮 / 瑞幸 / 200 / 12月24日`（点击填入）；无结果“没有找到相关账单”“换个关键词试试，例如备注、分类或金额”；结果标题“找到 N 笔 · “关键词””+ 列表 `RecordRow(swipeDeleteEnabled = true, showDate = true)`（列表行在分类·时间后追加“· M月d日”）；编辑/删除后结果实时刷新

- [ ] **Step 1: 写失败测试**

```kotlin
// SearchViewModelTest.kt（Robolectric + in-memory Room + test dispatcher）
@Test fun queryUpdatesResultsAndShowsDateAndSourceMatches() = runTest {
    val vm = SearchViewModel(expenseRepo, categoryRepo)
    vm.onQueryChange("瑞幸")
    val s = vm.uiState.first { it.hasSearched && it.query == "瑞幸" }
    assertEquals(listOf("瑞幸咖啡"), s.results.map { it.title })
    vm.onQueryChange("语音")
    assertEquals(listOf("午饭"), vm.uiState.first { it.query == "语音" && it.hasSearched }.results.map { it.title })
    vm.clearQuery()
    val empty = vm.uiState.first { it.query.isEmpty() }
    assertFalse(empty.hasSearched); assertTrue(empty.results.isEmpty())
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.search.SearchViewModelTest"`
Expected: FAIL

- [ ] **Step 3: 实现搜索页**

`SearchViewModel`：`query` MutableStateFlow("")；`combine(expenseRepo.observeAll(), categoryRepo.observeAll(), query)` → `hasSearched = query.isNotBlank()`；结果由 `searchExpenses` 生成并映射为 `ExpenseView`（待分类名/色与首页一致）。`SearchScreen`：全屏 `Scaffold`，`BackHandler(onClose)`；顶部返回按钮（contentDescription `"返回月度首页"`）+ 搜索输入框（placeholder `"搜索备注、分类、金额或日期"`）+ 清空按钮；结果列表支持 `RecordRow` 左滑删除，`onDelete` 后由 ViewModel/仓库刷新（通过 `AppRoot` 调 `SearchViewModel.delete(id)` 或 `ExpenseRepository.delete`）；点击结果 `onEdit(id)`；页面在 overlay 中，不显示底部导航。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.search.SearchViewModelTest" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/search app/src/main/java/com/jianji/ledger/ui/components/ExpenseView.kt app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/test/java/com/jianji/ledger/ui/search
git commit -m "feat: add full-ledger search screen"
```

---

### Task 11: 分类管理弹层

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/category/CategoryManageViewModel.kt`、`CategoryManageSheet.kt`
- Modify: `AppRoot.kt` / 后续 `SettingsScreen`（Task 13 接入入口；本任务先提供弹层）
- Test: `app/src/test/java/com/jianji/ledger/ui/category/CategoryManageViewModelTest.kt`

**Interfaces:**
- Consumes: Task 5 `CategoryRepository`、`CategoryRules`、`ExpenseRepository`、Task 8 `NewCategoryDialog`
- Produces:
  - `data class CategoryRow(val id: Long, val name: String, val colorHex: String, val builtin: Boolean, val monthCount: Int)`；`class CategoryManageViewModel(categoryRepository, expenseRepository, zone = ZoneId.systemDefault())`：`val rows: StateFlow<List<CategoryRow>>`（按 `sortOrder` 升序；`monthCount` 为当前自然月该分类记录数）、`fun rename(id: Long, name: String): String?`、`fun create(name: String, colorHex: String): String?`、`fun deleteCustom(id: Long): String?`、`fun reorder(orderedIds: List<Long>)`（错误文案取自 `CategoryOpResult.Error.message`）
  - `@Composable fun CategoryManageSheet(viewModel: CategoryManageViewModel, commonCategoryCount: Int, onDismiss: () -> Unit)`：标题“分类管理”，副标题“点击分类改名 · 按住左侧手柄拖动排序 · 前 N 个默认显示”；列表行：左侧六点拖动手柄（contentDescription `"拖动调整 <名称> 的顺序"`）、分类色块图标、名称 + “· N 笔”、标签“默认显示/收进更多”、“内置/自建”、自建行尾删除按钮（contentDescription `"删除自建分类 <名称>"`）；点击行（除手柄/删除）打开 `AlertDialog` 重命名（输入框 maxlength 8、按钮“取消 / 保存名称”，错误显示在 `onCreate` 同款校验文案）；底部按钮“＋ 新增自建分类”（复用 `NewCategoryDialog`）；说明文字“点击任意分类可重命名（内置与自建均可，最多 8 个字）。分类顺序决定「记一笔」默认显示哪些常用分类，可在 设置 → 记一笔常用分类 调整数量，其余收进“更多”。内置分类不可删除；“其他”不可删除。自建分类可删除，删除时其下记录归入“其他”，指向它的记忆规则一并删除。”；删除自建分类前 `AlertDialog` 确认“删除自建分类「X」？”正文“该分类下的记录将归入“其他”，且不可恢复。”

- [ ] **Step 1: 写失败测试**

```kotlin
// CategoryManageViewModelTest.kt（Robolectric + in-memory Room）
@Test fun renameCreateDeleteAndRowCountsWork() = runTest {
    val vm = CategoryManageViewModel(categoryRepo, expenseRepo, ZoneId.of("Asia/Shanghai"))
    assertEquals("已有同名分类「餐饮」", vm.rename(foodId, "餐饮"))
    assertEquals("“待分类”是系统项，不能用作分类名", vm.rename(foodId, "待分类"))
    assertNull(vm.rename(foodId, "吃饭"))
    assertNull(vm.create("咖啡", "#8B5CF6"))
    val rows = vm.rows.first()
    assertEquals("咖啡", rows.first().name); assertFalse(rows.first().builtin)
    val customId = rows.first().id
    expenseRepo.addManual(1000, customId, LocalDateTime.of(2026, 12, 25, 8, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli(), "拿铁")
    assertEquals(1, vm.rows.first { it.id == customId }.monthCount)
    assertNull(vm.deleteCustom(customId))
    assertTrue(vm.rows.first().none { it.id == customId })
    assertEquals("内置分类不可删除", vm.deleteCustom(foodId))
    vm.reorder(vm.rows.first().map { it.id }.reversed())
    assertEquals(vm.rows.first().map { it.id }.reversed(), vm.rows.first().map { it.id })
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.category.CategoryManageViewModelTest"`
Expected: FAIL

- [ ] **Step 3: 实现分类管理**

`CategoryManageViewModel`：`combine(categoryRepo.observeAll(), expenseRepo.observeAll())` 映射 `CategoryRow`（`monthCount` 用 `DateTimeUtils.yearMonthOf(occurredAt, zone) == YearMonth.now(zone)` 统计非待分类记录）；方法转发 `CategoryRepository` 并将 `CategoryOpResult.Error.message` 返回。`CategoryManageSheet`：`ModalBottomSheet` + `LazyColumn`；重命名弹窗与新增弹窗复用 `CategoryNameDialog`/`NewCategoryDialog`（可在 Task 8 的 `NewCategoryDialog.kt` 中抽出 `CategoryNameDialog(title, initialName, confirmLabel, onConfirm: (String) -> String?, onDismiss)` 供重命名复用）；拖拽排序用每行手柄 `Modifier.pointerInput(row.id, rows)` + `detectDragGestures` 累计 `dragY`，按行高估算目标索引并移动本地列表，松手调用 `viewModel.reorder(新 id 顺序)`；UI 测试可留手动验证，逻辑由 ViewModel/仓库单元测试覆盖。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.category.CategoryManageViewModelTest" :app:assembleDebug`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/category app/src/main/java/com/jianji/ledger/ui/add/NewCategoryDialog.kt app/src/test/java/com/jianji/ledger/ui/category
git commit -m "feat: add category management sheet with rename, reorder and custom delete"
```

---

### Task 12: CSV 导出与 JSON 备份/恢复核心

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/data/CsvExporter.kt`、`data/backup/BackupModels.kt`、`BackupValidator.kt`、`BackupStore.kt`、`RoomBackupStore.kt`、`BackupService.kt`
- Test: `app/src/test/java/com/jianji/ledger/data/CsvExporterTest.kt`、`app/src/test/java/com/jianji/ledger/data/backup/BackupServiceTest.kt`

**Interfaces:**
- Consumes: Task 2/4/5 模型、实体、DAO、`SettingsRepository`
- Produces:
  - `data class RestoreResult` 由 `sealed interface RestoreResult { data object Success : RestoreResult; data class Error(val message: String) : RestoreResult }`（放 `data/backup/BackupModels.kt`）
  - `object CsvExporter { const val HEADER = "日期,时间,金额,备注,分类,来源"; fun export(expenses: List<Expense>, categories: List<Category>, zone: ZoneId = ZoneId.systemDefault()): String }`：返回以 `\uFEFF` 开头的 UTF-8 文本；按 `occurredAt` 倒序；列：日期 `yyyy-MM-dd`、时间 `HH:mm`、金额 `MoneyFormat.formatCents(amountCents - refundedCents)`、备注（`note ?: ""`）、分类名（待分类为“待分类”）、来源 `source.label`；含逗号/双引号/换行的字段用双引号包裹并将内部 `"` 写成 `""`
  - `RestorableSettingsStore` 已在 Task 5 创建，由 `SettingsRepository` 实现，本任务直接使用
  - `interface BackupStore { suspend fun readAll(): Pair<List<Category>, List<Expense>>; suspend fun replaceAll(categories: List<Category>, expenses: List<Expense>) }`；`class RoomBackupStore(db: AppDatabase) : BackupStore`（`replaceAll` 在 `db.withTransaction` 内：清空 `expenses/category_rules/capture_logs/categories` → 按传入分类（保持 id）插入 → 插入记录；自动加 `require` 或 SQLite FK 报错时整体回滚）
  - `@Serializable` DTO：`BackupFile(schemaVersion: Int, appVersionName: String, exportedAt: String, counts: BackupCounts, payload: BackupPayload)`、`BackupCounts(categories: Int, expenses: Int)`、`BackupPayload(categories: List<BackupCategory>, expenses: List<BackupExpense>, settings: BackupSettings)`；`BackupCategory(id, builtinKey, name, color, sortOrder, createdAt)`；`BackupExpense(id, amountCents, refundedCents, merchant, categoryId, occurredAt, note, source, txnType, app, orderNo, createdAt)`；`BackupSettings(themeSetting, themePreset, commonCategoryCount, commonNotes, searchEnabled, directVoiceSave, autoCheckUpdate)`
  - `class BackupValidator { fun validate(raw: String, currentSchemaVersion: Int = AppInfo.BACKUP_SCHEMA_VERSION): ValidationResult }`，`sealed interface ValidationResult { data class Valid(val backup: BackupFile) : ValidationResult; data class Invalid(val message: String) : ValidationResult }`：JSON 解析失败/未知字段/缺字段/`schemaVersion != 1` → 拒绝；分类必须含全部 9 个 `builtinKey` 且唯一、`name` 非空 ≤8 字且唯一、`color` 匹配 `^#[0-9A-Fa-f]{6}$`、id 唯一；记录 `amountCents > 0`、`refundedCents in 0..amountCents`、`categoryId` 为 null 或存在于分类、`source ∈ {MANUAL, VOICE}`、`txnType == PAYMENT`、`app == null`、`orderNo == null`；`counts` 与列表长度一致；settings 枚举合法、`commonCategoryCount` 在 `3..maxOf(9, categories.size)`、`commonNotes.size <= 10`
  - `class BackupService(store: BackupStore, settingsStore: RestorableSettingsStore, validator: BackupValidator, json: Json = Json { ignoreUnknownKeys = false; encodeDefaults = true }, clock: () -> Instant = { Instant.now() })`：`suspend fun exportJson(appVersionName: String): String`、`suspend fun restoreJson(raw: String): RestoreResult`（先校验，再 `store.replaceAll(...)`，再 `settingsStore.replaceSettingsForRestore(...)`；任一步失败返回 `RestoreResult.Error(中文提示)`，不抛出到 UI；`replaceAll` 抛错时 settings 不变）

- [ ] **Step 1: 写失败测试**

```kotlin
// CsvExporterTest.kt
@Test fun csvStartsWithBomAndFollowsV1ColumnsWithEscaping() {
    val c = categoriesForTest() // food id=1 餐饮
    val csv = CsvExporter.export(listOf(exp(2, 1234, 1L, "2026-12-25T08:12+08:00", "\"咖啡\",大杯", MANUAL)), c, ZoneId.of("Asia/Shanghai"))
    assertEquals("\uFEFF日期,时间,金额,备注,分类,来源\n2026-12-25,08:12,12.34,\"\"\"咖啡\"\",大杯\",餐饮,手动\n", csv)
    assertEquals("\uFEFF日期,时间,金额,备注,分类,来源\n2026-12-25,08:12,8.00,未写,待分类,语音\n", CsvExporter.export(listOf(exp(1, 800, null, "2026-12-25T08:12+08:00", null, VOICE)), c, ZoneId.of("Asia/Shanghai")))
}

// BackupServiceTest.kt（测试内辅助 goodBackupJson()：9 个内置分类 + 1 条 note="备份记录"、source=MANUAL 的记录 + settings.themePreset=violet）
@Test fun restoreRejectsInvalidSchemaAndLeavesExistingDataIntact() = runTest {
    val store = FakeBackupStore(existingCategories = listOf(food), existingExpenses = listOf(exp(1, 500, 1L, "2026-12-25T08:00+08:00", "原记录", MANUAL)))
    val settings = FakeSettingsStore(AppSettings(themePreset = ThemePreset.CORAL, commonCategoryCount = 7))
    val service = BackupService(store, settings, BackupValidator())
    val badAutoSource = goodBackupJson().replace("\"source\":\"MANUAL\"", "\"source\":\"AUTO_ACCESSIBILITY\"")
    assertTrue(service.restoreJson(badAutoSource) is RestoreResult.Error)
    assertTrue(service.restoreJson(goodBackupJson().replace("\"schemaVersion\":1", "\"schemaVersion\":2")) is RestoreResult.Error)
    assertTrue(service.restoreJson("{not json") is RestoreResult.Error)
    assertTrue(service.restoreJson(goodBackupJson().replace("\"refundedCents\":0", "\"refundedCents\":999999")) is RestoreResult.Error)
    assertTrue(service.restoreJson(goodBackupJson().replace("\"categoryId\":1", "\"categoryId\":999")) is RestoreResult.Error)
    assertEquals(listOf(1L), store.expenses.map { it.id }); assertEquals("原记录", store.expenses.first().note)
    assertEquals(ThemePreset.CORAL, settings.settings.themePreset)
}
@Test fun restoreReplacesDataAndSettingsAndRollsBackOnStoreFailure() = runTest {
    val store = FakeBackupStore(existingCategories = listOf(food), existingExpenses = listOf(exp(1, 500, 1L, "2026-12-25T08:00+08:00", "原记录", MANUAL)))
    val settings = FakeSettingsStore(AppSettings())
    val service = BackupService(store, settings, BackupValidator())
    assertEquals(RestoreResult.Success, service.restoreJson(goodBackupJson()))
    assertEquals(listOf("备份记录"), store.expenses.map { it.note })
    assertEquals(ThemePreset.VIOLET, settings.settings.themePreset)
    store.failNextReplace = true
    assertTrue(service.restoreJson(goodBackupJson()) is RestoreResult.Error)
    assertEquals(listOf("备份记录"), store.expenses.map { it.note }); assertEquals(ThemePreset.VIOLET, settings.settings.themePreset)
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.data.CsvExporterTest" --tests "com.jianji.ledger.data.backup.BackupServiceTest"`
Expected: FAIL

- [ ] **Step 3: 实现导出与备份恢复**

- `CsvExporter` 用 `StringBuilder` 拼装，行分隔 `\n`，末尾保留换行；分类按 id 找名称，找不到或 `categoryId == null` 时“待分类”；`note ?: ""`；金额取净额 `max(0, amountCents - refundedCents)`。
- `BackupModels.kt` 中 `@Serializable` DTO 与领域模型映射函数；`BackupValidator` 使用 `Json { ignoreUnknownKeys = false; isLenient = false }` 解码并逐项校验，错误文案用中文（如“备份文件格式不正确”“不支持的备份版本”“记录来源不合法”“金额不合法”“分类引用不存在”），测试只断言类型为 `Invalid` 即可；导出编码 `prettyPrint = true`、`encodeDefaults = true`。
- `BackupService.exportJson` 读 `store.readAll()` 与 `settingsStore.currentSettings()`，组装 `BackupFile(schemaVersion = 1, appVersionName, exportedAt = clock().toString(), counts, payload)`，映射后 JSON 编码；`restoreJson` 捕获所有异常并转换为 `RestoreResult.Error`（不把异常抛给 Compose）。`RoomBackupStore.replaceAll` 清空并插入时保留原 id 与 `builtinKey`；`category_rules` / `capture_logs` 清空；所有表顺序遵守 FK。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.data.CsvExporterTest" --tests "com.jianji.ledger.data.backup.BackupServiceTest"`
Expected: PASS

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/data/CsvExporter.kt app/src/main/java/com/jianji/ledger/data/backup app/src/test/java/com/jianji/ledger/data/CsvExporterTest.kt app/src/test/java/com/jianji/ledger/data/backup
git commit -m "feat: add CSV export and JSON backup/restore with validation"
```

---

### Task 13: 设置页、隐私说明与文件导出/恢复接入

**Files:**
- Create: `app/src/main/java/com/jianji/ledger/ui/settings/SettingsViewModel.kt`、`SettingsScreen.kt`、`ui/privacy/PrivacySheet.kt`
- Modify: `AppRoot.kt`（`MainTab.SETTINGS` 渲染 `SettingsScreen`；接入 `CategoryManageSheet`、`PrivacySheet`）
- Test: `app/src/test/java/com/jianji/ledger/ui/settings/SettingsViewModelTest.kt`、`app/src/androidTest/java/com/jianji/ledger/ui/PrivacySheetTest.kt`

**Interfaces:**
- Consumes: Task 5/11/12/8、`CategoryManageSheet`、`BackupService`、`CsvExporter`、`RoomBackupStore`
- Produces:
  - `class SettingsViewModel(settingsRepository, categoryRepository, backupService: BackupService, csvExporter: () -> String)`：`val settings: StateFlow<AppSettings>`、`val categoryCount: StateFlow<Int>`、`fun commonCategoryOptions(categoryCount: Int): List<Int>`（`3..9`，若 `categoryCount > 9` 追加 `categoryCount`）、`fun setThemeSetting/ setThemePreset/ setCommonCategoryCount/ setSearchEnabled/ setDirectVoiceSave/ setAutoCheckUpdate`（转发仓库）、`suspend fun buildCsv(): String`、`suspend fun buildBackup(appVersionName: String): String`、`suspend fun restoreBackup(raw: String): RestoreResult`
  - `@Composable fun SettingsScreen(viewModel: SettingsViewModel, onOpenCategoryManage: () -> Unit, onOpenPrivacy: () -> Unit)`（`AppRoot` 管理弹层状态；`SettingsScreen` 用 `rememberLauncherForActivityResult` 处理 `CreateDocument("text/csv")` 写 CSV、`CreateDocument("application/json")` 写备份、`OpenDocument` 读 JSON 再弹确认框后恢复；均通过 `ContentResolver.openOutputStream/openInputStream`，失败显示 Snackbar“导出失败”/“恢复失败：<原因>”）
  - `@Composable fun PrivacySheet(onDismiss: () -> Unit)`

- [ ] **Step 1: 写失败测试**

```kotlin
// SettingsViewModelTest.kt（Robolectric + in-memory Room + 临时 DataStore）
private fun newVm(db: AppDatabase, settingsRepo: SettingsRepository) = SettingsViewModel(
    settingsRepository = settingsRepo,
    categoryRepository = CategoryRepository(db),
    backupService = BackupService(RoomBackupStore(db), settingsRepo, BackupValidator()),
    csvExporter = { "csv" }
)
@Test fun commonCategoryOptionsAddTotalOnlyWhenNeeded() {
    val vm = newVm(db, settingsRepo)
    assertEquals(listOf(3,4,5,6,7,8,9), vm.commonCategoryOptions(9))
    assertEquals(listOf(3,4,5,6,7,8,9,11), vm.commonCategoryOptions(11))
}
@Test fun themeAndTogglesPersist() = runTest {
    val vm = newVm(db, settingsRepo)
    vm.setThemePreset(ThemePreset.GOLD); vm.setCommonCategoryCount(8); vm.setSearchEnabled(false); vm.setDirectVoiceSave(true); vm.setAutoCheckUpdate(false)
    val s = vm.settings.first { it.themePreset == ThemePreset.GOLD && !it.searchEnabled }
    assertEquals(8, s.commonCategoryCount); assertTrue(s.directVoiceSave); assertFalse(s.autoCheckUpdate)
}
@Test fun restoreBackupDelegatesAndReportsError() = runTest {
    assertTrue(newVm(db, settingsRepo).restoreBackup("{bad") is RestoreResult.Error)
}

// androidTest PrivacySheetTest.kt
@Test fun privacyCopyMatchesV1Promises() {
    composeRule.setContent { PrivacySheet(onDismiss = {}) }
    composeRule.onNodeWithText("隐私与权限说明").assertExists()
    composeRule.onNodeWithText("当前版本不读取屏幕与通知", substring = true).assertExists()
    composeRule.onNodeWithText("不申请无障碍", substring = true).assertExists()
    composeRule.onNodeWithText("联网仅用于检查更新", substring = true).assertExists()
}
```

- [ ] **Step 2: 运行确认失败**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.settings.SettingsViewModelTest"`（编译失败）；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.PrivacySheetTest"`
Expected: FAIL

- [ ] **Step 3: 实现设置页与隐私弹层**

- `SettingsScreen` 分组严格按《规划方案》3.7 与原型：
  1. 顶部卡片：标志“¥”+“简账”+“只记支出 · 数据只存在这台手机”+ 徽章“账本本地存储 / 本地存储 / 离线语音”。
  2. 外观卡： “主题外观”分段按钮 浅色 / 深色 / 跟随系统； “预设主题”四张卡 靛蓝 / 紫罗兰 / 珊瑚橙 / 黑金（预览渐变色取 `ThemeTokens`，选中显示对勾）。
  3. 记账卡： “记一笔常用分类”+ `DropdownMenu`（`commonCategoryOptions(categoryCount)`，显示“默认显示前 N 个，其余收进“更多””或“默认显示全部 N 个”）；“账单搜索”开关（默认开）；“分类管理”行（副标题“N 个分类 · 点击改名、拖拽排序，自建可删除”→ `onOpenCategoryManage`）；“语音直接入账”开关（副标题“开启后，语音解析成功直接保存并可撤销；关闭时先填表单确认”）。v1 不显示记忆管理/自动记账行。
  4. 数据卡：“导出 CSV”（副标题“明细表格 · 可用 Excel 打开”）；“备份 JSON”（副标题“记录、分类与设置 · 不含调试日志”）；“恢复 JSON”（副标题“整库覆盖 · 导入前确认”）。恢复前弹 `AlertDialog` 标题“恢复 JSON 备份？”正文“将使用备份整库覆盖当前账本，且不可撤销。建议先导出当前备份。校验失败时会保留原数据。”按钮“取消 / 覆盖恢复”；成功 Snackbar“已从备份恢复”，失败“恢复失败：<message>”。
  5. 隐私保护卡：图标 + “隐私保护”+“账本数据只存在本机；当前版本只做手动与离线语音记账，不读取其他应用页面或通知；只有检查更新会联网。”+ 按钮“查看隐私与权限说明 ›”。
  6. 关于与更新：M1 仅显示版本行“简账 v1.0.0 · 本地账本”；更新开关/检查更新由 M3 任务接入（不要在本任务实现联网）。
  7. 页面底部版本行“简账 · 数据仅存本机”。
- `PrivacySheet`：`ModalBottomSheet`，标题“隐私与权限说明”，副标题“数据只在这台手机 · 只记支出”，五条信息块（参考原型文案）：账本与语音离线处理 / 当前版本不读取屏幕与通知 / 权限最小化 / 自动记账后续版本提供 / 导出与备份自控；脚注“安装包内仍可在系统设置中核实权限列表与流量使用；除检查更新外，应用不发起任何网络请求。”；按钮“关闭”。
- `AppRoot` 将 `SettingsViewModel` 与 `CategoryManageViewModel`、`BackupService`、`RoomBackupStore` 组装进 `AppContainer`（在 `AppContainer` 增加 `backupService`、`roomBackupStore`、`categoryManageViewModel` 工厂方法或直接由 `AppRoot` 构造）；`BackHandler` 与弹层层级正确。

- [ ] **Step 4: 运行测试确认通过**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "com.jianji.ledger.ui.settings.SettingsViewModelTest" :app:assembleDebug`；模拟器在线时 `.\gradlew.bat :app:connectedDebugAndroidTest --tests "com.jianji.ledger.ui.PrivacySheetTest"`
Expected: PASS / 构建成功

- [ ] **Step 5: 提交**

```bash
git add app/src/main/java/com/jianji/ledger/ui/settings app/src/main/java/com/jianji/ledger/ui/privacy app/src/main/java/com/jianji/ledger/ui/AppRoot.kt app/src/main/java/com/jianji/ledger/AppContainer.kt app/src/test/java/com/jianji/ledger/ui/settings app/src/androidTest/java/com/jianji/ledger/ui/PrivacySheetTest.kt
git commit -m "feat: add settings screen, privacy sheet and data export/restore wiring"
```

---

### Task 14: M1 集成回归与交付检查

**Files:**
- Modify: 仅修复本任务检查出的缺陷；Create: `app/src/androidTest/java/com/jianji/ledger/M1AcceptanceTest.kt`（关键交互 smoke，可选但建议）
- Test: 全量单元测试 + 构建 + 模拟器手动清单

**Interfaces:**
- Consumes: Task 1–13 全部
- Produces: 可安装的 M1 APK，完成 M1 验收清单

- [ ] **Step 1: 写至少一个端到端 UI smoke 测试**

`M1AcceptanceTest`（`createAndroidComposeRule<MainActivity>()`，使用干净的应用数据）：断言底部导航五个位置存在；“自动记账”页显示“自动记账将在后续版本开放”；设置页包含“分类管理 / 语音直接入账 / 导出 CSV / 备份 JSON / 恢复 JSON”，不包含“记忆管理”和“自动记账”入口行；在设置页无 `INTERNET` 相关按钮。若难以隔离 DataStore，可在 `@Before` 清理 `settings` prefs / 数据库后重启 Activity（或只断言静态文案）。

- [ ] **Step 2: 运行全部自动化检查**

Run: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
Expected: 所有单元测试 PASS，生成 APK。
有模拟器时：Run: `.\gradlew.bat :app:connectedDebugAndroidTest`
Expected: 全部 instrumentation 测试 PASS。

- [ ] **Step 3: 权限与 Manifest 核对**

Run: `.\gradlew.bat :app:processDebugMainManifest` 后查看 `app/build/intermediates/merged_manifests/debug/processDebugManifest/AndroidManifest.xml`（或使用 `aapt dump permissions app/build/outputs/apk/debug/app-debug.apk`）。
Expected: 不包含 `INTERNET`、`RECORD_AUDIO`、`POST_NOTIFICATIONS`、无障碍/通知监听/前台服务/悬浮窗权限（M1 未申请任何运行时权限）。

- [ ] **Step 4: 模拟器手动验收清单（逐项确认）**

安装 `app-debug.apk`，检查：手动记一笔（金额 25.5 → 餐饮 → 保存，备注留空显示“未填写备注”）；编辑改日期跨月后回到对应月份；首页左滑删除出现红色删除条、二次确认后消失；统计页选中日期明细左滑无删除图标、点击可编辑；支出占比点餐饮跳回首页并筛选；日期视图明细可左滑删除；搜索“200”“12月24日”“语音”；分类改名 / 新建 / 拖拽排序 / 删除自建；设置切换四套主题与深浅色、常用分类数、关闭账单搜索；导出 CSV 用 Excel 打开正常；备份 JSON → 清空/篡改数据 → 恢复成功；恢复损坏 JSON 提示失败且原数据不变。

- [ ] **Step 5: 提交**

```bash
git add app
git commit -m "test: complete M1 ledger core acceptance and fixes"
```

**M1 完成定义：** 全部单元测试与构建通过，无 v1 禁止权限，上述模拟器验收清单全部通过；生成的 APK 可进入 M2 语音阶段。
