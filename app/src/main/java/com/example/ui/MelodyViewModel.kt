package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.audio.AudioRecorderHelper
import com.example.audio.IngestedAudioResult
import com.example.audio.MelodyAudioEngine
import com.example.audio.PlaybackState
import com.example.data.AiLyricsService
import com.example.data.AppRelease
import com.example.data.AudioQualityMode
import com.example.data.AutoLyricsResolver
import com.example.data.AutoSeederBadgeState
import com.example.data.CURRENT_COMMIT_SHA
import com.example.data.DEFAULT_ETHIOPIAN_SEED_SOURCES
import com.example.data.DEFAULT_YOUTUBE_TARGET_COUNT
import com.example.data.DataUiState
import com.example.data.FIRESTORE_SONG_PAGE_SIZE
import com.example.data.GeneratedLyricsResult
import com.example.data.ImportRunStatus
import com.example.data.ImporterPrefs
import com.example.data.LikedTrack
import com.example.data.ListeningHistoryEntry
import com.example.data.LyricsDraft
import com.example.data.MELODY_ADMIN_EMAIL
import com.example.data.MelodyCatalog
import com.example.data.MelodyRepository
import com.example.data.NetworkMonitor
import com.example.data.NetworkStatus
import com.example.data.OpenMusicCatalogService
import com.example.data.PendingUploadPrefill
import com.example.data.Playlist
import com.example.data.Track
import com.example.data.TrackComment
import com.example.data.UserProfile
import com.example.data.YouTubeImportState
import com.example.data.YouTubePlayerState
import com.example.data.YouTubeSong
import com.example.data.buildEvenLrcFromText
import com.example.data.canOwnerDelete
import com.example.data.detectLanguageFromText
import com.example.data.extractTrackYouTubeId
import com.example.data.isYouTubeTrack
import com.example.ui.components.YouTubePlayerCallbacks
import com.example.ui.components.YouTubePlayerController
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "MelodyViewModel"

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Loading(val label: String) : AiTaskState
    data class Success(val result: GeneratedLyricsResult) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

enum class MelodyTab(val route: String) {
    HOME("home"),
    SEARCH("search"),
    LIBRARY("library"),
    STUDIO("studio"),
    ADMIN("admin"),
    PROFILE("profile"),
}

