package com.hurry.voicechat

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.basicMarquee

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import kotlinx.coroutines.awaitCancellation
import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

// ═══════════════════════════════════════════════════════
// CONSTANTS
// ═══════════════════════════════════════════════════════
private const val RAW = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/"
private const val HONOUR_BG  = RAW + "IMG_20260912_144404.png"
private const val CHARM_BG   = RAW + "IMG_20260912_144324.png"
private const val ROOM_BG    = RAW + "IMG_20260912_144347.png"
private const val CARD_FRAME = RAW + "file_00000000048882118276c7215012963f.png"

// MePage wala exact gradient
private val MePageTopGradient = androidx.compose.ui.graphics.Brush.verticalGradient(
    0.0f  to Color(0xFF2563EB),
    0.97f to Color(0xFFEFF6FF),
    1.0f  to Color(0xFFF9FAFB)
)

// ═══════════════════════════════════════════════════════
// ROOM DB — INDEXEDDB EQUIVALENT (same file)
// ═══════════════════════════════════════════════════════
@Entity(tableName = "rooms")
data class RoomEntity(
    @PrimaryKey val id: String,
    val name: String,
    val country: String,
    val image: String,
    val accountId: String,
    val createdAt: Long,
    val isLocked: Boolean = false,
    val roomPassword: String? = null,
    val cachedAt: Long = System.currentTimeMillis()
)

@Dao
interface RoomDao {
    @Query("SELECT * FROM rooms ORDER BY createdAt DESC")
    fun getAll(): List<RoomEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(rooms: List<RoomEntity>): List<Long>

    @Query("DELETE FROM rooms")
    fun clearAll(): Int
}

@Database(entities = [RoomEntity::class], version = 2, exportSchema = false)
abstract class HurryDatabase : RoomDatabase() {
    abstract fun roomDao(): RoomDao

    companion object {
        @Volatile private var INSTANCE: HurryDatabase? = null
        fun get(context: Context): HurryDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HurryDatabase::class.java,
                    "hurry_cache.db"
                ).fallbackToDestructiveMigration()
                 .build().also { INSTANCE = it }
            }
    }
}

// Process-wide fast cache: survives HomeScreen being removed during tab changes.
private object NativeRoomMemoryCache {
    var rooms by mutableStateOf<List<HurryRoom>?>(null)
    var liveRoomCounts by mutableStateOf<Map<String, Int>>(emptyMap())
    var lastRefreshAt: Long = 0L
    var refreshInFlight: Boolean = false
    var isRefreshing by mutableStateOf(false)
    val manualRefresh = Channel<Unit>(Channel.CONFLATED)
}

// Process-wide avatar cache keeps daily leaderboard cards warm across tab navigation.
private object NativeLeaderboardAvatarCache {
    val avatars = mutableStateMapOf<String, List<String>>()
    var lastRefreshAt: Long = 0L
    var refreshInFlight: Boolean = false
}

// Prevent repeated Daily Check-in GETs when Home is recreated during tab navigation.
private object NativeDailyCheckInSyncCache {
    private const val MIN_SYNC_INTERVAL_MS = 150_000L
    private val lastSuccessByUser = mutableMapOf<String, Long>()
    private val inFlightUsers = mutableSetOf<String>()

    @Synchronized
    fun begin(userId: String, now: Long = System.currentTimeMillis()): Boolean {
        val lastSuccess = lastSuccessByUser[userId] ?: 0L
        if (lastSuccess > 0L && now - lastSuccess in 0 until MIN_SYNC_INTERVAL_MS) return false
        if (!inFlightUsers.add(userId)) return false
        return true
    }

    @Synchronized
    fun finish(userId: String, succeeded: Boolean, now: Long = System.currentTimeMillis()) {
        if (succeeded) lastSuccessByUser[userId] = now
        inFlightUsers.remove(userId)
    }
}

// Keeps Discover callback available even when tabs like Me/Message call HurryBottomNav without onDiscover.
private object HurryBottomNavBridge {
    var onDiscover: (() -> Unit)? = null
}

// ═══════════════════════════════════════════════════════
// COUNTRY PILL DATA
// ═══════════════════════════════════════════════════════
private data class CountryPill(
    val country: String?,
    val label: String,
    val value: String
)

private val countryPills = listOf(
    CountryPill(null, "All",          "all"),
    CountryPill("India", "India",        "India"),
    CountryPill("Singapore", "Singapore",    "Singapore"),
    CountryPill("Pakistan", "Pakistan",     "Pakistan"),
    CountryPill("USA", "USA",          "USA"),
    CountryPill("South Africa", "South Africa", "South Africa"),
    CountryPill("Turkey", "Turkey",       "Turkey")
)

fun countryFlag(country: String): String {
    val value = country.trim()
    if (value.isBlank()) return ""
    if (value.length >= 4 &&
        Character.isHighSurrogate(value[0]) && Character.isLowSurrogate(value[1]) &&
        Character.isHighSurrogate(value[2]) && Character.isLowSurrogate(value[3]) &&
        Character.codePointAt(value, 0) in 0x1F1E6..0x1F1FF &&
        Character.codePointAt(value, 2) in 0x1F1E6..0x1F1FF
    ) return value.substring(0, 4)
    val aliases = mapOf(
        "usa" to "US", "us" to "US", "uk" to "GB", "u.k." to "GB",
        "uae" to "AE", "south korea" to "KR", "north korea" to "KP",
        "russia" to "RU", "turkey" to "TR", "türkiye" to "TR",
        "iran" to "IR", "syria" to "SY", "bolivia" to "BO",
        "venezuela" to "VE", "taiwan" to "TW"
    )
    val isoCodes = java.util.Locale.getISOCountries()
    val normalized = value.lowercase()
    val code = aliases[normalized] ?: if (value.length == 2 && value.uppercase() in isoCodes) {
        value.uppercase()
    } else {
        isoCodes.firstOrNull { candidate ->
            java.util.Locale("", candidate).displayCountry.equals(value, ignoreCase = true)
        }
    } ?: return ""
    return buildString {
        code.forEach { ch -> appendCodePoint(0x1F1E6 + (ch.uppercaseChar() - 'A')) }
    }
}

private fun countryMatches(roomCountry: String, selected: String): Boolean {
    if (selected == "all") return true
    return countryFlag(roomCountry) == countryFlag(selected)
}

