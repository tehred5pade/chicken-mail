package com.chicken.mail

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chicken.mail.data.remote.GoogleOAuthHelper
import com.chicken.mail.data.remote.PkceSession
import com.chicken.mail.notifications.ChickenNotificationManager
import com.chicken.mail.ui.components.AccountColorOptions
import com.chicken.mail.ui.screens.AddAccountScreen
import com.chicken.mail.ui.screens.ChatThreadScreen
import com.chicken.mail.ui.screens.ComposeScreen
import com.chicken.mail.ui.screens.InboxScreen
import com.chicken.mail.ui.screens.SettingsScreen
import com.chicken.mail.ui.theme.ChickenTheme
import com.chicken.mail.ui.viewmodel.MailViewModel
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class GoogleAuthUiState(
    val isAuthorizing: Boolean = false,
    val setupErrorDetail: String? = null,
    val connectedSuccess: Boolean = false
)

class MainActivity : ComponentActivity() {

    private val viewModel: MailViewModel by viewModels()
    private val pendingDeepLinkThreadId = MutableStateFlow<String?>(null)
    private val pendingOpenCompose = MutableStateFlow(false)
    private val googleAuthState = MutableStateFlow(GoogleAuthUiState())

    private var pendingGoogleAccountEmail: String? = null
    private var activePkceSession: PkceSession? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled cleanly before posting notifications */ }

    private val googleAccountPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val chosenEmail = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            pendingGoogleAccountEmail = chosenEmail
            authorizeGmailViaPlayServices(chosenEmail)
        } else {
            googleAuthState.value = GoogleAuthUiState(isAuthorizing = false)
        }
    }

    private val googleAuthResolutionLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            googleAuthState.value = GoogleAuthUiState(isAuthorizing = false)
            return@registerForActivityResult
        }
        try {
            val authResult = Identity.getAuthorizationClient(this)
                .getAuthorizationResultFromIntent(result.data)
            completePlayServicesAuthorization(authResult)
        } catch (e: ApiException) {
            handleGoogleAuthFailure(e)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        requestNotificationPermissionIfNeeded()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val updateState by viewModel.updateUiState.collectAsStateWithLifecycle()
            val deepLinkThread by pendingDeepLinkThreadId.collectAsStateWithLifecycle()
            val openComposeDeepLink by pendingOpenCompose.collectAsStateWithLifecycle()
            val authUiState by googleAuthState.collectAsStateWithLifecycle()
            val navController = rememberNavController()

            LaunchedEffect(deepLinkThread) {
                val target = deepLinkThread ?: return@LaunchedEffect
                pendingDeepLinkThreadId.value = null
                navController.navigate("thread/$target")
            }

            LaunchedEffect(openComposeDeepLink) {
                if (openComposeDeepLink) {
                    pendingOpenCompose.value = false
                    navController.navigate("compose")
                }
            }

            ChickenTheme(
                dynamicColor = settings.dynamicMaterialYouColor,
                amoledBlack = settings.amoledBlackDarkTheme
            ) {
                NavHost(
                    navController = navController,
                    startDestination = "inbox"
                ) {
                    composable("inbox") {
                        InboxScreen(
                            viewModel = viewModel,
                            onOpenThread = { threadId -> navController.navigate("thread/$threadId") },
                            onOpenScreener = { navController.navigate("screener") },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenAddAccount = { navController.navigate("add_account") },
                            onOpenCompose = { navController.navigate("compose") }
                        )
                    }

                    composable("screener") {
                        com.chicken.mail.ui.screens.ScreenerScreen(
                            viewModel = viewModel,
                            onOpenThread = { threadId -> navController.navigate("thread/$threadId") },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = "thread/{threadId}",
                        arguments = listOf(navArgument("threadId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val threadId = backStackEntry.arguments?.getString("threadId").orEmpty()
                        ChatThreadScreen(
                            threadId = threadId,
                            viewModel = viewModel,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable("compose") {
                        ComposeScreen(
                            viewModel = viewModel,
                            onNavigateBack = { navController.popBackStack() },
                            onSentOpenThread = { newThreadId ->
                                navController.popBackStack()
                                navController.navigate("thread/$newThreadId")
                            }
                        )
                    }

                    composable("add_account") {
                        LaunchedEffect(authUiState.connectedSuccess) {
                            if (authUiState.connectedSuccess) {
                                googleAuthState.value = GoogleAuthUiState()
                                navController.popBackStack()
                            }
                        }

                        AddAccountScreen(
                            viewModel = viewModel,
                            googleAuthState = authUiState,
                            onLaunchGoogleSignIn = { launchGoogleSignIn() },
                            onDismissGoogleSetupError = {
                                googleAuthState.value = googleAuthState.value.copy(setupErrorDetail = null)
                            },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable("settings") {
                        SettingsScreen(
                            viewModel = viewModel,
                            onRequestNotificationPermission = { requestNotificationPermissionIfNeeded() },
                            onAddAccount = { navController.navigate("add_account") },
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }
                }

                com.chicken.mail.ui.components.UpdateAvailableDialog(
                    state = updateState,
                    onDownloadAndInstall = {
                        viewModel.downloadAndInstallUpdate { installIntent ->
                            runCatching { startActivity(installIntent) }
                        }
                    },
                    onDismiss = viewModel::dismissUpdateDialog
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // If user backed out of Chrome Custom Tab without completing OAuth, reset spinner
        if (activePkceSession != null && googleAuthState.value.isAuthorizing && intent?.data?.path != "/oauth2redirect") {
            googleAuthState.value = googleAuthState.value.copy(isAuthorizing = false)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val dataUri = intent?.data
        if (dataUri != null && dataUri.path == "/oauth2redirect") {
            handlePkceRedirectCallback(dataUri)
            return
        }

        if (intent?.getBooleanExtra(ChickenNotificationManager.EXTRA_OPEN_UPDATE_DIALOG, false) == true) {
            viewModel.openUpdateDialog()
            return
        }

        if (intent?.getBooleanExtra(com.chicken.mail.widget.ChickenInboxWidgetProvider.EXTRA_OPEN_COMPOSE, false) == true) {
            pendingOpenCompose.value = true
            return
        }

        val threadId = intent?.getStringExtra(ChickenNotificationManager.EXTRA_THREAD_ID)
        if (!threadId.isNullOrBlank()) {
            pendingDeepLinkThreadId.value = threadId
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /**
     * Thunderbird-style Google Login:
     * 1. When a Google OAuth Android Client ID is baked into the APK (BuildConfig.GMAIL_OAUTH_CLIENT_ID),
     *    opens Chrome Custom Tabs with OAuth 2.0 + PKCE for real refresh_tokens on ANY Android device.
     * 2. Otherwise falls back to Google Identity AuthorizationClient (and shows clear setup info if unconfigured).
     */
    private fun launchGoogleSignIn() {
        val bakedClientId = BuildConfig.GMAIL_OAUTH_CLIENT_ID.trim()
        if (bakedClientId.isNotBlank()) {
            launchBrowserPkceOAuth(bakedClientId)
        } else {
            launchPlayServicesAuthorization()
        }
    }

    private fun launchBrowserPkceOAuth(clientId: String) {
        val app = application as ChickenApp
        val session = app.oauthPkceClient.createPkceSession(clientId)
        activePkceSession = session
        googleAuthState.value = GoogleAuthUiState(isAuthorizing = true)

        runCatching {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabs.launchUrl(this, session.authorizationUrl)
        }.onFailure {
            // Fallback to default browser if Chrome Custom Tabs provider isn't installed
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, session.authorizationUrl))
            }.onFailure { err ->
                activePkceSession = null
                googleAuthState.value = GoogleAuthUiState(
                    isAuthorizing = false,
                    setupErrorDetail = "Could not open browser for Google Sign-In: ${err.localizedMessage}"
                )
            }
        }
    }

    private fun handlePkceRedirectCallback(uri: Uri) {
        val session = activePkceSession
        activePkceSession = null

        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            val desc = uri.getQueryParameter("error_description").orEmpty()
            googleAuthState.value = GoogleAuthUiState(
                isAuthorizing = false,
                setupErrorDetail = if (error == "access_denied") null else "Google OAuth error ($error): $desc"
            )
            return
        }

        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        if (session == null || code.isNullOrBlank() || state != session.state) {
            googleAuthState.value = GoogleAuthUiState(
                isAuthorizing = false,
                setupErrorDetail = "Invalid or expired OAuth callback. Please tap Continue with Google again."
            )
            return
        }

        googleAuthState.value = GoogleAuthUiState(isAuthorizing = true)
        val app = application as ChickenApp
        lifecycleScope.launch {
            val tokenResult = app.oauthPkceClient.exchangeCodeForTokens(session, code)
            tokenResult.onFailure { err ->
                googleAuthState.value = GoogleAuthUiState(
                    isAuthorizing = false,
                    setupErrorDetail = err.localizedMessage ?: "Failed to exchange Google OAuth code."
                )
                return@launch
            }

            val tokens = tokenResult.getOrThrow()
            val email = app.gmailApiClient.fetchProfileEmail(tokens.accessToken).getOrElse { err ->
                googleAuthState.value = GoogleAuthUiState(
                    isAuthorizing = false,
                    setupErrorDetail = "Signed in, but Gmail API lookup failed (${err.localizedMessage}). Verify the Gmail API is enabled in Google Cloud."
                )
                return@launch
            }

            val existingCount = viewModel.accounts.value.size
            val badgeColor = AccountColorOptions[existingCount % AccountColorOptions.size]
            val displayName = email.substringBefore("@").replaceFirstChar { it.uppercase() }

            viewModel.addGmailOAuthAccount(
                displayName = displayName,
                email = email,
                accessToken = tokens.accessToken,
                refreshToken = tokens.refreshToken,
                oauthClientId = session.clientId,
                colorHex = badgeColor
            )
            googleAuthState.value = GoogleAuthUiState(isAuthorizing = false, connectedSuccess = true)
        }
    }

    private fun launchPlayServicesAuthorization() {
        googleAuthState.value = GoogleAuthUiState(isAuthorizing = true)
        val pickerIntent = AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf("com.google"),
            null,
            null,
            null,
            null
        )
        runCatching {
            googleAccountPickerLauncher.launch(pickerIntent)
        }.onFailure {
            pendingGoogleAccountEmail = null
            authorizeGmailViaPlayServices(null)
        }
    }

    private fun authorizeGmailViaPlayServices(accountEmail: String?) {
        val request = GoogleOAuthHelper.buildAuthorizationRequest(accountEmail)
        Identity.getAuthorizationClient(this)
            .authorize(request)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val intentSender = authResult.pendingIntent?.intentSender
                    if (intentSender != null) {
                        googleAuthResolutionLauncher.launch(
                            IntentSenderRequest.Builder(intentSender).build()
                        )
                    } else {
                        googleAuthState.value = GoogleAuthUiState(
                            isAuthorizing = false,
                            setupErrorDetail = "Google authorization required consent, but no prompt was returned."
                        )
                    }
                } else {
                    completePlayServicesAuthorization(authResult)
                }
            }
            .addOnFailureListener { exc -> handleGoogleAuthFailure(exc) }
    }

    private fun completePlayServicesAuthorization(authResult: AuthorizationResult) {
        val accessToken = authResult.accessToken
        if (accessToken.isNullOrBlank()) {
            googleAuthState.value = GoogleAuthUiState(
                isAuthorizing = false,
                setupErrorDetail = "Google did not return an OAuth access token. Ensure the Gmail API is enabled and your account is listed as a Test User."
            )
            return
        }

        val app = application as ChickenApp
        lifecycleScope.launch {
            val profileEmail = app.gmailApiClient.fetchProfileEmail(accessToken)
                .getOrNull()
                ?: pendingGoogleAccountEmail

            if (profileEmail.isNullOrBlank()) {
                googleAuthState.value = GoogleAuthUiState(
                    isAuthorizing = false,
                    setupErrorDetail = "Authorized, but Gmail API profile lookup failed. Verify Gmail API is enabled in Google Cloud."
                )
                return@launch
            }

            val existingCount = viewModel.accounts.value.size
            val badgeColor = AccountColorOptions[existingCount % AccountColorOptions.size]
            val displayName = profileEmail.substringBefore("@").replaceFirstChar { it.uppercase() }

            viewModel.addGmailOAuthAccount(
                displayName = displayName,
                email = profileEmail,
                accessToken = accessToken,
                colorHex = badgeColor
            )
            googleAuthState.value = GoogleAuthUiState(isAuthorizing = false, connectedSuccess = true)
        }
    }

    private fun handleGoogleAuthFailure(exc: Exception) {
        val statusCode = (exc as? ApiException)?.statusCode
        val detail = when (statusCode) {
            10 -> "No Google Cloud OAuth 2.0 Android Client ID is baked into this APK yet (code 10). Create an Android OAuth Client ID with the package name and SHA-1 below so we can bake it into Chicken."
            16 -> "Sign-in was canceled."
            else -> "Google authorization failed${statusCode?.let { " (code $it)" } ?: ""}: ${exc.localizedMessage ?: "Unknown error"}"
        }
        googleAuthState.value = GoogleAuthUiState(
            isAuthorizing = false,
            setupErrorDetail = if (statusCode == 16) null else detail
        )
    }
}
