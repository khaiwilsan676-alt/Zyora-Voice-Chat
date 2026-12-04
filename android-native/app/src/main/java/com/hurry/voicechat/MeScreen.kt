package com.hurry.voicechat

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import android.content.ContextWrapper
import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.google.firebase.auth.FirebaseAuth
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.TimeUnit
import java.net.HttpURLConnection
import java.net.URL
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter

private const val RAW_ME = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/"

private data class MeMenu(val label: String, val asset: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeScreen(onOpen: (String) -> Unit = {}, onPublicProfile: (RoomProfileUser) -> Unit = {}, languageCode: String = "en") {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val uid = prefs.getString("uid", "") ?: ""
    var showCdKeySheet by remember { mutableStateOf(false) }
    var cdKeyInput by remember { mutableStateOf("") }
    var cdKeyAction by remember(uid) {
        mutableStateOf(if (prefs.getBoolean("cd_key_apply_used_$uid", false)) "Exchange" else "Apply")
    }
    var cdKeyBusy by remember { mutableStateOf(false) }
    val cdKeyScope = rememberCoroutineScope()

    // Restore Apply/Exchange from the server, so uninstalling/reinstalling
    // the app cannot reset an already-issued key back to Apply.
    LaunchedEffect(uid) {
        if (uid.isBlank()) return@LaunchedEffect
        val statusResult = withContext(Dispatchers.IO) {
            runCatching {
                val firebaseUser = FirebaseAuth.getInstance().currentUser
                val token = if (firebaseUser != null) {
                    Tasks.await(firebaseUser.getIdToken(false), 30, TimeUnit.SECONDS).token
                } else {
                    prefs.getString("idToken", null)
                }?.takeIf { it.isNotBlank() } ?: error("No auth token")
                val connection = (URL("https://zyora-server-emo9.onrender.com/api/cd-key/status").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 15000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Cache-Control", "no-store")
                }
                val response = connection.responseCode
                val stream = if (response in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                connection.disconnect()
                val json = JSONObject(body)
                if (response !in 200..299 || !json.optBoolean("success")) error("CD-Key status unavailable")
                json.optBoolean("alreadyIssued")
            }
        }
        if (statusResult.getOrNull() == true) {
            prefs.edit().putBoolean("cd_key_apply_used_$uid", true).apply()
            cdKeyAction = "Exchange"
        }
    }

    SideEffect {
        var currentContext: Context = context
        while (currentContext !is Activity && currentContext is ContextWrapper) {
            currentContext = currentContext.baseContext
        }
        if (currentContext is Activity) {
            currentContext.window.statusBarColor = android.graphics.Color.TRANSPARENT
            currentContext.window.isStatusBarContrastEnforced = false
        }
    }
    
    val email = prefs.getString("email", "") ?: ""
    // Never read the on-device profile database during composition: disk I/O here
    // blocks the main thread on every first Me-tab composition.
    var cachedProfile by remember(uid) { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(uid) {
        cachedProfile = withContext(Dispatchers.IO) {
            runCatching { NativeIndexDatabase(context).loadProfile(uid) }.getOrNull()
        }
    }
    var name by remember(uid, email, cachedProfile) {
        mutableStateOf(
            cachedProfile?.optString("name")?.takeIf { it.isNotBlank() && it != "null" && it.lowercase() !in listOf("guest","user","null","undefined") }
                ?: prefs.getString("name", "")?.takeIf { it.isNotBlank() && it.lowercase() !in listOf("guest","user","null","undefined") }
                ?: email.substringBefore("@").takeIf { it.isNotBlank() }
                ?: "Zyora User"
        )
    }
    var photo by remember(uid, cachedProfile) {
        mutableStateOf(
            sequenceOf("image", "dp", "photo", "photoURL", "photoUrl", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture").map { key -> cachedProfile?.optString(key, "").orEmpty().trim().ifBlank { prefs.getString(key, "").orEmpty().trim() } }.firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }.orEmpty()
        )
    }
    val savedAccount = prefs.getString("accountNumber", null)?.takeIf { it.isNotBlank() }
        ?: prefs.getString("accountId", "") ?: ""
    val assignedSpecialId = cachedProfile?.optString("vipId", "").orEmpty().trim().takeIf {
        it.matches(Regex("\\d{1,20}")) &&
            (cachedProfile?.optLong("vipIdExpiresAt", 0L) ?: 0L).let { expiry -> expiry == 0L || expiry > System.currentTimeMillis() } &&
            cachedProfile?.optBoolean("vipIdBadge", false) == true
    }
    val account = assignedSpecialId ?: savedAccount.ifBlank { nativeMeAccountNumber(uid) }
    val visitorUserId = prefs.getString("accountId", "").orEmpty().ifBlank { uid }
    // Keep the seller flag stable while the rest of the profile refreshes.
    // Its authoritative value is loaded by the lightweight seller-status endpoint.
    var sellerCenterActive by remember(uid) { mutableStateOf(false) }
    val initialFollowSnapshot = remember(visitorUserId) { SocialFollowApi.cachedSnapshot(context, visitorUserId) }
    // Visitor totals are hydrated from the local cache asynchronously below.
    var visitorCount by remember(visitorUserId, uid) { mutableIntStateOf(0) }
    var fansCount by remember(uid) { mutableIntStateOf(initialFollowSnapshot?.followers ?: 0) }
    var friendsCount by remember(uid) { mutableIntStateOf(initialFollowSnapshot?.friends ?: 0) }
    var followingCount by remember(uid) { mutableIntStateOf(initialFollowSnapshot?.followingCount ?: 0) }
    var followCountsReady by remember(uid) { mutableStateOf(initialFollowSnapshot != null) }
    val visitorIdentityAliases = remember(visitorUserId, uid) { setOf(visitorUserId, uid, prefs.getString("id", "").orEmpty()).filter { it.isNotBlank() }.toSet() }
    LaunchedEffect(visitorUserId) {
        if (visitorUserId.isNotBlank()) {
            SocialFollowApi.cachedSnapshot(context, visitorUserId)?.let { fansCount=it.followers; followingCount=it.followingCount; friendsCount=it.friends; followCountsReady=true }
            SocialFollowApi.snapshot(context, visitorUserId, visitorUserId)?.let { fansCount=it.followers; followingCount=it.followingCount; friendsCount=it.friends; followCountsReady=true }
        }
    }
    val followScope = rememberCoroutineScope()
    DisposableEffect(visitorUserId) {
        if (visitorUserId.isBlank()) return@DisposableEffect onDispose { }
        val socket = IO.socket(SocketIOConfig.BASE_URL, IO.Options().apply { transports=arrayOf("websocket"); reconnection=true })
        val refresh: suspend () -> Unit = {
            SocialFollowApi.snapshot(context, visitorUserId, visitorUserId)?.let {
                fansCount=it.followers; followingCount=it.followingCount; friendsCount=it.friends; followCountsReady=true
            }
        }
        val followListener = Emitter.Listener { followScope.launch { refresh() } }
        val visitorListener = Emitter.Listener { args ->
            val event = args.firstOrNull() as? JSONObject ?: return@Listener
            val visitor = event.optJSONObject("visitor") ?: return@Listener
            val profileAliases = event.optJSONArray("profileAliases")
            val matchesCurrentProfile = visitorIdentityAliases.contains(event.optString("profileId")) ||
                event.optString("profileId") == visitorUserId ||
                (0 until (profileAliases?.length() ?: 0)).any { index ->
                    visitorIdentityAliases.contains(profileAliases?.optString(index).orEmpty()) ||
                        profileAliases?.optString(index).orEmpty() == visitorUserId
                }
            if (!matchesCurrentProfile || visitor.optString("id").isBlank()) return@Listener
            followScope.launch {
                val count = withContext(Dispatchers.IO) {
                    val historyKey = "visitor_history:" + visitorUserId + ":received"
                    val db = NativeIndexDatabase(context)
                    val root = db.loadProfile(historyKey) ?: JSONObject().put("visitors", org.json.JSONArray())
                    val previous = root.optJSONArray("visitors") ?: org.json.JSONArray()
                    val visitorId = visitor.optString("id")
                    val now = event.optLong("lastViewedAt", System.currentTimeMillis())
                    val next = org.json.JSONArray()
                    var matched = false
                    for (index in 0 until previous.length()) {
                        val old = previous.optJSONObject(index) ?: continue
                        if (old.optString("id") == visitorId) {
                            next.put(JSONObject(old.toString())
                                .put("name", visitor.optString("name", old.optString("name", "User")))
                                .put("avatar", visitor.optString("avatar", old.optString("avatar")))
                                .put("gender", visitor.optString("gender", old.optString("gender")))
                                .put("lastViewedAt", now)
                                .put("viewCount", old.optInt("viewCount", 1).coerceAtLeast(1) + 1))
                            matched = true
                        } else if (next.length() < 19) next.put(old)
                    }
                    if (!matched) next.put(0, JSONObject()
                        .put("id", visitorId).put("name", visitor.optString("name", "User"))
                        .put("avatar", visitor.optString("avatar")).put("gender", visitor.optString("gender"))
                        .put("lastViewedAt", now).put("viewCount", 1))
                    db.saveProfile(historyKey, JSONObject().put("visitors", next))
                    listOf("received", "sent").sumOf { type ->
                        val entries = db.loadProfile("visitor_history:" + visitorUserId + ":" + type)?.optJSONArray("visitors") ?: org.json.JSONArray()
                        (0 until entries.length()).sumOf { index -> entries.optJSONObject(index)?.optInt("viewCount", 1)?.coerceAtLeast(1) ?: 0 }
                    }
                }
                visitorCount = count
            }
        }
        val sellerStatusListener = Emitter.Listener { args ->
            val event = args.firstOrNull() as? JSONObject ?: return@Listener
            val targetIds = listOf(
                event.optString("uid"), event.optString("userId"),
                event.optString("accountId"), event.optString("accountNumber")
            ).filter { it.isNotBlank() }.toSet()
            val currentIds = listOf(uid, visitorUserId, account, savedAccount)
                .filter { it.isNotBlank() }.toSet()
            if (targetIds.isEmpty() || targetIds.none { it in currentIds }) return@Listener
            val active = event.optBoolean("active", false)
            followScope.launch {
                sellerCenterActive = active
                val updatedProfile = JSONObject((cachedProfile ?: JSONObject()).toString())
                    .put("coinSellerTag", active)
                    .put("coinSeller", active)
                    .put("sellerTag", active)
                cachedProfile = updatedProfile
                withContext(Dispatchers.IO) {
                    val profileDb = NativeIndexDatabase(context)
                    profileDb.saveProfileIfChanged(uid, updatedProfile)
                    if (visitorUserId.isNotBlank() && visitorUserId != uid) {
                        profileDb.saveProfileIfChanged(visitorUserId, updatedProfile)
                    }
                }
            }
        }
        val register = Emitter.Listener {
            followScope.launch {
                val idToken = SocketIOConfig.getFirebaseIdToken() ?: return@launch
                socket.emit("register", JSONObject().put("userId", uid.ifBlank { visitorUserId })
                    .put("accountId", visitorUserId).put("deviceName", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                    .put("idToken", idToken))
            }
        }
        socket.on("follow_updated", followListener)
        socket.on("profile_follow_updated", followListener)
        socket.on("profile_visitor_updated", visitorListener)
        socket.on("seller_center_status_updated", sellerStatusListener)
        socket.on(Socket.EVENT_CONNECT, register)
        socket.connect()
        if (socket.connected()) followScope.launch {
            val idToken = SocketIOConfig.getFirebaseIdToken() ?: return@launch
            socket.emit("register", JSONObject().put("userId", uid.ifBlank { visitorUserId })
                .put("accountId", visitorUserId).put("deviceName", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                .put("idToken", idToken))
        }
        onDispose {
            socket.off("follow_updated", followListener)
            socket.off("profile_follow_updated", followListener)
            socket.off("profile_visitor_updated", visitorListener)
            socket.off("seller_center_status_updated", sellerStatusListener)
            socket.off(Socket.EVENT_CONNECT, register)
            socket.disconnect()
            socket.close()
        }
    }
    LaunchedEffect(visitorUserId) {
        if (visitorUserId.isBlank()) {
            visitorCount = 0
        } else {
            val historyKey = "visitor_history:" + visitorUserId + ":received"
            val cachedTotal = withContext(Dispatchers.IO) {
                val db = NativeIndexDatabase(context)
                listOf("received", "sent").sumOf { type ->
                    val entries = db.loadProfile("visitor_history:" + visitorUserId + ":" + type)?.optJSONArray("visitors") ?: org.json.JSONArray()
                    (0 until entries.length()).sumOf { index -> entries.optJSONObject(index)?.optInt("viewCount", 1)?.coerceAtLeast(1) ?: 0 }
                }
            }
            if (cachedTotal > visitorCount) visitorCount = cachedTotal
            val rows = withContext(Dispatchers.IO) {
                val localDb = NativeIndexDatabase(context)
                var total = 0
                listOf("received", "sent").forEach { type ->
                    val remoteRows = runCatching {
                        val url = URL("https://zyora-server-emo9.onrender.com/api/profile-visitors?userId=" +
                            java.net.URLEncoder.encode(visitorUserId, "UTF-8") + "&type=" + type)
                        val connection = (url.openConnection() as HttpURLConnection).apply {
                            connectTimeout = 7000; readTimeout = 8000; requestMethod = "GET"
                            setRequestProperty("Cache-Control", "no-cache")
                        }
                        try {
                            if (connection.responseCode !in 200..299) error("Visitor history unavailable")
                            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                            root.optJSONArray("visitors")
                        } finally { connection.disconnect() }
                    }.getOrNull()
                    val cachedRows = localDb.loadProfile("visitor_history:" + visitorUserId + ":" + type)?.optJSONArray("visitors")
                    val acceptedRemoteRows = remoteRows?.takeIf { it.length() > 0 || cachedRows == null || cachedRows.length() == 0 }
                    val entries = acceptedRemoteRows ?: cachedRows ?: org.json.JSONArray()
                    if (acceptedRemoteRows != null) {
                        localDb.saveProfile("visitor_history:" + visitorUserId + ":" + type,
                            JSONObject().put("visitors", acceptedRemoteRows).put("updatedAt", System.currentTimeMillis()))
                    }
                    total += (0 until entries.length()).sumOf { index ->
                        entries.optJSONObject(index)?.optInt("viewCount", 1)?.coerceAtLeast(1) ?: 0
                    }
                }
                total
            }
            if (rows > 0 || cachedTotal == 0) visitorCount = rows
            else visitorCount = maxOf(visitorCount, cachedTotal)
        }
    }
    val phone = prefs.getString("phone", "") ?: ""
    val displayPhoto = photo
    var profileCountry by remember(uid, cachedProfile) { mutableStateOf(sequenceOf(cachedProfile?.optString("countryName", ""), cachedProfile?.optString("country", ""), cachedProfile?.optString("countryCode", "")).map { it?.trim().orEmpty() }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()) }
    // Do not wait for the full profile endpoint (which also aggregates gift history)
    // to decide whether the Seller Center row belongs below Bag.
    LaunchedEffect(uid, account) {
        if (uid.isBlank()) return@LaunchedEffect
        ProfilePersistence.loadSellerCenterStatus(uid, account)?.let { active ->
            sellerCenterActive = active
        }
    }

    LaunchedEffect(uid, account) {
        if (uid.isBlank()) return@LaunchedEffect
        val profileDb = NativeIndexDatabase(context)
        val cached = withContext(Dispatchers.IO) { runCatching { profileDb.loadProfile(uid) }.getOrNull() }
        if (cached != null) cachedProfile = cached
        // Seller Center activation is owner-controlled and must be checked against
        // the server whenever Me opens; a fresh local profile can still have a stale tag.
        val profile = ProfilePersistence.load(
            TargetUser(id = uid, uid = uid, accountId = account, displayAccountNumber = account)
        ) ?: cached ?: return@LaunchedEffect
        // Use the same persisted seller flags consumed by Wallet Agent as a
        // fallback when an older account has a legacy UID/account alias.
        val profileSellerActive = profile.optBoolean("coinSellerTag", false) ||
            profile.optBoolean("coinSeller", false) ||
            profile.optBoolean("sellerTag", false)
        if (profileSellerActive) sellerCenterActive = true
        withContext(Dispatchers.IO) {
            // Persist only when server data actually changed; avoid repeated SQLite writes.
            profileDb.saveProfileIfChanged(uid, profile)
            if (account.isNotBlank() && account != uid) profileDb.saveProfileIfChanged(account, profile)
        }
        cachedProfile = profile
        sequenceOf("country", "countryName", "countryCode", "country_code", "nationality", "location").map { profile.optString(it, "").trim() }.firstOrNull { it.isNotBlank() && it != "null" }?.let { profileCountry = it }
        profile.optString("name").takeIf { it.isNotBlank() && it != "null" && it.lowercase() !in listOf("guest", "user", "undefined") && it != name }?.let { name = it }
        sequenceOf("image", "dp", "photo", "photoURL", "photoUrl", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture")
            .map { profile.optString(it, "").trim() }
            .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }
            ?.takeIf { it != photo }
            ?.let { photo = it }
    }

    val topItems = buildList {
        add(MeMenu("CD-Key", "IMG_20261125_223626.png"))
        add(MeMenu("Medal", "IMG_20260915_225426.png"))
        add(MeMenu("Level", "IMG_20260915_225404.png"))
        add(MeMenu("Family", "IMG_20260915_225349.png"))
        add(MeMenu("Store", "IMG_20260915_225447.png"))
        add(MeMenu("Bag", "IMG_20260915_225506.png"))
        // Seller Center is shown only when the Owner Panel activates this account.
        if (sellerCenterActive) add(MeMenu("Seller Center", "IMG_20260915_225536.png"))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFFF1F1F1)),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Column(
                Modifier.fillMaxWidth().background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF2563EB), Color(0xFFEFF6FF), Color(0xFFF1F1F1)),
                        startY = 0f, endY = 620f
                    )
                ).padding(top = 56.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(80.dp).clickable {
                            onPublicProfile(RoomProfileUser(
                                id = uid,
                                uid = uid,
                                accountId = account.ifBlank { uid },
                                name = name,
                                image = displayPhoto,
                                country = profileCountry,
                                flag = profileCountry.takeIf { it.isNotBlank() }?.let { countryFlag(it) }.orEmpty(),
                                followers = fansCount
                            ))
                        }, contentAlignment = Alignment.Center) {
                            FallbackAsyncImage(
                                displayPhoto.ifBlank { ZYORA_DEFAULT_AVATAR_URL },
                                name,
                                Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                            NativeAvatarFrameOverlay(
                                userId = prefs.getString("accountId", uid).orEmpty().ifBlank { uid },
                                modifier = Modifier.size(84.dp).offset(y = (-3).dp),
                                gemshineOffsetY = 4.dp,
                                gemshineSizeAdjustment = 5.dp,
                                loveBeatSizeAdjustment = 5.dp,
                                fallbackUserIds = listOf(uid)
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(name, fontSize = 24.sp, fontWeight = FontWeight.Normal, color = Color(0xFF111827))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (assignedSpecialId != null || account in setOf("100002", "100003", "500001", "500002", "500003", "500004", "500005")) {
                                    Image(
                                        painter = painterResource(R.drawable.wp_img_20261101_125212),
                                        contentDescription = "Official ID",
                                        modifier = Modifier.height(22.dp).widthIn(max = 52.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                    Text(account, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
                                } else {
                                    Text("ID:$account", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
                                }
                                androidx.compose.material3.Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy ID",
                                    tint = Color(0xFF555555),
                                    modifier = Modifier.size(16.dp).clickable {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("ID", account))
                                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                    }
                                )
                            }
                            if (phone.isNotBlank()) Text(phone, fontSize = 12.sp, color = Color(0xFF4B5563))
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat(if(followCountsReady) friendsCount.toString() else "—", nativeText(languageCode, "friends"), onClick = { onOpen("Friends") })
                    DividerV()
                    Stat(if(followCountsReady) fansCount.toString() else "—", "Fans", onClick = { onOpen("Fans") })
                    DividerV()
                    Stat(if(followCountsReady) followingCount.toString() else "—", nativeText(languageCode, "following"), onClick = { onOpen("Following") })
                    DividerV()
                    Stat(visitorCount.toString(), nativeText(languageCode, "visitors"), onClick = { onOpen("Visitors") })
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen("Coins") }) {
                    FeatureImage("file_00000000f26c81f88083bc494a0f229b.png", Modifier.fillMaxSize())
                }
                Box(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen("Diamonds") }) {
                    FeatureImage("file_00000000fe848207abf557a118ff8a5b.png", Modifier.fillMaxSize())
                }
            }
        }

        item {
            AsyncImage(
                model = RAW_ME + "file_00000000a25081fbb57574619596eed8.png", null,
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).offset(y = (-40).dp).padding(bottom = 24.dp).heightIn(min = 76.dp).clip(RoundedCornerShape(8.dp)).clickable { onOpen("SVIP") },
                contentScale = ContentScale.Crop
            )
        }

        item {
            MenuCard(
                items = topItems,
                onOpen = { label ->
                    if (label == "CD-Key") {
                        showCdKeySheet = true
                    } else {
                        onOpen(label)
                    }
                },
                modifier = Modifier.offset(y = (-76).dp)
            )
        }

        item {
            val bottom = listOf("Language Setting", "Settings", "Customer Service", "Help & Feedback")
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 2.dp).offset(y = (-55).dp).clip(RoundedCornerShape(6.dp)).background(Color.White)) {
                bottom.forEach { label ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(label) }.padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MeMenuIcon(
                            type = when (label) {
                                "Language Setting" -> MeIconType.LANGUAGE
                                "Settings" -> MeIconType.SETTINGS
                                "Customer Service" -> MeIconType.SUPPORT
                                else -> MeIconType.HELP
                            }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(nativeText(languageCode, when (label) { "Invite Friends" -> "invite"; "Family" -> "family"; "Level" -> "level"; "Medal" -> "medal"; "Store" -> "store"; "Bag" -> "bag"; "Seller Center" -> "seller"; "Language Setting" -> "language"; "Settings" -> "settings"; "Customer Service" -> "support"; "Help & Feedback" -> "help"; else -> label }), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Normal, color = Color(0xFF171717))
                        Text("›", fontSize = 25.sp, color = Color(0xFFAAAAAA))
                    }
                }
            }
        }
    }

    if (showCdKeySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCdKeySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            containerColor = Color.White,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.7f)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(top = 20.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "CD-KEY",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Normal,
                    color = Color(0xFF1F2937)
                )

                Spacer(Modifier.height(48.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFFF3F3F3))
                        .padding(horizontal = 20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = cdKeyInput,
                        onValueChange = { cdKeyInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            color = Color(0xFF111827)
                        ),
                        cursorBrush = SolidColor(Color(0xFF2563EB)),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { innerTextField ->
                            if (cdKeyInput.isEmpty()) {
                                Text(
                                    text = "Enter Cd-key",
                                    fontSize = 15.sp,
                                    color = Color(0xFFBDBDBD)
                                )
                            }
                            innerTextField()
                        }
                    )
                }

                Spacer(Modifier.height(30.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(Color(0xFF2563EB))
                        .clickable(enabled = !cdKeyBusy) {
                            if (FirebaseAuth.getInstance().currentUser == null && prefs.getString("idToken", "").isNullOrBlank()) {
                                Toast.makeText(context, "Please sign in again", Toast.LENGTH_SHORT).show()
                            } else if (cdKeyAction == "Apply") {
                                cdKeyBusy = true
                                cdKeyScope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val firebaseUser = FirebaseAuth.getInstance().currentUser
                                            val token = if (firebaseUser != null) {
                                                Tasks.await(firebaseUser.getIdToken(false), 30, TimeUnit.SECONDS).token
                                            } else {
                                                prefs.getString("idToken", null)
                                            }?.takeIf { it.isNotBlank() } ?: error("Please sign in again")
                                            val connection = (URL("https://zyora-server-emo9.onrender.com/api/cd-key/apply").openConnection() as HttpURLConnection).apply {
                                                requestMethod = "POST"; connectTimeout = 10000; readTimeout = 15000
                                                doOutput = true; setRequestProperty("Authorization", "Bearer $token")
                                                setRequestProperty("Content-Type", "application/json")
                                                setRequestProperty("Cache-Control", "no-store")
                                            }
                                            val response = connection.responseCode
                                            val stream = if (response in 200..299) connection.inputStream else connection.errorStream
                                            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                                            connection.disconnect()
                                            val json = JSONObject(body)
                                            if (response !in 200..299 || !json.optBoolean("success")) error(json.optString("error", "Could not generate CD-Key"))
                                            json
                                        }
                                    }
                                    cdKeyBusy = false
                                    result.onSuccess { responseJson ->
                                        prefs.edit().putBoolean("cd_key_apply_used_$uid", true).apply()
                                        cdKeyAction = "Exchange"
                                        val issuedCode = responseJson.optString("code")
                                        val messageDelivered = responseJson.optBoolean("messageDelivered")
                                        val notice = if (messageDelivered) {
                                            "Unique CD-Key sent by Zyora System message"
                                        } else {
                                            "CD-Key: $issuedCode (System message unavailable)"
                                        }
                                        Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "Could not generate CD-Key", Toast.LENGTH_LONG).show()
                                    }
                                }
                            } else {
                                val trimmed = cdKeyInput.trim()
                                if (trimmed.isEmpty()) {
                                    Toast.makeText(context, "Please enter CD-Key", Toast.LENGTH_SHORT).show()
                                } else {
                                    cdKeyBusy = true
                                    cdKeyScope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            runCatching {
                                                val firebaseUser = FirebaseAuth.getInstance().currentUser
                                            val token = if (firebaseUser != null) {
                                                Tasks.await(firebaseUser.getIdToken(false), 30, TimeUnit.SECONDS).token
                                            } else {
                                                prefs.getString("idToken", null)
                                            }?.takeIf { it.isNotBlank() } ?: error("Please sign in again")
                                            val connection = (URL("https://zyora-server-emo9.onrender.com/api/cd-key/redeem").openConnection() as HttpURLConnection).apply {
                                                    requestMethod = "POST"; connectTimeout = 10000; readTimeout = 15000
                                                    doOutput = true; setRequestProperty("Authorization", "Bearer $token")
                                                    setRequestProperty("Content-Type", "application/json")
                                                    setRequestProperty("Cache-Control", "no-store")
                                                }
                                                connection.outputStream.bufferedWriter().use { it.write(JSONObject().put("code", trimmed).toString()) }
                                                val response = connection.responseCode
                                                val stream = if (response in 200..299) connection.inputStream else connection.errorStream
                                                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                                                connection.disconnect()
                                                val json = JSONObject(body)
                                                if (response !in 200..299 || !json.optBoolean("success")) error(json.optString("error", "CD-Key exchange failed"))
                                                json
                                            }
                                        }
                                        cdKeyBusy = false
                                        result.onSuccess { json ->
                                            val reward = json.optJSONObject("reward")
                                            val message = if (reward?.optString("type") == "coins") {
                                                "You received ${reward.optInt("coins")} Coins"
                                            } else {
                                                "You received ${reward?.optJSONObject("item")?.optString("name", "a Bag item") ?: "a Bag item"} for 1 day"
                                            }
                                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                                            cdKeyInput = ""
                                            // Once Apply has issued a key, this account stays in Exchange mode.
                                            prefs.edit().putBoolean("cd_key_apply_used_$uid", true).apply()
                                            cdKeyAction = "Exchange"
                                            showCdKeySheet = false
                                        }.onFailure {
                                            Toast.makeText(context, it.message ?: "CD-Key exchange failed", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (cdKeyBusy) "Please wait..." else cdKeyAction,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                }
            }
        }
    }
}

