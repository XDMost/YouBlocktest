package com.most.youblock

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private val FormulaBg = Color(0xFF2C2C2C)
private val FormulaPanel = Color(0xFF232528)
private val FormulaCard = Color(0xFF383838)
private val FormulaKey = Color(0xFF42454A)
private val FormulaOpKey = Color(0xFF333942)
private val FormulaBorder = Color(0xFF4A4A4A)
private val FormulaTextPrimary = Color(0xFFE4E6DE)
private val FormulaTextSecondary = Color(0xFF8E928D)
private val FormulaWarn = Color(0xFFE0A458)
private val FormulaAccent = Color(BrickCategory.MOTION.colorHex)
private val FormulaConfirmAccent = Color(BrickCategory.LOOKS.colorHex)

private enum class FormulaPickerCat {
    FUNCTIONS,
    PROPERTIES,
    SENSORS,
    LOGIC,
    DATA
}

private sealed class FormulaToken(val text: String, val accent: Color?) {
    class Str(text: String) : FormulaToken(text, Color(BrickCategory.LOOKS.colorHex))
    class Op(text: String) : FormulaToken(text, Color(BrickCategory.CONTROL.colorHex))
    class Var(text: String) : FormulaToken(text, Color(BrickCategory.DATA.colorHex))
    class Word(text: String, accent: Color) : FormulaToken(text, accent)
    class Plain(text: String) : FormulaToken(text, null)
}

/** Разбивает выражение на наглядные токены для дерева/превью формулы. */
private fun tokenizeFormula(expr: String, variables: Set<String>): List<FormulaToken> {
    if (expr.isBlank()) return emptyList()
    val result = mutableListOf<FormulaToken>()
    var i = 0
    while (i < expr.length) {
        val c = expr[i]
        when {
            c.isWhitespace() -> i++
            c == '"' || c == '\'' -> {
                val quote = c
                var j = i + 1
                while (j < expr.length && expr[j] != quote) j++
                val end = (if (j < expr.length) j + 1 else expr.length)
                result.add(FormulaToken.Str(expr.substring(i, end)))
                i = end
            }
            c == '*' && !isValueFormulaToken(result.lastOrNull()) && tryReadVarEnd(expr, i)?.let { end ->
                result.add(FormulaToken.Var(expr.substring(i, end)))
                i = end
                true
            } == true -> Unit
            c in "+-*/^%()=<>!," -> {
                val two = if (i + 1 < expr.length) expr.substring(i, i + 2) else ""
                if (two in setOf("<=", ">=", "!=", "==")) {
                    result.add(FormulaToken.Op(two))
                    i += 2
                } else {
                    result.add(FormulaToken.Op(c.toString()))
                    i++
                }
            }
            else -> {
                var j = i
                while (j < expr.length && !expr[j].isWhitespace() && expr[j] !in "+-*/^%()=<>!,\"'") j++
                val word = expr.substring(i, j)
                when {
                    word.toDoubleOrNull() != null -> result.add(FormulaToken.Plain(word))
                    word in variables -> result.add(FormulaToken.Var(word))
                    word.equals("истина", true) || word.equals("ложь", true) ||
                        word.equals("true", true) || word.equals("false", true) ||
                        word.equals("и", true) || word.equals("или", true) || word.equals("не", true) ||
                        word.equals("AND", true) || word.equals("OR", true) || word.equals("NOT", true) ->
                        result.add(FormulaToken.Word(word, Color(BrickCategory.CONTROL.colorHex)))
                    else -> result.add(FormulaToken.Word(word, Color(BrickCategory.MOTION.colorHex)))
                }
                i = j
            }
        }
    }
    return result
}

private fun isValueFormulaToken(token: FormulaToken?): Boolean =
    token is FormulaToken.Str || token is FormulaToken.Var || token is FormulaToken.Plain ||
        (token is FormulaToken.Op && token.text == ")") ||
        (token is FormulaToken.Word && token.text.lowercase() !in setOf("and", "or", "not", "и", "или", "не"))

private fun tryReadVarEnd(expr: String, start: Int): Int? {
    val closeIdx = expr.indexOf('*', start + 1)
    if (closeIdx <= start + 1) return null
    val raw = expr.substring(start + 1, closeIdx)
    if (raw.trim().isEmpty()) return null
    if (raw.any { it in "(),;\"'\n\r+-/%^=<>" }) return null
    return closeIdx + 1
}

private val piWordRegex = Regex("""(?<![\p{L}\p{N}_])(пи|pi)(?![\p{L}\p{N}_])""", RegexOption.IGNORE_CASE)

