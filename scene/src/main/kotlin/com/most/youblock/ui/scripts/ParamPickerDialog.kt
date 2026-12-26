package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.most.youblock.common.R

/** Доступные ресурсы сцены/объекта для меню выбора параметров блоков. */
data class ScriptPickerData(
    val sounds: List<String> = emptyList(),
    val fonts: List<String> = emptyList(),
    val looks: List<String> = emptyList(),
    val scenes: List<String> = emptyList(),
    val models: List<String> = emptyList(),
    val videos: List<String> = emptyList(),
    val objects: List<String> = emptyList(),
    val variables: List<String> = emptyList(),
    val onCreateVariable: (String) -> Unit = {}
)

private val PickerBg = Color(0xFF232527)
private val PickerSurface = Color(0xFF2F3236)
private val PickerElevated = Color(0xFF3A3E43)
private val PickerBorder = Color(0xFF4A4F56)
private val PickerTextPrimary = Color(0xFFE8EAE3)
private val PickerTextSecondary = Color(0xFF9499A0)

/**
 * Полноэкранный современный селектор параметров (переменные + создание, звуки,
 * шрифты, образы, сцены, 3D-модели, видео, режимы) с поиском и цветовыми акцентами.
 */
@Composable
fun ParamPickerDialog(
    paramDef: BrickParamDef,
    currentValue: String,
    isEn: Boolean,
    pickerData: ScriptPickerData,
    onPick: (String) -> Unit,
    onOpenFormula: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    val accentColor = remember(paramDef.type) {
        when (paramDef.type) {
            BrickParamType.VARIABLE -> Color(BrickCategory.DATA.colorHex)
            BrickParamType.SOUND -> Color(BrickCategory.SOUND.colorHex)
            BrickParamType.LOOK -> Color(BrickCategory.LOOKS.colorHex)
            BrickParamType.FONT -> Color(0xFF6B8FD4)
            BrickParamType.SCENE -> Color(BrickCategory.CONTROL.colorHex)
            BrickParamType.MODEL -> Color(BrickCategory.THREE_D.colorHex)
            BrickParamType.VIDEO -> Color(BrickCategory.VIDEO.colorHex)
            BrickParamType.OBJECT -> Color(BrickCategory.THREE_D.colorHex)
            else -> Color(BrickCategory.MOTION.colorHex)
        }
    }

    val defaultFontLabel = if (isEn) "Default" else "По умолчанию"
    val allItems: List<String> = remember(paramDef, pickerData, isEn) {
        when (paramDef.type) {
            BrickParamType.SOUND -> pickerData.sounds
            BrickParamType.VARIABLE -> pickerData.variables
            BrickParamType.FONT -> (listOf(defaultFontLabel) + pickerData.fonts).distinct()
            BrickParamType.LOOK -> pickerData.looks
            BrickParamType.SCENE -> pickerData.scenes
            BrickParamType.MODEL -> pickerData.models
            BrickParamType.VIDEO -> pickerData.videos
            BrickParamType.OBJECT -> pickerData.objects
            BrickParamType.CHOICE -> paramDef.choices(isEn)
            else -> emptyList()
        }
    }

    val emptyHint = when (paramDef.type) {
        BrickParamType.SOUND -> LanguageManager.get("picker_empty_sounds")
        BrickParamType.VARIABLE -> LanguageManager.get("picker_empty_vars")
        BrickParamType.LOOK -> LanguageManager.get("picker_empty_looks")
        BrickParamType.SCENE -> LanguageManager.get("picker_empty_scenes")
        BrickParamType.MODEL -> LanguageManager.get("picker_empty_models")
        BrickParamType.VIDEO -> LanguageManager.get("picker_empty_videos")
        BrickParamType.OBJECT -> LanguageManager.get("picker_empty_objects")
        else -> LanguageManager.get("picker_empty_generic")
    }

    var searchQuery by remember { mutableStateOf("") }
    var newVarName by remember { mutableStateOf("") }
    var creatingVar by remember { mutableStateOf(false) }

    val filteredItems = remember(allItems, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) allItems else allItems.filter { it.contains(q, ignoreCase = true) }
    }

    val typeBadgeLetter = when (paramDef.type) {
        BrickParamType.VARIABLE -> "V"
        BrickParamType.SOUND -> "♪"
        BrickParamType.FONT -> "Aa"
        BrickParamType.LOOK -> "IMG"
        BrickParamType.SCENE -> "S"
        BrickParamType.MODEL -> "3D"
        BrickParamType.VIDEO -> "▶"
        BrickParamType.OBJECT -> "OBJ"
        else -> "•"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(PickerBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // ---------- Верхняя шапка ----------
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PickerSurface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(PickerElevated)
                        .border(1.dp, PickerBorder, CircleShape)
                        .clickable { onDismiss() }
                        .testTag("picker_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val s = 2.dp.toPx()
                        val cap = StrokeCap.Round
                        drawLine(PickerTextPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.12f, size.height / 2), s, cap)
                        drawLine(PickerTextPrimary, Offset(size.width * 0.12f, size.height / 2), Offset(size.width * 0.42f, size.height * 0.14f), s, cap)
                        drawLine(PickerTextPrimary, Offset(size.width * 0.12f, size.height / 2), Offset(size.width * 0.42f, size.height * 0.86f), s, cap)
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = typeBadgeLetter,
                        color = Color.White,
                        fontSize = if (typeBadgeLetter.length > 2) 10.sp else 14.sp,
                        fontFamily = titleFont
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = paramDef.label(isEn),
                        color = PickerTextPrimary,
                        fontSize = 20.sp,
                        fontFamily = titleFont,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${allItems.size}",
                        color = PickerTextSecondary,
                        fontSize = 12.sp,
                        fontFamily = bodyFont
                    )
                }

                if (onOpenFormula != null && paramDef.type != BrickParamType.CHOICE) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(BrickCategory.MOTION.colorHex))
                            .clickable { onOpenFormula() }
                            .padding(horizontal = 14.dp)
                            .testTag("picker_open_formula"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("f(x)", color = Color.White, fontSize = 13.sp, fontFamily = titleFont)
                    }
                }
            }

            // Тонкая акцентная линия под шапкой
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(accentColor.copy(alpha = 0.7f))
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Поиск (когда элементов > 4)
                if (allItems.size > 4) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = LanguageManager.get("picker_search"),
                                color = PickerTextSecondary,
                                fontFamily = bodyFont,
                                fontSize = 14.sp
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("picker_search_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = PickerTextPrimary,
                            unfocusedTextColor = PickerTextPrimary,
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = PickerBorder,
                            cursorColor = accentColor,
                            focusedContainerColor = PickerSurface,
                            unfocusedContainerColor = PickerSurface
                        )
                    )
                }

                // Карточка создания новой переменной
                if (paramDef.type == BrickParamType.VARIABLE) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (creatingVar) {
                            OutlinedTextField(
                                value = newVarName,
                                onValueChange = { newVarName = it },
                                singleLine = true,
                                placeholder = {
                                    Text(
                                        text = LanguageManager.get("picker_new_var_placeholder"),
                                        color = PickerTextSecondary,
                                        fontFamily = bodyFont,
                                        fontSize = 14.sp
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("picker_new_var_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = PickerTextPrimary,
                                    unfocusedTextColor = PickerTextPrimary,
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = PickerBorder,
                                    cursorColor = accentColor,
                                    focusedContainerColor = PickerBg,
                                    unfocusedContainerColor = PickerBg
                                )
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PickerSurface)
                                        .border(1.dp, PickerBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            creatingVar = false
                                            newVarName = ""
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = LanguageManager.get("cancel"),
                                        color = PickerTextSecondary,
                                        fontSize = 14.sp,
                                        fontFamily = bodyFont
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (newVarName.isNotBlank()) accentColor else PickerElevated)
                                        .clickable(enabled = newVarName.isNotBlank()) {
                                            val clean = newVarName.trim()
                                            pickerData.onCreateVariable(clean)
                                            onPick(clean)
                                        }
                                        .testTag("picker_create_var_confirm"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = LanguageManager.get("create"),
                                        color = if (newVarName.isNotBlank()) Color.White else PickerTextSecondary,
                                        fontSize = 14.sp,
                                        fontFamily = bodyFont
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { creatingVar = true }
                                    .testTag("picker_create_var_button"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("+", color = Color.White, fontSize = 20.sp, fontFamily = titleFont)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = LanguageManager.get("picker_create_var"),
                                    color = PickerTextPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = titleFont,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Список вариантов
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (filteredItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(PickerSurface)
                                .border(1.dp, PickerBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 20.dp, vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = emptyHint,
                                color = PickerTextSecondary,
                                fontSize = 14.sp,
                                fontFamily = bodyFont,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        for (item in filteredItems) {
                            val selected = item.equals(currentValue, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accentColor.copy(alpha = 0.22f) else PickerSurface)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) accentColor else PickerBorder,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onPick(item) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Цветной индикатор / иконка слева
                                Box(
                                    modifier = Modifier
                                        .size(8.dp, 28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(if (selected) accentColor else accentColor.copy(alpha = 0.4f))
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = item,
                                    color = PickerTextPrimary,
                                    fontSize = 16.sp,
                                    fontFamily = if (selected) titleFont else bodyFont,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                // Радио-кружок / галочка
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) accentColor else Color.Transparent)
                                        .border(
                                            width = 2.dp,
                                            color = if (selected) accentColor else PickerBorder,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Text("✓", color = Color.White, fontSize = 14.sp, fontFamily = titleFont)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

fun BrickParamType.usesMiniPicker(): Boolean =
    this == BrickParamType.SOUND ||
        this == BrickParamType.VARIABLE ||
        this == BrickParamType.FONT ||
        this == BrickParamType.LOOK ||
        this == BrickParamType.SCENE ||
        this == BrickParamType.MODEL ||
        this == BrickParamType.VIDEO ||
        this == BrickParamType.OBJECT ||
        this == BrickParamType.CHOICE