class MelodyViewModel(
    val currentUserId: String,
    private val repository: MelodyRepository,
    private val aiService: AiLyricsService,
    private val audioEngine: MelodyAudioEngine,
    private val recorderHelper: AudioRecorderHelper,
    networkMonitor: NetworkMonitor,
    private val openCatalogService: OpenMusicCatalogService = OpenMusicCatalogService(),
    private val importerPrefs: ImporterPrefs? = null,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MelodyTab.HOME)
    val selectedTab: StateFlow<MelodyTab> = _selectedTab.asStateFlow()

    private val _showNowPlaying = MutableStateFlow(false)
    val showNowPlaying: StateFlow<Boolean> = _showNowPlaying.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val youtubePlayerController = YouTubePlayerController()
    private val _youtubePlayerState = MutableStateFlow(YouTubePlayerState())
    val youtubePlayerState: StateFlow<YouTubePlayerState> = _youtubePlayerState.asStateFlow()
    private val _activeYouTubeTrack = MutableStateFlow<Track?>(null)

    val youtubePlayerCallbacks = object : YouTubePlayerCallbacks {
        override fun onReady() {
            _youtubePlayerState.value = _youtubePlayerState.value.copy(isReady = true, error = null)
        }

        override fun onStateChange(isPlaying: Boolean, isEnded: Boolean, isBuffering: Boolean) {
            if (isPlaying) {
                ytWatchdogJob?.cancel()
            }
            _youtubePlayerState.value = _youtubePlayerState.value.copy(
                isPlaying = isPlaying,
                error = null,
            )
            if (isEnded && _activeYouTubeTrack.value != null) {
                skipNext()
            }
        }

        override fun onTimeUpdate(positionMs: Long, durationMs: Long) {
            if (_activeYouTubeTrack.value == null) return
            if (positionMs > 0L) {
                ytWatchdogJob?.cancel()
            }
            val existing = _youtubePlayerState.value
            val resolvedDur = if (durationMs > 0L) durationMs else existing.durationMs
            _youtubePlayerState.value = existing.copy(
                positionMs = positionMs,
                durationMs = resolvedDur,
            )
        }

        override fun onError(message: String) {
            ytWatchdogJob?.cancel()
            val ytTrack = _activeYouTubeTrack.value
            if (ytTrack != null && ytFallbackTriedIds.add(ytTrack.id)) {
                viewModelScope.launch {
                    val altUrl = runCatching {
                        openCatalogService.findPlayableStreamFor(ytTrack.title, ytTrack.artist)
                    }.getOrNull()
                    if (!altUrl.isNullOrBlank() && _activeYouTubeTrack.value?.id == ytTrack.id) {
                        youtubePlayerController.pause()
                        _activeYouTubeTrack.value = null
                        _youtubePlayerState.value = _youtubePlayerState.value.copy(
                            isPlaying = false,
                            showVideoStage = false,
                            error = null,
                        )
                        val directTrack = ytTrack.copy(
                            streamUrl = altUrl,
                            localAudioPath = altUrl.take(500),
                            sourceName = "Direct Audio",
                        )
                        _enrichedTracks.value = _enrichedTracks.value + (ytTrack.id to directTrack)
                        audioEngine.playTrack(directTrack)
                        _statusBanner.value = "Playing direct audio stream"
                        return@launch
                    }
                    if (_activeYouTubeTrack.value?.id == ytTrack.id) {
                        _youtubePlayerState.value = _youtubePlayerState.value.copy(
                            isPlaying = false,
                            error = "$message Tap Video to play manually.",
                        )
                        _statusBanner.value = message
                    }
                }
                return
            }
            _youtubePlayerState.value = _youtubePlayerState.value.copy(
                isPlaying = false,
                error = "$message Tap Video to play manually.",
            )
            _statusBanner.value = message
        }
    }

    private val ytFallbackTriedIds = mutableSetOf<String>()
    private var ytWatchdogJob: Job? = null

    private fun startYouTubeWatchdog(track: Track) {
        ytWatchdogJob?.cancel()
        ytWatchdogJob = viewModelScope.launch {
            delay(7_000L)
            val active = _activeYouTubeTrack.value
            val ytState = _youtubePlayerState.value
            if (active?.id == track.id && !ytState.isPlaying && ytState.positionMs == 0L && ytState.error == null) {
                val altUrl = runCatching {
                    openCatalogService.findPlayableStreamFor(track.title, track.artist)
                }.getOrNull()
                if (!altUrl.isNullOrBlank() && _activeYouTubeTrack.value?.id == track.id) {
                    youtubePlayerController.pause()
                    _activeYouTubeTrack.value = null
                    _youtubePlayerState.value = _youtubePlayerState.value.copy(
                        isPlaying = false,
                        showVideoStage = false,
                        error = null,
                    )
                    val directTrack = track.copy(
                        streamUrl = altUrl,
                        localAudioPath = altUrl.take(500),
                        sourceName = "Direct Audio",
                    )
                    _enrichedTracks.value = _enrichedTracks.value + (track.id to directTrack)
                    audioEngine.playTrack(directTrack)
                    _statusBanner.value = "Switched to direct audio stream"
                } else if (_activeYouTubeTrack.value?.id == track.id && !_youtubePlayerState.value.isPlaying) {
                    _youtubePlayerState.value = _youtubePlayerState.value.copy(
                        error = "Audio didn't start — tap Video above to play directly.",
                    )
                }
            }
        }
    }

    val playbackState: StateFlow<PlaybackState> = combine(
        audioEngine.state,
        _activeYouTubeTrack,
        _youtubePlayerState,
    ) { nativeState, ytTrack, ytState ->
        if (ytTrack != null) {
            PlaybackState(
                currentTrack = ytTrack,
                isPlaying = ytState.isPlaying,
                positionMs = ytState.positionMs,
                durationMs = ytState.durationMs.takeIf { it > 0L } ?: ytTrack.durationMs,
                qualityMode = nativeState.qualityMode,
                shuffleEnabled = nativeState.shuffleEnabled,
                repeatEnabled = nativeState.repeatEnabled,
                sleepTimerMinutes = nativeState.sleepTimerMinutes,
                dspSummary = "YouTube IFrame Audio Stream",
                error = ytState.error,
            )
        } else {
            nativeState
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), audioEngine.state.value)

    val networkStatus: StateFlow<NetworkStatus> = networkMonitor.observeStatus()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = networkMonitor.currentStatus(),
        )

    private fun unwrapFirestoreError(error: Throwable, fallback: String): String {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        return (fsError ?: error).message ?: fallback
    }

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile()
        .catch { error ->
            Log.e(TAG, unwrapFirestoreError(error, "Failed to load profile"), error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _openCatalogTracks = MutableStateFlow<List<Track>>(emptyList())
    private val _remoteSearchTracks = MutableStateFlow<List<Track>>(emptyList())
    private val _isLoadingCatalog = MutableStateFlow(false)
    val isLoadingCatalog: StateFlow<Boolean> = _isLoadingCatalog.asStateFlow()

    // Paginated Firestore `songs` collection (20 per page for Spark plan efficiency)
    private val _youtubeSongs = MutableStateFlow<List<YouTubeSong>>(emptyList())
    val youtubeSongs: StateFlow<List<YouTubeSong>> = _youtubeSongs.asStateFlow()

    private val _selectedSongCategory = MutableStateFlow("All")
    val selectedSongCategory: StateFlow<String> = _selectedSongCategory.asStateFlow()

    private val _isLoadingSongsPage = MutableStateFlow(false)
    val isLoadingSongsPage: StateFlow<Boolean> = _isLoadingSongsPage.asStateFlow()

    private val _hasMoreSongs = MutableStateFlow(true)
    val hasMoreSongs: StateFlow<Boolean> = _hasMoreSongs.asStateFlow()

    private var songsLastCursor: DocumentSnapshot? = null

    // Built-in YouTube -> Firestore Admin Importer state
    private val youtubeImporter by lazy { repository.createYouTubeImporter() }
    private var importJob: Job? = null

    private val _youtubeApiKey = MutableStateFlow("")
    val youtubeApiKey: StateFlow<String> = _youtubeApiKey.asStateFlow()

    private val _extraChannelsRaw = MutableStateFlow("")
    val extraChannelsRaw: StateFlow<String> = _extraChannelsRaw.asStateFlow()

    private val _importState = MutableStateFlow(YouTubeImportState())
    val importState: StateFlow<YouTubeImportState> = _importState.asStateFlow()

    val publicTracksState: StateFlow<DataUiState<List<Track>>> = combine(
        repository.observePublicTracks(),
        _youtubeSongs,
        _openCatalogTracks,
    ) { remote, ytSongs, openTracks ->
        val ytTracks = ytSongs.map { it.toTrack() }
        val merged = (ytTracks + remote + openTracks + MelodyCatalog.sampleTracks).distinctBy { it.id }
        DataUiState.Success(merged) as DataUiState<List<Track>>
    }
        .catch { error ->
            Log.e(TAG, unwrapFirestoreError(error, "Failed to load catalog"), error)
            val ytTracks = _youtubeSongs.value.map { it.toTrack() }
            val fallback = (ytTracks + _openCatalogTracks.value + MelodyCatalog.sampleTracks).distinctBy { it.id }
            emit(DataUiState.Success(fallback))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            DataUiState.Success(MelodyCatalog.sampleTracks),
        )

    val myUploadsState: StateFlow<DataUiState<List<Track>>> = repository.observeMyUploads()
        .map<List<Track>, DataUiState<List<Track>>> { DataUiState.Success(it) }
        .catch { error ->
            emit(DataUiState.Error(unwrapFirestoreError(error, "Failed to load uploads")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val likedTracks: StateFlow<List<LikedTrack>> = repository.observeLikedTracks()
        .catch { error ->
            unwrapFirestoreError(error, "Failed to load likes")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val playlists: StateFlow<List<Playlist>> = repository.observePlaylists()
        .catch { error ->
            unwrapFirestoreError(error, "Failed to load playlists")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val lyricsDrafts: StateFlow<List<LyricsDraft>> = repository.observeLyricsDrafts()
        .catch { error ->
            unwrapFirestoreError(error, "Failed to load drafts")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val listeningHistory: StateFlow<List<ListeningHistoryEntry>> = repository.observeListeningHistory()
        .catch { error ->
            unwrapFirestoreError(error, "Failed to load history")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appReleases: StateFlow<List<AppRelease>> = repository.observeAppReleases()
        .map { list -> if (list.isEmpty()) listOf(MelodyCatalog.baselineRelease) else list }
        .catch { error ->
            unwrapFirestoreError(error, "Failed to check updates")
            emit(listOf(MelodyCatalog.baselineRelease))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            listOf(MelodyCatalog.baselineRelease),
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    val searchResults: StateFlow<List<Track>> = combine(
        publicTracksState,
        myUploadsState,
        _remoteSearchTracks,
        _searchQuery,
        _selectedGenre,
    ) { pubState, myState, remoteHits, query, genre ->
        val remoteIds = remoteHits.mapTo(HashSet()) { it.id }
        val all = buildList {
            addAll(remoteHits)
            if (pubState is DataUiState.Success) addAll(pubState.data)
            if (myState is DataUiState.Success) addAll(myState.data)
        }.distinctBy { it.id }

        val q = query.trim().lowercase()
        all.filter { track ->
            val genreOk = when {
                genre == null -> true
                genre.equals("Amharic", ignoreCase = true) ->
                    track.language.equals("Amharic", ignoreCase = true) ||
                        track.genre.equals("Amharic", ignoreCase = true) ||
                        track.sourceName.orEmpty().contains("Amharic", ignoreCase = true) ||
                        track.sourceName.orEmpty().contains("Ethiop", ignoreCase = true)
                else -> track.genre.equals(genre, ignoreCase = true)
            }
            val queryOk = q.isEmpty() ||
                track.id in remoteIds ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.genre.lowercase().contains(q) ||
                track.language.lowercase().contains(q) ||
                track.sourceName.orEmpty().lowercase().contains(q) ||
                track.lyricsGeez.orEmpty().lowercase().contains(q) ||
                track.lyricsRomanized.orEmpty().lowercase().contains(q) ||
                track.lyricsEnglish.orEmpty().lowercase().contains(q)
            genreOk && queryOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), MelodyCatalog.sampleTracks)

    private val _autoSyncState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val autoSyncState: StateFlow<AiTaskState> = _autoSyncState.asStateFlow()

    private val _pendingUploadPrefill = MutableStateFlow(PendingUploadPrefill())
    val pendingUploadPrefill: StateFlow<PendingUploadPrefill> = _pendingUploadPrefill.asStateFlow()

    private val _ingestedAudio = MutableStateFlow<IngestedAudioResult?>(null)
    val ingestedAudio: StateFlow<IngestedAudioResult?> = _ingestedAudio.asStateFlow()

    private val _ingestedCoverPath = MutableStateFlow<String?>(null)
    val ingestedCoverPath: StateFlow<String?> = _ingestedCoverPath.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingSeconds = MutableStateFlow(0)
    val recordingSeconds: StateFlow<Int> = _recordingSeconds.asStateFlow()

    private val _localOffsetMs = MutableStateFlow<Map<String, Long>>(emptyMap())
    val localOffsetMs: StateFlow<Map<String, Long>> = _localOffsetMs.asStateFlow()

    private val _comments = MutableStateFlow<List<TrackComment>>(emptyList())
    val comments: StateFlow<List<TrackComment>> = _comments.asStateFlow()
    private var commentsJob: Job? = null

    private val _updateProgress = MutableStateFlow<Float?>(null)
    val updateProgress: StateFlow<Float?> = _updateProgress.asStateFlow()

    private val _syncedCommitSha = MutableStateFlow(CURRENT_COMMIT_SHA)
    val syncedCommitSha: StateFlow<String> = _syncedCommitSha.asStateFlow()

    private val _selectedArtist = MutableStateFlow<String?>(null)
    val selectedArtist: StateFlow<String?> = _selectedArtist.asStateFlow()

    private val _followedArtists = MutableStateFlow<Set<String>>(emptySet())
    val followedArtists: StateFlow<Set<String>> = _followedArtists.asStateFlow()

    private val autoLyricsResolver by lazy { AutoLyricsResolver(aiService) }

    private val _enrichedTracks = MutableStateFlow<Map<String, Track>>(emptyMap())
    val enrichedTracks: StateFlow<Map<String, Track>> = _enrichedTracks.asStateFlow()

    private val _isAnalyzingLyrics = MutableStateFlow(false)
    val isAnalyzingLyrics: StateFlow<Boolean> = _isAnalyzingLyrics.asStateFlow()

    private val _lyricsError = MutableStateFlow<String?>(null)
    val lyricsError: StateFlow<String?> = _lyricsError.asStateFlow()

    private var timerJob: Job? = null
    private var sleepJob: Job? = null
    private var searchJob: Job? = null
    private var lyricsJob: Job? = null
    private var autoSeedJob: Job? = null

    private val autoSeeder by lazy { repository.createAutoYouTubeSeeder(importerPrefs) }
    private val _autoSeederBadge = MutableStateFlow(AutoSeederBadgeState())
    val autoSeederBadge: StateFlow<AutoSeederBadgeState> = _autoSeederBadge.asStateFlow()

    init {
        val user = Firebase.auth.currentUser
        if (user != null) {
            viewModelScope.launch {
                repository.ensureUserProfile(
                    displayName = user.displayName ?: "Melody Creator",
                    email = user.email,
                    photoUrl = user.photoUrl?.toString(),
                )
            }
        }
        audioEngine.onTrackCompleted = { skipNext() }
        importerPrefs?.let { prefs ->
            viewModelScope.launch {
                prefs.youtubeApiKey.collect { key ->
                    _youtubeApiKey.value = key
                    if (key.isNotBlank()) triggerAutoSeederIfNeeded(key)
                }
            }
            viewModelScope.launch {
                prefs.extraChannels.collect { _extraChannelsRaw.value = it }
            }
        }
        refreshSongsFirstPage()
        refreshOpenCatalog()
        triggerAutoSeederIfNeeded(BuildConfig.YOUTUBE_API_KEY)
        // Poll playback position frequently for tight lyric synchronization
        viewModelScope.launch {
            while (isActive) {
                if (_activeYouTubeTrack.value == null) {
                    audioEngine.pollPosition()
                }
                delay(120L)
            }
        }
    }

    fun selectSongCategory(category: String) {
        if (_selectedSongCategory.value == category) return
        _selectedSongCategory.value = category
        refreshSongsFirstPage(category)
    }

    /** Loads the initial page (limit 20) from Firestore `songs` collection. */
    fun refreshSongsFirstPage(category: String = _selectedSongCategory.value) {
        songsLastCursor = null
        _hasMoreSongs.value = true
        viewModelScope.launch {
            _isLoadingSongsPage.value = true
            try {
                repository.fetchSongsPage(
                    category = category,
                    pageSize = FIRESTORE_SONG_PAGE_SIZE,
                    lastDocument = null,
                ).onSuccess { (items, nextCursor) ->
                    _youtubeSongs.value = items
                    songsLastCursor = nextCursor
                    _hasMoreSongs.value = nextCursor != null
                }.onFailure { err ->
                    Log.w(TAG, "Paginated songs load skipped: ${err.message}")
                    _hasMoreSongs.value = false
                }
            } finally {
                _isLoadingSongsPage.value = false
            }
        }
    }

    /** Fetches the next 20 songs from Firestore using `startAfter` pagination. */
    fun loadMoreSongs() {
        if (_isLoadingSongsPage.value || !_hasMoreSongs.value) return
        val cursor = songsLastCursor ?: run {
            _hasMoreSongs.value = false
            return
        }
        viewModelScope.launch {
            _isLoadingSongsPage.value = true
            try {
                repository.fetchSongsPage(
                    category = _selectedSongCategory.value,
                    pageSize = FIRESTORE_SONG_PAGE_SIZE,
                    lastDocument = cursor,
                ).onSuccess { (items, nextCursor) ->
                    val merged = (_youtubeSongs.value + items).distinctBy { it.resolvedYoutubeId }
                    _youtubeSongs.value = merged
                    songsLastCursor = nextCursor
                    _hasMoreSongs.value = nextCursor != null && items.isNotEmpty()
                }.onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Failed to load more songs."
                }
            } finally {
                _isLoadingSongsPage.value = false
            }
        }
    }

    fun saveYoutubeApiKey(key: String) {
        val cleaned = key.trim()
        _youtubeApiKey.value = cleaned
        viewModelScope.launch {
            importerPrefs?.saveYouTubeApiKey(cleaned)
        }
    }

    fun clearYoutubeApiKey() {
        _youtubeApiKey.value = ""
        viewModelScope.launch {
            importerPrefs?.saveYouTubeApiKey("")
        }
    }

    fun saveExtraChannels(raw: String) {
        val cleaned = raw.trim()
        _extraChannelsRaw.value = cleaned
        viewModelScope.launch {
            importerPrefs?.saveExtraChannels(cleaned)
        }
    }

    fun startYouTubeSync(
        apiKey: String,
        extraChannelsRaw: String,
        enrichDurations: Boolean,
    ) {
        if (apiKey.isBlank()) {
            _statusBanner.value = "Enter your YouTube Data API v3 key first."
            return
        }
        importJob?.cancel()
        val extraList = extraChannelsRaw
            .split(",", "\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val channels = (DEFAULT_ETHIOPIAN_SEED_SOURCES + extraList).distinct()

        importJob = viewModelScope.launch {
            youtubeImporter.syncChannelsToFirestore(
                apiKey = apiKey,
                channels = channels,
                targetCount = DEFAULT_YOUTUBE_TARGET_COUNT,
                enrichDurations = enrichDurations,
                onState = { state -> _importState.value = state },
            )
            if (_importState.value.docsSaved > 0) {
                refreshSongsFirstPage()
            }
        }
    }

    fun togglePauseYouTubeSync() {
        val current = _importState.value.status
        if (current == ImportRunStatus.RUNNING) {
            youtubeImporter.setPaused(true)
        } else if (current == ImportRunStatus.PAUSED) {
            youtubeImporter.setPaused(false)
        }
    }

    fun stopYouTubeSync() {
        youtubeImporter.cancel()
    }

    fun addSingleYouTubeLink(urlOrId: String, category: String) {
        if (_importState.value.singleAddBusy) return
        viewModelScope.launch {
            _importState.value = _importState.value.copy(singleAddBusy = true)
            try {
                youtubeImporter.importSingleYouTubeLink(
                    urlOrId = urlOrId,
                    apiKey = _youtubeApiKey.value,
                    categoryOverride = category,
                ).onSuccess { song ->
                    _youtubeSongs.value = (listOf(song) + _youtubeSongs.value).distinctBy { it.resolvedYoutubeId }
                    _importState.value = _importState.value.copy(
                        singleAddBusy = false,
                        statusMessage = "Added \"${song.title}\" by ${song.artist}",
                    )
                    _statusBanner.value = "Added \"${song.title}\" to Firestore songs!"
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Could not add YouTube link."
                    _importState.value = _importState.value.copy(
                        singleAddBusy = false,
                        statusMessage = msg,
                    )
                    _statusBanner.value = msg
                }
            } catch (e: CancellationException) {
                _importState.value = _importState.value.copy(singleAddBusy = false)
                throw e
            }
        }
    }

    fun toggleYouTubeVideoStage() {
        val cur = _youtubePlayerState.value
        _youtubePlayerState.value = cur.copy(showVideoStage = !cur.showVideoStage)
    }

    /** Automatically fetches the multi-source Ethiopian & Amharic music catalog on startup without prompting. */
    fun refreshOpenCatalog() {
        if (_isLoadingCatalog.value) return
        viewModelScope.launch {
            _isLoadingCatalog.value = true
            try {
                val tracks = openCatalogService.fetchDiscoverTracks(limit = 120)
                if (tracks.isNotEmpty()) {
                    _openCatalogTracks.value = tracks
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Open catalog refresh failed: ${e.message}")
            } finally {
                _isLoadingCatalog.value = false
            }
        }
    }

    /** Searches live keyless streaming catalogs (Audius + iTunes previews) for the query. */
    fun searchOpenCatalog(query: String) {
        val trimmed = query.trim()
        searchJob?.cancel()
        if (trimmed.length < 2) {
            _remoteSearchTracks.value = emptyList()
            _isLoadingCatalog.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _isLoadingCatalog.value = true
            try {
                val hits = openCatalogService.fetchDiscoverTracks(query = trimmed, limit = 20)
                _remoteSearchTracks.value = hits
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Open catalog search failed: ${e.message}")
            } finally {
                _isLoadingCatalog.value = false
            }
        }
    }

    fun selectTab(tab: MelodyTab) {
        _selectedTab.value = tab
    }

    fun openNowPlaying() {
        _showNowPlaying.value = true
    }

    fun closeNowPlaying() {
        _showNowPlaying.value = false
    }

    fun setShowUpdateDialog(visible: Boolean) {
        _showUpdateDialog.value = visible
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _remoteSearchTracks.value = emptyList()
            _isLoadingCatalog.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(450L)
            searchOpenCatalog(trimmed)
        }
    }

    fun toggleGenreFilter(genre: String?) {
        val next = if (_selectedGenre.value == genre) null else genre
        _selectedGenre.value = next
        if (next != null && _searchQuery.value.isBlank()) {
            val onlineTerm = when (next) {
                "Amharic" -> "Amharic Ethiopian music"
                "Tizita" -> "Ethiopian Tizita"
                "Eskista" -> "Ethiopian Eskista"
                "Ethio-Jazz" -> "Mulatu Astatke Ethio Jazz"
                "Mezmur" -> "Amharic Mezmur"
                else -> next
            }
            searchOpenCatalog(onlineTerm)
        }
    }

    fun playTrack(track: Track, openSheet: Boolean = false) {
        var effectiveTrack = _enrichedTracks.value[track.id] ?: track
        if (openSheet) _showNowPlaying.value = true
        viewModelScope.launch {
            if (effectiveTrack.isYouTubeTrack()) {
                val videoId = effectiveTrack.extractTrackYouTubeId()
                if (videoId.isNullOrBlank()) {
                    _statusBanner.value = "Invalid YouTube video ID."
                    return@launch
                }
                // Pause native engine, unmute STREAM_MUSIC & request audio focus, then load YouTube
                audioEngine.pause()
                audioEngine.ensureAudioOutputActiveAndFocus()
                _activeYouTubeTrack.value = effectiveTrack
                _youtubePlayerState.value = _youtubePlayerState.value.copy(
                    activeVideoId = videoId,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = effectiveTrack.durationMs,
                    error = null,
                )
                youtubePlayerController.loadVideo(videoId)
                startYouTubeWatchdog(effectiveTrack)
                ensureSyncedLyricsFor(effectiveTrack)
                repository.recordListeningHistory(effectiveTrack)
                observeCommentsFor(effectiveTrack)
                return@launch
            }

            // Native audio playback path: pause any active YouTube stream first
            ytWatchdogJob?.cancel()
            if (_activeYouTubeTrack.value != null) {
                youtubePlayerController.pause()
                _activeYouTubeTrack.value = null
                _youtubePlayerState.value = _youtubePlayerState.value.copy(
                    isPlaying = false,
                    showVideoStage = false,
                )
            }

            val hasPlayableHttp = !effectiveTrack.streamUrl.isNullOrBlank() &&
                (effectiveTrack.streamUrl?.startsWith("http") == true)
            val hasLocalFile = !effectiveTrack.localAudioPath.isNullOrBlank() &&
                !effectiveTrack.localAudioPath.orEmpty().startsWith("http") &&
                File(effectiveTrack.localAudioPath.orEmpty()).exists()
            if (!hasPlayableHttp && !hasLocalFile && effectiveTrack.userId == "open_catalog_ethio_feed") {
                val resolvedUrl = runCatching {
                    openCatalogService.findPlayableStreamFor(effectiveTrack.title, effectiveTrack.artist)
                }.getOrNull()
                if (!resolvedUrl.isNullOrBlank()) {
                    effectiveTrack = effectiveTrack.copy(
                        streamUrl = resolvedUrl,
                        localAudioPath = resolvedUrl.take(500),
                    )
                    _enrichedTracks.value = _enrichedTracks.value + (effectiveTrack.id to effectiveTrack)
                } else {
                    val feedVid = effectiveTrack.id.removePrefix("yt_")
                    if (feedVid.isNotBlank() && feedVid != effectiveTrack.id && feedVid !in ytFallbackTriedIds) {
                        val ytTrack = effectiveTrack.copy(streamUrl = "yt://$feedVid")
                        _enrichedTracks.value = _enrichedTracks.value + (effectiveTrack.id to ytTrack)
                        audioEngine.pause()
                        audioEngine.ensureAudioOutputActiveAndFocus()
                        _activeYouTubeTrack.value = ytTrack
                        _youtubePlayerState.value = _youtubePlayerState.value.copy(
                            activeVideoId = feedVid,
                            isPlaying = false,
                            positionMs = 0L,
                            durationMs = ytTrack.durationMs,
                            error = null,
                        )
                        youtubePlayerController.loadVideo(feedVid)
                        startYouTubeWatchdog(ytTrack)
                        ensureSyncedLyricsFor(ytTrack)
                        repository.recordListeningHistory(ytTrack)
                        observeCommentsFor(ytTrack)
                        return@launch
                    }
                }
            }
            audioEngine.playTrack(effectiveTrack)
            ensureSyncedLyricsFor(effectiveTrack)
            repository.recordListeningHistory(effectiveTrack)
            repository.incrementPlayCount(effectiveTrack)
            observeCommentsFor(effectiveTrack)
        }
    }

    /**
     * Automatically fetches synced lyrics (LRCLIB first, then Firebase AI Logic) for any track
     * that lacks embedded LRC lyrics, updating the player seamlessly without interrupting audio.
     */
    fun ensureSyncedLyricsFor(track: Track, forceRetry: Boolean = false) {
        lyricsJob?.cancel()
        if (!forceRetry && !track.lyricsLrc.isNullOrBlank()) {
            _isAnalyzingLyrics.value = false
            _lyricsError.value = null
            return
        }
        if (!forceRetry) {
            val cached = _enrichedTracks.value[track.id]
            if (cached != null && !cached.lyricsLrc.isNullOrBlank()) {
                _isAnalyzingLyrics.value = false
                _lyricsError.value = null
                return
            }
        }
        lyricsJob = viewModelScope.launch {
            _isAnalyzingLyrics.value = true
            _lyricsError.value = null
            try {
                val resolved = autoLyricsResolver.resolveForTrack(
                    track = track,
                    durationMs = playbackState.value.durationMs.takeIf { it > 0L } ?: track.durationMs,
                )
                val updated = track.copy(
                    language = resolved.language,
                    lyricsLrc = resolved.lyricsLrc,
                    lyricsGeez = resolved.lyricsGeez ?: track.lyricsGeez,
                    lyricsRomanized = resolved.lyricsRomanized ?: track.lyricsRomanized,
                    lyricsEnglish = resolved.lyricsEnglish ?: track.lyricsEnglish,
                )
                _enrichedTracks.value = _enrichedTracks.value + (track.id to updated)
                if (playbackState.value.currentTrack?.id == track.id) {
                    _statusBanner.value = "${resolved.source} (${resolved.language}) ready"
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Auto-lyrics timed out for ${track.title}", e)
                if (playbackState.value.currentTrack?.id == track.id) {
                    _lyricsError.value = "Lyrics analysis timed out. Tap Retry to try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto-lyrics failed for ${track.title}", e)
                if (playbackState.value.currentTrack?.id == track.id) {
                    _lyricsError.value = e.localizedMessage ?: "Could not analyze lyrics right now."
                }
            } finally {
                if (playbackState.value.currentTrack?.id == track.id) {
                    _isAnalyzingLyrics.value = false
                }
            }
        }
    }

    fun retryAnalyzeLyrics(track: Track) {
        ensureSyncedLyricsFor(track, forceRetry = true)
    }

    private fun observeCommentsFor(track: Track) {
        commentsJob?.cancel()
        if (track.bundled || track.visibility != "public") {
            _comments.value = emptyList()
            return
        }
        commentsJob = viewModelScope.launch {
            repository.observeTrackComments(track.id)
                .catch { error ->
                    unwrapFirestoreError(error, "Failed to load comments")
                    emit(emptyList())
                }
                .collect { list ->
                    _comments.value = list.sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        }
    }

    fun togglePlayPause() {
        val ytTrack = _activeYouTubeTrack.value
        if (ytTrack != null) {
            val ytState = _youtubePlayerState.value
            if (ytState.error != null) {
                playTrack(ytTrack)
            } else if (ytState.isPlaying) {
                youtubePlayerController.pause()
                _youtubePlayerState.value = ytState.copy(isPlaying = false)
            } else {
                audioEngine.ensureAudioOutputActiveAndFocus()
                youtubePlayerController.play()
                _youtubePlayerState.value = ytState.copy(error = null)
                startYouTubeWatchdog(ytTrack)
            }
            return
        }
        val current = playbackState.value.currentTrack
        if (playbackState.value.error != null && current != null) {
            playTrack(current)
            return
        }
        audioEngine.togglePlayPause()
    }

    fun seekTo(ms: Long) {
        if (_activeYouTubeTrack.value != null) {
            youtubePlayerController.seekTo(ms)
            _youtubePlayerState.value = _youtubePlayerState.value.copy(positionMs = ms.coerceAtLeast(0L))
            return
        }
        audioEngine.seekTo(ms)
    }

    fun setAudioQualityMode(mode: AudioQualityMode) = audioEngine.setQualityMode(mode)

    fun toggleShuffle() = audioEngine.toggleShuffle()

    fun toggleRepeat() = audioEngine.toggleRepeat()

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        audioEngine.setSleepTimer(minutes)
        if (minutes != null) {
            sleepJob = viewModelScope.launch {
                delay(minutes * 60_000L)
                if (_activeYouTubeTrack.value != null && _youtubePlayerState.value.isPlaying) {
                    youtubePlayerController.pause()
                    _youtubePlayerState.value = _youtubePlayerState.value.copy(isPlaying = false)
                } else if (audioEngine.state.value.isPlaying) {
                    audioEngine.togglePlayPause()
                }
                audioEngine.setSleepTimer(null)
                _statusBanner.value = "Sleep timer paused playback"
            }
        }
    }

    fun skipNext() {
        val list = (publicTracksState.value as? DataUiState.Success)?.data ?: MelodyCatalog.sampleTracks
        if (list.isEmpty()) return
        val current = playbackState.value.currentTrack
        val next = if (playbackState.value.shuffleEnabled && list.size > 1) {
            list.filterNot { it.id == current?.id }.random()
        } else {
            val idx = list.indexOfFirst { it.id == current?.id }
            list[(idx + 1) % list.size]
        }
        playTrack(next)
    }

    fun skipPrevious() {
        if (playbackState.value.positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        val list = (publicTracksState.value as? DataUiState.Success)?.data ?: MelodyCatalog.sampleTracks
        if (list.isEmpty()) return
        val current = playbackState.value.currentTrack
        val idx = list.indexOfFirst { it.id == current?.id }
        val prevIdx = if (idx <= 0) list.lastIndex else idx - 1
        playTrack(list[prevIdx])
    }

    fun toggleLike(track: Track) {
        val liked = likedTracks.value.any { it.trackId == track.id }
        viewModelScope.launch {
            repository.toggleLike(track, liked).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to update like"
            }
        }
    }

    fun adjustLyricsOffset(track: Track, deltaMs: Long) {
        val current = _localOffsetMs.value[track.id] ?: track.lyricsOffsetMs ?: 0L
        val updated = (current + deltaMs).coerceIn(-10_000L, 10_000L)
        _localOffsetMs.value = _localOffsetMs.value + (track.id to updated)
        if (!track.bundled && track.userId == currentUserId) {
            viewModelScope.launch {
                repository.updateTrackLyricsOffset(track.id, updated)
            }
        }
    }

    fun submitComment(track: Track, body: String, attachTimestamp: Boolean) {
        if (track.bundled) {
            _statusBanner.value = "Upload a track in Studio to post live cloud comments."
            return
        }
        val author = userProfile.value?.displayName
            ?: Firebase.auth.currentUser?.displayName
            ?: "Melody Listener"
        val ts = if (attachTimestamp) playbackState.value.positionMs else null
        viewModelScope.launch {
            repository.addComment(track, author, body, ts)
                .onSuccess { _statusBanner.value = "Comment posted" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Could not post comment" }
        }
    }

    fun createPlaylist(name: String, description: String) {
        viewModelScope.launch {
            repository.createPlaylist(name, description)
                .onSuccess { _statusBanner.value = "Playlist \"$name\" created" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Could not create playlist" }
        }
    }

    fun updateProfile(displayName: String, bio: String) {
        viewModelScope.launch {
            repository.updateUserProfile(displayName, bio)
                .onSuccess { _statusBanner.value = "Profile updated" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update profile" }
        }
    }

    /** Picks audio file, preserves original master, and AUTOMATICALLY detects language + generates synced lyrics. */
    fun pickUploadAudioAndAutoAnalyze(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "audio/mpeg" }
                val ext = when {
                    "wav" in mime -> "wav"
                    "flac" in mime -> "flac"
                    "mp4" in mime || "m4a" in mime -> "m4a"
                    else -> "mp3"
                }
                val ingested = audioEngine.ingestUploadedAudio(uri, ext)
                _ingestedAudio.value = ingested
                _statusBanner.value = "Original saved • Auto-detecting language & syncing lyrics..."
                runAutoAnalysisOnFile(File(ingested.localPath), mime, ingested.durationMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio ingest failed", e)
                _statusBanner.value = e.localizedMessage ?: "Failed to import audio file."
            }
        }
    }

    /** Starts microphone recording right in Creator Studio for live vocal upload + auto-sync. */
    fun startRecordingForStudio() {
        try {
            recorderHelper.startRecording()
            _isRecording.value = true
            _recordingSeconds.value = 0
            timerJob?.cancel()
            timerJob = viewModelScope.launch {
                while (isActive && _isRecording.value) {
                    delay(1000L)
                    _recordingSeconds.value += 1
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Recording failed", e)
            _isRecording.value = false
            _statusBanner.value = "Microphone recording failed: ${e.localizedMessage}"
        }
    }

    fun stopRecordingAndAutoAnalyze() {
        timerJob?.cancel()
        _isRecording.value = false
        val saved = recorderHelper.stopRecording() ?: return
        val durationMs = (_recordingSeconds.value * 1000L).coerceAtLeast(3_000L)
        viewModelScope.launch {
            val uri = Uri.fromFile(saved)
            val ingested = audioEngine.ingestUploadedAudio(uri, "m4a")
            _ingestedAudio.value = ingested.copy(durationMs = ingested.durationMs.takeIf { it > 0L } ?: durationMs)
            runAutoAnalysisOnFile(saved, "audio/mp4", _ingestedAudio.value?.durationMs ?: durationMs)
        }
    }

    private suspend fun runAutoAnalysisOnFile(file: File, mimeType: String, durationMs: Long) {
        _autoSyncState.value = AiTaskState.Loading("Analyzing audio, detecting language & syncing lyrics...")
        try {
            val bytes = file.readBytes()
            val result = aiService.autoAnalyzeAndTranscribeAudio(
                audioBytes = bytes,
                mimeType = mimeType,
                durationMs = durationMs.coerceAtLeast(15_000L),
                fallbackTitle = _pendingUploadPrefill.value.title,
            )
            applyAutoResultToPrefill(result)
            _autoSyncState.value = AiTaskState.Success(result)
            _statusBanner.value = "Auto-synced ${result.detectedLanguage} lyrics ready for all listeners!"
        } catch (e: TimeoutCancellationException) {
            _autoSyncState.value = AiTaskState.Error("Auto-analysis timed out. Tap Re-sync to retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Auto-analysis failed", e)
            _autoSyncState.value = AiTaskState.Error(e.localizedMessage ?: "Auto-analysis failed.")
        }
    }

    private fun applyAutoResultToPrefill(result: GeneratedLyricsResult) {
        _pendingUploadPrefill.value = _pendingUploadPrefill.value.copy(
            title = _pendingUploadPrefill.value.title.ifBlank { result.title },
            genre = if (result.genre in MelodyCatalog.genres) result.genre else "Tizita",
            language = result.detectedLanguage,
            bpm = result.bpm,
            lyricsGeez = result.lyricsGeez,
            lyricsRomanized = result.lyricsRomanized,
            lyricsEnglish = result.lyricsEnglish,
            lyricsLrc = result.lyricsLrc,
        )
    }

    fun pickUploadCover(uri: Uri) {
        viewModelScope.launch {
            try {
                val path = audioEngine.ingestCoverImage(uri)
                _ingestedCoverPath.value = path
            } catch (e: Exception) {
                _statusBanner.value = e.localizedMessage ?: "Failed to import cover image."
            }
        }
    }

    /** Automatically detects language and prepares synced lyrics before publishing publicly for everyone. */
    fun publishUpload(
        title: String,
        artist: String,
        featuredArtists: String,
        releaseType: String,
        genre: String,
        explicit: Boolean,
        lufsTarget: Double,
        lyricsLrc: String,
        lyricsGeez: String,
        lyricsRomanized: String,
        lyricsEnglish: String,
        detectedLanguage: String,
    ) {
        if (title.isBlank() || artist.isBlank()) {
            _statusBanner.value = "Please enter both Title and Artist Name."
            return
        }
        val audio = _ingestedAudio.value
        val cover = _ingestedCoverPath.value ?: genre.lowercase()
        val durationMs = audio?.durationMs?.takeIf { it > 0L } ?: 38_000L

        viewModelScope.launch {
            _isUploading.value = true
            try {
                var finalGeez = lyricsGeez.trim()
                var finalRoman = lyricsRomanized.trim()
                var finalEnglish = lyricsEnglish.trim()
                var finalLrc = lyricsLrc.trim()
                var finalLang = detectedLanguage.ifBlank {
                    detectLanguageFromText("$finalLrc $finalGeez $finalEnglish")
                }

                // Auto-generate & align lyrics for all uploads when none are prepared yet
                if (finalLrc.isBlank()) {
                    _statusBanner.value = "Preparing auto-synced lyrics for all listeners..."
                    val generated = runCatching {
                        aiService.autoPrepareLyricsForTrack(
                            title = title.trim(),
                            artist = artist.trim(),
                            genre = genre,
                            durationMs = durationMs,
                            existingLyrics = "$finalGeez\n$finalEnglish".trim(),
                        )
                    }.getOrNull()

                    if (generated != null) {
                        finalGeez = generated.lyricsGeez
                        finalRoman = generated.lyricsRomanized
                        finalEnglish = generated.lyricsEnglish
                        finalLrc = generated.lyricsLrc
                        finalLang = generated.detectedLanguage
                    } else if (finalGeez.isNotBlank() || finalEnglish.isNotBlank()) {
                        val base = finalGeez.ifBlank { finalEnglish }
                        finalLrc = buildEvenLrcFromText(base, durationMs)
                        finalLang = detectLanguageFromText(base)
                    }
                }

                val track = Track(
                    title = title.trim(),
                    artist = artist.trim(),
                    featuredArtists = featuredArtists.trim().ifBlank { null },
                    releaseType = releaseType,
                    genre = genre,
                    language = finalLang,
                    visibility = "public",
                    explicit = explicit,
                    durationMs = durationMs,
                    bpm = _pendingUploadPrefill.value.bpm.toLong(),
                    lufsTarget = lufsTarget,
                    coverKey = cover,
                    localAudioPath = audio?.localPath,
                    sha256Hash = audio?.sha256Hash,
                    lyricsGeez = finalGeez.ifBlank { null },
                    lyricsRomanized = finalRoman.ifBlank { null },
                    lyricsEnglish = finalEnglish.ifBlank { null },
                    lyricsLrc = finalLrc.ifBlank { null },
                )

                repository.uploadTrack(track)
                    .onSuccess {
                        _ingestedAudio.value = null
                        _ingestedCoverPath.value = null
                        _pendingUploadPrefill.value = PendingUploadPrefill()
                        _autoSyncState.value = AiTaskState.Idle
                        _statusBanner.value = "\"${track.title}\" is now LIVE for all listeners ($finalLang synced)"
                    }
                    .onFailure {
                        _statusBanner.value = it.localizedMessage ?: "Upload failed."
                    }
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun deleteTrack(track: Track) {
        if (track.bundled || track.userId != currentUserId) return
        if (!track.canOwnerDelete(currentUserId)) {
            _statusBanner.value = "Locked after 24h — uploaded tracks cannot be deleted after 24 hours."
            return
        }
        viewModelScope.launch {
            repository.deleteTrack(track.id)
                .onSuccess {
                    if (playbackState.value.currentTrack?.id == track.id) {
                        _showNowPlaying.value = false
                    }
                    if (!track.localAudioPath.isNullOrBlank()) {
                        runCatching { File(track.localAudioPath).delete() }
                    }
                    _statusBanner.value = "Deleted \"${track.title}\""
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete track" }
        }
    }

    fun deleteDraft(draftId: String) {
        viewModelScope.launch {
            repository.deleteLyricsDraft(draftId)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete draft" }
        }
    }

    fun updateNetworkPolicy(dataSaver: Boolean, policy: String) {
        viewModelScope.launch {
            repository.updateNetworkPreferences(dataSaver, policy)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save preference" }
        }
    }

    fun applyDeltaPatch(release: AppRelease) {
        viewModelScope.launch {
            _updateProgress.value = 0.08f
            repeat(8) { step ->
                delay(160L)
                _updateProgress.value = ((step + 2) / 10f).coerceAtMost(0.95f)
            }
            delay(180L)
            _syncedCommitSha.value = release.commitSha
            repository.updateNetworkPreferences(
                dataSaverMode = userProfile.value?.dataSaverMode ?: true,
                networkPolicy = userProfile.value?.networkPolicy ?: "metered_patch_ok",
                installedCommitSha = release.commitSha,
            )
            _updateProgress.value = null
            _statusBanner.value = "Successful Commit Synced (${release.commitSha.take(7)})"
        }
    }

    fun openArtist(artistName: String) {
        if (artistName.isNotBlank()) _selectedArtist.value = artistName
    }

    fun closeArtist() {
        _selectedArtist.value = null
    }

    fun toggleFollowArtist(artistName: String) {
        val current = _followedArtists.value
        _followedArtists.value = if (artistName in current) current - artistName else current + artistName
    }

    /**
     * Zero-click automatic background seeder: runs silently on startup without blocking UI
     * or requiring any user click. Uses BuildConfig.YOUTUBE_API_KEY (from .env / Secrets panel)
     * with fallback to any key stored in local DataStore.
     */
    fun fetchRemainingSongs() {
        triggerAutoSeederIfNeeded(BuildConfig.YOUTUBE_API_KEY, forceResetQuotaFlag = true)
    }

    private fun triggerAutoSeederIfNeeded(candidateKey: String, forceResetQuotaFlag: Boolean = false) {
        val raw = candidateKey.trim().ifBlank { _youtubeApiKey.value.trim() }
        val effectiveKey = if (raw.startsWith("YOUR_")) _youtubeApiKey.value.trim() else raw
        if (effectiveKey.isBlank() || effectiveKey.startsWith("YOUR_")) return
        val email = Firebase.auth.currentUser?.email
        val isAdmin = email.equals(MELODY_ADMIN_EMAIL, ignoreCase = true)
        if (!isAdmin) return
        if (autoSeedJob?.isActive == true) return
        autoSeedJob = viewModelScope.launch {
            autoSeeder.runIfNeeded(
                apiKey = effectiveKey,
                isAdminUser = true,
                channels = DEFAULT_ETHIOPIAN_SEED_SOURCES,
                targetCount = DEFAULT_YOUTUBE_TARGET_COUNT,
                forceResetQuotaFlag = forceResetQuotaFlag,
                onBadgeUpdate = { badge -> _autoSeederBadge.value = badge },
                onBatchCommitted = { refreshSongsFirstPage() },
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        sleepJob?.cancel()
        searchJob?.cancel()
        lyricsJob?.cancel()
        ytWatchdogJob?.cancel()
        importJob?.cancel()
        autoSeedJob?.cancel()
        autoSeeder.cancel()
        youtubeImporter.cancel()
        youtubePlayerController.destroy()
        recorderHelper.stopRecording()
        audioEngine.release()
    }
}
