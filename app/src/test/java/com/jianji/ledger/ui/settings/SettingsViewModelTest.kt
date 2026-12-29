package com.jianji.ledger.ui.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.jianji.ledger.data.CategoryRepository
import com.jianji.ledger.data.SettingsRepository
import com.jianji.ledger.data.backup.BackupService
import com.jianji.ledger.data.backup.BackupValidator
import com.jianji.ledger.data.backup.RestoreResult
import com.jianji.ledger.data.backup.RoomBackupStore
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.domain.FontSizeSetting
import com.jianji.ledger.domain.ThemePreset
import com.jianji.ledger.domain.ThemeSetting
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: AppDatabase
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var dataStoreScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .addCallback(AppDatabase.seedCallback(1_700_000_000_000L))
            .allowMainThreadQueries()
            .build()
        dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        settingsRepo = SettingsRepository(
            PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { File(tempFolder.newFolder(), "settings.preferences_pb") },
            ),
        )
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        db.close()
        Dispatchers.resetMain()
    }

    private fun newVm(csvExporter: suspend () -> String = { "csv" }) = SettingsViewModel(
        settingsRepository = settingsRepo,
        categoryRepository = CategoryRepository(db),
        backupService = BackupService(RoomBackupStore(db), settingsRepo, BackupValidator()),
        csvExporter = csvExporter,
    )

    @Test
    fun commonCategoryOptionsAddTotalOnlyWhenNeeded() {
        val vm = newVm()
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9), vm.commonCategoryOptions(9))
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 11), vm.commonCategoryOptions(11))
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9), vm.commonCategoryOptions(6))
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9), vm.commonCategoryOptions(0))
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10), vm.commonCategoryOptions(10))
    }

    @Test
    fun themeAndTogglesPersist() = runTest {
        val vm = newVm()
        vm.setThemeSetting(ThemeSetting.DARK)
        vm.setThemePreset(ThemePreset.MONO)
        vm.setFontSize(FontSizeSetting.LARGE)
        vm.setCommonCategoryCount(8)
        vm.setSearchEnabled(false)
        vm.setDirectVoiceSave(true)
        vm.setAutoCheckUpdate(false)

        val s = vm.settings.first {
            it.themeSetting == ThemeSetting.DARK &&
                it.themePreset == ThemePreset.MONO &&
                it.fontSize == FontSizeSetting.LARGE &&
                it.commonCategoryCount == 8 &&
                !it.searchEnabled &&
                it.directVoiceSave &&
                !it.autoCheckUpdate
        }
        assertEquals(ThemeSetting.DARK, s.themeSetting)
        assertEquals(ThemePreset.MONO, s.themePreset)
        assertEquals(FontSizeSetting.LARGE, s.fontSize)
        assertEquals(8, s.commonCategoryCount)
        assertFalse(s.searchEnabled)
        assertTrue(s.directVoiceSave)
        assertFalse(s.autoCheckUpdate)

        // 设置已持久化到 DataStore，重新读取仓库也能看到相同结果。
        val persisted = settingsRepo.settings.first { it.themePreset == ThemePreset.MONO && it.fontSize == FontSizeSetting.LARGE }
        assertEquals(ThemeSetting.DARK, persisted.themeSetting)
        assertFalse(persisted.autoCheckUpdate)
    }

    @Test
    fun categoryCountReflectsSeededCategories() = runTest {
        val vm = newVm()
        assertEquals(9, vm.categoryCount.first { it == 9 })
        CategoryRepository(db).createCustom("咖啡", "#1F55D6")
        assertEquals(10, vm.categoryCount.first { it == 10 })
    }

    @Test
    fun restoreBackupDelegatesAndReportsError() = runTest {
        val result = newVm().restoreBackup("{bad")
        assertTrue(result is RestoreResult.Error)
    }

    @Test
    fun buildCsvAndBackupDelegateAndRoundTripRestoreSucceeds() = runTest {
        val vm = newVm(csvExporter = { "\uFEFFcsv-content" })
        assertEquals("\uFEFFcsv-content", vm.buildCsv())

        val json = vm.buildBackup("1.2.3")
        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"appVersionName\": \"1.2.3\""))
        assertTrue(json.contains("\"categories\": 9"))
        assertTrue(json.contains("\"expenses\": 0"))
        assertEquals(RestoreResult.Success, vm.restoreBackup(json))
    }
}
