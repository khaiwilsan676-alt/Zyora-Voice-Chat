package com.hurry.voicechat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// GitHub Raw URLs for your images
private const val ROOM_SUPPORT_HEADER = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/IMG_20261018_165235.png"
private const val ROOM_SUPPORT_BACK_ICON = "https://raw.githubusercontent.com/khaiwilsan676-alt/Khai-dev/main/public/file_000000006ad88211b52616418e319e94.png"

@Composable
fun RoomSupport(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    
    // Light blue color
    val bgColor = Color(0xFF0F265C) 

    // Popup State
    var popupMessage by remember { mutableStateOf<String?>(null) }

    // Auto-hide popup timer
    LaunchedEffect(popupMessage) {
        if (popupMessage != null) {
            delay(if (popupMessage?.startsWith("You have Already Register a Room Support From ID(") == true) 3500L else 2000L)
            popupMessage = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        
        // Pura Content aur top bar scrollable banaya gaya hai
        RoomSupportContent(
            bgColor = bgColor,
            onShowPopup = { msg -> popupMessage = msg },
            onBack = onBack
        )

        // Room Support duplicate-registration alert card (black at 70% opacity).
        AnimatedVisibility(
            visible = popupMessage != null,
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.70f)
                    .background(Color.Black.copy(alpha = 0.70f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Text(
                    text = popupMessage ?: "",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}


private data class RoomSupportSnapshot(val roomId:String="",val roomName:String="My Room",val visitors:Int=0,val roomCoins:Long=0,val lastVisitors:Int=0,val lastRoomCoins:Long=0,val level:Int=0,val reward:Long=0,val lastLevel:Int=0,val lastReward:Long=0,val requiredPartners:Int=1,val partners:List<PartnerData> = emptyList())
private suspend fun roomSupportAwaitSignedInUser(): FirebaseUser {
 val auth=FirebaseAuth.getInstance()
 auth.currentUser?.let{return it}
 return withTimeout(15_000L){
  suspendCancellableCoroutine{continuation->
   lateinit var listener:FirebaseAuth.AuthStateListener
   listener=FirebaseAuth.AuthStateListener{firebaseAuth->
    val restored=firebaseAuth.currentUser
    if(restored!=null&&continuation.isActive){
     firebaseAuth.removeAuthStateListener(listener)
     continuation.resume(restored)
    }
   }
   auth.addAuthStateListener(listener)
   continuation.invokeOnCancellation{auth.removeAuthStateListener(listener)}
   auth.currentUser?.let{restored->
    if(continuation.isActive){
     auth.removeAuthStateListener(listener)
     continuation.resume(restored)
    }
   }
  }
 }
}
private suspend fun roomSupportToken():String {
 val user=roomSupportAwaitSignedInUser()
 return Tasks.await(user.getIdToken(false),30,TimeUnit.SECONDS).token
  ?.takeIf{it.isNotBlank()}?:throw IllegalStateException("Authentication token unavailable")
}
private suspend fun roomSupportRequest(method:String,token:String,body:JSONObject?=null):JSONObject=withContext(Dispatchers.IO){
 val endpoint=if(method=="GET")"me" else "partner"
 val c=(URL("https://zyora-server-emo9.onrender.com/api/room-support/"+endpoint).openConnection() as HttpURLConnection).apply{requestMethod=method;connectTimeout=60000;readTimeout=75000;useCaches=false;setRequestProperty("Authorization","Bearer "+token);setRequestProperty("Accept","application/json");setRequestProperty("Cache-Control","no-cache, no-store");setRequestProperty("Pragma","no-cache");if(body!=null){doOutput=true;setRequestProperty("Content-Type","application/json; charset=utf-8")}}
 try{if(body!=null)c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))};val code=c.responseCode;val raw=(if(code in 200..299)c.inputStream else c.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty();val j=if(raw.isBlank())JSONObject()else JSONObject(raw);if(code !in 200..299||!j.optBoolean("success",false))throw IllegalStateException(j.optString("error").ifBlank{"Room Support request failed ("+code+")"});j}finally{c.disconnect()}
}


private fun roomSupportAvatarUrl(raw: String): String {
    val value = raw.trim()
    return when {
        value.isBlank() || value == "null" || value == "undefined" -> "https://zyora-server-emo9.onrender.com/default-avatar.png"
        value.startsWith("http://", true) || value.startsWith("https://", true) -> value
        value.startsWith("/") -> "https://zyora-server-emo9.onrender.com$value"
        else -> "https://zyora-server-emo9.onrender.com/$value"
    }
}

private fun parseRoomSupport(j:JSONObject):RoomSupportSnapshot{
 val c=j.optJSONObject("current")?:JSONObject();val p=j.optJSONObject("last")?:JSONObject();val r=j.optJSONObject("room")?:JSONObject();val a=j.optJSONArray("partners")
 val partners=(0 until (a?.length()?:0)).mapNotNull{i->val x=a?.optJSONObject(i)?:return@mapNotNull null;val id=x.optString("accountId").ifBlank{x.optString("uid")};if(id.isBlank())null else PartnerData(id,x.optString("name","User"),roomSupportAvatarUrl(x.optString("avatarUrl")))}
 val v=c.optInt("visitors");val coins=c.optLong("roomCoins");val lastVisitors=p.optInt("visitors");val lastCoins=p.optLong("roomCoins");val targets=j.optJSONArray("targets")
 val targetRows=(0 until (targets?.length()?:0)).mapNotNull{targets?.optJSONObject(it)}
 val currentTargets=targetRows.filter{v>=it.optInt("visitors")&&coins>=it.optLong("roomCoins")}
 val previousTargets=targetRows.filter{lastVisitors>=it.optInt("visitors")&&lastCoins>=it.optLong("roomCoins")}
 // Room Level is determined by the exact visible Target & Reward table below.
 // Both visitor and room-coin requirements must be met for a level.
 fun targetNumber(raw:String):Long {
  val value=raw.replace("≥","").replace(",","").trim().uppercase()
  val multiplier=when {
   value.endsWith("B")->1_000_000_000.0
   value.endsWith("M")->1_000_000.0
   value.endsWith("K")->1_000.0
   else->1.0
  }
  val numeric=value.trimEnd('B','M','K').toDoubleOrNull()?:0.0
  return (numeric*multiplier).toLong()
 }
 val tableTargets=getTargetRewardData()
 val currentLevel=tableTargets.filter{v>=targetNumber(it.visitors)&&coins>=targetNumber(it.roomCoins)}.maxOfOrNull{it.lv.toIntOrNull()?:0}?:0
 val previousLevel=tableTargets.filter{lastVisitors>=targetNumber(it.visitors)&&lastCoins>=targetNumber(it.roomCoins)}.maxOfOrNull{it.lv.toIntOrNull()?:0}?:0
 val currentSlots=currentTargets.maxOfOrNull{it.optInt("partners")}?:1
 val previousSlots=previousTargets.maxOfOrNull{it.optInt("partners")}?:1
 val slots=maxOf(1,currentSlots,previousSlots)
 return RoomSupportSnapshot(r.optString("id"),r.optString("name","My Room"),v,coins,lastVisitors,lastCoins,currentLevel,j.optLong("reward"),previousLevel,j.optLong("lastReward"),slots.coerceIn(1,12),partners)
}
private fun roomSupportCoinLabel(v:Long):String=when{v>=1_000_000_000->String.format(java.util.Locale.US,"%.2fB",v/1_000_000_000.0);v>=1_000_000->String.format(java.util.Locale.US,"%.2fM",v/1_000_000.0);v>=1_000->String.format(java.util.Locale.US,"%.1fK",v/1_000.0);else->v.toString()}

// ==========================================
// 1. ROOM SUPPORT PAGE 
// ==========================================
@Composable
fun RoomSupportContent(bgColor:Color,onShowPopup:(String)->Unit,onBack:()->Unit){
 val scroll=rememberScrollState()
 var data by remember { mutableStateOf(RoomSupportSnapshot()) }
 var token by remember{mutableStateOf("")}
 var loading by remember{mutableStateOf(true)}
 LaunchedEffect(Unit){
  try{
   token=roomSupportToken()
   data=parseRoomSupport(roomSupportRequest("GET",token))
   loading=false
   while(true){
    delay(15_000)
    try{
     data=parseRoomSupport(roomSupportRequest("GET",token))
    }catch(_:Exception){ /* Keep current screen state until the next live API refresh. */ }
   }
  }catch(e:Exception){
   onShowPopup(e.message?:"Could not load your room")
  }finally{loading=false}
 }
 Column(Modifier.fillMaxSize().verticalScroll(scroll)){
  Box(Modifier.fillMaxWidth()){
   AsyncImage(model=ROOM_SUPPORT_HEADER,contentDescription=null,modifier=Modifier.fillMaxWidth().drawWithCache{val g=Brush.verticalGradient(listOf(Color.Transparent,bgColor),startY=size.height*.9f,endY=size.height);onDrawWithContent{drawContent();drawRect(g,blendMode=BlendMode.SrcOver)}},contentScale=ContentScale.FillWidth)
   AsyncImage(model=ROOM_SUPPORT_BACK_ICON,contentDescription="Back",modifier=Modifier.statusBarsPadding().padding(16.dp).size(34.dp).clickable(interactionSource=remember{MutableInteractionSource()},indication=null){onBack()},contentScale=ContentScale.Fit)
  }
  Column(Modifier.fillMaxWidth().offset(y=(-30).dp).padding(horizontal=10.dp)){
   RoomStatsTable(data);Spacer(Modifier.height(16.dp))
   ThisWeekCountdownCard(onShowPopup,data){id->if(token.isBlank())throw IllegalStateException("Please sign in again");roomSupportRequest("POST",token,JSONObject().put("accountId",id));data=parseRoomSupport(roomSupportRequest("GET",token))}
   Spacer(Modifier.height(16.dp));TargetRewardTable();Spacer(Modifier.height(16.dp));RewardCountdownCard();Spacer(Modifier.height(24.dp));RulesSection()
  }
  if(loading)Text("Loading your room data...",color=Color.White,modifier=Modifier.padding(16.dp))
  Spacer(Modifier.height(32.dp))
 }
}
@Composable
private fun RoomStatsTable(data:RoomSupportSnapshot){
 val border=Color(0xFF388FC2);val header=Brush.verticalGradient(listOf(Color(0xFFFFF0C5),Color(0xFFFFE0A0)));val bg=Color(0xFF104B7A);val fg=Color(0xFFE2EAF0);val curve=RoundedCornerShape(12.dp)
 Column(Modifier.fillMaxWidth().border(2.dp,border,curve).clip(curve).background(bg)){
  Box(Modifier.fillMaxWidth().background(header).padding(vertical=6.dp),contentAlignment=Alignment.Center){Text(data.roomName.ifBlank{"My Room"},color=Color(0xFF155B91),fontSize=20.sp,fontWeight=FontWeight.Bold)}
  Divider(thickness=2.dp,color=border)
  Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)){Box(Modifier.weight(1f));VerticalDivider(border);HeaderCell("Room\nLevel",Modifier.weight(1f),fg);VerticalDivider(border);HeaderCell("Reward\nCoins",Modifier.weight(1f),fg);VerticalDivider(border);HeaderCell("Room\nVisitors",Modifier.weight(1f),fg);VerticalDivider(border);HeaderCell("Room\nCoins",Modifier.weight(1f),fg)}
  Divider(thickness=2.dp,color=border)
  Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)){HeaderCell("This\nweek",Modifier.weight(1f),fg,11.sp);VerticalDivider(border);ValueCell(data.level.toString(),Modifier.weight(1f),fg,14.sp);VerticalDivider(border);ValueCell(roomSupportCoinLabel(data.reward),Modifier.weight(1f),fg,14.sp);VerticalDivider(border);ValueCell(data.visitors.toString(),Modifier.weight(1f),fg,14.sp);VerticalDivider(border);ValueCell(roomSupportCoinLabel(data.roomCoins),Modifier.weight(1f),fg,14.sp)}
  Divider(thickness=2.dp,color=border)
  Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)){HeaderCell("Last\nweek",Modifier.weight(1f),fg,11.sp);VerticalDivider(border);ValueCell(data.lastLevel.toString(),Modifier.weight(1f),fg,14.sp);VerticalDivider(border);ValueCell(roomSupportCoinLabel(data.lastReward),Modifier.weight(1f),fg,14.sp);VerticalDivider(border);ValueCell(data.lastVisitors.toString(),Modifier.weight(1f),fg,14.sp);VerticalDivider(border);ValueCell(roomSupportCoinLabel(data.lastRoomCoins),Modifier.weight(1f),fg,14.sp)}
 }
}
@Composable
fun RewardCountdownCard() {
    var timeLeftInSeconds by remember { mutableLongStateOf(calculateSecondsUntilNextWednesday()) }

    LaunchedEffect(Unit) {
        while (timeLeftInSeconds > 0) {
            delay(1000L)
            timeLeftInSeconds--
        }
    }

    val days = timeLeftInSeconds / (24 * 3600)
    val hours = (timeLeftInSeconds % (24 * 3600)) / 3600
    val minutes = (timeLeftInSeconds % 3600) / 60
    val seconds = timeLeftInSeconds % 60

    val timeString = "${days}Day ${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"

    val borderColor = Color(0xFF388FC2) 
    val headerGradient = Brush.verticalGradient(listOf(Color(0xFFFFF0C9), Color(0xFFFFE2A3)))
    val bodyBgSolid = Color(0xFF0D4880)
    val mdCorner = RoundedCornerShape(12.dp)

    val headingColor = Color(0xFF155B91)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, borderColor, mdCorner) 
            .clip(mdCorner)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerGradient)
                .padding(horizontal = 12.dp, vertical = 6.dp), 
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.CardGiftcard,
                contentDescription = "Gift",
                tint = headingColor,
                modifier = Modifier.size(20.dp) 
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Reward send time:",
                color = headingColor, 
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = timeString,
                color = Color(0xFFE44825),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(bodyBgSolid)
                .padding(16.dp)
        ) {
            Text(
                text = "If you achieve Room Support Owner and multiple Room Partner rewards then you will get only one of the highest rewards",
                color = Color(0xFFF4FAFF),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun TargetRewardTable() {
    val borderColor = Color(0xFF388FC2)
    val headerBg = Brush.verticalGradient(listOf(Color(0xFFFFF0C5), Color(0xFFFFE0A0)))
    val tableBgSolid = Color(0xFF104B7A)
    val textColorLight = Color(0xFFE2EAF0)
    val titleColor = Color(0xFF155B91)
    val mdCorner = RoundedCornerShape(12.dp)

    val headerSize = 9.sp 
    val dataSize = 10.sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(2.dp, borderColor, mdCorner)
            .clip(mdCorner)
            .background(tableBgSolid)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .padding(vertical = 4.dp), 
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Target & Reward",
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Divider(thickness = 1.dp, color = borderColor)

        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(modifier = Modifier.weight(0.5f))
            VerticalDivider(borderColor)
            HeaderCell("Target", Modifier.weight(2f), textColorLight, 11.sp, FontWeight.Medium)
            VerticalDivider(borderColor)
            HeaderCell("Reward", Modifier.weight(4f), textColorLight, 11.sp, FontWeight.Medium)
        }

        Divider(thickness = 1.dp, color = borderColor)

        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            HeaderCell("Lv.", Modifier.weight(0.5f), textColorLight, headerSize)
            VerticalDivider(borderColor)
            HeaderCell("Room\nVisitors", Modifier.weight(1f), textColorLight, headerSize)
            VerticalDivider(borderColor)
            HeaderCell("Room\nCoins", Modifier.weight(1f), textColorLight, headerSize)
            VerticalDivider(borderColor)
            HeaderCell("Total\nCoins", Modifier.weight(1f), textColorLight, headerSize)
            VerticalDivider(borderColor)
            HeaderCell("Owner\nCoins", Modifier.weight(1f), textColorLight, headerSize)
            VerticalDivider(borderColor)
            HeaderCell("Partner\nCoins", Modifier.weight(1f), textColorLight, headerSize)
            VerticalDivider(borderColor)
            HeaderCell("Number\nof\nPartners", Modifier.weight(1f), textColorLight, headerSize)
        }

        Divider(thickness = 1.dp, color = borderColor)

        val targetRewardData = getTargetRewardData()
        targetRewardData.forEach { data ->
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                ValueCell(data.lv, Modifier.weight(0.5f), textColorLight, dataSize)
                VerticalDivider(borderColor)
                ValueCell(data.visitors, Modifier.weight(1f), textColorLight, dataSize)
                VerticalDivider(borderColor)
                ValueCell(data.roomCoins, Modifier.weight(1f), textColorLight, dataSize)
                VerticalDivider(borderColor) 
                ValueCell(data.totalCoins, Modifier.weight(1f), textColorLight, dataSize, FontWeight.Bold)
                VerticalDivider(borderColor)
                ValueCell(data.ownerCoins, Modifier.weight(1f), textColorLight, dataSize)
                VerticalDivider(borderColor)
                ValueCell(data.partnerCoins, Modifier.weight(1f), textColorLight, dataSize)
                VerticalDivider(borderColor)
                ValueCell(data.numPartners, Modifier.weight(1f), textColorLight, dataSize)
            }
            Divider(thickness = 1.dp, color = borderColor)
        }
    }
}