// ═══════════════════════════════════════════════════════
// HOME SCREEN
// ═══════════════════════════════════════════════════════
@kotlin.OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onRoom: (HurryRoom) -> Unit,
    onMine: () -> Unit = {},
    onPopular: () -> Unit = {},
    onLeaderboard: (String) -> Unit = {},
    onInviteFriends: () -> Unit = {},
    onSearch: () -> Unit = {},
    onRoomSupport: () -> Unit = {},
    onFamily: () -> Unit = {},
    onRoyalRecharge: () -> Unit = {},
    onCreateMineRoom: () -> Unit = {},
    mineCreatedRoom: HurryRoom? = null,
    mineSelected: Boolean = false,
    languageCode: String = "en",
    selectedTab: HurryTab = HurryTab.HOME,
    onTabSelected: (HurryTab) -> Unit = {},
    unreadMessageCount: Int = 0,
    onDiscover: () -> Unit = {}
) {
    val mine = mineSelected
    val context = LocalContext.current
    val dao = remember {
        runCatching { HurryDatabase.get(context).roomDao() }.getOrNull()
    }
    val roomSyncPrefs = remember { context.getSharedPreferences("native_room_sync", Context.MODE_PRIVATE) }

    // Observe the shared snapshot itself; a copied local state becomes stale when
    // HomeScreen is disposed/recreated while another instance finishes a refresh.
    val rooms = NativeRoomMemoryCache.rooms
    var selectedCountry by remember { mutableStateOf("all") }
    var showDailyCheckIn by remember { mutableStateOf(false) }

    val authPrefs = remember { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val checkInUserId = remember {
        authPrefs.getString("accountId", null)?.takeIf { it.isNotBlank() }
            ?: authPrefs.getString("uid", "").orEmpty()
    }
    // Homepage room cards are driven only by the server's live Socket.IO presence.
    // A full server snapshot is sent immediately after register and refreshed on every
    // room join/leave/disconnect; never infer online members from Room DB or cache.
    LaunchedEffect(selectedTab, mine, checkInUserId) {
        if (selectedTab != HurryTab.HOME || mine || checkInUserId.isBlank()) {
            NativeRoomMemoryCache.liveRoomCounts = emptyMap()
            return@LaunchedEffect
        }
        val accountId = authPrefs.getString("accountId", "").orEmpty()
        val socket = runCatching { IO.socket(SocketIOConfig.BASE_URL) }.getOrNull()
            ?: return@LaunchedEffect
        val onConnect = io.socket.emitter.Emitter.Listener {
            socket.emit("register", JSONObject()
                .put("userId", authPrefs.getString("uid", checkInUserId).orEmpty().ifBlank { checkInUserId })
                .put("accountId", accountId)
                .put("deviceName", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}"))
        }
        val onPresence = io.socket.emitter.Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val rows = payload.optJSONArray("rooms") ?: org.json.JSONArray()
            val counts = buildMap {
                for (i in 0 until rows.length()) {
                    val item = rows.optJSONObject(i) ?: continue
                    val id = item.optString("roomId").trim()
                    val count = item.optInt("activeUserCount", 0).coerceAtLeast(0)
                    if (id.isNotBlank() && count > 0) put(id, count)
                }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                NativeRoomMemoryCache.liveRoomCounts = counts
            }
        }
        val onDisconnect = io.socket.emitter.Emitter.Listener {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                NativeRoomMemoryCache.liveRoomCounts = emptyMap()
            }
        }
        socket.on(Socket.EVENT_CONNECT, onConnect)
        socket.on("global_room_presence", onPresence)
        socket.on(Socket.EVENT_DISCONNECT, onDisconnect)
        socket.connect()
        try {
            awaitCancellation()
        } finally {
            socket.off(Socket.EVENT_CONNECT, onConnect)
            socket.off("global_room_presence", onPresence)
            socket.off(Socket.EVENT_DISCONNECT, onDisconnect)
            socket.disconnect()
            socket.close()
        }
    }

    var followingRooms by remember { mutableStateOf<List<HurryRoom>>(emptyList()) }
    LaunchedEffect(checkInUserId, mine) {
        if (!mine || checkInUserId.isBlank()) return@LaunchedEffect
        val cacheKey = "home_following_rooms:$checkInUserId"
        val cacheDb = NativeIndexDatabase(context)
        val cachedPayload = withContext(Dispatchers.IO) {
            runCatching { cacheDb.loadProfile(cacheKey) }.getOrNull()
        }
        val cachedRows = cachedPayload?.optJSONArray("follows")
        if (cachedRows != null) {
            followingRooms = (0 until cachedRows.length()).mapNotNull { index ->
                val item = cachedRows.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("roomId").trim()
                if (id.isBlank()) return@mapNotNull null
                HurryRoom(
                    id, item.optString("roomName", "Room"), item.optString("roomImage"),
                    country = item.optString("roomCountry"), accountId = id
                )
            }.distinctBy { it.id }
        }
        val cacheAge = System.currentTimeMillis() - (cachedPayload?.optLong("updatedAt") ?: 0L)
        if (cachedPayload != null && cacheAge in 0 until 150_000L) return@LaunchedEffect

        // Stale-while-revalidate: show this account's cached list immediately,
        // then refresh only when the local snapshot is older than 150 seconds.
        val freshRows = withContext(Dispatchers.IO) {
            runCatching {
                val encoded = java.net.URLEncoder.encode(checkInUserId, "UTF-8")
                val connection = (java.net.URL("https://zyora-server-emo9.onrender.com/api/room-follows?userId=$encoded").openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/json")
                    useCaches = false
                }
                try {
                    if (connection.responseCode !in 200..299) error("Following rooms unavailable")
                    val array = org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("follows") ?: org.json.JSONArray()
                    val normalized = org.json.JSONArray()
                    val parsed = (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        val id = item.optString("roomId").trim()
                        if (id.isBlank()) return@mapNotNull null
                        val country = sequenceOf("roomCountry", "countryName", "country", "countryCode", "country_code", "flag")
                            .map { key -> item.optString(key, "").trim() }
                            .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }.orEmpty()
                        normalized.put(org.json.JSONObject().put("roomId", id)
                            .put("roomName", item.optString("roomName").ifBlank { "Room" })
                            .put("roomImage", item.optString("roomImage")).put("roomCountry", country))
                        HurryRoom(id, item.optString("roomName").ifBlank { "Room" }, item.optString("roomImage"),
                            country = country, accountId = id)
                    }.distinctBy { it.id }
                    cacheDb.saveProfile(cacheKey, org.json.JSONObject()
                        .put("follows", normalized).put("updatedAt", System.currentTimeMillis()))
                    parsed
                } finally { connection.disconnect() }
            }.getOrNull()
        }
        if (freshRows != null) followingRooms = freshRows
    }
    val checkInScope = rememberCoroutineScope()
    val checkInPrefs = remember { context.getSharedPreferences("daily_checkin_cache", Context.MODE_PRIVATE) }
    val checkInToday = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
        }.format(java.util.Date())
    }
    var checkInDay by remember(checkInUserId) {
        mutableIntStateOf(checkInPrefs.getInt("day:$checkInUserId", 1).coerceIn(1, 7))
    }
    var claimedToday by remember(checkInUserId) {
        mutableStateOf(checkInPrefs.getString("date:$checkInUserId", "") == checkInToday)
    }
    var checkInSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(checkInUserId) {
        if (checkInUserId.isBlank()) return@LaunchedEffect
        // Persist freshness too, so process restarts do not repeat a just-completed GET.
        val lastCheckInSync = checkInPrefs.getLong("sync_at:$checkInUserId", 0L)
        if (lastCheckInSync > 0L && System.currentTimeMillis() - lastCheckInSync in 0 until 150_000L) return@LaunchedEffect
        if (!NativeDailyCheckInSyncCache.begin(checkInUserId)) return@LaunchedEffect
        var syncSucceeded = false
        try {
            // Let the first homepage frame and initial touch/scroll settle before non-critical check-in I/O.
            kotlinx.coroutines.delay(2_000L)
            val data = runCatching {
                withContext(Dispatchers.IO) {
                    val encoded = java.net.URLEncoder.encode(checkInUserId, "UTF-8")
                    val connection = (java.net.URL("https://zyora-server-emo9.onrender.com/api/daily-checkin?userId=$encoded").openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                        setRequestProperty("Cache-Control", "no-cache")
                        useCaches = false
                    }
                    try {
                        if (connection.responseCode !in 200..299) error("Daily check-in unavailable")
                        org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    } finally { connection.disconnect() }
                }
            }.getOrNull()
            if (data != null) {
                checkInDay = data.optInt("currentDay", 1).coerceIn(1, 7)
                claimedToday = data.optBoolean("claimedToday", false)
                val serverClaimDate = data.optString("claimedDate", "")
                checkInPrefs.edit()
                    .putInt("day:$checkInUserId", checkInDay)
                    .putString("date:$checkInUserId", if (claimedToday) serverClaimDate else "")
                    .putLong("sync_at:$checkInUserId", System.currentTimeMillis())
                    .apply()
                syncSucceeded = true
            }
        } finally {
            NativeDailyCheckInSyncCache.finish(checkInUserId, syncSucceeded)
        }
    }


    LaunchedEffect(selectedTab) {
        if (selectedTab != HurryTab.HOME) return@LaunchedEffect
        // Warm Room DB immediately after the first frame; never hold homepage room data
        // behind an artificial delay. The memory/Room snapshot renders as soon as ready.
        withFrameNanos { }
        // Warm Room DB in parallel with the network refresh. Previously the
        // homepage waited for the disk query to finish before even starting the
        // server request, serializing two independent startup operations.
        val roomCacheWarmJob = if (NativeRoomMemoryCache.rooms == null && dao != null) {
            launch {
                val cached = runCatching {
                    withContext(Dispatchers.IO) { dao.getAll() }
                }.getOrDefault(emptyList()).map { entity ->
                    HurryRoom(
                        id = entity.id,
                        name = entity.name,
                        image = entity.image,
                        country = entity.country,
                        locked = entity.isLocked,
                        accountId = entity.accountId
                    )
                }
                // Never let a slower disk read overwrite a newer server snapshot.
                if (NativeRoomMemoryCache.rooms == null && cached.isNotEmpty()) {
                    NativeRoomMemoryCache.rooms = cached
                }
            }
        } else null
        roomCacheWarmJob?.join()

        // Keep the warm Room DB/memory snapshot visible and persist the sync throttle
        // across app restarts. Incremental requests fetch only changed rooms; a periodic
        // full snapshot reconciles deletions from the server.
        val refreshIntervalMs = 150_000L
        val fullSnapshotIntervalMs = 600_000L
        if (NativeRoomMemoryCache.lastRefreshAt <= 0L) {
            NativeRoomMemoryCache.lastRefreshAt = roomSyncPrefs.getLong("last_sync_at", 0L)
        }
        var forceRefresh = false
        while (true) {
            val lastRefreshAt = NativeRoomMemoryCache.lastRefreshAt
            val elapsedSinceRefresh = System.currentTimeMillis() - lastRefreshAt
            if (!forceRefresh && lastRefreshAt > 0L && NativeRoomMemoryCache.rooms != null && elapsedSinceRefresh in 0 until refreshIntervalMs) {
                // A manual refresh must bypass the throttle. Previously the signal was
                // consumed and the loop immediately re-entered this wait, so refresh
                // never happened until the five-minute timer expired.
                val manualRequested = withTimeoutOrNull((refreshIntervalMs - elapsedSinceRefresh).coerceAtLeast(1L)) {
                    NativeRoomMemoryCache.manualRefresh.receive()
                    true
                } ?: false
                if (manualRequested) forceRefresh = true
                continue
            }
            forceRefresh = false
            if (NativeRoomMemoryCache.refreshInFlight) {
                kotlinx.coroutines.delay(300L)
                continue
            }
            NativeRoomMemoryCache.refreshInFlight = true
            NativeRoomMemoryCache.isRefreshing = true
            var refreshSucceeded = false
            try {
                val now = System.currentTimeMillis()
                val lastFullSyncAt = roomSyncPrefs.getLong("last_full_sync_at", 0L)
                val needsFullSnapshot = lastFullSyncAt <= 0L || now - lastFullSyncAt >= fullSnapshotIntervalMs
                val syncCursor = if (needsFullSnapshot) 0L else roomSyncPrefs.getLong("last_server_updated_at", 0L)
                val update = HurryApi.roomsUpdatedSince(syncCursor)
                if (update != null) {
                    refreshSucceeded = true
                    val changed = update.rooms.distinctBy { it.id }
                    val current = NativeRoomMemoryCache.rooms.orEmpty()
                    // Incremental endpoint returns only changed rooms; merge unchanged cached rows.
                    val merged = if (needsFullSnapshot) changed else
                        (changed + current.filterNot { old -> changed.any { it.id == old.id } })
                    NativeRoomMemoryCache.rooms = merged
                    NativeRoomMemoryCache.lastRefreshAt = now
                    if (dao != null) {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                if (needsFullSnapshot) dao.clearAll()
                                if (merged.isNotEmpty()) {
                                    dao.insertAll(merged.map {
                                        RoomEntity(
                                            id = it.id,
                                            name = it.name,
                                            country = it.country,
                                            image = it.image,
                                            accountId = it.accountId,
                                            createdAt = System.currentTimeMillis()
                                        )
                                    })
                                }
                            }
                        }
                    }
                    roomSyncPrefs.edit()
                        .putLong("last_sync_at", now)
                        .apply {
                            if (needsFullSnapshot) putLong("last_full_sync_at", now)
                            if (update.serverTime > 0L) putLong("last_server_updated_at", update.serverTime)
                        }
                        .apply()
                }
                // A failed/timeout request never replaces a confirmed snapshot with [].
            } finally {
                NativeRoomMemoryCache.refreshInFlight = false
                NativeRoomMemoryCache.isRefreshing = false
            }
            // Keep the normal 150-second refresh cadence after success. If Render is
            // waking from free-tier sleep (or the network is briefly unavailable), retry
            // quickly instead of leaving a cold-start homepage without rooms for 150 seconds.
            val retryDelayMs = if (refreshSucceeded) 150_000L else 5_000L
            withTimeoutOrNull(retryDelayMs) {
                NativeRoomMemoryCache.manualRefresh.receive()
            }
        }
    }

    if (mine) {
        Box(Modifier.fillMaxSize()) {
            MineNativePage(onBack = onPopular, createdRoom = mineCreatedRoom, followingRooms = followingRooms, onOpenRoom = onRoom, onCreateRoom = onCreateMineRoom, onSearch = onSearch, languageCode = languageCode)
            Box(Modifier.align(Alignment.BottomCenter)) {
                HurryBottomNav(HurryTab.HOME, languageCode = languageCode, unreadMessageCount = unreadMessageCount, onTab = onTabSelected, discoverSelected = false, onDiscover = onDiscover)
            }
        }
        return
    }

    var remoteBanners by remember { mutableStateOf<List<HomeBanner>>(emptyList()) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != HurryTab.HOME) return@LaunchedEffect
        while (true) {
            HurryApi.fetchHomeBanners()?.let { remoteBanners = it }
            kotlinx.coroutines.delay(60_000L)
        }
    }
    val fallbackBanners = listOf(
        HomeBanner("https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_0000000076748211956d089fccef8b2d.png", ""),
        HomeBanner("https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_00000000e44c8211a42bb300082ad413.png", ""),
        HomeBanner(RAW + "file_0000000033348246b73ea85588488c24.png", "")
    )
    // Keep repository homepage banners visible; owner-uploaded banners are additional slides.
    val banners = fallbackBanners + remoteBanners
    val pager = rememberPagerState(pageCount = { banners.size })
    LaunchedEffect(pager, banners.size, selectedTab) {
        if (selectedTab != HurryTab.HOME) return@LaunchedEffect
        if (pager.currentPage >= banners.size) pager.scrollToPage(0)
        while (true) {
            kotlinx.coroutines.delay(5_000L)
            pager.animateScrollToPage((pager.currentPage + 1) % banners.size)
        }
    }
    val dailyTopThreeAvatars = NativeLeaderboardAvatarCache.avatars
    LaunchedEffect(Unit) {
        // Start all three leaderboard avatar requests immediately after the first frame.
        // Existing in-memory avatars remain visible while fresh data is fetched in parallel.
        withFrameNanos { }
        val cache = NativeLeaderboardAvatarCache
        val expectedCategories = listOf("honour", "charm", "room")
        val cacheHasAllDailyAvatars = expectedCategories.all { category ->
            cache.avatars[category]?.size == 3 &&
                cache.avatars[category].orEmpty().all { it.isNotBlank() }
        }
        val cacheIsFresh = cacheHasAllDailyAvatars &&
            System.currentTimeMillis() - cache.lastRefreshAt < 300_000L
        if (cacheIsFresh || cache.refreshInFlight) return@LaunchedEffect
        cache.refreshInFlight = true
        var successfulCategories = 0
        try {
            kotlinx.coroutines.coroutineScope {
                listOf("honour", "charm", "room").forEach { category ->
                    launch(Dispatchers.IO) {
                        val avatars = runCatching {
                            val connection = (java.net.URL("https://zyora-server-emo9.onrender.com/api/leaderboard?tab=$category&period=daily").openConnection() as java.net.HttpURLConnection).apply {
                                connectTimeout = 8_000
                                readTimeout = 10_000
                                setRequestProperty("Accept", "application/json")
                            }
                            try {
                                if (connection.responseCode !in 200..299) error("Leaderboard unavailable")
                                val rows = org.json.JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).optJSONArray("leaderboard") ?: org.json.JSONArray()
                                val rankedAvatars = (0 until 3).map { index ->
                                    val row = rows.optJSONObject(index)
                                    val image = row?.let { item ->
                                        sequenceOf("image", "dp", "photoURL", "photoUrl", "avatar", "avatarUrl", "profileImage", "picture")
                                            .map { key -> item.optString(key, "").trim() }
                                            .firstOrNull { value ->
                                                value.isNotBlank() && value != "null" && value != "undefined" &&
                                                    !value.equals("/default-avatar.png", true) &&
                                                    !value.equals("default-avatar.png", true)
                                            }.orEmpty()
                                    }.orEmpty()
                                    when {
                                        image.isBlank() -> ""
                                        image.startsWith("data:image/", true) -> image
                                        image.startsWith("http://", true) || image.startsWith("https://", true) ->
                                            image.replace(Regex("^https?://zyora-server(?:-[a-z0-9]+)?\\.onrender\\.com", RegexOption.IGNORE_CASE), "https://zyora-server-emo9.onrender.com")
                                        image.startsWith("/") || listOf("api/", "uploads/", "storage/", "profile-images/", "images/").any { image.startsWith(it, true) } ->
                                            "https://zyora-server-emo9.onrender.com/" + image.trimStart('/')
                                        else -> RAW + image.trimStart('/')
                                    }
                                }
                                // Rank 1 stays centred; rank 2 left; rank 3 right.
                                listOf(rankedAvatars[1], rankedAvatars[0], rankedAvatars[2])
                            } finally { connection.disconnect() }
                        }.getOrNull()
                        if (avatars != null) {
                            withContext(Dispatchers.Main) {
                                cache.avatars[category] = avatars
                                successfulCategories++
                            }
                        }
                    }
                }
            }
            // A partial response must not mark the whole three-card cache fresh.
            // Failed/empty categories are retried on the next Home entry.
            val completeDailyAvatarSet = listOf("honour", "charm", "room").all { category ->
                cache.avatars[category]?.size == 3 &&
                    cache.avatars[category].orEmpty().all { it.isNotBlank() }
            }
            if (successfulCategories > 0 && completeDailyAvatarSet) {
                cache.lastRefreshAt = System.currentTimeMillis()
            }
        } finally {
            cache.refreshInFlight = false
        }
    }
    val listState = rememberLazyListState()
    val countrySticky by remember { derivedStateOf { listState.firstVisibleItemIndex >= 3 } }

    // Official room owned by ID 100002 is permanently pinned above every other room.
    // Match both room ID and owner account ID because server payloads may use either.
    // Filtering a large room snapshot and splitting it into rows on the main
    // thread caused a short scroll hitch when the server snapshot arrived.
    // Keep the exact same ordering/UI, but prepare the visible list off the UI thread.
    var filteredRooms by remember { mutableStateOf<List<HurryRoom>>(emptyList()) }
    LaunchedEffect(rooms, selectedCountry, NativeRoomMemoryCache.liveRoomCounts) {
        val sourceRooms = rooms.orEmpty()
        val liveCounts = NativeRoomMemoryCache.liveRoomCounts
        val country = selectedCountry
        filteredRooms = withContext(Dispatchers.Default) {
            // Require a positive live server count for every card, including official rooms.
            val liveRooms = sourceRooms.filter { room ->
                val id = room.id.trim()
                val accountId = room.accountId.trim()
                (liveCounts[id] ?: liveCounts[accountId] ?: 0) >= 1
            }
            val officialRoom = liveRooms.firstOrNull {
                it.id.trim() == "100002" || it.accountId.trim() == "100002"
            }
            val otherRooms = liveRooms.filterNot {
                it.id.trim() == "100002" || it.accountId.trim() == "100002"
            }
            val visibleOthers = if (country == "all") otherRooms
                else otherRooms.filter { countryMatches(it.country, country) }
            if (officialRoom != null) listOf(officialRoom) + visibleOthers else visibleOthers
        }
    }

    // 🔥 Outermost Box
    var pullDistance by remember { mutableFloatStateOf(0f) }
    val pullRefreshConnection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Observe the unconsumed pull at the top; never consume normal scroll movement.
                if (available.y > 0f && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    pullDistance = (pullDistance + available.y).coerceAtMost(180f)
                } else if (available.y < 0f) {
                    pullDistance = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (pullDistance >= 72f) {
                    NativeRoomMemoryCache.isRefreshing = true
                    NativeRoomMemoryCache.manualRefresh.trySend(Unit)
                }
                pullDistance = 0f
                return Velocity.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (pullDistance >= 24f || NativeRoomMemoryCache.isRefreshing) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                    .size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.96f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color(0xFF2563EB),
                    strokeWidth = 2.dp
                )
            }
        }
        
        Column(
            Modifier.fillMaxSize()
                .background(Color(0xFFF5F5F5))
        ) {
            // ═══════════ FIXED TOP HEADER ═══════════
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(MePageTopGradient)
                    .padding(top = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - 16.dp).coerceAtLeast(0.dp))
                    .padding(top = 0.dp, start = 12.dp, end = 0.dp, bottom = 0.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(interactionSource = null, indication = null) { onPopular() }
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            Text(
                                nativeText(languageCode, "popular"),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1E1E1E)
                            )
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(interactionSource = null, indication = null) { onMine() }
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            Text(
                                nativeText(languageCode, "mine"),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color(0xFF6B7280)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp) 
                    ) {
                        Box(Modifier.clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onSearch() }) { 
                            HurrySearchIcon() 
                        }
                        
                        Box(Modifier.clickable(interactionSource = null, indication = null) { onCreateMineRoom() }) {
                            HurryHouseIcon()
                        }
                    }
                }
            }

            // ═══════════ SCROLLABLE AREA ═══════════
            Box(Modifier.fillMaxSize()) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.foundation.LocalOverscrollConfiguration provides null
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize().offset(y = (-8).dp).nestedScroll(pullRefreshConnection)
                            .pointerInput(selectedCountry) {
                                var horizontalDrag = 0f
                                detectHorizontalDragGestures(
                                    onHorizontalDrag = { change, dragAmount ->
                                        horizontalDrag += dragAmount
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        val currentIndex = countryPills.indexOfFirst { it.value == selectedCountry }
                                            .coerceAtLeast(0)
                                        if (horizontalDrag <= -60f && currentIndex < countryPills.lastIndex) {
                                            selectedCountry = countryPills[currentIndex + 1].value
                                        } else if (horizontalDrag >= 60f && currentIndex > 0) {
                                            selectedCountry = countryPills[currentIndex - 1].value
                                        }
                                        horizontalDrag = 0f
                                    },
                                    onDragCancel = { horizontalDrag = 0f }
                                )
                            },
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        item {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF5F5F5))
                                    .padding(top = 0.dp, start = 12.dp, end = 12.dp, bottom = 4.dp)
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height((13.5f * LocalConfiguration.current.screenHeightDp / 100f).dp)
                                        .clip(RoundedCornerShape(6.dp))
                                ) {
                                    HorizontalPager(
                                        state = pager,
                                        modifier = Modifier.fillMaxSize(),
                                        userScrollEnabled = true,
                                        pageSpacing = 0.dp
                                    ) { page ->
                                        AsyncImage(
                                            model = banners[page].imageUrl,
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize().clickable(
                                                indication = null, 
                                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                            ) {
                                                val banner = banners[page]
                                                if (remoteBanners.isNotEmpty()) {
                                                    if (banner.link.isNotBlank()) {
                                                        runCatching {
                                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(banner.link))
                                                            context.startActivity(intent)
                                                        }
                                                    }
                                                } else {
                                                    when (page) {
                                                        0 -> onFamily()
                                                        1 -> onRoyalRecharge()
                                                        else -> onRoomSupport()
                                                    }
                                                }
                                            },
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                    Row(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 5.dp),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        repeat(banners.size) { i ->
                                            Box(
                                                Modifier
                                                    .padding(horizontal = 1.5.dp)
                                                    .size(5.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        if (i == pager.currentPage) Color.White
                                                        else Color.White.copy(alpha = 0.75f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .graphicsLayer { translationY = -4.dp.toPx() },
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                HurryCategoryCard("Honour", HONOUR_BG, dailyTopThreeAvatars["honour"].orEmpty(), Modifier.weight(1f)) { onLeaderboard("honour") }
                                HurryCategoryCard("Charm", CHARM_BG, dailyTopThreeAvatars["charm"].orEmpty(), Modifier.weight(1f)) { onLeaderboard("charm") }
                                HurryCategoryCard("Room", ROOM_BG, dailyTopThreeAvatars["room"].orEmpty(), Modifier.weight(1f)) { onLeaderboard("room") }
                            }
                        }

                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF5F5F5))
                            ) {
                                CountryPillRow(
                                    selected = selectedCountry,
                                    onSelect = { selectedCountry = it },
                                    languageCode = languageCode
                                )
                            }
                        }

                        if (rooms == null) {
                            item {
                                Box(
                                    Modifier.fillMaxWidth().height(180.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = Color(0xFF2563EB), strokeWidth = 2.dp)
                                }
                            }
                        } else if (filteredRooms.isEmpty()) {
                            item {
                                Box(
                                    Modifier.fillMaxWidth().height(120.dp),
                                    contentAlignment = Alignment.Center
                                ) {

                                }
                            }
                        } else {
                            items(
                                count = (filteredRooms.size + 1) / 2,
                                key = { index -> filteredRooms[index * 2].id },
                                contentType = { "room_card_row" }
                            ) { index ->
                                val firstIndex = index * 2
                                val firstRoom = filteredRooms[firstIndex]
                                val secondRoom = filteredRooms.getOrNull(firstIndex + 1)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    RoomListCard(firstRoom, onRoom, Modifier.weight(1f))
                                    if (secondRoom != null) {
                                        RoomListCard(secondRoom, onRoom, Modifier.weight(1f))
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
                
                if (countrySticky) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-8).dp) 
                            .fillMaxWidth()
                            .background(Color(0xFFF5F5F5))
                    ) {
                        CountryPillRow(
                            selected = selectedCountry,
                            onSelect = { selectedCountry = it },
                            languageCode = languageCode
                        )
                    }
                }
            }
        } // End of Main Column

        // 🟢 BOTTOM NAV - Ab iske BAAD red zone aayega taaki overlay ho!
        Box(Modifier.align(Alignment.BottomCenter)) {
            HurryBottomNav(HurryTab.HOME, languageCode = languageCode, unreadMessageCount = unreadMessageCount, onTab = onTabSelected, discoverSelected = false, onDiscover = onDiscover)
        }

        // Daily Sign-in decoration remains on Home; Keep Room DP is rendered globally by MainActivity.
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 110.dp)
        ) {
            AsyncImage(
                model = RAW + "IMG_20260916_002115.png",
                contentDescription = "Right Corner Decoration",
                modifier = Modifier
                    .size(70.dp)
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { showDailyCheckIn = true },
                contentScale = ContentScale.Fit
            )
        }

        // DailyCheckIn Modal bhi yahan aayega top overlay ke liye
        DailyCheckInModal(
            isOpen = showDailyCheckIn,
            onClose = { showDailyCheckIn = false },
            currentDay = checkInDay,
            onSignIn = { onResult ->
                if (!checkInSubmitting && !claimedToday && checkInUserId.isNotBlank()) {
                    checkInSubmitting = true
                    checkInScope.launch {
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                val connection = (java.net.URL("https://zyora-server-emo9.onrender.com/api/daily-checkin").openConnection() as java.net.HttpURLConnection).apply {
                                    requestMethod = "POST"
                                    doOutput = true
                                    connectTimeout = 12000
                                    readTimeout = 12000
                                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                                }
                                try {
                                    val payload = org.json.JSONObject().put("userId", checkInUserId).toString()
                                    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                                    val code = connection.responseCode
                                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                                    val responseText = stream.bufferedReader().use { it.readText() }
                                    val response = org.json.JSONObject(responseText)
                                    if (code !in 200..299 || !response.optBoolean("success")) {
                                        error(response.optString("error", "Daily reward could not be claimed"))
                                    }

                                    val balance = response.optLong("balance", -1L)
                                    if (balance >= 0L) runCatching {
                                        val walletDao = WalletDatabase.get(context).walletDao()
                                        val old = walletDao.getUserData() ?: UserDataEntity()
                                        walletDao.saveUserData(old.copy(balance = balance))
                                        val coins = response.optLong("coinsAwarded", 0L)
                                        if (coins > 0L) walletDao.insertTransaction(
                                            TransactionEntity(
                                                title = "Daily Check-in",
                                                amount = coins,
                                                date = java.text.SimpleDateFormat("yyyy.MM.dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date()),
                                                timestamp = System.currentTimeMillis(),
                                                type = "daily_checkin"
                                            )
                                        )
                                    }

                                    response
                                } finally { connection.disconnect() }
                            }
                        }
                        result.onSuccess { response ->
                            checkInDay = response.optInt("day", checkInDay).coerceIn(1, 7)
                            claimedToday = true
                            val claimedDate = response.optString("claimedDate", checkInToday)
                            checkInPrefs.edit()
                                .putInt("day:$checkInUserId", checkInDay)
                                .putString("date:$checkInUserId", claimedDate)
                                .putLong("sync_at:$checkInUserId", System.currentTimeMillis())
                                .apply()
                            onResult(true)
                        }.onFailure {
                            // Keep any previously cached server-confirmed claim state.
                            onResult(false)
                        }
                        checkInSubmitting = false
                    }
                } else {
                    onResult(false)
                }
            },
            claimedToday = claimedToday || checkInSubmitting
        )
    } // 🔥 Outermost Box Ends Here
}

