package com.hurry.voicechat

import android.content.Context
import org.json.JSONObject
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.client.Ack
import java.util.UUID
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal fun updateZyoraUserBlock(context: Context, blockerId: String, blockedId: String, block: Boolean): Boolean {
    if (blockerId.isBlank() || blockedId.isBlank()) return false
    return runCatching {
        val endpoint = if (block) "block" else "unblock"
        val connection = (URL("https://zyora-server-emo9.onrender.com/api/users/$endpoint").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use {
                it.write(JSONObject().put("blockedBy", blockerId).put("blockedUser", blockedId).toString().toByteArray(Charsets.UTF_8))
            }
            connection.responseCode in 200..299
        } finally { connection.disconnect() }
    }.getOrDefault(false)
}

internal fun fetchZyoraUserBlockState(viewerId: String, targetId: String): Pair<Boolean, Boolean> {
    if (viewerId.isBlank() || targetId.isBlank()) return false to false
    return runCatching {
        val connection = (URL("https://zyora-server-emo9.onrender.com/api/users/block/status").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10000
            readTimeout = 10000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use {
                it.write(JSONObject().put("viewerId", viewerId).put("targetId", targetId).toString().toByteArray(Charsets.UTF_8))
            }
            if (connection.responseCode !in 200..299) return@runCatching false to false
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            response.optBoolean("viewerBlockedTarget") to response.optBoolean("targetBlockedViewer")
        } finally { connection.disconnect() }
    }.getOrDefault(false to false)
}

@Composable
fun UserReport(
    targetName: String,
    targetImage: String,
    targetId: String,
    onDismiss: () -> Unit,
    idBadgeImage: String? = null,
    contextPostId: String = "",
    contextPostText: String = "",
    contextPostImages: List<String> = emptyList()
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val authPrefs = remember { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
        val localIndexDb = remember { NativeIndexDatabase(context) }
        var reportCategory by remember { mutableStateOf("") }
        var reportDescription by remember { mutableStateOf("") }
        var reportSubmitted by remember { mutableStateOf(false) }
        
        val reportReasons = listOf(
            "Harassment",
            "Hate speech",
            "Violence",
            "Other"
        )

        // Submit button wala Blue (0xFF237BEE) mixing into Grey (0xFFF7F8FA)
        val gradientBrush = Brush.verticalGradient(
            colors = listOf(Color(0xFF1D65C9), Color(0xFFF7F8FA)),
            startY = 0f,
            endY = 300f 
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF7F8FA))
        ) {
            // Top Gradient Background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(gradientBrush)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.Black)
                    }
                    Text(
                        "Report",
                        modifier = Modifier.weight(1f).padding(end = 48.dp),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Black,
                        textAlign = TextAlign.Center
                    )
                }

                // Success Screen
                if (reportSubmitted) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier.size(76.dp).clip(CircleShape).background(Color(0xFFE7F8F0)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF16A36A), modifier = Modifier.size(38.dp))
                        }
                        Text(
                            "Thanks for letting us know",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF202633),
                            modifier = Modifier.padding(top = 20.dp)
                        )
                        Text(
                            "Your report helps us keep Zyora safe for everyone.",
                            color = Color(0xFF77808E),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF237BEE))
                        ) { Text("Done", color = Color.White, fontWeight = FontWeight.SemiBold) }
                    }
                } else {
                    // Form UI
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp)
                    ) {
                        Spacer(modifier = Modifier.height(16.dp))

                        reportReasons.chunked(2).forEach { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowItems.forEach { reason ->
                                    val isSelected = reportCategory == reason
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) Color(0xFFEAF2FF) else Color.White)
                                            .border(
                                                width = 1.dp,
                                                color = if (isSelected) Color(0xFF237BEE) else Color.Transparent,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { reportCategory = reason }
                                            .padding(vertical = 14.dp, horizontal = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = reason,
                                            color = if (isSelected) Color(0xFF237BEE) else Color(0xFF303846),
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        Text(
                            text = "Description",
                            fontSize = 14.sp,
                            color = Color(0xFF303846),
                            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)
                        )

                        OutlinedTextField(
                            value = reportDescription,
                            onValueChange = { if (it.length <= 500) reportDescription = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp),
                            placeholder = { Text("Please enter", color = Color(0xFF9AA3AF), fontSize = 14.sp) },
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White
                            )
                        )
                    }

                    // Bottom Submit Button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 24.dp)
                            .navigationBarsPadding()
                    ) {
                        Button(
                            onClick = {
                                if (reportCategory.isNotBlank()) {
                                    val timestamp = System.currentTimeMillis()
                                    val senderId = authPrefs.getString("uid", "").orEmpty()
                                        .ifBlank { authPrefs.getString("accountId", "").orEmpty() }
                                    val reportId = "report_${UUID.randomUUID()}"
                                    val payload = JSONObject()
                                        .put("id", reportId)
                                        .put("senderId", senderId)
                                        .put("senderName", authPrefs.getString("name", "User").orEmpty())
                                        .put("senderPhoto", authPrefs.getString("image", "").orEmpty())
                                        .put("reportedId", targetId)
                                        .put("reportedName", targetName)
                                        .put("reportedPhoto", targetImage)
                                        .put("reportedPostId", contextPostId)
                                        .put("reportedPostText", contextPostText)
                                        .put("reportedPostImages", org.json.JSONArray(contextPostImages))
                                        .put("category", reportCategory)
                                        .put("description", reportDescription.trim())
                                        .put("timestamp", timestamp)
                                    localIndexDb.saveUserReport(reportId, payload)
                                    runCatching {
                                        val reportSocket = IO.socket("https://zyora-server-emo9.onrender.com")
                                        reportSocket.on(Socket.EVENT_CONNECT) {
                                            reportSocket.emit("user_report", payload, Ack {
                                                reportSocket.disconnect()
                                                reportSocket.close()
                                            })
                                        }
                                        reportSocket.connect()
                                    }
                                    reportSubmitted = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            enabled = reportCategory.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF237BEE),
                                disabledContainerColor = Color(0xFF91B8EF)
                            )
                        ) {
                            Text(
                                "Submit",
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
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserDangerActionMenu(
    expanded: Boolean,
    isBlocked: Boolean,
    onDismiss: () -> Unit,
    onBlockedChange: (Boolean) -> Unit,
    onReport: () -> Unit
) {
    if (!expanded) return

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                    .background(Color.Black)
            ) {
                androidx.compose.material3.Text(
                    "Report",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onReport()
                        }
                        .padding(vertical = 18.dp),
                    color = Color.White,
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )
                Divider(color = Color.DarkGray.copy(alpha = 0.5f), thickness = 0.5.dp)
                androidx.compose.material3.Text(
                    if (isBlocked) "Unblock" else "Block",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onBlockedChange(!isBlocked)
                            onDismiss()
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
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6)),
                shape = RoundedCornerShape(12.dp)
            ) {
                androidx.compose.material3.Text(
                    "Cancel",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