// User Data Class For Partner State
data class PartnerData(val id: String, val name: String, val avatarUrl: String)

@Composable
private fun ThisWeekCountdownCard(onShowPopup:(String)->Unit,data:RoomSupportSnapshot,onAddPartner:suspend(String)->Unit){
 var remaining by remember{mutableLongStateOf(calculateSecondsUntilNextWednesday())};LaunchedEffect(Unit){while(remaining>0){delay(1000);remaining=calculateSecondsUntilNextWednesday()}}
 val d=remaining/86400;val h=(remaining%86400)/3600;val m=(remaining%3600)/60;val s=remaining%60
 val time=d.toString()+"Day "+h.toString().padStart(2,'0')+":"+m.toString().padStart(2,'0')+":"+s.toString().padStart(2,'0')
 val border=Color(0xFF438CC1);val header=Brush.verticalGradient(listOf(Color(0xFFFFF0C9),Color(0xFFFFE2A0)));val bg=Color(0xFF0D4880);val curve=RoundedCornerShape(12.dp)
 val partners=remember{mutableStateListOf<PartnerData>()};LaunchedEffect(data.partners){partners.clear();partners.addAll(data.partners)}
 var search by remember{mutableStateOf(false)};var confirm by remember{mutableStateOf(false)};var query by remember{mutableStateOf("")};var pending by remember{mutableStateOf("")};var adding by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope();val slots=maxOf(1,data.requiredPartners,partners.size).coerceAtMost(12)
 Column(Modifier.fillMaxWidth().border(2.dp,border,curve).clip(curve)){
  Row(Modifier.fillMaxWidth().background(header).padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
   Row(verticalAlignment=Alignment.CenterVertically){Icon(Icons.Default.AccessTime,contentDescription="Clock",tint=Color(0xFF155B91),modifier=Modifier.size(20.dp));Spacer(Modifier.width(8.dp));Text("This week countdown",color=Color(0xFF155B91),fontSize=15.sp,fontWeight=FontWeight.Bold)}
   Text(time,color=Color(0xFFD83D1D),fontSize=16.sp,fontWeight=FontWeight.Bold)
  }
  Column(Modifier.fillMaxWidth().background(bg).padding(16.dp)){
   Text("Room Partners for the previous week can be filled in every Monday 00:00 to Tuesday 24:00 (UTC +5.30), and rewards will be sent out every Wednesday.",color=Color(0xFFEAF5FF),fontSize=13.sp,textAlign=TextAlign.Center,lineHeight=18.sp,modifier=Modifier.fillMaxWidth())
   Spacer(Modifier.height(16.dp))
   Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){
    (0 until slots).toList().chunked(4).forEach{rowSlots->
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.Top){
      rowSlots.forEach{i->
       val p=partners.getOrNull(i)
       Column(Modifier.width(64.dp),horizontalAlignment=Alignment.CenterHorizontally){
        if(p!=null){
         AsyncImage(model=p.avatarUrl,contentDescription="Partner Avatar",modifier=Modifier.size(45.dp).clip(CircleShape).border(1.5.dp,border,CircleShape),contentScale=ContentScale.Crop)
         Spacer(Modifier.height(4.dp))
         Text(p.name,color=Color.White,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }else{
         Box(Modifier.size(45.dp).clip(RoundedCornerShape(6.dp)).background(border).clickable{
          if(isMondayOrTuesday()){query="";search=true}else onShowPopup("Fill-in Time not Yet")
         },contentAlignment=Alignment.Center){
          Box(Modifier.size(26.dp).border(1.5.dp,Color.White,CircleShape),contentAlignment=Alignment.Center){
           Icon(Icons.Default.Add,contentDescription="Add Partner",tint=Color.White,modifier=Modifier.size(16.dp))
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
 if(search)Dialog(onDismissRequest={if(!adding)search=false}){Box(Modifier.fillMaxWidth().clip(curve).background(bg).border(2.dp,border,curve).padding(16.dp)){Column(horizontalAlignment=Alignment.CenterHorizontally){
  Text("Partner",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(16.dp))
  OutlinedTextField(value=query,onValueChange={query=it.filter(Char::isDigit).take(24)},placeholder={Text("Search by Zyora ID...",color=Color.Gray)},modifier=Modifier.fillMaxWidth(),singleLine=true,shape=RoundedCornerShape(12.dp),colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=border,unfocusedBorderColor=border,cursorColor=Color.White))
  Spacer(Modifier.height(12.dp));Text("ID will be verified against real Zyora users.",color=Color.White.copy(alpha=.8f),fontSize=12.sp)
  Text("Continue",color=border,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clickable{if(query.isBlank())onShowPopup("Enter Zyora ID")else{pending=query;search=false;confirm=true}}.padding(10.dp))
 }}}
 if(confirm)Dialog(onDismissRequest={if(!adding)confirm=false}){Box(Modifier.fillMaxWidth().clip(curve).background(bg).border(2.dp,border,curve).padding(20.dp)){Column(horizontalAlignment=Alignment.CenterHorizontally){
  Text("Tips",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.height(12.dp));Text("If you add partner, then you can't remove",color=Color.White,fontSize=14.sp,textAlign=TextAlign.Center);Spacer(Modifier.height(24.dp))
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
   Text("Cancel",color=Color.Gray,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clickable(enabled=!adding){confirm=false}.padding(8.dp))
   Text(if(adding)"Adding..." else "Confirm",color=border,fontSize=16.sp,fontWeight=FontWeight.Bold,modifier=Modifier.clickable(enabled=!adding){adding=true;scope.launch{try{onAddPartner(pending);confirm=false;onShowPopup("Partner added")}catch(e:Exception){onShowPopup(e.message?:"Could not add partner")}finally{adding=false}}}.padding(8.dp))
  }
 }}}
}
@Composable
fun RulesSection() {
    val textColor = Color(0xFFEAF5FF)
    val highlightColor = Color(0xFFFFD700) 

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = "Rules",
            color = highlightColor,
            fontSize = 20.sp, 
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = buildAnnotatedString {
                append("1. Weekly Room Visitors and Weekly Room Coins are counted from ")
                withStyle(SpanStyle(color = highlightColor)) { append("Monday 00:00 to Sunday 23:59 (UTC +5:30)") }
                append(".")
            },
            color = textColor, fontSize = 12.sp, lineHeight = 16.sp
        )
        
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = buildAnnotatedString {
                append("2. ")
                withStyle(SpanStyle(color = highlightColor)) { append("Reaching the Room Level requires meeting both the Room Visitors and Room Coins targets simultaneously.") }
            },
            color = textColor, fontSize = 12.sp, lineHeight = 16.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = buildAnnotatedString {
                append("3. Room Owners must fill in Room Partner information ")
                withStyle(SpanStyle(color = highlightColor)) { append("from Monday 00:00 to Tuesday 24:00 (UTC +5:30)") }
                append("; Otherwise, the reward will be expired.")
            },
            color = textColor, fontSize = 12.sp, lineHeight = 16.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = buildAnnotatedString {
                append("4. ")
                withStyle(SpanStyle(color = highlightColor)) { append("Rewards will be sent every Wednesday.") }
            },
            color = textColor, fontSize = 12.sp, lineHeight = 16.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = buildAnnotatedString {
                append("5. ")
                withStyle(SpanStyle(color = highlightColor)) { append("Each user can only receive 1 reward per week. ") }
                append("The reward will be sent based on the highest target reached by the user, whether it is as an Owner or a Partner. For example, if the user is both the Owner of their room and a Partner in other rooms, or a Partner in multiple rooms simultaneously, the reward with the most coins will be sent.")
            },
            color = textColor, fontSize = 12.sp, lineHeight = 16.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "6. Cheating and violations are prohibited. Once discovered, all rewards will be cancelled.",
            color = textColor, fontSize = 12.sp, lineHeight = 16.sp
        )
        
        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Regard, Zyora Team",
            color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End
        )
    }
}

// --- Helper Functions and Data Classes ---

@Composable
private fun HeaderCell(
    text: String, 
    modifier: Modifier = Modifier, 
    color: Color, 
    fontSize: androidx.compose.ui.unit.TextUnit = 11.sp,
    fontWeight: FontWeight = FontWeight.Normal
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 8.dp, horizontal = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = color, fontSize = fontSize, textAlign = TextAlign.Center, lineHeight = (fontSize.value + 2).sp, fontWeight = fontWeight)
    }
}

@Composable
private fun ValueCell(
    text: String, 
    modifier: Modifier = Modifier, 
    color: Color, 
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.Normal
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 10.dp, horizontal = 1.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = color, fontSize = fontSize, textAlign = TextAlign.Center, fontWeight = fontWeight)
    }
}

