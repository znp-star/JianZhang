package com.jianji.ledger.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.BuiltinCategories
import com.jianji.ledger.data.RestorableSettingsStore
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.CategoryRuleEntity
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.Category
import com.jianji.ledger.domain.Expense
import com.jianji.ledger.domain.ExpenseSource
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import com.jianji.ledger.domain.TxnType
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupServiceTest {

    private class FakeBackupStore(
        existingCategories: List<Category>,
        existingExpenses: List<Expense>,
    ) : BackupStore {
        var categories: List<Category> = existingCategories
        var expenses: List<Expense> = existingExpenses
        var failNextReplace: Boolean = false
        var replaceCalls: Int = 0

        override suspend fun readAll(): Pair<List<Category>, List<Expense>> = categories to expenses

        override suspend fun replaceAll(categories: List<Category>, expenses: List<Expense>) {
            replaceCalls++
            if (failNextReplace) {
                failNextReplace = false
                throw IllegalStateException("模拟写入失败")
            }
            this.categories = categories
            this.expenses = expenses
        }
    }

    private class FakeSettingsStore(
        initial: AppSettings = AppSettings(),
    ) : RestorableSettingsStore {
        var settings: AppSettings = initial
        var replaceCalls: Int = 0

        override suspend fun currentSettings(): AppSettings = settings

        override suspend fun replaceSettingsForRestore(settings: AppSettings) {
            replaceCalls++
            this.settings = settings
        }
    }

    private val createdAt = 1_700_000_000_000L

    private fun food() = Category(1L, "food", "餐饮", "#C07A4E", 0, createdAt)

    private fun exp(
        id: Long,
        amountCents: Int,
        categoryId: Long?,
        occurredAt: String,
        note: String?,
        source: ExpenseSource,
        refundedCents: Int = 0,
    ): Expense {
        val millis = OffsetDateTime.parse(occurredAt).toInstant().toEpochMilli()
        return Expense(
            id = id,
            amountCents = amountCents,
            refundedCents = refundedCents,
            categoryId = categoryId,
            occurredAt = millis,
            note = note,
            source = source,
            txnType = TxnType.PAYMENT,
            createdAt = createdAt,
        )
    }

    private fun backupCategories(): List<BackupCategory> =
        BuiltinCategories.ALL.mapIndexed { index, item ->
            BackupCategory(
                id = (index + 1).toLong(),
                builtinKey = item.builtinKey,
                name = item.name,
                color = item.color,
                sortOrder = item.sortOrder,
                createdAt = createdAt,
            )
        }

    private fun goodBackup(): BackupFile = BackupFile(
        schemaVersion = 1,
        appVersionName = "1.0.0",
        exportedAt = "2026-12-29T00:00:00Z",
        counts = BackupCounts(categories = 9, expenses = 1),
        payload = BackupPayload(
            categories = backupCategories(),
            expenses = listOf(
                BackupExpense(
                    id = 1L,
                    amountCents = 500,
                    refundedCents = 0,
                    merchant = null,
                    categoryId = 1L,
                    occurredAt = OffsetDateTime.parse("2026-12-25T08:00+08:00").toInstant().toEpochMilli(),
                    note = "备份记录",
                    source = "MANUAL",
                    txnType = "PAYMENT",
                    app = null,
                    orderNo = null,
                    createdAt = createdAt,
                ),
            ),
            settings = BackupSettings(
                themeSetting = "LIGHT",
                themePreset = "slate",
                fontSize = "large",
                commonCategoryCount = 6,
                commonNotes = listOf("午饭"),
                searchEnabled = true,
                directVoiceSave = false,
                autoCheckUpdate = true,
            ),
        ),
    )

    private val compactJson = Json { encodeDefaults = true }

    private fun goodBackupJson(): String =
        compactJson.encodeToString(BackupFile.serializer(), goodBackup())

    @Test fun restoreRejectsInvalidSchemaAndLeavesExistingDataIntact() = runTest {
        val store = FakeBackupStore(
            existingCategories = listOf(food()),
            existingExpenses = listOf(exp(1, 500, 1L, "2026-12-25T08:00+08:00", "原记录", ExpenseSource.MANUAL)),
        )
        val settings = FakeSettingsStore(AppSettings(themePreset = ThemePreset.PINE, commonCategoryCount = 7))
        val service = BackupService(store, settings, BackupValidator())
        val json = goodBackupJson()
        assertTrue(json.contains("\"source\":\"MANUAL\""))
        assertTrue(json.contains("\"schemaVersion\":1"))
        assertTrue(json.contains("\"refundedCents\":0"))
        assertTrue(json.contains("\"categoryId\":1"))

        val badAutoSource = json.replace("\"source\":\"MANUAL\"", "\"source\":\"AUTO_ACCESSIBILITY\"")
        assertTrue(service.restoreJson(badAutoSource) is RestoreResult.Error)
        assertTrue(service.restoreJson(json.replace("\"schemaVersion\":1", "\"schemaVersion\":2")) is RestoreResult.Error)
        assertTrue(service.restoreJson("{not json") is RestoreResult.Error)
        assertTrue(service.restoreJson(json.replace("\"refundedCents\":0", "\"refundedCents\":999999")) is RestoreResult.Error)
        assertTrue(service.restoreJson(json.replace("\"categoryId\":1", "\"categoryId\":999")) is RestoreResult.Error)
        assertEquals(listOf(1L), store.expenses.map { it.id })
        assertEquals("原记录", store.expenses.first().note)
        assertEquals(listOf(food()), store.categories)
        assertEquals(ThemePreset.PINE, settings.settings.themePreset)
        assertEquals(0, store.replaceCalls)
        assertEquals(0, settings.replaceCalls)
    }

    @Test fun restoreReplacesDataAndSettingsAndRollsBackOnStoreFailure() = runTest {
        val store = FakeBackupStore(
            existingCategories = listOf(food()),
            existingExpenses = listOf(exp(1, 500, 1L, "2026-12-25T08:00+08:00", "原记录", ExpenseSource.MANUAL)),
        )
        val settings = FakeSettingsStore(AppSettings())
        val service = BackupService(store, settings, BackupValidator())
        assertEquals(RestoreResult.Success, service.restoreJson(goodBackupJson()))
        assertEquals(listOf("备份记录"), store.expenses.map { it.note })
        assertEquals(9, store.categories.size)
        assertEquals(listOf("food", "transport", "shopping", "daily", "housing", "entertainment", "medical", "social", "other"), store.categories.map { it.builtinKey })
        assertEquals(ThemePreset.SLATE, settings.settings.themePreset)
        assertEquals(FontSizeSetting.LARGE, settings.settings.fontSize)
        assertEquals(listOf("午饭"), settings.settings.commonNotes)

        store.failNextReplace = true
        val replaceCountBefore = store.replaceCalls
        val settingsReplaceCountBefore = settings.replaceCalls
        val result = service.restoreJson(goodBackupJson().replace("\"note\":\"备份记录\"", "\"note\":\"不应写入\""))
        assertTrue(result is RestoreResult.Error)
        assertEquals(replaceCountBefore + 1, store.replaceCalls)
        assertEquals(settingsReplaceCountBefore, settings.replaceCalls)
        assertEquals(listOf("备份记录"), store.expenses.map { it.note })
        assertEquals(ThemePreset.SLATE, settings.settings.themePreset)
    }

    @Test fun restoreAcceptsVoicePendingAndCustomCategoryRecords() = runTest {
        val custom = BackupCategory(20L, null, "咖啡", "#1F55D6", -1, createdAt)
        val backup = goodBackup().let { b ->
            b.copy(
                counts = BackupCounts(categories = 10, expenses = 2),
                payload = b.payload.copy(
                    categories = b.payload.categories + custom,
                    expenses = b.payload.expenses + BackupExpense(
                        id = 9L,
                        amountCents = 2500,
                        refundedCents = 500,
                        merchant = null,
                        categoryId = null,
                        occurredAt = createdAt,
                        note = null,
                        source = "VOICE",
                        txnType = "PAYMENT",
                        app = null,
                        orderNo = null,
                        createdAt = createdAt,
                    ),
                ),
            )
        }
        val raw = compactJson.encodeToString(BackupFile.serializer(), backup)
        val store = FakeBackupStore(emptyList(), emptyList())
        val settings = FakeSettingsStore(AppSettings())
        val service = BackupService(store, settings, BackupValidator())
        assertEquals(RestoreResult.Success, service.restoreJson(raw))
        val restored = store.expenses.first { it.id == 9L }
        assertEquals(ExpenseSource.VOICE, restored.source)
        assertEquals(null, restored.categoryId)
        assertEquals(2500, restored.amountCents)
        assertEquals(500, restored.refundedCents)
        assertEquals("咖啡", store.categories.first { it.id == 20L }.name)
        assertEquals(null, store.categories.first { it.id == 20L }.builtinKey)
    }

    @Test fun backupSettingsPreservesOnboardingCompletedFieldNotInBackup() = runTest {
        val store = FakeBackupStore(emptyList(), emptyList())
        val settings = FakeSettingsStore(AppSettings(onboardingCompleted = true))
        val service = BackupService(store, settings, BackupValidator())
        assertEquals(RestoreResult.Success, service.restoreJson(goodBackupJson()))
        assertEquals(true, settings.settings.onboardingCompleted)
        assertEquals(ThemePreset.SLATE, settings.settings.themePreset)
    }

    @Test fun validatorRejectsInvalidBackupsWithChineseMessages() {
        val json = goodBackupJson()
        val cases: List<Pair<String, String>> = listOf(
            "未知字段" to json.replaceFirst("{", "{\"extra\":1,"),
            "缺少字段" to json.replace("\"appVersionName\":\"1.0.0\",", ""),
            "未知来源" to json.replace("\"source\":\"MANUAL\"", "\"source\":\"AUTO_NOTIFICATION\""),
            "版本 0" to json.replace("\"schemaVersion\":1", "\"schemaVersion\":0"),
            "版本 -1" to json.replace("\"schemaVersion\":1", "\"schemaVersion\":-1"),
            "版本 2" to json.replace("\"schemaVersion\":1", "\"schemaVersion\":2"),
            "counts 不一致" to json.replace("\"counts\":{\"categories\":9,\"expenses\":1}", "\"counts\":{\"categories\":9,\"expenses\":2}"),
            "分类数量不一致" to json.replace("\"counts\":{\"categories\":9,\"expenses\":1}", "\"counts\":{\"categories\":8,\"expenses\":1}"),
            "缺少内置分类" to json.replace("\"builtinKey\":\"food\"", "\"builtinKey\":null"),
            "内置分类重复" to json.replace("\"builtinKey\":\"transport\"", "\"builtinKey\":\"food\""),
            "未知内置分类键" to json.replace("\"builtinKey\":\"food\"", "\"builtinKey\":\"unknown\""),
            "内置分类键为空串" to json.replace("\"builtinKey\":\"food\"", "\"builtinKey\":\"\""),
            "分类 id 重复" to json.replace("\"id\":2,\"builtinKey\":\"transport\"", "\"id\":1,\"builtinKey\":\"transport\""),
            "分类 id 非正" to json.replace("\"id\":1,\"builtinKey\":\"food\"", "\"id\":0,\"builtinKey\":\"food\""),
            "分类名为空" to json.replace("\"name\":\"餐饮\"", "\"name\":\"  \""),
            "分类名过长" to json.replace("\"name\":\"餐饮\"", "\"name\":\"一二三四五六七八九\""),
            "分类名重复" to json.replace("\"name\":\"交通\"", "\"name\":\"餐饮\""),
            "分类名为待分类" to json.replace("\"name\":\"餐饮\"", "\"name\":\"待分类\""),
            "颜色非法" to json.replace("\"color\":\"#C07A4E\"", "\"color\":\"FF8A4C\""),
            "颜色非法位数" to json.replace("\"color\":\"#C07A4E\"", "\"color\":\"#C07A4E1\""),
            "金额非正" to json.replace("\"amountCents\":500", "\"amountCents\":0"),
            "退款超过金额" to json.replace("\"refundedCents\":0", "\"refundedCents\":501"),
            "退款为负" to json.replace("\"refundedCents\":0", "\"refundedCents\":-1"),
            "分类引用不存在" to json.replace("\"categoryId\":1", "\"categoryId\":999"),
            "交易类型非法" to json.replace("\"txnType\":\"PAYMENT\"", "\"txnType\":\"TRANSFER\""),
            "app 非空" to json.replaceFirst("\"app\":null", "\"app\":\"wechat\""),
            "orderNo 非空" to json.replaceFirst("\"orderNo\":null", "\"orderNo\":\"O-1\""),
            "merchant 非空" to json.replaceFirst("\"merchant\":null", "\"merchant\":\"店\""),
            "记录 id 非正" to json.replace("\"id\":1,\"amountCents\":500", "\"id\":0,\"amountCents\":500"),
            "主题设置非法" to json.replace("\"themeSetting\":\"LIGHT\"", "\"themeSetting\":\"NEON\""),
            "主题预设非法" to json.replace("\"themePreset\":\"slate\"", "\"themePreset\":\"blue\""),
            "字号设置非法" to json.replace("\"fontSize\":\"large\"", "\"fontSize\":\"huge\""),
            "常用分类数量过小" to json.replace("\"commonCategoryCount\":6", "\"commonCategoryCount\":2"),
            "常用分类数量过大" to json.replace("\"commonCategoryCount\":6", "\"commonCategoryCount\":10"),
            "常用备注过多" to json.replace("\"commonNotes\":[\"午饭\"]", "\"commonNotes\":[" + (1..11).joinToString(",") { "\"n$it\"" } + "]"),
        )
        val validator = BackupValidator()
        cases.forEach { (name, raw) ->
            val result = validator.validate(raw)
            assertTrue("应拒绝: $name，实际结果: $result", result is ValidationResult.Invalid)
            val message = (result as ValidationResult.Invalid).message
            assertTrue("错误文案应为中文: $name -> $message", message.any { it.code in 0x4E00..0x9FFF })
        }
        val ok = validator.validate(json)
        assertTrue(ok is ValidationResult.Valid)
        assertEquals(9, (ok as ValidationResult.Valid).backup.payload.categories.size)
        assertTrue(validator.validate(json, currentSchemaVersion = 2) is ValidationResult.Invalid)
    }

    @Test fun exportJsonProducesValidBackupWithCountsAndSettings() = runTest {
        val categories = backupCategories().map { c ->
            Category(c.id, c.builtinKey, c.name, c.color, c.sortOrder, c.createdAt)
        } + Category(20L, null, "咖啡", "#1F55D6", -1, createdAt)
        val expenses = listOf(
            exp(7, 1234, 20L, "2026-12-25T08:12+08:00", "拿铁", ExpenseSource.MANUAL, refundedCents = 34),
            exp(8, 800, null, "2026-12-24T09:00+08:00", null, ExpenseSource.VOICE),
        )
        val store = FakeBackupStore(categories, expenses)
        val settings = FakeSettingsStore(
            AppSettings(
                themeSetting = ThemeSetting.DARK,
                themePreset = ThemePreset.SLATE,
                fontSize = FontSizeSetting.LARGE,
                commonCategoryCount = 5,
                commonNotes = listOf("午饭", "晚饭"),
                searchEnabled = false,
                directVoiceSave = true,
                autoCheckUpdate = false,
                onboardingCompleted = true,
            ),
        )
        val fixedClock = Instant.parse("2026-12-29T10:00:00Z")
        val service = BackupService(store, settings, BackupValidator(), clock = { fixedClock })
        val exported = service.exportJson("1.0.0")

        assertTrue(exported.contains("\"schemaVersion\": 1"))
        assertTrue(exported.contains("\"appVersionName\": \"1.0.0\""))
        assertTrue(exported.contains("\"exportedAt\": \"2026-12-29T10:00:00Z\""))
        assertTrue(exported.contains("\"counts\": {"))
        assertTrue(exported.contains("\"categories\": 10"))
        assertTrue(exported.contains("\"themeSetting\": \"DARK\""))
        assertTrue(exported.contains("\"themePreset\": \"slate\""))
        assertTrue(exported.contains("\"fontSize\": \"large\""))
        assertTrue(exported.contains("\"commonNotes\": ["))
        assertTrue(exported.contains("\n")) // prettyPrint 输出多行
        assertTrue(!exported.contains("onboardingCompleted"))
        assertTrue(!exported.contains("capture"))

        val validation = BackupValidator().validate(exported)
        assertTrue(validation is ValidationResult.Valid)
        val backup = (validation as ValidationResult.Valid).backup
        assertEquals(1, backup.schemaVersion)
        assertEquals(10, backup.counts.categories)
        assertEquals(2, backup.counts.expenses)
        assertEquals(listOf(7L, 8L), backup.payload.expenses.map { it.id })
        assertEquals("VOICE", backup.payload.expenses.first { it.id == 8L }.source)
        assertEquals(null, backup.payload.expenses.first { it.id == 8L }.categoryId)
        assertEquals("slate", backup.payload.settings.themePreset)
        assertEquals("large", backup.payload.settings.fontSize)
        assertEquals("DARK", backup.payload.settings.themeSetting)
        assertEquals(5, backup.payload.settings.commonCategoryCount)
        assertEquals(listOf("午饭", "晚饭"), backup.payload.settings.commonNotes)
        assertEquals(false, backup.payload.settings.searchEnabled)
        assertEquals(true, backup.payload.settings.directVoiceSave)
        assertEquals(false, backup.payload.settings.autoCheckUpdate)
        assertEquals(1234, backup.payload.expenses.first { it.id == 7L }.amountCents)
        assertEquals(34, backup.payload.expenses.first { it.id == 7L }.refundedCents)
        assertEquals("拿铁", backup.payload.expenses.first { it.id == 7L }.note)

        // 导出结果可被新的服务完整恢复
        val targetStore = FakeBackupStore(emptyList(), emptyList())
        val targetSettings = FakeSettingsStore(AppSettings())
        val target = BackupService(targetStore, targetSettings, BackupValidator())
        assertEquals(RestoreResult.Success, target.restoreJson(exported))
        assertEquals(categories, targetStore.categories)
        assertEquals(expenses, targetStore.expenses)
        assertEquals(settings.settings.copy(onboardingCompleted = false), targetSettings.settings)
    }

    private fun openDatabase(): AppDatabase =
        Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(createdAt))
            .allowMainThreadQueries()
            .build()

    @Test fun roomBackupStoreRoundTripClearsReservedTablesAndPreservesIds() = runTest {
        val db = openDatabase()
        try {
            val originalCategories = db.categoryDao().getAll()
            val transportId = db.categoryDao().getByBuiltinKey("transport")!!.id
            db.categoryRuleDao().insert(
                CategoryRuleEntity(matchType = "MERCHANT", matchKey = "瑞幸", action = "ASSIGN", categoryId = transportId, updatedAt = 1L),
            )
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO capture_logs (source, rawText, outcome, createdAt) VALUES ('NOTIFICATION', '原始文本', 'SKIPPED', 1)",
            )
            val store = RoomBackupStore(db)

            val (cats, exps) = store.readAll()
            assertEquals(9, cats.size)
            assertEquals(listOf("food", "transport", "shopping", "daily", "housing", "entertainment", "medical", "social", "other"), cats.map { it.builtinKey })
            assertEquals(emptyList<Expense>(), exps)

            val settings = FakeSettingsStore(AppSettings())
            val service = BackupService(store, settings, BackupValidator())
            assertEquals(RestoreResult.Success, service.restoreJson(goodBackupJson()))

            val raw = db.openHelper.readableDatabase
            assertEquals(0, raw.query("SELECT COUNT(*) FROM category_rules").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(0, raw.query("SELECT COUNT(*) FROM capture_logs").use { it.moveToFirst(); it.getInt(0) })
            val (restoredCats, restoredExps) = store.readAll()
            assertEquals(backupCategories().map { c ->
                Category(c.id, c.builtinKey, c.name, c.color, c.sortOrder, c.createdAt)
            }, restoredCats)
            assertEquals(listOf("备份记录"), restoredExps.map { it.note })
            assertEquals(ExpenseSource.MANUAL, restoredExps.first().source)
            assertEquals(TxnType.PAYMENT, restoredExps.first().txnType)
            assertEquals(1L, restoredExps.first().categoryId)
            assertEquals(ThemePreset.SLATE, settings.settings.themePreset)

            // 再次导出应与恢复的数据一致
            val exported = service.exportJson("1.0.0")
            val validated = BackupValidator().validate(exported)
            assertTrue(validated is ValidationResult.Valid)
            val backup = (validated as ValidationResult.Valid).backup
            assertEquals(9, backup.payload.categories.size)
            assertEquals(1, backup.payload.expenses.size)
            assertEquals("备份记录", backup.payload.expenses.first().note)
            assertEquals(backupCategories().map { it.id }, backup.payload.categories.map { it.id })
            assertEquals(originalCategories.size, restoredCats.size)
        } finally {
            db.close()
        }
    }

    @Test fun roomBackupStoreNormalizesLegacyCategoryColorsOnRestore() = runTest {
        val db = openDatabase()
        try {
            val store = RoomBackupStore(db)
            val legacy = listOf(
                Category(1L, "food", "餐饮", "#FF8A4C", 0, 1L),
                Category(20L, null, "咖啡", "#8B5CF6", -1, 1L),
                Category(21L, null, "手选", "#123456", -2, 1L),
            )
            store.replaceAll(legacy, emptyList())
            val restored = store.readAll().first
            assertEquals(listOf("#123456", "#8578BE", "#C07A4E"), restored.map { it.colorHex })
        } finally {
            db.close()
        }
    }

    @Test fun roomBackupStoreRollsBackWholeTransactionOnConstraintFailure() = runTest {
        val db = openDatabase()
        try {
            val store = RoomBackupStore(db)
            val foodId = db.categoryDao().getByBuiltinKey("food")!!.id
            val existingExpenseId = db.expenseDao().insert(
                com.jianji.ledger.data.local.ExpenseEntity(
                    amountCents = 500,
                    categoryId = foodId,
                    occurredAt = 1_000L,
                    note = "原记录",
                    source = "MANUAL",
                    createdAt = 1_000L,
                ),
            )
            db.categoryRuleDao().insert(
                CategoryRuleEntity(matchType = "MERCHANT", matchKey = "瑞幸", action = "ASSIGN", categoryId = foodId, updatedAt = 1L),
            )
            db.openHelper.writableDatabase.execSQL(
                "INSERT INTO capture_logs (source, rawText, outcome, createdAt) VALUES ('NOTIFICATION', '原始文本', 'SKIPPED', 1)",
            )
            val categoriesBefore = db.categoryDao().getAll()

            // 分类全部合法，但记录引用了不存在的分类，插入时触发 FK 约束失败
            val validCategories = backupCategories().map { c ->
                Category(c.id, c.builtinKey, c.name, c.color, c.sortOrder, c.createdAt)
            }
            val badExpenses = listOf(
                Expense(
                    id = 1L,
                    amountCents = 500,
                    refundedCents = 0,
                    categoryId = 999L,
                    occurredAt = 2_000L,
                    note = "新记录",
                    source = ExpenseSource.MANUAL,
                    createdAt = 2_000L,
                ),
            )
            var failed = false
            try {
                store.replaceAll(validCategories, badExpenses)
            } catch (expected: Exception) {
                failed = true
            }
            assertTrue("应因外键约束失败", failed)
            assertEquals(categoriesBefore, db.categoryDao().getAll())
            assertEquals(existingExpenseId, db.expenseDao().getById(existingExpenseId)!!.id)
            assertEquals("原记录", db.expenseDao().getById(existingExpenseId)!!.note)
            assertEquals(1, db.expenseDao().getAll().size)
            assertEquals(1, db.categoryRuleDao().count())
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM capture_logs").use {
                it.moveToFirst()
                assertEquals(1, it.getInt(0))
            }
        } finally {
            db.close()
        }
    }
}
