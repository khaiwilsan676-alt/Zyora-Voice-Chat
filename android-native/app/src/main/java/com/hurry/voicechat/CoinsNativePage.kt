package com.hurry.voicechat

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter

import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val RAW_WALLET = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/"

// Real App Logos
private const val GPAY_LOGO = RAW_WALLET + "IMG_20261030_135231.jpg"
private const val PHONEPE_LOGO = RAW_WALLET + "IMG_20261030_135211.jpg"
private const val PAYTM_LOGO = RAW_WALLET + "IMG_20261030_135245.jpg"
private const val DIAMOND_ICON = "file_00000000552c81f4b6f31ba13346015e.png"

// First Recharge Package Assets
private const val FIRST_RECHARGE_FLOAT_ICON = RAW_WALLET + "file_00000000ebb08211a63a8a6376098dd2.png"
private const val FIRST_RECHARGE_BG_CARD = RAW_WALLET + "IMG_20261201_010632.png"
private const val FIRST_RECHARGE_SMALL_CARD = RAW_WALLET + "file_00000000d61082118205f936313f1ccd.png"
private const val FIRST_RECHARGE_BTN_IMG = RAW_WALLET + "file_000000005f648211be2014d9edf17919.png"
private const val FIRST_RECHARGE_TAG_IMG = RAW_WALLET + "file_000000001b488211bc459f17bbb4049d.png"
private const val FIRST_RECHARGE_ENTRY_IMG = RAW_WALLET + "file_000000003e908211804f4f2b003c42dd.png"
private const val FIRST_RECHARGE_ENTRY_VIDEO = RAW_WALLET + "VID_20261130_113920_171_bsl.mp4"
private const val FIRST_RECHARGE_FRAME_IMG = RAW_WALLET + "file_00000000406482119e4e67fbbe323a54.png"
private const val FIRST_RECHARGE_COINS_IMG = RAW_WALLET + "file_00000000b2d481fd8cd233482dbeb9ef.png"

// ═══════════════════════════════════════════════════════
// ROOM DB
// ═══════════════════════════════════════════════════════
@Entity(tableName = "user_data")
data class UserDataEntity(
    @PrimaryKey val key: String = "user_data",
    val balance: Long = 0L,
    val diamonds: Long = 0L
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Long,
    val date: String,
    val timestamp: Long,
    val type: String
)

@Dao
interface WalletDao {
    @Query("SELECT * FROM user_data WHERE `key` = 'user_data' LIMIT 1")
    suspend fun getUserData(): UserDataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveUserData(data: UserDataEntity)

    @Query("SELECT * FROM transactions WHERE type = :type ORDER BY timestamp DESC LIMIT 25")
    suspend fun getRecentTransactions(type: String): List<TransactionEntity>

    @Insert
    suspend fun insertTransaction(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE timestamp < :cutoff")
    suspend fun deleteOldTransactions(cutoff: Long)
}

@Database(entities = [UserDataEntity::class, TransactionEntity::class], version = 1, exportSchema = false)
abstract class WalletDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    companion object {
        @Volatile private var INSTANCE: WalletDatabase? = null
        fun get(context: Context): WalletDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext, WalletDatabase::class.java, "fruit_party.db"
            ).build().also { INSTANCE = it }
        }
    }
}

private suspend fun loadBalance(dao: WalletDao): Long = withContext(Dispatchers.IO) { dao.getUserData()?.balance ?: 0L }
private suspend fun loadDiamonds(dao: WalletDao): Long = withContext(Dispatchers.IO) { dao.getUserData()?.diamonds ?: 0L }

private suspend fun addCoinsToDB(dao: WalletDao, amount: Long) = withContext(Dispatchers.IO) {
    val cur = dao.getUserData() ?: UserDataEntity()
    dao.saveUserData(cur.copy(balance = (cur.balance + amount).coerceAtLeast(0)))
}

private suspend fun subtractDiamondsFromDB(dao: WalletDao, amount: Long): Boolean = withContext(Dispatchers.IO) {
    val cur = dao.getUserData() ?: UserDataEntity()
    if (cur.diamonds < amount) return@withContext false
    dao.saveUserData(cur.copy(diamonds = cur.diamonds - amount))
    true
}

private suspend fun recordTransaction(context: Context, userId: String, title: String, amount: Long, type: String) = withContext(Dispatchers.IO) {
    val now = java.util.Calendar.getInstance()
    val dateStr = String.format(
        "%04d.%02d.%02d %02d:%02d",
        now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH) + 1,
        now.get(java.util.Calendar.DAY_OF_MONTH),
        now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE)
    )
    val timestamp = System.currentTimeMillis()
    val transactionId = "wallet_${userId}_${type}_${java.util.UUID.randomUUID()}"
    NativeIndexDatabase(context).saveWalletTransaction(transactionId, userId, title, amount, dateStr, timestamp, type)
}

private suspend fun fetchCanonicalWallet(userId: String): JSONObject? = withContext(Dispatchers.IO) {
    runCatching {
        val encoded = URLEncoder.encode(userId, "UTF-8")
        val connection = (URL("https://zyora-server-emo9.onrender.com/api/lucky-bag/wallet/$encoded").openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            setRequestProperty("Cache-Control", "no-cache, no-store")
            setRequestProperty("Pragma", "no-cache")
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }.getOrNull()
}

private suspend fun rechargeCanonicalWallet(userId: String, price: Int): JSONObject? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL("https://zyora-server-emo9.onrender.com/api/wallet/demo-recharge").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            connection.outputStream.bufferedWriter().use {
                it.write(JSONObject().put("userId", userId).put("price", price).toString())
            }
            if (connection.responseCode !in 200..299) return@runCatching null
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }.getOrNull()
}

private suspend fun exchangeCanonicalWallet(userId: String, diamonds: Long): JSONObject? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL("https://zyora-server-emo9.onrender.com/api/wallet/exchange").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12000
            readTimeout = 12000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val payload = JSONObject().put("userId", userId).put("diamonds", diamonds).put("transactionId", "wallet_exchange_" + java.util.UUID.randomUUID())
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) return@runCatching null
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
    }.getOrNull()
}

private data class WalletAgentSeller(
    val uid: String,
    val accountId: String,
    val name: String,
    val image: String,
    val online: Boolean,
    val coins: Long,
    val dealLast30Days: String,
    val paymentMethod: String,
    val whatsapp: String
)


private fun formatSellerCoins(value: Long): String {
    val amount = value.coerceAtLeast(0L)
    val (scaled, suffix) = when {
        amount >= 1_000_000L -> amount / 1_000_000.0 to "M"
        amount >= 1_000L -> amount / 1_000.0 to "K"
        else -> return amount.toString()
    }
    val formatted = String.format(java.util.Locale.US, "%.1f", scaled).trimEnd('0').trimEnd('.')
    return formatted + suffix
}

private fun JSONObject.firstAgentValue(vararg keys: String): String =
    keys.firstNotNullOfOrNull { key ->
        if (!has(key) || isNull(key)) null else opt(key)?.toString()?.trim()?.takeIf {
            it.isNotBlank() && it != "null" && it != "undefined"
        }
    }.orEmpty()