@Composable
private fun VerticalDivider(color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(color)
    )
}

fun calculateSecondsUntilNextWednesday(): Long {
    val timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    val now = Calendar.getInstance(timeZone)
    val nextWed = Calendar.getInstance(timeZone)
    
    var daysToAdd = Calendar.WEDNESDAY - now.get(Calendar.DAY_OF_WEEK)
    if (daysToAdd <= 0) {
        daysToAdd += 7
    }
    
    nextWed.add(Calendar.DAY_OF_YEAR, daysToAdd)
    nextWed.set(Calendar.HOUR_OF_DAY, 0)
    nextWed.set(Calendar.MINUTE, 0)
    nextWed.set(Calendar.SECOND, 0)
    nextWed.set(Calendar.MILLISECOND, 0)
    
    val diffMillis = nextWed.timeInMillis - now.timeInMillis
    return if (diffMillis > 0) diffMillis / 1000L else 7 * 24 * 3600L
}

// Function checking if today is Monday or Tuesday
fun isMondayOrTuesday(): Boolean {
    val timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    val now = Calendar.getInstance(timeZone)
    val dayOfWeek = now.get(Calendar.DAY_OF_WEEK)
    return dayOfWeek == Calendar.MONDAY || dayOfWeek == Calendar.TUESDAY
}

