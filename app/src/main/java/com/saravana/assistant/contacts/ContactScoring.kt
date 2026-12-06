package com.saravana.assistant.contacts

/**
 * Scores how well [displayName] matches [query], preserving the strict ordering:
 * exact (1.0) > prefix (0.85) > word-start (0.75) > contains (0.60) > phonetic/fuzzy (0.50..0.54) > no match (0.0).
 */
internal fun scoreDisplayName(displayName: String, query: String): Double {
    val normalizedQuery = query.trim().lowercase()
    val normalizedName = displayName.trim().lowercase()
    if (normalizedQuery.isEmpty() || normalizedName.isEmpty()) return 0.0

    return when {
        normalizedName == normalizedQuery -> 1.0
        normalizedName.startsWith(normalizedQuery) -> 0.85
        normalizedName.split(WORD_SEPARATOR_REGEX)
            .any { word -> word.isNotEmpty() && word.startsWith(normalizedQuery) } -> 0.75
        normalizedName.contains(normalizedQuery) -> 0.60
        else -> {
            val fuzzy = bestPhoneticSimilarity(normalizedName, normalizedQuery)
            if (fuzzy >= MIN_PHONETIC_SIMILARITY) {
                0.50 + 0.04 * fuzzy.coerceIn(0.0, 1.0)
            } else {
                0.0
            }
        }
    }
}

internal fun bestPhoneticSimilarity(displayName: String, query: String): Double {
    val nameWords = displayName.lowercase()
        .split(WORD_SEPARATOR_REGEX)
        .filter { it.isNotEmpty() }
    val queryWords = query.lowercase()
        .split(WORD_SEPARATOR_REGEX)
        .filter { it.isNotEmpty() }
    if (nameWords.isEmpty() || queryWords.isEmpty()) return 0.0

    val compactQuery = queryWords.joinToString("")
    val nameTargets = buildList {
        addAll(nameWords)
        if (nameWords.size > 1) {
            add(nameWords.joinToString(""))
        }
    }

    var best = 0.0
    for (target in nameTargets) {
        if (NameMishearings.isKnownMishearing(target, query)) {
            return 1.0
        }
        val sim = pairPhoneticSimilarity(compactQuery, target)
        if (sim > best) {
            best = sim
        }
    }
    return best
}

private fun pairPhoneticSimilarity(rawA: String, rawB: String): Double {
    val a = rawA.filter { it.isLetterOrDigit() }.lowercase()
    val b = rawB.filter { it.isLetterOrDigit() }.lowercase()
    if (a.length < 4 || b.length < 4) return 0.0

    val softA = softPhoneticKey(a)
    val softB = softPhoneticKey(b)
    if (softA.length < 3 || softB.length < 3) return 0.0

    if (softA == softB) return 1.0

    val phonDist = levenshteinDistance(softA, softB)
    val phonMaxLen = maxOf(softA.length, softB.length)
    val phonSim = 1.0 - phonDist.toDouble() / phonMaxLen

    val rawDist = levenshteinDistance(a, b)
    val rawMaxLen = maxOf(a.length, b.length)
    val rawSim = 1.0 - rawDist.toDouble() / rawMaxLen

    val bestSim = maxOf(phonSim, rawSim)
    val bestDist = if (phonSim >= rawSim) phonDist else rawDist
    val maxLen = maxOf(a.length, b.length)
    val maxAllowedDist = if (maxLen >= 8) 2 else 1

    // Allow a single-character leading mismatch (e.g. Arun vs Varun) only when maxLen >= 5.
    if (softA.first() != softB.first() && (maxLen < 5 || bestDist > 1)) {
        return 0.0
    }

    return if (bestSim >= MIN_PHONETIC_SIMILARITY && bestDist <= maxAllowedDist) {
        bestSim
    } else {
        0.0
    }
}

internal fun softPhoneticKey(word: String): String {
    val clean = word.lowercase().filter { it in 'a'..'z' }
    if (clean.isEmpty()) return ""

    val sb = StringBuilder(clean.length)
    var i = 0
    while (i < clean.length) {
        val c = clean[i]
        val next = clean.getOrNull(i + 1)
        when {
            c == 'p' && next == 'h' -> {
                sb.append('f'); i += 2
            }
            c == 'c' && next == 'k' -> {
                sb.append('k'); i += 2
            }
            c == 'c' && next == 'h' -> {
                sb.append("ch"); i += 2
            }
            c == 's' && next == 'h' -> {
                sb.append('s'); i += 2
            }
            c == 't' && next == 'h' -> {
                sb.append('t'); i += 2
            }
            c == 'd' && next == 'h' -> {
                sb.append('d'); i += 2
            }
            c == 'b' && next == 'h' -> {
                sb.append('b'); i += 2
            }
            c == 'k' && next == 'h' -> {
                sb.append('k'); i += 2
            }
            c == 'g' && next == 'h' -> {
                sb.append('g'); i += 2
            }
            c == 'w' && next == 'h' -> {
                sb.append('v'); i += 2
            }
            c == 'c' && (next == 'e' || next == 'i' || next == 'y') -> {
                sb.append('s'); i++
            }
            c == 'c' || c == 'q' -> {
                sb.append('k'); i++
            }
            c == 'x' -> {
                sb.append("ks"); i++
            }
            c == 'w' -> {
                sb.append('v'); i++
            }
            c == 'z' -> {
                sb.append('s'); i++
            }
            c == 'y' -> {
                sb.append('i'); i++
            }
            c == 'e' && next == 'e' -> {
                sb.append('i'); i += 2
            }
            c == 'o' && next == 'o' -> {
                sb.append('u'); i += 2
            }
            c == 'e' -> {
                sb.append('i'); i++
            }
            c == 'o' -> {
                sb.append('u'); i++
            }
            c == 'h' && i == 0 -> {
                i++
            }
            else -> {
                sb.append(c); i++
            }
        }
    }

    val collapsed = StringBuilder(sb.length)
    for (ch in sb) {
        if (collapsed.isEmpty() || collapsed.last() != ch) {
            collapsed.append(ch)
        }
    }
    return collapsed.toString()
}

private fun levenshteinDistance(a: String, b: String): Int {
    if (a == b) return 0
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length

    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in a.indices) {
        curr[0] = i + 1
        for (j in b.indices) {
            val cost = if (a[i] == b[j]) 0 else 1
            curr[j + 1] = minOf(
                curr[j] + 1,
                prev[j + 1] + 1,
                prev[j] + cost
            )
        }
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return prev[b.length]
}

internal const val MIN_PHONETIC_SIMILARITY = 0.80
private val WORD_SEPARATOR_REGEX = Regex("[^\\p{L}\\p{N}]+")