private suspend fun fetchWalletAgentSellers(): List<WalletAgentSeller>? = withContext(Dispatchers.IO) {
    runCatching {
        val connection = (URL("https://zyora-server-emo9.onrender.com/api/users?sellers=true").openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 20000
        }
        val response = try {
            if (connection.responseCode !in 200..299) return@runCatching emptyList()
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally { connection.disconnect() }
        val users = response.optJSONArray("users") ?: return@runCatching emptyList()
        val rows = (0 until users.length()).mapNotNull { index ->
            val user = users.optJSONObject(index) ?: return@mapNotNull null
            val uid = user.optString("uid").ifBlank { user.optString("id") }
            val account = user.optString("accountId").ifBlank { user.optString("accountNumber") }
            // The backend sellers=true endpoint is already restricted to the owner's
            // approved seller IDs. Do not re-filter its normalized payload using optional
            // tag aliases: legacy profile rows may omit those aliases even when approved.
            if (uid.isBlank() || account.isBlank()) return@mapNotNull null
            WalletAgentSeller(
                uid = uid,
                accountId = account,
                name = user.optString("name").ifBlank { "User" },
                image = user.optString("image").ifBlank { "https://zyora-server-emo9.onrender.com/default-avatar.png" },
                online = user.optBoolean("isOnline", false),
                coins = 0L,
                dealLast30Days = user.firstAgentValue("dealLast30Days", "last30DaysDeal", "dealOfLast30Days", "monthlyDeal"),
                paymentMethod = user.firstAgentValue("paymentMethod", "payment_method", "sellerPaymentMethod"),
                whatsapp = user.firstAgentValue("whatsapp", "whatsApp", "whatsappNumber", "whatsAppNumber", "phoneNumber")
            )
        }
        coroutineScope {
            rows.map { seller ->
                async {
                    // Read the dedicated Seller Center wallet, not the user's Coins wallet.
                    val encodedSellerId = URLEncoder.encode(seller.uid, "UTF-8")
                    val sellerWallet = runCatching {
                        val connection = (URL("https://zyora-server-emo9.onrender.com/api/seller/wallet/$encodedSellerId").openConnection() as HttpURLConnection).apply {
                            connectTimeout = 12000
                            readTimeout = 12000
                            setRequestProperty("Cache-Control", "no-cache, no-store")
                        }
                        try {
                            if (connection.responseCode !in 200..299) 0L
                            else JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                                .optLong("balance", 0L).coerceAtLeast(0L)
                        } finally { connection.disconnect() }
                    }.getOrDefault(0L)
                    seller.copy(coins = sellerWallet)
                }
            }.map { it.await() }
        }
    }.getOrNull()
}

// ═══════════════════════════════════════════════════════
// PUBLIC ENTRY POINTS
// ═══════════════════════════════════════════════════════
@Composable fun CoinsNativePage(onBack: () -> Unit, onChat: (String, String, String) -> Unit = { _, _, _ -> }) = WalletNativePage(onBack, 0, onChat)
@Composable fun DiamondsNativePage(onBack: () -> Unit) = WalletNativePage(onBack, 1)

// ═══════════════════════════════════════════════════════
// MAIN WALLET PAGE
// ═══════════════════════════════════════════════════════
@Composable
private fun WalletNativePage(onBack: () -> Unit, initialTab: Int, onChat: (String, String, String) -> Unit = { _, _, _ -> }) {
    val context = LocalContext.current
    val dao = remember { WalletDatabase.get(context).walletDao() }
    val scope = rememberCoroutineScope()
    val authPrefs = remember { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val walletCachePrefs = remember {
        context.getSharedPreferences("zyora_wallet_cache", Context.MODE_PRIVATE)
    }

    val walletUserId = remember {
        authPrefs.getString("uid", null)?.takeIf { it.isNotBlank() }
            ?: authPrefs.getString("accountId", "").orEmpty()
    }
    val walletAccountId = remember {
        authPrefs.getString("accountId", "").orEmpty().ifBlank { walletUserId }
    }
    val walletSocket = remember(walletUserId, walletAccountId) {
        runCatching {
            IO.socket(SocketIOConfig.BASE_URL, IO.Options().apply {
                transports = arrayOf("websocket")
                reconnection = true
            })
        }.getOrNull()
    }

    var tab by remember { mutableStateOf(initialTab) }
    // Render the last known wallet snapshot immediately; never flash zero while refreshes run.
    var coins by remember(walletUserId) {
        mutableStateOf(walletCachePrefs.getLong("balance_$walletUserId", 0L).coerceAtLeast(0L))
    }
    var diamonds by remember(walletUserId) {
        mutableStateOf(walletCachePrefs.getLong("diamonds_$walletUserId", 0L).coerceAtLeast(0L))
    }
    var lastWalletEventAt by remember(walletUserId) { mutableLongStateOf(0L) }
    // In-flight HTTP snapshots must never replace a newer Socket.IO wallet event.
    var walletEventGeneration by remember(walletUserId) { mutableIntStateOf(0) }
    DisposableEffect(walletSocket, walletUserId, walletAccountId) {
        val registerWalletIdentity = {
            if (walletUserId.isNotBlank()) {
                walletSocket?.emit(
                    "register",
                    JSONObject().put("userId", walletUserId).put("accountId", walletAccountId)
                )
            }
        }
        val onConnect = Emitter.Listener { registerWalletIdentity() }
        val onBalanceUpdated = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val eventUserId = payload.optString("userId")
            val updatedBalance = payload.optLong("balance", -1L)
            val eventAt = payload.optLong("updatedAt", System.currentTimeMillis())
            if (eventUserId in setOf(walletUserId, walletAccountId) && updatedBalance >= 0L && eventAt >= lastWalletEventAt) {
                val transactionId = payload.optString("transactionId")
                if (transactionId.isNotBlank()) NativeWalletPending.acknowledge(context, walletUserId, transactionId)
                val visibleBalance = (updatedBalance + NativeWalletPending.delta(context, walletUserId)).coerceAtLeast(0L)
                lastWalletEventAt = eventAt
                walletEventGeneration += 1
                val updatedDiamonds = payload.optLong("diamonds", diamonds).coerceAtLeast(0L)
                scope.launch {
                    coins = visibleBalance
                    diamonds = updatedDiamonds
                    walletCachePrefs.edit()
                        .putLong("balance_$walletUserId", visibleBalance)
                        .putLong("diamonds_$walletUserId", updatedDiamonds)
                        .putLong("last_sync_$walletUserId", eventAt)
                        .apply()
                    withContext(Dispatchers.IO) {
                        dao.saveUserData(UserDataEntity(balance = visibleBalance, diamonds = updatedDiamonds))
                    }
                }
            }
        }
        walletSocket?.on(Socket.EVENT_CONNECT, onConnect)
        walletSocket?.on("wallet_balance_updated", onBalanceUpdated)
        if (walletSocket?.connected() == true) registerWalletIdentity() else walletSocket?.connect()
        onDispose {
            walletSocket?.off(Socket.EVENT_CONNECT, onConnect)
            walletSocket?.off("wallet_balance_updated", onBalanceUpdated)
            walletSocket?.disconnect()
            walletSocket?.close()
        }
    }
    var din by remember { mutableStateOf("") }
    var cin by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("100%") }

    var showFirstRechargePopup by remember { mutableStateOf(false) }
    var showPaymentSheet by remember { mutableStateOf(false) }
    var showPayUsingSheet by remember { mutableStateOf(false) }
    var selectedPrice by remember { mutableStateOf(100) }
    var selectedPriceDisplay by remember { mutableStateOf<String?>(null) }
    var selectedCoins by remember { mutableStateOf(700_000L) }
    var selectedBonus by remember { mutableStateOf(0L) }
    var showDetails by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(walletUserId) {
        if (walletUserId.isBlank()) return@LaunchedEffect

        val balanceKey = "balance_$walletUserId"
        val diamondsKey = "diamonds_$walletUserId"
        val syncKey = "last_sync_$walletUserId"

        // Only fall back to Room when this account has no saved wallet snapshot.
        // Existing cached values remain visible while any refresh is in flight.
        if (!walletCachePrefs.contains(balanceKey) || !walletCachePrefs.contains(diamondsKey)) {
            val localBalance = loadBalance(dao)
            val localDiamonds = loadDiamonds(dao)
            coins = localBalance
            diamonds = localDiamonds
            walletCachePrefs.edit()
                .putLong(balanceKey, localBalance)
                .putLong(diamondsKey, localDiamonds)
                .apply()
        }

        // Always refresh from the server-owned wallet whenever this page opens.
        // A short cache throttle could keep a stale local zero visible after a credit.
        // If a newer live wallet event arrives while this request is in flight,
        // discard this older snapshot instead of overwriting the confirmed balance.
        val refreshGeneration = walletEventGeneration
        val wallet = fetchCanonicalWallet(walletUserId) ?: return@LaunchedEffect
        if (walletEventGeneration != refreshGeneration) return@LaunchedEffect
        val serverBalance = wallet.optLong("balance").coerceAtLeast(0L)
        val serverDiamonds = wallet.optLong("diamonds").coerceAtLeast(0L)
        // All screens include the same in-flight Wild Party + Dragon Battle deltas.
        val displayedBalance = (serverBalance + NativeWalletPending.delta(context, walletUserId)).coerceAtLeast(0L)

        dao.saveUserData(UserDataEntity(balance = displayedBalance, diamonds = serverDiamonds))
        walletCachePrefs.edit()
            .putLong(balanceKey, displayedBalance)
            .putLong(diamondsKey, serverDiamonds)
            .putLong(syncKey, System.currentTimeMillis())
            .apply()

        // Update only the balance fields; the rest of the wallet UI stays mounted.
        if (coins != displayedBalance) coins = displayedBalance
        if (diamonds != serverDiamonds) diamonds = serverDiamonds
    }

    if (showDetails != null) {
        DetailsNativePage(type = showDetails!!, onBack = { showDetails = null })
        return
    }
    val banner = if (tab == 1) "file_0000000085a482088fb089cb76f3d1af.png"
                 else "file_00000000f3d88211964f0057da4bc797.png"

    val bgGradient = androidx.compose.ui.graphics.Brush.verticalGradient(
        0.0f to Color(0xFF1A66FF),
        0.15f to Color(0xFF1A66FF),
        0.30f to Color(0xFFF3F4F6),
        1.0f to Color(0xFFF3F4F6)
    )

    Box(Modifier.fillMaxSize().background(Color(0xFFF3F4F6))) {
        Column(
            Modifier.fillMaxSize().background(bgGradient)
                .statusBarsPadding().navigationBarsPadding()
        ) {
            // ─── Top Bar ───
            Row(
                Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(44.dp).clickable { onBack() }, contentAlignment = Alignment.Center) {
                    BackArrowWhite()
                }
                Text("Recharge", Modifier.weight(1f), textAlign = TextAlign.Center,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Box(
                    Modifier.size(44.dp).clickable {
                        showDetails = if (tab == 1) "diamond" else "coin"
                    }, contentAlignment = Alignment.Center
                ) { HistoryIconWhite() }
            }

            // ─── Scrollable Body with Swipe Gesture ───
            var dragX by remember { mutableFloatStateOf(0f) }

            Column(Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragX < -40f && tab < 2) tab += 1
                            else if (dragX > 40f && tab > 0) tab -= 1
                            dragX = 0f
                        },
                        onDragCancel = { dragX = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            dragX += dragAmount
                        }
                    )
                }
                .then(if (tab == 2) Modifier else Modifier.verticalScroll(rememberScrollState()))
            ) {

                // ─── Banner ───
                Box(Modifier.fillMaxWidth().then(if (tab == 1) Modifier.padding(horizontal = 8.dp) else Modifier)) {
                    AsyncImage(
                        RAW_WALLET + banner,
                        null,
                        Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth
                    )
                    Column(Modifier.padding(start = if (tab == 1) 34.dp else 42.dp, top = 34.dp)) {
                        Text(if (tab == 1) "My Diamonds" else "My Coins",
                            fontSize = 14.sp, color = Color(0xFFE5E7EB), fontWeight = FontWeight.Medium)
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text((if (tab == 1) diamonds else coins).toString(),
                                fontSize = 22.sp, color = Color(0xFFFACC15), fontWeight = FontWeight.Bold)

                            val iconImage = if (tab == 1) DIAMOND_ICON else "file_00000000e56882119c217d508b6733dc.png"
                            AsyncImage(RAW_WALLET + iconImage,
                                null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
                        }
                    }
                }

                // ─── Pill Tabs with Compact 3D Extra 30% Tag ───
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 18.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(30.dp)).background(Color(0x33000000)).padding(4.dp)
                    ) {
                        PillTab("Coins", tab == 0, Modifier.weight(1f)) { tab = 0 }
                        PillTab("Diamonds", tab == 1, Modifier.weight(1f)) { tab = 1 }
                        PillTab("Agent", tab == 2, Modifier.weight(1f)) { tab = 2 }
                    }

                    val tagShape = RoundedCornerShape(
                        topStart = 9.dp,
                        topEnd = 9.dp,
                        bottomEnd = 9.dp,
                        bottomStart = 3.dp
                    )
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 10.dp)
                            .offset(y = (-8).dp)
                            .height(18.dp)
                            .shadow(
                                elevation = 5.dp,
                                shape = tagShape,
                                ambientColor = Color(0xFF002299),
                                spotColor = Color(0xFF001B80)
                            )
                            .clip(tagShape)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0xFF4F8BFF),
                                    0.45f to Color(0xFF0055FF),
                                    1.0f to Color(0xFF002EB8)
                                )
                            )
                            .border(
                                width = 0.8.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.65f),
                                        Color(0xFF001C7A).copy(alpha = 0.8f)
                                    )
                                ),
                                shape = tagShape
                            )
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Top glossy 3D highlight strip
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.White.copy(alpha = 0.28f),
                                        0.5f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.14f)
                                    )
                                )
                        )
                        Text(
                            text = "Extra 30%",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            lineHeight = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            style = TextStyle(
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            )
                        )
                    }
                }

                when (tab) {
                    0 -> CoinsContent(onBuy = { price, packageCoins, bonus ->
                        selectedPrice = price
                        selectedPriceDisplay = null
                        selectedCoins = packageCoins
                        selectedBonus = bonus
                        showPaymentSheet = true
                    })
                    1 -> DiamondsContent(
                        din = din, cin = cin, rate = rate, diamonds = diamonds,
                        onDinChange = { v -> din = v; cin = ((v.toLongOrNull() ?: 0L) * 33 / 100).toString() },
                        onCinChange = { v -> cin = v; din = ((v.toLongOrNull() ?: 0L) * 100 / 33).toString() },
                        onRateSelect = { r ->
                            rate = r
                            val pct = r.replace("%", "").toLongOrNull() ?: 0L
                            val sel = diamonds * pct / 100
                            din = if (sel > 0) sel.toString() else ""
                            cin = if (sel > 0) (sel * 33 / 100).toString() else ""
                        },
                        onExchange = {
                            val d = din.toLongOrNull() ?: 0L
                            val c = cin.toLongOrNull() ?: 0L
                            if (d > 0 && c > 0) {
                                scope.launch {
                                    val requestGeneration = walletEventGeneration
                                    val updated = exchangeCanonicalWallet(walletUserId, d)
                                    if (updated != null && walletEventGeneration == requestGeneration) {
                                        val serverBalance = updated.optLong("balance").coerceAtLeast(0L)
                                        val serverDiamonds = updated.optLong("diamonds").coerceAtLeast(0L)
                                        dao.saveUserData(UserDataEntity(balance = serverBalance, diamonds = serverDiamonds))
                                        walletCachePrefs.edit()
                                            .putLong("balance_$walletUserId", serverBalance)
                                            .putLong("diamonds_$walletUserId", serverDiamonds)
                                            .putLong("last_sync_$walletUserId", System.currentTimeMillis())
                                            .apply()
                                        recordTransaction(context, walletUserId, "Diamond Exchange", -d, "diamond")
                                        din = ""; cin = ""
                                        coins = serverBalance
                                        diamonds = serverDiamonds
                                    }
                                }
                            }
                        }
                    )
                    2 -> AgentContent(onChat = onChat, currentUserId = walletUserId, modifier = Modifier.weight(1f))
                }

                Spacer(Modifier.height(if (tab == 1) 100.dp else 24.dp))
            }
        }

        if (tab == 1) {
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.fillMaxWidth(0.75f).height(50.dp)
                        .clip(RoundedCornerShape(28.dp)).background(Color(0xFF0044FF))
                        .clickable {
                            val d = din.toLongOrNull() ?: 0L
                            val c = cin.toLongOrNull() ?: 0L
                            if (d > 0 && c > 0) {
                                scope.launch {
                                    val requestGeneration = walletEventGeneration
                                    val updated = exchangeCanonicalWallet(walletUserId, d)
                                    if (updated != null && walletEventGeneration == requestGeneration) {
                                        val serverBalance = updated.optLong("balance").coerceAtLeast(0L)
                                        val serverDiamonds = updated.optLong("diamonds").coerceAtLeast(0L)
                                        dao.saveUserData(UserDataEntity(balance = serverBalance, diamonds = serverDiamonds))
                                        walletCachePrefs.edit()
                                            .putLong("balance_$walletUserId", serverBalance)
                                            .putLong("diamonds_$walletUserId", serverDiamonds)
                                            .putLong("last_sync_$walletUserId", System.currentTimeMillis())
                                            .apply()
                                        recordTransaction(context, walletUserId, "Diamond Exchange", -d, "diamond")
                                        din = ""; cin = ""
                                        coins = serverBalance
                                        diamonds = serverDiamonds
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Exchange", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }

        // ─── Floating Right-Corner Promo Icon (All Tabs, 140dp Bottom, Pulse + Shine) ───
        FirstRechargeFloatingButton(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 10.dp, bottom = 140.dp),
            onClick = { showFirstRechargePopup = true }
        )

        // ─── First Recharge Package Popup (No Dim, No Cross Button) ───
        if (showFirstRechargePopup) {
            FirstRechargePackageDialog(
                onDismiss = { showFirstRechargePopup = false },
                onBuyClick = {
                    selectedPrice = 100
                    selectedPriceDisplay = "$0.99"
                    selectedCoins = 700_000L
                    selectedBonus = 150_000L
                    showFirstRechargePopup = false
                    showPaymentSheet = true
                }
            )
        }

        if (showPaymentSheet || showPayUsingSheet) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
                .clickable { showPaymentSheet = false; showPayUsingSheet = false })
        }

        if (showPaymentSheet) {
            PaymentSheet(
                price = selectedPrice,
                coins = selectedCoins + selectedBonus,
                priceDisplay = selectedPriceDisplay,
                onClose = { showPaymentSheet = false },
                onRecharge = { showPaymentSheet = false; showPayUsingSheet = true }
            )
        }

        if (showPayUsingSheet) {
            PaySheet(onClose = { showPayUsingSheet = false },
                onSelect = { _ ->
                    scope.launch {
                        val credit = selectedCoins + selectedBonus
                        val requestGeneration = walletEventGeneration
                        val wallet = rechargeCanonicalWallet(walletUserId, selectedPrice)
                        if (wallet != null && walletEventGeneration == requestGeneration) {
                            val newBalance = wallet.optLong("balance", -1L)
                            if (newBalance >= 0L) {
                                withContext(Dispatchers.IO) {
                                    dao.saveUserData(UserDataEntity(balance = newBalance, diamonds = diamonds))
                                    recordTransaction(context, walletUserId, "Recharge", credit, "coin")
                                }
                                walletCachePrefs.edit()
                                    .putLong("balance_$walletUserId", newBalance)
                                    .putLong("last_sync_$walletUserId", System.currentTimeMillis())
                                    .apply()
                                coins = newBalance
                                showPayUsingSheet = false
                            }
                        }
                    }
                })
        }
    }
}

