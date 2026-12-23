package com.ytsaver.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ytsaver.app.R
import com.ytsaver.app.data.model.DownloadStatus
import com.ytsaver.app.ui.screens.AppearanceScreen
import com.ytsaver.app.ui.screens.DetailQualityScreen
import com.ytsaver.app.ui.screens.HistoryScreen
import com.ytsaver.app.ui.screens.HomeScreen
import com.ytsaver.app.ui.screens.OnboardingScreen
import com.ytsaver.app.ui.screens.PlaylistScreen
import com.ytsaver.app.ui.screens.QueueScreen
import com.ytsaver.app.ui.screens.SettingsScreen
import com.ytsaver.app.ui.theme.YtSaverTheme
import com.ytsaver.app.ui.viewmodel.AnalysisUiState
import com.ytsaver.app.ui.viewmodel.MainViewModel

private enum class MainTab(val titleRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Rounded.Home),
    QUEUE(R.string.nav_queue, Icons.Rounded.QueueMusic),
    HISTORY(R.string.nav_history, Icons.Rounded.History),
    APPEARANCE(R.string.nav_appearance, Icons.Rounded.Palette),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings)
}

@Composable
fun YtSaverApp(
    viewModel: MainViewModel,
    widthSizeClass: WindowWidthSizeClass
) {
    val context = LocalContext.current
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val clipboardUrl by viewModel.clipboardUrl.collectAsStateWithLifecycle()
    val oEmbedPreview by viewModel.oEmbedPreview.collectAsStateWithLifecycle()
    val analysisState by viewModel.analysisState.collectAsStateWithLifecycle()
    val previewState by viewModel.previewState.collectAsStateWithLifecycle()
    val queueTasks by viewModel.queueTasks.collectAsStateWithLifecycle()
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val uiMessage by viewModel.uiMessage.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingAppUpdate.collectAsStateWithLifecycle()
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var localToastMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uiMessage) {
        val msg = uiMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeUiMessage()
        }
    }

    LaunchedEffect(localToastMessage) {
        val msg = localToastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            localToastMessage = null
        }
    }

    // Automatically focus Home tab if an incoming Share link is being analyzed
    LaunchedEffect(analysisState) {
        if (analysisState is AnalysisUiState.Loading ||
            analysisState is AnalysisUiState.SingleReady ||
            analysisState is AnalysisUiState.PlaylistReady
        ) {
            currentTab = MainTab.HOME
        }
    }

    val activeQueueCount = remember(queueTasks) {
        queueTasks.count {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PROCESSING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.WAITING_WIFI
        }
    }

    YtSaverTheme(appearance = appearance) {
        if (!userSettings.onboardingCompleted) {
            OnboardingScreen(onFinished = { viewModel.completeOnboarding() })
            return@YtSaverTheme
        }

        val useNavigationRail = widthSizeClass != WindowWidthSizeClass.Compact
        val accent = Color(appearance.accentColorArgb)
        val surface = Color(appearance.surfaceColorArgb).copy(alpha = 0.94f)
        val textColor = Color(appearance.textColorArgb)

        Scaffold(
            containerColor = Color(appearance.backgroundColorArgb),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(containerColor = surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == MainTab.QUEUE && activeQueueCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$activeQueueCount") } }) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                    }
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = accent,
                                    selectedTextColor = accent,
                                    indicatorColor = accent.copy(alpha = 0.18f),
                                    unselectedIconColor = textColor.copy(alpha = 0.65f),
                                    unselectedTextColor = textColor.copy(alpha = 0.65f)
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == MainTab.QUEUE && activeQueueCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$activeQueueCount") } }) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                    }
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = accent,
                                    selectedTextColor = accent,
                                    indicatorColor = accent.copy(alpha = 0.18f),
                                    unselectedIconColor = textColor.copy(alpha = 0.65f),
                                    unselectedTextColor = textColor.copy(alpha = 0.65f)
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(appearance.backgroundColorArgb))
                ) {
                    when (currentTab) {
                        MainTab.HOME -> {
                            when (val state = analysisState) {
                                is AnalysisUiState.SingleReady -> {
                                    DetailQualityScreen(
                                        video = state.video,
                                        requestKey = state.requestKey,
                                        previewState = previewState,
                                        onBack = { viewModel.clearAnalysis() },
                                        onLoadPreview = {
                                            viewModel.loadPreview(state.video, forceFallbackFetch = false)
                                        },
                                        onReloadPreviewFallback = {
                                            viewModel.loadPreview(state.video, forceFallbackFetch = true)
                                        },
                                        onSaveThumbnail = { viewModel.saveVideoThumbnail(state.video) },
                                        onDownload = { type, quality, noWm, isFrag, startS, endS, preciseCut, subLang, embedSubs ->
                                            viewModel.enqueueSingleDownload(
                                                video = state.video,
                                                outputType = type,
                                                selectedQuality = quality,
                                                tiktokNoWatermark = noWm,
                                                isFragment = isFrag,
                                                fragmentStartSec = startS,
                                                fragmentEndSec = endS,
                                                preciseFragmentCut = preciseCut,
                                                subtitleLang = subLang,
                                                embedSubtitles = embedSubs
                                            )
                                            currentTab = MainTab.QUEUE
                                        }
                                    )
                                }
                                is AnalysisUiState.PlaylistReady -> {
                                    PlaylistScreen(
                                        playlist = state.playlist,
                                        onBack = { viewModel.clearAnalysis() },
                                        onDownloadSelected = { entries, type, maxH ->
                                            viewModel.enqueuePlaylistDownloads(
                                                playlist = state.playlist,
                                                selectedEntries = entries,
                                                outputType = type,
                                                maxHeight = maxH
                                            )
                                            viewModel.clearAnalysis()
                                            currentTab = MainTab.QUEUE
                                        }
                                    )
                                }
                                else -> {
                                    HomeScreen(
                                        urlInput = urlInput,
                                        clipboardUrl = clipboardUrl,
                                        oEmbedPreview = oEmbedPreview,
                                        engineState = engineState,
                                        analysisState = state,
                                        onUrlChange = { viewModel.setUrlInput(it) },
                                        onAnalyze = { viewModel.analyzeUrl(it) },
                                        onDismissError = { viewModel.clearAnalysis() }
                                    )
                                }
                            }
                        }

                        MainTab.QUEUE -> {
                            QueueScreen(
                                tasks = queueTasks,
                                onPause = { viewModel.pauseTask(it) },
                                onResume = { viewModel.resumeTask(it) },
                                onCancel = { viewModel.cancelTask(it) },
                                onRetry = { viewModel.retryTask(it) },
                                onRemove = { viewModel.removeTask(it) },
                                onClearFinished = { viewModel.clearFinishedQueue() }
                            )
                        }

                        MainTab.HISTORY -> {
                            HistoryScreen(
                                items = historyItems,
                                onDeleteItem = { item, deleteFile ->
                                    viewModel.removeHistoryItem(item, deleteFile)
                                }
                            )
                        }

                        MainTab.APPEARANCE -> {
                            AppearanceScreen(
                                appearance = appearance,
                                userSettings = userSettings,
                                onApplyPreset = { viewModel.applyThemePreset(it) },
                                onUpdateAppearance = { viewModel.updateAppearance(it) },
                                onSetScreenBackground = { key, uri -> viewModel.setScreenBackground(key, uri) },
                                onSetCustomLogo = { viewModel.setCustomLogo(it) },
                                onSetCustomHeader = { viewModel.setCustomHeader(it) },
                                onSetCustomButton = { viewModel.setCustomButton(it) },
                                onImportFont = { viewModel.importCustomFont(it) },
                                onSwitchAppIcon = { viewModel.switchAppIcon(it) },
                                onExportThemeJson = { viewModel.exportThemeJson() },
                                onImportThemeJson = { viewModel.importThemeJson(it) },
                                onResetDefault = { viewModel.resetAppearance() },
                                onNotify = { localToastMessage = it }
                            )
                        }

                        MainTab.SETTINGS -> {
                            SettingsScreen(
                                settings = userSettings,
                                engineState = engineState,
                                isCheckingUpdate = isCheckingUpdate,
                                updateCheckResult = updateCheckResult,
                                onUpdateSettings = { viewModel.updateUserSettings(it) },
                                onSetSafFolder = { uri, label -> viewModel.setSafFolder(uri, label) },
                                onUpdateEngineNow = { viewModel.updateEngineNow() },
                                onCheckAppUpdates = { viewModel.checkForAppUpdates() },
                                onDismissUpdateDialog = { viewModel.dismissUpdateDialog() }
                            )
                        }
                    }
                }
            }
        }
    }
}
