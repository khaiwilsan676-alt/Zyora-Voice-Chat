package com.hurry.voicechat

import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val BASE_IMAGE_URL =
    "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/"
private const val HURRY_FALLBACK_IMAGE_URL =
    "https://raw.githubusercontent.com/khaiwilsan676-alt/Hurry-Voice-Chat/main/public/"
private const val TOP_BANNER_URL =
    "${BASE_IMAGE_URL}file_000000003580821182d6c10760b020c5.png"
private const val STAR_PNG_URL =
    "${BASE_IMAGE_URL}file_00000000477c8211931ad75d3a1cebb6.png"

// Screen & Big Card exact palette
private val BgDarkPurple = Color(0xFF190223)
private val BigCardGradTop = Color(0xFF43085D)
private val BigCardGradMid = Color(0xFF36054C)
private val BigCardGradBottom = Color(0xFF2B033E)
private val BigCardBorderTop = Color(0xFFC59EDB)
private val BigCardBorderMid = Color(0xFF8C5EA6)
private val BigCardBorderBottom = Color(0xFFA778C2)

// Recessed Level Pill palette
private val PillGradTop = Color(0xFF190124)
private val PillGradBottom = Color(0xFF250335)
private val PillBorderTop = Color(0xFF47185E)
private val PillBorderBottom = Color(0xFF7D4B97)

private val GoldQuoteText = Color(0xFFEBD07C)

// Small Reward Box exact palette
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

private fun themeAssetForLevel(level: Int): String = when (level) {
    1, 2, 3 -> "IMG_20261130_225732.jpg"
    4, 5, 6 -> "IMG_20261130_225625.jpg"
    else -> "IMG_20261130_225703.jpg"
}

private fun frameAssetForLevel(level: Int): String = when (level) {
    1, 2 -> "file_00000000a77c8211a913aef88c4d9a4d.png"
    3, 4 -> "IMG_20261130_234030.png"
    5, 6, 7 -> "IMG_20261130_234103.png"
    else -> "IMG_20261130_234103.png"
}

private fun frameVideoForLevel(level: Int): String? = when (level) {
    3, 4 -> "VID_20261130_100409_443_bsl.mp4"
    5, 6, 7 -> "VID_20261130_100326_863_bsl.mp4"
    8, 9 -> "VID_20261130_100242_462_bsl.mp4"
    else -> null
}

@Composable
private fun RoyalRewardAssetImage(
    fileName: String,
    contentDescription: String,
    contentScale: ContentScale = ContentScale.Fit,
    modifier: Modifier = Modifier
) {
    var useFallback by remember(fileName) { mutableStateOf(false) }
    val modelUrl = (if (useFallback) HURRY_FALLBACK_IMAGE_URL else BASE_IMAGE_URL) + fileName
    AsyncImage(
        model = modelUrl,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
        onError = { if (!useFallback) useFallback = true }
    )
}

@Composable
private fun rememberRemoteImageBitmap(url: String): ImageBitmap? {
    val context = LocalContext.current.applicationContext
    var imageBitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(url) {
        imageBitmap = withContext(Dispatchers.IO) {
            val cacheFile = File(context.cacheDir, "royal_recharge_${url.hashCode()}.img")
            try {
                if (cacheFile.exists() && cacheFile.length() > 0L) {
                    BitmapFactory.decodeFile(cacheFile.absolutePath)?.asImageBitmap()
                } else {
                    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10000
                        readTimeout = 10000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Android")
                    }
                    try {
                        connection.connect()
                        if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                            val bytes = connection.inputStream.use { it.readBytes() }
                            cacheFile.parentFile?.mkdirs()
                            cacheFile.writeBytes(bytes)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                        } else null
                    } finally {
                        connection.disconnect()
                    }
                }
            } catch (_: Exception) {
                if (cacheFile.exists()) BitmapFactory.decodeFile(cacheFile.absolutePath)?.asImageBitmap() else null
            }
        }
    }

    return imageBitmap
}