// ═══════════════════════════════════════════════════════
// FLOATING BUTTON + CLEAN PNG-MASKED SHINE EFFECT
// ═══════════════════════════════════════════════════════
private fun Modifier.maskedDiagonalShine(
    progress: Float,
    alphaPeak: Float = 0.48f,
    bandFraction: Float = 0.34f
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawWithContent
        val band = (w * bandFraction).coerceAtLeast(24f)
        val slant = h * 0.45f
        val startX = -band
        val endX = w + slant + band
        val cx = startX + (endX - startX) * progress
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = alphaPeak * 0.22f),
                    Color.White.copy(alpha = alphaPeak),
                    Color.White.copy(alpha = alphaPeak * 0.22f),
                    Color.Transparent
                ),
                start = Offset(cx - band * 0.5f, 0f),
                end = Offset(cx + band * 0.5f, band * 0.45f)
            ),
            blendMode = BlendMode.SrcAtop
        )
    }

@Composable
private fun FirstRechargeFloatingButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "promoFloatAnim")
    val pulseScale by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "promoPulse"
    )
    val shineProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, delayMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "promoFloatShine"
    )

    AsyncImage(
        model = FIRST_RECHARGE_FLOAT_ICON,
        contentDescription = "First Recharge Package",
        modifier = modifier
            .size(68.dp)
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            }
            .maskedDiagonalShine(
                progress = shineProgress,
                alphaPeak = 0.52f,
                bandFraction = 0.42f
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentScale = ContentScale.Fit
    )
}

