package com.example.domain.model

import com.squareup.moshi.JsonClass

enum class ImageMedium(val key: String, val label: String) {
    AUTO("auto", "All / Auto"),
    PHOTO("photo", "Photo"),
    ART("art", "Art");

    companion object {
        fun fromKey(key: String?): ImageMedium = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

enum class StyleCategory(val label: String) {
    SPECIAL("Special"),
    PHOTOGRAPHY("Photography"),
    PAINTING_TRADITIONAL("Painting & Traditional"),
    DIGITAL_CONCEPT("Digital & Concept"),
    ANIME_COMIC("Anime & Comic"),
    DIMENSIONAL_CRAFT("3D, Craft & Graphic")
}

enum class ModifierGroup(val label: String) {
    SHOT("Shot & Framing"),
    COLOR("Color Grading"),
    EFFECT("Lens & Art Effects")
}

data class StyleModifier(
    val id: String,
    val group: ModifierGroup,
    val label: String,
    val promptTag: String,
    val suitableFor: ImageMedium = ImageMedium.AUTO
)

data class StylePreset(
    val id: String,
    val name: String,
    val medium: ImageMedium,
    val category: StyleCategory,
    val subtitle: String,
    val promptTemplate: String, // Uses "[prompt]" as placeholder
    val defaultNegative: String = "",
    val suggestedModifierIds: List<String> = emptyList(),
    val isRandomRoll: Boolean = false
)

@JsonClass(generateAdapter = true)
data class StyleSelectionState(
    val mediumKey: String = ImageMedium.AUTO.key,
    val presetId: String = "no_style",
    val selectedModifierIds: List<String> = emptyList(),
    val customNegativeTags: String = "",
    val liveWrapEnabled: Boolean = true,
    val biasBrainstorming: Boolean = true
) {
    val medium: ImageMedium get() = ImageMedium.fromKey(mediumKey)
}

data class ResolvedStyleWrap(
    val positivePrompt: String,
    val negativePrompt: String,
    val appliedStyleName: String?,
    val appliedMediumLabel: String?
)
