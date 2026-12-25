package com.freenetwork.app.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun GlassBottomBar(current: Page, onSelect: (Page) -> Unit) {
    val tabs = Page.entries.take(5)
    val shape = RoundedCornerShape(28.dp)
    BoxWithConstraints(
        Modifier.navigationBarsPadding().padding(12.dp).fillMaxWidth().height(68.dp)
            .shadow(10.dp, shape).clip(shape)
            .background(Color.White.copy(alpha = 0.92f))
            .border(1.dp, Red.copy(alpha = 0.15f), shape)
    ) {
        val w = maxWidth / tabs.size
        val index = tabs.indexOf(current)
        if (index >= 0) {
            val x by animateDpAsState(w * index, spring(dampingRatio = 0.7f), label = "pill")
            Box(
                Modifier.offset(x = x).width(w).fillMaxHeight().padding(6.dp)
                    .clip(RoundedCornerShape(22.dp)).background(RedBright.copy(alpha = 0.14f))
            )
        }
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { page ->
                val tint = if (page == current) Red else Color(0xFF64748B)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { onSelect(page) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(page.icon, page.title, tint = tint)
                    Text(page.short, color = tint, fontSize = 11.sp)
                }
            }
        }
    }
}
