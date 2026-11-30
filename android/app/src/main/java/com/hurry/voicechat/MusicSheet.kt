package com.hurry.voicechat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MusicSheet(onClose: () -> Unit) {
    var volume by remember { mutableFloatStateOf(1f) }
    SimpleSheet("Music", onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.MusicNote, null, tint = Color.White)
            Slider(volume, { volume = it }, Modifier.weight(1f))
            Text((volume * 100).toInt().toString() + "%", Color.White, 11.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = {}) { Text("Previous", Color.White) }
            TextButton(onClick = {}) { Text("Play", Color.White) }
            TextButton(onClick = {}) { Text("Next", Color.White) }
        }
    }
}

@Composable
private fun SimpleSheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(.42f)).clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            Modifier.fillMaxWidth().clickable(enabled = false) {},
            color = Color(0xFF171717),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(Modifier.padding(18.dp).navigationBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Color.White, 18.sp, Modifier.weight(1f))
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, null, tint = Color.White)
                    }
                }
                content()
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}
