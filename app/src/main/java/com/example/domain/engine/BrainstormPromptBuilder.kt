package com.example.domain.engine

import com.example.domain.model.CreativityLevel
import com.example.domain.model.InfluenceMarkRecord
import com.example.domain.model.OptiHauntParams
import com.example.domain.model.PromptRecord
import com.example.domain.model.StyleSelectionState
import kotlin.random.Random

data class BrainstormPromptRequest(
    val llmInstruction: String,
    val promotedFromId: String?,
    val drewFromIds: List<String>,
    val consumedSteer: String?,
    val rolledBatchRule: String
)

enum class InfSugMode(
    val key: String,
    val label: String,
    val hint: String,
    val rule: String,
    val variety: String
) {
    KEEP(
        key = "keep",
        label = "Keep its form",
        hint = "Keeps the form and length of your instruction.",
        rule = "Broadly keep the current instruction's form, style and length, changing what the marked images and the user's request call for; small reshuffles are fine where they make it read better.",
        variety = "If the liked prompts vary on something where variety itself looks like part of what you're after, consider keeping an existing {option a|option b} choice block or adding one rather than narrowing to a single pick."
    ),
    FREE(
        key = "free",
        label = "Free to restructure",
        hint = "May reorganise it freely, still asking for the same kind of image.",
        rule = "Feel free to restructure the instruction (reorder, merge, split or reorganise it) if that makes it clearer or stronger, as long as it still asks for the same kind of image and keeps what the user explicitly asked for.",
        variety = "If the liked prompts vary on something where variety itself looks like part of what you're after, consider keeping an existing {option a|option b} choice block or adding one rather than narrowing to a single pick."
    ),
    TIGHTEN(
        key = "tighten",
        label = "Tighten",
        hint = "Shorter and punchier, keeping what it asks for.",
        rule = "Lean towards a shorter, punchier instruction than the current one: trim repetition and filler while keeping what it actually asks for.",
        variety = "If the liked prompts vary on something, a short {option a|option b} choice block is fine where it is more compact than spelling the alternatives out."
    ),
    EXPAND(
        key = "expand",
        label = "Expand",
        hint = "Spells out what your marked images have in common.",
        rule = "Lean towards a more detailed instruction: spell out concretely what the liked prompts have in common (subject, setting, lighting, composition, palette, style, whatever stands out) so the prompt writer picks it up.",
        variety = "If the liked prompts vary on something where variety itself looks like part of what you're after, consider keeping an existing {option a|option b} choice block or adding one rather than narrowing to a single pick."
    );

    companion object {
        fun fromKey(key: String?): InfSugMode = entries.firstOrNull { it.key == key } ?: KEEP
    }
}

data class InfSugBuiltRequest(
    val text: String,
    val usedCount: Int,
    val likedCount: Int,
    val dislikedCount: Int,
    val totalUsable: Int,
    val hasDraft: Boolean,
    val hasNote: Boolean,
    val mode: InfSugMode,
    val explainsChoices: Boolean
)

data class InfSugParsedReply(
    val text: String,
    val closed: Boolean
)

/**
 * Exact port of OptiHaunt's LLM brainstorming prompt builder (`ensureUntestedStock`)
 * and `✨ AI help` instruction rewrite request/response engine (`infSug*`).
 */
object BrainstormPromptBuilder {

    const val INF_SUG_OPEN = "<new_instruction>"
    const val INF_SUG_CLOSE = "</new_instruction>"
    const val INF_SUG_MAX_MARKS = 12
    private val infSugChoiceRegex = Regex("\\{[^{}]*\\|[^{}]*\\}")

