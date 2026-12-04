package com.example.footballpredict.data.scoring

object ScoringCalculator {

    enum class AccuracyType { EXACT, MARGIN, OUTCOME, MISS, CANCELED }

    fun getAccuracyType(
        predHome: Int,
        predAway: Int,
        actualHome: Int,
        actualAway: Int,
        isCanceled: Boolean = false
    ): AccuracyType {
        if (isCanceled) return AccuracyType.CANCELED
        return when (calculatePoints(predHome, predAway, actualHome, actualAway, isCanceled = false)) {
            3 -> AccuracyType.EXACT
            2 -> AccuracyType.MARGIN
            1 -> AccuracyType.OUTCOME
            else -> AccuracyType.MISS
        }
    }

    /**
     * Calculates prediction points based on rules:
     * - 0 points: Match is canceled (no points awarded to any predictor)
     * - 3 points: Exact score match (e.g. 2-1 vs 2-1)
     * - 2 points: Correct winning side & goal margin (e.g. 3-1 vs 2-0, goal margin +2)
     * - 1 point: Correct winning side outcome only
     * - 0 points: Incorrect outcome
     */
    fun calculatePoints(
        predHome: Int,
        predAway: Int,
        actualHome: Int,
        actualAway: Int,
        isCanceled: Boolean = false
    ): Int {
        if (isCanceled) {
            return 0 // Match canceled -> 0 points for everybody
        }

        if (predHome == actualHome && predAway == actualAway) {
            return 3 // Exact Score
        }

        val predMargin = predHome - predAway
        val actualMargin = actualHome - actualAway

        val predOutcome = Integer.signum(predMargin)
        val actualOutcome = Integer.signum(actualMargin)

        if (predOutcome == actualOutcome) {
            if (predMargin == actualMargin) {
                return 2 // Correct outcome & margin of win
            }
            return 1 // Correct winning side / outcome only
        }

        return 0 // Incorrect
    }
}
