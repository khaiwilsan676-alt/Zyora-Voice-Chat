package com.hurry.voicechat

import android.content.Context
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.pow
import kotlin.random.Random

private const val FR_BG = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_00000000904082118b60ee02b0204e4b.png"
private const val FR_LOGO = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_140756.png"
private const val FR_TABLE = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_130909.png"
private const val FR_TRAY = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132200.png"
private const val FR_COIN = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_00000000e56882119c217d508b6733dc.png"
private const val FR_CROWN = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261128_122234.png"
private const val FR_RANK_TOP = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_133324.png"
private const val FR_RANK_1 = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261128_122234.png"
private const val FR_RANK_2 = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261128_122215.png"
private const val FR_RANK_3 = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261128_122154.png"
private const val FR_HELP = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_133121.png"
private const val FR_SETTINGS = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_133235.png"
private const val FR_CLOSE = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_133257.png"
private const val FR_WIN_MARK = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261126_144416.png"

private const val FR_CHIP_CLICK_SOUND = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/VID_20261129_060333_539_bsl.mp4"
private const val FR_BACKGROUND_MUSIC = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/VID_20261129_060213_881_bsl.mp4"
private const val FR_WINNER_SOUND = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/VID_20261128_054730_977_bsl.mp4"

private enum class FrSlotType {
    FRUIT,
    BIG_LUCK,
    SUPER_LUCK
}

private data class FrWheelSlot(
    val xFrac: Float,
    val yFrac: Float,
    val fruitIndex: Int,
    val type: FrSlotType = FrSlotType.FRUIT
)

private data class FrWinnerEntry(
    val rankIconUrl: String,
    val nickname: String,
    val reward: String,
    val avatarColors: List<Color>,
    val avatarUrl: String = ""
)

private data class FrBetCoin(
    val id: Long,
    val xFraction: Float,
    val yFraction: Float,
    val dx: Float,
    val dy: Float,
    val delayMs: Long
)

private data class FrRoundOutcome(
    val firstStop: Int,
    val isSpecialLuck: Boolean,
    val winningSlots: List<Int>
)

@Composable
private fun FrBetCoinItem(
    coin: FrBetCoin,
    modifier: Modifier = Modifier,
    onFinished: (Long) -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(coin.id) {
        if (coin.delayMs > 0L) delay(coin.delayMs)
        progress.animateTo(1f, animationSpec = tween(420, easing = FastOutSlowInEasing))
        onFinished(coin.id)
    }
    AsyncImage(
        model = FR_COIN,
        contentDescription = null,
        modifier = modifier.graphicsLayer {
            translationX = coin.dx.dp.toPx() * progress.value
            translationY = coin.dy.dp.toPx() * progress.value
            scaleX = 1f - progress.value * 0.42f
            scaleY = 1f - progress.value * 0.42f
            alpha = 1f - progress.value
        },
        contentScale = ContentScale.Fit
    )
}

private val FR_DUMMY_TOP3 = listOf(
    FrWinnerEntry(
        rankIconUrl = FR_RANK_1,
        nickname = "Player",
        reward = "0",
        avatarColors = listOf(Color(0xFF704531), Color(0xFF331B11))
    ),
    FrWinnerEntry(
        rankIconUrl = FR_RANK_2,
        nickname = "Player",
        reward = "0",
        avatarColors = listOf(Color(0xFF474E78), Color(0xFF1F2238))
    ),
    FrWinnerEntry(
        rankIconUrl = FR_RANK_3,
        nickname = "Player",
        reward = "0",
        avatarColors = listOf(Color(0xFF2D2D33), Color(0xFF0E0E12))
    )
)

// Exact 26-slot clockwise outer track (slightly more spaced out & outward)
private val FR_WHEEL_SLOTS = listOf(
    FrWheelSlot(0.500f, 0.098f, -1, FrSlotType.BIG_LUCK), // 0: BIG LUCK
    // Top-Right -> Right Curve -> Bottom-Right
    FrWheelSlot(0.608f, 0.098f, 0), // 1: Bell
    FrWheelSlot(0.698f, 0.098f, 5), // 2: Banana
    FrWheelSlot(0.784f, 0.116f, 2), // 3: Apple
    FrWheelSlot(0.858f, 0.178f, 3), // 4: Peach
    FrWheelSlot(0.916f, 0.285f, 4), // 5: Clown-Grapes
    FrWheelSlot(0.948f, 0.418f, 6), // 6: Watermelon
    FrWheelSlot(0.948f, 0.580f, 1), // 7: Orange
    FrWheelSlot(0.916f, 0.715f, 7), // 8: Grapes
    FrWheelSlot(0.858f, 0.822f, 0), // 9: Bell
    FrWheelSlot(0.784f, 0.884f, 5), // 10: Banana
    FrWheelSlot(0.698f, 0.902f, 2), // 11: Apple
    FrWheelSlot(0.608f, 0.902f, 3), // 12: Peach
    FrWheelSlot(0.500f, 0.902f, -1, FrSlotType.SUPER_LUCK), // 13: Super LUCK
    // Bottom-Left -> Left Curve -> Top-Left
    FrWheelSlot(0.392f, 0.902f, 4), // 14: Clown-Grapes
    FrWheelSlot(0.302f, 0.902f, 6), // 15: Watermelon
    FrWheelSlot(0.216f, 0.884f, 1), // 16: Orange
    FrWheelSlot(0.142f, 0.822f, 7), // 17: Grapes
    FrWheelSlot(0.084f, 0.715f, 0), // 18: Bell
    FrWheelSlot(0.052f, 0.580f, 5), // 19: Banana
    FrWheelSlot(0.052f, 0.418f, 2), // 20: Apple
    FrWheelSlot(0.084f, 0.285f, 3), // 21: Peach
    FrWheelSlot(0.142f, 0.178f, 4), // 22: Clown-Grapes
    FrWheelSlot(0.216f, 0.116f, 6), // 23: Watermelon
    FrWheelSlot(0.302f, 0.098f, 1), // 24: Orange
    FrWheelSlot(0.392f, 0.098f, 7)  // 25: Grapes
)

private fun computeFrRoundOutcome(round: Int): FrRoundOutcome {
    val totalSlots = FR_WHEEL_SLOTS.size
    val roundRandom = Random(round)
    val firstStop = roundRandom.nextInt(totalSlots)
    val firstSlot = FR_WHEEL_SLOTS[firstStop]
    return when (firstSlot.type) {
        FrSlotType.BIG_LUCK, FrSlotType.SUPER_LUCK -> {
            val pointerCount = if (firstSlot.type == FrSlotType.BIG_LUCK) 2 else 3
            val fruitPool = (0 until 8).toMutableList()
            val pickedFruitIds = List(pointerCount) {
                fruitPool.removeAt(roundRandom.nextInt(fruitPool.size))
            }
            val targets = pickedFruitIds.map { fruitId ->
                val matchingSlots = FR_WHEEL_SLOTS.indices.filter {
                    FR_WHEEL_SLOTS[it].type == FrSlotType.FRUIT && FR_WHEEL_SLOTS[it].fruitIndex == fruitId
                }
                matchingSlots[roundRandom.nextInt(matchingSlots.size)]
            }
            FrRoundOutcome(firstStop = firstStop, isSpecialLuck = true, winningSlots = targets)
        }
        FrSlotType.FRUIT -> {
            FrRoundOutcome(firstStop = firstStop, isSpecialLuck = false, winningSlots = listOf(firstStop))
        }
    }
}

private fun frComputeSpinFrame(
    spinElapsedMs: Long,
    startSlot: Int,
    outcome: FrRoundOutcome
): Pair<List<Int>, List<Int>> {
    val totalSlots = FR_WHEEL_SLOTS.size

    fun easedSlot(from: Int, to: Int, laps: Int, progress: Float): Pair<Int, Boolean> {
        val p = progress.coerceIn(0f, 1f)
        val delta = (to - from + totalSlots) % totalSlots
        val totalSteps = laps * totalSlots + delta + if (delta < 5) totalSlots else 0
        // Smooth Faster -> Medium -> Slow curve
        val eased = 1f - (1f - p).pow(2.4f)
        val step = (eased * totalSteps).toInt().coerceIn(0, totalSteps)
        val slot = (from + step) % totalSlots
        val showTrail = eased < 0.78f && p < 0.96f
        return slot to showTrail
    }

    if (!outcome.isSpecialLuck) {
        val (slot, showTrail) = easedSlot(
            from = startSlot,
            to = outcome.firstStop,
            laps = 3,
            progress = spinElapsedMs / 8_000f
        )
        val trail = if (showTrail) {
            listOf((slot - 1 + totalSlots) % totalSlots, (slot - 2 + totalSlots) % totalSlots)
        } else {
            emptyList()
        }
        return listOf(slot) to trail
    }

    // Special Luck (BIG LUCK = 2 bubbles, Super LUCK = 3 bubbles) inside the exact 8s window
    return when {
        spinElapsedMs < 3_600L -> {
            val (slot, showTrail) = easedSlot(
                from = startSlot,
                to = outcome.firstStop,
                laps = 2,
                progress = spinElapsedMs / 3_600f
            )
            val trail = if (showTrail) {
                listOf((slot - 1 + totalSlots) % totalSlots, (slot - 2 + totalSlots) % totalSlots)
            } else {
                emptyList()
            }
            listOf(slot) to trail
        }

        spinElapsedMs < 4_250L -> {
            // Brief dramatic hold on BIG LUCK / Super LUCK badge
            listOf(outcome.firstStop) to emptyList()
        }

        else -> {
            val bonusElapsed = spinElapsedMs - 4_250L
            val targets = outcome.winningSlots
            val count = targets.size.coerceAtLeast(1)
            val active = mutableListOf<Int>()
            val trails = mutableListOf<Int>()

            targets.forEachIndexed { idx, targetSlot ->
                // Stagger final landing slightly so 2-3 bubbles stop one by one before 8,000ms
                val durationMs = 3_750f - ((count - 1 - idx) * 420f)
                val progress = (bonusElapsed / durationMs.coerceAtLeast(1_600f)).coerceIn(0f, 1f)
                val (slot, showTrail) = easedSlot(
                    from = outcome.firstStop,
                    to = targetSlot,
                    laps = 2,
                    progress = progress
                )
                active.add(slot)
                if (showTrail) {
                    trails.add((slot - 1 + totalSlots) % totalSlots)
                }
            }
            active to trails.distinct()
        }
    }
}