// ═══════════════════════════════════════════════════════
// FIRST RECHARGE PACKAGE POPUP
// ═══════════════════════════════════════════════════════
@Composable
private fun FirstRechargePackageDialog(
    onDismiss: () -> Unit,
    onBuyClick: () -> Unit
) {
    // Entry reward video URL attached here while the card displays the Entry PNG image
    val entryRewardVideoUrl = remember { FIRST_RECHARGE_ENTRY_VIDEO }

    val shineTransition = rememberInfiniteTransition(label = "btnShineAnim")
    val btnShineProgress by shineTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1050, delayMillis = 1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "btnShineProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            // Background Card PNG (Text is already inside this PNG)
            AsyncImage(
                model = FIRST_RECHARGE_BG_CARD,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )

            // Inner Content Overlay (4 Tight Small Cards + Original-Height Blue Shine Button + Strikethrough Price)
            BoxWithConstraints(Modifier.matchParentSize()) {
                if (maxHeight > 120.dp) {
                    val sidePad = maxWidth * 0.122f
                    val topPad = maxHeight * 0.352f
                    val smallCardHeight = maxHeight * 0.214f

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = sidePad,
                                end = sidePad,
                                top = topPad
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // 2x2 Tight Small Cards Grid (5dp closer horizontally across the middle)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                // Card 1: Coins
                                FirstRechargeSmallCard(
                                    iconUrl = FIRST_RECHARGE_COINS_IMG,
                                    label = "Coins",
                                    cardHeight = smallCardHeight,
                                    modifier = Modifier
                                        .weight(1f)
                                        .offset(x = 6.5.dp),
                                    valueContent = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "700k",
                                                fontSize = 12.sp,
                                                lineHeight = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFEF4444))
                                                    .padding(horizontal = 4.dp, vertical = 1.5.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "+150K",
                                                    fontSize = 9.sp,
                                                    lineHeight = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                )

                                // Card 2: Frame
                                FirstRechargeSmallCard(
                                    iconUrl = FIRST_RECHARGE_FRAME_IMG,
                                    label = "Frame",
                                    cardHeight = smallCardHeight,
                                    modifier = Modifier
                                        .weight(1f)
                                        .offset(x = (-6.5).dp),
                                    valueContent = {
                                        Text(
                                            text = "x7 Days",
                                            fontSize = 13.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFDE047),
                                            maxLines = 1
                                        )
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = (-4).dp),
                                horizontalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                // Card 3: Entry (Displays Image; Video URL stored in entryRewardVideoUrl)
                                FirstRechargeSmallCard(
                                    iconUrl = FIRST_RECHARGE_ENTRY_IMG,
                                    label = "Entry",
                                    cardHeight = smallCardHeight,
                                    modifier = Modifier
                                        .weight(1f)
                                        .offset(x = 6.5.dp),
                                    videoUrl = entryRewardVideoUrl,
                                    valueContent = {
                                        Text(
                                            text = "x3 Days",
                                            fontSize = 13.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFDE047),
                                            maxLines = 1
                                        )
                                    }
                                )

                                // Card 4: Tag
                                FirstRechargeSmallCard(
                                    iconUrl = FIRST_RECHARGE_TAG_IMG,
                                    label = "Tag",
                                    cardHeight = smallCardHeight,
                                    modifier = Modifier
                                        .weight(1f)
                                        .offset(x = (-6.5).dp),
                                    isWideBadge = true,
                                    valueContent = {
                                        Text(
                                            text = "x7 Days",
                                            fontSize = 13.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFDE047),
                                            maxLines = 1
                                        )
                                    }
                                )
                            }
                        }

                        // Bottom Blue Recharge Button — Original PNG Aspect Ratio + Lifted Up + Smooth Shine
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .wrapContentHeight()
                                .offset(y = (-4).dp)
                                .maskedDiagonalShine(
                                    progress = btnShineProgress,
                                    alphaPeak = 0.56f,
                                    bandFraction = 0.28f
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onBuyClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = FIRST_RECHARGE_BTN_IMG,
                                contentDescription = "Only $0.99",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.FillWidth
                            )
                            Text(
                                text = "Only $0.99",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF0044FF),
                                maxLines = 1
                            )
                        }

                        Text(
                            text = "$20.00",
                            modifier = Modifier.offset(y = (-10).dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.92f),
                            textDecoration = TextDecoration.LineThrough
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FirstRechargeSmallCard(
    iconUrl: String,
    label: String,
    cardHeight: Dp,
    modifier: Modifier = Modifier,
    isWideBadge: Boolean = false,
    videoUrl: String? = null,
    valueContent: @Composable () -> Unit
) {
    Box(
        modifier = modifier.height(cardHeight),
        contentAlignment = Alignment.Center
    ) {
        // Small Card Background PNG
        AsyncImage(
            model = FIRST_RECHARGE_SMALL_CARD,
            contentDescription = null,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = iconUrl,
                    contentDescription = if (videoUrl != null) "$label ($videoUrl)" else label,
                    modifier = if (isWideBadge) {
                        Modifier
                            .fillMaxWidth(0.84f)
                            .heightIn(max = 28.dp)
                    } else {
                        Modifier.fillMaxSize(0.68f)
                    },
                    contentScale = ContentScale.Fit
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFDCEBFF),
                    maxLines = 1
                )
                valueContent()
            }
        }
    }
}

