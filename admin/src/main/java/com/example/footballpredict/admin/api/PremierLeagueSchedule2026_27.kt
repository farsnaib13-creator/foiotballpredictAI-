package com.example.footballpredict.admin.api

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class ScheduledPlMatch(
    val matchweek: Int,
    val homeTeam: String,
    val awayTeam: String,
    val date: String,
    val timeGmtPlus3: String,
    val isTimeTbc: Boolean = false
) {
    val kickoffTimestamp: Long
        get() = PremierLeagueSchedule2026_27.parseGmtPlus3KickoffMillis(date, timeGmtPlus3)
}

/**
 * Complete 2026-27 Premier League fixture schedule (38 matchweeks, 380 matches)
 * converted from the official GMT fixture list to GMT+3 (+3 hours).
 */
object PremierLeagueSchedule2026_27 {

    val gmtPlus3TimeZone: TimeZone = TimeZone.getTimeZone("GMT+3")

    private fun shiftTimePlus3(pdfTime: String): Pair<String, Boolean> {
        val clean = pdfTime.trim()
        if (clean.equals("Time TBC", ignoreCase = true)) {
            return "18:00 (TBC)" to true
        }
        val hm = clean.substringBefore(" ").trim()
        val parts = hm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 15
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val shiftedHour = (hour + 3) % 24
        return String.format(Locale.ENGLISH, "%02d:%02d", shiftedHour, minute) to false
    }

    private fun m(mw: Int, home: String, away: String, date: String, pdfTime: String): ScheduledPlMatch {
        val (shifted, tbc) = shiftTimePlus3(pdfTime)
        return ScheduledPlMatch(
            matchweek = mw,
            homeTeam = home,
            awayTeam = away,
            date = date,
            timeGmtPlus3 = shifted,
            isTimeTbc = tbc
        )
    }

    fun parseGmtPlus3KickoffMillis(date: String, time: String): Long {
        val cleanTime = time.replace("(TBC)", "", ignoreCase = true)
            .replace("GMT+3", "", ignoreCase = true)
            .replace("TBC", "", ignoreCase = true)
            .trim()
            .ifEmpty { "18:00" }
        val normalizedTime = if (Regex("^\\d{1,2}:\\d{2}$").matches(cleanTime)) cleanTime else "18:00"
        val cleanDate = date.trim()
        val patterns = listOf(
            "dd MMM yyyy HH:mm",
            "d MMM yyyy HH:mm",
            "dd MMMM yyyy HH:mm",
            "d MMMM yyyy HH:mm",
            "yyyy-MM-dd HH:mm"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                    timeZone = gmtPlus3TimeZone
                    isLenient = false
                }
                val parsed = sdf.parse("$cleanDate $normalizedTime")
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis() + 86_400_000L
    }