data class TargetRewardRow(
    val lv: String, val visitors: String, val roomCoins: String, val totalCoins: String, 
    val ownerCoins: String, val partnerCoins: String, val numPartners: String
)

fun getTargetRewardData() = listOf(
    TargetRewardRow("1", "≥20", "≥13.5M", "1.61M", "1.27M", "340K", "1"),
    TargetRewardRow("2", "≥50", "≥27M", "3.09M", "2.27M", "410K", "2"),
    TargetRewardRow("3", "≥75", "≥57M", "6.4M", "4.66M", "580K", "3"),
    TargetRewardRow("4", "≥100", "≥87M", "9.58M", "6.97M", "870K", "3"),
    TargetRewardRow("5", "≥150", "≥150M", "16.49M", "11.89M", "1.15M", "4"),
    TargetRewardRow("6", "≥200", "≥225M", "24.68M", "17.64M", "1.76M", "4"),
    TargetRewardRow("7", "≥300", "≥315M", "33.6M", "23.65M", "1.99M", "5"),
    TargetRewardRow("8", "≥350", "≥447M", "47.64M", "35.04M", "2.52M", "5"),
    TargetRewardRow("9", "≥400", "≥597M", "62.16M", "45.78M", "2.73M", "6"),
    TargetRewardRow("10", "≥450", "≥915M", "93.96M", "69.3M", "4.11M", "6"),
    TargetRewardRow("11", "≥500", "≥1.26B", "129.97M", "92.1M", "5.41M", "7"),
    TargetRewardRow("12", "≥600", "≥1.65B", "169.94M", "119.96M", "7.14M", "7"),
    TargetRewardRow("13", "≥750", "≥2.1B", "216.03M", "152.4M", "9.09M", "7"),
    TargetRewardRow("14", "≥1,000", "≥2.85B", "292.92M", "193.24M", "12.46M", "8"),
    TargetRewardRow("15", "≥1,500", "≥3.75B", "379.45M", "231.49M", "16.44M", "9"),
    TargetRewardRow("16", "≥2,000", "≥5.55B", "546.59M", "318.89M", "22.77M", "10"),
    TargetRewardRow("17", "≥3,000", "≥7.65B", "738.14M", "402.2M", "30.54M", "11"),
    TargetRewardRow("18", "≥3,500", "≥10.35B", "983.14M", "521.14M", "38.5M", "12")
)
