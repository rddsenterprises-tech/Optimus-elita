package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.CompanionScreen
import com.example.ui.screens.PhoneHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.viewmodel.AssistantViewModel
import kotlinx.coroutines.launch

object AssistantRoutes {
    const val COMPANION = "companion"
    const val VISION = "vision"
    const val PHONE_HUB = "phone_hub"
    const val SETTINGS = "settings"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavDestinationItem(
        route = AssistantRoutes.COMPANION,
        labelRes = R.string.nav_companion,
        selectedIcon = Icons.Filled.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_tab_companion"
    ),
    NavDestinationItem(
        route = AssistantRoutes.VISION,
        labelRes = R.string.nav_vision,
        selectedIcon = Icons.Filled.Visibility,
        unselectedIcon = Icons.Outlined.Visibility,
        testTag = "nav_tab_vision"
    ),
    NavDestinationItem(
        route = AssistantRoutes.PHONE_HUB,
        labelRes = R.string.nav_phone_hub,
        selectedIcon = Icons.Filled.PhoneAndroid,
        unselectedIcon = Icons.Outlined.PhoneAndroid,
        testTag = "nav_tab_phone_hub"
    ),
    NavDestinationItem(
        route = AssistantRoutes.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_settings"
    )
)

@Composable
fun AssistantNavHost(
    viewModel: AssistantViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val aiTurnState by viewModel.aiTurnState.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceEngine.partialTranscript.collectAsStateWithLifecycle()
    val isFlashlightOn by viewModel.isFlashlightOn.collectAsStateWithLifecycle()
    val isWebSearching by viewModel.isWebSearching.collectAsStateWithLifecycle()
    val webResults by viewModel.webResults.collectAsStateWithLifecycle()
    val webStatusMessage by viewModel.webStatusMessage.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AssistantRoutes.COMPANION

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navigateToVisionEvents.collect {
            navigateToTab(AssistantRoutes.VISION)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.voiceEngine.startListening(
                onResult = { spoken -> viewModel.sendMessage(spoken) },
                onError = { err -> coroutineScope.launch { snackbarHostState.showSnackbar(err) } }
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Optimus Elita",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        },
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AssistantRoutes.COMPANION,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        composable(AssistantRoutes.COMPANION) {
                            CompanionScreen(
                                preferences = preferences,
                                telemetry = telemetry,
                                messages = messages,
                                aiTurnState = aiTurnState,
                                isSpeaking = isSpeaking,
                                isListening = isListening,
                                partialTranscript = partialTranscript,
                                deserializeSources = viewModel::deserializeSources,
                                onSwitchPersona = viewModel::switchPersona,
                                onToggleAutoSpeak = {
                                    viewModel.setAutoSpeak(!preferences.autoSpeakReplies)
                                },
                                onStopSpeaking = { viewModel.voiceEngine.stopSpeaking() },
                                onSpeakText = { text, persona ->
                                    viewModel.speakWithCurrentSettings(text, persona)
                                },
                                onSendMessage = { text, uri ->
                                    viewModel.sendMessage(text, attachedImageUri = uri)
                                },
                                onStartVoiceInput = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        viewModel.voiceEngine.startListening(
                                            onResult = { spoken -> viewModel.sendMessage(spoken) },
                                            onError = { err ->
                                                coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                                            }
                                        )
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                onStopVoiceInput = { viewModel.voiceEngine.stopListening() },
                                onOpenVisionTab = { navigateToTab(AssistantRoutes.VISION) },
                                onDismissError = viewModel::dismissError,
                                onShowMessage = { msg ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }

                        composable(AssistantRoutes.VISION) {
                            VisionScreen(
                                activePersona = preferences.activePersona,
                                visionState = visionState,
                                onAnalyzeFrame = viewModel::analyzeCameraEnvironment,
                                onSpeakText = { text, persona ->
                                    viewModel.speakWithCurrentSettings(text, persona)
                                },
                                onContinueInChat = { navigateToTab(AssistantRoutes.COMPANION) }
                            )
                        }

                        composable(AssistantRoutes.PHONE_HUB) {
                            PhoneHubScreen(
                                activePersona = preferences.activePersona,
                                telemetry = telemetry,
                                isFlashlightOn = isFlashlightOn,
                                isWebSearching = isWebSearching,
                                webResults = webResults,
                                webStatusMessage = webStatusMessage,
                                notes = notes,
                                actionLogs = actionLogs,
                                onExecutePhoneAction = viewModel::executeDirectPhoneAction,
                                onSearchWeb = viewModel::searchLiveWebDirect,
                                onAskCompanionAboutWeb = { prompt ->
                                    viewModel.sendMessage(prompt)
                                    navigateToTab(AssistantRoutes.COMPANION)
                                },
                                onAddNote = viewModel::addManualNote,
                                onDeleteNote = viewModel::deleteNote
                            )
                        }

                        composable(AssistantRoutes.SETTINGS) {
                            SettingsScreen(
                                preferences = preferences,
                                onSwitchPersona = viewModel::switchPersona,
                                onUpdateUserName = { name ->
                                    viewModel.updateUserName(name)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Saved! They'll call you $name.")
                                    }
                                },
                                onSetAutoSpeak = viewModel::setAutoSpeak,
                                onSetLiveInternet = viewModel::setLiveInternet,
                                onSetElitaPitch = viewModel::setElitaPitch,
                                onSetOptimusPitch = viewModel::setOptimusPitch,
                                onSetSpeechRate = viewModel::setSpeechRate,
                                onTestVoice = viewModel::testPersonaVoice,
                                onClearChat = {
                                    viewModel.clearChatHistory()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Conversation cleared.")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
