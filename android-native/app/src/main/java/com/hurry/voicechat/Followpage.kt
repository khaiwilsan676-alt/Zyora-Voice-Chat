package com.hurry.voicechat

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter

private const val VISITOR_API = "https://zyora-server-emo9.onrender.com"
private const val VISITOR_TTL_MS = 7L * 24L * 60L * 60L * 1000L
private fun visitorValue(v: JSONObject, vararg keys: String): String = keys.asSequence()
    .map { v.optString(it, "").trim() }
    .firstOrNull { it.isNotBlank() && !it.equals("null", true) && !it.equals("undefined", true) }
    .orEmpty()
private data class VisitorData(val id:String,val name:String,val gender:String,val avatar:String,val lastViewedAt:Long,val viewCount:Int,val uid:String="",val accountId:String="",val country:String="",val countryCode:String="")

private fun processVisitorRows(rows: JSONArray): List<VisitorData> {
    val rawList = (0 until rows.length()).mapNotNull { i -> 
        rows.optJSONObject(i)?.let { v ->
            VisitorData(
                visitorValue(v, "id", "accountId", "accountNumber", "uid", "userId"),
                visitorValue(v, "name", "displayName", "userName").ifBlank { "User" },
                visitorValue(v, "gender", "sex"),
                visitorValue(v, "avatar", "image", "dp", "photo", "photoURL", "photoUrl", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture", "profilePic", "profilePicture", "avatar_url"),
                v.optLong("lastViewedAt", v.optLong("visitedAt", v.optLong("createdAt"))),
                v.optInt("viewCount",1).coerceAtLeast(1),
                v.optString("uid"), v.optString("accountId"),
                v.optString("country",v.optString("countryName")),
                v.optString("countryCode",v.optString("country_code"))
            )
        }
    }
    val cutoff = System.currentTimeMillis() - VISITOR_TTL_MS
    return rawList.filter { it.id.isNotBlank() && it.lastViewedAt >= cutoff }
        .groupBy { it.id }.map { (_, list) ->
            val latest = list.maxByOrNull { it.lastViewedAt } ?: list.first()
            val totalViews = list.sumOf { it.viewCount }
            latest.copy(viewCount = totalViews)
        }.sortedByDescending { it.lastViewedAt }.take(20)
}

private suspend fun loadProfileVisitors(context:Context,userId:String,type:String):List<VisitorData> = withContext(Dispatchers.IO) {
    if(userId.isBlank()) return@withContext emptyList()
    fun cachedVisitors(): List<VisitorData> {
        val cached = runCatching { NativeIndexDatabase(context).loadProfile("visitor_history:" + userId + ":" + type) }.getOrNull()
        return processVisitorRows(cached?.optJSONArray("visitors") ?: JSONArray())
    }
    val cached = cachedVisitors()
    runCatching {
        val url = URL(VISITOR_API + "/api/profile-visitors?userId=" +
            java.net.URLEncoder.encode(userId, "UTF-8") + "&type=" + type)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000; readTimeout = 9000; requestMethod = "GET"
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("Visitor history HTTP $code")
            val root = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val rows = root.optJSONArray("visitors") ?: JSONArray()
            NativeIndexDatabase(context).saveProfile("visitor_history:" + userId + ":" + type,
                JSONObject().put("visitors", rows).put("updatedAt", System.currentTimeMillis()))
            processVisitorRows(rows)
        } finally { connection.disconnect() }
    }.getOrElse { cached }
}

private fun visitorDate(t:Long)=if(t<=0L) "—" else SimpleDateFormat("dd/MM hh:mm a",Locale.getDefault()).format(Date(t))

val topBlueGradient = Brush.verticalGradient(
    0.0f to Color(0xFF0066FF),
    0.20f to Color(0xFFE5E7EB),
    1.0f to Color(0xFFE5E7EB)
)

private fun SocialFollowUser.toRoomUser(): RoomUser {
    val identity = accountId.ifBlank { uid.ifBlank { id } }
    return RoomUser(id = id.ifBlank { identity }, uid = uid.ifBlank { identity },
        accountId = identity, name = name, image = image, gender = gender, country = country)
}

