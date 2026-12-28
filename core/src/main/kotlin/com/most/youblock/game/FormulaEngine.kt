package com.most.youblock.game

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
import kotlin.random.Random

/**
 * Вычислитель формул в стиле Pocket Code (Catrobat).
 * Поддерживает арифметику (+ - * / % ^), скобки, сравнения (= != <> < > <= >=),
 * логику (AND/OR/NOT, И/ИЛИ/НЕ), функции (sin, cos, tan, sqrt, abs, round, floor, ceil, min, max, random, pow)
 * и переменные / свойства объекта.
 */
object FormulaEngine {
    sealed class Value {
        data class Num(val v: Double) : Value()
        data class Bool(val v: Boolean) : Value()
        data class Str(val v: String) : Value()

        fun asDouble(): Double? = when (this) {
            is Num -> if (v.isFinite()) v else 0.0
            is Bool -> if (v) 1.0 else 0.0
            is Str -> v.trim().replace(',', '.').toDoubleOrNull()
        }

        fun asBool(): Boolean = when (this) {
            is Bool -> v
            is Num -> abs(v) > 1e-9
            is Str -> {
                val t = v.trim().lowercase()
                t == "true" || t == "истина" || (t.replace(',', '.').toDoubleOrNull()?.let { abs(it) > 1e-9 } ?: t.isNotEmpty())
            }
        }

        fun asText(): String = when (this) {
            is Str -> v
            is Bool -> if (v) "true" else "false"
            is Num -> {
                val i = v.toLong()
                if (abs(v - i.toDouble()) < 1e-7) i.toString() else String.format(java.util.Locale.US, "%.2f", v)
            }
        }
    }

    fun eval(expr: String, resolver: (String) -> Value?): Value? {
        val cleaned = expr.trim()
        if (cleaned.isEmpty()) return null
        return try {
            val parser = Parser(tokenize(cleaned), resolver)
            val result = parser.parseOr()
            if (parser.hasMore()) null else result
        } catch (_: Exception) {
            null
        }
    }

    fun evalNumber(expr: String, fallback: Float, resolver: (String) -> Value?): Float {
        val raw = expr.trim()
        raw.replace(',', '.').toFloatOrNull()?.let { return it }
        return eval(raw, resolver)?.asDouble()?.toFloat() ?: fallback
    }

    fun evalBoolean(expr: String, resolver: (String) -> Value?): Boolean {
        val raw = expr.trim()
        if (raw.isEmpty()) return false
        return eval(raw, resolver)?.asBool() ?: false
    }

    private val markedVarRegex = Regex("""\*([^*\(\),;"'\r\n+\-/%^=<>]+)\*""")

    fun hasMarkedVar(s: String): Boolean =
        s.contains('*') && markedVarRegex.findAll(s).any { it.groupValues[1].isNotBlank() }

    private val knownFunctions = setOf(
        "join", "concat", "соединить",
        "abs", "модуль",
        "round", "округлить",
        "floor", "вниз",
        "ceil", "вверх",
        "sqrt", "корень",
        "sin", "синус",
        "cos", "косинус",
        "tan", "тангенс",
        "min", "минимум",
        "max", "максимум",
        "pow", "степень",
        "random", "rand", "случайное",
        "length", "len", "длина"
    )

    fun containsFunctionCall(expr: String): Boolean {
        val tokens = try { tokenize(expr) } catch (_: Exception) { return false }
        for (i in 0 until tokens.size - 1) {
            val t = tokens[i]
            if (t is Token.Ident && tokens[i + 1] == Token.LParen && t.name.lowercase() in knownFunctions) {
                return true
            }
        }
        return false
    }

    fun replaceMarkedVars(s: String, resolver: (String) -> Value?): String {
        if (!s.contains('*')) return s
        return markedVarRegex.replace(s) { m ->
            val name = m.groupValues[1].trim()
            if (name.isEmpty()) m.value
            else resolver(name)?.asText() ?: resolver(name.lowercase())?.asText() ?: "0"
        }
    }

