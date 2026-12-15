package com.example.domain.engine

import com.example.domain.model.ImageMedium
import com.example.domain.model.ModifierGroup
import com.example.domain.model.ResolvedStyleWrap
import com.example.domain.model.StyleCategory
import com.example.domain.model.StyleModifier
import com.example.domain.model.StylePreset
import com.example.domain.model.StyleSelectionState
import kotlin.random.Random

/**
 * Style & Medium catalog modeled directly on Perchance `t2i-styles` and `6bkbnkpr6b`,
 * enabling users to steer between Photography and Art medium + specific visual styles and modifiers.
 */
object StyleCatalog {

    val presets: List<StylePreset> = listOf(
        StylePreset(
            id = "no_style",
            name = "No Style",
            medium = ImageMedium.AUTO,
            category = StyleCategory.SPECIAL,
            subtitle = "Pure prompt without style framing",
            promptTemplate = "[prompt]"
        ),
        StylePreset(
            id = "random_style",
            name = "Random Style",
            medium = ImageMedium.AUTO,
            category = StyleCategory.SPECIAL,
            subtitle = "Rolls a fresh style each image (filtered by Photo/Art)",
            promptTemplate = "[prompt]",
            isRandomRoll = true
        ),

        // ---------------- PHOTOGRAPHY ----------------
        StylePreset(
            id = "casual_photo",
            name = "Casual Photo",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "Natural candid real-life camera snap",
            promptTemplate = "A casual real-life photograph. A casual photo of [prompt]. Authentic candid snapshot, natural lighting, actual real-life photograph.",
            defaultNegative = "cgi, 3d render, illustration, anime, cartoon, painting",
            suggestedModifierIds = listOf("shot_handheld", "eff_shallow_dof")
        ),
        StylePreset(
            id = "pro_photo",
            name = "Professional DSLR",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "Canon EOS R5 75mm studio / location crispness",
            promptTemplate = "[prompt], {sharp|soft} focus, depth of field, 8k photo, HDR, professional photography, taken with Canon EOS R5, DSLR, 75mm lens, natural skin and material texture",
            defaultNegative = "illustration, painting, drawing, cartoon, anime, 3d render, sketch",
            suggestedModifierIds = listOf("eff_bokeh", "eff_golden_hour")
        ),
        StylePreset(
            id = "cinematic_photo",
            name = "Cinematic Film Still",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "75mm Panavision anamorphic movie still",
            promptTemplate = "[prompt], cinematic shot, dynamic lighting, 75mm, Technicolor, Panavision, cinemascope, sharp focus, fine details, 8k, HDR, realism, realistic, key visual, film still, cinematic color grading, depth of field",
            defaultNegative = "cartoon, anime, amateur sketch, flat vector",
            suggestedModifierIds = listOf("shot_wide", "eff_lens_flare")
        ),
        StylePreset(
            id = "photo_vintage",
            name = "Retro 70s–90s Photo",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "Nostalgic Kodak analog grain & warm print fade",
            promptTemplate = "[prompt], {90s disposable camera|80s 35mm film|70s Kodachrome} nostalgic real photograph, analog film grain, subtle optical halation, authentic vintage color print",
            defaultNegative = "modern digital glossy render, cgi, 3d, cartoon, anime",
            suggestedModifierIds = listOf("color_warm", "eff_light_leaks")
        ),
        StylePreset(
            id = "photo_lomography",
            name = "Lomography",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "High-contrast toy-lens vignette & saturated shifts",
            promptTemplate = "[prompt], lomography photography, Lomo LC-A 35mm film camera, bold cross-processed colors, natural vignette, tactile grain, candid street optics",
            defaultNegative = "3d render, painting, clean vector, digital illustration",
            suggestedModifierIds = listOf("color_vibrant", "eff_chromatic")
        ),
        StylePreset(
            id = "photo_journalism",
            name = "Documentary Photojournalism",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "35mm reportage framing with unscripted realism",
            promptTemplate = "[prompt], award-winning documentary photojournalism photograph, Leica M 35mm lens, unposed authentic moment, available ambient light, crisp micro-contrast",
            defaultNegative = "staged cgi, fantasy illustration, painting, anime",
            suggestedModifierIds = listOf("shot_establishing", "color_muted")
        ),
        StylePreset(
            id = "photo_cursed",
            name = "Lo-Fi Night Flash Photo",
            medium = ImageMedium.PHOTO,
            category = StyleCategory.PHOTOGRAPHY,
            subtitle = "Harsh direct flash, early-2000s digicam mood",
            promptTemplate = "[prompt], early 2000s compact digital camera photo, harsh direct on-camera flash, deep background shadow, raw candid realism, authentic grain",
            defaultNegative = "studio polish, painting, watercolor, 3d render",
            suggestedModifierIds = listOf("shot_handheld")
        ),

        // ---------------- PAINTING & TRADITIONAL ART ----------------
        StylePreset(
            id = "oil_painting",
            name = "Oil Painting (Alla Prima)",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Rich brushwork on textured linen canvas",
            promptTemplate = "breathtaking alla prima oil painting, [prompt], oil on linen, painterly brushstrokes, impasto texture, exquisite composition and lighting, museum oil painting masterpiece",
            defaultNegative = "photograph, 3d render, plastic skin, jpeg artifacts",
            suggestedModifierIds = listOf("color_warm")
        ),
        StylePreset(
            id = "oil_70s_pulp",
            name = "70s Pulp Paperback Paint",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Dramatic vintage paperback cover illustration",
            promptTemplate = "[prompt], classic 1970s pulp paperback cover oil painting, dramatic chiaroscuro lighting, rich gouache and oil brushwork, heroic painterly atmosphere",
            defaultNegative = "modern photograph, flat vector, 3d plastic",
            suggestedModifierIds = listOf("shot_dramatic", "color_vibrant")
        ),
        StylePreset(
            id = "acrylic_painterly",
            name = "Acrylic Painterly",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Expressive layered palette knife & matte acrylics",
            promptTemplate = "[prompt], expressive acrylic painting on heavy canvas, visible layered brushstrokes, rich pigment depth, gallery painterly artwork",
            defaultNegative = "photograph, camera lens, photorealistic, 3d cgi"
        ),
        StylePreset(
            id = "watercolor",
            name = "Watercolor",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Translucent washes & blooms on cold-press paper",
            promptTemplate = "[prompt], (watercolor painting), translucent wet-on-wet washes on cold-press textured cotton paper, delicate ink and pigment blooms, high resolution fine art",
            defaultNegative = "photograph, 3d render, heavy neon cgi, plastic",
            suggestedModifierIds = listOf("color_pastel")
        ),
        StylePreset(
            id = "gouache",
            name = "Matte Gouache",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Velvety opaque matte illustration paint",
            promptTemplate = "[prompt], traditional matte gouache illustration painting, tactile brush grain, warm editorial palette, artisanal storybook brushwork",
            defaultNegative = "photograph, glossy 3d cgi"
        ),
        StylePreset(
            id = "ink_wash",
            name = "Ink Wash & Sumi-e",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Fluid sumi ink gradients with dry-brush line",
            promptTemplate = "[prompt], traditional sumi-e ink wash painting on rice paper, fluid calligraphic brushwork, atmospheric negative space, subtle mineral tint accents",
            defaultNegative = "photograph, 3d render, neon cgi",
            suggestedModifierIds = listOf("color_monochrome")
        ),
        StylePreset(
            id = "pencil_charcoal",
            name = "Pencil & Charcoal Sketch",
            medium = ImageMedium.ART,
            category = StyleCategory.PAINTING_TRADITIONAL,
            subtitle = "Graphite hatching and expressive charcoal shading",
            promptTemplate = "[prompt], detailed fine-art graphite pencil and charcoal sketch on textured cream sketchbook paper, expressive cross-hatching, dramatic tonal study",
            defaultNegative = "photograph, 3d render, glossy digital color",
            suggestedModifierIds = listOf("color_monochrome")
        ),

        // ---------------- DIGITAL & CONCEPT ART ----------------
        StylePreset(
            id = "digital_painting",
            name = "Digital Painting",
            medium = ImageMedium.ART,
            category = StyleCategory.DIGITAL_CONCEPT,
            subtitle = "Polished high-detail contemporary digital art",
            promptTemplate = "[prompt], breathtaking digital painting, richly sculpted lighting, painterly brushwork, crisp focal detail, cohesive color harmony, artstation fine art illustration",
            defaultNegative = "photograph, blurry snapshot, raw camera noise"
        ),
        StylePreset(
            id = "concept_art",
            name = "Concept Art",
            medium = ImageMedium.ART,
            category = StyleCategory.DIGITAL_CONCEPT,
            subtitle = "AAA production keyframe & environmental storytelling",
            promptTemplate = "[prompt], production concept art keyframe, atmospheric perspective, cinematic composition, matte painting polish, crisp silhouette and environmental storytelling",
            defaultNegative = "amateur snapshot, plain background"
        ),
        StylePreset(
            id = "fantasy_painting",
            name = "Fantasy Illustration",
            medium = ImageMedium.ART,
            category = StyleCategory.DIGITAL_CONCEPT,
            subtitle = "Mythic painterly detail, luminous atmosphere",
            promptTemplate = "[prompt], epic fantasy illustration painting, intricate ornate details, luminous atmospheric glow, classic golden-age fantasy book cover artistry",
            defaultNegative = "modern photograph, snapshot, plain selfie",
            suggestedModifierIds = listOf("eff_ethereal")
        ),
        StylePreset(
            id = "illustration_flat",
            name = "Editorial Flat Vector",
            medium = ImageMedium.ART,
            category = StyleCategory.DIGITAL_CONCEPT,
            subtitle = "Clean geometric shapes & modern screenprint balance",
            promptTemplate = "[prompt], modern editorial flat vector illustration, crisp geometric shapes, harmonious limited screenprint palette, clean graphic composition",
            defaultNegative = "photograph, photorealistic, messy grime, 3d render"
        ),
        StylePreset(
            id = "art_nouveau",
            name = "Art Nouveau (Mucha)",
            medium = ImageMedium.ART,
            category = StyleCategory.DIGITAL_CONCEPT,
            subtitle = "Organic whiplash contours & gilded ornamental frames",
            promptTemplate = "[prompt], Art Nouveau decorative lithograph poster illustration, flowing organic whiplash linework, stained-glass botanical motifs, muted gold and jewel tones",
            defaultNegative = "modern photograph, 3d cgi"
        ),
        StylePreset(
            id = "retrowave",
            name = "80s Retrowave / Synthwave",
            medium = ImageMedium.ART,
            category = StyleCategory.DIGITAL_CONCEPT,
            subtitle = "Airbrushed chrome, laser grids & neon twilight",
            promptTemplate = "[prompt], 1980s airbrushed retrowave synthwave poster art, glowing magenta and cyan horizon, chrome highlights, analog VHS nostalgia",
            defaultNegative = "casual daylight snapshot",
            suggestedModifierIds = listOf("color_neon")
        ),

        // ---------------- ANIME & COMIC ----------------
        StylePreset(
            id = "anime_standard",
            name = "Anime Art",
            medium = ImageMedium.ART,
            category = StyleCategory.ANIME_COMIC,
            subtitle = "Crisp Japanese anime illustration & cel shading",
            promptTemplate = "anime artwork of [prompt], vibrant cel shading, clean expressive linework, luminous atmospheric anime illustration, best quality",
            defaultNegative = "photograph, realistic skin pores, 3d cgi render"
        ),
        StylePreset(
            id = "anime_ghibli",
            name = "Studio Ghibli Pastoral",
            medium = ImageMedium.ART,
            category = StyleCategory.ANIME_COMIC,
            subtitle = "Hand-painted gouache skies & warm nostalgia",
            promptTemplate = "[prompt], hand-painted Studio Ghibli inspired anime film background and character art, lush cumulus clouds, warm sunlit gouache foliage, gentle nostalgia",
            defaultNegative = "photograph, dark gritty 3d cgi, harsh neon"
        ),
        StylePreset(
            id = "anime_90s_vintage",
            name = "90s Cel Anime Screencap",
            medium = ImageMedium.ART,
            category = StyleCategory.ANIME_COMIC,
            subtitle = "1990s OVA cel ink, halation glow & soft grain",
            promptTemplate = "[prompt], 1990s retro OVA cel anime film screencap, hand-inked outlines, subtle CRT soft bloom, vintage painted backdrop, authentic anime film grain",
            defaultNegative = "modern 3d cgi, photograph"
        ),
        StylePreset(
            id = "comic_manga",
            name = "Manga Ink & Screentone",
            medium = ImageMedium.ART,
            category = StyleCategory.ANIME_COMIC,
            subtitle = "Dynamic G-pen linework & crisp manga screentones",
            promptTemplate = "[prompt], detailed Japanese manga illustration, crisp G-pen ink linework, dramatic speed lines, halftone screentone shading",
            defaultNegative = "photograph, blurry 3d render",
            suggestedModifierIds = listOf("color_monochrome")
        ),
        StylePreset(
            id = "comic_franco_belgian",
            name = "Ligne Claire / European Comic",
            medium = ImageMedium.ART,
            category = StyleCategory.ANIME_COMIC,
            subtitle = "Clean ink contours & warm Franco-Belgian color",
            promptTemplate = "[prompt], classic Franco-Belgian ligne claire comic art illustration, uniform clean black ink lines, flat sunlit architectural coloring, storybook adventure panel",
            defaultNegative = "photograph, 3d cgi, messy charcoal"
        ),
        StylePreset(
            id = "cartoon_2d",
            name = "Classic 2D Animation",
            medium = ImageMedium.ART,
            category = StyleCategory.ANIME_COMIC,
            subtitle = "Expressive hand-drawn animated feature appeal",
            promptTemplate = "[prompt], classic 2D hand-drawn animated feature illustration, fluid expressive silhouettes, lively ink-and-paint cel shading, rich painted backdrop",
            defaultNegative = "photograph, live action"
        ),

        // ---------------- 3D, CRAFT & GRAPHIC ----------------
        StylePreset(
            id = "disney_3d",
            name = "Stylized 3D Animation",
            medium = ImageMedium.ART,
            category = StyleCategory.DIMENSIONAL_CRAFT,
            subtitle = "Subsurface studio 3D sculpt & cinema bokeh",
            promptTemplate = "stylized 3D animated feature render of [prompt], soft subsurface scattering, tactile cloth and surface shaders, warm studio rim lighting, shallow depth of field",
            defaultNegative = "flat 2d sketch, raw street photograph"
        ),
        StylePreset(
            id = "claymation",
            name = "Stop-Motion Claymation",
            medium = ImageMedium.ART,
            category = StyleCategory.DIMENSIONAL_CRAFT,
            subtitle = "Handcrafted plasticine miniature with studio tilt-shift",
            promptTemplate = "[prompt], handcrafted stop-motion claymation diorama set, subtle sculpted plasticine fingerprints, miniature practical studio lighting, tilt-shift lens",
            defaultNegative = "flat drawing, anime lineart",
            suggestedModifierIds = listOf("eff_tilt_shift")
        ),
        StylePreset(
            id = "paper_craft",
            name = "Layered Paper Diorama",
            medium = ImageMedium.ART,
            category = StyleCategory.DIMENSIONAL_CRAFT,
            subtitle = "Cut cardstock relief layers with soft shadows",
            promptTemplate = "[prompt], intricate layered cut-paper craft diorama, crisp cardstock edges, warm backlit shadowbox depth, artisanal tactile paper fibers",
            defaultNegative = "photograph of real skin, blurry snapshot"
        ),
        StylePreset(
            id = "stained_glass",
            name = "Illuminated Stained Glass",
            medium = ImageMedium.ART,
            category = StyleCategory.DIMENSIONAL_CRAFT,
            subtitle = "Cathedral leaded glass glowing in sunlight",
            promptTemplate = "[prompt], glowing cathedral stained glass mosaic artwork, bold dark lead cames separating jewel-toned translucent glass panes, radiant backlit glow",
            defaultNegative = "modern photograph, 3d plastic render"
        ),
        StylePreset(
            id = "pixel_art",
            name = "16-Bit Pixel Art",
            medium = ImageMedium.ART,
            category = StyleCategory.DIMENSIONAL_CRAFT,
            subtitle = "Crisp indexed-palette sprite & dithering craft",
            promptTemplate = "[prompt], crisp artisanal 16-bit pixel art, deliberate sprite clusters, clean indexed color palette, subtle dithering shading",
            defaultNegative = "blurry photograph, smooth 3d render"
        ),
        StylePreset(
            id = "woodcarving",
            name = "Carved Relief Woodcraft",
            medium = ImageMedium.ART,
            category = StyleCategory.DIMENSIONAL_CRAFT,
            subtitle = "Hand-chiseled hardwood sculpture & grain texture",
            promptTemplate = "[prompt], handcrafted carved basswood relief sculpture, crisp chisel bevels, rich natural wood grain, warm gallery spotlight",
            defaultNegative = "anime, flat digital vector"
        )
    )