private fun socialCountryFlagUrl(country: String, fallback: String): String {
    val raw = country.trim().ifBlank { fallback.trim() }
    if (raw.isBlank()) return ""
    val code = if (raw.length == 2 && raw.all { it.isLetter() }) raw.lowercase(Locale.ROOT)
    else Locale.getISOCountries().firstOrNull { c ->
        Locale("", c).getDisplayCountry(Locale.ENGLISH).equals(raw, true)
    }?.lowercase(Locale.ROOT).orEmpty()
    return code.takeIf { it.length == 2 }?.let { "https://flagcdn.com/w40/$it.png" }.orEmpty()
}

@Composable 
fun FollowPage(type:String, onBack:()->Unit, onOpenProfile:(RoomUser)->Unit = {}, onOpenChat:(String,String,String)->Unit = { _, _, _ -> }) {
    if(type.equals("Visitors",true)) {
        VisitorsPage(onBack, onOpenProfile, onOpenChat)
    } else {
        // Keep each destination isolated so switching between Fans/Friends/Following
        // cannot reuse another tab's remembered rows or render it as the default.
        key(type) { OtherSocialPages(type = type, onBack = onBack, onOpenProfile = onOpenProfile) }
    }
}

// -------------------------------------------------------------
// FANS, FRIENDS, FOLLOWING UI
// -------------------------------------------------------------
@Composable
fun OtherSocialPages(type: String, onBack: () -> Unit, onOpenProfile:(RoomUser)->Unit = {}) {
    val socialPage = type in setOf("Friends", "Fans", "Following")
    
    Column(
        Modifier
            .fillMaxSize()
            .background(topBlueGradient)
            .statusBarsPadding()
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Back",
                tint = Color(0xFF222222),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .clickable { onBack() }
            )
            
            Text(
                text = type, 
                fontSize = 20.sp, 
                fontWeight = FontWeight.Normal, 
                color = Color(0xFF111827),
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (socialPage) {
            val context = LocalContext.current
            val prefs = remember(context) { context.getSharedPreferences("hurry_auth", Context.MODE_PRIVATE) }
            val myId = prefs.getString("accountId", "").orEmpty().ifBlank { prefs.getString("uid", "").orEmpty() }
            var rows by remember(type, myId) {
                mutableStateOf(SocialFollowApi.cachedList(context, myId, type.lowercase()))
            }
            LaunchedEffect(type, myId) {
                // Render the last saved list immediately; refresh silently in the background.
                rows = SocialFollowApi.cachedList(context, myId, type.lowercase())
                rows = SocialFollowApi.list(context, myId, type.lowercase())
            }
            when {
                rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center) {
                    Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.padding(bottom=48.dp)) {
                        AsyncImage(model="https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_0000000047308211a02722299d1fda2e.png",contentDescription="No data",modifier=Modifier.size(50.dp),contentScale=ContentScale.Fit)
                        Spacer(Modifier.height(8.dp)); Text("No data",fontSize=14.sp,color=Color(0xFF9CA3AF))
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=16.dp,vertical=12.dp)) {
                    items(rows,key={it.id}) { person ->
                        Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                            AsyncImage(model=person.image.takeIf{it.isNotBlank()},contentDescription=person.name,modifier=Modifier.size(52.dp).clip(CircleShape).background(Color.LightGray).clickable { onOpenProfile(person.toRoomUser()) },contentScale=ContentScale.Crop)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text(person.name, color=Color(0xFF111827),fontSize=15.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                                    if(person.gender.isNotBlank()) {
                                        Spacer(Modifier.width(5.dp))
                                        val male=person.gender.equals("male",true)||person.gender.equals("m",true)||person.gender=="♂"
                                        Box(Modifier.size(20.dp).clip(CircleShape).background(if(male)Color(0xFF3B82F6) else Color(0xFFFF5874)),contentAlignment=Alignment.Center) {
                                            CustomGenderIcon(isFemale = !male, modifier = Modifier.size(10.dp))
                                        }
                                    }
                                }
                                if(person.country.isNotBlank() || person.countryFlag.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                                        val countryName = person.country.ifBlank { person.countryFlag.takeUnless { it.startsWith("http", true) }.orEmpty() }
                                        if (countryName.isNotBlank()) {
                                            CountryFlagImage(countryName, Modifier.size(18.dp, 12.dp))
                                            Spacer(Modifier.width(5.dp))
                                            Text(countryName, color=Color(0xFF6B7280), fontSize=12.sp, maxLines=1)
                                        } else if (person.countryFlag.startsWith("http", true)) {
                                            AsyncImage(model=person.countryFlag, contentDescription="Country flag", modifier=Modifier.size(18.dp,12.dp), contentScale=ContentScale.Crop)
                                        }
                                    }
                                }

                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FriendsCanvas(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val ink = Color(0xFFB0B5BD)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx())
        drawCircle(ink, radius = size.minDimension * 0.12f, center = androidx.compose.ui.geometry.Offset(size.width * 0.35f, size.height * 0.35f), style = stroke)
        drawArc(ink, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height * 0.55f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.4f, size.height * 0.4f), style = stroke)
        drawCircle(ink, radius = size.minDimension * 0.12f, center = androidx.compose.ui.geometry.Offset(size.width * 0.65f, size.height * 0.35f), style = stroke)
        drawArc(ink, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.45f, size.height * 0.55f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.4f, size.height * 0.4f), style = stroke)
    }
}

