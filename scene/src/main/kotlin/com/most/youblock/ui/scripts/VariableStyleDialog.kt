package com.most.youblock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.most.youblock.common.R
import kotlin.math.roundToInt

private val VarStyleBg = Color(0xFF2C2C2C)
private val VarStyleCard = Color(0xFF383838)
private val VarStylePreviewBg = Color(0xFF212428)
private val VarStyleBorder = Color(0xFF4A4A4A)
private val VarStyleTextPrimary = Color(0xFFE4E6DE)
private val VarStyleTextSecondary = Color(0xFF8E928D)
private val VarStyleAccent = Color(BrickCategory.DATA.colorHex)

private val QuickSwatches = listOf(
    "#FFFFFF", "#000000", "#FF4B55", "#24C04A", "#1E9BFF",
    "#FFE600", "#FF9800", "#E040FB", "#00E5FF", "#9E9E9E"
)

private fun parseColorHex(hex: String, fallback: Color = Color(0xFFE4E6DE)): Color {
    return try {
        val clean = hex.trim().removePrefix("#").uppercase()
        when (clean.length) {
            6 -> Color(android.graphics.Color.parseColor("#$clean"))
            8 -> Color(android.graphics.Color.parseColor("#$clean"))
            else -> fallback
        }
    } catch (_: Throwable) {
        fallback
    }
}

private fun normalizeHex6(raw: String): String {
    val clean = raw.trim().removePrefix("#").filter { it.isDigit() || it.lowercaseChar() in 'a'..'f' }.uppercase()
    return when {
        clean.length >= 6 -> "#${clean.substring(0, 6)}"
        clean.length == 3 -> "#${clean[0]}${clean[0]}${clean[1]}${clean[1]}${clean[2]}${clean[2]}"
        else -> "#E4E6DE"
    }
}

/**
 * Модальный редактор стиля переменной (размер, выравнивание, цвет, непрозрачность)
 * в единой тёмной палитре YouBlock.
 */
