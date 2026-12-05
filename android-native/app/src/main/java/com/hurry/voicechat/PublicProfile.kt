package com.hurry.voicechat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter
import org.json.JSONObject
import kotlin.math.abs

@Composable
fun LucidePublicProfileIcon(
    warning: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = Color.Black
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        drawContext.transform.scale(sx, sy, Offset.Zero)
        val stroke = Stroke(
            width = 2f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
        if (warning) {
            val triangle = Path().apply {
                moveTo(10.29f, 3.86f)
                cubicTo(11.05f, 2.58f, 12.95f, 2.58f, 13.71f, 3.86f)
                lineTo(22.18f, 18f)
                cubicTo(22.94f, 19.28f, 21.99f, 21f, 20.53f, 21f)
                lineTo(3.47f, 21f)
                cubicTo(2.01f, 21f, 1.06f, 19.28f, 1.82f, 18f)
                close()
            }
            drawPath(triangle, tint, style = stroke)
            val mark = Path().apply {
                moveTo(12f, 9f)
                lineTo(12f, 13f)
            }
            drawPath(mark, tint, style = stroke)
            drawCircle(tint, radius = 0.8f, center = Offset(12f, 17f))
        } else {
            val pencil = Path().apply {
                moveTo(12f, 20f)
                lineTo(21f, 20f)
                moveTo(16.5f, 3.5f)
                cubicTo(17.33f, 2.67f, 18.67f, 2.67f, 19.5f, 3.5f)
                cubicTo(20.33f, 4.33f, 20.33f, 5.67f, 19.5f, 6.5f)
                lineTo(8f, 18f)
                lineTo(4f, 19f)
                lineTo(5f, 15f)
                close()
            }
            drawPath(pencil, tint, style = stroke)
        }
        drawContext.transform.scale(1f / sx, 1f / sy, Offset.Zero)
    }
}


