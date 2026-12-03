package com.hurry.voicechat

import android.app.Activity
import android.content.ContextWrapper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import coil3.compose.AsyncImage
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.tasks.Tasks
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val HURRY_API_BASE = "https://zyora-server-emo9.onrender.com"
private const val AUTH_API_BASE = "https://zyora-server-emo9.onrender.com"
private const val PRIVACY_POLICY_URL = "https://khaiwilsan676-alt.github.io/Khai-dev/privacy-policy.html"
private const val LOGIN_BG_IMAGE = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/1796221810833.png"
private const val BAN_PILL_MESSAGE = "You Account have been banned for Breaking App rules and Policy Any Issue contact With App official"
private const val CANCEL_PILL_MESSAGE = "Login Cancel by user"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NativeLoginScreen(onLoginSuccess: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf("welcome") }
    var accountTab by remember { mutableStateOf("uid") }
    var userId by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var googleLoading by remember { mutableStateOf(false) }
    var showDeviceRegisteredDialog by remember { mutableStateOf(false) }
    var registeredDeviceAccountId by remember { mutableStateOf("") }
    var registeredDeviceEmail by remember { mutableStateOf("") }
    var registeredDeviceMethod by remember { mutableStateOf("Google") }
    var error by remember { mutableStateOf("") }
    var showPrivacyPolicy by remember { mutableStateOf(false) }

    var pendingLoginAction by remember { mutableStateOf<String?>(null) }

    var showBanPill by remember { mutableStateOf(false) }
    var banPillNonce by remember { mutableIntStateOf(0) }
    var showCancelPill by remember { mutableStateOf(false) }
    var cancelPillNonce by remember { mutableIntStateOf(0) }
    var cachedDeviceBanned by remember { mutableStateOf<Boolean?>(null) }
    val initialBanCheckDeferred = remember { CompletableDeferred<Boolean>() }

    fun triggerBanPill() {
        error = ""
        showCancelPill = false
        banPillNonce++
    }

    fun triggerCancelPill() {
        error = ""
        showBanPill = false
        cancelPillNonce++
    }

    LaunchedEffect(banPillNonce) {
        if (banPillNonce > 0) {
            showBanPill = true
            delay(5000L)
            showBanPill = false
        }
    }

    LaunchedEffect(cancelPillNonce) {
        if (cancelPillNonce > 0) {
            showCancelPill = true
            delay(3000L)
            showCancelPill = false
        }
    }

    // Pre-check device/saved-account ban status & pre-warm server on screen open
    LaunchedEffect(Unit) {
        val banned = withContext(Dispatchers.IO) {
            checkPreLoginBan(context)
        }
        cachedDeviceBanned = banned
        if (!initialBanCheckDeferred.isCompleted) {
            initialBanCheckDeferred.complete(banned)
        }
    }

    val legacyGoogleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK || result.data == null) {
            googleLoading = false
            loading = false
            triggerCancelPill()
        } else {
            scope.launch {
                loading = true
                googleLoading = true
                error = ""
                try {
                    val (user, deviceLock, existingProfile) = withContext(Dispatchers.IO) {
                        val signedInUser = legacyGoogleBackendSignIn(context, result.data!!)
                        val (lock, profile) = coroutineScope {
                            val lockDeferred = async {
                                if (isOfficialAuthUser(signedInUser)) JSONObject().put("allowed", true)
                                else verifyDeviceGoogleAccount(signedInUser, context)
                            }
                            val profileDeferred = async {
                                fetchExistingUserProfile(signedInUser.optString("localId"))
                            }
                            lockDeferred.await() to profileDeferred.await()
                        }
                        Triple(signedInUser, lock, profile)
                    }
                    if (!deviceLock.optBoolean("allowed", false)) {
                        registeredDeviceAccountId = deviceLock.optString("registeredAccountId")
                        registeredDeviceEmail = deviceLock.optString("registeredEmail")
                        registeredDeviceMethod = deviceLock.optString("registeredMethod", "Google")
                        showDeviceRegisteredDialog = true
                        FirebaseAuth.getInstance().signOut()
                        return@launch
                    }
                    withContext(Dispatchers.IO) { syncHurryUser(user, context, existingProfile) }
                    if (!isOfficialAuthUser(user)) rememberRegisteredGoogleAccount(user, context)
                    context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE).edit()
                        .putString("uid", user.optString("localId"))
                        .putString("email", user.optString("email"))
                        .putString("idToken", user.optString("idToken"))
                        .remove("banReason")
                        .apply()
                    onLoginSuccess()
                } catch (t: Throwable) {
                    if (isBanError(t.message)) {
                        FirebaseAuth.getInstance().signOut()
                        cachedDeviceBanned = true
                        triggerBanPill()
                    } else if (isCancelError(t)) {
                        triggerCancelPill()
                    } else {
                        error = authErrorText(t.message ?: "Google sign-in failed. Please try again.")
                    }
                } finally {
                    googleLoading = false
                    loading = false
                }
            }
        }
    }

    fun startGoogleLogin() {
        if (loading || googleLoading) return
        error = ""
        if (cachedDeviceBanned == true) {
            triggerBanPill()
            scope.launch(Dispatchers.IO) {
                cachedDeviceBanned = checkPreLoginBan(context)
            }
            return
        }
        scope.launch {
            loading = true
            var launchingLegacy = false
            try {
                val isPreBanned = if (cachedDeviceBanned != null) {
                    cachedDeviceBanned == true
                } else {
                    googleLoading = true
                    val result = initialBanCheckDeferred.await()
                    googleLoading = false
                    result
                }
                if (isPreBanned) {
                    triggerBanPill()
                    return@launch
                }

                val user = googleBackendSignIn(context) {
                    googleLoading = true
                }
                val (deviceLock, existingProfile) = withContext(Dispatchers.IO) {
                    coroutineScope {
                        val lockDeferred = async {
                            if (isOfficialAuthUser(user)) JSONObject().put("allowed", true)
                            else verifyDeviceGoogleAccount(user, context)
                        }
                        val profileDeferred = async {
                            fetchExistingUserProfile(user.optString("localId"))
                        }
                        lockDeferred.await() to profileDeferred.await()
                    }
                }
                if (!deviceLock.optBoolean("allowed", false)) {
                    registeredDeviceAccountId = deviceLock.optString("registeredAccountId")
                    registeredDeviceEmail = deviceLock.optString("registeredEmail")
                    registeredDeviceMethod = deviceLock.optString("registeredMethod", "Google")
                    showDeviceRegisteredDialog = true
                    FirebaseAuth.getInstance().signOut()
                    return@launch
                }
                withContext(Dispatchers.IO) { syncHurryUser(user, context, existingProfile) }
                if (!isOfficialAuthUser(user)) rememberRegisteredGoogleAccount(user, context)
                context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE).edit()
                    .putString("uid", user.optString("localId"))
                    .putString("email", user.optString("email"))
                    .putString("idToken", user.optString("idToken"))
                    .remove("banReason")
                    .apply()
                onLoginSuccess()
            } catch (t: Throwable) {
                if (isCancelError(t)) {
                    triggerCancelPill()
                } else if (t is androidx.credentials.exceptions.NoCredentialException) {
                    launchingLegacy = true
                    val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestIdToken(context.getString(R.string.default_web_client_id))
                        .requestEmail()
                        .build()
                    legacyGoogleLauncher.launch(GoogleSignIn.getClient(context, options).signInIntent)
                } else if (isBanError(t.message)) {
                    FirebaseAuth.getInstance().signOut()
                    cachedDeviceBanned = true
                    triggerBanPill()
                } else {
                    error = authErrorText(t.message ?: "Google sign-in failed. Please try again.")
                }
            } finally {
                googleLoading = false
                if (!launchingLegacy) {
                    loading = false
                }
            }
        }
    }

    fun submitEmailAuth(create: Boolean) {
        if (loading) return
        scope.launch {
            loading = true
            error = ""
            try {
                val trimmedEmail = email.trim()
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(trimmedEmail).matches()) {
                    throw IllegalArgumentException("Please enter a valid email.")
                }
                if (password.length < 6) {
                    throw IllegalArgumentException("Password must be at least 6 characters long.")
                }
                var accountCreated = false
                val (user, deviceLock, existingProfile) = withContext(Dispatchers.IO) {
                    val signedInUser = try {
                        backendEmailAuth(context, trimmedEmail, password, false)
                    } catch (authError: Throwable) {
                        val missingAccount = authError is FirebaseAuthInvalidUserException ||
                            authError.message.orEmpty().let { message ->
                                message.contains("user-not-found", ignoreCase = true) ||
                                    message.contains("no user record", ignoreCase = true) ||
                                    message.contains("EMAIL_NOT_FOUND", ignoreCase = true)
                            }
                        if (!missingAccount) throw authError
                        accountCreated = true
                        backendEmailAuth(context, trimmedEmail, password, true)
                    }
                    val (lock, profile) = coroutineScope {
                        val lockDeferred = async {
                            if (isOfficialAuthUser(signedInUser)) JSONObject().put("allowed", true)
                            else verifyDeviceGoogleAccount(signedInUser, context, "Email/Password")
                        }
                        val profileDeferred = async {
                            fetchExistingUserProfile(signedInUser.optString("localId"))
                        }
                        lockDeferred.await() to profileDeferred.await()
                    }
                    Triple(signedInUser, lock, profile)
                }
                if (!deviceLock.optBoolean("allowed", false)) {
                    registeredDeviceAccountId = deviceLock.optString("registeredAccountId")
                    registeredDeviceEmail = deviceLock.optString("registeredEmail")
                    registeredDeviceMethod = deviceLock.optString("registeredMethod", "Google")
                    showDeviceRegisteredDialog = true
                    FirebaseAuth.getInstance().signOut()
                    return@launch
                }
                withContext(Dispatchers.IO) { syncHurryUser(user, context, existingProfile) }
                val authPrefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
                authPrefs.edit()
                    .putString("uid", user.optString("localId"))
                    .putString("email", user.optString("email", trimmedEmail))
                    .putString("idToken", user.optString("idToken"))
                    .remove("banReason")
                    .apply()
                if (accountCreated) {
                    authPrefs.edit()
                        .putBoolean("needsProfileSetup", true)
                        .putBoolean("profileSetupComplete", false)
                        .apply()
                }
                onLoginSuccess()
            } catch (t: Throwable) {
                if (isBanError(t.message)) {
                    FirebaseAuth.getInstance().signOut()
                    triggerBanPill()
                    return@launch
                }
                val authMessage = (t.message ?: "").lowercase()
                if (create && (authMessage.contains("already in use") ||
                        authMessage.contains("email-already-in-use") ||
                        authMessage.contains("email_exists"))) {
                    runCatching {
                        withContext(Dispatchers.IO) { lookupRegisteredEmailAccount(context, email.trim()) }
                    }.onSuccess { registered ->
                        if (registered.optBoolean("registered", false)) {
                            registeredDeviceAccountId = registered.optString("accountId")
                            registeredDeviceEmail = registered.optString("email", email.trim())
                            registeredDeviceMethod = "Email/Password"
                            showDeviceRegisteredDialog = true
                        } else {
                            error = authErrorText(t.message ?: "This email is already registered. Please log in.")
                        }
                    }.onFailure {
                        error = authErrorText(t.message ?: "This email is already registered. Please log in.")
                    }
                } else {
                    error = authErrorText(t.message ?: "Authentication failed. Please try again.")
                }
            } finally {
                loading = false
            }
        }
    }

    fun submitUidAuth() {
        if (loading) return
        scope.launch {
            loading = true
            error = ""
            try {
                val accountInput = userId.trim()
                if (accountInput.isEmpty()) throw IllegalArgumentException("Please enter a valid account.")
                if (password.length < 6) throw IllegalArgumentException("Password must be at least 6 characters long.")

                val user = withContext(Dispatchers.IO) {
                    val loginEmail = if (accountInput.matches(Regex("\\d{4,12}"))) {
                        lookupAccountEmail(accountInput)
                    } else accountInput
                    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(loginEmail).matches()) {
                        throw IllegalArgumentException("Enter a valid Zyora Account ID.")
                    }
                    FirebaseAuth.getInstance().signOut()
                    val signedInUser = backendEmailAuth(context, loginEmail, password, false)
                    syncHurryUser(signedInUser, context)
                    signedInUser
                }

                val authPrefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
                authPrefs.edit()
                    .putString("uid", user.optString("localId"))
                    .putString("email", user.optString("email", accountInput))
                    .putString("idToken", user.optString("idToken"))
                    .remove("banReason")
                    .apply()

                onLoginSuccess()
            } catch (t: Throwable) {
                if (isBanError(t.message)) {
                    FirebaseAuth.getInstance().signOut()
                    triggerBanPill()
                } else {
                    error = authErrorText(t.message ?: "Authentication failed. Please try again.")
                }
            } finally {
                loading = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        // Background Image only (Top logo & name removed)
        AsyncImage(
            model = LOGIN_BG_IMAGE,
            contentDescription = "Login Background",
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.fillMaxSize()
        )

        if (!showPrivacyPolicy) {
            // Pure White Bottom Sheet overlapping on top of background image
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Color.White)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (page == "welcome") {
                        Spacer(Modifier.height(8.dp))

                        // Google Button - Black Outline Only
                        OutlinedButton(
                            onClick = {
                                if (loading || googleLoading) return@OutlinedButton
                                error = ""
                                // If already known banned, show bottom pill immediately and do NOT open card/picker
                                if (cachedDeviceBanned == true) {
                                    triggerBanPill()
                                    scope.launch(Dispatchers.IO) {
                                        cachedDeviceBanned = checkPreLoginBan(context)
                                    }
                                    return@OutlinedButton
                                }
                                pendingLoginAction = "google"
                            },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, Color.Black),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                                disabledContainerColor = Color.White,
                                disabledContentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp)
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                GoogleLoginIcon(Modifier.size(23.dp).align(Alignment.CenterStart))
                                Text(
                                    "Google",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.Black,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Account Button - Same Black Outline Border + Black Outline Icon
                        OutlinedButton(
                            onClick = {
                                page = "account"
                                accountTab = "uid"
                                error = ""
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, Color.Black),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp)
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                SimpleUserOutlineIcon(Modifier.size(23.dp).align(Alignment.CenterStart))
                                Text(
                                    "Account",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.Black,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }

                        Spacer(Modifier.height(26.dp))

                        PolicyFooterText(onClick = { showPrivacyPolicy = true }, onWebClick = { uriHandler.openUri(PRIVACY_POLICY_URL) })
                    } else {
                        // Account Bottom Sheet (UID Login / Mail Login)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            BackChevronIcon(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(24.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        page = "welcome"
                                        userId = ""
                                        email = ""
                                        password = ""
                                        showPassword = false
                                        error = ""
                                    }
                            )

                            Row(
                                modifier = Modifier
                                    .width(248.dp)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(50))
                                    .border(1.dp, Color(0xFF4B5563), RoundedCornerShape(50))
                                    .background(Color.White)
                                    .padding(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(if (accountTab == "uid") Color(0xFF1A1A1A) else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            accountTab = "uid"
                                            error = ""
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "UID Login",
                                        color = if (accountTab == "uid") Color.White else Color(0xFF111827),
                                        fontSize = 14.sp,
                                        fontWeight = if (accountTab == "uid") FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(if (accountTab == "mail") Color(0xFF1A1A1A) else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            accountTab = "mail"
                                            error = ""
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Mail Login",
                                        color = if (accountTab == "mail") Color.White else Color(0xFF111827),
                                        fontSize = 14.sp,
                                        fontWeight = if (accountTab == "mail") FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))

                        if (accountTab == "uid") {
                            SheetAuthField(
                                label = "User ID",
                                value = userId,
                                onValueChange = { userId = it },
                                placeholder = "Please enter your user ID",
                                hideText = false,
                                keyboardType = KeyboardType.Number
                            )
                        } else {
                            SheetAuthField(
                                label = "Email Address",
                                value = email,
                                onValueChange = { email = it },
                                placeholder = "Please enter the email address",
                                hideText = false,
                                keyboardType = KeyboardType.Email
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        SheetAuthField(
                            label = "Password",
                            value = password,
                            onValueChange = { password = it },
                            placeholder = "Please enter your password",
                            hideText = !showPassword,
                            keyboardType = KeyboardType.Password,
                            showEyeToggle = true,
                            passwordVisible = showPassword,
                            onTogglePassword = { showPassword = !showPassword }
                        )

                        Spacer(Modifier.height(24.dp))

                        val canSubmit = !loading && password.isNotBlank() &&
                            if (accountTab == "uid") userId.isNotBlank() else email.isNotBlank()

                        Button(
                            onClick = {
                                error = ""
                                pendingLoginAction = if (accountTab == "uid") "uid" else "mail"
                            },
                            enabled = canSubmit,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2563EB),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF2563EB).copy(alpha = 0.5f),
                                disabledContentColor = Color.White
                            )
                        ) {
                            if (loading) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text("Login", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(Modifier.height(22.dp))

                        PolicyFooterText(onClick = { showPrivacyPolicy = true }, onWebClick = { uriHandler.openUri(PRIVACY_POLICY_URL) })
                    }
                }

                // Bottom Blue Wave + Glossy 3D Blue Heart Decoration
                BottomBlueWaveDecoration()
            }
        } else {
        if (showPrivacyPolicy) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color(0xFF374151),
                        modifier = Modifier
                            .size(28.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showPrivacyPolicy = false }
                    )
                    Text(
                        "Privacy Policy",
                        color = Color(0xFF111827),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
                Text("Privacy Policy", color = Color(0xFF111827), fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Last updated: October 14, 2026", color = Color(0xFF6B7280), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp))
                PrivacySection("1. About Zyora", "Zyora is a social voice-chat application where people can create profiles, join voice rooms, meet others, chat, and enjoy social features together.")
                PrivacySection("2. Information We Collect", "When you use Zyora, we may handle the details you choose to share, such as your profile name, photo, account details, messages, and activity in the app. Microphone access is used when you participate in live voice rooms. We only describe information that is needed to provide and support the app’s features.")
                PrivacySection("3. How We Use Information", "Your information helps you access your account, maintain your profile, connect with other users, participate in rooms and chats, improve your experience, and help keep Zyora safe. Zyora does not sell your personal information.")
                PrivacySection("4. Your Account and Data", "Your account information and content associated with your account are retained to help keep your Zyora experience consistent over time, including when you return to the app. Deleting the app from your phone does not automatically delete information associated with your account. If you want to request access, correction, or deletion of your account information, contact Zyora Support. Some information may need to be retained where required for safety, security, or legal reasons.")
                PrivacySection("5. App Permissions", "Zyora may request internet access to provide online features and microphone access when you use live voice chat. You can manage app permissions through your device settings.")
                PrivacySection("6. Keeping Your Information Safe", "We take reasonable steps to protect accounts and information and to support a safer community. Keep your sign-in details private and be careful about sharing sensitive information in public rooms. No online service can promise absolute security.")
                PrivacySection("7. Sharing Information", "We do not sell your personal information. Information may be used when necessary to provide Zyora’s features, protect users and the service, respond to support requests, or meet applicable legal obligations.")
                PrivacySection("8. Policy Updates and Contact", "We may update this policy as Zyora evolves. If you have questions or a privacy-related request, reach out to the Zyora team through the support option in the app.")
                Spacer(Modifier.height(30.dp))
            }
        } else {
            // Pure White Bottom Sheet overlapping on top of background image
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Color.White)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 26.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (page == "welcome") {
                        Spacer(Modifier.height(8.dp))

                        // Google Button - Black Outline Only
                        OutlinedButton(
                            onClick = {
                                if (loading || googleLoading) return@OutlinedButton
                                error = ""
                                // If already known banned, show bottom pill immediately and do NOT open card/picker
                                if (cachedDeviceBanned == true) {
                                    triggerBanPill()
                                    scope.launch(Dispatchers.IO) {
                                        cachedDeviceBanned = checkPreLoginBan(context)
                                    }
                                    return@OutlinedButton
                                }
                                pendingLoginAction = "google"
                            },
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, Color.Black),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                                disabledContainerColor = Color.White,
                                disabledContentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp)
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                GoogleLoginIcon(Modifier.size(23.dp).align(Alignment.CenterStart))
                                Text(
                                    "Google",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.Black,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Account Button - Same Black Outline Border + Black Outline Icon
                        OutlinedButton(
                            onClick = {
                                page = "account"
                                accountTab = "uid"
                                error = ""
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.2.dp, Color.Black),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp)
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                SimpleUserOutlineIcon(Modifier.size(23.dp).align(Alignment.CenterStart))
                                Text(
                                    "Account",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.Black,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }

                        Spacer(Modifier.height(26.dp))

                        PolicyFooterText(onClick = { showPrivacyPolicy = true })
                    } else {
                        // Account Bottom Sheet (UID Login / Mail Login)
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            BackChevronIcon(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .size(24.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        page = "welcome"
                                        userId = ""
                                        email = ""
                                        password = ""
                                        showPassword = false
                                        error = ""
                                    }
                            )

                            Row(
                                modifier = Modifier
                                    .width(248.dp)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(50))
                                    .border(1.dp, Color(0xFF4B5563), RoundedCornerShape(50))
                                    .background(Color.White)
                                    .padding(3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(if (accountTab == "uid") Color(0xFF1A1A1A) else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            accountTab = "uid"
                                            error = ""
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "UID Login",
                                        color = if (accountTab == "uid") Color.White else Color(0xFF111827),
                                        fontSize = 14.sp,
                                        fontWeight = if (accountTab == "uid") FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(if (accountTab == "mail") Color(0xFF1A1A1A) else Color.Transparent)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            accountTab = "mail"
                                            error = ""
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Mail Login",
                                        color = if (accountTab == "mail") Color.White else Color(0xFF111827),
                                        fontSize = 14.sp,
                                        fontWeight = if (accountTab == "mail") FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))

                        if (accountTab == "uid") {
                            SheetAuthField(
                                label = "User ID",
                                value = userId,
                                onValueChange = { userId = it },
                                placeholder = "Please enter your user ID",
                                hideText = false,
                                keyboardType = KeyboardType.Number
                            )
                        } else {
                            SheetAuthField(
                                label = "Email Address",
                                value = email,
                                onValueChange = { email = it },
                                placeholder = "Please enter the email address",
                                hideText = false,
                                keyboardType = KeyboardType.Email
                            )
                        }

                        Spacer(Modifier.height(16.dp))

                        SheetAuthField(
                            label = "Password",
                            value = password,
                            onValueChange = { password = it },
                            placeholder = "Please enter your password",
                            hideText = !showPassword,
                            keyboardType = KeyboardType.Password,
                            showEyeToggle = true,
                            passwordVisible = showPassword,
                            onTogglePassword = { showPassword = !showPassword }
                        )

                        Spacer(Modifier.height(24.dp))

                        val canSubmit = !loading && password.isNotBlank() &&
                            if (accountTab == "uid") userId.isNotBlank() else email.isNotBlank()

                        Button(
                            onClick = {
                                error = ""
                                pendingLoginAction = if (accountTab == "uid") "uid" else "mail"
                            },
                            enabled = canSubmit,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2563EB),
                                contentColor = Color.White,
                                disabledContainerColor = Color(0xFF2563EB).copy(alpha = 0.5f),
                                disabledContentColor = Color.White
                            )
                        ) {
                            if (loading) {
                                CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Text("Login", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(Modifier.height(22.dp))

                        PolicyFooterText(onClick = { showPrivacyPolicy = true })
                    }
                }

                // Bottom Blue Wave + Glossy 3D Blue Heart Decoration
                BottomBlueWaveDecoration()
            }
        }

        }

        if (pendingLoginAction != null) {
            WelcomeAgreementDialog(
                onAgree = {
                    val action = pendingLoginAction
                    pendingLoginAction = null
                    when (action) {
                        "google" -> startGoogleLogin()
                        "uid" -> submitUidAuth()
                        "mail" -> submitEmailAuth(false)
                    }
                },
                onDisagree = {
                    pendingLoginAction = null
                    triggerCancelPill()
                },
                onOpenPolicy = {
                    pendingLoginAction = null
                    showPrivacyPolicy = true
                }
            )
        }

        if (googleLoading) {
            BlueDotsLoadingOverlay()
        }

        if (error.isNotBlank()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = error,
                    color = Color.White,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .widthIn(max = 300.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .clickable { error = "" }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }

        // Bottom Black/70 Ban Pill Popup (auto-dismisses after 5 seconds)
        AnimatedVisibility(
            visible = showBanPill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 22.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.70f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = BAN_PILL_MESSAGE,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Bottom Black/70 Cancel Pill Popup (auto-dismisses after 3 seconds)
        AnimatedVisibility(
            visible = showCancelPill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 26.dp)
        ) {
            Box(
                modifier = Modifier
                    .wrapContentWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.70f))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = CANCEL_PILL_MESSAGE,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (showDeviceRegisteredDialog) {
            Dialog(onDismissRequest = { showDeviceRegisteredDialog = false }) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF171717)).padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Tips", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Your Device has a Registered account (ID: " + registeredDeviceAccountId.ifBlank { "USER ID" } + ")",
                        color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Register Method: " + registeredDeviceMethod + " (" + registeredDeviceEmail.ifBlank { "Registered Email" } + ")",
                        color = Color.White, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = { showDeviceRegisteredDialog = false },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB), contentColor = Color.White)
                    ) { Text("OK", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun WelcomeAgreementDialog(
    onAgree: () -> Unit,
    onDisagree: () -> Unit,
    onOpenPolicy: () -> Unit
) {
    Dialog(
        onDismissRequest = onDisagree,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .widthIn(max = 330.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White)
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Welcome to Zyora",
                color = Color(0xFF111827),
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = buildAnnotatedString {
                    append("By clicking 'Agree', you confirm that you are 18 years of age or older and that you have carefully read and agree to all terms of the ")
                    withStyle(
                        SpanStyle(
                            color = Color(0xFF2563EB),
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append("User Agreement")
                    }
                    append(" and ")
                    withStyle(
                        SpanStyle(
                            color = Color(0xFF2563EB),
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline
                        )
                    ) {
                        append("Privacy Policy")
                    }
                },
                color = Color(0xFF1F2937),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onOpenPolicy() }
            )

            Spacer(Modifier.height(26.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF0B5DF2),
                                Color(0xFF2563EB),
                                Color(0xFF3898FF)
                            )
                        )
                    )
                    .clickable { onAgree() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Agree",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Disagree",
                color = Color(0xFF9CA3AF),
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDisagree() }
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun BlueDotsLoadingOverlay() {
    val infiniteTransition = rememberInfiniteTransition(label = "blueDotsLoader")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blueDotsWave"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {},
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(148.dp)
                .height(112.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (index in 0..2) {
                    val phase = ((progress - index * 0.22f) % 1f + 1f) % 1f
                    val wave = (kotlin.math.sin(phase * 2.0 * kotlin.math.PI).toFloat() + 1f) * 0.5f
                    val dotScale = 0.42f + 0.68f * wave
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .graphicsLayer {
                                scaleX = dotScale
                                scaleY = dotScale
                            }
                            .background(Color(0xFF2563EB), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBlueWaveDecoration() {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp + navBottom)
    ) {
        val w = size.width
        val waveH = 92.dp.toPx()
        val totalH = size.height

        // Main smooth double-wave silhouette
        val wavePath = Path().apply {
            moveTo(0f, waveH * 0.34f)
            cubicTo(
                w * 0.14f, waveH * 0.18f,
                w * 0.33f, waveH * 0.64f,
                w * 0.54f, waveH * 0.60f
            )
            cubicTo(
                w * 0.75f, waveH * 0.56f,
                w * 0.88f, waveH * 0.12f,
                w, waveH * 0.08f
            )
            lineTo(w, totalH)
            lineTo(0f, totalH)
            close()
        }

        // Top luminous rim curve
        val rimPath = Path().apply {
            moveTo(0f, waveH * 0.34f)
            cubicTo(
                w * 0.14f, waveH * 0.18f,
                w * 0.33f, waveH * 0.64f,
                w * 0.54f, waveH * 0.60f
            )
            cubicTo(
                w * 0.75f, waveH * 0.56f,
                w * 0.88f, waveH * 0.12f,
                w, waveH * 0.08f
            )
        }

        // Rich royal/electric blue wave fill
        drawPath(
            path = wavePath,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xFF2A8CFF),
                    0.35f to Color(0xFF0B5DF2),
                    0.75f to Color(0xFF0039CC),
                    1.0f to Color(0xFF00279E)
                ),
                startY = 0f,
                endY = totalH
            )
        )

        // Soft top-edge sky-blue glow highlight
        drawPath(
            path = rimPath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF60B8FF),
                    Color(0xFF3898FF),
                    Color(0xFF7AD0FF)
                )
            ),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )

        // Curved light flare inside the left half of the wave
        val innerStreakPath = Path().apply {
            moveTo(w * 0.01f, waveH * 0.92f)
            quadraticTo(
                w * 0.22f, waveH * 0.42f,
                w * 0.58f, waveH * 0.68f
            )
        }
        drawPath(
            path = innerStreakPath,
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    0.18f to Color(0xFF67E8F9).copy(alpha = 0.65f),
                    0.30f to Color.White.copy(alpha = 0.90f),
                    0.55f to Color(0xFF38BDF8).copy(alpha = 0.35f),
                    1.0f to Color.Transparent
                ),
                startX = 0f,
                endX = w * 0.60f
            ),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )

        // Soft pinpoint sparkle glow on the inner streak crest
        val sparkleCenter = Offset(w * 0.175f, waveH * 0.61f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.85f),
                    Color(0xFF7DD3FC).copy(alpha = 0.35f),
                    Color.Transparent
                ),
                center = sparkleCenter,
                radius = 12.dp.toPx()
            ),
            radius = 12.dp.toPx(),
            center = sparkleCenter
        )

        // Glossy 3D cyan-blue heart on the right side of the wave
        val heartCenter = Offset(w * 0.892f, waveH * 0.54f)
        val r = 13.5.dp.toPx()
        val heartPath = Path().apply {
            moveTo(0f, r * 0.86f)
            cubicTo(
                -r * 1.15f, r * 0.14f,
                -r * 1.24f, -r * 0.72f,
                -r * 0.54f, -r * 0.85f
            )
            cubicTo(
                -r * 0.20f, -r * 0.92f,
                0f, -r * 0.62f,
                0f, -r * 0.47f
            )
            cubicTo(
                0f, -r * 0.62f,
                r * 0.20f, -r * 0.92f,
                r * 0.54f, -r * 0.85f
            )
            cubicTo(
                r * 1.24f, -r * 0.72f,
                r * 1.15f, r * 0.14f,
                0f, r * 0.86f
            )
            close()
        }

        translate(left = heartCenter.x, top = heartCenter.y) {
            rotate(degrees = 14f, pivot = Offset.Zero) {
                // Soft drop shadow for 3D elevation
                translate(left = 1.2.dp.toPx(), top = 2.2.dp.toPx()) {
                    drawPath(
                        path = heartPath,
                        color = Color(0xFF001B75).copy(alpha = 0.42f)
                    )
                }

                // 3D cyan-to-azure body gradient
                drawPath(
                    path = heartPath,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFA5F3FC),
                            Color(0xFF38BDF8),
                            Color(0xFF0284C7)
                        ),
                        center = Offset(-r * 0.35f, -r * 0.35f),
                        radius = r * 1.75f
                    )
                )

                // Glossy top-left specular highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.78f),
                            Color.Transparent
                        ),
                        center = Offset(-r * 0.42f, -r * 0.42f),
                        radius = r * 0.48f
                    ),
                    radius = r * 0.48f,
                    center = Offset(-r * 0.42f, -r * 0.42f)
                )
            }
        }
    }
}