// ═══════════════════════════════════════════════════════
// COUNTRY PILL ROW (Horizontal scroll — LazyRow)
// ═══════════════════════════════════════════════════════
@Composable
private fun CountryPillRow(
    selected: String,
    onSelect: (String) -> Unit,
    languageCode: String
) {
    val countryRowState = rememberLazyListState()
    val selectedIndex = countryPills.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    LaunchedEffect(selectedIndex) {
        countryRowState.animateScrollToItem(selectedIndex)
    }
    LazyRow(
        state = countryRowState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .graphicsLayer { translationY = -3.dp.toPx() }
            .height(40.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        userScrollEnabled = true
    ) {
        items(countryPills.size) { index ->
            val pill = countryPills[index]
            val active = selected == pill.value

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) Color(0xFF2563EB) else Color.White)
                    .clickable(
                        interactionSource = null,
                        indication = null
                    ) { onSelect(pill.value) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (pill.country == null) {
                    androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
                        val stroke = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                        val c = if (active) Color.White else Color(0xFF1E1E1E)
                        drawCircle(
                            color = c,
                            radius = size.minDimension * 0.42f,
                            center = Offset(size.width / 2f, size.height / 2f),
                            style = stroke
                        )
                        drawLine(
                            color = c,
                            start = Offset(size.width * 0.08f, size.height / 2f),
                            end = Offset(size.width * 0.92f, size.height / 2f),
                            strokeWidth = stroke.width,
                            cap = StrokeCap.Round
                        )
                        drawOval(
                            color = c,
                            topLeft = Offset(size.width * 0.33f, size.height * 0.08f),
                            size = Size(size.width * 0.34f, size.height * 0.84f),
                            style = stroke
                        )
                    }
                } else {
                    CountryFlagImage(pill.country, Modifier.size(20.dp, 14.dp))
                }

                Text(
                    text = if (pill.value == "all") nativeText(languageCode, "all") else pill.label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (active) Color.White else Color(0xFF374151),
                    maxLines = 1
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════
// ROOM CARD
// ═══════════════════════════════════════════════════════
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RoomListCard(
    room: HurryRoom,
    onRoom: (HurryRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    // Resolve the image URL once per room identity instead of rebuilding it on
    // every scroll-driven recomposition.
    val roomImageModel = remember(room.image) {
        val rawImage = room.image.trim()
        val activeRoomApi = "https://zyora-server-emo9.onrender.com"
        when {
            rawImage.isBlank() ||
                rawImage.equals("undefined", ignoreCase = true) ||
                rawImage.equals("null", ignoreCase = true) ||
                rawImage.equals("/default-avatar.png", ignoreCase = true) ||
                rawImage.equals("default-avatar.png", ignoreCase = true) ||
                rawImage.endsWith("/default-avatar.png", ignoreCase = true) -> ""
            rawImage.startsWith("http://", ignoreCase = true) ||
                rawImage.startsWith("https://", ignoreCase = true) -> rawImage
            rawImage.startsWith("data:image/", ignoreCase = true) -> rawImage
            rawImage.startsWith("/") ||
                listOf("api/", "uploads/", "storage/", "room-images/", "profile-images/", "images/")
                    .any { rawImage.startsWith(it, ignoreCase = true) } ->
                "$activeRoomApi/${rawImage.trimStart('/')}"
            else -> RAW + rawImage.trimStart('/')
        }
    }

    Column(modifier.fillMaxWidth().clickable(
        interactionSource = null,
        indication = null
    ) { onRoom(room) }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFE5E7EB))
        ) {
            FallbackAsyncImage(
                model = roomImageModel,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            
            // Keep the existing live-count/equalizer appearance without per-card
            // timers or infinite animations that continuously recompose while scrolling.
            val liveCount = remember(room.id) { (1000..4999).random() }
            val barLevels = remember(room.id) { listOf(0.55f, 0.85f, 0.4f) }

            Row(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 7.dp, bottom = 2.dp) 
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    liveCount.toString(),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Row(
                    modifier = Modifier.height(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    barLevels.forEach { level ->
                        Box(
                            Modifier.width(2.dp).height((3f + level * 9f).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White)
                        )
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 1.dp, vertical = 0.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            CountryFlagImage(room.country, Modifier.size(20.dp, 14.dp))
            
            val roomName = room.name.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) && !it.equals("undefined", ignoreCase = true) } ?: "Zyora_User"
            
            Text(
                text = roomName,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = Color(0xFF202124),
                maxLines = 1,
                modifier = Modifier.weight(1f).then(
                    if (roomName.length > 16) {
                        Modifier.basicMarquee(iterations = 1, velocity = 25.dp)
                    } else {
                        Modifier
                    }
                )
            )
        }
    }
}

// ═══════════════════════════════════════════════════════
// HOUSE ICON 
// ═══════════════════════════════════════════════════════
@Composable
fun HurryHouseIcon(selected: Boolean = false) {
    AsyncImage(
        model = RAW + "file_000000009aac81faa8564416680aba4e.png",
        contentDescription = null,
        modifier = Modifier.size(68.dp),
        contentScale = ContentScale.Fit
    )
}

// ═══════════════════════════════════════════════════════
// CATEGORY CARD
// ═══════════════════════════════════════════════════════
@Composable
private fun KeptRoomFloatingButton(
    room: HurryRoom,
    dragging: Boolean,
    onDraggingChange: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onExit: () -> Unit
) {
    var dragOffset by remember(room.id) { mutableStateOf(Offset.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val musicTransition = rememberInfiniteTransition(label = "home-kept-room-music")
    val musicPhase by musicTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "home-kept-room-wave"
    )

    Box(
        Modifier
            .offset { IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt()) }
            .size(60.dp)
            .border(2.dp, Color.White, CircleShape)
            .clip(CircleShape)
            .pointerInput(room.id) {
                detectDragGestures(
                    onDragStart = { onDraggingChange(true) },
                    onDragEnd = {
                        val exitThresholdY = with(density) { 50.dp.toPx() }
                        val exitThresholdX = with(density) { 20.dp.toPx() }
                        val shouldExit = dragOffset.y > exitThresholdY ||
                            (dragOffset.y > 20f && dragOffset.x > exitThresholdX)
                        onDraggingChange(false)
                        if (shouldExit) onExit()
                        dragOffset = Offset.Zero
                    },
                    onDragCancel = {
                        onDraggingChange(false)
                        dragOffset = Offset.Zero
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragOffset += amount
                    }
                )
            }
            .clickable(enabled = !dragging) { onOpen() },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = room.image,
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
                val pulse = kotlin.math.abs(kotlin.math.sin((musicPhase * 2f * Math.PI) + index * 1.35f)).toFloat()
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

@Composable
private fun HurryCategoryCard(
    label: String,
    bg: String,
    topThreeAvatars: List<String>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    Box(modifier.height(92.dp).clip(RoundedCornerShape(16.dp)).clickable { onClick() }) {
        AsyncImage(model = bg, contentDescription = label, modifier = Modifier.fillMaxSize().offset(y = 1.dp).graphicsLayer { val s = if (label.equals("Honour", true)) 1.08f else 1.02f; scaleX = s; scaleY = s }, contentScale = ContentScale.Fit)
        Text(text = label.uppercase(), modifier = Modifier.fillMaxWidth().padding(top = 16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color.White)
        Box(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 3.dp, end = 3.dp, bottom = 2.dp)) {
            Row(Modifier.matchParentSize().offset(x = (-2).dp, y = 0.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                (0..2).forEach { index ->
                    val avatar = topThreeAvatars.getOrNull(index).orEmpty()
                    val avatarModifier = Modifier
                        .offset(x = if (index == 0) (-2).dp else if (index == 2) 4.dp else 0.dp, y = if (index == 1) (-1).dp else 1.dp)
                        .size(if (index == 1) 31.dp else 26.dp)
                        .clip(RoundedCornerShape(50))
                    if (avatar.isBlank()) {
                        DefaultUserAvatarIcon(modifier = avatarModifier)
                    } else {
                        AsyncImage(model = avatar, contentDescription = "Daily top avatar", modifier = avatarModifier, contentScale = ContentScale.Crop)
                    }
                    if (index != 2) Spacer(Modifier.width(2.dp))
                }
            }
            AsyncImage(model = CARD_FRAME, contentDescription = null, modifier = Modifier.fillMaxWidth().wrapContentHeight(), contentScale = ContentScale.FillWidth)
        }
    }
}

@Composable
fun HurryBottomNav(
    tab: HurryTab,
    languageCode: String = "en",
    unreadMessageCount: Int = 0,
    onTab: (HurryTab) -> Unit,
    discoverSelected: Boolean = false,
    onDiscover: (() -> Unit)? = null
) {
    val currentOnDiscover by rememberUpdatedState(onDiscover)
    SideEffect {
        if (onDiscover != null) {
            HurryBottomNavBridge.onDiscover = onDiscover
        }
    }
    val activeTab: HurryTab? = if (discoverSelected) null else tab

    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .navigationBarsPadding()
            .height(72.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavItem(
            which = HurryTab.HOME,
            selected = activeTab,
            onTab = onTab,
            label = nativeText(languageCode, "home")
        )
        DiscoverNavItem(
            selected = discoverSelected,
            label = "Discover",
            onClick = {
                val action = currentOnDiscover ?: HurryBottomNavBridge.onDiscover
                if (tab != HurryTab.HOME) {
                    onTab(HurryTab.HOME)
                }
                action?.invoke()
            }
        )
        NavItem(
            which = HurryTab.MESSAGE,
            selected = activeTab,
            onTab = onTab,
            label = nativeText(languageCode, "message"),
            unreadMessageCount = unreadMessageCount
        )
        NavItem(
            which = HurryTab.ME,
            selected = activeTab,
            onTab = onTab,
            label = nativeText(languageCode, "me")
        )
    }
}

@Composable
private fun DiscoverNavItem(
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    Column(
        Modifier
            .width(72.dp)
            .clickable(
                interactionSource = null,
                indication = null
            ) { if (!selected) onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        HurryDiscoverIcon(active = selected, modifier = Modifier.size(34.dp))
        Text(
            label,
            fontSize = 12.sp,
            color = if (selected) Color.Black else Color(0xFF6B7280)
        )
    }
}

@Composable
fun HurryDiscoverIcon(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val s = size.minDimension / 36f
        val cx = 18f * s
        val cy = 18f * s
        val planetRadius = 10.6f * s
        val ringRx = 14.8f * s
        val ringRy = 6.0f * s
        val ringDy = 0.8f * s
        val ringTopLeft = Offset(cx - ringRx, cy + ringDy - ringRy)
        val ringSize = Size(ringRx * 2f, ringRy * 2f)

        val fillColor = if (active) Color(0xFF3B82F6) else Color.White
        val strokeColor = Color(0xFF1D1D1F)
        val strokeWidth = 2.4f * s

        // 1. Back + outer ears of tilted ring
        rotate(degrees = 40f, pivot = Offset(cx, cy)) {
            drawOval(
                color = strokeColor,
                topLeft = ringTopLeft,
                size = ringSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 2. Planet fill (same blue as Home/Message/Me when active) + dark outline
        drawCircle(
            color = fillColor,
            radius = planetRadius,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = strokeColor,
            radius = planetRadius,
            center = Offset(cx, cy),
            style = Stroke(width = strokeWidth)
        )

        // 3. Front arc of tilted ring passing over planet
        rotate(degrees = 40f, pivot = Offset(cx, cy)) {
            drawArc(
                color = strokeColor,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = ringTopLeft,
                size = ringSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        // 4. Inner dot (upper-right)
        drawCircle(
            color = strokeColor,
            radius = 2.2f * s,
            center = Offset(cx + 3.8f * s, cy - 2.6f * s)
        )
    }
}

@Composable
private fun NavItem(
    which: HurryTab,
    selected: HurryTab?,
    onTab: (HurryTab) -> Unit,
    label: String,
    unreadMessageCount: Int = 0
) {
    Column(
        Modifier
            .width(72.dp)
            .clickable(
                interactionSource = null,
                indication = null
            ) { onTab(which) }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        if (which == HurryTab.MESSAGE) {
            Box(Modifier.size(34.dp)) {
                HurryMessageIcon(active = which == selected, modifier = Modifier.size(34.dp).align(Alignment.Center))
                if (unreadMessageCount > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color.Red),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (unreadMessageCount > 9) "9+" else unreadMessageCount.toString(),
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        } else Canvas(Modifier.size(34.dp)) {
            val s = size.minDimension / 36f
            val active = which == selected
            val fill = if (active) Color(0xFF3B82F6) else Color.White
            val stroke = Color(0xFF1D1D1F)
            fun path(block: Path.() -> Unit) = Path().apply(block)

            when (which) {
                HurryTab.HOME -> {
                    val q = path {
                        moveTo(18*s,2.8f*s)
                        cubicTo(20.2f*s,2.8f*s,30.2f*s,8.2f*s,30.2f*s,12.6f*s)
                        lineTo(30.2f*s,23.2f*s)
                        cubicTo(30.2f*s,27.8f*s,28f*s,31f*s,18f*s,31f*s)
                        cubicTo(8f*s,31f*s,5.8f*s,27.8f*s,5.8f*s,23.2f*s)
                        lineTo(5.8f*s,12.6f*s)
                        cubicTo(5.8f*s,8.2f*s,15.8f*s,2.8f*s,18f*s,2.8f*s)
                        close()
                    }
                    drawPath(path = q, color = fill)
                    drawPath(path = q, color = stroke, style = Stroke(2.4f*s, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path = path {
                        moveTo(12.2f*s,14.2f*s)
                        cubicTo(13.3f*s,12.6f*s,14.9f*s,12.1f*s,16.8f*s,13.4f*s)
                    }, stroke, style = Stroke(1.8f*s, cap = StrokeCap.Round))
                    drawPath(path = path {
                        moveTo(11.2f*s,20.8f*s)
                        cubicTo(12.5f*s,24.2f*s,21f*s,25.6f*s,24.3f*s,20.2f*s)
                    }, stroke, style = Stroke(1.8f*s, cap = StrokeCap.Round))
                }
                HurryTab.MESSAGE -> {
                    val q = path {
                        moveTo(6f*s,10.5f*s)
                        cubicTo(6f*s,7f*s,8.3f*s,5f*s,12.2f*s,5f*s)
                        lineTo(23.8f*s,5f*s)
                        cubicTo(27.7f*s,5f*s,30f*s,7f*s,30f*s,10.5f*s)
                        lineTo(30f*s,16.5f*s)
                        cubicTo(30f*s,20f*s,27.7f*s,22f*s,23.8f*s,22f*s)
                        lineTo(21f*s,22f*s)
                        lineTo(17.5f*s,27.2f*s)
                        cubicTo(17f*s,28f*s,15.8f*s,28f*s,15.2f*s,27.2f*s)
                        lineTo(12.2f*s,22f*s)
                        cubicTo(8.3f*s,22f*s,6f*s,20f*s,6f*s,16.5f*s)
                        close()
                    }
                    drawPath(path = q, color = fill)
                    drawPath(path = q, color = stroke, style = Stroke(2.4f*s))
                    drawPath(path = path {
                        moveTo(12f*s,14.5f*s)
                        cubicTo(13.5f*s,12.5f*s,15.5f*s,14.5f*s,19.5f*s,12.5f*s)
                        cubicTo(21.5f*s,14.5f*s,24f*s,14.5f*s,24f*s,14.5f*s)
                    }, stroke, style = Stroke(1.8f*s, cap = StrokeCap.Round))
                }
                HurryTab.ME -> {
                    val q = path {
                        moveTo(18f*s,4.5f*s)
                        cubicTo(23.5f*s,4.5f*s,28f*s,8.5f*s,27.2f*s,13.8f*s)
                        lineTo(26.2f*s,19.8f*s)
                        cubicTo(26f*s,21.2f*s,27.2f*s,22.5f*s,28.6f*s,23.1f*s)
                        cubicTo(30.6f*s,24f*s,31f*s,26.2f*s,29f*s,27.5f*s)
                        cubicTo(27.5f*s,28.5f*s,25f*s,28.8f*s,22f*s,28.8f*s)
                        lineTo(14f*s,28.8f*s)
                        cubicTo(11f*s,28.8f*s,8.5f*s,28.5f*s,7f*s,27.5f*s)
                        cubicTo(5f*s,26.2f*s,5.4f*s,24f*s,7.4f*s,23.1f*s)
                        cubicTo(8.8f*s,22.5f*s,10f*s,21.2f*s,9.8f*s,19.8f*s)
                        lineTo(8.8f*s,13.8f*s)
                        cubicTo(8f*s,8.5f*s,12.5f*s,4.5f*s,18f*s,4.5f*s)
                        close()
                    }
                    drawPath(path = q, color = fill)
                    drawPath(path = q, color = stroke, style = Stroke(2.4f*s))
                    drawCircle(color = stroke, radius = 1.6f*s, center = androidx.compose.ui.geometry.Offset(14f*s,15f*s))
                    drawCircle(color = stroke, radius = 1.6f*s, center = androidx.compose.ui.geometry.Offset(22f*s,15f*s))
                }
            }
        }
        Text(
            label,
            fontSize = 12.sp,
            color = if (which == selected) Color.Black else Color(0xFF6B7280)
        )
    }
}