// ═══════════════════════════════════════════════════════
// DETAILS PAGE
// ═══════════════════════════════════════════════════════
@Composable
private fun DetailsNativePage(type: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val authPrefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val walletUserIds = remember(authPrefs) {
        listOf(authPrefs.getString("uid", "").orEmpty(), authPrefs.getString("accountId", "").orEmpty())
            .filter { it.isNotBlank() }.distinct()
    }
    var transactions by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    LaunchedEffect(type, walletUserIds) {
        transactions = withContext(Dispatchers.IO) {
            NativeIndexDatabase(context).loadWalletTransactions(walletUserIds, type, 25)
        }
    }

    val valueColor = if (type == "diamond") Color(0xFF3B82F6) else Color(0xFFF59E0B)

    Column(
        Modifier.fillMaxSize().background(Color.White)
            .statusBarsPadding().navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
            Box(Modifier.align(Alignment.CenterStart).size(44.dp).clickable { onBack() },
                contentAlignment = Alignment.Center) { BackArrowBlack() }
            Text("Details", Modifier.align(Alignment.Center),
                fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0A0A0A))
        }

        if (transactions.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No recent history", fontSize = 14.sp,
                    fontWeight = FontWeight.Medium, color = Color(0xFF9CA3AF))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
                items(transactions, key = { it.optString("id") }) { tx ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(tx.optString("title"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF111827))
                            Text(tx.optString("date"), Modifier.padding(top = 4.dp),
                                fontSize = 13.sp, color = Color(0xFF9CA3AF))
                        }
                        Text(if (tx.optLong("amount") > 0) "+${tx.optLong("amount")}" else tx.optLong("amount").toString(),
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, color = valueColor)
                    }
                    HorizontalDivider(color = Color(0xFFF3F4F6))
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════
// TAB CONTENT
// ═══════════════════════════════════════════════════════
@Composable
private fun CoinsContent(onBuy: (Int, Long, Long) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val cardModifier = Modifier.weight(1f)
            Pack("7,00,000", "₹100", cardModifier) { onBuy(100, 700_000L, 0L) }
            Pack("20,93,000", "₹299", cardModifier) { onBuy(299, 2_093_000L, 0L) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val cardModifier = Modifier.weight(1f)
            Pack("34,93,000", "₹499", cardModifier) { onBuy(499, 3_493_000L, 0L) }
            Pack("42,00,000", "₹600", cardModifier) { onBuy(600, 4_200_000L, 0L) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val cardModifier = Modifier.weight(1f)
            Pack("56,00,000", "₹800", cardModifier) { onBuy(800, 5_600_000L, 0L) }
            Pack("70,00,000", "₹1,000", cardModifier) { onBuy(1000, 7_000_000L, 0L) }
        }
    }
}