@Composable
private fun PolicyFooterText(onClick: () -> Unit, onWebClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = buildAnnotatedString {
                append("Read and agree the ")
                withStyle(SpanStyle(color = Color(0xFF111827), fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)) { append("User Agreement") }
                append(" and ")
                withStyle(SpanStyle(color = Color(0xFF111827), fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)) { append("Privacy Policy") }
            },
            color = Color(0xFF6B7280), fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
        )
        Spacer(Modifier.width(6.dp))
        Text("Web", color = Color(0xFF2563EB), fontSize = 12.sp, textDecoration = TextDecoration.Underline,
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onWebClick() })
    }
}

@Composable
private fun SheetAuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    hideText: Boolean,
    keyboardType: KeyboardType,
    showEyeToggle: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePassword: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = Color(0xFF1F2937),
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF6B7280), RoundedCornerShape(14.dp))
                .background(Color.White)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, color = Color(0xFF9CA3AF), fontSize = 14.sp)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    cursorBrush = SolidColor(Color.Black),
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFF111827), fontSize = 15.sp),
                    visualTransformation = if (hideText) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType)
                )
            }
            if (showEyeToggle && onTogglePassword != null) {
                PasswordEyeIcon(
                    visible = passwordVisible,
                    modifier = Modifier
                        .padding(start = 10.dp)
                        .size(22.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onTogglePassword() }
                )
            }
        }
    }
}

