package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.DeepArchiveEntity
import com.example.data.local.ImageCacheEntity
import com.example.data.local.SavedFolderEntity
import com.example.data.local.SavedItemEntity
import com.example.domain.engine.DiffAndPickedEngine
import com.example.domain.model.FeedTile
import com.example.domain.model.ImageResolution
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderMuted
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.CrimsonAnti
import com.example.ui.theme.CrimsonSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletSteer
import com.example.ui.theme.VioletSurface
import com.example.ui.viewmodel.CacheTab
import com.example.ui.viewmodel.OptiHauntUiState
import com.example.ui.viewmodel.PickedSortMode
import com.example.ui.viewmodel.PickedTab
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LightboxOverlay(
    tiles: List<FeedTile>,
    initialIndex: Int,
    onClose: () -> Unit,
    onUpvote: (String) -> Unit,
    onStar: (String) -> Unit,
    onMark: (String, Int) -> Unit,
    onAddToQueue: (String) -> Unit,
    onSaveToFolderPicker: (FeedTile) -> Unit,
    onDownloadImage: (FeedTile) -> Unit,
    onJumpToTree: (FeedTile) -> Unit
) {
    BackHandler { onClose() }
    LaunchedEffect(tiles.isEmpty()) {
        if (tiles.isEmpty()) onClose()
    }
    if (tiles.isEmpty()) return
    var index by remember(tiles, initialIndex) { mutableIntStateOf(initialIndex.coerceIn(0, tiles.lastIndex)) }
    val tile = tiles[index.coerceIn(0, tiles.lastIndex)]

    Surface(
        color = ObsidianBg.copy(alpha = 0.98f),
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top controls
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    "Image ${index + 1} / ${tiles.size} · v${tile.ver}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        enabled = index > 0,
                        onClick = { if (index > 0) index-- },
                        modifier = Modifier.testTag("lightbox_prev_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous image", tint = if (index > 0) TextPrimary else TextMuted)
                    }
                    IconButton(
                        enabled = index < tiles.lastIndex,
                        onClick = { if (index < tiles.lastIndex) index++ },
                        modifier = Modifier.testTag("lightbox_next_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next image", tint = if (index < tiles.lastIndex) TextPrimary else TextMuted)
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("lightbox_close_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close lightbox", tint = TextPrimary)
                    }
                }
            }

            // Full preview image
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(12.dp)
            ) {
                AsyncImage(
                    model = tile.imagePath?.let(::File),
                    contentDescription = tile.resolvedPrompt,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                )
            }

            // Metadata + Actions
            Surface(color = SurfacePanel, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        tile.styleLabel?.let { st ->
                            MiniTag("${if (tile.mediumLabel == "Photo") "📷 " else "🎨 "}$st", AmberSurface, AmberGold)
                        }
                        if (tile.seed > 0L) MiniTag("seed ${tile.seed}", SurfaceCard, TextSecondary)
                        MiniTag(ImageResolution.fromKey(tile.resolutionKey).label, CobaltSurface, CobaltSoft)
                    }
                    Text(tile.resolvedPrompt, fontSize = 12.sp, color = TextPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    if (tile.negativePrompt.isNotBlank()) {
                        Text("Neg: ${tile.negativePrompt}", fontSize = 11.sp, color = CrimsonAnti, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LightboxActionChip(
                            icon = Icons.Default.ThumbUp,
                            label = if (tile.upvoted) "Upvoted (${tile.voteCount})" else "Upvote",
                            active = tile.upvoted,
                            accent = EmeraldPrimary,
                            tag = "lb_upvote",
                            onClick = { onUpvote(tile.taskId) }
                        )
                        LightboxActionChip(
                            icon = Icons.Default.Bookmark,
                            label = "Keeper",
                            active = tile.markState == 1,
                            accent = AmberGold,
                            tag = "lb_keeper",
                            onClick = { onMark(tile.taskId, 1) }
                        )
                        LightboxActionChip(
                            icon = Icons.Default.Block,
                            label = "Anti",
                            active = tile.markState == -1,
                            accent = CrimsonAnti,
                            tag = "lb_anti",
                            onClick = { onMark(tile.taskId, -1) }
                        )
                        LightboxActionChip(
                            icon = Icons.Default.Star,
                            label = if (tile.starred) "Starred" else "Star",
                            active = tile.starred,
                            accent = AmberGold,
                            tag = "lb_star",
                            onClick = { onStar(tile.taskId) }
                        )
                        LightboxActionChip(
                            icon = Icons.Default.CollectionsBookmark,
                            label = "Save Folder…",
                            active = false,
                            accent = CobaltSoft,
                            tag = "lb_save_folder",
                            onClick = { onSaveToFolderPicker(tile) }
                        )
                        LightboxActionChip(
                            icon = Icons.Default.Add,
                            label = "Re-queue",
                            active = false,
                            accent = EmeraldPrimary,
                            tag = "lb_requeue",
                            onClick = { onAddToQueue(tile.promptTemplate.ifBlank { tile.resolvedPrompt }) }
                        )
                        LightboxActionChip(
                            icon = Icons.Default.AccountTree,
                            label = "In Tree",
                            active = false,
                            accent = VioletSoft,
                            tag = "lb_tree",
                            onClick = { onJumpToTree(tile) }
                        )
                        if (!tile.imagePath.isNullOrBlank()) {
                            LightboxActionChip(
                                icon = Icons.Default.Download,
                                label = "Export PNG",
                                active = false,
                                accent = TextPrimary,
                                tag = "lb_export",
                                onClick = { onDownloadImage(tile) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SaveToFolderPickerDialog(
    folders: List<SavedFolderEntity>,
    onSelectFolder: (String) -> Unit,
    onCreateAndSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text("Save to Local Folder", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                folders.forEach { folder ->
                    Surface(
                        onClick = { onSelectFolder(folder.folderId) },
                        color = SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                    ) {
                        Text(folder.name, color = TextPrimary, fontWeight = FontWeight.Medium, modifier = Modifier.padding(12.dp))
                    }
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Or new folder name") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldPrimary,
                        unfocusedBorderColor = BorderMuted,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("new_folder_picker_input")
                )
            }
        },
        confirmButton = {
            if (newName.isNotBlank()) {
                Button(
                    onClick = { onCreateAndSave(newName.trim()) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg)
                ) { Text("Create & Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } }
    )
}

@Composable
fun ImageCacheSheet(
    state: OptiHauntUiState,
    cacheItems: List<ImageCacheEntity>,
    deepItems: List<DeepArchiveEntity>,
    initialTab: CacheTab,
    onClose: () -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onClearCache: (Boolean) -> Unit,
    onClearDeep: () -> Unit,
    onAddToQueue: (String) -> Unit,
    onSaveToFolder: (FeedTile) -> Unit,
    onInspectTiles: (List<FeedTile>, Int) -> Unit
) {
    BackHandler { onClose() }
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var search by remember { mutableStateOf("") }

    val filteredRecent = remember(cacheItems, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) cacheItems else cacheItems.filter { it.promptText.lowercase().contains(q) }
    }
    val filteredDeep = remember(deepItems, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) deepItems else deepItems.filter { it.promptText.lowercase().contains(q) }
    }

    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "Local Image Cache", onClose = onClose, closeTag = "cache_close_button")

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                TabChip("Recent (${cacheItems.size})", activeTab == CacheTab.RECENT, EmeraldPrimary, "cache_tab_recent") {
                    activeTab = CacheTab.RECENT
                }
                TabChip("Deep Archive WebP (${deepItems.size})", activeTab == CacheTab.DEEP_ARCHIVE, VioletSoft, "cache_tab_deep") {
                    activeTab = CacheTab.DEEP_ARCHIVE
                }
                Spacer(Modifier.weight(1f))
                if (activeTab == CacheTab.RECENT && cacheItems.isNotEmpty()) {
                    TextButton(onClick = { onClearCache(false) }) { Text("Trim unpinned", color = CrimsonAnti, fontSize = 11.sp) }
                } else if (activeTab == CacheTab.DEEP_ARCHIVE && deepItems.isNotEmpty()) {
                    TextButton(onClick = onClearDeep) { Text("Clear deep", color = CrimsonAnti, fontSize = 11.sp) }
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter cached prompts…", fontSize = 12.sp, color = TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmeraldPrimary,
                    unfocusedBorderColor = BorderMuted,
                    focusedContainerColor = SurfaceCard,
                    unfocusedContainerColor = SurfaceCard,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            )

            val displayTiles = remember(activeTab, filteredRecent, filteredDeep) {
                if (activeTab == CacheTab.RECENT) {
                    filteredRecent.map {
                        FeedTile(
                            taskId = it.taskId, cacheId = it.cacheId, promptId = it.promptId,
                            resolvedPrompt = it.promptText, promptTemplate = it.promptTemplate,
                            negativePrompt = it.negativePrompt, seed = it.seed, resolutionKey = it.resolutionKey,
                            ver = it.ver, styleLabel = it.styleLabel, mediumLabel = it.mediumLabel,
                            imagePath = it.filePath, upvoted = it.upvoted, voteCount = it.voteCount,
                            starred = it.starred, pinned = it.pinned, markState = it.markState,
                            isLoading = false, createdAt = it.createdAt
                        )
                    }
                } else {
                    filteredDeep.map {
                        FeedTile(
                            taskId = it.taskId, cacheId = it.cacheId, promptId = it.promptId,
                            resolvedPrompt = it.promptText, promptTemplate = it.promptTemplate,
                            negativePrompt = it.negativePrompt, seed = it.seed, resolutionKey = it.resolutionKey,
                            ver = it.ver, styleLabel = it.styleLabel, mediumLabel = it.mediumLabel,
                            imagePath = it.filePath, upvoted = it.upvoted, voteCount = it.voteCount,
                            starred = it.starred, pinned = false, markState = it.markState,
                            isLoading = false, createdAt = it.createdAt
                        )
                    }
                }
            }

            if (displayTiles.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Text("No cached images yet.", color = TextMuted)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(155.dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(displayTiles, key = { idx, t -> t.cacheId ?: "${t.taskId}_$idx" }) { index, tile ->
                        Surface(
                            color = SurfaceCard,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(1.dp, if (tile.pinned) VioletSteer else BorderSubtle, RoundedCornerShape(10.dp))
                        ) {
                            Column {
                                AsyncImage(
                                    model = tile.imagePath?.let(::File),
                                    contentDescription = tile.resolvedPrompt,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onInspectTiles(displayTiles, index) }
                                )
                                Text(
                                    tile.resolvedPrompt,
                                    fontSize = 11.sp,
                                    color = TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(6.dp)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 4.dp)
                                ) {
                                    if (activeTab == CacheTab.RECENT && tile.cacheId != null) {
                                        IconButton(onClick = { onTogglePin(tile.cacheId, !tile.pinned) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.PushPin, contentDescription = "Pin", tint = if (tile.pinned) VioletSoft else TextMuted, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    IconButton(onClick = { onAddToQueue(tile.promptTemplate.ifBlank { tile.resolvedPrompt }) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Add, contentDescription = "Re-queue", tint = EmeraldPrimary, modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(onClick = { onSaveToFolder(tile) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.CollectionsBookmark, contentDescription = "Save to folder", tint = CobaltSoft, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedGallerySheet(
    folders: List<SavedFolderEntity>,
    items: List<SavedItemEntity>,
    initialFolderId: String?,
    onClose: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onUpdateItem: (SavedItemEntity) -> Unit,
    onDeleteItem: (SavedItemEntity) -> Unit,
    onExportFolderZip: (List<SavedItemEntity>) -> Unit,
    onImportFolderZip: (String) -> Unit,
    onAddToQueue: (String) -> Unit,
    onInspectTiles: (List<FeedTile>, Int) -> Unit
) {
    BackHandler { onClose() }
    var selectedFolderId by remember(folders, initialFolderId) {
        mutableStateOf(initialFolderId ?: folders.firstOrNull()?.folderId)
    }
    var newFolderName by remember { mutableStateOf("") }
    var showNewFolder by remember { mutableStateOf(false) }

    val folderItems = remember(items, selectedFolderId) {
        if (selectedFolderId == null) items else items.filter { it.folderId == selectedFolderId }
    }

    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "Saved Folders (Private)", onClose = onClose, closeTag = "saved_close_button")

            // Folder bar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                folders.forEach { folder ->
                    val sel = folder.folderId == selectedFolderId
                    TabChip(folder.name, sel, CobaltSoft, "saved_folder_${folder.folderId}") {
                        selectedFolderId = folder.folderId
                    }
                }
                TabChip("+ Folder", false, EmeraldPrimary, "saved_new_folder_btn") { showNewFolder = !showNewFolder }
            }

            if (showNewFolder) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        placeholder = { Text("New folder name…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        if (newFolderName.isNotBlank()) {
                            onCreateFolder(newFolderName.trim())
                            newFolderName = ""
                            showNewFolder = false
                        }
                    }) { Text("Create") }
                }
            }

            // Export / Import row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                OutlinedButton(
                    onClick = { onExportFolderZip(folderItems) },
                    enabled = folderItems.isNotEmpty(),
                    modifier = Modifier.testTag("saved_export_zip_btn")
                ) {
                    Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export ZIP (${folderItems.size})", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { selectedFolderId?.let(onImportFolderZip) },
                    enabled = selectedFolderId != null,
                    modifier = Modifier.testTag("saved_import_zip_btn")
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import ZIP", fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                if (folders.size > 1 && selectedFolderId != null && selectedFolderId != "favorites") {
                    IconButton(onClick = {
                        selectedFolderId?.let(onDeleteFolder)
                        selectedFolderId = folders.firstOrNull()?.folderId
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete folder", tint = CrimsonAnti)
                    }
                }
            }

            if (folderItems.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Text("This folder is empty. Tap the bookmark icon on any generated image to save it locally.", color = TextMuted, modifier = Modifier.padding(24.dp))
                }
            } else {
                val asTiles = remember(folderItems) {
                    folderItems.map {
                        FeedTile(
                            taskId = it.itemId, cacheId = it.cacheId, promptId = "",
                            resolvedPrompt = it.promptText, promptTemplate = it.promptTemplate,
                            negativePrompt = it.negativePrompt, seed = it.seed, resolutionKey = it.resolutionKey,
                            ver = 1, styleLabel = it.styleLabel, mediumLabel = it.mediumLabel,
                            imagePath = it.filePath, isLoading = false, createdAt = it.createdAt
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(160.dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(folderItems, key = { _, it -> it.itemId }) { index, item ->
                        Surface(
                            color = SurfaceCard,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(1.dp, BorderSubtle, RoundedCornerShape(10.dp))
                        ) {
                            Column {
                                AsyncImage(
                                    model = File(item.filePath),
                                    contentDescription = item.promptText,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onInspectTiles(asTiles, index) }
                                )
                                Text(item.promptText, fontSize = 11.sp, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
                                // 1-5 Star rating + Delete/Re-queue
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Row {
                                        (1..5).forEach { r ->
                                            Icon(
                                                Icons.Default.Star,
                                                contentDescription = "Rate $r",
                                                tint = if (item.rating >= r) AmberGold else TextMuted,
                                                modifier = Modifier.size(16.dp).clickable { onUpdateItem(item.copy(rating = r)) }
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { onAddToQueue(item.promptTemplate.ifBlank { item.promptText }) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Add, contentDescription = "Re-queue", tint = EmeraldPrimary, modifier = Modifier.size(15.dp))
                                        }
                                        IconButton(onClick = { onDeleteItem(item) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Remove saved item", tint = CrimsonAnti, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickedBrowserSheet(
    state: OptiHauntUiState,
    onClose: () -> Unit,
    onTabChange: (PickedTab) -> Unit,
    onToggleShowAnti: (Boolean) -> Unit,
    onSetSort: (PickedSortMode) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: (Set<String>) -> Unit,
    onExportZip: () -> Unit,
    onExportJson: () -> Unit,
    onExportTxt: () -> Unit,
    onInspectTiles: (List<FeedTile>, Int) -> Unit
) {
    BackHandler { onClose() }

    val upvotedTiles = remember(state.feedTiles, state.pickedSortMode) {
        val list = state.feedTiles.filter { it.upvoted && !it.isLoading }
        when (state.pickedSortMode) {
            PickedSortMode.NEWEST -> list.sortedByDescending { it.createdAt }
            PickedSortMode.OLDEST -> list.sortedBy { it.createdAt }
            PickedSortMode.MOST_UPVOTED -> list.sortedByDescending { it.voteCount }
            PickedSortMode.BY_VERSION -> list.sortedByDescending { it.ver }
        }
    }

    val markGroups = remember(state.pendingMarks, state.instInfluences, state.showAntiInMarked) {
        DiffAndPickedEngine.pkGroupMarks(state.pendingMarks, state.instInfluences)
            .filter { state.showAntiInMarked || it.hasInf }
    }

    val tileByTask = remember(state.feedTiles) { state.feedTiles.associateBy { it.taskId } }
    val tileByCache = remember(state.feedTiles) { state.feedTiles.mapNotNull { t -> t.cacheId?.let { it to t } }.toMap() }

    Surface(color = ObsidianBg, modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ModalHeaderBar(title = "Picked & Exports", onClose = onClose, closeTag = "picked_close_button")

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                TabChip("Upvoted (${upvotedTiles.size})", state.pickedTab == PickedTab.UPVOTED, EmeraldPrimary, "picked_tab_upvoted") {
                    onTabChange(PickedTab.UPVOTED)
                }
                TabChip("Marked (${markGroups.size})", state.pickedTab == PickedTab.MARKED, AmberGold, "picked_tab_marked") {
                    onTabChange(PickedTab.MARKED)
                }
                Spacer(Modifier.weight(1f))
                if (state.pickedTab == PickedTab.MARKED) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Show 🚫", fontSize = 11.sp, color = CrimsonAnti)
                        Spacer(Modifier.width(4.dp))
                        Switch(checked = state.showAntiInMarked, onCheckedChange = onToggleShowAnti)
                    }
                }
            }

            // Export + Sort bar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                val allKeys = if (state.pickedTab == PickedTab.UPVOTED) upvotedTiles.map { it.taskId }.toSet() else markGroups.map { it.key }.toSet()
                OutlinedButton(onClick = {
                    if (state.pickedSelectedKeys.size == allKeys.size && allKeys.isNotEmpty()) onSelectAll(emptySet())
                    else onSelectAll(allKeys)
                }) {
                    Text(if (state.pickedSelectedKeys.size == allKeys.size && allKeys.isNotEmpty()) "Clear sel" else "Select all", fontSize = 11.sp)
                }
                Button(
                    onClick = onExportZip,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                    modifier = Modifier.testTag("picked_export_zip")
                ) { Text("Export ZIP", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(onClick = onExportJson, modifier = Modifier.testTag("picked_export_json")) { Text("JSON", fontSize = 11.sp) }
                OutlinedButton(onClick = onExportTxt, modifier = Modifier.testTag("picked_export_txt")) { Text("TXT", fontSize = 11.sp) }
            }

            if (state.pickedTab == PickedTab.UPVOTED) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    PickedSortMode.entries.forEach { sm ->
                        TabChip(sm.label, state.pickedSortMode == sm, CobaltSoft, "picked_sort_${sm.name}") { onSetSort(sm) }
                    }
                }
                if (upvotedTiles.isEmpty()) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Text("Tap any generated image to upvote it.", color = TextMuted)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(150.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        itemsIndexed(upvotedTiles, key = { _, t -> t.taskId }) { idx, tile ->
                            val sel = state.pickedSelectedKeys.contains(tile.taskId)
                            Surface(
                                color = SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.border(if (sel) 2.dp else 1.dp, if (sel) EmeraldPrimary else BorderSubtle, RoundedCornerShape(10.dp))
                            ) {
                                Box {
                                    Column {
                                        AsyncImage(
                                            model = tile.imagePath?.let(::File),
                                            contentDescription = tile.resolvedPrompt,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clickable { onInspectTiles(upvotedTiles, idx) }
                                        )
                                        Text("v${tile.ver} · ${tile.resolvedPrompt}", fontSize = 11.sp, color = TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
                                    }
                                    IconButton(
                                        onClick = { onToggleSelect(tile.taskId) },
                                        modifier = Modifier.align(Alignment.TopEnd).size(32.dp)
                                    ) {
                                        Icon(
                                            if (sel) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = "Select item",
                                            tint = if (sel) EmeraldPrimary else TextPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (markGroups.isEmpty()) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Text("No keeper 🔖 or anti 🚫 marks recorded yet.", color = TextMuted)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(markGroups, key = { it.key }) { g ->
                            val sel = state.pickedSelectedKeys.contains(g.key)
                            val tile = g.taskId?.let { tileByTask[it] } ?: g.cacheId?.let { tileByCache[it] }
                            Surface(
                                color = SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().border(if (sel) 2.dp else 1.dp, if (sel) EmeraldPrimary else BorderSubtle, RoundedCornerShape(10.dp))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                                    if (tile?.imagePath != null) {
                                        AsyncImage(
                                            model = File(tile.imagePath),
                                            contentDescription = g.primaryText,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (g.infVers.isNotEmpty()) MiniTag("🔖 v${g.infVers.joinToString(",")}", AmberSurface, AmberGold)
                                            if (g.antiVers.isNotEmpty()) MiniTag("🚫 v${g.antiVers.joinToString(",")}", CrimsonSurface, CrimsonAnti)
                                        }
                                        Text(g.primaryText, fontSize = 12.sp, color = TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onToggleSelect(g.key) }) {
                                        Icon(
                                            if (sel) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = "Select mark",
                                            tint = if (sel) EmeraldPrimary else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModalHeaderBar(title: String, onClose: () -> Unit, closeTag: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        IconButton(onClick = onClose, modifier = Modifier.testTag(closeTag)) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = TextPrimary)
        }
    }
    HorizontalDivider(color = BorderSubtle)
}

@Composable
internal fun TabChip(label: String, selected: Boolean, accent: Color, tag: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) accent.copy(alpha = 0.2f) else SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.border(1.dp, if (selected) accent else BorderSubtle, RoundedCornerShape(16.dp)).testTag(tag)
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accent else TextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun MiniTag(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(text, fontSize = 10.sp, fontFamily = JetBrainsMonoFamily, color = fg, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

@Composable
private fun LightboxActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) accent.copy(alpha = 0.22f) else SurfaceCard,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, if (active) accent else BorderSubtle, RoundedCornerShape(10.dp)).testTag(tag)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (active) accent else TextPrimary)
        }
    }
}
