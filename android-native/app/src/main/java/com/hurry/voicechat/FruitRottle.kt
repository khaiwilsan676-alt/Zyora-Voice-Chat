package com.hurry.voicechat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

private const val FR_BG = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/file_00000000904082118b60ee02b0204e4b.png"
private const val FR_LOGO = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_140756.png"
private const val FR_TABLE = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_130909.png"
private const val FR_TRAY = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132200.png"
private const val FR_COIN = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/file_00000000e56882119c217d508b6733dc.png"
private const val FR_CROWN = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261128_122234.png"
private const val FR_CLOSE = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133257.png"

@Composable
private fun FrLoadingPage(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val barShape = RoundedCornerShape(50)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF1A120B))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        AsyncImage(
            model = FR_BG,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // Subtle dim overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
        )

        // Top Title: Fruit Rottle
        Text(
            text = "Fruit Rottle",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp),
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black,
            fontFamily = FontFamily.Serif,
            fontStyle = FontStyle.Italic,
            style = TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.65f),
                    offset = Offset(0f, 2f),
                    blurRadius = 4f
                )
            )
        )

        // Center Game Logo
        AsyncImage(
            model = FR_LOGO,
            contentDescription = "Fruit Rottle",
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-14).dp)
                .size(126.dp),
            contentScale = ContentScale.Fit
        )

        // Bottom Golden-Bordered Glossy Blue Striped Loading Bar (same as previous games)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, bottom = 26.dp)
                .height(25.dp)
                .shadow(elevation = 6.dp, shape = barShape, clip = false)
                .clip(barShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF562C05),
                            Color(0xFF7E460A),
                            Color(0xFF693706)
                        )
                    )
                )
                .border(
                    width = 2.8.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF8B8),
                            Color(0xFFFFDA3E),
                            Color(0xFFE09200),
                            Color(0xFFFFE56D)
                        )
                    ),
                    shape = barShape
                )
                .padding(2.8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(barShape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    // Subtle inner top shadow on dark brown track
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.36f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.42f
                        )
                    )

                    val fillWidth = size.width * clampedProgress
                    if (fillWidth > 0f) {
                        clipRect(left = 0f, top = 0f, right = fillWidth, bottom = size.height) {
                            // Glossy Blue Base Fill
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF8BE8FF),
                                        Color(0xFF21A6FF),
                                        Color(0xFF006EE6),
                                        Color(0xFF0047AB)
                                    )
                                ),
                                size = size
                            )

                            // Diagonal Glossy Stripes
                            val stripeWidth = 14.dp.toPx()
                            val stripeGap = 15.dp.toPx()
                            val step = stripeWidth + stripeGap
                            val slant = size.height * 0.85f
                            var x = -slant
                            while (x < size.width + slant) {
                                val stripePath = Path().apply {
                                    moveTo(x, size.height)
                                    lineTo(x + slant, 0f)
                                    lineTo(x + slant + stripeWidth, 0f)
                                    lineTo(x + stripeWidth, size.height)
                                    close()
                                }
                                drawPath(
                                    path = stripePath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.52f),
                                            Color(0xFFB3F0FF).copy(alpha = 0.28f),
                                            Color(0xFF66D1FF).copy(alpha = 0.16f)
                                        )
                                    )
                                )
                                x += step
                            }

                            // Top Glossy Shine Strip
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.50f),
                                        Color.White.copy(alpha = 0.12f),
                                        Color.Transparent
                                    ),
                                    startY = 0f,
                                    endY = size.height * 0.50f
                                ),
                                size = Size(size.width, size.height * 0.50f)
                            )
                        }
                    }
                }

                Text(
                    text = "${(clampedProgress * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.75f),
                            offset = Offset(0f, 1.2f),
                            blurRadius = 2.5f
                        )
                    )
                )
            }
        }
    }
}

