package com.most.youblock

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.most.youblock.common.R
import kotlinx.coroutines.delay
import java.io.File

private val IconColor = Color(0xFFE4E6DE)

/** Иконка ноты (звук). */
@Composable
fun SoundIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(color = color, radius = w * 0.16f, center = Offset(w * 0.32f, h * 0.72f))
        drawLine(
            color = color,
            start = Offset(w * 0.46f, h * 0.72f),
            end = Offset(w * 0.46f, h * 0.18f),
            strokeWidth = w * 0.08f,
            cap = StrokeCap.Round
        )
        val flag = Path().apply {
            moveTo(w * 0.46f, h * 0.18f)
            quadraticBezierTo(w * 0.9f, h * 0.28f, w * 0.72f, h * 0.55f)
        }
        drawPath(path = flag, color = color, style = Stroke(width = w * 0.08f, cap = StrokeCap.Round))
    }
}

/** Иконка видео: рамка с треугольником «играть». */
@Composable
fun VideoIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.2f),
            size = Size(w * 0.84f, h * 0.6f),
            cornerRadius = CornerRadius(w * 0.12f),
            style = Stroke(width = w * 0.08f)
        )
        val tri = Path().apply {
            moveTo(w * 0.42f, h * 0.36f)
            lineTo(w * 0.42f, h * 0.64f)
            lineTo(w * 0.66f, h * 0.5f)
            close()
        }
        drawPath(path = tri, color = color)
    }
}

@Composable
fun PlayIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tri = Path().apply {
            moveTo(w * 0.28f, h * 0.18f)
            lineTo(w * 0.28f, h * 0.82f)
            lineTo(w * 0.85f, h * 0.5f)
            close()
        }
        drawPath(path = tri, color = color)
    }
}

@Composable
fun PauseIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(color = color, topLeft = Offset(w * 0.25f, h * 0.18f), size = Size(w * 0.18f, h * 0.64f))
        drawRect(color = color, topLeft = Offset(w * 0.57f, h * 0.18f), size = Size(w * 0.18f, h * 0.64f))
    }
}

/** Строка звука или видео с нормальной иконкой и тремя точками без «Опций». */
@Composable
fun MediaRow(
    isVideo: Boolean,
    name: String,
    onPreview: () -> Unit,
    onAction: (ItemAction) -> Unit
) {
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
            if (isVideo) {
                VideoIcon(color = IconColor, modifier = Modifier.size(30.dp))
            } else {
                SoundIcon(color = IconColor, modifier = Modifier.size(30.dp))
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = name,
            color = IconColor,
            fontSize = 16.sp,
            fontFamily = titleFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        ItemActionsButton(showOptions = false) { action -> onAction(action) }
    }
}

/** Создаёт плеер для файла и освобождает его при закрытии окна. */
@Composable
private fun rememberPlayer(path: String?, autoPlay: Boolean): ExoPlayer? {
    val context = LocalContext.current
    val exo = remember(path) {
        path?.let {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(it))))
                prepare()
                playWhenReady = autoPlay
            }
        }
    }
    DisposableEffect(exo) {
        onDispose { exo?.release() }
    }
    return exo
}

private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val total = ms / 1000
    return "%02d:%02d".format(total / 60, total % 60)
}

/** Окно звука: кнопка «играть/пауза», ползунок и время. */
@Composable
fun SoundPreviewDialog(name: String, path: String?, onDismiss: () -> Unit) {
    val cardBg = Color(0xFF383838)
    val panel = Color(0xFF2C2C2C)
    val borderColor = Color(0xFF4A4A4A)
    val textSecondary = Color(0xFF8E928D)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val exo = rememberPlayer(path, autoPlay = false)
    var playing by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    LaunchedEffect(exo) {
        if (exo == null) return@LaunchedEffect
        while (true) {
            playing = exo.isPlaying
            position = exo.currentPosition
            duration = exo.duration.coerceAtLeast(0L)
            delay(200)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = { Text(name, color = IconColor, fontFamily = titleFont) },
        text = {
            if (exo == null) {
                Text("Не удалось открыть звук", color = textSecondary, fontFamily = buttonFont)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(panel)
                            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (exo.isPlaying) {
                                    exo.pause()
                                } else {
                                    if (exo.playbackState == Player.STATE_ENDED) exo.seekTo(0L)
                                    exo.play()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (playing) {
                            PauseIcon(color = IconColor, modifier = Modifier.size(32.dp))
                        } else {
                            PlayIcon(color = IconColor, modifier = Modifier.size(32.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val fraction = if (duration > 0L) position.toFloat() / duration.toFloat() else 0f
                    Slider(
                        value = fraction.coerceIn(0f, 1f),
                        onValueChange = { f -> exo.seekTo((f * duration).toLong()) },
                        enabled = duration > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = IconColor,
                            activeTrackColor = IconColor,
                            inactiveTrackColor = borderColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(position), color = textSecondary, fontSize = 13.sp, fontFamily = buttonFont)
                        Text(formatTime(duration), color = textSecondary, fontSize = 13.sp, fontFamily = buttonFont)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("close"), color = IconColor, fontFamily = buttonFont)
            }
        }
    )
}

/** Окно видео: встроенный плеер ExoPlayer, видео запускается сразу. */
@Composable
fun VideoPreviewDialog(name: String, path: String?, onDismiss: () -> Unit) {
    val cardBg = Color(0xFF383838)
    val textSecondary = Color(0xFF8E928D)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val exo = rememberPlayer(path, autoPlay = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = { Text(name, color = IconColor, fontFamily = titleFont) },
        text = {
            if (exo == null) {
                Text("Не удалось открыть видео", color = textSecondary, fontFamily = buttonFont)
            } else {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = exo
                            useController = true
                        }
                    },
                    update = { view -> view.player = exo }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("close"), color = IconColor, fontFamily = buttonFont)
            }
        }
    )
}