    private sealed class Token {
        data class Num(val v: Double) : Token()
        data class Str(val v: String) : Token()
        data class Ident(val name: String) : Token()
        data class Var(val name: String) : Token()
        data class Op(val s: String) : Token()
        data object LParen : Token()
        data object RParen : Token()
        data object Comma : Token()
    }

    private fun tokenize(input: String): List<Token> {
        val out = ArrayList<Token>()
        var i = 0
        val n = input.length
        var parenDepth = 0
        while (i < n) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c == '(' -> { out.add(Token.LParen); parenDepth++; i++ }
                c == ')' -> { out.add(Token.RParen); if (parenDepth > 0) parenDepth--; i++ }
                c == ',' || c == ';' -> { out.add(Token.Comma); i++ }
                c == '"' || c == '\'' -> {
                    val quote = c
                    i++
                    val sb = StringBuilder()
                    while (i < n && input[i] != quote) {
                        sb.append(input[i])
                        i++
                    }
                    if (i < n) i++
                    out.add(Token.Str(sb.toString()))
                }
                c.isDigit() || (c == '.' && i + 1 < n && input[i + 1].isDigit()) -> {
                    val start = i
                    var seenDot = false
                    while (i < n) {
                        val ch = input[i]
                        if (ch.isDigit()) {
                            i++
                        } else if ((ch == '.' || (ch == ',' && parenDepth == 0)) && !seenDot && i + 1 < n && input[i + 1].isDigit()) {
                            seenDot = true
                            i++
                        } else {
                            break
                        }
                    }
                    val numStr = input.substring(start, i).replace(',', '.')
                    out.add(Token.Num(numStr.toDoubleOrNull() ?: 0.0))
                }
                isTwoCharOp(input, i) -> {
                    out.add(Token.Op(input.substring(i, i + 2)))
                    i += 2
                }
                c == '*' && !isValueToken(out.lastOrNull()) && tryReadVarToken(input, i)?.let { (varName, nextIdx) ->
                    out.add(Token.Var(varName))
                    i = nextIdx
                    true
                } == true -> Unit
                c in "+-*/%^=<>" -> {
                    out.add(Token.Op(c.toString()))
                    i++
                }
                c == '×' -> { out.add(Token.Op("*")); i++ }
                c == '÷' -> { out.add(Token.Op("/")); i++ }
                c == '−' -> { out.add(Token.Op("-")); i++ }
                c == '≤' -> { out.add(Token.Op("<=")); i++ }
                c == '≥' -> { out.add(Token.Op(">=")); i++ }
                c == '≠' -> { out.add(Token.Op("!=")); i++ }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < n && (input[i].isLetterOrDigit() || input[i] == '_')) i++
                    val word = input.substring(start, i)
                    when (word.lowercase()) {
                        "and", "и" -> out.add(Token.Op("AND"))
                        "or", "или" -> out.add(Token.Op("OR"))
                        "not", "не" -> out.add(Token.Op("NOT"))
                        "mod" -> out.add(Token.Op("%"))
                        else -> out.add(Token.Ident(word))
                    }
                }
                else -> i++
            }
        }
        return out
    }

    private fun isValueToken(token: Token?): Boolean =
        token is Token.Num || token is Token.Str || token is Token.Ident || token is Token.Var || token == Token.RParen

    private fun tryReadVarToken(input: String, start: Int): Pair<String, Int>? {
        val closeIdx = input.indexOf('*', start + 1)
        if (closeIdx <= start + 1) return null
        val raw = input.substring(start + 1, closeIdx)
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (raw.any { it in "(),;\"'\n\r+-/%^=<>" }) return null
        return trimmed to (closeIdx + 1)
    }

    private fun isTwoCharOp(s: String, i: Int): Boolean {
        if (i + 1 >= s.length) return false
        val pair = s.substring(i, i + 2)
        return pair == "<=" || pair == ">=" || pair == "!=" || pair == "<>" || pair == "==" || pair == "&&" || pair == "||"
    }

    private class Parser(
        private val tokens: List<Token>,
        private val resolver: (String) -> Value?
    ) {
        private var pos = 0

        fun hasMore(): Boolean = pos < tokens.size
        private fun peek(): Token? = tokens.getOrNull(pos)
        private fun next(): Token? = tokens.getOrNull(pos)?.also { pos++ }

        fun parseOr(): Value {
            var left = parseAnd()
            while (true) {
                val op = (peek() as? Token.Op)?.s
                if (op == "OR" || op == "||") {
                    next()
                    val right = parseAnd()
                    left = Value.Bool(left.asBool() || right.asBool())
                } else break
            }
            return left
        }

        private fun parseAnd(): Value {
            var left = parseComparison()
            while (true) {
                val op = (peek() as? Token.Op)?.s
                if (op == "AND" || op == "&&") {
                    next()
                    val right = parseComparison()
                    left = Value.Bool(left.asBool() && right.asBool())
                } else break
            }
            return left
        }

        private fun parseComparison(): Value {
            var left = parseAddSub()
            val op = (peek() as? Token.Op)?.s
            if (op in listOf("=", "==", "!=", "<>", "<", ">", "<=", ">=")) {
                next()
                val right = parseAddSub()
                val ln = left.asDouble()
                val rn = right.asDouble()
                left = if (ln != null && rn != null) {
                    Value.Bool(
                        when (op) {
                            "=", "==" -> abs(ln - rn) < 1e-6
                            "!=", "<>" -> abs(ln - rn) >= 1e-6
                            "<" -> ln < rn
                            ">" -> ln > rn
                            "<=" -> ln <= rn
                            ">=" -> ln >= rn
                            else -> false
                        }
                    )
                } else {
                    val ls = left.asText()
                    val rs = right.asText()
                    Value.Bool(
                        when (op) {
                            "=", "==" -> ls.equals(rs, ignoreCase = true)
                            "!=", "<>" -> !ls.equals(rs, ignoreCase = true)
                            else -> false
                        }
                    )
                }
            }
            return left
        }

        private fun parseAddSub(): Value {
            var left = parseMulDiv()
            while (true) {
                val op = (peek() as? Token.Op)?.s
                if (op == "+" || op == "-") {
                    next()
                    val right = parseMulDiv()
                    val ln = left.asDouble()
                    val rn = right.asDouble()
                    left = if (op == "+" && (left is Value.Str || right is Value.Str) && (ln == null || rn == null)) {
                        Value.Str(left.asText() + right.asText())
                    } else {
                        val a = ln ?: 0.0
                        val b = rn ?: 0.0
                        Value.Num(if (op == "+") a + b else a - b)
                    }
                } else break
            }
            return left
        }

        private fun parseMulDiv(): Value {
            var left = parsePower()
            while (true) {
                val op = (peek() as? Token.Op)?.s
                if (op == "*" || op == "/" || op == "%") {
                    next()
                    val right = parsePower()
                    val a = left.asDouble() ?: 0.0
                    val b = right.asDouble() ?: 0.0
                    left = Value.Num(
                        when (op) {
                            "*" -> a * b
                            "/" -> if (abs(b) < 1e-9) 0.0 else a / b
                            else -> if (abs(b) < 1e-9) 0.0 else a % b
                        }
                    )
                } else break
            }
            return left
        }

        private fun parsePower(): Value {
            val base = parseUnary()
            val op = (peek() as? Token.Op)?.s
            if (op == "^") {
                next()
                val exp = parsePower()
                return Value.Num((base.asDouble() ?: 0.0).pow(exp.asDouble() ?: 1.0))
            }
            return base
        }

        private fun parseUnary(): Value {
            val op = (peek() as? Token.Op)?.s
            return when (op) {
                "-" -> { next(); Value.Num(-(parseUnary().asDouble() ?: 0.0)) }
                "+" -> { next(); Value.Num(parseUnary().asDouble() ?: 0.0) }
                "NOT" -> { next(); Value.Bool(!parseUnary().asBool()) }
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): Value {
            return when (val t = next()) {
                is Token.Num -> Value.Num(t.v)
                is Token.Str -> Value.Str(replaceMarkedVars(t.v, resolver))
                is Token.Var -> {
                    val name = t.name.trim()
                    resolver(name) ?: resolver(name.lowercase()) ?: Value.Num(0.0)
                }
                Token.LParen -> {
                    val v = parseOr()
                    if (peek() == Token.RParen) next()
                    v
                }
                is Token.Ident -> {
                    if (peek() == Token.LParen) {
                        next()
                        val fnName = t.name.lowercase()
                        val isRandomFn = fnName == "random" || fnName == "rand" || fnName == "случайное"
                        val args = ArrayList<Value>()
                        if (peek() != Token.RParen) {
                            args.add(parseOr())
                            while (true) {
                                val nextTok = peek()
                                when {
                                    nextTok == Token.Comma -> {
                                        next()
                                        args.add(parseOr())
                                    }
                                    isRandomFn && nextTok is Token.Ident &&
                                        (nextTok.name.equals("до", true) || nextTok.name.equals("to", true)) -> {
                                        next()
                                        args.add(parseOr())
                                    }
                                    else -> break
                                }
                            }
                        }
                        if (peek() == Token.RParen) next()
                        callFunction(fnName, args)
                    } else {
                        when (val low = t.name.lowercase()) {
                            "true", "истина" -> Value.Bool(true)
                            "false", "ложь" -> Value.Bool(false)
                            "pi", "пи" -> Value.Num(Math.PI)
                            else -> resolver(t.name) ?: resolver(low) ?: Value.Str(t.name)
                        }
                    }
                }
                else -> Value.Num(0.0)
            }
        }

        private fun callFunction(name: String, args: List<Value>): Value {
            if (name == "join" || name == "concat" || name == "соединить") {
                return Value.Str(args.joinToString("") { it.asText() })
            }
            val a = args.getOrNull(0)?.asDouble() ?: 0.0
            val b = args.getOrNull(1)?.asDouble() ?: 0.0
            return Value.Num(
                when (name) {
                    "abs", "модуль" -> abs(a)
                    "round", "округлить" -> round(a)
                    "floor", "вниз" -> floor(a)
                    "ceil", "вверх" -> ceil(a)
                    "sqrt", "корень" -> if (a < 0.0) 0.0 else sqrt(a)
                    "sin", "синус" -> sin(Math.toRadians(a))
                    "cos", "косинус" -> cos(Math.toRadians(a))
                    "tan", "тангенс" -> tan(Math.toRadians(a))
                    "min", "минимум" -> args.mapNotNull { it.asDouble() }.minOrNull() ?: 0.0
                    "max", "максимум" -> args.mapNotNull { it.asDouble() }.maxOrNull() ?: 0.0
                    "pow", "степень" -> a.pow(b).let { if (it.isFinite()) it else 0.0 }
                    "random", "rand", "случайное" -> {
                        if (args.isEmpty()) {
                            Random.nextDouble()
                        } else {
                            val lo = min(a, b)
                            val hi = max(a, b)
                            val isIntRange = args.size >= 2 &&
                                abs(lo - round(lo)) < 1e-9 &&
                                abs(hi - round(hi)) < 1e-9 &&
                                lo >= Long.MIN_VALUE.toDouble() && hi < Long.MAX_VALUE.toDouble()
                            when {
                                abs(hi - lo) < 1e-9 -> lo
                                isIntRange -> Random.nextLong(round(lo).toLong(), round(hi).toLong() + 1L).toDouble()
                                else -> lo + Random.nextDouble() * (hi - lo)
                            }
                        }
                    }
                    "length", "len", "длина" -> (args.getOrNull(0)?.asText()?.length ?: 0).toDouble()
                    else -> 0.0
                }
            )
        }
    }
}
