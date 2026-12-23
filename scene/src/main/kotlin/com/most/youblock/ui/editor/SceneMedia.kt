package com.most.youblock

import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.most.youblock.common.R

/** Строка звука или видео: значок, название, три точки без «Опций». */
@Composable
fun MediaRow(
    icon: String,
    name: String,
    onPreview: () -> Unit,
    onAction: (ItemAction) -> Unit
) {
    val textPrimary = Color(0xFFE4E6DE)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPreview() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2C2C2C)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = icon, color = textPrimary, fontSize = 24.sp, fontFamily = FontFamily.Default)
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = name,
            color = textPrimary,
            fontSize = 16.sp,
            fontFamily = titleFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        ItemActionsButton(showOptions = false) { action -> onAction(action) }
    }
}

/** Окно звука: кнопка «Играть / Пауза». Плеер освобождается при закрытии окна. */
@Composable
fun SoundPreviewDialog(name: String, path: String?, onDismiss: () -> Unit) {
    val cardBg = Color(0xFF383838)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val player = remember(path) {
        try {
            path?.let { p -> MediaPlayer().apply { setDataSource(p); prepare() } }
        } catch (e: Exception) {
            null
        }
    }
    var playing by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        player?.setOnCompletionListener { playing = false }
        onDispose { player?.release() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = { Text(name, color = textPrimary, fontFamily = titleFont) },
        text = {
            if (player == null) {
                Text("Не удалось открыть звук", color = textSecondary, fontFamily = buttonFont)
            } else {
                TextButton(onClick = {
                    if (playing) player.pause() else player.start()
                    playing = !playing
                }) {
                    Text(
                        if (playing) "Пауза" else "Играть",
                        color = textPrimary,
                        fontSize = 18.sp,
                        fontFamily = buttonFont
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("close"), color = textPrimary, fontFamily = buttonFont)
            }
        }
    )
}

/** Окно видео: встроенный плеер с кнопками управления. */
@Composable
fun VideoPreviewDialog(name: String, path: String?, onDismiss: () -> Unit) {
    val cardBg = Color(0xFF383838)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = { Text(name, color = textPrimary, fontFamily = titleFont) },
        text = {
            if (path == null) {
                Text("Не удалось открыть видео", color = textSecondary, fontFamily = buttonFont)
            } else {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoPath(path)
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            requestFocus()
                        }
                    },
                    onRelease = { view -> view.stopPlayback() }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("close"), color = textPrimary, fontFamily = buttonFont)
            }
        }
    )
}
