package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.most.youblock.common.R
import kotlinx.coroutines.delay
import java.io.File

/**
 * Вкладка «Образы» в виде вертикального списка с перетаскиванием по зажатию.
 * Отдельной сущности «основной образ» нет: первый элемент списка всегда используется автоматически.
 */
@Composable
fun ObjectLooksTab(
    looks: List<ObjectLook>,
    objectDir: File?,
    isLandscape: Boolean,
    refreshTick: Int,
    onReorder: (List<ObjectLook>) -> Unit,
    onRename: (ObjectLook, String) -> Unit,
    onDelete: (ObjectLook) -> Unit,
    modifier: Modifier = Modifier,
    is3d: Boolean = false,
    modelNamesById: Map<String, String> = emptyMap()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    val cardBg = Color(0xFF383838)
    val bgColor = Color(0xFF2C2C2C)
    val borderColor = Color(0xFF4A4A4A)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF8E928D)
    val insertAccent = Color(BrickCategory.LOOKS.colorHex)
    val dangerColor = Color(0xFFE07A7A)

    var renamingLook by remember { mutableStateOf<ObjectLook?>(null) }

    // Состояние drag-and-drop перетаскивания образов с подсветкой места вставки
    var draggingLookId by remember { mutableStateOf<String?>(null) }
    var dragOriginIndex by remember { mutableIntStateOf(-1) }
    var dragPointerY by remember { mutableFloatStateOf(0f) }
    var dragGrabOffsetY by remember { mutableFloatStateOf(0f) }
    var dragAccumDeltaY by remember { mutableFloatStateOf(0f) }
    var dropInsertIndex by remember { mutableIntStateOf(-1) }
    var autoScrollAmount by remember { mutableFloatStateOf(0f) }

    val looksRef by rememberUpdatedState(looks)
    val onReorderRef by rememberUpdatedState(onReorder)

    LaunchedEffect(draggingLookId, autoScrollAmount) {
        if (draggingLookId != null && autoScrollAmount != 0f) {
            while (draggingLookId != null && autoScrollAmount != 0f) {
                listState.scrollBy(autoScrollAmount)
                delay(16L)
            }
        }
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
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startOffset ->
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                                    startOffset.y.toInt() in info.offset..(info.offset + info.size)
                                } ?: return@detectDragGesturesAfterLongPress
                                val item = looksRef.getOrNull(hit.index) ?: return@detectDragGesturesAfterLongPress
                                draggingLookId = item.id
                                dragOriginIndex = hit.index
                                dragPointerY = startOffset.y
                                dragGrabOffsetY = (startOffset.y - hit.offset).coerceIn(0f, hit.size.toFloat())
                                dragAccumDeltaY = 0f
                                dropInsertIndex = hit.index
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { change, dragAmount ->
                                if (draggingLookId == null) return@detectDragGesturesAfterLongPress
                                change.consume()
                                dragPointerY = change.position.y
                                dragAccumDeltaY += dragAmount.y

                                val vh = listState.layoutInfo.viewportEndOffset.toFloat()
                                val edge = with(density) { 56.dp.toPx() }
                                autoScrollAmount = when {
                                    dragPointerY < edge -> -10f
                                    dragPointerY > vh - edge -> 10f
                                    else -> 0f
                                }

                                val visible = listState.layoutInfo.visibleItemsInfo
                                if (visible.isNotEmpty()) {
                                    var insertIdx = visible.last().index + 1
                                    for (info in visible) {
                                        val mid = info.offset + info.size * 0.5f
                                        if (dragPointerY < mid) {
                                            insertIdx = info.index
                                            break
                                        }
                                    }
                                    val clamped = insertIdx.coerceIn(0, looksRef.size)
                                    if (clamped != dropInsertIndex) {
                                        dropInsertIndex = clamped
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                            onDragEnd = {
                                val currentList = looksRef
                                val from = dragOriginIndex
                                val rawInsert = dropInsertIndex
                                val activeId = draggingLookId
                                draggingLookId = null
                                dragOriginIndex = -1
                                dragPointerY = 0f
                                dragGrabOffsetY = 0f
                                dragAccumDeltaY = 0f
                                dropInsertIndex = -1
                                autoScrollAmount = 0f

                                if (activeId != null && from in currentList.indices && rawInsert >= 0) {
                                    val target = if (rawInsert > from) rawInsert - 1 else rawInsert
                                    val clampedTarget = target.coerceIn(0, currentList.lastIndex)
                                    if (clampedTarget != from) {
                                        val updated = currentList.toMutableList()
                                        val moved = updated.removeAt(from)
                                        updated.add(clampedTarget, moved)
                                        onReorderRef(updated)
                                    }
                                }
                            },
                            onDragCancel = {
                                draggingLookId = null
                                dragOriginIndex = -1
                                dragPointerY = 0f
                                dragGrabOffsetY = 0f
                                dragAccumDeltaY = 0f
                                dropInsertIndex = -1
                                autoScrollAmount = 0f
                            }
                        )
                    },
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(looks, key = { _, look -> look.id }) { index, look ->
                    val isDragging = draggingLookId == look.id
                    val showInsertBefore = draggingLookId != null &&
                        dropInsertIndex == index &&
                        dropInsertIndex != dragOriginIndex &&
                        dropInsertIndex != dragOriginIndex + 1
                    val showInsertAfter = draggingLookId != null &&
                        index == looks.lastIndex &&
                        dropInsertIndex == looks.size &&
                        dragOriginIndex != looks.lastIndex

                    val file = objectDir?.let { look.file(it) }
                    val fileExists = file?.exists() == true

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 100f else 0f)
                    ) {
                        if (showInsertBefore) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(insertAccent)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 76.dp)
                                .graphicsLayer {
                                    if (isDragging) {
                                        val headInfo = listState.layoutInfo.visibleItemsInfo
                                            .firstOrNull { it.key == look.id }
                                        translationY = if (headInfo != null) {
                                            (dragPointerY - dragGrabOffsetY) - headInfo.offset
                                        } else {
                                            dragAccumDeltaY
                                        }
                                        scaleX = 1.02f
                                        scaleY = 1.02f
                                        alpha = 0.94f
                                    }
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(
                                    width = if (isDragging) 2.dp else 1.dp,
                                    color = if (isDragging) insertAccent else borderColor,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                .testTag("look_card_$index"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Ручка перетаскивания (долгое нажатие в любом месте строки меняет порядок)
                            Canvas(
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(width = 14.dp, height = 22.dp)
                            ) {
                                val c = textSecondary.copy(alpha = 0.7f)
                                val dotR = 1.6.dp.toPx()
                                val cols = listOf(size.width * 0.25f, size.width * 0.75f)
                                val rows = listOf(size.height * 0.2f, size.height * 0.5f, size.height * 0.8f)
                                for (ry in rows) {
                                    for (cx in cols) {
                                        drawCircle(color = c, radius = dotR, center = Offset(cx, ry))
                                    }
                                }
                            }

                            // Превью образа
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .border(1.dp, borderColor, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (look.primitive.isNotBlank()) {
                                    PrimitiveShapeIcon(shape = look.primitive, modifier = Modifier.size(34.dp))
                                } else if (look.isModel || is3d) {
                                    CubeIcon(modifier = Modifier.size(34.dp))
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

                            Spacer(modifier = Modifier.width(12.dp))

                            // Название образа (+ имя 3D модели или примитива)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = look.name,
                                    color = textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = titleFont,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (look.isModel || is3d) {
                                    val modelLabel = when {
                                        look.primitive.isNotBlank() -> LanguageManager.get(
                                            when (look.primitive.lowercase()) {
                                                "circle" -> "shape_name_circle"
                                                "triangle" -> "shape_name_triangle"
                                                "cylinder" -> "shape_name_cylinder"
                                                else -> "shape_name_square"
                                            }
                                        )
                                        look.modelId == "__own__" -> "3D"
                                        else -> modelNamesById[look.modelId] ?: "3D"
                                    }
                                    Text(
                                        text = modelLabel,
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = bodyFont,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Кнопка переименования (48.dp)
                            IconButton(
                                onClick = { renamingLook = look },
                                modifier = Modifier.testTag("look_action_rename_$index")
                            ) {
                                EditPencilIcon(
                                    color = textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            // Кнопка удаления (48.dp)
                            IconButton(
                                onClick = { onDelete(look) },
                                modifier = Modifier.testTag("look_action_delete_$index")
                            ) {
                                TrashBinIcon(
                                    color = dangerColor,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        if (showInsertAfter) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(insertAccent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPencilIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 1.8.dp.toPx()
        val p = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.84f)
            lineTo(size.width * 0.24f, size.height * 0.58f)
            lineTo(size.width * 0.68f, size.height * 0.14f)
            lineTo(size.width * 0.86f, size.height * 0.32f)
            lineTo(size.width * 0.42f, size.height * 0.76f)
            close()
        }
        drawPath(p, color, style = Stroke(width = s, join = StrokeJoin.Round))
        drawLine(color, Offset(size.width * 0.58f, size.height * 0.24f), Offset(size.width * 0.76f, size.height * 0.42f), s, StrokeCap.Round)
    }
}

@Composable
private fun TrashBinIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 1.8.dp.toPx()
        drawLine(color, Offset(size.width * 0.18f, size.height * 0.26f), Offset(size.width * 0.82f, size.height * 0.26f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.36f, size.height * 0.14f), Offset(size.width * 0.64f, size.height * 0.14f), s, StrokeCap.Round)
        val body = Path().apply {
            moveTo(size.width * 0.26f, size.height * 0.26f)
            lineTo(size.width * 0.31f, size.height * 0.86f)
            lineTo(size.width * 0.69f, size.height * 0.86f)
            lineTo(size.width * 0.74f, size.height * 0.26f)
        }
        drawPath(body, color, style = Stroke(width = s, join = StrokeJoin.Round))
        drawLine(color, Offset(size.width * 0.44f, size.height * 0.42f), Offset(size.width * 0.44f, size.height * 0.72f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.56f, size.height * 0.42f), Offset(size.width * 0.56f, size.height * 0.72f), s, StrokeCap.Round)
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
