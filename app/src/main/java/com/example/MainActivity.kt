package com.example

import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.SavedItemEntity
import com.example.ui.components.BottomComposerBar
import com.example.ui.components.FeedGridSection
import com.example.ui.components.QueueSidebarPanel
import com.example.ui.components.TopStudioBar
import com.example.ui.screens.ClearQueueConfirmDialog
import com.example.ui.screens.DebugLogsSheet
import com.example.ui.screens.HelpGuideSheet
import com.example.ui.screens.ImageCacheSheet
import com.example.ui.screens.InfluencesSheet
import com.example.ui.screens.LightboxOverlay
import com.example.ui.screens.PickedBrowserSheet
import com.example.ui.screens.PromptsManagerSheet
import com.example.ui.screens.SaveToFolderPickerDialog
import com.example.ui.screens.SavedGallerySheet
import com.example.ui.screens.SessionManagerSheet
import com.example.ui.screens.SettingsSheet
import com.example.ui.screens.SpinOffDialog
import com.example.ui.screens.StyleStudioSheet
import com.example.ui.screens.TreeOverlayScreen
import com.example.ui.screens.VerificationOverlayHeader
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.CrimsonSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OptiHauntTheme
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.OptiHauntViewModel
import com.example.ui.viewmodel.StudioModal
import com.example.ui.viewmodel.clearDeepArchive
import com.example.ui.viewmodel.clearImageCache
import com.example.ui.viewmodel.createSavedFolder
import com.example.ui.viewmodel.createSavedFolderAndSave
import com.example.ui.viewmodel.deleteSavedFolder
import com.example.ui.viewmodel.deleteSavedItem
import com.example.ui.viewmodel.deleteSessionById
import com.example.ui.viewmodel.downloadTileImage
import com.example.ui.viewmodel.exportCurrentSessionJson
import com.example.ui.viewmodel.exportPickedJson
import com.example.ui.viewmodel.exportPickedTxt
import com.example.ui.viewmodel.exportPickedZip
import com.example.ui.viewmodel.exportSavedFolderZip
import com.example.ui.viewmodel.importSavedFolderZip
import com.example.ui.viewmodel.importSessionJson
import com.example.ui.viewmodel.loadSessionById
import com.example.ui.viewmodel.renameSavedFolder
import com.example.ui.viewmodel.saveSessionAs
import com.example.ui.viewmodel.selectAllPicked
import com.example.ui.viewmodel.setPickedSortMode
import com.example.ui.viewmodel.setPickedTab
import com.example.ui.viewmodel.setShowAntiInMarked
import com.example.ui.viewmodel.spinOffSession
import com.example.ui.viewmodel.toggleCacheItemPin
import com.example.ui.viewmodel.togglePickedSelection
import com.example.ui.viewmodel.updateSavedItem
import com.example.util.AppDebugLogger

class MainActivity : ComponentActivity() {