    fun formatGmtPlus3Timestamp(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm 'GMT+3'", Locale.ENGLISH).apply {
            timeZone = gmtPlus3TimeZone
        }
        return sdf.format(java.util.Date(epochMillis))
    }

    val allFixturesByMatchweek: Map<Int, List<ScheduledPlMatch>> by lazy {
        listOf(
            // MW 1
            m(1, "Arsenal", "Coventry City", "21 Aug 2026", "20:00"),
            m(1, "Hull City", "Manchester United", "22 Aug 2026", "12:30"),
            m(1, "Nottingham Forest", "Leeds United", "22 Aug 2026", "15:00"),
            m(1, "Ipswich Town", "Sunderland", "22 Aug 2026", "15:00"),
            m(1, "Everton", "Crystal Palace", "22 Aug 2026", "15:00"),
            m(1, "Brentford", "Tottenham Hotspur", "22 Aug 2026", "17:30"),
            m(1, "Brighton & Hove Albion", "Aston Villa", "23 Aug 2026", "14:00"),
            m(1, "Manchester City", "AFC Bournemouth", "23 Aug 2026", "14:00"),
            m(1, "Newcastle United", "Liverpool", "23 Aug 2026", "16:30"),
            m(1, "Fulham", "Chelsea", "24 Aug 2026", "20:00"),

            // MW 2
            m(2, "Crystal Palace", "Manchester City", "28 Aug 2026", "20:00"),
            m(2, "Liverpool", "Nottingham Forest", "29 Aug 2026", "12:30"),
            m(2, "AFC Bournemouth", "Everton", "29 Aug 2026", "15:00"),
            m(2, "Coventry City", "Hull City", "29 Aug 2026", "15:00"),
            m(2, "Tottenham Hotspur", "Newcastle United", "29 Aug 2026", "17:30"),
            m(2, "Sunderland", "Fulham", "30 Aug 2026", "14:00"),
            m(2, "Leeds United", "Brentford", "30 Aug 2026", "14:00"),
            m(2, "Chelsea", "Brighton & Hove Albion", "30 Aug 2026", "14:00"),
            m(2, "Manchester United", "Ipswich Town", "30 Aug 2026", "16:30"),
            m(2, "Aston Villa", "Arsenal", "31 Aug 2026", "20:00"),

            // MW 3
            m(3, "Ipswich Town", "Liverpool", "04 Sep 2026", "20:00"),
            m(3, "Newcastle United", "AFC Bournemouth", "05 Sep 2026", "12:30"),
            m(3, "Nottingham Forest", "Tottenham Hotspur", "05 Sep 2026", "15:00"),
            m(3, "Manchester City", "Coventry City", "05 Sep 2026", "15:00"),
            m(3, "Fulham", "Crystal Palace", "05 Sep 2026", "15:00"),
            m(3, "Brighton & Hove Albion", "Leeds United", "05 Sep 2026", "15:00"),
            m(3, "Brentford", "Sunderland", "05 Sep 2026", "15:00"),
            m(3, "Hull City", "Aston Villa", "05 Sep 2026", "17:30"),
            m(3, "Everton", "Manchester United", "06 Sep 2026", "14:00"),
            m(3, "Arsenal", "Chelsea", "06 Sep 2026", "16:30"),

            // MW 4
            m(4, "Liverpool", "Fulham", "12 Sep 2026", "15:00"),
            m(4, "Crystal Palace", "Ipswich Town", "12 Sep 2026", "15:00"),
            m(4, "Chelsea", "Hull City", "12 Sep 2026", "15:00"),
            m(4, "Aston Villa", "Nottingham Forest", "12 Sep 2026", "15:00"),
            m(4, "AFC Bournemouth", "Brentford", "12 Sep 2026", "15:00"),
            m(4, "Tottenham Hotspur", "Everton", "12 Sep 2026", "17:30"),
            m(4, "Sunderland", "Arsenal", "12 Sep 2026", "20:00"),
            m(4, "Coventry City", "Brighton & Hove Albion", "13 Sep 2026", "14:00"),
            m(4, "Manchester United", "Manchester City", "13 Sep 2026", "16:30"),
            m(4, "Leeds United", "Newcastle United", "14 Sep 2026", "20:00"),

            // MW 5
            m(5, "Brentford", "Chelsea", "18 Sep 2026", "20:00"),
            m(5, "Tottenham Hotspur", "Aston Villa", "19 Sep 2026", "12:30"),
            m(5, "Everton", "Ipswich Town", "19 Sep 2026", "15:00"),
            m(5, "Newcastle United", "Hull City", "19 Sep 2026", "15:00"),
            m(5, "Brighton & Hove Albion", "Arsenal", "19 Sep 2026", "15:00"),
            m(5, "Nottingham Forest", "Coventry City", "19 Sep 2026", "17:30"),
            m(5, "Manchester City", "Sunderland", "20 Sep 2026", "14:00"),
            m(5, "Leeds United", "Crystal Palace", "20 Sep 2026", "14:00"),
            m(5, "AFC Bournemouth", "Liverpool", "20 Sep 2026", "14:00"),
            m(5, "Fulham", "Manchester United", "20 Sep 2026", "16:30"),

            // MW 6
            m(6, "Arsenal", "Leeds United", "10 Oct 2026", "12:30"),
            m(6, "Sunderland", "Brighton & Hove Albion", "10 Oct 2026", "15:00"),
            m(6, "Chelsea", "AFC Bournemouth", "10 Oct 2026", "15:00"),
            m(6, "Aston Villa", "Brentford", "10 Oct 2026", "15:00"),
            m(6, "Ipswich Town", "Fulham", "10 Oct 2026", "15:00"),
            m(6, "Manchester United", "Tottenham Hotspur", "10 Oct 2026", "17:30"),
            m(6, "Hull City", "Everton", "11 Oct 2026", "14:00"),
            m(6, "Crystal Palace", "Nottingham Forest", "11 Oct 2026", "14:00"),
            m(6, "Liverpool", "Manchester City", "11 Oct 2026", "16:30"),
            m(6, "Coventry City", "Newcastle United", "12 Oct 2026", "20:00"),

            // MW 7
            m(7, "Everton", "Chelsea", "17 Oct 2026", "12:30"),
            m(7, "Fulham", "Hull City", "17 Oct 2026", "15:00"),
            m(7, "Manchester City", "Ipswich Town", "17 Oct 2026", "15:00"),
            m(7, "Brentford", "Liverpool", "17 Oct 2026", "15:00"),
            m(7, "Newcastle United", "Aston Villa", "17 Oct 2026", "17:30"),
            m(7, "Leeds United", "Manchester United", "18 Oct 2026", "14:00"),
            m(7, "Brighton & Hove Albion", "Crystal Palace", "18 Oct 2026", "14:00"),
            m(7, "AFC Bournemouth", "Sunderland", "18 Oct 2026", "14:00"),
            m(7, "Nottingham Forest", "Arsenal", "18 Oct 2026", "16:30"),
            m(7, "Tottenham Hotspur", "Coventry City", "19 Oct 2026", "20:00"),

            // MW 8
            m(8, "Ipswich Town", "Nottingham Forest", "23 Oct 2026", "20:00"),
            m(8, "Aston Villa", "Manchester City", "24 Oct 2026", "12:30"),
            m(8, "Arsenal", "Everton", "24 Oct 2026", "15:00"),
            m(8, "Coventry City", "Fulham", "24 Oct 2026", "15:00"),
            m(8, "Chelsea", "Tottenham Hotspur", "24 Oct 2026", "17:30"),
            m(8, "Liverpool", "Brighton & Hove Albion", "25 Oct 2026", "14:00"),
            m(8, "Hull City", "Brentford", "25 Oct 2026", "14:00"),
            m(8, "Manchester United", "AFC Bournemouth", "25 Oct 2026", "14:00"),
            m(8, "Crystal Palace", "Newcastle United", "25 Oct 2026", "14:00"),
            m(8, "Sunderland", "Leeds United", "25 Oct 2026", "16:30"),

            // MW 9
            m(9, "Chelsea", "Manchester United", "31 Oct 2026", "12:30"),
            m(9, "Hull City", "Ipswich Town", "31 Oct 2026", "15:00"),
            m(9, "Manchester City", "Brighton & Hove Albion", "31 Oct 2026", "15:00"),
            m(9, "Coventry City", "Sunderland", "31 Oct 2026", "15:00"),
            m(9, "Brentford", "Nottingham Forest", "31 Oct 2026", "15:00"),
            m(9, "AFC Bournemouth", "Leeds United", "31 Oct 2026", "15:00"),
            m(9, "Tottenham Hotspur", "Crystal Palace", "31 Oct 2026", "17:30"),
            m(9, "Aston Villa", "Fulham", "31 Oct 2026", "20:00"),
            m(9, "Liverpool", "Arsenal", "01 Nov 2026", "16:30"),
            m(9, "Newcastle United", "Everton", "02 Nov 2026", "20:00"),

            // MW 10
            m(10, "Everton", "Coventry City", "06 Nov 2026", "20:00"),
            m(10, "Leeds United", "Tottenham Hotspur", "07 Nov 2026", "12:30"),
            m(10, "Arsenal", "Hull City", "07 Nov 2026", "15:00"),
            m(10, "Fulham", "Newcastle United", "07 Nov 2026", "15:00"),
            m(10, "Nottingham Forest", "Manchester City", "07 Nov 2026", "17:30"),
            m(10, "Ipswich Town", "AFC Bournemouth", "08 Nov 2026", "14:00"),
            m(10, "Sunderland", "Chelsea", "08 Nov 2026", "14:00"),
            m(10, "Crystal Palace", "Liverpool", "08 Nov 2026", "14:00"),
            m(10, "Brighton & Hove Albion", "Brentford", "08 Nov 2026", "14:00"),
            m(10, "Manchester United", "Aston Villa", "08 Nov 2026", "16:30"),

            // MW 11
            m(11, "Manchester City", "Fulham", "21 Nov 2026", "12:30"),
            m(11, "Tottenham Hotspur", "Ipswich Town", "21 Nov 2026", "15:00"),
            m(11, "Aston Villa", "Sunderland", "21 Nov 2026", "15:00"),
            m(11, "Coventry City", "Crystal Palace", "21 Nov 2026", "15:00"),
            m(11, "Chelsea", "Leeds United", "21 Nov 2026", "15:00"),
            m(11, "AFC Bournemouth", "Nottingham Forest", "21 Nov 2026", "15:00"),
            m(11, "Newcastle United", "Arsenal", "21 Nov 2026", "17:30"),
            m(11, "Hull City", "Brighton & Hove Albion", "22 Nov 2026", "14:00"),
            m(11, "Liverpool", "Manchester United", "22 Nov 2026", "16:30"),
            m(11, "Brentford", "Everton", "23 Nov 2026", "20:00"),

            // MW 12
            m(12, "Nottingham Forest", "Chelsea", "27 Nov 2026", "20:00"),
            m(12, "Manchester United", "Brentford", "28 Nov 2026", "15:00"),
            m(12, "Leeds United", "Coventry City", "28 Nov 2026", "15:00"),
            m(12, "Ipswich Town", "Aston Villa", "28 Nov 2026", "17:30"),
            m(12, "Everton", "Liverpool", "29 Nov 2026", "12:00"),
            m(12, "Sunderland", "Tottenham Hotspur", "29 Nov 2026", "14:05"),
            m(12, "Fulham", "AFC Bournemouth", "29 Nov 2026", "14:05"),
            m(12, "Crystal Palace", "Hull City", "29 Nov 2026", "14:05"),
            m(12, "Brighton & Hove Albion", "Newcastle United", "29 Nov 2026", "14:05"),
            m(12, "Arsenal", "Manchester City", "29 Nov 2026", "16:30"),

            // MW 13
            m(13, "Coventry City", "Ipswich Town", "01 Dec 2026", "20:00"),
            m(13, "Manchester City", "Leeds United", "02 Dec 2026", "19:30"),
            m(13, "Liverpool", "Sunderland", "02 Dec 2026", "19:30"),
            m(13, "Hull City", "Nottingham Forest", "02 Dec 2026", "19:30"),
            m(13, "Chelsea", "Crystal Palace", "02 Dec 2026", "19:30"),
            m(13, "Brentford", "Arsenal", "02 Dec 2026", "20:15"),
            m(13, "Aston Villa", "Everton", "02 Dec 2026", "20:15"),
            m(13, "Newcastle United", "Manchester United", "02 Dec 2026", "20:15"),
            m(13, "AFC Bournemouth", "Brighton & Hove Albion", "02 Dec 2026", "20:15"),
            m(13, "Tottenham Hotspur", "Fulham", "03 Dec 2026", "20:00"),

            // MW 14
            m(14, "Chelsea", "Liverpool", "05 Dec 2026", "12:30"),
            m(14, "Manchester United", "Coventry City", "05 Dec 2026", "15:00"),
            m(14, "Leeds United", "Ipswich Town", "05 Dec 2026", "15:00"),
            m(14, "Aston Villa", "Crystal Palace", "05 Dec 2026", "15:00"),
            m(14, "AFC Bournemouth", "Hull City", "05 Dec 2026", "15:00"),
            m(14, "Nottingham Forest", "Brighton & Hove Albion", "05 Dec 2026", "17:30"),
            m(14, "Brentford", "Manchester City", "05 Dec 2026", "20:00"),
            m(14, "Newcastle United", "Sunderland", "06 Dec 2026", "14:00"),
            m(14, "Everton", "Fulham", "06 Dec 2026", "14:00"),
            m(14, "Tottenham Hotspur", "Arsenal", "06 Dec 2026", "16:30"),

            // MW 15
            m(15, "Liverpool", "Leeds United", "12 Dec 2026", "15:00"),
            m(15, "Ipswich Town", "Newcastle United", "12 Dec 2026", "15:00"),
            m(15, "Fulham", "Brentford", "12 Dec 2026", "15:00"),
            m(15, "Manchester City", "Chelsea", "12 Dec 2026", "17:30"),
            m(15, "Sunderland", "Nottingham Forest", "13 Dec 2026", "14:00"),
            m(15, "Brighton & Hove Albion", "Everton", "13 Dec 2026", "14:00"),
            m(15, "Arsenal", "AFC Bournemouth", "13 Dec 2026", "14:00"),
            m(15, "Coventry City", "Aston Villa", "13 Dec 2026", "16:30"),
            m(15, "Crystal Palace", "Manchester United", "13 Dec 2026", "19:00"),
            m(15, "Hull City", "Tottenham Hotspur", "14 Dec 2026", "20:00"),

            // MW 16
            m(16, "Brentford", "Newcastle United", "19 Dec 2026", "12:30"),
            m(16, "AFC Bournemouth", "Coventry City", "19 Dec 2026", "15:00"),
            m(16, "Manchester City", "Hull City", "19 Dec 2026", "15:00"),
            m(16, "Leeds United", "Fulham", "19 Dec 2026", "15:00"),
            m(16, "Liverpool", "Tottenham Hotspur", "19 Dec 2026", "17:30"),
            m(16, "Sunderland", "Crystal Palace", "20 Dec 2026", "14:00"),
            m(16, "Brighton & Hove Albion", "Ipswich Town", "20 Dec 2026", "14:00"),
            m(16, "Nottingham Forest", "Everton", "20 Dec 2026", "14:00"),
            m(16, "Arsenal", "Manchester United", "20 Dec 2026", "16:30"),
            m(16, "Chelsea", "Aston Villa", "21 Dec 2026", "20:00"),

            // MW 17
            m(17, "Aston Villa", "Leeds United", "26 Dec 2026", "12:30"),
            m(17, "Tottenham Hotspur", "AFC Bournemouth", "26 Dec 2026", "15:00"),
            m(17, "Fulham", "Brighton & Hove Albion", "26 Dec 2026", "15:00"),
            m(17, "Ipswich Town", "Brentford", "26 Dec 2026", "15:00"),
            m(17, "Everton", "Sunderland", "26 Dec 2026", "15:00"),
            m(17, "Hull City", "Liverpool", "26 Dec 2026", "17:30"),
            m(17, "Newcastle United", "Manchester City", "26 Dec 2026", "20:00"),
            m(17, "Coventry City", "Chelsea", "27 Dec 2026", "14:00"),
            m(17, "Manchester United", "Nottingham Forest", "27 Dec 2026", "16:30"),
            m(17, "Crystal Palace", "Arsenal", "27 Dec 2026", "19:00"),

            // MW 18
            m(18, "Tottenham Hotspur", "Brighton & Hove Albion", "29 Dec 2026", "19:30"),
            m(18, "Hull City", "Leeds United", "29 Dec 2026", "19:30"),
            m(18, "Everton", "Manchester City", "29 Dec 2026", "20:15"),
            m(18, "Coventry City", "Brentford", "30 Dec 2026", "19:30"),
            m(18, "Newcastle United", "Nottingham Forest", "30 Dec 2026", "19:30"),
            m(18, "Manchester United", "Sunderland", "30 Dec 2026", "19:30"),
            m(18, "Fulham", "Arsenal", "30 Dec 2026", "19:30"),
            m(18, "Crystal Palace", "AFC Bournemouth", "30 Dec 2026", "19:30"),
            m(18, "Ipswich Town", "Chelsea", "30 Dec 2026", "20:15"),
            m(18, "Aston Villa", "Liverpool", "30 Dec 2026", "20:15"),

            // MW 19
            m(19, "Leeds United", "Everton", "01 Jan 2027", "20:00"),
            m(19, "Brighton & Hove Albion", "Manchester United", "02 Jan 2027", "12:30"),
            m(19, "Sunderland", "Hull City", "02 Jan 2027", "15:00"),
            m(19, "Nottingham Forest", "Fulham", "02 Jan 2027", "15:00"),
            m(19, "Liverpool", "Coventry City", "02 Jan 2027", "15:00"),
            m(19, "Brentford", "Crystal Palace", "02 Jan 2027", "15:00"),
            m(19, "Arsenal", "Ipswich Town", "02 Jan 2027", "15:00"),
            m(19, "AFC Bournemouth", "Aston Villa", "02 Jan 2027", "17:30"),
            m(19, "Chelsea", "Newcastle United", "03 Jan 2027", "14:00"),
            m(19, "Manchester City", "Tottenham Hotspur", "03 Jan 2027", "16:30"),

            // MW 20
            m(20, "Nottingham Forest", "Hull City", "05 Jan 2027", "19:30"),
            m(20, "Everton", "Aston Villa", "05 Jan 2027", "19:30"),
            m(20, "Brighton & Hove Albion", "AFC Bournemouth", "05 Jan 2027", "19:30"),
            m(20, "Arsenal", "Brentford", "05 Jan 2027", "19:30"),
            m(20, "Sunderland", "Liverpool", "05 Jan 2027", "20:15"),
            m(20, "Ipswich Town", "Coventry City", "06 Jan 2027", "19:30"),
            m(20, "Fulham", "Tottenham Hotspur", "06 Jan 2027", "19:30"),
            m(20, "Crystal Palace", "Chelsea", "06 Jan 2027", "19:30"),
            m(20, "Leeds United", "Manchester City", "06 Jan 2027", "20:15"),
            m(20, "Manchester United", "Newcastle United", "07 Jan 2027", "20:00"),

            // MW 21
            m(21, "Newcastle United", "Fulham", "16 Jan 2027", "15:00"),
            m(21, "Manchester City", "Nottingham Forest", "16 Jan 2027", "15:00"),
            m(21, "Hull City", "Arsenal", "16 Jan 2027", "15:00"),
            m(21, "Coventry City", "Everton", "16 Jan 2027", "15:00"),
            m(21, "Aston Villa", "Manchester United", "16 Jan 2027", "15:00"),
            m(21, "AFC Bournemouth", "Ipswich Town", "16 Jan 2027", "15:00"),
            m(21, "Tottenham Hotspur", "Leeds United", "16 Jan 2027", "15:00"),
            m(21, "Liverpool", "Crystal Palace", "16 Jan 2027", "15:00"),
            m(21, "Chelsea", "Sunderland", "16 Jan 2027", "15:00"),
            m(21, "Brentford", "Brighton & Hove Albion", "16 Jan 2027", "15:00"),

            // MW 22
            m(22, "Nottingham Forest", "AFC Bournemouth", "23 Jan 2027", "Time TBC"),
            m(22, "Manchester United", "Liverpool", "23 Jan 2027", "Time TBC"),
            m(22, "Fulham", "Aston Villa", "23 Jan 2027", "Time TBC"),
            m(22, "Arsenal", "Newcastle United", "23 Jan 2027", "Time TBC"),
            m(22, "Sunderland", "Coventry City", "23 Jan 2027", "Time TBC"),
            m(22, "Leeds United", "Chelsea", "23 Jan 2027", "Time TBC"),
            m(22, "Ipswich Town", "Hull City", "23 Jan 2027", "Time TBC"),
            m(22, "Everton", "Brentford", "23 Jan 2027", "Time TBC"),
            m(22, "Crystal Palace", "Tottenham Hotspur", "23 Jan 2027", "Time TBC"),
            m(22, "Brighton & Hove Albion", "Manchester City", "23 Jan 2027", "Time TBC"),

            // MW 23
            m(23, "Newcastle United", "Brighton & Hove Albion", "30 Jan 2027", "Time TBC"),
            m(23, "Chelsea", "Nottingham Forest", "30 Jan 2027", "Time TBC"),
            m(23, "Brentford", "Manchester United", "30 Jan 2027", "Time TBC"),
            m(23, "Aston Villa", "Ipswich Town", "30 Jan 2027", "Time TBC"),
            m(23, "Tottenham Hotspur", "Sunderland", "30 Jan 2027", "Time TBC"),
            m(23, "Manchester City", "Arsenal", "30 Jan 2027", "Time TBC"),
            m(23, "Liverpool", "Everton", "30 Jan 2027", "Time TBC"),
            m(23, "Hull City", "Crystal Palace", "30 Jan 2027", "Time TBC"),
            m(23, "Coventry City", "Leeds United", "30 Jan 2027", "Time TBC"),
            m(23, "AFC Bournemouth", "Fulham", "30 Jan 2027", "Time TBC"),

            // MW 24
            m(24, "Sunderland", "Aston Villa", "06 Feb 2027", "Time TBC"),
            m(24, "Leeds United", "AFC Bournemouth", "06 Feb 2027", "Time TBC"),
            m(24, "Brighton & Hove Albion", "Hull City", "06 Feb 2027", "Time TBC"),
            m(24, "Arsenal", "Liverpool", "06 Feb 2027", "Time TBC"),
            m(24, "Nottingham Forest", "Brentford", "06 Feb 2027", "Time TBC"),
            m(24, "Manchester United", "Chelsea", "06 Feb 2027", "Time TBC"),
            m(24, "Ipswich Town", "Tottenham Hotspur", "06 Feb 2027", "Time TBC"),
            m(24, "Fulham", "Manchester City", "06 Feb 2027", "Time TBC"),
            m(24, "Everton", "Newcastle United", "06 Feb 2027", "Time TBC"),
            m(24, "Crystal Palace", "Coventry City", "06 Feb 2027", "Time TBC"),

            // MW 25
            m(25, "Ipswich Town", "Arsenal", "10 Feb 2027", "Time TBC"),
            m(25, "Everton", "Leeds United", "10 Feb 2027", "Time TBC"),
            m(25, "Crystal Palace", "Brentford", "10 Feb 2027", "Time TBC"),
            m(25, "Tottenham Hotspur", "Manchester City", "10 Feb 2027", "Time TBC"),
            m(25, "Newcastle United", "Chelsea", "10 Feb 2027", "Time TBC"),
            m(25, "Manchester United", "Brighton & Hove Albion", "10 Feb 2027", "Time TBC"),
            m(25, "Hull City", "Sunderland", "10 Feb 2027", "Time TBC"),
            m(25, "Fulham", "Nottingham Forest", "10 Feb 2027", "Time TBC"),
            m(25, "Coventry City", "Liverpool", "10 Feb 2027", "Time TBC"),
            m(25, "Aston Villa", "AFC Bournemouth", "10 Feb 2027", "Time TBC"),

            // MW 26
            m(26, "Sunderland", "Everton", "20 Feb 2027", "Time TBC"),
            m(26, "Liverpool", "Hull City", "20 Feb 2027", "Time TBC"),
            m(26, "Chelsea", "Ipswich Town", "20 Feb 2027", "Time TBC"),
            m(26, "Arsenal", "Fulham", "20 Feb 2027", "Time TBC"),
            m(26, "Nottingham Forest", "Manchester United", "20 Feb 2027", "Time TBC"),
            m(26, "Manchester City", "Newcastle United", "20 Feb 2027", "Time TBC"),
            m(26, "Leeds United", "Aston Villa", "20 Feb 2027", "Time TBC"),
            m(26, "Brighton & Hove Albion", "Tottenham Hotspur", "20 Feb 2027", "Time TBC"),
            m(26, "Brentford", "Coventry City", "20 Feb 2027", "Time TBC"),
            m(26, "AFC Bournemouth", "Crystal Palace", "20 Feb 2027", "Time TBC"),

            // MW 27
            m(27, "Manchester United", "Arsenal", "27 Feb 2027", "Time TBC"),
            m(27, "Hull City", "Manchester City", "27 Feb 2027", "Time TBC"),
            m(27, "Fulham", "Leeds United", "27 Feb 2027", "Time TBC"),
            m(27, "Everton", "Nottingham Forest", "27 Feb 2027", "Time TBC"),
            m(27, "Crystal Palace", "Sunderland", "27 Feb 2027", "Time TBC"),
            m(27, "Tottenham Hotspur", "Liverpool", "27 Feb 2027", "Time TBC"),
            m(27, "Newcastle United", "Brentford", "27 Feb 2027", "Time TBC"),
            m(27, "Ipswich Town", "Brighton & Hove Albion", "27 Feb 2027", "Time TBC"),
            m(27, "Coventry City", "AFC Bournemouth", "27 Feb 2027", "Time TBC"),
            m(27, "Aston Villa", "Chelsea", "27 Feb 2027", "Time TBC"),

            // MW 28
            m(28, "Leeds United", "Hull City", "03 Mar 2027", "Time TBC"),
            m(28, "Brighton & Hove Albion", "Fulham", "03 Mar 2027", "Time TBC"),
            m(28, "Arsenal", "Crystal Palace", "03 Mar 2027", "Time TBC"),
            m(28, "Sunderland", "Manchester United", "03 Mar 2027", "Time TBC"),
            m(28, "Nottingham Forest", "Newcastle United", "03 Mar 2027", "Time TBC"),
            m(28, "Manchester City", "Everton", "03 Mar 2027", "Time TBC"),
            m(28, "Liverpool", "Aston Villa", "03 Mar 2027", "Time TBC"),
            m(28, "Chelsea", "Coventry City", "03 Mar 2027", "Time TBC"),
            m(28, "Brentford", "Ipswich Town", "03 Mar 2027", "Time TBC"),
            m(28, "AFC Bournemouth", "Tottenham Hotspur", "03 Mar 2027", "Time TBC"),

            // MW 29
            m(29, "Liverpool", "Ipswich Town", "13 Mar 2027", "Time TBC"),
            m(29, "Crystal Palace", "Fulham", "13 Mar 2027", "Time TBC"),
            m(29, "Coventry City", "Manchester City", "13 Mar 2027", "Time TBC"),
            m(29, "Chelsea", "Arsenal", "13 Mar 2027", "Time TBC"),
            m(29, "Tottenham Hotspur", "Nottingham Forest", "13 Mar 2027", "Time TBC"),
            m(29, "Sunderland", "Brentford", "13 Mar 2027", "Time TBC"),
            m(29, "Manchester United", "Everton", "13 Mar 2027", "Time TBC"),
            m(29, "Leeds United", "Brighton & Hove Albion", "13 Mar 2027", "Time TBC"),
            m(29, "Aston Villa", "Hull City", "13 Mar 2027", "Time TBC"),
            m(29, "AFC Bournemouth", "Newcastle United", "13 Mar 2027", "Time TBC"),

            // MW 30
            m(30, "Nottingham Forest", "Aston Villa", "20 Mar 2027", "Time TBC"),
            m(30, "Newcastle United", "Leeds United", "20 Mar 2027", "Time TBC"),
            m(30, "Manchester City", "Manchester United", "20 Mar 2027", "Time TBC"),
            m(30, "Ipswich Town", "Crystal Palace", "20 Mar 2027", "Time TBC"),
            m(30, "Hull City", "Chelsea", "20 Mar 2027", "Time TBC"),
            m(30, "Fulham", "Liverpool", "20 Mar 2027", "Time TBC"),
            m(30, "Everton", "Tottenham Hotspur", "20 Mar 2027", "Time TBC"),
            m(30, "Brighton & Hove Albion", "Coventry City", "20 Mar 2027", "Time TBC"),
            m(30, "Brentford", "AFC Bournemouth", "20 Mar 2027", "Time TBC"),
            m(30, "Arsenal", "Sunderland", "20 Mar 2027", "Time TBC"),

            // MW 31
            m(31, "Sunderland", "Ipswich Town", "10 Apr 2027", "Time TBC"),
            m(31, "Leeds United", "Nottingham Forest", "10 Apr 2027", "Time TBC"),
            m(31, "Tottenham Hotspur", "Brentford", "10 Apr 2027", "Time TBC"),
            m(31, "Manchester United", "Hull City", "10 Apr 2027", "Time TBC"),
            m(31, "Liverpool", "Newcastle United", "10 Apr 2027", "Time TBC"),
            m(31, "Crystal Palace", "Everton", "10 Apr 2027", "Time TBC"),
            m(31, "Coventry City", "Arsenal", "10 Apr 2027", "Time TBC"),
            m(31, "Chelsea", "Fulham", "10 Apr 2027", "Time TBC"),
            m(31, "Aston Villa", "Brighton & Hove Albion", "10 Apr 2027", "Time TBC"),
            m(31, "AFC Bournemouth", "Manchester City", "10 Apr 2027", "Time TBC"),

            // MW 32
            m(32, "Nottingham Forest", "Liverpool", "17 Apr 2027", "Time TBC"),
            m(32, "Newcastle United", "Tottenham Hotspur", "17 Apr 2027", "Time TBC"),
            m(32, "Hull City", "Coventry City", "17 Apr 2027", "Time TBC"),
            m(32, "Everton", "AFC Bournemouth", "17 Apr 2027", "Time TBC"),
            m(32, "Brighton & Hove Albion", "Chelsea", "17 Apr 2027", "Time TBC"),
            m(32, "Arsenal", "Aston Villa", "17 Apr 2027", "Time TBC"),
            m(32, "Manchester City", "Crystal Palace", "17 Apr 2027", "Time TBC"),
            m(32, "Ipswich Town", "Manchester United", "17 Apr 2027", "Time TBC"),
            m(32, "Fulham", "Sunderland", "17 Apr 2027", "Time TBC"),
            m(32, "Brentford", "Leeds United", "17 Apr 2027", "Time TBC"),

            // MW 33
            m(33, "Tottenham Hotspur", "Hull City", "24 Apr 2027", "Time TBC"),
            m(33, "Brentford", "Fulham", "24 Apr 2027", "Time TBC"),
            m(33, "Aston Villa", "Coventry City", "24 Apr 2027", "Time TBC"),
            m(33, "AFC Bournemouth", "Arsenal", "24 Apr 2027", "Time TBC"),
            m(33, "Nottingham Forest", "Sunderland", "24 Apr 2027", "Time TBC"),
            m(33, "Newcastle United", "Ipswich Town", "24 Apr 2027", "Time TBC"),
            m(33, "Manchester United", "Crystal Palace", "24 Apr 2027", "Time TBC"),
            m(33, "Leeds United", "Liverpool", "24 Apr 2027", "Time TBC"),
            m(33, "Everton", "Brighton & Hove Albion", "24 Apr 2027", "Time TBC"),
            m(33, "Chelsea", "Manchester City", "24 Apr 2027", "Time TBC"),

            // MW 34
            m(34, "Sunderland", "Newcastle United", "01 May 2027", "Time TBC"),
            m(34, "Liverpool", "Chelsea", "01 May 2027", "Time TBC"),
            m(34, "Coventry City", "Manchester United", "01 May 2027", "Time TBC"),
            m(34, "Arsenal", "Tottenham Hotspur", "01 May 2027", "Time TBC"),
            m(34, "Manchester City", "Brentford", "01 May 2027", "Time TBC"),
            m(34, "Ipswich Town", "Leeds United", "01 May 2027", "Time TBC"),
            m(34, "Hull City", "AFC Bournemouth", "01 May 2027", "Time TBC"),
            m(34, "Fulham", "Everton", "01 May 2027", "Time TBC"),
            m(34, "Crystal Palace", "Aston Villa", "01 May 2027", "Time TBC"),
            m(34, "Brighton & Hove Albion", "Nottingham Forest", "01 May 2027", "Time TBC"),

            // MW 35
            m(35, "Tottenham Hotspur", "Chelsea", "08 May 2027", "Time TBC"),
            m(35, "Nottingham Forest", "Crystal Palace", "08 May 2027", "Time TBC"),
            m(35, "Manchester City", "Liverpool", "08 May 2027", "Time TBC"),
            m(35, "Fulham", "Ipswich Town", "08 May 2027", "Time TBC"),
            m(35, "Everton", "Hull City", "08 May 2027", "Time TBC"),
            m(35, "Brighton & Hove Albion", "Sunderland", "08 May 2027", "Time TBC"),
            m(35, "AFC Bournemouth", "Manchester United", "08 May 2027", "Time TBC"),
            m(35, "Newcastle United", "Coventry City", "08 May 2027", "Time TBC"),
            m(35, "Leeds United", "Arsenal", "08 May 2027", "Time TBC"),
            m(35, "Brentford", "Aston Villa", "08 May 2027", "Time TBC"),

            // MW 36
            m(36, "Liverpool", "Brentford", "15 May 2027", "Time TBC"),
            m(36, "Crystal Palace", "Brighton & Hove Albion", "15 May 2027", "Time TBC"),
            m(36, "Aston Villa", "Newcastle United", "15 May 2027", "Time TBC"),
            m(36, "Sunderland", "AFC Bournemouth", "15 May 2027", "Time TBC"),
            m(36, "Manchester United", "Leeds United", "15 May 2027", "Time TBC"),
            m(36, "Ipswich Town", "Manchester City", "15 May 2027", "Time TBC"),
            m(36, "Hull City", "Fulham", "15 May 2027", "Time TBC"),
            m(36, "Coventry City", "Tottenham Hotspur", "15 May 2027", "Time TBC"),
            m(36, "Chelsea", "Everton", "15 May 2027", "Time TBC"),
            m(36, "Arsenal", "Nottingham Forest", "15 May 2027", "Time TBC"),

            // MW 37
            m(37, "Nottingham Forest", "Ipswich Town", "23 May 2027", "Time TBC"),
            m(37, "Brighton & Hove Albion", "Liverpool", "23 May 2027", "Time TBC"),
            m(37, "Tottenham Hotspur", "Manchester United", "23 May 2027", "Time TBC"),
            m(37, "Newcastle United", "Crystal Palace", "23 May 2027", "Time TBC"),
            m(37, "Manchester City", "Aston Villa", "23 May 2027", "Time TBC"),
            m(37, "Leeds United", "Sunderland", "23 May 2027", "Time TBC"),
            m(37, "Fulham", "Coventry City", "23 May 2027", "Time TBC"),
            m(37, "Everton", "Arsenal", "23 May 2027", "Time TBC"),
            m(37, "Brentford", "Hull City", "23 May 2027", "Time TBC"),
            m(37, "AFC Bournemouth", "Chelsea", "23 May 2027", "Time TBC"),

            // MW 38
            m(38, "Sunderland", "Manchester City", "30 May 2027", "Time TBC"),
            m(38, "Coventry City", "Nottingham Forest", "30 May 2027", "Time TBC"),
            m(38, "Arsenal", "Brighton & Hove Albion", "30 May 2027", "Time TBC"),
            m(38, "Manchester United", "Fulham", "30 May 2027", "Time TBC"),
            m(38, "Liverpool", "AFC Bournemouth", "30 May 2027", "Time TBC"),
            m(38, "Ipswich Town", "Everton", "30 May 2027", "Time TBC"),
            m(38, "Hull City", "Newcastle United", "30 May 2027", "Time TBC"),
            m(38, "Crystal Palace", "Leeds United", "30 May 2027", "Time TBC"),
            m(38, "Chelsea", "Brentford", "30 May 2027", "Time TBC"),
            m(38, "Aston Villa", "Tottenham Hotspur", "30 May 2027", "Time TBC")
        ).groupBy { it.matchweek }
    }

    /**
     * Recommends ONLY the next upcoming Premier League matchweek based on [nowMillis]
     * (GMT+3 kickoff dates) and at least [minMatchweek] if the admin has already moved further.
     */
    fun getRecommendedNextMatchweek(
        nowMillis: Long = System.currentTimeMillis(),
        minMatchweek: Int? = null
    ): Int {
        val nextByClock = allFixturesByMatchweek.entries
            .sortedBy { it.key }
            .firstOrNull { (_, matches) ->
                val lastKickoff = matches.maxOfOrNull { it.kickoffTimestamp } ?: 0L
                nowMillis <= lastKickoff
            }
            ?.key
            ?: 38

        return if (minMatchweek != null && minMatchweek in 1..38) {
            maxOf(nextByClock, minMatchweek).coerceIn(1, 38)
        } else {
            nextByClock
        }
    }

    fun getSuggestedFixturesForNextMatchweek(
        nowMillis: Long = System.currentTimeMillis(),
        minMatchweek: Int? = null
    ): Pair<Int, List<ScheduledPlMatch>> {
        val mw = getRecommendedNextMatchweek(nowMillis, minMatchweek)
        return mw to (allFixturesByMatchweek[mw] ?: emptyList())
    }
}