@Composable
private fun FrTop3Patti(
    scores: List<String> = listOf("1.6K", "1.5K", "1.0K"),
    onlineCount: String = "25",
    modifier: Modifier = Modifier
) {
    val outerShape = RoundedCornerShape(10.dp)
    val tileShape = RoundedCornerShape(7.dp)
    val goldBorder = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFFFF7B8),
            Color(0xFFFFD14D),
            Color(0xFFB9720A),
            Color(0xFFFFE27A)
        )
    )

    Row(
        modifier = modifier
            .shadow(elevation = 4.dp, shape = outerShape, clip = false)
            .clip(outerShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF633008),
                        Color(0xFF421C04),
                        Color(0xFF2B1002)
                    )
                )
            )
            .border(width = 1.6.dp, brush = goldBorder, shape = outerShape)
            .padding(horizontal = 3.dp, vertical = 2.5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Tile 1: TOP3 Golden Badge
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(tileShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF2A0),
                            Color(0xFFF5BC24),
                            Color(0xFFC27406),
                            Color(0xFFE09E14)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFFFBE0), Color(0xFFFFD863), Color(0xFF9C5904))
                    ),
                    shape = tileShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.52f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.52f
                    ),
                    topLeft = Offset(size.width * 0.06f, size.height * 0.05f),
                    size = Size(size.width * 0.88f, size.height * 0.45f),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
            }

            // Thick outlined TOP3 text
            Text(
                text = "TOP3",
                color = Color(0xFF3A1900),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    drawStyle = Stroke(
                        width = 4.2f,
                        join = StrokeJoin.Round
                    )
                )
            )
            Text(
                text = "TOP3",
                color = Color(0xFFFFFCEB),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                softWrap = false
            )
        }

        // Tiles 2..4: Top 3 Player Slots
        scores.take(3).forEachIndexed { idx, score ->
            val bgColors = when (idx) {
                0 -> listOf(Color(0xFF5C3E2E), Color(0xFF2D1B12))
                1 -> listOf(Color(0xFF3E4A36), Color(0xFF1F271A))
                else -> listOf(Color(0xFF344754), Color(0xFF19242C))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(tileShape)
                    .background(Brush.verticalGradient(bgColors))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFFFEE9C), Color(0xFFC88219))
                        ),
                        shape = tileShape
                    )
            ) {
                // Stylized player avatar silhouette
                Canvas(Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    // Head
                    drawCircle(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFEED3B4), Color(0xFFC69972))
                        ),
                        radius = size.minDimension * 0.22f,
                        center = Offset(cx, size.height * 0.34f)
                    )
                    // Shoulders
                    drawArc(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFD6B99B), Color(0xFF8B6B4F))
                        ),
                        startAngle = 180f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(cx - size.width * 0.38f, size.height * 0.54f),
                        size = Size(size.width * 0.76f, size.height * 0.56f)
                    )
                }

                // Bottom dark translucent score bar
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(11.dp)
                        .background(Color.Black.copy(alpha = 0.68f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = score,
                        color = Color.White,
                        fontSize = 7.5.sp,
                        lineHeight = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Tile 5: Group / Online People Count Tile
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(tileShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFBA7C1E),
                            Color(0xFF935A0E),
                            Color(0xFF7B4707)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFFF4B2), Color(0xFFC47F14))
                    ),
                    shape = tileShape
                )
        ) {
            // 3-Person Golden Group Icon
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.68f)
                    .align(Alignment.TopCenter)
            ) {
                val w = size.width
                val h = size.height
                val outlineColor = Color(0xFF703B04)
                val sideFill = Brush.verticalGradient(
                    listOf(Color(0xFFFFE585), Color(0xFFD99220))
                )
                val mainFill = Brush.verticalGradient(
                    listOf(Color(0xFFFFF4B8), Color(0xFFEAA426))
                )

                // Left person
                drawCircle(
                    brush = sideFill,
                    radius = h * 0.19f,
                    center = Offset(w * 0.27f, h * 0.44f)
                )
                drawArc(
                    brush = sideFill,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * 0.06f, h * 0.62f),
                    size = Size(w * 0.42f, h * 0.70f)
                )

                // Right person
                drawCircle(
                    brush = sideFill,
                    radius = h * 0.19f,
                    center = Offset(w * 0.73f, h * 0.44f)
                )
                drawArc(
                    brush = sideFill,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * 0.52f, h * 0.62f),
                    size = Size(w * 0.42f, h * 0.70f)
                )

                // Center front person (slightly taller)
                drawCircle(
                    color = outlineColor,
                    radius = h * 0.255f,
                    center = Offset(w * 0.50f, h * 0.35f)
                )
                drawCircle(
                    brush = mainFill,
                    radius = h * 0.225f,
                    center = Offset(w * 0.50f, h * 0.35f)
                )
                drawArc(
                    color = outlineColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * 0.20f, h * 0.55f),
                    size = Size(w * 0.60f, h * 0.86f)
                )
                drawArc(
                    brush = mainFill,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * 0.23f, h * 0.58f),
                    size = Size(w * 0.54f, h * 0.82f)
                )
            }

            // Bottom light-gold strip with count
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(11.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFEE9F),
                                Color(0xFFE3B140)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = onlineCount,
                    color = Color(0xFF472000),
                    fontSize = 8.sp,
                    lineHeight = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun FrResultPatti(
    resultFruitUrls: List<String>,
    modifier: Modifier = Modifier
) {
    val outerPill = RoundedCornerShape(50)
    val innerPill = RoundedCornerShape(50)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Golden Bevel Pill Frame + Dark Teal Inner Capsule + Side Diamond Studs
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(elevation = 4.dp, shape = outerPill, clip = false)
                .clip(outerPill)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFF8BF),
                            Color(0xFFFFD84E),
                            Color(0xFFC47908),
                            Color(0xFFFFE574)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFCE0),
                            Color(0xFFE8A419),
                            Color(0xFF7D4502)
                        )
                    ),
                    shape = outerPill
                )
                .padding(horizontal = 4.5.dp, vertical = 2.6.dp)
        ) {
            // Inner Teal-Green Glossy Pill Background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(innerPill)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0A4B52),
                                Color(0xFF062E38),
                                Color(0xFF083942),
                                Color(0xFF0E5A59)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF39A39E),
                                Color(0xFF135C63),
                                Color(0xFF49B5AA)
                            )
                        ),
                        shape = innerPill
                    )
            ) {
                // Subtle glossy top strip inside teal capsule
                Canvas(Modifier.fillMaxSize()) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = size.height * 0.45f
                        ),
                        topLeft = Offset(size.height * 0.35f, 1.dp.toPx()),
                        size = Size(size.width - size.height * 0.70f, size.height * 0.38f),
                        cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                    )
                }
            }
        }

        // Left & Right Golden Diamond Studs on Outer Rim
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height * 0.5f
            val rX = 3.2.dp.toPx()
            val rY = 2.4.dp.toPx()

            listOf(3.2.dp.toPx(), size.width - 3.2.dp.toPx()).forEach { cx ->
                val diamond = Path().apply {
                    moveTo(cx, cy - rY)
                    lineTo(cx + rX, cy)
                    lineTo(cx, cy + rY)
                    lineTo(cx - rX, cy)
                    close()
                }
                drawPath(
                    path = diamond,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFFFEF0), Color(0xFFFFD859), Color(0xFFB56E06))
                    )
                )
                drawPath(
                    path = diamond,
                    color = Color(0xFF7D4502).copy(alpha = 0.7f),
                    style = Stroke(width = 0.7.dp.toPx(), join = StrokeJoin.Round)
                )
            }
        }

        // Content Row: "Result:" + Fruit Icons (first with NEW badge) + Golden Arrow
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Result:",
                color = Color(0xFFFFE9A3),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.75f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f
                    )
                )
            )

            Spacer(Modifier.width(3.dp))

            // Fruit history icons row
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                resultFruitUrls.forEachIndexed { idx, url ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            modifier = Modifier
                                .size(19.dp)
                                .offset(y = if (idx == 0) (-1).dp else 0.dp),
                            contentScale = ContentScale.Fit
                        )

                        // Yellow "NEW" pill badge under the latest (first) fruit
                        if (idx == 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .offset(y = 2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xFFFFF66B),
                                                Color(0xFFFFDE17)
                                            )
                                        )
                                    )
                                    .border(
                                        width = 0.6.dp,
                                        color = Color(0xFF5C3400),
                                        shape = RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 2.5.dp, vertical = 0.5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "NEW",
                                    color = Color(0xFF2B1600),
                                    fontSize = 5.5.sp,
                                    lineHeight = 5.5.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.width(2.dp))

            // Golden Right-Pointing Play/Arrow Triangle
            Canvas(modifier = Modifier.size(width = 7.dp, height = 10.dp)) {
                val arrow = Path().apply {
                    moveTo(0f, 0.5.dp.toPx())
                    lineTo(size.width, size.height * 0.5f)
                    lineTo(0f, size.height - 0.5.dp.toPx())
                    close()
                }
                drawPath(
                    path = arrow,
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFFFFF6C2), Color(0xFFFFCE52), Color(0xFFD68816))
                    )
                )
                drawPath(
                    path = arrow,
                    color = Color(0xFF5E3102).copy(alpha = 0.7f),
                    style = Stroke(width = 0.7.dp.toPx(), join = StrokeJoin.Round)
                )
            }
        }
    }
}