private fun cropPublicProfileAvatar(
    context: Context,
    source: String,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    cropSize: Float
): String? {
    if (viewportWidth <= 0f || viewportHeight <= 0f || cropSize <= 0f) return null
    val sourceBitmap = runCatching {
        if (source.startsWith("data:image/", ignoreCase = true)) {
            val encoded = source.substringAfter(',', "")
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } else {
            context.contentResolver.openInputStream(Uri.parse(source))?.use { BitmapFactory.decodeStream(it) }
        }
    }.getOrNull() ?: return null
    return try {
        val baseScale = max(viewportWidth / sourceBitmap.width, viewportHeight / sourceBitmap.height)
        val drawScale = baseScale * scale.coerceAtLeast(1f)
        val imageLeft = (viewportWidth - sourceBitmap.width * drawScale) / 2f + offsetX
        val imageTop = (viewportHeight - sourceBitmap.height * drawScale) / 2f + offsetY
        val cropLeft = (viewportWidth - cropSize) / 2f
        val cropTop = (viewportHeight - cropSize) / 2f
        val left = ((cropLeft - imageLeft) / drawScale).roundToInt().coerceIn(0, sourceBitmap.width - 1)
        val top = ((cropTop - imageTop) / drawScale).roundToInt().coerceIn(0, sourceBitmap.height - 1)
        val right = ((cropLeft + cropSize - imageLeft) / drawScale).roundToInt().coerceIn(left + 1, sourceBitmap.width)
        val bottom = ((cropTop + cropSize - imageTop) / drawScale).roundToInt().coerceIn(top + 1, sourceBitmap.height)
        val cropped = Bitmap.createBitmap(sourceBitmap, left, top, right - left, bottom - top)
        try {
            ByteArrayOutputStream().use { output ->
                if (!cropped.compress(Bitmap.CompressFormat.JPEG, 92, output)) return null
                "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            }
        } finally {
            if (cropped !== sourceBitmap) cropped.recycle()
        }
    } catch (_: Throwable) {
        null
    } finally {
        sourceBitmap.recycle()
    }
}

private const val PUBLIC_PROFILE_FAMILY_IMAGE_URL = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_000000008c708246ba734e7cd0278c4f.png"

// --- DATA CLASSES ---

data class TargetUser(
    val id: String? = null,
    val uid: String? = null,
    val name: String? = null,
    val displayAccountNumber: String? = null,
    val accountId: String? = null,
    val photo: String? = null,
    val image: String? = null,
    val coverPhoto: String? = null,
    val gender: String? = null,
    val age: Int? = null,
    val followers: Int? = null,
    val bio: String? = null,
    val location: String? = null,
    val country: String? = null,
    val countryCode: String? = null,
    val flag: String? = null,
    val officialHeadTag: Boolean? = null,
    val officialTag: Boolean? = null,
    val adminTag: Boolean? = null,
    val serviceTag: Boolean? = null,
    val coinSellerTag: Boolean? = null,
    val vipTag: Boolean? = null,
    val premiumTag: Boolean? = null
)

// Dummy constants for Country and Accounts
val COUNTRIES = listOf(
    Pair("IN", "🇮🇳 India"), Pair("US", "🇺🇸 United States")
)
val SPECIAL_ACCOUNTS = mapOf("HUSxSvQnabgU029dWYt1TUV04hd2" to "100002")

// --- MAIN SCREEN ---

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PublicProfileScreen(
    onBack: () -> Unit,
    onJoinRoom: (String) -> Unit = {},
    onOpenFamily: (String) -> Unit = {},
    isOtherUser: Boolean = false,
    targetUser: TargetUser? = null
) {
    val context = LocalContext.current
    val authPrefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val currentUserId = authPrefs.getString("accountId", "").orEmpty().ifBlank { authPrefs.getString("uid", "").orEmpty() }
    // Own-profile entry points can omit TargetUser; resolve the signed-in identity
    // so profile, gift and level requests still have a stable MongoDB lookup key.
    val profileRequestTarget = targetUser ?: if (!isOtherUser) TargetUser(
        id = authPrefs.getString("id", "").orEmpty().ifBlank { authPrefs.getString("uid", "").orEmpty() },
        uid = authPrefs.getString("uid", "").orEmpty(),
        accountId = authPrefs.getString("accountId", "").orEmpty(),
        displayAccountNumber = authPrefs.getString("accountId", "").orEmpty()
    ) else null
    val familyPrefs = remember(context) { context.getSharedPreferences("hurry_user", Context.MODE_PRIVATE) }
    var hasOwnFamily by remember(familyPrefs, isOtherUser, targetUser?.uid, targetUser?.id, targetUser?.accountId) {
        mutableStateOf(false)
    }
    var ownFamilyName by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) {
        mutableStateOf(if (!isOtherUser) familyPrefs.getString("familyName", "").orEmpty() else "")
    }
    var ownFamilyImage by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) {
        mutableStateOf(if (!isOtherUser) familyPrefs.getString("familyImage", "").orEmpty() else "")
    }
    var ownFamilyRewardTagImage by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) {
        mutableStateOf("")
    }
    var ownFamilyRewardTagExpiresAt by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) {
        mutableStateOf(0L)
    }
    var ownFamilyCreatorId by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) {
        mutableStateOf(if (!isOtherUser) familyPrefs.getString("familyCreatorId", "").orEmpty().ifBlank { currentUserId } else "")
    }
    var ownFamilyCode by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) { mutableStateOf(if (!isOtherUser) familyPrefs.getString("familyCode", "").orEmpty().ifBlank { familyPrefs.getString("familyId", "").orEmpty() } else "") }
    LaunchedEffect(ownFamilyRewardTagExpiresAt) {
        val remaining = ownFamilyRewardTagExpiresAt - System.currentTimeMillis()
        if (ownFamilyRewardTagExpiresAt > 0L && remaining > 0L) {
            kotlinx.coroutines.delay(remaining)
            ownFamilyRewardTagImage = ""
        } else if (ownFamilyRewardTagExpiresAt > 0L) {
            ownFamilyRewardTagImage = ""
        }
    }
    val hasFamilyMembership = hasOwnFamily
    var ownFamilyMemberCount by remember { mutableIntStateOf(0) }
    val coroutineScope = rememberCoroutineScope()
    val targetPresenceId = profileRequestTarget?.accountId?.takeIf { it.isNotBlank() }
        ?: profileRequestTarget?.displayAccountNumber?.takeIf { it.isNotBlank() }
        ?: profileRequestTarget?.uid?.takeIf { it.isNotBlank() }
        ?: profileRequestTarget?.id.orEmpty()
    val targetPresenceIds = remember(profileRequestTarget) {
        setOf(profileRequestTarget?.accountId.orEmpty(), profileRequestTarget?.displayAccountNumber.orEmpty(),
            profileRequestTarget?.id.orEmpty(), profileRequestTarget?.uid.orEmpty())
            .filter { it.isNotBlank() && it != "—" }.toSet()
    }
    var liveRoomId by remember(targetPresenceId) { mutableStateOf("") }
    var profileRefreshTick by remember(targetPresenceIds) { mutableIntStateOf(0) }
    DisposableEffect(targetPresenceId) {
        if (targetPresenceId.isBlank()) return@DisposableEffect onDispose { }
        val presenceSocket = IO.socket(SocketIOConfig.BASE_URL, IO.Options().apply {
            transports = arrayOf("websocket")
            reconnection = true
            reconnectionAttempts = Int.MAX_VALUE
        })
        val mainHandler = Handler(Looper.getMainLooper())
        val statusListener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val id = payload.optString("accountId", payload.optString("userId"))
            val loginId = payload.optString("userId")
            if (id in targetPresenceIds || loginId in targetPresenceIds) {
                mainHandler.post {
                    liveRoomId = if (payload.optBoolean("inRoom", false)) payload.optString("roomId") else ""
                }
            }
        }
        val frameListener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val changedUserId = payload.optString("userId").trim()
            if (changedUserId.isNotBlank() && changedUserId in targetPresenceIds) {
                mainHandler.post {
                    targetPresenceIds.forEach { id ->
                        nativeAvatarFrameRefreshVersions[id] = (nativeAvatarFrameRefreshVersions[id] ?: 0L) + 1L
                    }
                }
            }
        }
        val followListener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val changedTarget = payload.optString("targetUid").trim()
            if (changedTarget.isNotBlank() && changedTarget in targetPresenceIds) {
                mainHandler.post { profileRefreshTick++ }
            }
        }
        val giftsListener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val recipientIds = payload.optJSONArray("recipientAliases")
            val matches = targetPresenceIds.contains(payload.optString("recipientId")) ||
                (0 until (recipientIds?.length() ?: 0)).any { targetPresenceIds.contains(recipientIds?.optString(it).orEmpty()) }
            if (matches) mainHandler.post { profileRefreshTick++ }
        }
        presenceSocket.on("user_room_status", statusListener)
        presenceSocket.on("user_room_status_updated", statusListener)
        presenceSocket.on("avatar_frame_updated", frameListener)
        presenceSocket.on("profile_gifts_updated", giftsListener)
        presenceSocket.on("follow_updated", followListener)
        presenceSocket.on("profile_follow_updated", followListener)
        presenceSocket.on(Socket.EVENT_CONNECT) {
            presenceSocket.emit("user_room_status_request", JSONObject().put("userId", targetPresenceId).put("accountId", targetPresenceId))
            presenceSocket.emit("watch_avatar_frame", JSONObject().put("userId", targetPresenceId))
        }
        presenceSocket.connect()
        onDispose {
            presenceSocket.off("user_room_status", statusListener)
            presenceSocket.off("user_room_status_updated", statusListener)
            presenceSocket.off("avatar_frame_updated", frameListener)
            presenceSocket.off("profile_gifts_updated", giftsListener)
            presenceSocket.off("follow_updated", followListener)
            presenceSocket.off("profile_follow_updated", followListener)
            presenceSocket.disconnect()
            presenceSocket.close()
        }
    }
    val profileCacheKeys = listOf(profileRequestTarget?.uid, profileRequestTarget?.id, profileRequestTarget?.accountId, profileRequestTarget?.displayAccountNumber).filter { !it.isNullOrBlank() }.map { it!! }.distinct()
    val profileCacheKey = profileCacheKeys.firstOrNull().orEmpty()
    // Public profile data is server-authoritative; never hydrate it from a device cache.
    var cachedProfile by remember(profileCacheKeys) { mutableStateOf<JSONObject?>(null) }

    LaunchedEffect(profileCacheKeys) {
        while (true) {
            kotlinx.coroutines.delay(15_000)
            profileRefreshTick++
        }
    }

    val profileAsset: (String) -> String = { rawPath ->
        val path = rawPath.trim()
        val currentApi = SocketIOConfig.BASE_URL
        when {
            path.isBlank() || path == "null" || path == "undefined" -> ""
            path.startsWith("data:", true) || path.startsWith("content:", true) || path.startsWith("file:", true) -> path
            path.startsWith("http://", true) || path.startsWith("https://", true) -> {
                // Old profile records can still contain a retired Render hostname.
                path.replace(
                    Regex("^https?://zyora-server(?:-[a-z0-9]+)?\\.onrender\\.com", RegexOption.IGNORE_CASE),
                    currentApi
                )
            }
            path.startsWith("/api/", true) -> "$currentApi$path"
            path.startsWith("api/", true) || path.startsWith("uploads/", true) ||
                path.startsWith("storage/", true) || path.startsWith("user-dp/", true) ||
                path.startsWith("room-dp/", true) -> "$currentApi/$path"
            path.startsWith("/") && !path.startsWith("/public/", true) &&
                (path.contains("profile-image", true) || path.contains("rooms/image", true) ||
                    path.startsWith("/uploads/", true) || path.startsWith("/storage/", true) ||
                    path.startsWith("/user-dp/", true) || path.startsWith("/room-dp/", true)) -> "$currentApi$path"
            else -> {
                val cleanPath = path.trimStart('/').removePrefix("public/")
                "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/$cleanPath"
            }
        }
    }

    val listState = rememberLazyListState()
    val isScrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 50 } }
    
    val topBarAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(300)
    )
    
    // Smooth transition from White (0) to Black (1)
    val iconTint = androidx.compose.ui.graphics.lerp(Color.White, Color.Black, topBarAlpha)

    var coverPhotos by remember(profileCacheKey, cachedProfile, targetUser?.coverPhoto) {
        mutableStateOf(ProfilePersistence.stringList(cachedProfile?.optString("coverPhotos", "")).ifEmpty { cachedProfile?.optString("coverPhoto")?.takeIf { it.isNotBlank() && it != "null" }?.let { listOf(it) } ?: targetUser?.coverPhoto?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList() }.map { profileAsset(it) })
    }
    var albumImages by remember(profileCacheKey, cachedProfile) { mutableStateOf(ProfilePersistence.stringList(cachedProfile?.optString("albumImages", ""))) }
    val usableProfileImage: (String?) -> String? = { raw ->
        raw?.trim()?.takeIf { value ->
            value.isNotBlank() && value != "null" && value != "undefined" &&
                !value.equals("/default-avatar.png", true) &&
                !value.equals("default-avatar.png", true) &&
                !value.endsWith("/default-avatar.png", true)
        }
    }
    var selectedAvatarUri by remember(profileCacheKey, cachedProfile) {
        mutableStateOf<String?>(
            sequenceOf("image", "dp", "photo", "photoURL", "photoUrl", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture")
                .mapNotNull { key -> usableProfileImage(cachedProfile?.optString(key, "")) }
                .firstOrNull()
                ?: sequenceOf(targetUser?.image, targetUser?.photo).mapNotNull(usableProfileImage).firstOrNull()
        )
    }
    var receivedGifts by remember { mutableStateOf(listOf<Pair<String, Int>>()) } 

    var showEditSheet by remember { mutableStateOf(false) }
    var showBackgroundLevelHint by remember { mutableStateOf(false) }
    LaunchedEffect(showBackgroundLevelHint) {
        if (showBackgroundLevelHint) {
            kotlinx.coroutines.delay(1800)
            showBackgroundLevelHint = false
        }
    }
    var showNameScreen by remember { mutableStateOf(false) }
    var showAgeScreen by remember { mutableStateOf(false) }
    var showBioScreen by remember { mutableStateOf(false) }
    var showActionSheet by remember { mutableStateOf(false) }
    var showUserReport by remember { mutableStateOf(false) }
    var isUserBlocked by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) { mutableStateOf(false) }
    var blockedByPeer by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) { mutableStateOf(false) }
    LaunchedEffect(currentUserId, targetUser?.accountId, targetUser?.uid, targetUser?.id) {
        val targetId = targetUser?.accountId?.takeIf { it.isNotBlank() } ?: targetUser?.uid?.takeIf { it.isNotBlank() } ?: targetUser?.id.orEmpty()
        if (currentUserId.isNotBlank() && targetId.isNotBlank()) {
            val state = withContext(Dispatchers.IO) { fetchZyoraUserBlockState(currentUserId, targetId) }
            isUserBlocked = state.first
            blockedByPeer = state.second
        }
    }
    var showChat by remember { mutableStateOf(false) }

    var fullImageIndex by remember { mutableStateOf<Int?>(null) }
    var isFollowing by remember { mutableStateOf(false) }
    var followersCount by remember(targetUser?.uid, targetUser?.id, targetUser?.accountId) { mutableIntStateOf(targetUser?.followers?.takeIf { it > 0 } ?: -1) }
    var followBusy by remember { mutableStateOf(false) }
    
    var uriToCrop by remember { mutableStateOf<String?>(null) }
    var avatarSaving by remember { mutableStateOf(false) }
    var cropViewportWidthPx by remember { mutableFloatStateOf(0f) }
    var cropViewportHeightPx by remember { mutableFloatStateOf(0f) }

    var userName by remember(profileCacheKey, cachedProfile) { mutableStateOf(cachedProfile?.optString("name")?.takeIf { it.isNotBlank() && it != "null" } ?: targetUser?.name?.takeIf { it.isNotBlank() } ?: "User") }
    var userBio by remember(profileCacheKey, cachedProfile, targetUser?.bio) { mutableStateOf(cachedProfile?.optString("bio")?.takeIf { it != "null" } ?: targetUser?.bio ?: "") }
    var userAge by remember(profileCacheKey, cachedProfile, targetUser?.age) { mutableIntStateOf(cachedProfile?.let { profile -> if (profile.has("age")) profile.optInt("age", targetUser?.age ?: 0) else targetUser?.age ?: 0 } ?: targetUser?.age ?: 0) }
    
    var userGender by remember(profileCacheKey, cachedProfile, targetUser?.gender) { mutableStateOf(cachedProfile?.optString("gender")?.takeIf { it.isNotBlank() && it != "null" } ?: targetUser?.gender?.takeIf { it.isNotBlank() } ?: "Male") }
    
    var liveProfileTags by remember(profileCacheKey, cachedProfile) { mutableStateOf(cachedProfile) }
    val publicLevel = zyoraPublicLevel(liveProfileTags)
    val originalAccNum = targetUser?.displayAccountNumber?.takeIf { it.isNotBlank() } ?: targetUser?.accountId?.takeIf { it.isNotBlank() } ?: "—"
    val activeSpecialId = liveProfileTags?.optString("vipId", "").orEmpty().takeIf { it.matches(Regex("\\d{1,20}")) && liveProfileTags?.optLong("vipIdExpiresAt", 0L)?.let { expiry -> expiry == 0L || expiry > System.currentTimeMillis() } == true }
    val displayAccNum = activeSpecialId ?: originalAccNum
    val hasSpecialIdBadge = activeSpecialId != null && liveProfileTags?.optBoolean("vipIdBadge", false) == true
    val profileIdentityIds = setOf(displayAccNum, originalAccNum, targetUser?.id.orEmpty(), targetUser?.uid.orEmpty(), targetUser?.accountId.orEmpty()).map { it.trim() }.filter { it.isNotBlank() }.toSet()
    val isCoreOfficial = profileIdentityIds.any { it == "100002" || it == "100003" }
    val isRedOfficial = profileIdentityIds.contains("500001")
    val is500002Official = profileIdentityIds.any { it in setOf("500002", "500003", "500004", "500005") }
    val isProfileTagActive: (String, Boolean?) -> Boolean = { key, targetValue ->
        val hasExpiry = liveProfileTags?.has(key + "ExpiresAt") == true
        val expiry = liveProfileTags?.optLong(key + "ExpiresAt", 0L) ?: 0L
        val withinDuration = !hasExpiry || expiry == 0L || expiry > System.currentTimeMillis()
        (targetValue == true && withinDuration) || (liveProfileTags?.optBoolean(key, false) == true && withinDuration)
    }
    val showOfficialHead = !is500002Official && (isCoreOfficial || isProfileTagActive("officialHeadTag", targetUser?.officialHeadTag))
    val showOfficial = isCoreOfficial || isRedOfficial || is500002Official || isProfileTagActive("officialTag", targetUser?.officialTag)
    val showAdmin = !is500002Official && (isCoreOfficial || isProfileTagActive("adminTag", targetUser?.adminTag))
    val showService = !is500002Official && (isCoreOfficial || isProfileTagActive("serviceTag", targetUser?.serviceTag) || liveProfileTags?.optBoolean("csTag", false) == true)
    val showHost = !is500002Official && (isCoreOfficial || isProfileTagActive("hostTag", null) || liveProfileTags?.optBoolean("isHost", false) == true)
    val showCoinSeller = isCoreOfficial || isProfileTagActive("coinSellerTag", targetUser?.coinSellerTag) || liveProfileTags?.optBoolean("coinSeller", false) == true || liveProfileTags?.optBoolean("sellerTag", false) == true
    
    val defaultAvatar = ZYORA_DEFAULT_AVATAR_URL
    val userPhotoRaw = selectedAvatarUri ?: defaultAvatar
    val userPhoto = profileAsset(userPhotoRaw)

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { picked -> 
            val saved = ProfilePersistence.imageDataUri(context, picked) ?: picked.toString()
            uriToCrop = saved 
        }
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { picked ->
            val saved = ProfilePersistence.imageDataUri(context, picked) ?: picked.toString()
            coroutineScope.launch {
                val uploaded = if (saved.startsWith("data:image/")) {
                    withContext(Dispatchers.IO) {
                        ProfilePersistence.uploadImageToMongoDB(saved, currentUserId, "user-covers", "${currentUserId}-cover")
                    }
                } else saved
                if (!uploaded.isNullOrBlank()) {
                    coverPhotos = (coverPhotos + profileAsset(uploaded)).take(4)
                    val fields = mapOf(
                        "coverPhotos" to org.json.JSONArray(coverPhotos).toString(),
                        "coverPhoto" to (coverPhotos.firstOrNull() ?: "")
                    )
                    ProfilePersistence.save(profileRequestTarget, fields)
                }
            }
        }
    }

    val albumPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { picked -> if (albumImages.size < 4) { val saved = ProfilePersistence.imageDataUri(context, picked) ?: picked.toString(); albumImages = albumImages + saved; if (!isOtherUser) coroutineScope.launch { val fields = mapOf("albumImages" to org.json.JSONArray(albumImages).toString()); ProfilePersistence.save(profileRequestTarget, fields); } } }
    }
    
    val followers = followersCount
    var location by remember(profileCacheKey, cachedProfile, targetUser?.country, targetUser?.location) {
        mutableStateOf(sequenceOf(cachedProfile?.optString("countryName", ""), cachedProfile?.optString("country", ""), cachedProfile?.optString("countryCode", ""), cachedProfile?.optString("country_code", ""), targetUser?.country, targetUser?.countryCode, targetUser?.location).map { it?.trim().orEmpty() }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty())
    }

    val followPrefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val myFollowIdentity = followPrefs.getString("accountId", "").orEmpty().ifBlank { followPrefs.getString("uid", "").orEmpty() }
    val targetFollowIdentity = targetUser?.accountId?.takeIf { it.isNotBlank() } ?: targetUser?.uid?.takeIf { it.isNotBlank() } ?: targetUser?.id.orEmpty()
    LaunchedEffect(myFollowIdentity, targetFollowIdentity, profileRefreshTick) {
        if (myFollowIdentity.isNotBlank() && targetFollowIdentity.isNotBlank()) {
            val isOwnProfile = myFollowIdentity == targetFollowIdentity
            SocialFollowApi.snapshot(context, myFollowIdentity, targetFollowIdentity)?.let {
                isFollowing = if (isOwnProfile) false else it.isFollowing
                followersCount = it.followers
            }
        }
    }

    LaunchedEffect(profileRequestTarget?.uid, profileRequestTarget?.id, profileRequestTarget?.accountId, profileCacheKey, profileRefreshTick) {
        // Always fetch the latest public profile from the main server on open and every 15 seconds.
        val remote = ProfilePersistence.load(profileRequestTarget)
        // Level progress is stored/read through the dedicated MongoDB level endpoint.
        // /api/users may omit these fields, so relying on that response alone silently
        // forces every public profile to display Lv.1.
        val levelSnapshot = runCatching { ProfilePersistence.loadLevelProfile(profileRequestTarget) }.getOrNull()
        // Resolve the signed-in member once and keep this authoritative Family snapshot
        // through the remainder of the profile merge; later legacy checks must not clear it.
        val ownFamilySnapshot = if (!isOtherUser) runCatching { FamilyProfileApi.mine() }.getOrNull() else null
        // Restore membership from MongoDB even if the public profile family fields were deleted.
        ownFamilySnapshot?.let { myFamily ->
            if (myFamily.id.isNotBlank()) {
                ownFamilyCode = myFamily.id; ownFamilyName = myFamily.name; ownFamilyImage = myFamily.image
                ownFamilyCreatorId = myFamily.ownerAccountId.ifBlank { currentUserId }
                ownFamilyMemberCount = myFamily.members.size; hasOwnFamily = true
                familyPrefs.edit().putBoolean("familyCreated", true).putString("familyCode", myFamily.id)
                    .putString("familyId", myFamily.id).putString("familyName", myFamily.name)
                    .putString("familyImage", myFamily.image).putString("familyCreatorId", myFamily.ownerAccountId)
                    .putString("familyAnnouncement", myFamily.announcement).apply()
            }
        }
        // Republish families created by older app builds only during a real
        // server refresh, never on every cache-first profile open.
        if (remote != null && !isOtherUser && familyPrefs.getBoolean("familyCreated", false) && remote.optBoolean("familyCreated", false) != true) {
            val localFamilyImage = familyPrefs.getString("familyImage", "").orEmpty()
            val familyPhoto = if (localFamilyImage.startsWith("content://")) {
                withContext(Dispatchers.IO) {
                    val imageData = ProfilePersistence.imageDataUri(context, android.net.Uri.parse(localFamilyImage))
                    imageData?.let { ProfilePersistence.uploadImageToMongoDB(it, currentUserId, "family-dp", "$currentUserId-family") }.orEmpty()
                }
            } else localFamilyImage
            val familyUid = authPrefs.getString("uid", "").orEmpty().ifBlank { currentUserId }
            val familyId = authPrefs.getString("id", "").orEmpty().ifBlank { familyUid }
            if (familyUid.isNotBlank()) {
                val familyPublished = ProfilePersistence.save(
                    TargetUser(id = familyId, uid = familyUid, accountId = currentUserId, displayAccountNumber = currentUserId),
                    mapOf(
                        "familyCreated" to "true",
                        "familyName" to familyPrefs.getString("familyName", "").orEmpty(),
                        "familyImage" to familyPhoto,
                        "familyCreatorId" to currentUserId,
                        "familyCode" to familyPrefs.getString("familyCode", "").orEmpty().ifBlank { familyPrefs.getString("familyId", "").orEmpty() },
                        "familyAnnouncement" to familyPrefs.getString("familyAnnouncement", "").orEmpty()
                    )
                )
                if (familyPublished && familyPhoto.isNotBlank() && familyPhoto != localFamilyImage) {
                    familyPrefs.edit().putString("familyImage", familyPhoto).apply()
                }
            }
        }
        if (remote == null) {
            // Keep the independently loaded MongoDB level snapshot visible even if
            // the broader public-profile lookup is temporarily unavailable.
            if (levelSnapshot != null) liveProfileTags = levelSnapshot
            val localFamilyCode = familyPrefs.getString("familyCode", "").orEmpty().ifBlank { familyPrefs.getString("familyId", "").orEmpty() }
            if (!isOtherUser && (localFamilyCode.isNotBlank() || familyPrefs.getBoolean("familyCreated", false))) {
                ownFamilyCode = localFamilyCode
                ownFamilyName = familyPrefs.getString("familyName", "").orEmpty()
                ownFamilyImage = familyPrefs.getString("familyImage", "").orEmpty()
                ownFamilyCreatorId = familyPrefs.getString("familyCreatorId", "").orEmpty().ifBlank { currentUserId }
                hasOwnFamily = false
                if (localFamilyCode.isNotBlank()) runCatching {
                    val family = FamilyProfileApi.load(localFamilyCode)
                    ownFamilyName = family.name
                    ownFamilyImage = family.image
                    ownFamilyCreatorId = family.ownerAccountId.ifBlank { ownFamilyCreatorId }
                    ownFamilyMemberCount = family.members.size
                    hasOwnFamily = family.members.isNotEmpty()
                }
                if (!hasOwnFamily) {
                    runCatching { FamilyProfileApi.mine() }.getOrNull()?.let { myFamily ->
                        if (myFamily.id.isNotBlank()) {
                            ownFamilyCode = myFamily.id
                            ownFamilyName = myFamily.name
                            ownFamilyImage = myFamily.image
                            ownFamilyCreatorId = myFamily.ownerAccountId.ifBlank { ownFamilyCreatorId }
                            ownFamilyMemberCount = myFamily.members.size
                            hasOwnFamily = true
                            familyPrefs.edit()
                                .putBoolean("familyCreated", true)
                                .putString("familyCode", myFamily.id)
                                .putString("familyId", myFamily.id)
                                .putString("familyName", myFamily.name)
                                .putString("familyImage", myFamily.image)
                                .putString("familyCreatorId", myFamily.ownerAccountId)
                                .putString("familyAnnouncement", myFamily.announcement)
                                .apply()
                        }
                    }
                }
            }
            return@LaunchedEffect
        }

        // Start from the complete MongoDB profile snapshot. Building an empty object here
        // silently discarded fields outside the small allowlist below (including newer
        // profile metadata), causing public profiles to show partial/stale data.
        val merged = org.json.JSONObject(remote.toString())
        // The dedicated level endpoint is the authoritative source for EXP and
        // level aliases. Prefer it over a partial /api/users profile document.
        levelSnapshot?.let { snapshot ->
            listOf("levelExp", "exp", "level", "userLevel", "lv").forEach { key ->
                if (snapshot.has(key) && !snapshot.isNull(key)) {
                    merged.put(key, snapshot.opt(key))
                }
            }
        }
        val rewardTagExpiry = merged.optLong("familyRewardTagExpiresAt", 0L)
        val rewardTagRank = merged.optInt("familyRewardTagRank", 0)
        ownFamilyRewardTagExpiresAt = rewardTagExpiry
        val rewardTagFile = merged.optString("familyRewardTagImage", "").trim()
        // Only TOP 1-3 Family reward tags replace the public-profile Family card background.
        ownFamilyRewardTagImage = if (rewardTagRank in 1..3 && rewardTagExpiry > System.currentTimeMillis() && rewardTagFile.isNotBlank()) {
            if (rewardTagFile.startsWith("http", true)) rewardTagFile
            else "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/" + rewardTagFile
        } else ""
        
        remote?.let { latest ->
            val remoteName = sequenceOf("name", "displayName", "userName", "nickname").map { latest.optString(it, "").trim() }.firstOrNull { it.isNotBlank() && it != "null" && !it.equals("User", ignoreCase = true) }
            val remoteAvatar = sequenceOf("image", "dp", "photo", "photoURL", "photoUrl", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture").map { latest.optString(it, "").trim() }.firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }
            if (!remoteName.isNullOrBlank() && (merged.optString("name").isBlank() || merged.optString("name") == "null" || merged.optString("name").equals("User", ignoreCase = true))) {
                merged.put("name", remoteName)
                merged.put("displayName", remoteName)
                merged.put("userName", remoteName)
            }
            if (!remoteAvatar.isNullOrBlank() && (merged.optString("image").isBlank() || merged.optString("image") == "null" || merged.optString("image") == "undefined")) {
                merged.put("image", remoteAvatar)
                merged.put("photo", remoteAvatar)
            }
            val keysToSync = listOf("coverPhotos", "coverPhoto", "albumImages", "bio", "age", "gender", "country", "countryName", "countryCode", "country_code", "nationality", "location", "officialHeadTag", "officialTag", "adminTag", "serviceTag", "csTag", "hostTag", "isHost", "coinSellerTag", "coinSeller", "sellerTag", "vipId", "vipIdDays", "vipIdAssignedAt", "vipIdExpiresAt", "vipIdBadge", "vipIdBadgeType", "ownerImageTag", "ownerImageTagExpiresAt", "familyRewardTagImage", "familyRewardTagExpiresAt", "familyRewardTagRank", "familyRewardTagWeekStart", "familyCreated", "familyName", "familyImage", "familyCreatorId", "familyCode", "familyId", "familyAnnouncement", "levelExp", "exp")
            keysToSync.forEach { key ->
                // The dedicated level endpoint wins over potentially stale aliases
                // in the generic /api/users snapshot.
                if ((key == "levelExp" || key == "exp") && levelSnapshot?.has(key) == true && !levelSnapshot.isNull(key)) {
                    // Keep the authoritative value already merged above.
                } else if (key == "levelExp" || key == "exp") {
                    if (latest.has(key) && !latest.isNull(key)) merged.put(key, latest.opt(key))
                } else if (latest.has(key) && !merged.has(key)) {
                    val value = latest.optString(key, "")
                    if (value.isNotBlank() && value != "null" && value != "[]") {
                        merged.put(key, value)
                    }
                }
            }

            // receivedGifts is an array, not a scalar profile string.
            // Preserve the server's array (including an empty array) so stale
            // cached gifts cannot reappear after a user has no received gifts.
            if (latest.has("receivedGifts")) {
                // MongoDB is authoritative, including an empty array. Never keep stale device gifts.
                val serverGifts = latest.opt("receivedGifts")
                val normalizedGifts = when (serverGifts) {
                    is org.json.JSONArray -> serverGifts
                    is String -> runCatching { org.json.JSONArray(serverGifts) }.getOrElse { org.json.JSONArray() }
                    else -> org.json.JSONArray()
                }
                merged.put("receivedGifts", normalizedGifts)
            }
        }

        // Reward tag fields come from the remote user profile, not just this device's cache.
        val syncedRewardTagExpiry = merged.optLong("familyRewardTagExpiresAt", 0L)
        val syncedRewardTagRank = merged.optInt("familyRewardTagRank", 0)
        val syncedRewardTagFile = merged.optString("familyRewardTagImage", "").trim()
        ownFamilyRewardTagExpiresAt = syncedRewardTagExpiry
        // Keep the existing Family card layout; show the awarded tag image only for TOP 1-3 and only until expiry.
        ownFamilyRewardTagImage = if (syncedRewardTagRank in 1..3 && syncedRewardTagExpiry > System.currentTimeMillis() && syncedRewardTagFile.isNotBlank()) {
            profileAsset(syncedRewardTagFile)
        } else ""

        liveProfileTags = merged
        val remoteFamilyCode = merged.optString("familyCode").takeIf { it.isNotBlank() && it != "null" }
            ?: merged.optString("familyId").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val localFamilyCode = if (isOtherUser) "" else familyPrefs.getString("familyCode", "").orEmpty().ifBlank { familyPrefs.getString("familyId", "").orEmpty() }
        // Never borrow the signed-in user's family ID while viewing someone else's profile.
        ownFamilyCode = if (isOtherUser) remoteFamilyCode else remoteFamilyCode.ifBlank { localFamilyCode }
        if (isOtherUser) {
            hasOwnFamily = false
            ownFamilyName = merged.optString("familyName", "")
            ownFamilyImage = merged.optString("familyImage", "")
            ownFamilyCreatorId = merged.optString("familyCreatorId", targetUser?.accountId ?: targetUser?.id.orEmpty())
        } else {
            // Never show a Family card/tag from stale local profile flags alone.
            // The Family API response is the source of truth.
            hasOwnFamily = false
            ownFamilyName = merged.optString("familyName").takeIf { it.isNotBlank() && it != "null" }
                ?: familyPrefs.getString("familyName", "").orEmpty()
            ownFamilyImage = merged.optString("familyImage").takeIf { it.isNotBlank() && it != "null" }
                ?: familyPrefs.getString("familyImage", "").orEmpty()
            ownFamilyCreatorId = merged.optString("familyCreatorId").takeIf { it.isNotBlank() && it != "null" }
                ?: familyPrefs.getString("familyCreatorId", "").orEmpty().ifBlank { currentUserId }
        }
        // A failed/missing Family lookup must keep both the card and image tag hidden.
        hasOwnFamily = false
        if (ownFamilyCode.isNotBlank()) runCatching {
            val joinedFamily = FamilyProfileApi.load(ownFamilyCode)
            val targetIds = if (isOtherUser) {
                setOf(targetUser?.uid.orEmpty(), targetUser?.accountId.orEmpty(), targetUser?.id.orEmpty(), targetUser?.displayAccountNumber.orEmpty())
                    .filter { it.isNotBlank() && it != "null" }.toSet()
            } else {
                setOf(authPrefs.getString("uid", "").orEmpty(), currentUserId, authPrefs.getString("id", "").orEmpty())
                    .filter { it.isNotBlank() && it != "null" }.toSet()
            }
            val isFamilyMember = joinedFamily.members.any { member ->
                member.uid in targetIds || member.accountId in targetIds
            } || (joinedFamily.ownerUid in targetIds || joinedFamily.ownerAccountId in targetIds)
            ownFamilyMemberCount = joinedFamily.members.size
            hasOwnFamily = isFamilyMember
            if (isFamilyMember) {
                ownFamilyName = joinedFamily.name
                ownFamilyImage = joinedFamily.image
                ownFamilyCreatorId = joinedFamily.ownerAccountId.ifBlank { ownFamilyCreatorId }
            } else {
                ownFamilyCode = ""
                ownFamilyName = ""
                ownFamilyImage = ""
                ownFamilyMemberCount = 0
            }
        }.onFailure {
            hasOwnFamily = false
            if (isOtherUser) {
                ownFamilyCode = ""
                ownFamilyName = ""
                ownFamilyImage = ""
                ownFamilyMemberCount = 0
            }
        }
        // The authenticated /mine endpoint resolves membership by Firebase UID and
        // account aliases, so a missing/stale profile familyCode cannot hide an
        // already-created Family on the signed-in user's own profile.
        if (!isOtherUser && !hasOwnFamily) {
            ownFamilySnapshot?.let { myFamily ->
                if (myFamily.id.isNotBlank()) {
                    ownFamilyCode = myFamily.id
                    ownFamilyName = myFamily.name
                    ownFamilyImage = myFamily.image
                    ownFamilyCreatorId = myFamily.ownerAccountId.ifBlank { ownFamilyCreatorId }
                    ownFamilyMemberCount = myFamily.members.size
                    hasOwnFamily = true
                    familyPrefs.edit()
                        .putBoolean("familyCreated", true)
                        .putString("familyCode", myFamily.id)
                        .putString("familyId", myFamily.id)
                        .putString("familyName", myFamily.name)
                        .putString("familyImage", myFamily.image)
                        .putString("familyCreatorId", myFamily.ownerAccountId)
                        .putString("familyAnnouncement", myFamily.announcement)
                        .apply()
                }
            }
        }
        merged.optString("name").takeIf { it.isNotBlank() && it != "null" }?.let { userName = it }
        
        val savedAvatar = sequenceOf("image", "dp", "photo", "photoURL", "photoUrl", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture")
            .mapNotNull { key -> usableProfileImage(merged.optString(key, "")) }
            .firstOrNull()
        if (!savedAvatar.isNullOrBlank() && savedAvatar != selectedAvatarUri) selectedAvatarUri = savedAvatar

        merged.optString("bio").let { userBio = if (it != "null") it else "" }
        if (merged.has("age")) userAge = merged.optInt("age", userAge)
        merged.optString("gender").takeIf { it.isNotBlank() && it != "null" }?.let { userGender = it }
        sequenceOf("country", "countryName", "countryCode", "country_code", "nationality", "location").map { merged.optString(it, "").trim() }.firstOrNull { it.isNotBlank() && it != "null" }?.let { location = it }
        
        val albums = ProfilePersistence.stringList(merged.optString("albumImages", ""))
        albumImages = albums

        receivedGifts = runCatching {
            val giftArray = merged.optJSONArray("receivedGifts")
                ?: org.json.JSONArray(merged.optString("receivedGifts", "[]"))
            val grouped = linkedMapOf<String, Pair<String, Int>>()
            for (index in 0 until giftArray.length()) {
                val gift = giftArray.optJSONObject(index) ?: continue
                // API versions and older gift receipts used different field names.
                // Normalize them here so valid received gifts are never silently dropped.
                val image = sequenceOf("image", "giftImage", "giftImageUrl", "giftUrl", "imageUrl")
                    .map { gift.optString(it, "").trim() }
                    .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }
                    .orEmpty()
                val count = sequenceOf("count", "multiplier", "giftCount", "quantity")
                    .map { key -> gift.optInt(key, 0) }
                    .firstOrNull { it > 0 }
                    ?: gift.optJSONArray("transferIds")?.length()?.takeIf { it > 0 }
                    ?: 1
                if (image.isBlank() || count <= 0) continue
                // Merge the same gift asset even if records use different hosts or public/ paths.
                val key = runCatching {
                    val path = URL(image).path
                    path.substringAfterLast("/public/", path).trimStart('/').removePrefix("public/").lowercase()
                }.getOrElse {
                    image.substringAfterLast("/public/", image).trimStart('/').removePrefix("public/").lowercase()
                }
                if (key.isBlank()) continue
                val previous = grouped[key]
                grouped[key] = (previous?.first ?: image) to ((previous?.second ?: 0) + count)
            }
            grouped.values.toList()
        }.getOrDefault(emptyList())

        val covers = ProfilePersistence.stringList(merged.optString("coverPhotos", ""))
        if (covers.isNotEmpty()) {
            coverPhotos = covers.map { profileAsset(it) }
        } else {
            val singleCover = merged.optString("coverPhoto")
            if (singleCover.isNotBlank() && singleCover != "null") {
                coverPhotos = listOf(profileAsset(singleCover))
            } else {
                coverPhotos = emptyList() 
            }
        }
    }

    val avatarLetter = userName.take(1).uppercase()
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // Keep the final gift row and its × count clear of the fixed Follow/Chat bar.
            contentPadding = PaddingValues(bottom = if (isOtherUser) 160.dp else 40.dp)
        ) {
            // 1. Cover & Header Section
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(350.dp)
                        .background(Color(0xFFE5E7EB))
                ) {
                    if (coverPhotos.isNotEmpty()) {
                        val pagerState = rememberPagerState(pageCount = { coverPhotos.size })
                        LaunchedEffect(pagerState, coverPhotos.size) {
                            if (coverPhotos.size > 1) {
                                while (true) {
                                    kotlinx.coroutines.delay(5_000)
                                    pagerState.animateScrollToPage((pagerState.currentPage + 1) % coverPhotos.size)
                                }
                            }
                        }
                        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                            AsyncImage(
                                model = coverPhotos[page],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else if (userPhoto.isNotBlank()) {
                        FallbackAsyncImage(model = userPhoto, contentDescription = userName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(avatarLetter, color = Color.Black, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    FallbackAsyncImage(
                        model = userPhoto,
                        contentDescription = "Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 16.dp)
                            .offset(y = (-25).dp)
                            .size(86.dp)
                            .clip(CircleShape) 
                    )
                    NativeAvatarFrameOverlay(
                        userId = targetUser?.accountId?.takeIf { it.isNotBlank() } ?: targetUser?.uid?.takeIf { it.isNotBlank() } ?: targetUser?.id.orEmpty(),
                        modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp).offset(y = (-27).dp).size(90.dp),
                        gemshineOffsetX = (-2).dp, gemshineOffsetY = 0.dp,
                        gemshineSizeAdjustment = 5.dp,
                        loveBeatSizeAdjustment = 5.dp,
                        fallbackUserIds = listOf(targetUser?.uid.orEmpty(), targetUser?.id.orEmpty())
                    )
                    
                    if (isOtherUser && liveRoomId.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 105.dp)
                            .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                            .background(Color(0xFF3B82F6))
                            .clickable { onJoinRoom(liveRoomId) }
                            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            InRoomAnimatedEqualizerIcon(modifier = Modifier.size(12.dp))
                            Text(
                                text = "In room",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    }
                }
            }

            // 2. Profile Info Section
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-12).dp)
                        .graphicsLayer {
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                            clip = true
                        }
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                        .background(Color.White)
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .padding(top = 4.dp)
                ) {
                    val genderStr = userGender.trim().ifEmpty { "Male" }
                    val isFemale = genderStr.equals("female", ignoreCase = true)
                    

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Original layout: first two tags stay beside the name; all remaining tags sit below.
                        val publicProfileTags = listOfNotNull(
                            if (showOfficialHead) Triple("/file_000000005c388246a5d95dba880d7eb9.png", "Official Head", 31) else null,
                            if (showOfficial) Triple("/IMG_20261027_102250.png", "Official", 22) else null,
                            if (showAdmin) Triple("/IMG_20261027_114117.png", "Admin", 22) else null,
                            if (showService) Triple("/IMG_20261027_102207.png", "Service", 22) else null,
                            if (showHost) Triple("/IMG_20261028_154914.png", "Host", 19) else null,
                            if (showCoinSeller) Triple("/IMG_20261027_105359.png", "Coin Seller", 22) else null,
                            if (isProfileTagActive("vipTag", targetUser?.vipTag)) Triple("/IMG_20261027_102250.png", "VIP", 22) else null,
                            if (isProfileTagActive("premiumTag", targetUser?.premiumTag)) Triple("/IMG_20261027_102250.png", "Premium", 22) else null
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(userName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)

                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (isFemale) Color(0xFFFF5874) else Color(0xFF3B82F6)),
                                contentAlignment = Alignment.Center
                            ) {
                                CustomGenderIcon(isFemale = isFemale, modifier = Modifier.size(10.dp))
                            }
                            publicProfileTags.take(2).forEach { (asset, description, height) ->
                                AsyncImage(
                                    model = profileAsset(asset),
                                    contentDescription = description,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.height(height.dp).widthIn(max = 80.dp)
                                )
                            }
                        }
                        if (publicProfileTags.size > 2) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                publicProfileTags.drop(2).forEach { (asset, description, height) ->
                                    AsyncImage(
                                        model = profileAsset(asset),
                                        contentDescription = description,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.height(height.dp).widthIn(max = 80.dp)
                                    )
                                }
                            }
                        }
                    }

                    val ownerImageTag = liveProfileTags?.optString("ownerImageTag", "").orEmpty().takeIf { it.isNotBlank() && (liveProfileTags?.optLong("ownerImageTagExpiresAt", 0L) ?: 0L).let { expiry -> expiry == 0L || expiry > System.currentTimeMillis() } }
                    val ownerImageTagUrl = ownerImageTag?.let { value ->
                        if (value.startsWith("http://") || value.startsWith("https://")) value
                        else "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/${value.trimStart('/').removePrefix("public/")}"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        if (ownerImageTagUrl != null || hasSpecialIdBadge || isCoreOfficial || isRedOfficial || is500002Official || displayAccNum in setOf("500003", "500004", "500005")) {
                            AsyncImage(model = ownerImageTagUrl ?: profileAsset("/IMG_20261101_125212.png"), contentDescription = "Official ID image", contentScale = ContentScale.Fit, modifier = Modifier.height(25.dp).widthIn(min = 22.dp, max = 35.dp).padding(end = 4.dp))
                            Text(displayAccNum, fontSize = 12.sp, color = Color.Gray)
                        } else Text("ID: $displayAccNum", fontSize = 12.sp, color = Color.Gray)

                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("ID", displayAccNum))
                                Toast.makeText(context, "ID Copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color.Gray, modifier = Modifier.size(14.dp))
                        }
                        Text(" | ", color = Color.Gray)
                        Text("${if (followers >= 0) followers.toString() else "—"} Fans", fontSize = 12.sp, color = Color.Gray)
                    }

                    // --- EDITED: Lv.1 Ke side Family tag aur Name Center ---
                    Row(modifier = Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.height(24.dp).width(48.dp)) {
                            AsyncImage(model = profileAsset("/" + zyoraLevelBadgeAsset(publicLevel)), contentDescription = "Level", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                            Text(
                                text = "Lv." + publicLevel,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                        if (hasFamilyMembership) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.height(24.dp).widthIn(min = 60.dp, max = 100.dp)) {
                                AsyncImage(
                                    model = PUBLIC_PROFILE_FAMILY_IMAGE_URL,
                                    contentDescription = "Family tag",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Text(
                                    text = ownFamilyName,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp).offset(y = 2.dp)
                                )
                            }
                        }
                    }
                    // -----------------------------------------------------

                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                        Icon(Icons.Outlined.LocationOn, "Location", tint = Color.Gray, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        if (location.isNotBlank()) {
                            CountryFlagImage(location, Modifier.size(18.dp, 12.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(location, fontSize = 14.sp, color = Color.Gray)
                    }

                    Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LucidePublicProfileIcon(
                            warning = false, 
                            tint = Color.Gray, 
                            modifier = Modifier
                                .size(14.dp)
                                .then(if (!isOtherUser) Modifier.clickable { showEditSheet = true } else Modifier)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = userBio.ifBlank { if (isOtherUser) "No bio added yet" else "Add bio..." },
                            fontSize = 12.sp,
                            color = Color.Gray,
                            fontStyle = FontStyle.Italic
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(top = 24.dp)
                            .padding(bottom = 8.dp) 
                    ) {
                        Text("Profile", color = Color(0xFF3B82F6), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Box(modifier = Modifier.align(Alignment.BottomCenter).offset(y = 10.dp).width(16.dp).height(4.dp).clip(CircleShape).background(Color(0xFF3B82F6)))
                    }
                }
            }

            // 3. Grids Section (Albums, Vehicles, Medals, Frames, Gifts)
            item {
                Column(modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-12).dp) 
                    .padding(vertical = 8.dp)
                ) {
                    
                    // Family
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                            SectionHeader("Family")
                        }
                        if (hasFamilyMembership) {
                            // --- EDITED: Family Card Update ---
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .height(112.dp)
                                    .clickable { if (ownFamilyCode.isNotBlank()) onOpenFamily(ownFamilyCode) }
                            ) {
                                // Background updated
                                AsyncImage(
                                    model = ownFamilyRewardTagImage.ifBlank { "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261116_163413.png" },
                                    contentDescription = "Family background",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds
                                )
                                
                                // Row layout to put Text right next to Avatar
                                Row(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(start = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Avatar overlapping Frame Box
                                    Box(
                                        Modifier.size(62.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (ownFamilyImage.isNotBlank()) {
                                            AsyncImage(
                                                model = profileAsset(ownFamilyImage),
                                                contentDescription = "Family DP",
                                                modifier = Modifier.size(44.dp).clip(CircleShape),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        AsyncImage(
                                            model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261116_164433.png",
                                            contentDescription = "Family avatar frame",
                                            modifier = Modifier.size(62.dp),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    
                                    Spacer(modifier = Modifier.width(12.dp))
                                    
                                    // Text aligned to start (left), NOT center
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        Text(
                                            text = ownFamilyName, 
                                            color = Color.White, 
                                            fontSize = 15.sp, 
                                            fontWeight = FontWeight.Bold, 
                                            maxLines = 1, 
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Family ID: $ownFamilyCreatorId", 
                                            color = Color.White, 
                                            fontSize = 11.sp, 
                                            fontWeight = FontWeight.Medium, 
                                            maxLines = 1
                                        )
                                        
                                        // EDITED: Added the image instead of 'Members' word
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            AsyncImage(
                                                model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261116_162146.png",
                                                contentDescription = "Members Icon",
                                                modifier = Modifier.size(14.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                            Text(
                                                text = "$ownFamilyMemberCount/50", 
                                                color = Color.White, 
                                                fontSize = 11.sp, 
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                            // ---------------------------------
                        } else {
                            Box(modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                                EmptySectionCard(
                                    iconPath = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261116_162146.png",
                                    text = if (isOtherUser) {
                                        if (userGender.equals("Female", ignoreCase = true)) "She does not have Family yet"
                                        else "He does not have Family yet"
                                    } else "You do not have Family yet",
                                    profileAsset = profileAsset
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Albums
                    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Albums", "${albumImages.size}/4")
                        if (albumImages.isNotEmpty()) {
                            LazyVerticalGrid(columns = GridCells.Fixed(4), modifier = Modifier.height(80.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(albumImages.size) { idx ->
                                    AsyncImage(
                                        model = profileAsset(albumImages[idx]),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.1f)).clickable { fullImageIndex = idx }
                                    )
                                }
                            }
                        } else {
                            EmptySectionCard(
                                iconPath = "/public/IMG_20261113_121900.png",
                                text = "No Album yet",
                                profileAsset = profileAsset
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(20.dp)) 

                    // Vehicle (Fixed Clipping issue on the left side)
                    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Vehicle")
                        
                        var hasVehicle by remember { mutableStateOf(true) }
                        
                        Box(Modifier.fillMaxWidth()) {
                            NativeOwnedVehicleShowcase(
                                userId = targetUser?.accountId?.takeIf { it.isNotBlank() }
                                    ?: targetUser?.displayAccountNumber?.takeIf { it.isNotBlank() }
                                    ?: targetUser?.id?.takeIf { it.isNotBlank() }
                                    ?: targetUser?.uid?.takeIf { it.isNotBlank() }
                                    ?: currentUserId,
                                onDataLoaded = { hasData -> hasVehicle = hasData }
                            )
                        }

                        if (!hasVehicle) {
                            EmptySectionCard(
                                iconPath = "/public/IMG_20261113_121837.png",
                                text = "No vehicle yet",
                                profileAsset = profileAsset
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Medal
                    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Medal")
                        var hasMedal by remember { mutableStateOf(true) }
                        NativeOwnedMedalShowcase(
                            userId = targetUser?.accountId?.takeIf { it.isNotBlank() }
                                ?: targetUser?.displayAccountNumber?.takeIf { it.isNotBlank() }
                                ?: targetUser?.id?.takeIf { it.isNotBlank() }
                                ?: targetUser?.uid?.takeIf { it.isNotBlank() }
                                ?: currentUserId,
                            onDataLoaded = { hasData -> hasMedal = hasData }
                        )
                        if (!hasMedal) {
                            EmptySectionCard(iconPath = "/public/IMG_20261113_121816.png", text = "No medal yet", profileAsset = profileAsset)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Frame (Fixed Clipping issue on the left side)
                    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Frame")
                        
                        var hasFrame by remember { mutableStateOf(true) }

                        Box(Modifier.fillMaxWidth()) {
                            NativeOwnedFrameShowcase(
                                userId = targetUser?.accountId?.takeIf { it.isNotBlank() }
                                    ?: targetUser?.displayAccountNumber?.takeIf { it.isNotBlank() }
                                    ?: targetUser?.id?.takeIf { it.isNotBlank() }
                                    ?: targetUser?.uid?.takeIf { it.isNotBlank() }
                                    ?: currentUserId,
                                onDataLoaded = { hasData -> hasFrame = hasData }
                            )
                        }
                        
                        if (!hasFrame) {
                            EmptySectionCard(
                                iconPath = "/public/IMG_20261113_121755.png",
                                text = "No Frame yet",
                                profileAsset = profileAsset
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Gift
                    Column(modifier = Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Gift")
                        if (receivedGifts.isNotEmpty()) {
                            val giftRowCount = ((receivedGifts.size + 3) / 4).coerceAtLeast(1)
                            val giftRowsHeight = giftRowCount * 88 + (giftRowCount - 1) * 6
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(4),
                                modifier = Modifier.fillMaxWidth().height(giftRowsHeight.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                userScrollEnabled = false
                            ) {
                                items(receivedGifts.size) { idx ->
                                    val (giftImage, giftCount) = receivedGifts[idx]
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        AsyncImage(
                                            model = profileAsset(giftImage),
                                            contentDescription = "Received gift",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(62.dp)
                                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                                .drawWithContent {
                                                    drawContent()
                                                    val edgeFade = 0.12f
                                                    drawRect(
                                                        brush = Brush.horizontalGradient(
                                                            0f to Color.Transparent,
                                                            edgeFade to Color.White,
                                                            (1f - edgeFade) to Color.White,
                                                            1f to Color.Transparent
                                                        ),
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                }
                                        )
                                        Text(
                                            text = "×$giftCount",
                                            color = Color.Black,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        } else {
                            EmptySectionCard(
                                iconPath = "/public/IMG_20261113_121735.png",
                                text = "No gift yet",
                                profileAsset = profileAsset
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = topBarAlpha),
                            Color.White.copy(alpha = topBarAlpha * 0.8f),
                            Color.Transparent
                        )
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, "Back", tint = iconTint)
                }
                
                Text(
                    text = userName,
                    color = Color.Black.copy(alpha = topBarAlpha),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    textAlign = TextAlign.Center
                )

                if (isOtherUser) {
                    IconButton(onClick = { showActionSheet = true }) {
                        LucidePublicProfileIcon(warning = true, modifier = Modifier.size(24.dp), tint = iconTint)
                    }
                } else {
                    IconButton(onClick = { showEditSheet = true }) {
                        LucidePublicProfileIcon(warning = false, modifier = Modifier.size(22.dp), tint = iconTint)
                    }
                }
            }
        }

        // 4. Bottom Action Bar (For Other Users)
        if (isOtherUser) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = {
                        if (!followBusy && myFollowIdentity.isNotBlank() && targetFollowIdentity.isNotBlank() && myFollowIdentity != targetFollowIdentity) {
                            val previousFollowing = isFollowing
                            val previousCount = followersCount
                            val next = !previousFollowing
                            val optimisticCount = if (previousCount >= 0) (previousCount + if (next) 1 else -1).coerceAtLeast(0) else previousCount
                            val cached = SocialFollowApi.cachedSnapshot(context, targetFollowIdentity)
                            isFollowing = next
                            if (optimisticCount >= 0) followersCount = optimisticCount
                            SocialFollowApi.cacheSnapshot(
                                context, targetFollowIdentity,
                                SocialFollowSnapshot(
                                    followers = optimisticCount,
                                    followingCount = cached?.followingCount ?: 0,
                                    friends = cached?.friends ?: 0,
                                    isFollowing = next
                                )
                            )
                            followBusy = true
                            coroutineScope.launch {
                                try {
                                    val result = SocialFollowApi.toggle(context, myFollowIdentity, targetFollowIdentity, next)
                                    if (result != null) {
                                        isFollowing = result.isFollowing
                                        followersCount = result.followers
                                    } else {
                                        isFollowing = previousFollowing
                                        followersCount = previousCount
                                        SocialFollowApi.cacheSnapshot(
                                            context, targetFollowIdentity,
                                            cached ?: SocialFollowSnapshot(followers = previousCount, isFollowing = previousFollowing)
                                        )
                                    }
                                } finally {
                                    followBusy = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5874)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp) 
                ) {
                    Icon(Icons.Default.Favorite, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isFollowing) "Following" else "Follow", 
                        fontSize = 16.sp, 
                        fontWeight = FontWeight.Medium,
                        maxLines = 1, 
                        softWrap = false, 
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF1DC4E9), Color(0xFF1DE9B6))))
                        .clickable { showChat = true },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        RealProfileChatIcon()
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Chat", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White)
                    }
                }
            }
        }
    }

    if (isOtherUser && showChat) {
        val authPrefs = context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE)
        val chatPrefs = context.getSharedPreferences("hurry_user", Context.MODE_PRIVATE)
        val currentAccountId = authPrefs.getString("accountId", "").orEmpty()
            .ifBlank { chatPrefs.getString("accountId", "").orEmpty() }
        val currentUserId = authPrefs.getString("uid", "").orEmpty()
            .ifBlank { chatPrefs.getString("uid", "").orEmpty() }
            .ifBlank { currentAccountId }
        val receiverId = targetUser?.accountId?.takeIf { it.isNotBlank() }
            ?: targetUser?.id?.takeIf { it.isNotBlank() }
            ?: targetUser?.uid.orEmpty()

        NativeChatScreen(
            name = userName,
            image = userPhoto,
            receiverId = receiverId,
            currentUserId = currentUserId,
            currentAccountIdOverride = currentAccountId,
            onBack = { showChat = false },
            onOpenPublicProfile = { showChat = false }
        )
    }

    // Avatar Crop Dialog: true edge-to-edge surface; save the exact visible crop, not the source.
    if (uriToCrop != null) {
        Dialog(
            onDismissRequest = { if (!avatarSaving) uriToCrop = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            var scale by remember(uriToCrop) { mutableFloatStateOf(1f) }
            var offset by remember(uriToCrop) { mutableStateOf(Offset.Zero) }

            Column(modifier = Modifier.fillMaxSize().background(Color.White)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cancel",
                        color = Color.Black,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.clickable(enabled = !avatarSaving) { uriToCrop = null }.padding(8.dp)
                    )
                    Text(
                        text = if (avatarSaving) "Saving…" else "Save",
                        color = Color(0xFF1DC4E9),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(enabled = !avatarSaving) {
                            val sourceUri = uriToCrop
                            if (sourceUri != null && !isOtherUser) {
                                avatarSaving = true
                                coroutineScope.launch {
                                    try {
                                        val croppedData = withContext(Dispatchers.Default) {
                                            cropPublicProfileAvatar(
                                                context, sourceUri, scale, offset.x, offset.y,
                                                cropViewportWidthPx, cropViewportHeightPx,
                                                250f * context.resources.displayMetrics.density
                                            )
                                        } ?: error("Could not crop this image. Please reposition it and try again.")
                                        val ownerId = authPrefs.getString("uid", "").orEmpty().ifBlank {
                                            listOf(targetUser?.uid, targetUser?.id, targetUser?.accountId, targetUser?.displayAccountNumber)
                                                .firstOrNull { !it.isNullOrBlank() && it != "—" }.orEmpty()
                                        }
                                        if (ownerId.isBlank()) error("Account ID is missing. Please sign in again.")
                                        val ownerAccountId = authPrefs.getString("accountId", "").orEmpty()
                                            .ifBlank { targetUser?.accountId.orEmpty() }
                                        val hostedUrl = withContext(Dispatchers.IO) {
                                            ProfilePersistence.uploadImageToMongoDB(croppedData, ownerId)
                                        } ?: error("Photo upload failed. Check MongoDB image storage and try again.")
                                        val fields = mapOf(
                                            "image" to hostedUrl, "photo" to hostedUrl,
                                            "photoURL" to hostedUrl, "avatar" to hostedUrl,
                                            "avatarUrl" to hostedUrl, "profileImageUrl" to hostedUrl
                                        )
                                        val saveTarget = TargetUser(
                                            id = authPrefs.getString("id", "").orEmpty().ifBlank { ownerId },
                                            uid = ownerId,
                                            accountId = ownerAccountId
                                        )
                                        if (!ProfilePersistence.save(saveTarget, fields)) {
                                            error("Photo uploaded but profile could not be saved. Please retry.")
                                        }
                                        selectedAvatarUri = hostedUrl
                                        ProfilePersistence.updateCache(
                                            context,
                                            (profileCacheKeys + listOf(ownerId, ownerAccountId)).filter { it.isNotBlank() }.distinct(),
                                            fields
                                        )
                                        Toast.makeText(context, "Profile photo saved", Toast.LENGTH_SHORT).show()
                                    } catch (error: Throwable) {
                                        Toast.makeText(context, error.message ?: "Profile photo upload failed", Toast.LENGTH_LONG).show()
                                    } finally {
                                        avatarSaving = false
                                        uriToCrop = null
                                    }
                                }
                            } else {
                                uriToCrop = null
                            }
                        }.padding(8.dp)
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                        .clipToBounds()
                ) {
                    SideEffect {
                        cropViewportWidthPx = constraints.maxWidth.toFloat()
                        cropViewportHeightPx = constraints.maxHeight.toFloat()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(uriToCrop) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                    val nextOffset = offset + pan
                                    val maxX = (size.width * (nextScale - 1f)) / 2f
                                    val maxY = (size.height * (nextScale - 1f)) / 2f
                                    scale = nextScale
                                    offset = Offset(
                                        nextOffset.x.coerceIn(-maxX, maxX),
                                        nextOffset.y.coerceIn(-maxY, maxY)
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = uriToCrop,
                            contentDescription = "Image to Crop",
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                ),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .size(250.dp)
                                .border(2.dp, Color.Black.copy(alpha = 0.8f))
                                .background(Color.Transparent)
                        )
                    }
                }
            }
        }
    }

    if (isOtherUser && showActionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionSheet = false },
            containerColor = Color.Transparent, 
            contentColor = Color.White,
            scrimColor = Color.Transparent,
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 24.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E1E1E)) 
                ) {
                    Text(
                        "Report",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showActionSheet = false
                                showUserReport = true
                            }
                            .padding(vertical = 18.dp),
                        color = Color.White,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium
                    )
                    Divider(color = Color.DarkGray, thickness = 0.5.dp)
                    Text(
                        if (isUserBlocked) "Unblock" else "Block",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val shouldBlock = !isUserBlocked
                                val targetId = targetUser?.accountId?.takeIf { it.isNotBlank() } ?: targetUser?.uid?.takeIf { it.isNotBlank() } ?: targetUser?.id.orEmpty()
                                showActionSheet = false
                                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                                    val saved = updateZyoraUserBlock(context, currentUserId, targetId, shouldBlock)
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        if (saved) {
                                            isUserBlocked = shouldBlock
                                            Toast.makeText(context, if (shouldBlock) "User blocked" else "User unblocked", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Could not update block. Try again.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(vertical = 18.dp),
                        color = Color.White,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(8.dp)) 

                Button(
                    onClick = { showActionSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)), 
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (isOtherUser && showUserReport) {
        UserReport(
            targetName = userName,
            targetImage = userPhoto,
            targetId = displayAccNum.toString(),
            idBadgeImage = if (displayAccNum.toString() in setOf("500002", "500003", "500004", "500005", "500005")) profileAsset("/IMG_20261101_125212.png") else null,
            onDismiss = { showUserReport = false }
        )
    }
    if (!isOtherUser && showEditSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        
        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            sheetState = sheetState,
            containerColor = Color.White, 
            scrimColor = Color.Black.copy(alpha = 0.5f),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.66f) 
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showEditSheet = false }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.Black) 
                    }
                    Text("Edit Information", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black) 
                    Spacer(modifier = Modifier.width(24.dp))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Avatar", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.DarkGray)
                        Box(
                            modifier = Modifier.size(56.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.1f)).clickable { avatarPicker.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (userPhoto.isNotBlank()) {
                                FallbackAsyncImage(model = userPhoto, contentDescription = "Avatar", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Text(avatarLetter, fontSize = 20.sp, color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    EditRowItem("Nickname", { showNameScreen = true }) {
                        Text(userName.ifBlank { "Enter name" }, color = Color.Black, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Default.ChevronRight, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }

                    EditRowItem("Age", { showAgeScreen = true }) {
                        Text(userAge.toString(), color = Color.Black, fontSize = 14.sp)
                        Icon(Icons.Default.ChevronRight, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Background (${coverPhotos.size}/4)", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.DarkGray)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (coverPhotos.size < 4) {
                                Box(
                                    modifier = Modifier.requiredSize(64.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.fillMaxSize().clickable { if (publicLevel >= 25) coverPicker.launch("image/*") else showBackgroundLevelHint = true }, contentAlignment = Alignment.Center) {
                                        Text("+", fontSize = 30.sp, color = Color.Gray, fontWeight = FontWeight.Light)
                                    }
                                }
                            }
                            coverPhotos.take(4).forEach { photo ->
                                Box(modifier = Modifier.requiredSize(64.dp)) {
                                    AsyncImage(model = photo, contentDescription = "Background", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)))
                                    
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.5f))
                                            .clickable {
                                                coverPhotos = coverPhotos - photo
                                                if (!isOtherUser) coroutineScope.launch { 
                                                    val fields = mapOf("coverPhotos" to org.json.JSONArray(coverPhotos).toString(), "coverPhoto" to (coverPhotos.firstOrNull() ?: ""))
                                                    ProfilePersistence.save(profileRequestTarget, fields)
 
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                        if (showBackgroundLevelHint) {
                            Popup(alignment = Alignment.Center, onDismissRequest = { showBackgroundLevelHint = false }) {
                                Surface(color = Color.Black.copy(alpha = 0.7f), shape = RoundedCornerShape(10.dp), shadowElevation = 0.dp) {
                                    Text("Reach Lv. 25", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                                }
                            }
                        }
                    }

                    EditRowItem("Bio", { showBioScreen = true }) {
                        Text(userBio.ifBlank { "Add bio..." }, color = Color.Black, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                        Icon(Icons.Default.ChevronRight, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Album Photos (${albumImages.size}/4)", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.DarkGray)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (albumImages.size < 4) {
                                Box(
                                    modifier = Modifier.requiredSize(64.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(Modifier.fillMaxSize().clickable { albumPicker.launch("image/*") }, contentAlignment = Alignment.Center) {
                                        Text("+", fontSize = 30.sp, color = Color.Gray, fontWeight = FontWeight.Light)
                                    }
                                }
                            }
                            albumImages.take(4).forEachIndexed { index, image ->
                                Box(modifier = Modifier.requiredSize(64.dp)) {
                                    AsyncImage(
                                        model = profileAsset(image), 
                                        contentDescription = "Album photo", 
                                        contentScale = ContentScale.Crop, 
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).clickable { fullImageIndex = index }
                                    )
                                    
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.5f))
                                            .clickable {
                                                albumImages = albumImages - image
                                                if (!isOtherUser) coroutineScope.launch { 
                                                    val fields = mapOf("albumImages" to org.json.JSONArray(albumImages).toString())
                                                    ProfilePersistence.save(profileRequestTarget, fields)
 
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNameScreen) {
        ModalBottomSheet(
            onDismissRequest = { showNameScreen = false },
            containerColor = Color.White, 
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = null
        ) {
            var tempName by remember { mutableStateOf(userName) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showNameScreen = false }, modifier = Modifier.size(24.dp)) { 
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.Black) 
                    }
                    Text("Nickname", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    Spacer(modifier = Modifier.width(24.dp))
                }
                
                TextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    textStyle = TextStyle(color = Color.Black, fontSize = 16.sp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFF3F4F6),
                        unfocusedContainerColor = Color(0xFFF3F4F6),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    singleLine = true
                )
                
                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = { userName = tempName; showNameScreen = false; if (!isOtherUser) coroutineScope.launch { val fields = mapOf("name" to tempName, "displayName" to tempName, "userName" to tempName); ProfilePersistence.save(profileRequestTarget, fields); } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DC4E9)),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Save", fontSize = 16.sp, color = Color.White) }
            }
        }
    }

    if (showBioScreen) {
        ModalBottomSheet(
            onDismissRequest = { showBioScreen = false },
            containerColor = Color.White, 
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = null
        ) {
            var tempBio by remember { mutableStateOf(userBio) }
            
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Bio", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                }
                
                TextField(
                    value = tempBio,
                    onValueChange = { tempBio = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(150.dp),
                    textStyle = TextStyle(color = Color.Black, fontSize = 16.sp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFF3F4F6),
                        unfocusedContainerColor = Color(0xFFF3F4F6),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    placeholder = { Text("Write your bio here...", color = Color.Gray) },
                    shape = RoundedCornerShape(8.dp)
                )
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Button(
                    onClick = { userBio = tempBio; showBioScreen = false; if (!isOtherUser) coroutineScope.launch { val fields = mapOf("bio" to tempBio); ProfilePersistence.save(profileRequestTarget, fields); } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1DC4E9)),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Confirm", fontSize = 16.sp, color = Color.White) }
            }
        }
    }

    if (showAgeScreen) {
        ModalBottomSheet(
            onDismissRequest = { showAgeScreen = false }, 
            containerColor = Color.White, 
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            dragHandle = null
        ) {
            var selectedDay by remember { mutableStateOf(1) }
            var selectedMonth by remember { mutableStateOf(1) }
            var selectedYear by remember { mutableStateOf(2000) }

            val days = remember { (1..31).map { it.toString().padStart(2, '0') } }
            val months = remember { (1..12).map { it.toString().padStart(2, '0') } }
            val years = remember { (1900..2026).map { it.toString() } }

            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), 
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cancel", color = Color.Gray, modifier = Modifier.clickable { showAgeScreen = false })
                    Text("Birthday", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.Black)
                    Text(
                        "Confirm",
                        color = Color(0xFF1DC4E9),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            val today = java.util.Calendar.getInstance()
                            val birth = java.util.Calendar.getInstance().apply {
                                set(selectedYear, selectedMonth - 1, selectedDay, 0, 0, 0)
                                set(java.util.Calendar.MILLISECOND, 0)
                            }
                            userAge = (today.get(java.util.Calendar.YEAR) - selectedYear -
                                if (today.get(java.util.Calendar.MONTH) < birth.get(java.util.Calendar.MONTH) ||
                                    (today.get(java.util.Calendar.MONTH) == birth.get(java.util.Calendar.MONTH) &&
                                        today.get(java.util.Calendar.DAY_OF_MONTH) < selectedDay)) 1 else 0).coerceIn(0, 120)
                            if (!isOtherUser) coroutineScope.launch { val fields = mapOf("age" to userAge.toString()); ProfilePersistence.save(profileRequestTarget, fields); }
                            showAgeScreen = false
                        }
                    )
                }
                
                Box(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .background(Color(0xFFF3F4F6)) 
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(), 
                        horizontalArrangement = Arrangement.SpaceEvenly, 
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WheelPicker(
                            items = days,
                            modifier = Modifier.weight(1f),
                            startIndex = days.indexOf("01"),
                            onItemSelected = { _, item -> selectedDay = item.toInt() }
                        )
                        WheelPicker(
                            items = months,
                            modifier = Modifier.weight(1f),
                            startIndex = months.indexOf("01"),
                            onItemSelected = { _, item -> selectedMonth = item.toInt() }
                        )
                        WheelPicker(
                            items = years,
                            modifier = Modifier.weight(1f),
                            startIndex = years.indexOf("2000"),
                            onItemSelected = { _, item -> selectedYear = item.toInt() }
                        )
                    }
                }
            }
        }
    }

    if (fullImageIndex != null) {
        Dialog(onDismissRequest = { fullImageIndex = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            if (scale > 1f) {
                                offset += pan
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    }
            ) {
                IconButton(onClick = { fullImageIndex = null }, modifier = Modifier.align(Alignment.TopStart).padding(16.dp).windowInsetsPadding(WindowInsets.statusBars)) {
                    Icon(Icons.Default.ArrowBack, null, tint = Color.Black)
                }

                AsyncImage(
                    model = profileAsset(albumImages[fullImageIndex!!]),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

// Restored shared profile components used by existing native screens.
@Composable
fun EmptySectionCard(
    iconPath: String,
    text: String,
    profileAsset: (String) -> String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(77.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF3F4F6))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = profileAsset(iconPath),
            contentDescription = text,
            contentScale = ContentScale.Fit,
            colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            color = Color.Black.copy(alpha = 0.6f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun InRoomAnimatedEqualizerIcon(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition()
    
    val bar1Height by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    
    val bar2Height by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    
    val bar3Height by infiniteTransition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )

    Canvas(modifier = modifier) {
        val barWidth = size.width * 0.22f
        val spacing = size.width * 0.17f
        val corner = CornerRadius(barWidth / 2, barWidth / 2)
        
        val h1 = size.height * bar1Height
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(0f, size.height - h1),
            size = androidx.compose.ui.geometry.Size(barWidth, h1),
            cornerRadius = corner
        )
        
        val h2 = size.height * bar2Height
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(barWidth + spacing, size.height - h2),
            size = androidx.compose.ui.geometry.Size(barWidth, h2),
            cornerRadius = corner
        )
        
        val h3 = size.height * bar3Height
        drawRoundRect(
            color = Color.White,
            topLeft = Offset((barWidth + spacing) * 2, size.height - h3),
            size = androidx.compose.ui.geometry.Size(barWidth, h3),
            cornerRadius = corner
        )
    }
}

@Composable
fun CustomGenderIcon(isFemale: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val strokeWidth = 1.5.dp.toPx()
        if (isFemale) {
            val radius = size.width * 0.3f
            val cx = size.width / 2
            val cy = size.height * 0.35f
            drawCircle(color = Color.White, radius = radius, center = Offset(cx, cy), style = Stroke(width = strokeWidth))
            drawLine(color = Color.White, start = Offset(cx, cy + radius), end = Offset(cx, size.height), strokeWidth = strokeWidth)
            drawLine(color = Color.White, start = Offset(cx - radius * 0.8f, size.height * 0.75f), end = Offset(cx + radius * 0.8f, size.height * 0.75f), strokeWidth = strokeWidth)
        } else {
            val radius = size.width * 0.3f
            val cx = size.width * 0.35f
            val cy = size.height * 0.65f
            drawCircle(color = Color.White, radius = radius, center = Offset(cx, cy), style = Stroke(width = strokeWidth))
            
            val arrowStartX = cx + radius * 0.707f
            val arrowStartY = cy - radius * 0.707f
            val arrowEndX = size.width - strokeWidth/2
            val arrowEndY = strokeWidth/2
            
            drawLine(color = Color.White, start = Offset(arrowStartX, arrowStartY), end = Offset(arrowEndX, arrowEndY), strokeWidth = strokeWidth)
            drawLine(color = Color.White, start = Offset(arrowEndX, arrowEndY), end = Offset(arrowEndX - size.width * 0.4f, arrowEndY), strokeWidth = strokeWidth)
            drawLine(color = Color.White, start = Offset(arrowEndX, arrowEndY), end = Offset(arrowEndX, arrowEndY + size.height * 0.4f), strokeWidth = strokeWidth)
        }
    }
}

@Composable
private fun RealProfileChatIcon() {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val bubble = Path().apply {
            moveTo(w * 0.5f, h * 0.08f)
            cubicTo(w * 0.26f, h * 0.08f, w * 0.07f, h * 0.27f, w * 0.07f, h * 0.51f)
            cubicTo(w * 0.07f, h * 0.76f, w * 0.27f, h * 0.94f, w * 0.51f, h * 0.94f)
            cubicTo(w * 0.61f, h * 0.94f, w * 0.70f, h * 0.91f, w * 0.78f, h * 0.85f)
            lineTo(w * 0.96f, h * 0.94f)
            lineTo(w * 0.91f, h * 0.75f)
            cubicTo(w * 0.97f, h * 0.68f, w * 0.99f, h * 0.59f, w * 0.99f, h * 0.50f)
            cubicTo(w * 0.99f, h * 0.26f, w * 0.76f, h * 0.08f, w * 0.5f, h * 0.08f)
            close()
        }
        drawPath(path = bubble, color = Color.White)
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String = "") {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.Black) 
        if (subtitle.isNotEmpty()) {
            Text(subtitle, fontSize = 12.sp, color = Color.Gray)
        }
    }
}

@Composable
fun EditRowItem(title: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp), 
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.DarkGray) 
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            content()
        }
    }
}



@Composable
private fun WheelPicker(
    items: List<String>,
    modifier: Modifier = Modifier,
    startIndex: Int = 0,
    onItemSelected: (Int, String) -> Unit
) {
    var selectedIndex by remember(items) { mutableIntStateOf(startIndex.coerceIn(items.indices)) }
    Column(modifier.height(200.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        (selectedIndex - 1..selectedIndex + 1).forEach { index ->
            val safeIndex = index.coerceIn(items.indices)
            Text(
                text = items.getOrElse(safeIndex) { "" },
                modifier = Modifier.fillMaxWidth().height(40.dp).clickable {
                    selectedIndex = safeIndex
                    onItemSelected(safeIndex, items[safeIndex])
                },
                color = if (index == selectedIndex) Color.Black else Color.Gray,
                fontSize = if (index == selectedIndex) 18.sp else 14.sp,
                fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                textAlign = TextAlign.Center
            )
        }
    }
    LaunchedEffect(items, startIndex) {
        if (items.isNotEmpty()) {
            selectedIndex = startIndex.coerceIn(items.indices)
            onItemSelected(selectedIndex, items[selectedIndex])
        }
    }
}


@Composable
fun PublicProfile(
    user: RoomProfileUser,
    onBack: () -> Unit,
    onMessage: () -> Unit = {},
    currentUserId: String = "",
    onJoinRoom: (String) -> Unit = {},
    onOpenFamily: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val authPrefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val signedInIds = remember(currentUserId, authPrefs) {
        setOf(
            currentUserId,
            authPrefs.getString("uid", "").orEmpty(),
            authPrefs.getString("accountId", "").orEmpty(),
            authPrefs.getString("id", "").orEmpty()
        ).map { it.trim() }.filter { it.isNotBlank() && it != "—" }.toSet()
    }
    val target = remember(user) {
        val accountNumber = user.accountId?.takeIf { it.isNotBlank() } ?: user.id
        TargetUser(
            id = user.id,
            uid = user.uid,
            name = user.name,
            displayAccountNumber = accountNumber,
            accountId = user.accountId,
            photo = user.image,
            coverPhoto = user.coverPhoto,
            gender = user.gender,
            age = user.age,
            followers = user.followers,
            bio = user.bio,
            location = user.country,
            country = user.country,
            countryCode = user.countryCode,
            flag = user.country?.takeIf { it.isNotBlank() }?.let { countryFlag(it) }.orEmpty(),
            officialHeadTag = user.officialHeadTag,
            officialTag = user.officialTag,
            adminTag = user.adminTag,
            serviceTag = user.serviceTag,
            coinSellerTag = user.coinSellerTag,
            vipTag = user.vipTag,
            premiumTag = user.premiumTag
        )
    }
    val isOwnProfile = listOf(user.uid, user.id, user.accountId)
        .filterNotNull().map { it.trim() }.any { it.isNotBlank() && it in signedInIds }
    val visitorIdentity = authPrefs.getString("accountId", "").orEmpty()
        .ifBlank { authPrefs.getString("uid", "").orEmpty() }
        .ifBlank { currentUserId }
    val viewedProfileIdentity = user.accountId?.takeIf { it.isNotBlank() }
        ?: user.uid?.takeIf { it.isNotBlank() } ?: user.id.orEmpty()
    LaunchedEffect(visitorIdentity, viewedProfileIdentity, isOwnProfile) {
        if (!isOwnProfile && visitorIdentity.isNotBlank() && viewedProfileIdentity.isNotBlank()) {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                val db = NativeIndexDatabase(context)
                val key = "visitor_history:" + visitorIdentity + ":sent"
                val root = db.loadProfile(key) ?: JSONObject().put("visitors", org.json.JSONArray())
                val oldRows = root.optJSONArray("visitors") ?: org.json.JSONArray()
                val row = JSONObject().put("id", viewedProfileIdentity)
                    .put("name", user.name.orEmpty()).put("avatar", user.image.orEmpty())
                    .put("gender", user.gender.orEmpty()).put("lastViewedAt", now).put("viewCount", 1)
                val next = org.json.JSONArray().put(row)
                for (i in 0 until minOf(oldRows.length(), 199)) next.put(oldRows.optJSONObject(i))
                db.saveProfile(key, JSONObject().put("visitors", next))
                runCatching {
                    val payload = JSONObject().put("viewerId", visitorIdentity).put("profileId", viewedProfileIdentity)
                    val connection = (URL("${SocketIOConfig.BASE_URL}/api/profile-visitors").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; connectTimeout = 10000; readTimeout = 10000; doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                    try {
                        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                        connection.responseCode
                    } finally { connection.disconnect() }
                }
            }
        }
    }
    PublicProfileScreen(
        onBack = onBack,
        isOtherUser = !isOwnProfile,
        targetUser = target,
        onJoinRoom = onJoinRoom,
        onOpenFamily = onOpenFamily
    )
}
