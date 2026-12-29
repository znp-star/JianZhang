package com.jianji.ledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jianji.ledger.AppContainer
import com.jianji.ledger.data.CsvExporter
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.ui.add.AddEditSheet
import com.jianji.ledger.ui.add.AddEditViewModel
import com.jianji.ledger.ui.auto.AutoPlaceholderScreen
import com.jianji.ledger.ui.category.CategoryManageSheet
import com.jianji.ledger.ui.category.CategoryManageViewModel
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.dateview.DateViewScreen
import com.jianji.ledger.ui.home.HomeScreen
import com.jianji.ledger.ui.home.HomeViewModel
import com.jianji.ledger.ui.pending.PendingPickerSheet
import com.jianji.ledger.ui.pending.PendingPickerViewModel
import com.jianji.ledger.ui.privacy.PrivacySheet
import com.jianji.ledger.ui.search.SearchScreen
import com.jianji.ledger.ui.search.SearchViewModel
import com.jianji.ledger.ui.settings.SettingsScreen
import com.jianji.ledger.ui.settings.SettingsViewModel
import com.jianji.ledger.ui.stats.StatsScreen
import com.jianji.ledger.ui.stats.StatsViewModel
import com.jianji.ledger.ui.theme.JianZhangTheme
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class MainTab { HOME, AUTO, STATS, SETTINGS }

sealed interface AppOverlay {
    data object Search : AppOverlay
    data class DateView(val month: YearMonth) : AppOverlay
}

