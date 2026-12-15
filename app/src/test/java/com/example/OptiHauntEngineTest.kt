package com.example

import com.example.domain.engine.BrainstormPromptBuilder
import com.example.domain.engine.CurlyEvaluator
import com.example.domain.engine.DiffAndPickedEngine
import com.example.domain.engine.InfSugMode
import com.example.domain.engine.PromptEvolutionEngine
import com.example.domain.engine.StyleCatalog
import com.example.domain.model.DiffOpKind
import com.example.domain.model.FeedTile
import com.example.domain.model.ImageMedium
import com.example.domain.model.InfluenceMarkRecord
import com.example.domain.model.OptiHauntParams
import com.example.domain.model.PromptOrigin
import com.example.domain.model.PromptRecord
import com.example.domain.model.SessionDataSnapshot
import com.example.domain.model.StyleSelectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OptiHauntEngineTest {

    @Test
    fun `curly evaluator validates balanced braces and expands options`() {
        assertTrue(CurlyEvaluator.isValidCurlyBlocks("a {red|blue} {cat|dog}"))
        assertFalse(CurlyEvaluator.isValidCurlyBlocks("a {red|{blue|green}}"))
        assertFalse(CurlyEvaluator.isValidCurlyBlocks("unclosed {red|blue"))
        assertFalse(CurlyEvaluator.isValidCurlyBlocks("stray } brace"))

        val expanded = CurlyEvaluator.evaluateCurlyFallback("a {gold|silver} lantern", Random(42))
        assertTrue(expanded == "a gold lantern" || expanded == "a silver lantern")
    }

    @Test
    fun `batch rule roller preserves empty branch probabilities`() {
        val results = (0..30).map { CurlyEvaluator.rollBatchRule("{rainy|} night", Random(it)) }
        assertTrue(results.any { it == "rainy night" })
        assertTrue(results.any { it == "night" })
    }

    @Test
    fun `parseTypedPrompts keeps 16-9 and 3-D intact while stripping numbered lists`() {
        val input = """
            1. 16:9 shot of 3-D lantern fox
            2) 2-headed dragon in mist
        """.trimIndent()
        val parsed = CurlyEvaluator.parseTypedPrompts(input)
        assertEquals(2, parsed.size)
        assertEquals("16:9 shot of 3-D lantern fox", parsed[0])
        assertEquals("2-headed dragon in mist", parsed[1])
    }

    @Test
    fun `style catalog separates photo vs art and wraps prompts and negatives`() {
        val photoPresets = StyleCatalog.presetsForMedium(ImageMedium.PHOTO)
        val artPresets = StyleCatalog.presetsForMedium(ImageMedium.ART)
        assertTrue(photoPresets.any { it.id == "cinematic_photo" })
        assertFalse(photoPresets.any { it.id == "watercolor" })
        assertTrue(artPresets.any { it.id == "watercolor" })
        assertFalse(artPresets.any { it.id == "cinematic_photo" })

        val state = StyleSelectionState(
            mediumKey = ImageMedium.ART.key,
            presetId = "watercolor",
            selectedModifierIds = listOf("eff_golden_hour"),
            customNegativeTags = "watermark",
            liveWrapEnabled = true,
            biasBrainstorming = true
        )
        val wrapped = StyleCatalog.applyStyleAndModifiers("fox in rain", "blurry", state, Random(1))
        assertTrue(wrapped.positivePrompt.contains("fox in rain"))
        assertTrue(wrapped.positivePrompt.contains("watercolor"))
        assertTrue(wrapped.positivePrompt.contains("golden hour"))
        assertTrue(wrapped.negativePrompt.contains("blurry"))
        assertTrue(wrapped.negativePrompt.contains("watermark"))
        assertEquals("Art", wrapped.appliedMediumLabel)
    }

    @Test
    fun `random style rolls exclusively within selected medium`() {
        val photoRandomState = StyleSelectionState(mediumKey = ImageMedium.PHOTO.key, presetId = "random_style")
        val wrapped = StyleCatalog.applyStyleAndModifiers("street market", "", photoRandomState, Random(7))
        assertEquals("Photo", wrapped.appliedMediumLabel)
        assertNotNull(wrapped.appliedStyleName)
    }

    @Test
    fun `evolution engine prioritizes manual then steered then scored over untested`() {
        val now = 100_000L
        val params = OptiHauntParams(explorationRate = 0.0) // exploit when scored available
        val aiScored = PromptRecord(
            id = "p1", text = "scored", ver = 1, used = 2, votes = 2, score = 1.0, readyAt = 0L
        )
        val steered = PromptRecord(
            id = "p2", text = "steered", ver = 1, influenced = true, readyAt = 0L
        )
        val manual = PromptRecord(
            id = "p3", text = "manual", ver = 1, origin = PromptOrigin.MANUAL.key, readyAt = 0L
        )

        val firstPick = PromptEvolutionEngine.choosePromptForTask(
            orderedPrompts = listOf(aiScored, steered, manual),
            instVersion = 1,
            freshPromptsOnly = false,
            prioritizeSteered = true,
            focusedPromptId = null,
            params = params,
            nowMs = now
        )
        assertEquals("p3", firstPick?.id)

        val secondPick = PromptEvolutionEngine.choosePromptForTask(
            orderedPrompts = listOf(aiScored, steered),
            instVersion = 1,
            freshPromptsOnly = false,
            prioritizeSteered = true,
            focusedPromptId = null,
            params = params,
            nowMs = now
        )
        assertEquals("p2", secondPick?.id)
    }

    @Test
    fun `queue clear plan spares manual and steered prompts when requested`() {
        val prompts = listOf(
            PromptRecord(id = "a1", text = "plain ai", ver = 1),
            PromptRecord(id = "a2", text = "steered", ver = 1, influenced = true),
            PromptRecord(id = "a3", text = "manual", ver = 1, origin = PromptOrigin.MANUAL.key),
            PromptRecord(id = "a4", text = "already used", ver = 1, used = 1)
        )
        val plan = PromptEvolutionEngine.computeQueueClearPlan(prompts, instVersion = 1)
        assertEquals(3, plan.totalRemovable)
        assertEquals(1, plan.removableAfterSpared)
        assertEquals(1, plan.sparedSteeredCount)
        assertEquals(1, plan.sparedManualCount)
        assertEquals(setOf("a1"), plan.targetIdsKeepingYours)
    }

    @Test
    fun `spin off trims older versions while keeping cutoff upvoted tiles`() {
        val snap = SessionDataSnapshot(
            sessionName = "Neon",
            instVersion = 3,
            prompts = mapOf(
                "p1" to PromptRecord(id = "p1", text = "old", ver = 1, used = 1, votes = 1, score = 1.0),
                "p2" to PromptRecord(id = "p2", text = "mid", ver = 2, used = 1, votes = 1, score = 1.0),
                "p3" to PromptRecord(id = "p3", text = "new", ver = 3, used = 1, votes = 1, score = 1.0)
            ),
            order = listOf("p1", "p2", "p3"),
            feedTiles = listOf(
                FeedTile(taskId = "t1", promptId = "p1", resolvedPrompt = "old", promptTemplate = "old", ver = 1, upvoted = true, isLoading = false),
                FeedTile(taskId = "t2", promptId = "p2", resolvedPrompt = "mid", promptTemplate = "mid", ver = 2, upvoted = true, isLoading = false),
                FeedTile(taskId = "t3", promptId = "p3", resolvedPrompt = "new", promptTemplate = "new", ver = 3, upvoted = false, isLoading = false)
            )
        )
        val trimmed = PromptEvolutionEngine.trimSessionData(snap, keepN = 2)
        assertEquals(2, trimmed.prompts.size)
        assertFalse(trimmed.prompts.containsKey("p1"))
        assertTrue(trimmed.prompts.containsKey("p2"))
        assertTrue(trimmed.prompts.containsKey("p3"))
        assertEquals(2, trimmed.feedTiles.size)
    }

    @Test
    fun `word diff and union-find mark grouping match optihaunt semantics`() {
        val diff = DiffAndPickedEngine.computeWordDiff(
            "a red fox in mist",
            "a golden fox in bright mist"
        )
        assertNotNull(diff)
        assertTrue(diff!!.any { it.kind == DiffOpKind.DEL && it.text == "red" })
        assertTrue(diff.any { it.kind == DiffOpKind.INS && it.text == "golden" })

        val pending = listOf(
            InfluenceMarkRecord(taskId = "t1", cacheId = "c1", text = "fox", anti = false)
        )
        val committed = mapOf(
            1 to listOf(InfluenceMarkRecord(taskId = "t2", cacheId = "c1", text = "fox", anti = true))
        )
        val grouped = DiffAndPickedEngine.pkGroupMarks(pending, committed)
        assertEquals(1, grouped.size)
        assertTrue(grouped[0].hasInf)
        assertTrue(grouped[0].hasAnti)
    }

    @Test
    fun `ai help reply cleaner strips preambles and closes tags cleanly`() {
        val built = BrainstormPromptBuilder.infSugBuildRequest(
            locked = "lantern alley",
            draft = "lantern alley",
            marks = listOf(InfluenceMarkRecord(text = "wet cobblestones", anti = false)),
            note = "make moodier",
            mode = InfSugMode.EXPAND
        )
        assertTrue(built.explainsChoices)
        assertEquals(1, built.likedCount)

        val raw = "<new_instruction>\nSure, here is your instruction:\n\"wet cobblestone {midnight|dusk} lantern alley\"\n</new_instruction>"
        val parsed = BrainstormPromptBuilder.infSugParseReply(raw, streaming = false)
        assertTrue(parsed.closed)
        assertEquals("wet cobblestone {midnight|dusk} lantern alley", parsed.text)
        assertFalse(BrainstormPromptBuilder.infSugLooksCutOff(parsed.text, parsed.closed))
        assertNull(StyleCatalog.buildBrainstormingStyleBias(StyleSelectionState()).takeIf { it.isNotEmpty() })
    }
}
