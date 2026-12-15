package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.engine.StyleCatalog
import com.example.domain.model.ImageMedium
import com.example.domain.model.ModifierGroup
import com.example.domain.model.StyleCategory
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.BorderMuted
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CobaltSoft
import com.example.ui.theme.CobaltSurface
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfacePanel
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletSoft
import com.example.ui.theme.VioletSteer
import com.example.ui.theme.VioletSurface
import com.example.ui.viewmodel.OptiHauntUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StyleStudioSheet(
    state: OptiHauntUiState,
    onClose: () -> Unit,
    onSelectMedium: (ImageMedium) -> Unit,
    onSelectPreset: (String) -> Unit,
    onToggleModifier: (String) -> Unit,
    onSetCustomNegative: (String) -> Unit,
    onSetLiveWrap: (Boolean) -> Unit,
    onSetBiasBrainstorming: (Boolean) -> Unit,
    onResetStyles: () -> Unit,
    onBakeToDraft: () -> Unit,
    onBakeAsPrompt: () -> Unit
) {
    BackHandler { onClose() }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<StyleCategory?>(null) }

    val medium = state.styleState.medium
    val visiblePresets = remember(medium, searchQuery, selectedCategory) {
        StyleCatalog.presetsForMedium(medium).filter { preset ->
            val matchesCat = selectedCategory == null || preset.category == selectedCategory
            val q = searchQuery.trim().lowercase()
            val matchesQ = q.isEmpty() || preset.name.lowercase().contains(q) || preset.subtitle.lowercase().contains(q)
            matchesCat && matchesQ
        }
    }
    val visibleModifiers = remember(medium) { StyleCatalog.modifiersForMedium(medium) }

    val samplePrompt = state.draftInstruction.trim().ifEmpty {
        state.currentInstruction.trim().ifEmpty { "a misty lantern alley" }
    }
    val preview = remember(state.styleState, state.negativePrompt, samplePrompt) {
        StyleCatalog.applyStyleAndModifiers(samplePrompt, state.negativePrompt, state.styleState)
    }

    Surface(
        color = ObsidianBg,
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfacePanel)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = AmberGold)
                    Spacer(Modifier.width(8.dp))
                    Text("Photo vs Art & Style Studio", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onResetStyles) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = TextSecondary, fontSize = 12.sp)
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_style_studio")) {
                        Icon(Icons.Default.Close, contentDescription = "Close Style Studio", tint = TextPrimary)
                    }
                }
            }
            HorizontalDivider(color = BorderSubtle)

            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // 1. Primary 3-Way Medium Selector (All / Photo / Art)
                item {
                    Text("IMAGE MEDIUM", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        MediumCardButton(
                            selected = medium == ImageMedium.AUTO,
                            icon = Icons.Default.AutoFixHigh,
                            title = "Auto / All",
                            subtitle = "Both Photo & Art",
                            onClick = { onSelectMedium(ImageMedium.AUTO) },
                            modifier = Modifier.weight(1f).testTag("medium_btn_auto")
                        )
                        MediumCardButton(
                            selected = medium == ImageMedium.PHOTO,
                            icon = Icons.Default.PhotoCamera,
                            title = "📷 Photo",
                            subtitle = "Real camera & film",
                            onClick = { onSelectMedium(ImageMedium.PHOTO) },
                            modifier = Modifier.weight(1f).testTag("medium_btn_photo")
                        )
                        MediumCardButton(
                            selected = medium == ImageMedium.ART,
                            icon = Icons.Default.Palette,
                            title = "🎨 Art",
                            subtitle = "Paint, anime, craft",
                            onClick = { onSelectMedium(ImageMedium.ART) },
                            modifier = Modifier.weight(1f).testTag("medium_btn_art")
                        )
                    }
                }

                // 2. Integration toggles
                item {
                    Surface(
                        color = SurfaceCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Live wrap generated images", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                                    Text("Wraps each prompt right before rendering without cluttering your queue", fontSize = 11.sp, color = TextSecondary)
                                }
                                Switch(checked = state.styleState.liveWrapEnabled, onCheckedChange = onSetLiveWrap)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Guide AI prompt brainstorming", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = TextPrimary)
                                    Text("Steers new AI-written batches toward your Photo/Art & style aesthetic", fontSize = 11.sp, color = TextSecondary)
                                }
                                Switch(checked = state.styleState.biasBrainstorming, onCheckedChange = onSetBiasBrainstorming)
                            }
                        }
                    }
                }

                // 3. Search & Category Filter for Style Presets
                item {
                    Text("SPECIFIC STYLE TYPE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AmberGold)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search styles (Oil, Ghibli, DSLR, Claymation…)", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AmberGold,
                            unfocusedBorderColor = BorderMuted,
                            focusedContainerColor = SurfaceCard,
                            unfocusedContainerColor = SurfaceCard,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("style_search_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        CategoryFilterChip("All", selectedCategory == null) { selectedCategory = null }
                        StyleCategory.entries.forEach { cat ->
                            if (medium == ImageMedium.PHOTO && cat !in listOf(StyleCategory.SPECIAL, StyleCategory.PHOTOGRAPHY)) return@forEach
                            if (medium == ImageMedium.ART && cat == StyleCategory.PHOTOGRAPHY) return@forEach
                            CategoryFilterChip(cat.label, selectedCategory == cat) {
                                selectedCategory = if (selectedCategory == cat) null else cat
                            }
                        }
                    }
                }

                // 4. Visual Preset Grid Cards (2 columns)
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        visiblePresets.forEach { preset ->
                            val selected = state.styleState.presetId == preset.id
                            val accent = when {
                                preset.isRandomRoll -> VioletSteer
                                preset.medium == ImageMedium.PHOTO -> CobaltSoft
                                preset.medium == ImageMedium.ART -> AmberGold
                                else -> EmeraldPrimary
                            }
                            Surface(
                                onClick = { onSelectPreset(preset.id) },
                                color = if (selected) SurfacePanel else SurfaceCard,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth(0.485f)
                                    .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else BorderSubtle, RoundedCornerShape(10.dp))
                                    .testTag("style_preset_${preset.id}")
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (preset.isRandomRoll) {
                                            Icon(Icons.Default.Casino, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                        }
                                        Text(
                                            preset.name,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) accent else TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        preset.subtitle,
                                        fontSize = 10.sp,
                                        color = TextSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Stackable Modifiers (Shot, Color, Effects)
                ModifierGroup.entries.forEach { group ->
                    val groupMods = visibleModifiers.filter { it.group == group }
                    if (groupMods.isNotEmpty()) {
                        item {
                            Text(group.label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = VioletSoft)
                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                groupMods.forEach { mod ->
                                    val active = state.styleState.selectedModifierIds.contains(mod.id)
                                    Surface(
                                        onClick = { onToggleModifier(mod.id) },
                                        color = if (active) VioletSurface else SurfaceCard,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .border(1.dp, if (active) VioletSteer else BorderSubtle, RoundedCornerShape(16.dp))
                                            .testTag("style_mod_${mod.id}")
                                    ) {
                                        Text(
                                            mod.label,
                                            fontSize = 11.sp,
                                            color = if (active) VioletSoft else TextSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Companion negative prompt & Live Prompt Preview
                item {
                    OutlinedTextField(
                        value = state.styleState.customNegativeTags,
                        onValueChange = onSetCustomNegative,
                        label = { Text("Extra negative exclusions for this style", fontSize = 11.sp) },
                        placeholder = { Text("e.g. text, watermark, overexposed", fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AmberGold,
                            unfocusedBorderColor = BorderMuted,
                            focusedContainerColor = SurfaceCard,
                            unfocusedContainerColor = SurfaceCard,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = SurfaceCard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, EmeraldPrimary.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("COMPOSED DISPATCH PREVIEW", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            Text(preview.positivePrompt, fontSize = 12.sp, color = TextPrimary)
                            if (preview.negativePrompt.isNotBlank()) {
                                Text("Negative: ${preview.negativePrompt}", fontSize = 11.sp, color = TextMuted)
                            }
                        }
                    }
                }
            }

            // Bottom action bar: Bake to Draft or Queue as Manual Prompt
            HorizontalDivider(color = BorderSubtle)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfacePanel)
                    .padding(12.dp)
            ) {
                Button(
                    onClick = {
                        onBakeToDraft()
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltSurface, contentColor = CobaltSoft),
                    modifier = Modifier.weight(1f).testTag("bake_style_draft_btn")
                ) {
                    Text("Bake to Draft", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        onBakeAsPrompt()
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = ObsidianBg),
                    modifier = Modifier.weight(1f).testTag("bake_style_queue_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Queue Prompt ✏️", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MediumCardButton(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = if (selected) EmeraldSurface else SurfaceCard,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(if (selected) 1.5.dp else 1.dp, if (selected) EmeraldPrimary else BorderSubtle, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = if (selected) EmeraldPrimary else TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) EmeraldPrimary else TextPrimary)
            Text(subtitle, fontSize = 10.sp, color = TextSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun CategoryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = if (selected) AmberSurface else SurfaceCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.border(1.dp, if (selected) AmberGold else BorderSubtle, RoundedCornerShape(14.dp))
    ) {
        Text(
            label,
            fontSize = 11.sp,
            color = if (selected) AmberGold else TextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