@Composable
private fun FrLuckBadge(
    topLine: String,
    bottomLine: String,
    fillColors: List<Color>,
    borderColors: List<Color>,
    modifier: Modifier = Modifier
) {
    val pillShape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .shadow(elevation = 4.dp, shape = pillShape, clip = false)
            .clip(pillShape)
            .background(Brush.verticalGradient(fillColors))
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(borderColors),
                shape = pillShape
            ),
        contentAlignment = Alignment.Center
    ) {
        // Glossy top shine highlight
        Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f),
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.55f
                ),
                topLeft = Offset(size.width * 0.08f, size.height * 0.06f),
                size = Size(size.width * 0.84f, size.height * 0.44f),
                cornerRadius = CornerRadius(size.height * 0.5f, size.height * 0.5f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = topLine,
                color = Color.White,
                fontSize = 8.5.sp,
                lineHeight = 8.5.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f
                    )
                )
            )
            Text(
                text = bottomLine,
                color = Color.White,
                fontSize = 8.5.sp,
                lineHeight = 8.5.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f
                    )
                )
            )
        }
    }
}

@Composable
private fun FrAlarmClockIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.56f
        val r = minOf(w, h) * 0.36f

        // Little legs at bottom
        drawLine(
            color = Color(0xFFFFD8A8),
            start = Offset(cx - r * 0.55f, cy + r * 0.72f),
            end = Offset(cx - r * 0.82f, cy + r * 1.08f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color(0xFFFFD8A8),
            start = Offset(cx + r * 0.55f, cy + r * 0.72f),
            end = Offset(cx + r * 0.82f, cy + r * 1.08f),
            strokeWidth = w * 0.11f,
            cap = StrokeCap.Round
        )

        // Top twin bells
        drawCircle(
            color = Color(0xFFFFD8A8),
            radius = r * 0.34f,
            center = Offset(cx - r * 0.72f, cy - r * 0.76f)
        )
        drawCircle(
            color = Color(0xFFFFD8A8),
            radius = r * 0.34f,
            center = Offset(cx + r * 0.72f, cy - r * 0.76f)
        )

        // Outer metallic rim
        drawCircle(
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFF3D6), Color(0xFFFFB870), Color(0xFFD96A32))
            ),
            radius = r * 1.02f,
            center = Offset(cx, cy)
        )

        // Inner clock face
        drawCircle(
            color = Color(0xFF7D2510),
            radius = r * 0.76f,
            center = Offset(cx, cy)
        )

        // Clock hands
        drawLine(
            color = Color.White,
            start = Offset(cx, cy),
            end = Offset(cx, cy - r * 0.48f),
            strokeWidth = w * 0.08f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White,
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.38f, cy + r * 0.16f),
            strokeWidth = w * 0.08f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun FrTimerBanner(
    secondsLeft: Int,
    modifier: Modifier = Modifier
) {
    val formatted = "00:${secondsLeft.coerceAtLeast(0).toString().padStart(2, '0')}"
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val slant = size.height * 0.34f
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width - slant, size.height * 0.90f)
                quadraticTo(
                    size.width - slant * 1.15f,
                    size.height,
                    size.width - slant * 1.65f,
                    size.height
                )
                lineTo(slant * 1.65f, size.height)
                quadraticTo(
                    slant * 1.15f,
                    size.height,
                    slant,
                    size.height * 0.90f
                )
                close()
            }

            // Reddish-brown glossy ribbon base
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFD1602B),
                        Color(0xFF9F3614),
                        Color(0xFF6B1E08)
                    )
                )
            )

            // Top glossy shine
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    startY = 0f,
                    endY = size.height * 0.45f
                )
            )

            // Subtle warm border
            drawPath(
                path = path,
                color = Color(0xFFE58C52).copy(alpha = 0.65f),
                style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(bottom = 1.dp)
        ) {
            FrAlarmClockIcon(Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatted,
                color = Color(0xFFFFF4E6),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f
                    )
                )
            )
        }
    }
}

