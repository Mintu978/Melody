package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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
import com.example.data.MelodyCatalog
import com.example.data.MelodyRepository
import com.example.data.NetworkMonitor
import com.example.data.configureAppCheck
import com.example.ui.MelodyTab
import com.example.ui.MelodyViewModel
import com.example.ui.components.AuthScreen
import com.example.ui.components.MiniPlayer
import com.example.ui.screens.CreatorStudioScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.UpdateManagerDialog
import com.example.ui.theme.MelodyBlack
import com.example.ui.theme.MelodyCanvas
import com.example.ui.theme.MelodyGreen
import com.example.ui.theme.MelodySurface
import com.example.ui.theme.MelodyTextPrimary
import com.example.ui.theme.MelodyTextSecondary
import com.example.ui.theme.MelodyTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Initialize Firebase App Check with launch intent BEFORE setContent or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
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
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val networkStatus by viewModel.networkStatus.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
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

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    if (selectedTab != MelodyTab.HOME && !showNowPlaying) {
        BackHandler { viewModel.selectTab(MelodyTab.HOME) }
    }

    val latestRelease = appReleases.firstOrNull() ?: MelodyCatalog.baselineRelease
    val hasPendingUpdate = latestRelease.commitSha != syncedCommitSha
    val allPublicTracks = (publicTracksState as? DataUiState.Success)?.data ?: MelodyCatalog.sampleTracks

    Box(modifier = Modifier.fillMaxSize().background(MelodyCanvas)) {
        Scaffold(
            containerColor = MelodyCanvas,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MelodySurface,
                        contentColor = MelodyTextPrimary,
                    )
                }
            },
            bottomBar = {
                Column(modifier = Modifier.background(MelodyCanvas)) {
                    if (playback.currentTrack != null) {
                        MiniPlayer(
                            playback = playback,
                            onTogglePlay = viewModel::togglePlayPause,
                            onOpenNowPlaying = viewModel::openNowPlaying,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                    androidx.compose.material3.HorizontalDivider(
                        color = com.example.ui.theme.MelodyDivider,
                        thickness = 0.5.dp,
                    )
                    NavigationBar(containerColor = MelodyCanvas, tonalElevation = 0.dp) {
                        val navItems = listOf(
                            Triple(MelodyTab.HOME, "Home", Icons.Rounded.Home to Icons.Outlined.Home),
                            Triple(MelodyTab.SEARCH, "Search", Icons.Rounded.Search to Icons.Outlined.Search),
                            Triple(MelodyTab.LIBRARY, "Library", Icons.Rounded.LibraryMusic to Icons.Outlined.LibraryMusic),
                            Triple(MelodyTab.STUDIO, "Studio", Icons.Rounded.CloudUpload to Icons.Outlined.CloudUpload),
                            Triple(MelodyTab.PROFILE, "Profile", Icons.Rounded.Person to Icons.Outlined.Person),
                        )
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MelodyGreen,
                                    selectedTextColor = MelodyGreen,
                                    indicatorColor = MelodyGreen.copy(alpha = 0.12f),
                                    unselectedIconColor = MelodyTextSecondary,
                                    unselectedTextColor = MelodyTextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            val contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                when (selectedTab) {
                    MelodyTab.HOME -> HomeScreen(
                        publicTracksState = publicTracksState,
                        hasPendingUpdate = hasPendingUpdate,
                        currentTrackId = playback.currentTrack?.id,
                        onPlayTrack = { viewModel.playTrack(it, openSheet = true) },
                        onOpenUpdates = { viewModel.setShowUpdateDialog(true) },
                        bottomPadding = contentPadding,
                    )
                    MelodyTab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        selectedGenre = selectedGenre,
                        results = searchResults,
                        currentTrackId = playback.currentTrack?.id,
                        onQueryChange = viewModel::updateSearchQuery,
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
                    MelodyTab.PROFILE -> ProfileScreen(
                        currentUserId = viewModel.currentUserId,
                        profile = userProfile,
                        fallbackName = fallbackName,
                        fallbackEmail = fallbackEmail,
                        fallbackPhotoUrl = fallbackPhotoUrl,
                        myUploadsState = myUploadsState,
                        likesCount = likedTracks.size,
                        playlistsCount = playlists.size,
                        syncedCommitSha = syncedCommitSha,
                        hasPendingUpdate = hasPendingUpdate,
                        networkStatus = networkStatus,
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

        // Full-Screen Now Playing Sheet Overlay
        AnimatedVisibility(
            visible = showNowPlaying && playback.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            val current = playback.currentTrack
            if (current != null) {
                val isLiked = likedTracks.any { it.trackId == current.id }
                val offset = localOffsets[current.id] ?: current.lyricsOffsetMs ?: 0L
                NowPlayingSheet(
                    playback = playback,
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
                    onAdjustOffset = { viewModel.adjustLyricsOffset(current, it) },
                    onSubmitComment = viewModel::submitComment,
                )
            }
        }

        if (showUpdateDialog) {
            UpdateManagerDialog(
                profile = userProfile,
                networkStatus = networkStatus,
                latestRelease = latestRelease,
                syncedCommitSha = syncedCommitSha,
                updateProgress = updateProgress,
                onDismiss = { viewModel.setShowUpdateDialog(false) },
                onToggleDataSaver = viewModel::updateNetworkPolicy,
                onApplyPatch = viewModel::applyDeltaPatch,
                onSignOut = onSignOut,
            )
        }
    }
}