    private val viewModel: OptiHauntViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDebugLogger.i("Lifecycle", "MainActivity onCreate savedState=${savedInstanceState != null}")
        enableEdgeToEdge()
        setContent {
            OptiHauntTheme {
                OptiHauntStudioScreen(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppDebugLogger.i("Lifecycle", "MainActivity onResume")
        AppDebugLogger.refreshStorageAccessAndSync()
    }

    override fun onPause() {
        super.onPause()
        AppDebugLogger.i("Lifecycle", "MainActivity onPause")
    }

    override fun onDestroy() {
        AppDebugLogger.i("Lifecycle", "MainActivity onDestroy finishing=$isFinishing configChange=$isChangingConfigurations")
        super.onDestroy()
    }
}

@Composable
private fun OptiHauntStudioScreen(viewModel: OptiHauntViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cacheItems by viewModel.cacheItems.collectAsStateWithLifecycle()
    val deepItems by viewModel.deepArchiveItems.collectAsStateWithLifecycle()
    val savedFolders by viewModel.savedFolders.collectAsStateWithLifecycle()
    val savedItems by viewModel.savedItems.collectAsStateWithLifecycle()
    val namedSessions by viewModel.namedSessions.collectAsStateWithLifecycle()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val imageBridgeStatus by viewModel.imageBridgeStatus.collectAsStateWithLifecycle()
    val debugLogs by viewModel.debugLogs.collectAsStateWithLifecycle()
    val hasSharedLogsAccess by viewModel.hasSharedLogsAccess.collectAsStateWithLifecycle()
    val sharedLogsStatus by viewModel.sharedLogsStatus.collectAsStateWithLifecycle()
    val lastExitForensics by viewModel.lastExitForensics.collectAsStateWithLifecycle()

    LaunchedEffect(verificationState.active, verificationState.channel) {
        AppDebugLogger.i("VerifyUI", "overlay active=${verificationState.active} channel=${verificationState.channel}")
    }

    var savedBtnCenter by remember { mutableStateOf(Offset.Zero) }
    var pendingSavedExport by remember { mutableStateOf<List<SavedItemEntity>>(emptyList()) }
    var pendingImportFolderId by remember { mutableStateOf<String?>(null) }
    var pendingDownloadPath by remember { mutableStateOf<String?>(null) }

    // SAF Import / Export Launchers (Zero broad storage permissions)
    val exportPickedZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> uri?.let { viewModel.exportPickedZip(it) } }

    val exportPickedJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportPickedJson(it) } }

    val exportPickedTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { viewModel.exportPickedTxt(it) } }

    val exportSessionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportCurrentSessionJson(it) } }

    val importSessionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importSessionJson(it) } }

    val exportSavedZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null && pendingSavedExport.isNotEmpty()) {
            viewModel.exportSavedFolderZip(uri, pendingSavedExport)
        }
    }

    val importSavedZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val folderId = pendingImportFolderId
        if (uri != null && folderId != null) {
            viewModel.importSavedFolderZip(uri, folderId)
        }
    }

    val exportPngLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val path = pendingDownloadPath
        if (uri != null && path != null) {
            viewModel.downloadTileImage(uri, path)
        }
    }

    val exportLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let { viewModel.exportDebugReportToUri(it) } }

    val requestLegacyStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        viewModel.syncDebugLogsToSharedDir(showToastOnResult = true)
    }

    val grantLogsFolderAccess = {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val openedAppSpecific = runCatching {
                val intent = android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (!openedAppSpecific) {
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    )
                }
            }
        } else {
            requestLegacyStorageLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // Main Darkroom UI + Modals + Toast live at zIndex(0f) over the opaque ObsidianBg canvas
        Box(modifier = Modifier.fillMaxSize().background(ObsidianBg).zIndex(0f)) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTabletSplit = maxWidth >= 720.dp
            val columns = if (isTabletSplit) state.tileColumnsExpanded else state.tileColumnsCompact

            if (isTabletSplit) {
                // Tablet / Landscape: Persistent split pane with Prompt Queue docked on right
                Row(modifier = Modifier.fillMaxSize()) {
                    MainDarkroomColumn(
                        viewModel = viewModel,
                        state = state,
                        imageBridgeStatus = imageBridgeStatus,
                        isTabletSplit = true,
                        columns = columns,
                        savedBtnCenter = savedBtnCenter,
                        onSavedBtnPositioned = { savedBtnCenter = it },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    VerticalDivider(color = BorderSubtle)
                    QueueSidebarPanel(
                        state = state,
                        showCloseButton = false,
                        onCloseDrawer = {},
                        onAddManualPrompts = viewModel::onAddManualPrompts,
                        onEditPromptText = viewModel::onEditPromptText,
                        onDeletePrompt = viewModel::onDeletePrompt,
                        onPromptFocus = viewModel::onSidebarPromptFocus,
                        onPromptBlur = viewModel::onSidebarPromptBlur,
                        onRequestClearQueue = viewModel::requestClearQueue,
                        onEnqueueSteer = viewModel::onEnqueueSteer,
                        onMoveSteerChip = viewModel::onMoveSteerChip,
                        onRemoveSteerChip = viewModel::onRemoveSteerChip,
                        onBatchRuleChanged = viewModel::onBatchRuleChanged,
                        onPrefixChanged = viewModel::onPrefixChanged,
                        onSuffixChanged = viewModel::onSuffixChanged,
                        modifier = Modifier.width(340.dp).fillMaxHeight()
                    )
                }
            } else {
                // Phone: Right-side collapsible ModalNavigationDrawer for Prompt Queue
                val drawerState = rememberDrawerState(
                    initialValue = if (state.queueDrawerOpen) DrawerValue.Open else DrawerValue.Closed
                )
                LaunchedEffect(state.queueDrawerOpen) {
                    if (state.queueDrawerOpen && !drawerState.isOpen) drawerState.open()
                    else if (!state.queueDrawerOpen && drawerState.isOpen) drawerState.close()
                }
                LaunchedEffect(drawerState.currentValue) {
                    val isOpen = drawerState.currentValue == DrawerValue.Open
                    if (isOpen != state.queueDrawerOpen) {
                        viewModel.toggleQueueDrawer(isOpen)
                    }
                }
                BackHandler(enabled = state.queueDrawerOpen && state.activeModal == StudioModal.None) {
                    viewModel.toggleQueueDrawer(false)
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ModalNavigationDrawer(
                        drawerState = drawerState,
                        gesturesEnabled = state.activeModal == StudioModal.None,
                        drawerContent = {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                ModalDrawerSheet(
                                    drawerContainerColor = SurfacePanel,
                                    modifier = Modifier.width(330.dp)
                                ) {
                                    QueueSidebarPanel(
                                        state = state,
                                        showCloseButton = true,
                                        onCloseDrawer = { viewModel.toggleQueueDrawer(false) },
                                        onAddManualPrompts = viewModel::onAddManualPrompts,
                                        onEditPromptText = viewModel::onEditPromptText,
                                        onDeletePrompt = viewModel::onDeletePrompt,
                                        onPromptFocus = viewModel::onSidebarPromptFocus,
                                        onPromptBlur = viewModel::onSidebarPromptBlur,
                                        onRequestClearQueue = viewModel::requestClearQueue,
                                        onEnqueueSteer = viewModel::onEnqueueSteer,
                                        onMoveSteerChip = viewModel::onMoveSteerChip,
                                        onRemoveSteerChip = viewModel::onRemoveSteerChip,
                                        onBatchRuleChanged = viewModel::onBatchRuleChanged,
                                        onPrefixChanged = viewModel::onPrefixChanged,
                                        onSuffixChanged = viewModel::onSuffixChanged,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            MainDarkroomColumn(
                                viewModel = viewModel,
                                state = state,
                                imageBridgeStatus = imageBridgeStatus,
                                isTabletSplit = false,
                                columns = columns,
                                savedBtnCenter = savedBtnCenter,
                                onSavedBtnPositioned = { savedBtnCenter = it },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Modal / Full-Screen Overlay Router
        when (val modal = state.activeModal) {
            StudioModal.None -> Unit

            StudioModal.StyleStudio -> StyleStudioSheet(
                state = state,
                onClose = viewModel::closeModal,
                onSelectMedium = viewModel::setImageMedium,
                onSelectPreset = viewModel::selectStylePreset,
                onToggleModifier = viewModel::toggleStyleModifier,
                onSetCustomNegative = viewModel::setStyleCustomNegative,
                onSetLiveWrap = viewModel::setStyleLiveWrap,
                onSetBiasBrainstorming = viewModel::setStyleBiasBrainstorming,
                onResetStyles = viewModel::resetStyleStudio,
                onBakeToDraft = viewModel::bakeStyleToDraft,
                onBakeAsPrompt = viewModel::bakeStyleAsManualPrompt
            )

            StudioModal.InfluencesPanel -> InfluencesSheet(
                state = state,
                onClose = viewModel::closeModal,
                onDraftChanged = viewModel::onDraftChanged,
                onPendingWhyChanged = viewModel::onPendingWhyChanged,
                onApplyInstruction = viewModel::onApplyInstruction,
                onToggleMark = viewModel::onToggleMark,
                onSetAiHelpMode = viewModel::setAiHelpMode,
                onSetAiHelpNote = viewModel::setAiHelpNote,
                onRunAiHelp = viewModel::runAiHelpRewrite,
                onStopAiHelp = viewModel::stopAiHelpStream,
                onCopyAiHelpToDraft = viewModel::copyAiHelpToDraft
            )

            is StudioModal.PromptTree -> TreeOverlayScreen(
                state = state,
                onClose = viewModel::closeModal,
                onSetWholeSession = viewModel::setTreeWholeSession,
                onToggleIsolate = viewModel::toggleTreeIsolate,
                onSetZoom = viewModel::setTreeZoom,
                onFocusVersion = viewModel::focusTreeVersion,
                onTogglePinLineage = viewModel::togglePinTreeLineage,
                onInspectTiles = { tiles, idx ->
                    viewModel.openModal(StudioModal.Lightbox(tiles, idx))
                }
            )

            is StudioModal.ImageCache -> ImageCacheSheet(
                state = state,
                cacheItems = cacheItems,
                deepItems = deepItems,
                initialTab = modal.tab,
                onClose = viewModel::closeModal,
                onTogglePin = viewModel::toggleCacheItemPin,
                onClearCache = viewModel::clearImageCache,
                onClearDeep = viewModel::clearDeepArchive,
                onAddToQueue = viewModel::onAddManualPrompts,
                onSaveToFolder = { tile -> viewModel.openModal(StudioModal.SaveToFolderPicker(tile)) },
                onInspectTiles = { tiles, idx -> viewModel.openModal(StudioModal.Lightbox(tiles, idx)) }
            )

            is StudioModal.SavedGallery -> SavedGallerySheet(
                folders = savedFolders,
                items = savedItems,
                initialFolderId = modal.folderId,
                onClose = viewModel::closeModal,
                onCreateFolder = viewModel::createSavedFolder,
                onRenameFolder = viewModel::renameSavedFolder,
                onDeleteFolder = viewModel::deleteSavedFolder,
                onUpdateItem = viewModel::updateSavedItem,
                onDeleteItem = viewModel::deleteSavedItem,
                onExportFolderZip = { folderItems ->
                    pendingSavedExport = folderItems
                    exportSavedZipLauncher.launch("optihaunt_saved_${System.currentTimeMillis()}.zip")
                },
                onImportFolderZip = { folderId ->
                    pendingImportFolderId = folderId
                    importSavedZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                },
                onAddToQueue = viewModel::onAddManualPrompts,
                onInspectTiles = { tiles, idx -> viewModel.openModal(StudioModal.Lightbox(tiles, idx)) }
            )

            is StudioModal.PickedBrowser -> PickedBrowserSheet(
                state = state,
                onClose = viewModel::closeModal,
                onTabChange = viewModel::setPickedTab,
                onToggleShowAnti = viewModel::setShowAntiInMarked,
                onSetSort = viewModel::setPickedSortMode,
                onToggleSelect = viewModel::togglePickedSelection,
                onSelectAll = viewModel::selectAllPicked,
                onExportZip = { exportPickedZipLauncher.launch("optihaunt_picked_${System.currentTimeMillis()}.zip") },
                onExportJson = { exportPickedJsonLauncher.launch("optihaunt_picked_${System.currentTimeMillis()}.json") },
                onExportTxt = { exportPickedTxtLauncher.launch("optihaunt_picked_${System.currentTimeMillis()}.txt") },
                onInspectTiles = { tiles, idx -> viewModel.openModal(StudioModal.Lightbox(tiles, idx)) }
            )

            is StudioModal.Lightbox -> LightboxOverlay(
                tiles = modal.tiles,
                initialIndex = modal.index,
                onClose = viewModel::closeModal,
                onUpvote = viewModel::onToggleUpvote,
                onStar = viewModel::onToggleStar,
                onMark = viewModel::onToggleMark,
                onAddToQueue = viewModel::onAddManualPrompts,
                onSaveToFolderPicker = { tile -> viewModel.openModal(StudioModal.SaveToFolderPicker(tile)) },
                onDownloadImage = { tile ->
                    pendingDownloadPath = tile.imagePath
                    exportPngLauncher.launch("optihaunt_${tile.seed}.png")
                },
                onJumpToTree = { tile ->
                    viewModel.focusTreeVersion(tile.ver)
                    viewModel.focusTreePrompt(tile.promptId)
                    viewModel.openModal(StudioModal.PromptTree(tile.ver, tile.promptId))
                }
            )

            is StudioModal.SaveToFolderPicker -> SaveToFolderPickerDialog(
                folders = savedFolders,
                onSelectFolder = { folderId ->
                    viewModel.triggerSaveTileWithFly(modal.tile, Offset.Zero, folderId)
                    viewModel.closeModal()
                },
                onCreateAndSave = { name ->
                    viewModel.createSavedFolderAndSave(name, modal.tile)
                },
                onDismiss = viewModel::closeModal
            )

            StudioModal.PromptsManager -> PromptsManagerSheet(
                state = state,
                onClose = viewModel::closeModal,
                onAddManualPrompts = viewModel::onAddManualPrompts,
                onEditPrompt = viewModel::onEditPromptText,
                onDeletePrompt = viewModel::onDeletePrompt,
                onPromptFocus = viewModel::onSidebarPromptFocus,
                onPromptBlur = viewModel::onSidebarPromptBlur
            )

            StudioModal.SessionManager -> SessionManagerSheet(
                state = state,
                sessions = namedSessions,
                onClose = viewModel::closeModal,
                onSaveSessionAs = { name -> viewModel.saveSessionAs(name) },
                onLoadSession = viewModel::loadSessionById,
                onDeleteSession = viewModel::deleteSessionById,
                onExportJson = { exportSessionLauncher.launch("optihaunt_session_v${state.instVersion}.json") },
                onImportJson = { importSessionLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
            )

            StudioModal.SpinOffModal -> SpinOffDialog(
                state = state,
                onConfirm = viewModel::spinOffSession,
                onDismiss = viewModel::closeModal
            )

            StudioModal.SettingsModal -> SettingsSheet(
                state = state,
                onClose = viewModel::closeModal,
                onSetNegativePrompt = viewModel::setNegativePrompt,
                onSetGuidanceScale = viewModel::setGuidanceScale,
                onSetAlwaysPeek = viewModel::setShowPromptPeekAlways,
                onSaveRetention = viewModel::updateRetentionSettings,
                onOpenDebugLogs = { viewModel.openModal(StudioModal.DebugLogs) }
            )

            StudioModal.HelpModal -> HelpGuideSheet(onClose = viewModel::closeModal)

            StudioModal.DebugLogs -> DebugLogsSheet(
                logs = debugLogs,
                hasSharedAccess = hasSharedLogsAccess,
                sharedSyncStatus = sharedLogsStatus,
                lastExitForensics = lastExitForensics,
                imageBridgeStatus = imageBridgeStatus,
                onClose = viewModel::closeModal,
                onGrantFolderAccess = grantLogsFolderAccess,
                onSyncNow = { viewModel.syncDebugLogsToSharedDir(showToastOnResult = true) },
                onCopyAll = {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("OptiHaunt Debug Report", viewModel.buildShareableDebugReport()))
                    viewModel.showToast("Copied debug report to clipboard")
                },
                onExportFile = {
                    exportLogLauncher.launch("optihaunt_debug_${System.currentTimeMillis()}.log")
                },
                onRecordSnapshot = {
                    viewModel.recordMemoryAndBridgeSnapshot("user_requested")
                    viewModel.showToast("Recorded live state snapshot")
                },
                onClearLogs = viewModel::clearDebugLogs
            )

            StudioModal.ClearQueueConfirm -> ClearQueueConfirmDialog(
                state = state,
                onKeepYours = { viewModel.confirmClearQueue(keepYours = true) },
                onClearAll = { viewModel.confirmClearQueue(keepYours = false) },
                onDismiss = viewModel::closeModal
            )
        }

        // Floating Toast + Undo Pill inside main layer
        AnimatedVisibility(
            visible = state.toast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 86.dp, start = 16.dp, end = 16.dp)
        ) {
            state.toast?.let { toast ->
                Surface(
                    color = if (toast.isError) CrimsonSurface else SurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .border(1.dp, if (toast.isError) CrimsonAnti else EmeraldPrimary, RoundedCornerShape(14.dp))
                        .testTag("studio_toast")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(toast.message, fontSize = 12.sp, color = TextPrimary)
                        toast.undoLabel?.let { lbl ->
                            TextButton(onClick = viewModel::triggerUndo) {
                                Text(lbl, color = AmberGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                        IconButton(onClick = viewModel::dismissToast, modifier = Modifier.size(22.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss message", tint = TextSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
        } // end main zIndex(0f) layer

        // Single permanent Perchance WebView bridge host & in-Activity Verification Overlay.
        // Never reparents WebView across Dialog Windows; promotes zIndex(-1f -> 60f) cleanly.
        val verifyActive = verificationState.active
        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (verifyActive) 60f else -1f)
                .then(
                    if (verifyActive) {
                        Modifier
                            .background(ObsidianBg.copy(alpha = 0.80f))
                            .clickable(
                                interactionSource = scrimInteraction,
                                indication = null,
                                onClick = {}
                            )
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (verifyActive) {
                BackHandler { viewModel.dismissVerification() }
            }
            Column(
                modifier = Modifier.then(
                    if (verifyActive) {
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 16.dp)
                            .background(SurfaceElevated, RoundedCornerShape(16.dp))
                            .border(1.dp, EmeraldPrimary, RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    } else {
                        Modifier.size(width = 380.dp, height = 460.dp)
                    }
                )
            ) {
                if (verifyActive) {
                    VerificationOverlayHeader(
                        verificationState = verificationState,
                        imageBridgeStatus = imageBridgeStatus,
                        onReload = viewModel::reloadVerificationBridge,
                        onDismiss = viewModel::dismissVerification
                    )
                    Spacer(Modifier.height(10.dp))
                }

                Box(
                    modifier = Modifier.then(
                        if (verifyActive) {
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .heightIn(min = 260.dp, max = 520.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        } else {
                            Modifier.fillMaxSize()
                        }
                    )
                ) {
                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                visibility = android.view.View.VISIBLE
                                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                isClickable = false
                                isFocusable = false
                                viewModel.attachBridgeHost(this)
                            }
                        },
                        update = { container ->
                            container.descendantFocusability = if (verifyActive) {
                                android.view.ViewGroup.FOCUS_AFTER_DESCENDANTS
                            } else {
                                android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                            }
                            container.isClickable = verifyActive
                            container.isFocusable = verifyActive
                        },
                        onRelease = { view ->
                            viewModel.detachBridgeHost(view)
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (verifyActive) 1f else 0.01f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MainDarkroomColumn(
    viewModel: OptiHauntViewModel,
    state: com.example.ui.viewmodel.OptiHauntUiState,
    imageBridgeStatus: String,
    isTabletSplit: Boolean,
    columns: Int,
    savedBtnCenter: Offset,
    onSavedBtnPositioned: (Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.background(ObsidianBg)) {
        TopStudioBar(
            state = state,
            isTabletSplit = isTabletSplit,
            onAdjustColumns = { delta -> viewModel.adjustTileColumns(isTabletSplit, delta) },
            onSelectResolution = viewModel::setResolution,
            onToggleQueueDrawer = { viewModel.toggleQueueDrawer(!state.queueDrawerOpen) },
            onOpenModal = viewModel::openModal,
            onTogglePauseAll = viewModel::togglePauseAll,
            onTogglePausePrompts = viewModel::togglePausePrompts,
            onTogglePauseImages = viewModel::togglePauseImages,
            onSetCreativity = viewModel::setCreativity,
            onToggleMixing = viewModel::setAllowPromptMixing,
            onTogglePromote = viewModel::setPromoteUpvoted,
            onToggleFreshOnly = viewModel::setFreshPromptsOnly,
            onTogglePrioritizeSteered = viewModel::setPrioritizeSteered,
            onSetStaleBridge = viewModel::setStaleBridgeMode,
            onSetKeepUnused = viewModel::setKeepOnVersionChangeMode,
            onClearSteerHistory = viewModel::onClearSteerHistory,
            onOpenVerification = viewModel::openVerificationInspect,
            onSavedButtonPositioned = onSavedBtnPositioned
        )

        FeedGridSection(
            state = state,
            columns = columns,
            savedTargetOffset = savedBtnCenter,
            imageBridgeStatus = imageBridgeStatus,
            onRecoverAutosave = viewModel::recoverAutosave,
            onDismissRecovery = viewModel::dismissRecovery,
            onSelectMedium = viewModel::setImageMedium,
            onOpenStyleStudio = { viewModel.openModal(StudioModal.StyleStudio) },
            onOpenVerification = viewModel::openVerificationInspect,
            onToggleUpvote = viewModel::onToggleUpvote,
            onToggleStar = viewModel::onToggleStar,
            onTogglePin = viewModel::onTogglePin,
            onToggleMark = viewModel::onToggleMark,
            onSaveTile = { tile, offset -> viewModel.triggerSaveTileWithFly(tile, offset) },
            onOpenLightbox = { tiles, idx -> viewModel.openModal(StudioModal.Lightbox(tiles, idx)) },
            onFeedScrolledChanged = viewModel::onFeedScrollStateChanged,
            onMarkAllSeen = viewModel::markAllFinishedSeen,
            onClearFlyEvent = viewModel::clearFlyEvent,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )

        BottomComposerBar(
            state = state,
            onDraftChanged = viewModel::onDraftChanged,
            onStartClicked = viewModel::onStartClicked,
            onApplyInstruction = viewModel::onApplyInstruction,
            onDiscardDraft = viewModel::onDiscardDraft,
            onToggleExpanded = viewModel::toggleComposerExpanded,
            onOpenInfluences = { viewModel.openModal(StudioModal.InfluencesPanel) }
        )
    }
}
