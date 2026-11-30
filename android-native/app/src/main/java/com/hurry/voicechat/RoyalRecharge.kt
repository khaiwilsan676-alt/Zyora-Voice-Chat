package com.hurry.voicechat

import android.content.Context
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val BgDarkPurple = Color(0xFF1A0224)
private val CardTopPurple = Color(0xFF42075B)
private val CardBottomPurple = Color(0xFF390550)
private val CardBorderLavender = Color(0xFF9F74B8)
private val DarkPillBg = Color(0xFF21022E)
private val DarkPillBorder = Color(0xFF5A2A73)
private val GoldQuoteText = Color(0xFFEBD07C)
private val AvatarGoldRing = Color(0xFFE9C97C)

// Reward box exact colors from zoomed card image
private val RewardBoxBgTop = Color(0xFF230433)
private val RewardBoxBgBottom = Color(0xFF170223)
private val RewardOuterGold = Color(0xFFE2C084)
private val RewardInnerGold = Color(0xFFA67B43)
private val OrnamentLightGold = Color(0xFFF6D99C)
private val OrnamentDarkGold = Color(0xFFC58E43)

private data class EventRewardItem(
    val title: String,
    val subtitle: String
)

private data class EventLevelTier(
    val level: Int,
    val points: Int,
    val rewards: List<EventRewardItem>
)

private fun loadAssetBitmap(context: Context, paths: List<String>): ImageBitmap? {
    for (path in paths) {
        try {
            context.assets.open(path).use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                if (bmp != null) return bmp.asImageBitmap()
            }
        } catch (_: Exception) {
            // Next path try hoga
        }
    }
    return null
}