@Composable
fun FansCanvas(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val ink = Color(0xFFB0B5BD)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx())
        drawCircle(ink, radius = size.minDimension * 0.13f, center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.31f), style = stroke)
        drawArc(ink, startAngle = 200f, sweepAngle = 140f, useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.17f, size.height * 0.36f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.66f, size.height * 0.53f), style = stroke)
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * 0.75f, size.height * 0.20f)
            lineTo(size.width * 0.80f, size.height * 0.10f)
            lineTo(size.width * 0.85f, size.height * 0.20f)
            lineTo(size.width * 0.95f, size.height * 0.25f)
            lineTo(size.width * 0.85f, size.height * 0.30f)
            lineTo(size.width * 0.80f, size.height * 0.40f)
            lineTo(size.width * 0.75f, size.height * 0.30f)
            lineTo(size.width * 0.65f, size.height * 0.25f)
            close()
        }
        drawPath(path, ink, style = stroke)
    }
}

@Composable
fun FollowingCanvas(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val ink = Color(0xFFB0B5BD)
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx())
        drawCircle(ink, radius = size.minDimension * 0.13f, center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.31f), style = stroke)
        drawArc(ink, startAngle = 200f, sweepAngle = 140f, useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.17f, size.height * 0.36f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.66f, size.height * 0.53f), style = stroke)
        drawLine(ink, start = androidx.compose.ui.geometry.Offset(size.width * 0.75f, size.height * 0.25f), end = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.25f), strokeWidth = 2.4.dp.toPx())
        drawLine(ink, start = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.15f), end = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.35f), strokeWidth = 2.4.dp.toPx())
    }
}