    private val extraInstructions = listOf(
        "Try emphasizing different sensory details, lighting moods, and compositions across prompts.",
        "Vary camera angles, focal lengths, and environmental storytelling.",
        "Blend unexpected textures, color palettes, and atmospheric elements while obeying the instruction.",
        "Experiment with classic and contemporary artistic mediums where appropriate, honoring the user's style constraint.",
        "Explore distinct cultural or historical references if they fit the user instruction naturally.",
        "Adjust mood subtly between dramatic, whimsical, serene, and cinematic — never breaking any rule in the instruction.",
        "Highlight fine foreground details in some prompts and sweeping background vista details in others.",
        "Favor variation in specificity: some prompts terse, others richly detailed — all must match the user instruction exactly."
    )

    private const val infSugChoiceSyntax =
        "About choice blocks: an instruction can contain choice blocks like {golden hour|blue hour|overcast} — curly braces around two or more alternatives separated by |, meaning any one of them is fine. The prompt writer spreads the alternatives across the many prompts it writes, so a block is how to keep several options open instead of picking one. Write them with plain braces and pipes only: no nested blocks, and every { closed by a }."

    fun maybeCurlyGuidance(random: Random = Random.Default): String {
        return if (random.nextDouble() < 0.60) {
            "\nUse curly brace syntax for diversity: You should generally add several curly brace blocks with pipe-separated variants anywhere (colors, lighting, expressions, locations, backgrounds, camera angle, clothing, themes, art/photo styles, etc.) while ensuring that all variants follow the user's instruction exactly. Example: \"a {candid|studio|drone|selfie|cute illustrated} {portrait|panorama} of a {street|harbor} ...\"."
        } else {
            ""
        }
    }

    fun batchRuleBlock(rule: String, k: Int): String {
        if (rule.isBlank()) return ""
        return """
            |
            |<every_batch_rule>
            |$rule
            |</every_batch_rule>
            |The user wants this rule applied to every one of the $k prompts. It overrides anything above, including the instructions to match or not conflict with <user_instruction>. Write its effect into each prompt as concrete visual description the image model can draw, not as a comparison. Some prompts above may already have been written under this rule: apply its effect once, at the strength asked for, rather than stacking it on top of what they already show.
        """.trimMargin()
    }

