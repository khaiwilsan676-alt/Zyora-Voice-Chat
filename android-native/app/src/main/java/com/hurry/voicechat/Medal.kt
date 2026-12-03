package com.hurry.voicechat

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

private const val RAW_URL = "https://raw.githubusercontent.com/khaiwilsan676-alt/Hurry-Voice-Chat/main/public/"
private val String.fullUrl: String get() = if (this.startsWith("http")) this else RAW_URL + this.removePrefix("/")

data class MedalItem(
    val id: String,
    val name: String,
    val video: String, // Medal Image
    val previewVideo: String,
    val stars: Int,
    val category: String, // 'achievement' | 'gift' | 'activity' | 'dummy'
    val variant: String = "black",
    val cardVideoSize: Int,
    val cardVideoTop: Float,
    val sheetVideoSize: Int,
    val sheetVideoTop: Float,
    val tierGroup: String? = null,
    val giftText: String,
    val descriptionText: String = ""
)

val TIER_TAB_IMAGES = listOf(
    "/IMG_20260924_132022.png", // Tier 1
    "/IMG_20260924_132038.png", // Tier 2
    "/IMG_20260924_132051.png", // Tier 3
    "/IMG_20261123_233655.png", // Tier 4
    "/IMG_20261123_233712.png", // Tier 5
    "/IMG_20261123_233736.png", // Tier 6
    "/IMG_20261123_233752.png", // Tier 7
    "/IMG_20261123_233809.png", // Tier 8
    "/IMG_20261123_235301.png", // Tier 9
    "/IMG_20261123_235319.png"  // Tier 10
)

// Reward receive hone par is helper se medal unlock save kar sakte ho (Wear Badge sheet me show hoga)
fun grantRewardMedal(
    context: android.content.Context,
    userId: String,
    medalIdOrImage: String
) {
    val prefs = context.getSharedPreferences("hurry_reward_medals", android.content.Context.MODE_PRIVATE)
    val key = "owned_medals_$userId"
    val updated = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
    updated.add(medalIdOrImage.trim())
    prefs.edit().putStringSet(key, updated).apply()
}