@Composable
fun VariableStyleDialog(
    isEn: Boolean,
    initialSample: String = "555",
    initialSize: Int = 28,
    initialAlign: String = "center",
    initialColorHex: String = "#E4E6DE",
    initialOpacity: Int = 100,
    dialogTitle: String? = null,
    onConfirm: (sizePx: Int, align: String, colorHex: String, opacityPct: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    var sampleText by remember { mutableStateOf(initialSample.ifBlank { "555" }) }
    var fontSize by remember { mutableFloatStateOf(initialSize.coerceIn(12, 140).toFloat()) }
    var align by remember {
        mutableStateOf(
            when (initialAlign.trim().lowercase()) {
                "left", "right", "center" -> initialAlign.trim().lowercase()
                else -> "center"
            }
        )
    }
    var colorHex by remember { mutableStateOf(normalizeHex6(initialColorHex)) }
    var opacity by remember { mutableFloatStateOf(initialOpacity.coerceIn(0, 100).toFloat()) }

    var showSizeInput by remember { mutableStateOf(false) }
    var showOpacityInput by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }

    val previewColor = remember(colorHex, opacity) {
        parseColorHex(colorHex).copy(alpha = (opacity / 100f).coerceIn(0f, 1f))
    }

    if (showSizeInput) {
        NumericBadgeDialog(
            title = if (isEn) "Font size (px)" else "Размер шрифта (px)",
            initialValue = fontSize.roundToInt(),
            min = 12,
            max = 140,
            isEn = isEn,
            titleFont = titleFont,
            bodyFont = bodyFont,
            onConfirm = {
                fontSize = it.toFloat()
                showSizeInput = false
            },
            onDismiss = { showSizeInput = false }
        )
    }

    if (showOpacityInput) {
        NumericBadgeDialog(
            title = if (isEn) "Opacity (%)" else "Непрозрачность (%)",
            initialValue = opacity.roundToInt(),
            min = 0,
            max = 100,
            isEn = isEn,
            titleFont = titleFont,
            bodyFont = bodyFont,
            onConfirm = {
                opacity = it.toFloat()
                showOpacityInput = false
            },
            onDismiss = { showOpacityInput = false }
        )
    }

    if (showColorPicker) {
        VarColorPickerDialog(
            initialHex = colorHex,
            isEn = isEn,
            titleFont = titleFont,
            bodyFont = bodyFont,
            onConfirm = { hex ->
                colorHex = hex
                showColorPicker = false
            },
            onDismiss = { showColorPicker = false }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = VarStyleBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, VarStyleBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Шапка: иконка + заголовок + Отмена / Готово
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SlidersGlyph(color = VarStyleAccent, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = dialogTitle ?: if (isEn) "Variable style" else "Стиль переменной",
                        color = VarStyleTextPrimary,
                        fontSize = 18.sp,
                        fontFamily = titleFont,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("var_style_cancel")
                    ) {
                        Text(
                            text = if (isEn) "Cancel" else "Отмена",
                            color = VarStyleTextSecondary,
                            fontSize = 14.sp,
                            fontFamily = bodyFont
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(VarStyleAccent)
                            .clickable {
                                onConfirm(
                                    fontSize.roundToInt().coerceIn(12, 140),
                                    align,
                                    colorHex,
                                    opacity.roundToInt().coerceIn(0, 100)
                                )
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("var_style_done"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isEn) "Done" else "Готово",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontFamily = bodyFont
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Окно живого превью
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 128.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(VarStylePreviewBg)
                            .border(1.dp, VarStyleBorder, RoundedCornerShape(18.dp))
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        contentAlignment = when (align) {
                            "left" -> Alignment.CenterStart
                            "right" -> Alignment.CenterEnd
                            else -> Alignment.Center
                        }
                    ) {
                        Text(
                            text = sampleText.ifEmpty { "0" },
                            color = previewColor,
                            fontSize = (fontSize * 0.68f).coerceIn(12f, 76f).sp,
                            fontFamily = titleFont,
                            textAlign = when (align) {
                                "left" -> TextAlign.Start
                                "right" -> TextAlign.End
                                else -> TextAlign.Center
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Пример значения в превью
                    OutlinedTextField(
                        value = sampleText,
                        onValueChange = { sampleText = it },
                        singleLine = true,
                        label = {
                            Text(
                                text = if (isEn) "Preview sample value" else "Пример значения в превью",
                                fontFamily = bodyFont,
                                fontSize = 13.sp
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("var_style_sample"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = VarStyleTextPrimary,
                            unfocusedTextColor = VarStyleTextPrimary,
                            focusedBorderColor = VarStyleAccent,
                            unfocusedBorderColor = VarStyleBorder,
                            focusedLabelColor = VarStyleTextPrimary,
                            unfocusedLabelColor = VarStyleTextSecondary,
                            cursorColor = VarStyleTextPrimary,
                            focusedContainerColor = VarStyleBg,
                            unfocusedContainerColor = VarStyleBg
                        )
                    )

                    // Карточка 1: Размер и выравнивание
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(VarStyleCard)
                            .border(1.dp, VarStyleBorder, RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "tT",
                                color = VarStyleAccent,
                                fontSize = 17.sp,
                                fontFamily = titleFont
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isEn) "Size and alignment" else "Размер и выравнивание",
                                color = VarStyleTextPrimary,
                                fontSize = 16.sp,
                                fontFamily = titleFont
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEn) "Font size" else "Размер шрифта",
                                color = VarStyleTextPrimary,
                                fontSize = 14.sp,
                                fontFamily = bodyFont,
                                modifier = Modifier.weight(1f)
                            )
                            EditableValuePill(
                                label = "${fontSize.roundToInt()} px",
                                bodyFont = bodyFont,
                                onClick = { showSizeInput = true },
                                modifier = Modifier.testTag("var_style_size_badge")
                            )
                        }

                        Slider(
                            value = fontSize,
                            onValueChange = { fontSize = it },
                            valueRange = 12f..140f,
                            colors = SliderDefaults.colors(
                                thumbColor = VarStyleTextPrimary,
                                activeTrackColor = VarStyleAccent,
                                inactiveTrackColor = VarStyleBg
                            ),
                            modifier = Modifier.testTag("var_style_size_slider")
                        )

                        Text(
                            text = if (isEn) "Alignment" else "Выравнивание",
                            color = VarStyleTextPrimary,
                            fontSize = 14.sp,
                            fontFamily = bodyFont
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .border(1.dp, VarStyleBorder, RoundedCornerShape(24.dp))
                        ) {
                            val options = listOf(
                                "left" to (if (isEn) "Left" else "Слева"),
                                "center" to (if (isEn) "Center" else "Центр"),
                                "right" to (if (isEn) "Right" else "Справа")
                            )
                            options.forEachIndexed { i, (key, label) ->
                                val selected = align == key
                                if (i > 0) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(48.dp)
                                            .background(VarStyleBorder)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .background(if (selected) VarStyleAccent.copy(alpha = 0.28f) else Color.Transparent)
                                        .clickable { align = key }
                                        .testTag("var_style_align_$key")
                                        .padding(horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Text(
                                            text = "✓ ",
                                            color = VarStyleTextPrimary,
                                            fontSize = 13.sp,
                                            fontFamily = bodyFont
                                        )
                                    }
                                    Text(
                                        text = label,
                                        color = if (selected) VarStyleTextPrimary else VarStyleTextSecondary,
                                        fontSize = 13.sp,
                                        fontFamily = bodyFont,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Карточка 2: Цвет и прозрачность
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(VarStyleCard)
                            .border(1.dp, VarStyleBorder, RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PaletteGlyph(color = VarStyleAccent, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isEn) "Color and opacity" else "Цвет и прозрачность",
                                color = VarStyleTextPrimary,
                                fontSize = 16.sp,
                                fontFamily = titleFont
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEn) "Base color" else "Основной цвет",
                                color = VarStyleTextPrimary,
                                fontSize = 14.sp,
                                fontFamily = bodyFont,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(VarStyleBg)
                                    .border(1.dp, VarStyleBorder, RoundedCornerShape(12.dp))
                                    .clickable { showColorPicker = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("var_style_color_badge"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(parseColorHex(colorHex))
                                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = colorHex,
                                    color = VarStyleTextPrimary,
                                    fontSize = 13.sp,
                                    fontFamily = bodyFont
                                )
                            }
                        }

                        // Быстрые круглые цвета
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (swatch in QuickSwatches) {
                                val isSel = colorHex.equals(swatch, ignoreCase = true)
                                val sc = parseColorHex(swatch)
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { colorHex = swatch }
                                        .testTag("var_style_swatch_${swatch.removePrefix("#")}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(sc)
                                            .border(
                                                width = if (isSel) 2.5.dp else 1.dp,
                                                color = if (isSel) VarStyleTextPrimary else Color.White.copy(alpha = 0.22f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEn) "Opacity" else "Непрозрачность",
                                color = VarStyleTextPrimary,
                                fontSize = 14.sp,
                                fontFamily = bodyFont,
                                modifier = Modifier.weight(1f)
                            )
                            EditableValuePill(
                                label = "${opacity.roundToInt()}%",
                                bodyFont = bodyFont,
                                onClick = { showOpacityInput = true },
                                modifier = Modifier.testTag("var_style_opacity_badge")
                            )
                        }

                        Slider(
                            value = opacity,
                            onValueChange = { opacity = it },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = VarStyleTextPrimary,
                                activeTrackColor = VarStyleAccent,
                                inactiveTrackColor = VarStyleBg
                            ),
                            modifier = Modifier.testTag("var_style_opacity_slider")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableValuePill(
    label: String,
    bodyFont: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(VarStyleBg)
            .border(1.dp, VarStyleBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = VarStyleTextPrimary,
            fontSize = 13.sp,
            fontFamily = bodyFont
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "✎",
            color = VarStyleTextSecondary,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun NumericBadgeDialog(
    title: String,
    initialValue: Int,
    min: Int,
    max: Int,
    isEn: Boolean,
    titleFont: FontFamily,
    bodyFont: FontFamily,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialValue.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VarStyleCard,
        title = { Text(title, color = VarStyleTextPrimary, fontFamily = titleFont, fontSize = 18.sp) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { raw -> text = raw.filter { it.isDigit() } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = VarStyleTextPrimary,
                    unfocusedTextColor = VarStyleTextPrimary,
                    focusedBorderColor = VarStyleAccent,
                    unfocusedBorderColor = VarStyleBorder,
                    cursorColor = VarStyleTextPrimary
                )
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = text.toIntOrNull()?.coerceIn(min, max) ?: initialValue
                onConfirm(parsed)
            }) {
                Text(if (isEn) "Apply" else "Применить", color = VarStyleTextPrimary, fontFamily = bodyFont)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isEn) "Cancel" else "Отмена", color = VarStyleTextSecondary, fontFamily = bodyFont)
            }
        }
    )
}

@Composable
private fun VarColorPickerDialog(
    initialHex: String,
    isEn: Boolean,
    titleFont: FontFamily,
    bodyFont: FontFamily,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val startColor = remember(initialHex) { parseColorHex(initialHex) }
    var r by remember { mutableFloatStateOf((startColor.red * 255f).roundToInt().toFloat()) }
    var g by remember { mutableFloatStateOf((startColor.green * 255f).roundToInt().toFloat()) }
    var b by remember { mutableFloatStateOf((startColor.blue * 255f).roundToInt().toFloat()) }
    var hexInput by remember { mutableStateOf(normalizeHex6(initialHex)) }

    fun syncHex() {
        hexInput = "#%02X%02X%02X".format(r.roundToInt(), g.roundToInt(), b.roundToInt())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VarStyleCard,
        title = {
            Text(
                text = if (isEn) "Pick color" else "Выбор цвета",
                color = VarStyleTextPrimary,
                fontFamily = titleFont,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(r.roundToInt(), g.roundToInt(), b.roundToInt()))
                        .border(1.dp, VarStyleBorder, RoundedCornerShape(12.dp))
                )
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        hexInput = raw
                        val clean = raw.trim().removePrefix("#")
                        if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                            val parsed = parseColorHex("#$clean")
                            r = (parsed.red * 255f).roundToInt().toFloat()
                            g = (parsed.green * 255f).roundToInt().toFloat()
                            b = (parsed.blue * 255f).roundToInt().toFloat()
                        }
                    },
                    singleLine = true,
                    label = { Text("HEX", fontFamily = bodyFont) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = VarStyleTextPrimary,
                        unfocusedTextColor = VarStyleTextPrimary,
                        focusedBorderColor = VarStyleAccent,
                        unfocusedBorderColor = VarStyleBorder,
                        cursorColor = VarStyleTextPrimary
                    )
                )
                Text("R: ${r.roundToInt()}", color = VarStyleTextPrimary, fontFamily = bodyFont, fontSize = 13.sp)
                Slider(
                    value = r,
                    onValueChange = { r = it; syncHex() },
                    valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFFF6B6B), activeTrackColor = Color(0xFFFF6B6B), inactiveTrackColor = VarStyleBg)
                )
                Text("G: ${g.roundToInt()}", color = VarStyleTextPrimary, fontFamily = bodyFont, fontSize = 13.sp)
                Slider(
                    value = g,
                    onValueChange = { g = it; syncHex() },
                    valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF56D364), activeTrackColor = Color(0xFF56D364), inactiveTrackColor = VarStyleBg)
                )
                Text("B: ${b.roundToInt()}", color = VarStyleTextPrimary, fontFamily = bodyFont, fontSize = 13.sp)
                Slider(
                    value = b,
                    onValueChange = { b = it; syncHex() },
                    valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF58A6FF), activeTrackColor = Color(0xFF58A6FF), inactiveTrackColor = VarStyleBg)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(normalizeHex6(hexInput)) }) {
                Text(if (isEn) "Apply" else "Применить", color = VarStyleTextPrimary, fontFamily = bodyFont)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isEn) "Cancel" else "Отмена", color = VarStyleTextSecondary, fontFamily = bodyFont)
            }
        }
    )
}