@Composable
private fun DiamondsContent(
    din: String, cin: String, rate: String, diamonds: Long,
    onDinChange: (String) -> Unit, onCinChange: (String) -> Unit,
    onRateSelect: (String) -> Unit, onExchange: () -> Unit
) {
    Column(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 16.dp)) {

        // ─── Exchange card ───
        Column(
            Modifier.fillMaxWidth()
                .padding(top = 20.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color(0xFFF0F7FF), Color.White)
                    )
                )
                .border(1.dp, Color(0xFFE0EFFF), RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Exchange", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F2937))
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("100 =", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B7280))
                    AsyncImage(
                        RAW_WALLET + DIAMOND_ICON,
                        null, Modifier.size(14.dp), contentScale = ContentScale.Fit
                    )
                    Text("33", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF6B7280))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiamondInputBox("Input multiple", din, Modifier.weight(1f), onDinChange,
                    icon = DIAMOND_ICON, suffix = "x100")
                Text("=", color = Color(0xFFD1D5DB), fontWeight = FontWeight.Bold)
                DiamondInputBox("Coins", cin, Modifier.weight(1f), onCinChange,
                    icon = "file_00000000e56882119c217d508b6733dc.png")
            }
        }

        // ─── Exchange rate ───
        Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text("exchange rate", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6B7280))
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("20%", "40%", "60%", "80%", "100%").chunked(3).forEach { rowRates ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowRates.forEach { r ->
                            Box(
                                Modifier.weight(1f).height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (rate == r) Color(0xFF0044FF) else Color.White)
                                    .border(1.dp,
                                        if (rate == r) Color(0xFF0044FF) else Color(0xFFBFDBFE),
                                        RoundedCornerShape(12.dp))
                                    .clickable { onRateSelect(r) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(r, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    color = if (rate == r) Color.White else Color(0xFF0044FF))
                            }
                        }
                        if (rowRates.size < 3) repeat(3 - rowRates.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════
// UI UPDATED AGENT CONTENT (COMPACT LIKE IMAGE)
// ═══════════════════════════════════════════════════════
@Composable
private fun AgentContent(onChat: (String, String, String) -> Unit, currentUserId: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val authPrefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val currentUserPublicId = remember(currentUserId) {
        authPrefs.getString("accountNumber", null)?.takeIf { it.isNotBlank() }
            ?: authPrefs.getString("accountId", "")?.takeIf { it.isNotBlank() }
            ?: nativeMeAccountNumber(currentUserId)
    }
    val currentUserName = remember(currentUserId) {
        sequenceOf("name", "username", "displayName", "nickName")
            .mapNotNull { authPrefs.getString(it, null)?.trim() }
            .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" && !it.equals("User", ignoreCase = true) }
            ?: "User"
    }
    val sellerCachePrefs = remember(context) { context.getSharedPreferences("zyora_wallet_agent_cache", Context.MODE_PRIVATE) }
    var sellers by remember(context) {
        mutableStateOf(runCatching {
            val cached = JSONArray(sellerCachePrefs.getString("approved_sellers", "[]").orEmpty())
            (0 until cached.length()).mapNotNull { index ->
                cached.optJSONObject(index)?.let { item ->
                    WalletAgentSeller(
                        uid = item.optString("uid"),
                        accountId = item.optString("accountId"),
                        name = item.optString("name", "User"),
                        image = item.optString("image"),
                        online = item.optBoolean("online", false),
                        coins = item.optLong("coins", 0L),
                        dealLast30Days = item.optString("dealLast30Days"),
                        paymentMethod = item.optString("paymentMethod"),
                        whatsapp = item.optString("whatsapp")
                    )
                }
            }.filter { it.uid.isNotBlank() && it.accountId.isNotBlank() }.distinctBy { it.accountId }
        }.getOrDefault(emptyList()))
    }
    var onlineById by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Seller IDs are owner-configured and must not vanish because a transient
        // Render/MongoDB response returned an empty or incomplete list.
        // Keep the last known-good cards and retry in the background.
        while (true) {
            val refreshed = fetchWalletAgentSellers()
            if (!refreshed.isNullOrEmpty()) {
                val stableRows = refreshed.filter { it.uid.isNotBlank() && it.accountId.isNotBlank() }
                    .distinctBy { it.uid }
                if (stableRows.isNotEmpty()) {
                    sellers = stableRows
                    val cache = JSONArray()
                    stableRows.forEach { seller ->
                        cache.put(JSONObject()
                            .put("uid", seller.uid).put("accountId", seller.accountId)
                            .put("name", seller.name).put("image", seller.image)
                            .put("online", seller.online).put("coins", seller.coins)
                            .put("dealLast30Days", seller.dealLast30Days)
                            .put("paymentMethod", seller.paymentMethod).put("whatsapp", seller.whatsapp))
                    }
                    sellerCachePrefs.edit().putString("approved_sellers", cache.toString()).apply()
                }
            }
            loaded = true
            kotlinx.coroutines.delay(15_000)
        }
    }

    val latestSellers by rememberUpdatedState(sellers)
    var presenceSocket by remember { mutableStateOf<Socket?>(null) }
    DisposableEffect(Unit) {
        val socket = runCatching {
            IO.socket(SocketIOConfig.BASE_URL, IO.Options().apply {
                transports = arrayOf("websocket")
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 1000
                reconnectionDelayMax = 5000
            })
        }.getOrNull() ?: return@DisposableEffect onDispose { }

        val statusListener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val id = payload.optString("userId")
            val account = payload.optString("accountId")
            val online = payload.optBoolean("online", false)
            latestSellers.filter { it.uid == id || it.accountId == id || it.uid == account || it.accountId == account }
                .forEach { seller ->
                    onlineById = onlineById + (seller.uid to online) + (seller.accountId to online)
                }
        }
        val onlineListener = Emitter.Listener { args ->
            val id = args.firstOrNull()?.toString().orEmpty()
            latestSellers.filter { it.uid == id || it.accountId == id }.forEach { seller ->
                onlineById = onlineById + (seller.uid to true) + (seller.accountId to true)
            }
        }
        val offlineListener = Emitter.Listener { args ->
            val id = args.firstOrNull()?.toString().orEmpty()
            sellers.filter { it.uid == id || it.accountId == id }.forEach { seller ->
                onlineById = onlineById + (seller.uid to false) + (seller.accountId to false)
            }
        }
        socket.on("presence_status", statusListener)
        socket.on("user_online", onlineListener)
        socket.on("user_offline", offlineListener)
        socket.on(Socket.EVENT_CONNECT) {
            latestSellers.forEach { seller ->
                socket.emit("check_presence", seller.uid)
                socket.emit("check_presence", seller.accountId)
            }
        }
        presenceSocket = socket
        socket.connect()
        onDispose {
            socket.off("presence_status", statusListener)
            socket.off("user_online", onlineListener)
            socket.off("user_offline", offlineListener)
            socket.disconnect()
            socket.close()
            presenceSocket = null
        }
    }
    LaunchedEffect(sellers) {
        presenceSocket?.takeIf { it.connected() }?.let { socket ->
            sellers.forEach { seller ->
                socket.emit("check_presence", seller.uid)
                socket.emit("check_presence", seller.accountId)
            }
        }
    }

    LazyColumn(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        items(sellers, key = { it.uid }) { seller ->
            val isOnline = onlineById[seller.uid] ?: onlineById[seller.accountId] ?: seller.online

            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp)) // Compact padding and corners
                    .background(Color.White)
                    .padding(14.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {

                    // Smaller Avatar Box like image with Border and thin Pill
                    Box(Modifier.size(46.dp), contentAlignment = Alignment.TopCenter) {
                        AsyncImage(
                            model = seller.image,
                            contentDescription = seller.name,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(50))
                                .border(
                                    width = 1.5.dp,
                                    color = if (isOnline) Color(0xFF0044FF) else Color(0xFFD1D5DB),
                                    shape = RoundedCornerShape(50)
                                ),
                            contentScale = ContentScale.Crop
                        )
                        // Keep the Online/Offline label vertically and horizontally centered.
                        Box(
                            Modifier.align(Alignment.BottomCenter).offset(y = 2.dp)
                                .height(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isOnline) Color(0xFF0044FF) else Color(0xFFD1D5DB))
                                .border(1.dp, Color.White, RoundedCornerShape(50))
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isOnline) "online" else "offline",
                                fontSize = 8.sp,
                                lineHeight = 8.sp,
                                textAlign = TextAlign.Center,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text(
                            text = seller.name,
                            fontSize = 15.sp, // Smaller name text
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111827),
                            maxLines = 1
                        )
                        Row(
                            Modifier.padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Deal of last 30 days:", fontSize = 12.sp, color = Color(0xFF6B7280), maxLines = 1)
                            AsyncImage(
                                model = RAW_WALLET + "file_00000000e56882119c217d508b6733dc.png",
                                contentDescription = "Coins",
                                modifier = Modifier.size(13.dp),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                formatSellerCoins(seller.coins),
                                fontSize = 12.sp, color = Color(0xFF6B7280), maxLines = 1
                            )
                        }
                    }

                    // Scaled down chat icon
                    AsyncImage(
                        model = RAW_WALLET + "IMG_20261105_125330.png",
                        contentDescription = "Chat",
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                val ownIds = setOf(
                                    currentUserId.trim(),
                                    context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE)
                                        .getString("uid", "").orEmpty().trim(),
                                    context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE)
                                        .getString("accountId", "").orEmpty().trim()
                                ).filter { it.isNotBlank() }.toSet()
                                if (seller.uid !in ownIds && seller.accountId !in ownIds) {
                                    onChat(seller.accountId, seller.name, seller.image)
                                }
                            },
                        contentScale = ContentScale.Crop
                    )
                }

                Spacer(Modifier.height(14.dp)) // Less height to make it compact

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Payment method:", fontSize = 13.sp, color = Color(0xFF374151))
                    Spacer(Modifier.weight(1f))

                    val pMethod = seller.paymentMethod.lowercase()
                    val paymentLogo = when {
                        pMethod.contains("paytm") -> PAYTM_LOGO
                        pMethod.contains("gpay") || pMethod.contains("google") -> GPAY_LOGO
                        pMethod.contains("phonepe") -> PHONEPE_LOGO
                        else -> null
                    }
                    if (paymentLogo != null) {
                        AsyncImage(
                            model = paymentLogo,
                            contentDescription = seller.paymentMethod,
                            modifier = Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(seller.paymentMethod.ifBlank { "—" }, fontSize = 13.sp, color = Color(0xFF374151), fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(Modifier.height(10.dp))

                val whatsappDigits = seller.whatsapp.filter(Char::isDigit).let { raw ->
                    if (raw.length == 10) "91$raw" else raw
                }
                val openAgentWhatsApp = {
                    if (whatsappDigits.isNotBlank()) {
                        val message = "Hey,\nMy Zyora ID: $currentUserPublicId\nIM, $currentUserName\nWant an Offline Recharge"
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://wa.me/$whatsappDigits?text=${Uri.encode(message)}")
                                )
                            )
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (whatsappDigits.isNotBlank()) Modifier.clickable { openAgentWhatsApp() } else Modifier),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Whatsapp:", fontSize = 13.sp, color = Color(0xFF374151))
                    Spacer(Modifier.weight(1f))
                    if (seller.whatsapp.isNotBlank()) {
                        Row(
                            Modifier.clip(RoundedCornerShape(4.dp)).clickable { openAgentWhatsApp() },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(seller.whatsapp, fontSize = 13.sp, color = Color(0xFF374151))
                            Box(
                                Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(Color(0xFF25D366)),
                                contentAlignment = Alignment.Center
                            ) {
                                WalletAgentWhatsAppMark(Modifier.size(12.dp))
                            }
                        }
                    } else {
                        Text("—", fontSize = 13.sp, color = Color(0xFF374151))
                    }
                }
            }
        }
        if (loaded && sellers.isEmpty()) {
            item {
                Text("No sellers available", Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    textAlign = TextAlign.Center, fontSize = 13.sp, color = Color(0xFF9CA3AF))
            }
        }
    }
}