@Composable
fun RoyalRecharge(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current

    // Top background image (public/file_000000003580821182d6c10760b020c5.png)
    val topBannerBitmap = remember {
        loadAssetBitmap(
            context,
            listOf(
                "public/file_000000003580821182d6c10760b020c5.png",
                "Public/file_000000003580821182d6c10760b020c5.png",
                "file_000000003580821182d6c10760b020c5.png"
            )
        )
    }

    // Star icon image (Public/file_00000000477c8211931ad75d3a1cebb6.png)
    val starBitmap = remember {
        loadAssetBitmap(
            context,
            listOf(
                "Public/file_00000000477c8211931ad75d3a1cebb6.png",
                "public/file_00000000477c8211931ad75d3a1cebb6.png",
                "file_00000000477c8211931ad75d3a1cebb6.png"
            )
        )
    }

    // User state (Apne room/user state se bind kar sakte hain)
    val userName = "Shubh"
    val userId = "563021252"
    val currentLevel = 0
    val currentPoints = 0
    val targetPoints = 40000

    // Live countdown timer
    var remainingSeconds by remember { mutableIntStateOf((7 * 3600) + (52 * 60) + 27) }
    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
    }

    val formattedTimer = remember(remainingSeconds) {
        val h = remainingSeconds / 3600
        val m = (remainingSeconds % 3600) / 60
        val s = remainingSeconds % 60
        String.format("%02d:%02d:%02d", h, m, s)
    }

    // Lv.1 to Lv.8 rewards list (Cards andar se khali rahenge, neeche text rahega)
    val levels = remember {
        listOf(
            EventLevelTier(
                level = 1,
                points = 40000,
                rewards = listOf(
                    EventRewardItem("Coins", "400")
                )
            ),
            EventLevelTier(
                level = 2,
                points = 80000,
                rewards = listOf(
                    EventRewardItem("Coins", "800"),
                    EventRewardItem("Theme", "1 Days")
                )
            ),
            EventLevelTier(
                level = 3,
                points = 120000,
                rewards = listOf(
                    EventRewardItem("Coins", "1200"),
                    EventRewardItem("Theme", "1 Days")
                )
            ),
            EventLevelTier(
                level = 4,
                points = 160000,
                rewards = listOf(
                    EventRewardItem("Bubble", "1 Days"),
                    EventRewardItem("Theme", "1 Days"),
                    EventRewardItem("Frame", "1 Days"),
                    EventRewardItem("Coins", "1600")
                )
            ),
            EventLevelTier(
                level = 5,
                points = 200000,
                rewards = listOf(
                    EventRewardItem("Bubble", "1 Days"),
                    EventRewardItem("Theme", "1 Days"),
                    EventRewardItem("Coins", "2000"),
                    EventRewardItem("Frame", "1 Days")
                )
            ),
            EventLevelTier(
                level = 6,
                points = 400000,
                rewards = listOf(
                    EventRewardItem("Bubble", "1 Days"),
                    EventRewardItem("Theme", "1 Days"),
                    EventRewardItem("Frame", "1 Days"),
                    EventRewardItem("Coins", "4000")
                )
            ),
            EventLevelTier(
                level = 7,
                points = 800000,
                rewards = listOf(
                    EventRewardItem("Bubble", "1 Days"),
                    EventRewardItem("Frame", "1 Days"),
                    EventRewardItem("Coins", "8000"),
                    EventRewardItem("Theme", "1 Days")
                )
            ),
            EventLevelTier(
                level = 8,
                points = 1500000,
                rewards = listOf(
                    EventRewardItem("Bubble", "1 Days"),
                    EventRewardItem("Coins", "15000"),
                    EventRewardItem("Theme", "1 Days"),
                    EventRewardItem("Frame", "1 Days")
                )
            )
        )
    }

    val progressFraction = (currentPoints.toFloat() / targetPoints.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDarkPurple)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // 1. Top Background Image with Exact 5% Bottom Mix Fade
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp)
                ) {
                    if (topBannerBitmap != null) {
                        Image(
                            bitmap = topBannerBitmap,
                            contentDescription = "The Royal Recharger Banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF4B1966), BgDarkPurple)
                                    )
                                )
                        )
                    }

                    // Bottom 5% mix fade into BgDarkPurple
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.95f to Color.Transparent,
                                    1.00f to BgDarkPurple
                                )
                            )
                    )
                }
            }

            // 2. Quote Text
            item {
                Text(
                    text = "\"Welcome to The Royal Recharger.\n" +
                        "You can earn points by recharging\n" +
                        "1coin = 1point\n" +
                        "Anyone who reaches the corresponding point\n" +
                        "level will receive the mentioned rewards\"",
                    color = GoldQuoteText,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }

            // 3. User Status Card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.verticalGradient(listOf(CardTopPurple, CardBottomPurple))
                        )
                        .border(1.dp, CardBorderLavender, RoundedCornerShape(14.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .border(2.5.dp, AvatarGoldRing, CircleShape)
                                .padding(3.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White, CircleShape)
                                .background(Color(0xFF2B103A)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = userName.take(1).uppercase(),
                                color = GoldQuoteText,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column {
                            Text(
                                text = userName,
                                color = Color.White,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Serif
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "ID: $userId",
                                color = Color.White.copy(alpha = 0.94f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Countdown Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(DarkPillBg)
                            .border(0.7.dp, DarkPillBorder, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        ClockIcon(size = 15.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ends in: $formattedTimer",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Lv.0 & Star + 0/40000
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Lv.$currentLevel",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoyalStarIcon(bitmap = starBitmap, size = 18.dp)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "$currentPoints/$targetPoints",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Progress Bar Track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(DarkPillBg)
                    ) {
                        if (progressFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progressFraction)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFFFFDE7A), Color(0xFFF3A724))
                                        )
                                    )
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }

            // 4. Level Cards (Lv.1 to Lv.8) with Empty Ornate Reward Frames + Text Below
            items(levels, key = { it.level }) { tier ->
                LevelTierCard(
                    tier = tier,
                    starBitmap = starBitmap
                )
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        // Top-left Back Button
        Box(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 12.dp, top = 8.dp)
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f))
                .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "‹",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(y = (-1).dp)
            )
        }
    }
}

