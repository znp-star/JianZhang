package com.jianji.ledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jianji.ledger.AppContainer
import com.jianji.ledger.BuildConfig
import com.jianji.ledger.data.CsvExporter
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.domain.MoneyFormat
import com.jianji.ledger.ui.add.AddEditSheet
import com.jianji.ledger.ui.add.AddEditViewModel
import com.jianji.ledger.ui.auto.AutoPlaceholderScreen
import com.jianji.ledger.ui.category.CategoryManageSheet
import com.jianji.ledger.ui.category.CategoryManageViewModel
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.components.colorFromHex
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
import com.jianji.ledger.ui.settings.UpdateUiState
import com.jianji.ledger.ui.settings.UpdateViewModel
import com.jianji.ledger.ui.settings.formatSize
import com.jianji.ledger.ui.stats.StatsScreen
import com.jianji.ledger.ui.stats.StatsViewModel
import com.jianji.ledger.ui.theme.JianZhangTheme
import com.jianji.ledger.ui.theme.LocalThemePalette
import com.jianji.ledger.update.UpdateInfo
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest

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
    val appVersionName = BuildConfig.VERSION_NAME
    val updateViewModel: UpdateViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                UpdateViewModel(
                    checker = container.updateChecker,
                    downloader = container.apkDownloader,
                    verifier = container.apkVerifier,
                    installer = container.apkInstaller,
                    cacheDir = container.updateCacheDir,
                    appVersionName = appVersionName,
                )
            }
        },
    )

    // 启动自动检查：直接读取仓库真实存储值，仅在首次进入时触发一次；关闭时不发起任何请求。
    var startupCheckDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (startupCheckDone) return@LaunchedEffect
        val storedSettings = container.settingsRepository.settings.first()
        startupCheckDone = true
        updateViewModel.checkOnStartupIfEnabled(storedSettings.autoCheckUpdate)
    }

    JianZhangTheme(settings) {
        var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var overlay by remember { mutableStateOf<AppOverlay?>(null) }
        var showAddEditSheet by remember { mutableStateOf(false) }
        var showPendingPicker by remember { mutableStateOf(false) }
        var showCategoryManage by remember { mutableStateOf(false) }
        var showPrivacy by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }
        val appScope = rememberCoroutineScope()
        val directSaveOutcome by addEditViewModel.directSaveOutcome.collectAsStateWithLifecycle()
        val updateState by updateViewModel.state.collectAsStateWithLifecycle()

        // 主界面支持左右滑动切换：首页 ↔ 自动记账 ↔ 统计 ↔ 设置。
        val pagerState = rememberPagerState(
            initialPage = tab.ordinal,
            pageCount = { MainTab.entries.size },
        )
        val selectTab: (MainTab) -> Unit = { nextTab ->
            if (nextTab == MainTab.STATS && tab != MainTab.STATS) {
                homeViewModel.uiState.value?.month?.let { statsViewModel.jumpToMonth(it) }
            }
            tab = nextTab
            if (pagerState.currentPage != nextTab.ordinal || pagerState.isScrollInProgress) {
                appScope.launch { pagerState.animateScrollToPage(nextTab.ordinal) }
            }
        }
        LaunchedEffect(pagerState) {
            // 用 currentPage（越过中线即更新）而不是 settledPage（回弹动画结束才更新），
            // 让底部导航选中态随着滑动同步切换，而不是等页面完全停稳后才延迟跳过去。
            snapshotFlow { pagerState.currentPage }.collectLatest { page ->
                val currentTab = MainTab.entries[page]
                if (currentTab == MainTab.STATS && tab != MainTab.STATS) {
                    homeViewModel.uiState.value?.month?.let { statsViewModel.jumpToMonth(it) }
                }
                tab = currentTab
            }
        }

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

        // 手动检查确认已是最新版本：用应用级 Snackbar 提示并立即复位状态，避免弹层滞留。
        LaunchedEffect(updateState) {
            if (updateState is UpdateUiState.UpToDate) {
                updateViewModel.dismissDialog()
                appScope.launch {
                    snackbarHostState.showSnackbar("已是最新版本")
                }
            }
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
        val openStats: () -> Unit = { selectTab(MainTab.STATS) }

        BackHandler(enabled = overlay != null) {
            overlay = null
        }

        val palette = LocalThemePalette.current
        val backgroundBrush = Brush.verticalGradient(
            listOf(
                colorFromHex(palette.backgroundGradientStartHex),
                colorFromHex(palette.backgroundGradientMidHex),
                colorFromHex(palette.backgroundGradientEndHex),
            ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundBrush),
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (overlay == null) {
                        AppBottomBar(
                            selected = tab,
                            onSelect = { nextTab -> selectTab(nextTab) },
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
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            when (MainTab.entries[page]) {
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
                                        selectTab(MainTab.HOME)
                                    },
                                    onOpenDateView = { month -> overlay = AppOverlay.DateView(month) },
                                    onEdit = openEditSheet,
                                )
                                MainTab.SETTINGS -> SettingsScreen(
                                    viewModel = settingsViewModel,
                                    updateViewModel = updateViewModel,
                                    appVersionName = appVersionName,
                                    onOpenCategoryManage = { showCategoryManage = true },
                                    onOpenPrivacy = { showPrivacy = true },
                                )
                            }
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

        // 更新弹窗位于应用顶层，任意 Tab/弹层上都会显示。
        UpdateDialogs(state = updateState, viewModel = updateViewModel)
    }
}

