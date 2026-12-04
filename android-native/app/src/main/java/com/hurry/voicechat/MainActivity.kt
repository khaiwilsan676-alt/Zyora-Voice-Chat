package com.hurry.voicechat

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.StrokeCap

import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import coil3.compose.AsyncImage
import androidx.compose.ui.Alignment
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.google.firebase.auth.FirebaseAuth
import io.socket.client.IO
import io.socket.client.Socket
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    private fun captureInviteIntent(sourceIntent: Intent?) {
        val data = sourceIntent?.data ?: return
        val ref = data.getQueryParameter("ref")?.trim().orEmpty()
        if (ref.isBlank() || ref.length > 64) return
        getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE).edit()
            .putString("pendingInviteRef", ref)
            .putString("pendingInviteSource", data.getQueryParameter("source")?.take(32) ?: "link")
            .apply()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureInviteIntent(intent)
        // Keep the foreground app awake so Android does not dim/timeout the display while in use.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        setContent {
            var showLaunch by remember { mutableStateOf(true) }
            var authenticated by remember {
                mutableStateOf(
                    getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
                        .getString("uid", null).isNullOrBlank().not()
                )
            }
            var profileSetupComplete by remember {
                mutableStateOf(
                    getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE).let { prefs ->
                        // Never let a stale local completion flag hide the new-user page.
                        !prefs.getBoolean("needsProfileSetup", false) &&
                            prefs.getBoolean("profileSetupComplete", false)
                    }
                )
            }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.yield()
                showLaunch = false
                checkForHurryUpdate()
            }
            if (showLaunch) {
                HurryLaunchScreen()
            } else if (!authenticated) {
                NativeLoginScreen(onLoginSuccess = {
                    val authPrefs = getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
                    val needsSetup = authPrefs.getBoolean("needsProfileSetup", false)
                    if (needsSetup) {
                        authPrefs.edit().putBoolean("profileSetupComplete", false).apply()
                        profileSetupComplete = false
                    } else {
                        profileSetupComplete = authPrefs.getBoolean("profileSetupComplete", true)
                    }
                    authenticated = true
                })
            } else if (getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
                    .getBoolean("needsProfileSetup", false) && !profileSetupComplete) {
                Newuserafterlogin(
                    onBack = { authenticated = false },
                    onComplete = {
                        getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE).edit()
                            .putBoolean("needsProfileSetup", false)
                            .putBoolean("profileSetupComplete", true)
                            .apply()
                        profileSetupComplete = true
                        authenticated = true
                    }
                )
            } else {
                PrivateMessageInboxSync()
                HurryNativeRoot(onLogout = { authenticated = false })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureInviteIntent(intent)
    }

    private suspend fun checkForHurryUpdate() {
        withContext(Dispatchers.IO) {
            runCatching {
                val api = URL("https://api.github.com/repos/khaiwilsan676-alt/Khai-dev/releases/latest")
                val connection = (api.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Hurry-Native")
                }
                val json = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()

                val tag = JSONObject(json).optString("tag_name")
                val remoteCode = tag.substringAfterLast("-").toIntOrNull() ?: return@runCatching
                val localCode = packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
                if (remoteCode <= localCode) return@runCatching

                val assets = JSONObject(json).optJSONArray("assets") ?: return@runCatching
                val asset = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "app-debug.apk" }
                    ?: return@runCatching
                val downloadUrl = asset.optString("browser_download_url")
                if (downloadUrl.isBlank()) return@runCatching

                val apk = File(cacheDir, "hurry-native-update.apk")
                val dl = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "Hurry-Native")
                }
                dl.inputStream.use { input -> apk.outputStream().use { output -> input.copyTo(output) } }
                dl.disconnect()

                runOnUiThread {
                    val uri: Uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", apk)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intent)
                }
            }
        }
    }
}

