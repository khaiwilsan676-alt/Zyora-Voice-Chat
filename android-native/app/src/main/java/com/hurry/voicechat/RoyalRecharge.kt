package com.hurry.voicechat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RoyalRecharge(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val packages = listOf(
        "Starter" to "Small coin package",
        "Popular" to "Extra value for regular users",
        "Premium" to "A bigger coin package",
        "Royal" to "The royal coin package"
    )
    Column(Modifier.fillMaxSize().background(Color(0xFFF7F5F0))) {
        Column(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(listOf(Color(0xFF3B174F), Color(0xFF170D28)))
            ).padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Text("‹  Back", color = Color.White, fontSize = 15.sp,
                modifier = Modifier.clickable { onBack() }.padding(vertical = 8.dp))
            Text("ROYAL RECHARGE", color = Color(0xFFFFD36A), fontSize = 12.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("Recharge your Coins", color = Color.White, fontSize = 25.sp,
                fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
            Text("Choose a package to explore recharge options", color = Color.White.copy(alpha = .76f),
                fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFFFF1CE))
                        .border(1.dp, Color(0xFFE8C779), RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Text("ROYAL BENEFITS", color = Color(0xFF8A5A12), fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text("A premium recharge experience", color = Color(0xFF382719),
                        fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 5.dp))
                    Text("Package details and secure payment options will appear here.",
                        color = Color(0xFF725B3B), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            item {
                Text("Recharge packages", color = Color(0xFF26212A), fontSize = 18.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            }
            items(packages) { item ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(Color.White).border(1.dp, Color(0xFFE9E3D9), RoundedCornerShape(14.dp))
                        .padding(horizontal = 15.dp, vertical = 17.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF0C9)),
                        contentAlignment = Alignment.Center) {
                        Text("◆", color = Color(0xFFB77A18), fontSize = 22.sp)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.first, color = Color(0xFF28222B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(item.second, color = Color(0xFF817985), fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                    Text("Soon", color = Color(0xFF98651C), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Text("Recharge availability will be announced soon.", color = Color(0xFF8A8490),
                    fontSize = 12.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
    }
}
