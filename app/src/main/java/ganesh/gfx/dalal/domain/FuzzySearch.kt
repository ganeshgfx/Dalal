package ganesh.gfx.dalal.domain

import ganesh.gfx.dalal.domain.model.InstalledApp
import kotlin.math.abs
import kotlin.math.min

object FuzzySearch {

    /**
     * Returns a relevance score for [query] against [target], or null if it does not match.
     * Higher scores indicate stronger matches.
     */
    fun score(query: String, target: String): Int? {
        val q = query.trim()
        if (q.isEmpty()) return 0
        if (target.isEmpty()) return null

        val qLower = q.lowercase()
        val tLower = target.lowercase()

        subsequenceScore(qLower, target, tLower)?.let { return it }

        if (qLower.length >= 3) {
            val maxDist = if (qLower.length >= 6) 2 else 1
            val words = tLower.split(' ', '.', '-', '_').filter { it.isNotEmpty() }
            var bestDist = Int.MAX_VALUE
            for (candidate in words + tLower) {
                if (abs(candidate.length - qLower.length) <= maxDist) {
                    val d = damerauLevenshtein(qLower, candidate, maxDist)
                    if (d != null && d < bestDist) bestDist = d
                }
            }
            if (bestDist <= maxDist) {
                return 100 - bestDist * 30 - tLower.length
            }
        }
        return null
    }

    fun scoreApp(query: String, app: InstalledApp): Int? {
        val nameScore = score(query, app.appName)
        val pkgScore = score(query, app.packageName)?.let { it / 2 }
        return when {
            nameScore != null && pkgScore != null -> maxOf(nameScore, pkgScore)
            nameScore != null -> nameScore
            else -> pkgScore
        }
    }

    private fun subsequenceScore(qLower: String, target: String, tLower: String): Int? {
        var qi = 0
        var prevMatch = -2
        var score = 200

        for (ti in tLower.indices) {
            if (tLower[ti] == qLower[qi]) {
                score += 10
                if (qi == 0) {
                    score += (30 - ti).coerceAtLeast(0)
                }
                if (ti == prevMatch + 1) {
                    score += 20
                }
                val isBoundary = ti == 0 ||
                    !tLower[ti - 1].isLetterOrDigit() ||
                    (target[ti].isUpperCase() && target[ti - 1].isLowerCase())
                if (isBoundary) {
                    score += 25
                }
                prevMatch = ti
                qi++
                if (qi == qLower.length) break
            }
        }

        if (qi < qLower.length) return null

        when {
            tLower == qLower -> score += 500
            tLower.startsWith(qLower) -> score += 300
            tLower.contains(qLower) -> score += 150
        }
        score -= tLower.length
        return score
    }

    private fun damerauLevenshtein(a: String, b: String, maxDist: Int): Int? {
        val n = a.length
        val m = b.length
        if (abs(n - m) > maxDist) return null

        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) dp[i][0] = i
        for (j in 0..m) dp[0][j] = j

        for (i in 1..n) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + cost)
                }
                dp[i][j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxDist) return null
        }

        val dist = dp[n][m]
        return if (dist <= maxDist) dist else null
    }
}