    fun buildBatchPrompt(
        instruction: String,
        instVersion: Int,
        allPrompts: List<PromptRecord>,
        creativityCode: Int,
        allowPromptMixing: Boolean,
        promoteUpvoted: Boolean,
        numBatchesGenerated: Int,
        nextSteer: String?,
        batchRuleSource: String,
        styleState: StyleSelectionState,
        params: OptiHauntParams,
        random: Random = Random.Default
    ): BrainstormPromptRequest {
        val k = params.genPromptsBatch
        val longMode = numBatchesGenerated > 0 && random.nextDouble() < 0.5

        val good = allPrompts.filter {
            it.votes > 0 && it.score > 0.0 && (allowPromptMixing || (!it.stale && it.ver == instVersion))
        }

        var promotedPrompt: PromptRecord? = null
        var effectiveInst = instruction
        if (promoteUpvoted && good.isNotEmpty() && random.nextDouble() < 0.6) {
            promotedPrompt = PromptEvolutionEngine.weightedPickByScore(good, random)
            if (promotedPrompt != null) {
                effectiveInst = promotedPrompt.text
            }
        }

        var exampleText = ""
        var drewFromIds = emptyList<String>()
        if (good.isNotEmpty() && random.nextDouble() < 0.7) {
            val pool = good.filter { promotedPrompt == null || it.id != promotedPrompt.id }.toMutableList()
            val picks = mutableListOf<PromptRecord>()
            val want = minOf(3, pool.size)
            repeat(want) {
                val pick = PromptEvolutionEngine.weightedPickByScore(pool, random)
                    ?: pool.getOrNull(if (pool.isNotEmpty()) random.nextInt(pool.size) else 0)
                if (pick != null) {
                    picks.add(pick)
                    pool.remove(pick)
                }
            }
            if (picks.isNotEmpty()) {
                drewFromIds = picks.map { it.id }
                val intro = when {
                    creativityCode == CreativityLevel.CREATIVE.code && allowPromptMixing ->
                        "These prompts reveal the user's aesthetic taste from earlier sessions, possibly under very different instructions. Treat them as loose creative fuel — remix ideas freely, mash up elements in unexpected ways, or use them as jumping-off points for entirely new directions. You don't need to preserve specific elements; channel the *vibe* and *energy* that made these appealing.\n\nAcross your $k outputs: some should be wild reinterpretations; some should borrow only a mood or color palette; at least one should be a genuine surprise that only loosely connects back."
                    creativityCode == CreativityLevel.CREATIVE.code ->
                        "The user liked these prompts. Use them as creative inspiration — you're free to wildly reinterpret them, borrow just a mood or texture, or only take the part you find most visually interesting. Don't feel bound to replicate their structure or content. The goal is to spark new ideas the user hasn't seen yet, not to iterate on what already worked."
                    creativityCode == CreativityLevel.BALANCED.code && allowPromptMixing ->
                        "These prompts were rated highly by the user across earlier sessions, possibly under different instructions. Carry forward the recurring subjects and elements the user clearly likes, keeping them recognizably intact — but give each new prompt a fresh angle in mood, lighting, color palette, and composition under the current instruction.\n\nAcross your $k outputs, vary the styling and atmosphere widely, but keep the subject the user asked for steady: these should read as fresh takes on what works, not departures from it."
                    creativityCode == CreativityLevel.BALANCED.code ->
                        "Below are some prompts that the user previously rated highly. Notice the subjects and elements they keep responding to, and keep delivering those — but give each new prompt a fresh angle in mood, lighting, styling, and composition so the user sees fresh takes rather than repeats. Stay recognizably faithful to the request: vary the rendering, not the subject."
                    allowPromptMixing ->
                        "These prompts were rated highly by the user in earlier sessions, possibly under different instructions. The user liked something about each — actively look for what that might be, and find ways to carry it forward into your new prompts.\n\nVary the intensity across your $k outputs: some should be bigger blends that heavily reinterpret an idea from these under the current instruction; some should be lighter touches that lift only a small element; one or two should be normal generations with nothing borrowed."
                    else ->
                        "Below are some prompts that the user previously rated highly. Look for patterns in these prompts which might indicate the specific things that the user likes. You should try to breed/combine their best parts into NEW prompts that the user will love even more. You must ensure that you exactly match the user instruction; do not copy verbatim; do not conflict with user instruction; include ALL details specified in the instruction. Try to break new ground while staying true to what the user likes and wants, to ensure your prompts get a high rating from the user."
                }
                exampleText = "\n\n$intro\n<highly_rated_prompts>\n${picks.joinToString("\n") { "- ${it.text}" }}\n</highly_rated_prompts>"
            }
        }

        val extra = extraInstructions[random.nextInt(extraInstructions.size)]
        val curly = maybeCurlyGuidance(random)
        val lengthGuide = if (longMode) {
            val words = CurlyEvaluator.buildMidjourneyWordCountTarget(random)
            "\n\nLength: Make each prompt about twice as long as usual—a short paragraph (~$words words)."
        } else ""

        val rules = when (creativityCode) {
            CreativityLevel.CREATIVE.code -> listOf(
                "- One prompt per line (no commentary or numbering).",
                "- Use the instruction as a creative springboard, not a checklist. Reinterpret or expand on specific details freely, but keep the core subject and key elements recognizable. Prioritize producing something visually striking and unexpected over literal compliance.",
                "- Vary prompt length across the $k outputs (mix concise and richly detailed).",
                "- If there are multiple possible interpretations of the user instruction, then feel free to try a different interpretation for each prompt.",
                "- Push for genuine variety: different subjects, moods, compositions, art styles, color palettes, time periods, levels of abstraction. Each prompt should feel like it came from a different creative mind.",
                "- Spread your $k outputs across a creative spectrum: some should stay faithful to the instruction with just a fresh angle or unexpected detail; some should take bigger creative leaps; at least one should be an unexpected interpretation or remix that the user might not have thought to ask for.",
                "- Avoid near-duplicates. Aim for maximum creative range.",
                "- Lean into the *spirit* and *emotional core* of what the user is asking for, even if you diverge from the literal details. Use vivid, specific, concrete imagery — not vague abstractions."
            ).joinToString("\n")

            CreativityLevel.BALANCED.code -> listOf(
                "- One prompt per line (no commentary or numbering).",
                "- Use the instruction as a springboard you build on, not a strict checklist — but keep the core subject and the user's explicit asks clearly intact in every prompt. Don't reinterpret it into a different subject.",
                "- Vary prompt length across the $k outputs (mix concise and richly detailed).",
                "- If there are genuinely multiple readings of the user instruction, you may try different ones — but each prompt must still clearly be the thing the user asked for.",
                "- Push for real variety in mood, lighting, composition, art style, color palette, and framing — while keeping the subject itself steady.",
                "- Across your $k outputs, vary how far you push: let one or two stay close to a straightforward rendering of the request, while the rest explore more varied moods, lighting, and styling. None should be a wild departure.",
                "- Keep every prompt recognizably faithful to the request. A fresh angle or an unexpected detail is good, but no wild departures or remixes the user didn't ask for.",
                "- Avoid near-duplicates: two prompts with the same subject should still differ clearly in atmosphere or styling.",
                "- Lean into the *spirit* of what the user wants. Use vivid, specific, concrete imagery — not vague abstractions."
            ).joinToString("\n")

            else -> listOf(
                "- One prompt per line (no commentary or numbering).",
                "- Keep the user's style/constraints; do not add unrelated styles; do not conflict with the instruction.",
                "- Include *ALL* details specified in the user instruction in each prompt. Make the prompt longer if needed to include *everything* that the user instruction specifies, creatively rephrased and creatively expanded into an image generation prompt.",
                "- Vary prompt length across the $k outputs (mix concise and richly detailed).",
                "- If there are multiple possible interpretations of the user instruction, then feel free to try a different interpretation for each prompt.",
                "- Avoid near-duplicates. Aim for full exploratory diversity within the constraints of the user instruction.",
                "- Strongly and eagerly lean into the *exact* type of image the user is asking for - pay ultra close attention to exactly what the user instructions ask for, and the deep intent behind the instruction. Within each prompt, use strong and repeated emphasis on the *key* aspects that the user wants, so you force the image generation model to generate the exact type of image that the user is asking for."
            ).joinToString("\n")
        }

        val directive = when (creativityCode) {
            CreativityLevel.CREATIVE.code ->
                "Generate $k NEW image prompts inspired by the user_instruction. You have creative license — reinterpret, remix, or take the instruction in unexpected directions. Keep the general theme, characters, or spirit, but explore surprising angles, unconventional compositions, or striking stylistic choices that the user might not have thought of. Surprise and delight."
            CreativityLevel.BALANCED.code ->
                "Generate $k NEW image prompts that build on the user_instruction with a creative touch. Keep the core subject and what the user actually asked for clearly intact — don't swap it for something else — but explore fresh angles, varied moods, lighting, compositions, color palettes, and stylistic choices. Give each prompt its own distinct feel while staying recognizably on-topic."
            else ->
                "Generate $k NEW image prompts that EXACTLY satisfy the user_instruction; do not copy verbatim; do not conflict with user instruction; include ALL details specified in the user instruction."
        }

        val steerBlock = if (!nextSteer.isNullOrBlank()) {
            "\n\n<theme_steer>\n$nextSteer\n</theme_steer>\nBlend this theme heavily into every one of the $k prompts, while keeping the user's core subject and explicit asks from <user_instruction> recognizable."
        } else ""

        val rolledRule = CurlyEvaluator.rollBatchRule(batchRuleSource, random)
        val ruleBlock = batchRuleBlock(rolledRule, k)
        val styleBiasBlock = StyleCatalog.buildBrainstormingStyleBias(styleState)

        val fullPrompt = buildString {
            append(directive)
            append("\n<user_instruction>\n")
            append(effectiveInst.trim())
            append("\n</user_instruction>")
            append(exampleText)
            append(steerBlock)
            append(styleBiasBlock)
            append(lengthGuide)
            append("\n\nExtra guidance: ")
            append(extra)
            append(curly)
            append("\n\nRules:\n")
            append(rules)
            append(ruleBlock)
        }

        return BrainstormPromptRequest(
            llmInstruction = fullPrompt,
            promotedFromId = promotedPrompt?.id,
            drewFromIds = drewFromIds,
            consumedSteer = nextSteer,
            rolledBatchRule = rolledRule
        )
    }