    val modifiers: List<StyleModifier> = listOf(
        // SHOT & FRAMING
        StyleModifier("shot_closeup", ModifierGroup.SHOT, "Close-up", "close-up shot"),
        StyleModifier("shot_extreme_cu", ModifierGroup.SHOT, "Extreme Close-up", "extreme close-up"),
        StyleModifier("shot_portrait", ModifierGroup.SHOT, "Portrait Framing", "portrait framing"),
        StyleModifier("shot_wide", ModifierGroup.SHOT, "Wide-angle", "wide-angle shot"),
        StyleModifier("shot_low", ModifierGroup.SHOT, "Low-angle", "low-angle shot"),
        StyleModifier("shot_high", ModifierGroup.SHOT, "High-angle", "high-angle shot"),
        StyleModifier("shot_aerial", ModifierGroup.SHOT, "Aerial View", "aerial view"),
        StyleModifier("shot_macro", ModifierGroup.SHOT, "Macro", "macro detail shot"),
        StyleModifier("shot_establishing", ModifierGroup.SHOT, "Establishing", "establishing wide scene"),
        StyleModifier("shot_dramatic", ModifierGroup.SHOT, "Dramatic Angle", "dramatic angle, dynamic composition"),
        StyleModifier("shot_handheld", ModifierGroup.SHOT, "Handheld", "handheld framing", ImageMedium.PHOTO),

        // COLOR GRADING
        StyleModifier("color_vibrant", ModifierGroup.COLOR, "Vibrant", "vibrant color palette"),
        StyleModifier("color_warm", ModifierGroup.COLOR, "Warm Tones", "warm color grading"),
        StyleModifier("color_cool", ModifierGroup.COLOR, "Cool Tones", "cool-toned color grading"),
        StyleModifier("color_pastel", ModifierGroup.COLOR, "Pastel", "soft pastel palette"),
        StyleModifier("color_muted", ModifierGroup.COLOR, "Muted Film", "muted cinematic colors"),
        StyleModifier("color_neon", ModifierGroup.COLOR, "Neon Glow", "neon color palette"),
        StyleModifier("color_duotone", ModifierGroup.COLOR, "Duotone", "duotone color grading"),
        StyleModifier("color_monochrome", ModifierGroup.COLOR, "Monochrome", "monochrome, tonal contrast"),

        // LENS & ART EFFECTS
        StyleModifier("eff_golden_hour", ModifierGroup.EFFECT, "Golden Hour", "golden hour sunlight"),
        StyleModifier("eff_bokeh", ModifierGroup.EFFECT, "Bokeh", "creamy bokeh", ImageMedium.PHOTO),
        StyleModifier("eff_shallow_dof", ModifierGroup.EFFECT, "Shallow DOF", "shallow depth of field"),
        StyleModifier("eff_tilt_shift", ModifierGroup.EFFECT, "Tilt-Shift", "tilt-shift miniature depth"),
        StyleModifier("eff_lens_flare", ModifierGroup.EFFECT, "Lens Flare", "subtle optical lens flare"),
        StyleModifier("eff_light_leaks", ModifierGroup.EFFECT, "Light Leaks", "warm analog light leaks", ImageMedium.PHOTO),
        StyleModifier("eff_chromatic", ModifierGroup.EFFECT, "Chromatic", "subtle chromatic aberration"),
        StyleModifier("eff_long_exp", ModifierGroup.EFFECT, "Long Exposure", "long exposure motion trails", ImageMedium.PHOTO),
        StyleModifier("eff_ethereal", ModifierGroup.EFFECT, "Ethereal Glow", "ethereal volumetric god rays, dreamy atmosphere"),
        StyleModifier("eff_cel", ModifierGroup.EFFECT, "Bold Cel Shade", "bold crisp ink linework, cel shading", ImageMedium.ART),
        StyleModifier("eff_silhouette", ModifierGroup.EFFECT, "Silhouette", "dramatic backlit silhouette")
    )

