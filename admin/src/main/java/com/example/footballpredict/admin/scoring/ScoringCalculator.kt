package com.example.footballpredict.admin.scoring

object ScoringCalculator {

    enum class AccuracyType { EXACT, MARGIN, OUTCOME, MISS }

    fun getAccuracyType(predHome: Int, predAway: Int, actualHome: Int, actualAway: Int): AccuracyType {
        return when (calculatePoints(predHome, predAway, actualHome, actualAway)) {
            3 -> AccuracyType.EXACT
            2 -> AccuracyType.MARGIN
            1 -> AccuracyType.OUTCOME
            else -> AccuracyType.MISS
        }
    }

    fun calculatePoints(predHome: Int, predAway: Int, actualHome: Int, actualAway: Int): Int {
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
