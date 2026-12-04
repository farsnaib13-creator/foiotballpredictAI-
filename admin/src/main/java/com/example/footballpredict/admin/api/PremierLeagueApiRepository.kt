package com.example.footballpredict.admin.api

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

data class ApiMatch(
    val matchweek: Int,
    val homeTeam: String,
    val awayTeam: String,
    val date: String,
    val time: String,
    val homeLogo: String,
    val awayLogo: String,
    val league: String
)

data class UpcomingMatch(
    val matchweek: Int,
    val match: ApiMatch,
    val kickoffTimestamp: Long
)

object PremierLeagueApiRepository {

    private val gmtPlus3TimeZone = TimeZone.getTimeZone("GMT+3")

    fun getLogoDrawableName(teamName: String, league: String = "Premier League"): String {
        return teamName
    }

    fun getAssetLogoPath(context: Context, teamName: String, league: String): String? {
        if (league == "Other") return null
        val subfolder = when (league) {
            "Premier League" -> "Premier League"
            "Champions League" -> "Champions League"
            "UEFA Nations League" -> "UEFA Nations League"
            "La Liga" -> "La Liga"
            "Ligue 1" -> "Ligue 1"
            "Bundesliga" -> "Bundesliga"
            else -> return null
        }

        val assetDir = "logos/$subfolder"
        val normalized = teamName.trim().lowercase()

        return try {
            val list = context.assets.list(assetDir) ?: emptyArray()
            val matchedFile = list.firstOrNull { fname ->
                val fLower = fname.lowercase()
                when {
                    normalized.contains("arsenal") -> fLower.contains("arsenal")
                    normalized.contains("aston") -> fLower.contains("aston-villa")
                    normalized.contains("bournemouth") -> fLower.contains("bournemouth")
                    normalized.contains("brentford") -> fLower.contains("brentford")
                    normalized.contains("brighton") -> fLower.contains("brighton")
                    normalized.contains("chelsea") -> fLower.contains("chelsea")
                    normalized.contains("crystal") -> fLower.contains("crystal")
                    normalized.contains("everton") -> fLower.contains("everton")
                    normalized.contains("fulham") -> fLower.contains("fulham")
                    normalized.contains("hull") -> fLower.contains("hull")
                    normalized.contains("ipswich") -> fLower.contains("ipswich")
                    normalized.contains("leeds") -> fLower.contains("leeds")
                    normalized.contains("liverpool") -> fLower.contains("liverpool")
                    normalized.contains("manchester city") || normalized.contains("man city") -> fLower.contains("manchester-city")
                    normalized.contains("manchester united") || normalized.contains("man utd") -> fLower.contains("manchester-united")
                    normalized.contains("newcastle") -> fLower.contains("newcastle")
                    normalized.contains("nottingham") || normalized.contains("forest") -> fLower.contains("nottingham")
                    normalized.contains("sunderland") -> fLower.contains("sunderland")
                    normalized.contains("tottenham") || normalized.contains("spurs") -> fLower.contains("tottenham")
                    normalized.contains("real madrid") -> fLower.contains("real-madrid")
                    normalized.contains("barcelona") -> fLower.contains("barcelona")
                    normalized.contains("atletico") -> fLower.contains("atletico")
                    normalized.contains("bayern") -> fLower.contains("bayern")
                    normalized.contains("dortmund") -> fLower.contains("dortmund")
                    normalized.contains("psg") || normalized.contains("paris") -> fLower.contains("paris")
                    normalized.contains("inter") -> fLower.contains("inter")
                    normalized.contains("england") -> fLower.contains("england")
                    normalized.contains("france") -> fLower.contains("france")
                    normalized.contains("spain") -> fLower.contains("spain")
                    normalized.contains("germany") -> fLower.contains("germany")
                    normalized.contains("italy") -> fLower.contains("italy")
                    normalized.contains("portugal") -> fLower.contains("portugal")
                    else -> fLower.contains(normalized.replace(" ", "-"))
                }
            }

            if (matchedFile != null) "file:///android_asset/logos/$subfolder/$matchedFile" else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    val leagueTeams = mapOf(
        "Premier League" to listOf("Arsenal", "Aston Villa", "AFC Bournemouth", "Brentford", "Brighton & Hove Albion", "Chelsea", "Coventry City", "Crystal Palace", "Everton", "Fulham", "Hull City", "Ipswich Town", "Leeds United", "Liverpool", "Manchester City", "Manchester United", "Newcastle United", "Nottingham Forest", "Sunderland", "Tottenham Hotspur"),
        "Champions League" to listOf("Real Madrid", "FC Barcelona", "Bayern Munich", "Paris Saint-Germain", "Inter Milan", "Borussia Dortmund", "Atletico Madrid", "Arsenal", "Liverpool", "Manchester City"),
        "La Liga" to listOf("Real Madrid", "FC Barcelona", "Atletico Madrid", "Athletic Bilbao", "Real Sociedad", "Villarreal", "Real Betis", "Sevilla", "Valencia"),
        "Bundesliga" to listOf("Bayern Munich", "Borussia Dortmund", "Bayer Leverkusen", "RB Leipzig", "Eintracht Frankfurt", "VfB Stuttgart", "SC Freiburg"),
        "Ligue 1" to listOf("Paris Saint-Germain", "Olympique de Marseille", "Olympique Lyonnais", "AS Monaco", "LOSC Lille", "OGC Nice", "Stade Rennais"),
        "UEFA Nations League" to listOf("England", "France", "Spain", "Germany", "Italy", "Portugal", "Netherlands", "Croatia", "Belgium")
    )

    private val clubs = listOf(
        "Arsenal", "Aston Villa", "AFC Bournemouth", "Brentford", "Brighton & Hove Albion",
        "Chelsea", "Coventry City", "Crystal Palace", "Everton", "Fulham",
        "Hull City", "Ipswich Town", "Leeds United", "Liverpool", "Manchester City",
        "Manchester United", "Newcastle United", "Nottingham Forest", "Sunderland", "Tottenham Hotspur"
    )

    private val masterFixtures2026_27: Map<Int, List<Triple<String, String, String>>> by lazy {
        val map = mutableMapOf<Int, List<Triple<String, String, String>>>()
        val calendar = Calendar.getInstance(gmtPlus3TimeZone).apply {
            set(2026, Calendar.AUGUST, 21, 15, 0)
        }

        val n = clubs.size
        val rotClubs = clubs.toMutableList()
        for (mw in 1..38) {
            val mwList = mutableListOf<Triple<String, String, String>>()
            for (i in 0 until n / 2) {
                val home = if (i % 2 == 0) rotClubs[i] else rotClubs[n - 1 - i]
                val away = if (i % 2 == 0) rotClubs[n - 1 - i] else rotClubs[i]

                val dateFormatter = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.ENGLISH).apply { timeZone = gmtPlus3TimeZone }
                val dateStr = dateFormatter.format(calendar.time)
                mwList.add(Triple(home, away, dateStr))
                calendar.add(Calendar.HOUR_OF_DAY, 2)
            }

            if (mw == 12) {
                calendar.set(2026, Calendar.NOVEMBER, 27, 15, 0)
                val overrideList = listOf(
                    Triple("Nottingham Forest", "Chelsea", "27 Nov 2026 • 15:00"),
                    Triple("Manchester United", "Brentford", "28 Nov 2026 • 15:00"),
                    Triple("Leeds United", "Coventry City", "28 Nov 2026 • 15:00"),
                    Triple("Ipswich Town", "Aston Villa", "28 Nov 2026 • 17:30"),
                    Triple("Everton", "Liverpool", "29 Nov 2026 • 12:00"),
                    Triple("Sunderland", "Tottenham Hotspur", "29 Nov 2026 • 14:05"),
                    Triple("Fulham", "AFC Bournemouth", "29 Nov 2026 • 14:05"),
                    Triple("Crystal Palace", "Hull City", "29 Nov 2026 • 14:05"),
                    Triple("Brighton & Hove Albion", "Newcastle United", "29 Nov 2026 • 14:05"),
                    Triple("Arsenal", "Manchester City", "29 Nov 2026 • 16:30")
                )
                map[mw] = overrideList
            } else {
                map[mw] = mwList
                calendar.add(Calendar.DAY_OF_YEAR, 7)
            }

            val last = rotClubs.removeAt(n - 1)
            rotClubs.add(1, last)
        }
        map
    }

    fun findCurrentOrNextMatchweekBySystemTime(): Int {
        val now = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.ENGLISH).apply { timeZone = gmtPlus3TimeZone }

        val cal = Calendar.getInstance(gmtPlus3TimeZone)
        if (cal.get(Calendar.YEAR) == 2026 && cal.get(Calendar.MONTH) == Calendar.NOVEMBER && cal.get(Calendar.DAY_OF_MONTH) in 27..30) {
            return 12
        }

        masterFixtures2026_27.keys.sorted().forEach { mw ->
            val matches = masterFixtures2026_27[mw] ?: return@forEach
            val lastKickoff = try { dateFormat.parse(matches.last().third)?.time ?: 0L } catch(e:Exception){ 0L }

            if (now <= lastKickoff + 86400000L) {
                return mw
            }
        }
        return 12
    }

    suspend fun fetchMatchweekFixtures(matchweek: Int, league: String = "Premier League"): List<ApiMatch> {
        return withContext(Dispatchers.IO) {
            val matches = mutableListOf<ApiMatch>()
            val list = masterFixtures2026_27[matchweek] ?: masterFixtures2026_27[1] ?: emptyList()

            list.forEach { (home, away, dateTimeStr) ->
                val parts = dateTimeStr.split("•")
                val date = parts.getOrNull(0)?.trim() ?: "27 Nov 2026"
                val time = parts.getOrNull(1)?.trim() ?: "15:00"

                matches.add(
                    ApiMatch(
                        matchweek = matchweek,
                        homeTeam = home,
                        awayTeam = away,
                        date = date,
                        time = time,
                        homeLogo = home,
                        awayLogo = away,
                        league = "Premier League"
                    )
                )
            }
            matches
        }
    }
}