/** Простой безопасный вычислитель числовых выражений для предпросмотра кнопкой «Вычислить». */
private fun tryEvaluatePreview(raw: String, isEn: Boolean): String {
    val expr = raw.trim()
        .replace('×', '*')
        .replace('÷', '/')
        .replace(piWordRegex, Math.PI.toString())
    if (expr.isEmpty()) return if (isEn) "Empty expression" else "Пустое выражение"

    var depth = 0
    for (c in expr) {
        if (c == '(') depth++
        else if (c == ')') {
            depth--
            if (depth < 0) return if (isEn) "Syntax error: extra )" else "Ошибка: лишняя )"
        }
    }
    if (depth != 0) return if (isEn) "Syntax error: unclosed (" else "Ошибка: не закрыта ("

    return try {
        val value = SimpleMathParser(expr).parse()
        if (value.isNaN() || value.isInfinite()) {
            if (isEn) "Invalid math result" else "Недопустимый результат"
        } else {
            val formatted = if (abs(value - round(value)) < 1e-9) round(value).toLong().toString()
            else "%.4f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
            "= $formatted"
        }
    } catch (_: Throwable) {
        if (isEn) "Syntax OK (evaluated at runtime)" else "Синтаксис ОК (вычислится при запуске)"
    }
}

private class SimpleMathParser(private val s: String) {
    private var pos = 0

    private fun skipWs() {
        while (pos < s.length && s[pos].isWhitespace()) pos++
    }

    fun parse(): Double {
        val res = parseExpr()
        skipWs()
        if (pos != s.length) error("Unexpected trailing")
        return res
    }

    private fun parseExpr(): Double {
        var x = parseTerm()
        while (true) {
            skipWs()
            when {
                match('+') -> x += parseTerm()
                match('-') -> x -= parseTerm()
                else -> return x
            }
        }
    }

    private fun parseTerm(): Double {
        var x = parsePower()
        while (true) {
            skipWs()
            when {
                match('*') -> x *= parsePower()
                match('/') -> x /= parsePower()
                match('%') -> x %= parsePower()
                else -> return x
            }
        }
    }

    private fun parsePower(): Double {
        var x = parseUnary()
        skipWs()
        if (match('^')) {
            x = x.pow(parsePower())
        }
        return x
    }

    private fun parseUnary(): Double {
        skipWs()
        return when {
            match('+') -> parseUnary()
            match('-') -> -parseUnary()
            else -> parsePrimary()
        }
    }

    private fun parsePrimary(): Double {
        skipWs()
        if (match('(')) {
            val v = parseExpr()
            skipWs()
            if (!match(')')) error("Missing )")
            return v
        }
        val start = pos
        if (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            return s.substring(start, pos).toDouble()
        }
        if (pos < s.length && (s[pos].isLetter() || s[pos] == '_')) {
            while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '_')) pos++
            val name = s.substring(start, pos).lowercase()
            skipWs()
            if (!match('(')) error("Unknown symbol $name")
            val isRandomFn = name == "random" || name == "rand" || name == "случайное"
            val args = mutableListOf<Double>()
            skipWs()
            if (!match(')')) {
                args.add(parseExpr())
                while (true) {
                    skipWs()
                    when {
                        match(',') || match(';') -> args.add(parseExpr())
                        isRandomFn && (matchWord("до") || matchWord("to")) -> args.add(parseExpr())
                        else -> break
                    }
                }
                skipWs()
                if (!match(')')) error("Missing )")
            }
            return when (name) {
                "abs", "модуль" -> abs(args[0])
                "round", "округлить" -> round(args[0])
                "floor", "вниз" -> floor(args[0])
                "ceil", "вверх" -> ceil(args[0])
                "sqrt", "корень" -> if (args[0] < 0.0) 0.0 else sqrt(args[0])
                "sin", "синус" -> sin(Math.toRadians(args[0]))
                "cos", "косинус" -> cos(Math.toRadians(args[0]))
                "tan", "тангенс" -> tan(Math.toRadians(args[0]))
                "min", "минимум" -> args.minOrNull() ?: 0.0
                "max", "максимум" -> args.maxOrNull() ?: 0.0
                "pow", "степень" -> args[0].pow(args[1]).let { if (it.isFinite()) it else 0.0 }
                "random", "rand", "случайное" -> {
                    if (args.isEmpty()) {
                        kotlin.random.Random.nextDouble()
                    } else {
                        val lo = min(args[0], args.getOrElse(1) { 0.0 })
                        val hi = max(args[0], args.getOrElse(1) { 0.0 })
                        val isInt = args.size >= 2 &&
                            abs(lo - round(lo)) < 1e-9 && abs(hi - round(hi)) < 1e-9 &&
                            lo >= Long.MIN_VALUE.toDouble() && hi < Long.MAX_VALUE.toDouble()
                        when {
                            abs(hi - lo) < 1e-9 -> lo
                            isInt -> kotlin.random.Random.nextLong(round(lo).toLong(), round(hi).toLong() + 1L).toDouble()
                            else -> lo + kotlin.random.Random.nextDouble() * (hi - lo)
                        }
                    }
                }
                else -> error("Unknown fn $name")
            }
        }
        error("Unexpected char")
    }

    private fun match(c: Char): Boolean {
        if (pos < s.length && s[pos] == c) {
            pos++
            return true
        }
        return false
    }

    private fun matchWord(word: String): Boolean {
        val end = pos + word.length
        if (end > s.length) return false
        if (!s.substring(pos, end).equals(word, ignoreCase = true)) return false
        if (end < s.length && (s[end].isLetterOrDigit() || s[end] == '_')) return false
        pos = end
        return true
    }
}