private fun loadReceivedRewardMedals(
    context: android.content.Context,
    userId: String,
    catalog: List<MedalItem>,
    equippedImages: List<String?>
): List<MedalItem> {
    val ignoredAssets = (
        TIER_TAB_IMAGES.map { it.removePrefix("/") } + listOf(
            "file_000000008f6c82109aa9c53c85841c5b.png",
            "file_00000000a8e08210a8a24219461e3ce6.png",
            "IMG_20261120_123855.png"
        )
    ).toSet()

    val foundTokens = linkedSetOf<String>()
    val catalogIds = catalog.map { it.id }.toSet()
    val imgRegex = Regex(
        """(?:https?://[^\s"'<>\\,}\]]+|/?[A-Za-z0-9_\-./]+)\.(?:png|webp|jpg|jpeg)""",
        RegexOption.IGNORE_CASE
    )

    fun extractFromRaw(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed in catalogIds) {
            foundTokens.add(trimmed)
        }
        imgRegex.findAll(trimmed).forEach { match ->
            val value = match.value.trim()
            val fileName = value.substringAfterLast('/').removePrefix("/")
            if (fileName.isNotEmpty() && fileName !in ignoredAssets) {
                foundTokens.add(if (value.startsWith("http")) value else fileName)
            }
        }
        catalogIds.forEach { id ->
            if (trimmed.contains("\"$id\"") || trimmed == id) {
                foundTokens.add(id)
            }
        }
    }

    // 1. Direct reward prefs
    runCatching {
        val prefs = context.getSharedPreferences("hurry_reward_medals", android.content.Context.MODE_PRIVATE)
        prefs.getStringSet("owned_medals_$userId", emptySet()).orEmpty().forEach(::extractFromRaw)
        prefs.getStringSet("owned_medals", emptySet()).orEmpty().forEach(::extractFromRaw)
    }

    // 2. App ke baaki reward/owned medal prefs se auto-detect (taaki mila hua reward sheet me show ho)
    runCatching {
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        val xmlFiles = prefsDir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }.orEmpty()
        xmlFiles.forEach { file ->
            val prefName = file.name.removeSuffix(".xml")
            val lowerPref = prefName.lowercase()
            if (
                prefName == "hurry_auth" ||
                prefName == "hurry_equipped_badges" ||
                prefName == "hurry_reward_medals" ||
                lowerPref.startsWith("com.google") ||
                lowerPref.startsWith("firebase") ||
                lowerPref.startsWith("androidx") ||
                lowerPref.contains("webview") ||
                lowerPref.contains("chromium")
            ) return@forEach

            val isRewardPref = lowerPref.contains("medal") ||
                lowerPref.contains("badge") ||
                lowerPref.contains("reward") ||
                lowerPref.contains("owned") ||
                lowerPref.contains("inventory") ||
                lowerPref.contains("family")

            val sp = context.getSharedPreferences(prefName, android.content.Context.MODE_PRIVATE)
            sp.all.forEach { (key, value) ->
                val lowerKey = key.lowercase()
                val keyMatches = isRewardPref ||
                    lowerKey.contains("medal") ||
                    lowerKey.contains("badge") ||
                    lowerKey.contains("reward") ||
                    lowerKey.contains("owned")

                if (!keyMatches) return@forEach
                when (value) {
                    is String -> extractFromRaw(value)
                    is Set<*> -> value.filterIsInstance<String>().forEach(::extractFromRaw)
                }
            }
        }
    }

    // 3. Jo already equipped hai wo bhi wearable list me rahe
    equippedImages.filterNotNull().forEach(::extractFromRaw)

    val result = mutableListOf<MedalItem>()
    val addedImages = mutableSetOf<String>()

    // Catalog ke matched medals
    catalog.forEach { medal ->
        val normImg = medal.video.removePrefix("/")
        val full = medal.video.fullUrl
        if (
            medal.id in foundTokens ||
            normImg in foundTokens ||
            full in foundTokens
        ) {
            if (addedImages.add(normImg)) {
                result.add(medal)
            }
        }
    }

    // Extra reward medals (jo catalog me nahi hain, jaise custom event/family rewards)
    var extraIdx = 0
    foundTokens.forEach { token ->
        if (token in catalogIds) return@forEach
        val normKey = if (token.startsWith("http")) token else token.removePrefix("/")
        if (normKey in ignoredAssets) return@forEach
        if (addedImages.add(normKey)) {
            val imagePath = if (token.startsWith("http")) token else "/$normKey"
            result.add(
                MedalItem(
                    id = "reward_owned_${extraIdx++}",
                    name = "Reward Badge",
                    video = imagePath,
                    previewVideo = imagePath,
                    stars = 1,
                    category = "activity",
                    variant = "black",
                    cardVideoSize = 120,
                    cardVideoTop = 0.5f,
                    sheetVideoSize = 200,
                    sheetVideoTop = 0.5f,
                    tierGroup = null,
                    giftText = "Event reward"
                )
            )
        }
    }

    return result
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedalScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val medalUserId = remember {
        val prefs = context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
        prefs.getString("accountId", null)?.takeIf { it.isNotBlank() } ?: prefs.getString("uid", "").orEmpty()
    }
    var activeTab by remember { mutableStateOf("event") }
    var selectedMedal by remember { mutableStateOf<MedalItem?>(null) }
    var activeTier by remember { mutableIntStateOf(0) }

    var showObtained by remember { mutableStateOf(false) }
    var showUnequipped by remember { mutableStateOf(false) }
    var activeSlotIndex by remember { mutableIntStateOf(-1) }
    var showRules by remember { mutableStateOf(false) }

    // 10 Badge Slots state (persisted per user)
    val equippedSlots = remember(medalUserId) {
        val prefs = context.getSharedPreferences("hurry_equipped_badges", android.content.Context.MODE_PRIVATE)
        mutableStateListOf<String?>().apply {
            for (i in 0 until 10) {
                add(prefs.getString("slot_${medalUserId}_$i", null))
            }
        }
    }

    val medals = remember { getMedalsData() }
    val honorCards = remember(medals) {
        listOfNotNull(
            medals.firstOrNull { it.tierGroup == "rich" },
            medals.firstOrNull { it.tierGroup == "charm" },
            medals.firstOrNull { it.id == "game_1" },
            medals.firstOrNull { it.id == "lucky_1" }
        )
    }
    val familyTierMedals = remember(medals) {
        medals.filter { it.tierGroup == "family" }
    }
    val familyCardMedal = remember(familyTierMedals) {
        familyTierMedals.first()
    }

    // Sirf wahi medals jo rewards me receive hue hain Wear Badge sheet me show honge
    val wearableMedals = remember(medalUserId, showUnequipped, equippedSlots.toList()) {
        loadReceivedRewardMedals(
            context = context,
            userId = medalUserId,
            catalog = medals,
            equippedImages = equippedSlots.toList()
        )
    }

    val honorWearCount = remember(wearableMedals) {
        wearableMedals.count { it.category == "achievement" }
    }
    val eventWearCount = remember(wearableMedals) {
        wearableMedals.count { it.category == "activity" || it.category == "gift" }
    }

    val colorlessFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }

    fun getTierMedals(medal: MedalItem?): List<MedalItem> {
        if (medal == null) return emptyList()
        if (medal.tierGroup == null) return listOf(medal)
        return medals.filter { it.tierGroup == medal.tierGroup }
    }

    val tierMedals = getTierMedals(selectedMedal)
    val displayMedal = tierMedals.getOrNull(activeTier) ?: selectedMedal

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF030B17))
    ) {
        // 1. Fixed Top Background Image
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
                .align(Alignment.TopCenter)
        ) {
            AsyncImage(
                model = "file_000000008f6c82109aa9c53c85841c5b.png".fullUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.55f }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF030B17).copy(alpha = 0.55f),
                                Color(0xFF030B17).copy(alpha = 0.35f),
                                Color(0xFF030B17).copy(alpha = 0.75f)
                            )
                        )
                    )
            )
        }

        // 2. Main Fixed Layout (No animation on main page)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, "Back", tint = Color.White)
                }
                Text(
                    text = "My Badges",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { showRules = true }) {
                    Icon(Icons.Default.HelpOutline, "Rules", tint = Color.White.copy(alpha = 0.9f))
                }
            }

            // 10 Slots Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    repeat(5) { idx ->
                        MedalSlot(
                            equippedImage = equippedSlots[idx],
                            onClick = {
                                activeSlotIndex = idx
                                showUnequipped = true
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    repeat(5) { idx ->
                        val slotIndex = idx + 5
                        MedalSlot(
                            equippedImage = equippedSlots[slotIndex],
                            onClick = {
                                activeSlotIndex = slotIndex
                                showUnequipped = true
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2 Tabs (Wear Sheet ke hisab se dynamic count)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(
                    "honor" to "Honor Badge·$honorWearCount",
                    "event" to "Event Badge·$eventWearCount"
                ).forEach { (key, label) ->
                    val isSelected = activeTab == key
                    val tabShape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(tabShape)
                            .background(
                                if (isSelected) {
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF0E5BB5), Color(0xFF072F6B))
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF071E42).copy(alpha = 0.85f),
                                            Color(0xFF041229).copy(alpha = 0.92f)
                                        )
                                    )
                                }
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFFE5C158) else Color(0xFF28558F).copy(alpha = 0.55f),
                                shape = tabShape
                            )
                            .clickable { activeTab = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) Color.White else Color(0xFFAEC5E3),
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bottom Curved Container
            val bottomShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF9C7A2F),
                                Color(0xFFF3D578),
                                Color(0xFFE5C158),
                                Color(0xFFF3D578),
                                Color(0xFF9C7A2F)
                            )
                        ),
                        shape = bottomShape
                    )
                    .padding(top = 2.dp)
                    .clip(bottomShape)
                    .background(Color(0xFF041126))
                    .clipToBounds()
            ) {
                AsyncImage(
                    model = "file_00000000a8e08210a8a24219461e3ce6.png".fullUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 0.45f }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF030E21).copy(alpha = 0.5f))
                )

                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clipToBounds()
                    ) {
                        if (activeTab == "event") {
                            // 1st Row, 1st Column: Family badge (Colorless, bina animation)
                            item(key = familyCardMedal.id) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            activeTier = 0
                                            selectedMedal = familyCardMedal
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AsyncImage(
                                        model = familyCardMedal.video.fullUrl,
                                        contentDescription = "Family",
                                        contentScale = ContentScale.Fit,
                                        colorFilter = colorlessFilter,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(108.dp)
                                    )
                                    Text(
                                        text = "Family",
                                        color = Color(0xFFE5EEFA),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                }
                            }
                            // 1st Row, 2nd Column (full original size me, bilkul chota nahi hoga)
                            item(
                                key = "native_owned_medals",
                                span = { GridItemSpan(2) }
                            ) {
                                Layout(
                                    content = {
                                        Box {
                                            NativeOwnedMedalShowcase(userId = medalUserId)
                                        }
                                    }
                                ) { measurables, constraints ->
                                    val gapPx = 12.dp.roundToPx()
                                    val span2Width = constraints.maxWidth
                                    val singleColWidth = ((span2Width - gapPx) / 2).coerceAtLeast(1)
                                    val fullGridWidth = (singleColWidth * 3) + (gapPx * 2)
                                    val showcasePlaceable = measurables[0].measure(
                                        constraints.copy(
                                            minWidth = fullGridWidth,
                                            maxWidth = fullGridWidth
                                        )
                                    )
                                    layout(width = span2Width, height = showcasePlaceable.height) {
                                        showcasePlaceable.placeRelative(0, 0)
                                    }
                                }
                            }
                        } else {
                            // Honor Badges: Rich, Charm, Game, Lucky (Colorless, bina animation)
                            items(honorCards, key = { it.id }) { cardMedal ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            activeTier = 0
                                            selectedMedal = cardMedal
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    AsyncImage(
                                        model = cardMedal.video.fullUrl,
                                        contentDescription = cardMedal.name,
                                        contentScale = ContentScale.Fit,
                                        colorFilter = colorlessFilter,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(108.dp)
                                    )
                                    Text(
                                        text = cardMedal.name,
                                        color = Color(0xFFE5EEFA),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // FULL SCREEN BLACK DETAIL DIALOG (POPUP + IMAGE-ONLY SHINE + SPARKLE ON IMAGE)
        if (selectedMedal != null && displayMedal != null) {
            MedalDetailDialog(
                displayMedal = displayMedal,
                tierMedals = tierMedals,
                activeTier = activeTier,
                onSelectTier = { activeTier = it },
                onDismiss = { selectedMedal = null }
            )
        }
    }

    // BOTTOM SHEETS & DIALOGS
    if (showObtained) {
        val list = listOf(
            "CP Level Badge" to "IMG_20260924_132022.png", "Millionaire I" to "IMG_20260924_132038.png", "Charm Star I" to "IMG_20260924_132051.png",
            "Fruit King I" to "IMG_20260924_132022.png", "Millionaire II" to "IMG_20260924_132038.png", "Fruit King II" to "IMG_20260924_132051.png"
        )
        MedalGridBottomSheet("Obtained Medals", list, onDismiss = { showObtained = false })
    }

    if (showUnequipped) {
        val currentSlotImage = equippedSlots.getOrNull(activeSlotIndex)
        WearBadgeBottomSheet(
            selectableMedals = wearableMedals,
            initialSelectedImage = currentSlotImage,
            onSave = { chosenImage ->
                if (activeSlotIndex in 0 until 10) {
                    equippedSlots[activeSlotIndex] = chosenImage
                    val prefs = context.getSharedPreferences("hurry_equipped_badges", android.content.Context.MODE_PRIVATE)
                    prefs.edit().apply {
                        if (chosenImage == null) {
                            remove("slot_${medalUserId}_$activeSlotIndex")
                        } else {
                            putString("slot_${medalUserId}_$activeSlotIndex", chosenImage)
                        }
                    }.apply()
                }
                showUnequipped = false
            },
            onDismiss = { showUnequipped = false }
        )
    }

    if (showRules) {
        RulesBottomSheet(onDismiss = { showRules = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WearBadgeBottomSheet(
    selectableMedals: List<MedalItem>,
    initialSelectedImage: String?,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val buttonShape = RoundedCornerShape(12.dp)
    var selectedImage by remember(initialSelectedImage) { mutableStateOf(initialSelectedImage) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF04142B),
        scrimColor = Color.Black.copy(alpha = 0.45f),
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Wear Badge",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (selectableMedals.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No badges obtained yet",
                        color = Color(0xFFAEC5E3),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                // Sirf rewards me mile hue medals (click par koi blue square border nahi, sirf circle tick)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(selectableMedals, key = { it.id }) { medal ->
                        val isSelected = selectedImage == medal.video
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF081F42).copy(alpha = 0.65f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    selectedImage = if (isSelected) null else medal.video
                                }
                                .padding(8.dp)
                        ) {
                            AsyncImage(
                                model = medal.video.fullUrl,
                                contentDescription = medal.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .align(Alignment.Center)
                            )

                            // Sirf Top-right corner Circle Blue Tick (Koi blue square border nahi)
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1A8CFF))
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 22.dp)
                    .height(48.dp)
                    .clip(buttonShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0E5BB5),
                                Color(0xFF072F6B)
                            )
                        )
                    )
                    .border(1.5.dp, Color(0xFFE5C158), buttonShape)
                    .clickable { onSave(selectedImage) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun MedalDetailDialog(
    displayMedal: MedalItem,
    tierMedals: List<MedalItem>,
    activeTier: Int,
    onSelectTier: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    // Popup spring scale + fade animation (sirf black page par)
    val dialogAlpha = remember { Animatable(0f) }
    val popupScale = remember { Animatable(0.60f) }

    LaunchedEffect(Unit) {
        launch {
            dialogAlpha.animateTo(1f, animationSpec = tween(durationMillis = 220))
        }
        launch {
            popupScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    // Tier change par smooth medal popup bounce
    val medalSwitchScale = remember { Animatable(1f) }
    LaunchedEffect(displayMedal.id) {
        medalSwitchScale.snapTo(0.76f)
        medalSwitchScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
    }

    // Shining sweep progress (sirf medal PNG ke pixels par - koi square nahi)
    val shineTransition = rememberInfiniteTransition(label = "medalImageShine")
    val shineProgress by shineTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "medalImageShineProgress"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dialogAlpha.value }
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = 24.dp)
                    .graphicsLayer {
                        scaleX = popupScale.value
                        scaleY = popupScale.value
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(64.dp))

                // Medal Image with Golden Sunburst behind + Image-only Shining + Sparkle directly on Image
                Box(
                    modifier = Modifier.size(310.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GoldenSunburstEffect(modifier = Modifier.fillMaxSize())

                    Box(
                        modifier = Modifier
                            .size(215.dp)
                            .graphicsLayer {
                                scaleX = medalSwitchScale.value
                                scaleY = medalSwitchScale.value
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (displayMedal.previewVideo.endsWith(".mp4", ignoreCase = true)) {
                            StoreVideoPreview(
                                url = displayMedal.previewVideo.fullUrl,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(4.dp)),
                                mute = true,
                                loop = true
                            )
                        } else {
                            // SrcAtop ensures shine SIRF medal image ke opaque pixels pe chale, square box pe bilkul nahi
                            AsyncImage(
                                model = displayMedal.video.fullUrl,
                                contentDescription = displayMedal.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        val w = size.width
                                        val h = size.height
                                        if (w > 0f && h > 0f) {
                                            val bandWidth = w * 0.30f
                                            val startX = shineProgress * (w + bandWidth) - bandWidth
                                            val shineBrush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color(0xFFFFF3C4).copy(alpha = 0.25f),
                                                    Color.White.copy(alpha = 0.58f),
                                                    Color(0xFFFFE082).copy(alpha = 0.25f),
                                                    Color.Transparent
                                                ),
                                                start = Offset(startX, 0f),
                                                end = Offset(startX + bandWidth, h * 0.78f)
                                            )
                                            drawRect(
                                                brush = shineBrush,
                                                blendMode = BlendMode.SrcAtop
                                            )
                                        }
                                    }
                            )
                        }

                        // Sparkle direct image ke upar
                        MedalSparkleOverlay(
                            modifier = Modifier.fillMaxSize(),
                            sparkleCount = 6
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Medal Name
                Text(
                    text = displayMedal.name,
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Progress / Gift Text
                Text(
                    text = displayMedal.giftText,
                    color = Color(0xFFB8BCC4),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                )

                // Niche wala text (Charm / Game / Lucky ke liye)
                if (displayMedal.descriptionText.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = displayMedal.descriptionText,
                        color = Color(0xFFD1D5DB),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                }

                // Tier Images Row (Original Color, Centered for 3/4 tiers & Horizontal Scroll for 10 tiers)
                if (tierMedals.size > 1) {
                    Spacer(modifier = Modifier.height(22.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                                .padding(horizontal = 4.dp)
                        ) {
                            tierMedals.indices.forEach { i ->
                                if (i > 0) {
                                    Text(
                                        text = ">",
                                        color = Color(0xFF9CA3AF),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    )
                                }
                                val isSelected = activeTier == i
                                val boxShape = RoundedCornerShape(10.dp)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(boxShape)
                                        .background(
                                            if (isSelected) Color(0xFF1A1610) else Color.Transparent
                                        )
                                        .border(
                                            width = if (isSelected) 1.3.dp else 0.dp,
                                            color = if (isSelected) Color(0xFFE5C158) else Color.Transparent,
                                            shape = boxShape
                                        )
                                        .clickable { onSelectTier(i) }
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = TIER_TAB_IMAGES.getOrNull(i)?.fullUrl ?: TIER_TAB_IMAGES.last().fullUrl,
                                        contentDescription = "Tier ${i + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // "Not Obtained" Grey Pill Button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF3E3E40))
                        .padding(horizontal = 18.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Not Obtained",
                        color = Color(0xFFD4D4D8),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun MedalSparkleOverlay(
    modifier: Modifier = Modifier,
    sparkleCount: Int = 6
) {
    val infiniteTransition = rememberInfiniteTransition(label = "medalSparkle")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparklePhase"
    )

    // Sparkle coordinates strictly inside the medal image area
    val points = remember(sparkleCount) {
        listOf(
            Triple(0.32f, 0.28f, 0.0f),
            Triple(0.68f, 0.26f, 1.3f),
            Triple(0.28f, 0.58f, 2.5f),
            Triple(0.72f, 0.54f, 3.7f),
            Triple(0.46f, 0.38f, 4.8f),
            Triple(0.54f, 0.70f, 1.9f)
        ).take(sparkleCount)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val baseRadius = (minOf(w, h) * 0.055f).coerceIn(4.dp.toPx(), 12.dp.toPx())

        points.forEachIndexed { idx, (fx, fy, offset) ->
            val twinkle = ((sin((phase + offset).toDouble()) + 1.0) / 2.0).toFloat()
            val alpha = (0.10f + twinkle * 0.90f).coerceIn(0f, 1f)
            val r = baseRadius * (0.45f + twinkle * 0.75f)
            val inner = r * 0.24f
            val cx = w * fx
            val cy = h * fy
            val starColor = if (idx % 2 == 0) Color(0xFFFFF4C2) else Color.White

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFE082).copy(alpha = alpha * 0.62f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = r * 1.45f
                ),
                radius = r * 1.45f,
                center = Offset(cx, cy)
            )

            val starPath = Path().apply {
                moveTo(cx, cy - r)
                lineTo(cx + inner, cy - inner)
                lineTo(cx + r, cy)
                lineTo(cx + inner, cy + inner)
                lineTo(cx, cy + r)
                lineTo(cx - inner, cy + inner)
                lineTo(cx - r, cy)
                lineTo(cx - inner, cy - inner)
                close()
            }
            drawPath(path = starPath, color = starColor.copy(alpha = alpha))
        }
    }
}

@Composable
fun GoldenSunburstEffect(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "sunburst")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sunburstRotation"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.80f
        val rayCount = 18

        // Soft Golden Radial Glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFDF7A).copy(alpha = 0.45f),
                    Color(0xFFD9A12B).copy(alpha = 0.20f),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 0.85f
            ),
            radius = radius * 0.85f,
            center = center
        )

        // Rotating Golden Rays
        rotate(degrees = rotation, pivot = center) {
            val stepAngle = 360f / rayCount
            for (i in 0 until rayCount) {
                val startDeg = i * stepAngle
                val halfSpread = stepAngle * 0.28f
                val rad1 = Math.toRadians((startDeg - halfSpread).toDouble())
                val rad2 = Math.toRadians((startDeg + halfSpread).toDouble())

                val path = Path().apply {
                    moveTo(center.x, center.y)
                    lineTo(
                        center.x + (radius * cos(rad1)).toFloat(),
                        center.y + (radius * sin(rad1)).toFloat()
                    )
                    lineTo(
                        center.x + (radius * cos(rad2)).toFloat(),
                        center.y + (radius * sin(rad2)).toFloat()
                    )
                    close()
                }
                drawPath(
                    path = path,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFE694).copy(alpha = 0.58f),
                            Color(0xFFE0A82E).copy(alpha = 0.28f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    )
                )
            }
        }
    }
}

// HELPER UI COMPONENTS
@Composable
fun MedalSlot(
    equippedImage: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = (equippedImage ?: "IMG_20261120_123855.png").fullUrl,
            contentDescription = if (equippedImage != null) "Equipped Badge" else "Badge Slot",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedalGridBottomSheet(title: String, items: List<Pair<String, String>>, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF2A1B5E),
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.6f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                textAlign = TextAlign.Center
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(items.size) { index ->
                    val (name, img) = items[index]
                    Column(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1E1245))
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AsyncImage(
                            model = img.fullUrl,
                            contentDescription = null,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentScale = ContentScale.Fit
                        )
                        Text(
                            text = name,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RulesBottomSheet(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val cardShape = RoundedCornerShape(14.dp)
        val buttonShape = RoundedCornerShape(12.dp)
        val goldenBorderBrush = Brush.verticalGradient(
            listOf(Color(0xFFF3D578), Color(0xFFC59B38), Color(0xFFE5C158))
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .clip(cardShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0B4182),
                                Color(0xFF072957),
                                Color(0xFF041A3B)
                            )
                        )
                    )
                    .border(1.5.dp, goldenBorderBrush, cardShape)
                    .clickable(enabled = false) {}
                    .padding(horizontal = 22.dp, vertical = 26.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Introduction",
                        style = TextStyle(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, Color(0xFFFCE28B), Color(0xFFE5B83B))
                            ),
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 22.dp)
                    )

                    RuleItemRow(
                        number = "1.",
                        text = "Badges are divided into Event Badges and Honor Badges. You can tap the badges on the Medal Wall to know how to get them."
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    RuleItemRow(
                        number = "2.",
                        text = "You can wear up to 10 badges at the same time. They will be displayed in your Info Card and Room Chat Area."
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    RuleItemRow(
                        number = "3.",
                        text = "Some badges are time-limited and expired ones cannot be worn."
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(buttonShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1055A3), Color(0xFF0A3973))
                                )
                            )
                            .border(1.5.dp, Color(0xFFE5C158), buttonShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Got it",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RuleItemRow(number: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = number,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 22.sp,
            modifier = Modifier.width(24.dp)
        )
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.95f),
            fontSize = 14.sp,
            lineHeight = 22.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