@Composable
private fun WalletAgentWhatsAppMark(modifier: Modifier = Modifier) {
    val handset = remember {
        PathParser().parsePathString("M17.5 14.33c-.31-.15-1.81-.89-2.09-.99-.28-.1-.48-.15-.68.15-.2.3-.79.99-.97 1.2-.18.2-.36.22-.67.07-.31-.15-1.29-.48-2.46-1.52-.91-.81-1.52-1.81-1.7-2.12-.18-.3-.02-.47.13-.62.14-.14.31-.36.46-.54.15-.18.2-.31.3-.52.1-.2.05-.38-.02-.52-.08-.15-.68-1.64-.93-2.25-.24-.6-.49-.52-.67-.53-.18-.01-.38-.01-.59-.01-.2 0-.54.08-.82.38-.28.3-1.06 1.04-1.06 2.53 0 1.49 1.09 2.93 1.24 3.13.15.2 2.14 3.26 5.17 4.57.72.31 1.28.5 1.72.64.72.23 1.38.2 1.9.12.58-.09 1.81-.74 2.06-1.46.25-.72.25-1.34.18-1.46-.07-.12-.27-.2-.58-.35z").toPath()
    }
    Canvas(modifier) {
        val bg = PathParser().parsePathString("M12.01 2C6.48 2 2 6.48 2 12c0 1.95.56 3.77 1.5 5.25L2 22l4.89-1.47c1.44.89 3.16 1.42 5.11 1.42 5.53 0 10.01-4.48 10.01-10s-4.48-10-10-10z").toPath()
        drawContext.transform.scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero)
        drawPath(bg, Color.White)
        drawPath(handset, Color(0xFF25D366))
        drawContext.transform.scale(24f / size.width, 24f / size.height, pivot = androidx.compose.ui.geometry.Offset.Zero)
    }
}

// ═══════════════════════════════════════════════════════
// SMALL COMPONENTS
// ═══════════════════════════════════════════════════════
@Composable
private fun PillTab(t: String, selected: Boolean, m: Modifier, onClick: () -> Unit) {
    Box(
        m.height(40.dp).clip(RoundedCornerShape(25.dp))
            .background(if (selected) Color.White else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827)) }
}

@Composable
private fun Pack(c: String, p: String, m: Modifier, onClick: () -> Unit) {
    val priceText = if (p.trimStart().startsWith("₹")) p else "₹$p"
    var coinFontSize by remember(c) { mutableStateOf(if (c.length >= 9) 19.sp else 20.sp) }
    var priceFontSize by remember(priceText) { mutableStateOf(17.sp) }

    Column(
        m.fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // 1st Line: Image + Value (Single line guaranteed on all Android screens)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AsyncImage(
                RAW_WALLET + "file_00000000e56882119c217d508b6733dc.png",
                null,
                Modifier.size(26.dp),
                contentScale = ContentScale.Fit
            )
            Text(
                text = c,
                fontSize = coinFontSize,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF111827),
                lineHeight = (coinFontSize.value + 2f).sp,
                maxLines = 1,
                softWrap = false,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && coinFontSize.value > 11f) {
                        coinFontSize = (coinFontSize.value - 0.5f).sp
                    }
                }
            )
        }

        // 2nd Line: Amount (Original centered position, slightly larger, single line guaranteed)
        Text(
            text = priceText,
            modifier = Modifier.padding(top = 4.dp),
            fontSize = priceFontSize,
            color = Color(0xFF4B5563),
            fontWeight = FontWeight.Medium,
            lineHeight = (priceFontSize.value + 2f).sp,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { result ->
                if (result.hasVisualOverflow && priceFontSize.value > 10f) {
                    priceFontSize = (priceFontSize.value - 0.5f).sp
                }
            }
        )
    }
}