@Composable
fun RoyalRecharge(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val authPrefs = remember(context) {
        context.getSharedPreferences("hurry_auth", android.content.Context.MODE_PRIVATE)
    }
    val topBannerBitmap = rememberRemoteImageBitmap(TOP_BANNER_URL)
    val starBitmap = rememberRemoteImageBitmap(STAR_PNG_URL)
    var activeFrameVideoUrl by remember { mutableStateOf<String?>(null) }

    // Always render the authenticated user's own profile details, never sample data.
    val userName = authPrefs.getString("name", authPrefs.getString("displayName", "User"))
        .orEmpty().ifBlank { "User" }
    val userId = authPrefs.getString("accountId", null)?.takeIf { it.isNotBlank() }
        ?: authPrefs.getString("uid", null)?.takeIf { it.isNotBlank() }
        ?: authPrefs.getString("id", "").orEmpty()
    val avatarValue = sequenceOf("image", "avatar", "photoUrl", "profileImage", "photo")
        .map { authPrefs.getString(it, "").orEmpty() }
        .firstOrNull { it.isNotBlank() }.orEmpty()
    val userAvatarUrl = remember(avatarValue) {
        when {
            avatarValue.startsWith("http://", true) || avatarValue.startsWith("https://", true) -> avatarValue
            avatarValue.isNotBlank() -> "${BASE_IMAGE_URL}${avatarValue.removePrefix("/")}"
            else -> ""
        }
    }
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

    // Lv.1 to Lv.8 cards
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDarkPurple),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        // 1. Top Banner Image with 5% Bottom Mix Fade (No Back Icon)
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

        // 2. Event Description Quote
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

        // 3. User Status Big Card (Same metallic gold avatar border + big card style)
        item {
            RoyalBigCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Exact 3D Metallic Gold Avatar Border from Image 1
                    ShubhMetallicGoldAvatar(
                        size = 74.dp,
                        fallbackInitial = userName.take(1).uppercase(),
                        avatarContent = {
                            if (userAvatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = userAvatarUrl,
                                    contentDescription = "Your profile avatar",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Text(
                                    text = userName.take(1).uppercase(),
                                    color = GoldQuoteText,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    )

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
                        .background(
                            Brush.verticalGradient(listOf(PillGradTop, PillGradBottom))
                        )
                        .border(
                            1.dp,
                            Brush.verticalGradient(listOf(PillBorderTop, PillBorderBottom)),
                            RoundedCornerShape(50)
                        )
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

                // Lv.0 & Star PNG + 0/40000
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
                        StarPngIcon(bitmap = starBitmap, size = 20.dp)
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
                        .background(PillGradTop)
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

        // 4. Big Level Cards (Lv.1 to Lv.8) matching Image 2
        items(levels, key = { it.level }) { tier ->
            LevelTierCard(
                tier = tier,
                starBitmap = starBitmap,
                onFrameVideoClick = { videoFile ->
                    activeFrameVideoUrl = BASE_IMAGE_URL + videoFile
                }
            )
            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    // Center-screen Frame Video Preview Dialog (Green Screen Removed)
    activeFrameVideoUrl?.let { videoUrl ->
        Dialog(
            onDismissRequest = { activeFrameVideoUrl = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { activeFrameVideoUrl = null },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(260.dp)
                        .clickable(enabled = false) {},
                    contentAlignment = Alignment.Center
                ) {
                    FrameGreenScreenVideoPreview(
                        url = videoUrl,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun FrameGreenScreenVideoPreview(
    url: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    var localVideoPath by remember(url) { mutableStateOf<String?>(null) }

    LaunchedEffect(url) {
        localVideoPath = withContext(Dispatchers.IO) {
            val cacheFile = File(context.cacheDir, "royal_frame_vid_${url.hashCode()}.mp4")
            try {
                if (cacheFile.exists() && cacheFile.length() > 0L) {
                    cacheFile.absolutePath
                } else {
                    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 12000
                        readTimeout = 12000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Android")
                    }
                    try {
                        connection.connect()
                        if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                            val bytes = connection.inputStream.use { it.readBytes() }
                            cacheFile.parentFile?.mkdirs()
                            cacheFile.writeBytes(bytes)
                            cacheFile.absolutePath
                        } else null
                    } finally {
                        connection.disconnect()
                    }
                }
            } catch (_: Exception) {
                if (cacheFile.exists() && cacheFile.length() > 0L) cacheFile.absolutePath else null
            }
        }
    }

    val videoPath = localVideoPath ?: return

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val glView = GLSurfaceView(ctx).apply {
                setEGLContextClientVersion(2)
                setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                holder.setFormat(PixelFormat.TRANSLUCENT)
                setZOrderOnTop(true)
            }
            val renderer = GreenScreenVideoRenderer(glView, videoPath)
            glView.tag = renderer
            glView.setRenderer(renderer)
            glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            glView
        },
        onRelease = { glView ->
            (glView.tag as? GreenScreenVideoRenderer)?.release()
        }
    )
}

private class GreenScreenVideoRenderer(
    private val glSurfaceView: GLSurfaceView,
    private val videoPath: String
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var textureId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var videoSurface: Surface? = null
    private var mediaPlayer: MediaPlayer? = null
    private val frameSync = Any()
    private var frameAvailable = false
    private val texMatrix = FloatArray(16)

    private val quadCoords = floatArrayOf(
        -1f, -1f, 0f, 0f,
         1f, -1f, 1f, 0f,
        -1f,  1f, 0f, 1f,
         1f,  1f, 1f, 1f
    )

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(quadCoords.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(quadCoords)
            position(0)
        }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val vertexShaderCode = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = (uTexMatrix * aTexCoord).xy;
            }
        """.trimIndent()

        val fragmentShaderCode = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES uTexture;
            void main() {
                vec4 c = texture2D(uTexture, vTexCoord);
                float maxRB = max(c.r, c.b);
                float greenExcess = c.g - maxRB;
                float alpha = 1.0 - smoothstep(0.06, 0.24, greenExcess);
                if (c.g > 0.12 && c.g > maxRB * 1.25) {
                    float ratioExcess = (c.g / max(maxRB, 0.001)) - 1.25;
                    alpha = min(alpha, 1.0 - clamp(ratioExcess * 2.5, 0.0, 1.0));
                }
                float despilledG = min(c.g, maxRB + 0.03);
                vec3 finalRgb = mix(vec3(c.r, despilledG, c.b), c.rgb, alpha);
                gl_FragColor = vec4(finalRgb * alpha, alpha);
            }
        """.trimIndent()

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexShaderCode)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentShaderCode)
        programId = GLES20.glCreateProgram().also { prog ->
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
        }

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE
        )

        val st = SurfaceTexture(textureId).apply {
            setOnFrameAvailableListener {
                synchronized(frameSync) {
                    frameAvailable = true
                }
                glSurfaceView.requestRender()
            }
        }
        surfaceTexture = st
        val surf = Surface(st)
        videoSurface = surf

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(videoPath)
                setSurface(surf)
                isLooping = true
                setVolume(0f, 0f)
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        } catch (_: Exception) {
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        synchronized(frameSync) {
            if (frameAvailable) {
                try {
                    surfaceTexture?.updateTexImage()
                    surfaceTexture?.getTransformMatrix(texMatrix)
                } catch (_: Exception) {
                }
                frameAvailable = false
            }
        }

        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        if (programId == 0) return
        GLES20.glUseProgram(programId)

        val posHandle = GLES20.glGetAttribLocation(programId, "aPosition")
        val texHandle = GLES20.glGetAttribLocation(programId, "aTexCoord")
        val matrixHandle = GLES20.glGetUniformLocation(programId, "uTexMatrix")
        val samplerHandle = GLES20.glGetUniformLocation(programId, "uTexture")

        vertexBuffer.position(0)
        GLES20.glEnableVertexAttribArray(posHandle)
        GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

        vertexBuffer.position(2)
        GLES20.glEnableVertexAttribArray(texHandle)
        GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 16, vertexBuffer)

        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, texMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(samplerHandle, 0)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(posHandle)
        GLES20.glDisableVertexAttribArray(texHandle)
    }

    private fun compileShader(type: Int, code: String): Int {
        return GLES20.glCreateShader(type).also { shader ->
            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)
        }
    }

    fun release() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        try {
            videoSurface?.release()
        } catch (_: Exception) {
        }
        videoSurface = null
        try {
            surfaceTexture?.release()
        } catch (_: Exception) {
        }
        surfaceTexture = null
    }
}

