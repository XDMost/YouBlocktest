package com.most.youblock

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.most.youblock.common.R
import java.io.File

/**
 * Вкладка «Образы» внутри редактора объекта.
 * Первый образ (индекс 0) автоматически показывается в сцене, симуляторе и APK.
 */
@Composable
fun ObjectLooksTab(
    looks: List<ObjectLook>,
    objectDir: File?,
    isLandscape: Boolean,
    refreshTick: Int,
    onSetFirst: (ObjectLook) -> Unit,
    onRename: (ObjectLook, String) -> Unit,
    onDelete: (ObjectLook) -> Unit,
    modifier: Modifier = Modifier,
    is3d: Boolean = false,
    modelNamesById: Map<String, String> = emptyMap()
) {
    val context = LocalContext.current
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val cardBg = Color(0xFF383838)
    val bgColor = Color(0xFF2C2C2C)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val accentGreen = Color(BrickCategory.LOOKS.colorHex)
    val dangerColor = Color(0xFFE07A7A)

    var selectedLook by remember { mutableStateOf<ObjectLook?>(null) }
    var renamingLook by remember { mutableStateOf<ObjectLook?>(null) }

    selectedLook?.let { look ->
        val isFirst = looks.firstOrNull()?.id == look.id
        AlertDialog(
            onDismissRequest = { selectedLook = null },
            containerColor = cardBg,
            title = {
                Text(
                    text = look.name,
                    color = textPrimary,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isFirst) {
                        LookActionRow(
                            label = LanguageManager.get("looks_set_first"),
                            bgColor = accentGreen.copy(alpha = 0.22f),
                            borderColor = accentGreen.copy(alpha = 0.7f),
                            textColor = textPrimary,
                            bodyFont = bodyFont,
                            modifier = Modifier.testTag("look_action_set_first")
                        ) {
                            selectedLook = null
                            onSetFirst(look)
                        }
                    }
                    LookActionRow(
                        label = LanguageManager.get("action_rename"),
                        bgColor = bgColor,
                        borderColor = borderColor,
                        textColor = textPrimary,
                        bodyFont = bodyFont,
                        modifier = Modifier.testTag("look_action_rename")
                    ) {
                        selectedLook = null
                        renamingLook = look
                    }
                    LookActionRow(
                        label = LanguageManager.get("action_delete"),
                        bgColor = bgColor,
                        borderColor = dangerColor.copy(alpha = 0.6f),
                        textColor = dangerColor,
                        bodyFont = bodyFont,
                        modifier = Modifier.testTag("look_action_delete")
                    ) {
                        selectedLook = null
                        onDelete(look)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedLook = null }) {
                    Text(LanguageManager.get("close"), color = textSecondary, fontFamily = bodyFont)
                }
            }
        )
    }

    renamingLook?.let { look ->
        var text by remember(look.id) { mutableStateOf(look.name) }
        AlertDialog(
            onDismissRequest = { renamingLook = null },
            containerColor = cardBg,
            title = {
                Text(LanguageManager.get("rename_title"), color = textPrimary, fontFamily = titleFont)
            },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = textPrimary,
                        unfocusedTextColor = textPrimary,
                        focusedBorderColor = textPrimary,
                        unfocusedBorderColor = borderColor,
                        cursorColor = textPrimary
                    ),
                    modifier = Modifier.testTag("look_rename_input")
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        val newName = text.trim()
                        renamingLook = null
                        onRename(look, newName)
                    },
                    modifier = Modifier.testTag("look_rename_save")
                ) {
                    Text(
                        LanguageManager.get("save"),
                        color = if (text.isNotBlank()) textPrimary else textSecondary,
                        fontFamily = bodyFont
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingLook = null }) {
                    Text(LanguageManager.get("cancel"), color = textSecondary, fontFamily = bodyFont)
                }
            }
        )
    }

    Box(modifier = modifier) {
        if (looks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = LanguageManager.get("looks_empty"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = bodyFont,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = LanguageManager.get(if (is3d) "looks_3d_empty_hint" else "looks_empty_hint"),
                    color = textSecondary,
                    fontSize = 13.sp,
                    fontFamily = bodyFont,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = if (isLandscape) GridCells.Adaptive(minSize = 130.dp) else GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(looks, key = { _, look -> look.id }) { index, look ->
                    val isPrimary = index == 0
                    val file = objectDir?.let { look.file(it) }
                    val fileExists = file?.exists() == true
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.95f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .border(
                                width = if (isPrimary) 2.dp else 1.dp,
                                color = if (isPrimary) accentGreen else borderColor,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { selectedLook = look }
                            .testTag("look_card_$index")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (look.isModel || is3d) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize().padding(8.dp)
                                    ) {
                                        CubeIcon(modifier = Modifier.size(56.dp))
                                        val modelLabel = if (look.modelId == "__own__") {
                                            "3D"
                                        } else {
                                            modelNamesById[look.modelId] ?: "3D"
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = modelLabel,
                                            color = textSecondary,
                                            fontSize = 11.sp,
                                            fontFamily = bodyFont,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else if (fileExists && file != null) {
                                    Image(
                                        painter = rememberAsyncImagePainter(
                                            model = ImageRequest.Builder(context)
                                                .data(file)
                                                .memoryCacheKey("${file.absolutePath}|${file.lastModified()}|$refreshTick")
                                                .crossfade(true)
                                                .build()
                                        ),
                                        contentDescription = look.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Image(
                                        painter = painterResource(id = R.drawable.defscene),
                                        contentDescription = look.name,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = look.name,
                                    color = textPrimary,
                                    fontSize = 14.sp,
                                    fontFamily = titleFont,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Значок номера / «Основной» на первом образе
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isPrimary) accentGreen else Color(0xCC2C2C2C))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (isPrimary) LanguageManager.get("looks_primary_badge") else "${index + 1}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontFamily = bodyFont
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LookActionRow(
    label: String,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    bodyFont: FontFamily,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 15.sp,
            fontFamily = bodyFont
        )
    }
}

/** Диалог добавления нового образа (из галереи или из спрайтов сцены). */
@Composable
fun LookAddChoiceDialog(
    onFromGallery: () -> Unit,
    onFromSprites: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val cardBg = Color(0xFF383838)
    val bgColor = Color(0xFF2C2C2C)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val accentGreen = Color(BrickCategory.LOOKS.colorHex)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cardBg,
        title = {
            Text(
                text = LanguageManager.get("looks_add_title"),
                color = textPrimary,
                fontSize = 19.sp,
                fontFamily = titleFont
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LookActionRow(
                    label = LanguageManager.get("looks_from_gallery"),
                    bgColor = accentGreen.copy(alpha = 0.22f),
                    borderColor = accentGreen.copy(alpha = 0.7f),
                    textColor = textPrimary,
                    bodyFont = bodyFont,
                    modifier = Modifier.testTag("look_add_gallery"),
                    onClick = onFromGallery
                )
                LookActionRow(
                    label = LanguageManager.get("looks_from_sprites"),
                    bgColor = bgColor,
                    borderColor = borderColor,
                    textColor = textPrimary,
                    bodyFont = bodyFont,
                    modifier = Modifier.testTag("look_add_sprites"),
                    onClick = onFromSprites
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(LanguageManager.get("cancel"), color = textSecondary, fontFamily = bodyFont)
            }
        }
    )
}
