package com.most.youblock

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.most.youblock.common.R

private val FormulaBg = Color(0xFF2C2C2C)
private val FormulaCard = Color(0xFF383838)
private val FormulaKey = Color(0xFF42454A)
private val FormulaOpKey = Color(0xFF323944)
private val FormulaBorder = Color(0xFF4A4A4A)
private val FormulaTextPrimary = Color(0xFFE4E6DE)
private val FormulaTextSecondary = Color(0xFF8E928D)
private val FormulaWarn = Color(0xFFE0A458)

private enum class FormulaTab(val tag: String) {
    NUMBERS("numbers"),
    FUNCTIONS("functions"),
    DATA("data"),
    TEXT("text")
}

/**
 * Полноэкранный редактор формул в стиле Pocket Code:
 * вкладки чисел/операторов, функций f(x), переменных/свойств объекта и текста.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormulaEditorDialog(
    title: String,
    initialValue: String,
    isEn: Boolean,
    variables: List<String>,
    choices: List<String> = emptyList(),
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    var showRgb by remember { mutableStateOf(false) }
    var field by remember(initialValue) {
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(initialValue.length)
            )
        )
    }
    var activeTab by remember { mutableStateOf(FormulaTab.NUMBERS) }

    val parensBalanced = remember(field.text) {
        var depth = 0
        for (c in field.text) {
            if (c == '(') depth++
            else if (c == ')') {
                depth--
                if (depth < 0) return@remember false
            }
        }
        depth == 0
    }

    fun insertToken(token: String, cursorOffsetBack: Int = 0) {
        val text = field.text
        val start = field.selection.min.coerceIn(0, text.length)
        val end = field.selection.max.coerceIn(0, text.length)
        val updated = text.substring(0, start) + token + text.substring(end)
        val newCursor = (start + token.length - cursorOffsetBack).coerceIn(0, updated.length)
        field = TextFieldValue(updated, TextRange(newCursor))
    }

    if (showRgb) {
        RgbColorDialog(
            isEn = isEn,
            onDismiss = { showRgb = false },
            onInsert = { hex ->
                insertToken(hex)
                showRgb = false
            }
        )
    }

    fun backspace() {
        val text = field.text
        val start = field.selection.min.coerceIn(0, text.length)
        val end = field.selection.max.coerceIn(0, text.length)
        if (start != end) {
            val updated = text.substring(0, start) + text.substring(end)
            field = TextFieldValue(updated, TextRange(start))
        } else if (start > 0) {
            val updated = text.substring(0, start - 1) + text.substring(start)
            field = TextFieldValue(updated, TextRange(start - 1))
        }
    }

    val tabItems = listOf(
        FormulaTab.NUMBERS to "123",
        FormulaTab.FUNCTIONS to "f(x)",
        FormulaTab.DATA to LanguageManager.get("formula_tab_data"),
        FormulaTab.TEXT to LanguageManager.get("formula_tab_text")
    )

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
                .background(FormulaBg)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Заголовок во весь экран
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FormulaCard)
                        .border(1.dp, FormulaBorder, CircleShape)
                        .clickable { onDismiss() }
                        .testTag("formula_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val s = 2.dp.toPx()
                        val cap = StrokeCap.Round
                        drawLine(FormulaTextPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.1f, size.height / 2), s, cap)
                        drawLine(FormulaTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.12f), s, cap)
                        drawLine(FormulaTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.4f, size.height * 0.88f), s, cap)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(BrickCategory.MOTION.colorHex))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("f(x)", color = Color.White, fontSize = 14.sp, fontFamily = titleFont)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    color = FormulaTextPrimary,
                    fontSize = 20.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Поле выражения + C / Backspace
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    singleLine = false,
                    minLines = 3,
                    maxLines = 5,
                    placeholder = {
                        Text(
                            text = LanguageManager.get("formula_placeholder"),
                            color = FormulaTextSecondary.copy(alpha = 0.7f),
                            fontFamily = bodyFont,
                            fontSize = 15.sp
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("formula_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = FormulaTextPrimary,
                        unfocusedTextColor = FormulaTextPrimary,
                        focusedBorderColor = FormulaTextPrimary,
                        unfocusedBorderColor = FormulaBorder,
                        cursorColor = FormulaTextPrimary,
                        focusedContainerColor = FormulaCard,
                        unfocusedContainerColor = FormulaCard
                    )
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FormulaKeyButton(
                        label = "⌫",
                        bg = FormulaOpKey,
                        onClick = { backspace() },
                        modifier = Modifier.width(56.dp).testTag("formula_backspace")
                    )
                    FormulaKeyButton(
                        label = "C",
                        bg = Color(0xFF4A3535),
                        textColor = Color(0xFFF09A9A),
                        onClick = { field = TextFieldValue("") },
                        modifier = Modifier.width(56.dp).testTag("formula_clear")
                    )
                }
            }

            if (!parensBalanced) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = LanguageManager.get("formula_unbalanced_parens"),
                    color = FormulaWarn,
                    fontSize = 13.sp,
                    fontFamily = bodyFont
                )
            }

            if (choices.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (opt in choices) {
                        FormulaChip(
                            label = opt,
                            accent = Color(BrickCategory.CONTROL.colorHex),
                            onClick = { field = TextFieldValue(opt, TextRange(opt.length)) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Вкладки клавиатуры
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for ((tab, label) in tabItems) {
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) FormulaTextPrimary else FormulaCard)
                            .border(1.dp, if (selected) FormulaTextPrimary else FormulaBorder, RoundedCornerShape(12.dp))
                            .clickable { activeTab = tab }
                            .testTag("formula_tab_${tab.tag}")
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) FormulaBg else FormulaTextPrimary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Рабочая область клавиатуры во всю оставшуюся высоту
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (activeTab) {
                    FormulaTab.NUMBERS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("=", "!=", "<", ">", "<=", ">=").forEach { op ->
                                FormulaKeyButton(
                                    label = op,
                                    bg = FormulaOpKey,
                                    onClick = { insertToken(" $op ") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            FormulaKeyButton(
                                label = "RGB",
                                bg = FormulaOpKey,
                                onClick = { showRgb = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        listOf(
                            listOf("7", "8", "9", "/"),
                            listOf("4", "5", "6", "*"),
                            listOf("1", "2", "3", "-"),
                            listOf("0", ".", "(", ")", "+")
                        ).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (k in row) {
                                    val isOp = k in listOf("/", "*", "-", "+", "(", ")")
                                    val display = when (k) {
                                        "/" -> "÷"
                                        "*" -> "×"
                                        else -> k
                                    }
                                    FormulaKeyButton(
                                        label = display,
                                        bg = if (isOp) FormulaOpKey else FormulaKey,
                                        onClick = { insertToken(k) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("^", "%", ",").forEach { op ->
                                FormulaKeyButton(
                                    label = op,
                                    bg = FormulaOpKey,
                                    onClick = { insertToken(op) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            FormulaKeyButton(
                                label = " ",
                                bg = FormulaCard,
                                onClick = { insertToken(" ") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    FormulaTab.FUNCTIONS -> {
                        val functions = if (isEn) {
                            listOf(
                                "random(" to "random(0, 10)",
                                "abs(" to "abs()",
                                "round(" to "round()",
                                "floor(" to "floor()",
                                "ceil(" to "ceil()",
                                "sqrt(" to "sqrt()",
                                "sin(" to "sin()",
                                "cos(" to "cos()",
                                "tan(" to "tan()",
                                "min(" to "min(a, b)",
                                "max(" to "max(a, b)",
                                "pow(" to "pow(a, b)",
                                "pi" to "pi",
                                "AND" to " AND ",
                                "OR" to " OR ",
                                "NOT" to "NOT "
                            )
                        } else {
                            listOf(
                                "случайное(" to "случайное(0, 10)",
                                "модуль(" to "модуль()",
                                "округлить(" to "округлить()",
                                "вниз(" to "вниз()",
                                "вверх(" to "вверх()",
                                "корень(" to "корень()",
                                "синус(" to "синус()",
                                "косинус(" to "косинус()",
                                "тангенс(" to "тангенс()",
                                "минимум(" to "минимум(a, b)",
                                "максимум(" to "максимум(a, b)",
                                "степень(" to "степень(a, b)",
                                "пи" to "пи",
                                "и" to " и ",
                                "или" to " или ",
                                "не" to "не "
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            functions.forEach { (display, insert) ->
                                val value = if (display.endsWith("(")) "$display)" else insert
                                val back = if (display.endsWith("(")) 1 else 0
                                FormulaChip(
                                    label = if (display.endsWith("(")) "$display…)" else display,
                                    accent = Color(BrickCategory.CONTROL.colorHex),
                                    onClick = { insertToken(value, back) }
                                )
                            }
                        }
                    }

                    FormulaTab.DATA -> {
                        Text(
                            text = LanguageManager.get("formula_object_props"),
                            color = FormulaTextSecondary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont
                        )
                        val props = if (isEn) {
                            listOf(
                                "x", "y", "z", "size", "direction", "width", "height", "transparency",
                                "object_name", "look_number", "speed_x", "speed_y",
                                "screen_width", "screen_height", "fps", "touching", "touch_x", "touch_y",
                                "touch_count", "timer", "hour", "minute", "second", "day", "month", "year", "weekday",
                                "true", "false", "touches_object", "touches_finger", "touches_edge", "accel_x", "accel_y", "accel_z"
                            )
                        } else {
                            listOf(
                                "x", "y", "z", "размер", "направление", "ширина", "высота", "прозрачность",
                                "имя_объекта", "номер_образа", "скорость_по_оси_x", "скорость_по_оси_y",
                                "ширина_экрана", "высота_экрана", "fps", "касается_экрана",
                                "касание_к_экрану_по_x", "касание_к_экрану_по_y", "количество_касаний",
                                "таймер", "час", "минута", "секунда", "день", "месяц", "год", "день_недели",
                                "истина", "ложь", "касается_объекта", "касается_пальца", "касается_края_экрана",
                                "ускорение_по_оси_x", "ускорение_по_оси_y", "ускорение_по_оси_z"
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            props.forEach { prop ->
                                FormulaChip(
                                    label = prop,
                                    accent = Color(BrickCategory.MOTION.colorHex),
                                    onClick = { insertToken(prop) }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = LanguageManager.get("formula_variables"),
                            color = FormulaTextSecondary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont
                        )
                        val allVars = if (variables.isNotEmpty()) {
                            variables
                        } else {
                            listOf(if (isEn) "score" else "счёт")
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            allVars.forEach { v ->
                                FormulaChip(
                                    label = v,
                                    accent = Color(BrickCategory.DATA.colorHex),
                                    onClick = { insertToken(v) }
                                )
                            }
                        }
                    }

                    FormulaTab.TEXT -> {
                        val snippets = if (isEn) {
                            listOf("\"\"", "Hello!", "true", "false", "Scene 1", "this script", "all scripts")
                        } else {
                            listOf("\"\"", "Привет!", "истина", "ложь", "Сцена 1", "этот скрипт", "все скрипты")
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            snippets.forEach { s ->
                                FormulaChip(
                                    label = s,
                                    accent = Color(BrickCategory.LOOKS.colorHex),
                                    onClick = {
                                        if (s == "\"\"") insertToken("\"\"", cursorOffsetBack = 1)
                                        else insertToken(s)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = LanguageManager.get("formula_text_hint"),
                            color = FormulaTextSecondary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Нижние кнопки Отмена / OK
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(FormulaCard)
                        .border(1.dp, FormulaBorder, RoundedCornerShape(14.dp))
                        .clickable { onDismiss() }
                        .testTag("formula_cancel"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(LanguageManager.get("cancel"), color = FormulaTextSecondary, fontSize = 15.sp, fontFamily = bodyFont)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(FormulaTextPrimary)
                        .clickable { onConfirm(field.text) }
                        .testTag("formula_confirm"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("OK", color = FormulaBg, fontSize = 16.sp, fontFamily = titleFont)
                }
            }
        }
    }
}

@Composable
private fun FormulaKeyButton(
    label: String,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = FormulaTextPrimary
) {
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    Box(
        modifier = modifier
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, FormulaBorder, RoundedCornerShape(12.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 18.sp,
            fontFamily = bodyFont
        )
    }
}

@Composable
private fun FormulaChip(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.22f))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = FormulaTextPrimary,
            fontSize = 14.sp,
            fontFamily = bodyFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RgbColorDialog(isEn: Boolean, onDismiss: () -> Unit, onInsert: (String) -> Unit) {
    var r by remember { mutableStateOf(255f) }
    var g by remember { mutableStateOf(0f) }
    var b by remember { mutableStateOf(0f) }
    val hex = "'#%02x%02x%02x'".format(r.toInt(), g.toInt(), b.toInt())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEn) "RGB color" else "RGB цвет") },
        text = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(Color(r.toInt(), g.toInt(), b.toInt()))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("R: ${r.toInt()}")
                Slider(value = r, onValueChange = { r = it }, valueRange = 0f..255f)
                Text("G: ${g.toInt()}")
                Slider(value = g, onValueChange = { g = it }, valueRange = 0f..255f)
                Text("B: ${b.toInt()}")
                Slider(value = b, onValueChange = { b = it }, valueRange = 0f..255f)
                Spacer(modifier = Modifier.height(8.dp))
                Text(hex)
            }
        },
        confirmButton = {
            TextButton(onClick = { onInsert(hex) }) { Text(if (isEn) "Insert" else "Вставить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isEn) "Cancel" else "Отмена") }
        }
    )
}