private const val UNDO_SNACKBAR_TIMEOUT_MS = 5_000L

@Composable
private fun UpdateDialogs(
    state: UpdateUiState,
    viewModel: UpdateViewModel,
) {
    when (state) {
        UpdateUiState.Idle,
        UpdateUiState.Checking,
        UpdateUiState.UpToDate,
        -> Unit
        is UpdateUiState.Available -> AvailableUpdateDialog(
            info = state.info,
            onDismiss = viewModel::dismissDialog,
            onUpdate = viewModel::startDownload,
        )
        is UpdateUiState.Downloading -> DownloadingUpdateDialog(
            state = state,
            onCancel = viewModel::cancelDownload,
        )
        is UpdateUiState.ReadyToInstall -> ReadyToInstallUpdateDialog(
            state = state,
            viewModel = viewModel,
        )
        is UpdateUiState.Error -> UpdateErrorDialog(
            message = state.message,
            onDismiss = viewModel::dismissDialog,
        )
    }
}

@Composable
private fun AvailableUpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val noteLines = remember(info.notes) {
        info.notes.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "发现新版本 v${info.versionName}",
                color = colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                noteLines.forEach { line ->
                    Text(
                        text = line,
                        color = colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                }
                if (noteLines.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = "安装包约 ${formatSize(info.apkSizeBytes)} · 来自 GitHub Releases",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onUpdate) {
                Text(
                    text = "立即更新",
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "稍后",
                    color = colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun DownloadingUpdateDialog(
    state: UpdateUiState.Downloading,
    onCancel: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val total = state.totalBytes.coerceAtLeast(1L)
    val percent = ((state.downloadedBytes * 100.0) / total).toInt().coerceIn(0, 100)
    AlertDialog(
        // 下载中禁止点击外部或返回键关闭，只能通过“取消”结束。
        onDismissRequest = {},
        containerColor = colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "正在下载 v${state.info.versionName}",
                color = colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "$percent% · 正在下载安装包（约 ${formatSize(state.info.apkSizeBytes)}）",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) {
                Text(
                    text = "取消",
                    color = colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun ReadyToInstallUpdateDialog(
    state: UpdateUiState.ReadyToInstall,
    viewModel: UpdateViewModel,
) {
    val colorScheme = MaterialTheme.colorScheme
    var showPermissionGuide by remember(state) { mutableStateOf(false) }
    if (showPermissionGuide) {
        AlertDialog(
            onDismissRequest = { showPermissionGuide = false },
            containerColor = colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "需要允许“安装未知应用”才能完成更新",
                    color = colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text(
                    text = "请前往系统设置，在“安装未知应用”中为“简账”开启该权限，返回后再次点击“安装更新”。",
                    color = colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionGuide = false
                        viewModel.openUnknownSourcesSettings()
                    },
                ) {
                    Text(
                        text = "去设置",
                        color = colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionGuide = false }) {
                    Text(
                        text = "取消",
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    } else {
        AlertDialog(
            // 安装前保持弹窗，由“稍后安装”或系统安装器接管。
            onDismissRequest = {},
            containerColor = colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "下载完成",
                    color = colorScheme.onSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "100% · 安装包已下载完成，可以安装了",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    Text(
                        text = "v${state.info.versionName} · ${formatSize(state.info.apkSizeBytes)}",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!viewModel.canInstallUnknownSources()) {
                            showPermissionGuide = true
                        } else {
                            viewModel.installDownloaded()
                        }
                    },
                ) {
                    Text(
                        text = "安装更新",
                        color = colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDialog) {
                    Text(
                        text = "稍后安装",
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

@Composable
private fun UpdateErrorDialog(
    message: String,
    onDismiss: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = updateErrorTitle(message),
                color = colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        },
        text = {
            Text(
                text = message,
                color = colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "知道了",
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
    )
}

private fun updateErrorTitle(message: String): String = when {
    message.contains("连接更新服务") || message.contains("更新信息") -> "检查更新失败"
    message.contains("下载") -> "下载失败"
    message.contains("校验") -> "安装包校验失败"
    message.contains("安装器") || message.contains("安装权限") -> "无法安装更新"
    else -> "更新失败"
}

