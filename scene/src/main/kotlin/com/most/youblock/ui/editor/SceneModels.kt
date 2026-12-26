package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R

private val TextColor = Color(0xFFE4E6DE)
private val CardColor = Color(0xFF383838)
private val DarkColor = Color(0xFF2C2C2C)
private val BorderColor = Color(0xFF4A4A4A)

/** Значок 3D модели: куб из трёх граней. */
@Composable
fun CubeIcon(modifier: Modifier = Modifier) {
    val top = Color(0xFF6A6A6A)
    val left = Color(0xFF4F4F4F)
    val right = Color(0xFF3A3A3A)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        fun face(vararg pts: Pair<Float, Float>): Path = Path().apply {
            moveTo(pts[0].first * w, pts[0].second * h)
            for (k in 1 until pts.size) lineTo(pts[k].first * w, pts[k].second * h)
            close()
        }
        drawPath(face(0.5f to 0.12f, 0.9f to 0.3f, 0.5f to 0.48f, 0.1f to 0.3f), top)
        drawPath(face(0.1f to 0.3f, 0.5f to 0.48f, 0.5f to 0.9f, 0.1f to 0.72f), left)
        drawPath(face(0.5f to 0.48f, 0.9f to 0.3f, 0.9f to 0.72f, 0.5f to 0.9f), right)
    }
}

/** Строка 3D модели или 3D объекта: мини-окошко, название и три точки. */
@Composable
fun ModelRow(
    name: String,
    onAction: (ItemAction) -> Unit,
    extra: ItemAction? = null,
    onClick: (() -> Unit)? = null
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CardColor)
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
            .let { base -> if (onClick != null) base.clickable { onClick() } else base }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DarkColor)
                .border(1.dp, BorderColor, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            CubeIcon(modifier = Modifier.size(34.dp))
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = name,
            color = TextColor,
            fontSize = 16.sp,
            fontFamily = titleFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        ItemActionsButton(showOptions = false, extraAction = extra) { action -> onAction(action) }
    }
}

/** Переключатель режима сцены 2D / 3D. */
@Composable
fun ModeToggle(mode: String, onChange: (String) -> Unit) {
    val is3d = mode == "3d"
    val next = if (is3d) "2d" else "3d"
    Box(
        modifier = Modifier
            .padding(start = 8.dp)
            .size(width = 52.dp, height = 36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (is3d) TextColor else CardColor)
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                onChange(next)
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (is3d) "3D" else "2D",
            color = if (is3d) DarkColor else TextColor,
            fontSize = 14.sp,
            fontFamily = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
        )
    }
}

/** Окно выбора ресурса из списка; при наличии clearText показывает кнопку «Снять». */
@Composable
fun AssetPickerDialog(
    title: String,
    items: List<SceneAsset>,
    emptyText: String,
    onPick: (SceneAsset) -> Unit,
    onDismiss: () -> Unit,
    clearText: String? = null,
    onClear: (() -> Unit)? = null
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        title = { Text(title, color = TextColor, fontFamily = titleFont) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (items.isEmpty()) {
                    Text(emptyText, color = Color(0xFF8E928D), fontFamily = buttonFont)
                }
                items.forEach { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkColor)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                onPick(item)
                            }
                            .padding(12.dp)
                    ) {
                        Text(item.name, color = TextColor, fontSize = 15.sp, fontFamily = buttonFont)
                    }
                }
                if (clearText != null && onClear != null) {
                    TextButton(onClick = onClear) {
                        Text(clearText, color = TextColor, fontFamily = buttonFont)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("cancel"), color = Color(0xFF8E928D), fontFamily = buttonFont)
            }
        }
    )
}

/** Выбор источника текстуры модели: файл или спрайт. */
@Composable
fun TextureChoiceDialog(
    modelName: String,
    onFile: () -> Unit,
    onSprite: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        title = { Text(modelName, color = TextColor, fontFamily = titleFont) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton(LanguageManager.get("texture_file"), onFile)
                ChoiceButton(LanguageManager.get("texture_sprite"), onSprite)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("cancel"), color = Color(0xFF8E928D), fontFamily = buttonFont)
            }
        }
    )
}

@Composable
private fun ChoiceButton(text: String, onClick: () -> Unit) {
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DarkColor)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(12.dp)
    ) {
        Text(text, color = TextColor, fontSize = 15.sp, fontFamily = buttonFont)
    }
}

/** Диалог с двумя вариантами. */
@Composable
fun ChoiceDialog(
    title: String,
    first: String,
    second: String,
    onFirst: () -> Unit,
    onSecond: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        title = { Text(title, color = TextColor, fontFamily = titleFont) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceButton(first, onFirst)
                ChoiceButton(second, onSecond)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("cancel"), color = Color(0xFF8E928D), fontFamily = buttonFont)
            }
        }
    )
}