    fun presetById(id: String?): StylePreset =
        presets.firstOrNull { it.id == id } ?: presets.first()

    fun presetsForMedium(medium: ImageMedium): List<StylePreset> {
        return when (medium) {
            ImageMedium.AUTO -> presets
            ImageMedium.PHOTO -> presets.filter { it.id == "no_style" || it.id == "random_style" || it.medium == ImageMedium.PHOTO }
            ImageMedium.ART -> presets.filter { it.id == "no_style" || it.id == "random_style" || it.medium == ImageMedium.ART }
        }
    }

    fun modifiersForMedium(medium: ImageMedium): List<StyleModifier> =
        if (medium == ImageMedium.AUTO) modifiers
        else modifiers.filter { it.suitableFor == ImageMedium.AUTO || it.suitableFor == medium }

    /**
     * Composes a prompt + negative prompt under the user's Photo/Art medium and Style preset choices.
     */
    fun applyStyleAndModifiers(
        rawPrompt: String,
        baseNegative: String,
        styleState: StyleSelectionState,
        random: Random = Random.Default
    ): ResolvedStyleWrap {
        val cleanPrompt = rawPrompt.trim()
        val chosenPreset = resolveConcretePreset(styleState, random)
        val effectiveMedium = when {
            styleState.medium != ImageMedium.AUTO -> styleState.medium
            chosenPreset.medium != ImageMedium.AUTO -> chosenPreset.medium
            else -> ImageMedium.AUTO
        }

        // Apply preset template around cleanPrompt
        var framed = if (chosenPreset.id == "no_style") {
            when (effectiveMedium) {
                ImageMedium.PHOTO -> "Real-life photograph of $cleanPrompt, natural photography optics, authentic photographic realism"
                ImageMedium.ART -> "Artwork illustration of $cleanPrompt, expressive artistic medium"
                ImageMedium.AUTO -> cleanPrompt
            }
        } else {
            val replaced = chosenPreset.promptTemplate.replace("[prompt]", cleanPrompt)
            CurlyEvaluator.evaluateCurlyFallback(replaced, random)
        }

        // Enforce Photo vs Art explicitly when user locked Photo/Art even with a style chosen
        if (styleState.medium == ImageMedium.PHOTO && chosenPreset.medium == ImageMedium.ART) {
            framed = "Photographic real-world interpretation of $cleanPrompt, authentic camera optics"
        } else if (styleState.medium == ImageMedium.ART && chosenPreset.medium == ImageMedium.PHOTO) {
            framed = "Illustrated artistic interpretation of $cleanPrompt"
        }

        // Append selected modifiers
        val modMap = modifiers.associateBy { it.id }
        val activeModTags = styleState.selectedModifierIds.mapNotNull { modMap[it]?.promptTag }
        if (activeModTags.isNotEmpty()) {
            framed = "$framed, ${activeModTags.joinToString(", ")}"
        }

        // Merge negative prompts cleanly
        val mediumDefaultNeg = when (effectiveMedium) {
            ImageMedium.PHOTO -> if (chosenPreset.defaultNegative.isBlank()) "cartoon, anime, illustration, painting, 3d cgi" else ""
            ImageMedium.ART -> if (chosenPreset.defaultNegative.isBlank()) "casual camera snapshot, webcam noise" else ""
            ImageMedium.AUTO -> ""
        }
        val combinedNegative = listOf(
            baseNegative.trim(),
            chosenPreset.defaultNegative.trim(),
            mediumDefaultNeg,
            styleState.customNegativeTags.trim()
        ).filter { it.isNotEmpty() }.joinToString(", ")

        val styleLabel = if (chosenPreset.id == "no_style") null else chosenPreset.name
        val mediumLabel = if (effectiveMedium == ImageMedium.AUTO) null else effectiveMedium.label

        return ResolvedStyleWrap(
            positivePrompt = framed.trim(),
            negativePrompt = combinedNegative,
            appliedStyleName = styleLabel,
            appliedMediumLabel = mediumLabel
        )
    }