@Composable
private fun LevelTierCard(
    tier: EventLevelTier,
    starBitmap: ImageBitmap?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(CardTopPurple, CardBottomPurple))
            )
            .border(1.dp, CardBorderLavender, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Level Header Pill: "Lv.1: [star] 40000"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(DarkPillBg)
                .border(0.7.dp, DarkPillBorder, RoundedCornerShape(50))
                .padding(horizontal = 22.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Lv.${tier.level}:",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            RoyalStarIcon(bitmap = starBitmap, size = 22.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tier.points.toString(),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (tier.rewards.size <= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top
            ) {
                tier.rewards.forEach { reward ->
                    RewardItemSlot(
                        item = reward,
                        modifier = Modifier.width(86.dp)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                tier.rewards.forEach { reward ->
                    RewardItemSlot(
                        item = reward,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun RewardItemSlot(
    item: EventRewardItem,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Exact Ornate Double-Gold Square Card (Andar se bilkul khali, aap baad me content daal sakte hain)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            // Inner dark background + empty slot for your future reward image
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(RewardBoxBgTop, RewardBoxBgBottom)
                        )
                    ),
                contentAlignment = Alignment.Center,
                content = content
            )

            // Double Gold Frame + 4 Edge 3D Faceted Golden Ornaments (Exact match to zoomed image)
            Canvas(modifier = Modifier.matchParentSize()) {
                val pad = 4.dp.toPx()
                val left = pad
                val top = pad
                val right = size.width - pad
                val bottom = size.height - pad
                val boxW = right - left
                val boxH = bottom - top

                val outerStroke = 1.25.dp.toPx()
                val innerGap = 2.6.dp.toPx()
                val innerStroke = 0.85.dp.toPx()

                // 1. Outer champagne-gold border
                drawRect(
                    color = RewardOuterGold,
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    style = Stroke(width = outerStroke)
                )

                // 2. Inner thin gold border
                drawRect(
                    color = RewardInnerGold,
                    topLeft = Offset(left + innerGap, top + innerGap),
                    size = Size(boxW - innerGap * 2f, boxH - innerGap * 2f),
                    style = Stroke(width = innerStroke)
                )

                // 3. Four-sided 3D faceted triangular ornaments on top, bottom, left, right
                val halfBase = 6.5.dp.toPx()
                val tipOut = 3.6.dp.toPx()
                val midX = size.width / 2f
                val midY = size.height / 2f

                // Top ornament
                drawPath(
                    Path().apply {
                        moveTo(midX, top - tipOut)
                        lineTo(midX - halfBase, top)
                        lineTo(midX, top)
                        close()
                    },
                    color = OrnamentLightGold
                )
                drawPath(
                    Path().apply {
                        moveTo(midX, top - tipOut)
                        lineTo(midX, top)
                        lineTo(midX + halfBase, top)
                        close()
                    },
                    color = OrnamentDarkGold
                )

                // Bottom ornament
                drawPath(
                    Path().apply {
                        moveTo(midX, bottom + tipOut)
                        lineTo(midX - halfBase, bottom)
                        lineTo(midX, bottom)
                        close()
                    },
                    color = OrnamentLightGold
                )
                drawPath(
                    Path().apply {
                        moveTo(midX, bottom + tipOut)
                        lineTo(midX, bottom)
                        lineTo(midX + halfBase, bottom)
                        close()
                    },
                    color = OrnamentDarkGold
                )

                // Left ornament
                drawPath(
                    Path().apply {
                        moveTo(left - tipOut, midY)
                        lineTo(left, midY - halfBase)
                        lineTo(left, midY)
                        close()
                    },
                    color = OrnamentLightGold
                )
                drawPath(
                    Path().apply {
                        moveTo(left - tipOut, midY)
                        lineTo(left, midY)
                        lineTo(left, midY + halfBase)
                        close()
                    },
                    color = OrnamentDarkGold
                )

                // Right ornament
                drawPath(
                    Path().apply {
                        moveTo(right + tipOut, midY)
                        lineTo(right, midY - halfBase)
                        lineTo(right, midY)
                        close()
                    },
                    color = OrnamentLightGold
                )
                drawPath(
                    Path().apply {
                        moveTo(right + tipOut, midY)
                        lineTo(right, midY)
                        lineTo(right, midY + halfBase)
                        close()
                    },
                    color = OrnamentDarkGold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Reward Name (e.g., Coins, Theme, Bubble, Frame)
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(2.dp))

        // Reward Value / Duration (e.g., 400, 1 Days)
        Text(
            text = item.subtitle,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RoyalStarIcon(
    bitmap: ImageBitmap?,
    size: Dp
) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Royal Star",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size)
        )
    } else {
        Canvas(modifier = Modifier.size(size)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val outerR = this.size.minDimension / 2f
            val innerR = outerR * 0.46f
            val path = Path()
            for (i in 0 until 10) {
                val angle = (-90.0 + i * 36.0) * PI / 180.0
                val r = if (i % 2 == 0) outerR else innerR
                val x = cx + (r * cos(angle)).toFloat()
                val y = cy + (r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(
                path = path,
                brush = Brush.verticalGradient(listOf(Color(0xFFA8F2FF), Color(0xFF4CA8FF)))
            )
            drawPath(
                path = path,
                color = Color(0xFFF6D265),
                style = Stroke(width = size.toPx() * 0.09f)
            )
        }
    }
}

@Composable
private fun ClockIcon(size: Dp, color: Color) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = size.toPx() * 0.12f
        val radius = (this.size.minDimension - stroke) / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width = stroke)
        )
        drawLine(
            color = color,
            start = center,
            end = Offset(center.x, center.y - radius * 0.55f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = center,
            end = Offset(center.x + radius * 0.45f, center.y + radius * 0.2f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}
