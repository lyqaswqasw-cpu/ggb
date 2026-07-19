package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class VideoQuality(
    val id: String,
    val name: String,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val isAuto: Boolean = false,
    val trackGroupIndex: Int = -1,
    val trackIndex: Int = -1
)

data class AccessCode(
    val code: String = "",
    val isActive: Boolean = true,
    val accountId: String = ""
)

data class ActivationCode(
    val code: String = "",
    val host: String = "",
    val username: String = "",
    val password: String = "",
    val forcedFormat: String = "",
    val allowedTypes: List<String> = listOf("live", "movies", "series")
)

data class IPTVAccount(
    val id: String = "",
    val name: String = "",
    val allowedCategories: List<String> = emptyList(),
    val allowedTypes: List<String> = listOf("live", "movies", "series"),
    val expiryDate: String = "",
    val host: String = "",
    val username: String = "",
    val password: String = "",
    val forcedFormat: String = ""
)

data class Channel(
    val id: String = "",
    val name: String = "",
    val logoUrl: String = "",
    val streamUrl: String = "",
    val category: String = "",
    val userAgent: String = "",
    val forcedFormat: String = "m3u8"
)

data class Movie(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val streamUrl: String = "",
    val category: String = "",
    val duration: String = "",
    val rating: Double = 0.0,
    val year: Int = 2026
)

data class Series(
    val id: String = "",
    val title: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val category: String = "",
    val rating: Double = 0.0,
    val year: Int = 2026
)

data class Season(
    val id: String = "",
    val seriesId: String = "",
    val number: Int = 1,
    val title: String = ""
)

data class Episode(
    val id: String = "",
    val seasonId: String = "",
    val seriesId: String = "",
    val title: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val streamUrl: String = "",
    val duration: String = "",
    val number: Int = 1
)

data class IPTVCategory(
    val id: String = "",
    val name: String = "",
    val type: String = "" // "channel", "movie", "series"
)

data class NewsArticle(
    val title: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val pubDate: String = "",
    val link: String = "",
    val sourceId: String = "",
    val creator: String = ""
)

data class AppNotification(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val imageUrl: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class PublishedPackage(
    val id: String = "",
    val name: String = "",
    val m3uUrl: String = "",
    val imageUrl: String = "",
    val description: String = ""
)

data class M3uChannel(
    val name: String,
    val url: String,
    val logoUrl: String? = null,
    val group: String? = null
)


