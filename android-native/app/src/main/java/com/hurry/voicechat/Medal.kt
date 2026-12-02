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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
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
    val giftText: String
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

    // Sirf wahi medals jo rewards me receive hue hain (Wear Badge sheet me saare show nahi honge)
    val receivedRewardKeys = remember(medalUserId, showUnequipped) {
        val prefs = context.getSharedPreferences("hurry_reward_medals", android.content.Context.MODE_PRIVATE)
        val userOwned = prefs.getStringSet("owned_medals_$medalUserId", emptySet()).orEmpty()
        val globalOwned = prefs.getStringSet("owned_medals", emptySet()).orEmpty()
        (userOwned + globalOwned)
            .map { it.trim().removePrefix("/") }
            .filter { it.isNotEmpty() }
            .toSet()
    }

    // Jo badges rewards me receive hue hain sirf wahi Wear Badge sheet me available rahenge
    val wearableMedals = remember(medals, receivedRewardKeys) {
        val matchedFromCatalog = medals.filter { medal ->
            val normalizedVideo = medal.video.removePrefix("/")
            receivedRewardKeys.contains(medal.id) || receivedRewardKeys.contains(normalizedVideo)
        }
        val matchedKeys = matchedFromCatalog
            .flatMap { listOf(it.id, it.video.removePrefix("/")) }
            .toSet()
        val extraRewardMedals = receivedRewardKeys
            .filter { it !in matchedKeys && (it.contains(".") || it.startsWith("http")) }
            .mapIndexed { idx, img ->
                val imagePath = if (img.startsWith("http")) img else "/$img"
                MedalItem(
                    id = "reward_owned_$idx",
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
            }
        matchedFromCatalog + extraRewardMedals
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

        // 2. Main Fixed Layout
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
                            // 1st Row, 1st Column: Family badge (Colorless, bina transparent hue)
                            item(key = familyCardMedal.id) {
                                MedalGridCardItem(
                                    imageUrl = familyCardMedal.video.fullUrl,
                                    name = "Family",
                                    colorFilter = colorlessFilter,
                                    onClick = {
                                        activeTier = 0
                                        selectedMedal = familyCardMedal
                                    }
                                )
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
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            MedalShiningOverlay(
                                                modifier = Modifier.fillMaxSize(),
                                                shineAlpha = 0.28f
                                            )
                                            MedalSparkleOverlay(
                                                modifier = Modifier.fillMaxSize(),
                                                sparkleCount = 5
                                            )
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
                                    val totalHeight = showcasePlaceable.height
                                    val fxPlaceable = if (totalHeight > 0 && measurables.size > 1) {
                                        measurables[1].measure(
                                            Constraints.fixed(
                                                width = singleColWidth,
                                                height = totalHeight
                                            )
                                        )
                                    } else {
                                        null
                                    }

                                    layout(width = span2Width, height = totalHeight) {
                                        showcasePlaceable.placeRelative(0, 0)
                                        fxPlaceable?.placeRelative(0, 0)
                                    }
                                }
                            }
                        } else {
                            // Honor Badges: Rich, Charm, Game, Lucky (Colorless, bina transparent hue)
                            items(honorCards, key = { it.id }) { cardMedal ->
                                MedalGridCardItem(
                                    imageUrl = cardMedal.video.fullUrl,
                                    name = cardMedal.name,
                                    colorFilter = colorlessFilter,
                                    onClick = {
                                        activeTier = 0
                                        selectedMedal = cardMedal
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // FULL SCREEN MEDAL DETAIL DIALOG (POPUP + GOLDEN SHINE + SPARKLE ANIMATION)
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

@Composable
private fun MedalGridCardItem(
    imageUrl: String,
    name: String,
    colorFilter: ColorFilter?,
    onClick: () -> Unit
) {
    val popScale = remember { Animatable(0.85f) }
    LaunchedEffect(imageUrl) {
        popScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = imageUrl,
                contentDescription = name,
                contentScale = ContentScale.Fit,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
            MedalShiningOverlay(
                modifier = Modifier.fillMaxSize(),
                durationMillis = 3000,
                shineAlpha = 0.22f
            )
            MedalSparkleOverlay(
                modifier = Modifier.fillMaxSize(),
                sparkleCount = 4
            )
        }
        Text(
            text = name,
            color = Color(0xFFE5EEFA),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = 8.dp)
        )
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
                // Top se 1st row, 2nd row, 3rd row... (sirf received reward medals)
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
                        val itemScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.04f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "wearItemScale"
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    scaleX = itemScale
                                    scaleY = itemScale
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF081F42).copy(alpha = 0.65f))
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color(0xFF1A8CFF) else Color(0xFF1B3B6B).copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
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

                            MedalShiningOverlay(
                                modifier = Modifier.fillMaxSize(),
                                durationMillis = 2400,
                                shineAlpha = 0.28f
                            )
                            MedalSparkleOverlay(
                                modifier = Modifier.fillMaxSize(),
                                sparkleCount = 4
                            )

                            // Top-right corner Circle Blue Tick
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
    // Popup spring scale + fade animation
    val dialogAlpha = remember { Animatable(0f) }
    val popupScale = remember { Animatable(0.58f) }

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

    // Tier change par bhi smooth medal pop animation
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

    // Subtle breathing float pulse
    val pulseTransition = rememberInfiniteTransition(label = "medalPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "medalPulseScale"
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

                // Medal Image with Golden Sunburst + Shining + Sparkle + Popup Animation
                Box(
                    modifier = Modifier.size(310.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GoldenSunburstEffect(modifier = Modifier.fillMaxSize())

                    MedalSparkleOverlay(
                        modifier = Modifier.fillMaxSize(),
                        sparkleCount = 8
                    )

                    Box(
                        modifier = Modifier
                            .size(215.dp)
                            .graphicsLayer {
                                val combined = medalSwitchScale.value * pulseScale
                                scaleX = combined
                                scaleY = combined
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
                            AsyncImage(
                                model = displayMedal.video.fullUrl,
                                contentDescription = displayMedal.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        MedalShiningOverlay(
                            modifier = Modifier.fillMaxSize(),
                            durationMillis = 2200,
                            shineAlpha = 0.42f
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

                // Subtitle / Gift Text
                Text(
                    text = displayMedal.giftText,
                    color = Color(0xFFB8BCC4),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center
                )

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

                // "Not Obtained" Grey Pill Button (Same as Screenshot)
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

                // Bottom Text
                Text(
                    text = "The event has ended",
                    color = Color(0xFF8E8E93),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier.padding(bottom = 26.dp)
                )
            }
        }
    }
}

@Composable
fun MedalShiningOverlay(
    modifier: Modifier = Modifier,
    durationMillis: Int = 2600,
    shineAlpha: Float = 0.35f
) {
    val infiniteTransition = rememberInfiniteTransition(label = "medalShine")
    val progress by infiniteTransition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shineProgress"
    )

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val bandWidth = w * 0.34f
        val startX = progress * (w + bandWidth) - bandWidth
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xFFFFF3C4).copy(alpha = shineAlpha * 0.55f),
                Color.White.copy(alpha = shineAlpha),
                Color(0xFFFFE082).copy(alpha = shineAlpha * 0.55f),
                Color.Transparent
            ),
            start = Offset(startX, 0f),
            end = Offset(startX + bandWidth, h * 0.78f)
        )
        drawRect(brush = brush)
    }
}