// -------------------------------------------------------------
// VISITORS UI (API LOGIC)
// -------------------------------------------------------------
@Composable 
fun VisitorsPage(onBack:()->Unit, onOpenProfile:(RoomUser)->Unit = {}, onOpenChat:(String,String,String)->Unit = { _, _, _ -> }) {
    val context=LocalContext.current
    val prefs=remember(context){context.getSharedPreferences("hurry_auth",Context.MODE_PRIVATE)}
    val myId=remember(prefs){prefs.getString("accountId","").orEmpty().ifBlank{prefs.getString("uid","").orEmpty()}.ifBlank{prefs.getString("id","").orEmpty()}}
    
    var tab by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<VisitorData>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope=rememberCoroutineScope()
    
    val baseUrl = "https://raw.githubusercontent.com/khaiwilsan676-alt/Hurry-Voice-Chat/main/"

    LaunchedEffect(myId,tab) {
        val type=if(tab==0) "received" else "sent"
        val cached=NativeIndexDatabase(context).loadProfile("visitor_history:"+myId+":"+type)
        val cachedRows=cached?.optJSONArray("visitors")
        if(cachedRows!=null) {
            rows = processVisitorRows(cachedRows) 
        }
        loading=rows.isEmpty()
        rows=loadProfileVisitors(context,myId,type)
        loading=false
    }
    
    DisposableEffect(myId,tab) {
        if(myId.isBlank()) return@DisposableEffect onDispose { }
        val live=IO.socket(SocketIOConfig.BASE_URL,IO.Options().apply { transports=arrayOf("websocket"); reconnection=true })
        val listener=Emitter.Listener { args ->
            val event = args.firstOrNull() as? JSONObject
            val visitor = event?.optJSONObject("visitor")
            val profileAliases = event?.optJSONArray("profileAliases")
            val ownIdentityAliases = setOf(myId, prefs.getString("uid", "").orEmpty(), prefs.getString("id", "").orEmpty()).filter { it.isNotBlank() }.toSet()
            val matchesCurrentProfile = event != null && (
                ownIdentityAliases.contains(event.optString("profileId")) ||
                (0 until (profileAliases?.length() ?: 0)).any { index ->
                    ownIdentityAliases.contains(profileAliases?.optString(index).orEmpty())
                }
            )
            if (tab == 0 && visitor != null && matchesCurrentProfile) scope.launch {
                withContext(Dispatchers.IO) {
                    val key = "visitor_history:" + myId + ":received"
                    val db = NativeIndexDatabase(context)
                    val root = db.loadProfile(key) ?: JSONObject().put("visitors", JSONArray())
                    val list = root.optJSONArray("visitors") ?: JSONArray()
                    val visitorId = visitorValue(visitor, "id", "accountId", "accountNumber", "uid", "userId")
                    val now = event.optLong("lastViewedAt", System.currentTimeMillis())
                    val visitorAvatar = visitorValue(visitor, "avatar", "image", "dp", "photo", "photoURL", "photoUrl", "avatarUrl", "profileImage", "profileImageUrl", "profile_image", "imageUrl", "picture", "profilePic", "profilePicture", "avatar_url")
                    val next = JSONArray()
                    var matched = false
                    for (i in 0 until list.length()) {
                        val old = list.optJSONObject(i) ?: continue
                        if (old.optString("id") == visitorId) {
                            next.put(JSONObject(old.toString()).put("name", visitor.optString("name", old.optString("name", "User")))
                                .put("avatar", visitorAvatar.ifBlank { old.optString("avatar") })
                                .put("gender", visitor.optString("gender", old.optString("gender")))
                                .put("uid", visitor.optString("uid", old.optString("uid")))
                                .put("accountId", visitor.optString("accountId", old.optString("accountId")))
                                .put("country", visitor.optString("country", old.optString("country")))
                                .put("countryCode", visitor.optString("countryCode", old.optString("countryCode")))
                                .put("lastViewedAt", now).put("viewCount", old.optInt("viewCount", 1).coerceAtLeast(1) + 1))
                            matched = true
                        } else if (next.length() < 19) next.put(old)
                    }
                    if (!matched) next.put(0, JSONObject().put("id", visitorId).put("name", visitor.optString("name", "User"))
                        .put("avatar", visitorAvatar).put("gender", visitorValue(visitor, "gender", "sex"))
                        .put("uid", visitor.optString("uid"))
                        .put("accountId", visitor.optString("accountId"))
                        .put("country", visitor.optString("country"))
                        .put("countryCode", visitor.optString("countryCode"))
                        .put("lastViewedAt", now).put("viewCount", 1))
                    db.saveProfile(key, JSONObject().put("visitors", next))
                    rows = processVisitorRows(next)
                }
            }
        }
        live.on("profile_visitor_updated",listener)
        live.on(Socket.EVENT_CONNECT) { live.emit("register",JSONObject().put("userId",prefs.getString("uid", "").orEmpty().ifBlank { myId }).put("accountId",myId).put("deviceName", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")) }
        live.connect()
        onDispose { live.off("profile_visitor_updated",listener); live.disconnect(); live.close() }
    }
    
    Column(
        Modifier
            .fillMaxSize()
            .background(topBlueGradient)
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Back",
                tint = Color(0xFF222222),
                modifier = Modifier.clickable { onBack() }
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = "Visitors",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF111827),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.width(40.dp))
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            VisitorTab("My Visitors", tab == 0) { tab = 0 }
            VisitorTab("Who I have visited", tab == 1) { tab = 1 }
        }
        HorizontalDivider(color = Color(0xFFD1D5DB), thickness = 1.dp)

        val bannerImage = if (tab == 0) {
            "${baseUrl}public/IMG_20261106_122418.png"
        } else {
            "${baseUrl}public/IMG_20261106_122332.png"
        }
        
        AsyncImage(
            model = bannerImage,
            contentDescription = "Banner",
            contentScale = ContentScale.FillWidth, 
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp) 
                .wrapContentHeight()
        )

        when {
            loading -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color(0xFF0066FF)) }
            rows.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Text("No visitors yet", color = Color(0xFF9CA3AF), fontSize = 14.sp) }
            
            // Yahan LazyColumn me offset dekar isko ~4% upar shift kar diya
            else -> LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .offset(y = (-24).dp), // Ye list ko upar khiskata hai bina background bigade
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 10.dp)
            ) {
                items(rows) { visitor ->
                    VisitorItemRow(v = visitor, isMyVisitorsTab = tab == 0, baseUrl = baseUrl, onOpenProfile = onOpenProfile, onOpenChat = onOpenChat)
                }
            }
        }
    }
}

