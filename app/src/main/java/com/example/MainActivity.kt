package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.FirebaseProfileRepository
import com.example.data.GoogleSignInButton
import com.example.data.LocalProfileStore
import com.example.data.attemptAutoSignIn
import com.example.data.authStateFlow
import com.example.data.isFirebaseAvailable
import com.example.data.signOut
import com.example.model.CatProfile
import com.example.model.RoundPhase
import com.example.model.StageId
import com.example.model.UserProfile
import com.example.network.NsdDiscoveryManager
import com.example.ui.screens.CatStudioScreen
import com.example.ui.screens.GameArenaScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.JoinWifiScreen
import com.example.ui.screens.LobbyRoomScreen
import com.example.ui.theme.BerryCoral
import com.example.ui.theme.CATchUPTheme
import com.example.ui.theme.DeepPlumInk
import com.example.viewmodel.GameMatchViewModel
import com.example.viewmodel.MatchMode
import com.example.viewmodel.ProfileViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_CAT_STUDIO = "cat_studio"
private const val ROUTE_JOIN_WIFI = "join_wifi"
private const val ROUTE_LOBBY = "lobby"
private const val ROUTE_ARENA = "arena"

class GuestProfileViewModel(
    private val localStore: LocalProfileStore,
) : ViewModel() {
    val userProfile: StateFlow<UserProfile?> = localStore.guestProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UserProfile(displayName = "WhiskerGuest"))

    val cats: StateFlow<List<CatProfile>> = localStore.guestCats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), listOf(CatProfile.PRESET_CATS.first()))

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun saveCat(cat: CatProfile) {
        viewModelScope.launch {
            localStore.saveCat(cat, activate = true)
            _statusBanner.value = "${cat.name.ifBlank { "Mochi" }} saved locally!"
        }
    }

    fun activateCat(catId: String) {
        viewModelScope.launch { localStore.setActiveCat(catId) }
    }

    fun deleteCat(catId: String) {
        viewModelScope.launch {
            localStore.deleteCat(catId)
            _statusBanner.value = "Cat removed from local studio."
        }
    }

    fun recordMatchOutcome(won: Boolean, coins: Int, trapKills: Int) {
        viewModelScope.launch {
            localStore.recordMatchOutcome(won, coins, trapKills)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
        setContent {
            CATchUPTheme {
                CATchUPApp()
            }
        }
    }
}

@Composable
fun CATchUPApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseEnabled = remember(context) { isFirebaseAvailable(context) }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember(firebaseEnabled) { if (firebaseEnabled) Firebase.auth else null }
    val authFlow = remember(auth) { auth?.authStateFlow() ?: flowOf<FirebaseUser?>(null) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)

    LaunchedEffect(firebaseEnabled) {
        if (firebaseEnabled) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    val user = currentUser
    val sessionKey = user?.uid ?: "guest_local"

    key(sessionKey) {
        if (user != null) {
            AuthenticatedPlayFlow(
                currentUserId = user.uid,
                displayName = user.displayName ?: "WhiskerAce",
                onSignOut = { signOut(credentialManager, scope) },
            )
        } else {
            GuestPlayFlow(cloudSyncAvailable = firebaseEnabled)
        }
    }
}

@Composable
private fun GuestPlayFlow(cloudSyncAvailable: Boolean) {
    val guestViewModel: GuestProfileViewModel = viewModel(
        key = "guest_local",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                GuestProfileViewModel(LocalProfileStore(app))
            }
        },
    )
    val matchViewModel: GameMatchViewModel = viewModel(
        key = "guest_local_match",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                GameMatchViewModel(
                    profileRepo = null,
                    nsdManager = NsdDiscoveryManager(app),
                    currentUserId = "guest_local",
                    displayName = "WhiskerGuest",
                )
            }
        },
    )

    val userProfile by guestViewModel.userProfile.collectAsStateWithLifecycle()
    val savedCats by guestViewModel.cats.collectAsStateWithLifecycle()
    val statusBanner by guestViewModel.statusBanner.collectAsStateWithLifecycle()

    var showGoogleSignInDialog by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    if (showGoogleSignInDialog) {
        AlertDialog(
            onDismissRequest = { showGoogleSignInDialog = false },
            title = {
                Text(
                    text = "Optional Google Cloud Sync",
                    style = MaterialTheme.typography.headlineMedium,
                    color = DeepPlumInk,
                )
            },
            text = {
                Column {
                    if (cloudSyncAvailable) {
                        Text(
                            text = "Sign in with Google to back up your custom cats and trophies across devices, or continue playing locally without an account.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        GoogleSignInButton(
                            onAuthSuccess = {
                                signInError = null
                                showGoogleSignInDialog = false
                            },
                            onAuthError = { msg -> signInError = msg },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (signInError != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = signInError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = BerryCoral,
                            )
                        }
                    } else {
                        Text(
                            text = "Cloud sync is disabled in this local build because google-services.json is not configured. Local Cat Studio and Wi-Fi multiplayer still work offline!",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGoogleSignInDialog = false }) {
                    Text("Keep Playing Offline")
                }
            },
        )
    }

    CATchUPNavigationHost(
        userProfile = userProfile,
        savedCats = savedCats,
        statusBanner = statusBanner,
        isSignedIn = false,
        matchViewModel = matchViewModel,
        onSaveCat = { guestViewModel.saveCat(it) },
        onSelectCat = { guestViewModel.activateCat(it.id) },
        onDeleteCat = { guestViewModel.deleteCat(it) },
        onClearBanner = { guestViewModel.clearBanner() },
        onRecordOutcome = { won, coins, kills -> guestViewModel.recordMatchOutcome(won, coins, kills) },
        onOpenSignIn = {
            signInError = null
            showGoogleSignInDialog = true
        },
        onSignOut = {},
    )
}