@Composable
fun AppRoot(
    container: AppContainer,
    pendingExpenseId: Long? = null,
    onPendingConsumed: () -> Unit = {},
) {
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val homeViewModel: HomeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    expenseRepository = container.expenseRepository,
                    categoryRepository = container.categoryRepository,
                    settingsRepository = container.settingsRepository,
                )
            }
        },
    )
    val addEditViewModel: AddEditViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                AddEditViewModel(
                    expenseRepository = container.expenseRepository,
                    categoryRepository = container.categoryRepository,
                    settingsRepository = container.settingsRepository,
                    speechRecognizer = container.speechRecognizer,
                    ensureVoiceReady = { container.ensureVoiceReady() },
                    pendingNotifier = container.pendingNotifier,
                )
            }
        },
    )
    val pendingPickerViewModel: PendingPickerViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                PendingPickerViewModel(
                    expenseRepository = container.expenseRepository,
                    categoryRepository = container.categoryRepository,
                    notifier = container.pendingNotifier,
                )
            }
        },
    )
    val statsViewModel: StatsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                StatsViewModel(
                    expenseRepository = container.expenseRepository,
                    categoryRepository = container.categoryRepository,
                )
            }
        },
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SearchViewModel(
                    expenseRepository = container.expenseRepository,
                    categoryRepository = container.categoryRepository,
                )
            }
        },
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    settingsRepository = container.settingsRepository,
                    categoryRepository = container.categoryRepository,
                    backupService = container.backupService,
                    csvExporter = {
                        withContext(Dispatchers.IO) {
                            CsvExporter.export(
                                expenses = container.expenseRepository.observeAll().first(),
                                categories = container.categoryRepository.observeAll().first(),
                            )
                        }
                    },
                )
            }
        },
    )
    val categoryManageViewModel: CategoryManageViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                CategoryManageViewModel(
                    categoryRepository = container.categoryRepository,
                    expenseRepository = container.expenseRepository,
                )
            }
        },
    )

    JianZhangTheme(settings) {
        var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var overlay by remember { mutableStateOf<AppOverlay?>(null) }
        var showAddEditSheet by remember { mutableStateOf(false) }
        var showPendingPicker by remember { mutableStateOf(false) }
        var showCategoryManage by remember { mutableStateOf(false) }
        var showPrivacy by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }
        val directSaveOutcome by addEditViewModel.directSaveOutcome.collectAsStateWithLifecycle()

        // 通知点击进入：打开待分类弹层并定位对应记录，消费后清空 Intent 状态。
        LaunchedEffect(pendingExpenseId) {
            val focusId = pendingExpenseId ?: return@LaunchedEffect
            pendingPickerViewModel.setFocusId(focusId)
            showPendingPicker = true
            onPendingConsumed()
        }

        // 语音直接入账成功：关闭记一笔弹层，展示约 5 秒可撤销提示；撤销后删除记录并取消待分类通知。
        LaunchedEffect(directSaveOutcome) {
            val outcome = directSaveOutcome ?: return@LaunchedEffect
            showAddEditSheet = false
            snackbarHostState.currentSnackbarData?.dismiss()
            val message = "已记一笔：${outcome.note ?: "未填写备注"} " +
                "${MoneyFormat.formatYuan(outcome.amountCents)} · " +
                "${outcome.categoryName ?: "待分类"}"
            val result = withTimeoutOrNull(UNDO_SNACKBAR_TIMEOUT_MS) {
                snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = "撤销",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (result == SnackbarResult.ActionPerformed) {
                addEditViewModel.undoDirectSave()
            } else if (result == null) {
                snackbarHostState.currentSnackbarData?.dismiss()
            }
            addEditViewModel.consumeDirectSaveOutcome()
        }

        val openAddSheet: () -> Unit = {
            addEditViewModel.startNew()
            showAddEditSheet = true
        }
        val openEditSheet: (Long) -> Unit = { id ->
            addEditViewModel.startEdit(id)
            showAddEditSheet = true
        }
        // 进入统计 Tab 时把首页当前所看月份同步给统计页（含首页月份文字、明细“统计 ›”与底部栏入口）。
        val openStats: () -> Unit = {
            homeViewModel.uiState.value?.month?.let { statsViewModel.jumpToMonth(it) }
            tab = MainTab.STATS
        }

        BackHandler(enabled = overlay != null) {
            overlay = null
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (overlay == null) {
                        AppBottomBar(
                            selected = tab,
                            onSelect = { nextTab ->
                                if (nextTab == MainTab.STATS) openStats() else tab = nextTab
                            },
                            onAdd = openAddSheet,
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    val currentOverlay = overlay
                    if (currentOverlay == null) {
                        when (tab) {
                            MainTab.HOME -> HomeScreen(
                                viewModel = homeViewModel,
                                searchEnabled = settings.searchEnabled,
                                onSearch = {
                                    searchViewModel.clearQuery()
                                    overlay = AppOverlay.Search
                                },
                                onAdd = openAddSheet,
                                onOpenStats = openStats,
                                onEdit = openEditSheet,
                                onPickPending = {
                                    pendingPickerViewModel.setFocusId(null)
                                    showPendingPicker = true
                                },
                                onClearFilter = { homeViewModel.setFilter(HomeFilter.All) },
                            )
                            MainTab.AUTO -> AutoPlaceholderScreen(onAdd = openAddSheet)
                            MainTab.STATS -> StatsScreen(
                                viewModel = statsViewModel,
                                onSelectFilter = { filter ->
                                    // 先同步首页到统计页当前月份（会清空筛选），再设置图例对应筛选，保证筛选不被清掉。
                                    statsViewModel.uiState.value?.month?.let { homeViewModel.jumpToMonth(it) }
                                    homeViewModel.setFilter(filter)
                                    tab = MainTab.HOME
                                },
                                onOpenDateView = { month -> overlay = AppOverlay.DateView(month) },
                                onEdit = openEditSheet,
                            )
                            MainTab.SETTINGS -> SettingsScreen(
                                viewModel = settingsViewModel,
                                appVersionName = "1.0.0",
                                onOpenCategoryManage = { showCategoryManage = true },
                                onOpenPrivacy = { showPrivacy = true },
                            )
                        }
                    } else {
                        when (currentOverlay) {
                            AppOverlay.Search -> SearchScreen(
                                viewModel = searchViewModel,
                                onClose = { overlay = null },
                                onEdit = { id ->
                                    // 先关闭搜索全屏页，再打开编辑弹层，保持 overlay 与弹层状态清晰。
                                    overlay = null
                                    openEditSheet(id)
                                },
                            )
                            is AppOverlay.DateView -> DateViewScreen(
                                month = currentOverlay.month,
                                viewModel = statsViewModel,
                                onClose = { overlay = null },
                                onEdit = openEditSheet,
                            )
                        }
                    }
                }
            }

            if (showAddEditSheet) {
                AddEditSheet(
                    viewModel = addEditViewModel,
                    onDismiss = { showAddEditSheet = false },
                    onSaved = { showAddEditSheet = false },
                )
            }

            if (showPendingPicker) {
                PendingPickerSheet(
                    viewModel = pendingPickerViewModel,
                    onDismiss = { showPendingPicker = false },
                    onEdit = { id ->
                        showPendingPicker = false
                        openEditSheet(id)
                    },
                )
            }

            if (showCategoryManage) {
                CategoryManageSheet(
                    viewModel = categoryManageViewModel,
                    commonCategoryCount = settings.commonCategoryCount,
                    onDismiss = { showCategoryManage = false },
                )
            }

            if (showPrivacy) {
                PrivacySheet(onDismiss = { showPrivacy = false })
            }
        }
    }
}

private const val UNDO_SNACKBAR_TIMEOUT_MS = 5_000L