@Composable 
private fun VisitorTab(title:String, selected:Boolean, onClick:()->Unit) {
    Column(
        Modifier
            // Yahan indication null karke tap ka grey (ripple) effect hata diya gaya hai
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null, 
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = if (selected) Color(0xFF111827) else Color(0xFF9CA3AF),
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .width(40.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                .background(if (selected) Color(0xFF222222) else Color.Transparent)
        )
    }
}

@Composable 
private fun VisitorItemRow(v:VisitorData, isMyVisitorsTab:Boolean, baseUrl:String, onOpenProfile:(RoomUser)->Unit, onOpenChat:(String,String,String)->Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = v.avatar.takeIf { it.isNotBlank() } ?: "https://zyora-server-emo9.onrender.com/default-avatar.png",
            contentDescription = "Avatar",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.LightGray)
                .then(if (!isMyVisitorsTab) Modifier.clickable {
                    val profileId = v.accountId.ifBlank { v.uid.ifBlank { v.id } }
                    onOpenProfile(RoomUser(id=v.id, uid=v.uid.ifBlank { profileId }, accountId=profileId, name=v.name, image=v.avatar, gender=v.gender, country=v.country, countryCode=v.countryCode))
                } else Modifier)
        )
        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            val blurModifier = if (isMyVisitorsTab) Modifier.blur(8.dp) else Modifier

            Row(verticalAlignment = Alignment.CenterVertically, modifier = blurModifier) {
                Text(
                    text = v.name,
                    color = Color.Black,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false) 
                )
                
                if(v.gender.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    val male = v.gender.equals("male", true) || v.gender.equals("m", true)
                    
                    Box(
                        contentAlignment = Alignment.Center, 
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (male) Color(0xFF3B82F6) else Color(0xFFEC4899))
                    ) {
                        Text(
                            text = if (male) "♂" else "♀",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                                    includeFontPadding = false
                                )
                            )
                        )
                    }
                }
            }
            
            Spacer(Modifier.height(4.dp))
            
            Text(
                text = "${visitorDate(v.lastViewedAt)}  |  View ${v.viewCount} times",
                color = Color(0xFF9CA3AF),
                fontSize = 12.sp
            )
        }

        if (!isMyVisitorsTab) {
            AsyncImage(
                model = "${baseUrl}public/IMG_20261105_125330.png",
                contentDescription = "Chat",
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onOpenChat(v.accountId.ifBlank { v.uid.ifBlank { v.id } }, v.name, v.avatar) }
            )
        }
    }
}
