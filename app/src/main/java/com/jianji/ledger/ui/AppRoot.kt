package com.jianji.ledger.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jianji.ledger.AppContainer
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.ui.add.AddEditSheet
import com.jianji.ledger.ui.add.AddEditViewModel
import com.jianji.ledger.ui.auto.AutoPlaceholderScreen
import com.jianji.ledger.ui.components.HomeFilter
import com.jianji.ledger.ui.dateview.DateViewScreen
import com.jianji.ledger.ui.home.HomeScreen
import com.jianji.ledger.ui.home.HomeViewModel
import com.jianji.ledger.ui.pending.PendingPickerSheet
import com.jianji.ledger.ui.pending.PendingPickerViewModel
import com.jianji.ledger.ui.stats.StatsScreen
import com.jianji.ledger.ui.stats.StatsViewModel
import com.jianji.ledger.ui.theme.JianZhangTheme
import java.time.YearMonth

enum class MainTab { HOME, AUTO, STATS, SETTINGS }

sealed interface AppOverlay {
    data object Search : AppOverlay
    data class DateView(val month: YearMonth) : AppOverlay
}

@Composable
fun AppRoot(container: AppContainer) {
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

    JianZhangTheme(settings) {
        var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var overlay by remember { mutableStateOf<AppOverlay?>(null) }
        var showAddEditSheet by remember { mutableStateOf(false) }
        var showPendingPicker by remember { mutableStateOf(false) }

        val openAddSheet: () -> Unit = {
            addEditViewModel.startNew()
            showAddEditSheet = true
        }
        val openEditSheet: (Long) -> Unit = { id ->
            addEditViewModel.startEdit(id)
            showAddEditSheet = true
        }

        BackHandler(enabled = overlay != null) {
            overlay = null
        }

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (overlay == null) {
                        AppBottomBar(
                            selected = tab,
                            onSelect = { tab = it },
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
                                onSearch = { overlay = AppOverlay.Search },
                                onAdd = openAddSheet,
                                onOpenStats = { tab = MainTab.STATS },
                                onEdit = openEditSheet,
                                onPickPending = { showPendingPicker = true },
                                onClearFilter = { homeViewModel.setFilter(HomeFilter.All) },
                            )
                            MainTab.AUTO -> AutoPlaceholderScreen(onAdd = openAddSheet)
                            MainTab.STATS -> StatsScreen(
                                viewModel = statsViewModel,
                                onSelectFilter = { filter ->
                                    homeViewModel.setFilter(filter)
                                    tab = MainTab.HOME
                                },
                                onOpenDateView = { month -> overlay = AppOverlay.DateView(month) },
                                onEdit = openEditSheet,
                            )
                            MainTab.SETTINGS -> TabPlaceholder("设置")
                        }
                    } else {
                        when (currentOverlay) {
                            AppOverlay.Search -> OverlayPlaceholder(label = "搜索")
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
        }
    }
}

@Composable
private fun TabPlaceholder(label: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OverlayPlaceholder(label: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