@Composable
private fun FrMultiplierText(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Thick black outline
        Text(
            text = text,
            color = Color(0xFF120A00),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(
                drawStyle = Stroke(
                    width = 4.2f,
                    join = StrokeJoin.Round
                )
            )
        )
        // Bright golden-yellow fill
        Text(
            text = text,
            color = Color(0xFFFFE552),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun FrZeroRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "0",
            color = Color(0xFFF5F5F5),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.7f),
                    offset = Offset(0f, 1f),
                    blurRadius = 1.5f
                )
            )
        )
        Text(
            text = "0",
            color = Color(0xFFDCEB8C),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.7f),
                    offset = Offset(0f, 1f),
                    blurRadius = 1.5f
                )
            )
        )
    }
}

@Composable
private fun FrRepeatButton(
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val outerShape = RoundedCornerShape(9.dp)
    val innerShape = RoundedCornerShape(6.5.dp)

    Box(
        modifier = modifier
            .shadow(elevation = 5.dp, shape = outerShape, clip = false)
            .clip(outerShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFF7F8FA),
                        Color(0xFFC5C9D0),
                        Color(0xFF7D828A),
                        Color(0xFFA9AEB6)
                    )
                )
            )
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White,
                        Color(0xFF9EA3AB),
                        Color(0xFF4F5359)
                    )
                ),
                shape = outerShape
            )
            .clickable(onClick = onClick)
            .padding(3.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFC8CCD2),
                            Color(0xFF9499A1),
                            Color(0xFF777C84),
                            Color(0xFF9BA0A8)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF5D6168),
                            Color(0xFF838890),
                            Color(0xFFD5D9DF)
                        )
                    ),
                    shape = innerShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Top metallic gloss reflection
            Canvas(Modifier.fillMaxSize()) {
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.50f
                    ),
                    topLeft = Offset(2.dp.toPx(), 1.5.dp.toPx()),
                    size = Size(size.width - 4.dp.toPx(), size.height * 0.44f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            // Thick dark outlined "Repeat" text
            Text(
                text = "Repeat",
                color = Color(0xFF45494F),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    drawStyle = Stroke(
                        width = 4.2f,
                        join = StrokeJoin.Round
                    )
                )
            )
            Text(
                text = "Repeat",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.45f),
                        offset = Offset(0f, 1f),
                        blurRadius = 1.5f
                    )
                )
            )
        }
    }
}