@Composable
private fun SlidersGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 2.dp.toPx()
        val y1 = size.height * 0.22f
        val y2 = size.height * 0.50f
        val y3 = size.height * 0.78f
        drawLine(color, Offset(0f, y1), Offset(size.width, y1), s, StrokeCap.Round)
        drawLine(color, Offset(0f, y2), Offset(size.width, y2), s, StrokeCap.Round)
        drawLine(color, Offset(0f, y3), Offset(size.width, y3), s, StrokeCap.Round)
        drawCircle(VarStyleBg, 3.dp.toPx(), Offset(size.width * 0.30f, y1))
        drawCircle(color, 2.8.dp.toPx(), Offset(size.width * 0.30f, y1), style = Stroke(width = s))
        drawCircle(VarStyleBg, 3.dp.toPx(), Offset(size.width * 0.70f, y2))
        drawCircle(color, 2.8.dp.toPx(), Offset(size.width * 0.70f, y2), style = Stroke(width = s))
        drawCircle(VarStyleBg, 3.dp.toPx(), Offset(size.width * 0.42f, y3))
        drawCircle(color, 2.8.dp.toPx(), Offset(size.width * 0.42f, y3), style = Stroke(width = s))
    }
}

@Composable
private fun PaletteGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 1.6.dp.toPx()
        drawCircle(color = color, radius = minOf(size.width, size.height) * 0.44f, style = Stroke(width = s, join = StrokeJoin.Round))
        drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(size.width * 0.35f, size.height * 0.38f))
        drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(size.width * 0.62f, size.height * 0.32f))
        drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(size.width * 0.68f, size.height * 0.58f))
        drawCircle(color = color, radius = 1.6.dp.toPx(), center = Offset(size.width * 0.42f, size.height * 0.68f))
    }
}
