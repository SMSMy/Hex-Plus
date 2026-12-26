package ly.anoma.hex.keyboard

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

internal data class CalcOffer(
    val expression: String,
    val result: String,
    val hasEquals: Boolean,
)

/** Safe iterative inline calculator using Shunting-Yard + BigDecimal (no eval, no recursion).
 * Supports Latin (0-9) and Eastern Arabic (٠-٩, ۰-۹) digits and `+ - * / × ÷ % ( )`. */
internal object InlineCalculator {
    private const val MAX_LEN = 64
    private val dateRegex = Regex("^\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}$")
    private val numberRegex = Regex("^\\d+(?:[.٫]\\d+)?$")

    private fun normalizeDigits(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                in '\u0660'..'\u0669' -> append('0' + (c - '\u0660'))
                in '\u06F0'..'\u06F9' -> append('0' + (c - '\u06F0'))
                '٫' -> append('.')
                '×' -> append('*')
                '÷' -> append('/')
                else -> append(c)
            }
        }
    }

    private fun toEasternArabic(s: String): String = buildString(s.length) {
        for (c in s) {
            when {
                c in '0'..'9' -> append('\u0660' + (c - '0'))
                c == '.' -> append('٫')
                else -> append(c)
            }
        }
    }

    fun isMathTrigger(text: String): Boolean = text.any { c ->
        c in '0'..'9' || c in '\u0660'..'\u0669' || c in '\u06F0'..'\u06F9' ||
            c == '.' || c == '٫' || c == '+' || c == '-' || c == '*' || c == '/' ||
            c == '×' || c == '÷' || c == '%' || c == '(' || c == ')' || c == '='
    }

    fun extractTrailingExpression(line: String): String? {
        if (line.isEmpty() || line.last().isWhitespace()) return null
        fun isTokenChar(c: Char): Boolean =
            c in '0'..'9' || c in '\u0660'..'\u0669' || c in '\u06F0'..'\u06F9' ||
                c == '.' || c == '٫' || c == '+' || c == '-' || c == '*' || c == '/' ||
                c == '×' || c == '÷' || c == '%' || c == '(' || c == ')' || c == '='
        fun isAnyChar(c: Char): Boolean = isTokenChar(c) || c == ' ' || c == '\t'
        var i = line.lastIndex
        while (i >= 0 && isAnyChar(line[i])) i--
        var start = i + 1
        while (start < line.length && (line[start] == ' ' || line[start] == '\t')) start++
        if (start >= line.length) return null
        if (start > 0 && line[start - 1].isLetterOrDigit()) return null
        return line.substring(start)
    }

    fun evaluate(raw: String): CalcOffer? = evaluateInternal(raw, trimExpression = true)

    fun evaluateLine(line: String): CalcOffer? {
        val slice = extractTrailingExpression(line) ?: return null
        return evaluateInternal(slice, trimExpression = false)
    }

    private fun evaluateInternal(raw: String, trimExpression: Boolean): CalcOffer? {
        val trimmedRaw = raw.trim()
        if (trimmedRaw.isEmpty() || trimmedRaw.length > MAX_LEN) return null
        val hasEquals = trimmedRaw.endsWith("=")
        val exprRaw = if (hasEquals) (if (trimExpression) trimmedRaw.dropLast(1).trim() else raw.dropLast(1))
            else (if (trimExpression) trimmedRaw else raw)
        val exprForEval = exprRaw.trim()
        if (exprForEval.isEmpty()) return null

        val hadEasternDigits = exprForEval.any { it in '\u0660'..'\u0669' }
        val norm = normalizeDigits(exprForEval).replace(Regex("\\s+"), "")
        if (norm.isEmpty() || dateRegex.matches(norm)) return null
        // Must contain at least one letter-free arithmetic binary operator.
        if (norm.none { it == '+' || it == '-' || it == '*' || it == '/' }) return null
        if (norm.any { it !in "0123456789.+-*/%()" }) return null

        val value = evaluateNormalized(norm) ?: return null
        val formatted = format(value)
        val resultText = if (hadEasternDigits) toEasternArabic(formatted) else formatted
        return CalcOffer(expression = exprRaw, result = resultText, hasEquals = hasEquals)
    }

    private fun evaluateNormalized(norm: String): BigDecimal? {
        val tokens = tokenize(norm) ?: return null
        if (tokens.isEmpty()) return null
        val output = ArrayDeque<Token>()
        val ops = ArrayDeque<Char>()
        var expectOperand = true
        var hasBinaryOp = false

        for ((idx, tok) in tokens.withIndex()) {
            when (tok) {
                is Token.Num -> {
                    if (!expectOperand) return null
                    output.addLast(tok)
                    expectOperand = false
                }
                is Token.UnaryMinus -> {
                    if (!expectOperand) return null
                    ops.addLast('_') // unary minus marker: precedence highest
                    // still expecting an operand
                }
                is Token.LParen -> {
                    if (!expectOperand) return null
                    ops.addLast('(')
                    expectOperand = true
                }
                is Token.RParen -> {
                    if (expectOperand) return null
                    var found = false
                    while (ops.isNotEmpty()) {
                        val top = ops.removeLast()
                        if (top == '(') { found = true; break }
                        output.addLast(Token.Op(top))
                    }
                    if (!found) return null
                    expectOperand = false
                }
                is Token.Op -> {
                    if (expectOperand) return null
                    if (tok.ch in "+-*/") hasBinaryOp = true
                    val prec = precedence(tok.ch)
                    while (ops.isNotEmpty()) {
                        val top = ops.last()
                        if (top == '(') break
                        if (precedence(top) >= prec) {
                            ops.removeLast()
                            output.addLast(Token.Op(top))
                        } else break
                    }
                    ops.addLast(tok.ch)
                    expectOperand = true
                }
                is Token.Percent -> {
                    if (expectOperand) return null
                    output.addLast(tok) // postfix percent: applied immediately in RPN
                }
            }
        }
        if (expectOperand) return null
        while (ops.isNotEmpty()) {
            val top = ops.removeLast()
            if (top == '(') return null
            output.addLast(Token.Op(top))
        }
        if (!hasBinaryOp) return null

        val stack = ArrayDeque<BigDecimal>()
        for (tok in output) {
            when (tok) {
                is Token.Num -> stack.addLast(tok.value)
                is Token.Op -> {
                    val unary = tok.ch == '_'
                    if (unary) {
                        val a = stack.removeLastOrNull() ?: return null
                        stack.addLast(a.negate())
                    } else {
                        val b = stack.removeLastOrNull() ?: return null
                        val a = stack.removeLastOrNull() ?: return null
                        val res = when (tok.ch) {
                            '+' -> a.add(b, MC)
                            '-' -> a.subtract(b, MC)
                            '*' -> a.multiply(b, MC)
                            '/' -> if (b.compareTo(BigDecimal.ZERO) == 0) return null else a.divide(b, MC)
                            else -> return null
                        }
                        stack.addLast(res)
                    }
                }
                is Token.Percent -> {
                    val a = stack.removeLastOrNull() ?: return null
                    stack.addLast(a.divide(BigDecimal(100), MC))
                }
                else -> Unit
            }
        }
        if (stack.size != 1) return null
        val out = stack.removeLast()
        if (out.abs() > BigDecimal("1e15")) return null
        return out
    }

    private val MC = MathContext.DECIMAL64

    private fun precedence(op: Char): Int = when (op) {
        '_' -> 4
        '*', '/', '%' -> 3
        '+', '-' -> 2
        else -> 0
    }

    private sealed interface Token {
        data class Num(val value: BigDecimal) : Token
        data class Op(val ch: Char) : Token
        data object UnaryMinus : Token
        data object LParen : Token
        data object RParen : Token
        data object Percent : Token
    }

    private fun tokenize(s: String): List<Token>? {
        val out = ArrayList<Token>()
        var i = 0
        var expectOperand = true
        while (i < s.length) {
            val c = s[i]
            when {
                c in '0'..'9' || c == '.' -> {
                    val start = i
                    var dots = 0
                    while (i < s.length && (s[i] in '0'..'9' || s[i] == '.')) {
                        if (s[i] == '.') dots++
                        i++
                    }
                    if (dots > 1) return null
                    val part = s.substring(start, i)
                    if (part == ".") return null
                    val bd = runCatching { BigDecimal(part) }.getOrNull() ?: return null
                    out.add(Token.Num(bd))
                    expectOperand = false
                }
                c == '(' -> { out.add(Token.LParen); i++; expectOperand = true }
                c == ')' -> { out.add(Token.RParen); i++; expectOperand = false }
                c == '%' -> { out.add(Token.Percent); i++; expectOperand = false }
                c == '+' -> { out.add(Token.Op('+')); i++; expectOperand = true }
                c == '-' -> {
                    if (expectOperand) out.add(Token.UnaryMinus) else out.add(Token.Op('-'))
                    i++
                    expectOperand = true
                }
                c == '*' -> { out.add(Token.Op('*')); i++; expectOperand = true }
                c == '/' -> { out.add(Token.Op('/')); i++; expectOperand = true }
                else -> return null
            }
        }
        return out
    }

    private fun format(value: BigDecimal): String {
        var v = value.stripTrailingZeros()
        if (v.scale() > 6) v = v.setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
        if (v.scale() < 0) v = v.setScale(0)
        return v.toPlainString()
    }
}