    private fun resolveConcretePreset(styleState: StyleSelectionState, random: Random): StylePreset {
        val selected = presetById(styleState.presetId)
        if (!selected.isRandomRoll) {
            // If user toggled Photo/Art explicitly and selected preset belongs to the opposite medium, pick matching
            if (styleState.medium != ImageMedium.AUTO &&
                selected.medium != ImageMedium.AUTO &&
                selected.medium != styleState.medium
            ) {
                return rollRandomPreset(styleState.medium, random)
            }
            return selected
        }
        return rollRandomPreset(styleState.medium, random)
    }

    fun rollRandomPreset(medium: ImageMedium, random: Random = Random.Default): StylePreset {
        val pool = presets.filter {
            !it.isRandomRoll && it.id != "no_style" &&
                (medium == ImageMedium.AUTO || it.medium == medium)
        }
        return if (pool.isEmpty()) presets.first() else pool[random.nextInt(pool.size)]
    }

    /**
     * Generates a compact directive block injected into AI prompt brainstorming when `biasBrainstorming` is enabled.
     */
    fun buildBrainstormingStyleBias(styleState: StyleSelectionState): String {
        if (!styleState.biasBrainstorming) return ""
        val parts = mutableListOf<String>()
        when (styleState.medium) {
            ImageMedium.PHOTO -> parts += "Medium requirement: Write every prompt strictly as a real-world PHOTOGRAPH (specify camera, lens, natural or studio lighting, photographic realism — never describe it as a painting, drawing, anime, or 3D illustration)."
            ImageMedium.ART -> parts += "Medium requirement: Write every prompt strictly as ARTWORK / ILLUSTRATION / PAINTING (focus on artistic medium, brushwork, line art, palette, or sculptural craft — never describe it as a casual camera photo or DSLR snapshot)."
            ImageMedium.AUTO -> Unit
        }
        val preset = presetById(styleState.presetId)
        if (preset.id != "no_style" && !preset.isRandomRoll) {
            parts += "Preferred visual style: '${preset.name}' (${preset.subtitle}). Harmonize lighting, textures, and composition hints with this aesthetic."
        }
        val modLabels = styleState.selectedModifierIds.mapNotNull { id ->
            modifiers.firstOrNull { it.id == id }?.promptTag
        }
        if (modLabels.isNotEmpty()) {
            parts += "Requested visual modifiers: ${modLabels.joinToString(", ")}."
        }
        if (parts.isEmpty()) return ""
        return "\n\n<medium_and_style_preference>\n${parts.joinToString("\n")}\n</medium_and_style_preference>"
    }
}
