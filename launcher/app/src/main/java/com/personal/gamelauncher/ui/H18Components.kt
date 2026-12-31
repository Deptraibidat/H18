package com.personal.gamelauncher.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.personal.gamelauncher.R
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Official H18 Player brand mark loaded from drawable-nodpi/ic_h18_player_logo.png. */
@Composable
fun H18Mark(size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_h18_player_logo),
        contentDescription = "H18 Player",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
    )
}

@Composable
fun H18Card(
    modifier: Modifier = Modifier,
    borderColor: androidx.compose.ui.graphics.Color = H18Colors.Border,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val clickableMod = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Surface(
        modifier = clickableMod,
        shape = RoundedCornerShape(12.dp),
        color = H18Colors.Surface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(H18Spacing.md), content = content)
    }
}

@Composable
fun H18SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelMedium,
        color = H18Colors.AccentLight,
        fontFamily = FontFamily.Monospace,
        modifier = modifier.padding(top = H18Spacing.xs, bottom = H18Spacing.xxs)
    )
}

@Composable
fun H18FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) H18Colors.Primary else H18Colors.Surface,
        border = BorderStroke(1.dp, if (selected) H18Colors.Primary else H18Colors.Border),
        tonalElevation = 0.dp
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = H18Spacing.sm)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) H18Colors.OnPrimary else H18Colors.TextPrimary
            )
        }
    }
}

/** 16:9 technical blueprint cover (renders real image if iconPath exists on disk). */
@Composable
fun H18CoverArt(
    engine: String,
    iconPath: String?,
    dimmed: Boolean = false,
    badgeOverride: String? = null,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(iconPath) {
        if (!iconPath.isNullOrBlank()) {
            val f = File(iconPath)
            if (f.isFile) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
            else null
        } else null
    }
    val label = badgeOverride ?: engineDisplayLabel(engine)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(H18Colors.Background)
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = if (dimmed) 0.45f else 1f,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 16.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(H18Colors.CoverGridLine, Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(H18Colors.CoverGridLine, Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }
                // Subtle corner tick mark
                val tick = 10.dp.toPx()
                val accent = if (dimmed) H18Colors.Border else H18Colors.Primary
                drawLine(accent, Offset(0f, 0f), Offset(tick, 0f), 2f)
                drawLine(accent, Offset(0f, 0f), Offset(0f, tick), 2f)
                drawLine(accent, Offset(size.width - tick, size.height), Offset(size.width, size.height), 2f)
                drawLine(accent, Offset(size.width, size.height - tick), Offset(size.width, size.height), 2f)
            }
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(H18Spacing.xxs)
            ) {
                Icon(
                    imageVector = if (engine.startsWith("RENPY")) Icons.Rounded.Code else Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = if (dimmed) H18Colors.TextSecondary else H18Colors.AccentLight,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (dimmed) H18Colors.TextSecondary else H18Colors.TextPrimary
                )
            }
        }
    }
}

fun engineDisplayLabel(engine: String): String = when (engine) {
    "UNITY_MONO" -> "UNITY MONO"
    "UNITY_IL2CPP" -> "UNITY IL2CPP"
    "RENPY_7" -> "REN'PY 7"
    "RENPY_8" -> "REN'PY 8"
    else -> "PC GAME"
}

fun formatLastPlayed(timestampMs: Long?): String {
    if (timestampMs == null || timestampMs <= 0L) return "Chưa chơi"
    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}