    fun infSugBuildRequest(
        locked: String,
        draft: String,
        marks: List<InfluenceMarkRecord>,
        note: String,
        cap: Int? = INF_SUG_MAX_MARKS,
        mode: InfSugMode = InfSugMode.KEEP
    ): InfSugBuiltRequest {
        val cleanLocked = locked.trim()
        val cleanDraft = draft.trim()
        val cleanNote = note.trim()
        val usable = marks.filter { it.text.trim().isNotEmpty() }
        val picked = if (cap == null) usable else usable.takeLast(cap.coerceAtLeast(0))
        val liked = picked.filter { !it.anti }
        val disliked = picked.filter { it.anti }

        fun bullets(list: List<InfluenceMarkRecord>): String =
            list.joinToString("\n") { "- " + it.text.trim().replace(Regex("\\s*\\n\\s*"), " ") }

        val hasDraft = cleanDraft.isNotEmpty() && cleanDraft != cleanLocked
        val parts = mutableListOf(
            "You are helping a user rewrite the instruction they give to an AI image-prompt writer. The instruction describes the kind of images they want; another AI turns it into many different image prompts, the user looks at the resulting images, and they have marked some of those images as ones they liked or didn't like. Below is the exact prompt wording behind each marked image.",
            "<current_instruction>\n${cleanLocked.ifEmpty { "(none yet)" }}\n</current_instruction>"
        )
        if (hasDraft) {
            parts += "<draft_in_progress>\n$cleanDraft\n</draft_in_progress>\nThe user has already started rewriting it. Build on this draft rather than starting over from the current instruction."
        }
        if (liked.isNotEmpty()) {
            parts += "<liked_image_prompts>\n${bullets(liked)}\n</liked_image_prompts>\nThe user liked the images these prompts produced. Work out what they have in common that the current instruction doesn't already ask for, and work it into the instruction. Don't paste them in wholesale."
        }
        if (disliked.isNotEmpty()) {
            parts += "<disliked_image_prompts>\n${bullets(disliked)}\n</disliked_image_prompts>\nThe user did NOT want what these prompts produced. Work out what made them unwanted and steer the instruction away from it, preferring to say what to do instead over listing things to avoid."
        }
        if (cleanNote.isNotEmpty()) {
            parts += "<user_request>\n$cleanNote\n</user_request>\nThis is what the user wants changed. Follow it above everything else."
        }
        val hasChoices = infSugChoiceRegex.containsMatchIn(cleanLocked) || infSugChoiceRegex.containsMatchIn(cleanDraft)
        if (!hasChoices) {
            parts += infSugChoiceSyntax
        }
        parts += listOfNotNull(
            "Rules:",
            "- Write a new version of the instruction itself (a description of the images the user wants), not an image prompt.",
            "- ${mode.rule} If the user's request asks for something different (shorter, longer, rewritten from scratch, a different format), go with the request.",
            "- ${mode.variety}",
            "- Keep any {option a|option b} choice blocks well-formed.",
            "- Reply with the new instruction only, between $INF_SUG_OPEN and $INF_SUG_CLOSE: nothing before or after it — no preamble, no explanation, no quotes, no headings."
        ).joinToString("\n")

        return InfSugBuiltRequest(
            text = parts.joinToString("\n\n"),
            usedCount = picked.size,
            likedCount = liked.size,
            dislikedCount = disliked.size,
            totalUsable = usable.size,
            hasDraft = hasDraft,
            hasNote = cleanNote.isNotEmpty(),
            mode = mode,
            explainsChoices = !hasChoices
        )
    }