fun getMedalsData(): List<MedalItem> = listOf(
    // Honor: Rich (All 10 Tier Medal Images)
    MedalItem("rich_1", "Rich", "/IMG_20261123_235528.png", "/IMG_20261123_235528.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_2", "Rich", "/IMG_20261123_235607.png", "/IMG_20261123_235607.png", 2, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_3", "Rich", "/IMG_20261123_235628.png", "/IMG_20261123_235628.png", 3, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_4", "Rich", "/IMG_20261123_235643.png", "/IMG_20261123_235643.png", 4, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_5", "Rich", "/IMG_20261123_235703.png", "/IMG_20261123_235703.png", 5, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_6", "Rich", "/IMG_20261123_235722.png", "/IMG_20261123_235722.png", 6, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_7", "Rich", "/IMG_20261123_235749.png", "/IMG_20261123_235749.png", 7, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_8", "Rich", "/IMG_20261123_235806.png", "/IMG_20261123_235806.png", 8, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_9", "Rich", "/IMG_20261123_235821.png", "/IMG_20261123_235821.png", 9, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),
    MedalItem("rich_10", "Rich", "/IMG_20261123_235841.png", "/IMG_20261123_235841.png", 10, "achievement", "black", 120, 0.5f, 200, 0.5f, "rich", "Send gifts to earn"),

    // Honor: Charm (3 Tier Medal Images)
    MedalItem("charm_1", "Charm", "/IMG_20261202_200251.png", "/IMG_20261202_200251.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, "charm", "0/30000000000", "Receive Gift & Obtained Medal"),
    MedalItem("charm_2", "Charm", "/IMG_20261202_200342.png", "/IMG_20261202_200342.png", 2, "achievement", "black", 120, 0.5f, 200, 0.5f, "charm", "0/20000000000", "Receive Gift & Obtained Medal"),
    MedalItem("charm_3", "Charm", "/IMG_20261202_200322.png", "/IMG_20261202_200322.png", 3, "achievement", "black", 120, 0.5f, 200, 0.5f, "charm", "0/10000000000", "Receive Gift & Obtained Medal"),

    // Honor: Game
    MedalItem("game_1", "Game", "/IMG_20261202_200400.png", "/IMG_20261202_200400.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, null, "0/50000000000", "Play any games Win the coins & obtained Medal"),

    // Honor: Lucky
    MedalItem("lucky_1", "Lucky", "/IMG_20261202_200417.png", "/IMG_20261202_200417.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, null, "0/300000000000", "Send Lucky gift and Win rewards In lucky gift & Obtained"),

    // Event: Family (4 Tier Medal Images)
    MedalItem("family_1", "Family", "/IMG_20261117_210225.png", "/IMG_20261117_210225.png", 1, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward"),
    MedalItem("family_2", "Family", "/IMG_20261117_210250.png", "/IMG_20261117_210250.png", 2, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward"),
    MedalItem("family_3", "Family", "/IMG_20261117_210313.png", "/IMG_20261117_210313.png", 3, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward"),
    MedalItem("family_4", "Family", "/IMG_20261117_210200.png", "/IMG_20261117_210200.png", 4, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward")
)