@Composable
fun MedalSparkleOverlay(
    modifier: Modifier = Modifier,
    sparkleCount: Int = 8
) {
    val infiniteTransition = rememberInfiniteTransition(label = "medalSparkle")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sparklePhase"
    )

    val points = remember(sparkleCount) {
        listOf(
            Triple(0.18f, 0.22f, 0.0f),
            Triple(0.84f, 0.18f, 1.1f),
            Triple(0.12f, 0.62f, 2.2f),
            Triple(0.88f, 0.58f, 3.3f),
            Triple(0.28f, 0.84f, 4.4f),
            Triple(0.76f, 0.82f, 5.2f),
            Triple(0.50f, 0.10f, 1.7f),
            Triple(0.52f, 0.90f, 3.9f)
        ).take(sparkleCount)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val baseRadius = (minOf(w, h) * 0.055f).coerceIn(3.5.dp.toPx(), 13.dp.toPx())

        points.forEachIndexed { idx, (fx, fy, offset) ->
            val twinkle = ((sin((phase + offset).toDouble()) + 1.0) / 2.0).toFloat()
            val alpha = (0.12f + twinkle * 0.88f).coerceIn(0f, 1f)
            val r = baseRadius * (0.45f + twinkle * 0.75f)
            val inner = r * 0.25f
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
                    radius = r * 1.5f
                ),
                radius = r * 1.5f,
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
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sunburstGlowPulse"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.80f
        val rayCount = 18

        // Soft Golden Radial Glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFFFDF7A).copy(alpha = (0.48f * glowPulse).coerceAtMost(0.70f)),
                    Color(0xFFD9A12B).copy(alpha = (0.22f * glowPulse).coerceAtMost(0.35f)),
                    Color.Transparent
                ),
                center = center,
                radius = radius * 0.85f * glowPulse
            ),
            radius = radius * 0.85f * glowPulse,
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
        if (equippedImage != null) {
            MedalShiningOverlay(
                modifier = Modifier.fillMaxSize(),
                durationMillis = 2500,
                shineAlpha = 0.32f
            )
            MedalSparkleOverlay(
                modifier = Modifier.fillMaxSize(),
                sparkleCount = 3
            )
        }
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
    val popupScale = remember { Animatable(0.75f) }
    val popupAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { popupAlpha.animateTo(1f, animationSpec = tween(200)) }
        launch {
            popupScale.animateTo(
                1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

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
                .graphicsLayer { alpha = popupAlpha.value }
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .graphicsLayer {
                        scaleX = popupScale.value
                        scaleY = popupScale.value
                    }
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
    MedalItem("charm_1", "Charm", "/IMG_20261202_200251.png", "/IMG_20261202_200251.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, "charm", "0/30000000000"),
    MedalItem("charm_2", "Charm", "/IMG_20261202_200342.png", "/IMG_20261202_200342.png", 2, "achievement", "black", 120, 0.5f, 200, 0.5f, "charm", "0/20000000000"),
    MedalItem("charm_3", "Charm", "/IMG_20261202_200322.png", "/IMG_20261202_200322.png", 3, "achievement", "black", 120, 0.5f, 200, 0.5f, "charm", "0/10000000000"),

    // Honor: Game
    MedalItem("game_1", "Game", "/IMG_20261202_200400.png", "/IMG_20261202_200400.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, null, "0/50000000000"),

    // Honor: Lucky
    MedalItem("lucky_1", "Lucky", "/IMG_20261202_200417.png", "/IMG_20261202_200417.png", 1, "achievement", "black", 120, 0.5f, 200, 0.5f, null, "0/300000000000"),

    // Event: Family (4 Tier Medal Images)
    MedalItem("family_1", "Family", "/IMG_20261117_210225.png", "/IMG_20261117_210225.png", 1, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward"),
    MedalItem("family_2", "Family", "/IMG_20261117_210250.png", "/IMG_20261117_210250.png", 2, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward"),
    MedalItem("family_3", "Family", "/IMG_20261117_210313.png", "/IMG_20261117_210313.png", 3, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward"),
    MedalItem("family_4", "Family", "/IMG_20261117_210200.png", "/IMG_20261117_210200.png", 4, "activity", "black", 120, 0.5f, 200, 0.5f, "family", "Family event reward")
)