private fun isCancelError(t: Throwable): Boolean {
    if (t is GetCredentialCancellationException) return true
    val msg = t.message.orEmpty()
    return msg.contains("cancel", ignoreCase = true)
}

private fun isBanError(message: String?): Boolean {
    val text = message.orEmpty()
    return text.startsWith("Your account has been banned", ignoreCase = true) ||
        text.contains("account has been banned", ignoreCase = true) ||
        text.contains("device is blocked", ignoreCase = true) ||
        text.contains("device has been banned", ignoreCase = true)
}

private fun checkPreLoginBan(context: android.content.Context): Boolean {
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    val prefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
    val savedAccountId = prefs.getString("accountId", "").orEmpty()
        .ifBlank { prefs.getString("registeredGoogleAccountId", "").orEmpty() }
    if (deviceId.isBlank() && savedAccountId.isBlank()) {
        warmUpAuthServer()
        return false
    }
    return runCatching {
        val banConnection = (URL("$HURRY_API_BASE/api/check-ban").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 6000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        banConnection.outputStream.use {
            it.write(
                JSONObject()
                    .put("accountId", savedAccountId)
                    .put("deviceId", deviceId)
                    .toString()
                    .toByteArray(Charsets.UTF_8)
            )
        }
        val code = banConnection.responseCode
        val stream = if (code in 200..299) banConnection.inputStream else banConnection.errorStream
        val json = runCatching {
            JSONObject(stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        }.getOrDefault(JSONObject())
        json.optBoolean("banned", false)
    }.getOrDefault(false)
}

private fun warmUpAuthServer() {
    runCatching {
        val connection = (URL("$AUTH_API_BASE/").openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
            connectTimeout = 4000
            readTimeout = 4000
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        stream?.use { it.readBytes() }
    }
}

private fun findActivity(context: android.content.Context): Activity? {
    var current = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun lookupRegisteredEmailAccount(
    context: android.content.Context,
    email: String
): JSONObject {
    if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
        throw IllegalArgumentException("Please enter a valid email.")
    }
    return postAuthJson(
        "/api/auth/registered-email",
        JSONObject().put("email", email.trim().lowercase())
    )
}

private fun getDeviceRegistration(
    context: android.content.Context,
    registerMethod: String = "Google"
): JSONObject {
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    if (deviceId.isBlank()) throw IllegalStateException("Could not verify this device.")
    return postAuthJson(
        "/api/auth/device-registration",
        JSONObject().put("deviceId", deviceId).put("registerMethod", registerMethod)
    )
}

private fun isOfficialAuthUser(user: JSONObject): Boolean {
    val accountId = user.optString("accountId").trim()
    if (accountId in setOf("100002", "100003", "500001", "500002", "500003", "500004", "500005", "700001", "700002", "700003")) return true
    val uid = user.optString("localId").trim()
    return uid in setOf(
        "mhg5MzmPcAMbH7InQwZClPfF42M2",
        "na7uRGa4ZPU4Suq6P63fxX6q1P12",
        "dCt4l5GbjnMpOeBywiDSH6XfCoj1",
        "a0yVqX9dEiS2ZZH6eQmpjs3QrUf1",
        "g0d2pU1SIcMdSAA9UjayDsIPjYv1",
        "nB0zGbJu5yf7ZeHMt5pnMIhzjGB3",
        "i8uHx21ZMOSL8tR2Gim14bDJ36E3",
        "t8wb0Hhj6aeArzxBhLdRkrzFOMz2",
        "HUSxSvQnabgU029dWYt1TUV04hd2",
        "ADqW31RGBMaosOzy0HiqexKSD7h1",
        "100002",
        "100003"
    )
}

private fun verifyDeviceGoogleAccount(
    user: JSONObject,
    context: android.content.Context,
    registerMethod: String = "Google"
): JSONObject {
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
    val uid = user.optString("localId").trim()
    if (deviceId.isBlank() || uid.isBlank()) throw IllegalStateException("Could not verify this device's registered account.")
    val payload = JSONObject()
        .put("deviceId", deviceId)
        .put("uid", uid)
        .put("email", user.optString("email"))
        .put("accountId", user.optString("accountId"))
        .put("registerMethod", registerMethod)
    return postAuthJson("/api/auth/device-google-lock", payload)
}

private fun isDifferentRegisteredGoogleAccount(user: JSONObject, context: android.content.Context): Boolean {
    val prefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
    val registeredUid = prefs.getString("registeredGoogleUid", "").orEmpty()
    val incomingUid = user.optString("localId").trim()
    return registeredUid.isNotBlank() && incomingUid.isNotBlank() && registeredUid != incomingUid
}

private fun rememberRegisteredGoogleAccount(user: JSONObject, context: android.content.Context) {
    val prefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
    prefs.edit()
        .putString("registeredGoogleUid", user.optString("localId"))
        .putString("registeredGoogleEmail", user.optString("email"))
        .putString("registeredGoogleAccountId", prefs.getString("accountId", "").orEmpty())
        .apply()
}

private suspend fun googleBackendSignIn(
    context: android.content.Context,
    onAccountPicked: () -> Unit = {}
): JSONObject {
    val activityContext = findActivity(context) ?: context
    val credentialManager = CredentialManager.create(activityContext)
    val serverClientId = context.getString(R.string.default_web_client_id)
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
    val signInRequest = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
    val credential = try {
        credentialManager.getCredential(activityContext, signInRequest).credential
    } catch (firstError: Exception) {
        if (firstError is kotlinx.coroutines.CancellationException ||
            firstError is GetCredentialCancellationException) {
            throw firstError
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(false)
            .build()
        val fallbackRequest = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        try {
            credentialManager.getCredential(activityContext, fallbackRequest).credential
        } catch (fallbackError: Exception) {
            fallbackError.addSuppressed(firstError)
            throw fallbackError
        }
    }

    if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        throw IllegalStateException("Google did not return a valid sign-in credential.")
    }
    val googleCredential = try {
        GoogleIdTokenCredential.createFrom(credential.data)
    } catch (_: GoogleIdTokenParsingException) {
        throw IllegalStateException("Could not read the Google sign-in response.")
    }

    onAccountPicked()

    return withContext(Dispatchers.IO) {
        val firebaseCredential = GoogleAuthProvider.getCredential(googleCredential.idToken, null)
        val result = Tasks.await(
            FirebaseAuth.getInstance().signInWithCredential(firebaseCredential),
            60,
            java.util.concurrent.TimeUnit.SECONDS
        )
        val firebaseUser = result.user ?: throw IllegalStateException("Firebase did not return a Google account.")
        val firebaseToken = Tasks.await(
            firebaseUser.getIdToken(false),
            60,
            java.util.concurrent.TimeUnit.SECONDS
        ).token ?: throw IllegalStateException("Could not obtain Firebase sign-in token.")
        postAuthJson("/api/auth/firebase", JSONObject().put("idToken", firebaseToken))
    }
}

private fun legacyGoogleBackendSignIn(context: android.content.Context, data: android.content.Intent): JSONObject {
    val account = Tasks.await(GoogleSignIn.getSignedInAccountFromIntent(data))
    val idToken = account.idToken
        ?: throw IllegalStateException("Google did not return an ID token. Check the Firebase Web OAuth client ID.")
    val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
    val result = Tasks.await(
        FirebaseAuth.getInstance().signInWithCredential(firebaseCredential),
        60,
        java.util.concurrent.TimeUnit.SECONDS
    )
    val firebaseUser = result.user ?: throw IllegalStateException("Firebase did not return a Google account.")
    val firebaseToken = Tasks.await(
        firebaseUser.getIdToken(false),
        60,
        java.util.concurrent.TimeUnit.SECONDS
    ).token ?: throw IllegalStateException("Could not obtain Firebase sign-in token.")
    return postAuthJson("/api/auth/firebase", JSONObject().put("idToken", firebaseToken))
}

private fun backendEmailAuth(context: android.content.Context, email: String, password: String, create: Boolean): JSONObject {
    val auth = FirebaseAuth.getInstance()
    val result = if (create) {
        Tasks.await(auth.createUserWithEmailAndPassword(email, password), 60, java.util.concurrent.TimeUnit.SECONDS)
    } else {
        Tasks.await(auth.signInWithEmailAndPassword(email, password), 60, java.util.concurrent.TimeUnit.SECONDS)
    }
    val firebaseUser = result.user ?: throw IllegalStateException("Firebase did not return an account.")
    val token = Tasks.await(firebaseUser.getIdToken(false), 60, java.util.concurrent.TimeUnit.SECONDS).token
        ?: throw IllegalStateException("Could not obtain Firebase sign-in token.")
    return postAuthJson("/api/auth/firebase", JSONObject().put("idToken", token))
}

private fun postAuthJson(path: String, payload: JSONObject): JSONObject {
    val connection = (URL("$AUTH_API_BASE$path").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"; connectTimeout = 15000; readTimeout = 20000; doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
    }
    connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    val json = runCatching { JSONObject(response) }.getOrElse { JSONObject() }
    if (code !in 200..299) throw IllegalStateException(json.optString("error").ifBlank { "Authentication failed. Please try again." })
    return json
}

private fun lookupAccountEmail(accountId: String): String {
    val normalizedId = accountId.trim()
    if (!normalizedId.matches(Regex("\\d{4,12}"))) {
        throw IllegalArgumentException("Enter a valid Zyora Account ID.")
    }
    val url = URL("$HURRY_API_BASE/api/users?accountId=${java.net.URLEncoder.encode(normalizedId, "UTF-8")}")
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"; connectTimeout = 12000; readTimeout = 15000
        setRequestProperty("Accept", "application/json")
    }
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    val root = runCatching { JSONObject(response) }.getOrElse { JSONObject() }
    if (code !in 200..299) throw IllegalArgumentException("Zyora Account ID not found.")
    val candidates = buildList {
        root.optJSONObject("user")?.let(::add)
        val users = root.optJSONArray("users")
        if (users != null) {
            for (index in 0 until users.length()) {
                users.optJSONObject(index)?.let(::add)
            }
        }
    }
    val profile = candidates.firstOrNull { candidate ->
        sequenceOf("accountId", "accountNumber", "displayAccountNumber", "displayUserNumber", "Account Number", "Account ID")
            .map { candidate.optString(it, "").trim() }
            .any { it == normalizedId }
    } ?: throw IllegalArgumentException("Zyora Account ID not found.")
    val returnedId = sequenceOf("accountId", "accountNumber", "displayAccountNumber", "displayUserNumber", "Account Number", "Account ID")
        .map { profile.optString(it, "").trim() }
        .firstOrNull { it.isNotBlank() && it != "null" }
        .orEmpty()
    if (returnedId != normalizedId) throw IllegalArgumentException("Zyora Account ID verification failed.")
    return sequenceOf("email", "gmail", "emailPhone", "emailAddress", "Email")
        .map { profile.optString(it, "").trim() }
        .firstOrNull { it.contains("@") }
        ?: throw IllegalArgumentException("This Zyora account has no linked email. Contact Zyora Support.")
}

private fun fetchExistingUserProfile(uid: String): JSONObject {
    if (uid.isBlank()) return JSONObject()
    return runCatching {
        val get = (URL("$HURRY_API_BASE/api/users?uid=${java.net.URLEncoder.encode(uid, "UTF-8")}&compact=true").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 10000; readTimeout = 10000
            setRequestProperty("Accept", "application/json")
        }
        val code = get.responseCode
        val stream = if (code in 200..299) get.inputStream else get.errorStream
        val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299 || response.isBlank()) JSONObject()
        else {
            val root = JSONObject(response)
            root.optJSONObject("user")
                ?: root.optJSONObject("data")
                ?: root.optJSONArray("users")?.optJSONObject(0)
                ?: root.optJSONArray("results")?.optJSONObject(0)
                ?: if (root.has("name") || root.has("displayName") || root.has("image") || root.has("photo")) root else JSONObject()
        }
    }.getOrDefault(JSONObject())
}

private fun syncHurryUser(
    user: JSONObject,
    context: android.content.Context,
    preFetchedProfile: JSONObject? = null
) {
    val uid = user.optString("localId")
    val email = user.optString("email")
    if (uid.isBlank()) throw IllegalStateException("Sign-in service did not return a user ID.")

    val specialAccounts = mapOf(
        "mhg5MzmPcAMbH7InQwZClPfF42M2" to "100002",
        "na7uRGa4ZPU4Suq6P63fxX6q1P12" to "100002",
        "dCt4l5GbjnMpOeBywiDSH6XfCoj1" to "100003",
        "a0yVqX9dEiS2ZZH6eQmpjs3QrUf1" to "500001",
        "g0d2pU1SIcMdSAA9UjayDsIPjYv1" to "500002",
        "nB0zGbJu5yf7ZeHMt5pnMIhzjGB3" to "500003",
        "i8uHx21ZMOSL8tR2Gim14bDJ36E3" to "500004",
        "t8wb0Hhj6aeArzxBhLdRkrzFOMz2" to "500005",
        "HUSxSvQnabgU029dWYt1TUV04hd2" to "100002",
        "ADqW31RGBMaosOzy0HiqexKSD7h1" to "100003",
        "100002" to "100002",
        "100003" to "100003"
    )
    val officialNames = mapOf(
        "na7uRGa4ZPU4Suq6P63fxX6q1P12" to "Zyora Official_IN",
        "dCt4l5GbjnMpOeBywiDSH6XfCoj1" to "Zyora.IN",
        "a0yVqX9dEiS2ZZH6eQmpjs3QrUf1" to "500001"
    )
    val officialIds = setOf("500001", "500002", "500003", "500004", "500005")
    val adminIds = setOf("700001", "700002", "700003")
    val accountHash = kotlin.math.abs(uid.hashCode().toLong())
    val generatedAccountId = when {
        officialIds.contains(uid) || adminIds.contains(uid) -> uid
        specialAccounts.containsKey(uid) -> specialAccounts.getValue(uid)
        else -> (10000000L + accountHash % 90000000L).toString()
    }

    val existingProfile = preFetchedProfile ?: fetchExistingUserProfile(uid)

    val existingAccount = existingProfile.optString("accountId").ifBlank {
        existingProfile.optString("accountNumber").ifBlank { existingProfile.optString("Account Number") }
    }
    val serverAccountId = user.optString("accountId").trim()
    val accountId = specialAccounts[uid] ?: serverAccountId.ifBlank { existingAccount.ifBlank { generatedAccountId } }
    val emailName = email.substringBefore("@").ifBlank { "User" }
    val name = officialNames[uid] ?: existingProfile.optString("name").ifBlank {
        existingProfile.optString("Name").ifBlank { user.optString("displayName").ifBlank { emailName } }
    }
    val googlePhoto = user.optString("photoUrl").trim()
    val savedImage = existingProfile.optString("image").trim().takeIf { it.isNotBlank() && it != googlePhoto && it != "/default-avatar.png" }
    val savedAvatar = existingProfile.optString("avatar").trim().takeIf { it.isNotBlank() && it != googlePhoto && it != "/default-avatar.png" }
    val image = savedImage ?: savedAvatar ?: "/default-avatar.png"
    val country = sequenceOf("countryName", "country", "Country", "countryCode", "country_code")
        .map { existingProfile.optString(it, "").trim() }
        .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }
        .orEmpty()
    val deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()

    val isBanned = runCatching {
        val banConnection = (URL("$HURRY_API_BASE/api/check-ban").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 8000; readTimeout = 8000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        banConnection.outputStream.use {
            it.write(JSONObject().put("accountId", accountId).put("deviceId", deviceId).toString().toByteArray(Charsets.UTF_8))
        }
        val banCode = banConnection.responseCode
        val banStream = if (banCode in 200..299) banConnection.inputStream else banConnection.errorStream
        val banJson = runCatching {
            JSONObject(banStream?.bufferedReader()?.use { it.readText() }.orEmpty())
        }.getOrDefault(JSONObject())
        if (banJson.optBoolean("banned")) {
            val reason = banJson.optString("reason").ifBlank { banJson.optJSONObject("banData")?.optString("description").orEmpty() }
            throw IllegalStateException("Your account has been banned" + if (reason.isNotBlank()) ": $reason" else ".")
        }
        false
    }.onFailure {
        if (isBanError(it.message)) throw it
        android.util.Log.w("ZyoraAuth", "Ban check unavailable; allowing Firebase login and continuing profile sync", it)
    }.getOrDefault(false)
    if (isBanned) throw IllegalStateException("This account or device is blocked from signing in.")

    val profile = JSONObject()
        .put("id", uid).put("uid", uid).put("appLongId", uid)
        .put("name", name).put("email", email.ifBlank { existingProfile.optString("email") })
        .put("gmail", email.ifBlank { existingProfile.optString("gmail") })
        .put("image", image).put("avatar", image)
        .put("accountId", accountId).put("accountNumber", accountId)
        .put("country", country).put("countryName", existingProfile.optString("countryName", country)).put("countryCode", existingProfile.optString("countryCode", "")).put("deviceId", deviceId)

    val save = (URL("$HURRY_API_BASE/api/users").openConnection() as HttpURLConnection).apply {
        requestMethod = "PUT"; connectTimeout = 12000; readTimeout = 12000; doOutput = true
        setRequestProperty("Content-Type", "application/json")
        val firebaseIdToken = user.optString("idToken").trim()
        if (firebaseIdToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $firebaseIdToken")
    }

    val authPrefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
    val existingName = sequenceOf("name", "Name", "displayName", "userName")
        .map { existingProfile.optString(it, "").trim() }
        .firstOrNull { it.isNotBlank() && it != "null" && !it.equals("User", ignoreCase = true) }
        .orEmpty()
    val existingBirthday = sequenceOf("birthday", "birthDate", "dateOfBirth")
        .map { existingProfile.optString(it, "").trim() }
        .firstOrNull { it.isNotBlank() && it != "null" }
        .orEmpty()
    val existingGender = existingProfile.optString("gender", "").trim()
    val needsSetup = existingName.isBlank() || existingBirthday.isBlank() ||
        existingGender.isBlank() || existingGender == "null"
    authPrefs.edit()
        .putString("uid", uid)
        .putString("email", email)
        .putString("name", name)
        .putString("accountId", accountId)
        .putString("accountNumber", accountId)
        .putString("photo", image)
        .putString("image", image)
        .putString("country", country)
        .putString("deviceId", deviceId)
        .putBoolean("needsProfileSetup", needsSetup)
        .putBoolean("profileSetupComplete", if (needsSetup) false else authPrefs.getBoolean("profileSetupComplete", true))
        .putString("pendingProfileJson", profile.toString())
        .putBoolean("profileSyncPending", true)
        .apply()

    var saveCode = -1
    var saveResponse = ""
    try {
        save.outputStream.use { it.write(profile.toString().toByteArray(Charsets.UTF_8)) }
        saveCode = save.responseCode
        val saveStream = if (saveCode in 200..299) save.inputStream else save.errorStream
        saveResponse = runCatching { saveStream?.bufferedReader()?.use { it.readText().orEmpty() }.orEmpty() }.getOrDefault("")
    } catch (networkError: Throwable) {
        saveCode = -1
        saveResponse = networkError.message ?: "Network unavailable"
    }

    if (saveCode in 200..299) {
        authPrefs.edit()
            .remove("pendingProfileJson")
            .putBoolean("profileSyncPending", false)
            .apply()
    } else {
        val serverReason = runCatching { JSONObject(saveResponse).optString("error") }.getOrDefault("")
        throw IllegalStateException(
            "Could not save your account to Zyora server (HTTP $saveCode)" +
                if (serverReason.isNotBlank()) ": $serverReason" else ". Please try again."
        )
    }
}

private fun authErrorText(raw: String): String = when {
    raw.contains("EMAIL_EXISTS") -> "An account already exists with this email. Please login instead."
    raw.contains("EMAIL_NOT_FOUND") || raw.contains("INVALID_PASSWORD") || raw.contains("INVALID_LOGIN_CREDENTIALS") -> "Invalid email or password. Please try again."
    raw.contains("WEAK_PASSWORD") -> "Password must be at least 6 characters long."
    raw.contains("INVALID_EMAIL") -> "Please enter a valid email."
    raw.contains("TOO_MANY_ATTEMPTS_TRY_LATER") -> "Too many attempts. Please try again later."
    raw.contains("OPERATION_NOT_ALLOWED") -> "Email/password sign-in is not enabled for this Firebase project."
    else -> raw
}

@Composable
private fun PrivacySection(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
        Text(title, color = Color(0xFF111827), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(body, color = Color(0xFF374151), fontSize = 14.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun GoogleLoginIcon(modifier: Modifier = Modifier) {
    val googleIcon = remember {
        ImageVector.Builder(
            name = "Google", defaultWidth = 48.dp, defaultHeight = 48.dp, viewportWidth = 48f, viewportHeight = 48f
        ).path(fill = SolidColor(Color(0xFF4285F4))) {
            moveTo(43.6f, 24.5f)
            curveToRelative(0f, -1.6f, -0.1f, -3.1f, -0.4f, -4.5f)
            horizontalLineTo(24f)
            verticalLineToRelative(8.5f)
            horizontalLineToRelative(11f)
            arcToRelative(9.4f, 9.4f, 0f, false, true, -4.1f, 6.2f)
            verticalLineToRelative(5.5f)
            horizontalLineToRelative(6.7f)
            curveToRelative(3.9f, -3.6f, 6f, -9f, 6f, -15.7f)
            close()
        }.path(fill = SolidColor(Color(0xFF34A853))) {
            moveTo(24f, 44f)
            curveToRelative(5.5f, 0f, 10.1f, -1.8f, 13.5f, -4.8f)
            lineToRelative(-6.7f, -5.5f)
            curveToRelative(-1.8f, 1.2f, -4f, 2f, -6.8f, 2f)
            curveToRelative(-5.2f, 0f, -9.6f, -3.5f, -11.2f, -8.2f)
            horizontalLineTo(5.9f)
            verticalLineToRelative(5.7f)
            arcTo(20f, 20f, 0f, false, false, 24f, 44f)
            close()
        }.path(fill = SolidColor(Color(0xFFFBBC05))) {
            moveTo(12.8f, 27.5f)
            arcToRelative(12f, 12f, 0f, false, true, 0f, -7f)
            verticalLineTo(14.8f)
            horizontalLineTo(5.9f)
            arcToRelative(20f, 20f, 0f, false, false, 0f, 18.4f)
            close()
        }.path(fill = SolidColor(Color(0xFFEA4335))) {
            moveTo(24f, 12.3f)
            curveToRelative(3f, 0f, 5.7f, 1f, 7.8f, 3.1f)
            lineToRelative(5.9f, -5.9f)
            curveTo(34.1f, 6.2f, 29.5f, 4f, 24f, 4f)
            arcTo(20f, 20f, 0f, false, false, 5.9f, 14.8f)
            lineToRelative(6.9f, 5.7f)
            curveToRelative(1.6f, -4.7f, 6f, -8.2f, 11.2f, -8.2f)
            close()
        }.build()
    }
    Icon(imageVector = googleIcon, contentDescription = "Google Logo", modifier = modifier, tint = Color.Unspecified)
}

@Composable
private fun SimpleUserOutlineIcon(modifier: Modifier = Modifier) {
    val userOutlineIcon = remember {
        ImageVector.Builder(
            name = "UserOutline", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
        ).path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(12f, 3.8f)
            arcToRelative(3.8f, 3.8f, 0f, true, true, 0f, 7.6f)
            arcToRelative(3.8f, 3.8f, 0f, true, true, 0f, -7.6f)
            close()
            moveTo(4.5f, 20.2f)
            curveTo(4.5f, 16.4f, 7.8f, 14.2f, 12f, 14.2f)
            curveTo(16.2f, 14.2f, 19.5f, 16.4f, 19.5f, 20.2f)
        }.build()
    }
    Icon(imageVector = userOutlineIcon, contentDescription = "Account Icon", modifier = modifier, tint = Color.Unspecified)
}

@Composable
private fun BackChevronIcon(modifier: Modifier = Modifier) {
    val backIcon = remember {
        ImageVector.Builder(
            name = "BackChevron", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
        ).path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2.1f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(15f, 5f)
            lineTo(8f, 12f)
            lineTo(15f, 19f)
        }.build()
    }
    Icon(imageVector = backIcon, contentDescription = "Back", modifier = modifier, tint = Color.Unspecified)
}

@Composable
private fun PasswordEyeIcon(visible: Boolean, modifier: Modifier = Modifier) {
    val eyeIcon = remember(visible) {
        ImageVector.Builder(
            name = if (visible) "EyeOpen" else "EyeClosed",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            stroke = SolidColor(Color(0xFF111827)),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(2f, 12f)
            curveTo(4.6f, 7.5f, 8f, 5.5f, 12f, 5.5f)
            curveTo(16f, 5.5f, 19.4f, 7.5f, 22f, 12f)
            curveTo(19.4f, 16.5f, 16f, 18.5f, 12f, 18.5f)
            curveTo(8f, 18.5f, 4.6f, 16.5f, 2f, 12f)
            close()
            moveTo(12f, 9.2f)
            arcToRelative(2.8f, 2.8f, 0f, true, true, 0f, 5.6f)
            arcToRelative(2.8f, 2.8f, 0f, true, true, 0f, -5.6f)
            close()
            if (!visible) {
                moveTo(4f, 20f)
                lineTo(20f, 4f)
            }
        }.build()
    }
    Icon(
        imageVector = eyeIcon,
        contentDescription = if (visible) "Hide Password" else "Show Password",
        modifier = modifier,
        tint = Color.Unspecified
    )
}
