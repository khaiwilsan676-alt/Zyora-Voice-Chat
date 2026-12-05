package com.hurry.voicechat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import io.socket.client.Socket
import io.socket.emitter.Emitter

private data class CupEntry(val id:String,val name:String,val image:String,val coins:Long,val rank:Int,val level:Int=1,val gender:String="",val giftCount:Long=0L)

private fun formatCupCoins(value: Long): String {
    val amount = value.coerceAtLeast(0L).toDouble()
    return when {
        amount >= 1_000_000_000.0 -> String.format(Locale.US, "%.1fB", amount / 1_000_000_000.0).removeSuffix(".0B")
        amount >= 1_000_000.0 -> String.format(Locale.US, "%.1fM", amount / 1_000_000.0).removeSuffix(".0M")
        amount >= 1_000.0 -> String.format(Locale.US, "%.1fK", amount / 1_000.0).removeSuffix(".0K")
        else -> value.coerceAtLeast(0L).toString()
    }
}

/** Room Cup API returns actual coin amounts; use the same K/M/B units as every leaderboard. */
private fun formatRoomCupTotal(value: Long): String = formatCupCoins(value)

/** Daily room cup total shown in the room's top cup pill. */
@Composable
fun RoomDailyCupTotal(roomId: String, roomSocket: Socket? = null) {
    var total by remember(roomId) { mutableStateOf(0L) }
    var totalDayKey by remember(roomId) {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date()))
    }
    var refresh by remember(roomId) { mutableIntStateOf(0) }
    LaunchedEffect(roomId) {
        while (true) {
            // Keep the polling interval longer than the 18s HTTP timeout.
            // A 5s keyed refresh canceled the in-flight request repeatedly,
            // preventing slow Room Cup responses from ever completing.
            kotlinx.coroutines.delay(25_000)
            refresh++
        }
    }
    DisposableEffect(roomSocket, roomId) {
        val listener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject
            if (payload?.optString("roomId") == roomId) refresh++
        }
        roomSocket?.on("room_cup_updated", listener)
        onDispose { roomSocket?.off("room_cup_updated", listener) }
    }
    LaunchedEffect(roomId, refresh) {
        val latest = withContext(Dispatchers.IO) {
            runCatching {
                val encodedRoom = java.net.URLEncoder.encode(roomId, "UTF-8")
                val connection = URL("${SocketIOConfig.BASE_URL}/api/rooms/$encodedRoom/contributions?period=daily&_=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
                connection.connectTimeout = 8_000
                connection.readTimeout = 10_000
                // This endpoint is live contribution data. Never let an HTTP cache
                // turn a stale/304 response into a zero-value replacement.
                connection.useCaches = false
                connection.setRequestProperty("Cache-Control", "no-cache, no-store")
                connection.setRequestProperty("Pragma", "no-cache")
                try {
                    val status = connection.responseCode
                    if (status == HttpURLConnection.HTTP_NOT_MODIFIED || status !in 200..299) null
                    else {
                        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        // Server total includes every sender, not just the Top 20 leaderboard.
                        json.optLong("totalRoomCoins", 0L).coerceAtLeast(0L)
                    }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
        // A failed/304 request is not a real zero. Also protect the displayed
        // running daily total from a temporarily stale/partial response (for
        // example, a response containing only the latest 305-coin gift).
        // Permit a lower value only after the IST daily reset.
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date())
        if (todayKey != totalDayKey) {
            totalDayKey = todayKey
            total = 0L
        }
        if (latest != null) total = latest
    }
    Text(
        // Room header uses compact K/M/B formatting for the complete daily sent-gift coin total.
        text = formatRoomCupTotal(total),
        maxLines = 1,
        softWrap = false,
        color = Color(0xFFFFD54F),
        fontSize = 11.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.1.sp
    )
}

@Composable
fun RoomCupSheet(roomId:String,userId:String,userName:String,userImage:String,onClose:()->Unit,initialOnline:Boolean=false,roomUsers:List<ActiveUserNative> = emptyList(),roomOwnerId:String="",roomAdminIds:List<String> = emptyList(),onOpenProfile:(ActiveUserNative)->Unit={},onCopyUserId:(String)->Unit={},roomSocket:Socket?=null) {
    val context = LocalContext.current
    var selectedOnline by remember(initialOnline) { mutableStateOf(initialOnline) }
    
    var period by remember { mutableStateOf("daily") }
    var entries by remember { mutableStateOf(emptyList<CupEntry>()) }
    var mine by remember { mutableStateOf<CupEntry?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableIntStateOf(0) }
    
    // Swipe state handle karne ke liye
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    
    // Poll sequentially slower than the 18s HTTP timeout. The keyed fetch
    // effect must not cancel its own in-flight request every five seconds.
    LaunchedEffect(roomId,period) { while (true) { kotlinx.coroutines.delay(25_000); refreshTick++ } }
    DisposableEffect(roomSocket, roomId) {
        val listener = Emitter.Listener { args ->
            val payload = args.firstOrNull() as? JSONObject
            if (payload?.optString("roomId") == roomId) refreshTick++
        }
        roomSocket?.on("room_cup_updated", listener)
        onDispose { roomSocket?.off("room_cup_updated", listener) }
    }
    
    LaunchedEffect(roomId,period,refreshTick) {
        val data=withContext(Dispatchers.IO) { runCatching {
            val r=java.net.URLEncoder.encode(roomId,"UTF-8")
            val u=java.net.URLEncoder.encode(userId,"UTF-8")
            val c=URL("${SocketIOConfig.BASE_URL}/api/rooms/$r/contributions?period=$period&userId=$u&_=${System.currentTimeMillis()}").openConnection() as HttpURLConnection
            c.connectTimeout=8000; c.readTimeout=10000
            c.useCaches = false
            c.setRequestProperty("Cache-Control", "no-cache, no-store")
            c.setRequestProperty("Pragma", "no-cache")
            try {
                if(c.responseCode !in 200..299) null else {
                    val j=JSONObject(c.inputStream.bufferedReader().use{it.readText()})
                    fun parse(o:JSONObject): CupEntry {
                        fun firstNonBlank(vararg keys: String): String =
                            keys.asSequence().map { o.optString(it, "").trim() }
                                .firstOrNull { it.isNotBlank() && it != "null" && !it.equals("undefined", true) }.orEmpty()
                        return CupEntry(
                            firstNonBlank("userId", "accountId", "uid", "id"),
                            firstNonBlank("name", "displayName", "userName").ifBlank { "User" },
                            firstNonBlank("image", "dp", "avatar", "avatarUrl", "photoURL", "photoUrl", "profileImage", "imageUrl"),
                            o.optLong("coins", o.optLong("amount", 0L)),
                            o.optInt("rank"),
                            o.optInt("level", o.optInt("userLevel", o.optInt("lv", 1))).coerceAtLeast(1),
                            firstNonBlank("gender", "sex"),
                            o.optLong("giftCount", o.optLong("count", o.optLong("quantity", 0L)))
                        )
                    }
                    val a=j.optJSONArray("leaderboard")
                    (0 until (a?.length()?:0)).mapNotNull{a?.optJSONObject(it)?.let(::parse)} to j.optJSONObject("currentUser")?.let(::parse)
                }
            } finally { c.disconnect() }
        }.getOrNull() }
        if (data != null) { entries=data.first; mine=data.second }
        loading=false
    }
    
    val clock=remember{SimpleDateFormat("HH:mm",Locale.getDefault()).apply{timeZone=TimeZone.getTimeZone("GMT+05:30")}}
    var now by remember{mutableStateOf(clock.format(Date()))}
    LaunchedEffect(Unit){while(true){now=clock.format(Date());kotlinx.coroutines.delay(30000)}}
    
    Box(Modifier.fillMaxSize().background(Color.Black.copy(.38f)).clickable{onClose()},contentAlignment=Alignment.BottomCenter) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(.62f)
                .clip(RoundedCornerShape(topStart=15.dp,topEnd=15.dp))
                .background(Color(0xFF050505))
                .clickable(enabled=false){}
                // Swipe gesture yaha lagaya hai
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (swipeOffset < -40) { // Right to Left Drag
                                if (!selectedOnline) {
                                    if (period == "daily") {
                                        period = "weekly"
                                    } else if (period == "weekly") {
                                        selectedOnline = true
                                    }
                                }
                            } else if (swipeOffset > 40) { // Left to Right Drag (Wapas aane ke liye)
                                if (selectedOnline) {
                                    selectedOnline = false
                                    period = "weekly"
                                } else if (period == "weekly") {
                                    period = "daily"
                                }
                            }
                            swipeOffset = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            swipeOffset += dragAmount
                        }
                    )
                },
            horizontalAlignment=Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(34.dp),verticalAlignment=Alignment.CenterVertically) {
                CupTab("Contribution", !selectedOnline) { selectedOnline = false }
                CupTab("Online Users", selectedOnline) { selectedOnline = true }
            }
            Spacer(Modifier.height(16.dp))
            
            if (selectedOnline) {
                val visibleUsers = remember(roomUsers,roomOwnerId) { roomUsers.filter { it.accountId.isNotBlank() }.distinctBy { it.accountId }.sortedWith(compareBy<ActiveUserNative> { if(it.accountId==roomOwnerId) 0 else 1 }.thenBy { it.name.lowercase() }) }
                var resolvedUsers by remember(roomId) { mutableStateOf(emptyList<ActiveUserNative>()) }
                LaunchedEffect(roomId, visibleUsers) {
                    val resolved = withContext(Dispatchers.IO) {
                        val limiter = kotlinx.coroutines.sync.Semaphore(4)
                        kotlinx.coroutines.coroutineScope {
                            visibleUsers.map { user ->
                                async {
                                    limiter.withPermit {
                                        fun valid(value: String): String = value.trim().takeIf {
                                            it.isNotBlank() && it != "null" && !it.equals("undefined", true) &&
                                                !it.equals("default-avatar.png", true) && !it.endsWith("/default-avatar.png", true)
                                        }.orEmpty()
                                        val remote = runCatching {
                                            ProfilePersistence.load(
                                                TargetUser(id = user.accountId, uid = user.accountId, accountId = user.accountId)
                                            )
                                        }.getOrNull()
                                        val nested = remote?.optJSONObject("profile")
                                            ?: remote?.optJSONObject("userData")
                                            ?: remote?.optJSONObject("user")
                                        val name = sequenceOf(
                                            remote?.optString("name", "").orEmpty(),
                                            remote?.optString("displayName", "").orEmpty(),
                                            remote?.optString("userName", "").orEmpty(),
                                            nested?.optString("name", "").orEmpty(),
                                            nested?.optString("displayName", "").orEmpty(),
                                            nested?.optString("userName", "").orEmpty(),
                                            user.name
                                        ).map(::valid).firstOrNull { it.isNotBlank() } ?: "User"
                                        val image = sequenceOf(
                                            remote?.optString("image", "").orEmpty(),
                                            remote?.optString("dp", "").orEmpty(),
                                            remote?.optString("avatar", "").orEmpty(),
                                            remote?.optString("avatarUrl", "").orEmpty(),
                                            remote?.optString("photoURL", "").orEmpty(),
                                            remote?.optString("photoUrl", "").orEmpty(),
                                            nested?.optString("image", "").orEmpty(),
                                            nested?.optString("dp", "").orEmpty(),
                                            nested?.optString("avatar", "").orEmpty(),
                                            nested?.optString("avatarUrl", "").orEmpty(),
                                            nested?.optString("photoURL", "").orEmpty(),
                                            user.image
                                        ).map(::valid).firstOrNull { it.isNotBlank() }.orEmpty()
                                        val gender = sequenceOf(
                                            remote?.optString("gender", "").orEmpty(),
                                            remote?.optString("sex", "").orEmpty(),
                                            nested?.optString("gender", "").orEmpty(),
                                            nested?.optString("sex", "").orEmpty(),
                                            user.gender
                                        ).map(::valid).firstOrNull { it.isNotBlank() }.orEmpty()
                                        val level = sequenceOf(
                                            remote?.optInt("level", 0) ?: 0,
                                            remote?.optInt("userLevel", 0) ?: 0,
                                            remote?.optInt("lv", 0) ?: 0,
                                            nested?.optInt("level", 0) ?: 0,
                                            user.level
                                        ).firstOrNull { it > 0 } ?: 1
                                        user.copy(name = name, image = image, gender = gender, level = level)
                                    }
                                }
                            }.map { it.await() }
                        }
                    }
                    resolvedUsers = resolved
                }
                val displayUsers = resolvedUsers.takeIf { it.isNotEmpty() } ?: visibleUsers
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(displayUsers,key={_,u->u.accountId}) { _,u ->
                        Row(Modifier.fillMaxWidth().clickable { onOpenProfile(u) }.padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
                            AsyncImage(model=u.image.ifBlank{"https://zyora-server-emo9.onrender.com/default-avatar.png"},contentDescription=u.name,modifier=Modifier.size(38.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(start=9.dp)) {
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                                    Text(u.name.ifBlank{"User"},color=Color.White,fontSize=13.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    if(u.accountId==roomOwnerId) AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261027_235537.png",contentDescription="Owner",modifier=Modifier.width(36.dp).height(16.dp),contentScale=ContentScale.Fit)
                                    else if(u.accountId in roomAdminIds) AsyncImage(model=ROOM_ADMIN_TAG,contentDescription="Room Admin",modifier=Modifier.width(36.dp).height(16.dp),contentScale=ContentScale.Fit)
                                }
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    val gender = u.gender
                                    if(gender.isNotBlank()) {
                                        val isFemale = gender.equals("female", true) || gender.equals("f", true) || gender == "♀"
                                        Box(Modifier.size(18.dp).clip(CircleShape).background(if(isFemale) Color(0xFFEC4899) else Color(0xFF3B82F6)),contentAlignment=Alignment.Center) {
                                            CustomGenderIcon(isFemale=isFemale,modifier=Modifier.size(8.dp))
                                        }
                                    }
                                    Box(Modifier.height(16.dp).width(36.dp),contentAlignment=Alignment.CenterEnd) {
                                        AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/" + zyoraLevelBadgeAsset(u.level),contentDescription="Level",modifier=Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                                        // 1dp Left (x=4.dp se x=3.dp)
                                        Text("Lv." + u.level,color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.offset(x=3.dp,y=(-3).dp).padding(end=5.dp))
                                    }
                                }
                            }
                        }
                    }
                    if(visibleUsers.isEmpty()) item { Text("No active users",Modifier.fillMaxWidth().padding(18.dp),color=Color.White.copy(alpha=.65f),fontSize=12.sp,textAlign=TextAlign.Center) }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically) {
                    Row(Modifier.width(150.dp).height(34.dp).clip(CircleShape).background(Color(0xFF242424)).padding(3.dp)) {
                        CupPeriod("Daily", period == "daily", Modifier.weight(1f)) { period = "daily" }
                        CupPeriod("Weekly", period == "weekly", Modifier.weight(1f)) { period = "weekly" }
                    }
                    Spacer(Modifier.weight(1f))
                    Text("$now (GMT+5:30)",color=Color.LightGray,fontSize=10.sp)
                }
                Spacer(Modifier.height(12.dp))
                
                if(loading) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Text("Loading...",color=Color.Gray,fontSize=12.sp)}
                else if(entries.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally) {
                        AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_0000000047308211a02722299d1fda2e.png",contentDescription="No data",modifier=Modifier.size(75.dp),contentScale=ContentScale.Fit)
                        Spacer(Modifier.height(8.dp))
                        Text("No data.",color=Color.Gray,fontSize=12.sp)
                    }
                } else LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(horizontal=14.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(13.dp)) {
                    itemsIndexed(entries.take(20),key={_,e->e.id}){index,e->
                        Row(Modifier.fillMaxWidth().height(46.dp),verticalAlignment=Alignment.CenterVertically) {
                            when(index){
                                0->AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261117_190736.jpg",contentDescription="Rank 1",modifier=Modifier.size(25.dp),contentScale=ContentScale.Fit)
                                1->AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261117_190720.jpg",contentDescription="Rank 2",modifier=Modifier.size(25.dp),contentScale=ContentScale.Fit)
                                2->AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261117_190658.jpg",contentDescription="Rank 3",modifier=Modifier.size(25.dp),contentScale=ContentScale.Fit)
                                else->Text("${index+1}",Modifier.width(25.dp),color=Color.White,fontSize=14.sp,textAlign=TextAlign.Center)
                            }
                            AsyncImage(model=e.image.ifBlank{"https://zyora-server-emo9.onrender.com/default-avatar.png"},contentDescription=e.name,modifier=Modifier.padding(start=9.dp).size(38.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                            Column(Modifier.weight(1f).padding(start=9.dp),verticalArrangement=Arrangement.Center) {
                                Text(e.name,color=Color.White,fontSize=12.sp,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                    val gender = e.gender.trim()
                                    if (gender.isNotBlank()) {
                                        val isFemale = gender.equals("female", true) || gender.equals("f", true) || gender == "♀"
                                        Box(Modifier.size(18.dp).clip(CircleShape).background(if(isFemale) Color(0xFFEC4899) else Color(0xFF3B82F6)),contentAlignment=Alignment.Center) {
                                            CustomGenderIcon(isFemale=isFemale,modifier=Modifier.size(8.dp))
                                        }
                                    }
                                    AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/" + zyoraLevelBadgeAsset(e.level),contentDescription="Level",modifier=Modifier.width(36.dp).height(16.dp),contentScale=ContentScale.FillBounds)
                                    Text("Lv." + e.level,color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.offset(x=(-22).dp))
                                    Text("${e.giftCount} gifts",color=Color.LightGray,fontSize=9.sp,maxLines=1,softWrap=false)
                                }
                            }
                            Text(formatRoomCupTotal(e.coins),color=Color.White,fontSize=12.sp,fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false,overflow=TextOverflow.Clip,textAlign=TextAlign.End,modifier=Modifier.width(42.dp))
                            AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_00000000e56882119c217d508b6733dc.png",contentDescription="Coins",modifier=Modifier.padding(start=4.dp).size(17.dp),contentScale=ContentScale.Fit)
                        }
                    }
                }
                
                // Ye dekh 50% (0.50f) Blue karke uske baad Black mix kar diya
                Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(0.0f to Color(0xFF1E88E5), 0.50f to Color.Black, 1.0f to Color.Black)).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    
                    // BOTTOM RANK LOGIC - Image for 1, 2, 3
                    val myRank = mine?.rank ?: 0
                    if (myRank in 1..3) {
                        when (myRank) {
                            1 -> AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261117_190736.jpg",contentDescription="Rank 1",modifier=Modifier.width(28.dp).padding(end=3.dp).height(25.dp),contentScale=ContentScale.Fit)
                            2 -> AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261117_190720.jpg",contentDescription="Rank 2",modifier=Modifier.width(28.dp).padding(end=3.dp).height(25.dp),contentScale=ContentScale.Fit)
                            3 -> AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261117_190658.jpg",contentDescription="Rank 3",modifier=Modifier.width(28.dp).padding(end=3.dp).height(25.dp),contentScale=ContentScale.Fit)
                        }
                    } else {
                        Text(if(myRank>0) "$myRank" else "-",color=Color.White,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.width(28.dp).padding(end=12.dp))
                    }
                    
                    AsyncImage(model=userImage.ifBlank{"https://zyora-server-emo9.onrender.com/default-avatar.png"},contentDescription=userName,modifier=Modifier.size(42.dp).clip(CircleShape),contentScale=ContentScale.Crop)
                    
                    Column(Modifier.weight(1f).padding(start=10.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                        Text(userName.ifBlank{"User"},color=Color.White,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/" + zyoraLevelBadgeAsset(mine?.level ?: 1),contentDescription="Level",modifier=Modifier.width(36.dp).height(16.dp),contentScale=ContentScale.FillBounds)
                            // 1dp Right (x=-23.dp se x=-22.dp)
                            Text("Lv." + (mine?.level ?: 1),color=Color.White,fontSize=8.sp,fontWeight=FontWeight.Bold,modifier=Modifier.offset(x=(-22).dp))
                        }
                    }
                    
                    Text(formatRoomCupTotal(mine?.coins ?: 0L),color=Color.White,fontSize=14.sp,fontWeight=FontWeight.Bold,maxLines=1,softWrap=false,overflow=TextOverflow.Clip,modifier=Modifier.widthIn(min=24.dp))
                    AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_00000000e56882119c217d508b6733dc.png",contentDescription="Coins",modifier=Modifier.padding(start=6.dp).size(18.dp),contentScale=ContentScale.Fit)
                }
            }
        }
    }
}

@Composable private fun CupTab(label:String,selected:Boolean,onClick:()->Unit){
    Column(Modifier.clickable{onClick()},horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(label,color=if(selected)Color.White else Color.Gray,fontSize=14.sp,fontWeight=if(selected)FontWeight.SemiBold else FontWeight.Normal)
        Box(Modifier.width(30.dp).height(3.dp).clip(CircleShape).background(if(selected)Color.White else Color.Transparent))
    }
}

@Composable private fun CupPeriod(label:String,selected:Boolean,modifier:Modifier,onClick:()->Unit){
    Box(modifier.fillMaxHeight().clip(CircleShape).background(if(selected)Color.White else Color.Transparent).clickable{onClick()},contentAlignment=Alignment.Center) {
        Text(label,color=if(selected)Color.Black else Color.Gray,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
    }
}
