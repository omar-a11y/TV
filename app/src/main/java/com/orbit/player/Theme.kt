package com.orbit.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colours from the approved mockup. */
object C {
    val Bg = Color(0xFF0A0E16)
    val Surface = Color(0xFF121826)
    val Card = Color(0xFF161D2B)
    val Tile = Color(0xFF222B3D)
    val Line = Color(0xFF252E42)
    val Accent = Color(0xFFFFB547)
    val Text = Color(0xFFEEF1F6)
    val Muted = Color(0xFFA3ACBD)
    val Good = Color(0xFF3DDC97)
    val Bad = Color(0xFFFF7A7A)
}

@Composable
fun OrbitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent,
            onPrimary = C.Bg,
            background = C.Bg,
            onBackground = C.Text,
            surface = C.Surface,
            onSurface = C.Text,
            surfaceVariant = C.Card,
            onSurfaceVariant = C.Muted,
            outline = C.Line,
        ),
        content = content,
    )
}

@Composable
fun Pill(text: String, selected: Boolean, big: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) C.Accent else C.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = if (big) 18.dp else 14.dp, vertical = if (big) 10.dp else 8.dp)
    ) {
        Text(
            text,
            color = if (selected) C.Bg else C.Text,
            fontSize = if (big) 15.sp else 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}