@Composable
private fun FrSpinBubble(
    isPill: Boolean,
    alpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val inset = minOf(w, h) * 0.08f
        val bubbleW = w - inset * 2f
        val bubbleH = h - inset * 2f
        val topLeft = Offset(inset, inset)
        val bubbleSize = Size(bubbleW, bubbleH)
        val radius = minOf(bubbleW, bubbleH) * 0.5f

        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF9DF2FF).copy(alpha = 0.24f * alpha),
                    Color(0xFFD69BFF).copy(alpha = 0.16f * alpha),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = maxOf(w, h) * 0.54f
            ),
            topLeft = Offset.Zero,
            size = size
        )

        drawOval(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0.00f to Color.White.copy(alpha = 0.03f * alpha),
                    0.56f to Color(0xFFB5F4FF).copy(alpha = 0.08f * alpha),
                    0.82f to Color(0xFF8BE5FF).copy(alpha = 0.26f * alpha),
                    0.94f to Color(0xFFE7B8FF).copy(alpha = 0.44f * alpha),
                    1.00f to Color.White.copy(alpha = 0.62f * alpha)
                ),
                center = Offset(cx, cy),
                radius = maxOf(bubbleW, bubbleH) * 0.52f
            ),
            topLeft = topLeft,
            size = bubbleSize
        )

        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.72f * alpha),
                    Color(0xFF4CE8FF).copy(alpha = 0.52f * alpha),
                    Color.Transparent
                ),
                start = Offset(cx, inset),
                end = Offset(w - inset, cy)
            ),
            startAngle = -85f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(inset + bubbleW * 0.09f, inset + bubbleH * 0.09f),
            size = Size(bubbleW * 0.82f, bubbleH * 0.82f),
            style = Stroke(width = (radius * 0.20f).coerceAtLeast(2.dp.toPx()), cap = StrokeCap.Round)
        )

        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFD1F7).copy(alpha = 0.55f * alpha),
                    Color(0xFFC29BFF).copy(alpha = 0.35f * alpha),
                    Color.Transparent
                ),
                start = Offset(inset, h - inset),
                end = Offset(cx, cy)
            ),
            startAngle = 105f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = Offset(inset + bubbleW * 0.08f, inset + bubbleH * 0.08f),
            size = Size(bubbleW * 0.84f, bubbleH * 0.84f),
            style = Stroke(width = (radius * 0.16f).coerceAtLeast(1.8.dp.toPx()), cap = StrokeCap.Round)
        )

        drawOval(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color(0xFF66F0FF).copy(alpha = 0.95f * alpha),
                    Color(0xFF91C8FF).copy(alpha = 0.90f * alpha),
                    Color(0xFFE0A8FF).copy(alpha = 0.92f * alpha),
                    Color(0xFFFFC4EE).copy(alpha = 0.90f * alpha),
                    Color.White.copy(alpha = 0.96f * alpha),
                    Color(0xFF83F2FF).copy(alpha = 0.95f * alpha),
                    Color(0xFF66F0FF).copy(alpha = 0.95f * alpha)
                ),
                center = Offset(cx, cy)
            ),
            topLeft = topLeft,
            size = bubbleSize,
            style = Stroke(width = (if (isPill) 2.0.dp else 1.9.dp).toPx())
        )

        drawOval(
            color = Color.White.copy(alpha = 0.55f * alpha),
            topLeft = Offset(inset + 1.dp.toPx(), inset + 1.dp.toPx()),
            size = Size(
                (bubbleW - 2.dp.toPx()).coerceAtLeast(1f),
                (bubbleH - 2.dp.toPx()).coerceAtLeast(1f)
            ),
            style = Stroke(width = 0.7.dp.toPx())
        )

        drawOval(
            color = Color.White.copy(alpha = 0.82f * alpha),
            topLeft = Offset(inset + bubbleW * 0.20f, inset + bubbleH * 0.14f),
            size = Size(bubbleW * 0.24f, bubbleH * 0.13f)
        )

        val glintX = inset + bubbleW * 0.84f
        val glintY = inset + bubbleH * 0.78f
        val glintArm = radius * 0.22f
        drawCircle(
            color = Color.White.copy(alpha = 0.92f * alpha),
            radius = (radius * 0.09f).coerceAtLeast(1.3.dp.toPx()),
            center = Offset(glintX, glintY)
        )
        drawLine(
            color = Color.White.copy(alpha = 0.80f * alpha),
            start = Offset(glintX - glintArm, glintY),
            end = Offset(glintX + glintArm, glintY),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = Color.White.copy(alpha = 0.80f * alpha),
            start = Offset(glintX, glintY - glintArm),
            end = Offset(glintX, glintY + glintArm),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.24f))
        )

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

        AsyncImage(
            model = FR_LOGO,
            contentDescription = "Fruit Rottle",
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-14).dp)
                .size(126.dp),
            contentScale = ContentScale.Fit
        )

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
private fun FrTopHeaderPatti(
    topWinners: List<FrWinnerEntry> = emptyList(),
    onlineCount: String = "0",
    onTop3Click: () -> Unit = {},
    onHelpClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val barShape = RoundedCornerShape(
        topStart = 0.dp,
        topEnd = 0.dp,
        bottomStart = 8.dp,
        bottomEnd = 8.dp
    )
    val tileShape = RoundedCornerShape(7.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 4.dp, shape = barShape, clip = false)
            .clip(barShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFD98B38).copy(alpha = 0.88f),
                        Color(0xFFA85719).copy(alpha = 0.90f),
                        Color(0xFF7B370C).copy(alpha = 0.92f)
                    )
                )
            )
            .border(
                width = 1.4.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFEE9C),
                        Color(0xFFE39E36),
                        Color(0xFFFFD86B)
                    )
                ),
                shape = barShape
            )
            .padding(horizontal = 5.dp, vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(3.5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(tileShape)
                    .clickable(onClick = onTop3Click)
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

                Text(
                    text = "TOP3",
                    color = Color(0xFF3A1900),
                    fontSize = 9.5.sp,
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
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            (0..2).forEach { idx ->
                val winner = topWinners.getOrNull(idx)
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
                        .clickable(onClick = onTop3Click)
                        .background(Brush.verticalGradient(bgColors))
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(Color(0xFFFFEE9C), Color(0xFFC88219))
                            ),
                            shape = tileShape
                        )
                ) {
                    if (winner?.avatarUrl?.isNotBlank() == true) {
                        AsyncImage(
                            model = winner.avatarUrl,
                            contentDescription = "Top winner",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Canvas(Modifier.fillMaxSize()) {
                            val cx = size.width * 0.5f
                            drawCircle(
                                brush = Brush.verticalGradient(listOf(Color(0xFFEED3B4), Color(0xFFC69972))),
                                radius = size.minDimension * 0.22f,
                                center = Offset(cx, size.height * 0.34f)
                            )
                            drawArc(
                                brush = Brush.verticalGradient(listOf(Color(0xFFD6B99B), Color(0xFF8B6B4F))),
                                startAngle = 180f,
                                sweepAngle = 180f,
                                useCenter = true,
                                topLeft = Offset(cx - size.width * 0.38f, size.height * 0.54f),
                                size = Size(size.width * 0.76f, size.height * 0.56f)
                            )
                        }
                    }

                    // Exact previous full-width dark translucent score bar with real-time reward
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(10.dp)
                            .background(Color.Black.copy(alpha = 0.68f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = winner?.reward?.takeIf { it.isNotBlank() && it != "0" } ?: "-",
                            color = Color.White,
                            fontSize = 7.sp,
                            lineHeight = 7.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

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

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(10.dp)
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
                        fontSize = 7.5.sp,
                        lineHeight = 7.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            AsyncImage(
                model = FR_HELP,
                contentDescription = "Help",
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clickable(onClick = onHelpClick),
                contentScale = ContentScale.Fit
            )
            AsyncImage(
                model = FR_SETTINGS,
                contentDescription = "Settings",
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clickable(onClick = onSettingsClick),
                contentScale = ContentScale.Fit
            )
            AsyncImage(
                model = FR_CLOSE,
                contentDescription = "Close",
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f)
                    .clickable(onClick = onCloseClick),
                contentScale = ContentScale.Fit
            )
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
                .padding(horizontal = 4.5.dp, vertical = 2.2.dp)
        ) {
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

        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height * 0.5f
            val rX = 3.dp.toPx()
            val rY = 2.2.dp.toPx()

            listOf(3.dp.toPx(), size.width - 3.dp.toPx()).forEach { cx ->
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

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Result:",
                color = Color(0xFFFFE9A3),
                fontSize = 9.sp,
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
                                .size(17.dp)
                                .offset(y = if (idx == 0) (-1).dp else 0.dp),
                            contentScale = ContentScale.Fit
                        )

                        if (idx == 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .offset(y = 1.5.dp)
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
                                    fontSize = 5.sp,
                                    lineHeight = 5.sp,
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

            Canvas(modifier = Modifier.size(width = 6.5.dp, height = 9.dp)) {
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
            .shadow(elevation = 3.dp, shape = pillShape, clip = false)
            .clip(pillShape)
            .background(Brush.verticalGradient(fillColors))
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(borderColors),
                shape = pillShape
            ),
        contentAlignment = Alignment.Center
    ) {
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
                fontSize = 6.2.sp,
                lineHeight = 6.2.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 0.8f),
                        blurRadius = 1.5f
                    )
                )
            )
            Text(
                text = bottomLine,
                color = Color.White,
                fontSize = 6.2.sp,
                lineHeight = 6.2.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.55f),
                        offset = Offset(0f, 0.8f),
                        blurRadius = 1.5f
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
        drawCircle(
            brush = Brush.verticalGradient(
                listOf(Color(0xFFFFF3D6), Color(0xFFFFB870), Color(0xFFD96A32))
            ),
            radius = r * 1.02f,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color(0xFF7D2510),
            radius = r * 0.76f,
            center = Offset(cx, cy)
        )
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
            FrAlarmClockIcon(Modifier.size(10.5.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = formatted,
                color = Color(0xFFFFF4E6),
                fontSize = 10.5.sp,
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
        Text(
            text = text,
            color = Color(0xFF120A00),
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            style = TextStyle(
                drawStyle = Stroke(
                    width = 4.0f,
                    join = StrokeJoin.Round
                )
            )
        )
        Text(
            text = text,
            color = Color(0xFFFFE552),
            fontSize = 10.sp,
            fontWeight = FontWeight.Black
        )
    }
}

private fun frFormatAmount(value: Long): String = when {
    value >= 1_000_000_000L -> "${"%.1f".format(value / 1_000_000_000.0).removeSuffix(".0")}B"
    value >= 1_000_000L -> "${"%.1f".format(value / 1_000_000.0).removeSuffix(".0")}M"
    value >= 1_000L -> "${"%.1f".format(value / 1_000.0).removeSuffix(".0")}K"
    else -> value.toString()
}

@Composable
private fun FrZeroRow(totalBet: Long = 0L, mineBet: Long = 0L, onClick: () -> Unit = {}, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (totalBet > 0L) frFormatAmount(totalBet) else "0",
            color = Color(0xFF7CFF8A),
            fontSize = 9.sp,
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
            text = if (mineBet > 0L) frFormatAmount(mineBet) else "0",
            color = Color(0xFFDCEB8C),
            fontSize = 9.sp,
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

            Text(
                text = "Repeat",
                color = Color(0xFF45494F),
                fontSize = 13.sp,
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
                fontSize = 13.sp,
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
    totalBet: Long = 0L,
    mineBet: Long = 0L,
    userCoins: Long = 0L,
    todayProfit: Long = 0L,
    bigWinnerName: String = "flx Ozkan Kaan",
    bigWinnerAmount: String = "0",
    bigWinnerAvatar: String = "",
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = (-4).dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Total: ${frFormatAmount(totalBet)}",
                color = Color(0xFFF6E3B8),
                fontSize = 10.5.sp,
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
                text = "Mine: ${frFormatAmount(mineBet)}",
                color = Color(0xFFF6E3B8),
                fontSize = 10.5.sp,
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(45.dp),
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
                                .size(42.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onSelectChip(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Canvas(Modifier.fillMaxSize()) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFFFFF87A).copy(alpha = 0.85f),
                                                Color(0xFFFFD428).copy(alpha = 0.55f),
                                                Color.Transparent
                                            )
                                        ),
                                        radius = size.minDimension * 0.54f
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(if (isSelected) 38.dp else 35.dp)
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .clip(CircleShape)
                                                .border(
                                                    width = 2.4.dp,
                                                    brush = Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color(0xFFFFFBC2),
                                                            Color(0xFFFFD83B),
                                                            Color(0xFFD98700),
                                                            Color(0xFFFFEC75)
                                                        )
                                                    ),
                                                    shape = CircleShape
                                                )
                                                .padding(1.5.dp)
                                        } else {
                                            Modifier
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/$chip",
                                    contentDescription = "Bet chip",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                FrRepeatButton(
                    onClick = onRepeatClick,
                    modifier = Modifier
                        .width(74.dp)
                        .height(31.dp)
                )
            }
        }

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
                .padding(start = 8.dp, end = 8.dp, top = 3.dp, bottom = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(25.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                            text = frFormatAmount(userCoins),
                            color = Color(0xFFFFF3D4),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(start = 24.dp, end = 8.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(23.dp)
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
                                .size(9.5.dp)
                                .align(Alignment.BottomEnd)
                                .offset(x = 1.dp, y = 1.dp)
                        ) {
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            val arm = size.minDimension * 0.36f
                            drawLine(
                                color = Color(0xFF471E02),
                                start = Offset(cx - arm, cy),
                                end = Offset(cx + arm, cy),
                                strokeWidth = 3.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFF471E02),
                                start = Offset(cx, cy - arm),
                                end = Offset(cx, cy + arm),
                                strokeWidth = 3.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFFFFE574),
                                start = Offset(cx - arm, cy),
                                end = Offset(cx + arm, cy),
                                strokeWidth = 1.7.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = Color(0xFFFFE574),
                                start = Offset(cx, cy - arm),
                                end = Offset(cx, cy + arm),
                                strokeWidth = 1.7.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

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
                            text = "Today Win:",
                            color = Color(0xFFF3DEC0),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(5.dp))
                        AsyncImage(
                            model = FR_COIN,
                            contentDescription = "Coins",
                            modifier = Modifier.size(15.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = frFormatAmount(todayProfit),
                            color = Color(0xFFFFF3D4),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            FrGoldenBottomPill(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(25.dp),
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
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )

                    Spacer(Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(12.dp)
                            .background(Color(0xFFC99D63).copy(alpha = 0.7f))
                    )

                    Spacer(Modifier.width(10.dp))

                    AsyncImage(
                        model = FR_CROWN,
                        contentDescription = "Crown",
                        modifier = Modifier.size(19.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(Color(0xFF5D3A29), Color(0xFF2B170F))))
                            .border(1.dp, Color(0xFFFFDF85), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (bigWinnerAvatar.isNotBlank()) {
                            AsyncImage(bigWinnerAvatar, "Big winner avatar", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Canvas(Modifier.fillMaxSize()) {
                                val cx = size.width * 0.5f
                                drawCircle(Color(0xFFEBC8A6), size.minDimension * 0.22f, Offset(cx, size.height * 0.36f))
                                drawArc(Color(0xFFC9A07A), 180f, 180f, true, Offset(cx - size.width * 0.38f, size.height * 0.56f), Size(size.width * 0.76f, size.height * 0.54f))
                            }
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    Text(
                        text = bigWinnerName,
                        color = Color(0xFFF3DEC0),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(Modifier.width(6.dp))

                    AsyncImage(
                        model = FR_COIN,
                        contentDescription = "Coins",
                        modifier = Modifier.size(15.dp),
                        contentScale = ContentScale.Fit
                    )

                    Spacer(Modifier.width(3.dp))

                    Text(
                        text = bigWinnerAmount,
                        color = Color(0xFFFFD84D),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )

                    Spacer(Modifier.width(8.dp))

                    Canvas(modifier = Modifier.size(width = 6.dp, height = 9.dp)) {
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
private fun FrWinnerDialog(
    winners: List<FrWinnerEntry> = FR_DUMMY_TOP3,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(16.dp)
    val rowPillShape = RoundedCornerShape(50)
    val infiniteTransition = rememberInfiniteTransition(label = "winner-rays")
    val rayAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "winner-rays-angle"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .wrapContentHeight(),
            contentAlignment = Alignment.TopCenter
        ) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-24).dp)
                    .size(168.dp)
            ) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val r = size.minDimension * 0.5f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFF9C4).copy(alpha = 0.90f),
                            Color(0xFFFFD54F).copy(alpha = 0.52f),
                            Color(0xFFFFA000).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(cx, cy)
                )

                rotate(degrees = rayAngle, pivot = Offset(cx, cy)) {
                    val rayCount = 12
                    val angleStep = 360f / rayCount
                    for (i in 0 until rayCount) {
                        rotate(degrees = i * angleStep, pivot = Offset(cx, cy)) {
                            val rayPath = Path().apply {
                                moveTo(cx, cy)
                                lineTo(cx - r * 0.10f, cy - r)
                                lineTo(cx + r * 0.10f, cy - r)
                                close()
                            }
                            drawPath(
                                path = rayPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0xFFFFEE9C).copy(alpha = 0.42f),
                                        Color(0xFFFFFBE0).copy(alpha = 0.78f)
                                    ),
                                    startY = cy - r,
                                    endY = cy
                                )
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 42.dp)
                    .shadow(elevation = 12.dp, shape = cardShape, clip = false)
                    .clip(cardShape)
                    .background(Color(0xFF3A1A06))
                    .border(
                        width = 2.6.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFF7B8),
                                Color(0xFFFFD449),
                                Color(0xFFA8630B),
                                Color(0xFFFFE578)
                            )
                        ),
                        shape = cardShape
                    )
            ) {
                AsyncImage(
                    model = FR_BG,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF4A2107).copy(alpha = 0.80f),
                                    Color(0xFF391704).copy(alpha = 0.85f),
                                    Color(0xFF2B1002).copy(alpha = 0.90f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(rowPillShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFF7B3E0F).copy(alpha = 0.82f),
                                        Color(0xFF562806).copy(alpha = 0.88f)
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xFFFFE796),
                                        Color(0xFFB56E15)
                                    )
                                ),
                                shape = rowPillShape
                            )
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Ranking",
                            color = Color(0xFFFFE68A),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.22f)
                        )
                        Text(
                            text = "Photo",
                            color = Color(0xFFFFE68A),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.18f)
                        )
                        Text(
                            text = "Nickname",
                            color = Color(0xFFFFE68A),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .weight(0.35f)
                                .padding(start = 4.dp)
                        )
                        Text(
                            text = "Reward",
                            color = Color(0xFFFFE68A),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .weight(0.25f)
                                .padding(end = 4.dp)
                        )
                    }

                    winners.take(3).forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(rowPillShape)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF7E4212).copy(alpha = 0.88f),
                                            Color(0xFF582A08).copy(alpha = 0.92f),
                                            Color(0xFF471F04).copy(alpha = 0.94f)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFFFEA9E),
                                            Color(0xFFAF6B16),
                                            Color(0xFFE3A73C)
                                        )
                                    ),
                                    shape = rowPillShape
                                )
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.weight(0.22f),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = entry.rankIconUrl,
                                    contentDescription = "Rank",
                                    modifier = Modifier.size(26.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }

                            Box(
                                modifier = Modifier.weight(0.18f),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(entry.avatarColors))
                                        .border(1.dp, Color(0xFFFFDF85), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (entry.avatarUrl.isNotBlank()) AsyncImage(entry.avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    else Canvas(Modifier.fillMaxSize()) {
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
                            }

                            Text(
                                text = entry.nickname,
                                color = Color(0xFFFFEAB0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(0.35f)
                                    .padding(start = 4.dp)
                            )

                            Row(
                                modifier = Modifier.weight(0.25f),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = FR_COIN,
                                    contentDescription = "Coins",
                                    modifier = Modifier.size(16.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = entry.reward,
                                    color = Color(0xFFFFE16B),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            AsyncImage(
                model = FR_RANK_TOP,
                contentDescription = "Rank",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .height(66.dp)
                    .fillMaxWidth(0.76f),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun FrSpeakerIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val iconBrush = Brush.verticalGradient(
            listOf(Color(0xFFF2F4F8), Color(0xFFC5CAD2))
        )

        val body = Path().apply {
            moveTo(w * 0.08f, h * 0.36f)
            lineTo(w * 0.28f, h * 0.36f)
            lineTo(w * 0.54f, h * 0.16f)
            lineTo(w * 0.54f, h * 0.84f)
            lineTo(w * 0.28f, h * 0.64f)
            lineTo(w * 0.08f, h * 0.64f)
            close()
        }
        drawPath(path = body, brush = iconBrush)

        drawArc(
            brush = iconBrush,
            startAngle = -44f,
            sweepAngle = 88f,
            useCenter = false,
            topLeft = Offset(w * 0.36f, h * 0.27f),
            size = Size(w * 0.38f, h * 0.46f),
            style = Stroke(width = w * 0.095f, cap = StrokeCap.Round)
        )

        drawArc(
            brush = iconBrush,
            startAngle = -48f,
            sweepAngle = 96f,
            useCenter = false,
            topLeft = Offset(w * 0.42f, h * 0.14f),
            size = Size(w * 0.52f, h * 0.72f),
            style = Stroke(width = w * 0.095f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun FrMusicNoteIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val iconBrush = Brush.verticalGradient(
            listOf(Color(0xFFF2F4F8), Color(0xFFC5CAD2))
        )

        val beam = Path().apply {
            moveTo(w * 0.34f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.12f)
            lineTo(w * 0.86f, h * 0.26f)
            lineTo(w * 0.34f, h * 0.36f)
            close()
        }
        drawPath(path = beam, brush = iconBrush)

        drawLine(
            brush = iconBrush,
            start = Offset(w * 0.38f, h * 0.24f),
            end = Offset(w * 0.38f, h * 0.74f),
            strokeWidth = w * 0.105f,
            cap = StrokeCap.Round
        )

        drawLine(
            brush = iconBrush,
            start = Offset(w * 0.82f, h * 0.16f),
            end = Offset(w * 0.82f, h * 0.66f),
            strokeWidth = w * 0.105f,
            cap = StrokeCap.Round
        )

        drawOval(
            brush = iconBrush,
            topLeft = Offset(w * 0.12f, h * 0.66f),
            size = Size(w * 0.31f, h * 0.23f)
        )

        drawOval(
            brush = iconBrush,
            topLeft = Offset(w * 0.56f, h * 0.58f),
            size = Size(w * 0.31f, h * 0.23f)
        )
    }
}

@Composable
private fun FrSettingSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(0f, 1f)
    val density = LocalDensity.current
    val thumbWidth = 34.dp
    val thumbHeight = 20.dp
    val trackHeight = 11.dp
    val latestOnChange by rememberUpdatedState(onValueChange)

    BoxWithConstraints(
        modifier = modifier.height(26.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val thumbWidthPx = with(density) { thumbWidth.toPx() }
        val usablePx = (totalWidthPx - thumbWidthPx).coerceAtLeast(1f)
        val thumbOffsetDp = with(density) { (usablePx * clamped).toDp() }
        val totalTrackWidth = maxWidth

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(usablePx) {
                    detectTapGestures { offset ->
                        val frac = ((offset.x - thumbWidthPx / 2f) / usablePx).coerceIn(0f, 1f)
                        latestOnChange(frac)
                    }
                }
                .pointerInput(usablePx) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = ((change.position.x - thumbWidthPx / 2f) / usablePx).coerceIn(0f, 1f)
                        latestOnChange(frac)
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF3E180A).copy(alpha = 0.72f))
                    .border(
                        width = 0.8.dp,
                        color = Color(0xFF9C5427).copy(alpha = 0.45f),
                        shape = RoundedCornerShape(50)
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width((thumbOffsetDp + thumbWidth / 2).coerceIn(0.dp, totalTrackWidth))
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFFFA580),
                                    Color(0xFFF97A5C),
                                    Color(0xFFE05742)
                                )
                            )
                        )
                )
            }

            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetDp)
                    .width(thumbWidth)
                    .height(thumbHeight)
                    .shadow(elevation = 3.dp, shape = RoundedCornerShape(50), clip = false)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFFCE0),
                                Color(0xFFFFEB85),
                                Color(0xFFF5C942)
                            )
                        )
                    )
                    .border(
                        width = 1.2.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFF8C2),
                                Color(0xFF9E5A0E)
                            )
                        ),
                        shape = RoundedCornerShape(50)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .width(2.4.dp)
                                .height(9.5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFFE68C1C),
                                            Color(0xFFC26408)
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrSettingsDialog(
    soundVolume: Float,
    onSoundVolumeChange: (Float) -> Unit,
    musicVolume: Float,
    onMusicVolumeChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(15.dp)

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
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .wrapContentHeight()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                        text = "Setting",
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp)
                ) {
                    AsyncImage(
                        model = FR_BG,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop
                    )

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
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FrSpeakerIcon(modifier = Modifier.size(26.dp))
                            FrSettingSlider(
                                value = soundVolume,
                                onValueChange = onSoundVolumeChange,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FrMusicNoteIcon(modifier = Modifier.size(26.dp))
                            FrSettingSlider(
                                value = musicVolume,
                                onValueChange = onMusicVolumeChange,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            AsyncImage(
                model = FR_CLOSE,
                contentDescription = "Close Settings",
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
private fun FrRulesDialog(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(15.dp)
    val scrollState = rememberScrollState()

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
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .fillMaxHeight(0.64f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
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
                            text = "The fruit wheel has 8 betting areas. Place bets on any fruit area. Multiple bubbles may appear during the spin, and every fruit area where a bubble stops is a winning area.",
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
                            text = "When 2–3 bubbles appear, they stop one by one. Every fruit selected by a stopped bubble wins this round.",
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authPrefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
    val walletPrefs = remember(context) { context.getSharedPreferences("zyora_wallet_cache", Context.MODE_PRIVATE) }
    val audioPrefs = remember(context) { context.getSharedPreferences("fruit_rottle_audio_prefs", Context.MODE_PRIVATE) }
    val walletUserId = remember(authPrefs) {
        authPrefs.getString("uid", null)?.takeIf { it.isNotBlank() } ?: authPrefs.getString("accountId", "").orEmpty()
    }
    val pendingWalletPrefs = remember(context) { context.getSharedPreferences("fruit_rottle_wallet_pending", Context.MODE_PRIVATE) }
    val walletSyncMutex = remember(walletUserId) { Mutex() }
    val walletStateMutex = remember(walletUserId) { Mutex() }
    val walletAccountNumber = remember(authPrefs) { authPrefs.getString("accountId", "").orEmpty() }
    val playerName = remember(authPrefs) {
        authPrefs.getString("name", authPrefs.getString("displayName", "User")).orEmpty().ifBlank { "User" }
    }
    val playerAvatar = remember(authPrefs) {
        sequenceOf("image", "photo", "avatar").map { authPrefs.getString(it, "").orEmpty() }
            .firstOrNull { it.isNotBlank() && it != "null" && it != "undefined" }.orEmpty()
    }
    var walletBalance by remember(walletUserId) {
        mutableLongStateOf(walletPrefs.getLong("balance_$walletUserId", 0L).coerceAtLeast(0L))
    }
    var currentRound by remember { mutableIntStateOf(1) }
    var fruitTotals by remember { mutableStateOf(List(8) { 0L }) }
    var roundTotalBet by remember { mutableLongStateOf(0L) }
    var myBets by remember { mutableStateOf(List(8) { 0L }) }
    var myRoundBet by remember { mutableLongStateOf(0L) }
    var onlinePlayers by remember { mutableIntStateOf(0) }
    var todayProfit by remember(walletUserId) {
        val stats = context.getSharedPreferences("fruit_rottle_stats", Context.MODE_PRIVATE)
        val dayKey = java.util.Calendar.getInstance().let { "${it.get(java.util.Calendar.YEAR)}-${it.get(java.util.Calendar.DAY_OF_YEAR)}" }
        if (stats.getString("day_$walletUserId", "") != dayKey) {
            stats.edit().putString("day_$walletUserId", dayKey).putLong("profit_$walletUserId", 0L).apply()
        }
        mutableLongStateOf(stats.getLong("profit_$walletUserId", 0L))
    }
    var currentRoundWinners by remember { mutableStateOf<List<FrWinnerEntry>>(emptyList()) }
    var previousRoundWinners by remember { mutableStateOf<List<FrWinnerEntry>>(emptyList()) }
    var manualWinnerOpen by remember { mutableStateOf(false) }
    var flyingBetCoins by remember { mutableStateOf<List<FrBetCoin>>(emptyList()) }
    var flyingBetCoinId by remember { mutableLongStateOf(0L) }
    var lastBets by remember(walletUserId) { mutableStateOf(List(8) { 0L }) }
    val latestRound by rememberUpdatedState(currentRound)

    val walletSocket = remember(walletUserId, walletAccountNumber) {
        runCatching {
            IO.socket(SocketIOConfig.BASE_URL, IO.Options().apply {
                transports = arrayOf("websocket")
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 1000
                reconnectionDelayMax = 5000
            })
        }.getOrNull()
    }

    var fruitGameSocket by remember { mutableStateOf<Socket?>(null) }
    LaunchedEffect(Unit) {
        fruitGameSocket?.disconnect()
        fruitGameSocket?.close()
        fruitGameSocket = SocketIOConfig.createAuthenticatedGameSocket()
    }

    fun pendingWalletKey() = "queue_$walletUserId"

    suspend fun syncFruitWalletChanges(): Unit = walletSyncMutex.withLock {
        if (walletUserId.isBlank()) return@withLock
        val key = pendingWalletKey()
        val first = synchronized(pendingWalletPrefs) {
            runCatching { JSONArray(pendingWalletPrefs.getString(key, "[]") ?: "[]") }.getOrDefault(JSONArray())
        }
        if (first.length() == 0) return@withLock
        delay(70L)
        val queued = synchronized(pendingWalletPrefs) {
            runCatching { JSONArray(pendingWalletPrefs.getString(key, "[]") ?: "[]") }.getOrDefault(JSONArray())
        }
        val transactions = JSONArray()
        for (i in 0 until queued.length()) {
            val item = queued.optJSONObject(i) ?: continue
            val id = item.optString("id")
            val delta = item.optLong("delta")
            if (id.isNotBlank() && delta != 0L) transactions.put(
                JSONObject().put("id", id).put("amount", kotlin.math.abs(delta))
                    .put("action", if (delta < 0L) "bet" else "win")
            )
        }
        if (transactions.length() == 0) return@withLock
        val response = withContext(Dispatchers.IO) {
             val idToken = SocketIOConfig.getFirebaseIdToken() ?: error("Please sign in again.")
            val connection = (URL("${SocketIOConfig.BASE_URL}/api/wallet/game-batch").openConnection() as HttpURLConnection).apply { setRequestProperty("Authorization", "Bearer $idToken");
                requestMethod = "POST"; connectTimeout = 12000; readTimeout = 20000; doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Cache-Control", "no-cache"); setRequestProperty("Accept", "application/json")
            }
            try {
                connection.outputStream.bufferedWriter().use {
                    it.write(
                        JSONObject().put("userId", walletUserId).put("game", "fruit-rottle")
                            .put("transactions", transactions).toString()
                    )
                }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = JSONObject(body)
                if (code !in 200..299 || !json.optBoolean("success")) error(json.optString("error", "Wallet batch sync failed"))
                json
            } finally {
                connection.disconnect()
            }
        }
        val processed = response.optJSONArray("processedIds") ?: JSONArray()
        val rejected = response.optJSONArray("rejectedIds") ?: JSONArray()
        val completed = mutableSetOf<String>()
        for (i in 0 until processed.length()) processed.optString(i).takeIf { it.isNotBlank() }?.let(completed::add)
        for (i in 0 until rejected.length()) rejected.optString(i).takeIf { it.isNotBlank() }?.let(completed::add)
        if (completed.isEmpty()) error("Wallet batch returned no completed transactions")
        walletStateMutex.withLock {
            synchronized(pendingWalletPrefs) {
                val latest = runCatching { JSONArray(pendingWalletPrefs.getString(key, "[]") ?: "[]") }.getOrDefault(JSONArray())
                val remaining = JSONArray()
                for (i in 0 until latest.length()) {
                    val item = latest.optJSONObject(i) ?: continue
                    if (item.optString("id") !in completed) remaining.put(item)
                }
                check(pendingWalletPrefs.edit().putString(key, remaining.toString()).commit())
                completed.forEach { NativeWalletPending.acknowledge(context, walletUserId, it) }
                val canonical = response.optLong("balance", -1L)
                check(canonical >= 0L) { "Wallet batch returned invalid balance" }
                walletBalance = (canonical + NativeWalletPending.delta(context, walletUserId)).coerceAtLeast(0L)
                walletPrefs.edit().putLong("balance_$walletUserId", walletBalance)
                    .putLong("last_sync_$walletUserId", System.currentTimeMillis()).apply()
            }
        }
    }

    suspend fun fruitWalletChange(delta: Long, title: String) {
        require(delta != 0L) { "Invalid wallet amount" }
        val userId = walletUserId.takeIf { it.isNotBlank() } ?: error("Wallet account is unavailable")
        val amount = kotlin.math.abs(delta)
        val nowMs = System.currentTimeMillis()
        val transactionId = "fruit_rottle_${if (delta < 0L) "bet" else "win"}_${nowMs}_${UUID.randomUUID()}"
        val now = java.util.Calendar.getInstance()
        val date = String.format(
            "%04d.%02d.%02d %02d:%02d",
            now.get(java.util.Calendar.YEAR), now.get(java.util.Calendar.MONTH) + 1,
            now.get(java.util.Calendar.DAY_OF_MONTH), now.get(java.util.Calendar.HOUR_OF_DAY),
            now.get(java.util.Calendar.MINUTE)
        )
        walletStateMutex.withLock {
            val current = walletBalance
            if (delta < 0L) check(current >= amount) { "Not enough coins" }
            synchronized(pendingWalletPrefs) {
                val key = pendingWalletKey()
                val queue = runCatching { JSONArray(pendingWalletPrefs.getString(key, "[]") ?: "[]") }.getOrDefault(JSONArray())
                queue.put(JSONObject().put("id", transactionId).put("delta", delta).put("title", title).put("date", date))
                pendingWalletPrefs.edit().putString(key, queue.toString()).apply()
            }
            walletBalance = (current + delta).coerceAtLeast(0L)
            walletPrefs.edit().putLong("balance_$userId", walletBalance)
                .putLong("last_sync_$userId", System.currentTimeMillis()).apply()
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                val dao = WalletDatabase.get(context).walletDao()
                dao.insertTransaction(TransactionEntity(title = title, amount = delta, date = date, timestamp = nowMs, type = "coin"))
                NativeIndexDatabase(context).saveWalletTransaction(transactionId, userId, title, delta, date, nowMs, "coin")
            }.onFailure { android.util.Log.w("FruitRottle", "Local wallet history write deferred", it) }
        }
        scope.launch(Dispatchers.IO) {
            runCatching { syncFruitWalletChanges() }
                .onFailure { android.util.Log.w("FruitRottle", "Wallet sync queued for retry", it) }
        }
    }

    DisposableEffect(walletSocket, fruitGameSocket, walletUserId, walletAccountNumber) {
        val registerWallet = {
            if (walletUserId.isNotBlank()) {
                walletSocket?.emit("register", JSONObject().put("userId", walletUserId).put("accountId", walletAccountNumber))
            }
        }
        val onConnect = Emitter.Listener {
            registerWallet()
            fruitGameSocket?.emit("fruitrottle_game_join")
            fruitGameSocket?.emit("fruitrottle_round_request", JSONObject().put("round", latestRound))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", latestRound - 1))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", latestRound))
        }
        val onGameConnect = Emitter.Listener {
            fruitGameSocket?.emit("fruitrottle_game_join")
            fruitGameSocket?.emit("fruitrottle_round_request", JSONObject().put("round", latestRound))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", latestRound - 1))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", latestRound))
        }
        val onBalanceUpdated = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val id = payload.optString("userId")
            val balance = payload.optLong("balance", -1L)
            if (id in setOf(walletUserId, walletAccountNumber) && balance >= 0L) {
                scope.launch(Dispatchers.Main.immediate) {
                    walletStateMutex.withLock {
                        val ids = payload.optJSONArray("transactionIds")
                        if (ids != null) for (i in 0 until ids.length()) {
                            ids.optString(i).takeIf { it.isNotBlank() }?.let { NativeWalletPending.acknowledge(context, walletUserId, it) }
                        } else payload.optString("transactionId").takeIf { it.isNotBlank() }?.let {
                            NativeWalletPending.acknowledge(context, walletUserId, it)
                        }
                        walletBalance = (balance + NativeWalletPending.delta(context, walletUserId)).coerceAtLeast(0L)
                        walletPrefs.edit().putLong("balance_$walletUserId", walletBalance)
                            .putLong("last_sync_$walletUserId", System.currentTimeMillis()).apply()
                    }
                }
            }
        }
        val onRoundBets = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val payloadRound = payload.optInt("round", -1)
            val totals = payload.optJSONArray("fruitTotals") ?: JSONArray()
            val parsedTotals = List(8) { index -> totals.optLong(index, 0L).coerceAtLeast(0L) }
            val parsedTotalBet = payload.optLong("totalBet", parsedTotals.sum()).coerceAtLeast(0L)
            scope.launch(Dispatchers.Main.immediate) {
                if (payloadRound != latestRound) return@launch
                fruitTotals = parsedTotals
                roundTotalBet = parsedTotalBet
            }
        }
        val onOnlineCount = Emitter.Listener { args ->
            // Accept the server's supported count payload shapes: {count}, {onlineCount},
            // {playerCount}, {players}, or a numeric scalar. Do not silently stay at zero
            // when the event is delivered with a different but equivalent field name.
            val raw = args.firstOrNull()
            val count = when (raw) {
                is Number -> raw.toInt()
                is JSONObject -> sequenceOf("count", "onlineCount", "playerCount", "players")
                    .map { key -> raw.optInt(key, -1) }
                    .firstOrNull { it >= 0 } ?: -1
                else -> -1
            }
            if (count >= 0) {
                scope.launch(Dispatchers.Main.immediate) {
                    onlinePlayers = count
                }
            } else {
                android.util.Log.w("FruitRottle", "Ignored invalid fruitrottle_online_count payload: $raw")
            }
        }
        val onPreviousWinners = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject ?: return@Listener
            val winnerRound = payload.optInt("round", -1)
            // Backend deployments have used both "winners" and "data" for this
            // response. Normalize the equivalent response fields at the socket edge.
            val array = payload.optJSONArray("winners")
                ?: payload.optJSONArray("data")
                ?: payload.optJSONArray("topWinners")
                ?: JSONArray()
            val rankUrls = listOf(FR_RANK_1, FR_RANK_2, FR_RANK_3)
            val colors = listOf(
                listOf(Color(0xFF704531), Color(0xFF331B11)),
                listOf(Color(0xFF474E78), Color(0xFF1F2238)),
                listOf(Color(0xFF2D2D33), Color(0xFF0E0E12))
            )
            val entries = List(minOf(3, array.length())) { index ->
                val winner = array.optJSONObject(index) ?: JSONObject()
                val name = winner.optString("name").ifBlank {
                    winner.optString("nickname", "Player")
                }.ifBlank { "Player" }
                val reward = when {
                    winner.has("win") -> winner.optLong("win", 0L)
                    winner.has("amount") -> winner.optLong("amount", 0L)
                    else -> winner.optLong("reward", 0L)
                }.coerceAtLeast(0L)
                val avatar = winner.optString("avatar").ifBlank {
                    winner.optString("avatarUrl")
                }.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                FrWinnerEntry(
                    rankIconUrl = rankUrls[index],
                    nickname = name,
                    reward = frFormatAmount(reward),
                    avatarColors = colors[index],
                    avatarUrl = avatar
                )
            }
            scope.launch(Dispatchers.Main.immediate) {
                when (winnerRound) {
                    latestRound - 1 -> previousRoundWinners = entries
                    latestRound -> currentRoundWinners = entries
                    else -> android.util.Log.d("FruitRottle", "Ignored winners for stale/future round $winnerRound")
                }
            }
        }
        walletSocket?.on(Socket.EVENT_CONNECT, onConnect)
        walletSocket?.on("wallet_balance_updated", onBalanceUpdated)
        fruitGameSocket?.on(Socket.EVENT_CONNECT, onGameConnect)
        fruitGameSocket?.on("fruitrottle_round_bets", onRoundBets)
        fruitGameSocket?.on("fruitrottle_online_count", onOnlineCount)
        fruitGameSocket?.on("fruitparty_top_winners_v2", onPreviousWinners)
        if (walletSocket?.connected() == true) {
            registerWallet()
            fruitGameSocket?.emit("fruitrottle_game_join")
            fruitGameSocket?.emit("fruitrottle_round_request", JSONObject().put("round", latestRound))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", latestRound - 1))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", latestRound))
        } else walletSocket?.connect()
        if (fruitGameSocket?.connected() != true) fruitGameSocket?.connect()
        onDispose {
            walletSocket?.off(Socket.EVENT_CONNECT, onConnect)
            walletSocket?.off("wallet_balance_updated", onBalanceUpdated)
            fruitGameSocket?.off(Socket.EVENT_CONNECT, onGameConnect)
            fruitGameSocket?.off("fruitrottle_round_bets", onRoundBets)
            fruitGameSocket?.off("fruitrottle_online_count", onOnlineCount)
            fruitGameSocket?.off("fruitparty_top_winners_v2", onPreviousWinners)
            walletSocket?.disconnect(); walletSocket?.close()
            fruitGameSocket?.emit("fruitrottle_game_leave")
            fruitGameSocket?.disconnect(); fruitGameSocket?.close()
        }
    }

    LaunchedEffect(currentRound, fruitGameSocket) {
        if (currentRound > 1 && currentRoundWinners.isNotEmpty()) previousRoundWinners = currentRoundWinners
        currentRoundWinners = emptyList()
        if (currentRound > 0 && fruitGameSocket?.connected() == true) {
            fruitGameSocket?.emit("fruitrottle_round_request", JSONObject().put("round", currentRound))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", currentRound - 1))
            fruitGameSocket?.emit("fruitparty_top_winners_request", JSONObject().put("round", currentRound))
        }
    }

    // Fixed: Network call moved to Dispatchers.IO (previously threw NetworkOnMainThreadException)
    LaunchedEffect(walletUserId) {
        if (walletUserId.isBlank()) return@LaunchedEffect
        runCatching {
            withContext(Dispatchers.IO) {
                val encoded = java.net.URLEncoder.encode(walletUserId, "UTF-8")
                 val idToken = SocketIOConfig.getFirebaseIdToken() ?: error("Please sign in again.")
                val connection = (URL("${SocketIOConfig.BASE_URL}/api/lucky-bag/wallet/$encoded").openConnection() as HttpURLConnection).apply { setRequestProperty("Authorization", "Bearer $idToken");
                    connectTimeout = 15000; readTimeout = 15000
                    setRequestProperty("Cache-Control", "no-cache"); setRequestProperty("Accept", "application/json")
                }
                try {
                    val code = connection.responseCode
                    val body = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    check(code in 200..299) { "Wallet refresh failed: HTTP $code" }
                    JSONObject(body).optLong("balance", -1L).also { check(it >= 0L) { "Invalid wallet balance" } }
                } finally {
                    connection.disconnect()
                }
            }
        }.onSuccess { balance ->
            walletStateMutex.withLock {
                walletBalance = (balance + NativeWalletPending.delta(context, walletUserId)).coerceAtLeast(0L)
                walletPrefs.edit().putLong("balance_$walletUserId", walletBalance)
                    .putLong("last_sync_$walletUserId", System.currentTimeMillis()).apply()
            }
        }.onFailure { android.util.Log.e("FruitRottle", "Initial wallet refresh failed", it) }
        runCatching { syncFruitWalletChanges() }
            .onFailure { android.util.Log.w("FruitRottle", "Pending wallet retry deferred", it) }
    }

    // Audio & Settings Volume State (persisted + wired directly to MediaPlayers)
    var soundVolume by remember { mutableFloatStateOf(audioPrefs.getFloat("sound_volume", 1f).coerceIn(0f, 1f)) }
    var musicVolume by remember { mutableFloatStateOf(audioPrefs.getFloat("music_volume", 1f).coerceIn(0f, 1f)) }
    val latestSoundVolume by rememberUpdatedState(soundVolume)
    val latestMusicVolume by rememberUpdatedState(musicVolume)

    val chipClickPlayer = remember { MediaPlayer() }
    val backgroundMusicPlayer = remember { MediaPlayer() }
    val winnerSoundPlayer = remember { MediaPlayer() }
    var chipClickReady by remember { mutableStateOf(false) }
    var backgroundMusicReady by remember { mutableStateOf(false) }
    var winnerSoundReady by remember { mutableStateOf(false) }
    var winnerSoundPlayed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        fun prepareAudio(player: MediaPlayer, url: String, looping: Boolean, onReady: () -> Unit) {
            runCatching {
                player.setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_GAME)
                        .setContentType(if (looping) android.media.AudioAttributes.CONTENT_TYPE_MUSIC else android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                player.setDataSource(url)
                player.isLooping = looping
                player.setOnPreparedListener { mp ->
                    val vol = if (looping) latestMusicVolume.coerceIn(0f, 1f) else latestSoundVolume.coerceIn(0f, 1f)
                    runCatching { mp.setVolume(vol, vol) }
                    onReady()
                    if (looping && vol > 0.01f) runCatching { mp.start() }
                }
                player.setOnErrorListener { _, _, _ -> true }
                player.prepareAsync()
            }.onFailure { android.util.Log.e("FruitRottleAudio", "Audio prepare failed: $url", it) }
        }
        prepareAudio(chipClickPlayer, FR_CHIP_CLICK_SOUND, false) { chipClickReady = true }
        prepareAudio(backgroundMusicPlayer, FR_BACKGROUND_MUSIC, true) { backgroundMusicReady = true }
        prepareAudio(winnerSoundPlayer, FR_WINNER_SOUND, false) { winnerSoundReady = true }
        onDispose {
            listOf(chipClickPlayer, backgroundMusicPlayer, winnerSoundPlayer).forEach { player ->
                runCatching { if (player.isPlaying) player.stop() }
                runCatching { player.release() }
            }
        }
    }

    // Live Music Volume Control from Settings Slider
    LaunchedEffect(musicVolume, backgroundMusicReady) {
        val vol = musicVolume.coerceIn(0f, 1f)
        audioPrefs.edit().putFloat("music_volume", vol).apply()
        if (!backgroundMusicReady) return@LaunchedEffect
        runCatching {
            backgroundMusicPlayer.setVolume(vol, vol)
            if (vol <= 0.01f) {
                if (backgroundMusicPlayer.isPlaying) backgroundMusicPlayer.pause()
            } else {
                if (!backgroundMusicPlayer.isPlaying) backgroundMusicPlayer.start()
            }
        }
    }

    // Live Sound Effects Volume Control from Settings Slider
    LaunchedEffect(soundVolume, chipClickReady, winnerSoundReady) {
        val vol = soundVolume.coerceIn(0f, 1f)
        audioPrefs.edit().putFloat("sound_volume", vol).apply()
        if (chipClickReady) {
            runCatching {
                chipClickPlayer.setVolume(vol, vol)
                if (vol <= 0.01f && chipClickPlayer.isPlaying) chipClickPlayer.pause()
            }
        }
        if (winnerSoundReady) {
            runCatching {
                winnerSoundPlayer.setVolume(vol, vol)
                if (vol <= 0.01f && winnerSoundPlayer.isPlaying) winnerSoundPlayer.pause()
            }
        }
    }

    fun playFruitChipClick() {
        val vol = latestSoundVolume.coerceIn(0f, 1f)
        if (!chipClickReady || vol <= 0.01f) return
        runCatching {
            chipClickPlayer.setVolume(vol, vol)
            if (chipClickPlayer.isPlaying) chipClickPlayer.pause()
            chipClickPlayer.seekTo(0)
            chipClickPlayer.start()
        }.onFailure { android.util.Log.e("FruitRottleAudio", "Chip click playback failed", it) }
    }

    val fruits = remember {
        listOf(
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132222.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132241.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132303.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132323.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132342.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132408.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132430.png",
            "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_132449.png"
        )
    }

    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    var timerSeconds by remember { mutableIntStateOf(25) }
    var selectedChipIndex by remember { mutableIntStateOf(0) }
    var showRules by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showWinner by remember { mutableStateOf(false) }

    LaunchedEffect(showWinner, winnerSoundReady) {
        val vol = latestSoundVolume.coerceIn(0f, 1f)
        if (showWinner && !winnerSoundPlayed && winnerSoundReady) {
            winnerSoundPlayed = true
            if (vol > 0.01f) {
                runCatching {
                    winnerSoundPlayer.setVolume(vol, vol)
                    winnerSoundPlayer.seekTo(0)
                    winnerSoundPlayer.start()
                }
            }
        } else if (!showWinner) {
            winnerSoundPlayed = false
            runCatching {
                if (winnerSoundPlayer.isPlaying) winnerSoundPlayer.pause()
                winnerSoundPlayer.seekTo(0)
            }
        }
    }

    var winningSlots by remember { mutableStateOf<List<Int>>(emptyList()) }
    var paidRound by remember { mutableIntStateOf(-1) }
    var recordedResultRound by remember { mutableIntStateOf(-1) }

    // Spin bubble states
    var activeBubbles by remember { mutableStateOf<List<Int>>(emptyList()) }
    var trailBubbles by remember { mutableStateOf<List<Int>>(emptyList()) }
    val resultHistory = remember {
        mutableStateListOf(
            fruits[2], fruits[3], fruits[1], fruits[3],
            fruits[5], fruits[1], fruits[7], fruits[2]
        )
    }

    val animatedProgress by animateFloatAsState(progress, label = "fruit-rottle-loading")
    val sheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.55f

    BackHandler {
        when {
            showRules -> showRules = false
            showSettings -> showSettings = false
            manualWinnerOpen -> manualWinnerOpen = false
            else -> onClose()
        }
    }

    LaunchedEffect(Unit) {
        for (step in 1..100) {
            progress = step / 100f
            delay(24L)
        }
        loading = false
    }

    val fruitChipValues = listOf(1_000L, 10_000L, 50_000L, 500_000L, 5_000_000L)

    fun triggerFruitBetCoins(fruitIndex: Int, amount: Long) {
        val coinCount = when {
            amount >= 5_000_000L -> 6
            amount >= 500_000L -> 5
            amount >= 50_000L -> 4
            amount >= 10_000L -> 3
            else -> 2
        }
        val vectors = listOf(-28f to -20f, -14f to 24f, 0f to -30f, 15f to 22f, 29f to -12f, 4f to 34f)
        val xFraction = 0.224f + (fruitIndex % 4) * 0.184f
        val yFraction = if (fruitIndex < 4) 0.37f else 0.64f
        val spawned = List(coinCount) { index ->
            flyingBetCoinId += 1L
            val vector = vectors[index % vectors.size]
            FrBetCoin(flyingBetCoinId, xFraction, yFraction, vector.first, vector.second, index * 38L)
        }
        flyingBetCoins = (flyingBetCoins + spawned).takeLast(24)
    }

    fun placeFruitBet(fruitIndex: Int, amount: Long = fruitChipValues[selectedChipIndex]) {
        if (fruitIndex !in 0..7 || amount <= 0L || loading || timerSeconds <= 0 ||
            walletUserId.isBlank() || walletBalance < amount
        ) return
        val betRound = currentRound
        scope.launch {
            val debited = runCatching { fruitWalletChange(-amount, "Bet on fruit $fruitIndex in Fruit Rottle") }
                .onFailure { android.util.Log.e("FruitRottle", "Wallet bet debit failed", it) }.isSuccess
            if (debited && currentRound == betRound && timerSeconds > 0) {
                myBets = myBets.toMutableList().also { it[fruitIndex] += amount }
                myRoundBet += amount
                fruitTotals = fruitTotals.toMutableList().also { it[fruitIndex] += amount }
                roundTotalBet += amount
                playFruitChipClick()
                triggerFruitBetCoins(fruitIndex, amount)
                fruitGameSocket?.emit(
                    "fruitrottle_bet_update",
                    JSONObject()
                        .put("round", betRound).put("fruitIndex", fruitIndex)
                        .put("amount", amount).put("userId", walletUserId)
                )
            } else if (debited) {
                runCatching { fruitWalletChange(amount, "Refund: Fruit Rottle round changed") }
                    .onFailure { android.util.Log.e("FruitRottle", "Round-change refund failed", it) }
            }
        }
    }

    fun repeatFruitBets() {
        if (loading || timerSeconds <= 0 || lastBets.none { it > 0L }) return
        lastBets.forEachIndexed { index, amount -> if (amount > 0L) placeFruitBet(index, amount) }
    }

    // Wall-clock synced round loop (25s bet + 8s smooth Faster->Medium->Slow spin + 1s hold + 2s WIN/payout + 4.7s winner page = 40.7s)
    LaunchedEffect(loading) {
        if (!loading) {
            var processedRound = -1
            var currentOutcome = computeFrRoundOutcome(1)
            var spinStartSlot = 0
            var seededHistory = false

            fun executePayoutIfNeeded(round: Int, outcome: FrRoundOutcome) {
                if (paidRound == round) return
                paidRound = round
                val winningFruitIds = outcome.winningSlots
                    .mapNotNull { slot -> FR_WHEEL_SLOTS[slot].fruitIndex.takeIf { it in 0..7 } }
                    .distinct()
                val multipliers = listOf(24L, 7L, 5L, 3L, 50L, 9L, 14L, 10L)
                val payout = winningFruitIds.sumOf { fruitId -> myBets[fruitId] * multipliers[fruitId] }
                if (payout > 0L && walletUserId.isNotBlank()) {
                    scope.launch {
                        runCatching { fruitWalletChange(payout, "Won in Fruit Rottle") }
                            .onSuccess {
                                val stats = context.getSharedPreferences("fruit_rottle_stats", Context.MODE_PRIVATE)
                                val dayKey = java.util.Calendar.getInstance().let { "${it.get(java.util.Calendar.YEAR)}-${it.get(java.util.Calendar.DAY_OF_YEAR)}" }
                                todayProfit = if (stats.getString("day_$walletUserId", "") == dayKey) todayProfit + payout else payout
                                stats.edit().putString("day_$walletUserId", dayKey).putLong("profit_$walletUserId", todayProfit).apply()
                                fruitGameSocket?.emit(
                                    "fruitparty_winner_update",
                                    JSONObject()
                                        .put("round", round).put("userId", walletUserId).put("accountId", walletAccountNumber)
                                        .put("name", playerName).put("avatar", playerAvatar).put("win", payout)
                                )
                            }
                            .onFailure { android.util.Log.e("FruitRottle", "Winner payout failed", it) }
                    }
                }
            }

            fun recordResultIfNeeded(round: Int, outcome: FrRoundOutcome) {
                if (recordedResultRound == round) return
                recordedResultRound = round
                outcome.winningSlots.forEach { slotIndex ->
                    val fruitId = FR_WHEEL_SLOTS[slotIndex].fruitIndex
                    if (fruitId in fruits.indices) {
                        resultHistory.add(0, fruits[fruitId])
                        if (resultHistory.size > 8) {
                            resultHistory.removeAt(resultHistory.lastIndex)
                        }
                    }
                }
            }

            while (true) {
                val now = System.currentTimeMillis()
                val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
                if (calendar.get(java.util.Calendar.HOUR_OF_DAY) < 5) {
                    calendar.add(java.util.Calendar.DAY_OF_YEAR, -1)
                }
                calendar.set(java.util.Calendar.HOUR_OF_DAY, 5)
                calendar.set(java.util.Calendar.MINUTE, 0)
                calendar.set(java.util.Calendar.SECOND, 0)
                calendar.set(java.util.Calendar.MILLISECOND, 0)
                val resetAt = calendar.timeInMillis
                val elapsedMs = (now - resetAt).coerceAtLeast(0L)
                val round = (elapsedMs / 40_700L).toInt() + 1
                currentRound = round
                val cycleMs = elapsedMs % 40_700L

                // Seed resultHistory with deterministic past completed rounds once on join
                if (!seededHistory) {
                    seededHistory = true
                    val pastFruits = mutableListOf<String>()
                    var r = round - 1
                    while (r >= 1 && pastFruits.size < 8) {
                        val past = computeFrRoundOutcome(r)
                        past.winningSlots.reversed().forEach { slotIndex ->
                            val fruitId = FR_WHEEL_SLOTS[slotIndex].fruitIndex
                            if (fruitId in fruits.indices && pastFruits.size < 8) {
                                pastFruits.add(fruits[fruitId])
                            }
                        }
                        r--
                    }
                    if (pastFruits.isNotEmpty()) {
                        resultHistory.clear()
                        resultHistory.addAll(pastFruits)
                    }
                }

                // Transition to new round (never blocks, never records result prematurely)
                if (processedRound != round) {
                    if (processedRound >= 0 && myBets.any { it > 0L }) {
                        lastBets = myBets
                    }
                    myBets = List(8) { 0L }
                    myRoundBet = 0L
                    fruitTotals = List(8) { 0L }
                    roundTotalBet = 0L
                    fruitGameSocket?.emit("fruitrottle_round_request", JSONObject().put("round", round))
                    processedRound = round
                    currentOutcome = computeFrRoundOutcome(round)
                    spinStartSlot = if (round > 1) {
                        computeFrRoundOutcome(round - 1).winningSlots.firstOrNull() ?: 0
                    } else {
                        0
                    }
                }

                when {
                    cycleMs < 25_000L -> {
                        timerSeconds = ((25_000L - cycleMs + 999L) / 1000L).toInt().coerceIn(1, 25)
                        showWinner = false
                        winningSlots = emptyList()
                        activeBubbles = emptyList()
                        trailBubbles = emptyList()
                        delay(50L)
                    }

                    cycleMs < 33_000L -> {
                        timerSeconds = 0
                        showWinner = false
                        winningSlots = emptyList()
                        val spinElapsedMs = (cycleMs - 25_000L).coerceIn(0L, 8_000L)
                        val (active, trail) = frComputeSpinFrame(
                            spinElapsedMs = spinElapsedMs,
                            startSlot = spinStartSlot,
                            outcome = currentOutcome
                        )
                        activeBubbles = active
                        trailBubbles = trail
                        delay(16L)
                    }

                    cycleMs < 34_000L -> {
                        // Hold landed winning bubble(s) for 1s & push result to Result Patti
                        timerSeconds = 0
                        showWinner = false
                        winningSlots = emptyList()
                        activeBubbles = currentOutcome.winningSlots
                        trailBubbles = emptyList()
                        recordResultIfNeeded(round, currentOutcome)
                        delay(50L)
                    }

                    cycleMs < 36_000L -> {
                        timerSeconds = 0
                        recordResultIfNeeded(round, currentOutcome)
                        executePayoutIfNeeded(round, currentOutcome)
                        activeBubbles = emptyList()
                        trailBubbles = emptyList()
                        winningSlots = currentOutcome.winningSlots
                        showWinner = false
                        delay(50L)
                    }

                    else -> {
                        timerSeconds = 0
                        recordResultIfNeeded(round, currentOutcome)
                        executePayoutIfNeeded(round, currentOutcome)
                        winningSlots = emptyList()
                        showRules = false
                        showSettings = false
                        showWinner = true
                        activeBubbles = emptyList()
                        trailBubbles = emptyList()
                        delay(50L)
                    }
                }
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
            shape = RectangleShape
        ) {
            if (loading) {
                FrLoadingPage(progress = animatedProgress)
            } else {
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(FR_BG, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)

                    val topMultipliers = listOf("24X", "7X", "5X", "3X")
                    val bottomMultipliers = listOf("50X", "9X", "14X", "10X")
                    val colWeights = listOf(0.95f, 1.05f, 1.05f, 0.95f)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 72.dp, bottom = 114.dp),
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
                                    // 24 Outer-Ring Fruits (slightly smaller & more spaced out)
                                    val outerIconSize = tableW * 0.046f
                                    FR_WHEEL_SLOTS.forEach { slot ->
                                        if (slot.type == FrSlotType.FRUIT) {
                                            AsyncImage(
                                                model = fruits[slot.fruitIndex],
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .offset(
                                                        x = tableW * slot.xFrac - outerIconSize / 2,
                                                        y = tableH * slot.yFrac - outerIconSize / 2
                                                    )
                                                    .size(outerIconSize),
                                                contentScale = ContentScale.Fit
                                            )
                                        }
                                    }

                                    // Top Center: Compact BIG LUCK Badge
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
                                            .padding(top = tableH * 0.062f)
                                            .width(tableW * 0.110f)
                                            .height(tableH * 0.072f)
                                    )

                                    // Timer Ribbon right above the middle green card
                                    FrTimerBanner(
                                        secondsLeft = timerSeconds,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = tableH * 0.148f)
                                            .width(tableW * 0.245f)
                                            .height(tableH * 0.072f)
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
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxWidth()
                                                            .clickable(
                                                                interactionSource = remember { MutableInteractionSource() },
                                                                indication = null
                                                            ) { placeFruitBet(index) },
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 1.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            AsyncImage(
                                                                fruits[index],
                                                                null,
                                                                Modifier.fillMaxSize().graphicsLayer(scaleX = 1.16f, scaleY = 1.16f),
                                                                contentScale = ContentScale.Fit
                                                            )
                                                            if (winningSlots.any { FR_WHEEL_SLOTS[it].fruitIndex == index }) {
                                                                AsyncImage(FR_WIN_MARK, "WIN", Modifier.size(35.dp), contentScale = ContentScale.Fit)
                                                            }
                                                        }
                                                        FrZeroRow(
                                                            totalBet = fruitTotals[index],
                                                            mineBet = myBets[index],
                                                            onClick = { placeFruitBet(index) }
                                                        )
                                                    }
                                                }
                                            }
                                        }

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
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxWidth()
                                                            .clickable(
                                                                interactionSource = remember { MutableInteractionSource() },
                                                                indication = null
                                                            ) { placeFruitBet(index + 4) },
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        FrZeroRow(
                                                            totalBet = fruitTotals[index + 4],
                                                            mineBet = myBets[index + 4],
                                                            onClick = { placeFruitBet(index + 4) }
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxWidth()
                                                                .padding(horizontal = 1.dp),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            AsyncImage(
                                                                fruits[index + 4],
                                                                null,
                                                                Modifier.fillMaxSize().graphicsLayer(scaleX = 1.16f, scaleY = 1.16f),
                                                                contentScale = ContentScale.Fit
                                                            )
                                                            if (winningSlots.any { FR_WHEEL_SLOTS[it].fruitIndex == index + 4 }) {
                                                                AsyncImage(FR_WIN_MARK, "WIN", Modifier.size(22.dp), contentScale = ContentScale.Fit)
                                                            }
                                                        }
                                                    }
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

                                    // Bottom Center: Compact Super LUCK Badge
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
                                            .padding(bottom = tableH * 0.062f)
                                            .offset(y = 2.dp)
                                            .width(tableW * 0.110f)
                                            .height(tableH * 0.072f)
                                    )

                                    // Motion Trail Bubbles during Faster/Medium spin
                                    trailBubbles.forEachIndexed { trailIdx, slotIdx ->
                                        val slot = FR_WHEEL_SLOTS[slotIdx]
                                        val isLuck = slot.type != FrSlotType.FRUIT
                                        val bW = if (isLuck) tableW * 0.136f else outerIconSize * 1.54f
                                        val bH = if (isLuck) tableH * 0.100f else outerIconSize * 1.54f
                                        FrSpinBubble(
                                            isPill = isLuck,
                                            alpha = if (trailIdx == 0) 0.42f else 0.20f,
                                            modifier = Modifier
                                                .offset(
                                                    x = tableW * slot.xFrac - bW / 2,
                                                    y = tableH * slot.yFrac - bH / 2
                                                )
                                                .width(bW)
                                                .height(bH)
                                        )
                                    }

                                    // Active Realistic Iridescent Bubble Pointer(s)
                                    activeBubbles.forEach { slotIdx ->
                                        val slot = FR_WHEEL_SLOTS[slotIdx]
                                        val isLuck = slot.type != FrSlotType.FRUIT
                                        val bW = if (isLuck) tableW * 0.140f else outerIconSize * 1.62f
                                        val bH = if (isLuck) tableH * 0.104f else outerIconSize * 1.62f
                                        FrSpinBubble(
                                            isPill = isLuck,
                                            alpha = 1f,
                                            modifier = Modifier
                                                .offset(
                                                    x = tableW * slot.xFrac - bW / 2,
                                                    y = tableH * slot.yFrac - bH / 2
                                                )
                                                .width(bW)
                                                .height(bH)
                                        )
                                    }

                                    flyingBetCoins.forEach { coin ->
                                        key(coin.id) {
                                            FrBetCoinItem(
                                                coin = coin,
                                                modifier = Modifier
                                                    .offset(
                                                        x = tableW * coin.xFraction - 9.dp,
                                                        y = tableH * coin.yFraction - 9.dp
                                                    )
                                                    .size(18.dp),
                                                onFinished = { doneId -> flyingBetCoins = flyingBetCoins.filterNot { it.id == doneId } }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Row 1: Single Full-Width Top Header Patti (exact previous UI + real-time winners/online)
                    FrTopHeaderPatti(
                        topWinners = previousRoundWinners,
                        onlineCount = "$onlinePlayers",
                        onTop3Click = { manualWinnerOpen = true },
                        onHelpClick = {
                            showSettings = false
                            showRules = true
                        },
                        onSettingsClick = {
                            showRules = false
                            showSettings = true
                        },
                        onCloseClick = onClose,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .height(39.dp)
                    )

                    // Row 2: Task Left/Right Icons + Live Result Patti in the middle
                    AsyncImage(
                        model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_133146.png",
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp, top = 42.dp)
                            .size(30.dp),
                        contentScale = ContentScale.Fit
                    )
                    FrResultPatti(
                        resultFruitUrls = resultHistory,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(start = 44.dp, end = 44.dp, top = 43.dp)
                            .height(28.dp)
                    )
                    AsyncImage(
                        model = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261129_133209.png",
                        contentDescription = "Previous round winners",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 10.dp, top = 42.dp)
                            .size(30.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { manualWinnerOpen = true },
                        contentScale = ContentScale.Fit
                    )

                    // Bottom Dock: Total/Mine + Chips (Golden Border on Click) & Repeat on FR_TRAY + Balance/Profit/Big Winner
                    FrBottomDock(
                        selectedChipIndex = selectedChipIndex,
                        onSelectChip = { selectedChipIndex = it; playFruitChipClick() },
                        totalBet = roundTotalBet,
                        mineBet = myRoundBet,
                        userCoins = walletBalance,
                        todayProfit = todayProfit,
                        bigWinnerName = previousRoundWinners.firstOrNull()?.nickname ?: "No winner yet",
                        bigWinnerAmount = previousRoundWinners.firstOrNull()?.reward ?: "0",
                        bigWinnerAvatar = previousRoundWinners.firstOrNull()?.avatarUrl.orEmpty(),
                        onRepeatClick = { repeatFruitBets() },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    // Rules Popup Overlay
                    if (showRules) {
                        FrRulesDialog(
                            onDismiss = { showRules = false }
                        )
                    }

                    // Settings Popup Overlay (Sound & Music sliders wired live to MediaPlayers)
                    if (showSettings) {
                        FrSettingsDialog(
                            soundVolume = soundVolume,
                            onSoundVolumeChange = { soundVolume = it },
                            musicVolume = musicVolume,
                            onMusicVolumeChange = { musicVolume = it },
                            onDismiss = { showSettings = false }
                        )
                    }

                    // Auto winner page for the completed round; header and Cup keep previous-round winners.
                    if (showWinner || manualWinnerOpen) {
                        val activeWinners = if (manualWinnerOpen) previousRoundWinners else currentRoundWinners
                        FrWinnerDialog(
                            winners = (activeWinners.take(3) + FR_DUMMY_TOP3.drop(activeWinners.take(3).size)).take(3),
                            onDismiss = { manualWinnerOpen = false }
                        )
                    }
                }
            }
        }
    }
}
