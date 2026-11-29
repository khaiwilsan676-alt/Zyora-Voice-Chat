package com.hurry.voicechat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

private const val FR_BG = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/file_00000000904082118b60ee02b0204e4b.png"
private const val FR_LOGO = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_140756.png"
private const val FR_TABLE = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_130909.png"
private const val FR_TRAY = "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132200.png"

@Composable
fun FruitRottle(onClose: () -> Unit = {}) {
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    val animatedProgress by animateFloatAsState(progress, label = "fruit-rottle-loading")
    val sheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.70f

    BackHandler { onClose() }
    LaunchedEffect(Unit) {
        for (step in 1..100) {
            progress = step / 100f
            delay(24L)
        }
        delay(120L)
        loading = false
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (loading) {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(FR_BG, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .24f)))
                AsyncImage(FR_LOGO, "Fruit Rottle", Modifier.align(Alignment.Center).size(132.dp), contentScale = ContentScale.Fit)
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, bottom = 26.dp)
                        .height(25.dp).clip(RoundedCornerShape(50))
                        .background(Color(0xFF603707)).padding(3.dp)
                ) {
                    Box(Modifier.fillMaxWidth(animatedProgress).fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(Brush.verticalGradient(listOf(Color(0xFF8BE8FF), Color(0xFF21A6FF), Color(0xFF006EE6), Color(0xFF0047AB))))
                    )
                }
            }
        } else {
            Box(Modifier.fillMaxSize()) {
                AsyncImage(FR_BG, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .18f)))
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheetHeight),
                    color = Color.Transparent,
                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                        AsyncImage(FR_BG, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        AsyncImage(FR_TABLE, "Fruit Rottle table", Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 5.dp), contentScale = ContentScale.FillWidth)
                        AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133121.png", "Help", Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 12.dp).size(34.dp), contentScale = ContentScale.Fit)
                        AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133146.png", null, Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 52.dp).size(34.dp), contentScale = ContentScale.Fit)
                        AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133209.png", null, Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 52.dp).size(34.dp), contentScale = ContentScale.Fit)
                        AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133235.png", "Settings", Modifier.align(Alignment.TopEnd).padding(end = 54.dp, top = 12.dp).size(34.dp), contentScale = ContentScale.Fit)
                        AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_133257.png", "Close", Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 12.dp).size(34.dp).clickable { onClose() }, contentScale = ContentScale.Fit)

                        val fruits = listOf(
                            "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132222.png", "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132241.png",
                            "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132303.png", "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132323.png",
                            "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132342.png", "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132408.png",
                            "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132430.png", "https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/IMG_20261129_132449.png"
                        )
                        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                fruits.take(4).forEach { url ->
                                    AsyncImage(url, null, Modifier.weight(1f).height(62.dp).padding(2.dp), contentScale = ContentScale.Fit)
                                }
                            }
                            Spacer(Modifier.height(58.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                fruits.drop(4).forEach { url ->
                                    AsyncImage(url, null, Modifier.weight(1f).height(62.dp).padding(2.dp), contentScale = ContentScale.Fit)
                                }
                            }
                        }
                        Row(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 76.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("IMG_20261121_102630.png", "IMG_20261121_102707.png", "IMG_20261121_102752.png", "IMG_20261121_102814.png", "IMG_20261121_102835.png").forEach { chip ->
                                AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/$chip", "Bet chip", Modifier.size(42.dp), contentScale = ContentScale.Fit)
                            }
                            AsyncImage("https://raw.githubusercontent.com/khaiwilsan676-alt/Zyora-Voice-Chat/main/public/file_00000000e56882119c217d508b6733dc.png", "Coins", Modifier.size(30.dp), contentScale = ContentScale.Fit)
                        }
                        AsyncImage(FR_TRAY, "Chips tray", Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 8.dp), contentScale = ContentScale.FillWidth)
                    }
                }
            }
        }
    }
}
