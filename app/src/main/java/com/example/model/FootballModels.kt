package com.example.model

data class FootballMatch(
    val id: Int = 0,
    val utcDate: String = "",
    val status: String = "",
    val matchday: Int? = null,
    val stage: String? = null,
    val homeTeam: TeamInfo = TeamInfo(),
    val awayTeam: TeamInfo = TeamInfo(),
    val score: MatchScore = MatchScore(),
    val competition: CompetitionInfo = CompetitionInfo()
)

data class TeamInfo(
    val id: Int = 0,
    val name: String = "",
    val shortName: String? = null,
    val tla: String? = null,
    val crest: String? = null
)

data class MatchScore(
    val winner: String? = null,
    val duration: String? = null,
    val fullTime: TeamScore = TeamScore(),
    val halfTime: TeamScore? = null
)

data class TeamScore(
    val home: Int? = null,
    val away: Int? = null
)

data class CompetitionInfo(
    val id: Int = 0,
    val name: String = "",
    val code: String? = null,
    val type: String? = null,
    val emblem: String? = null
)

data class GoalScorer(
    val name: String,
    val minute: Int,
    val isHome: Boolean
)

data class MatchDetail(
    val venue: String,
    val referee: String,
    val possessionHome: Int,
    val possessionAway: Int,
    val shotsHome: Int,
    val shotsAway: Int,
    val shotsOnTargetHome: Int,
    val shotsOnTargetAway: Int,
    val foulsHome: Int,
    val foulsAway: Int,
    val cornersHome: Int,
    val cornersAway: Int,
    val yellowCardsHome: Int,
    val yellowCardsAway: Int,
    val redCardsHome: Int,
    val redCardsAway: Int,
    val scorers: List<GoalScorer>,
    val lineupHome: List<String>,
    val lineupAway: List<String>
)