@Composable
private fun AuthenticatedPlayFlow(
    currentUserId: String,
    displayName: String,
    onSignOut: () -> Unit,
) {
    val profileViewModel: ProfileViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ProfileViewModel(
                    repository = FirebaseProfileRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                )
            }
        },
    )

    val matchViewModel: GameMatchViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                GameMatchViewModel(
                    profileRepo = FirebaseProfileRepository(db),
                    nsdManager = NsdDiscoveryManager(app),
                    currentUserId = currentUserId,
                    displayName = displayName,
                )
            }
        },
    )

    val userState by profileViewModel.userProfileState.collectAsStateWithLifecycle()
    val catsState by profileViewModel.catsState.collectAsStateWithLifecycle()
    val statusBanner by profileViewModel.statusBanner.collectAsStateWithLifecycle()

    val userProfile = (userState as? UiState.Success)?.data
    val savedCats = (catsState as? UiState.Success)?.data.orEmpty()

    CATchUPNavigationHost(
        userProfile = userProfile,
        savedCats = savedCats,
        statusBanner = statusBanner,
        isSignedIn = true,
        matchViewModel = matchViewModel,
        onSaveCat = { profileViewModel.saveCat(it, activate = true) },
        onSelectCat = { profileViewModel.activateCat(it.id) },
        onDeleteCat = { profileViewModel.deleteCat(it) },
        onClearBanner = { profileViewModel.clearBanner() },
        onRecordOutcome = { won, coins, kills -> profileViewModel.recordMatchOutcome(won, coins, kills) },
        onOpenSignIn = {},
        onSignOut = onSignOut,
    )
}