@Composable
private fun HurryLaunchScreen() {
    Image(
        painter = painterResource(id = R.drawable.zyora_splash_only),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun HurryNativeRoot(onLogout: () -> Unit) {
    val context = LocalContext.current
    val incomingMessageBanner = ZyoraMessageBannerState.current
    LaunchedEffect(incomingMessageBanner?.messageId) {
        val activeBanner = incomingMessageBanner ?: return@LaunchedEffect
        kotlinx.coroutines.delay(3000)
        if (ZyoraMessageBannerState.current?.messageId == activeBanner.messageId) {
            ZyoraMessageBannerState.current = null
        }
    }

    // Ask for the app's media, camera and voice permissions together only after
    // the authenticated user reaches the Home root (after first-time profile setup).
    val homePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    LaunchedEffect(Unit) {
        val requiredPermissions = buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            add(
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
                else Manifest.permission.READ_EXTERNAL_STORAGE
            )
            if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        val missingPermissions = requiredPermissions.filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPermissions.isNotEmpty()) {
            homePermissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }
    val roomCreateScope = rememberCoroutineScope()
    val authPrefs = remember { context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE) }
    val languagePrefs = remember { context.getSharedPreferences("zyora_settings", android.content.Context.MODE_PRIVATE) }
    var languageCode by remember { mutableStateOf(languagePrefs.getString("appLanguage", "en") ?: "en") }
    val userId = remember { authPrefs.getString("uid", "").orEmpty() }
    val accountIdForBan = remember(userId) {
        authPrefs.getString("accountId", "").orEmpty().ifBlank { userId }
    }
    DisposableEffect(userId, accountIdForBan) {
        if (userId.isBlank() || accountIdForBan.isBlank()) return@DisposableEffect onDispose { }
        val banSocket = runCatching {
            IO.socket(SocketIOConfig.BASE_URL, IO.Options().apply {
                transports = arrayOf("websocket")
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 500
                reconnectionDelayMax = 2000
            })
        }.getOrNull() ?: return@DisposableEffect onDispose { }
        val banListener = io.socket.emitter.Emitter.Listener { args ->
            val event = args.firstOrNull() as? JSONObject ?: return@Listener
            val eventAccount = event.optString("accountId").trim()
            val eventUser = event.optString("userId").trim()
            val eventDevice = event.optString("deviceId").trim()
            val isDeviceBan = event.optString("timeOption") == "Device Ban"
            val localDevice = authPrefs.getString("deviceId", "").orEmpty()
            if (isDeviceBan) {
                if (eventDevice.isBlank() || eventDevice != localDevice) return@Listener
            } else if (eventAccount != accountIdForBan && eventUser != userId && eventUser != accountIdForBan) {
                return@Listener
            }
            Handler(Looper.getMainLooper()).post {
                val reason = event.optString("reason").ifBlank { "Your account has been banned." }
                authPrefs.edit()
                    .putString("banReason", "Your account has been banned" + if (reason.isNotBlank()) ": " + reason else ".")
                    .remove("uid")
                    .remove("idToken")
                    .apply()
                FirebaseAuth.getInstance().signOut()
                onLogout()
            }
        }
        banSocket.on("banned_logout", banListener)
        banSocket.connect()
        onDispose {
            banSocket.off("banned_logout", banListener)
            banSocket.disconnect()
            banSocket.close()
        }
    }
    LaunchedEffect(userId) {
        val accountId = authPrefs.getString("accountId", "").orEmpty().ifBlank { userId }
        val pendingInviteRef = authPrefs.getString("pendingInviteRef", "").orEmpty()
        val pendingInviteSource = authPrefs.getString("pendingInviteSource", "link").orEmpty()
        val inviteToken = authPrefs.getString("idToken", "").orEmpty()
        if (pendingInviteRef.isNotBlank() && accountId.isNotBlank() && inviteToken.isNotBlank()) {
            // Invite binding is independent background work. Never hold up room socket,
            // ban-status polling, or the first Home render while the API wakes up.
            launch {
                val inviteResult = HurryApi.bindInvite(pendingInviteRef, accountId, inviteToken, pendingInviteSource)
                if (inviteResult?.optBoolean("success") == true ||
                    inviteResult?.optString("error")?.contains("already", ignoreCase = true) == true) {
                    authPrefs.edit().remove("pendingInviteRef").remove("pendingInviteSource").apply()
                }
            }
        }
        val deviceId = authPrefs.getString("deviceId", "").orEmpty()
        if (accountId.isBlank()) return@LaunchedEffect
        while (true) {
            val ban = withContext(Dispatchers.IO) {
                runCatching {
                    val connection = (URL("https://zyora-server-emo9.onrender.com/api/check-ban").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; connectTimeout = 7000; readTimeout = 7000; doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                    }
                    try {
                        connection.outputStream.use { it.write(JSONObject().put("accountId", accountId).put("deviceId", deviceId).toString().toByteArray(Charsets.UTF_8)) }
                        if (connection.responseCode !in 200..299) JSONObject() else JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    } finally { connection.disconnect() }
                }.getOrNull()
            }
            if (ban?.optBoolean("banned") == true) {
                val reason = ban.optString("reason").ifBlank { ban.optJSONObject("banData")?.optString("description").orEmpty() }
                authPrefs.edit().putString("banReason", "Your account has been banned" + if (reason.isNotBlank()) ": " + reason else ".").remove("uid").remove("idToken").apply()
                FirebaseAuth.getInstance().signOut()
                onLogout()
                break
            }
            kotlinx.coroutines.delay(8000)
        }
    }
    // Isolate the local Mine-room cache by Firebase UID when multiple Google accounts use one device.
    val mineRoomKey = "mine_room_${userId}"
    var mineCreatedRoom by remember {
        mutableStateOf(
            if (authPrefs.getBoolean("${mineRoomKey}_created", false)) HurryRoom(
                id = authPrefs.getString("${mineRoomKey}_id", userId).orEmpty(),
                name = authPrefs.getString("${mineRoomKey}_name", "Room").orEmpty(),
                image = authPrefs.getString("${mineRoomKey}_image", "").orEmpty(),
                announcement = authPrefs.getString("${mineRoomKey}_announcement", "").orEmpty(),
                country = authPrefs.getString("${mineRoomKey}_country", "").orEmpty(),
                accountId = authPrefs.getString("${mineRoomKey}_account_id", userId).orEmpty()
            ) else null
        )
    }
    // Restore this account's existing room from the server after app reinstall/data refresh.
    LaunchedEffect(userId) {
        val stableOwnerId = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId }
        if (stableOwnerId.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = java.net.URLEncoder.encode(stableOwnerId, "UTF-8")
                    val connection = (URL("https://zyora-server-emo9.onrender.com/api/rooms?roomId=$encoded").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                    }
                    try {
                        if (connection.responseCode in 200..299) {
                            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                            val saved = root.optJSONObject("room") ?: root
                            val serverRoom = HurryRoom(
                                id = saved.optString("accountId", saved.optString("roomId", saved.optString("id", stableOwnerId))),
                                name = saved.optString("name", saved.optString("roomName", "Room")).ifBlank { "Room" },
                                image = saved.optString("dp", saved.optString("image", saved.optString("roomDp", ""))),
                                announcement = saved.optString("message", saved.optString("announcement", "")),
                                country = sequenceOf("countryName", "country", "countryCode").map { saved.optString(it, "").trim() }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty(),
                                locked = saved.optBoolean("isLocked", false),
                                accountId = saved.optString("accountId", stableOwnerId)
                            )
                            withContext(Dispatchers.Main) {
                                authPrefs.edit()
                                    .putBoolean("${mineRoomKey}_created", true)
                                    .putString("${mineRoomKey}_id", serverRoom.id)
                                    .putString("${mineRoomKey}_name", serverRoom.name)
                                    .putString("${mineRoomKey}_image", serverRoom.image)
                                    .putString("${mineRoomKey}_country", serverRoom.country)
                                    .putString("${mineRoomKey}_account_id", serverRoom.accountId)
                                    .putString("${mineRoomKey}_announcement", serverRoom.announcement)
                                    .putString("${mineRoomKey}_dp", serverRoom.image)
                                    .putString("room_theme_${serverRoom.id}", saved.optString("theme", saved.optString("roomTheme", "forest-night")).ifBlank { "forest-night" })
                                    .putString("room_custom_theme_${serverRoom.id}", saved.optString("customTheme", saved.optString("themeImage", "")))
                                    .putInt("room_mic_mode_${serverRoom.id}", saved.optInt("micMode", 10))
                                    .putBoolean("room_locked_${serverRoom.id}", saved.optBoolean("isLocked", false))
                                    .putString("room_password_${serverRoom.id}", saved.optString("roomPassword", ""))
                                    .apply()
                                mineCreatedRoom = serverRoom
                            }
                        } else if (connection.responseCode == 404) {
                            // A 404 from MongoDB is authoritative: this room was deleted.
                            // Clear its device cache and never migrate/re-upload it.
                            authPrefs.edit()
                                .putBoolean("${mineRoomKey}_created", false)
                                .remove("${mineRoomKey}_id")
                                .remove("${mineRoomKey}_name")
                                .remove("${mineRoomKey}_image")
                                .remove("${mineRoomKey}_country")
                                .remove("${mineRoomKey}_account_id")
                                .remove("${mineRoomKey}_announcement")
                                .remove("${mineRoomKey}_dp")
                                .apply()
                            withContext(Dispatchers.Main) { mineCreatedRoom = null }
                        }
                    } finally { connection.disconnect() }
                }
            }
        }
    }
    var tab by remember { mutableStateOf(HurryTab.HOME) }
    var discoverPage by rememberSaveable { mutableStateOf(false) }
    val messageIdentity = remember(userId) {
        authPrefs.getString("accountId", "").orEmpty().ifBlank {
            context.getSharedPreferences("hurry_user", android.content.Context.MODE_PRIVATE).let { messagePrefs ->
                messagePrefs.getString("accountId", messagePrefs.getString("userId", messagePrefs.getString("uid", userId))).orEmpty()
            }
        }.ifBlank { userId }
    }
    val unreadPrefs = remember { context.getSharedPreferences("zyora_unread_messages", android.content.Context.MODE_PRIVATE) }
    var unreadMessageCount by remember(messageIdentity) { mutableIntStateOf(unreadPrefs.getInt("unread_$messageIdentity", 0).coerceAtLeast(0)) }
    DisposableEffect(messageIdentity) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "unread_$messageIdentity") {
                unreadMessageCount = unreadPrefs.getInt(key, 0).coerceAtLeast(0)
            }
        }
        unreadPrefs.registerOnSharedPreferenceChangeListener(listener)
        val unreadPrefix = "unread_${messageIdentity}_"
        val totalUnread = unreadPrefs.all.entries
            .asSequence()
            .filter { it.key.startsWith(unreadPrefix) }
            .sumOf { (it.value as? Int ?: 0).coerceAtLeast(0) }
        unreadPrefs.edit().putInt("unread_$messageIdentity", totalUnread).apply()
        unreadMessageCount = totalUnread
        onDispose { unreadPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    var homeMine by remember { mutableStateOf(false) }
    var keptRoom by rememberSaveable(
        stateSaver = Saver<HurryRoom?, List<String>>(
            save = { room ->
                if (room == null) emptyList()
                else listOf(
                    room.id, room.name, room.image, room.announcement,
                    room.country, room.locked.toString(), room.accountId
                )
            },
            restore = { saved ->
                if (saved.size < 7) null
                else HurryRoom(
                    id = saved[0],
                    name = saved[1],
                    image = saved[2],
                    announcement = saved[3],
                    country = saved[4],
                    locked = saved[5].toBoolean(),
                    accountId = saved[6]
                )
            }
        )
    ) { mutableStateOf<HurryRoom?>(null) }
    var openedRoom by remember { mutableStateOf<HurryRoom?>(null) }
    var roomSession by remember { mutableStateOf<HurryRoom?>(null) }
    var roomKickNotice by remember { mutableStateOf<JSONObject?>(null) }
    var roomBlockedPopup by remember { mutableStateOf<JSONObject?>(null) }
    var kickNoticeNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var blockedPopupNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(roomKickNotice) {
        while (roomKickNotice != null) {
            kickNoticeNow = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }
    LaunchedEffect(roomBlockedPopup) {
        if (roomBlockedPopup != null) {
            blockedPopupNow = System.currentTimeMillis()
            kotlinx.coroutines.delay(3000)
            roomBlockedPopup = null
        }
    }
    var roomAccessCheckInProgress by remember { mutableStateOf(false) }
    var roomAccessPromptRoom by remember { mutableStateOf<HurryRoom?>(null) }
    var roomAccessPassword by remember { mutableStateOf("") }
    var roomAccessError by remember { mutableStateOf(false) }
    fun tryOpenRoom(room: HurryRoom, roomPassword: String = "") {
        val roomIdToCheck = room.id.ifBlank { room.accountId }
        val joiningAccountId = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId }
        if (roomIdToCheck.isBlank() || joiningAccountId.isBlank() || roomAccessCheckInProgress) return

        // Verify owner-block and kick status before mounting RoomPage. This prevents
        // even a brief room flash for users who are not allowed to enter.
        roomAccessCheckInProgress = true
        roomCreateScope.launch {
            val access = withContext(Dispatchers.IO) {
                // Render's free instance can be asleep on the first room entry.
                // Retry one transient connection failure instead of immediately showing
                // the misleading "Please try again" popup to a user who is allowed in.
                var result: JSONObject? = null
                repeat(2) { attempt ->
                    if (result == null) {
                        result = runCatching {
                            val connection = (URL("https://zyora-server-emo9.onrender.com/api/room-access").openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                connectTimeout = 15000
                                readTimeout = 60000
                                doOutput = true
                                setRequestProperty("Content-Type", "application/json")
                                setRequestProperty("Accept", "application/json")
                                setRequestProperty("Cache-Control", "no-cache")
                            }
                            try {
                                val payload = JSONObject().put("roomId", roomIdToCheck)
                                    .put("userId", joiningAccountId).put("password", roomPassword)
                                connection.outputStream.bufferedWriter().use { it.write(payload.toString()) }
                                val code = connection.responseCode
                                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                                JSONObject(stream?.bufferedReader()?.use { it.readText() }.orEmpty().ifBlank { "{}" })
                                    .put("_httpCode", code)
                            } finally { connection.disconnect() }
                        }.getOrNull()
                    }
                    if (result == null && attempt == 0) kotlinx.coroutines.delay(1200)
                }
                result
            }
            roomAccessCheckInProgress = false
            // A live kick may arrive while this asynchronous join check is still in flight.
            // Never let its late HTTP response replace the Got it acknowledgement with
            // the compact restriction popup.
            if (roomKickNotice != null) return@launch
            if (access == null) {
                roomBlockedPopup = JSONObject().put("checkFailed", true)
                return@launch
            }
            if (access.optBoolean("blockedByOwner", false)) {
                roomBlockedPopup = JSONObject().put("blockedByOwner", true)
                return@launch
            }
            if (access.optBoolean("kicked", false)) {
                // The acknowledgement card is only for the live kick event.
                // A later attempt to re-enter an active kick restriction gets
                // the compact black restriction popup, never a second Got it card.
                tab = HurryTab.HOME
                homeMine = false
                openedRoom = null
                roomSession = null
                roomBlockedPopup = JSONObject(access.toString())
                return@launch
            }
            if (access.optInt("_httpCode") == 401) {
                if (roomAccessPromptRoom?.id == room.id && roomPassword.isNotEmpty()) {
                    roomAccessError = true
                } else {
                    roomAccessPromptRoom = room
                    roomAccessPassword = ""
                    roomAccessError = false
                }
                return@launch
            }
            if (!access.optBoolean("allowed", false)) {
                roomBlockedPopup = JSONObject().put("checkFailed", true)
                return@launch
            }
            roomAccessPromptRoom = null
            roomAccessPassword = ""
            roomAccessError = false
            // Record only after the server confirms that this account may enter.
            RecentRoomHistory.record(context, joiningAccountId, room)
            if (roomSession?.id != room.id) roomSession = room
            openedRoom = room
        }
    }
    fun tryOpenRoomById(targetRoomId: String) {
        if (targetRoomId.isBlank()) return
        roomCreateScope.launch {
            // Resolve the live room document first so profile In-room cards carry its real DP.
            val room = withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = java.net.URLEncoder.encode(targetRoomId, "UTF-8")
                    val connection = (URL("https://zyora-server-emo9.onrender.com/api/rooms?roomId=$encoded").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                        setRequestProperty("Accept", "application/json")
                    }
                    try {
                        if (connection.responseCode !in 200..299) error("Room details unavailable")
                        val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        val saved = root.optJSONObject("room") ?: root
                        val rawImage = sequenceOf("dp", "image", "roomDp", "Room dp", "roomImage", "imageUrl", "avatar", "photo")
                            .map { saved.optString(it, "").trim() }
                            .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }
                            .orEmpty()
                        val image = when {
                            rawImage.startsWith("data:image/", true) || rawImage.isBlank() ->
                                "https://zyora-server-emo9.onrender.com/api/rooms/image?roomId=$encoded"
                            rawImage.startsWith("/") -> "https://zyora-server-emo9.onrender.com$rawImage"
                            else -> rawImage
                        }
                        HurryRoom(
                            id = saved.optString("roomId", saved.optString("id", targetRoomId)).ifBlank { targetRoomId },
                            name = saved.optString("name", saved.optString("roomName", "Room")).ifBlank { "Room" },
                            image = image,
                            country = sequenceOf("countryName", "country", "countryCode")
                                .map { saved.optString(it, "").trim() }
                                .firstOrNull { it.isNotBlank() && it != "null" }.orEmpty(),
                            accountId = saved.optString("accountId", targetRoomId).ifBlank { targetRoomId },
                            locked = saved.optBoolean("isLocked", false)
                        )
                    } finally { connection.disconnect() }
                }.getOrElse {
                    val encoded = java.net.URLEncoder.encode(targetRoomId, "UTF-8")
                    HurryRoom(
                        id = targetRoomId,
                        name = "Room",
                        image = "https://zyora-server-emo9.onrender.com/api/rooms/image?roomId=" + encoded,
                        country = "",
                        accountId = targetRoomId
                    )
                }
            }
            tryOpenRoom(room)
        }
    }
    var openedChat by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var openedMePage by remember { mutableStateOf<String?>(null) }
    var openedFamilyFromBanner by remember { mutableStateOf(false) }
    var openedLeaderboard by remember { mutableStateOf<String?>(null) }
    var openedInvite by remember { mutableStateOf(false) }
    var openedSearch by remember { mutableStateOf(false) }
    var openedRoomSupport by remember { mutableStateOf(false) }
    var openedRoyalRecharge by remember { mutableStateOf(false) }
    var openedPublicProfile by remember { mutableStateOf<RoomProfileUser?>(null) }
    var openedFamilyId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {
        when {
            openedRoyalRecharge -> openedRoyalRecharge = false
            openedFamilyId != null -> openedFamilyId = null
            discoverPage -> discoverPage = false
            openedPublicProfile != null -> openedPublicProfile = null
            openedRoomSupport -> openedRoomSupport = false
            openedSearch -> openedSearch = false
            openedLeaderboard != null -> openedLeaderboard = null
            openedInvite -> openedInvite = false
            openedChat != null -> openedChat = null
            openedMePage != null -> openedMePage = null
            openedRoom != null -> { openedRoom = null; roomSession = null }
            tab != HurryTab.HOME -> tab = HurryTab.HOME
            homeMine -> homeMine = false
            // Stay on the current root screen rather than closing the app.
            else -> Unit
        }
    }

    HurryTheme {
        Box(Modifier.fillMaxSize().navigationBarsPadding()) {
            if (roomSession != null) {
                Box(if (openedRoom != null) Modifier.fillMaxSize() else Modifier.size(1.dp).alpha(0f)) {
                    key(roomSession!!.id) {
                RoomPage(
                    isCovered = (openedRoom == null || openedFamilyId != null || openedRoyalRecharge || openedPublicProfile != null || openedRoomSupport || openedSearch || openedLeaderboard != null || openedInvite || openedChat != null || openedMePage != null),
                    roomOwner = RoomPageOwner(
                        id = roomSession!!.id,
                        accountId = roomSession!!.accountId.ifBlank { roomSession!!.id },
                        name = roomSession!!.name,
                        image = roomSession!!.image,
                        country = roomSession!!.country
                    ),
                    currentUser = RoomPageCurrentUser(id = userId, uid = userId, accountId = authPrefs.getString("accountId", userId).orEmpty(), name = authPrefs.getString("name", "User").orEmpty(), image = authPrefs.getString("image", "").orEmpty()),
                    onOpenPublicProfile = { profile -> openedPublicProfile = profile },
                    onBack = { openedRoom = null; roomSession = null },
                    onRoomSupport = { openedRoomSupport = true },
                    onJoinRoom = { targetRoomId -> tryOpenRoomById(targetRoomId) },
                    onKickNotice = { notice ->
                        if (notice.optBoolean("blocked", false)) {
                            roomBlockedPopup = JSONObject(notice.toString())
                        } else {
                            // A live kick acknowledgement takes priority over any stale
                            // access-denied popup left by the room socket.
                            roomBlockedPopup = null;
                            // A kick immediately returns the user to Home and shows the
                            // acknowledgement card there. The restriction toast is deferred
                            // until the user taps Got it on that card.
                            tab = HurryTab.HOME
                            homeMine = false
                            openedRoom = null
                            roomSession = null
                            roomKickNotice = JSONObject(notice.toString())
                        }
                    },
                    onClose = {
                        if (keptRoom?.id == openedRoom?.id) {
                            keptRoom = null
                            authPrefs.edit().remove("kept_room_data").apply()
                        }
                        openedRoom = null
                        roomSession = null
                    },
                    onKeepRoom = { roomName, roomImage, roomId ->
                        val active = openedRoom
                        val miniRoom = HurryRoom(
                            id = roomId.ifBlank { active?.id.orEmpty() },
                            name = roomName.ifBlank { active?.name ?: "Room" },
                            image = roomImage.ifBlank { active?.image.orEmpty() },
                            country = active?.country.orEmpty(),
                            accountId = active?.accountId?.ifBlank { active.id } ?: roomId
                        )
                        keptRoom = miniRoom
                        // Keep is session-only: the mini-room bubble must not survive app close.
                        authPrefs.edit().remove("kept_room_data").apply()
                        // Keep RoomPage composed and connected; only hide its visual host.
                        openedRoom = null
                    }
                )
                    }
                }
            }
            if (openedFamilyFromBanner) {
                Family(
                    onBack = { openedFamilyFromBanner = false },
                    onOpenFamily = { familyId -> openedFamilyId = familyId }
                )
            } else if (openedRoyalRecharge) {
                RoyalRecharge(onBack = { openedRoyalRecharge = false })
            } else if (openedFamilyId != null) {
                FamilyProfile(familyId = openedFamilyId!!, onBack = { openedFamilyId = null }, onOpenChat = { uid, name, image -> openedFamilyId = null; openedChat = Triple(uid, name, image) }, onOpenProfile = { profile -> openedFamilyId = null; openedPublicProfile = profile })
            } else if (openedPublicProfile != null) {
                PublicProfile(user=openedPublicProfile!!,onBack={openedPublicProfile=null},onMessage={ val profile = openedPublicProfile!!; val receiverId = profile.accountId?.takeIf { it.isNotBlank() } ?: profile.id?.takeIf { it.isNotBlank() } ?: profile.uid.orEmpty(); if (receiverId.isNotBlank() && receiverId != userId) { openedChat = Triple(receiverId, profile.name, profile.image); openedPublicProfile = null } },currentUserId=userId,onJoinRoom={ targetRoomId -> openedPublicProfile=null; tryOpenRoomById(targetRoomId) },onOpenFamily={ id -> openedFamilyId=id; openedPublicProfile=null })
            } else if (openedRoomSupport) {
                RoomSupport(onBack = { openedRoomSupport = false })
            } else if (openedSearch) {
                SearchPage(onBack={openedSearch=false},onOpenProfile={openedPublicProfile=it;openedSearch=false},onOpenRoom={openedSearch=false;tryOpenRoom(it)})
            } else if (openedLeaderboard != null) {
                Leaderboard(onBack = { openedLeaderboard = null }, initialTab = openedLeaderboard!!, onOpenProfile = { profile -> openedPublicProfile = profile; openedLeaderboard = null })
            } else if (openedInvite) {
                InviteFriends(onBack = { openedInvite = false })
            } else if (openedChat != null) {
                val chat = openedChat!!
                NativeChatScreen(name = chat.second, image = chat.third, receiverId = chat.first, currentUserId = userId, currentAccountIdOverride = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId }, onBack = { openedChat = null }, onJoinRoom = { targetRoomId -> openedChat=null; tryOpenRoomById(targetRoomId) }, onOpenPublicProfile = { openedPublicProfile = RoomProfileUser(id = chat.first, uid = chat.first, accountId = chat.first, name = chat.second, image = chat.third); openedChat = null })
            } else if (openedRoom != null) {
                Spacer(Modifier.fillMaxSize())
            } else {
                Column(Modifier.fillMaxSize()) {
                    // Keep each root tab composed while switching. The previous host
                    // disposed inactive screens, forcing database hydration, image requests,
                    // and Socket.IO listeners to restart on every tap.
                    val tabStateHolder = rememberSaveableStateHolder()
                    Box(Modifier.weight(1f)) {
                        Box(if (tab == HurryTab.HOME) Modifier.fillMaxSize() else Modifier.size(1.dp).alpha(0f)) {
                            tabStateHolder.SaveableStateProvider(HurryTab.HOME.name) {
                                HomeScreen(
                                languageCode = languageCode,
                                selectedTab = tab,
                                unreadMessageCount = unreadMessageCount,
                                onDiscover = { discoverPage = true },
                                onTabSelected = { selected ->
                                    discoverPage = false
                                    if (selected == HurryTab.MESSAGE) {
                                        ZyoraMessageBannerState.current = null
                                        unreadMessageCount = unreadPrefs.getInt("unread_$messageIdentity", 0).coerceAtLeast(0)
                                    }
                                    tab = selected
                                },
                                onRoom = { tryOpenRoom(it) },
                                onMine = { homeMine = true },
                                onPopular = { homeMine = false },
                                onLeaderboard = { openedLeaderboard = it },
                                onInviteFriends = { openedInvite = true },
                                onSearch = { openedSearch = true },
                                onRoomSupport = { openedRoomSupport = true },
                                onFamily = {
                                    openedFamilyFromBanner = true
                                },
                                onRoyalRecharge = { openedRoyalRecharge = true },
                                onCreateMineRoom = {
                                    // A room is keyed to the user's stable account ID, not to each tap.
                                    // Once saved locally, every tap only reopens this same room.
                                    val stableOwnerId = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId }
                                    val room = mineCreatedRoom ?: HurryRoom(
                                        id = stableOwnerId.ifBlank { "mine-room" },
                                        name = "Room",
                                        image = authPrefs.getString("image", "").orEmpty().ifBlank { "https://zyora-server-emo9.onrender.com/default-avatar.png" },
                                        country = authPrefs.getString("country", "").orEmpty(),
                                        accountId = stableOwnerId.ifBlank { userId }
                                    ).also {
                                        authPrefs.edit()
                                            .putBoolean("${mineRoomKey}_created", true)
                                            .putString("${mineRoomKey}_id", it.id)
                                            .putString("${mineRoomKey}_name", it.name)
                                            .putString("${mineRoomKey}_image", it.image)
                                            .putString("${mineRoomKey}_country", it.country)
                                            .putString("${mineRoomKey}_account_id", it.accountId)
                                            .apply()
                                        mineCreatedRoom = it
                                        roomCreateScope.launch {
                                            withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val payload = JSONObject()
                                                        .put("accountId", it.accountId)
                                                        .put("roomId", it.id)
                                                        .put("id", it.id)
                                                        .put("name", it.name)
                                                        .put("roomName", it.name)
                                                        .put("dp", it.image)
                                                        .put("roomDp", it.image)
                                                        .put("country", it.country)
                                                        .put("roomAdmin", it.accountId)
                                                        .put("message", it.name + "'s Room Notice")
                                                        .put("theme", "default")
                                                    val idToken = ProfilePersistence.firebaseIdToken() ?: error("Please sign in again.")
                                                    val connection = (URL("https://zyora-server-emo9.onrender.com/api/rooms").openConnection() as HttpURLConnection).apply {
                                                        requestMethod = "PUT"
                                                        connectTimeout = 10000
                                                        readTimeout = 10000
                                                        doOutput = true
                                                        setRequestProperty("Content-Type", "application/json")
                                                        setRequestProperty("Authorization", "Bearer $idToken")
                                                    }
                                                    connection.outputStream.use { output -> output.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                                                    runCatching { connection.inputStream.close() }
                                                    connection.disconnect()
                                                }
                                            }
                                        }
                                    }
                                    // A newly created room is entered immediately; include this entry in Recent too.
                                    val recentOwnerAccountId = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId }
                                    RecentRoomHistory.record(context, recentOwnerAccountId, room)
                                    if (roomSession?.id != room.id) roomSession = room
                                    openedRoom = room
                                },
                                mineCreatedRoom = mineCreatedRoom,
                                mineSelected = homeMine,
                            )
                            }
                        }
                        Box(if (tab == HurryTab.MESSAGE) Modifier.fillMaxSize() else Modifier.size(1.dp).alpha(0f)) {
                            tabStateHolder.SaveableStateProvider(HurryTab.MESSAGE.name) {
                                MessageScreen(onChat = { uid, name, image ->
                                openedChat = Triple(uid, name, image)
                            }, onJoinRoom = { targetRoomId -> tryOpenRoomById(targetRoomId) }, onOpenProfile = { profile -> openedPublicProfile = profile })
                            }
                        }
                        Box(if (tab == HurryTab.ME) Modifier.fillMaxSize() else Modifier.size(1.dp).alpha(0f)) {
                            tabStateHolder.SaveableStateProvider(HurryTab.ME.name) {
                                when (openedMePage) {
                                null -> MeScreen(languageCode = languageCode,onOpen = { openedMePage = it }, onPublicProfile = { openedPublicProfile = it })
                                "Coins" -> CoinsNativePage(onBack = { openedMePage = null }, onChat = { uid, name, image -> openedMePage = null; openedChat = Triple(uid, name, image) })
                                "Diamonds" -> DiamondsNativePage(onBack = { openedMePage = null })
                                "Invite Friends" -> InviteFriends(onBack = { openedMePage = null })
                                "Family" -> Family(
                                    onBack = { openedMePage = null },
                                    onOpenFamily = { familyId -> openedFamilyId = familyId }
                                )
                                "Level" -> Level(onBack = { openedMePage = null })
                                "Medal" -> MedalScreen(onBack = { openedMePage = null })
                                "Store" -> StorePage(onBack = { openedMePage = null }, userId = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId })
                                "Bag" -> StorePage(onBack = { openedMePage = null }, initialView = "bag", userId = authPrefs.getString("accountId", userId).orEmpty().ifBlank { userId })
                                "Seller Center" -> SellerCenter(onBack = { openedMePage = null }, userId = userId, accountId = authPrefs.getString("accountId", "").orEmpty(), ownerName = authPrefs.getString("name", "").orEmpty(), ownerAvatar = authPrefs.getString("image", "").orEmpty())
                                "SVIP" -> SvipPage(onBack = { openedMePage = null })
                                "Language Setting" -> LanguagePage(selectedLanguage = languageCode, onLanguageSelected = { code -> languageCode = code; languagePrefs.edit().putString("appLanguage", code).apply() }, onBack = { openedMePage = null })
                                "Settings" -> SettingsPage(languageCode = languageCode, onBack = { openedMePage = null }, onLogout = {
                                    // Fully end the previous Firebase session and clear cached auth identity.
                                    FirebaseAuth.getInstance().signOut()
                                    authPrefs.edit()
                                        .remove("uid")
                                        .remove("name")
                                        .remove("phone")
                                        .remove("image")
                                        .remove("accountId")
                                        .remove("email")
                                        .remove("idToken")
                                        .apply()
                                    openedMePage = null
                                    onLogout()
                                })
                                "Customer Service" -> HurrySupport(onBack = { openedMePage = null })
                                "Help & Feedback" -> HelpFeedbackPage(onBack = { openedMePage = null })
                                "Friends", "Fans", "Following", "Visitors" -> FollowPage(
                                    openedMePage!!,
                                    onBack = { openedMePage = null },
                                    onOpenProfile = { profile -> openedMePage = null; openedPublicProfile = profile },
                                    onOpenChat = { receiverId, name, image -> openedMePage = null; if (receiverId.isNotBlank() && receiverId != userId) openedChat = Triple(receiverId, name, image) }
                                )
                                else -> FollowPage(
                                    openedMePage!!,
                                    onBack = { openedMePage = null },
                                    onOpenProfile = { profile -> openedMePage = null; openedPublicProfile = profile },
                                    onOpenChat = { receiverId, name, image -> openedMePage = null; if (receiverId.isNotBlank() && receiverId != userId) openedChat = Triple(receiverId, name, image) }
                                )
                            }
                        }
                    }
                    }
                }
                if (discoverPage && tab == HurryTab.HOME && openedMePage == null) DiscoverPage()
                if ((tab != HurryTab.HOME || discoverPage) && openedMePage == null) {
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            HurryBottomNav(tab, languageCode = languageCode, unreadMessageCount = unreadMessageCount, discoverSelected = discoverPage, onDiscover = { discoverPage = true }, onTab = { selected ->
                                discoverPage = false
                                if (selected == HurryTab.MESSAGE) {
                                    ZyoraMessageBannerState.current = null
                                    unreadMessageCount = unreadPrefs.getInt("unread_$messageIdentity", 0).coerceAtLeast(0)
                                }
                                tab = selected
                                if (selected != HurryTab.ME) openedMePage = null
                                if (selected == HurryTab.HOME) homeMine = false
                            })
                        }
                    }
                }
            }
            if (keptRoom != null) {
                KeptRoomGlobalOverlay(
                    room = keptRoom!!,
                    onOpen = {
                        // Resume the retained live room session directly without a second join.
                        keptRoom?.let { room ->
                            if (roomSession?.id != room.id) roomSession = room
                            // The mini-room is a global return target: close any covering
                            // profile/chat surface before revealing the retained live room.
                            openedPublicProfile = null
                            openedFamilyId = null
                            openedChat = null
                            openedRoomSupport = false
                            openedSearch = false
                            openedLeaderboard = null
                            openedInvite = false
                            openedRoom = room
                            keptRoom = null
                            authPrefs.edit().remove("kept_room_data").apply()
                        }
                    },
                    onExit = {
                        openedRoom = null
                        roomSession = null
                        keptRoom = null
                        authPrefs.edit().remove("kept_room_data").apply()
                    }
                )
            }

            if (incomingMessageBanner != null && openedChat == null && openedPublicProfile == null &&
                (tab == HurryTab.HOME || tab == HurryTab.ME || openedRoom != null)) {
                val banner = incomingMessageBanner
                Box(
                    Modifier.fillMaxSize().statusBarsPadding().padding(top = 8.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Row(
                        Modifier.fillMaxWidth(0.94f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = banner.senderAvatar.ifBlank {
                                "https://zyora-server-emo9.onrender.com/default-avatar.png"
                            },
                            contentDescription = "Sender avatar",
                            modifier = Modifier.size(42.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                        Column(
                            Modifier.weight(1f).padding(start = 9.dp, end = 8.dp)
                        ) {
                            Text(
                                banner.senderName,
                                color = Color(0xFF171717),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                banner.messageText,
                                color = Color(0xFF555555),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                        androidx.compose.material3.Button(
                            onClick = {
                                val message = banner
                                openedRoomSupport = false
                                openedSearch = false
                                openedMePage = null
                                openedChat = Triple(message.senderId, message.senderName, message.senderAvatar)
                                ZyoraMessageBannerState.current = null
                            },
                            modifier = Modifier.height(34.dp).width(64.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2583F7),
                                contentColor = Color.White
                            )
                        ) {
                            Text("View", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            roomKickNotice?.let { notice ->
                val expiresAt = notice.optLong("expiresAt", 0L)
                val remainingMs = (expiresAt - kickNoticeNow).coerceAtLeast(0L)
                val remainingMinutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(0L)
                val ownerId = notice.optString("ownerId", notice.optString("roomId"))
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f)).clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(12.dp))
                            .background(Color.White).padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AsyncImage(
                            model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261106_003241.png",
                            contentDescription = "Room restriction",
                            modifier = Modifier.size(76.dp),
                            contentScale = ContentScale.Fit
                        )
                        Text(
                            "You are kicked out of the room",
                            color = Color(0xFF202020), fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(top = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text("By", color = Color(0xFF555555), fontSize = 12.sp)
                            val ownerImage = notice.optString("ownerImage")
                            if (ownerImage.isNotBlank()) AsyncImage(
                                model = ownerImage, contentDescription = "Room owner avatar",
                                modifier = Modifier.padding(start = 7.dp).size(27.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                            Text("Room owner", color = Color(0xFF555555), fontSize = 12.sp, modifier = Modifier.padding(start = 7.dp))
                            Text(
                                notice.optString("ownerName", "Room Owner"),
                                color = Color(0xFF202020), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 5.dp)
                            )
                            AsyncImage(
                                model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261027_235537.png", contentDescription = "Owner tag",
                                modifier = Modifier.padding(start = 5.dp).height(17.dp).widthIn(max = 42.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        if (ownerId in setOf("100002", "100003", "500001", "500002", "500003", "500004", "500005", "500005", "500005", "500005", "500005", "500005")) {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261101_125212.png",
                                    contentDescription = "Owner ID badge",
                                    modifier = Modifier.height(17.dp).widthIn(max = 30.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Text(ownerId, color = Color(0xFF555555), fontSize = 11.sp, modifier = Modifier.padding(start = 5.dp))
                            }
                        } else {
                            Text("ID: $ownerId", color = Color(0xFF555555), fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                        androidx.compose.material3.Button(
                            onClick = {
                                // Got it only acknowledges the kick card.
                                // The restriction popup is shown only on a later re-entry attempt.
                                roomKickNotice = null
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 18.dp).height(44.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF2583F7))
                        ) { Text("Got it", color = Color.White, fontWeight = FontWeight.Bold) }
                    }
                }
            }
            roomAccessPromptRoom?.let { lockedRoom ->
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f)), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(16.dp)).background(Color.White).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Room Locked", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF202020))
                        Spacer(Modifier.height(24.dp))
                        PasswordInputBoxes(roomAccessPassword) { roomAccessPassword = it }
                        if (roomAccessError) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Password incorrect",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.clip(RoundedCornerShape(5.dp))
                                    .background(Color.Black.copy(alpha = 0.70f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                        androidx.compose.material3.Button(
                            onClick = { if (roomAccessPassword.length == 4) tryOpenRoom(lockedRoom, roomAccessPassword) },
                            enabled = roomAccessPassword.length == 4 && !roomAccessCheckInProgress,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(24.dp)
                        ) { Text("Enter the room", color = Color.White, fontWeight = FontWeight.SemiBold) }
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable { roomAccessPromptRoom = null; roomAccessPassword = ""; roomAccessError = false }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text("Cancel", color = Color(0xFF777777), fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    }
                }
            }
            roomBlockedPopup?.let { notice ->
                val untilTime = notice.optLong("expiresAt", 0L).takeIf { it > 0L }?.let {
                    java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(it))
                } ?: "later"
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            notice.optBoolean("checkFailed", false) -> "Please try again"
                            notice.optBoolean("blockedByOwner", false) -> "You're blocked by Room owner"
                            else -> "You can't join until $untilTime"
                        },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.30f))
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
            LuckyBagNotificationSlider(
                currentUserId = userId,
                onGoToRoom = { roomId, roomName ->
                    tryOpenRoom(HurryRoom(
                        id = roomId,
                        name = roomName.ifBlank { "Room" },
                        image = "",
                        country = "",
                        accountId = roomId
                    ))
                }
            )
            NotificationController()
        }
    }
}



@Composable
private fun KeptRoomGlobalOverlay(room: HurryRoom, onOpen: () -> Unit, onExit: () -> Unit) {
    var dragOffset by remember(room.id) { mutableStateOf(Offset.Zero) }
    var isDragging by remember(room.id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val music = rememberInfiniteTransition(label = "kept-room-global-music")
    val phase by music.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "kept-room-global-wave"
    )

    Box(Modifier.fillMaxSize()) {
        if (isDragging) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(190.dp)
                    .offset(x = 95.dp, y = 95.dp)
                    .background(Color(0xFFE53935), CircleShape),
                contentAlignment = Alignment.TopStart
            ) {
                Canvas(Modifier.padding(start = 38.dp, top = 38.dp).size(42.dp)) {
                    drawCircle(Color.White, radius = size.width * 0.18f)
                    drawCircle(Color.White, radius = size.width * 0.42f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
                }
            }
        }

        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 180.dp)
                .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
                .size(60.dp)
                .border(2.dp, Color.White, CircleShape)
                .clip(CircleShape)
                .pointerInput(room.id) {
                    detectDragGestures(
                        onDragStart = { isDragging = true },
                        onDragEnd = {
                            val exitY = with(density) { 50.dp.toPx() }
                            val exitX = with(density) { 20.dp.toPx() }
                            val shouldExit = dragOffset.y > exitY || (dragOffset.y > 20f && dragOffset.x > exitX)
                            isDragging = false
                            dragOffset = Offset.Zero
                            if (shouldExit) onExit()
                        },
                        onDragCancel = {
                            isDragging = false
                            dragOffset = Offset.Zero
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffset += amount
                        }
                    )
                }
                .clickable(enabled = !isDragging, onClick = onOpen),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = room.image.ifBlank { "https://zyora-server-emo9.onrender.com/default-avatar.png" },
                contentDescription = "Kept room",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = ContentScale.Crop
            )
            Canvas(Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val heights = listOf(0.30f, 0.48f, 0.36f)
                val offsets = listOf(-7f, 0f, 7f)
                heights.forEachIndexed { index, base ->
                    val pulse = kotlin.math.abs(kotlin.math.sin((phase * 2f * Math.PI) + index * 1.35f)).toFloat()
                    val halfHeight = size.height * (base * (0.55f + pulse * 0.65f)) / 2f
                    drawLine(
                        color = Color.White,
                        start = Offset(centerX + offsets[index].dp.toPx(), centerY - halfHeight),
                        end = Offset(centerX + offsets[index].dp.toPx(), centerY + halfHeight),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}