internal fun nativeMeAccountNumber(uid: String): String {
    if (uid.isBlank()) return ""
    val special = when (uid) {
        "HUSxCrossnabgU029dWYt1TUV04hd2" -> "100002"
        "ADqW31RGBMaosOzy0HiqexKSD7h1" -> "100003"
        "nB0zGbJu5yf7ZeHMt5pnMIhzjGB3" -> "500003"
        "i8uHx21ZMOSL8tR2Gim14bDJ36E3" -> "500004"
        "t8wb0Hhj6aeArzxBhLdRkrzFOMz2" -> "500005"
        "100002" -> "100002"
        "100003" -> "100003"
        else -> null
    }
    if (special != null) return special
    if (uid in setOf("500001", "500002", "500003", "500004", "500005", "500005", "500005", "500005", "700001", "700002", "700003")) return uid
    return (10000000L + kotlin.math.abs(uid.hashCode().toLong()) % 90000000L).toString()
}

@Composable private fun Stat(value: String, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onClick).padding(horizontal = 5.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Normal, color = Color(0xFF111827))
        Text(label, fontSize = 11.sp, color = Color(0xFF4B5563))
    }
}
enum class MeIconType { LANGUAGE, SETTINGS, SUPPORT, HELP }

@Composable
private fun MeMenuIcon(type: MeIconType) {
    androidx.compose.foundation.Canvas(Modifier.size(if (type == MeIconType.SUPPORT) 20.dp else 24.dp)) {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        val c = Color(0xFF1E1E1E)
        when (type) {
            MeIconType.LANGUAGE -> {
                drawCircle(color = c, radius = size.minDimension * 0.42f, center = androidx.compose.ui.geometry.Offset(size.width/2f, size.height/2f), style = stroke)
                drawLine(color = c, start = androidx.compose.ui.geometry.Offset(size.width*0.08f, size.height/2f), end = androidx.compose.ui.geometry.Offset(size.width*0.92f, size.height/2f), strokeWidth = stroke.width)
                drawOval(c, topLeft = androidx.compose.ui.geometry.Offset(size.width*0.33f, size.height*0.08f), size = androidx.compose.ui.geometry.Size(size.width*0.34f, size.height*0.84f), style = stroke)
            }
            MeIconType.SETTINGS -> {
                val p = androidx.compose.ui.graphics.Path().apply { moveTo(size.width*.50f, size.height*.08f); lineTo(size.width*.84f, size.height*.28f); lineTo(size.width*.84f, size.height*.72f); lineTo(size.width*.50f, size.height*.92f); lineTo(size.width*.16f, size.height*.72f); lineTo(size.width*.16f, size.height*.28f); close() }
                drawPath(path = p, color = c, style = stroke)
                drawCircle(color = c, radius = size.minDimension*.125f, center = androidx.compose.ui.geometry.Offset(size.width/2f,size.height/2f), style = stroke)
            }
            MeIconType.SUPPORT -> {
                val head = androidx.compose.ui.graphics.Path().apply { moveTo(size.width*.23f,size.height*.46f); lineTo(size.width*.23f,size.height*.35f); cubicTo(size.width*.23f,size.height*.13f,size.width*.40f,size.height*.05f,size.width*.50f,size.height*.05f); cubicTo(size.width*.60f,size.height*.05f,size.width*.77f,size.height*.13f,size.width*.77f,size.height*.35f); lineTo(size.width*.77f,size.height*.63f); cubicTo(size.width*.77f,size.height*.86f,size.width*.62f,size.height*.98f,size.width*.50f,size.height*.98f) }
                drawPath(path = head, color = c, style = stroke)
                drawLine(color = c, start = androidx.compose.ui.geometry.Offset(size.width*.23f,size.height*.43f), end = androidx.compose.ui.geometry.Offset(size.width*.23f,size.height*.64f), strokeWidth=stroke.width)
                drawLine(color = c, start = androidx.compose.ui.geometry.Offset(size.width*.77f,size.height*.43f), end = androidx.compose.ui.geometry.Offset(size.width*.77f,size.height*.64f), strokeWidth=stroke.width)
                val left = androidx.compose.ui.graphics.Path().apply { moveTo(size.width*.23f,size.height*.43f); lineTo(size.width*.14f,size.height*.43f); cubicTo(size.width*.08f,size.height*.43f,size.width*.08f,size.height*.64f,size.width*.14f,size.height*.64f); lineTo(size.width*.23f,size.height*.64f); close() }
                drawPath(path = left, color = c, style = stroke)
                val right = androidx.compose.ui.graphics.Path().apply { moveTo(size.width*.77f,size.height*.43f); lineTo(size.width*.86f,size.height*.43f); cubicTo(size.width*.92f,size.height*.43f,size.width*.92f,size.height*.64f,size.width*.86f,size.height*.64f); lineTo(size.width*.77f,size.height*.64f); close() }
                drawPath(path = right, color = c, style = stroke)
                val smile = androidx.compose.ui.graphics.Path().apply { moveTo(size.width*.38f,size.height*.58f); cubicTo(size.width*.38f,size.height*.69f,size.width*.62f,size.height*.69f,size.width*.62f,size.height*.58f) }
                drawPath(path = smile, color = c, style = stroke)
            }
            MeIconType.HELP -> {
                drawCircle(color = c, radius = size.minDimension*.42f, center = androidx.compose.ui.geometry.Offset(size.width/2f,size.height/2f), style = stroke)
                val q = androidx.compose.ui.graphics.Path().apply { moveTo(size.width*.38f,size.height*.38f); cubicTo(size.width*.40f,size.height*.28f,size.width*.60f,size.height*.28f,size.width*.62f,size.height*.40f); cubicTo(size.width*.64f,size.height*.53f,size.width*.50f,size.height*.55f,size.width*.50f,size.height*.68f) }
                drawPath(path = q, color = c, style = stroke)
                drawCircle(color = c, radius =size.minDimension*.04f,center=androidx.compose.ui.geometry.Offset(size.width/2f,size.height*.78f))
            }
        }
    }
}
@Composable private fun DividerV() { Box(Modifier.height(34.dp).width(1.dp).background(Color(0xFFD1D5DB))) }

