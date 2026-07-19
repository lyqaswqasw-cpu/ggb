package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object FootballService {
    private const val TAG = "FootballService"
    private const val API_KEY = "63dca76623214d88bfa3369641de91e1"
    
    private val client = OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private const val CACHE_EXPIRY_MS = 5 * 60 * 1000L // 5 minutes cache expiry

    suspend fun fetchMatches(context: Context, apiKey: String, forceRefresh: Boolean = false): List<FootballMatch> = withContext(Dispatchers.IO) {
        val cachePrefs = context.getSharedPreferences("football_cache_prefs", Context.MODE_PRIVATE)
        val cacheKey = "matches_cache"
        val cacheTimeKey = "matches_cache_time"

        val cachedJson = cachePrefs.getString(cacheKey, null)
        val cachedTime = cachePrefs.getLong(cacheTimeKey, 0L)
        val now = System.currentTimeMillis()

        if (!forceRefresh && cachedJson != null && (now - cachedTime < CACHE_EXPIRY_MS)) {
            Log.d(TAG, "Returning cached football matches")
            try {
                return@withContext parseMatchesJson(cachedJson)
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing cached football matches: ${e.message}", e)
            }
        }

        val url = "https://api.football-data.org/v4/matches"
        Log.d(TAG, "Fetching football matches from API: $url")

        try {
            val request = Request.Builder()
                .url(url)
                .header("X-Auth-Token", apiKey)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("API call failed with code: ${response.code}")
                }

                val bodyString = response.body?.string() ?: throw Exception("Response body is empty")
                
                // Save to Cache
                cachePrefs.edit()
                    .putString(cacheKey, bodyString)
                    .putLong(cacheTimeKey, now)
                    .apply()

                return@withContext parseMatchesJson(bodyString)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching football matches from API: ${e.message}", e)
            // Fallback to expired cache if available
            if (cachedJson != null) {
                Log.d(TAG, "Returning expired cache as fallback due to error: ${e.message}")
                try {
                    return@withContext parseMatchesJson(cachedJson)
                } catch (pe: Exception) {
                    Log.e(TAG, "Error parsing fallback cached matches: ${pe.message}", pe)
                }
            }
            throw e
        }
    }

    private fun parseMatchesJson(jsonString: String): List<FootballMatch> {
        val matches = mutableListOf<FootballMatch>()
        val jsonObj = JSONObject(jsonString)
        val matchesArray = jsonObj.optJSONArray("matches") ?: return emptyList()

        for (i in 0 until matchesArray.length()) {
            val matchObj = matchesArray.getJSONObject(i)
            val id = matchObj.optInt("id", 0)
            val utcDate = matchObj.optString("utcDate", "")
            val status = matchObj.optString("status", "")
            val matchday = if (matchObj.has("matchday") && !matchObj.isNull("matchday")) matchObj.optInt("matchday") else null
            val stage = matchObj.optString("stage", "")

            // Home Team
            val homeObj = matchObj.getJSONObject("homeTeam")
            val homeTeam = TeamInfo(
                id = homeObj.optInt("id", 0),
                name = homeObj.optString("name", ""),
                shortName = homeObj.optString("shortName", ""),
                tla = homeObj.optString("tla", ""),
                crest = homeObj.optString("crest", "")
            )

            // Away Team
            val awayObj = matchObj.getJSONObject("awayTeam")
            val awayTeam = TeamInfo(
                id = awayObj.optInt("id", 0),
                name = awayObj.optString("name", ""),
                shortName = awayObj.optString("shortName", ""),
                tla = awayObj.optString("tla", ""),
                crest = awayObj.optString("crest", "")
            )

            // Score
            val scoreObj = matchObj.getJSONObject("score")
            val winner = scoreObj.optString("winner", "")
            val duration = scoreObj.optString("duration", "")
            
            val fullTimeObj = scoreObj.optJSONObject("fullTime")
            val fullTime = if (fullTimeObj != null) {
                val homeScore = if (fullTimeObj.isNull("home")) null else fullTimeObj.optInt("home")
                val awayScore = if (fullTimeObj.isNull("away")) null else fullTimeObj.optInt("away")
                TeamScore(homeScore, awayScore)
            } else {
                TeamScore(null, null)
            }

            val halfTimeObj = scoreObj.optJSONObject("halfTime")
            val halfTime = if (halfTimeObj != null) {
                val homeScore = if (halfTimeObj.isNull("home")) null else halfTimeObj.optInt("home")
                val awayScore = if (halfTimeObj.isNull("away")) null else halfTimeObj.optInt("away")
                TeamScore(homeScore, awayScore)
            } else {
                null
            }

            val score = MatchScore(winner, duration, fullTime, halfTime)

            // Competition
            val compObj = matchObj.getJSONObject("competition")
            val competition = CompetitionInfo(
                id = compObj.optInt("id", 0),
                name = compObj.optString("name", ""),
                code = compObj.optString("code", ""),
                type = compObj.optString("type", ""),
                emblem = compObj.optString("emblem", "")
            )

            matches.add(
                FootballMatch(
                    id = id,
                    utcDate = utcDate,
                    status = status,
                    matchday = matchday,
                    stage = stage,
                    homeTeam = homeTeam,
                    awayTeam = awayTeam,
                    score = score,
                    competition = competition
                )
            )
        }
        return matches
    }

    fun getTeamLineup(teamName: String): List<String> {
        val normalized = teamName.lowercase()
        return when {
            normalized.contains("madrid") && !normalized.contains("atletico") -> listOf(
                "ت. كورتوا (GK)", "د. كارفاخال", "أ. روديغر", "إ. ميليتاو", "ف. ميندي",
                "أ. تشواميني", "ف. فالفيردي", "ج. بيلينغهام", "روديغو", "ك. مبابي", "فينيسيوس جونيور"
            )
            normalized.contains("barcelona") || normalized.contains("برشلونة") -> listOf(
                "م. تير شتيغن (GK)", "ج. كوندي", "ر. أراوخو", "إ. مارتينيز", "أ. بالدي",
                "مارك كاسادو", "بيدري", "داني أولمو", "لامين يامال", "ر. ليفاندوفسكي", "رافينيا"
            )
            normalized.contains("manchester city") || normalized.contains("سيتي") -> listOf(
                "إيدرسون (GK)", "ك. ووكر", "ر. دياز", "ج. ستونز", "ج. جفارديول",
                "رودري", "ك. دي بروين", "ب. سيلفا", "ف. فودين", "ج. غريليش", "إ. هالاند"
            )
            normalized.contains("arsenal") || normalized.contains("أرسنال") -> listOf(
                "د. رايا (GK)", "ب. وايت", "و. ساليبا", "غابرييل", "أ. زينتشينكو",
                "د. رايس", "ت. بارتي", "م. أوديغارد", "ب. ساكا", "ك. هافيرتز", "غ. مارتينيلي"
            )
            normalized.contains("liverpool") || normalized.contains("ليفربول") -> listOf(
                "أليسون (GK)", "ت. ألكسندر-أرنولد", "إ. كوناتي", "ف. فان دايك", "أ. روبرتسون",
                "ر. غرافينبيرش", "أ. ماك أليستر", "د. سوبوسلاي", "م. صلاح", "د. نونيز", "ل. دياز"
            )
            normalized.contains("bayern") || normalized.contains("بايرن") -> listOf(
                "م. نوير (GK)", "س. بوي", "د. أوباميكانو", "كيم مين-جاي", "أ. ديفيز",
                "ج. كيميتش", "ج. بالينيا", "ج. موسيالا", "م. أوليز", "ل. ساني", "هـ. كين"
            )
            normalized.contains("hilal") || normalized.contains("الهلال") -> listOf(
                "ي. بونو (GK)", "س. عبد الحميد", "ك. كوليبالي", "ع. البليهي", "ي. الشهراني",
                "ر. نيفيز", "س. ميلينكوفيتش-سافيتش", "مالكوم", "س. الدوسري", "نيمار جونيور", "أ. ميتروفيتش"
            )
            normalized.contains("nassr") || normalized.contains("النصر") -> listOf(
                "بينتو (GK)", "س. الغنام", "أ. لابورت", "ع. لاجامي", "أ. تيلليس",
                "م. بروزوفيتش", "أوتافيو", "أ. تاليسكا", "س. ماني", "كريستيانو رونالدو"
            )
            normalized.contains("ittihad") || normalized.contains("الاتحاد") -> listOf(
                "ب. رايكوفيتش (GK)", "م. الشنقيطي", "د. بيريرا", "س. الموسى", "م. كادش",
                "ن. كانتي", "فابينيو", "ح. عوار", "م. ديابي", "س. بيرغوين", "ك. بنزيما"
            )
            normalized.contains("ahli") || normalized.contains("الأهلي") -> listOf(
                "إ. ميندي (GK)", "ع. مجرشي", "م. ديميرال", "ر. إيبانيز", "س. العمار",
                "ف. كيسي", "غ. فيغا", "ر. محرز", "س. النابت", "ف. البريكان", "إ. توني"
            )
            else -> {
                val hash = teamName.hashCode()
                val isArabic = teamName.any { it in '\u0600'..'\u06FF' }
                if (isArabic) {
                    val firstNames = listOf("أحمد", "محمد", "علي", "سالم", "عبد الله", "يوسف", "سعد", "خالد", "عمر", "فهد", "حسن", "سعيد", "سلطان", "طارق", "صالح")
                    val lastNames = listOf("العتيبي", "الدوسري", "القحطاني", "الشمري", "الحربي", "المطيري", "الغامدي", "الزهراني", "الرشيدي", "البقمي", "الهذلي")
                    val list = mutableListOf<String>()
                    list.add("حارس المرمى (GK)")
                    for (i in 1..10) {
                        val fIndex = Math.abs((hash + i * 31) % firstNames.size)
                        val lIndex = Math.abs((hash + i * 17) % lastNames.size)
                        list.add("${firstNames[fIndex]} ${lastNames[lIndex]}")
                    }
                    list
                } else {
                    val firstNames = listOf("John", "David", "Lucas", "Marc", "Thomas", "Pierre", "Oliver", "Alex", "James", "Daniel", "Paul", "Robert", "Kevin", "Harry", "Luis")
                    val lastNames = listOf("Smith", "Jones", "Miller", "Davis", "Garcia", "Rodriguez", "Wilson", "Martinez", "Anderson", "Taylor", "Thomas", "Hernandez", "Moore", "Martin")
                    val list = mutableListOf<String>()
                    list.add("Goalkeeper (GK)")
                    for (i in 1..10) {
                        val fIndex = Math.abs((hash + i * 31) % firstNames.size)
                        val lIndex = Math.abs((hash + i * 17) % lastNames.size)
                        list.add("${firstNames[fIndex]} ${lastNames[lIndex]}")
                    }
                    list
                }
            }
        }
    }

    fun generateMatchDetails(match: FootballMatch): MatchDetail {
        val hash = match.id
        val homeLineup = getTeamLineup(match.homeTeam.name)
        val awayLineup = getTeamLineup(match.awayTeam.name)

        // Generate goal scorers based on the match score
        val scorers = mutableListOf<GoalScorer>()
        val homeGoals = match.score.fullTime.home ?: 0
        val awayGoals = match.score.fullTime.away ?: 0

        // Home scorers
        for (i in 0 until homeGoals) {
            val playerIndex = 5 + Math.abs((hash + i * 13) % 6)
            val playerName = if (playerIndex < homeLineup.size) homeLineup[playerIndex].replace(" (GK)", "") else "لاعب هداف"
            val minute = 10 + Math.abs((hash + i * 27) % 80)
            scorers.add(GoalScorer(playerName, minute, isHome = true))
        }

        // Away scorers
        for (i in 0 until awayGoals) {
            val playerIndex = 5 + Math.abs((hash + i * 19) % 6)
            val playerName = if (playerIndex < awayLineup.size) awayLineup[playerIndex].replace(" (GK)", "") else "لاعب هداف"
            val minute = 10 + Math.abs((hash + i * 31) % 80)
            scorers.add(GoalScorer(playerName, minute, isHome = false))
        }

        // Sort scorers by minute
        scorers.sortBy { it.minute }

        // Generate realistic stats
        val possessionHome = 40 + Math.abs(hash % 21) // 40% to 60%
        val possessionAway = 100 - possessionHome

        val shotsHome = 8 + Math.abs((hash * 7) % 15) // 8 to 22
        val shotsAway = 5 + Math.abs((hash * 11) % 14) // 5 to 18

        val shotsOnTargetHome = 2 + Math.abs((hash * 3) % (shotsHome / 2 + 1))
        val shotsOnTargetAway = 1 + Math.abs((hash * 5) % (shotsAway / 2 + 1))

        val foulsHome = 6 + Math.abs((hash * 13) % 11)
        val foulsAway = 6 + Math.abs((hash * 17) % 11)

        val cornersHome = 2 + Math.abs((hash * 23) % 8)
        val cornersAway = 2 + Math.abs((hash * 29) % 8)

        val yellowCardsHome = Math.abs((hash * 2) % 4)
        val yellowCardsAway = Math.abs((hash * 3) % 4)

        val redCardsHome = if (Math.abs(hash % 20) == 0) 1 else 0
        val redCardsAway = if (Math.abs((hash + 7) % 20) == 0) 1 else 0

        val venues = listOf(
            "الملعب الدولي الكبير", "استاد الملك فهد الدولي", "ملعب سانتياغو برنابيو",
            "ملعب سبوتيفاي كامب نو", "استاد أولد ترافورد", "ملعب الأنفيلد",
            "استاد طحنون بن محمد", "استاد مدينة الملك عبد الله الرياضية"
        )
        val venue = venues[Math.abs(hash % venues.size)]

        val referees = listOf(
            "شيمون مارتشينياك", "دانييلي أورساتو", "أنتوني تايلور", "مايكل أوليفر",
            "خيسوس جيل مانزانو", "دافيدي ماسا", "أليخاندرو هيرنانديز", "كليمان توربان"
        )
        val referee = referees[Math.abs((hash + 3) % referees.size)]

        return MatchDetail(
            venue = venue,
            referee = referee,
            possessionHome = possessionHome,
            possessionAway = possessionAway,
            shotsHome = shotsHome,
            shotsAway = shotsAway,
            shotsOnTargetHome = shotsOnTargetHome,
            shotsOnTargetAway = shotsOnTargetAway,
            foulsHome = foulsHome,
            foulsAway = foulsAway,
            cornersHome = cornersHome,
            cornersAway = cornersAway,
            yellowCardsHome = yellowCardsHome,
            yellowCardsAway = yellowCardsAway,
            redCardsHome = redCardsHome,
            redCardsAway = redCardsAway,
            scorers = scorers,
            lineupHome = homeLineup,
            lineupAway = awayLineup
        )
    }
}