    fun infSugCleanOutput(raw: String): String {
        var t = raw.replace(Regex("\\r\\n?"), "\n").trim()
        t = t.replace(
            Regex(
                "^(?:(?:sure|certainly|okay|ok|absolutely)\\b[^\\n:]*?)?(?:here(?:'|’)?s|here is)\\b[^\\n:]*?\\b(?:instruction|version|rewrite|suggestion|prompt|take)\\b[^\\n:]*:[ \\t]*(?:\\n+|(?=\\S))",
                RegexOption.IGNORE_CASE
            ),
            ""
        ).trim()
        t = t.replace(Regex("^(?:sure|certainly|okay|ok|absolutely)[!.,]?[ \\t]*\\n+", RegexOption.IGNORE_CASE), "").trim()
        val fence = Regex("^```[^\\n]*\\n([\\s\\S]*?)\\n?```$").matchEntire(t)
        if (fence != null) t = fence.groupValues[1].trim()
        t = t.replace(
            Regex("^\\**[ \\t]*(?:(?:new|revised|updated|suggested|improved)[ \\t]+)?instruction[ \\t]*\\**[ \\t]*:[ \\t]*\\**[ \\t]*\\n*", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        val pairs = mapOf('"' to '"', '“' to '”', '\'' to '\'', '`' to '`')
        val open = t.firstOrNull()
        val close = if (open != null) pairs[open] else null
        if (t.length > 1 && open != null && close != null && t.endsWith(close)) {
            val inner = t.substring(1, t.length - 1)
            if (!inner.contains(open) && !inner.contains(close)) {
                t = inner.trim()
            }
        }
        return t
    }

    fun infSugParseReply(raw: String, streaming: Boolean): InfSugParsedReply {
        var t = raw.replace(Regex("\\r\\n?"), "\n")
        val closeMatch = Regex(Regex.escape(INF_SUG_CLOSE), RegexOption.IGNORE_CASE).find(t)
        val closed = closeMatch != null
        if (closeMatch != null) {
            t = t.substring(0, closeMatch.range.first)
        }
        val openMatches = Regex(Regex.escape(INF_SUG_OPEN), RegexOption.IGNORE_CASE).findAll(t).toList()
        if (openMatches.isNotEmpty()) {
            val last = openMatches.last()
            t = t.substring(last.range.last + 1)
        }
        if (!closed && streaming) {
            t = t.replace(Regex("</?[a-z_]*$", RegexOption.IGNORE_CASE)) { m ->
                val v = m.value.lowercase()
                if (INF_SUG_OPEN.startsWith(v) || INF_SUG_CLOSE.startsWith(v)) "" else m.value
            }
        }
        return InfSugParsedReply(text = infSugCleanOutput(t), closed = closed)
    }

    fun infSugLooksCutOff(text: String, closed: Boolean): Boolean {
        if (closed) return false
        val t = text.trim()
        if (t.isEmpty()) return false
        var depth = 0
        for (ch in t) {
            if (ch == '{') depth++
            else if (ch == '}' && depth > 0) depth--
        }
        if (depth > 0) return true
        return !Regex("[.!?…)\\]{}\"'”’*]$").containsMatchIn(t)
    }

    fun infSugJoinReply(startWith: String, finished: String?, streamed: String?): String {
        val sw = startWith
        val f = finished ?: ""
        val s = streamed ?: ""
        if (f.trim().isNotEmpty()) {
            return if (f.startsWith(sw) || (sw.trim().isNotEmpty() && f.trimStart().startsWith(sw.trim()))) f else sw + f
        }
        return sw + s
    }
}