@Composable
private fun FrGoldenBottomPill(
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.CenterStart,
    content: @Composable BoxScope.() -> Unit
) {
    val outerShape = RoundedCornerShape(9.dp)
    val innerShape = RoundedCornerShape(7.dp)

    Box(
        modifier = modifier
            .shadow(elevation = 3.dp, shape = outerShape, clip = false)
            .clip(outerShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFEE9F),
                        Color(0xFFCA8C2A),
                        Color(0xFF7D480B),
                        Color(0xFFD69A37)
                    )
                )
            )
            .padding(1.6.dp)
            .clip(innerShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF5D2D0C),
                        Color(0xFF461F07),
                        Color(0xFF391704)
                    )
                )
            )
            .border(
                width = 0.8.dp,
                color = Color(0xFF9C5E18).copy(alpha = 0.65f),
                shape = innerShape
            ),
        contentAlignment = contentAlignment,
        content = content
    )
}

@Composable
private fun FrBottomDock(
    selectedChipIndex: Int,
    onSelectChip: (Int) -> Unit,
    totalBet: Int = 16300,
    mineBet: Int = 0,
    userCoins: Int = 13,
    todayProfit: Int = 0,
    bigWinnerName: String = "flx Ozkan Kaan",
    bigWinnerAmount: String = "4.40M",
    onRepeatClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val chips = listOf(
        "IMG_20261121_102630.png",
        "IMG_20261121_102707.png",
        "IMG_20261121_102752.png",
        "IMG_20261121_102814.png",
        "IMG_20261121_102835.png"
    )

    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // Row: Total & Mine text right above the chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 1.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Total: $totalBet",
                color = Color(0xFFF6E3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.75f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f
                    )
                )
            )
            Text(
                text = "Mine: $mineBet",
                color = Color(0xFFF6E3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.75f),
                        offset = Offset(0f, 1f),
                        blurRadius = 2f
                    )
                )
            )
        }

        // Chips + Repeat Button sitting on top of existing FR_TRAY PNG
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            AsyncImage(
                model = FR_TRAY,
                contentDescription = "Chips tray",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                contentScale = ContentScale.FillWidth
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    chips.forEachIndexed { idx, chip ->
                        val isSelected = idx == selectedChipIndex
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectChip(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            // Bright golden-yellow glow halo behind selected chip
                            if (isSelected) {
                                Canvas(Modifier.fillMaxSize()) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFFFFF87A).copy(alpha = 0.95f),
                                                Color(0xFFFFD92E).copy(alpha = 0.70f),
                                                Color(0xFFFFB700).copy(alpha = 0.25f),
                                                Color.Transparent
                                            )
                                        ),
                                        radius = size.minDimension * 0.54f
                                    )
                                }
                            }

                            AsyncImage(
                                model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/$chip",
                                contentDescription = "Bet chip",
                                modifier = Modifier.size(if (isSelected) 41.dp else 39.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                FrRepeatButton(
                    onClick = onRepeatClick,
                    modifier = Modifier
                        .width(78.dp)
                        .height(35.dp)
                )
            }
        }

        // Bottom Dark Brown Strip: Balance + Today's profit + Big Winner Patti
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF542009),
                            Color(0xFF3E1605),
                            Color(0xFF331103)
                        )
                    )
                )
                .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: Balance Pill + Today's Profit Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(29.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Coin with '+' badge + User Balance Pill
                Box(
                    modifier = Modifier
                        .weight(0.38f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    FrGoldenBottomPill(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 5.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = userCoins.toString(),
                            color = Color(0xFFFFF3D4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 26.dp, end = 8.dp)
                        )
                    }

                    // Existing Coin PNG with small golden '+' badge
                    Box(
                        modifier = Modifier
                            .size(27.dp)
                            .align(Alignment.CenterStart)
                    ) {
                        AsyncImage(
                            model = FR_COIN,
                            contentDescription = "Coins",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        Canvas(
                            modifier = Modifier
                                .size(11.dp)
                                .align(Alignment.BottomEnd)
                                .offset(x = 1.dp, y = 1.dp)
                        ) {
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val arm = size.minDimension * 0.36f
                            // Dark outline cross
                            drawLine(
                                color = Color(0xFF471E02),
                                start = Offset(cx - arm, cy),
                                end = Offset(cx + arm, cy),
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFF471E02),
                                start = Offset(cx, cy - arm),
                                end = Offset(cx, cy + arm),
                                strokeWidth = 4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            // Bright golden cross
                            drawLine(
                                color = Color(0xFFFFE574),
                                start = Offset(cx - arm, cy),
                                end = Offset(cx + arm, cy),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFFFFE574),
                                start = Offset(cx, cy - arm),
                                end = Offset(cx, cy + arm),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                // Right: Today's profit Pill
                FrGoldenBottomPill(
                    modifier = Modifier
                        .weight(0.62f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Today's profit:",
                            color = Color(0xFFF3DEC0),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(5.dp))
                        AsyncImage(
                            model = FR_COIN,
                            contentDescription = "Coins",
                            modifier = Modifier.size(17.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = todayProfit.toString(),
                            color = Color(0xFFFFF3D4),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Row 2: Full-width Big Winner Patti
            FrGoldenBottomPill(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(29.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Big Winner",
                        color = Color(0xFFF3DEC0),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )

                    Spacer(Modifier.width(8.dp))

                    // Vertical Divider
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(Color(0xFFC99D63).copy(alpha = 0.7f))
                    )

                    Spacer(Modifier.width(10.dp))

                    // Crown Image (public/IMG_20261128_122234.png)
                    AsyncImage(
                        model = FR_CROWN,
                        contentDescription = "Crown",
                        modifier = Modifier.size(22.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(Modifier.width(6.dp))

                    // Winner Circular Avatar
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF5D3A29), Color(0xFF2B170F))
                                )
                            )
                            .border(1.dp, Color(0xFFFFDF85), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val cx = size.width * 0.5f
                            drawCircle(
                                color = Color(0xFFEBC8A6),
                                radius = size.minDimension * 0.22f,
                                center = Offset(cx, size.height * 0.36f)
                            )
                            drawArc(
                                color = Color(0xFFC9A07A),
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = true,
                                topLeft = Offset(cx - size.width * 0.38f, size.height * 0.56f),
                                size = Size(size.width * 0.76f, size.height * 0.54f)
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    // Winner Name
                    Text(
                        text = bigWinnerName,
                        color = Color(0xFFF3DEC0),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(Modifier.width(6.dp))

                    // Coin + Winning Amount
                    AsyncImage(
                        model = FR_COIN,
                        contentDescription = "Coins",
                        modifier = Modifier.size(17.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(Modifier.width(3.dp))

                    Text(
                        text = bigWinnerAmount,
                        color = Color(0xFFFFD84D),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )

                    Spacer(Modifier.width(8.dp))

                    // Right Arrow '>'
                    Canvas(modifier = Modifier.size(width = 6.dp, height = 10.dp)) {
                        val path = Path().apply {
                            moveTo(1.dp.toPx(), 1.dp.toPx())
                            lineTo(size.width - 1.dp.toPx(), size.height * 0.5f)
                            lineTo(1.dp.toPx(), size.height - 1.dp.toPx())
                        }
                        drawPath(
                            path = path,
                            color = Color(0xFFF3DEC0),
                            style = Stroke(
                                width = 1.4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrRulesDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(15.dp)
    val scrollState = rememberScrollState()

    // Full-screen dim backdrop
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        // Compact centered dialog container with overhanging top-right Close icon
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .fillMaxHeight(0.56f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            // Golden-bordered Rules Card
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp, end = 8.dp)
                    .shadow(elevation = 10.dp, shape = cardShape, clip = false)
                    .clip(cardShape)
                    .background(Color(0xFF281205))
                    .border(
                        width = 2.4.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFF8C2),
                                Color(0xFFFFD857),
                                Color(0xFFB87412),
                                Color(0xFFFFE57F)
                            )
                        ),
                        shape = cardShape
                    )
            ) {
                // Top Magenta/Purple Glossy Header ("Rule")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFB52D78),
                                    Color(0xFF8C1C5B),
                                    Color(0xFF661142)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // Subtle glossy sheen + festive dot lights on header
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.24f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = size.height * 0.48f
                            )
                        )
                        val dotCount = 12
                        val step = size.width / (dotCount + 1)
                        for (i in 1..dotCount) {
                            val x = step * i
                            drawCircle(
                                color = Color(0xFFFFA8DC).copy(alpha = 0.20f),
                                radius = 2.2.dp.toPx(),
                                center = Offset(x, size.height * 0.30f)
                            )
                            drawCircle(
                                color = Color(0xFFFFA8DC).copy(alpha = 0.14f),
                                radius = 1.8.dp.toPx(),
                                center = Offset(x + step * 0.5f, size.height * 0.72f)
                            )
                        }
                    }

                    Text(
                        text = "Rule",
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.6f),
                                offset = Offset(0f, 1.2f),
                                blurRadius = 2.5f
                            )
                        )
                    )

                    // Thin golden divider under header
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(1.2.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFFB87412),
                                        Color(0xFFFFEE9E),
                                        Color(0xFFB87412)
                                    )
                                )
                            )
                    )
                }

                // Body with same main-screen FR_BG background (dimmed) + Scrollable Rules text
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AsyncImage(
                        model = FR_BG,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )

                    // Dim warm-brown overlay over FR_BG for clean text readability
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF361805).copy(alpha = 0.74f),
                                        Color(0xFF2A1103).copy(alpha = 0.78f),
                                        Color(0xFF210C02).copy(alpha = 0.82f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Betting stage",
                            color = Color(0xFFFFDF5C),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "The fruit wheel has 8 betting areas, and players can bet in any area; each betting area has a betting limit, and you cannot continue betting after reaching the limit. You can choose multiple areas to bet in a single game. BIG LUCK and SUPER LUCK are special reward modes and cannot be bet on.",
                            color = Color(0xFFF9E076),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Text(
                            text = "Prize-awarding stage: After the game starts, the fruit turntable starts to spin, and the position where the pointer finally stops is the winning area of this time.",
                            color = Color(0xFFF9E076),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Text(
                            text = "-When the pointer finally stops at BIG LUCK, the special reward mode is triggered, the pointer will become 2, restart the turntable, and the final 2 positions are both the current reward area;",
                            color = Color(0xFFF9E076),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Text(
                            text = "-When the pointer finally stops at SUPER LUCK, the special reward mode is triggered, the pointer will become 3, restart the turntable, and the final 3 positions are all the current reward area;",
                            color = Color(0xFFF9E076),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Text(
                            text = "-Special mode will not hit BIG or SUPER LUCK again, and the reward area in special mode will not be repeated.",
                            color = Color(0xFFF9E076),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Spacer(Modifier.height(2.dp))

                        Text(
                            text = "Awarding stage",
                            color = Color(0xFFFFDF5C),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = "After the winning fruit is confirmed, players who placed bets on the winning area will receive coins based on their bet amount multiplied by the corresponding fruit multiplier.",
                            color = Color(0xFFF9E076),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Same Top Cross Icon PNG overhanging Top-Right Corner
            AsyncImage(
                model = FR_CLOSE,
                contentDescription = "Close Rules",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(30.dp)
                    .clickable(onClick = onDismiss),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
fun FruitRottle(onClose: () -> Unit = {}) {
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    var timerSeconds by remember { mutableIntStateOf(25) }
    var selectedChipIndex by remember { mutableIntStateOf(0) }
    var showRules by remember { mutableStateOf(false) }
    val animatedProgress by animateFloatAsState(progress, label = "fruit-rottle-loading")
    val sheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.70f

    BackHandler {
        if (showRules) {
            showRules = false
        } else {
            onClose()
        }
    }
    LaunchedEffect(Unit) {
        for (step in 1..100) {
            progress = step / 100f
            delay(24L)
        }
        delay(120L)
        loading = false
    }

    LaunchedEffect(loading) {
        if (!loading) {
            while (true) {
                delay(1000L)
                timerSeconds = if (timerSeconds > 0) timerSeconds - 1 else 25
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.50f))) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight),
            color = Color.Transparent,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        ) {
            if (loading) {
                FrLoadingPage(progress = animatedProgress)
            } else {
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(FR_BG, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

                    // Table + Exact Overlays (BIG LUCK, Super LUCK, Timer, Fruits + Multipliers + 0)
                    val fruits = listOf(
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132222.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132241.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132303.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132323.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132342.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132408.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132430.png",
                        "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132449.png"
                    )
                    val resultHistory = listOf(
                        fruits[2], fruits[3], fruits[1], fruits[3],
                        fruits[5], fruits[1], fruits[7], fruits[2]
                    )
                    val topMultipliers = listOf("24X", "7X", "5X", "3X")
                    val bottomMultipliers = listOf("50X", "9X", "14X", "10X")
                    val colWeights = listOf(0.95f, 1.05f, 1.05f, 0.95f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 86.dp, bottom = 140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 5.dp)
                        ) {
                            AsyncImage(
                                model = FR_TABLE,
                                contentDescription = "Fruit Rottle table",
                                modifier = Modifier.fillMaxWidth(),
                                contentScale = ContentScale.FillWidth
                            )

                            BoxWithConstraints(modifier = Modifier.matchParentSize()) {
                                val tableW = maxWidth
                                val tableH = maxHeight

                                if (tableW > 0.dp && tableH > 0.dp) {
                                    // Top Center: BIG LUCK Badge
                                    FrLuckBadge(
                                        topLine = "BIG",
                                        bottomLine = "LUCK",
                                        fillColors = listOf(
                                            Color(0xFF9DF0FF),
                                            Color(0xFF33B9F0),
                                            Color(0xFF0E7CB8),
                                            Color(0xFF1495D1)
                                        ),
                                        borderColors = listOf(
                                            Color(0xFFE6FCFF),
                                            Color(0xFF52D6FF),
                                            Color(0xFF0C7BB3)
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = tableH * 0.042f)
                                            .width(tableW * 0.145f)
                                            .height(tableH * 0.125f)
                                    )

                                    // Timer Ribbon right above the middle green card
                                    FrTimerBanner(
                                        secondsLeft = timerSeconds,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = tableH * 0.160f)
                                            .width(tableW * 0.255f)
                                            .height(tableH * 0.078f)
                                    )

                                    // Middle Fixed Green Grid Overlay (Only Fruit images + Multipliers + 0)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(
                                                start = tableW * 0.132f,
                                                end = tableW * 0.132f,
                                                top = tableH * 0.232f,
                                                bottom = tableH * 0.222f
                                            )
                                    ) {
                                        // Top Row: Multiplier at top, Fruit in center, 0s at bottom
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                        ) {
                                            topMultipliers.forEachIndexed { index, mult ->
                                                Column(
                                                    modifier = Modifier
                                                        .weight(colWeights[index])
                                                        .fillMaxHeight()
                                                        .padding(vertical = 2.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    FrMultiplierText(
                                                        text = mult,
                                                        modifier = Modifier.padding(
                                                            start = if (index == 0) 10.dp else 0.dp,
                                                            end = if (index == 3) 10.dp else 0.dp
                                                        )
                                                    )
                                                    AsyncImage(
                                                        model = fruits[index],
                                                        contentDescription = null,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                                        contentScale = ContentScale.Fit
                                                    )
                                                    FrZeroRow()
                                                }
                                            }
                                        }

                                        // Bottom Row: 0s at top, Fruit in center, Multiplier at bottom
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                        ) {
                                            bottomMultipliers.forEachIndexed { index, mult ->
                                                Column(
                                                    modifier = Modifier
                                                        .weight(colWeights[index])
                                                        .fillMaxHeight()
                                                        .padding(vertical = 2.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    FrZeroRow()
                                                    AsyncImage(
                                                        model = fruits[index + 4],
                                                        contentDescription = null,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 4.dp, vertical = 1.dp),
                                                        contentScale = ContentScale.Fit
                                                    )
                                                    FrMultiplierText(
                                                        text = mult,
                                                        modifier = Modifier.padding(
                                                            start = if (index == 0) 10.dp else 0.dp,
                                                            end = if (index == 3) 10.dp else 0.dp
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Bottom Center: Super LUCK Badge
                                    FrLuckBadge(
                                        topLine = "Super",
                                        bottomLine = "LUCK",
                                        fillColors = listOf(
                                            Color(0xFFEFA3FF),
                                            Color(0xFFC246DE),
                                            Color(0xFF831AA3),
                                            Color(0xFF9B24BA)
                                        ),
                                        borderColors = listOf(
                                            Color(0xFFFCE0FF),
                                            Color(0xFFD968F2),
                                            Color(0xFF7A1996)
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = tableH * 0.042f)
                                            .width(tableW * 0.145f)
                                            .height(tableH * 0.125f)
                                    )
                                }
                            }
                        }
                    }

                    // Row 1 Top Middle: TOP 3 Patti (between Help and Settings + Close)
                    FrTop3Patti(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(start = 52.dp, end = 94.dp, top = 10.dp)
                            .height(38.dp)
                    )

                    // Row 2 Middle (Task icon row, right below TOP 3): Result Patti
                    FrResultPatti(
                        resultFruitUrls = resultHistory,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(start = 52.dp, end = 52.dp, top = 53.dp)
                            .height(32.dp)
                    )

                    AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133121.png", "Help", Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp).size(34.dp).clickable { showRules = true }, contentScale = ContentScale.Fit)
                    AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133146.png", null, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 52.dp).size(34.dp), contentScale = ContentScale.Fit)
                    AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133209.png", null, Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 52.dp).size(34.dp), contentScale = ContentScale.Fit)
                    AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133235.png", "Settings", Modifier.align(Alignment.TopEnd).padding(end = 54.dp, top = 12.dp).size(34.dp), contentScale = ContentScale.Fit)
                    AsyncImage(FR_CLOSE, "Close", Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 12.dp).size(34.dp).clickable { onClose() }, contentScale = ContentScale.Fit)

                    // Bottom Dock: Total/Mine + Chips & Repeat on FR_TRAY + Balance/Today's Profit + Big Winner
                    FrBottomDock(
                        selectedChipIndex = selectedChipIndex,
                        onSelectChip = { selectedChipIndex = it },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    // Rules Popup Overlay (centered, scrollable, same FR_BG dimmed + same FR_CLOSE)
                    if (showRules) {
                        FrRulesDialog(
                            onDismiss = { showRules = false }
                        )
                    }
                }
            }
        }
    }
}
