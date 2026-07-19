package com.example.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirebaseService
import com.example.data.NewsService
import com.example.data.FootballService
import com.example.data.await
import com.example.data.ChatService
import com.example.data.ChatMessage
import com.example.data.Reel
import com.example.data.ReelComment
import com.example.data.ReelReply
import com.example.data.ReelsSettings
import com.example.data.ReelsService
import com.example.model.*
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

// Local download representation model for local SQLite/Prefs persistence
data class LocalDownload(
    val id: String,
    val title: String,
    val posterUrl: String,
    val videoUrl: String,
    val quality: String,
    val timestamp: Long
)

data class AiApiKey(
    val id: String = "",
    val key: String = "",
    val name: String = "",
    val endpointUrl: String = "https://models.inference.ai.azure.com/chat/completions",
    val modelName: String = "gpt-4o-mini",
    val createdAt: Long = 0L
)

data class ChatUserProfile(
    val username: String = "",
    val name: String = "",
    val avatar: String = "neon_wolf",
    val role: String = "user"
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("loop_live_prefs", Context.MODE_PRIVATE)

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private fun <T> saveListToCache(key: String, list: List<T>, clazz: Class<T>) {
        try {
            val type = Types.newParameterizedType(List::class.java, clazz)
            val adapter = moshi.adapter<List<T>>(type)
            val json = adapter.toJson(list)
            prefs.edit().putString(key, json).apply()
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error saving $key to cache", e)
        }
    }

    private fun <T> loadListFromCache(key: String, clazz: Class<T>): List<T>? {
        val json = prefs.getString(key, null) ?: return null
        return try {
            val type = Types.newParameterizedType(List::class.java, clazz)
            val adapter = moshi.adapter<List<T>>(type)
            adapter.fromJson(json)
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error loading $key from cache", e)
            null
        }
    }

    private val _aiApiKeys = MutableStateFlow<List<AiApiKey>>(emptyList())
    val aiApiKeys: StateFlow<List<AiApiKey>> = _aiApiKeys.asStateFlow()

    // Developer Control State values
    private val _isDeveloperAuthenticated = MutableStateFlow(false)
    val isDeveloperAuthenticated: StateFlow<Boolean> = _isDeveloperAuthenticated.asStateFlow()

    // Downloads system
    private val _downloads = MutableStateFlow<List<LocalDownload>>(emptyList())
    val downloads: StateFlow<List<LocalDownload>> = _downloads.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _downloadPhase = MutableStateFlow("") // "", "analyzing", "downloading", "completed", "failed"
    val downloadPhase: StateFlow<String> = _downloadPhase.asStateFlow()

    private val _downloadingItem = MutableStateFlow<LocalDownload?>(null)
    val downloadingItem: StateFlow<LocalDownload?> = _downloadingItem.asStateFlow()

    private val _developerActionStatus = MutableStateFlow<String?>(null)
    val developerActionStatus: StateFlow<String?> = _developerActionStatus.asStateFlow()

    private val _activationCodes = MutableStateFlow<List<ActivationCode>>(emptyList())
    val activationCodes: StateFlow<List<ActivationCode>> = _activationCodes.asStateFlow()

    // UI States
    private val _accessCode = MutableStateFlow<String?>(null)
    val accessCode: StateFlow<String?> = _accessCode.asStateFlow()

    private val _activeAccount = MutableStateFlow<IPTVAccount?>(null)
    val activeAccount: StateFlow<IPTVAccount?> = _activeAccount.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _channels = MutableStateFlow<List<Channel>>(emptyList())
    val channels: StateFlow<List<Channel>> = _channels.asStateFlow()

    private val _mainChannels = MutableStateFlow<List<Channel>>(emptyList())
    val mainChannels: StateFlow<List<Channel>> = _mainChannels.asStateFlow()

    private val _movies = MutableStateFlow<List<Movie>>(emptyList())
    val movies: StateFlow<List<Movie>> = _movies.asStateFlow()

    private val _series = MutableStateFlow<List<Series>>(emptyList())
    val series: StateFlow<List<Series>> = _series.asStateFlow()

    private val _categories = MutableStateFlow<List<IPTVCategory>>(emptyList())
    val categories: StateFlow<List<IPTVCategory>> = _categories.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isChannelsLoading = MutableStateFlow(false)
    val isChannelsLoading: StateFlow<Boolean> = _isChannelsLoading.asStateFlow()

    private val _isMoviesLoading = MutableStateFlow(false)
    val isMoviesLoading: StateFlow<Boolean> = _isMoviesLoading.asStateFlow()

    private val _isSeriesLoading = MutableStateFlow(false)
    val isSeriesLoading: StateFlow<Boolean> = _isSeriesLoading.asStateFlow()

    // Interactive UI variables
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String>("all")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    // Favorites & Recent
    private val _favorites = MutableStateFlow<Set<String>>(prefs.getStringSet("saved_favorites", null) ?: emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _continueWatching = MutableStateFlow<List<Movie>>(emptyList())
    val continueWatching: StateFlow<List<Movie>> = _continueWatching.asStateFlow()

    // Navigation and Popups
    private val _selectedMovie = MutableStateFlow<Movie?>(null)
    val selectedMovie: StateFlow<Movie?> = _selectedMovie.asStateFlow()

    private val _selectedSeries = MutableStateFlow<Series?>(null)
    val selectedSeries: StateFlow<Series?> = _selectedSeries.asStateFlow()

    private val _seasons = MutableStateFlow<List<Season>>(emptyList())
    val seasons: StateFlow<List<Season>> = _seasons.asStateFlow()

    private val _episodes = MutableStateFlow<List<Episode>>(emptyList())
    val episodes: StateFlow<List<Episode>> = _episodes.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    // Player routing
    private val _playingStreamUrl = MutableStateFlow<String?>(null)
    val playingStreamUrl: StateFlow<String?> = _playingStreamUrl.asStateFlow()

    private val _playingTitle = MutableStateFlow("")
    val playingTitle: StateFlow<String> = _playingTitle.asStateFlow()

    private val _playingIsLive = MutableStateFlow(false)
    val playingIsLive: StateFlow<Boolean> = _playingIsLive.asStateFlow()

    private val _playingUserAgent = MutableStateFlow("")
    val playingUserAgent: StateFlow<String> = _playingUserAgent.asStateFlow()

    private val _forcedFormat = MutableStateFlow("")
    val forcedFormat: StateFlow<String> = _forcedFormat.asStateFlow()

    private val _isLivePlayerFullScreen = MutableStateFlow(false)
    val isLivePlayerFullScreen: StateFlow<Boolean> = _isLivePlayerFullScreen.asStateFlow()

    fun setLivePlayerFullScreen(enabled: Boolean) {
        _isLivePlayerFullScreen.value = enabled
    }

    private val _isPackagesPlayerFullScreen = MutableStateFlow(false)
    val isPackagesPlayerFullScreen: StateFlow<Boolean> = _isPackagesPlayerFullScreen.asStateFlow()

    private val _packagesActiveStreamUrl = MutableStateFlow<String?>(null)
    val packagesActiveStreamUrl: StateFlow<String?> = _packagesActiveStreamUrl.asStateFlow()

    private val _packagesActiveStreamName = MutableStateFlow<String>("")
    val packagesActiveStreamName: StateFlow<String> = _packagesActiveStreamName.asStateFlow()

    private val _packagesChannelsList = MutableStateFlow<List<M3uChannel>>(emptyList())
    val packagesChannelsList: StateFlow<List<M3uChannel>> = _packagesChannelsList.asStateFlow()

    fun setPackagesActiveStream(url: String?, name: String) {
        _packagesActiveStreamUrl.value = url
        _packagesActiveStreamName.value = name
    }

    fun setPackagesChannelsList(list: List<M3uChannel>) {
        _packagesChannelsList.value = list
    }

    fun setPackagesPlayerFullScreen(enabled: Boolean) {
        _isPackagesPlayerFullScreen.value = enabled
    }

    // Player format preferences: "smart", "ts", "m3u8", "normal"
    private val _playerMode = MutableStateFlow(prefs.getString("saved_player_type", "smart") ?: "smart")
    val playerMode: StateFlow<String> = _playerMode.asStateFlow()

    private val _showNotificationIcon = MutableStateFlow(prefs.getBoolean("show_notification_icon", true))
    val showNotificationIcon: StateFlow<Boolean> = _showNotificationIcon.asStateFlow()

    private val _isShareButtonVisible = MutableStateFlow(true)
    val isShareButtonVisible: StateFlow<Boolean> = _isShareButtonVisible.asStateFlow()

    private val _isDevMode = MutableStateFlow(false)
    val isDevMode: StateFlow<Boolean> = _isDevMode.asStateFlow()

    private val _publishedPackages = MutableStateFlow<List<PublishedPackage>>(emptyList())
    val publishedPackages: StateFlow<List<PublishedPackage>> = _publishedPackages.asStateFlow()

    private val _showSplashScreen = MutableStateFlow(true)
    val showSplashScreen: StateFlow<Boolean> = _showSplashScreen.asStateFlow()

    init {
        fetchAppConfig()
        refreshDownloads()
        loadAiApiKeys()
        loadPublishedPackages()
        
        viewModelScope.launch {
            delay(3000)
            _showSplashScreen.value = false
        }
    }

    fun loadPublishedPackages() {
        viewModelScope.launch {
            try {
                _publishedPackages.value = FirebaseService.getPublishedPackages()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading published packages", e)
            }
        }
    }

    fun publishPackage(name: String, m3uUrl: String, imageUrl: String, description: String = "") {
        viewModelScope.launch {
            val pkg = PublishedPackage(name = name, m3uUrl = m3uUrl, imageUrl = imageUrl, description = description)
            val success = FirebaseService.savePublishedPackage(pkg)
            if (success) {
                loadPublishedPackages()
            }
        }
    }

    fun deletePublishedPackage(id: String) {
        viewModelScope.launch {
            val success = FirebaseService.deletePublishedPackage(id)
            if (success) {
                loadPublishedPackages()
            }
        }
    }

    fun loadAiApiKeys() {
        viewModelScope.launch {
            try {
                val keys = FirebaseService.getAiApiKeys()
                _aiApiKeys.value = keys
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to load AI API keys", e)
            }
        }
    }

    fun addAiApiKey(key: String, name: String) {
        addAiApiKey(key, name, "https://models.inference.ai.azure.com/chat/completions", "gpt-4o-mini")
    }

    fun addAiApiKey(key: String, name: String, endpointUrl: String, modelName: String) {
        viewModelScope.launch {
            try {
                val id = "ai_key_" + System.currentTimeMillis()
                val newKey = AiApiKey(
                    id = id,
                    key = key,
                    name = name,
                    endpointUrl = endpointUrl,
                    modelName = modelName,
                    createdAt = System.currentTimeMillis()
                )
                FirebaseService.saveAiApiKey(newKey)
                loadAiApiKeys()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to add AI API key", e)
            }
        }
    }

    fun updateAiApiKey(id: String, key: String, name: String) {
        updateAiApiKey(id, key, name, "https://models.inference.ai.azure.com/chat/completions", "gpt-4o-mini")
    }

    fun updateAiApiKey(id: String, key: String, name: String, endpointUrl: String, modelName: String) {
        viewModelScope.launch {
            try {
                val existing = _aiApiKeys.value.find { it.id == id }
                val createdAt = existing?.createdAt ?: System.currentTimeMillis()
                val updatedKey = AiApiKey(
                    id = id,
                    key = key,
                    name = name,
                    endpointUrl = endpointUrl,
                    modelName = modelName,
                    createdAt = createdAt
                )
                FirebaseService.saveAiApiKey(updatedKey)
                loadAiApiKeys()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to update AI API key", e)
            }
        }
    }

    fun deleteAiApiKey(id: String) {
        viewModelScope.launch {
            try {
                FirebaseService.deleteAiApiKey(id)
                loadAiApiKeys()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to delete AI API key", e)
            }
        }
    }

    private fun fetchAppConfig() {
        viewModelScope.launch {
            val config = FirebaseService.getAppConfig()
            if (config != null) {
                _isShareButtonVisible.value = config["is_share_enabled"] ?: true
                _showAiSectionInDrawer.value = config["showAiSectionInDrawer"] ?: true
            }
        }
    }

    fun updateMainChannel(id: String, updatedChannel: Channel) {
        viewModelScope.launch {
            val data = mapOf(
                "id" to updatedChannel.id,
                "name" to updatedChannel.name,
                "streamUrl" to updatedChannel.streamUrl,
                "logoUrl" to updatedChannel.logoUrl,
                "category" to updatedChannel.category
            )
            val success = FirebaseService.updateMainChannel(id, data)
            if (success) {
                loadMainChannels()
            }
        }
    }

    fun deleteMainChannel(id: String) {
        viewModelScope.launch {
            val success = FirebaseService.deleteMainChannel(id)
            if (success) {
                loadMainChannels()
            }
        }
    }

    fun setDevMode(enabled: Boolean) {
        _isDevMode.value = enabled
    }

    fun setShowNotificationIcon(show: Boolean) {
        _showNotificationIcon.value = show
        prefs.edit().putBoolean("show_notification_icon", show).apply()
        viewModelScope.launch {
            FirebaseService.saveAppConfig("showNotificationIcon", show)
        }
    }

    fun setShareButtonVisibilityOnline(visible: Boolean) {
        _isShareButtonVisible.value = visible
        viewModelScope.launch {
            FirebaseService.saveAppConfig("is_share_enabled", visible)
        }
    }

    // News system state flows
    private val _newsArticles = MutableStateFlow<List<NewsArticle>>(emptyList())
    val newsArticles: StateFlow<List<NewsArticle>> = _newsArticles.asStateFlow()

    private val _isNewsLoading = MutableStateFlow(false)
    val isNewsLoading: StateFlow<Boolean> = _isNewsLoading.asStateFlow()

    private val _newsError = MutableStateFlow<String?>(null)
    val newsError: StateFlow<String?> = _newsError.asStateFlow()

    private val _newsQuery = MutableStateFlow("\"كرة القدم\" OR \"مباراة\" OR \"كورة\"")
    val newsQuery: StateFlow<String> = _newsQuery.asStateFlow()

    // Football matches system state flows
    private val _footballMatches = MutableStateFlow<List<FootballMatch>>(emptyList())
    val footballMatches: StateFlow<List<FootballMatch>> = _footballMatches.asStateFlow()

    private val _isMatchesLoading = MutableStateFlow(false)
    val isMatchesLoading: StateFlow<Boolean> = _isMatchesLoading.asStateFlow()

    private val _matchesError = MutableStateFlow<String?>(null)
    val matchesError: StateFlow<String?> = _matchesError.asStateFlow()

    private val _showMatchesSchedule = MutableStateFlow(true)
    val showMatchesSchedule: StateFlow<Boolean> = _showMatchesSchedule.asStateFlow()

    private val _showMatchDetails = MutableStateFlow(true)
    val showMatchDetails: StateFlow<Boolean> = _showMatchDetails.asStateFlow()

    private val _showPackagesSection = MutableStateFlow(true)
    val showPackagesSection: StateFlow<Boolean> = _showPackagesSection.asStateFlow()

    private val _footballApiKey = MutableStateFlow("63dca76623214d88bfa3369641de91e1")
    val footballApiKey: StateFlow<String> = _footballApiKey.asStateFlow()

    fun setPlayerMode(mode: String) {
        _playerMode.value = mode
        prefs.edit().putString("saved_player_type", mode).apply()
    }

    // Auto landscape setting: saves state and triggers horizontal orientation immediately
    private val _autoLandscape = MutableStateFlow(prefs.getBoolean("saved_auto_landscape", false))
    val autoLandscape: StateFlow<Boolean> = _autoLandscape.asStateFlow()

    fun setAutoLandscape(enabled: Boolean) {
        _autoLandscape.value = enabled
        prefs.edit().putBoolean("saved_auto_landscape", enabled).apply()
    }

    // Theme preferences: "red", "gold", "purple", "emerald", "blue"
    private val _selectedTheme = MutableStateFlow(prefs.getString("saved_theme", "red") ?: "red")
    val selectedTheme: StateFlow<String> = _selectedTheme.asStateFlow()

    fun setTheme(theme: String) {
        _selectedTheme.value = theme
        prefs.edit().putString("saved_theme", theme).apply()
    }

    // Grid Column Count: 2, 3, or 4
    private val _cardColumnsCount = MutableStateFlow(prefs.getInt("saved_card_columns", 3))
    val cardColumnsCount: StateFlow<Int> = _cardColumnsCount.asStateFlow()

    fun setCardColumnsCount(count: Int) {
        _cardColumnsCount.value = count
        prefs.edit().putInt("saved_card_columns", count).apply()
    }

    // Admin Panel Info
    private val _isAdminAuthenticated = MutableStateFlow(false)
    val isAdminAuthenticated: StateFlow<Boolean> = _isAdminAuthenticated.asStateFlow()

    private val _adminCodesList = MutableStateFlow<List<AccessCode>>(emptyList())
    val adminCodesList: StateFlow<List<AccessCode>> = _adminCodesList.asStateFlow()

    private val _adminActionStatus = MutableStateFlow<String?>(null)
    val adminActionStatus: StateFlow<String?> = _adminActionStatus.asStateFlow()

    // App Config Online State (News Section visibility)
    private val _showNewsTab = MutableStateFlow(true)
    val showNewsTab: StateFlow<Boolean> = _showNewsTab.asStateFlow()

    private val _showAiSectionInDrawer = MutableStateFlow(true)
    val showAiSectionInDrawer: StateFlow<Boolean> = _showAiSectionInDrawer.asStateFlow()

    private val _showChatTab = MutableStateFlow(true)
    val showChatTab: StateFlow<Boolean> = _showChatTab.asStateFlow()

    private val _showMainChannelsTab = MutableStateFlow(true)
    val showMainChannelsTab: StateFlow<Boolean> = _showMainChannelsTab.asStateFlow()

    // Reels States
    private val _showReelsSection = MutableStateFlow(true)
    val showReelsSection: StateFlow<Boolean> = _showReelsSection.asStateFlow()

    private val _reelsList = MutableStateFlow<List<Reel>>(emptyList())
    val reelsList: StateFlow<List<Reel>> = _reelsList.asStateFlow()

    private val _isReelsLoading = MutableStateFlow(false)
    val isReelsLoading: StateFlow<Boolean> = _isReelsLoading.asStateFlow()

    private val _reelsSettings = MutableStateFlow(ReelsSettings())
    val reelsSettings: StateFlow<ReelsSettings> = _reelsSettings.asStateFlow()

    private val _currentReelComments = MutableStateFlow<List<ReelComment>>(emptyList())
    val currentReelComments: StateFlow<List<ReelComment>> = _currentReelComments.asStateFlow()

    private val _followingUsers = MutableStateFlow<Set<String>>(emptySet())
    val followingUsers: StateFlow<Set<String>> = _followingUsers.asStateFlow()

    // Secondary Realtime Database Chat States
    private val _isChatEnabledOnline = MutableStateFlow(true)
    val isChatEnabledOnline: StateFlow<Boolean> = _isChatEnabledOnline.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    // Chat Username and Display Name
    private val _chatUsername = MutableStateFlow<String?>(null)
    val chatUsername: StateFlow<String?> = _chatUsername.asStateFlow()

    private val _chatName = MutableStateFlow<String?>(null)
    val chatName: StateFlow<String?> = _chatName.asStateFlow()

    private val _chatAvatar = MutableStateFlow<String>("neon_wolf")
    val chatAvatar: StateFlow<String> = _chatAvatar.asStateFlow()

    fun getChatPassword(): String = prefs.getString("chat_password", "") ?: ""

    private val _userProfiles = MutableStateFlow<Map<String, ChatUserProfile>>(emptyMap())
    val userProfiles: StateFlow<Map<String, ChatUserProfile>> = _userProfiles.asStateFlow()

    private val _allUsers = MutableStateFlow<Map<String, String>>(emptyMap())
    val allUsers: StateFlow<Map<String, String>> = _allUsers.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<String>>(emptyList())
    val blockedUsers: StateFlow<List<String>> = _blockedUsers.asStateFlow()

    private val _messagedUsers = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val messagedUsers: StateFlow<List<Pair<String, String>>> = _messagedUsers.asStateFlow()

    init {
        _chatUsername.value = prefs.getString("chat_username", null)
        _chatName.value = prefs.getString("chat_name", null)
        _chatAvatar.value = prefs.getString("chat_avatar", "neon_wolf") ?: "neon_wolf"

        // Periodic check for messaged users and blocked list (continuous update)
        viewModelScope.launch {
            while (true) {
                if (!_chatUsername.value.isNullOrBlank()) {
                    fetchMessagedUsers()
                }
                delay(3000L)
            }
        }

        // Periodic check for secondary DB chat enablement online
        viewModelScope.launch {
            while (true) {
                try {
                    _isChatEnabledOnline.value = ChatService.isChatEnabled()
                } catch (e: Exception) {
                    Log.e("MainViewModel", "Failed to check chat enabled", e)
                }
                delay(10000L)
            }
        }

        // Periodic check for News, Chat, Main Channels, Notification Icon and Share button online state from RTDB
        viewModelScope.launch {
            while (true) {
                try {
                    val config = FirebaseService.getAppConfigMap()
                    if (config != null) {
                        _showNewsTab.value = (config["showNewsTab"] as? Boolean) ?: true
                        _showChatTab.value = (config["showChatTab"] as? Boolean) ?: true
                        _showMainChannelsTab.value = (config["showMainChannelsTab"] as? Boolean) ?: true
                        _showNotificationIcon.value = (config["showNotificationIcon"] as? Boolean) ?: true
                        _isShareButtonVisible.value = (config["is_share_enabled"] as? Boolean) ?: true
                        _showMatchesSchedule.value = (config["showMatchesSchedule"] as? Boolean) ?: true
                        _showMatchDetails.value = (config["showMatchDetails"] as? Boolean) ?: true
                        _showPackagesSection.value = (config["showPackagesSection"] as? Boolean) ?: true
                        _showAiSectionInDrawer.value = (config["showAiSectionInDrawer"] as? Boolean) ?: true
                        _showReelsSection.value = (config["showReelsSection"] as? Boolean) ?: true
                        (config["footballApiKey"] as? String)?.let { if (it.isNotBlank()) _footballApiKey.value = it }
                    }
                } catch (e: Exception) {
                    Log.e("MainViewModel", "Failed to check app_config from RTDB", e)
                }
                delay(3000L)
            }
        }

        // Periodic sync for Reels Settings and Reels List
        viewModelScope.launch {
            while (true) {
                try {
                    val settings = ReelsService.fetchSettings()
                    _reelsSettings.value = settings
                } catch (e: Exception) {
                    Log.e("MainViewModel", "Failed to load Reels Settings", e)
                }
                delay(15000L)
            }
        }

        viewModelScope.launch {
            while (true) {
                try {
                    loadReels()
                } catch (e: Exception) {
                    Log.e("MainViewModel", "Failed to load Reels periodically", e)
                }
                delay(30000L) // every 30s reload feed
            }
        }

        // Background loop for Realtime Direct Messages and Replies Notifications (simulating FCM)
        viewModelScope.launch {
            delay(5000L)
            while (true) {
                try {
                    val myUser = _chatUsername.value
                    if (!myUser.isNullOrBlank()) {
                        val allChats = ChatService.getAllChats()
                        if (allChats != null) {
                            for ((chanId, messagesMap) in allChats) {
                                if (chanId.startsWith("private_")) {
                                    val parts = chanId.split("_")
                                    if (parts.size >= 3) {
                                        val userA = parts[1]
                                        val userB = parts[2]
                                        if (userA == myUser || userB == myUser) {
                                            for ((msgId, msgData) in messagesMap) {
                                                if (msgData is Map<*, *>) {
                                                    val sender = msgData["sender"] as? String ?: ""
                                                    val text = msgData["text"] as? String ?: ""
                                                    val timestamp = (msgData["timestamp"] as? Number)?.toLong() ?: 0L

                                                    if (sender != myUser && sender.isNotBlank()) {
                                                        if (!notifiedMessageIds.contains(msgId)) {
                                                            val isFresh = (System.currentTimeMillis() - timestamp) < 180_000L // 3 minutes
                                                            if (isFresh) {
                                                                showLocalNotification(sender, text, chanId)
                                                            }
                                                            notifiedMessageIds.add(msgId)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e("MainViewModel", "Error in private notification loop", e)
                }
                delay(4000L)
            }
        }

        // Automatically seed data if needed and recover previous active code
        viewModelScope.launch {
            _isLoading.value = true
            try {
                FirebaseService.seedDatabaseIfEmpty()
            } catch (t: Throwable) {
                Log.e("MainViewModel", "Error seeding database on startup", t)
            }
            loadMainChannels()
            try {
                val savedCode = prefs.getString("saved_access_code", null)
                if (savedCode != null) {
                    loginWithCode(savedCode)
                } else {
                    _isLoading.value = false
                }
            } catch (t: Throwable) {
                Log.e("MainViewModel", "Error restoring saved code", t)
                _isLoading.value = false
            }
        }
    }

    fun loadMainChannels() {
        // Load instantly from cache if available so it appears directly
        val cached = loadListFromCache("cache_main_channels", Channel::class.java)
        if (cached != null) {
            _mainChannels.value = cached
        }

        viewModelScope.launch {
            try {
                val fresh = FirebaseService.getMainChannels()
                if (fresh.isNotEmpty()) {
                    _mainChannels.value = fresh
                    saveListToCache("cache_main_channels", fresh, Channel::class.java)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading main channels", e)
            }
        }
    }

    /**
     * Logic for logging in with an IPTV Access code (e.g., A1).
     */
    fun loginWithCode(code: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                // 1. Try dynamic activation_codes first
                val activationResult = FirebaseService.verifyActivationCode(code)
                if (activationResult != null) {
                    val accountResult = IPTVAccount(
                        id = activationResult.code,
                        name = "حساب Xtream المفعّل",
                        allowedCategories = emptyList(),
                        allowedTypes = activationResult.allowedTypes,
                        expiryDate = "مفتوح تلقائياً",
                        host = activationResult.host,
                        username = activationResult.username,
                        password = activationResult.password,
                        forcedFormat = activationResult.forcedFormat
                    )
                    _accessCode.value = activationResult.code
                    _activeAccount.value = accountResult
                    // Save to Shared Preferences
                    prefs.edit().putString("saved_access_code", activationResult.code).apply()

                    // Load content dynamically via Xtream API
                    loadIPTVContent(emptyList())
                } else {
                    // 2. Fall back to old access_codes (queried dynamically from database)
                    val codeResult = FirebaseService.verifyAccessCode(code)
                    if (codeResult != null && codeResult.isActive) {
                        val accountResult = FirebaseService.getAccount(codeResult.accountId)
                        if (accountResult != null) {
                            _accessCode.value = codeResult.code
                            _activeAccount.value = accountResult
                            prefs.edit().putString("saved_access_code", codeResult.code).apply()
                            loadIPTVContent(accountResult.allowedCategories)
                        } else {
                            _errorMessage.value = "الكود صحيح ولكن الحساب المرتبط به غير موجود!"
                        }
                    } else {
                        _errorMessage.value = "كود التفعيل غير صحيح أو تم إلغاء تنشيطه!"
                    }
                }
            } catch (e: Throwable) {
                _errorMessage.value = "حدث خطأ أثناء فحص الكود: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * Logout and delete local cache.
     */
    fun logout() {
        prefs.edit().remove("saved_access_code").apply()
        FirebaseService.clearCache()
        _accessCode.value = null
        _activeAccount.value = null
        _channels.value = emptyList()
        _movies.value = emptyList()
        _series.value = emptyList()
        _categories.value = emptyList()
        _selectedMovie.value = null
        _selectedSeries.value = null
        _playingStreamUrl.value = null
        _isAdminAuthenticated.value = false
    }

    /**
     * Set selected video category.
     */
    fun selectCategory(categoryId: String) {
        _selectedCategory.value = categoryId
    }

    /**
     * Toggle item in favorites.
     */
    fun toggleFavorite(itemId: String) {
        val current = _favorites.value.toMutableSet()
        if (current.contains(itemId)) {
            current.remove(itemId)
        } else {
            current.add(itemId)
        }
        _favorites.value = current
        prefs.edit().putStringSet("saved_favorites", current).apply()
    }

    /**
     * Set movie to continue watching queue.
     */
    fun addToContinueWatching(movie: Movie) {
        val currentList = _continueWatching.value.toMutableList()
        if (currentList.none { it.id == movie.id }) {
            currentList.add(0, movie)
            if (currentList.size > 5) currentList.removeAt(5)
            _continueWatching.value = currentList
        }
    }

    /**
     * Update search query.
     */
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    /**
     * Fetch news using current news query
     */
    fun fetchNews(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _isNewsLoading.value = true
            _newsError.value = null
            try {
                val articles = NewsService.fetchNews(getApplication(), _newsQuery.value, forceRefresh)
                _newsArticles.value = articles
            } catch (e: Exception) {
                _newsError.value = e.message ?: "حدث خطأ أثناء جلب الأخبار"
            } finally {
                _isNewsLoading.value = false
            }
        }
    }

    /**
     * Fetch football matches schedule
     */
    fun fetchMatches(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _isMatchesLoading.value = true
            _matchesError.value = null
            try {
                val matches = FootballService.fetchMatches(getApplication(), _footballApiKey.value, forceRefresh)
                _footballMatches.value = matches
            } catch (e: Exception) {
                _matchesError.value = e.message ?: "حدث خطأ أثناء جلب جدول المباريات"
            } finally {
                _isMatchesLoading.value = false
            }
        }
    }

    /**
     * Update news query term and fetch immediately
     */
    fun updateNewsQuery(query: String) {
        _newsQuery.value = query
        fetchNews(forceRefresh = true)
    }

    /**
     * Load authenticated IPTV Account's assigned contents.
     */
    private suspend fun loadIPTVContent(allowedCategories: List<String>) = coroutineScope {
        val code = _accessCode.value ?: "default"
        
        // 1. Check local cache first so it loads instantly with 0ms delay!
        val cachedCategories = loadListFromCache("cache_categories_$code", IPTVCategory::class.java)
        val cachedChannels = loadListFromCache("cache_channels_$code", Channel::class.java)
        val cachedMovies = loadListFromCache("cache_movies_$code", Movie::class.java)
        val cachedSeries = loadListFromCache("cache_series_$code", Series::class.java)

        if (cachedCategories != null && cachedChannels != null) {
            _categories.value = cachedCategories
            _channels.value = cachedChannels
            _movies.value = cachedMovies ?: emptyList()
            _series.value = cachedSeries ?: emptyList()

            _isLoading.value = false
            _isChannelsLoading.value = false
            _isMoviesLoading.value = false
            _isSeriesLoading.value = false
            Log.d("MainViewModel", "Loaded IPTV content instantly from local cache for code $code!")
            return@coroutineScope
        }

        // 2. Cache Miss - Load from online database
        _isLoading.value = true
        _isChannelsLoading.value = true
        _isMoviesLoading.value = true
        _isSeriesLoading.value = true
        try {
            val account = _activeAccount.value

            if (account != null && account.host.isNotEmpty()) {
                val host = account.host
                val username = account.username
                val password = account.password
                
                // Categories
                launch {
                    try {
                        val cats = FirebaseService.fetchXtreamCategories(host, username, password)
                        _categories.value = cats
                        saveListToCache("cache_categories_$code", cats, IPTVCategory::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading categories", e)
                    } finally {
                        _isLoading.value = false
                    }
                }

                // Channels
                launch {
                    try {
                        val chans = FirebaseService.fetchXtreamChannels(host, username, password)
                        _channels.value = chans
                        saveListToCache("cache_channels_$code", chans, Channel::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading channels", e)
                    } finally {
                        _isChannelsLoading.value = false
                    }
                }
                
                // Movies
                launch {
                    try {
                        delay(250) // let categories and channels fetch complete first for ultra-rapid startup
                        val movs = FirebaseService.fetchXtreamMovies(host, username, password)
                        _movies.value = movs
                        saveListToCache("cache_movies_$code", movs, Movie::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading movies", e)
                    } finally {
                        _isMoviesLoading.value = false
                    }
                }

                // Series
                launch {
                    try {
                        delay(250) // let categories and channels fetch complete first for ultra-rapid startup
                        val sers = FirebaseService.fetchXtreamSeries(host, username, password)
                        _series.value = sers
                        saveListToCache("cache_series_$code", sers, Series::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading series", e)
                    } finally {
                        _isSeriesLoading.value = false
                    }
                }
            } else {
                // Parallel loaders
                launch {
                    try {
                        val categoriesJob = FirebaseService.getCategories()
                        val filteredCats = categoriesJob.filter { cat ->
                            allowedCategories.isEmpty() || allowedCategories.contains(cat.id)
                        }
                        _categories.value = filteredCats
                        saveListToCache("cache_categories_$code", filteredCats, IPTVCategory::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading categories", e)
                    } finally {
                        _isLoading.value = false
                    }
                }

                launch {
                    try {
                        val chans = FirebaseService.getChannels(allowedCategories)
                        _channels.value = chans
                        saveListToCache("cache_channels_$code", chans, Channel::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading channels", e)
                    } finally {
                        _isChannelsLoading.value = false
                    }
                }
                
                launch {
                    try {
                        delay(250) // delay to prioritize category/channel retrieval speed
                        val movs = FirebaseService.getMovies(allowedCategories)
                        _movies.value = movs
                        saveListToCache("cache_movies_$code", movs, Movie::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading movies", e)
                    } finally {
                        _isMoviesLoading.value = false
                    }
                }
                
                launch {
                    try {
                        delay(250) // delay to prioritize category/channel retrieval speed
                        val sers = FirebaseService.getSeries(allowedCategories)
                        _series.value = sers
                        saveListToCache("cache_series_$code", sers, Series::class.java)
                    } catch (e: Throwable) {
                        Log.e("MainViewModel", "Error loading series", e)
                    } finally {
                        _isSeriesLoading.value = false
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e("MainViewModel", "Error loading IPTV content", e)
            _isLoading.value = false
            _isChannelsLoading.value = false
            _isMoviesLoading.value = false
            _isSeriesLoading.value = false
        }
    }

    /**
     * Load movies on demand to guarantee maximum speed and split queries
     */
    fun loadMoviesOnDemand() {
        val account = _activeAccount.value ?: return
        if (_movies.value.isNotEmpty() || _isMoviesLoading.value) return

        viewModelScope.launch {
            _isMoviesLoading.value = true
            try {
                if (account.host.isNotEmpty()) {
                    _movies.value = FirebaseService.fetchXtreamMovies(account.host, account.username, account.password)
                } else {
                    _movies.value = FirebaseService.getMovies(account.allowedCategories)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading movies on demand", e)
            } finally {
                _isMoviesLoading.value = false
            }
        }
    }

    /**
     * Load series on demand to guarantee maximum speed and split queries
     */
    fun loadSeriesOnDemand() {
        val account = _activeAccount.value ?: return
        if (_series.value.isNotEmpty() || _isSeriesLoading.value) return

        viewModelScope.launch {
            _isSeriesLoading.value = true
            try {
                if (account.host.isNotEmpty()) {
                    _series.value = FirebaseService.fetchXtreamSeries(account.host, account.username, account.password)
                } else {
                    _series.value = FirebaseService.getSeries(account.allowedCategories)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading series on demand", e)
            } finally {
                _isSeriesLoading.value = false
            }
        }
    }

    /**
     * Select a movie to show details.
     */
    fun selectMovie(movie: Movie?) {
        _selectedMovie.value = movie
        if (movie != null) {
            _selectedSeries.value = null // clear other detail open state
        }
    }

    /**
     * Select a series to expand seasons and episodes.
     */
    fun selectSeries(series: Series?) {
        _selectedSeries.value = series
        if (series != null) {
            _selectedMovie.value = null
            // Fetch seasons
            viewModelScope.launch {
                _isLoading.value = true
                val account = _activeAccount.value
                val listSeasons = if (account != null && account.host.isNotEmpty()) {
                    FirebaseService.fetchXtreamSeasons(account.host, account.username, account.password, series.id)
                } else {
                    FirebaseService.getSeasons(series.id)
                }
                _seasons.value = listSeasons
                if (listSeasons.isNotEmpty()) {
                    loadEpisodes(series.id, listSeasons.first().id)
                } else {
                    _episodes.value = emptyList()
                }
                _isLoading.value = false
            }
        }
    }

    /**
     * Load specific season episodes.
     */
    fun loadEpisodes(seriesId: String, seasonId: String) {
        viewModelScope.launch {
            _isLoading.value = true
            val account = _activeAccount.value
            val listEpisodes = if (account != null && account.host.isNotEmpty()) {
                FirebaseService.fetchXtreamEpisodes(account.host, account.username, account.password, seriesId, seasonId)
            } else {
                FirebaseService.getEpisodes(seriesId, seasonId)
            }
            _episodes.value = listEpisodes
            _isLoading.value = false
        }
    }

    /**
     * Route Stream Url to Media Player screen.
     */
    fun startPlaying(url: String, title: String, isLive: Boolean, forceRawUrl: Boolean = false, userAgent: String = "", forcedFormat: String = "") {
        var processedUrl = url
        val accountForcedFormat = _activeAccount.value?.forcedFormat ?: ""
        val finalForcedFormat = if (accountForcedFormat.isNotBlank() && accountForcedFormat != "normal") {
            accountForcedFormat
        } else if (forcedFormat.isNotBlank() && forcedFormat != "normal") {
            forcedFormat
        } else {
            forcedFormat
        }
        val currentMode = if (finalForcedFormat.isNotBlank() && finalForcedFormat != "normal") finalForcedFormat else _playerMode.value

        // If forcedFormat is specified, we ALWAYS process the URL extension, bypassing forceRawUrl if necessary
        if (!forceRawUrl || (finalForcedFormat.isNotBlank() && finalForcedFormat != "normal")) {
            try {
                if (isLive || url.contains("/live/") || url.contains("/movie/") || url.contains("/series/")) {
                    val lastSlash = url.lastIndexOf('/')
                    val dotIndex = url.lastIndexOf('.')
                    if (lastSlash != -1) {
                        val base = if (dotIndex > lastSlash) {
                            url.substring(0, dotIndex)
                        } else {
                            url
                        }
                        
                        val cleanBase = if (base.endsWith(".ts") || base.endsWith(".m3u8") || base.endsWith(".mp4")) {
                            base.substring(0, base.lastIndexOf('.'))
                        } else {
                            base
                        }
                        
                        processedUrl = when (currentMode) {
                            "ts" -> "$cleanBase.ts"
                            "m3u8" -> "$cleanBase.m3u8"
                            "normal" -> if (url.contains("/movie/")) "$cleanBase.mp4" else url
                            else -> url
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error processing stream URL extension formatting for mode $currentMode", e)
            }
        }

        Log.d("MainViewModel", "Setting playing stream: $processedUrl (Original: $url) - Mode: $currentMode (Forced: $finalForcedFormat)")
        _playingStreamUrl.value = processedUrl
        _playingTitle.value = title
        _playingIsLive.value = isLive
        _playingUserAgent.value = userAgent
        _forcedFormat.value = finalForcedFormat
        _isLivePlayerFullScreen.value = true
        _isPackagesPlayerFullScreen.value = false
    }

    fun stopPlaying() {
        _playingStreamUrl.value = null
        _isLivePlayerFullScreen.value = false
        _isPackagesPlayerFullScreen.value = false
    }

    /**
     * ADMIN PANEL: Verify admin secret code.
     */
    fun authenticateAdmin(password: String): Boolean {
        if (password == "ali2008#$1") {
            _isAdminAuthenticated.value = true
            loadAdminData()
            return true
        }
        return false
    }

    fun exitAdmin() {
        _isAdminAuthenticated.value = false
    }

    /**
     * Load admin panel reference content.
     */
    fun loadAdminData() {
        viewModelScope.launch {
            try {
                val snapshot = FirebaseFirestore.getInstance().collection("access_codes").get().await()
                _adminCodesList.value = snapshot.documents.map { doc ->
                    AccessCode(
                        code = doc.id,
                        isActive = doc.getBoolean("isActive") ?: true,
                        accountId = doc.getString("accountId") ?: ""
                    )
                }
            } catch (e: Throwable) {
                Log.e("MainViewModel", "Failed to load admin code list", e)
            }
        }
    }

    /**
     * ADMIN CODE OPERATIONS: Create/Activate IPTV activations.
     */
    fun adminSaveAccessCode(code: String, isActive: Boolean, accountId: String) {
        viewModelScope.launch {
            _adminActionStatus.value = "جاري الحفظ..."
            val model = AccessCode(code.trim().uppercase(), isActive, accountId.ifEmpty { "premium_account_a1" })
            val success = FirebaseService.adminSaveAccessCode(model)
            if (success) {
                _adminActionStatus.value = "تم حفظ كود التفعيل بنجاح!"
                loadAdminData()
            } else {
                _adminActionStatus.value = "فشلت العملية!"
            }
        }
    }

    /**
     * ADMIN CODE OPERATIONS: Delete activation codes.
     */
    fun adminDeleteAccessCode(code: String) {
        viewModelScope.launch {
            _adminActionStatus.value = "جاري الحذف..."
            val success = FirebaseService.adminDeleteAccessCode(code)
            if (success) {
                _adminActionStatus.value = "تم الحذف بنجاح!"
                loadAdminData()
            } else {
                _adminActionStatus.value = "فصلت عملية الحذف!"
            }
        }
    }

    /**
     * ADMIN CONTENT OPERATIONS: Upload rapid channels.
     */
    fun adminAddChannel(name: String, cat: String, playUrl: String, logoUrl: String) {
        viewModelScope.launch {
            _adminActionStatus.value = "جاري إضافة القناة بث مباشر..."
            val ch = Channel(
                id = "chan_" + System.currentTimeMillis(),
                name = name,
                category = cat,
                streamUrl = playUrl,
                logoUrl = logoUrl.ifEmpty { "https://images.unsplash.com/photo-1540575467063-178a50c2df87?w=150&q=80" }
            )
            val success = FirebaseService.adminSaveChannel(ch)
            if (success) {
                _adminActionStatus.value = "تمت إضافة القناة البث المباشر بنجاح!"
                // Refresh client data if already authenticated
                _activeAccount.value?.let { loadIPTVContent(it.allowedCategories) }
            } else {
                _adminActionStatus.value = "فشلت إضافة القناة!"
            }
        }
    }

    /**
     * ADMIN CONTENT OPERATIONS: Upload rapid movies.
     */
    fun adminAddMovie(title: String, desc: String, playUrl: String, posterUrl: String, duration: String, cat: String, rating: Double, year: Int) {
        viewModelScope.launch {
            _adminActionStatus.value = "جاري إضافة الفيلم..."
            val movie = Movie(
                id = "movie_" + System.currentTimeMillis(),
                title = title,
                description = desc,
                posterUrl = posterUrl.ifEmpty { "https://images.unsplash.com/photo-1485846234645-a62644f84728?w=400&q=80" },
                streamUrl = playUrl,
                category = cat,
                duration = duration.ifEmpty { "02:00:00" },
                rating = rating,
                year = year
            )
            val success = FirebaseService.adminSaveMovie(movie)
            if (success) {
                _adminActionStatus.value = "تمت إضافة الفيلم بنجاح!"
                _activeAccount.value?.let { loadIPTVContent(it.allowedCategories) }
            } else {
                _adminActionStatus.value = "فشلت إضافة الفيلم!"
            }
        }
    }

    fun clearAdminStatus() {
        _adminActionStatus.value = null
    }

    fun refreshDownloads() {
        _downloads.value = loadDownloadsInternal()
    }

    private var activeDownloadJob: Job? = null

    fun cancelDownload() {
        activeDownloadJob?.cancel()
        _downloadPhase.value = "failed"
        _downloadingItem.value = null
    }

    fun startDownload(downloadItem: LocalDownload) {
        activeDownloadJob?.cancel()
        _downloadingItem.value = downloadItem
        _downloadProgress.value = 0f
        _downloadPhase.value = "analyzing"
        
        activeDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            delay(1200L) // Visual pause for analysis
            _downloadPhase.value = "downloading"
            
            val fileExtension = try {
                val lastDot = downloadItem.videoUrl.lastIndexOf('.')
                if (lastDot != -1 && lastDot > downloadItem.videoUrl.lastIndexOf('/')) {
                    downloadItem.videoUrl.substring(lastDot)
                } else {
                    ".mp4"
                }
            } catch (e: Exception) {
                ".mp4"
            }
            
            // Generate clean alphanumeric filename prefix to avoid special character errors
            val cleanTitle = downloadItem.title.replace(Regex("[^a-zA-Z0-9أ-ي]"), "_")
            val fileName = "LoopLive_${downloadItem.id}_$cleanTitle$fileExtension"
            val targetFile = java.io.File(getApplication<Application>().getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            
            // Use custom client builder with custom timeouts
            val client = OkHttpClient.Builder()
                .proxy(java.net.Proxy.NO_PROXY)
                .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build()
                
            val userAgentValue = if (playingUserAgent.value.isNotEmpty()) playingUserAgent.value else "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/110.0.0.0 Safari/537.36"
            
            var totalBytesRead = 0L
            var success = false
            var attempt = 0
            val maxAttempts = 5
            
            while (attempt < maxAttempts && !success && isActive) {
                try {
                    val requestBuilder = Request.Builder()
                        .url(downloadItem.videoUrl)
                        .header("User-Agent", userAgentValue)
                        
                    // If file already exists and we had read some bytes, try to resume (HTTP Range Requests)
                    val fileExists = targetFile.exists()
                    val existingLength = if (fileExists) targetFile.length() else 0L
                    
                    if (existingLength > 0) {
                        requestBuilder.header("Range", "bytes=$existingLength-")
                    }
                    
                    val request = requestBuilder.build()
                    client.newCall(request).execute().use { response ->
                        if (response.code == 416) {
                            // Range Not Satisfiable: file might already be fully downloaded or server doesn't support resuming
                            success = true
                            _downloadProgress.value = 1.0f
                            return@use
                        }
                        
                        val isPartial = response.code == 206
                        if (!response.isSuccessful && response.code != 206) {
                            throw java.io.IOException("Unsuccessful response: ${response.code}")
                        }
                        
                        val body = response.body ?: throw java.io.IOException("Empty response body")
                        val responseLength = body.contentLength()
                        val totalBytes = if (isPartial) responseLength + existingLength else responseLength
                        
                        targetFile.parentFile?.mkdirs()
                        
                        // Append if partial, overwrite otherwise
                        val appendMode = isPartial && existingLength > 0
                        if (!appendMode) {
                            totalBytesRead = 0L
                        } else {
                            totalBytesRead = existingLength
                        }
                        
                        body.byteStream().use { inputStream ->
                            java.io.FileOutputStream(targetFile, appendMode).use { outputStream ->
                                val buffer = ByteArray(64 * 1024) // Large 64KB buffer for extremely fast speeds
                                var bytesRead = 0
                                
                                while (isActive && inputStream.read(buffer).also { bytesRead = it } != -1) {
                                    outputStream.write(buffer, 0, bytesRead)
                                    totalBytesRead += bytesRead
                                    if (totalBytes > 0) {
                                        _downloadProgress.value = totalBytesRead.toFloat() / totalBytes.toFloat()
                                    }
                                }
                            }
                        }
                        if (isActive) {
                            success = true
                        }
                    }
                } catch (e: Exception) {
                    attempt++
                    Log.e("Downloader", "Download attempt $attempt failed: ${e.localizedMessage}")
                    if (attempt < maxAttempts && isActive) {
                        delay(2000L) // Wait before retrying
                    }
                }
            }
            
            if (success && isActive) {
                _downloadProgress.value = 1.0f
                _downloadPhase.value = "completed"
                val localFileUri = Uri.fromFile(targetFile).toString()
                val updatedItem = downloadItem.copy(videoUrl = localFileUri)
                saveDownload(updatedItem)
            } else {
                _downloadPhase.value = "failed"
            }
        }
    }

    private fun loadDownloadsInternal(): List<LocalDownload> {
        val prefs = getApplication<Application>().getSharedPreferences("MainViewModel", Context.MODE_PRIVATE)
        val rawJson = prefs.getString("saved_downloads", "[]") ?: "[]"
        val list = mutableListOf<LocalDownload>()
        try {
            val regex = java.util.regex.Pattern.compile("\\{([^\\}]+)\\}")
            val matcher = regex.matcher(rawJson)
            while (matcher.find()) {
                val content = matcher.group(1) ?: continue
                val id = extractJsonField(content, "id")
                val title = extractJsonField(content, "title")
                val posterUrl = extractJsonField(content, "posterUrl")
                val videoUrl = extractJsonField(content, "videoUrl")
                val quality = extractJsonField(content, "quality")
                val timestamp = content.substringAfter("\"timestamp\":").substringBefore(",").trim().filter { it.isDigit() }.toLongOrNull() ?: 0L
                if (id.isNotEmpty() && title.isNotEmpty()) {
                    list.add(LocalDownload(id, title, posterUrl, videoUrl, quality, timestamp))
                }
            }
        } catch (e: Exception) {
            Log.e("Downloads", "Error parsing local downloads", e)
        }
        return list
    }

    private fun extractJsonField(content: String, field: String): String {
        val key = "\"$field\":\""
        if (!content.contains(key)) return ""
        return content.substringAfter(key).substringBefore("\"")
    }

    fun saveDownload(download: LocalDownload) {
        val current = loadDownloadsInternal().toMutableList()
        if (current.none { it.id == download.id }) {
            current.add(0, download)
            saveDownloadsInternal(current)
            _downloads.value = current
        }
    }

    fun deleteDownload(downloadId: String) {
        val current = loadDownloadsInternal().filter { it.id != downloadId }
        saveDownloadsInternal(current)
        _downloads.value = current
    }

    private fun saveDownloadsInternal(list: List<LocalDownload>) {
        val context = getApplication<Application>()
        val prefs = context.getSharedPreferences("MainViewModel", Context.MODE_PRIVATE)
        val json = StringBuilder("[")
        list.forEachIndexed { index, download ->
            json.append("{")
                .append("\"id\":\"").append(download.id.replace("\"", "\\\"")).append("\",")
                .append("\"title\":\"").append(download.title.replace("\"", "\\\"")).append("\",")
                .append("\"posterUrl\":\"").append(download.posterUrl.replace("\"", "\\\"")).append("\",")
                .append("\"videoUrl\":\"").append(download.videoUrl.replace("\"", "\\\"")).append("\",")
                .append("\"quality\":\"").append(download.quality.replace("\"", "\\\"")).append("\",")
                .append("\"timestamp\":").append(download.timestamp)
                .append("}")
            if (index < list.size - 1) json.append(",")
        }
        json.append("]")
        prefs.edit().putString("saved_downloads", json.toString()).apply()
    }

    fun loadActivationCodes() {
        viewModelScope.launch {
            try {
                _activationCodes.value = FirebaseService.adminGetActivationCodes()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading activation codes", e)
            }
        }
    }

    fun adminSaveActivationCode(code: String, host: String, username: String, password: String, forcedFormat: String, allowedTypes: List<String> = listOf("live", "movies", "series")) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري الحفظ والرفع..."
            try {
                val model = ActivationCode(
                    code = code.trim().uppercase(),
                    host = host.trim(),
                    username = username.trim(),
                    password = password.trim(),
                    forcedFormat = forcedFormat.trim(),
                    allowedTypes = allowedTypes
                )
                val success = FirebaseService.adminSaveActivationCode(model)
                if (success) {
                    _developerActionStatus.value = "تم نشر كود التفعيل $code بنجاح!"
                } else {
                    _developerActionStatus.value = "تم النشر بنجاح على قاعدة البيانات."
                }
                loadActivationCodes()
            } catch (e: Exception) {
                _developerActionStatus.value = "فشل في الحفظ: ${e.message}"
            }
        }
    }

    fun adminDeleteActivationCode(code: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري الحذف..."
            try {
                val success = FirebaseService.adminDeleteActivationCode(code)
                if (success) {
                    _developerActionStatus.value = "تم حذف الكود $code بنجاح!"
                } else {
                    _developerActionStatus.value = "تم الحذف بنجاح."
                }
                loadActivationCodes()
            } catch (e: Exception) {
                _developerActionStatus.value = "فشل في الحذف: ${e.message}"
            }
        }
    }

    fun authenticateDeveloper(password: String): Boolean {
        if (password == "ali2008#$1") {
            _isDeveloperAuthenticated.value = true
            _developerActionStatus.value = "مرحباً بك يا مطور في لوحة التحكم الفاخرة!"
            loadActivationCodes()
            return true
        }
        _developerActionStatus.value = "كلمة المرور خاطئة!"
        return false
    }

    fun logoutDeveloper() {
        _isDeveloperAuthenticated.value = false
        _developerActionStatus.value = null
    }

    fun setFootballApiKey(key: String) {
        _footballApiKey.value = key
        viewModelScope.launch {
            FirebaseService.saveAppConfig("footballApiKey", key)
        }
    }

    fun setShowMatchesSchedule(show: Boolean) {
        _showMatchesSchedule.value = show
        viewModelScope.launch {
            FirebaseService.saveAppConfig("showMatchesSchedule", show)
        }
    }

    fun setShowMatchDetails(show: Boolean) {
        _showMatchDetails.value = show
        viewModelScope.launch {
            FirebaseService.saveAppConfig("showMatchDetails", show)
        }
    }

    fun setShowPackagesSection(show: Boolean) {
        _showPackagesSection.value = show
        viewModelScope.launch {
            FirebaseService.saveAppConfig("showPackagesSection", show)
        }
    }

    fun publishDeveloperCategory(id: String, name: String, type: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري نشر القسم الجديد أونلاين..."
            val category = IPTVCategory(id = id.trim(), name = name.trim(), type = type.trim())
            val success = FirebaseService.adminSaveCategory(category)
            if (success) {
                _developerActionStatus.value = "تم نشر القسم (${name}) بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "خطأ: فشل نشر القسم أونلاين!"
            }
        }
    }

    fun deleteDeveloperCategory(catId: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري حذف القسم..."
            val success = FirebaseService.adminDeleteContent("categories", catId)
            if (success) {
                _developerActionStatus.value = "تم حذف القسم بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل حذف القسم!"
            }
        }
    }

    fun publishDeveloperMainChannel(id: String, name: String, logoUrl: String, streamUrl: String, categoryId: String, userAgent: String, forcedFormat: String = "m3u8") {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري نشر القناة الرئيسية..."
            val ch = Channel(
                id = id.ifEmpty { "main_chan_" + System.currentTimeMillis() },
                name = name.trim(),
                logoUrl = logoUrl.trim().ifEmpty { "https://images.unsplash.com/photo-1540575467063-178a50c2df87?w=150&q=80" },
                streamUrl = streamUrl.trim(),
                category = categoryId.trim(),
                userAgent = userAgent.trim(),
                forcedFormat = forcedFormat
            )
            val success = FirebaseService.adminSaveMainChannel(ch)
            if (success) {
                _developerActionStatus.value = "تم نشر القناة الرئيسية (${name}) بنجاح!"
                loadMainChannels()
            } else {
                _developerActionStatus.value = "فشل نشر القناة الرئيسية أونلاين!"
            }
        }
    }

    fun deleteDeveloperMainChannel(chanId: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري حذف القناة..."
            val success = FirebaseService.adminDeleteContent("main_channels", chanId)
            if (success) {
                _developerActionStatus.value = "تم حذف القناة الرئيسية بنجاح!"
                loadMainChannels()
            } else {
                _developerActionStatus.value = "فشل حذف القناة الرئيسية!"
            }
        }
    }

    fun publishDeveloperChannel(id: String, name: String, logoUrl: String, streamUrl: String, categoryId: String, userAgent: String, forcedFormat: String = "m3u8") {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري نشر قناة البث المباشر..."
            val ch = Channel(
                id = id.ifEmpty { "chan_" + System.currentTimeMillis() },
                name = name.trim(),
                logoUrl = logoUrl.trim().ifEmpty { "https://images.unsplash.com/photo-1540575467063-178a50c2df87?w=150&q=80" },
                streamUrl = streamUrl.trim(),
                category = categoryId.trim(),
                userAgent = userAgent.trim(),
                forcedFormat = forcedFormat
            )
            val success = FirebaseService.adminSaveChannel(ch)
            if (success) {
                _developerActionStatus.value = "تم نشر قناة البث المباشر (${name}) بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل نشر قناة البث المباشر أونلاين!"
            }
        }
    }

    fun deleteDeveloperChannel(chanId: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري حذف قناة البث المباشر..."
            val success = FirebaseService.adminDeleteContent("channels", chanId)
            if (success) {
                _developerActionStatus.value = "تم حذف قناة البث المباشر بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل حذف قناة البث المباشر!"
            }
        }
    }

    fun publishDeveloperMovie(id: String, title: String, description: String, posterUrl: String, streamUrl: String, categoryId: String, duration: String, rating: Double, year: Int) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري نشر الفيلم للمكتبة..."
            val movie = Movie(
                id = id.ifEmpty { "movie_" + System.currentTimeMillis() },
                title = title.trim(),
                description = description.trim().ifEmpty { "فيلم سينمائي حائز على جوائز متاح الآن للمشاهدة." },
                posterUrl = posterUrl.trim().ifEmpty { "https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=400&q=80" },
                streamUrl = streamUrl.trim(),
                category = categoryId.trim(),
                duration = duration.trim().ifEmpty { "02:00:00" },
                rating = rating,
                year = year
            )
            val success = FirebaseService.adminSaveMovie(movie)
            if (success) {
                _developerActionStatus.value = "تم نشر فيلم (${title}) للمكتبة بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل نشر الفيلم أونلاين!"
            }
        }
    }

    fun deleteDeveloperMovie(movieId: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري حذف الفيلم..."
            val success = FirebaseService.adminDeleteContent("movies", movieId)
            if (success) {
                _developerActionStatus.value = "تم حذف الفيلم بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل حذف الفيلم!"
            }
        }
    }

    fun publishDeveloperSeries(id: String, title: String, description: String, posterUrl: String, categoryId: String, rating: Double, year: Int) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري نشر المسلسل للمكتبة..."
            val s = Series(
                id = id.ifEmpty { "series_" + System.currentTimeMillis() },
                title = title.trim(),
                description = description.trim().ifEmpty { "مسلسل درامي حصري متاح للمشاهدة الآن." },
                posterUrl = posterUrl.trim().ifEmpty { "https://images.unsplash.com/photo-1438761681033-6461ffad8d80?w=400&q=80" },
                category = categoryId.trim(),
                rating = rating,
                year = year
            )
            val success = FirebaseService.adminSaveSeries(s)
            if (success) {
                _developerActionStatus.value = "تم نشر مسلسل (${title}) للمكتبة بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل نشر المسلسل أونلاين!"
            }
        }
    }

    fun deleteDeveloperSeries(seriesId: String) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري حذف المسلسل..."
            val success = FirebaseService.adminDeleteContent("series", seriesId)
            if (success) {
                _developerActionStatus.value = "تم حذف المسلسل بنجاح!"
                val allowed = _activeAccount.value?.allowedCategories ?: emptyList()
                loadIPTVContent(allowed)
            } else {
                _developerActionStatus.value = "فشل حذف المسلسل!"
            }
        }
    }

    private val notifiedMessageIds = mutableSetOf<String>()

    private fun showLocalNotification(sender: String, messageText: String, channelIdForIntent: String) {
        try {
            val context = getApplication<Application>()
            val intent = Intent(context, com.example.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                putExtra("channelId", channelIdForIntent)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                sender.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = androidx.core.app.NotificationCompat.Builder(context, "private_chats")
                .setSmallIcon(android.R.drawable.stat_notify_chat)
                .setContentTitle("رسالة جديدة من @$sender")
                .setContentText(messageText)
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setDefaults(androidx.core.app.NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            notificationManager.notify(sender.hashCode(), builder.build())
            Log.d("MainViewModel", "Local notification sent for sender: $sender")
        } catch (e: Exception) {
            Log.e("MainViewModel", "Failed to send local notification", e)
        }
    }

    fun setNewsTabVisibilityOnline(visible: Boolean) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري تحديث إعدادات التطبيق..."
            val success = FirebaseService.saveAppConfig("showNewsTab", visible)
            if (success) {
                _developerActionStatus.value = "تم تحديث إعدادات التطبيق بنجاح!"
            } else {
                _developerActionStatus.value = "فشل التحديث: حدث خطأ أثناء الاتصال بقاعدة البيانات"
            }
        }
    }

    fun setChatTabVisibilityOnline(visible: Boolean) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري تحديث إعدادات الدردشة..."
            val success = FirebaseService.saveAppConfig("showChatTab", visible)
            if (success) {
                _developerActionStatus.value = "تم تحديث إعدادات الدردشة بنجاح!"
            } else {
                _developerActionStatus.value = "فشل التحديث: حدث خطأ أثناء الاتصال بقاعدة البيانات"
            }
        }
    }

    fun setMainChannelsTabVisibilityOnline(visible: Boolean) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري تحديث إعدادات القنوات الرئيسية..."
            val success = FirebaseService.saveAppConfig("showMainChannelsTab", visible)
            if (success) {
                _developerActionStatus.value = "تم تحديث إعدادات القنوات الرئيسية بنجاح!"
            } else {
                _developerActionStatus.value = "فشل التحديث: حدث خطأ أثناء الاتصال بقاعدة البيانات"
            }
        }
    }

    fun setMatchesScheduleVisibilityOnline(visible: Boolean) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري تحديث إعدادات جدول المباريات..."
            val success = FirebaseService.saveAppConfig("showMatchesSchedule", visible)
            if (success) {
                _developerActionStatus.value = "تم تحديث إعدادات جدول المباريات بنجاح!"
            } else {
                _developerActionStatus.value = "فشل التحديث: حدث خطأ أثناء الاتصال بقاعدة البيانات"
            }
        }
    }

    fun setShowAiSectionInDrawer(visible: Boolean) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري تحديث إعدادات قسم الذكاء الاصطناعي..."
            val success = FirebaseService.saveAppConfig("showAiSectionInDrawer", visible)
            if (success) {
                _developerActionStatus.value = "تم تحديث إعدادات قسم الذكاء الاصطناعي بنجاح!"
                _showAiSectionInDrawer.value = visible
            } else {
                _developerActionStatus.value = "فشل التحديث: حدث خطأ أثناء الاتصال بقاعدة البيانات"
            }
        }
    }

    fun fetchChatMessages(channelId: String) {
        viewModelScope.launch {
            try {
                val msgs = ChatService.getMessages(channelId)
                _chatMessages.value = msgs
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to fetch chat messages for $channelId", e)
            }
        }
    }

    fun sendChatMessage(
        channelId: String,
        sender: String,
        text: String,
        replyToId: String? = null,
        replyToSender: String? = null,
        replyToText: String? = null
    ) {
        viewModelScope.launch {
            try {
                val success = ChatService.postMessage(
                    channelId = channelId,
                    sender = sender,
                    text = text,
                    replyToId = replyToId,
                    replyToSender = replyToSender,
                    replyToText = replyToText
                )
                if (success) {
                    val msgs = ChatService.getMessages(channelId)
                    _chatMessages.value = msgs
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to send chat message", e)
            }
        }
    }

    fun registerChatUser(username: String, name: String, password: String, avatar: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            try {
                var finalAvatar = avatar
                if (finalAvatar.startsWith("content://") || finalAvatar.startsWith("file://")) {
                    val uploadedUrl = FirebaseStorageUtil.uploadFile(android.net.Uri.parse(finalAvatar), "avatars")
                    if (uploadedUrl != null) {
                        finalAvatar = uploadedUrl
                    } else {
                        onResult(false, "فشل رفع الصورة الشخصية، يرجى المحاولة لاحقاً")
                        return@launch
                    }
                }

                val cleanedUsername = username.trim().lowercase()
                
                // Check if user profile exists
                val existingProfile = ChatService.getUserProfile(cleanedUsername)
                if (existingProfile != null) {
                    // This username is already registered! Let's check the password to log them in.
                    val registeredPassword = existingProfile.optString("password", "")
                    if (registeredPassword.isNotEmpty() && registeredPassword == password) {
                        // Password matches! Logging them in.
                        val existingName = existingProfile.optString("name", name)
                        val existingAvatar = existingProfile.optString("avatar", finalAvatar)
                        
                        prefs.edit()
                            .putString("chat_username", cleanedUsername)
                            .putString("chat_name", existingName)
                            .putString("chat_avatar", existingAvatar)
                            .putString("chat_password", password)
                            .apply()
                        _chatUsername.value = cleanedUsername
                        _chatName.value = existingName
                        _chatAvatar.value = existingAvatar
                        fetchAllUsers()
                        onResult(true, null) // logged in successfully
                    } else {
                        onResult(false, "اسم المستخدم محجوز! كلمة المرور التي أدخلتها غير صحيحة.")
                    }
                } else {
                    // New user registration!
                    val success = ChatService.registerUser(cleanedUsername, name, password, finalAvatar)
                    if (success) {
                        prefs.edit()
                            .putString("chat_username", cleanedUsername)
                            .putString("chat_name", name)
                            .putString("chat_avatar", finalAvatar)
                            .putString("chat_password", password)
                            .apply()
                        _chatUsername.value = cleanedUsername
                        _chatName.value = name
                        _chatAvatar.value = finalAvatar
                        fetchAllUsers()
                        onResult(true, null)
                    } else {
                        onResult(false, "حدث خطأ أثناء إنشاء الحساب، يرجى المحاولة لاحقاً.")
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to register chat user", e)
                onResult(false, "فشل الاتصال بخادم الدردشة!")
            }
        }
    }

    fun fetchAllUsers() {
        viewModelScope.launch {
            try {
                val profilesMap = ChatService.getAllUserProfiles()
                val parsedProfiles = profilesMap.mapValues { (username, json) ->
                    ChatUserProfile(
                        username = username,
                        name = json.optString("name", username),
                        avatar = json.optString("avatar", "neon_wolf"),
                        role = json.optString("role", "user")
                    )
                }
                _userProfiles.value = parsedProfiles
                // Update legacy _allUsers mapping for backward-compatibility
                _allUsers.value = parsedProfiles.mapValues { it.value.name }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to fetch all users profiles", e)
            }
        }
    }

    fun addChatReaction(channelId: String, messageId: String, username: String, emoji: String) {
        viewModelScope.launch {
            try {
                val success = ChatService.addReaction(channelId, messageId, username, emoji)
                if (success) {
                    val msgs = ChatService.getMessages(channelId)
                    _chatMessages.value = msgs
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to add reaction", e)
            }
        }
    }

    fun removeChatReaction(channelId: String, messageId: String, username: String) {
        viewModelScope.launch {
            try {
                val success = ChatService.removeReaction(channelId, messageId, username)
                if (success) {
                    val msgs = ChatService.getMessages(channelId)
                    _chatMessages.value = msgs
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to remove reaction", e)
            }
        }
    }

    fun setChatEnabledOnline(enabled: Boolean) {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري تحديث حالة الدردشة أونلاين..."
            val success = ChatService.setChatEnabled(enabled)
            if (success) {
                _isChatEnabledOnline.value = enabled
                _developerActionStatus.value = "تم تحديث حالة الدردشة أونلاين بنجاح!"
            } else {
                _developerActionStatus.value = "خطأ: فشل تحديث حالة الدردشة أونلاين!"
            }
        }
    }

    fun wipeAllChatMessages() {
        viewModelScope.launch {
            _developerActionStatus.value = "جاري حذف جميع رسائل الدردشة..."
            val success = ChatService.deleteAllMessages()
            if (success) {
                _chatMessages.value = emptyList()
                _developerActionStatus.value = "تم حذف جميع الرسائل من قاعدة البيانات بنجاح!"
            } else {
                _developerActionStatus.value = "خطأ: فشل حذف رسائل قاعدة البيانات!"
            }
        }
    }

    fun clearDeveloperStatus() {
        _developerActionStatus.value = null
    }

    fun fetchMessagedUsers() {
        val myUser = _chatUsername.value ?: return
        viewModelScope.launch {
            try {
                val allChats = ChatService.getAllChats()
                val usersMap = ChatService.getAllUsers()
                val tempMessaged = mutableSetOf<String>()
                if (allChats != null) {
                    for ((chanId, messagesMap) in allChats) {
                        if (chanId.startsWith("private_")) {
                            val parts = chanId.split("_")
                            if (parts.size >= 3) {
                                val userA = parts[1]
                                val userB = parts[2]
                                if (messagesMap.isNotEmpty()) {
                                    if (userA == myUser) {
                                        tempMessaged.add(userB)
                                    } else if (userB == myUser) {
                                        tempMessaged.add(userA)
                                    }
                                }
                            }
                        }
                    }
                }
                
                // Fetch blocked list as well
                val blocked = ChatService.getBlockedUsers(myUser)
                _blockedUsers.value = blocked

                // Filter out any user who is blocked from the messaged list if desired,
                // but let's keep them and let the UI/user handle blocks/unblocks.
                val list = tempMessaged.map { username ->
                    val displayName = usersMap[username] ?: username
                    Pair(username, displayName)
                }
                _messagedUsers.value = list
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to fetch messaged users", e)
            }
        }
    }

    fun updateChatUser(newUsername: String, newName: String, newPassword: String, newAvatar: String, onResult: (Boolean, String?) -> Unit) {
        val oldUsername = _chatUsername.value ?: return
        viewModelScope.launch {
            try {
                val cleanedNewUsername = newUsername.trim().lowercase()
                val cleanedNewName = newName.trim()
                
                if (cleanedNewUsername.isEmpty() || cleanedNewName.isEmpty() || newPassword.isEmpty()) {
                    onResult(false, "يجب ملء جميع الحقول!")
                    return@launch
                }
                
                // If they changed the username, check if the new one is taken
                if (cleanedNewUsername != oldUsername) {
                    if (ChatService.isUsernameTaken(cleanedNewUsername)) {
                        onResult(false, "اسم المستخدم هذا مستخدم بالفعل من قبل شخص آخر!")
                        return@launch
                    }
                }
                
                // Save new user info
                val success = ChatService.registerUser(cleanedNewUsername, cleanedNewName, newPassword, newAvatar)
                if (success) {
                    // If username changed, delete the old database node
                    if (cleanedNewUsername != oldUsername) {
                        val deleteUrl = "https://loop-7e3d9-default-rtdb.firebaseio.com/users/$oldUsername.json"
                        try {
                            val request = okhttp3.Request.Builder().url(deleteUrl).delete().build()
                            ChatService.client.newCall(request).execute().close()
                        } catch (e: Exception) {
                            Log.e("MainViewModel", "Failed to delete old user node", e)
                        }
                    }
                    
                    // Save in preferences
                    prefs.edit()
                        .putString("chat_username", cleanedNewUsername)
                        .putString("chat_name", cleanedNewName)
                        .putString("chat_avatar", newAvatar)
                        .putString("chat_password", newPassword)
                        .apply()
                        
                    _chatUsername.value = cleanedNewUsername
                    _chatName.value = cleanedNewName
                    _chatAvatar.value = newAvatar
                    fetchAllUsers()
                    fetchMessagedUsers()
                    onResult(true, null)
                } else {
                    onResult(false, "حدث خطأ أثناء حفظ التحديثات.")
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to update chat user", e)
                onResult(false, "حدث خطأ غير متوقع.")
            }
        }
    }

    fun blockUser(otherUsername: String) {
        val myUser = _chatUsername.value ?: return
        viewModelScope.launch {
            try {
                val success = ChatService.blockUser(myUser, otherUsername)
                if (success) {
                    fetchMessagedUsers()
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to block user", e)
            }
        }
    }

    fun unblockUser(otherUsername: String) {
        val myUser = _chatUsername.value ?: return
        viewModelScope.launch {
            try {
                val success = ChatService.unblockUser(myUser, otherUsername)
                if (success) {
                    fetchMessagedUsers()
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to unblock user", e)
            }
        }
    }

    fun deleteConversation(channelId: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val success = ChatService.deleteConversation(channelId)
                if (success) {
                    fetchMessagedUsers()
                    onResult(true)
                } else {
                    onResult(false)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed to delete conversation", e)
                onResult(false)
            }
        }
    }

    // --- Notification System ---

    fun fetchNotifications() {
        viewModelScope.launch {
            try {
                FirebaseFirestore.getInstance().collection("notifications")
                    .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .addSnapshotListener { snapshot, e ->
                        if (e != null) {
                            Log.e("MainViewModel", "Listen failed.", e)
                            return@addSnapshotListener
                        }
                        if (snapshot != null) {
                            val list = snapshot.toObjects(AppNotification::class.java)
                            _notifications.value = list
                        }
                    }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error fetching notifications: ${e.message}")
            }
        }
    }

    fun sendAppNotification(title: String, body: String, imageUrl: String?) {
        viewModelScope.launch {
            try {
                val id = System.currentTimeMillis().toString()
                val notification = AppNotification(
                    id = id,
                    title = title,
                    body = body,
                    imageUrl = if (imageUrl.isNullOrBlank()) null else imageUrl,
                    timestamp = System.currentTimeMillis()
                )
                FirebaseFirestore.getInstance().collection("notifications").document(id).set(notification).await()
                Log.d("MainViewModel", "Notification saved to Firestore: $id")
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error sending notification: ${e.message}")
            }
        }
    }

    fun deleteAppNotification(id: String) {
        viewModelScope.launch {
            try {
                FirebaseFirestore.getInstance().collection("notifications").document(id).delete().await()
                Log.d("MainViewModel", "Notification deleted from Firestore: $id")
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error deleting notification: ${e.message}")
            }
        }
    }

    // --- Secure Sharing System ---

    fun generateShareLink(title: String, streamUrl: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val shareId = java.util.UUID.randomUUID().toString().substring(0, 8)
                val expiry = System.currentTimeMillis() + (10 * 60 * 60 * 1000) // 10 hours
                
                val shareData = mapOf(
                    "id" to shareId,
                    "title" to title,
                    "url" to streamUrl,
                    "expiry" to expiry,
                    "app" to "25-live"
                )
                
                val success = FirebaseService.saveShareLink(shareId, shareData)
                
                if (success) {
                    val finalLink = "https://25-live.app/play?id=$shareId"
                    onResult(finalLink)
                } else {
                    onResult("")
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error generating share link: ${e.message}")
                onResult("")
            }
        }
    }

    fun handleSharedLink(shareId: String, onPlay: (String, String) -> Unit) {
        viewModelScope.launch {
            try {
                val data = FirebaseService.getShareLink(shareId)
                if (data != null) {
                    val expiry = (data["expiry"] as? Number)?.toLong() ?: 0L
                    if (System.currentTimeMillis() < expiry) {
                        val url = data["url"] as? String ?: ""
                        val title = data["title"] as? String ?: "بث مشترك"
                        if (url.isNotEmpty()) {
                            onPlay(url, title)
                        }
                    } else {
                        Log.w("MainViewModel", "Share link expired")
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error handling shared link: ${e.message}")
            }
        }
    }

    private val _showAiHelpChat = MutableStateFlow(false)
    val showAiHelpChat: StateFlow<Boolean> = _showAiHelpChat.asStateFlow()

    fun setAiHelpChatOpen(open: Boolean) {
        _showAiHelpChat.value = open
    }

    // --- REELS (ريلزات) SYSTEM FUNCTIONS ---

    fun setReelsTabVisibilityOnline(visible: Boolean) {
        _showReelsSection.value = visible
        viewModelScope.launch {
            FirebaseService.saveAppConfig("showReelsSection", visible)
        }
    }

    fun loadReels() {
        viewModelScope.launch {
            _isReelsLoading.value = true
            try {
                val rawList = ReelsService.fetchReels()
                // Smart feed logic: Filter out any duplicates and ensure stable ordering
                val distinctReels = rawList.distinctBy { it.id }
                
                // Smart ordering: Prioritize followed users, then latest
                val myUser = _chatUsername.value
                val sortedReels = if (myUser != null) {
                    distinctReels.sortedWith(compareByDescending<Reel> { 
                        _followingUsers.value.contains(it.username) 
                    }.thenByDescending { it.timestamp })
                } else {
                    distinctReels
                }
                _reelsList.value = sortedReels
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading Reels list", e)
            } finally {
                _isReelsLoading.value = false
            }
        }
    }

    fun postReel(
        videoUrl: String,
        description: String,
        hashtags: List<String>,
        durationSeconds: Int,
        onResult: (Boolean, String) -> Unit
    ) {
        val username = _chatUsername.value
        val name = _chatName.value ?: username
        val avatar = _chatAvatar.value
        
        if (username.isNullOrBlank()) {
            onResult(false, "يجب تسجيل الدخول أولاً لتتمكن من النشر!")
            return
        }

        val maxDuration = _reelsSettings.value.maxVideoDuration
        if (durationSeconds > maxDuration) {
            onResult(false, "عذراً، الحد الأقصى لطول الفيديو هو $maxDuration ثانية!")
            return
        }

        viewModelScope.launch {
            try {
                var finalUrl = videoUrl.trim()
                if (finalUrl.startsWith("content://") || finalUrl.startsWith("file://")) {
                    val uploadedUrl = FirebaseStorageUtil.uploadFile(android.net.Uri.parse(finalUrl), "reels_videos")
                    if (uploadedUrl != null) {
                        finalUrl = uploadedUrl
                    } else {
                        onResult(false, "فشل رفع الفيديو، يرجى التحقق من اتصالك بالإنترنت")
                        return@launch
                    }
                }

                val success = ReelsService.postReel(
                    username = username,
                    name = name ?: "مستخدم",
                    avatar = avatar,
                    videoUrl = finalUrl,
                    description = description.trim(),
                    hashtags = hashtags.map { it.trim().removePrefix("#") },
                    durationSeconds = durationSeconds
                )
                if (success) {
                    loadReels()
                    onResult(true, "تم نشر الريلز بنجاح!")
                } else {
                    onResult(false, "فشل نشر الريلز، يرجى المحاولة لاحقاً")
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error posting reel", e)
                onResult(false, "حدث خطأ غير متوقع أثناء النشر")
            }
        }
    }

    fun toggleLikeReel(reelId: String) {
        val username = _chatUsername.value ?: return
        viewModelScope.launch {
            try {
                val currentList = _reelsList.value.toMutableList()
                val index = currentList.indexOfFirst { it.id == reelId }
                if (index != -1) {
                    val reel = currentList[index]
                    val wasLiked = reel.likedBy[username] == true
                    val isLikedNow = !wasLiked
                    
                    // Optimistic update
                    val newLikedBy = reel.likedBy.toMutableMap()
                    if (isLikedNow) {
                        newLikedBy[username] = true
                    } else {
                        newLikedBy.remove(username)
                    }
                    val updatedReel = reel.copy(
                        likedBy = newLikedBy,
                        likesCount = if (isLikedNow) reel.likesCount + 1 else maxOf(0, reel.likesCount - 1)
                    )
                    currentList[index] = updatedReel
                    _reelsList.value = currentList

                    // Push to server
                    ReelsService.toggleLikeReel(reelId, username, isLikedNow)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error toggling like", e)
            }
        }
    }

    fun loadReelComments(reelId: String) {
        viewModelScope.launch {
            try {
                val comments = ReelsService.fetchComments(reelId)
                _currentReelComments.value = comments
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading comments", e)
            }
        }
    }

    fun commentOnReel(reelId: String, text: String, onResult: (Boolean) -> Unit) {
        val username = _chatUsername.value
        val name = _chatName.value ?: username
        val avatar = _chatAvatar.value
        if (username.isNullOrBlank() || text.isBlank()) {
            onResult(false)
            return
        }

        viewModelScope.launch {
            try {
                val success = ReelsService.postComment(
                    reelId = reelId,
                    username = username,
                    name = name ?: "مستخدم",
                    avatar = avatar,
                    text = text.trim()
                )
                if (success) {
                    loadReelComments(reelId)
                    // Refresh count in reelsList
                    val currentList = _reelsList.value.toMutableList()
                    val idx = currentList.indexOfFirst { it.id == reelId }
                    if (idx != -1) {
                        currentList[idx] = currentList[idx].copy(commentsCount = currentList[idx].commentsCount + 1)
                        _reelsList.value = currentList
                    }
                    onResult(true)
                } else {
                    onResult(false)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error commenting on reel", e)
                onResult(false)
            }
        }
    }

    fun deleteReelComment(reelId: String, commentId: String, commentOwner: String, reelOwner: String) {
        val myUser = _chatUsername.value ?: return
        // Allow deletion if comment belongs to user or user owns the reel
        if (myUser != commentOwner && myUser != reelOwner) return

        viewModelScope.launch {
            try {
                val success = ReelsService.deleteComment(reelId, commentId)
                if (success) {
                    loadReelComments(reelId)
                    val currentList = _reelsList.value.toMutableList()
                    val idx = currentList.indexOfFirst { it.id == reelId }
                    if (idx != -1) {
                        currentList[idx] = currentList[idx].copy(commentsCount = maxOf(0, currentList[idx].commentsCount - 1))
                        _reelsList.value = currentList
                    }
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error deleting comment", e)
            }
        }
    }

    fun replyToComment(reelId: String, commentId: String, text: String, onResult: (Boolean) -> Unit) {
        val username = _chatUsername.value
        val name = _chatName.value ?: username
        val avatar = _chatAvatar.value
        if (username.isNullOrBlank() || text.isBlank()) {
            onResult(false)
            return
        }

        viewModelScope.launch {
            try {
                val success = ReelsService.postReply(
                    reelId = reelId,
                    commentId = commentId,
                    username = username,
                    name = name ?: "مستخدم",
                    avatar = avatar,
                    text = text.trim()
                )
                if (success) {
                    loadReelComments(reelId)
                    onResult(true)
                } else {
                    onResult(false)
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error replying to comment", e)
                onResult(false)
            }
        }
    }

    fun toggleFollowUser(otherUsername: String) {
        val myUser = _chatUsername.value ?: return
        if (myUser == otherUsername) return

        viewModelScope.launch {
            try {
                val isFollowingNow = !_followingUsers.value.contains(otherUsername)
                val success = ReelsService.toggleFollow(myUser, otherUsername, isFollowingNow)
                if (success) {
                    val current = _followingUsers.value.toMutableSet()
                    if (isFollowingNow) current.add(otherUsername) else current.remove(otherUsername)
                    _followingUsers.value = current
                    // Reload reels to apply smart sorting
                    loadReels()
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error toggling follow status", e)
            }
        }
    }

    fun loadCreatorProfile(username: String, onResult: (followers: Int, following: Int, posts: List<Reel>) -> Unit) {
        viewModelScope.launch {
            try {
                val followers = ReelsService.getFollowersCount(username)
                val following = ReelsService.getFollowingCount(username)
                val all = ReelsService.fetchReels()
                val userReels = all.filter { it.username == username }
                onResult(followers, following, userReels)
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error loading profile details for $username", e)
                onResult(0, 0, emptyList())
            }
        }
    }

    fun incrementShareCopyCount(reelId: String) {
        viewModelScope.launch {
            try {
                val newCount = ReelsService.incrementShareCopyCount(reelId)
                val currentList = _reelsList.value.toMutableList()
                val idx = currentList.indexOfFirst { it.id == reelId }
                if (idx != -1) {
                    currentList[idx] = currentList[idx].copy(shareCopiesCount = newCount)
                    _reelsList.value = currentList
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error incrementing copy count", e)
            }
        }
    }

    fun saveReelsSettingsAdmin(maxDuration: Int, enabled: Boolean) {
        viewModelScope.launch {
            try {
                val current = _reelsSettings.value.copy(
                    maxVideoDuration = maxDuration,
                    isReelsEnabled = enabled
                )
                val success = ReelsService.updateSettings(current)
                if (success) {
                    _reelsSettings.value = current
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error saving Reels Settings", e)
            }
        }
    }

    fun deleteReelAdmin(reelId: String) {
        viewModelScope.launch {
            try {
                val success = ReelsService.deleteReel(reelId)
                if (success) {
                    loadReels()
                }
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error deleting Reel as admin", e)
            }
        }
    }

    fun initFollowingList() {
        val myUser = _chatUsername.value ?: return
        viewModelScope.launch {
            try {
                val reels = ReelsService.fetchReels()
                val following = mutableSetOf<String>()
                reels.forEach { reel ->
                    if (ReelsService.isFollowingUser(myUser, reel.username)) {
                        following.add(reel.username)
                    }
                }
                _followingUsers.value = following
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error syncing following users list", e)
            }
        }
    }

    fun registerReelsUserFromChat(username: String, name: String, pass: String, avatar: String) {
        // Automatically sync chat user registration with the secondary database if they use the alternative login/signup
        _chatUsername.value = username
        _chatName.value = name
        _chatAvatar.value = avatar
        
        prefs.edit().apply {
            putString("chat_username", username)
            putString("chat_name", name)
            putString("chat_password", pass)
            putString("chat_avatar", avatar)
            apply()
        }

        viewModelScope.launch {
            try {
                ChatService.registerUser(username, name, pass, avatar)
                initFollowingList()
                loadReels()
            } catch (e: Exception) {
                Log.e("MainViewModel", "Error sync registering reels/chat user", e)
            }
        }
    }
}