@Composable private fun FeatureImage(asset: String, modifier: Modifier) {
    val imageRes = when (asset) {
        "file_00000000f26c81f88083bc494a0f229b.png" -> R.drawable.wp_file_00000000f26c81f88083bc494a0f229b
        "file_00000000fe848207abf557a118ff8a5b.png" -> R.drawable.wp_file_00000000fe848207abf557a118ff8a5b
        else -> R.drawable.wp_file_00000000f26c81f88083bc494a0f229b
    }
    Image(painter = painterResource(imageRes), contentDescription = null, modifier = modifier.clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
}

@Composable private fun MenuCard(items: List<MeMenu>, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 0.dp).clip(RoundedCornerShape(6.dp)).background(Color.White)) {
        items.forEach { item ->
            Row(Modifier.fillMaxWidth().clickable { onOpen(item.label) }.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.asset == "IMG_20261125_223626.png") {
                    AsyncImage(
                        model = RAW_ME + item.asset,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Image(
                        painter = painterResource(
                            when (item.asset) {
                                "IMG_20260915_225426.png" -> R.drawable.wp_img_20260915_225426
                                "IMG_20260915_225404.png" -> R.drawable.wp_img_20260915_225404
                                "IMG_20260915_225349.png" -> R.drawable.wp_img_20260915_225349
                                "IMG_20260915_225447.png" -> R.drawable.wp_img_20260915_225447
                                "IMG_20260915_225506.png" -> R.drawable.wp_img_20260915_225506
                                else -> R.drawable.wp_img_20260915_225536
                            }
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(if (item.label == "Seller Center") 40.dp else 32.dp),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.width(16.dp))
                
                Text(item.label, Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.Normal, color = Color(0xFF171717))
                
                if (item.label == "Family") {
                    Text("Join Now", fontSize = 12.sp, color = Color(0xFF6B7280), modifier = Modifier.padding(end = 8.dp))
                } else if (item.label == "Level") {
                    Box(
                        modifier = Modifier.padding(end = 8.dp),
                        contentAlignment = Alignment.CenterEnd // Yaha se text right side shift ho jayega image ke andar
                    ) {
                        Image(
                            painter = painterResource(R.drawable.wp_img_20261028_004355),
                            contentDescription = null,
                            modifier = Modifier.height(25.dp),
                            contentScale = ContentScale.Fit
                        )
                        Text(
                            text = "Lv.0",
                            fontSize = 10.sp, 
                            fontWeight = FontWeight.Normal, // Text ko normal kar diya
                            color = Color.White, // White color rakha hai
                            modifier = Modifier.padding(end = 6.dp) // Right side se padding di hai taaki image ke andar fit rahe
                        )
                    }
                }

                Text("›", fontSize = 25.sp, color = Color(0xFFAAAAAA))
            }
        }
    }
}