@Composable
private fun RoyalBigCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardShape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(BigCardGradTop, BigCardGradMid, BigCardGradBottom)
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(BigCardBorderTop, BigCardBorderMid, BigCardBorderBottom)
                ),
                shape = cardShape
            )
            .padding(horizontal = 14.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

@Composable
private fun ShubhMetallicGoldAvatar(
    size: Dp,
    fallbackInitial: String,
    avatarContent: (@Composable BoxScope.() -> Unit)? = null
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        // Thick 3D Metallic Gold Ring matching Image 1
        Canvas(modifier = Modifier.matchParentSize()) {
            val ringStroke = 4.8.dp.toPx()
            val radius = (this.size.minDimension - ringStroke) / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Main metallic gold ring gradient
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFF5C3),
                        Color(0xFFD6A245),
                        Color(0xFFFFF1B2),
                        Color(0xFF9F6F22),
                        Color(0xFFE7BC64),
                        Color(0xFFFFF5C3)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(this.size.width, this.size.height)
                ),
                radius = radius,
                center = center,
                style = Stroke(width = ringStroke)
            )

            // Outer crisp golden rim highlight
            drawCircle(
                color = Color(0xFFFFF7D4),
                radius = radius + ringStroke * 0.45f,
                center = center,
                style = Stroke(width = 0.7.dp.toPx())
            )

            // Inner metallic bevel shadow
            drawCircle(
                color = Color(0xFF7D5214),
                radius = radius - ringStroke * 0.45f,
                center = center,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }

        // Inner dark purple gap + circular avatar slot
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(7.5.dp)
                .clip(CircleShape)
                .background(Color(0xFF2F0C42)),
            contentAlignment = Alignment.Center
        ) {
            if (avatarContent != null) {
                avatarContent()
            } else {
                Text(
                    text = fallbackInitial,
                    color = GoldQuoteText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun RewardItemInnerContent(
    level: Int,
    reward: EventRewardItem
) {
    when (reward.title) {
        "Bubble" -> {
            if (level == 4 || level == 5) {
                PinkHeartChatBubble(
                    showWelcomeText = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .aspectRatio(1.92f)
                )
            } else if (level in 6..8) {
                RoyalGoldChatBubble(
                    showWelcomeText = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .aspectRatio(1.75f)
                )
            }
        }
        "Theme" -> {
            RoyalRewardAssetImage(
                fileName = themeAssetForLevel(level),
                contentDescription = "Theme reward",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
            )
        }
        "Frame" -> {
            RoyalRewardAssetImage(
                fileName = frameAssetForLevel(level),
                contentDescription = "Frame reward",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp)
            )
        }
        "Coins" -> {
            RoyalRewardAssetImage(
                fileName = "file_00000000b2d481fd8cd233482dbeb9ef.png",
                contentDescription = "Coins reward",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            )
        }
    }
}

@Composable
private fun LevelTierCard(
    tier: EventLevelTier,
    starBitmap: ImageBitmap?,
    onFrameVideoClick: (String) -> Unit
) {
    RoyalBigCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
    ) {
        // Recessed Dark Header Pill: "Lv.5: [Star PNG] 200000"
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.verticalGradient(listOf(PillGradTop, PillGradBottom))
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(PillBorderTop, PillBorderBottom)),
                    shape = RoundedCornerShape(50)
                )
                .padding(horizontal = 24.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Lv.${tier.level}:",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            StarPngIcon(bitmap = starBitmap, size = 24.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = tier.points.toString(),
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Reward Cards Row
        if (tier.rewards.size <= 2) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top
            ) {
                tier.rewards.forEach { reward ->
                    val frameVideo = if (reward.title == "Frame") frameVideoForLevel(tier.level) else null
                    RewardItemSlot(
                        item = reward,
                        modifier = Modifier.width(86.dp),
                        onClick = frameVideo?.let { video -> { onFrameVideoClick(video) } }
                    ) {
                        RewardItemInnerContent(level = tier.level, reward = reward)
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                tier.rewards.forEach { reward ->
                    val frameVideo = if (reward.title == "Frame") frameVideoForLevel(tier.level) else null
                    RewardItemSlot(
                        item = reward,
                        modifier = Modifier.weight(1f),
                        onClick = frameVideo?.let { video -> { onFrameVideoClick(video) } }
                    ) {
                        RewardItemInnerContent(level = tier.level, reward = reward)
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardItemSlot(
    item: EventRewardItem,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    Column(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Ornate Double-Gold Square Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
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

                drawRect(
                    color = RewardOuterGold,
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    style = Stroke(width = outerStroke)
                )

                drawRect(
                    color = RewardInnerGold,
                    topLeft = Offset(left + innerGap, top + innerGap),
                    size = Size(boxW - innerGap * 2f, boxH - innerGap * 2f),
                    style = Stroke(width = innerStroke)
                )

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
private fun StarPngIcon(
    bitmap: ImageBitmap?,
    size: Dp
) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Star",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size)
        )
    } else {
        Spacer(modifier = Modifier.size(size))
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
