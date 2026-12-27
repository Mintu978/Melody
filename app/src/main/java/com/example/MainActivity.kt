package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.audio.AudioRecorderHelper
import com.example.audio.MelodyAudioEngine
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.data.AiLyricsService
import com.example.data.DataUiState
import com.example.data.ImporterPrefs
import com.example.data.MelodyCatalog
import com.example.data.MelodyRepository
import com.example.data.NetworkMonitor
import com.example.data.configureAppCheck
import com.example.data.isYouTubeTrack
import com.example.ui.MelodyTab
import com.example.ui.MelodyViewModel
import com.example.ui.components.AuthScreen
import com.example.ui.components.FloatingGlassBottomBar
import com.example.ui.components.MiniPlayer
import com.example.ui.components.YouTubeAudioPlayerHost
import com.example.ui.screens.AdminImporterScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.CreatorStudioScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.UpdateManagerDialog
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodySurfaceElevated
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import com.example.ui.theme.MelodyTheme
import java.text.NumberFormat
import java.util.Locale
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Firebase App Check with launch intent BEFORE setContent or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MelodyTheme {
                MelodyAppRoot()
            }
        }
    }
}

@Composable
private fun MelodyAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            val vm: MelodyViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val appCtx = context.applicationContext
                        MelodyViewModel(
                            currentUserId = uid,
                            repository = MelodyRepository(appCtx),
                            aiService = AiLyricsService(),
                            audioEngine = MelodyAudioEngine(appCtx),
                            recorderHelper = AudioRecorderHelper(appCtx),
                            networkMonitor = NetworkMonitor(appCtx),
                            importerPrefs = ImporterPrefs(appCtx),
                        )
                    }
                }
            )
            MelodyAuthenticatedShell(
                viewModel = vm,
                fallbackName = user.displayName.orEmpty(),
                fallbackEmail = user.email,
                fallbackPhotoUrl = user.photoUrl?.toString(),
                onSignOut = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        onSignOutComplete = { currentUser = null },
                    )
                },
            )
        }
    }
}