/**
 * Полноэкранный редактор формул со структурой и UX по образцу:
 * - шапка с отменой/повтором (Undo/Redo) и сохранением;
 * - живое превью блока;
 * - дерево/токены выражения и результат вычисления;
 * - поле формулы над калькуляторной клавиатурой с категориями.
 * Вся палитра и дизайн блоков сохранены в стиле YouBlock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormulaEditorDialog(
    title: String,
    initialValue: String,
    isEn: Boolean,
    variables: List<String>,
    choices: List<String> = emptyList(),
    previewBlock: ScriptBlock? = null,
    previewDef: BrickTypeDef? = null,
    previewParamKey: String? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))

    var showRgb by remember { mutableStateOf(false) }
    var activePicker by remember { mutableStateOf<FormulaPickerCat?>(null) }
    var evalMessage by remember { mutableStateOf<String?>(null) }

    var field by remember(initialValue) {
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(initialValue.length)
            )
        )
    }
    val undoStack = remember(initialValue) { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember(initialValue) { mutableStateListOf<TextFieldValue>() }

    fun pushChange(newField: TextFieldValue, recordUndo: Boolean = true) {
        if (recordUndo && newField.text != field.text) {
            undoStack.add(field)
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
        }
        field = newField
        evalMessage = null
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(field)
        field = undoStack.removeAt(undoStack.lastIndex)
        evalMessage = null
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(field)
        field = redoStack.removeAt(redoStack.lastIndex)
        evalMessage = null
    }

    fun insertToken(token: String, cursorOffsetBack: Int = 0) {
        val text = field.text
        val start = field.selection.min.coerceIn(0, text.length)
        val end = field.selection.max.coerceIn(0, text.length)
        val updated = text.substring(0, start) + token + text.substring(end)
        val newCursor = (start + token.length - cursorOffsetBack).coerceIn(0, updated.length)
        pushChange(TextFieldValue(updated, TextRange(newCursor)))
    }

    fun backspace() {
        val text = field.text
        val start = field.selection.min.coerceIn(0, text.length)
        val end = field.selection.max.coerceIn(0, text.length)
        if (start != end) {
            val updated = text.substring(0, start) + text.substring(end)
            pushChange(TextFieldValue(updated, TextRange(start)))
        } else if (start > 0) {
            val updated = text.substring(0, start - 1) + text.substring(start)
            pushChange(TextFieldValue(updated, TextRange(start - 1)))
        }
    }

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

    val varSet = remember(variables) { variables.toSet() }
    val tokens = remember(field.text, varSet) { tokenizeFormula(field.text, varSet) }

    val previewParams = remember(previewBlock, previewParamKey, field.text) {
        val base = previewBlock?.params?.toMutableMap() ?: mutableMapOf()
        if (previewParamKey != null) {
            base[previewParamKey] = field.text
        }
        base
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
                .imePadding()
        ) {
            // 1. Шапка: Назад, Заголовок, Undo, Redo, OK
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onDismiss() }
                        .testTag("formula_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(18.dp)) {
                        val s = 2.dp.toPx()
                        val cap = StrokeCap.Round
                        drawLine(FormulaTextPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.1f, size.height / 2), s, cap)
                        drawLine(FormulaTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.42f, size.height * 0.14f), s, cap)
                        drawLine(FormulaTextPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.42f, size.height * 0.86f), s, cap)
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Text(
                    text = if (isEn) "Formula editor" else "Редактор формул",
                    color = FormulaTextPrimary,
                    fontSize = 19.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // Undo
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = undoStack.isNotEmpty()) { undo() }
                        .testTag("formula_undo"),
                    contentAlignment = Alignment.Center
                ) {
                    UndoArrowGlyph(
                        color = if (undoStack.isNotEmpty()) FormulaTextPrimary else FormulaTextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Redo
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(enabled = redoStack.isNotEmpty()) { redo() }
                        .testTag("formula_redo"),
                    contentAlignment = Alignment.Center
                ) {
                    RedoArrowGlyph(
                        color = if (redoStack.isNotEmpty()) FormulaTextPrimary else FormulaTextSecondary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Сохранить формулу
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(FormulaConfirmAccent.copy(alpha = 0.22f))
                        .border(1.dp, FormulaConfirmAccent.copy(alpha = 0.7f), CircleShape)
                        .clickable { onConfirm(field.text) }
                        .testTag("formula_confirm"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓", color = FormulaTextPrimary, fontSize = 20.sp, fontFamily = titleFont)
                }
            }

            // 2. Живое превью блока
            if (previewDef != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    PocketBrickView(
                        def = previewDef,
                        params = previewParams,
                        isEn = isEn,
                        compact = true,
                        isFrozen = previewBlock?.frozen ?: false
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FormulaCard)
                        .border(1.dp, FormulaBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(FormulaAccent)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("f(x)", color = Color.White, fontSize = 12.sp, fontFamily = titleFont)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = title,
                        color = FormulaTextPrimary,
                        fontSize = 14.sp,
                        fontFamily = bodyFont,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 3. Средняя область: токены/дерево формулы, выбор вариантов, статус проверки и пикер категории
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Визуальный разбор токенов (структура формулы)
                if (tokens.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (t in tokens) {
                            val bg = t.accent?.copy(alpha = 0.22f) ?: FormulaCard
                            val bd = t.accent?.copy(alpha = 0.65f) ?: FormulaBorder
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg)
                                    .border(1.dp, bd, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = t.text,
                                    color = FormulaTextPrimary,
                                    fontSize = 13.sp,
                                    fontFamily = bodyFont
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = LanguageManager.get("formula_placeholder"),
                        color = FormulaTextSecondary.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        fontFamily = bodyFont
                    )
                }

                if (!parensBalanced) {
                    Text(
                        text = LanguageManager.get("formula_unbalanced_parens"),
                        color = FormulaWarn,
                        fontSize = 13.sp,
                        fontFamily = bodyFont
                    )
                }

                evalMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(FormulaCard)
                            .border(1.dp, FormulaAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = msg,
                            color = FormulaTextPrimary,
                            fontSize = 13.sp,
                            fontFamily = bodyFont
                        )
                    }
                }

                if (choices.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (opt in choices) {
                            FormulaChip(
                                label = opt,
                                accent = Color(BrickCategory.CONTROL.colorHex),
                                onClick = {
                                    pushChange(TextFieldValue(opt, TextRange(opt.length)))
                                }
                            )
                        }
                    }
                }

                // Раскрытый список чипов выбранной категории
                activePicker?.let { cat ->
                    FormulaCategoryPickerPanel(
                        category = cat,
                        isEn = isEn,
                        variables = variables,
                        bodyFont = bodyFont,
                        onInsert = { token, back ->
                            insertToken(token, back)
                        },
                        onClose = { activePicker = null }
                    )
                }
            }

            // 4. Округлённое поле формулы прямо над клавиатурой
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(FormulaCard)
                    .border(1.5.dp, FormulaBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (field.text.isEmpty()) {
                    Text(
                        text = if (isEn) "Enter formula…" else "Введите формулу…",
                        color = FormulaTextSecondary,
                        fontSize = 16.sp,
                        fontFamily = bodyFont
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = { pushChange(it, recordUndo = it.text != field.text) },
                    textStyle = TextStyle(
                        color = FormulaTextPrimary,
                        fontSize = 17.sp,
                        fontFamily = bodyFont
                    ),
                    cursorBrush = SolidColor(FormulaTextPrimary),
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("formula_input")
                )
            }

            // 5. Нижняя панель клавиатуры в палитре YouBlock
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(FormulaPanel)
                    .border(1.dp, FormulaBorder, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // Ряд 1: Функции, Свойства, Copy, Paste
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    KeypadCatButton(
                        label = if (isEn) "Functions" else "Функции",
                        selected = activePicker == FormulaPickerCat.FUNCTIONS,
                        bodyFont = bodyFont,
                        modifier = Modifier.weight(1.45f).testTag("formula_cat_functions"),
                        onClick = {
                            activePicker = if (activePicker == FormulaPickerCat.FUNCTIONS) null else FormulaPickerCat.FUNCTIONS
                        }
                    )
                    KeypadCatButton(
                        label = if (isEn) "Properties" else "Свойства",
                        selected = activePicker == FormulaPickerCat.PROPERTIES,
                        bodyFont = bodyFont,
                        modifier = Modifier.weight(1.45f).testTag("formula_cat_properties"),
                        onClick = {
                            activePicker = if (activePicker == FormulaPickerCat.PROPERTIES) null else FormulaPickerCat.PROPERTIES
                        }
                    )
                    KeypadIconButton(
                        bg = FormulaCard,
                        modifier = Modifier.weight(0.85f).testTag("formula_copy"),
                        onClick = {
                            clipboard.setText(AnnotatedString(field.text))
                            Toast.makeText(
                                context,
                                if (isEn) "Copied" else "Скопировано",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    ) {
                        CopyGlyph(color = FormulaTextPrimary, modifier = Modifier.size(18.dp))
                    }
                    KeypadIconButton(
                        bg = FormulaCard,
                        modifier = Modifier.weight(0.85f).testTag("formula_paste"),
                        onClick = {
                            val clip = clipboard.getText()?.text
                            if (!clip.isNullOrEmpty()) insertToken(clip)
                        }
                    ) {
                        PasteGlyph(color = FormulaTextPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                // Ряд 2: Датчики, Логика, Данные
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    KeypadCatButton(
                        label = if (isEn) "Sensors" else "Датчики",
                        selected = activePicker == FormulaPickerCat.SENSORS,
                        bodyFont = bodyFont,
                        modifier = Modifier.weight(1f).testTag("formula_cat_sensors"),
                        onClick = {
                            activePicker = if (activePicker == FormulaPickerCat.SENSORS) null else FormulaPickerCat.SENSORS
                        }
                    )
                    KeypadCatButton(
                        label = if (isEn) "Logic" else "Логика",
                        selected = activePicker == FormulaPickerCat.LOGIC,
                        bodyFont = bodyFont,
                        modifier = Modifier.weight(1f).testTag("formula_cat_logic"),
                        onClick = {
                            activePicker = if (activePicker == FormulaPickerCat.LOGIC) null else FormulaPickerCat.LOGIC
                        }
                    )
                    KeypadCatButton(
                        label = if (isEn) "Data" else "Данные",
                        selected = activePicker == FormulaPickerCat.DATA,
                        bodyFont = bodyFont,
                        modifier = Modifier.weight(1f).testTag("formula_cat_data"),
                        onClick = {
                            activePicker = if (activePicker == FormulaPickerCat.DATA) null else FormulaPickerCat.DATA
                        }
                    )
                }

                // Ряд 3: ↓, 7, 8, 9, Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FormulaKeyButton(
                        label = "⌄",
                        bg = FormulaCard,
                        onClick = {
                            keyboard?.hide()
                            activePicker = null
                        },
                        modifier = Modifier.weight(1f).testTag("formula_hide_kb")
                    )
                    FormulaKeyButton("7", FormulaKey, { insertToken("7") }, Modifier.weight(1f))
                    FormulaKeyButton("8", FormulaKey, { insertToken("8") }, Modifier.weight(1f))
                    FormulaKeyButton("9", FormulaKey, { insertToken("9") }, Modifier.weight(1f))
                    FormulaKeyButton(
                        label = "⌫",
                        bg = FormulaOpKey,
                        textColor = Color(0xFFF09A9A),
                        onClick = { backspace() },
                        modifier = Modifier.weight(2f).testTag("formula_backspace")
                    )
                }

                // Ряд 4: Абв, 4, 5, 6, ÷, ×
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FormulaKeyButton(
                        label = if (isEn) "Abc" else "Абв",
                        bg = FormulaCard,
                        fontSize = 14,
                        onClick = {
                            activePicker = null
                            focusRequester.requestFocus()
                            keyboard?.show()
                        },
                        modifier = Modifier.weight(1f).testTag("formula_text_kb")
                    )
                    FormulaKeyButton("4", FormulaKey, { insertToken("4") }, Modifier.weight(1f))
                    FormulaKeyButton("5", FormulaKey, { insertToken("5") }, Modifier.weight(1f))
                    FormulaKeyButton("6", FormulaKey, { insertToken("6") }, Modifier.weight(1f))
                    FormulaKeyButton("÷", FormulaOpKey, { insertToken(" / ") }, Modifier.weight(1f), textColor = FormulaAccent)
                    FormulaKeyButton("×", FormulaOpKey, { insertToken(" * ") }, Modifier.weight(1f), textColor = FormulaAccent)
                }

                // Ряд 5: Palette, 1, 2, 3, -, +
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    KeypadIconButton(
                        bg = FormulaCard,
                        modifier = Modifier.weight(1f).testTag("formula_rgb"),
                        onClick = { showRgb = true }
                    ) {
                        Text("RGB", color = FormulaTextPrimary, fontSize = 12.sp, fontFamily = bodyFont)
                    }
                    FormulaKeyButton("1", FormulaKey, { insertToken("1") }, Modifier.weight(1f))
                    FormulaKeyButton("2", FormulaKey, { insertToken("2") }, Modifier.weight(1f))
                    FormulaKeyButton("3", FormulaKey, { insertToken("3") }, Modifier.weight(1f))
                    FormulaKeyButton("-", FormulaOpKey, { insertToken(" - ") }, Modifier.weight(1f), textColor = FormulaAccent)
                    FormulaKeyButton("+", FormulaOpKey, { insertToken(" + ") }, Modifier.weight(1f), textColor = FormulaAccent)
                }

                // Ряд 6: (, ), 0, ., Вычислить
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FormulaKeyButton("(", FormulaOpKey, { insertToken("(") }, Modifier.weight(1f), textColor = FormulaAccent)
                    FormulaKeyButton(")", FormulaOpKey, { insertToken(")") }, Modifier.weight(1f), textColor = FormulaAccent)
                    FormulaKeyButton("0", FormulaKey, { insertToken("0") }, Modifier.weight(1f))
                    FormulaKeyButton(".", FormulaKey, { insertToken(".") }, Modifier.weight(1f))
                    FormulaKeyButton(
                        label = if (isEn) "Compute" else "Вычислить",
                        bg = FormulaAccent.copy(alpha = 0.28f),
                        borderColor = FormulaAccent.copy(alpha = 0.8f),
                        fontSize = 14,
                        textColor = FormulaTextPrimary,
                        onClick = { evalMessage = tryEvaluatePreview(field.text, isEn) },
                        modifier = Modifier.weight(2f).testTag("formula_eval")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormulaCategoryPickerPanel(
    category: FormulaPickerCat,
    isEn: Boolean,
    variables: List<String>,
    bodyFont: FontFamily,
    onInsert: (String, Int) -> Unit,
    onClose: () -> Unit
) {
    val accent = when (category) {
        FormulaPickerCat.FUNCTIONS -> Color(BrickCategory.CONTROL.colorHex)
        FormulaPickerCat.PROPERTIES -> Color(BrickCategory.MOTION.colorHex)
        FormulaPickerCat.SENSORS -> Color(BrickCategory.JOYSTICK.colorHex)
        FormulaPickerCat.LOGIC -> Color(BrickCategory.EVENT.colorHex)
        FormulaPickerCat.DATA -> Color(BrickCategory.DATA.colorHex)
    }
    val heading = when (category) {
        FormulaPickerCat.FUNCTIONS -> if (isEn) "Functions" else "Функции"
        FormulaPickerCat.PROPERTIES -> if (isEn) "Properties" else "Свойства"
        FormulaPickerCat.SENSORS -> if (isEn) "Sensors" else "Датчики"
        FormulaPickerCat.LOGIC -> if (isEn) "Logic" else "Логика"
        FormulaPickerCat.DATA -> if (isEn) "Data" else "Данные"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FormulaCard)
            .border(1.dp, FormulaBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = heading,
                color = FormulaTextPrimary,
                fontSize = 13.sp,
                fontFamily = bodyFont,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "✕",
                color = FormulaTextSecondary,
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onClose() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        val items: List<Pair<String, Pair<String, Int>>> = when (category) {
            FormulaPickerCat.FUNCTIONS -> if (isEn) {
                listOf(
                    "join(\"\", \"\")" to ("join(\"\", \"\")" to 6),
                    "random(1 to 2)" to ("random(1 to 2)" to 0),
                    "abs(…)" to ("abs()" to 1),
                    "round(…)" to ("round()" to 1),
                    "floor(…)" to ("floor()" to 1),
                    "ceil(…)" to ("ceil()" to 1),
                    "sqrt(…)" to ("sqrt()" to 1),
                    "sin(…)" to ("sin()" to 1),
                    "cos(…)" to ("cos()" to 1),
                    "tan(…)" to ("tan()" to 1),
                    "min(a, b)" to ("min(, )" to 3),
                    "max(a, b)" to ("max(, )" to 3),
                    "pow(a, b)" to ("pow(, )" to 3),
                    "length(…)" to ("length()" to 1),
                    "pi" to ("pi" to 0)
                )
            } else {
                listOf(
                    "соединить(\"\", \"\")" to ("соединить(\"\", \"\")" to 6),
                    "случайное(1 до 2)" to ("случайное(1 до 2)" to 0),
                    "модуль(…)" to ("модуль()" to 1),
                    "округлить(…)" to ("округлить()" to 1),
                    "вниз(…)" to ("вниз()" to 1),
                    "вверх(…)" to ("вверх()" to 1),
                    "корень(…)" to ("корень()" to 1),
                    "синус(…)" to ("синус()" to 1),
                    "косинус(…)" to ("косинус()" to 1),
                    "тангенс(…)" to ("тангенс()" to 1),
                    "минимум(a, b)" to ("минимум(, )" to 3),
                    "максимум(a, b)" to ("максимум(, )" to 3),
                    "степень(a, b)" to ("степень(, )" to 3),
                    "длина(…)" to ("длина()" to 1),
                    "пи" to ("пи" to 0)
                )
            }
            FormulaPickerCat.PROPERTIES -> if (isEn) {
                listOf(
                    "x", "y", "z", "size", "direction", "width", "height", "transparency", "brightness",
                    "object_name", "look_number", "speed_x", "speed_y", "screen_width", "screen_height", "fps"
                ).map { it to (it to 0) }
            } else {
                listOf(
                    "x", "y", "z", "размер", "направление", "ширина", "высота", "прозрачность", "яркость",
                    "имя_объекта", "номер_образа", "скорость_по_оси_x", "скорость_по_оси_y",
                    "ширина_экрана", "высота_экрана", "fps"
                ).map { it to (it to 0) }
            }
            FormulaPickerCat.SENSORS -> if (isEn) {
                listOf(
                    "touching", "touch_x", "touch_y", "touch_count", "timer",
                    "touches_object", "touches_finger", "touches_edge",
                    "accel_x", "accel_y", "accel_z", "hour", "minute", "second", "day", "month", "year"
                ).map { it to (it to 0) }
            } else {
                listOf(
                    "касается_экрана", "касание_к_экрану_по_x", "касание_к_экрану_по_y",
                    "количество_касаний", "таймер", "касается_объекта", "касается_пальца",
                    "касается_края_экрана", "ускорение_по_оси_x", "ускорение_по_оси_y",
                    "ускорение_по_оси_z", "час", "минута", "секунда", "день", "месяц", "год"
                ).map { it to (it to 0) }
            }
            FormulaPickerCat.LOGIC -> if (isEn) {
                listOf(
                    "=" to (" = " to 0),
                    "!=" to (" != " to 0),
                    "<" to (" < " to 0),
                    ">" to (" > " to 0),
                    "<=" to (" <= " to 0),
                    ">=" to (" >= " to 0),
                    "AND" to (" AND " to 0),
                    "OR" to (" OR " to 0),
                    "NOT" to ("NOT " to 0),
                    "true" to ("true" to 0),
                    "false" to ("false" to 0),
                    "\"\"" to ("\"\"" to 1)
                )
            } else {
                listOf(
                    "=" to (" = " to 0),
                    "!=" to (" != " to 0),
                    "<" to (" < " to 0),
                    ">" to (" > " to 0),
                    "<=" to (" <= " to 0),
                    ">=" to (" >= " to 0),
                    "и" to (" и " to 0),
                    "или" to (" или " to 0),
                    "не" to ("не " to 0),
                    "истина" to ("истина" to 0),
                    "ложь" to ("ложь" to 0),
                    "\"\"" to ("\"\"" to 1)
                )
            }
            FormulaPickerCat.DATA -> {
                val list = if (variables.isNotEmpty()) variables else listOf(if (isEn) "score" else "счёт")
                list.map { raw ->
                    val marked = "*${raw.trim().trim('*')}*"
                    marked to (marked to 0)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            for ((label, pair) in items) {
                FormulaChip(
                    label = label,
                    accent = accent,
                    onClick = { onInsert(pair.first, pair.second) }
                )
            }
        }
    }
}

@Composable
private fun KeypadCatButton(
    label: String,
    selected: Boolean,
    bodyFont: FontFamily,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) FormulaAccent.copy(alpha = 0.28f) else FormulaCard)
            .border(1.dp, if (selected) FormulaAccent else FormulaBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = FormulaTextPrimary,
            fontSize = 13.sp,
            fontFamily = bodyFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun KeypadIconButton(
    bg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, FormulaBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun FormulaKeyButton(
    label: String,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = FormulaTextPrimary,
    borderColor: Color = FormulaBorder,
    fontSize: Int = 18
) {
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = fontSize.sp,
            fontFamily = bodyFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = FormulaTextPrimary,
            fontSize = 13.sp,
            fontFamily = bodyFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun UndoArrowGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 2.dp.toPx()
        drawLine(color, Offset(size.width * 0.16f, size.height * 0.45f), Offset(size.width * 0.80f, size.height * 0.45f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.16f, size.height * 0.45f), Offset(size.width * 0.40f, size.height * 0.20f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.16f, size.height * 0.45f), Offset(size.width * 0.40f, size.height * 0.70f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.80f, size.height * 0.45f), Offset(size.width * 0.80f, size.height * 0.80f), s, StrokeCap.Round)
    }
}

@Composable
private fun RedoArrowGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 2.dp.toPx()
        drawLine(color, Offset(size.width * 0.84f, size.height * 0.45f), Offset(size.width * 0.20f, size.height * 0.45f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.84f, size.height * 0.45f), Offset(size.width * 0.60f, size.height * 0.20f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.84f, size.height * 0.45f), Offset(size.width * 0.60f, size.height * 0.70f), s, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.20f, size.height * 0.45f), Offset(size.width * 0.20f, size.height * 0.80f), s, StrokeCap.Round)
    }
}

@Composable
private fun CopyGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 1.6.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.30f, size.height * 0.26f),
            size = Size(size.width * 0.54f, size.height * 0.62f),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            style = Stroke(width = s, join = StrokeJoin.Round)
        )
        val back = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.72f)
            lineTo(size.width * 0.16f, size.height * 0.72f)
            lineTo(size.width * 0.16f, size.height * 0.12f)
            lineTo(size.width * 0.68f, size.height * 0.12f)
            lineTo(size.width * 0.68f, size.height * 0.24f)
        }
        drawPath(back, color, style = Stroke(width = s, join = StrokeJoin.Round, cap = StrokeCap.Round))
    }
}

@Composable
private fun PasteGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val s = 1.6.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.18f, size.height * 0.22f),
            size = Size(size.width * 0.64f, size.height * 0.68f),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = s, join = StrokeJoin.Round)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.34f, size.height * 0.10f),
            size = Size(size.width * 0.32f, size.height * 0.18f),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )
    }
}

@Composable
private fun RgbColorDialog(isEn: Boolean, onDismiss: () -> Unit, onInsert: (String) -> Unit) {
    val titleFont = FontFamily(Font(R.font.russo_one, FontWeight.Normal))
    val bodyFont = FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal))
    var r by remember { mutableFloatStateOf(255f) }
    var g by remember { mutableFloatStateOf(0f) }
    var b by remember { mutableFloatStateOf(0f) }
    val hex = "'#%02x%02x%02x'".format(r.toInt(), g.toInt(), b.toInt())
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FormulaCard,
        title = { Text(if (isEn) "RGB color" else "RGB цвет", color = FormulaTextPrimary, fontFamily = titleFont) },
        text = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(r.toInt(), g.toInt(), b.toInt()))
                        .border(1.dp, FormulaBorder, RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("R: ${r.toInt()}", color = FormulaTextPrimary, fontFamily = bodyFont)
                Slider(
                    value = r,
                    onValueChange = { r = it },
                    valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFFF6B6B), activeTrackColor = Color(0xFFFF6B6B), inactiveTrackColor = FormulaBg)
                )
                Text("G: ${g.toInt()}", color = FormulaTextPrimary, fontFamily = bodyFont)
                Slider(
                    value = g,
                    onValueChange = { g = it },
                    valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF56D364), activeTrackColor = Color(0xFF56D364), inactiveTrackColor = FormulaBg)
                )
                Text("B: ${b.toInt()}", color = FormulaTextPrimary, fontFamily = bodyFont)
                Slider(
                    value = b,
                    onValueChange = { b = it },
                    valueRange = 0f..255f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF58A6FF), activeTrackColor = Color(0xFF58A6FF), inactiveTrackColor = FormulaBg)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(hex, color = FormulaTextPrimary, fontFamily = bodyFont)
            }
        },
        confirmButton = {
            TextButton(onClick = { onInsert(hex) }) {
                Text(if (isEn) "Insert" else "Вставить", color = FormulaTextPrimary, fontFamily = bodyFont)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isEn) "Cancel" else "Отмена", color = FormulaTextSecondary, fontFamily = bodyFont)
            }
        }
    )
}
