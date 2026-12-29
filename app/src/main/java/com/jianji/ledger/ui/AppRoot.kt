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
import com.jianji.ledger.AppContainer
import com.jianji.ledger.domain.AppSettings
import com.jianji.ledger.ui.auto.AutoPlaceholderScreen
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

    JianZhangTheme(settings) {
        var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }
        var overlay by remember { mutableStateOf<AppOverlay?>(null) }

        // Task 8 接入记一笔弹层，目前为空实现。
        val openAddSheet: () -> Unit = { }

        BackHandler(enabled = overlay != null) {
            overlay = null
        }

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
                        MainTab.HOME -> TabPlaceholder("月度")
                        MainTab.AUTO -> AutoPlaceholderScreen(onAdd = openAddSheet)
                        MainTab.STATS -> TabPlaceholder("统计")
                        MainTab.SETTINGS -> TabPlaceholder("设置")
                    }
                } else {
                    OverlayPlaceholder(
                        label = when (currentOverlay) {
                            AppOverlay.Search -> "搜索"
                            is AppOverlay.DateView ->
                                "${currentOverlay.month.year}年${currentOverlay.month.monthValue}月"
                        },
                    )
                }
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
