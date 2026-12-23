package com.most.youblock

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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R
import java.io.File

// Загружает шрифт из файла; при ошибке возвращает null (тогда будет обычный шрифт)
private fun loadFontFamily(path: String?): FontFamily? {
    if (path == null) return null
    return try {
        FontFamily(Font(File(path)))
    } catch (e: Exception) {
        null
    }
}

@Composable
fun FontRow(
    asset: SceneAsset,
    onPreview: () -> Unit,
    onAction: (ItemAction) -> Unit
) {
    val textPrimary = Color(0xFFE4E6DE)
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val userFont = remember(asset.imagePath) { loadFontFamily(asset.imagePath) }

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
        // Иконка: буква «А», написанная загруженным шрифтом
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF2C2C2C)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "А",
                color = textPrimary,
                fontSize = 28.sp,
                fontFamily = userFont ?: buttonFont
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Text(
            text = asset.name,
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

@Composable
fun FontPreviewDialog(
    name: String,
    fontPath: String?,
    onDismiss: () -> Unit
) {
    val cardBg = Color(0xFF383838)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val buttonFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val userFont = remember(fontPath) { loadFontFamily(fontPath) } ?: buttonFont

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = {
            Text(name, color = textPrimary, fontFamily = titleFont)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "1234567890 !@#\$%^&*()",
                    color = textPrimary,
                    fontSize = 20.sp,
                    fontFamily = userFont
                )
                Text(
                    "Съешь же ещё этих мягких французских булок, да выпей чаю.",
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontFamily = userFont
                )
                Text(
                    "The quick brown fox jumps over the lazy dog.",
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontFamily = userFont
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