@Composable
private fun MelodyAuthenticatedShell(
    viewModel: MelodyViewModel,
    fallbackName: String,
    fallbackEmail: String?,
    fallbackPhotoUrl: String?,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val showNowPlaying by viewModel.showNowPlaying.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val selectedArtist by viewModel.selectedArtist.collectAsStateWithLifecycle()
    val followedArtists by viewModel.followedArtists.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isLoadingCatalog by viewModel.isLoadingCatalog.collectAsStateWithLifecycle()
    val enrichedTracks by viewModel.enrichedTracks.collectAsStateWithLifecycle()
    val isAnalyzingLyrics by viewModel.isAnalyzingLyrics.collectAsStateWithLifecycle()
    val lyricsError by viewModel.lyricsError.collectAsStateWithLifecycle()
    val publicTracksState by viewModel.publicTracksState.collectAsStateWithLifecycle()
    val myUploadsState by viewModel.myUploadsState.collectAsStateWithLifecycle()
    val likedTracks by viewModel.likedTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val drafts by viewModel.lyricsDrafts.collectAsStateWithLifecycle()
    val history by viewModel.listeningHistory.collectAsStateWithLifecycle()
    val appReleases by viewModel.appReleases.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val autoSyncState by viewModel.autoSyncState.collectAsStateWithLifecycle()
    val prefill by viewModel.pendingUploadPrefill.collectAsStateWithLifecycle()
    val ingestedAudio by viewModel.ingestedAudio.collectAsStateWithLifecycle()
    val ingestedCoverPath by viewModel.ingestedCoverPath.collectAsStateWithLifecycle()
    val isUploading by viewModel.isUploading.collectAsStateWithLifecycle()
    val isRecording by viewModel.isRecording.collectAsStateWithLifecycle()
    val recordingSeconds by viewModel.recordingSeconds.collectAsStateWithLifecycle()
    val localOffsets by viewModel.localOffsetMs.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val syncedCommitSha by viewModel.syncedCommitSha.collectAsStateWithLifecycle()
    val updateProgress by viewModel.updateProgress.collectAsStateWithLifecycle()
    val youtubeSongs by viewModel.youtubeSongs.collectAsStateWithLifecycle()
    val selectedSongCategory by viewModel.selectedSongCategory.collectAsStateWithLifecycle()
    val isLoadingSongsPage by viewModel.isLoadingSongsPage.collectAsStateWithLifecycle()
    val hasMoreSongs by viewModel.hasMoreSongs.collectAsStateWithLifecycle()
    val youtubeApiKey by viewModel.youtubeApiKey.collectAsStateWithLifecycle()
    val extraChannelsRaw by viewModel.extraChannelsRaw.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val youtubePlayerState by viewModel.youtubePlayerState.collectAsStateWithLifecycle()
    val autoSeederBadge by viewModel.autoSeederBadge.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    if (selectedTab != MelodyTab.HOME && !showNowPlaying && selectedArtist == null) {
        BackHandler { viewModel.selectTab(MelodyTab.HOME) }
    }

    val latestRelease = appReleases.firstOrNull() ?: MelodyCatalog.baselineRelease
    val hasPendingUpdate = latestRelease.commitSha != syncedCommitSha
    val allPublicTracks = (publicTracksState as? DataUiState.Success)?.data ?: MelodyCatalog.sampleTracks
    val bottomOverlayPadding = if (playback.currentTrack != null) 156.dp else 94.dp

    Box(modifier = Modifier.fillMaxSize().background(MelodyCanvas)) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = bottomOverlayPadding),
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MelodySurfaceElevated,
                        contentColor = MelodyTextPrimary,
                    )
                }
            },
        ) { innerPadding ->
            val contentPadding = PaddingValues(bottom = bottomOverlayPadding + innerPadding.calculateBottomPadding())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                when (selectedTab) {
                    MelodyTab.HOME -> {
                        val resolvedName = userProfile?.displayName?.takeIf { it.isNotBlank() }
                            ?: fallbackName.ifBlank { "Melody Listener" }
                        val resolvedPhoto = userProfile?.photoUrl?.takeIf { it.isNotBlank() }
                            ?: fallbackPhotoUrl
                        HomeScreen(
                            publicTracksState = publicTracksState,
                            userDisplayName = resolvedName,
                            userPhotoUrl = resolvedPhoto,
                            hasPendingUpdate = hasPendingUpdate,
                            currentTrackId = playback.currentTrack?.id,
                            selectedCategory = selectedSongCategory,
                            hasMoreSongs = hasMoreSongs,
                            isLoadingSongsPage = isLoadingSongsPage,
                            onSelectCategory = viewModel::selectSongCategory,
                            onLoadMoreSongs = viewModel::loadMoreSongs,
                            onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                            onOpenArtist = viewModel::openArtist,
                            onOpenSearch = { viewModel.selectTab(MelodyTab.SEARCH) },
                            onOpenStudio = { viewModel.selectTab(MelodyTab.STUDIO) },
                            onOpenUpdates = { viewModel.setShowUpdateDialog(true) },
                            onOpenProfile = { viewModel.selectTab(MelodyTab.PROFILE) },
                            bottomPadding = contentPadding,
                        )
                    }
                    MelodyTab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        selectedGenre = selectedGenre,
                        results = searchResults,
                        currentTrackId = playback.currentTrack?.id,
                        isLoadingCatalog = isLoadingCatalog,
                        onQueryChange = viewModel::updateSearchQuery,
                        onSearchOnline = viewModel::searchOpenCatalog,
                        onSelectGenre = viewModel::toggleGenreFilter,
                        onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                        bottomPadding = contentPadding,
                    )
                    MelodyTab.LIBRARY -> LibraryScreen(
                        currentUserId = viewModel.currentUserId,
                        allTracks = allPublicTracks,
                        likedTracks = likedTracks,
                        playlists = playlists,
                        myUploadsState = myUploadsState,
                        drafts = drafts,
                        history = history,
                        currentTrackId = playback.currentTrack?.id,
                        onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                        onDeleteTrack = viewModel::deleteTrack,
                        onCreatePlaylist = viewModel::createPlaylist,
                        onDeleteDraft = viewModel::deleteDraft,
                        bottomPadding = contentPadding,
                    )
                    MelodyTab.STUDIO -> CreatorStudioScreen(
                        currentUserId = viewModel.currentUserId,
                        prefill = prefill,
                        ingestedAudio = ingestedAudio,
                        ingestedCoverPath = ingestedCoverPath,
                        autoSyncState = autoSyncState,
                        isRecording = isRecording,
                        recordingSeconds = recordingSeconds,
                        isUploading = isUploading,
                        myUploadsState = myUploadsState,
                        onPickAudio = { viewModel.pickUploadAudioAndAutoAnalyze(context, it) },
                        onStartRecording = viewModel::startRecordingForStudio,
                        onStopRecording = viewModel::stopRecordingAndAutoAnalyze,
                        onPickCover = viewModel::pickUploadCover,
                        onPublish = viewModel::publishUpload,
                        onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                        onDeleteTrack = viewModel::deleteTrack,
                        bottomPadding = contentPadding,
                    )
                    MelodyTab.ADMIN -> AdminImporterScreen(
                        userEmail = fallbackEmail,
                        savedApiKey = youtubeApiKey,
                        savedExtraChannels = extraChannelsRaw,
                        importState = importState,
                        loadedSongsCount = youtubeSongs.size,
                        onSaveApiKey = viewModel::saveYoutubeApiKey,
                        onClearApiKey = viewModel::clearYoutubeApiKey,
                        onSaveExtraChannels = viewModel::saveExtraChannels,
                        onStartSync = viewModel::startYouTubeSync,
                        onTogglePause = viewModel::togglePauseYouTubeSync,
                        onStopSync = viewModel::stopYouTubeSync,
                        onAddSingleLink = viewModel::addSingleYouTubeLink,
                        bottomPadding = contentPadding,
                    )
                    MelodyTab.PROFILE -> ProfileScreen(
                        currentUserId = viewModel.currentUserId,
                        profile = userProfile,
                        fallbackName = fallbackName,
                        fallbackEmail = fallbackEmail,
                        fallbackPhotoUrl = fallbackPhotoUrl,
                        myUploadsState = myUploadsState,
                        allTracks = allPublicTracks,
                        playlists = playlists,
                        followedArtistsCount = followedArtists.size,
                        syncedCommitSha = syncedCommitSha,
                        hasPendingUpdate = hasPendingUpdate,
                        onBack = { viewModel.selectTab(MelodyTab.HOME) },
                        onOpenArtist = viewModel::openArtist,
                        onOpenLibrary = { viewModel.selectTab(MelodyTab.LIBRARY) },
                        onUpdateProfile = viewModel::updateProfile,
                        onOpenUpdates = { viewModel.setShowUpdateDialog(true) },
                        onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                        onDeleteTrack = viewModel::deleteTrack,
                        onSignOut = onSignOut,
                        bottomPadding = contentPadding,
                    )
                }
            }
        }

        // Artist Detail Screen Overlay (Image 1 middle & right screens)
        AnimatedVisibility(
            visible = selectedArtist != null && !showNowPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            val artist = selectedArtist
            if (artist != null) {
                ArtistDetailScreen(
                    artistName = artist,
                    allTracks = allPublicTracks,
                    isFollowing = artist in followedArtists,
                    currentTrackId = playback.currentTrack?.id,
                    onBack = viewModel::closeArtist,
                    onToggleFollow = { viewModel.toggleFollowArtist(artist) },
                    onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                    bottomPadding = PaddingValues(bottom = bottomOverlayPadding),
                )
            }
        }

        // Persistent Floating Frosted Glass Mini-Player + Floating Pill Bottom Nav
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AnimatedVisibility(
                visible = autoSeederBadge.isVisible && !autoSeederBadge.completed,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }
                val syncedText = nf.format(autoSeederBadge.totalSynced)
                val targetText = nf.format(autoSeederBadge.targetCount)
                val label = if (autoSeederBadge.quotaExhaustedToday) {
                    "Sync paused: $syncedText / $targetText · Tap to retry"
                } else {
                    "Syncing library: $syncedText / $targetText"
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MelodySurfaceElevated.copy(alpha = 0.94f),
                    onClick = { viewModel.fetchRemainingSongs() },
                    enabled = autoSeederBadge.quotaExhaustedToday,
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .testTag("auto_seeder_status_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (autoSeederBadge.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                color = MelodyGreen,
                                strokeWidth = 1.8.dp,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(MelodyGreen),
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            color = MelodyTextSecondary,
                        )
                    }
                }
            }
            val current = playback.currentTrack
            if (current != null) {
                val isLiked = likedTracks.any { it.trackId == current.id }
                MiniPlayer(
                    playback = playback,
                    isLiked = isLiked,
                    onToggleLike = { viewModel.toggleLike(current) },
                    onTogglePlay = viewModel::togglePlayPause,
                    onOpenNowPlaying = viewModel::openNowPlaying,
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
            FloatingGlassBottomBar(
                selectedTab = selectedTab,
                onSelectTab = { tab ->
                    viewModel.closeArtist()
                    viewModel.selectTab(tab)
                },
            )
        }

        // Full-Screen Frosted Now Playing & Synced Lyrics Overlay (Image 2 middle & right screens)
        AnimatedVisibility(
            visible = showNowPlaying && playback.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            val current = playback.currentTrack
            if (current != null) {
                val effectiveTrack = enrichedTracks[current.id] ?: current
                val isLiked = likedTracks.any { it.trackId == effectiveTrack.id }
                val offset = localOffsets[effectiveTrack.id] ?: effectiveTrack.lyricsOffsetMs ?: 0L
                NowPlayingSheet(
                    playback = playback.copy(currentTrack = effectiveTrack),
                    currentUserId = viewModel.currentUserId,
                    isLiked = isLiked,
                    offsetMs = offset,
                    comments = comments,
                    onDismiss = viewModel::closeNowPlaying,
                    onTogglePlay = viewModel::togglePlayPause,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSeekTo = viewModel::seekTo,
                    onToggleLike = viewModel::toggleLike,
                    onDeleteTrack = viewModel::deleteTrack,
                    onQualityModeChange = viewModel::setAudioQualityMode,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onToggleRepeat = viewModel::toggleRepeat,
                    onCycleSleepTimer = {
                        val nextTimer = when (playback.sleepTimerMinutes) {
                            null -> 15
                            15 -> 30
                            30 -> 60
                            else -> null
                        }
                        viewModel.setSleepTimer(nextTimer)
                    },
                    onAdjustOffset = { viewModel.adjustLyricsOffset(effectiveTrack, it) },
                    onSubmitComment = viewModel::submitComment,
                    isAnalyzingLyrics = isAnalyzingLyrics,
                    lyricsError = lyricsError,
                    onRetryAnalyzeLyrics = { viewModel.retryAnalyzeLyrics(effectiveTrack) },
                    isYouTubeTrack = effectiveTrack.isYouTubeTrack(),
                    showYouTubeVideo = youtubePlayerState.showVideoStage,
                    onToggleYouTubeVideo = viewModel::toggleYouTubeVideoStage,
                )
            }
        }

        // Opaque backdrop hides the audio-only WebView cleanly without using alpha(0) or 1.dp (prevents Chromium throttling)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MelodyCanvas)
                .zIndex(-1f),
        )

        // Single shared YouTube IFrame WebView (audio-focused behind opaque canvas by default; jumps to front on Video toggle)
        val ytVideoVisible = showNowPlaying &&
            playback.currentTrack?.isYouTubeTrack() == true &&
            youtubePlayerState.showVideoStage
        YouTubeAudioPlayerHost(
            controller = viewModel.youtubePlayerController,
            callbacks = viewModel.youtubePlayerCallbacks,
            visible = ytVideoVisible,
            modifier = if (ytVideoVisible) {
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 84.dp, start = 24.dp, end = 24.dp)
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .zIndex(12f)
            } else {
                Modifier
                    .align(Alignment.TopStart)
                    .zIndex(-2f)
            },
        )

        // Minimal Settings Gear Update Dialog (NO sign out, NO data saver, NO Wi-Fi status)
        if (showUpdateDialog) {
            UpdateManagerDialog(
                latestRelease = latestRelease,
                syncedCommitSha = syncedCommitSha,
                updateProgress = updateProgress,
                onDismiss = { viewModel.setShowUpdateDialog(false) },
                onApplyPatch = viewModel::applyDeltaPatch,
            )
        }
    }
}