@Composable
private fun CATchUPNavigationHost(
    userProfile: UserProfile?,
    savedCats: List<CatProfile>,
    statusBanner: String?,
    isSignedIn: Boolean,
    matchViewModel: GameMatchViewModel,
    onSaveCat: (CatProfile) -> Unit,
    onSelectCat: (CatProfile) -> Unit,
    onDeleteCat: (String) -> Unit,
    onClearBanner: () -> Unit,
    onRecordOutcome: (won: Boolean, coins: Int, trapKills: Int) -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    val matchState by matchViewModel.uiState.collectAsStateWithLifecycle()
    val discoveredRooms by matchViewModel.discoveredRooms.collectAsStateWithLifecycle()
    val isScanningWifi by matchViewModel.isScanningWifi.collectAsStateWithLifecycle()

    val activeCat = remember(savedCats, userProfile?.activeCatId) {
        savedCats.firstOrNull { it.id == userProfile?.activeCatId }
            ?: savedCats.firstOrNull()
            ?: CatProfile.PRESET_CATS.first()
    }

    val navController = rememberNavController()
    var showSoloStageDialog by remember { mutableStateOf(false) }

    LaunchedEffect(matchState.phase, matchState.mode) {
        val currentRoute = navController.currentBackStackEntry?.destination?.route
        if (matchState.mode != MatchMode.NONE &&
            matchState.phase != RoundPhase.LOBBY &&
            currentRoute != ROUTE_ARENA
        ) {
            navController.navigate(ROUTE_ARENA) {
                launchSingleTop = true
            }
        } else if (matchState.mode == MatchMode.WIFI_CLIENT &&
            !matchState.isConnecting &&
            matchState.players.isNotEmpty() &&
            matchState.phase == RoundPhase.LOBBY &&
            currentRoute == ROUTE_JOIN_WIFI
        ) {
            navController.navigate(ROUTE_LOBBY) {
                launchSingleTop = true
            }
        }
    }

    if (showSoloStageDialog) {
        AlertDialog(
            onDismissRequest = { showSoloStageDialog = false },
            title = { Text("Choose Stage", style = MaterialTheme.typography.headlineMedium, color = DeepPlumInk) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StageId.entries.forEach { stage ->
                        Surface(
                            onClick = {
                                showSoloStageDialog = false
                                matchViewModel.startSoloWithBots(activeCat, stage)
                                navController.navigate(ROUTE_ARENA) { launchSingleTop = true }
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(stage.title, style = MaterialTheme.typography.titleMedium, color = DeepPlumInk)
                                Text(stage.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSoloStageDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
    ) {
        composable(ROUTE_HOME) {
            HomeScreen(
                userProfile = userProfile,
                activeCat = activeCat,
                isSignedIn = isSignedIn,
                onHostWifi = {
                    matchViewModel.hostWifiLobby(activeCat, StageId.YARN_MEADOW)
                    navController.navigate(ROUTE_LOBBY) { launchSingleTop = true }
                },
                onJoinWifi = {
                    navController.navigate(ROUTE_JOIN_WIFI) { launchSingleTop = true }
                },
                onPlayBots = { showSoloStageDialog = true },
                onOpenCatStudio = {
                    navController.navigate(ROUTE_CAT_STUDIO) { launchSingleTop = true }
                },
                onOpenSignIn = onOpenSignIn,
                onSignOut = {
                    matchViewModel.leaveMatch()
                    onSignOut()
                },
            )
        }

        composable(ROUTE_CAT_STUDIO) {
            CatStudioScreen(
                savedCats = savedCats,
                activeCat = activeCat,
                statusBanner = statusBanner,
                onSaveCat = onSaveCat,
                onSelectCat = onSelectCat,
                onDeleteCat = onDeleteCat,
                onClearBanner = onClearBanner,
                onBack = { navController.popBackStack() },
            )
        }

        composable(ROUTE_JOIN_WIFI) {
            JoinWifiScreen(
                uiState = matchState,
                discoveredRooms = discoveredRooms,
                isScanning = isScanningWifi,
                onRefreshScan = { matchViewModel.startWifiDiscovery() },
                onStopScan = { matchViewModel.stopWifiDiscovery() },
                onJoinRoomCode = { code -> matchViewModel.joinByRoomCode(code, activeCat) },
                onJoinDirectIp = { ip, port -> matchViewModel.joinByDirectIp(ip, port, activeCat) },
                onJoinDiscovered = { room ->
                    matchViewModel.joinDiscoveredRoom(room, activeCat)
                    navController.navigate(ROUTE_LOBBY) { launchSingleTop = true }
                },
                onClearError = { matchViewModel.clearLobbyError() },
                onBack = {
                    matchViewModel.leaveMatch()
                    navController.popBackStack()
                },
            )
        }

        composable(ROUTE_LOBBY) {
            LobbyRoomScreen(
                uiState = matchState,
                onSelectStage = { stage -> matchViewModel.setLobbyStage(stage) },
                onToggleBots = { enabled -> matchViewModel.toggleFillWithBots(enabled) },
                onStartMatch = { matchViewModel.beginMatch() },
                onLeaveLobby = {
                    matchViewModel.leaveMatch()
                    navController.popBackStack(ROUTE_HOME, inclusive = false)
                },
            )
        }

        composable(ROUTE_ARENA) {
            GameArenaScreen(
                uiState = matchState,
                onMoveInput = { mx, down -> matchViewModel.updateLocalInput(moveX = mx, downHeld = down) },
                onJumpChanged = { held -> matchViewModel.updateLocalInput(jumpHeld = held) },
                onSprintChanged = { held -> matchViewModel.updateLocalInput(sprintHeld = held) },
                onPickPiece = { piece -> matchViewModel.pickPartyBoxPiece(piece) },
                onBuildMove = { dx, dy -> matchViewModel.moveBuildCursor(dx, dy) },
                onBuildGridTap = { gx, gy ->
                    matchViewModel.setBuildCursorAt(gx, gy)
                    matchViewModel.confirmPlacePiece()
                },
                onBuildRotate = { matchViewModel.rotateBuildPiece() },
                onBuildPlace = { matchViewModel.confirmPlacePiece() },
                onAdvanceScoreTally = { matchViewModel.advanceFromScoreTally() },
                onPlayAgain = { matchViewModel.playAgain() },
                onMatchFinishedStats = { won, coins, kills ->
                    matchViewModel.markMatchStatsRecorded()
                    onRecordOutcome(won, coins, kills)
                },
                onExitMatch = {
                    matchViewModel.leaveMatch()
                    navController.popBackStack(ROUTE_HOME, inclusive = false)
                },
            )
        }
    }
}
