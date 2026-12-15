package com.example.domain.engine

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Exact port of OptiHaunt's curly brace syntax parser, balanced validator,
 * batch-rule roller, prefix/suffix composer, and typed/AI list parsers.
 */
object CurlyEvaluator {

    private val curlyRegex = Regex("\\{([^{}]+)\\}")
    private val batchCurlyRegex = Regex("\\{([^{}]*)\\}")
    private val listMarkerTypedRegex = Regex("^(?:\\d+[.):\\-]|[•\\-–*])\\s+(?=\\S)")
    private val listMarkerAiRegex = Regex("^(?:\\d+[.):\\-\\s]+|[•\\-*–]+\\s*)")

    fun evaluateCurlyFallback(str: String, random: Random = Random.Default): String {
        if (!str.contains('{')) return str
        var current = str
        // Support multi-pass resolution up to 4 passes for safety while preserving simple single-level behavior
        repeat(4) {
            val next = curlyRegex.replace(current) { match ->
                val opts = match.groupValues[1].split('|').map { it.trim() }.filter { it.isNotEmpty() }
                if (opts.isEmpty()) "" else opts[random.nextInt(opts.size)]
            }
            if (next == current) return next
            current = next
        }
        return current
    }

    /**
     * Exact balanced curly-brace validator (`isValidCurlyBlocks` in optihaunt HTML):
     * plain braces and pipes, no nested blocks, no stray closing or unclosed braces.
     */
    fun isValidCurlyBlocks(str: String): Boolean {
        var depth = 0
        for (ch in str) {
            when (ch) {
                '{' -> {
                    depth++
                    if (depth > 1) return false
                }
                '}' -> {
                    depth--
                    if (depth < 0) return false
                }
            }
        }
        return depth == 0
    }

    /**
     * Exact port of `rollBatchRule(str)`:
     * Unlike evaluateCurlyFallback, an EMPTY option counts (`{huge heads|}`),
     * and any stray brace left after rolling is removed.
     */
    fun rollBatchRule(str: String?, random: Random = Random.Default): String {
        if (str.isNullOrBlank()) return ""
        val rolled = batchCurlyRegex.replace(str) { match ->
            val opts = match.groupValues[1].split('|').map { it.trim() }
            opts[random.nextInt(opts.size)]
        }
        return rolled
            .replace("{", "")
            .replace("}", "")
            .replace(Regex("[ \\t]{2,}"), " ")
            .trim()
    }

    /**
     * Compose resolved prompt with optional curly-evaluated prefix and suffix,
     * skipping prefix/suffix if the resolved prompt already starts/ends with it (case-insensitive).
     */
    fun composeWithAffixes(
        rawPrompt: String,
        prefixRaw: String,
        suffixRaw: String,
        random: Random = Random.Default
    ): String {
        var resolved = evaluateCurlyFallback(rawPrompt, random).trim()
        val resolvedPrefix = evaluateCurlyFallback(prefixRaw, random).trim()
        val resolvedSuffix = evaluateCurlyFallback(suffixRaw, random).trim()

        if (resolvedPrefix.isNotEmpty()) {
            val lower = resolved.lowercase()
            val pLower = resolvedPrefix.lowercase()
            if (!lower.startsWith(pLower)) {
                resolved = "$resolvedPrefix $resolved"
            }
        }
        if (resolvedSuffix.isNotEmpty()) {
            val lower = resolved.lowercase()
            val sLower = resolvedSuffix.lowercase()
            if (!lower.endsWith(sLower)) {
                val sep = if (resolved.endsWith(",") || resolvedSuffix.startsWith(",")) " " else ", "
                resolved = "$resolved$sep$resolvedSuffix"
            }
        }
        return resolved.trim()
    }

    /**
     * Exact port of `parseTypedPrompts`:
     * Only treats `1. `, `2) `, `- ` as list markers when followed by whitespace and non-space,
     * preserving "3-D render", "16:9 shot", "2-headed dragon".
     */
    fun parseTypedPrompts(input: String): List<String> {
        val lines = input.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        val stripped = lines.map { line ->
            line.replace(listMarkerTypedRegex, "").trim()
        }
        return if (stripped.size > 1) {
            stripped.map { t ->
                val m = Regex("^\"(.*)\"$").matchEntire(t)
                (m?.groupValues?.get(1) ?: t).trim()
            }.filter { it.isNotEmpty() }
        } else {
            stripped.filter { it.isNotEmpty() }
        }
    }

    /**
     * Cleanup for LLM prompt batch output lines:
     * strips numbering/bullets, converts `[` `]` -> `(` `)`, strips "Midjourney prompt: " / "Midjourney: ".
     */
    fun parseAiPromptLines(rawOutput: String): List<String> {
        if (rawOutput.isBlank()) return emptyList()
        val lines = rawOutput.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        return lines.mapNotNull { line ->
            var cleaned = line.replace(listMarkerAiRegex, "").trim()
            cleaned = cleaned
                .replace(Regex("^(?:Midjourney\\s+prompt|Midjourney)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                .replace('[', '(')
                .replace(']', ')')
                .trim()
            if (cleaned.length > 1 && cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
                cleaned = cleaned.substring(1, cleaned.length - 1).trim()
            }
            // Reject conversational headers or lines with unbalanced curly braces
            val lower = cleaned.lowercase()
            val isPreamble = lower.startsWith("here are") ||
                lower.startsWith("sure") ||
                lower.startsWith("below are") ||
                cleaned.endsWith(":")
            if (cleaned.isBlank() || isPreamble || !isValidCurlyBlocks(cleaned)) null else cleaned
        }
    }

    fun buildMidjourneyWordCountTarget(random: Random = Random.Default): Int =
        40 + (random.nextDouble() * 10.0).roundToInt() * 10
}