@Composable
private fun DiamondInputBox(
    hint: String,
    value: String,
    m: Modifier,
    onChange: (String) -> Unit,
    icon: String,
    suffix: String? = null
) {
    Row(
        m.height(42.dp).clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF9FAFB).copy(alpha = 0.9f))
            .border(1.dp, Color(0xFFDBEAFE), RoundedCornerShape(12.dp))
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AsyncImage(RAW_WALLET + icon, null, Modifier.size(16.dp), contentScale = ContentScale.Fit)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(hint, fontSize = 12.sp, color = Color(0xFF9CA3AF), maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF374151)
                )
            )
        }
        if (suffix != null) {
            Text(suffix, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9CA3AF))
        }
    }
}

// ═══════════════════════════════════════════════════════
// SHEETS
// ═══════════════════════════════════════════════════════
@Composable
private fun PaymentSheet(
    price: Int,
    coins: Long,
    priceDisplay: String? = null,
    onClose: () -> Unit,
    onRecharge: () -> Unit
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(Color.White)) {

            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text("Payment Method", Modifier.align(Alignment.Center),
                    fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))

                Row(Modifier.align(Alignment.CenterEnd)
                    .clip(RoundedCornerShape(50.dp)).background(Color(0xFFF3F4F6))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("🇮🇳", fontSize = 12.sp)
                    Text("in", Modifier.padding(start = 5.dp),
                        fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF374151))
                }
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color(0xFFF8F9FA)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Coins", fontSize = 13.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.Medium)
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(RAW_WALLET + "file_00000000e56882119c217d508b6733dc.png",
                            null, Modifier.size(20.dp), contentScale = ContentScale.Fit)
                        Text(String.format(java.util.Locale.US, "%,d", coins), Modifier.padding(start = 6.dp),
                            fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Price", fontSize = 13.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.Medium)
                    Text(
                        priceDisplay ?: "₹${String.format(java.util.Locale.US, "%,d", price)}.00",
                        Modifier.padding(top = 4.dp),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                }
            }

            Text("Select payment method",
                Modifier.padding(start = 20.dp, top = 16.dp, bottom = 14.dp),
                fontSize = 13.sp, color = Color(0xFF6B7280), fontWeight = FontWeight.Medium)

            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("UPI", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F2937))

                AsyncImage(GPAY_LOGO, null, Modifier.padding(start = 10.dp).size(22.dp).clip(RoundedCornerShape(50)), contentScale = ContentScale.Crop)
                AsyncImage(PHONEPE_LOGO, null, Modifier.padding(start = 8.dp).size(22.dp).clip(RoundedCornerShape(50)), contentScale = ContentScale.Crop)
                AsyncImage(PAYTM_LOGO, null, Modifier.padding(start = 8.dp).size(22.dp).clip(RoundedCornerShape(50)), contentScale = ContentScale.Crop)

                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(RAW_WALLET + "file_00000000e56882119c217d508b6733dc.png",
                        null, Modifier.size(16.dp), contentScale = ContentScale.Fit)
                    Text(String.format(java.util.Locale.US, "%,d", coins), Modifier.padding(start = 4.dp),
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF111827))
                }
            }

            Box(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0044FF))
                    .clickable { onRecharge() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Recharge",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun PaySheet(
    onClose: () -> Unit,
    onSelect: (String) -> Unit
) {
    Box(Modifier.fillMaxSize().clickable { onClose() }, contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth()
                .clickable(enabled = false) {}
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(Color.White)
                .padding(bottom = 8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                Text("Choose payment method", Modifier.weight(2f),
                    textAlign = TextAlign.Center, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Text("×", Modifier.size(28.dp).clickable { onClose() },
                        fontSize = 24.sp, color = Color(0xFF111827), textAlign = TextAlign.Center)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect("Google Pay") }.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(GPAY_LOGO, null, Modifier.size(44.dp).clip(RoundedCornerShape(50)),
                        contentScale = ContentScale.Crop)
                    Text("Google Pay", Modifier.padding(start = 16.dp),
                        fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
                }
                HorizontalDivider(color = Color(0xFFF9FAFB))
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect("PhonePe") }.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(PHONEPE_LOGO, null, Modifier.size(44.dp).clip(RoundedCornerShape(50)),
                        contentScale = ContentScale.Crop)
                    Text("PhonePe", Modifier.padding(start = 16.dp),
                        fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
                }
                HorizontalDivider(color = Color(0xFFF9FAFB))
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect("Paytm") }.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(PAYTM_LOGO, null, Modifier.size(44.dp).clip(RoundedCornerShape(50)),
                        contentScale = ContentScale.Crop)
                    Text("Paytm", Modifier.padding(start = 16.dp),
                        fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
                }
                HorizontalDivider(color = Color(0xFFF9FAFB))
                Row(
                    Modifier.fillMaxWidth().clickable { onSelect("Other") }.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(Color(0xFFF3F4F6)),
                        contentAlignment = Alignment.Center) {
                        Text("...", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color(0xFF9CA3AF))
                    }
                    Text("Other", Modifier.padding(start = 16.dp),
                        fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
                }
            }
        }
    }
}

@Composable
private fun BackArrowWhite() {
    androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
        val c = Color.White
        val w = 2.4.dp.toPx()
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .82f, size.height * .5f),
            androidx.compose.ui.geometry.Offset(size.width * .18f, size.height * .5f), w)
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .18f, size.height * .5f),
            androidx.compose.ui.geometry.Offset(size.width * .46f, size.height * .22f), w)
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .18f, size.height * .5f),
            androidx.compose.ui.geometry.Offset(size.width * .46f, size.height * .78f), w)
    }
}
@Composable
private fun BackArrowBlack() {
    Canvas(Modifier.size(22.dp)) {
        val p = Path().apply {
            moveTo(size.width * .68f, size.height * .12f)
            lineTo(size.width * .30f, size.height * .50f)
            lineTo(size.width * .68f, size.height * .88f)
        }
        drawPath(p, Color(0xFF111827), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

@Composable
private fun HistoryIconWhite() {
    androidx.compose.foundation.Canvas(Modifier.size(23.dp)) {
        val c = Color.White
        val st = androidx.compose.ui.graphics.drawscope.Stroke(
            width = 2.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round
        )
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * .58f, size.height * .08f)
            lineTo(size.width * .27f, size.height * .08f)
            cubicTo(size.width * .18f, size.height * .08f, size.width * .14f, size.height * .13f,
                    size.width * .14f, size.height * .23f)
            lineTo(size.width * .14f, size.height * .87f)
            cubicTo(size.width * .14f, size.height * .96f, size.width * .19f, size.height * .99f,
                    size.width * .28f, size.height * .99f)
            lineTo(size.width * .79f, size.height * .99f)
            cubicTo(size.width * .88f, size.height * .99f, size.width * .92f, size.height * .94f,
                    size.width * .92f, size.height * .85f)
            lineTo(size.width * .92f, size.height * .34f)
            close()
        }
        drawPath(p, c, style = st)
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .58f, size.height * .08f),
            androidx.compose.ui.geometry.Offset(size.width * .58f, size.height * .34f), st.width)
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .58f, size.height * .34f),
            androidx.compose.ui.geometry.Offset(size.width * .92f, size.height * .34f), st.width)
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .36f, size.height * .51f),
            androidx.compose.ui.geometry.Offset(size.width * .70f, size.height * .51f), st.width)
        drawLine(c, androidx.compose.ui.geometry.Offset(size.width * .36f, size.height * .68f),
            androidx.compose.ui.geometry.Offset(size.width * .70f, size.height * .68f), st.width)
    }
}
