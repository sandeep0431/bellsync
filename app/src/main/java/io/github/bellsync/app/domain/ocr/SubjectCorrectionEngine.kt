package io.github.bellsync.app.domain.ocr

import kotlin.math.max
import kotlin.math.min

data class SubjectCorrectionResult(
    val correctedName: String,
    val suggestedMatch: String? = null,
    val isUncertain: Boolean = false,
    val warning: String? = null
)

/**
 * Deterministic, offline subject name normalization and dictionary matching.
 * Never silently overwrites uncertain subject names.
 */
object SubjectCorrectionEngine {

    private val smallWords = setOf("of", "and", "in", "to", "for", "the", "with", "on")

    fun normalizeAndCorrect(
        rawSubject: String,
        knownSubjects: List<String> = emptyList()
    ): SubjectCorrectionResult {
        val cleaned = rawSubject
            .replace(Regex("""[|•·_]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', ':', ',', ';', '.')

        if (cleaned.isBlank()) {
            return SubjectCorrectionResult(
                correctedName = "Untitled Class",
                isUncertain = true,
                warning = "Missing subject name"
            )
        }

        val ocrFixed = fixCommonOcrConfusions(cleaned)
        val normalizedCase = toSmartTitleCase(ocrFixed)

        if (knownSubjects.isEmpty()) {
            val looksNoisy = normalizedCase.length < 2 || normalizedCase.count { it.isDigit() } > normalizedCase.length / 2
            return SubjectCorrectionResult(
                correctedName = normalizedCase,
                isUncertain = looksNoisy,
                warning = if (looksNoisy) "Subject name looks noisy; please verify" else null
            )
        }

        val normalizedKey = canonicalKey(normalizedCase)
        var bestMatch: String? = null
        var bestSimilarity = 0.0

        for (candidate in knownSubjects) {
            val candKey = canonicalKey(candidate)
            if (candKey == normalizedKey) {
                // Exact canonical match -> safe to use user's exact casing
                return SubjectCorrectionResult(correctedName = candidate)
            }
            val sim = similarity(normalizedKey, candKey)
            if (sim > bestSimilarity) {
                bestSimilarity = sim
                bestMatch = candidate
            }
        }

        return when {
            bestMatch != null && bestSimilarity >= 0.88 -> {
                // High-confidence deterministic typo fix against user's own dictionary
                SubjectCorrectionResult(
                    correctedName = bestMatch,
                    suggestedMatch = bestMatch,
                    isUncertain = false
                )
            }
            bestMatch != null && bestSimilarity >= 0.72 -> {
                // Medium confidence: DO NOT silently overwrite; keep normalized text and warn
                SubjectCorrectionResult(
                    correctedName = normalizedCase,
                    suggestedMatch = bestMatch,
                    isUncertain = true,
                    warning = "Did you mean \"$bestMatch\"?"
                )
            }
            else -> {
                SubjectCorrectionResult(correctedName = normalizedCase)
            }
        }
    }

    private fun fixCommonOcrConfusions(input: String): String {
        // Fix digit-in-word OCR confusions (e.g. "0perating" -> "Operating", "Phys1cs" -> "Physics")
        // while preserving standalone course codes like "CS101" or "Lab 2".
        return input.split(" ").joinToString(" ") { word ->
            val hasLetters = word.any { it.isLetter() }
            val hasDigits = word.any { it.isDigit() }
            if (!hasLetters || !hasDigits) {
                word
            } else if (word.matches(Regex("""[A-Za-z]{1,4}\d{2,4}[A-Za-z]?"""))) {
                // Likely a course code like CS101 or EE204L -> keep digits
                word.uppercase()
            } else {
                buildString(word.length) {
                    for (i in word.indices) {
                        val c = word[i]
                        val prevIsLetter = i > 0 && word[i - 1].isLetter()
                        val nextIsLetter = i < word.lastIndex && word[i + 1].isLetter()
                        val replaced = when {
                            c == '0' && (prevIsLetter || nextIsLetter) -> 'O'
                            c == '1' && prevIsLetter && nextIsLetter -> 'i'
                            c == '5' && prevIsLetter && nextIsLetter -> 's'
                            c == '8' && prevIsLetter && nextIsLetter -> 'B'
                            else -> c
                        }
                        append(replaced)
                    }
                }
            }
        }
    }

    private fun toSmartTitleCase(input: String): String {
        val words = input.split(" ").filter { it.isNotBlank() }
        return words.mapIndexed { idx, w ->
            when {
                // Preserve short all-caps acronyms/codes (CS, AI, DBMS, CS101)
                w.length <= 5 && w.all { it.isUpperCase() || it.isDigit() } -> w
                idx > 0 && w.lowercase() in smallWords -> w.lowercase()
                else -> w.lowercase().replaceFirstChar { it.uppercaseChar() }
            }
        }.joinToString(" ")
    }

    private fun canonicalKey(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]"), "")

    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val maxLen = max(a.length, b.length)
        if (maxLen == 0) return 1.0
        val dist = levenshtein(a, b)
        return 1.0 - dist.toDouble() / maxLen.toDouble()
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                prev = temp
            }
        }
        return dp[b.length]
    }
}
